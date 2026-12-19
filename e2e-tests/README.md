# e2e-tests

End-to-end testovi za GymFlow. Proveravaju **ceo pokrenut sistem** spolja, kao pravi korisnik:
šalju HTTP zahteve na api-gateway (`localhost:8080`) i proveravaju odgovore. Ne znaju ništa o kodu servisa.

```
E2E test ──HTTP──► api-gateway :8080 ──► member / training / booking / notification
                                               │            │
                                          PostgreSQL     RabbitMQ ──► Zipkin
```

| | |
|---|---|
| Tehnologije | JUnit 5, REST Assured (HTTP pozivi), Awaitility (čekanje na asinhrone događaje), AssertJ |
| Aplikacioni kod | nema, samo testovi |
| Grana | `feature/e2e-tests` |

## Po čemu se razlikuju od ostalih testova

| | Unit / integracioni testovi servisa | End-to-end testovi |
|---|---|---|
| Šta testiraju | jedan servis | svih 5 servisa zajedno |
| Baza, RabbitMQ, drugi servisi | lažni (H2, mock, WireMock) | pravi |
| Pristup | Java kod ili MockMvc | samo HTTP na gateway |
| Šta otkrivaju | greške u logici servisa | greške u povezivanju: rute, adrese, RabbitMQ, baze, trace-ovi |

## Testovi

| Klasa | Broj | Šta proverava |
|---|---|---|
| `BookingFlowE2eTest` | 2 | ceo tok: član → trening → rezervacija (201) → `/details` (reaktivno) → notifikacija preko RabbitMQ-a → otkazivanje → druga notifikacija; oslobođeno mesto posle otkazivanja može ponovo da se rezerviše |
| `BusinessRulesE2eTest` | 6 | neaktivan član, nepostojeći član, nepostojeći trening, pun termin, dupla rezervacija (sve 400 sa tačnom porukom); odbijene rezervacije **ne prave** notifikacije |
| `GatewayE2eTest` | 9 | svih 5 servisa je `UP`; gateway ima 4 rute i svaka stiže do svog servisa; nepoznata putanja → 404; greška servisa stiže do klijenta |
| `ObservabilityE2eTest` | 2 | `gymflow_booking_events_total` raste posle rezervacije; u Zipkin-u postoji **jedan trace sa svih 5 servisa** za rezervaciju |
| **Ukupno** | **19** | |

Detalji:
- **Jedinstveni podaci:** svaki test pravi svoje podatke (npr. e-mail `e2e-3f9a1c2b@gymflow.test`), pa se testovi mogu pokretati više puta nad istom bazom i ne smetaju jedni drugima.
- **Asinhrono:** notifikacija nastaje preko RabbitMQ-a, pa testovi čekaju najviše 15 s (Awaitility).
- **Provera da nema notifikacije:** nema smisla čekati „da se nešto ne desi“. Zato test posle odbijenih rezervacija napravi jednu uspešnu. Kad njena notifikacija stigne, sve ranije poruke su već obrađene, pa se proverava da postoje notifikacije **samo** za uspešne rezervacije.
- **Zipkin:** ako Zipkin lokalno ne radi, trace test se **preskače** (ne pada). U CI-ju Zipkin uvek radi.

## Pokretanje

### U CI-ju (automatski)

Na svaki push i PR, posle uspešnog build-a svih 5 servisa, job `e2e` podiže ceo sistem kroz
`docker compose up --wait` i izvršava ove testove. Opis je u [docs/ci-pipeline.md](../docs/ci-pipeline.md).

### Lokalno, nad docker compose-om

```bash
docker compose up -d --build --wait
cd e2e-tests
./mvnw clean test
```

Podaci završavaju u bazi u kontejneru, ne u lokalnom PostgreSQL-u.

### Lokalno, nad servisima iz IntelliJ-a

1. Pokreni Docker Desktop, pa `docker start rabbitmq` i `docker start zipkin`.
2. Pokreni svih 5 servisa (npr. u IntelliJ-u).
3. Pokreni testove:
   ```bash
   cd e2e-tests
   ./mvnw clean test
   ```

**Napomena:** testovi upisuju test podatke u baze koje koriste pokrenuti servisi. Ako su servisi povezani
na tvoj lokalni PostgreSQL, tamo će se pojaviti test članovi, treninzi, rezervacije i notifikacije
(postojeći podaci se ne menjaju).

Adrese se mogu promeniti, npr. `./mvnw test -De2e.gateway.url=http://localhost:9080`:

| Podešavanje | Podrazumevano |
|---|---|
| `e2e.gateway.url` | `http://localhost:8080` |
| `e2e.member.url`, `e2e.training.url`, `e2e.booking.url`, `e2e.notification.url` | `http://localhost:8081` … `8084` (health i metrike) |
| `e2e.zipkin.url` | `http://localhost:9411` |

## Plan rada

Rađeno na grani `feature/e2e-tests`, kroz 6 commit-ova. Posle svakog commit-a testovi su pokrenuti nad celim sistemom.

| # | Commit | Šta je urađeno |
|---|---|---|
| 1 | `Add e2e-tests project skeleton` | Maven projekat (`pom.xml`, Maven Wrapper), `E2eTestBase` sa adresama i pomoćnim metodama. |
| 2 | `Add booking flow e2e test` | `BookingFlowE2eTest`. |
| 3 | `Add business rule e2e tests` | `BusinessRulesE2eTest`. |
| 4 | `Add gateway and observability e2e tests` | `GatewayE2eTest`, `ObservabilityE2eTest`. |
| 5 | `Add e2e job to CI pipeline` | Job `e2e` u `.github/workflows/ci.yml`. |
| 6 | `Add e2e-tests documentation` | Ovaj dokument, dopuna `docs/ci-pipeline.md` i glavnog README-a. |

## Provera

| Provera | Rezultat |
|---|---|
| Ceo sistem (5 servisa sa H2 bazama, RabbitMQ, Zipkin) | 19/19 ✅, i pri ponovljenom pokretanju |
| Proba CI-ja: privremeni PostgreSQL 18 u Docker-u, pravi jar-ovi pokrenuti sa `java -jar`, isti koraci kao u CI job-u | 19/19 ✅; podaci upisani u PostgreSQL (npr. 12 članova, 12 notifikacija) |
| notification-service ugašen | 4 testa padaju (tok rezervacije, notifikacije, health, ruta) ✅ testovi otkrivaju kvar |
| Zipkin ugašen | trace test preskočen (Skipped), ostali prolaze ✅ |
