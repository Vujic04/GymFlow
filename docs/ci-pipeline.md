# CI pipeline

Continuous Integration za GymFlow, realizovan kroz GitHub Actions.

| | |
|---|---|
| Fajl | `.github/workflows/ci.yml` |
| Alat | GitHub Actions |
| Grana | `feature/ci-pipeline` (PR #2) |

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
| Docker build svakog servisa | KT5 |
| Pokretanje sistema kroz docker compose | KT6 |
| Statička analiza koda | KT7 |
