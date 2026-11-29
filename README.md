# GymFlow

Mikroservisna aplikacija za upravljanje teretanom (članovi, treninzi, rezervacije i notifikacije),
razvijena kao DevOps projekat.

## Tehnologije

- Java 17, Spring Boot 3.5, Maven
- PostgreSQL
- RabbitMQ
- GitHub Actions

## Servisi

| Servis               | Port | Opis                                                   |
|----------------------|------|--------------------------------------------------------|
| api-gateway          | 8080 | Ulazna tačka, prosleđuje zahteve ka servisima          |
| member-service       | 8081 | Članovi teretane                                       |
| training-service     | 8082 | Treninzi i termini                                     |
| booking-service      | 8083 | Rezervacije treninga (REST, reaktivno, RabbitMQ)       |
| notification-service | 8084 | Notifikacije, prima poruke sa RabbitMQ-a               |

## Pokretanje testova

Svaki servis je zaseban Maven projekat:

```bash
cd member-service
./mvnw clean test
```

## Health endpoint

Svaki servis izlaže `GET /actuator/health`.

## Git workflow

- `main` sadrži samo stabilan kod.
- Svaka funkcionalnost se razvija na zasebnoj `feature/*` grani i u `main` ulazi kroz pull request.
