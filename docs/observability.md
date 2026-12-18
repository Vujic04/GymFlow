# Observability: logovi, metrike i trace-ovi

Svih 5 servisa (api-gateway, member-, training-, booking- i notification-service) šalje
logove, metrike i trace-ove. Ova grana pravi **izvor podataka**. Prometheus server i Grafana
dashboard-i (latency, throughput, error rate) dodaju se kasnije, u okviru monitoringa.

| | Pitanje na koje odgovara | Gde se vidi |
|---|---|---|
| **Logovi** | Šta se tačno desilo? | konzola i `logs/<servis>.log` (JSON) |
| **Metrike** | Koliko i koliko brzo? | `GET /actuator/prometheus` na svakom servisu |
| **Trace-ovi** | Kuda je zahtev prošao i gde je izgubljeno vreme? | Zipkin UI, http://localhost:9411 |

Grana: `feature/observability`.

## Metrike

Zavisnost `micrometer-registry-prometheus`. Svaki servis izlaže metrike na `GET /actuator/prometheus`
u formatu koji čita Prometheus.

Spring sam meri svaki HTTP zahtev (`http_server_requests_seconds`), uz oznake `method`, `uri`, `status`
i `outcome`. Iz toga se dobija ono što traži monitoring:

| Pokazatelj | Metrika |
|---|---|
| **Throughput** (zahtevi u sekundi) | `http_server_requests_seconds_count` |
| **Latency** (prosek, p95) | `http_server_requests_seconds_sum` / `_count`, histogram `http_server_requests_seconds_bucket` |
| **Error rate** | `http_server_requests_seconds_count` sa `status="4xx/5xx"` (`outcome="CLIENT_ERROR"` / `"SERVER_ERROR"`) |

Pored toga, Spring meri i JVM (memorija, niti, GC), konekcije ka bazi (Hikari) i RabbitMQ.

Podešavanja (u `application.properties` svakog servisa):

```properties
management.endpoints.web.exposure.include=health,prometheus
management.metrics.tags.application=${spring.application.name}
management.metrics.distribution.percentiles-histogram.http.server.requests=true
```

`application` oznaka razlikuje servise na zajedničkom grafikonu, npr. `application="booking-service"`.

### Sopstvene metrike

| Metrika | Servis | Oznake | Značenje |
|---|---|---|---|
| `gymflow_booking_events_total` | booking-service | `event` (`BOOKING_CREATED` / `BOOKING_CANCELLED`), `result` (`sent` / `failed`) | poruke poslate na RabbitMQ; `failed` raste kada RabbitMQ ne radi |
| `gymflow_notifications_total` | notification-service | `event`, `result` (`created` / `rejected`) | napravljene notifikacije i odbačene neispravne poruke |

Primer:

```
gymflow_booking_events_total{application="booking-service",event="BOOKING_CREATED",result="sent"} 1.0
gymflow_notifications_total{application="notification-service",event="BOOKING_CREATED",result="created"} 1.0
```

## Trace-ovi

Zavisnosti `micrometer-tracing-bridge-brave` i `zipkin-reporter-brave`. Svaki servis šalje
podatke o svom delu posla (span) na Zipkin. Svi delovi jednog zahteva imaju isti **trace ID**.

```properties
management.tracing.sampling.probability=1.0
management.zipkin.tracing.endpoint=http://localhost:9411/api/v2/spans
```

Šalje se 100% zahteva (Spring podrazumevano šalje 10%). Adresa Zipkin-a se za Docker menja kroz
env var `MANAGEMENT_ZIPKIN_TRACING_ENDPOINT`.

### Kako trace ID prelazi iz servisa u servis

| Veza | Kako se prenosi |
|---|---|
| klijent → api-gateway → servis | Spring Cloud Gateway automatski dodaje trace zaglavlje |
| booking → member / training (REST) | `RestTemplate` napravljen preko `RestTemplateBuilder`-a (a ne `new RestTemplate()`) |
| booking → member / training (reaktivno) | `WebClient` iz Spring-ovog `WebClient.Builder`-a i `spring.reactor.context-propagation=auto` |
| booking → RabbitMQ → notification | `spring.rabbitmq.template.observation-enabled=true` (slanje) i `spring.rabbitmq.listener.simple.observation-enabled=true` (prijem); trace ID putuje u zaglavlju poruke |

### Zipkin

```bash
docker run -d --name zipkin -p 9411:9411 openzipkin/zipkin   # prvi put
docker start zipkin                                         # kasnije
```

UI: http://localhost:9411 → *Run Query*, zatim klik na trace. Zipkin čuva podatke u memoriji, pa se
posle restarta kontejnera brišu. Ako Zipkin ne radi, servisi rade normalno, samo se trace-ovi ne čuvaju.

## Logovi

- **Konzola:** čitljiv format kao i ranije, a svaki red sadrži `[traceId-spanId]`:
  ```
  INFO ... [booking-service] [nio-8083-exec-7] [6b2540310eed989125f968c66fac9949-63a4aef83a6a8ab8] c.g.b.services.BookingService : Created booking 1 for member 1 and training 1
  ```
- **Fajl `logs/<servis>.log`:** JSON format ECS (Elastic Common Schema), jedan red = jedan događaj, sa poljima
  `traceId` i `spanId`. Takav format direktno čitaju alati za skupljanje logova (Loki, ELK). Folder `logs/` je u `.gitignore`.
  ```json
  {"@timestamp":"...","log":{"level":"INFO","logger":"com.gymflow.booking_service.services.BookingService"},
   "service":{"name":"booking-service"},"message":"Created booking 1 for member 1 and training 1",
   "traceId":"6b2540310eed989125f968c66fac9949","spanId":"63a4aef83a6a8ab8","ecs":{"version":"8.11"}}
  ```

```properties
logging.file.name=logs/${spring.application.name}.log
logging.structured.format.file=ecs
```

Logovi u servisima:

| Servis | INFO | WARN / ERROR |
|---|---|---|
| member-, training-service | kreiranje, izmena, brisanje | odbijen POST / PUT / DELETE (npr. `Cannot create member: Email is required!`) |
| booking-service | kreiranje, otkazivanje, brisanje rezervacije; poslata poruka | odbijena rezervacija (npr. `Cannot create booking: Training is full!`); neuspelo slanje na RabbitMQ |
| notification-service | primljena poruka, napravljena notifikacija | odbačena neispravna poruka |

U logovima se ne beleže lični podaci (npr. e-mail), samo ID-jevi.

## Plan rada

Rađeno na grani `feature/observability`, kroz 8 commit-ova. Posle svakog commit-a pokrenuti su testovi svih 5 servisa.

| # | Commit | Šta je urađeno |
|---|---|---|
| 1 | `Add Prometheus metrics endpoint to all services` | `micrometer-registry-prometheus`, `/actuator/prometheus`, oznaka `application`, histogram trajanja zahteva. |
| 2 | `Add Zipkin tracing to all services` | `micrometer-tracing-bridge-brave`, `zipkin-reporter-brave`, 100% trace-ova, adresa Zipkin-a. |
| 3 | `Propagate traces through RestTemplate, WebClient and RabbitMQ` | `RestTemplate` preko `RestTemplateBuilder`-a, reaktivni prenos konteksta, observation za RabbitMQ slanje i prijem. |
| 4 | `Add JSON log files with trace IDs` | `logs/<servis>.log` u ECS JSON formatu. |
| 5 | `Add logs for important operations in member, training and booking services` | INFO u servisima, WARN u kontrolerima za odbijene zahteve. |
| 6 | `Add custom booking event and notification metrics` | `gymflow_booking_events_total` i `gymflow_notifications_total`. |
| 7 | `Add observability tests` | 15 testova (vidi ispod). |
| 8 | `Add observability documentation` | Ovaj dokument. |

## Testovi

| Klasa | Servis | Broj | Šta proverava |
|---|---|---|---|
| `MetricsEndpointIntegrationTest` | member, training | 2 + 2 | `/actuator/prometheus` sadrži broj i histogram zahteva sa oznakom servisa; greška 404 se vidi po statusu |
| `MetricsEndpointIntegrationTest` | booking | 3 | isto, plus `gymflow_booking_events_total` posle uspešne rezervacije |
| `MetricsEndpointIntegrationTest` | notification | 3 | isto, plus `gymflow_notifications_total` posle primljene poruke |
| `GatewayMetricsIntegrationTest` | api-gateway | 1 | metrike zahteva prosleđenih kroz gateway |
| `BookingEventPublisherTest` | booking | +2 | brojač `sent` i `failed` |
| `BookingEventListenerTest` | notification | +2 | brojač `created` i `rejected` (poruka bez `event` → `UNKNOWN`) |

Ukupno u projektu: **146 testova** (gateway 12, member 26, training 25, booking 54, notification 29).

Spring u testovima podrazumevano isključuje metrike i trace-ove. Testovi metrika ih uključuju sa
`@AutoConfigureObservability(tracing = false)`: metrike rade, a trace-ovi ostaju isključeni, pa testovi
**ne zahtevaju Zipkin** i rade u CI pipeline-u.

## Provera celog sistema

Pokrenuto je svih 5 servisa (H2 baze), RabbitMQ i Zipkin. Svi zahtevi su išli preko gateway-a (8080).

**Trace za `POST /booking`: 9 span-ova, 5 servisa, jedan trace ID**

```
   0.0 ms  594.9 ms  api-gateway           SERVER   http post                               201
  10.9 ms  582.6 ms  booking-service       SERVER   http post /booking                      201
 268.3 ms   18.9 ms  member-service        SERVER   http get /member/{memberid}             200
 316.4 ms   49.4 ms  training-service      SERVER   http get /training/{trainingid}         200
 584.5 ms    3.1 ms  booking-service       PRODUCER booking-exchange/booking.created send
 635.2 ms  133.5 ms  notification-service  CONSUMER notification-queue receive
```

**Trace za `GET /booking/1/details`:** member- i training-service su pozvani **u istom trenutku**
(oba span-a počinju na 159.5 ms), što potvrđuje paralelne reaktivne pozive (`Mono.zip`).

**Trace za odbijenu rezervaciju (pun termin):** status 400 se vidi na span-ovima gateway-a i booking-service-a.

**Logovi istog trace ID-ja** pronađeni su u log fajlovima dva servisa:

```
booking-service       INFO  Created booking 1 for member 1 and training 1
booking-service       INFO  Sent booking event to booking-exchange with routing key booking.created: ...
notification-service  INFO  Received booking event: {event=BOOKING_CREATED, bookingId=1, ...}
notification-service  INFO  Created notification 1: Member 1 booked training 1 (booking 1).
```

**Metrike posle scenarija:**

```
http_server_requests_seconds_count{application="booking-service",...,status="201",uri="/booking"} 1
http_server_requests_seconds_count{application="booking-service",...,status="400",uri="/booking"} 1
gymflow_booking_events_total{application="booking-service",event="BOOKING_CREATED",result="sent"} 1.0
gymflow_notifications_total{application="notification-service",event="BOOKING_CREATED",result="created"} 1.0
```

## Kako da sam proveriš

1. Pokreni Docker Desktop, pa `docker start rabbitmq` i `docker start zipkin`.
2. Pokreni svih 5 servisa u IntelliJ-u.
3. Napravi rezervaciju preko `http://localhost:8080/booking`.
4. Zipkin: http://localhost:9411 → *Run Query* → klik na trace sa najviše span-ova.
5. Metrike: http://localhost:8083/actuator/prometheus (Ctrl+F: `gymflow_` ili `uri="/booking"`).
6. Logovi: `booking-service/logs/booking-service.log` i `notification-service/logs/notification-service.log`.
   Potraži isti `traceId`.
