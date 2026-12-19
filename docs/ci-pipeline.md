# CI pipeline

Continuous Integration za GymFlow, realizovan kroz GitHub Actions.

| | |
|---|---|
| Fajl | `.github/workflows/ci.yml` |
| Alat | GitHub Actions |
| Grane | `feature/ci-pipeline` (PR #2), `feature/e2e-tests` (job `e2e`), `feature/docker` (job `docker`) |

## Kada se pokreće

| Događaj | Grane |
|---|---|
| `push` | sve grane |
| `pull_request` | ka `main` |

Na grani koja ima otvoren PR pipeline se pokreće dva puta (jednom zbog push-a, jednom zbog PR-a), što je očekivano.

## Šta radi

Pipeline koristi **matrix**: za svaki od 5 servisa paralelno se pokreće poseban job
(`api-gateway`, `member-service`, `training-service`, `booking-service`, `notification-service`).
Podešeno je `fail-fast: false`, pa pad jednog servisa ne prekida ostale.

Koraci u svakom job-u:

| # | Korak | Opis |
|---|---|---|
| 1 | Checkout repository | preuzimanje koda (`actions/checkout@v5`) |
| 2 | Set up JDK 17 | Temurin 17 i keš Maven zavisnosti (`actions/setup-java@v5`) |
| 3 | Build and test with Maven | `./mvnw -B package`: kompajliranje, pokretanje svih testova, pravljenje `.jar` fajla |
| 4 | Upload test reports | `target/surefire-reports/` kao artefakt `test-reports-<servis>`, čuva se i kada testovi padnu |
| 5 | Upload jar | `target/*.jar` kao artefakt `jar-<servis>` |

Ako bilo koji test padne, job je neuspešan i PR prikazuje crvenu proveru.

## Job `e2e`: end-to-end testovi

Pokreće se **tek kada svih 5 build job-ova prođe** (`needs: build`) i testira ceo sistem zajedno
(vidi [e2e-tests/README.md](../e2e-tests/README.md)).

```
build (5 servisa paralelno) ──► e2e
```

PostgreSQL, RabbitMQ i Zipkin se podižu kao **service containers** na GitHub-ovoj mašini i brišu se
posle job-a. Lozinka baze je `postgres` (ista kao podrazumevana u `application.properties`), pa nikakva
prava lozinka nije potrebna.

| Kontejner | Image | Port |
|---|---|---|
| PostgreSQL | `postgres:18` | 5432 |
| RabbitMQ | `rabbitmq:4-management` | 5672 |
| Zipkin | `openzipkin/zipkin` | 9411 |

| # | Korak | Opis |
|---|---|---|
| 1 | Checkout repository | preuzimanje koda |
| 2 | Set up JDK 17 | Temurin 17 i keš Maven zavisnosti |
| 3 | Download service jars | preuzima artefakte `jar-*` koje je napravio build job, tj. testiraju se **isti** jar-ovi |
| 4 | Create databases | `memberdb`, `trainingdb`, `bookingdb`, `notificationdb` |
| 5 | Start services | svih 5 servisa sa `java -jar` u pozadini, konzola u `logs/` |
| 6 | Wait for services | čeka da `/actuator/health` svakog servisa odgovori (najviše 2 min po servisu) |
| 7 | Run e2e tests | `./mvnw -B test` u `e2e-tests` |
| 8 | Upload e2e test reports | artefakt `test-reports-e2e` |
| 9 | Upload service logs | artefakt `service-logs-e2e` (konzola i JSON logovi servisa), koristan kada test padne |

Job je pre prvog push-a lokalno isproban sa istim koracima: privremeni PostgreSQL 18 u Docker-u,
pravi jar-ovi i `java -jar`, rezultat 19/19.

## Job `docker`: Docker image-i

Pokreće se posle `build` job-a (`needs: build`), paralelno sa `e2e` job-om, kao matrix od 5 servisa.
Gradi Docker image svakog servisa iz njegovog `Dockerfile`-a i taguje ga sa `latest` i `sha-<kratki hash>`.
Image se ne objavljuje (`push: false`), a slojevi se keširaju u GitHub Actions kešu, pa je ponovni build brz.
Na kraju se proverava da kontejner ne radi kao root.

Detalji: [docs/docker.md](docker.md).

```
build (5x) ──┬──> e2e
             └──> docker (5x)
```

## Plan rada

Rađeno na grani `feature/ci-pipeline`, kroz 3 commit-a. Pre commit-a je za svih 5 servisa lokalno pokrenuta
ista komanda kao u CI (`./mvnw -B package`) i proverena je YAML sintaksa workflow fajla.

| # | Commit | Šta je urađeno |
|---|---|---|
| 1 | `Add CI workflow for building and testing all services` | Workflow sa okidačima, matrix strategijom i koracima 1–3. |
| 2 | `Upload test reports and jar artifacts in CI` | Koraci 4 i 5 (build artefakti). |
| 3 | `Add CI status badge to README` | CI badge i kratak opis pipeline-a u glavnom README-u. |

CI je uveden odmah posle prvog servisa, da bi svaki naredni pull request automatski prolazio build i testove.

## Razlike u odnosu na referentni projekat

| | Referentni projekat | GymFlow | Razlog |
|---|---|---|---|
| Okidač | push i PR samo na `main` | push na sve grane, PR na `main` | specifikacija traži pokretanje na svaki push |
| Projekti | jedan | matrix od 5 servisa | mikroservisna arhitektura |
| Maven | `mvn` | `./mvnw` | ista verzija Maven-a svuda |
| Artefakti | test izveštaji | test izveštaji i `.jar` | specifikacija traži build artefakte |
| Verzije akcija | `@v4` | `@v5` | v4 koristi Node 20, koji GitHub ukida |

## Planirana proširenja

| Šta | Kontrolna tačka |
|---|---|
| e2e job nad sistemom pokrenutim kroz docker compose umesto `java -jar` | KT6 |
| Pokretanje sistema kroz docker compose | KT6 |
| Statička analiza koda | KT7 |
