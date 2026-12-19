# Docker kontejnerizacija

Svaki od 5 servisa ima svoj `Dockerfile` i `.dockerignore` i pakuje se u zaseban Docker image.

| | |
|---|---|
| Fajlovi | `<servis>/Dockerfile`, `<servis>/.dockerignore` |
| Build image | `maven:3.9.11-eclipse-temurin-17` |
| Runtime image | `eclipse-temurin:17-jre-alpine` |
| Image-i | `gymflow/api-gateway`, `gymflow/member-service`, `gymflow/training-service`, `gymflow/booking-service`, `gymflow/notification-service` |
| Grana | `feature/docker` |

## Pojmovi

| Pojam | Šta je |
|---|---|
| **Dockerfile** | recept po kome se pravi image |
| **Image** | gotov paket koji sadrži operativni sistem, Javu i aplikaciju; ne menja se |
| **Container** | pokrenut image, tj. proces koji radi |
| **.dockerignore** | lista fajlova koji se ne šalju Docker-u pri build-u (kao `.gitignore`) |
| **Tag** | oznaka verzije image-a, npr. `latest` ili `sha-a1461e8` |

## Dockerfile: multi-stage build

Svih 5 Dockerfile-ova su isti, razlikuje se samo port (`8080`–`8084`).

**Faza 1 – build** (`maven:3.9.11-eclipse-temurin-17`)

1. Kopira samo `pom.xml` i skida zavisnosti (`mvn dependency:go-offline`). Taj sloj Docker kešira
   dok se `pom.xml` ne promeni, pa se izmena Java koda ne skida ponovo.
2. Kopira `src` i pravi jar (`mvn package -Dmaven.test.skip=true`). Testovi se ovde preskaču jer ih
   CI `build` job već pokreće pre Docker build-a.
3. Raspakuje jar na slojeve (`java -Djarmode=tools ... extract --layers --launcher`).

**Faza 2 – runtime** (`eclipse-temurin:17-jre-alpine`)

1. Pravi korisnika `spring` bez root prava i folder `logs/` u koji on sme da piše.
2. Kopira samo slojeve iz faze 1. Maven, JDK i izvorni kod ne ulaze u konačni image.
3. `USER spring`: aplikacija ne radi kao root.
4. `JAVA_TOOL_OPTIONS=-XX:MaxRAMPercentage=75`: JVM koristi najviše 75% memorije kontejnera.
5. `EXPOSE`, `HEALTHCHECK` (poziva `/actuator/health`) i `ENTRYPOINT`.

### Zašto slojevi

Jar je raspakovan na 4 sloja, poređana od onog koji se najređe menja:

| Sloj | Sadržaj | Veličina (member-service) |
|---|---|---|
| `dependencies` | Spring, Hibernate, PostgreSQL drajver… | 58.4 MB |
| `spring-boot-loader` | Spring Boot launcher | 692 kB |
| `snapshot-dependencies` | SNAPSHOT zavisnosti | 4.1 kB |
| `application` | naš kod i `application.properties` | 123 kB |

Kada se promeni samo kod, ponovo se pravi samo sloj `application` od oko 100 kB, a ne ceo jar
od oko 60 MB.

### Veličina image-a

| Image | Veličina |
|---|---|
| `maven:3.9.11-eclipse-temurin-17` (build faza) | 760 MB |
| `eclipse-temurin:17-jre-alpine` (osnova runtime faze) | 266 MB |
| `gymflow/api-gateway` | 345 MB |
| `gymflow/member-service` | 377 MB |
| `gymflow/training-service` | 377 MB |
| `gymflow/notification-service` | 381 MB |
| `gymflow/booking-service` | 397 MB |

Veličine su prikazane kao u `docker images`. Da je image napravljen u jednoj fazi od Maven image-a,
bio bi veći od 760 MB i sadržao bi JDK, Maven, `.m2` keš i izvorni kod.

## .dockerignore

Ne šalju se Docker-u: `target/`, `logs/`, `*.log`, Maven wrapper (`mvnw`, `.mvn/`, jer build faza
koristi Maven image), IDE fajlovi (`.idea/`, `*.iml`, `.vscode/`), `.git/`, `README.md` i sami
Docker fajlovi.

Time se build ubrzava, stari `target/` sa lokalnog računara ne može da završi u image-u, a izmena
loga ili README-a ne ruši keš slojeva.

## Environment promenljive

`application.properties` ostaje isti, sa `localhost` vrednostima za pokretanje iz IntelliJ-a. U
kontejneru se vrednosti pregaze env promenljivama. Spring ih sam prevodi, npr. `SPRING_DATASOURCE_URL`
postaje `spring.datasource.url`, pa se Java kod ne menja.

| Env promenljiva | Servisi | Primer vrednosti u kontejneru |
|---|---|---|
| `SPRING_DATASOURCE_URL` | member, training, booking, notification | `jdbc:postgresql://postgres:5432/memberdb` |
| `SPRING_DATASOURCE_USERNAME` | member, training, booking, notification | `postgres` |
| `SPRING_DATASOURCE_PASSWORD` | member, training, booking, notification | prosleđuje se pri pokretanju, nikad u Dockerfile-u |
| `SPRING_RABBITMQ_HOST` | booking, notification | `rabbitmq` |
| `MEMBER_SERVICE_URL` | booking, gateway | `http://gymflow-member:8081` |
| `TRAINING_SERVICE_URL` | booking, gateway | `http://gymflow-training:8082` |
| `BOOKING_SERVICE_URL` | gateway | `http://gymflow-booking:8083` |
| `NOTIFICATION_SERVICE_URL` | gateway | `http://gymflow-notification:8084` |
| `MANAGEMENT_ZIPKIN_TRACING_ENDPOINT` | svi | `http://zipkin:9411/api/v2/spans` |
| `JAVA_TOOL_OPTIONS` | svi | podrazumevano `-XX:MaxRAMPercentage=75` |

Unutar Docker mreže kontejneri se nalaze po **imenu** (`rabbitmq`, `gymflow-member`), ne preko `localhost`.
`localhost` u kontejneru je sam taj kontejner.

## Build i tagovanje

Iz root foldera projekta:

```bash
docker build -t gymflow/member-service:latest -t gymflow/member-service:$(git rev-parse --short HEAD) member-service
```

Svaki image dobija dva taga:

| Tag | Značenje |
|---|---|
| `latest` | poslednja izgrađena verzija |
| `<kratki git hash>` | tačno određena verzija koda, uvek se zna od kog commit-a je image napravljen |

Svih 5 odjednom (Git Bash):

```bash
for s in api-gateway member-service training-service booking-service notification-service; do
  docker build -t gymflow/$s:latest -t gymflow/$s:$(git rev-parse --short HEAD) $s
done
docker images "gymflow/*"
```

## Pokretanje jednog kontejnera ručno

Ceo sistem se pokreće kroz docker compose ([docker-compose.md](docker-compose.md)). Ručno pokretanje je
korisno za razumevanje i za proveru jednog image-a. Primer za jedan servis. Pre pokretanja mora postojati Docker mreža i PostgreSQL u njoj:

```bash
docker network create gymflow-net
docker run -d --name gymflow-member --network gymflow-net -p 8081:8081 \
  -e SPRING_DATASOURCE_URL=jdbc:postgresql://postgres:5432/memberdb \
  -e SPRING_DATASOURCE_USERNAME=postgres \
  -e SPRING_DATASOURCE_PASSWORD=<lozinka> \
  gymflow/member-service:latest
```

`-p 8081:8081` otvara port kontejnera na računaru, pa servis odgovara na `http://localhost:8081`.
Ručno povezivanje svih 5 servisa je naporno. To radi `docker-compose.yml` jednom komandom
(`docker compose up -d`).

Korisne komande:

| Komanda | Šta radi |
|---|---|
| `docker ps` | pokrenuti kontejneri i njihov health status |
| `docker logs -f gymflow-member` | logovi servisa |
| `docker exec -it gymflow-member sh` | terminal unutar kontejnera |
| `docker history gymflow/member-service` | slojevi image-a i njihove veličine |
| `docker rm -f gymflow-member` | zaustavlja i briše kontejner (image ostaje) |

Sve ovo se vidi i u Docker Desktop-u, u tabovima **Images** i **Containers**.

## CI: job `docker`

U `.github/workflows/ci.yml` job `docker` za svaki servis (matrix) gradi image na svaki push,
posle uspešnog `build` job-a. Radi paralelno sa `e2e` job-om.

| # | Korak | Opis |
|---|---|---|
| 1 | Checkout repository | preuzimanje koda |
| 2 | Set up Docker Buildx | Docker builder koji podržava keš |
| 3 | Generate image tags | `docker/metadata-action`: tagovi `latest` i `sha-<kratki hash>` |
| 4 | Build image | `docker/build-push-action` sa `push: false`, slojevi se keširaju u GitHub Actions kešu |
| 5 | Check image | prikazuje image i proverava da kontejner ne radi kao root |

Image-i se ne objavljuju na Docker Hub. Specifikacija to ne traži kada je sistem lokalno kontejnerizovan,
a ovako nisu potrebni ni tajni pristupni podaci (secrets).

## Lokalna provera

| Provera | Rezultat |
|---|---|
| `docker build` svih 5 servisa | uspešno, prvi build oko 1 min po servisu, ponovni iz keša nekoliko sekundi |
| Ceo sistem u kontejnerima (privremeni PostgreSQL 18 kontejner, RabbitMQ, Zipkin, 5 servisa u zajedničkoj mreži, konfiguracija samo kroz env promenljive) | svih 5 servisa `healthy` |
| e2e testovi (`e2e-tests`) nad kontejnerima | 19/19 |
| Podaci u bazi iz kontejnera | upisani u `memberdb`, `bookingdb`, `notificationdb` |
| `whoami` u svakom kontejneru | `spring` (nije root) |
| Unit testovi (Java kod nije menjan) | 146/146 |
| Workflow fajl | proveren alatom actionlint |

## Plan rada

| # | Commit | Šta je urađeno |
|---|---|---|
| 1 | `Add Dockerfile and .dockerignore for member-service` | multi-stage Dockerfile i `.dockerignore`, provera sa PostgreSQL kontejnerom |
| 2 | `Use LF line endings for Docker files` | `.gitattributes` pravilo da Docker fajlovi uvek imaju Linux završetke redova |
| 3 | `Add Dockerfile and .dockerignore for training-service` | isto za training-service |
| 4 | `Add Dockerfile and .dockerignore for booking-service` | isto za booking-service |
| 5 | `Add Dockerfile and .dockerignore for notification-service` | isto za notification-service |
| 6 | `Add Dockerfile and .dockerignore for api-gateway` | isto za api-gateway |
| 7 | `Add Docker image build job to CI pipeline` | job `docker` u CI-ju |
| 8 | `Add Docker documentation` | ovaj dokument, dopune README-a i `docs/ci-pipeline.md` |

## Sledeći korak

Orkestracija celog sistema: [docker-compose.md](docker-compose.md).
