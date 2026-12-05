# member-service

Servis za upravljanje članovima teretane GymFlow.

| | |
|---|---|
| Port | `8081` |
| Baza | PostgreSQL, `memberdb` (testovi koriste H2) |
| Health | `GET /actuator/health` |
| Grana | `feature/member-service` (PR #1) |

## Model `Member`

| Polje | Tip | Opis |
|---|---|---|
| `memberId` | Long | ID, generiše baza (sekvenca `member_seq`) |
| `firstName` | String | ime |
| `lastName` | String | prezime |
| `email` | String | email, mora biti jedinstven |
| `membershipType` | String | tip članarine, npr. `MONTHLY`, `YEARLY` |
| `active` | boolean | da li je članarina aktivna (booking-service dozvoljava rezervaciju samo aktivnim članovima) |

Tabela u bazi: `members`.

## Endpoint-i

| Metoda | Putanja | Uspeh | Greška |
|---|---|---|---|
| GET | `/member` | 200, lista članova | 500 |
| GET | `/member/{memberId}` | 200, član | 404 |
| POST | `/member` | 201, kreiran član | 400 |
| PUT | `/member/{memberId}` | 200, izmenjen član | 400 |
| DELETE | `/member/{memberId}` | 200 | 404 |
| GET | `/member/search?membershipType=` | 200, lista | 500 |

Primer tela za `POST /member`:

```json
{
  "firstName": "Marko",
  "lastName": "Markovic",
  "email": "marko@gmail.com",
  "membershipType": "MONTHLY",
  "active": true
}
```

## Poslovna pravila

| Pravilo | Poruka greške |
|---|---|
| Email je obavezan | `Email is required!` |
| Email mora biti jedinstven (i pri kreiranju i pri izmeni) | `Member with this email already exists!` |
| ID ne sme biti negativan | `Invalid ID!` |
| Član mora postojati (GET, PUT, DELETE) | `Cannot find member with this ID!` |

## Plan rada

Rađeno na grani `feature/member-service`, kroz 6 commit-ova. Posle svakog commit-a pokrenuti su testovi (`./mvnw clean test`).

| # | Commit | Šta je urađeno |
|---|---|---|
| 1 | `Add JPA, PostgreSQL and H2 dependencies to member-service` | Zavisnosti `spring-boot-starter-data-jpa`, `postgresql`, `h2` (test). Podešavanja baze `memberdb` u `application.properties`. `application-test.properties` sa H2 bazom. `contextLoads` test koristi profil `test`. |
| 2 | `Add Member model and repository` | Entitet `Member` i `MemberRepository` sa metodama `findByEmail` i `findByMembershipType`. |
| 3 | `Add MemberService with CRUD logic` | `getAllMembers`, `getMemberById`, `saveMember`, `updateMember`, `deleteMember`, `getMembersByType`. Greške se bacaju kao `Exception` sa porukom. |
| 4 | `Add MemberController REST endpoints` | REST endpoint-i na `/member`. Kontroler vraća `ResponseEntity`, greške hvata sa try/catch. |
| 5 | `Add MemberService unit tests` | 12 unit testova sa Mockito (repository je mock). |
| 6 | `Add repository and integration tests for member-service` | 4 repository testa (`@DataJpaTest`, H2) i 7 integracionih testova (`@SpringBootTest` + MockMvc, H2). |

Stil koda prati referentni projekat: paketi `controllers`, `models`, `repositories`, `services`, bez DTO i exception paketa, `@Autowired` za ubacivanje zavisnosti.

## Testovi

| Klasa | Vrsta | Broj | Šta proverava |
|---|---|---|---|
| `MemberServiceTest` | unit (Mockito) | 12 | logika servisa: dohvatanje, snimanje, duplikat email-a, prazan email, izmena, brisanje, nepostojeći i negativan ID |
| `MemberRepoTest` | repository (H2) | 4 | `findByEmail`, `findByMembershipType`, snimanje |
| `MemberControllerIntegrationTest` | integracioni (MockMvc + H2) | 7 | POST, GET, PUT, DELETE, pretraga, statusi 400 i 404 |
| `MemberServiceApplicationTests` | contextLoads | 1 | aplikacija se podiže |
| **Ukupno** | | **24** | |

## Pokretanje

Testovi (ne zahtevaju PostgreSQL):

```bash
./mvnw clean test
```

Aplikacija (potrebna baza `memberdb` u PostgreSQL-u):

```bash
SPRING_DATASOURCE_PASSWORD=<lozinka> ./mvnw spring-boot:run
```

Lozinka se prosleđuje kroz environment promenljivu `SPRING_DATASOURCE_PASSWORD` i ne čuva se u repozitorijumu.
