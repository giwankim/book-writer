# Bean shop: a Spring Boot observability example

The example from the book *Seeing Inside Spring Boot: Observability from Your
First Metric to Your First Incident*. Two small services take coffee orders and
charge for them. Around them runs a complete monitoring stack: Prometheus,
Alertmanager, Loki, Tempo, Alloy and Grafana.

Built and run with Spring Boot 4.2.1 and Java 25, December 2026.

## Run it

You need Java 25, Docker with Compose, and `curl`.

```bash
./gradlew bootJar && docker compose up --build -d
```

Give it about half a minute, then place an order:

```bash
curl -s -X POST localhost:8080/orders -H 'Content-Type: application/json' \
  -d '{"customerId":"customer-1","item":"ethiopia-250g","quantity":1,"paymentMethod":"CARD"}'
```

| What | Where |
|---|---|
| Grafana (dashboard "Order Service", logs, traces) | http://localhost:3000 |
| Prometheus | http://localhost:9090 |
| Alertmanager | http://localhost:9093 |
| order-service, management port | http://localhost:8080, http://localhost:8081/actuator |

Stop everything with `docker compose down`. This also deletes the collected data.

## Break it

```bash
./scripts/load.sh 5 300        # orders per second, seconds
./scripts/faults.sh 3000 0 0   # payments: delay in ms, error rate, decline rate
./scripts/faults.sh 0 0 0      # healthy again
```

## What is where

| Folder | Contents |
|---|---|
| `order-service`, `payment-service` | the two applications |
| `observability` | configuration of the monitoring stack, alert rules, dashboard |
| `scripts` | load generator and fault switch |
| `patches` | small changes the book tries out: `patch -p1 < patches/NAME.patch`, undo with `patch -R -p1 < ...`, then rebuild |
| `runbooks` | the runbook the alerts refer to |
| `captures` | output and screenshots of our own runs, quoted in the book |

## For learning only

Grafana lets anyone in as an administrator, Alloy can read the Docker socket, and
payment-service has a `/faults` endpoint. All ports are bound to localhost. Do not
copy these settings to a real system.
