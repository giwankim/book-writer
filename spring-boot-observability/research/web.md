# Web research: Observability for the Spring Boot ecosystem

- Genre: tech-book / Book language: en / Slug: spring-boot-observability
- Checked: 2026-12-24 (KST). "As of" for everything below unless noted: **Spring Boot 4.2.1 (2026-12-18)**.
- How to read the evidence labels
  - **"quoted text"**: copied character for character from the original (raw doc source at the release tag, or the page's own HTML). Asciidoc/Markdown link markup inside quotes was reduced to plain text.
  - **paraphrase**: not checked against the original wording. Do not put in quotation marks.
  - **observed**: seen by running a small Spring Boot 4.2.1 app on 2026-12-24 (setup in Part B). This is our own test, not a published source; cite it as "in our test".
  - **inference**: our conclusion from the sources. Say so if used.
- Korean quotes are kept verbatim, followed by an English **translation** (ours).

## Contents
- Part A. Reference table for examples (versions, dependencies, properties, defaults)
- Part B. Verified minimal setup, and the traps it exposed
- Part C. Sources by topic (S1-S33)
- Part D. Where sources disagree
- Part E. Collection limits

---

# Part A. Reference table for examples

## A1. Versions

| Tool | Latest stable (release date) | Notes | Source |
|---|---|---|---|
| Spring Boot | **4.2.1** (2026-12-18) | Also maintained: 4.1.4, 4.0.11 (both 2026-12-18) | github.com/spring-projects/spring-boot/releases |
| Spring Framework | 7.1.1 (2026-12-17) | managed by Boot 4.2.1 | same org |
| Micrometer | **1.18.1** (2026-12-17) | managed by Boot 4.2.1 | micrometer-metrics/micrometer |
| Micrometer Tracing | **1.8.1** (2026-12-17) | managed by Boot 4.2.1 | micrometer-metrics/tracing |
| Micrometer context-propagation | 1.2.1 (2026-02-09) | | micrometer-metrics/context-propagation |
| OpenTelemetry Java SDK | 1.69.1 (2026-12-17) | **Boot 4.2.1 manages 1.68.0**, use the managed one | open-telemetry/opentelemetry-java |
| OTel Java agent / instrumentation | **2.34.0** (2026-11-18) | Logback appender artifact is `2.34.0-alpha` | open-telemetry/opentelemetry-java-instrumentation |
| Prometheus Java client | 1.10.0 (2026-10-16) | managed by Boot 4.2.1 | prometheus/client_java |
| Prometheus | **3.17.0** (2026-12-11) | | prometheus/prometheus |
| Alertmanager | 0.35.1 (2026-11-24) | | prometheus/alertmanager |
| Grafana | **13.4.1** (2026-12-22) | | grafana/grafana |
| Loki | **3.7.11** (2026-11-27) | | grafana/loki |
| Tempo | **3.1.2** (2026-12-10) | 3.x has a new architecture, see S20 | grafana/tempo |
| Grafana Alloy | **1.23.0** (2026-12-14) | replaces Promtail and Grafana Agent | grafana/alloy |
| Promtail | **End of life since 2026-03-02** | do not use in examples | S19 |
| OTel Collector (distributions) | 0.167.0 (2026-12-11) | | open-telemetry/opentelemetry-collector-releases |
| `grafana/otel-lgtm` | **0.44.0** (2026-12-18) | dev/demo/test only; see A8 | grafana/docker-otel-lgtm |
| Mimir / Pyroscope | 3.2.7 (2026-11-30) / 2.5.1 (2026-12-03) | further directions | grafana/* |
| OTel eBPF Instrumentation (OBI) | 1.0.1 (2026-12-11) | 1.0.0 was the first stable release | S33 |

Other versions managed by Boot 4.2.1 (`platform/spring-boot-dependencies/build.gradle`, tag v4.2.1): HikariCP 7.1.0, Tomcat 11.0.30, Logback 1.6.8, Kafka clients 4.4.0, Spring Kafka 4.2.1, Spring Security 7.2.1, Hibernate 7.4.18.Final, Jackson 3.1.9, Brave 6.3.1.

## A2. Spring Boot support window (api.spring.io/projects/spring-boot/generations)

| Line | First release (API value) | OSS support ends | Commercial support ends | Latest OSS patch |
|---|---|---|---|---|
| 3.5.x | 2025-05-31 | **2026-06-30 (already over)** | 2032-06-30 | 3.5.16 |
| 4.0.x | 2025-11-30 | **2026-12-31** | 2027-12-31 | 4.0.11 |
| 4.1.x | 2026-06-30 | 2027-07-31 | 2028-07-31 | 4.1.4 |
| 4.2.x | 2026-11-30 | 2027-12-31 | 2028-12-31 | 4.2.1 |

- The API rounds first releases to month end. Actual GitHub release dates: 4.1.0 on 2026-06-10, 4.2.0 on 2026-11-19.
- So **no 3.x line has free support any more**. Readers will still meet 3.x at work, which is why A4 matters.
- Java: "Spring Boot 4.0 requires Java 17 or later." (4.0 Migration Guide). For virtual threads: "For the best experience, Java 24 or later is strongly recommended." (4.2.1 reference, spring-application)

## A3. Dependencies (Gradle; Boot plugin manages the versions unless shown)

```groovy
plugins {
    id 'java'
    id 'org.springframework.boot' version '4.2.1'
    id 'io.spring.dependency-management' version '1.1.7'
}
dependencies {
    implementation 'org.springframework.boot:spring-boot-starter-webmvc'        // was spring-boot-starter-web
    implementation 'org.springframework.boot:spring-boot-starter-restclient'    // needed for RestClient.Builder, see B2
    implementation 'org.springframework.boot:spring-boot-starter-actuator'
    implementation 'org.springframework.boot:spring-boot-starter-opentelemetry' // traces + metrics over OTLP
    runtimeOnly 'io.micrometer:micrometer-registry-prometheus'                  // /actuator/prometheus
    runtimeOnly 'io.micrometer:micrometer-java21'                               // optional: virtual thread metrics
    // optional: application logs over OTLP (not managed by Boot, alpha)
    implementation 'io.opentelemetry.instrumentation:opentelemetry-logback-appender-1.0:2.34.0-alpha'
}
```

What the starters contain (build.gradle at v4.2.1):

| Starter | Contents that matter here |
|---|---|
| `spring-boot-starter-actuator` | `spring-boot-starter-micrometer-metrics`, `spring-boot-actuator-autoconfigure`, `spring-boot-health`, `micrometer-observation`, `micrometer-jakarta9`. **No tracing.** |
| `spring-boot-starter-opentelemetry` | `spring-boot-starter-micrometer-metrics`, `spring-boot-micrometer-tracing-opentelemetry`, `spring-boot-opentelemetry`; runtime: `micrometer-registry-otlp`, `micrometer-tracing-bridge-otel`, `opentelemetry-exporter-otlp`. **No Actuator endpoints, no Logback appender.** |
| `spring-boot-starter-zipkin` | Brave tracer + Zipkin reporter |
| `spring-boot-starter-aspectj` | needed for `@Observed`, `@Timed`, `@Counted` |

## A4. What changed from 3.x to 4.x (observability only)

Source: Spring Boot wiki release notes, migration guide and configuration changelogs for 4.0/4.1/4.2 (wiki last edited 2026-12-21).

**Starters and modules**

| 3.x | 4.x |
|---|---|
| `spring-boot-starter-web` | `spring-boot-starter-webmvc` (old name still exists; its description says "deprecated in favor of spring-boot-starter-webmvc") |
| `spring-boot-starter-aop` | `spring-boot-starter-aspectj` |
| actuator + `micrometer-tracing-bridge-otel` + `opentelemetry-exporter-otlp`, added by hand | `spring-boot-starter-opentelemetry` (new in 4.0) |
| one large autoconfigure jar | separate modules (`spring-boot-micrometer-metrics`, `-observation`, `-tracing`, `spring-boot-opentelemetry`, ...) |

**Renamed properties (4.0 configuration changelog)**

| 3.x | 4.x |
|---|---|
| `management.otlp.tracing.endpoint` | `management.opentelemetry.tracing.export.otlp.endpoint` |
| `management.otlp.tracing.transport` / `.timeout` / `.headers` / `.compression` | `management.opentelemetry.tracing.export.otlp.*` |
| `management.otlp.logging.endpoint` (and siblings) | `management.opentelemetry.logging.export.otlp.endpoint` (and siblings) |
| `management.otlp.tracing.export.enabled` | `management.tracing.export.otlp.enabled` |
| `management.otlp.logging.export.enabled` | `management.logging.export.otlp.enabled` |
| `management.tracing.enabled` | `management.tracing.export.enabled` |
| `management.zipkin.tracing.endpoint` | `management.tracing.export.zipkin.endpoint` |
| `management.tracing.opentelemetry.export.*` | `management.opentelemetry.tracing.export.*` |
| unchanged | `management.otlp.metrics.export.url` (**metrics kept the old shape**), `management.tracing.sampling.probability` |

**Renamed earlier, still in many tutorials (3.4):** `management.endpoints.enabled-by-default` -> `management.endpoints.access.default`; `management.endpoint.<id>.enabled` -> `management.endpoint.<id>.access` (`none` / `read-only` / `unrestricted`).

**Behaviour changes**

| Version | Change |
|---|---|
| 4.0 | "The liveness and readiness probes are now enabled by default." (3.x enabled them automatically only on Kubernetes) |
| 4.1 | `spring.task.execution.propagate-context` added: opt-in trace context for `@Async`. |
| 4.1 | Most `OTEL_*` environment variables are mapped to Boot properties. `management.opentelemetry.tracing.sampler`, `management.opentelemetry.enabled`, span/log limits, OTLP exemplars added. |
| 4.2 | One endpoint for all signals: `management.opentelemetry.otlp.endpoint` (also `.headers`, `.compression`). |
| 4.2 | `management.observations.conventions: open-telemetry` switches metric names to OTel conventions. Default stays Micrometer. |
| 4.2 | "`LongTaskTimer` is not configured by default anymore." So `http_server_requests_active_seconds*` **disappears** unless `management.metrics.observations.include-active-long-task-timer=true`. Old dashboards that chart in-flight requests go blank. |
| 4.2 | `RestTemplate` support deprecated ("With Spring Framework 7.1 deprecating `RestTemplate` for removal..."). Use `RestClient`. |
| 4.2 | MDC key names configurable: `management.tracing.mdc.trace-id-key` (default `traceId`), `management.tracing.mdc.span-id-key` (default `spanId`). |

## A5. Actuator

- Base path `/actuator`. Endpoints used in the book: `/actuator/health`, `/actuator/health/liveness`, `/actuator/health/readiness`, `/actuator/prometheus`, `/actuator/metrics`, `/actuator/metrics/{name}?tag=KEY:VALUE`, `/actuator/loggers`.
- Two separate gates, easy to confuse:

| Gate | Property | Default |
|---|---|---|
| Access (does it exist?) | `management.endpoints.access.default`, `management.endpoint.<id>.access` | "access to all endpoints except for `shutdown` and `heapdump` is unrestricted" |
| Exposure (is it on HTTP?) | `management.endpoints.web.exposure.include` / `.exclude` | `health` only |
| Upper limit | `management.endpoints.access.max-permitted` | none set |

- `management.endpoint.health.show-details` / `show-components`: default `never` (others: `when-authorized`, `always`).
- `management.server.port`: same as the app by default; `-1` disables HTTP endpoints. `management.server.address` works only when the port differs.
- With a separate management port, probes can pass while the main port is broken. Fix: `management.endpoint.health.probes.add-additional-paths=true` gives `/livez` and `/readyz` on the main port. **Not on by default** (observed: `/livez` returned 404).
- Change a log level at runtime: `POST /actuator/loggers/{name}` with `{"configuredLevel": "DEBUG"}`; send `null` to reset.

## A6. Metrics, tracing and logging defaults (read from the property classes at tag v4.2.1)

| Property | Default |
|---|---|
| `management.tracing.sampling.probability` | **`0.10`** ("Spring Boot samples only 10% of requests") |
| `management.opentelemetry.tracing.sampler` | `parent-based-trace-id-ratio` |
| `management.tracing.propagation.produce` / `consume` | W3C / all types (W3C, B3, B3 multi) |
| `management.tracing.exemplars.include` | `sampled-traces` (`all` is not supported with Prometheus) |
| `management.opentelemetry.otlp.endpoint` | unset |
| `management.opentelemetry.tracing.export.otlp.endpoint` | **unset: with no endpoint here or in the common property, no OTLP trace exporter is created** |
| `management.opentelemetry.tracing.export.otlp.transport` / `.timeout` | `http` / `10s` |
| `management.opentelemetry.tracing.export.*` batch | `schedule-delay` 5s, `max-queue-size` 2048, `max-batch-size` 512, `timeout` 30s |
| `management.opentelemetry.logging.export.otlp.endpoint` | unset, log export off |
| `management.otlp.metrics.export.url` | unset in Boot; **the registry falls back to `http://localhost:4318/v1/metrics` and does push** (observed) |
| `management.otlp.metrics.export.step` | 1m |
| `management.otlp.metrics.export.base-time-unit` | **`milliseconds`** (see trap B3) |
| `management.otlp.metrics.export.aggregation-temporality` / `histogram-flavor` | `cumulative` / `explicit-bucket-histogram` |
| `management.prometheus.metrics.export.enabled` | `true` when the registry is on the classpath |
| `management.observations.http.server.requests.name` | `http.server.requests` |
| `management.observations.http.client.requests.name` | `http.client.requests` |
| `management.metrics.web.server.max-uri-tags`, `...client.max-uri-tags` | 100 |
| `management.observations.annotations.enabled` | must be `true` for `@Observed`, `@Timed`, ... plus `aspectjweaver` |
| `spring.task.execution.propagate-context` | **`false`** |
| `spring.reactor.context-propagation` | limited; set to `auto` |
| `spring.kafka.template.observation-enabled`, `spring.kafka.listener.observation-enabled` | **`false`** (trace context does not cross Kafka until enabled) |
| `server.tomcat.mbeanregistry.enabled` | **`false`** (no `tomcat_threads_*` until enabled) |
| `server.shutdown` | graceful (set `immediate` to disable) |
| `spring.lifecycle.timeout-per-shutdown-phase` | `30s` |

OTLP ports: **4317 gRPC, 4318 HTTP**. HTTP paths: `/v1/traces`, `/v1/metrics`, `/v1/logs`. The common endpoint has the path appended; a signal-specific property is used exactly as written, so include the path.

### Structured logging (`logging.structured.*`; introduced in 3.4)
- `logging.structured.format.console` / `logging.structured.format.file`: `ecs`, `gelf`, `logstash`, or a class name.
- `logging.structured.ecs.service.name` (falls back to `spring.application.name`), `.version`, `.environment`, `.node-name`.
- `logging.structured.json.include` / `exclude` / `rename.*` / `add.*` / `customizer`.
- `logging.structured.json.stacktrace.root` (`first`/`last`), `.max-length`, `.max-throwable-depth`, `.include-common-frames`, `.include-hashes`.
- MDC entries are added to the JSON automatically, so `traceId`/`spanId` appear when tracing is present.

### Key API signatures

```java
// Observation: one instrumentation, both a timer and a span (docs sample MyCustomObservation)
Observation.createNotStarted("doSomething", this.observationRegistry)
    .lowCardinalityKeyValue("locale", "en-US")   // goes to metrics and traces
    .highCardinalityKeyValue("userId", "42")     // goes to traces only
    .observe(() -> { /* business logic */ });

// Timer with histogram (Micrometer docs)
Timer.builder("my.timer")
   .publishPercentileHistogram()                      // aggregable, use this
   .serviceLevelObjectives(Duration.ofMillis(100))    // extra exact bucket
   .publishPercentiles(0.5, 0.95)                     // client side, NOT aggregable

// Your own executor: register the decorator yourself
@Bean ContextPropagatingTaskDecorator contextPropagatingTaskDecorator() {
    return new ContextPropagatingTaskDecorator();
}

// Actuator security (docs sample; note: securityMatcher limits it to the endpoints)
@Bean
public SecurityFilterChain securityFilterChain(HttpSecurity http) {
    http.securityMatcher(EndpointRequest.toAnyEndpoint());
    http.authorizeHttpRequests((requests) -> requests.anyRequest().hasRole("ENDPOINT_ADMIN"));
    http.httpBasic(withDefaults());
    return http.build();
}
```
- `EndpointRequest` is in `org.springframework.boot.security.autoconfigure.actuate.web.servlet` in 4.x (moved from 3.x).
- `ContextPropagatingTaskDecorator` is in `org.springframework.core.task.support`.

## A7. Metric names: Micrometer name -> Prometheus name

Names in the third column are **observed** in `/actuator/prometheus` on Boot 4.2.1 / Java 25 (except the Kafka row).

| Area | Micrometer | Prometheus (scraped) | Notes |
|---|---|---|---|
| HTTP server | `http.server.requests` | `http_server_requests_seconds_count`, `_sum`, `_max`, `_bucket` | labels: `method`, `uri`, `status`, `outcome`, `error`, `exception` (deprecated duplicate of `error`). `_bucket` only with a histogram enabled |
| HTTP client | `http.client.requests` | `http_client_requests_seconds_*` | adds `client_name`; needs the auto-configured builder and a URI template |
| JVM memory | `jvm.memory.used` / `.committed` / `.max` | `jvm_memory_used_bytes` etc. | labels `area` (`heap`/`nonheap`), `id` |
| | `jvm.memory.usage.after.gc` | `jvm_memory_usage_after_gc` | better leak signal than raw heap use (inference) |
| GC | `jvm.gc.pause` | `jvm_gc_pause_seconds_*` | **absent until the first GC pause happens** |
| | `jvm.gc.overhead` | `jvm_gc_overhead` | |
| Threads | `jvm.threads.live` / `.daemon` / `.peak` / `.states` | `jvm_threads_live_threads`, `jvm_threads_daemon_threads`, `jvm_threads_peak_threads`, `jvm_threads_states_threads{state=...}` | states: runnable, blocked, waiting, timed-waiting, new, terminated |
| Virtual threads | `jvm.threads.virtual.*` | `jvm_threads_virtual_pinned_seconds_*`, `jvm_threads_virtual_submit_failed_total`, `jvm_threads_virtual_live_threads`, `jvm_threads_virtual_pool_size_threads`, `jvm_threads_virtual_parallelism` | needs `micrometer-java21`; the last three need Java 24+ |
| HikariCP | `hikaricp.connections.*` | `hikaricp_connections_active`, `_idle`, `_pending`, `_max`, `_min`, `hikaricp_connections`, `hikaricp_connections_acquire_seconds_*`, `_usage_seconds_*`, `_creation_seconds_*`, `hikaricp_connections_timeout_total` | label `pool` |
| DataSource (generic) | `jdbc.connections.*` | `jdbc_connections_active`, `_idle`, `_max`, `_min` | label `name` |
| Executors | `executor.*` | `executor_active_threads`, `executor_pool_size_threads`, `executor_pool_core_threads`, `executor_pool_max_threads`, `executor_queued_tasks`, `executor_queue_remaining_tasks`, `executor_completed_tasks_total` | label `name` = bean name |
| Tomcat | `tomcat.threads.*`, `tomcat.connections.*` | `tomcat_threads_busy_threads`, `tomcat_threads_current_threads`, `tomcat_threads_config_max_threads`, `tomcat_connections_current_connections` | needs `server.tomcat.mbeanregistry.enabled=true`; by default only `tomcat_sessions_*` |
| CPU, process | `process.cpu.usage`, `system.cpu.usage`, `system.load.average.1m` | `process_cpu_usage`, `system_cpu_usage`, `system_load_average_1m` | also `process_uptime_seconds`, `process_files_open_files` |
| Logs | `logback.events` | `logback_events_total{level=...}` | cheap error-log rate |
| Kafka client | `kafka.<group>.<metric>` | `kafka_consumer_fetch_manager_records_lag`, `kafka_consumer_fetch_manager_records_lag_max` | **not observed**: derived from `KafkaMetrics.meterName()` (`"kafka." + group + "." + name`, `-metrics` removed, `-` -> `.`). Check against a broker before printing |
| Kafka, Spring | `spring.kafka.listener`, `spring.kafka.template` | `spring_kafka_listener_seconds_*`, `spring_kafka_template_seconds_*` | Prometheus form derived from the naming convention |

**With `management.observations.conventions=open-telemetry`** (observed): `http_server_request_duration_seconds` with labels `http_request_method`, `http_response_status_code`, `http_route`, `error_type`, `url_scheme`, `outcome`; `jvm_memory_max_bytes` -> `jvm_memory_limit_bytes`; `jvm_threads_states_threads` -> `jvm_thread_count_threads`; `process_cpu_usage` -> `jvm_cpu_recent_utilization`. HTTP **client** metrics kept the name `http_client_requests_seconds` in the same run.

## A8. `grafana/otel-lgtm` 0.44.0

- README: "The `grafana/otel-lgtm` Docker image is an open source backend for OpenTelemetry that's intended for development, demo, and testing environments."
- Bundles (Dockerfile v0.44.0): Grafana 13.4.0, Prometheus 3.17.0, Tempo 3.1.2, Loki 3.7.11, Pyroscope 2.5.1, OTel Collector 0.167.0, OBI 1.0.1.
- Ports: 3000 Grafana, 4317 OTLP/gRPC, 4318 OTLP/HTTP, 9090 Prometheus, 3200 Tempo, 4040 Pyroscope. Data under `/data`.
- Prometheus and Loki retention can be changed with `PROMETHEUS_EXTRA_ARGS`, `LOKI_EXTRA_ARGS`.

```sh
docker run --rm -p 3000:3000 -p 4317:4317 -p 4318:4318 grafana/otel-lgtm:0.44.0
```

## A9. Backend settings

| Tool | Setting | Value / default |
|---|---|---|
| Prometheus | `--storage.tsdb.retention.time` | `15d` if neither time nor size is set |
| Prometheus | sizing formula | `needed_disk_space = retention_time_seconds * ingested_samples_per_second * bytes_per_sample`, "an average of only 1-2 bytes per sample" |
| Prometheus | exemplars | `--enable-feature=exemplar-storage` |
| Loki | retention | **off by default**: "By default the `compactor.retention-enabled` flag is not set, so the logs sent to Loki live forever." Needs `compactor.retention_enabled: true`, `delete_request_store`, `limits_config.retention_period` |
| Loki | push URL / OTLP | `/loki/api/v1/push`, port 3100 / log attributes are stored as structured metadata |
| Collector | default bind address | `localhost`, so containers need `0.0.0.0:4317` / `0.0.0.0:4318` |
| Collector | OTLP exporter name | current docs use `otlp_grpc` (older posts: `otlp`) |
| Collector `tail_sampling` | status | beta, in the `contrib` and `k8s` distributions, **not core** |
| Collector `tail_sampling` | `decision_wait` / `num_traces` | 30s / 50000 |

Prometheus scrape config and burn-rate rules (**syntax checked** with `promtool check config`, Prometheus 3.17.0; not run against live data):

```yaml
# prometheus.yml
global:
  scrape_interval: 15s
rule_files: [rules.yml]
scrape_configs:
  - job_name: "spring"
    metrics_path: "/actuator/prometheus"
    static_configs:
      - targets: ["app:8080"]
```
```yaml
# rules.yml  (99.9% SLO; the 1h window. Repeat for 6h/30m with factor 6)
groups:
  - name: demo-slo
    rules:
      - record: job:slo_errors_per_request:ratio_rate5m
        expr: |
          sum by (job) (rate(http_server_requests_seconds_count{outcome="SERVER_ERROR"}[5m]))
          /
          sum by (job) (rate(http_server_requests_seconds_count[5m]))
      - record: job:slo_errors_per_request:ratio_rate1h
        expr: |
          sum by (job) (rate(http_server_requests_seconds_count{outcome="SERVER_ERROR"}[1h]))
          /
          sum by (job) (rate(http_server_requests_seconds_count[1h]))
      - alert: ErrorBudgetBurnFast
        expr: |
          job:slo_errors_per_request:ratio_rate1h{job="spring"} > (14.4*0.001)
          and
          job:slo_errors_per_request:ratio_rate5m{job="spring"} > (14.4*0.001)
        labels:
          severity: page
        annotations:
          summary: "Burning the 30-day error budget at more than 14.4x"
          runbook_url: "https://example.com/runbooks/error-budget-burn"
```
Caveat (inference): these ratios include `/actuator/*` traffic, because Actuator requests are recorded too (observed). Add `uri!~"/actuator.*"`, or health checks will dilute the error rate.

Alloy, tailing a log file into Loki (component names from the Alloy 1.23.0 tutorial):

```alloy
local.file_match "app" {
  path_targets = [{"__path__" = "/var/log/app/*.log"}]
}
loki.source.file "app" {
  targets    = local.file_match.app.targets
  forward_to = [loki.write.default.receiver]
}
loki.write "default" {
  endpoint { url = "http://loki:3100/loki/api/v1/push" }
}
```
(Adapted, not run.)

## A10. Three ways to use OpenTelemetry with Spring Boot

| | Spring Boot starter | OTel Java agent | OTel community starter |
|---|---|---|---|
| Artifact | `org.springframework.boot:spring-boot-starter-opentelemetry` | `-javaagent:opentelemetry-javaagent.jar` | `io.opentelemetry.instrumentation:opentelemetry-spring-boot-starter` |
| Maintained by | Spring team | OpenTelemetry | OpenTelemetry |
| Instruments through | Micrometer Observation, exported over OTLP | bytecode modification | Spring auto-configuration |
| Metric/span names | Micrometer names; OTel names opt-in since 4.2 | OTel conventions only | OTel conventions only |
| Code change | dependency + config | none | dependency + config |
| Logs over OTLP | add the Logback appender yourself | included (paraphrase) | included (paraphrase) |
| Weak spot | JDBC spans need the separate `datasource-micrometer` project | version coupling, native image, AOT cache, other agents | alpha transitive dependencies; docs name only Boot "2.6+ and 3.1+" |
| Recommended by | **Spring**: "our favorite option" | **OpenTelemetry**: "The default choice" | OpenTelemetry, only for listed cases |

The two projects recommend different defaults. Exact quotes in S3, S4 and Part D.

---

# Part B. Verified minimal setup, and the traps it exposed

**Conditions:** 2026-12-24; Spring Boot 4.2.1; Java 25.0.5.1 (Liberica); macOS; one controller calling itself through `RestClient`, one `@Async` method, H2 + HikariCP; 30 sequential requests; backend `grafana/otel-lgtm:0.44.0`. A functional check, **not** a performance measurement. Not covered: Kafka, WebFlux/Reactor, Kubernetes, Spring Security, the Java agent, Alloy, tail sampling.

## B1. Configuration that delivered all three signals

```yaml
spring:
  application:
    name: demo                       # becomes service.name
  task:
    execution:
      propagate-context: true        # trace context into @Async
server:
  tomcat:
    mbeanregistry:
      enabled: true                  # tomcat_threads_*
management:
  endpoints:
    web:
      exposure:
        include: health,prometheus,metrics
  opentelemetry:
    otlp:
      endpoint: http://localhost:4318   # base URL, one place for all signals (4.2+)
  tracing:
    sampling:
      probability: 1.0               # development only; the default is 0.1
  metrics:
    distribution:
      percentiles-histogram:
        "[http.server.requests]": true
      slo:
        "[http.server.requests]": 200ms,500ms
```
(The test mapped the container's 4318 to another host port and used `management.otlp.metrics.export.step: 5s` to shorten the wait.)

For logs over OTLP, add the appender dependency, this `logback-spring.xml`, and an initializer bean:

```xml
<configuration>
  <include resource="org/springframework/boot/logging/logback/defaults.xml"/>
  <include resource="org/springframework/boot/logging/logback/structured-console-appender.xml"/>
  <appender name="OTEL" class="io.opentelemetry.instrumentation.logback.appender.v1_0.OpenTelemetryAppender"/>
  <root level="INFO">
    <appender-ref ref="CONSOLE"/>
    <appender-ref ref="OTEL"/>
  </root>
</configuration>
```
```java
@Component
class OpenTelemetryAppenderInitializer implements InitializingBean {
    private final OpenTelemetry openTelemetry;
    OpenTelemetryAppenderInitializer(OpenTelemetry openTelemetry) { this.openTelemetry = openTelemetry; }
    @Override public void afterPropertiesSet() { OpenTelemetryAppender.install(this.openTelemetry); }
}
```
Result: traces in Tempo (`{resource.service.name="demo"}`), metrics in Prometheus, logs in Loki (`{service_name="demo"}`).
Simpler route for beginners: skip the appender, print JSON to stdout with `logging.structured.format.console`, and let a collector (Alloy) ship it.

## B2. Traps, all observed

1. **`RestClient.Builder` is missing with only `starter-webmvc`.** Startup failed: "required a bean of type 'org.springframework.web.client.RestClient$Builder' that could not be found." Adding `spring-boot-starter-restclient` fixed it. The tempting workaround, `RestClient.create()`, silently breaks trace propagation (docs warning, S2).
2. **`@Async` loses the trace ID by default.** The worker's log line had an empty correlation field; with `propagate-context: true` it carried the request's trace ID.
3. **The container's 500 log line has no trace ID.** For an uncaught exception, Tomcat logs `Servlet.service() ... threw exception` outside the observation scope, so the line you most want to correlate is blank. This matches the Framework docs (S5). Fix (inference): log in an `@ExceptionHandler`/`@RestControllerAdvice`, which runs inside the scope.
4. **Log lines have a trace ID even when the trace was not sampled.** At the default 10%, most IDs copied from a log will not be found in Tempo.
5. **OTLP metrics are pushed even if you never asked.** With `starter-opentelemetry` and no endpoint, the app logged "Publishing metrics for OtlpMeterRegistry every 5s to http://localhost:4318/v1/metrics" and then an ERROR and a WARN, "Failed to publish metrics to OTLP receiver", at the first interval (default interval: 1 minute). If you scrape Prometheus instead, set `management.otlp.metrics.export.enabled=false`.
6. **A custom `logback-spring.xml` that includes `base.xml` silently ignores `logging.structured.format.console`.** Plain text came out, with no warning. Including `structured-console-appender.xml` fixed it.
7. **`/actuator/prometheus` returns 404** until the registry is on the classpath *and* the endpoint is exposed.

## B3. The same metric has different names depending on the route

| Route | Name in Prometheus (observed) |
|---|---|
| Scrape `/actuator/prometheus` | `http_server_requests_seconds_count` |
| OTLP push, defaults | `http_server_requests_milliseconds_count` |
| OTLP push + `management.otlp.metrics.export.base-time-unit=seconds` + OTel conventions | `http_server_request_duration_seconds_count` |

Other names also differ (`jvm_threads_live_threads` scraped, `jvm_threads_live` over OTLP; `..._max_milliseconds` instead of `..._milliseconds_max`). Copied dashboards and alerts will show "No data". **The book should pick one route and use it for every PromQL example.**

## B4. Histogram cost
With `percentiles-histogram: true` plus two SLO buckets, one route/status combination produced **71 `_bucket` series** (including `+Inf` and the two SLO buckets), plus `_count`, `_sum`, `_max`. Without a histogram it is 3 series. Whole app without histograms: 129 series.

---

# Part C. Sources by topic

Reliability: High = official docs/spec/source/release notes or a company engineering blog; Medium = vendor blog or secondary.

## C1. Spring Boot and OpenTelemetry

### S1. Spring Boot 4.2.1 reference: Observability
- https://docs.spring.io/spring-boot/reference/actuator/observability.html (raw source at tag v4.2.1)
- Spring team, 2026-12-18. High
- Quotes:
  > "Observability is the ability to observe the internal state of a running system from the outside. It consists of the three pillars: logging, metrics and traces."

  > "Low cardinality tags will be added to metrics and traces, while high cardinality tags will only be added to traces."

  > "If you're working with @Async methods and the AsyncTaskExecutor is auto-configured, you have to opt-in for context propagation using the spring.task.execution.propagate-context property."

  > "Spring Boot does not provide automatic exporting of OpenTelemetry metrics or logs. Exporting OpenTelemetry traces is only auto-configured when used together with Micrometer Tracing."

  > "We strongly recommend using the Micrometer Observation or Tracing API instead of using the OpenTelemetry API directly."
- Use: setup, instrumentation, context propagation

### S2. Spring Boot 4.2.1 reference: Tracing, Metrics, Endpoints, Logging, Graceful shutdown
- https://docs.spring.io/spring-boot/reference/actuator/tracing.html, `.../metrics.html`, `.../endpoints.html`, `.../features/logging.html`, `.../web/graceful-shutdown.html`
- Spring team, 2026-12-18. High
- Quotes:
  > "By default, Spring Boot samples only 10% of requests to prevent overwhelming the trace backend."

  > "If you create the RestClient or the WebClient without using the auto-configured builders, automatic trace propagation won't work!"

  > "If you are using Micrometer Tracing, Spring Boot will include correlation IDs in your logs by default."

  > "Since Endpoints may contain sensitive information, you should carefully consider when to expose them."

  > "The "liveness" probe should not depend on health checks for external systems. If the liveness state of an application is broken, Kubernetes tries to solve that problem by restarting the application instance. This means that if an external system (such as a database, a Web API, or an external cache) fails, Kubernetes might restart all application instances and create cascading failures."

  > "Graceful shutdown is enabled by default with all three embedded web servers (Jetty, Reactor Netty, and Tomcat)"
- Default correlation format: `[traceId-spanId]`, for example `[803B448A0489F84084905D3093480352-3425F23BB2432450]`.
- Readiness (paraphrase): Boot adds no external checks to readiness; including a dependency shared by all instances can take every instance out of service, so it is a judgement call.
- Kubernetes shutdown (how-to, deployment/cloud): use a `preStop` sleep, because "there is a window during which traffic can be routed to a pod that has also begun its shutdown processing." On Kubernetes 1.32+: `lifecycle.preStop.sleep.seconds: 10`. The termination grace period defaults to 30 s, the same as Boot's per-phase timeout, so raise `terminationGracePeriodSeconds` when a preStop sleep is added (the arithmetic is inference).
- Use: tracing, health, security, shutdown

### S3. "OpenTelemetry with Spring Boot"
- https://spring.io/blog/2025/11/18/opentelemetry-with-spring-boot/
- Moritz Halbritter (Spring team), 2025-11-18. High. Written for 4.0; the properties for one shared endpoint and OTel conventions (4.2) are newer
- Quotes:
  > "We may be biased, but this is our favorite option to get observability in a Spring Boot application."

  > "The main problem with that approach is that the Java agent has to closely match your library versions because the agent modifies their bytecode."

  > "However, they note that the OpenTelemetry Java Agent is their default choice of instrumenting and that the starter should only be used if the agent can't be used. Also, while the starter itself is marked as stable, it pulls in dependencies with an alpha suffix."
- Use: choosing the integration route

### S4. OpenTelemetry docs: Spring Boot starter; Java agent
- https://opentelemetry.io/docs/zero-code/java/spring-boot-starter/ , https://opentelemetry.io/docs/zero-code/java/agent/getting-started/
- OpenTelemetry, read 2026-12-24 (main branch). High
- Quotes:
  > "The default choice for instrumenting Spring Boot applications is the OpenTelemetry Java agent with bytecode instrumentation: More out of the box instrumentation than the OpenTelemetry starter"

  > "The OpenTelemetry Spring Boot starter works with Spring Boot 2.6+ and 3.1+, and Spring Boot native image applications."
- The starter is suggested for native images, startup overhead, a conflicting agent, or configuration in Spring files (paraphrase).
- Boot 4 is not named in the compatibility sentence. We did not test it.
- Run: `java -javaagent:path/to/opentelemetry-javaagent.jar -Dotel.service.name=your-service-name -jar myapp.jar`

### S5. Spring Framework 7.1.1 reference: Observability support
- https://docs.spring.io/spring-framework/reference/integration/observability.html (tag v7.1.1)
- 2026-12-17. High
- Quotes:
  > "Because the instrumentation is done at the Servlet Filter level, the observation scope only covers the filters ordered after this one as well as the handling of the request. Typically, Servlet container error handling is performed at a lower level and won't have any active observation or span."

  > "Client errors (4xx) and exceptions handled by your own @ExceptionHandler methods are not recorded."
- Second quote is about recording the observation as an *error*. A handled exception still has its `status`, but `error="none"`. **So alert on `outcome`/`status`, not on `error`** (inference).

### S6. "Instrumenting Spring Boot 4 with the OpenTelemetry starter and Micrometer"
- https://www.cncf.io/blog/2026/12/17/instrumenting-spring-boot-4-with-the-opentelemetry-starter-and-micrometer/
- Aditya Reddy (OpenTelemetry Browser SIG approver), 2026-12-17. High
- Quotes:
  > "Spring Boot's spring-boot-starter-opentelemetry and the OpenTelemetry community's opentelemetry-spring-boot-starter configure different instrumentation paths, so choose one before copying dependencies or properties."

  > "Check metric names, units, attributes, sampling, and parent relationships during migration, even when telemetry is reaching the backend."
- Use: independent support for B3 and for choosing one route

### S7. Spring Boot 4.0, 4.1 and 4.2 release notes
- https://github.com/spring-projects/spring-boot/wiki (release notes, migration guide, configuration changelogs)
- Spring team; last edited 2026-12-21. High. Content is in A4.

## C2. What to observe

### S8. Google SRE Book, ch. 6 "Monitoring Distributed Systems"
- https://sre.google/sre-book/monitoring-distributed-systems/
- Rob Ewaschuk, ed. Betsy Beyer; 2016. High (classic)
- Quotes:
  > "The four golden signals of monitoring are latency, traffic, errors, and saturation. If you can only measure four metrics of your user-facing system, focus on these four."

  > "Latency increases are often a leading indicator of saturation."

  > "If you run a web service with an average latency of 100 ms at 1,000 requests per second, 1% of requests might easily take 5 seconds."

  > "The "what's broken" indicates the symptom; the "why" indicates a (possibly intermediate) cause."

  > "Every time the pager goes off, I should be able to react with a sense of urgency. I can only react with a sense of urgency a few times a day before I become fatigued."

  > "Every page should be actionable."
- The 100 ms / 5 s example is illustrative, not a measurement.

### S9. "The RED Method: How to Instrument Your Services"
- https://grafana.com/blog/2018/08/02/the-red-method-how-to-instrument-your-services/
- Grafana Labs, reporting Tom Wilkie's talk, 2018-08-02/03. High
- Definition: "Rate (the number of requests per second)", "Errors (the number of those requests that are failing)", "Duration (the amount of time those requests take)"
- Quote:
  > "It's like the RED Method is about caring about your users and how happy they are," Tom said, "and the USE Method is about caring about your machines and how happy they are. It's really just two different views on the same system."

### S10. "The USE Method"
- https://www.brendangregg.com/usemethod.html
- Brendan Gregg, undated page (first published 2012, paraphrase). High (classic)
- Quotes:
  > "For every resource, check utilization, saturation, and errors."

  > "saturation: the degree to which the resource has extra work which it can't service, often queued"
- Good Spring fit (inference): a connection pool is a resource. Utilization = `hikaricp_connections_active / hikaricp_connections_max`; saturation = `hikaricp_connections_pending`; errors = `hikaricp_connections_timeout_total`.

### S11. Kakao Pay: slow responses right after deployment (case study)
- https://tech.kakaopay.com/post/jvm-warm-up/ ("배포 직후 발생하는 응답 지연을 해결하기 위한 여정 (feat. JVM 웜업)")
- Kakao Pay, developer "에덴 (Eden)", 2026-02-25. High
- Story: DB connection timeouts appeared after each deployment. Raising the HikariCP pool from 30 to 50 did not help. Actuator's HikariCP metrics in Grafana showed connection *usage* and *acquire* time rising only right after deployment, together with CPU and memory. The cause was a cold JVM; warm-up requests fixed it.
- Quotes:
  > "connectionTimeout이 발생했던 순간을 hikariCP 메트릭으로 확인해 본 결과, 30개 connection 모두 Active 상태인 점을 확인할 수 있었습니다."

  translation: "Checking the HikariCP metrics for the moment the connectionTimeout occurred, we could confirm that all 30 connections were Active."

  > "커넥션 타임아웃은 커넥션 문제가 아닐 수도 있다."

  translation: "A connection timeout may not be a connection problem."

  > "해당 메트릭을 그라파나 대시보드에서 살펴봤을 때, 배포 직후에만 Connection usage time과 acquire time이 증가하는 구체적인 단서를 얻을 수 있었습니다."

  translation: "Looking at those metrics on the Grafana dashboard, we got a concrete clue: connection usage time and acquire time increased only right after deployment."
- Number: after warm-up, connection usage time stayed within 2 ms for real user requests (their service, their graph; no load figure given).
- Use: **best opening or closing case for the book.** Same stack, a default metric, and a symptom/cause lesson.

## C3. How metrics work

### S12. Prometheus docs: Histograms and summaries
- https://prometheus.io/docs/practices/histograms/ (read 2026-12-24). High
- Quotes:
  > "averaging the quantiles yields statistically nonsensical values." (example: `avg(http_request_duration_seconds{quantile="0.95"}) // BAD!`)

  > "histogram_quantile(0.95, sum by (le) (rate(http_request_duration_seconds_bucket[5m]))) // GOOD."

  > "Note that this expression strictly requires a bucket boundary configured at 0.3. If the histograms involved do not have a bucket with that boundary, no interpolation is applied. Instead of an estimation, no result is returned at all."

  > "If you can, use native histograms and prefer them over both classic histograms and summaries."
- The third quote is why `management.metrics.distribution.slo` matters: it guarantees an exact `le` bucket (`le="0.5"` observed for `500ms`).
- Error example (docs): with classic buckets 0.2 and 0.3, any quantile inside that bucket is interpolated between 200 ms and 300 ms, even if all requests really took about 220 ms.

### S13. Prometheus docs: `rate()`, `histogram_quantile()`, labels
- https://prometheus.io/docs/prometheus/latest/querying/functions/ (tag v3.17.0), https://prometheus.io/docs/practices/naming/, https://prometheus.io/docs/practices/instrumentation/
- High
- Quotes:
  > "always take a rate() first, then aggregate. Otherwise rate() cannot detect counter resets when your target restarts."

  > "Since the le label is required by histogram_quantile() to deal with classic histograms, it has to be included in the by clause."

  > "it assumes a uniform distribution of observations within the bucket (also called linear interpolation)."

  > "Do not use labels to store dimensions with high cardinality (many different label values), such as user IDs, email addresses, or other unbounded sets of values."

  > "As a general guideline, try to keep the cardinality of your metrics below 10, and for metrics that exceed that, aim to limit them to a handful across your whole system."
- Recipes in Spring names (scrape route):
  - Rate: `sum by (uri) (rate(http_server_requests_seconds_count[5m]))`
  - Error ratio: `sum(rate(http_server_requests_seconds_count{outcome="SERVER_ERROR"}[5m])) / sum(rate(http_server_requests_seconds_count[5m]))`
  - p95: `histogram_quantile(0.95, sum by (le, uri) (rate(http_server_requests_seconds_bucket[5m])))`
  - Share under 500 ms: `sum(rate(http_server_requests_seconds_bucket{le="0.5"}[5m])) / sum(rate(http_server_requests_seconds_count[5m]))`
- Pitfall (inference): if no 5xx series exists yet, the error-ratio numerator is empty, so the panel shows "No data" rather than 0.

### S14. Micrometer 1.18.1 docs: Histograms and percentiles; high cardinality tags detector
- https://docs.micrometer.io/micrometer/reference/concepts/histogram-quantiles.html , `.../high-cardinality-tags-detector.html`
- High
- Quotes:
  > "publishPercentiles: Used to publish percentile values computed in your application. These values are non-aggregable across dimensions."

  > "By default, the generator yields 276 buckets, but Micrometer includes only those that are within the range set by minimumExpectedValue and maximumExpectedValue, inclusive. Micrometer clamps timers by default to a range of 1 millisecond to 1 minute, yielding 73 histogram buckets per timer dimension."

  > "each unique combination creates a new Meter, potentially leading to millions of time series and excessive memory consumption."
- Tools: `HighCardinalityTagsDetector`; `MeterFilter.ignoreTags("userId")`; `MeterFilter.maximumAllowableTags("http.requests", "uri", 100, MeterFilter.deny())`.

### S15. Cloudflare: "How Cloudflare runs Prometheus at scale"
- https://blog.cloudflare.com/how-cloudflare-runs-prometheus-at-scale/
- Cloudflare, 2023-03-03. High. Scale figures are from 2023
- Quotes:
  > "At the moment of writing this post we run 916 Prometheus instances with a total of around 4.9 billion time series."

  > "some metric suddenly adds a huge number of distinct label values, creates a huge number of time series, causes Prometheus to run out of memory and you lose all observability as a result."

  > "To avoid this it's in general best to never accept label values from untrusted sources."
- Average is about 5 million series per instance; the largest hold about 30 million.

### S16. Woowahan Bros: a cardinality leak inside the JVM (case study)
- https://techblog.woowahan.com/2628/ ("도움이 될수도 있는 JVM memory leak 이야기")
- 오민철 (Oh Min-cheol), Woowahan Bros (Baemin), 2019-05-24. High. **Old stack** (Netflix Servo, Zuul, RestTemplate); the lesson still holds, the library does not
- Quote:
  > "servo metrics 가 url pattern을 고유한 키로 수집을 하는데 find/ 이후 부분의 id 값이 계속 달라지기 때문에 메모리가 계속 쌓이는 것이었습니다."

  translation: "Servo metrics collects each URL pattern as a unique key, and because the id after `find/` kept changing, memory kept piling up."
- The bug: `restTemplate.getForObject(apiUrl + "/find/" + req.getId(), ...)`. The fix: pass the ID as a URI variable. Modern equivalent: `restClient.get().uri("/find/{id}", id)`. Boot now also caps URI tags at 100, but the label is still useless if the URL is concatenated.
- Use: cardinality chapter; a real production bug from one line of ordinary code

## C4. Logs, traces and context

### S17. W3C Trace Context
- https://www.w3.org/TR/trace-context/ . W3C Recommendation. High
- Example: `traceparent: 00-0af7651916cd43dd8448eb211c80319c-b7ad6b7169203331-01`
- Fields: version, trace-id (32 hex digits), parent-id (16 hex digits), trace-flags (2 hex digits; `01` = sampled).
  > "The current version of this specification (00) only supports a single flag called sampled."

### S18. OpenTelemetry docs: Sampling; tail sampling processor README
- https://opentelemetry.io/docs/concepts/sampling/ , https://github.com/open-telemetry/opentelemetry-collector-contrib/tree/main/processor/tailsamplingprocessor
- Read 2026-12-24. High
- Quotes:
  > "For example, you cannot ensure that all traces with an error within them are sampled with head sampling alone."

  > "Tail sampling is where the decision to sample a trace takes place by considering all or most of the spans within the trace."

  > "All spans for a given trace MUST be received by the same collector instance for effective sampling decisions."
- When to sample, per the docs: "You generate 1000 or more traces per second." When not to: "You generate very little data (tens of small traces per second or lower)."
- Interaction worth a warning (inference): Boot's default 10% head sampling drops 90% before the Collector sees it. Tail sampling for "keep all errors" needs `probability: 1.0` in the app.
- Minimal policy set (fields from the README):
```yaml
processors:
  tail_sampling:
    decision_wait: 10s
    policies:
      - name: errors
        type: status_code
        status_code: {status_codes: [ERROR]}
      - name: slow
        type: latency
        latency: {threshold_ms: 1000}
      - name: baseline
        type: probabilistic
        probabilistic: {sampling_percentage: 10}
```
(Not run.)

### S19. Loki docs: Promtail end of life; label best practices; OTLP; retention
- https://grafana.com/docs/loki/latest/send-data/promtail/ , `.../get-started/labels/bp-labels/` , `.../send-data/otel/` , `.../operations/storage/retention/`
- Grafana Labs, read 2026-12-24. High
- Quotes:
  > "Promtail is end of life (EOL) as of March 2, 2026. Commercial support has ended. No future support or updates will be provided. All future feature development will occur in Grafana Alloy."

  > "If you are dynamically setting labels, never use a label which can have unbounded or infinite values. This will always result in big problems for Loki."

  > "As a general rule, you should try to keep any single tenant in Loki to less than 100,000 active streams, and less than a million streams in a 24-hour period. These values are for HUGE tenants, sending more than 10 TB a day."
- So: `traceId` must not be a Loki label. Keep it in the JSON line or as structured metadata.
- Grafana Agent (Static, Flow, Operator) reached end of life on 2025-11-01.

### S20. Tempo 3.0 release notes
- https://grafana.com/docs/tempo/latest/release-notes/v3-0/ . High
- "In microservices mode, a Kafka-compatible system provides durable buffering between ingestion and downstream components. In monolithic mode, Tempo runs all components in-process without Kafka."
- Beginners should use monolithic mode. Configuration in 2.x tutorials may not apply.

### S21. Context propagation: Reactor and Spring Kafka
- https://projectreactor.io/docs/core/release/reference/advanced-contextPropagation.html ; https://docs.spring.io/spring-kafka/reference/kafka/micrometer.html (tag v4.2.1). High

| Boundary | What to do (Boot 4.2) |
|---|---|
| HTTP, outgoing | inject the auto-configured `RestClient.Builder` / `WebClient.Builder` |
| `@Async`, auto-configured executor | `spring.task.execution.propagate-context=true` |
| `@Async`, your own executor | register a `ContextPropagatingTaskDecorator` bean |
| Virtual threads | same property; observed working with `spring.threads.virtual.enabled=true` |
| Reactor | `spring.reactor.context-propagation=auto` (Reactor's `Hooks.enableAutomaticContextPropagation()`) |
| Kafka | `spring.kafka.template.observation-enabled=true` and `spring.kafka.listener.observation-enabled=true` |
| Raw `new Thread(...)`, `CompletableFuture` on the common pool | nothing is automatic; wrap the task or use a managed executor (inference) |

  > "Set observationEnabled to true on the KafkaTemplate and ContainerProperties to enable observation; this will disable Micrometer Timers because the timers will now be managed with each observation." (Spring Kafka)

### S22. Exemplars
- Boot metrics docs (S2) and https://prometheus.io/docs/prometheus/latest/feature_flags/#exemplars-storage . High
- Needs tracing on the classpath, `--enable-feature=exemplar-storage` in Prometheus, and the OpenMetrics format.
- Observed line (requires `Accept: application/openmetrics-text`): `http_server_requests_seconds_count{...uri="/orders/{id}"} 30 # {span_id="8fbfdb0d2e85a4cd",trace_id="029c3e1452a058b806bff8c7be97513f"} 0.004080291 1798080765.532`

### S23. LINE: log tracing with Zipkin in the ads platform (case study)
- https://engineering.linecorp.com/ko/blog/line-ads-msa-opentracing-zipkin/
- 김용훈 (Kim Yong-hun), LINE, 2021-04-16. High. Uses Spring Cloud Sleuth and B3 headers, **replaced by Micrometer Tracing and W3C in Boot 3+**
- Quote:
  > "트레이싱 기술을 적용하지 않았다면 traceId(24f160ed64c95ac1)를 얻을 수 없기 때문에 위 로그에서 쓸만한 정보는 시각(2021-04-05 19:10:28.557)과 스레드 이름(http-nio-8082-exec-2) 정도입니다."

  translation: "Without tracing we could not get the traceId (24f160ed64c95ac1), so the only useful information in the log above would be the time (2021-04-05 19:10:28.557) and the thread name (http-nio-8082-exec-2)."
- Use: before/after motivation for trace IDs in logs

### S24. Woowahan Bros: MDC in a reactive service (case study)
- https://techblog.woowahan.com/2667/ ("배달의민족 최전방 시스템! '가게노출 시스템'을 소개합니다.")
- Woowahan Bros, 2020-02-19. High. Hand-written MDC lifter; Boot 3+ replaces it with `spring.reactor.context-propagation=auto`
- Quote:
  > "대부분의 MDC 동작은 Thread 를 중심으로 작성됩니다. 전통적인 Thread Model 에서는 요청부터 응답이 같은 Thread 로 수행되기 때문에 MDC를 사용하기 쉬웠지만, Asynchronous NIO 기반의 Reactor 에서는 하나의 요청에서도 수십번 Thread 탈바꿈이 일어나게 됩니다."

  translation: "Most MDC behaviour is built around the thread. In the traditional thread model a request runs on the same thread from start to response, so MDC was easy to use, but in Reactor, based on asynchronous NIO, a single request switches threads dozens of times."
- They ran Micrometer metrics with InfluxDB and Grafana rather than Prometheus.

### S25. Toss: tracing and dependency visibility (case studies)
- Toss Payments, "토스페이먼츠의 Observability", SLASH 23 talk (2023), 하태호 (Ha Tae-ho): https://toss.tech/article/27044 . **Only the abstract was read**; the content is in the video and slides
  > "안정적인 서비스 운영을 위해 분산 추적 체계와 로그를 기반으로 구성한 'Observability 체계'를 소개합니다."

  translation: "We introduce the 'observability system' we built on distributed tracing and logs in order to operate our service reliably."
- Toss Securities, "MSA 환경 Observability 높이기", 강병수 (Kang Byeong-su), 2025-09-19: https://toss.tech/article/MSA-observability . High
  - Scale: 10,000 service pods use 1,000 Kafka topics; over 1 million requests per second. Broker request logs were sampled at 0.1%, so they logged 100% of a few low-volume API types instead of everything.
  - Use: short sidebar on "sample by choosing *what* to keep". Too advanced for the main text.

## C5. Alerting, SLOs, dashboards, runbooks

### S26. Google SRE Workbook, ch. 5 "Alerting on SLOs"
- https://sre.google/workbook/alerting-on-slos/ . Google, 2018. High
- Quotes:
  > "Burn rate is how fast, relative to the SLO, the service consumes the error budget."

  > "We recommend 2% budget consumption in one hour and 5% budget consumption in six hours as reasonable starting numbers for paging, and 10% budget consumption in three days as a good baseline for ticket alerts."

  > "A good guideline is to make the short window 1/12 the duration of the long window"

**Table 5-8, recommended parameters for a 99.9% SLO (30-day period):**

| Severity | Long window | Short window | Burn rate | Error budget consumed |
|---|---|---|---|---|
| Page | 1 hour | 5 minutes | 14.4 | 2% |
| Page | 6 hours | 30 minutes | 6 | 5% |
| Ticket | 3 days | 6 hours | 1 | 10% |

**Table 5-4, burn rate and time to exhaustion (99.9% SLO, 30 days):** 1 = 0.1% errors = 30 days; 2 = 0.2% = 15 days; 10 = 1% = 3 days; 1,000 = 100% = 43 minutes.

- Arithmetic: 14.4 = 2% x (720 h / 1 h); 6 = 5% x (720 h / 6 h); 1 = 10% x (720 h / 72 h).
- Low traffic warning: at 10 requests per hour, one failure is a 10% hourly error rate.
  > "For a 99.9% SLO, this request constitutes a 1,000x burn rate and would page immediately, as it consumed 13.9% of the 30-day error budget."

  **Note:** 10% / 0.1% is 100x, not 1,000x. The original text says 1,000x. The 13.9% is right (1 of 7.2 allowed failures in 7,200 requests). Use our own arithmetic rather than this sentence.
- Use: start juniors with one simple alert (error ratio above a threshold for N minutes), then burn rate

### S27. Prometheus docs: Alerting
- https://prometheus.io/docs/practices/alerting/ . High
- Quotes:
  > "keep alerting simple, alert on symptoms, have good consoles to allow pinpointing causes, and avoid having pages where there is nothing to do."

  > "Aim to have as few alerts as possible, by alerting on symptoms that are associated with end-user pain rather than trying to catch every possible way that pain could be caused."

  > "It is important to have confidence that monitoring is working."

### S28. Grafana docs: dashboard best practices; SRE Book on playbooks
- https://grafana.com/docs/grafana/latest/dashboards/build-dashboards/best-practices/ , https://sre.google/sre-book/introduction/ . High
- Quotes:
  > "A dashboard should tell a story or answer a question"

  > "Dashboards should reduce cognitive load, not add to it"

  > "thinking through and recording the best practices ahead of time in a "playbook" produces roughly a 3x improvement in MTTR as compared to the strategy of "winging it."" (SRE Book, ch. 1)
- The 3x figure is Google's internal experience; no data or method is given.
- Layout from the docs: RED with rate and errors on the left, latency on the right, one row per service.

### S29. LY Corporation (LINE Yahoo): adopting SLI/SLO (case study series)
- Part 1: https://techblog.lycorp.co.jp/ko/sli-and-slo-for-improving-reliability-1 (2025-02-21); Part 3: https://techblog.lycorp.co.jp/ko/sli-and-slo-for-improving-reliability-3 (2026-04-22). High
- Quotes:
  > "오류 예산이란 SLO를 기준으로 계산된 장애 또는 서비스 안정성 저하를 어디까지 허용할 수 있는지 정의한 값입니다."

  translation: "An error budget is a value, calculated from the SLO, that defines how much failure or loss of service stability can be tolerated."

  > "이 단계의 핵심은 대시보드에 너무 많은 정보를 담기보다는 수치나 색을 이용해 단순화해서 전체 상황을 한눈에 빠르게 파악할 수 있도록 제공하는 것입니다."

  translation: "The key at this step is not to put too much information on the dashboard, but to simplify it with numbers and colours so the overall situation can be grasped quickly at a glance."
- **Window differs from Google's:** 99.9% over a **28-day** rolling window = 40.32 minutes. Over 30 days it is 43.2 minutes. State the window whenever you give the minutes.

### S30. Woowahan Bros: "First Action" and the incident lifecycle (case study)
- https://techblog.woowahan.com/25189/ . Woowahan Bros SRE, 2026-02-03. High
- Quotes:
  > "이는 알람 발생만으로는 실제 대응이 시작되지 않기 때문입니다."

  translation: "This is because an alarm firing does not by itself start the actual response." (why they count time to acknowledge inside MTTD)

  > "장애 대응의 성패를 개인의 역량이나 경험에 맡기지 않고 시스템과 프로세스로 결정되게 만든다."

  translation: "Make the success of incident response depend on systems and processes, not on an individual's skill or experience."
- When MTTD is long they check: monitoring coverage and thresholds, signals missed because of alarm noise, and whether acknowledgements are recorded (paraphrase).

## C6. Operations: security, personal data, cost

### S31. Actuator exposure
- **Wiz**, https://www.wiz.io/blog/spring-boot-actuator-misconfigurations , 2024-12-16. Medium-High (security vendor, own customer data)
  - "According to Wiz data, 60% precent of cloud environments have at least one instance of Spring Boot Actuator, while 11% of such environments have instances that are publicly exposed to the Internet" (typo in the original). Denominators: first all cloud environments Wiz sees, then those that contain Actuator.
  - "According to Wiz data, 2.3% of exposed Spring Boot Actuator instances in cloud environments have their heap dump endpoint exposed without authentication." 4% for `env`. Denominator: *exposed* instances.
- **CVE-2026-59409**, https://spring.io/security/cve-2026-59409 , 2026-11-19, severity Medium:
  > "When running on a HotSpot JVM, calling the Actuator's heapdump endpoint causes it to write the JVM's heap to a temporary file that can be read by other users."
  - Affected: 4.1.0-4.1.2, 4.0.0-4.0.9, 3.5.0-3.5.17, 3.0.0-3.4.18, 2.7.35 and earlier. OSS fixes: **4.1.3 and 4.0.10**. For 3.5 the fix (3.5.18) is "Enterprise Support Only", so 3.x has no free fix.
- **Woowahan Bros security**, "Actuator 안전하게 사용하기", https://techblog.woowahan.com/9232/ , 2022-10-27. High
  > "Actuator endpoint expose(노출)가 필요한 경우, 꼭 필요한 것만 include하여 화이트리스트 형태로 운영한다. 또한 asterisk(*)를 이용하여 include하지 않는다."

  translation: "When Actuator endpoints must be exposed, include only the ones you truly need and run it as an allowlist. Also, do not include with an asterisk (*)."
  - Also recommends a separate management port and a changed base path. **Its property `management.endpoints.enabled-by-default` is replaced by `management.endpoints.access.default` (3.4+).**

### S32. OWASP Logging Cheat Sheet
- https://cheatsheetseries.owasp.org/cheatsheets/Logging_Cheat_Sheet.html (read 2026-12-24). High
- Under "Data to exclude", items that "should usually not be recorded directly in the logs, but instead should be removed, masked, sanitized, hashed, or encrypted" include: "Session identification values", "Access tokens", "Sensitive personal data and some forms of personally identifiable information (PII)", "Authentication passwords", "Database connection strings", "Bank account or payment card holder data".
- Spring side: `logging.structured.json.exclude` or a `StructuredLoggingJsonMembersCustomizer`. The OTel Logback appender exports no MDC entries unless asked, and its README warns: "Captured MDC attributes may contain sensitive information."
- Traces leak too (inference): `http.url` is a high-cardinality key on HTTP spans, so query strings end up in the trace store.
- Cost levers, in order of effect (inference from S13, S18, S19): fewer series, histograms only where needed, trace sampling, shorter log retention. Loki keeps logs forever by default; Prometheus keeps 15 days.

## C7. Further directions (brief)

### S33. Profiling, eBPF, virtual threads, running the stack
- **Pyroscope Java agent**: `io.pyroscope:agent:2.9.2`, usable from code or as a `-javaagent`; can use JFR format. https://grafana.com/docs/pyroscope/latest/configure-client/language-sdks/java/
- **OBI (OpenTelemetry eBPF Instrumentation)**: "OBI v1.0.0 is the first stable release." Linux kernel 5.8+ (RHEL family 4.18+ with backports). HTTP/gRPC traces and RED metrics with no code change. https://opentelemetry.io/docs/zero-code/obi/
- **JFR and virtual threads**: JEP 491 (Java 24) "will eliminate nearly all cases of virtual threads being pinned to platform threads". https://openjdk.org/jeps/491
- **Netflix, "Java 21 Virtual Threads - Dude, Where's My Lock?"** (2024-07-29): services on Java 21, Spring Boot 3 and embedded Tomcat stopped responding after virtual threads were enabled (**paraphrase from secondary summaries; the original blocked access, and the summaries disagree on the root cause**). Do not state the cause.
- **LY Corporation's metrics platform**: outgrew MySQL, built its own time-series database, and has added over 200 billion metrics/day year on year since 2019. https://techblog.lycorp.co.jp/ko/the-evolution-of-the-ly-observability-platform (2026-02-04). Shows what "running the stack itself" becomes.
- **Monitor the monitoring**: S27, "Metamonitoring".
- **Karrot (당근)**: a 2026 SRE Day session title mentions replacing Grafana and handing alerts to agents. Title only; not usable as evidence.

---

# Part D. Where sources disagree

| Topic | Source A | Source B | Suggested handling |
|---|---|---|---|
| Default OTel route for Spring Boot | OpenTelemetry: the Java agent is "The default choice" (S4) | Spring: its own starter is "our favorite option" (S3) | Present both. Use the Spring starter in examples; give the agent a half page |
| Property for exemplars | 4.1 release notes: `management.tracing.exemplars.filter` | 4.1 changelog, 4.2.1 docs and source: `management.tracing.exemplars.include` | Use `include` |
| Histogram buckets per timer | Micrometer docs: 73 | Observed: 71 `_bucket` lines including `+Inf` and 2 SLO buckets | Say "about 70" |
| `uri` tag for 404 | Framework docs: `NOT_FOUND` | Observed on Boot 4.2.1: `uri="/**"` (the static resource handler matched) | Do not promise `NOT_FOUND` |
| Default web exposure | Wiz (2024): `/health` and `/info` | Boot 4.2.1 docs: `health` only | Follow the Boot docs |
| 99.9% in minutes | LY: 40.32 (28 days) | 43.2 (30 days, Google's window) | Always state the window |
| Ticket alerts | Workbook Table 5-8: 3 days / 6 hours / 1x | Workbook sample code adds 24 h / 2 h / 3x | Use the table; mention the extra rule only if needed |
| Low-traffic burn rate | Workbook text: 1,000x | Arithmetic: 10% / 0.1% = 100x | Use the arithmetic |
| Histogram type | Prometheus: prefer native histograms | Boot/Micrometer property `percentiles-histogram` gave classic buckets in our scrape | Teach classic; one line on native |

---

# Part E. Collection limits

- **Quote check:** every block quote (`> "..."`) was matched against the saved original on 2026-12-24. Short quotes inside tables and bullets were copied from the same originals but not re-matched by script; fact-check those before printing.
- **Could not read:** the Netflix article (blocked; secondary summaries only), the Toss Payments SLASH 23 talk beyond its abstract.
- **Searched, nothing usable found:** Naver D2, Kakao (main tech blog), Coupang and Karrot posts on Spring Boot observability; Korean conference talks other than SLASH 23.
- **Not verified by running:** Kafka metric names and trace propagation, Reactor propagation, Kubernetes probes and preStop, the Java agent, the community starter with Boot 4, Alloy and tail-sampling configs, and the burn-rate rules against real traffic (syntax only).
- **Our test was functional:** no overhead, throughput or cost numbers should be drawn from it.
- **No independent benchmark** was found comparing overhead of the agent and the Spring starter. Do not claim one is faster.
- **Unversioned pages:** OpenTelemetry, Loki, Prometheus "practices" and OWASP pages were read as published on 2026-12-24 and may change.
- **Left out on purpose:** papers and community threads (other researchers cover them), personal tutorials, undated list articles.
