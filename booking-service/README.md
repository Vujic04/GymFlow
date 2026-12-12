# booking-service

Servis za rezervacije treninga u teretani GymFlow. Rezervacija povezuje člana (member-service)
i termin treninga (training-service). Pre snimanja rezervacije servis preko REST-a proverava
podatke u ta dva servisa. Posle kreiranja ili otkazivanja rezervacije šalje poruku na RabbitMQ,
iz koje notification-service pravi notifikaciju.

| | |
|---|---|
| Port | `8083` |
| Baza | PostgreSQL, `bookingdb` (testovi koriste H2) |
| Message broker | RabbitMQ, `localhost:5672` (`guest` / `guest`) |
| Health | `GET /actuator/health` (uključuje i status RabbitMQ veze) |
| Grane | `feature/booking-service`, `feature/booking-reactive`, `feature/booking-rabbitmq` |
| Komunikacija | REST (sinhrono, `RestTemplate`) i reaktivno (`WebClient`, `Mono`) ka member-service i training-service; Message Queue (asinhrono, RabbitMQ) ka notification-service |

## Model `Booking`

| Polje | Tip | Opis | Ko postavlja |
|---|---|---|---|
| `bookingId` | Long | ID (sekvenca `booking_seq`) | baza |
| `memberId` | Long | ID člana iz member-service | korisnik |
| `trainingId` | Long | ID termina iz training-service | korisnik |
| `bookingDate` | LocalDateTime | vreme kreiranja rezervacije | servis (trenutno vreme) |
| `status` | String | `CONFIRMED` ili `CANCELLED` | servis |

Tabela u bazi: `bookings`.

## Endpoint-i

| Metoda | Putanja | Uspeh | Greška |
|---|---|---|---|
| GET | `/booking` | 200, sve rezervacije | 500 |
| GET | `/booking/{bookingId}` | 200, rezervacija | 404 |
| GET | `/booking/{bookingId}/details` | 200, rezervacija + član + trening (reaktivno) | 404, 503 |
| POST | `/booking` | 201, kreirana rezervacija | 400 |
| PUT | `/booking/{bookingId}/cancel` | 200, otkazana rezervacija | 400 |
| DELETE | `/booking/{bookingId}` | 200 | 404 |
| GET | `/booking/member/{memberId}` | 200, rezervacije člana | 500 |
| GET | `/booking/training/{trainingId}` | 200, rezervacije za termin | 500 |

Primer tela za `POST /booking` (ostala polja popunjava servis):

```json
{
  "memberId": 1,
  "trainingId": 3
}
```

## Tok kreiranja rezervacije

```
POST /booking { memberId, trainingId }
  1. GET {member.service.url}/member/{memberId}        član postoji i aktivan je
  2. GET {training.service.url}/training/{trainingId}  termin postoji
  3. baza: član nema već potvrđenu rezervaciju za isti termin
  4. baza: broj CONFIRMED rezervacija za termin < capacity
  5. snimanje: bookingDate = sada, status = CONFIRMED
  6. poruka BOOKING_CREATED na RabbitMQ                → 201
```

Odgovori drugih servisa čitaju se kao `Map` (npr. `member.get("active")`, `training.get("capacity")`),
pa u booking-service ne postoje kopije klasa `Member` i `Training`.

Adrese drugih servisa su u `application.properties` i mogu se promeniti kroz environment promenljive
(`MEMBER_SERVICE_URL`, `TRAINING_SERVICE_URL`), što je potrebno za Docker:

```properties
member.service.url=http://localhost:8081
training.service.url=http://localhost:8082
```

## Reaktivna komunikacija: `GET /booking/{bookingId}/details`

Endpoint vraća rezervaciju zajedno sa punim podacima o članu i terminu:

```json
{
  "booking":  { "bookingId": 1, "memberId": 1, "trainingId": 3, "status": "CONFIRMED", "bookingDate": "..." },
  "member":   { "memberId": 1, "firstName": "Marko", "lastName": "Markovic", "active": true, "...": "..." },
  "training": { "trainingId": 3, "name": "Yoga", "trainerName": "Jovana Petrovic", "capacity": 15, "...": "..." }
}
```

Tok:

```
1. booking = baza.findById(bookingId)                         ne postoji → 404
2. GET {member.service.url}/member/{memberId}      (WebClient) ┐
                                                               ├─ Mono.zip: oba poziva idu paralelno
3. GET {training.service.url}/training/{trainingId} (WebClient)┘
4. kada oba odgovora stignu → { booking, member, training }    → 200
```

| | `POST /booking` | `GET /booking/{id}/details` |
|---|---|---|
| Klijent | `RestTemplate` | `WebClient` |
| Način | sinhrono, blokira nit | reaktivno, ne blokira nit |
| Pozivi ka servisima | jedan za drugim | paralelno (`Mono.zip`) |

Korišćeni reaktivni operatori:

| Operator | Uloga |
|---|---|
| `Mono` | obećanje jedne vrednosti koja stiže kasnije |
| `Mono.zip` | pokreće oba poziva istovremeno i spaja rezultate |
| `.timeout(...)` | prekida poziv ako servis ne odgovori na vreme (`booking.details.timeout-ms`, podrazumevano 3000 ms) |
| `.onErrorResume(...)` | pretvara grešku (404, nedostupan servis, timeout) u odgovarajući HTTP odgovor |

Greške:

| Situacija | Status | Poruka |
|---|---|---|
| Rezervacija ne postoji | 404 | `Cannot find booking with this ID!` |
| member-service vraća 404 | 404 | `Member does not exist!` |
| training-service vraća 404 | 404 | `Training does not exist!` |
| member-service nedostupan ili ne odgovara na vreme | 503 | `Member service is unavailable!` |
| training-service nedostupan ili ne odgovara na vreme | 503 | `Training service is unavailable!` |

`WebClient` se pravi iz Spring-ovog `WebClient.Builder`-a (ubačenog sa `@Autowired`), tako da zadržava
podrazumevana Spring podešavanja (npr. prenos trace-ova između servisa).

## Asinhrona komunikacija: poruke na RabbitMQ

```
POST /booking                    PUT /booking/{id}/cancel
     │                                  │
     ▼                                  ▼
 provere + snimanje                 status = CANCELLED
     │                                  │
     ▼                                  ▼
 poruka "booking.created"           poruka "booking.cancelled"
     │                                  │
     └──────────► booking-exchange ◄────┘
                        │ (booking.#)
                        ▼
              notification-queue ──► notification-service ──► notifikacija u bazi
```

| Element | Vrednost | Podešavanje |
|---|---|---|
| Exchange | `booking-exchange` (topic) | `gymflow.rabbitmq.exchange` |
| Routing key, nova rezervacija | `booking.created` | `gymflow.rabbitmq.routing-key.created` |
| Routing key, otkazivanje | `booking.cancelled` | `gymflow.rabbitmq.routing-key.cancelled` |

Izgled poruke (JSON, isti format koji očekuje notification-service):

```json
{ "event": "BOOKING_CREATED", "bookingId": 5, "memberId": 1, "trainingId": 3, "status": "CONFIRMED" }
```

Poruke šalje klasa `BookingEventPublisher` preko `RabbitTemplate`-a (JSON konverter
`Jackson2JsonMessageConverter`). booking-service i sam deklariše `booking-exchange`, pa slanje radi
i pre nego što je notification-service ikada pokrenut. Red `notification-queue` pravi
notification-service; dok on ne postoji, poslate poruke se gube.

Pravila:

| Situacija | Ponašanje |
|---|---|
| Rezervacija uspešno napravljena / otkazana | šalje se `BOOKING_CREATED` / `BOOKING_CANCELLED` |
| Rezervacija odbijena (bilo koje pravilo ispod) | poruka se **ne** šalje |
| RabbitMQ ne radi | rezervacija **svejedno uspeva**, greška slanja se samo upisuje u log |

Da korisnik ne bi dugo čekao kada RabbitMQ ne radi, podešeno je
`spring.rabbitmq.connection-timeout=2s`.

## Poslovna pravila

| Pravilo | Poruka greške |
|---|---|
| `memberId` i `trainingId` su obavezni | `Member ID and training ID are required!` |
| Član mora postojati (member-service vraća 404) | `Member does not exist!` |
| Član mora biti aktivan | `Member is not active!` |
| member-service mora biti dostupan | `Member service is unavailable!` |
| Termin mora postojati (training-service vraća 404) | `Training does not exist!` |
| training-service mora biti dostupan | `Training service is unavailable!` |
| Član ne može dva puta rezervisati isti termin | `Member already booked this training!` |
| Termin ne sme biti popunjen (otkazane rezervacije se ne broje) | `Training is full!` |
| Otkazana rezervacija ne može ponovo da se otkaže | `Booking is already cancelled!` |
| Rezervacija mora postojati (GET, cancel, DELETE) | `Cannot find booking with this ID!` |

## Plan rada

### Grana `feature/booking-service` (REST komunikacija)

Rađeno kroz 7 commit-ova. Posle svakog commit-a pokrenuti su testovi (`./mvnw clean test`).

| # | Commit | Šta je urađeno |
|---|---|---|
| 1 | `Add JPA, PostgreSQL and H2 dependencies to booking-service` | Zavisnosti `spring-boot-starter-data-jpa`, `postgresql`, `h2` (test). Baza `bookingdb`, adrese member- i training-service u `application.properties`. `application-test.properties` sa H2 bazom i test adresama servisa. |
| 2 | `Add Booking model and repository` | Entitet `Booking` (statusi `CONFIRMED` i `CANCELLED`) i `BookingRepository` sa metodama `findByMemberId`, `findByTrainingId`, `countByTrainingIdAndStatus`, `existsByMemberIdAndTrainingIdAndStatus`. |
| 3 | `Add BookingService with REST calls to member and training services` | `RestTemplate` bean u `BookingServiceApplication`. `BookingService`: CRUD, otkazivanje i tok kreiranja sa REST pozivima i proverama. |
| 4 | `Add BookingController REST endpoints` | REST endpoint-i na `/booking`, uključujući `/cancel`, `/member/{id}` i `/training/{id}`. |
| 5 | `Add BookingService unit tests` | 17 unit testova sa Mockito; mock-ovani su i repository i `RestTemplate`. |
| 6 | `Add repository and integration tests for booking-service` | 4 repository testa (`@DataJpaTest`, H2) i 9 integracionih testova (MockMvc, H2, `RestTemplate` zamenjen sa `@MockitoBean`). |
| 7 | `Add booking-service documentation` | Ovaj dokument. |

### Grana `feature/booking-reactive` (reaktivna komunikacija)

Rađeno kroz 6 commit-ova. Posle svakog commit-a pokrenuti su testovi (`./mvnw clean test`).

| # | Commit | Šta je urađeno |
|---|---|---|
| 1 | `Add WebFlux and reactor-test dependencies to booking-service` | `spring-boot-starter-webflux` (za `WebClient`) i `reactor-test` (za `StepVerifier` u testovima). Aplikacija i dalje radi kao Spring MVC. |
| 2 | `Add BookingDetailsService with parallel WebClient calls` | Nova klasa `BookingDetailsService`: `Mono.zip`, `timeout`, `onErrorResume`. Podešavanje `booking.details.timeout-ms`. |
| 3 | `Add booking details endpoint` | `GET /booking/{bookingId}/details` u `BookingController`, vraća `Mono<ResponseEntity>`. |
| 4 | `Add BookingDetailsService unit tests` | 7 unit testova sa `StepVerifier`; `WebClient` dobija lažne odgovore preko `exchangeFunction`, bez pravih servisa. Uključuje test paralelnosti i test timeout-a. |
| 5 | `Add integration tests for booking details endpoint` | 4 integraciona testa (MockMvc, H2, lažni `WebClient.Builder` kroz `@TestConfiguration`). |
| 6 | `Update booking-service documentation` | Ovaj dokument. |

### Grana `feature/booking-rabbitmq` (slanje poruka na RabbitMQ)

Rađeno kroz 7 commit-ova. Posle svakog commit-a pokrenuti su testovi (`./mvnw clean test`).

| # | Commit | Šta je urađeno |
|---|---|---|
| 1 | `Add AMQP dependency and RabbitMQ settings to booking-service` | `spring-boot-starter-amqp`, adresa RabbitMQ-a, `connection-timeout=2s`, exchange i routing key-evi u `application.properties`. |
| 2 | `Add booking exchange and JSON message converter beans` | `@Bean` za `TopicExchange` i `Jackson2JsonMessageConverter` u `BookingServiceApplication`. |
| 3 | `Add BookingEventPublisher` | Nova klasa: pravi `Map` poruku i šalje je preko `RabbitTemplate`-a; greška slanja se loguje i ne prosleđuje dalje. |
| 4 | `Publish booking events on create and cancel` | `BookingService` posle uspešnog snimanja poziva publisher. U postojećim testovima `RabbitTemplate` je zamenjen mock-om. |
| 5 | `Add BookingEventPublisher unit tests and update BookingService tests` | 3 unit testa za publisher; u `BookingServiceTest` dodate provere da se poruka šalje samo posle uspešne rezervacije i otkazivanja. |
| 6 | `Add integration tests for booking events` | 4 integraciona testa (MockMvc, H2, `RabbitTemplate` kao `@MockitoBean`). |
| 7 | `Update booking-service documentation` | Ovaj dokument. |

## Testovi

| Klasa | Vrsta | Broj | Šta proverava |
|---|---|---|---|
| `BookingServiceTest` | unit (Mockito) | 17 | uspešna rezervacija, svako pravilo iz tabele iznad, nedostupni servisi, otkazivanje, brisanje; poruka se šalje samo posle uspeha |
| `BookingEventPublisherTest` | unit (Mockito) | 3 | tačan exchange, routing key i sadržaj poruke za oba događaja; RabbitMQ ne radi → bez greške |
| `BookingDetailsServiceTest` | unit (StepVerifier) | 7 | uspeh, rezervacija/član/trening ne postoji, nedostupan servis, timeout, **paralelni pozivi** (dva servisa po 500 ms → ukupno ispod 900 ms) |
| `BookingRepoTest` | repository (H2) | 4 | pretraga po članu, brojanje samo potvrđenih rezervacija, provera duplikata, snimanje |
| `BookingControllerIntegrationTest` | integracioni (MockMvc + H2) | 9 | POST (uspeh, neaktivan član, pun termin, nedostupan servis), GET, cancel, DELETE, pretraga po članu |
| `BookingDetailsIntegrationTest` | integracioni (MockMvc + H2) | 4 | `/details`: uspeh (200), rezervacija ne postoji (404), trening ne postoji (404), nedostupan servis (503) |
| `BookingEventsIntegrationTest` | integracioni (MockMvc + H2) | 4 | POST šalje `booking.created`, cancel šalje `booking.cancelled`, odbijena rezervacija ne šalje ništa, rezervacija uspeva i kad RabbitMQ ne radi |
| `BookingServiceApplicationTests` | contextLoads | 1 | aplikacija se podiže |
| **Ukupno** | | **49** | |

Testovi ne zahtevaju pokrenute member-service i training-service ni RabbitMQ: `RestTemplate` i
`RabbitTemplate` su zamenjeni mock-ovima, a `WebClient` dobija lažne odgovore. Provereno sa ugašenim
RabbitMQ-om, pa testovi rade i u CI pipeline-u.

## Provera celog toka (4 servisa + RabbitMQ)

Pokrenuti su member-, training-, booking- i notification-service (H2 baze) i pravi RabbitMQ u Docker-u:

| Korak | Rezultat |
|---|---|
| `POST /member` (8081), `POST /training` (8082) | član 1, trening 1 |
| `POST /booking` `{"memberId":1,"trainingId":1}` (8083) | 201, `CONFIRMED` |
| `GET /notification` (8084) | „Member 1 booked training 1 (booking 1).“ se pojavila sama |
| `PUT /booking/1/cancel` | 200, `CANCELLED`; pojavila se „Member 1 cancelled booking 1 for training 1.“ |
| `POST /booking` za trening 99 (ne postoji) | 400 `Training does not exist!`, nova notifikacija **nije** napravljena |
| RabbitMQ ugašen, `POST /booking` | 201, rezervacija snimljena; u logu `Cannot send booking event ... Connection refused` |

## Pokretanje

Testovi (ne zahtevaju PostgreSQL ni druge servise):

```bash
./mvnw clean test
```

Aplikacija (potrebna baza `bookingdb`, a za kreiranje rezervacije i pokrenuti member-service i training-service;
za notifikacije i RabbitMQ (`docker start rabbitmq`) i notification-service):

```bash
SPRING_DATASOURCE_PASSWORD=<lozinka> ./mvnw spring-boot:run
```

Lozinka se prosleđuje kroz environment promenljivu `SPRING_DATASOURCE_PASSWORD` i ne čuva se u repozitorijumu.
