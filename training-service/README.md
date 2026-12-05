# training-service

Servis za upravljanje terminima treninga u teretani GymFlow. Jedan zapis je jedan konkretan termin
(npr. „Yoga, vodi Jovana, 1.12. u 18:00, 15 mesta“), a ne samo vrsta treninga.

| | |
|---|---|
| Port | `8082` |
| Baza | PostgreSQL, `trainingdb` (testovi koriste H2) |
| Health | `GET /actuator/health` |
| Grana | `feature/training-service` (PR #3) |

## Model `Training`

| Polje | Tip | Opis |
|---|---|---|
| `trainingId` | Long | ID, generiše baza (sekvenca `training_seq`) |
| `name` | String | naziv treninga, npr. `Yoga` |
| `trainerName` | String | ime trenera |
| `startTime` | LocalDateTime | početak termina, format `2026-12-01T18:00:00` |
| `capacity` | int | broj mesta (booking-service odbija rezervaciju kada je termin popunjen) |

Tabela u bazi: `trainings`.

## Endpoint-i

| Metoda | Putanja | Uspeh | Greška |
|---|---|---|---|
| GET | `/training` | 200, lista termina | 500 |
| GET | `/training/{trainingId}` | 200, termin | 404 |
| POST | `/training` | 201, kreiran termin | 400 |
| PUT | `/training/{trainingId}` | 200, izmenjen termin | 400 |
| DELETE | `/training/{trainingId}` | 200 | 404 |
| GET | `/training/search?trainerName=` | 200, lista (pretraga po delu imena, bez obzira na velika i mala slova) | 500 |

Primer tela za `POST /training`:

```json
{
  "name": "Yoga",
  "trainerName": "Jovana Petrovic",
  "startTime": "2026-12-01T18:00:00",
  "capacity": 15
}
```

## Poslovna pravila

| Pravilo | Poruka greške |
|---|---|
| Naziv je obavezan (kreiranje i izmena) | `Training name is required!` |
| Kapacitet mora biti veći od 0 (kreiranje i izmena) | `Capacity must be greater than 0!` |
| ID ne sme biti negativan | `Invalid ID!` |
| Termin mora postojati (GET, PUT, DELETE) | `Cannot find training with this ID!` |

## Plan rada

Rađeno na grani `feature/training-service`, kroz 6 commit-ova, po istom obrascu kao member-service.
Posle svakog commit-a pokrenuti su testovi (`./mvnw clean test`).

| # | Commit | Šta je urađeno |
|---|---|---|
| 1 | `Add JPA, PostgreSQL and H2 dependencies to training-service` | Zavisnosti `spring-boot-starter-data-jpa`, `postgresql`, `h2` (test). Podešavanja baze `trainingdb`. `application-test.properties` sa H2 bazom. `contextLoads` test koristi profil `test`. |
| 2 | `Add Training model and repository` | Entitet `Training` i `TrainingRepository` sa metodom `findByTrainerNameContainingIgnoreCase`. |
| 3 | `Add TrainingService with CRUD logic` | `getAllTrainings`, `getTrainingById`, `saveTraining`, `updateTraining`, `deleteTraining`, `searchTrainingsByTrainer` i validacija naziva i kapaciteta. |
| 4 | `Add TrainingController REST endpoints` | REST endpoint-i na `/training`. Kontroler vraća `ResponseEntity`, greške hvata sa try/catch. |
| 5 | `Add TrainingService unit tests` | 12 unit testova sa Mockito (repository je mock). |
| 6 | `Add repository and integration tests for training-service` | 3 repository testa (`@DataJpaTest`, H2) i 7 integracionih testova (`@SpringBootTest` + MockMvc, H2). |

## Testovi

| Klasa | Vrsta | Broj | Šta proverava |
|---|---|---|---|
| `TrainingServiceTest` | unit (Mockito) | 12 | logika servisa: dohvatanje, snimanje, prazan naziv, kapacitet 0, izmena, brisanje, nepostojeći i negativan ID, pretraga |
| `TrainingRepoTest` | repository (H2) | 3 | pretraga po treneru, snimanje i čitanje `startTime` |
| `TrainingControllerIntegrationTest` | integracioni (MockMvc + H2) | 7 | POST, GET, PUT, DELETE, pretraga, statusi 400 i 404 |
| `TrainingServiceApplicationTests` | contextLoads | 1 | aplikacija se podiže |
| **Ukupno** | | **23** | |

## Pokretanje

Testovi (ne zahtevaju PostgreSQL):

```bash
./mvnw clean test
```

Aplikacija (potrebna baza `trainingdb` u PostgreSQL-u):

```bash
SPRING_DATASOURCE_PASSWORD=<lozinka> ./mvnw spring-boot:run
```

Lozinka se prosleđuje kroz environment promenljivu `SPRING_DATASOURCE_PASSWORD` i ne čuva se u repozitorijumu.
