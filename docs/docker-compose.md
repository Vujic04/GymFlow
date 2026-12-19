# Docker Compose orkestracija

Ceo GymFlow sistem (5 servisa, PostgreSQL, RabbitMQ i Zipkin) pokreće se jednom komandom iz
`docker-compose.yml` u root-u projekta.

| | |
|---|---|
| Fajlovi | `docker-compose.yml`, `docker/postgres/init-databases.sql`, `.env.example` |
| Projekat | `gymflow` (grupa u Docker Desktop-u, prefiks imena kontejnera i volume-a) |
| Mreža | `gymflow-network` |
| Volume | `gymflow_postgres-data` |
| Grana | `feature/docker-compose` |

## Brzi start

```bash
docker compose up -d          # pokreni sve (image-i se prave ako ne postoje)
docker compose ps             # status svih kontejnera
docker compose down           # zaustavi i obriši kontejnere (podaci baze ostaju)
```

Prvo pokretanje traje nekoliko minuta jer se prave image-i. Svako sledeće traje oko minut, a koliko
traje zavisi od toga koliko brzo se servisi upale.

Ako rade samostalni kontejneri `rabbitmq` i `zipkin` (od ranije, za rad iz IntelliJ-a), prvo ih zaustavi
jer koriste iste portove:

```bash
docker stop rabbitmq zipkin
```

## Servisi i portovi

| Servis (compose) | Image | Port na računaru | Zavisi od (mora biti `healthy`) |
|---|---|---|---|
| `postgres` | `postgres:18` | **5433** | – |
| `rabbitmq` | `rabbitmq:4-management` | 5672, 15672 (UI) | – |
| `zipkin` | `openzipkin/zipkin` | 9411 | – |
| `member-service` | `gymflow/member-service:latest` | 8081 | postgres, zipkin |
| `training-service` | `gymflow/training-service:latest` | 8082 | postgres, zipkin |
| `booking-service` | `gymflow/booking-service:latest` | 8083 | postgres, rabbitmq, member-service, training-service |
| `notification-service` | `gymflow/notification-service:latest` | 8084 | postgres, rabbitmq, zipkin |
| `api-gateway` | `gymflow/api-gateway:latest` | 8080 | svih 4 servisa |

PostgreSQL je na računaru na portu **5433**, da se ne sudari sa lokalnim PostgreSQL-om na 5432.
U pgAdmin-u: host `localhost`, port `5433`, korisnik `postgres`, lozinka `postgres` (ili iz `.env`).

## Mreža

Svi kontejneri su u mreži `gymflow-network`. Unutar nje se nalaze po **imenu servisa**:
`jdbc:postgresql://postgres:5432/memberdb`, `http://member-service:8081`, `rabbitmq`, `zipkin`.
`localhost` unutar kontejnera je sam taj kontejner, zato se ne koristi.

## Environment varijable

Svaki servis dobija iste env promenljive koje su ranije zadavane ručno sa `docker run -e`
(spisak i značenje u [docker.md](docker.md#environment-promenljive)). Sada su upisane u
`docker-compose.yml`, u delu `environment:`.

Lozinka i korisnik baze se ne pišu direktno:

```yaml
POSTGRES_PASSWORD: ${POSTGRES_PASSWORD:-postgres}
```

`${POSTGRES_PASSWORD:-postgres}` znači: uzmi vrednost iz fajla `.env` ili iz okruženja, a ako je nema, koristi `postgres`.

| Fajl | U git-u | Namena |
|---|---|---|
| `.env.example` | da | primer sa podrazumevanim vrednostima |
| `.env` | **ne** (`.gitignore`) | prave vrednosti; `docker compose` ga čita automatski |

Ako hoćeš drugu lozinku: kopiraj `.env.example` u `.env`, promeni vrednost i uradi `docker compose down -v`
pa `up -d`. Lozinka se postavlja samo pri prvom pravljenju baze.

## Healthcheck i redosled pokretanja

| Kontejner | Healthcheck |
|---|---|
| postgres | `pg_isready`: baza prima konekcije |
| rabbitmq | `rabbitmq-diagnostics -q ping` |
| zipkin | `docker-healthcheck` (skripta iz zipkin image-a) |
| 5 servisa | `HEALTHCHECK` iz Dockerfile-a: `GET /actuator/health` vraća 200 (uključuje i proveru baze i RabbitMQ-a) |

`depends_on` sa `condition: service_healthy` znači da se kontejner pravi tek kada su njegove zavisnosti
`healthy`. Redosled je zato uvek isti:

```
postgres, rabbitmq, zipkin
        └─► member-service, training-service, notification-service
                    └─► booking-service
                                └─► api-gateway
```

Servisi imaju `restart: unless-stopped`: ako se sruše, Docker ih ponovo pokreće, osim ako ih ti ne zaustaviš.

## Volume i perzistencija baze

```yaml
volumes:
  - ./docker/postgres/init-databases.sql:/docker-entrypoint-initdb.d/init-databases.sql:ro
  - postgres-data:/var/lib/postgresql
```

- **`postgres-data`** je imenovani volume. Fajlovi baze se čuvaju van kontejnera, pa preživljavaju
  brisanje kontejnera. U Docker Desktop-u je pod **Volumes** kao `gymflow_postgres-data`.
- **`init-databases.sql`** pravi `memberdb`, `trainingdb`, `bookingdb` i `notificationdb`. Postgres image
  izvršava skripte iz `/docker-entrypoint-initdb.d` **samo kada je volume prazan**, tj. pri prvom pokretanju.
  Tabele pravi Hibernate pri paljenju servisa.

| Komanda | Kontejneri | Podaci baze | Init skripta pri sledećem `up` |
|---|---|---|---|
| `docker compose stop` | zaustavljeni, ostaju | ostaju | ne |
| `docker compose down` | obrisani | **ostaju** (volume) | ne |
| `docker compose down -v` | obrisani | **obrisani** (briše i volume) | da |

## Korisne komande

| Komanda | Šta radi |
|---|---|
| `docker compose up -d` | pokreće sve u pozadini |
| `docker compose up -d --build` | ponovo pravi image-e (posle izmene koda), pa pokreće |
| `docker compose up -d rabbitmq zipkin` | pokreće samo navedene, npr. infrastrukturu za rad iz IntelliJ-a |
| `docker compose ps` | status i health svih kontejnera |
| `docker compose logs -f booking-service` | logovi jednog servisa uživo |
| `docker compose restart member-service` | restart jednog servisa |
| `docker compose exec postgres psql -U postgres -d memberdb` | SQL konzola u bazi |
| `docker compose config` | proverava fajl i prikazuje konačnu konfiguraciju |
| `docker compose down` / `down -v` | gašenje (sa `-v` i brisanje baze) |

## Rad iz IntelliJ-a

Compose ne menja `application.properties`. Servisi pokrenuti iz IntelliJ-a i dalje koriste lokalni
PostgreSQL na 5432 i `localhost` adrese. Za RabbitMQ i Zipkin može se koristiti compose:

```bash
docker compose up -d rabbitmq zipkin
```

Servisi iz IntelliJ-a i servisi iz compose-a ne mogu raditi istovremeno jer koriste iste portove (8080–8084).

## CI

Job `e2e` u `.github/workflows/ci.yml` pokreće sistem kroz compose:

```bash
docker compose up -d --build --wait --wait-timeout 300
```

`--wait` čeka da svi kontejneri budu `healthy`. Posle toga se pokreću e2e testovi, logovi svih
kontejnera se čuvaju kao artefakt `service-logs-e2e`, a sistem se gasi sa `docker compose down -v`.
CI tako testira iste image-e i istu konfiguraciju koji se koriste lokalno. Detalji su u [ci-pipeline.md](ci-pipeline.md).

## Lokalna provera

| Provera | Rezultat |
|---|---|
| `docker compose config` | ispravan |
| `docker compose up -d --build --wait` | svih 8 kontejnera `healthy`, oko 70 s |
| Redosled pokretanja | booking tek posle member/training, gateway poslednji |
| Init skripta | log `running /docker-entrypoint-initdb.d/init-databases.sql`, 4 baze napravljene |
| e2e testovi nad compose-om | 19/19 |
| `down` pa `up` | 12 članova pre i posle, init skripta se nije ponovo izvršila |
| `down -v` pa `up` | 0 članova, init skripta se ponovo izvršila |
| Koraci CI job-a lokalno, od praznog stanja | `up --wait` uspešan, e2e 19/19 |
| Unit testovi | 146/146 (Java kod nije menjan) |
| Workflow fajl | proveren alatom actionlint |

## Plan rada

| # | Commit | Šta je urađeno |
|---|---|---|
| 1 | `Add PostgreSQL init script and env example` | `docker/postgres/init-databases.sql` i `.env.example` |
| 2 | `Add infrastructure services to docker-compose` | postgres, rabbitmq, zipkin, mreža, volume, healthcheck-ovi |
| 3 | `Add application services to docker-compose` | 5 servisa sa build-om, env promenljivama, `depends_on` i portovima |
| 4 | `Run e2e tests against docker compose in CI` | e2e job pokreće sistem kroz compose umesto `java -jar` |
| 5 | `Add docker-compose documentation` | ovaj dokument i dopune README-a, `docs/docker.md`, `docs/ci-pipeline.md`, `e2e-tests/README.md` |
