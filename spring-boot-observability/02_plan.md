# Observability for the Spring Boot Ecosystem 저술 계획

Status: approved by the user, 2026-12-24 (defaults accepted: code in Appendix A, Kubernetes not run, four screenshots attempted). The example in "공유 정전" was built and run on 2026-12-24. S9 lists the checks, S10 the results.

## 제목 후보
1. **Seeing Inside Spring Boot: Observability from Your First Metric to Your First Incident**. 톤: friendly, concrete. 포지셔닝: the book a junior reads before joining the on-call rota; the subtitle states the path.
2. **What Is My App Doing? Practical Observability for Spring Boot**. 톤: conversational. 포지셔닝: the question every beginner has; less clear about how far the book goes.
3. **Spring Boot in Production: Metrics, Logs, Traces, and Alerts That Help**. 톤: plain, reference-like. 포지셔닝: easy to find in a search, but promises more of "production" (deployment, security) than we cover.

**추천:** 후보 1 (it names the technology, the topic and the reader's journey, and the last working chapter really is a first incident)
**확정 제목:** Seeing Inside Spring Boot — Observability from Your First Metric to Your First Incident

## 책 특성
- 장르: tech-book
- 언어: en
- 분량: about 18,000 words of prose in 10 chapters, plus roughly 3,000 words' worth of code and tables, so about 21,000 in all. Appendices, preface and references are extra. `length_report.py` counts prose only (no code, tables or block quotes), so every chapter target below is a prose target.
- 난이도: beginner to lower intermediate
- 독자 여정: "I can build a Spring Boot service, but once it is deployed I cannot tell what it is doing" → "I can set up metrics, logs and traces for a Spring Boot service, choose what to watch, write an alert worth waking up for, and follow a failure from the alert to its cause"
- What we assume: Java, Spring Boot controllers and configuration, SQL basics, running a Docker command. What we do not assume: on-call, deployments, probes, Prometheus, Grafana, SLOs, Kubernetes.
- Version basis: Spring Boot 4.2.1, checked 2026-12-24. Other versions are covered only in Appendix B.

## 내러티브 아크

One small shop takes orders and calls a payment service. In Chapter 1 orders fail and we can see almost nothing. Each following chapter removes one kind of blindness, in the order a developer would feel the need.

- **Chapters 1-2, from the outside.** Is the app alive, and is it fit for traffic? "UP" turns out to say little about whether orders work.
- **Chapters 3-4, numbers.** Metrics show that something is wrong and since when. We learn the mechanics first, then choose what to watch and see why averages mislead.
- **Chapters 5-6, single requests.** A graph cannot explain one failed order. Logs can, if they can be searched, and traces connect logs across threads and services.
- **Chapter 7, our own signals.** Framework signals do not know what an order is. We add that, and learn what a careless label costs.
- **Chapter 8, being told.** So far a person had to look. Now the system calls us, and we decide when it may.
- **Chapter 9, everything together.** One incident, from alert to fix, using every earlier chapter.
- **Chapter 10, what next.** What we left out on purpose, and when each item becomes worth learning.

The order is metrics, logs, traces because each answers a question the previous one leaves open. Alerts come after all three because an alert without a way to investigate is only bad news.

## 설계 근거
- **채택한 구조:** (1) It follows the reader's questions (alive? healthy? which request? who tells me?) instead of a tool list, so each tool arrives when needed. (2) One failure that can be reproduced runs through the book: a slow payment service exhausts the order service's connection pool. Chapter 9 can therefore show real evidence instead of a made-up story. (3) The whole stack starts with one command in Chapter 1 and later chapters open it file by file. A beginner sees results before configuration, and parallel writers all describe one tested final state.
- **기각한 대안 1:** One part per signal (all of metrics, then all of logs, then all of traces), with alerts and dashboards at the end. 기각 사유: tidy for reference, but a beginner reads three toolsets before learning why they belong together. Health, cardinality and custom instrumentation have no natural home.
- **기각한 대안 2:** Build the stack container by container, with the compose file growing in every chapter. 기각 사유: closest to "how to set up", but it needs eight tested intermediate states, and parallel writers would drift apart. We keep its benefit by explaining each configuration file in the chapter that owns it.
- **기각한 대안 3:** Start with `grafana/otel-lgtm` and send everything over OTLP. 기각 사유: the fastest first graph and the only setup already observed working. But metric names differ from the scrape route (`..._milliseconds_...` against `..._seconds_...`), logs need an alpha appender, and the image is meant for development and demos only, so the reader would have to relearn the stack for production. It is mentioned in Chapter 10 as a quick playground.
- **기각한 대안 4:** An SRE-first book that opens with SLOs and derives everything from them. 기각 사유: sound for a team that already runs services, too abstract for someone who has never seen a latency graph.
- **Where the evidence is thin:** the recommended stack has not been run as a whole; no source shows a real incident caused by watching averages; no study measures the overhead of Spring Boot with Micrometer Tracing. The text says so where it matters and claims nothing about speed.

## 용어 표기
- Writing style: American English, plain active voice, "you" for the reader and "we" for working things out together. Contractions are fine. Ask a question, then answer it. No chapter opens with "In this chapter". Nothing may read as translated Korean.
- observability: written out; never "o11y" in the text
- signal: collective word for metrics, logs and traces. "three pillars" once, in Chapter 1, as industry vocabulary
- order service / payment service in prose; `order-service` / `payment-service` in code font when it is the name of a container, job or label
- trace ID, span ID in prose; `traceId`, `spanId` for the JSON fields
- metric names: Micrometer style (`http.server.requests`) when talking about Java code, Prometheus style (`http_server_requests_seconds_count`) in queries. The first use in a chapter says which one it is
- tag / label: "tag" for Micrometer, "label" for Prometheus and Loki. Chapter 3 explains that they are the same idea
- time series, cardinality, histogram bucket, p95 / p99 (not "95%-ile")
- liveness probe, readiness probe; deployment (noun), deploy (verb)
- alert (the rule firing) / page (an alert that interrupts a person now) / ticket (one that can wait)
- error ratio (not "error rate") for failed / total; "rate" always means per second
- SLI, SLO, error budget, burn rate; all defined in Chapter 8
- on-call (adjective and noun), runbook (not "playbook")
- Spring's OpenTelemetry starter = `spring-boot-starter-opentelemetry`; "OpenTelemetry Java agent"; "OpenTelemetry's community starter". Never just "the OTel starter"

## 공유 정전

Everything here is binding for all writers. If a chapter needs something that is missing here, use what `example/` contains. If it is not there either, leave it out or report it; do not invent it. **Once the example has been run, the files in `example/` and `example/captures/` win over this section**, and the orchestrator updates this section to match before writing starts.

### S1. 러닝 예제: a small coffee-bean shop
- Two services. **order-service** accepts an order, stores it, asks **payment-service** to charge for it, stores the result, then sends a receipt in the background. The receipt is only a log line.
- Order states: `PENDING`, `PAID`, `DECLINED`. Payment methods: `CARD`, `POINTS`. No prices, stock, users or login.
- A declined payment is a normal business result: the order response is still **201**, with status `DECLINED`. This is deliberate. It lets orders fail commercially while the error ratio stays at zero (Chapter 7).
- Sample request, used everywhere:
  `curl -s -X POST localhost:8080/orders -H 'Content-Type: application/json' -d '{"customerId":"customer-1","item":"ethiopia-250g","quantity":1,"paymentMethod":"CARD"}'`

### S2. 코드 계약: layout and build
- Root folder in the text: `beanshop/` (in our repository: `spring-boot-observability/example/`). Gradle multi-project, Groovy DSL, Gradle wrapper included. Java 25 toolchain, Spring Boot 4.2.1, `io.spring.dependency-management` 1.1.7. No Lombok. YAML configuration. Package root `com.example.orders` and `com.example.payments`.

| File | Contents | Printed in |
|---|---|---|
| `settings.gradle`, `build.gradle`, `gradlew*`, `gradle/wrapper/*` | multi-project build | Appendix A (wrapper not printed) |
| `order-service/build.gradle` | dependencies, S3 | 3 (the lines that matter), full in A |
| `payment-service/build.gradle` | dependencies, S3 | A |
| `order-service/src/main/resources/application.yaml` | S6 | by section in the owning chapter, full in A |
| `payment-service/src/main/resources/application.yaml` | S6 | A |
| `order-service/src/main/resources/schema.sql` | `orders` table | A |
| Java classes of S4 | | the owning chapter, full in A |
| `Dockerfile` | one file for both services, build argument `SERVICE`, base image `eclipse-temurin:25-jre`, copies a jar built by `./gradlew bootJar` | A |
| `compose.yaml` | S5 | 1 (service list only), full in A |
| `observability/prometheus/prometheus.yml` | scrape jobs, rule files, Alertmanager address | 3, full |
| `observability/prometheus/rules-basic.yml` | two basic alerts | 8, full |
| `observability/prometheus/rules-slo.yml` | recording rules and one burn-rate alert | 8, full |
| `observability/alertmanager/alertmanager.yml` | one route, one receiver with no notifier | 8, full |
| `observability/alloy/config.alloy` | container stdout to Loki | 5, full |
| `observability/loki/loki.yaml` | single binary, filesystem, 7-day retention | 5 (retention lines), full in A |
| `observability/tempo/tempo.yaml` | monolithic, OTLP/HTTP on `0.0.0.0:4318`, local storage | 6 (receiver lines), full in A |
| `observability/grafana/provisioning/datasources/datasources.yaml` | three data sources and the links between them | 6 (the link lines), full in A |
| `observability/grafana/provisioning/dashboards/dashboards.yaml` | dashboard provider | A |
| `observability/grafana/dashboards/order-service.json` | the dashboard | not printed; Chapter 4 gives each panel's query |
| `scripts/load.sh` | `./scripts/load.sh RATE SECONDS`: POSTs to `/orders` at RATE per second using background `curl`, `customerId` taken at random from `customer-1` to `customer-500`, `paymentMethod` CARD or POINTS; prints a count per HTTP status at the end | A |
| `scripts/faults.sh` | `./scripts/faults.sh DELAY_MS ERROR_RATE DECLINE_RATE`: wraps `PUT /faults` | A |
| `runbooks/orders-failing.md` | short runbook linked from the alerts | 8, full |
| `patches/cardinality.patch` | adds a `customerId` tag to `orders.processed` | 7 (snippet) |
| `patches/bare-restclient.patch` | uses `RestClient.create()` | 6 (snippet) |
| `patches/release-connection.patch` | the Chapter 9 fix | 9, full |
| `captures/` | raw output of the checks in S9 | quoted by chapters |

### S3. 코드 계약: dependencies
- Both services: `spring-boot-starter-webmvc`, `spring-boot-starter-actuator`, `spring-boot-starter-opentelemetry`; runtime `io.micrometer:micrometer-registry-prometheus`.
- order-service also: `spring-boot-starter-restclient`, `spring-boot-starter-jdbc`; runtime `com.h2database:h2`.
- Not used in the example: Logback OpenTelemetry appender, `datasource-micrometer`, `micrometer-java21`, `spring-boot-starter-aspectj`, Spring Security, JPA, Kafka.

### S4. 코드 계약: classes and endpoints

order-service, `com.example.orders`:

```java
@SpringBootApplication @EnableAsync public class OrderApplication
public enum PaymentMethod { CARD, POINTS }
public enum OrderStatus { PENDING, PAID, DECLINED }
public record PlaceOrderRequest(String customerId, String item, int quantity, PaymentMethod paymentMethod)
public record Order(String id, String customerId, String item, int quantity, PaymentMethod paymentMethod, OrderStatus status)

@RestController class OrderController          // POST /orders -> 201 Order; GET /orders/{id} -> 200 Order or 404
@Service class OrderService {                  // JdbcClient; increments the business counter
    @Transactional Order place(PlaceOrderRequest request)   // insert PENDING, call PaymentClient, update status
    Optional<Order> find(String id)
}
@Component class PaymentClient {               // takes RestClient.Builder and ObservationRegistry in the constructor
    PaymentStatus charge(Order order)          // POST {payment.base-url}/payments, inside the "order.payment" observation
}
public enum PaymentStatus { APPROVED, DECLINED }
record PaymentRequest(String orderId, PaymentMethod method)
record PaymentResponse(String orderId, PaymentStatus status)
@Component class ReceiptSender { @Async void send(Order order) }   // called by OrderController after place() returns
@RestControllerAdvice class ApiExceptionHandler
    // RestClientException -> 502; CannotCreateTransactionException -> 503; both log at ERROR and return ProblemDetail
```
- The order ID is a UUID string made by the application. Table `orders(id, customer_id, item, quantity, payment_method, status)`.
- `place()` holds a database connection during the HTTP call. **This is the deliberate flaw of the book.** Any chapter before 9 that shows this method stays silent about it, or at most says "we will come back to this method". The fix removes `@Transactional` from `place()`, so each statement borrows a connection only briefly. Chapter 9 names the price: any failed or timed-out payment call, or a crash in between, leaves the order `PENDING` (captures/V19-pending-orders.txt; with the original code the row is rolled back and the order is a 404).

payment-service, `com.example.payments`:

```java
@SpringBootApplication public class PaymentApplication
@RestController class PaymentController        // POST /payments {orderId, method} -> 200 {orderId, status}
@RestController class FaultController          // PUT /faults {delayMs, errorRate, declineRate} -> 200 current values; GET /faults
public record Faults(long delayMs, double errorRate, double declineRate)   // default 0, 0.0, 0.0
```
- The order of effects: sleep `delayMs`, then fail with probability `errorRate` by throwing `IllegalStateException("simulated payment failure")`, then decline with probability `declineRate`.
- payment-service has **no** exception handler, on purpose: its uncaught 500 shows the log line without a trace ID (Chapter 6). order-service has one, which shows the fix.
- `/faults` is a teaching device. Every chapter that first shows it says a real service must not have it.

Log messages (exact text; `{}` as in SLF4J):

| Where | Level | Message |
|---|---|---|
| OrderService | INFO | `Order {} placed: status={}` |
| OrderService | DEBUG | `Order {} saved, calling payments` (for the runtime log level demo) |
| PaymentController | INFO | `Payment for order {}: {}` |
| ReceiptSender | INFO | `Receipt sent for order {}` |
| ApiExceptionHandler | ERROR | `Payment call failed` / `No database connection available` (with the exception) |

### S5. 코드 계약: containers and ports

Start everything with `./gradlew bootJar && docker compose up --build -d`. Compose project name `beanshop`. All ports are published on `127.0.0.1` only.

| Compose service | Image | Host port → container port | Purpose |
|---|---|---|---|
| `order-service` | built | 8080 → 8080, 8081 → 8081 | application; management |
| `payment-service` | built | 8090 → 8080, 8091 → 8081 | application and `/faults`; management |
| `prometheus` | `prom/prometheus:v3.17.0` | 9090 → 9090 | scrapes, evaluates rules |
| `alertmanager` | `prom/alertmanager:v0.35.1` | 9093 → 9093 | receives alerts; no notifier configured |
| `loki` | `grafana/loki:3.7.11` | 3100 → 3100 | stores logs |
| `tempo` | `grafana/tempo:3.1.2` | 3200 → 3200 (4318 inside the network only) | stores traces |
| `alloy` | `grafana/alloy:v1.23.0` | 12345 → 12345 | reads container stdout |
| `grafana` | `grafana/grafana:13.4.1` | 3000 → 3000 | anonymous Admin, local use only |

Image tags are taken from release numbers and are confirmed by V01. Environment switches in `compose.yaml`, each with the normal value as default, so "before" states need no code change:

| Variable | Default | Maps to |
|---|---|---|
| `SAMPLING` | `1.0` | `management.tracing.sampling.probability` |
| `PROPAGATE_CONTEXT` | `true` | `spring.task.execution.propagate-context` |
| `POOL_SIZE` | `10` | `spring.datasource.hikari.maximum-pool-size` |

Use: `SAMPLING=0.1 docker compose up -d order-service`.

### S6. 코드 계약: `order-service` configuration (final state)

```yaml
spring:
  application:
    name: order-service
  datasource:
    url: jdbc:h2:mem:orders
    hikari:
      maximum-pool-size: 10
      connection-timeout: 2000        # ms; the default is 30 s, shortened so the failure shows quickly
  task:
    execution:
      propagate-context: true
server:
  tomcat:
    mbeanregistry:
      enabled: true
management:
  server:
    port: 8081
  endpoints:
    web:
      exposure:
        include: health,prometheus,metrics,loggers
  endpoint:
    health:
      probes:
        add-additional-paths: true    # /livez and /readyz on port 8080
  otlp:
    metrics:
      export:
        enabled: false                # metrics are scraped, not pushed
  opentelemetry:
    tracing:
      export:
        otlp:
          endpoint: http://tempo:4318/v1/traces
  tracing:
    sampling:
      probability: 1.0
  metrics:
    distribution:
      percentiles-histogram:
        "[http.server.requests]": true
      slo:
        "[http.server.requests]": 500ms
logging:
  structured:
    format:
      console: ecs
payment:
  base-url: http://payment-service:8080
```
- payment-service: same, with `name: payment-service` and without `datasource`, `task`, `slo` and `payment`.
- We use the trace-only endpoint property, not the 4.2 common endpoint `management.opentelemetry.otlp.endpoint`. It makes "only traces leave over OTLP" visible, and it also exists in 4.0 and 4.1. Chapter 6 mentions the common one in a sentence.
- Section owners: `management.server`, `endpoints`, `endpoint.health` → 2; `otlp.metrics`, Prometheus registry → 3; `metrics.distribution`, `tomcat.mbeanregistry`, `hikari` → 4; `logging.structured` → 5; `opentelemetry`, `tracing`, `task.execution` → 6.

### S7. 코드 계약: names of signals, rules and dashboards

- Prometheus: `scrape_interval` and `evaluation_interval` 15s; `metrics_path: /actuator/prometheus`. Jobs `order-service` (target `order-service:8081`) and `payment-service` (target `payment-service:8081`).
- Loki: the only label we set is `service_name`, value = compose service name. Alloy keeps only the two application containers. Canonical queries: `{service_name="order-service"}`, `{service_name=~"order-service|payment-service"} |= "<trace ID>"`, `{service_name="order-service"} | json | log_level="ERROR"`. The field name after `| json` is confirmed by V07.
- Tempo: search by `resource.service.name` = `order-service`.
- Custom signals:

| Micrometer | Prometheus | Tags | Kind |
|---|---|---|---|
| `orders.processed` | `orders_processed_total` | `result` = `paid` / `declined` | counter |
| `order.payment` (observation) | `order_payment_seconds_*` | low cardinality `payment.method` = `card` / `points`; high cardinality `order.id` (trace only) | timer and span |

  Do not rename the counter to `orders.created`: `_created` is a reserved suffix in the Prometheus format.
- Canonical PromQL (always the scrape-route names). Error ratio and latency for the promise use only `uri="/orders", method="POST"`, so probes and scrapes never dilute them.

| Name | Query |
|---|---|
| Traffic | `sum by (uri) (rate(http_server_requests_seconds_count{job="order-service"}[5m]))` |
| Error ratio | `sum(rate(http_server_requests_seconds_count{job="order-service",uri="/orders",method="POST",outcome="SERVER_ERROR"}[5m])) / sum(rate(http_server_requests_seconds_count{job="order-service",uri="/orders",method="POST"}[5m]))` |
| Latency p95 | `histogram_quantile(0.95, sum by (le) (rate(http_server_requests_seconds_bucket{job="order-service",uri="/orders",method="POST"}[5m])))` |
| Share under 500 ms | `sum(rate(http_server_requests_seconds_bucket{job="order-service",uri="/orders",method="POST",le="0.5"}[5m])) / sum(rate(http_server_requests_seconds_count{job="order-service",uri="/orders",method="POST"}[5m]))` |
| Pool | `hikaricp_connections_active{job="order-service"}`, `hikaricp_connections_max{...}`, `hikaricp_connections_pending{...}` |
| Orders by result | `sum by (result) (rate(orders_processed_total[5m]))` |

- Dashboard: title "Order Service", uid `order-service`. Six panels: Traffic; Error ratio; Latency (p50, p95, p99); Connection pool (active, pending, max); JVM (share of heap used after the last GC, time in GC pauses); Orders by result.
- Alerts:

| File | Name | Condition | `for` | severity |
|---|---|---|---|---|
| `rules-basic.yml` | `OrdersHighErrorRatio` | error ratio > 0.05 | 2m | page |
| `rules-basic.yml` | `OrderServiceDown` | `up{job="order-service"} == 0` | 1m | page |
| `rules-slo.yml` | `OrdersErrorBudgetBurnFast` | burn rate > 14.4 over both 1h and 5m | none | page |

  Recording rules: `job:orders_errors:ratio_rate5m`, `job:orders_errors:ratio_rate1h`. Each alert has a `summary`, a `runbook_url` (`https://example.com/runbooks/orders-failing`) and a `severity`. Both error alerts are active in the example so that readers can compare them; Chapter 8 says a real system keeps the burn-rate one and drops `OrdersHighErrorRatio`.
- SLO: 99.9% of `POST /orders` requests get a non-5xx answer, over **30 days**. Error budget 0.1%, which is 43.2 minutes of total outage. No latency SLO; Chapter 8 leaves it as an exercise with the "Share under 500 ms" query.

**The canonical incident (Chapter 9; other chapters may use its parts but never different numbers):** `./scripts/load.sh 10 600` in one terminal, then `./scripts/faults.sh 3000 0 0`. Expected mechanism: 10 orders per second × 3 s each = 30 connections wanted, 10 available. Waiting requests give up after 2 s and become 503. This is arithmetic (Little's law), not a result; observed figures come only from the V17 capture.

### S8. 불변식
1. Metrics: Prometheus **pulls** from each service's management port 8081. Nothing pushes metrics, and OTLP metric export is off.
2. Traces: each service **pushes** OTLP over HTTP (port 4318) straight to Tempo. There is no Collector in between; Chapter 10 says when to add one.
3. Logs: services write ECS JSON to **stdout** only, never to a file and never over OTLP. Alloy reads container output through the Docker socket and pushes to Loki. Loki never contacts the services.
4. Prometheus evaluates every rule and sends firing alerts to Alertmanager. Grafana only reads (Prometheus, Loki, Tempo); it defines no alerts.
5. A trace ID links the signals: it is in every log line written inside a request and in Tempo. It is **never** a metric label or a Loki label.
6. User-controlled or unbounded values (customer ID, order ID) go to logs and spans, never to metric labels.
7. The management port is not public. In the example it is published on localhost for learning.
8. Sampling is 1.0 in the example. Boot's default is 0.10, and any text about a missing trace checks this first.
9. HTTP clients come from the injected `RestClient.Builder`.
10. The signal check habit: after adding instrumentation, send a request and look for the signal at its destination. Defined in Chapter 3 as "Send one, see one", then used by name in Chapters 5, 6, 7 and 8.

### 저술 규칙 (honesty and evidence)
- "In our run" or a printed output is allowed **only** with a matching file in `example/captures/`. Shorten captures with `...`; never edit values. No capture means no output block.
- Configuration that was only read in the docs gets a plain note such as "We have not run this one here." This applies to Kubernetes YAML, Kafka, Reactor, the Java agent, tail sampling and Alertmanager notifiers.
- Our runs are functional checks on one laptop. Draw no performance or cost conclusions from them.
- Community stories are one person's account: say "one developer describes". Korean quotes: print the English translation, marked as a translation; the original is optional.
- The restricted story (reference 3.2, K-scene 1) is **not used at all** in this book.
- Follow reference 7.1 for every statistic: denominator, year, conditions.
- A flat dollar or gigabyte figure keeps its date and context.

### S9. 저술 전 검증 (example must pass before writing)

Save each result as `example/captures/VNN-<short-name>.txt` (or `.json`, `.png`) with the date and commands at the top. "Ref" is the item number in reference 7.2. If a check fails, change the example and this section before writing starts.

| ID | Check | Pass condition | Used in | Ref |
|---|---|---|---|---|
| V01 | Clean start with the S5 command; image tags exist; record Docker, JDK, Gradle, Compose versions and OS | all 8 containers running; both apps answer | 1, A | A1 |
| V02 | One order; follow its trace ID | 201 `PAID`; the same ID in the logs of both services in Loki and in Tempo | 1, 6 | A1 |
| V03 | Probes and exposure: `/actuator/health` on 8081; `/livez`, `/readyz` on 8080; `/actuator/env` | 200, 200, 200, 404; health stays `UP` with `faults.sh 0 1 0` while orders return 502 | 2 | |
| V04 | Graceful stop: `docker compose stop order-service` during a 3-second order | the running request completes; shutdown log lines captured | 2 | |
| V05 | Prometheus targets; `/actuator/prometheus` extract; stop a target | both `up`; names match S7 and reference A7; no `_milliseconds` names; no OTLP metric push in the log; `up` becomes 0 | 3 | A2, A3 |
| V06 | Every query of S7 under `load.sh 5 300` | each returns data; count `_bucket` series per route; record whether scrapes of 8081 appear in `http_server_requests` and what the error-ratio query shows with no 5xx | 3, 4 | A3 |
| V07 | Alloy to Loki from container stdout; the three LogQL queries | log lines arrive with `service_name`; record the full label set, one raw ECS line, and the names produced by `| json` | 5 | A4 |
| V08 | Change a log level through `POST /actuator/loggers/com.example.orders` on 8081 and reset it | DEBUG lines appear, then stop | 5 | |
| V09 | `logback_events_total` labels | record the exact label values | 5 | A11 |
| V10 | `PROPAGATE_CONTEXT=false`, then `true` | receipt line without, then with, the request's trace ID | 6 | |
| V11 | `patches/bare-restclient.patch` | the two services log different trace IDs; revert | 6 | |
| V12 | `faults.sh 0 1 0`, one order | payment-service: Tomcat's error line has no trace ID; order-service: the `ApiExceptionHandler` line has one, response 502 | 6 | A8 |
| V13 | `SAMPLING=0.1`, 30 orders | log lines all have IDs; count how many traces are in Tempo | 6 | |
| V14 | Grafana links: log line to trace and trace to logs | both work by clicking; record the final data-source YAML. Note whether Prometheus scrapes create traces, and filter them if so | 6 | A1 |
| V15 | `faults.sh 0 0 1` under load; `order.payment` in metrics and in a span | error ratio stays 0 while `result="paid"` falls to 0; `order.id` is on the span and not in the metric | 7 | |
| V16 | `patches/cardinality.patch` under `load.sh 10 300` | series count of `orders_processed_total` before and after; revert | 7 | |
| V17 | The canonical incident, with a timeline | time of fault, `OrdersHighErrorRatio` pending and firing, arrival in Alertmanager; dashboard values; error log lines; one slow successful trace and one failed trace; status counts | 8, 9 | A3 |
| V18 | `promtool check config` and `check rules`; `OrdersErrorBudgetBurnFast` during V17; stop order-service | valid; both rules fire; note that with little history the 1h window fills early; `OrderServiceDown` fires while the error-ratio alert does not | 8 | A3 |
| V19 | The incident with `POOL_SIZE=20`, with `POOL_SIZE=50`, and with `patches/release-connection.patch` at size 10 | record errors, p95 and pool use for each. Expected: 20 still fails; 50 hides the errors but keeps the 3 s latency; the patch stops the pool errors. Write what is seen | 9 | |
| V20 | `spring.http.clients.read-timeout: 1s` during the incident | property is accepted; slow calls become 502 after about 1 s | 9 | |
| V21 | An executor bean made with `new`, first plain, then with `setTaskDecorator(new ContextPropagatingTaskDecorator())` | trace ID missing, then present, on 4.2.1 | 6 | A6 |

Screenshots (optional, `example/captures/*.png`): one trace in Grafana (6), the dashboard in normal state (4) and during the incident (9), the firing alert (8). Writers may refer to an image only if the file exists.

Not covered by any check, so written as "not run here": Kubernetes probes and `preStop`, Kafka, Reactor, Java agent, tail sampling, Loki retention taking effect, an Alertmanager notifier, Spring Security with Actuator, and the 3.x to 4.1 columns of Appendix B.

### S10. 실행 결과 (2026-12-24; wins over S1-S9 where they differ)

All 21 checks ran on one laptop (macOS 27.3 arm64, Docker 29.10.2, Compose v5.8.1, Java 25.0.5.1, Gradle 9.9.4). Quote values only from `example/captures/`. Captures of V06, V15 and V16 used shorter loads than S9 planned; the command is in each file.

**Changes to the canon**
1. Dashboard error-ratio panel: `(sum(rate(...5xx...[5m])) or vector(0)) / sum(rate(...))`. Without `or vector(0)`, the query returns *nothing* while no request has failed, and the panel says "No data" (V06). Main chapter: 4. The alert rules keep the plain form, because an empty result cannot fire.
2. Heap panel: `sum(jvm_memory_used_after_last_gc_bytes{job="order-service",area="heap"}) / sum(jvm_memory_max_bytes{job="order-service",area="heap"} > 0)`. `jvm_memory_usage_after_gc` is marked DEPRECATED in its own HELP text (V05); do not use it. `> 0` drops pools whose maximum is reported as -1.
3. The receiver in `alertmanager.yml` is called `nobody-yet`.
4. `load.sh 10` really produced about 8.7 orders per second (the script waits between requests). Write "about nine orders per second" for observed runs. Then 8.7 x 3 s is about 26 connections wanted, which matches the 27 active seen with a pool of 50.

5. The example is published at https://github.com/giwankim/spring-boot-observability-example (clone folder `spring-boot-observability-example`; `beanshop` stays the Gradle and Compose project name). Appendix A is a link and a folder table; it no longer prints files.
6. `config.alloy`: `discovery.docker` sets `refresh_interval = "5s"`. With the 1-minute default, first log lines reach Loki up to about a minute late, without an error (captures/V07-alloy-discovery.txt).

**Results the chapters rely on**
| ID | Result |
|---|---|
| V02 | one trace ID in both services' logs, Loki and Tempo; 4 spans: `http post /orders`, `order.payment`, `http post`, `http post /payments` |
| V03 | health, livez, readyz 200, env 404; health still `UP` while an order returns 502 |
| V04 | order in flight finished (201 after 3.02 s) while the service was stopping |
| V05 | both targets up; no `_milliseconds` names; 291 sample lines in one scrape |
| V06 | 70 `_bucket` series for one route and status (one SLO boundary); scrapes on 8081 do not appear in `http_server_requests` |
| V07 | only label set in Loki is `service_name`; Loki adds `detected_level`. `| json` yields `log_level`, `log_logger`, `message`, `traceId`, `error_type`, `error_message`, `error_stack_trace`; the JSON's own service name becomes `service_name_extracted` |
| V09 | labels `debug`, `error`, `info`, `trace`, `warn` |
| V10, V21 | receipt line has no trace ID without propagation; own executor bean loses it although `propagate-context` is true; the decorator restores it |
| V11 | the two services log different trace IDs |
| V12 | Tomcat's error line: no trace ID. `ApiExceptionHandler`'s line: has one |
| V13 | at 1.0, 30 of 30 logged IDs were in Tempo; at 0.1, 100 of 100 lines had an ID and 14 traces existed |
| V14 | both links work by clicking ("Open trace" after opening a log line; "Related logs" on a trace). Prometheus scrapes create no traces; `/livez` and `/readyz` on 8080 **do** (Chapter 6, one sentence; not filtered in the example) |
| V15 | all payments declined: 0 server errors, `paid` 0/s, `declined` 4.6/s; `order.id` is on the span only |
| V16 | `orders_processed_total`: 2 series before (`paid`, `declined`), 374 after 649 orders with the `customerId` tag |
| V17 | fault at 12:43:21. Pool full with 17-18 waiting at the t=15 s reading. `OrdersErrorBudgetBurnFast` active after 32 s, `OrdersHighErrorRatio` firing after 166 s (timestamps from Alertmanager). At that point the ratio was 38.7%, p95 5.4 s; paid orders still ran at 3.3/s. 2,729 orders were 201 and 957 were 503 over the whole 420 s load, which includes healthy time before and after the fault |
| V17 traces | failed: one span, 2,002 ms, never reaches payments. Slow success: 4,959 ms, of which 3,006 in `order.payment`; the first ~1.95 s is a **gap** with no span: the wait for a connection |
| V18 | `OrderServiceDown` firing at the t=65 s reading; `OrdersHighErrorRatio` stayed inactive although 321 callers got no answer |
| V19 | 60 s load, 3 s payments. Pool 20: 414 ok, 110 failed, p95 5.6 s. Pool 50: 518 ok, 0 failed, p95 3.2 s. Patch with pool 10: 519 ok, 0 failed, p95 3.2 s, active connections 0 in every scrape |
| V20 | patch plus 1 s read timeout: all 526 orders 502, p95 1.1 s, pool untouched. The timeout protects the service, not the order |

**Teaching notes from the runs**
- The burn-rate alert fired after 32 s because the example has minutes of history. By arithmetic, a full healthy hour would delay it to roughly a minute and a half. Chapters 8 and 9 use the same explanation.
- p95 figures come from histogram buckets and are estimates.
- Pool gauges are read every 15 s, so "active 0" means "never seen at a scrape", not "never used".
- `Connection is not available, request timed out after 2000ms (total=10, active=10, idle=0, waiting=17)` is inside the stack trace of the `No database connection available` line (V17-pool-message).
- Probes in the captures come from our check script calling `/readyz`, not from Kubernetes.

**Images** (`example/captures/`): `dashboard-normal.png` (4), `dashboard-first-run.png` ("No data" panel, 4, optional), `trace-slow-order.png` (6 or 9; print once, in 9), `alerts-firing.png` (8), `dashboard-incident.png` (9). Reference them from the manuscript as `example/captures/<file>.png` with a caption line `Figure N. ...`. Alt text describes what matters in the picture.

### 여러 장이 다루는 사실 (one main chapter each)

Other chapters use one sentence and point to the main chapter.

| Fact | Main | Also touched in |
|---|---|---|
| Three signals and what each is good for | 1 | 3, 5, 6, 9 |
| Actuator exposure, management port | 2 | 3, 5 |
| Liveness, readiness, graceful shutdown | 2 | 9 |
| Pull model, scrape, `up`, counter resets, `rate()` | 3 | 4, 8 |
| Metric names differ by route; OTLP metric push is on by default | 3 | 6, 10 |
| "Send one, see one" habit | 3 | 5, 6, 7, 8 |
| Golden signals, RED, USE | 4 | 8, 9 |
| Averages, percentiles, histograms, about 70 buckets | 4 | 7, 8 |
| Structured logs, levels, retention, what never to log | 5 | 6, 7 |
| Trace IDs exist in logs even for unsampled traces | 6 | 5, 9 |
| Context propagation; sampling and the 10% default | 6 | 9, 10 |
| Spring's starter against the Java agent | 6 | 10 |
| Cardinality (metrics and Loki labels) | 7 | 3, 5 (one sentence each) |
| Observation API, business metrics | 7 | 9 |
| Alert rules, page or ticket, runbooks | 8 | 9 |
| SLO, error budget, burn rate; 99.9% = 43.2 min over 30 days | 8 | 10 |
| Connection held during the payment call; Kakao Pay case | 9 | nowhere earlier |
| Microsoft Teams study of 152 incidents | 9 | none |
| Collector, tail sampling, profiling, eBPF, wide events | 10 | 6 (tail sampling idea only) |
| Differences between 3.x, 4.0/4.1 and 4.2 | Appendix B | one pointer in 2, 3 and 6 |

### 부속 (editor)
- Preface (about 400 words): who it is for, how to run the example, version basis, what was run and what was not. An epilogue is not needed; Chapter 10 closes the book.
- **Appendix A. The Example's Files.** Copied from the tested `example/` by the editor, never typed by writers. Outside the word targets. If the example is published online, the appendix shrinks to a link and a file list.
- **Appendix B. If You Are Not on Spring Boot 4.2.** The one table from reference 5.3, with its note on what was not run.
- References, grouped as in reference section 6. K-scene 1 stays out.

### 저술 묶음 제안
Four writers: Chapters 1-3, 4-5, 6-7, 8-10.

## 챕터 목록

### 1장. The Order That Failed Quietly
- **핵심 질문:** A customer says an order failed. What can we find out from the outside?
- **주요 내용:**
  - Orders fail, but the health check says `UP` and nobody was told. What we would need to know: how many, since when, where, why
  - Start the stack with one command, place an order, and follow it: one number that moved, two log lines, one trace. No configuration explained yet
  - Generalise: Spring's definition of observability; metrics, logs and traces, and the question each answers best (table); where the word comes from (Kalman, one careful sentence)
  - Map of the stack (Figure 1): who pulls, who pushes, who only reads
  - Production vocabulary in passing: production, deployment, on-call
- **자료:** K14 (first live service, 30+ minutes to notice), S1, R1; R2 for "teams often add observability reactively"
- **검증:** V01, V02
- **독자가 얻는 것:** a running stack and a reason for each of its parts
- **전제·인계:** nothing → running example, signal, metric / log / trace (one-sentence definitions), trace ID (what it looks like), the stack map
- **오프닝 기법:** 실패 장면: a support message and an order that never arrived
- **클로징 기법:** a task for the reader: break payments with `faults.sh`, and write down what you can and cannot see
- **스캐폴드 유형:** 개념 도입형
- **예상 분량:** 1,500 words

### 2장. Alive Is Not the Same as Working
- **핵심 질문:** What does "UP" really promise, and who acts on it?
- **주요 내용:**
  - `/actuator/health` says `UP` while every order returns 502. Why that is correct behavior
  - Who asks for health: load balancers and Kubernetes, explained for someone who has used neither. Liveness ("restart me?") against readiness ("send me traffic?")
  - The classic mistake: a database check in liveness turns a database problem into a restart loop. Readiness checks on shared dependencies are a judgement call
  - Two gates, access and exposure; an allowlist, never `*` on a public port; why management gets its own port, and why `/livez` then belongs on the main one
  - What happens during a deployment: graceful shutdown (30 s by default) and the gap `preStop` covers. Kubernetes YAML is shown as not run
- **자료:** S2, S31, K9, A5, reference 2.7 and 5.7. Heap dump: one sentence. Spring Security: one short warning that a copied filter chain replaces Boot's defaults, with a link
- **검증:** V03, V04
- **독자가 얻는 것:** a safe Actuator setup and probes that do not make outages worse
- **전제·인계:** from 1: the example, on-call → Actuator endpoint, exposure, management port 8081, liveness / readiness, graceful shutdown
- **오프닝 기법:** 정의 뒤집기: "UP" sounds like "working"; it only means "I can answer"
- **클로징 기법:** an open question: health is a yes or no for this moment, so how would we see things getting worse?
- **스캐폴드 유형:** 문제-해결형
- **예상 분량:** 1,700 words

### 3장. Counting Things Over Time
- **핵심 질문:** How does a number inside the app become a line on a graph?
- **주요 내용:**
  - Look at one raw counter in `/actuator/prometheus`. The number alone means nothing; its change does
  - Counter, gauge, timer. Micrometer as the API, Prometheus as the store; tag and label; Micrometer name to Prometheus name
  - The pull model: read `prometheus.yml` line by line, `up`, 15-second intervals, 15-day default retention
  - First PromQL: selector, `rate()`, `sum by`. Why `rate()` comes before `sum()` (restarts reset counters)
  - "Send one, see one": the habit, taught through quiet failures (404 on the Prometheus endpoint; metrics pushed elsewhere under other names; copied dashboards showing "No data")
- **자료:** K-scene 2 (nothing in the error tracker; heap above 90%), S13, A7, A9, B2 items 5 and 7, B3, K7
- **검증:** V05, V06
- **독자가 얻는 것:** can add a scrape target, find a metric, and graph a rate
- **전제·인계:** from 1: metric; from 2: Actuator endpoint, port 8081 → counter / gauge / timer, label, time series, scrape, `up`, `rate()`, "Send one, see one"
- **오프닝 기법:** 수사적 질문: the counter reads some number; is that a lot?
- **클로징 기법:** name the limit: about a hundred metrics are available already, and nothing yet says which ones deserve attention
- **스캐폴드 유형:** 개념 도입형
- **예상 분량:** 1,700 words

### 4장. What to Watch, and Why Averages Lie
- **핵심 질문:** Out of all these metrics, which few tell us whether users are happy?
- **주요 내용:**
  - 95 fast calls and 5 very slow ones: the average describes nobody. Percentiles; why p95 and p99; fan-out makes rare slowness common (labelled as arithmetic)
  - Why percentiles cannot be averaged across instances; histograms and `histogram_quantile`; `percentiles-histogram`, not `percentiles`; an exact 500 ms bucket; about 70 extra series
  - What to watch: RED for the service (user's view), USE for its resources; the four golden signals as the common ancestor. One table that maps them to Spring Boot metrics
  - Resources that matter first: HikariCP (active, pending, max, timeouts), Tomcat threads (off by default), heap after GC, GC pauses
  - Build the "Order Service" dashboard: six panels, each titled as the question it answers. A dashboard tells a story from user to resource
- **자료:** S8-S10, S12-S14, S28, R5, K13, K-heur 3, reference 2.1 and 2.2. State that averages here are teaching arithmetic, not an incident. Skip R6
- **검증:** V06
- **독자가 얻는 것:** a six-panel dashboard and a reason for each panel
- **전제·인계:** from 3: timer, label, `rate()`, time series → percentile, histogram, bucket, RED / USE, error ratio, connection pool metrics, the dashboard
- **오프닝 기법:** 충격적 수치·사실: average 3.095 s, though no caller waited three seconds (labelled as a constructed example)
- **클로징 기법:** one plain sentence: the dashboard shows that orders fail; it cannot show which one
- **스캐폴드 유형:** 비교 대조형
- **예상 분량:** 2,100 words

### 5장. Logs You Can Ask Questions Of
- **핵심 질문:** How do we find the one useful line among thousands?
- **주요 내용:**
  - A plain-text line against the same line as JSON: one property, `logging.structured.format.console=ecs`
  - Why stdout: containers come and go, and files go with them. Read `config.alloy` from Docker discovery to Loki. What the Docker socket access means. Promtail has reached end of life, so skip tutorials that use it
  - LogQL in three queries: by service, by text, by field
  - Levels as a promise about action; the two opposite traps (DEBUG in production, a rare failure logged only at DEBUG); change a level at runtime
  - What never to log; retention, since Loki keeps logs forever by default. Logging an exception is not handling it
- **자료:** K11 (44 GB, two days, July 2025), S2, S19, S32, R10 (92% applies to the 48 catastrophic failures only), K10 (levels by action)
- **검증:** V07, V08, V09
- **독자가 얻는 것:** searchable logs from every service in one place, and a rule for what goes in
- **전제·인계:** from 1: log, trace ID; from 2: management port (`loggers`); from 3: label, "Send one, see one" → structured log, log level policy, `service_name`, LogQL basics, retention
- **오프닝 기법:** 인용·일화: a learning project that wrote 44 GB of logs in two days
- **클로징 기법:** a cliffhanger: two services, two sets of lines, and one ID that appears in both. Where does it come from?
- **스캐폴드 유형:** 문제-해결형
- **예상 분량:** 1,800 words

### 6장. Following One Request
- **핵심 질문:** Where did this request spend its time, and why does its trail sometimes stop?
- **주요 내용:**
  - Open one order's trace: trace, span, parent; the `traceparent` header taken apart. Jump from log to trace and back in Grafana
  - Where the trail breaks 1: an HTTP client made with `RestClient.create()`. Use the injected builder
  - Where it breaks 2: `@Async`. One property fixes Boot's executor; your own executor bean needs the decorator, because Boot's executor steps aside
  - Where it breaks 3: the uncaught 500, whose log line has no trace ID. Kafka gets one short box (not run)
  - Sampling: 10% by default, so an ID in a log may have no trace. Decide by volume. The idea of tail sampling in one paragraph
  - Half a page: Spring's starter, which we use, against the OpenTelemetry Java agent, which OpenTelemetry calls the default choice. Both positions quoted; pick one; no claim about speed
- **자료:** S2-S6, S17, S18, S21, S23 (LINE), R3, K1, K3, K4, K6, reference 4.1 and 5.5. JDBC spans need a separate project, so the database wait appears as a gap
- **검증:** V02, V10, V11, V12, V13, V14, V21
- **독자가 얻는 것:** can read a trace and repair a broken one
- **전제·인계:** from 5: structured log, LogQL; from 1: trace ID → trace, span, context propagation, sampling, log-to-trace links
- **오프닝 기법:** 앞 장 콜백: the receipt line from the last search, whose `traceId` is missing
- **클로징 기법:** a checklist "My trace is missing. Now what?" in the order to check
- **스캐폴드 유형:** 문제-해결형
- **예상 분량:** 2,200 words

### 7장. Teaching the App to Report Its Business
- **핵심 질문:** The framework measures requests. Who measures orders?
- **주요 내용:**
  - Every payment is declined, every response is 201, and the error ratio is zero. Only a business number shows it
  - A counter: `orders.processed` with `result`. What makes a good business metric: someone would act if it dropped
  - One observation, two signals: `order.payment` as a timer and a span; low-cardinality and high-cardinality values
  - Cardinality: add `customerId` as a tag, watch the series count grow, take it back. The same leak without writing a metric: raw URLs in client calls (11st, Woowahan Bros); URI templates; Boot's cap of 100 URIs. The same rule for Loki labels
  - When not to instrument: more spans and labels are not more understanding
- **자료:** K-scene 4 (never state the outage duration), S1, S13-S16, K8, R11 (one sentence with its conditions, or leave out)
- **검증:** V15, V16
- **독자가 얻는 것:** can add one useful custom metric and span without hurting Prometheus
- **전제·인계:** from 3: counter, label, time series; from 4: histogram cost, error ratio; from 6: span → business metric, Observation API, cardinality
- **오프닝 기법:** 인용·일화: a real deployment that answered 200 with an empty body while the error rate stayed at zero
- **클로징 기법:** a decision rule of three questions: metric label, span attribute, or log field?
- **스캐폴드 유형:** 사례 분석형
- **예상 분량:** 1,800 words

### 8장. Alerts Worth Waking Up For
- **핵심 질문:** When may the system interrupt a person?
- **주요 내용:**
  - What on-call is like, and what a useless page costs. Alert on symptoms users feel, not on CPU. Page or ticket
  - First rule: `OrdersHighErrorRatio`. Read the YAML: expression, `for`, severity, runbook. Then the blind spot: a dead service has no errors, so `OrderServiceDown`
  - The path to a person: Prometheus to Alertmanager to a notifier. The example stops at Alertmanager. An alert that nobody received is one more quiet failure, so test the whole path
  - A runbook a newcomer can follow; six alert anti-patterns as a review list
  - SLI, SLO, error budget on one example: 99.9% of orders over 30 days. Burn rate and the one-hour / five-minute rule at 14.4×; the rest of the table; what happens with little traffic
- **자료:** S8, S26, S27, S29, S30, R9 (17 of 18 engineers), K10 (10,553 to 453 a month, author's figures), reference 2.6. Never print the Workbook's 1,000x
- **검증:** V17, V18
- **독자가 얻는 것:** two basic alerts, one SLO with a burn-rate alert, and a runbook
- **전제·인계:** from 3: `up`, `rate()`; from 4: error ratio, RED → alert, page / ticket, Alertmanager, runbook, SLI / SLO, error budget, burn rate
- **오프닝 기법:** 상황 가정: it is 3 a.m., the phone says "Instance x is abnormal"; what do you do?
- **클로징 기법:** a fill-in sentence: write the one promise your own service makes, and the number that would break it
- **스캐폴드 유형:** 개념 도입형
- **예상 분량:** 2,200 words

### 9장. One Incident, from Alert to Fix
- **핵심 질문:** The alert fired. How do we get from a symptom to a cause?
- **주요 내용:**
  - Run the canonical incident and walk through it with real times: alert, runbook, dashboard, logs, traces. What each signal rules out
  - The tempting answer: "Connection is not available", so raise the pool size. Try it, and read what happens
  - The evidence that points elsewhere: a failed trace never reaches payments; a successful one spends three seconds there; `place()` holds a connection the whole time. Fix it, name the price, add a read timeout
  - Mitigate first, explain later: roll back or switch off before you understand everything. Watch the dashboard after every deployment
  - The same lesson in a real company: Kakao Pay's timeouts after deployment came from a cold JVM, not from the pool
  - A short review afterwards: what was missing from our signals
- **자료:** S11 (Kakao Pay), R8 (always "in one study of 152 Microsoft Teams incidents"), K-scene 3 (paraphrase, optional), reference 3.1
- **검증:** V17, V19, V20
- **독자가 얻는 것:** a repeatable way to investigate, practised once on a real failure
- **전제·인계:** from 4: pool metrics, dashboard; 5: LogQL; 6: reading a trace; 7: business counter; 8: alert, runbook, burn rate → mitigation against fix, investigation order
- **오프닝 기법:** 실패 장면: `OrdersHighErrorRatio` is firing, and the clock starts
- **클로징 기법:** the finished incident timeline, as a short note the reader can copy for their own team
- **스캐폴드 유형:** 사례 분석형
- **예상 분량:** 1,700 words

### 10장. Where to Go Next
- **핵심 질문:** What did we leave out, and when will you need it?
- **주요 내용:**
  - A first-week plan for a real service, in order: probes and exposure, RED dashboard, JSON logs, tracing, one business metric, one alert with a runbook
  - Further directions, each as "you need this when... / start here": exemplars; a Collector and tail sampling at scale; the Java agent; profiling (Pyroscope, JFR); eBPF; multi-window burn-rate rules; Kafka and Reactor propagation; native histograms and OpenTelemetry metric names; wide events; virtual threads
  - Running the stack itself: storage, retention, access control, and who watches Prometheus. Self-hosted or a paid service, with both sides and no verdict
  - What ages fast: versions and property names. How to check (release notes, configuration changelog)
- **자료:** reference 0.3 (FURTHER rows), 4.1, S18, S20, S22, S33, R4 (one sentence with its conditions), K-B, K-C, K-D. Nothing here was run, and the chapter says so once at the top of the list
- **검증:** none
- **독자가 얻는 것:** a plan for Monday and a map for later
- **전제·인계:** all earlier chapters → nothing
- **오프닝 기법:** 앞 장 콜백: the last line of the incident note, "what would have told us sooner?"
- **클로징 기법:** 닫는 매듭: return to the failed order of Chapter 1 and answer how many, since when, where and why
- **스캐폴드 유형:** 종합 정리형
- **예상 분량:** 1,300 words

## 개정 이력
- 2026-12-24: first version.
- 2026-12-24: approved. Example built and run; S10 added with results and four changes to the canon.
- 2026-12-24: example published on GitHub; Alloy refresh interval changed (S10, items 5 and 6).
