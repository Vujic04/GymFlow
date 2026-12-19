# GymFlow

[![CI](https://github.com/Vujic04/GymFlow/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/Vujic04/GymFlow/actions/workflows/ci.yml)

Mikroservisna aplikacija za upravljanje teretanom (članovi, treninzi, rezervacije i notifikacije),
razvijena kao DevOps projekat.

## Tehnologije

- Java 17, Spring Boot 3.5, Maven
- PostgreSQL
- RabbitMQ
- Micrometer (metrike u Prometheus formatu), Zipkin (trace-ovi)
- Docker
- GitHub Actions

## Servisi

| Servis               | Port | Opis                                                   |
|----------------------|------|--------------------------------------------------------|
| api-gateway          | 8080 | Ulazna tačka, prosleđuje zahteve ka servisima          |
| member-service       | 8081 | Članovi teretane                                       |
| training-service     | 8082 | Treninzi i termini                                     |
| booking-service      | 8083 | Rezervacije treninga (REST, reaktivno, RabbitMQ)       |
| notification-service | 8084 | Notifikacije, prima poruke sa RabbitMQ-a               |

## Dokumentacija

- [api-gateway](api-gateway/README.md)
- [member-service](member-service/README.md)
- [training-service](training-service/README.md)
- [booking-service](booking-service/README.md)
- [notification-service](notification-service/README.md)
- [e2e-tests](e2e-tests/README.md)
- [CI pipeline](docs/ci-pipeline.md)
- [Observability: logovi, metrike i trace-ovi](docs/observability.md)
- [Docker kontejnerizacija](docs/docker.md)
- [Docker Compose orkestracija](docs/docker-compose.md)

## Pokretanje testova

Svaki servis je zaseban Maven projekat:

```bash
cd member-service
./mvnw clean test
```

End-to-end testovi (`e2e-tests/`) testiraju ceo sistem preko gateway-a, pa zahtevaju pokrenutih
svih 5 servisa, RabbitMQ i Zipkin:

```bash
cd e2e-tests
./mvnw clean test
```

## CI pipeline

GitHub Actions workflow (`.github/workflows/ci.yml`) se pokreće na svaki push i na svaki pull request ka `main`.
Za svaki servis paralelno:

1. build aplikacije (`./mvnw -B package`),
2. izvršavanje svih testova,
3. čuvanje test izveštaja i `.jar` fajla kao build artefakata.

Kada svih 5 build-ova prođe, job `e2e` podiže ceo sistem kroz `docker compose` i izvršava
end-to-end testove nad njim.

Isto posle build-ova, job `docker` gradi Docker image svakog servisa (tagovi `latest` i `sha-<hash>`).

## Docker

Svaki servis ima multi-stage `Dockerfile` i `.dockerignore`. Build image-a iz root foldera:

```bash
docker build -t gymflow/member-service:latest member-service
```

Adrese baze, RabbitMQ-a, Zipkin-a i drugih servisa zadaju se env promenljivama pri pokretanju kontejnera.
Detalji: [docs/docker.md](docs/docker.md).

## Pokretanje celog sistema (Docker Compose)

```bash
docker compose up -d      # PostgreSQL, RabbitMQ, Zipkin i 5 servisa
docker compose ps         # svi treba da budu healthy
docker compose down       # gašenje (podaci baze ostaju u volume-u)
```

Gateway je na `http://localhost:8080`, RabbitMQ UI na `http://localhost:15672`, Zipkin na `http://localhost:9411`,
a PostgreSQL na portu `5433`. Detalji: [docs/docker-compose.md](docs/docker-compose.md).

## Health endpoint

Svaki servis izlaže `GET /actuator/health`.

## Git workflow

- `main` sadrži samo stabilan kod.
- Svaka funkcionalnost se razvija na zasebnoj `feature/*` grani i u `main` ulazi kroz pull request.
