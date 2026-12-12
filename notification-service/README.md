# notification-service

Servis za notifikacije u teretani GymFlow. Notifikacije nastaju **isključivo iz RabbitMQ poruka**
koje šalje booking-service kada se rezervacija napravi ili otkaže. Servis te poruke prima
(`@RabbitListener`), pravi tekst notifikacije i čuva ga u svojoj bazi.

| | |
|---|---|
| Port | `8084` |
| Baza | PostgreSQL, `notificationdb` (testovi koriste H2) |
| Message broker | RabbitMQ, `localhost:5672` (`guest` / `guest`) |
| Health | `GET /actuator/health` (uključuje i status RabbitMQ veze) |
| Grana | `feature/notification-service` |
| Komunikacija | Message Queue (asinhrono): prima poruke od booking-service |

## RabbitMQ: exchange, red i poruka

```
booking-service ──► exchange "booking-exchange" ──(booking.created / booking.cancelled)──► red "notification-queue" ──► notification-service
                          (tip: topic)                    routing key                      (binding: "booking.#")       @RabbitListener
```

| Element | Vrednost | Podešavanje |
|---|---|---|
| Exchange | `booking-exchange` (topic) | `gymflow.rabbitmq.exchange` |
| Red | `notification-queue` (durable, preživljava restart RabbitMQ-a) | `gymflow.rabbitmq.queue` |
| Binding (routing key) | `booking.#`: sve poruke čiji routing key počinje sa `booking.` | `gymflow.rabbitmq.routing-key` |

Exchange, red i binding definisani su kao `@Bean` u `NotificationServiceApplication` i automatski se
prave u RabbitMQ-u pri prvom povezivanju servisa.

Izgled poruke (JSON), dogovoren sa booking-service:

```json
{
  "event": "BOOKING_CREATED",
  "bookingId": 5,
  "memberId": 1,
  "trainingId": 3,
  "status": "CONFIRMED"
}
```

Poruka se prima kao `Map` (JSON konverter `Jackson2JsonMessageConverter`), pa između servisa
nema deljenih klasa.

| `event` | Tekst notifikacije |
|---|---|
| `BOOKING_CREATED` | `Member 1 booked training 3 (booking 5).` |
| `BOOKING_CANCELLED` | `Member 1 cancelled booking 5 for training 3.` |
| nepoznat ili nedostaje `bookingId` / `memberId` / `trainingId` | poruka se **odbacuje** i greška se loguje |

Neispravna poruka se ne vraća u red (`AmqpRejectAndDontRequeueException` i
`spring.rabbitmq.listener.simple.default-requeue-rejected=false`), da ne bi beskonačno kružila.

## Model `Notification`

| Polje | Tip | Opis |
|---|---|---|
| `notificationId` | Long | ID (sekvenca `notification_seq`) |
| `bookingId` | Long | ID rezervacije iz poruke |
| `memberId` | Long | ID člana iz poruke |
| `trainingId` | Long | ID termina iz poruke |
| `eventType` | String | `BOOKING_CREATED` ili `BOOKING_CANCELLED` |
| `message` | String | tekst notifikacije |
| `createdAt` | LocalDateTime | vreme prijema poruke |

Tabela u bazi: `notifications`.

## Endpoint-i

| Metoda | Putanja | Uspeh | Greška |
|---|---|---|---|
| GET | `/notification` | 200, sve notifikacije, najnovije prve | 500 |
| GET | `/notification/{notificationId}` | 200, notifikacija | 404 |
| GET | `/notification/member/{memberId}` | 200, notifikacije člana, najnovije prve | 500 |
| DELETE | `/notification/{notificationId}` | 200 | 404 |

POST ne postoji, jer notifikacije nastaju samo iz RabbitMQ poruka.

## Plan rada

Rađeno na grani `feature/notification-service`, kroz 8 commit-ova. Posle svakog commit-a pokrenuti su testovi (`./mvnw clean test`).

| # | Commit | Šta je urađeno |
|---|---|---|
| 1 | `Add JPA, PostgreSQL, H2 and AMQP dependencies to notification-service` | Zavisnosti `spring-boot-starter-data-jpa`, `spring-boot-starter-amqp`, `postgresql`, `h2` (test). Baza `notificationdb`, RabbitMQ podešavanja, imena exchange-a/reda/routing key-a. U test profilu listener je isključen (`auto-startup=false`). |
| 2 | `Add Notification model and repository` | Entitet `Notification` i `NotificationRepository` sa `findAllByOrderByCreatedAtDesc` i `findByMemberIdOrderByCreatedAtDesc`. |
| 3 | `Add RabbitMQ exchange, queue and binding configuration` | `@Bean` za `TopicExchange`, `Queue`, `Binding` i JSON konverter poruka u `NotificationServiceApplication`. |
| 4 | `Add NotificationService and booking event listener` | `NotificationService` (pravljenje notifikacije iz poruke, CRUD) i `BookingEventListener` (`@RabbitListener`, logovanje, odbacivanje neispravnih poruka). |
| 5 | `Add NotificationController REST endpoints` | REST endpoint-i na `/notification`. |
| 6 | `Add NotificationService and listener unit tests` | 11 unit testova za servis i 2 za listener (Mockito). |
| 7 | `Add repository and integration tests for notification-service` | 3 repository testa (`@DataJpaTest`, H2) i 7 integracionih testova (MockMvc, H2, poruka simulirana direktnim pozivom listener-a, provera RabbitMQ konfiguracije). |
| 8 | `Add notification-service documentation` | Ovaj dokument. |

## Testovi

| Klasa | Vrsta | Broj | Šta proverava |
|---|---|---|---|
| `NotificationServiceTest` | unit (Mockito) | 11 | oba tipa događaja, nepoznat događaj, nepotpuna i prazna poruka, CRUD |
| `BookingEventListenerTest` | unit (Mockito) | 2 | listener prosleđuje poruku servisu; neispravna poruka se odbacuje |
| `NotificationRepoTest` | repository (H2) | 3 | sortiranje od najnovije, pretraga po članu, snimanje |
| `NotificationIntegrationTest` | integracioni (MockMvc + H2) | 7 | primljena poruka → baza → `GET /notification`, neispravna poruka se ne snima, GET, DELETE, pretraga po članu, RabbitMQ konfiguracija |
| `NotificationServiceApplicationTests` | contextLoads | 1 | aplikacija se podiže |
| **Ukupno** | | **24** | |

Testovi **ne zahtevaju RabbitMQ server** (provereno sa ugašenim RabbitMQ-om), pa rade i u CI pipeline-u.

## Provera sa pravim RabbitMQ-om

Pored testova, tok je proveren i sa pravim RabbitMQ serverom (Docker kontejner `rabbitmq:4-management`):

| Provera | Rezultat |
|---|---|
| Health `rabbit` | `UP` |
| Exchange `booking-exchange` | napravljen, tip `topic`, durable |
| Red `notification-queue` | napravljen, durable |
| Binding | `booking.#` |
| Poruka `BOOKING_CREATED` (routing key `booking.created`) | notifikacija „Member 1 booked training 3 (booking 5).“ |
| Poruka `BOOKING_CANCELLED` (routing key `booking.cancelled`) | notifikacija „Member 1 cancelled booking 5 for training 3.“ |
| Neispravna poruka (bez `memberId`) | odbačena, greška u logu, red ostaje prazan |
| Poruka sa routing key-em `other.event` | ne stiže u red (ne odgovara `booking.#`) |

## Pokretanje

Potrebni su PostgreSQL (baza `notificationdb`) i RabbitMQ:

```bash
# RabbitMQ u Docker-u (prvi put)
docker run -d --name rabbitmq -p 5672:5672 -p 15672:15672 rabbitmq:4-management
# kasnije
docker start rabbitmq

# servis
SPRING_DATASOURCE_PASSWORD=<lozinka> ./mvnw spring-boot:run
```

RabbitMQ web panel: http://localhost:15672 (`guest` / `guest`).

Ručno slanje probne poruke iz web panela: *Exchanges* → `booking-exchange` → *Publish message*:
- **Routing key:** `booking.created`
- **Properties:** `content_type` = `application/json`
- **Payload:** `{"event":"BOOKING_CREATED","bookingId":5,"memberId":1,"trainingId":3,"status":"CONFIRMED"}`

Zatim `GET http://localhost:8084/notification` vraća novu notifikaciju.

Testovi (ne zahtevaju PostgreSQL ni RabbitMQ):

```bash
./mvnw clean test
```
