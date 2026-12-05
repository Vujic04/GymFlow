# booking-service

Servis za rezervacije treninga u teretani GymFlow. Rezervacija povezuje člana (member-service)
i termin treninga (training-service). Pre snimanja rezervacije servis preko REST-a proverava
podatke u ta dva servisa.

| | |
|---|---|
| Port | `8083` |
| Baza | PostgreSQL, `bookingdb` (testovi koriste H2) |
| Health | `GET /actuator/health` |
| Grana | `feature/booking-service` |
| Komunikacija | REST (sinhrono, `RestTemplate`) ka member-service i training-service |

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
  5. snimanje: bookingDate = sada, status = CONFIRMED   → 201
```

Odgovori drugih servisa čitaju se kao `Map` (npr. `member.get("active")`, `training.get("capacity")`),
pa u booking-service ne postoje kopije klasa `Member` i `Training`.

Adrese drugih servisa su u `application.properties` i mogu se promeniti kroz environment promenljive
(`MEMBER_SERVICE_URL`, `TRAINING_SERVICE_URL`), što je potrebno za Docker:

```properties
member.service.url=http://localhost:8081
training.service.url=http://localhost:8082
```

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

Rađeno na grani `feature/booking-service`, kroz 7 commit-ova. Posle svakog commit-a pokrenuti su testovi (`./mvnw clean test`).

| # | Commit | Šta je urađeno |
|---|---|---|
| 1 | `Add JPA, PostgreSQL and H2 dependencies to booking-service` | Zavisnosti `spring-boot-starter-data-jpa`, `postgresql`, `h2` (test). Baza `bookingdb`, adrese member- i training-service u `application.properties`. `application-test.properties` sa H2 bazom i test adresama servisa. |
| 2 | `Add Booking model and repository` | Entitet `Booking` (statusi `CONFIRMED` i `CANCELLED`) i `BookingRepository` sa metodama `findByMemberId`, `findByTrainingId`, `countByTrainingIdAndStatus`, `existsByMemberIdAndTrainingIdAndStatus`. |
| 3 | `Add BookingService with REST calls to member and training services` | `RestTemplate` bean u `BookingServiceApplication`. `BookingService`: CRUD, otkazivanje i tok kreiranja sa REST pozivima i proverama. |
| 4 | `Add BookingController REST endpoints` | REST endpoint-i na `/booking`, uključujući `/cancel`, `/member/{id}` i `/training/{id}`. |
| 5 | `Add BookingService unit tests` | 17 unit testova sa Mockito; mock-ovani su i repository i `RestTemplate`. |
| 6 | `Add repository and integration tests for booking-service` | 4 repository testa (`@DataJpaTest`, H2) i 9 integracionih testova (MockMvc, H2, `RestTemplate` zamenjen sa `@MockitoBean`). |
| 7 | `Add booking-service documentation` | Ovaj dokument. |

## Testovi

| Klasa | Vrsta | Broj | Šta proverava |
|---|---|---|---|
| `BookingServiceTest` | unit (Mockito) | 17 | uspešna rezervacija, svako pravilo iz tabele iznad, nedostupni servisi, otkazivanje, brisanje |
| `BookingRepoTest` | repository (H2) | 4 | pretraga po članu, brojanje samo potvrđenih rezervacija, provera duplikata, snimanje |
| `BookingControllerIntegrationTest` | integracioni (MockMvc + H2) | 9 | POST (uspeh, neaktivan član, pun termin, nedostupan servis), GET, cancel, DELETE, pretraga po članu |
| `BookingServiceApplicationTests` | contextLoads | 1 | aplikacija se podiže |
| **Ukupno** | | **31** | |

Testovi ne zahtevaju pokrenute member-service i training-service, jer je `RestTemplate` zamenjen mock-om.

## Pokretanje

Testovi (ne zahtevaju PostgreSQL ni druge servise):

```bash
./mvnw clean test
```

Aplikacija (potrebna baza `bookingdb`, a za kreiranje rezervacije i pokrenuti member-service i training-service):

```bash
SPRING_DATASOURCE_PASSWORD=<lozinka> ./mvnw spring-boot:run
```

Lozinka se prosleđuje kroz environment promenljivu `SPRING_DATASOURCE_PASSWORD` i ne čuva se u repozitorijumu.
