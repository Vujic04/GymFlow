# api-gateway

Jedinstvena ulazna tačka sistema GymFlow. Klijent sve zahteve šalje na `localhost:8080`,
a gateway ih po putanji prosleđuje odgovarajućem servisu i vraća njegov odgovor nepromenjen.
Gateway nema bazu ni poslovnu logiku.

| | |
|---|---|
| Port | `8080` |
| Tehnologija | Spring Cloud Gateway (`spring-cloud-starter-gateway-server-webflux`, Spring Cloud 2025.0.0) |
| Baza | nema |
| Health | `GET /actuator/health` |
| Pregled ruta | `GET /actuator/gateway/routes` |
| Grana | `feature/api-gateway` |

## Rute

```
                         ┌─► /member/**        → member-service       :8081
klijent ──► :8080 ───────┼─► /training/**      → training-service     :8082
          (api-gateway)  ├─► /booking/**       → booking-service      :8083
                         └─► /notification/**  → notification-service :8084
```

| Ruta (`route_id`) | Putanja | Prosleđuje na | Podešavanje adrese |
|---|---|---|---|
| `member-service` | `/member/**` | `http://localhost:8081` | `member.service.url` |
| `training-service` | `/training/**` | `http://localhost:8082` | `training.service.url` |
| `booking-service` | `/booking/**` | `http://localhost:8083` | `booking.service.url` |
| `notification-service` | `/notification/**` | `http://localhost:8084` | `notification.service.url` |

Putanje su iste kao na samim servisima, menja se samo port. Na primer:
`GET localhost:8080/booking/1/details` ide na `GET localhost:8083/booking/1/details`.
Prosleđuju se i metoda, telo zahteva, query parametri (`/member/search?membershipType=MONTHLY`)
i status odgovora (npr. 404 servisa stiže do klijenta kao 404).

Rute su definisane samo u `application.properties`, bez Java koda. Adrese servisa mogu se
promeniti kroz environment promenljive (`MEMBER_SERVICE_URL`, `TRAINING_SERVICE_URL`,
`BOOKING_SERVICE_URL`, `NOTIFICATION_SERVICE_URL`), što je potrebno za Docker.

## Ponašanje u posebnim slučajevima

| Situacija | Odgovor |
|---|---|
| Nepoznata putanja (npr. `/abc`) | 404 od samog gateway-a, zahtev ne ide nijednom servisu |
| Servis vrati grešku (npr. 404, 400) | ista greška i poruka stižu do klijenta |
| Servis ne radi | **500** odmah (oko 0,04 s), ostale rute rade normalno |
| Servis se ne javi na vreme | veza: najviše 2 s (`connect-timeout`), odgovor: najviše 10 s (`response-timeout`) |

Endpoint `/actuator/gateway/routes` je u ovoj verziji Spring Cloud Gateway-a podrazumevano isključen.
Uključen je sa `management.endpoint.gateway.access=read_only`: rute se mogu videti, ali ne i menjati spolja.

## Plan rada

Rađeno na grani `feature/api-gateway`, kroz 6 commit-ova. Posle svakog commit-a pokrenuti su testovi (`./mvnw clean test`).

| # | Commit | Šta je urađeno |
|---|---|---|
| 1 | `Add routes to member, training, booking and notification services` | Adrese servisa i 4 rute u `application.properties`. |
| 2 | `Add HTTP client timeouts and gateway actuator endpoint` | `connect-timeout=2000`, `response-timeout=10s`, izlaganje `gateway` actuator endpoint-a. |
| 3 | `Add WireMock test dependency and test profile` | `spring-cloud-contract-wiremock` (test); u `application-test.properties` sve rute pokazuju na WireMock. |
| 4 | `Enable read-only access to gateway actuator endpoint` | `management.endpoint.gateway.access=read_only` (endpoint je podrazumevano isključen, što je otkrio test iz koraka 5). |
| 5 | `Add routing integration tests` | 9 testova rutiranja (WebTestClient + WireMock) i test nedostupnog servisa. |
| 6 | `Add api-gateway documentation` | Ovaj dokument. |

## Testovi

WireMock je lažni HTTP server koji test sam pokreće. U testovima sve 4 rute pokazuju na njega, pa se
proverava da je zahtev stigao na pravu putanju i da je odgovor vraćen klijentu. Pravi servisi nisu potrebni.

| Klasa | Vrsta | Broj | Šta proverava |
|---|---|---|---|
| `GatewayRoutingIntegrationTest` | integracioni (WebTestClient + WireMock) | 9 | sve 4 rute, query parametar, POST sa telom stiže nepromenjen, ugnježdena putanja `/booking/1/details`, prenos statusa 404, nepoznata putanja (404, ništa nije prosleđeno), `/actuator/gateway/routes` prikazuje 4 rute |
| `GatewayServiceUnavailableTest` | integracioni | 1 | servis ne radi → 500 za manje od 5 s |
| `ApiGatewayApplicationTests` | contextLoads | 1 | aplikacija se podiže |
| **Ukupno** | | **11** | |

## Provera celog sistema preko gateway-a

Pokrenuto je svih 5 servisa (H2 baze) i pravi RabbitMQ, a svi zahtevi su išli samo na port 8080:

| Korak | Rezultat |
|---|---|
| `GET /actuator/gateway/routes` | 4 rute sa adresama 8081–8084 |
| `POST /member`, `POST /training` | 201, 201 |
| `POST /booking` `{"memberId":1,"trainingId":1}` | 201, `CONFIRMED` |
| `GET /booking/1/details` | 200, rezervacija sa članom i treningom (reaktivno) |
| `GET /notification` | 200, „Member 1 booked training 1 (booking 1).“ (stiglo preko RabbitMQ-a) |
| `GET /member/search?membershipType=MONTHLY` | 200, 1 član |
| `GET /member/99` | 404 `Cannot find member with this ID!` |
| `GET /abc` | 404 |
| member-service ugašen, `GET /member/1` | 500 za 0,03 s; `/training/1` i `/notification` i dalje 200 |

## Pokretanje

Testovi (ne zahtevaju druge servise):

```bash
./mvnw clean test
```

Aplikacija:

```bash
./mvnw spring-boot:run
```

Gateway se podiže i bez ostalih servisa, ali za odgovore na rutama oni moraju da rade
(member 8081, training 8082, booking 8083, notification 8084).
