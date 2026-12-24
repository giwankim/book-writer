# Community Research: Observability for the Spring Boot Ecosystem

Collected 2026-12-24. Genre: tech-book. Reader: junior backend developer without production experience.

**How to read this file**

- Everything here is **community opinion, needs verification**, unless a line starts with "Docs check". One person's experience is not a general fact.
- Text in quotation marks was compared with the original page or API response. "Paraphrase" means I saw only a search tool's extraction, or I shortened it. Do not turn a paraphrase into a quote.
- `[...]` marks a cut inside a quote. Typos in quotes are the authors' own.
- Korean quotes are followed by an English line labelled **translation** (mine). Quote the Korean only from the original line.
- "Confirmed fix" means that the asker, a maintainer or an accepted answer confirmed it. I did not run any of the code.
- "Docs check" refers to the Spring Boot 4.1 property list (https://docs.spring.io/spring-boot/4.1/appendix/application-properties/index.html) read on 2026-12-24, unless another page is named.

## Fast index

| # | Pain point | Versions | Fix in one line |
|---|---|---|---|
| P1 | Trace ids vanish from logs after the Boot 4 upgrade | 4.0+ | Use a tracing starter, or the Brave/OTel auto-configuration module plus its bridge |
| P2 | Trace ids missing on Boot 3 | 3.0 to 3.x | Bridge dependency, correct MDC keys, and Reactor context propagation for WebFlux |
| P3 | Trace breaks at `@Async`, custom executors and `@Scheduled` | 3.x, 4.x | `ContextPropagatingTaskDecorator`; one property from 4.1 |
| P4 | Next service gets a new trace id | 3.x, 4.x | Inject the auto-configured client builder |
| P5 | Trace stops at Kafka | 3.x, 4.x | Turn on observation on both template and listener |
| P6 | No spans, only some spans, or duplicates | 3.x, 4.x | Check sampling, OTLP protocol/port, and that only one instrumentation is active |
| P7 | `/actuator/prometheus` returns 404 | 2.x to 4.x | Registry dependency and exposure, then config that is overridden |
| P8 | Cardinality explosion | all | Bounded tag values; ids go to logs and traces |
| P9 | Liveness probe checks the database | all | Liveness: process state only |
| P10 | Alert fatigue | all | Every alert needs an action |
| P11 | Log bill | all | No DEBUG root in production, no payload logging |
| P12 | Exposed Actuator endpoints | all, worst up to 1.5 | Never `include: "*"` on a public port |
| P13 | Averages hide slow requests | all | Histograms and percentiles |
| P14 | Customers report the outage first | all | Alert on user-facing symptoms |

---

## Part 1. First setup: where people get stuck

### P1. Trace ids disappear after moving from Boot 3 to Boot 4

The most version-specific pain found, and the best candidate for a warning box.

- Stack Overflow, msosa, 2025-11-26, 2,948 views, https://stackoverflow.com/questions/79830377
  > "After upgrading to Spring Boot 4 I don't see any span/trace ids in my logs where I used to"
- **Cause.** Auto-configuration was split into modules. `spring-boot-micrometer-tracing` alone has no real tracer. No error is logged.
- **Confirmed fix** (accepted answer, Geba, 2025-11-27, score 13, https://stackoverflow.com/a/79831045):
  > "Change spring-boot-micrometer-tracing to spring-boot-micrometer-tracing-brave."

  The same answer names the starter route: `spring-boot-starter-zipkin` (Brave) or `spring-boot-starter-opentelemetry` (OpenTelemetry).
- **Even start.spring.io got this wrong.** Moritz Halbritter (mhalbritter, Spring Boot team), 2025-12-02, https://github.com/spring-projects/spring-boot/issues/48249#issuecomment-3600646840
  > "This is a bug in start.spring.io, not in Spring Boot."
- **Second trap: the module does not bring the bridge.** cabbonizio opened https://github.com/spring-projects/spring-boot/issues/49276 on 2026-02-19 after adding the Brave module and still seeing no ids. The bridge is optional in the module; the starter brings everything. broeser, 2026-04-29, https://github.com/spring-projects/spring-boot/issues/49276#issuecomment-4341166347
  > "We read the migration guide, but without this topic we wouldn't have been able to resolve our issue."
- Paraphrase: the blog ReproFix reproduced this on 3.5.16 and 4.1.2 and found a `noopTracer` bean in the broken app, so printing the `Tracer` bean is a quick diagnosis (2026-11-06, https://reprofix.com/spring-boot-4-tracing-brave-module-trace-id-missing/).

**Other Boot 4 migration surprises**

- *Client builder bean not found.* `WebClient.Builder` could be injected in 3.5 but not in 4 without `spring-boot-starter-webclient`. PaulDMooney, 2026-01-15, https://github.com/spring-projects/spring-boot/issues/48293#issuecomment-3756793796
  > "Turns out it does not, and adding that dependency resolved the problem. Disregard me, I need to learn more about the modularity changes in Spring Boot 4."

  The danger: the tempting workaround, calling `WebClient.builder()` directly, compiles and silently loses trace propagation (P4).
- *OTLP metrics do nothing without the OpenTelemetry module.* Boot 4.1.1, m-kay, 2026-11-24, https://github.com/spring-projects/spring-boot/issues/52910. Fix confirmed there: add `org.springframework.boot:spring-boot-opentelemetry`, or use the starter.
- *App tries to reach a collector that does not exist.* Boot 4.0.1, Vijay, 2026-01-21, https://stackoverflow.com/questions/79872597. Jonatan Ivanov (Micrometer maintainer) answered with `management.tracing.export.otlp.enabled=false` (https://stackoverflow.com/a/79883117). The asker did not confirm it.

### P2. Trace ids missing on Boot 3

- codependent, 2023-04-08, 21,172 views, the most-viewed question in this set, https://stackoverflow.com/questions/75965216. Ids vanished after going from 3.0.2 to later 3.0.x patches. Accepted answer (Jonatan Ivanov, 2023-04-13): add the ids to `logging.pattern.level` by hand. **Old-version advice.** Current Boot versions put correlation ids in the default log pattern when Micrometer Tracing is active (https://docs.spring.io/spring-boot/reference/actuator/tracing.html).
- Sleuth leftovers: a pattern still using the old MDC keys. Geek_To_Learn, 2023-06-20, 10,815 views, https://stackoverflow.com/questions/76515018. Marcin Grzejszczak answered (https://stackoverflow.com/a/76515565):
  > "Change %X{X-B3-TraceId},%X{X-B3-SpanId} to %X{traceId},%X{spanId}"
- WebFlux: the longest thread found, 72 comments. sanderino666, 2022-11-26, https://github.com/spring-projects/spring-boot/issues/33372. Cause: reactive code changes threads. Fix discussed there: Reactor's automatic context propagation (`Hooks.enableAutomaticContextPropagation()`, Reactor 3.5.3+). Later Boot versions offer `spring.reactor.context-propagation=auto`. Some commenters still lost ids in `WebFilter`s.

### P3. The trace breaks at `@Async`

- rafal-dudek, 2023-03-16, Boot 3.0.3, https://github.com/spring-projects/spring-boot/issues/34622, titled "@Async annotation breaks Trace continuity".
- **Cause.** The trace context lives in a `ThreadLocal`; the task runs on another thread.
- **Confirmed fix.** bylidev, 2024-07-22, https://github.com/spring-projects/spring-boot/issues/34622#issuecomment-2243481536
  > "Solved adding task decorator as well, thanks !"

  with `executor.setTaskDecorator(new ContextPropagatingTaskDecorator());`
- **Why it is not the default.** Brian Clozel (bclozel, Spring team), 2024-07-22, https://github.com/spring-projects/spring-boot/issues/34622#issuecomment-2243465681
  > "Setting up context propagation by default for all executors would create significant overhead, even if the use case doesn't require it."
- **From Boot 4.1:** `spring.task.execution.propagate-context`. Docs check: listed in 4.1, default `false`; not found in the 4.0 list.
- **The hidden trap: the property covers only Boot's own executor.** Honi (eroke blog, Korean), 2026-10-29, https://eroke.io/blog/p40-07-trace-propagation/. Adding a second executor bean made Boot's default executor disappear; `@Async` fell back to `SimpleAsyncTaskExecutor` and the property had no effect.
  > "운영 코드에서 누군가 “배치용 실행기”를 하나 추가하면 똑같은 일이 앱 전체의 `@Async`에 일어나요."

  **translation:** "If someone adds one 'batch executor' to production code, the same thing happens to every `@Async` in the app."
- Hand-written ids: AIR (velog @wda067, Korean), 2025-01-30, shows a payment request and its confirmation email logged with two different UUIDs, then copies the MDC with a `TaskDecorator`. https://velog.io/@wda067/Spring-Boot-%EB%B9%84%EB%8F%99%EA%B8%B0-%EC%B2%98%EB%A6%AC-%EC%8B%9C-MDC-%EA%B0%92-%EC%9C%A0%EC%A7%80%ED%95%98%EA%B8%B0. A clear before/after for juniors.
- `@Scheduled` had no trace on Boot 3.0; Jonatan Ivanov says support arrived with Boot 3.2 / Framework 6.1 (https://stackoverflow.com/a/76376571).
- Raw feeling: lanmingle, 2025-04-01, https://github.com/spring-projects/spring-boot/issues/34622#issuecomment-2768840011
  > "Using Spring Cloud Sleuth only requires a simple configuration, and switching to Micrometer Tracing makes me very upset."

### P4. The next service gets a different trace id

- Prudvinath, 2023-10-19, Boot 3, 3,610 views, https://stackoverflow.com/questions/77326592. The bean was `return new RestTemplate();`.
- **Cause and fix.** Jonatan Ivanov's answer there: `new` gives a client that is not instrumented; build it from the injected `RestTemplateBuilder`. Note that the *accepted* answer adds Brave interceptors by hand; do not copy it. In another question (https://stackoverflow.com/questions/77233814) a user, Frode, reports that switching to the injected builder fixed it (paraphrase).
- mhalbritter, 2023-01-10, https://github.com/spring-projects/spring-boot/issues/33742#issuecomment-1377374529
  > "It works if you use the auto-configured `RestTemplateBuilder` or the `WebClient.Builder` to construct your `RestTemplate` or `WebClient`."
- Subtle variant: declaring your own `RestTemplateBuilder` bean replaces the auto-configured one and breaks propagation (https://stackoverflow.com/questions/75175018).

### P5. The trace stops at Kafka

- Bijesh CHandran, 2022-12-21, Boot 3, 13,232 views, https://stackoverflow.com/questions/74873384
  > "The traceID is added automatically when I make an API call using resttemplate between the producer and consumer, but the Kafka messages do not carry them."
- **Cause.** Gary Russell (Spring Kafka lead at the time), https://stackoverflow.com/a/74876701
  > "Spring for Apache Kafka does not enable tracing by default"
- **Confirmed fix.** Enable observation on the producer template *and* the listener container; the asker had missed the consumer side. Docs check: `spring.kafka.template.observation-enabled` and `spring.kafka.listener.observation-enabled`, both default `false`. A hand-made container factory needs `setObservationEnabled(true)` itself.
- **Still asked in 2025:** https://stackoverflow.com/questions/79694546 (no confirmed answer).
- **Batch listeners do not continue the trace, by design.** artembilan (Spring Kafka maintainer), 2025-04-28, https://github.com/spring-projects/spring-kafka/issues/3872#issuecomment-2835592254
  > "When it is a batch, every record in that batch really belongs to different traces."

### P6. No spans, too few spans, or everything twice

- **Too few: the sampling default.** Docs check: `management.tracing.sampling.probability` defaults to `0.1`, so a first test request usually produces no trace in the backend. Set `1.0` in development.
- **The property is ignored: wrong starter.** Tiago Leite, 2025-01, https://stackoverflow.com/questions/79371987. Brian Clozel's answer (https://stackoverflow.com/a/79372203):
  > "Your application is using the opentelemetry-spring-boot-starter which is not maintained by the Spring team."

  Two similarly named starters exist: `opentelemetry-spring-boot-starter` (OpenTelemetry, `otel.*`) and `spring-boot-starter-opentelemetry` (Spring, Boot 4+, `management.*`).
- **Export fails: gRPC port with an HTTP exporter.** Jonathan Chevalier, Boot 3.1, 2023-06, https://stackoverflow.com/questions/76435648. Endpoint was port 4317, error "Failed to export spans [...] Connection reset". Cause confirmed by the asker: Boot's exporter used HTTP. Usual pairing: 4318 with `/v1/traces` for HTTP, 4317 for gRPC. Property names differ between 3.x and 4.x.
- **Duplicate MDC fields** (`traceId` and `trace_id`): Micrometer Tracing and the OTel starter together. VladislavBakshanskij, 2025-05-17, https://github.com/open-telemetry/opentelemetry-java-instrumentation/issues/13873. Confirmed fix: `otel.instrumentation.logback-mdc.enabled=false` and `otel.instrumentation.logback-appender.enabled=false`; cleaner is to run one of the two.
- Paraphrase: two 2026 write-ups measured that the Java agent plus Micrometer Tracing records every request twice (https://maple.dev/guides/spring-boot-opentelemetry/, vendor; https://ankurm.com/opentelemetry-java-agent-vs-micrometer-tracing-spring-boot-4/).

### P7. `/actuator/prometheus` returns 404

Four separate causes, all with the same symptom:

1. **Registry dependency missing, and nothing in the log says so.** Jan Weinkauff, 2023-08, 7,089 views, https://stackoverflow.com/questions/76941009
   > "I forgot to add micrometer-registry-prometheus which resulted in a 404 status code when requesting /actuator/prometheus."
2. **Endpoint not exposed.** Only `health` is exposed over HTTP by default (Simon Martinelli, https://stackoverflow.com/a/78507474). Fix: `management.endpoints.web.exposure.include=health,prometheus`.
3. **Your `application.yml` is not being read.** orly.sharon, 2024-05, https://stackoverflow.com/a/78517926: `spring.config.location` in the VM arguments replaced the defaults. Confirmed fix: `spring.config.additional-location`.
4. **Only in tests** (Boot 3.0.4): metrics export is switched off in tests. Accepted fix: https://stackoverflow.com/a/76380507 (`management.prometheus.metrics.export.enabled: true`).

---

## Part 2. Production mistakes

### P8. Cardinality explosion

- **The textbook case.** dineshv1234567, 2022-02-25, https://github.com/micrometer-metrics/micrometer/issues/3038: a counter with a tag unique to each request led to `OutOfMemoryError` and pod restarts. Maintainers' replies:
  - checketts: https://github.com/micrometer-metrics/micrometer/issues/3038#issuecomment-1051003127
    > "Metrics are intended to be aggregate, not debugging individual requests."
  - Jonatan Ivanov: https://github.com/micrometer-metrics/micrometer/issues/3038#issuecomment-1051070434
    > "Please think about this as trying to store "infinite" amount of data in a non-infinite space."
- **You can hit it without writing a metric (Korea, 11st).** 이경진 (Lee Kyung-jin), 11st TechBlog, 2025-05-29, Boot 3.2.1, https://11st-tech.github.io/2025/05/29/maxdsc-memory-issue/. Memory climbed as `Meter$Id` and `Tag` objects piled up. Their diagnosis: `spring.cloud.loadbalancer.stats.micrometer.enabled: true` recorded raw URIs with product and member numbers. Why load tests missed it:
  > "테스트에 사용된 상품번호, 회원번호가 제한적이었기 때문에 다양한 PathVariable 값이 들어가지 않았음"

  **translation:** "Because the product and member numbers used in the test were limited, a variety of PathVariable values never came in."
- **Deployments hid the leak (Korea).** 현구막 (hyeon9mak), 2026-04-29, https://hyeon9mak.github.io/fixing-netty-memory-leaks-unmanaged-metric-uri/. Raw URIs with UUIDs in Reactor Netty metrics; 799,129 map entries in the heap dump. Frequent releases restarted the app and masked it. Fix: normalise the URI to `{id}`. `max-uri-tags` does not cover `reactor.netty.*` metrics (author's finding).
- **The safety limit can also bite (Korea).** wedul, 2026-01-23, https://wedul.tistory.com/728. With more than 100 endpoints, a newly released API had no metrics at all. The only hint was one WARN from Boot's tag-limit filter saying the maximum number of `uri` tags was reached (paraphrase; copy the exact text from a real run). Docs check: `management.metrics.web.server.max-uri-tags` defaults to 100.

### P9. Liveness probe checks the database

- **머어억 (Tistory, Korean), 2026-03-26,** https://foameraserblue.tistory.com/236. The database had a problem and healthy pods died; CPU and memory graphs looked fine. The probe pointed at `/actuator/health`.
  > "분명 Datadog 모니터링상 메모리/CPU 등 어떠한 지표도 크게 문제가 되지 않았는데 Pod가 죽으니, "왜?" 라는 생각과 함께 대응하기 어려웠던 부분이 있었습니다."

  **translation:** "On Datadog, neither memory, CPU nor any other metric looked like a real problem, yet the pods were dying, so we kept asking 'why?' and struggled to respond."
- **duksoo.dev (Korean, undated),** https://duksoo-tech-blog.pages.dev/kubernetes/liveness-probe-restart-loop-incident/. A developer "improved" `/health` with DB and Redis checks; the next day a routine node replacement became a restart loop and about 15 minutes of intermittent 5xx. Opening line:
  > "Liveness Probe는 죽은 Pod를 살리기 위한 것이다. 그런데 잘못 설정하면 멀쩡한 Pod를 죽이는 도구가 된다."

  **translation:** "A liveness probe exists to revive dead pods. Configured wrongly, it becomes a tool that kills healthy ones."
- Paraphrase: Naveen Metta (Medium, 2026-11-26) tells the same story at 24 pods: a 40-second database hiccup became an 11-minute checkout outage, because all pods restarted and reconnected together. https://naveen-metta.medium.com/why-your-health-checks-are-causing-outages-b0d0e6afa9f3 (page blocked direct access; numbers not verified).
- **Official position agrees.** https://docs.spring.io/spring-boot/reference/actuator/endpoints.html
  > "The “liveness” probe should not depend on health checks for external systems."
- **Open disagreement: readiness.** Some put the DB in readiness (shivrajjadhav733, with philwebb's config, https://github.com/spring-projects/spring-boot/issues/21748); duksoo.dev keeps it a plain 200, since a shared DB outage would otherwise remove every pod at once. Boot adds no external checks to either group by default.

### P10. Alert fatigue

- **computerphilosopher (velog @skynet, Korean), 2026-03-03,** https://velog.io/@skynet/%EC%95%8C%EB%A6%BC-%EA%B0%9C%EC%88%98%EB%A5%BC-95.7-%EC%A0%88%EA%B0%90%ED%95%98%EC%97%AC-%EC%95%8C%EB%A6%BC-%ED%94%BC%EB%A1%9C%EB%A5%BC-%EA%B0%9C%EC%84%A0%ED%95%9C-%EC%9D%B4%EC%95%BC%EA%B8%B0. Warnings fell from 10,553 to 453 a month (95.7%); the author reports 70%+ fewer night and weekend calls.
  > "알림 메시지는 메신저나 메일 서비스의 헬스 체커로 전락한다."

  **translation:** "Alert messages are reduced to a health checker for your messenger or mail service."

  Useful idea: measure each alert's *response rate* using Slack emoji, then fix or delete what nobody reacts to.
- **Gitsunmin (Korean portfolio, undated, a Next.js front end),** https://gitsunmin.github.io/work/sikbom/. Levels defined by required action: `error` = act now, `warn` = fix later, `info` = share.
  > "알림이 많아서 불편한 것이 문제가 아니라, 알림이 많아서 알림이 작동하지 않게 된 것이 문제였습니다."

  **translation:** "The problem was not that many alerts were annoying; it was that, with so many, alerting had stopped working."
- throwaway984393 (HN), 2024-07-29, https://news.ycombinator.com/item?id=41098280
  > "Do you have a runbook that can explain to a complete novice what is going on and how to fix the problem? No? Then don't alert on it."
- theideaofcoffee (HN), 2024-09-26, https://news.ycombinator.com/item?id=41654011
  > "Ok, why are they alerts then if they can be ignored?"
- **Counter-view.** hyperadvanced (HN), 2026-05-03, https://news.ycombinator.com/item?id=48000061
  > "I used to believe in alert fatigue, because you’re frequently told to repeat the line"

  They keep many alerts but route them: only critical ones page a person. Both sides agree on that separation.

### P11. Log cost blowups

- **강범호 (kh-coding, Tistory, Korean), 2025-07-07,** https://kh-coding.tistory.com/56. A learning project on ECS: 44 GB of logs and a $33.59 CloudWatch bill in two days. Three small mistakes multiplied: root level `DEBUG` in `application-prod.yaml`, a chat DTO logged with its image `byte[]`, and a client polling every 3 to 5 seconds. Small sum, ideal junior-sized story.
  > "messageDto 안에 이미지 byte[]가 그대로 포함되어 있었던 것."

  **translation:** "It turned out the image byte[] was sitting right there inside messageDto."
- thinkharderdev (HN, says they work for the vendor Coralogix), 2023-09-20, https://news.ycombinator.com/item?id=37587389
  > "I've seen situations at a previous employer where someone accidentally deployed a lambda function with debug logging and ran up a few thousand $$ in Cloudwatch bills overnight."
- **The opposite trap: too little logging.** 015a (HN), 2022-01-05, https://news.ycombinator.com/item?id=29813601
  > "something is logged as debug, production is set to info+, something rare happens, and we don't have the logging to diagnose it because it was being logged at debug."
- **Outages multiply logs.** cowsandmilk (HN), 2025-12-21, https://news.ycombinator.com/item?id=46347339
  > "Taking slow requests as an example, a dependency gets slower and now your log volume suddenly goes up 100x."

### P12. Exposed Actuator endpoints

- brianpursley (HN, on the "We Hacked Apple for 3 Months" write-up, which lists a $34,000 bounty for exposed heapdump, env and trace endpoints), 2020-10-08, https://news.ycombinator.com/item?id=24719489
  > "don't overlook the simple things like not exposing these endpoints in production (literally a line in a config file)"
- terom (HN, on the TeleMessage heap-dump leak), 2025-05-21, https://news.ycombinator.com/item?id=44050703
  > "it seems like one `management.endpoints.web.exposure.include=*` is enough to expose everything including the heapdump endpoint on the public HTTP API without authentication."
- **Version-sensitive.** Boot 1.x exposed far more by default. Since 3.5, heapdump access is restricted by default (lhotari's PR, 2025-05-20, milestone 3.5.0, https://github.com/spring-projects/spring-boot/pull/45624). Docs check: `management.endpoint.heapdump.access` defaults to `none`. `env`, `configprops` and others still need care.
- Many tutorials and Stack Overflow answers still paste `include: "*"`, including answers cited for P7. Worth an explicit "do not copy this".

### P13. Averages hide slow requests

- Several Korean blogs repeat this advice, but **I found no first-hand incident caused by watching an average**. Treat it as common teaching, not as evidence.
- Paraphrase: Jongho Jeon (Medium, Korean, 2021-03-25): 95 calls at 0.1 s and 5 at 60 s average 3.095 s, which describes nobody. https://medium.com/jongho-developer/spring-boot-meaningful-percentile-api-latency-metrics-58d1a78d91fb (arithmetic checked: correct).
- **Setup snag.** `percentiles-histogram: true` stops the app from starting because the property is a map. engineerX, 2024-08-27, 3,844 views, https://stackoverflow.com/questions/78917650. Accepted fix: key it by meter name (or `all`), for example `http.server.requests: true`.
- Percentiles computed in each instance cannot be averaged across instances; histogram buckets can be summed. Repeated in several blogs; confirm against the Prometheus docs.

### P14. The customer tells you first

The most frequent motive in the Korean "why we built monitoring" posts.

- **정재우 (velog @awfjol2008), 2025-10-28,** https://velog.io/@awfjol2008/%EB%A1%9C%EA%B7%B8-%EB%AA%A8%EB%8B%88%ED%84%B0%EB%A7%81-%EC%8B%9C%EC%8A%A4%ED%85%9C-%EA%B5%AC%EC%B6%95%EA%B8%B0. A first live service: no alerts, logs lost on every deployment, 30+ minutes on average to notice and recover.
  > "장애 발생 사실을 사용자가 따로 제보해주지 않으면 개발자가 이를 알 방법이 없다."

  **translation:** "Unless a user reports it, the developers have no way of knowing that an outage has happened."
- **정정일 (jeongil.dev), 2025-07-04,** https://jeongil.dev/ko/blog/infrastructure/building-a-monitoring-system/. A third-year backend developer replaced underused CloudWatch with OTel agent, Collector, Loki, Prometheus, Tempo and Grafana. It then surfaced a bug in a rarely used search that nobody had reported.

---

## Practitioner heuristics: what to instrument first

1. **Start with the four signals.** chris_j (HN, on what a backend engineer should know), 2021-07-02, https://news.ycombinator.com/item?id=27717229
   > "Implement good logging and collect metrics, for example the four golden signals of throughput, latency, saturation and error rate."
2. **Page on user impact, not on CPU.** outworlder (HN), 2019-01-15, https://news.ycombinator.com/item?id=18907894
   > "I keep saying that I couldn't care less if CPU has reached 100% in some random server, if customer metrics are unaffected."

   Arbortheus (HN, self-hosted Grafana stack, JVM and Go), 2023-05-08, https://news.ycombinator.com/item?id=35867510
   > "It’s better to alert only when we have a measurable impact on customer experience"

   Dissent: falcolas (2014-10-13, https://news.ycombinator.com/item?id=8450373) argues that "DB is down" is more actionable than a symptom (paraphrase).
3. **Begin with about five numbers.** Srue (Korean), 2026-04-16, https://www.srue.kr/blog/spring-boot-actuator-monitoring, settled on `jvm.memory.used`, `http.server.requests`, `hikaricp.connections.active`, `system.cpu.usage` and `logback.events`. Also learned that a 5-second scrape interval filled the disk quickly and 15 seconds was enough.
4. **Put a correlation id in structured logs early.** dcminter (HN), 2025-12-21, https://news.ycombinator.com/item?id=46347495
   > "I've generally found that structured logs that include a correlation ID make it quite easy to narrow down the general area or exact cause of problems."

   The same comment lists losing the id on a new thread as a recurring failure, which leads directly to P3.
5. **Return the trace id to the caller.** neiser, 2023-07-07, https://github.com/spring-projects/spring-boot/issues/36272, wants it in a response header so a person reporting a problem can hand over the exact id.
6. **Watch after you deploy.** See scenes 1 and 3.

---

## Live debates

### Debate A. OTel Java agent, OTel starter, or Micrometer / Spring Boot starter

- **For Micrometer and the Spring starter.** marcingrzejszczak (Micrometer), 2024-06-25, https://github.com/spring-projects/spring-boot/issues/41227
  > "The suggested approach is to use Micrometer Observation bridge since all Spring projects are using that for instrumentation."

  Arguments: built into Spring, one API for metrics and spans, native image support, no bytecode agent tied to library versions. The Spring team's own post says "We may be biased, but this is our favorite option" (Moritz Halbritter, 2025-11-18, https://spring.io/blog/2025/11/18/opentelemetry-with-spring-boot/).
- **For OpenTelemetry's tooling.** trask (OTel Java maintainer), 2024-06-07, https://github.com/open-telemetry/opentelemetry-java-instrumentation/discussions/11403#discussioncomment-9703199
  > "As a member of the OpenTelemetry Java community, I (probably unsurprisingly) recommend using the OpenTelemetry Spring Boot starter."

  Arguments for the agent: no code change, wider library coverage (JDBC included), same setup in every language. tapoxi (HN), 2023-11-16, https://news.ycombinator.com/item?id=38293172
  > "For our Java apps it was as simple as loading the otel agent in place of the Datadog SDK"

  Korea: minpractice_jhj (velog, 2025-08-20) chose the agent because it switches on and off with a JVM option (paraphrase). https://velog.io/@minpractice_jhj/4%ED%8E%B8-OTEL-Java-Agent-Tempo-%EC%8A%AC%EB%A1%9C%EC%9A%B0-%EC%BF%BC%EB%A6%AC-%EC%97%B0%EB%8F%99
- **The user caught in the middle.** stevesea (1100+ apps, 80%+ Spring Boot), 2024-12-19, https://github.com/open-telemetry/opentelemetry-java-instrumentation/issues/12934
  > "when most dev teams look up telemetry docs and advice from the Spring Community, they can find conflicting directions."
- **Where they agree.** Pick one per service; the output protocol (OTLP) is the same. Both sides' main speakers are maintainers with a stake. Most of these comments predate Boot 4's starter.

### Debate B. Self-hosted Grafana stack or SaaS

- **Self-host.** Arbortheus (as above): moving providers is a huge job, and an open-source stack leaves both options open.
  > "Thankfully we picked Grafana’s open source LGTM stack and self-hosted it."
- **SaaS.** coinbasethrow (HN, throwaway account, unverifiable), 2023-05-08, https://news.ycombinator.com/item?id=35867052
  > "Had a whole team of 10+ engineers working on it for 2 quarters, then scrapped it because it performed terribly"

  mleonhard (HN), 2020-05-10, https://news.ycombinator.com/item?id=23136582
  > "Self-hosted log analysis tools are exceedingly complex to set up and maintain"
- **Middle.** Emit OTLP and the backend stays replaceable. SaaS costs money, self-hosting costs people. Scale differs wildly between commenters, so avoid a universal verdict.

### Debate C. Three pillars or wide events

- **For wide events.** The "Logging sucks" essay (HN 2025-12-21, 585 points, 223 comments, https://news.ycombinator.com/item?id=46346796; also on GeekNews, https://news.hada.io/topic?id=25239): one context-rich event per request instead of many thin lines.
- **Against, on cost.** henning (HN), 2025-06-22, https://news.ycombinator.com/item?id=44342400
  > "It has both a benefit and a cost, and the cost part is always omitted."
- **Against, on failure cases.** Illniyar (HN), 2025-12-21, https://news.ycombinator.com/item?id=46348718
  > "I would say this is a good layer to put on top of your regular logs."

  Reason: if the request dies midway, the single event is never written.
- **In defence of metrics.** wiseguyeh (HN), 2024-02-27, https://news.ycombinator.com/item?id=39531882
  > "The sampled nature of wide events means that deriving accurate counts is far more difficult"
- **"Nothing new."** Paraphrase: hauleth on Lobsters (2024-03-25, https://lobste.rs/s/4a7sxq/all_you_need_is_wide_events_not_metrics) calls it structured logging under a new name; dmathieu replies that structured logs alone are not wide events.
- **For this reader.** The practical middle many commenters land on: structured logs with a trace id, plus cheap metrics, plus sampled traces. Wide events fit "further directions".

### Debate D. How much to sample

- **Keep it low in production.** Paraphrase: a Korean Boot 4 guide (velog @prochu35, undated) calls 100% in production wrong and suggests 0.05 to 0.1. https://velog.io/@prochu35/Otel%EC%9D%84-Spring%EC%97%90-%EC%A0%81%EC%9A%A9%ED%95%98%EA%B8%B0
- **Do not bother until volume hurts.** phillipcarter (HN, former observability-vendor employee), 2025-06-16, https://news.ycombinator.com/item?id=44292507
  > "if your volume isn't terribly high then you'll probably eat a lot more in time than paying for the extra data you may not necessarily need."
- **"Just keep the errors" is harder than it sounds.** kfirs asked for this in Micrometer, 2024-07-31, https://github.com/micrometer-metrics/tracing/issues/786. Jonatan Ivanov's answer in short: the decision is made at the start and passed to other services, so by the time an error appears, their spans are gone. Tail sampling in a collector is the usual route; it needs memory and all spans of a trace in one place.
- **Cost warning.** dexwiz (HN), 2025-12-21, https://news.ycombinator.com/item?id=46348131
  > "Either you end up sampling traces at low rates to save on costs, or your observability bill is more than your infrastructure bill."
- **Quiet services.** With 10% on a low-traffic service you may have no trace for the one failure you care about.

---

## Scenes that could open a chapter

1. **About 20,000 real text messages at 2:38 a.m.** Jeonghwa (velog @gjwjdghk123, Korean), 2025-01-19, under four months into the job. https://velog.io/@gjwjdghk123/%EC%A3%BC%EB%8B%88%EC%96%B4-%EA%B0%9C%EB%B0%9C%EC%9E%90%EC%9D%98-%EC%B2%AB-%EC%9E%A5%EC%95%A0-%ED%9A%8C%EA%B3%A0-%EC%83%88%EB%B2%BD%EC%97%90-%EB%AC%B8%EC%9E%90%EB%B0%9C%EC%86%A1%EC%9D%B4%EB%9D%BC%EB%8B%88. A night load test on staging with SMS commented out. The load made `/actuator/health` time out, the deployment silently rolled back to the build that sent real SMS, and the pipeline still showed success. About 300,000 requests, about 20,000 real messages. The exception was caught by a handler, so no alert fired.
   > "저는 해당 부분을 아예 인지하지 못하고 있었고 롤백된 서버에서 성능테스트를 수행한 것이었죠."

   **translation:** "I had no idea about that part at all, and I had been running the load test against the rolled-back server."

   Teaches: health checks under load, swallowed exceptions, deployment events. Real people were affected; retell it generically and kindly.
2. **Slow, but no errors anywhere.** Srue (Korean), 2026-04-16, https://www.srue.kr/blog/spring-boot-actuator-monitoring. A slowness report, nothing in Sentry, no exceptions in the logs; only SSH and `top` led to a heap above 90% and constant GC. A clean motive for metrics.
3. **The alerts channel lights up on rollout.** Paraphrase: a two-month backend intern at Daangn (Eunji Shin, 2024-03-15). Load tests passed, but the two newly rolled-out servers spiked and alerts fired at once, so they rolled back. Coroutines whose requests were not cancelled on timeout were to blame. https://medium.com/daangn/%EC%9E%85%EC%82%AC-2%EA%B0%9C%EC%9B%94%EC%B0%A8-%EB%B0%B1%EC%97%94%EB%93%9C-%EA%B0%9C%EB%B0%9C%EC%9E%90%EC%9D%98-%EC%9A%B0%EB%8B%B9%ED%83%95%ED%83%95-%EA%B0%9C%EB%B0%9C-%EC%84%B1%EC%9E%A5%EA%B8%B0-048b1e2403da. The positive counterpart to scene 1.
4. **Every dashboard is green and money is stuck.** Sri Vardhan, 2024-08-12, anonymised, some details changed by the author. https://srivvs.com/insights/what-i-learned-from-my-first-incident. A Spring Boot deployment returned 200 with an empty body.
   > "Logs looked clean. Metrics looked clean. Error rate was zero (because we returned 200)."

   Only a downstream queue depth had dropped. Teaches business metrics. (The post is internally inconsistent about the outage duration; do not cite it.)
5. **The database hiccups and healthy pods die.** 머어억's or duksoo.dev's story (P9).
6. **The two-day, 44 GB log bill.** kh-coding (P11).

---

## Limitations

- **Reddit, OKKY and Lobsters refused automated access**, so none of their threads were read directly. Reddit and OKKY contribute nothing here; Lobsters appears only as a paraphrase from a search extraction. No usable Careerly post was found. r/SpringBoot and r/java opinions are therefore missing.
- Medium blocked direct access; its posts are paraphrased.
- Hacker News leans towards senior, US and infrastructure voices, and is mostly not Spring-specific. Spring-specific evidence comes from Stack Overflow, GitHub and Korean blogs.
- Several speakers have a stake: Spring, Micrometer and OpenTelemetry maintainers, and vendor employees.
- Boot 4 evidence is about a year old and still moving. Recheck property and module names against the exact version the book targets.
- Korean blog incidents are single-author accounts. I skipped one detailed Korean probe post-mortem (pangyolog.com) because I could not judge whether it describes a real event.
- Weak spots: no first-hand incident for averages (P13), and little evidence on percentile or SLO practice in small teams.

## Leads for the other researchers

- Confirm in official docs: Boot 4 module and starter table, default sampling, OTLP property names in 3.x and 4.x, `propagate-context`, heapdump access default, health group defaults.
- Confirm in Prometheus docs: label cardinality guidance, and aggregating histograms rather than percentiles.
