# Observability for the Spring Boot Ecosystem: Reference

- Genre: tech-book / Book language: en / Slug: spring-boot-observability
- Synthesised 2026-12-24 from `research/web.md`, `research/papers.md`, `research/community.md` (all kept unmodified; go back to them for full quotes)
- As of: **Spring Boot 4.2.1 (2026-12-18)** unless a line says otherwise
- Reader: junior backend developer who has written Spring Boot code but has no production experience
- Target: 8-10 chapters, 18,000-22,000 words

## 0. How to use this file

### 0.1 Source ids and evidence labels

| Prefix | Meaning | Detail lives in |
|---|---|---|
| `S1`-`S33` [web] | official docs, source code, release notes, engineering blogs | `research/web.md`, same numbers |
| `R1`-`R12` [paper], `R13` [survey] | "Paper 1"-"Paper 12" and the Grafana survey | `research/papers.md` |
| `K1`-`K14`, `K-A`-`K-D`, `K-scene 1`-`6`, `K-heur` [community] | pain points "P1"-"P14", debates A-D, scenes, heuristics (renamed from P to K so they do not clash with papers) | `research/community.md` |
| `L1`-`L3` [web] | three checks made during synthesis against the Spring Boot v4.2.1 tag | section 4.2 |
| `A1`-`A10`, `B1`-`B4` | the example tables and our test run | section 5 of this file |

| Label | How to use it in the book |
|---|---|
| "quoted text" | copied from the original; may be quoted |
| **paraphrase** | never put in quotation marks |
| **observed** | seen in our own functional run on 2026-12-24 (conditions in Part B). Write "in our test" |
| **syntax checked** | parsed by a tool, never run against live data |
| **not run** | adapted from docs only |
| **inference** / **derived** | our reasoning or arithmetic; say so |
| **translation** | our English for a Korean original; quote the Korean only from the original line |
| **NEEDS CHECK** | listed again in section 7.2 for the fact-checker |

Community items are opinion or one person's account. Present them as such even when the advice is right.

### 0.2 Decisions, and how well the evidence supports them

| Decision | Verdict | Why | Reservations the plan must absorb |
|---|---|---|---|
| Target Spring Boot 4.2, with a small "if you are on 3.x" table | **Supported** | 3.5, the last 3.x line, lost free support on 2026-06-30; 4.0 loses it on 2026-12-31; 4.2 has it until 2027-12-31 (A2) | 4.2.0 is only five weeks old (2026-11-19), so most community answers and Korean posts describe 3.x or older. Some settings are 4.2-only (`management.opentelemetry.otlp.endpoint`) or 4.1+ (`spring.task.execution.propagate-context`), so readers on 4.0/4.1 need a line too (A4, 5.3) |
| Prometheus scraping for metrics, OTLP for traces, used for every query | **Supported, but the combined setup has not been run end to end** | The same metric gets different names by route (B3, observed), and S6 independently warns to check names and units. Scraped names are the ones observed in A7 and used by all PromQL here | The run that delivered all three signals (B1) sent metrics by **OTLP push**, not scraping. The scrape config is syntax checked only. The starter also pushes metrics by default, so examples must set `management.otlp.metrics.export.enabled=false`. `grafana/otel-lgtm` is an OTLP receiver; making its Prometheus scrape the app was not researched |
| Alloy or OTLP for logs, not Promtail | **Supported** | Promtail reached end of life on 2026-03-02 (S19) | Neither route is comfortable yet. OTLP logs were observed working but need an `-alpha` appender that Boot does not manage. The Alloy config is **not run**, and it tails a *file*, while the simple advice is JSON on *stdout*; the two do not connect as written (5.4) |
| Spring's own `spring-boot-starter-opentelemetry` in examples, both official positions shown | **Supported** | Spring calls it "our favorite option" (S3); it is what we ran; it keeps one API (Micrometer Observation) for metrics and spans | OpenTelemetry says its Java agent is "The default choice" (S4). JDBC spans need the separate `datasource-micrometer` project. No benchmark compares the two routes. State that this is a choice, not a consensus |

### 0.3 Core or further directions

| Topic | Mark | Main sources |
|---|---|---|
| What observability is; logs, metrics, traces and what each answers | CORE | S1, R1, R2 |
| Actuator, health, liveness/readiness, safe exposure | CORE | A5, S2, S31, K7, K9, K12 |
| Metrics basics: counter, timer, `rate()`, Prometheus scraping | CORE | S13, A7, A9 |
| What to observe: golden signals, RED, USE; JVM, HikariCP, Tomcat | CORE | S8-S11, A7 |
| Averages, percentiles, histograms | CORE | S12-S14, R5, R6 |
| Cardinality | CORE | S13-S16, K8, R7 |
| Structured logs, MDC, trace ids in logs, what never to log | CORE | S2, S32, K11 |
| Tracing, sampling basics, context propagation (HTTP, `@Async`) | CORE | S17, S18, S21, K1-K4, K6 |
| Custom instrumentation with the Observation API; one business metric | CORE | S1, A6, K-scene 4 |
| Dashboards, symptom alerts, runbooks, alert fatigue | CORE | S26-S28, S30, R9, K10 |
| SLO, error budget, the simplest burn-rate alert | CORE, kept short | S26, S29 |
| Graceful shutdown and watching a deployment | CORE, kept short | S2, S11, R8 |
| Kafka propagation | CORE as one box; batch listeners FURTHER | S21, K5 |
| Reactor / WebFlux propagation | FURTHER (one table row in core) | S21, S24, K2 |
| Exemplars | FURTHER (one paragraph) | S22 |
| Tail sampling and the Collector as a pipeline | FURTHER (explain the idea in core) | S18, R4, K-D |
| Java agent and community starter | half a page in core, rest FURTHER | S3, S4, A10, K-A |
| Native histograms, OTel metric naming | FURTHER, one line each | S12, A7 |
| Full multi-window burn-rate rules | FURTHER | S26 |
| Wide events | FURTHER | K-C |
| Self-host or SaaS; Tempo/Mimir scaling | FURTHER | K-B, S20, S33 |
| Profiling (Pyroscope, JFR), eBPF (OBI), virtual thread pinning | FURTHER | S33 |

---

## 1. Concepts and definitions

### 1.1 Observability
- Spring's own definition [web, S1]:
  > "Observability is the ability to observe the internal state of a running system from the outside. It consists of the three pillars: logging, metrics and traces."
- The word comes from control theory: R. E. Kalman, 1963 [paper, R1]. In Kalman's work it is a yes/no mathematical property of a linear system model, not a set of tools; software borrowed it as a matter of degree.
  > "the input/output relations determine only one part of a system, that which is completely observable and completely controllable." (Abstract, p. 152)

  **Do not** put "how well internal state can be inferred from external outputs" in quotation marks as Kalman's words. It is the modern paraphrase and was not found in the passages read. Cite 1963 for wording; the 1960 IFAC paper was not seen.
- No original academic source was found for the "three pillars" or the software definition. Treat both as industry vocabulary.
- Observability is an organisational matter too [paper, R2: 28 semi-structured interviews, February-April 2019]. The study reports themes, not percentages; attach no numbers.
  > "Most participants mentioned the limited time as reason for an iterative, often reactive development of system observability and monitoring." (p. 9)

### 1.2 The three signals
| Signal | Best question | Weak at | Cost driver |
|---|---|---|---|
| Metrics | Is something wrong, since when, how much? | one specific request | number of time series |
| Traces | Where did this request spend its time? | exact counts, once sampled | request volume x spans |
| Logs | What exactly happened here? | trends | bytes written and kept |

(The table is our summary: inference from S1, S13, S18, S19 and R7.)

- A maintainer's one-line rule for metrics [community, checketts, 2022-02-25, K8]: "Metrics are intended to be aggregate, not debugging individual requests."

### 1.3 Vocabulary to define once
- **Trace, span, trace id.** W3C header [web, S17]: `traceparent: 00-0af7651916cd43dd8448eb211c80319c-b7ad6b7169203331-01` = version, trace-id (32 hex digits), parent-id (16), flags (2; `01` = sampled).
- **Cardinality.** The number of different label values, and so of time series. Spring's split [web, S1]:
  > "Low cardinality tags will be added to metrics and traces, while high cardinality tags will only be added to traces."
- **Head and tail sampling.** Decide at the start of the trace, or after seeing all or most of its spans [web, S18].
- **SLI, SLO, error budget.** LY Corporation's definition [web, S29]:
  > "오류 예산이란 SLO를 기준으로 계산된 장애 또는 서비스 안정성 저하를 어디까지 허용할 수 있는지 정의한 값입니다."

  translation: "An error budget is a value, calculated from the SLO, that defines how much failure or loss of service stability can be tolerated."
- **Burn rate** [web, S26]: "Burn rate is how fast, relative to the SLO, the service consumes the error budget."
- **Liveness / readiness.** "Should this process be restarted?" / "Should traffic be sent here now?" (our wording).

---

## 2. Key perspectives

### 2.1 What to observe [CORE]

**Four golden signals** [web, S8, Google SRE Book, 2016]
> "The four golden signals of monitoring are latency, traffic, errors, and saturation. If you can only measure four metrics of your user-facing system, focus on these four."

**RED** [web, S9, Grafana Labs reporting Tom Wilkie's talk, 2018-08-02/03]: "Rate (the number of requests per second)", "Errors (the number of those requests that are failing)", "Duration (the amount of time those requests take)".

**USE** [web, S10, Brendan Gregg, undated page; first published 2012 is a paraphrase]
> "For every resource, check utilization, saturation, and errors."

How they fit together, in Wilkie's words [S9]:
> "It's like the RED Method is about caring about your users and how happy they are," Tom said, "and the USE Method is about caring about your machines and how happy they are. It's really just two different views on the same system."

**Mapped to Spring Boot metrics** (names observed, A7; mapping is inference)

| View | Question | Metric |
|---|---|---|
| RED: rate, errors | How many requests, how many fail? | `http_server_requests_seconds_count`, split by `outcome` |
| RED: duration | How slow are the slow ones? | `http_server_requests_seconds_bucket` (needs a histogram) |
| USE: HikariCP | utilization / saturation / errors | `hikaricp_connections_active / hikaricp_connections_max`; `hikaricp_connections_pending`; `hikaricp_connections_timeout_total` |
| USE: Tomcat threads | busy against max | `tomcat_threads_busy_threads / tomcat_threads_config_max_threads` (off by default) |
| USE: JVM | heap after GC, GC pauses | `jvm_memory_usage_after_gc`, `jvm_gc_pause_seconds_*` |
| Dependencies | Is a downstream slow? | `http_client_requests_seconds_*` |
| Log errors | cheap error-log rate | `logback_events_total{level="error"}` (the label's letter case was not recorded; NEEDS CHECK) |
| Business | Is the useful thing happening? | your own counter (K-scene 4) |

- A practitioner's starting five [community, Srue, 2026-04-16, K-heur 3]: `jvm.memory.used`, `http.server.requests`, `hikaricp.connections.active`, `system.cpu.usage`, `logback.events`. The same author found a 5-second scrape interval filled the disk quickly and 15 seconds was enough.
- **Alert on `outcome`/`status`, not `error`** (inference from S5): a handled exception keeps its `status` but has `error="none"`.
- Watch more than code [paper, R8: 152 high-severity incidents, severity 0-2, in Microsoft Teams, with complete postmortems]:
  > "While 40% incidents were root caused to code or configuration bugs, a majority (60%) were caused due to non-code related issues in infrastructure, deployment, and service dependencies." (Finding 1, p. 129)

  Root causes, of the 152: code bug 27.0%, dependency failure 16.4%, infrastructure 15.8%, deployment error 13.2%, config bug 12.5%, database/network 10.5%, authentication failure 4.6%. "nearly 80% of incidents were mitigated without a code or configuration fix" (Finding 2, p. 131); rollback alone was 22.4%. Detection: about 55% by automated watchdogs, 29% reported by external users or customers, 10% by partner teams, 6% by the service team.
  **Always write "in one study of 152 Microsoft Teams incidents", never "X% of incidents".** The authors excluded about 35% of recent high-severity incidents for lacking a complete postmortem and say results may not carry over.

### 2.2 Averages, percentiles, histograms [CORE]

- Teaching example [web, S8]; illustrative, **not a measurement**:
  > "If you run a web service with an average latency of 100 ms at 1,000 requests per second, 1% of requests might easily take 5 seconds."
- Teaching arithmetic [community, paraphrase, Jongho Jeon, 2021-03-25, K13]: 95 calls at 0.1 s and 5 at 60 s average 3.095 s, which describes nobody (arithmetic checked).
- **No first-hand incident caused by watching averages was found.** Present this as common teaching, never as "a team was burned by this".
- A real mean/median gap, for illustration only [thesis behind R12]: Spring median 0.84 ms, mean 81.13 ms, in the same uninstrumented benchmark run.
- Fan-out [paper, R5, 2013]: in a **hypothetical model** where each server has a p99 of 1 s, a request waiting on 100 servers in parallel is slow 63% of the time (derived: 1 - 0.99^100 = 63.4%, assuming independence). **This is arithmetic on an idealised example, not a measurement at Google; say so.** Reader-sized version (derived): 10 parallel calls, each 1% slow, make about 9.6% of pages slow. The paper's *measured* case is separate: in a real Google service, p99 was 10 ms for a single random leaf request and 140 ms for all leaves to finish (p. 76, Table 1).
- You cannot average percentiles [web, S12]:
  > "averaging the quantiles yields statistically nonsensical values."

  Mergeable summaries are the reason histograms work [paper, R6, Datadog authors, 2019]: "several combined sketches must be as accurate as a single sketch of the same data." (Abstract). R6 does not evaluate Prometheus or Micrometer; use S12-S14 for those.
- In Micrometer [web, S14]:
  > "publishPercentiles: Used to publish percentile values computed in your application. These values are non-aggregable across dimensions."

  So teach `percentiles-histogram`, not `percentiles`.
- `histogram_quantile` is an estimate [web, S13]: "it assumes a uniform distribution of observations within the bucket (also called linear interpolation)." Docs example: with classic buckets at 0.2 and 0.3, a quantile inside that bucket is interpolated between 200 ms and 300 ms even if every request took about 220 ms.
- An exact "share under 500 ms" needs an exact bucket [web, S12]; that is the job of `management.metrics.distribution.slo` (`le="0.5"` observed for `500ms`).
- Setup snag [community, K13; accepted answer]: `percentiles-histogram: true` stops startup because the property is a map. Key it by meter name.
- Cost (observed, B4): one route/status combination went from 3 series to 71 `_bucket` series plus 3. Say "about 70".

### 2.3 Cardinality [CORE]

- Rule [web, S13]:
  > "Do not use labels to store dimensions with high cardinality (many different label values), such as user IDs, email addresses, or other unbounded sets of values."

  > "As a general guideline, try to keep the cardinality of your metrics below 10, and for metrics that exceed that, aim to limit them to a handful across your whole system."
- Consequence [web, S15, Cloudflare, 2023-03-03]:
  > "some metric suddenly adds a huge number of distinct label values, creates a huge number of time series, causes Prometheus to run out of memory and you lose all observability as a result."

  Scale in 2023: 916 Prometheus instances, around 4.9 billion series in total.
- Why a new series costs more than a new point: Gorilla [paper, R7, Facebook, spring 2015] compressed points from 16 bytes to 1.37 on average (two-hour blocks). **R7 does not study label cardinality**; the step to "a userId tag is dangerous" must cite S13/S14.
- The leak is inside the application too: "each unique combination creates a new Meter, potentially leading to millions of time series and excessive memory consumption." [web, S14]
- Limits and their edges: Boot caps `uri` tags at 100 for `http.server.requests` and `http.client.requests` (A6). The cap does not cover `reactor.netty.*` (community finding, K8), and with more than 100 real endpoints a *new* API silently gets no metrics apart from one WARN (community, K8). Copy the WARN text from a real run, not from this file.
- Tools: `HighCardinalityTagsDetector`; `MeterFilter.ignoreTags("userId")`; `MeterFilter.maximumAllowableTags("http.requests", "uri", 100, MeterFilter.deny())` (signature from the docs; for Boot's own meter the name is `http.server.requests`).
- Loki has the same rule for labels [web, S19]: "If you are dynamically setting labels, never use a label which can have unbounded or infinite values. This will always result in big problems for Loki." So `traceId` is never a Loki label; keep it in the JSON line or as structured metadata.

### 2.4 Logs [CORE]

- Boot adds correlation ids to logs when Micrometer Tracing is active, format `[traceId-spanId]` [web, S2]. A **log line has a trace id even if the trace was not sampled** (observed, B2 item 4).
- Structured logging: `logging.structured.format.console=ecs` (or `gelf`, `logstash`); MDC entries are added automatically (A6).
- Logging is not handling [paper, R10: 198 randomly sampled user-reported failures from Cassandra, HBase, HDFS, MapReduce and Redis; 48 catastrophic]:
  > "almost all (92%) of the catastrophic system failures are the result of incorrect handling of non-fatal errors explicitly signaled in software." (p. 250)

  **The 92% applies only to the 48 catastrophic failures; for non-catastrophic ones it is 25%.** Data systems, not web apps. 35% of catastrophic failures involved trivial handler faults, such as "the error handler is simply empty or only contains a log printing statement" (p. 250).
- Evidence is usually there but buried: 76% of the 198 printed an explicit failure-related error message; the median was 824 log messages per failure, measured on the 73 failures reproduced with a minimal workload, start-up and shut-down excluded. That is the case for structure and trace ids.
- What never to log [web, S32, OWASP]: "Session identification values", "Access tokens", "Sensitive personal data and some forms of personally identifiable information (PII)", "Authentication passwords", "Database connection strings", "Bank account or payment card holder data". In Spring: `logging.structured.json.exclude` or a `StructuredLoggingJsonMembersCustomizer`. Traces leak too: `http.url` is a high-cardinality key on HTTP spans, so query strings reach the trace store (inference).
- Two opposite traps [community, K11]: DEBUG at root in production, and logging the rare failure only at debug. An outage also multiplies logs: "a dependency gets slower and now your log volume suddenly goes up 100x" (cowsandmilk, HN, 2025-12-21; an opinion, not a measurement).
- Retention: Loki keeps logs forever unless retention is configured; Prometheus keeps 15 days (A9).

### 2.5 Traces and sampling [CORE; tail sampling FURTHER]

- Boot's default [web, S2]: "By default, Spring Boot samples only 10% of requests to prevent overwhelming the trace backend." Set `1.0` in development, or the first test request usually shows nothing (K6).
- Sampling exists because tracing costs something [paper, R3, Google technical report, 2010; not peer reviewed]. On a Google web search cluster, tracing every request added 16.3% average latency and cost 1.48% throughput; 1 in 16 added 2.12% / 0.08%; experimental error 2.5% and 0.15%. 2010 hardware and Google's libraries: the shape of the trade-off, not today's Java cost.
- **Sampling is a volume decision** [R3, p. 8]:
  > "Services with lower volume – perhaps dozens rather than tens of thousands of requests per second – can afford to trace every request"

  OpenTelemetry agrees [web, S18]: sample when "You generate 1000 or more traces per second."; not when "You generate very little data (tens of small traces per second or lower)."
- Head sampling cannot promise to keep errors [web, S18]:
  > "For example, you cannot ensure that all traces with an error within them are sampled with head sampling alone."
- Tail sampling can, at a price [paper, R4, 2023]: "the application will still trace all requests and will incur all expenses of generating and ingesting the trace data" (p. 323). In their 93-service test on a 544-core cluster, tail sampling caught about 100% of edge cases at 1,000 requests/s, 71% at 2,000 and 28% at 3,000. The setup was deliberately overloaded and the authors promote a third approach; **not a general verdict**.
- Boot's 10% head sampling drops 90% before a Collector sees it; "keep all errors" by tail sampling needs `probability: 1.0` in the app (inference).
- Spans on tiny methods are where cost starts [paper, R11, 2026]: MooBench microbenchmark with **every method call traced**, AMD Ryzen 7 5700G, OpenJDK 21.0.8, OpenTelemetry Java agent 1.56.0: 315 ns added per traced call. (derived: 20 spans x 315 ns is about 6 microseconds, ignoring export and GC.) Some authors work on Kieker, the winner. "practitioners should be cautious when extrapolating the exact overhead values to real-world workloads." (p. 156)

### 2.6 Alerts, SLOs, dashboards, runbooks [CORE]

- Symptoms first [web, S27]:
  > "keep alerting simple, alert on symptoms, have good consoles to allow pinpointing causes, and avoid having pages where there is nothing to do."
- "Every page should be actionable." [web, S8]. Community version [throwaway984393, HN, 2024-07-29, K10]:
  > "Do you have a runbook that can explain to a complete novice what is going on and how to fix the problem? No? Then don't alert on it."
- Alert fatigue, best evidence [paper, R9: more than 4 million alerts over two years from Huawei Cloud, plus a survey of **18 on-call engineers**]: 17 of the 18 say alert storms greatly fatigue them. The six anti-patterns make a review checklist: unclear name or description; misleading severity; improper or outdated rule; transient/toggling; repeating; cascading. Bad names from the paper: "Elastic Computing Service is abnormal", "Instance x is abnormal" (p. 396).
- Vendor survey [R13, Grafana Labs, 1,363 self-selected responses, 1 Oct 2025 - 10 Jan 2026]: alert fatigue is the top obstacle to faster incident response, 30% of respondents.
- Order for juniors (web researcher's advice, inference): one simple alert (error ratio above a threshold for N minutes), then burn rate.
- Burn-rate table [web, S26, Table 5-8; 99.9% SLO, 30 days]:

| Severity | Long window | Short window | Burn rate | Error budget consumed |
|---|---|---|---|---|
| Page | 1 hour | 5 minutes | 14.4 | 2% |
| Page | 6 hours | 30 minutes | 6 | 5% |
| Ticket | 3 days | 6 hours | 1 | 10% |

  Arithmetic: 14.4 = 2% x (720 h / 1 h); 6 = 5% x (720 h / 6 h); 1 = 10% x (720 h / 72 h). Time to exhaustion (Table 5-4): burn rate 1 = 0.1% errors = 30 days; 2 = 0.2% = 15 days; 10 = 1% = 3 days; 1,000 = 100% = 43 minutes.
- **99.9% in minutes depends on the window:** 43.2 minutes over 30 days (Google's window), 40.32 over 28 days (LY Corporation, S29). Always state it.
- **Low traffic, known error in the source.** At 10 requests per hour, one failure is a 10% hourly error rate. The Workbook calls that "a 1,000x burn rate"; 10% / 0.1% is **100x**. Do not reproduce the 1,000x. The conclusion survives: 100x is still far above 14.4, and one failure uses 13.9% of the 30-day budget (1 of 7.2 allowed failures in 7,200 requests).
- Dashboards [web, S28]: "A dashboard should tell a story or answer a question". Layout from the docs: one row per service, rate and errors on the left, latency on the right.
- Playbooks [web, S28, SRE Book ch. 1]: "roughly a 3x improvement in MTTR". Google's internal experience; no data or method given. Say so if used.
- An alarm is not a response [web, S30, Woowahan Bros SRE, 2026-02-03]:
  > "이는 알람 발생만으로는 실제 대응이 시작되지 않기 때문입니다."

  translation: "This is because an alarm firing does not by itself start the actual response."

### 2.7 Health probes and shutdown [CORE]

- Liveness must not check the database [web, S2]:
  > "The "liveness" probe should not depend on health checks for external systems. If the liveness state of an application is broken, Kubernetes tries to solve that problem by restarting the application instance. This means that if an external system (such as a database, a Web API, or an external cache) fails, Kubernetes might restart all application instances and create cascading failures."
- Readiness is a judgement call: Boot adds no external checks by default; one shared dependency can take every instance out at once.
- Probes are enabled by default since 4.0 (3.x: automatic only on Kubernetes).
- Graceful shutdown is on by default; 30 s per phase. On Kubernetes add a `preStop` sleep, because "there is a window during which traffic can be routed to a pod that has also begun its shutdown processing." On 1.32+: `lifecycle.preStop.sleep.seconds: 10`. Raise `terminationGracePeriodSeconds` above its 30 s default accordingly (inference). None of this was run.

---

## 3. Representative cases

### 3.1 First-hand cases, ranked by fit

| Case | Story | Teaches | Handling |
|---|---|---|---|
| **Kakao Pay, 2026-02-25** [web, S11] | Connection timeouts after each deployment. Raising HikariCP from 30 to 50 did not help. Actuator metrics in Grafana showed connection usage and acquire time rising only right after deployment, with CPU and memory. Cause: cold JVM; warm-up requests fixed it | symptom is not cause; default metrics suffice; watch deployments | **Best opening or closing case.** Usage time stayed within 2 ms after warm-up: their service, no load figure given |
| **11st, 2025-05-29**, Boot 3.2.1 [community, K8] | Memory climbed as `Meter$Id` and `Tag` objects piled up; their diagnosis was `spring.cloud.loadbalancer.stats.micrometer.enabled: true` recording raw URIs with product and member numbers | cardinality without writing a metric; load-test data too uniform | Company engineering blog |
| **Woowahan Bros, 2019-05-24** [web, S16] | An id concatenated into a RestTemplate URL created a metric per id; memory leaked | one ordinary line of code; use URI templates | Old stack (Servo, Zuul). Lesson holds, library does not. Modern form: `restClient.get().uri("/find/{id}", id)` |
| **LINE ads, 2021-04-16** [web, S23] | A log line without a trace id leaves only the time and the thread name | before/after for trace ids | Uses Sleuth and B3, replaced in Boot 3+ |
| **hyeon9mak, 2026-04-29** [community, K8] | UUIDs in Reactor Netty URI metrics; 799,129 map entries in the heap dump; frequent releases hid the leak | deployments can mask leaks | WebFlux; one author |
| **Woowahan Bros, 2020-02-19** [web, S24] | MDC breaks in Reactor because one request switches threads many times | thread-bound context | FURTHER; hand-written fix now replaced by a property |

Key Kakao Pay quotes:
> "connectionTimeout이 발생했던 순간을 hikariCP 메트릭으로 확인해 본 결과, 30개 connection 모두 Active 상태인 점을 확인할 수 있었습니다."

translation: "Checking the HikariCP metrics for the moment the connectionTimeout occurred, we could confirm that all 30 connections were Active."

> "커넥션 타임아웃은 커넥션 문제가 아닐 수도 있다."

translation: "A connection timeout may not be a connection problem."

11st on why load tests missed it:
> "테스트에 사용된 상품번호, 회원번호가 제한적이었기 때문에 다양한 PathVariable 값이 들어가지 않았음"

translation: "Because the product and member numbers used in the test were limited, a variety of PathVariable values never came in."

### 3.2 Smaller scenes for chapter openings [community, single-author accounts]

| Scene | Content | Teaches | Handling |
|---|---|---|---|
| K-scene 2, Srue, 2026-04-16 | Slowness report, nothing in Sentry, no exceptions; SSH and `top` led to a heap above 90% and constant GC | why metrics | safe to use |
| K9, two Korean posts (머어억, 2026-03-26; duksoo.dev, undated) | Database trouble, healthy pods die; or DB and Redis checks added to `/health`, a node replacement became a restart loop and about 15 minutes of intermittent 5xx | liveness | Metta's 24-pod version is a paraphrase with unverified numbers: do not use its numbers |
| K11, kh-coding, 2025-07-07 | Learning project on ECS: 44 GB of logs, $33.59 CloudWatch bill in two days; root `DEBUG`, an image `byte[]` in a logged DTO, a client polling every 3 to 5 seconds | log cost | good junior-sized story |
| K14, 정재우, 2025-10-28 | First live service, no alerts, logs lost on each deployment, 30+ minutes on average to notice and recover | why any of this | safe |
| K10, computerphilosopher, 2026-03-03 | Warnings cut from 10,553 to 453 a month (95.7%) by measuring which alerts anyone reacted to | alert hygiene | author's own figures |
| K-scene 3, Daangn, 2024-03-15 | Two new servers spiked on rollout, alerts fired at once, rolled back | alerts working well | **paraphrase only** |
| K-scene 4, Sri Vardhan, 2024-08-12 | Boot deployment returned 200 with an empty body; error rate zero; only a downstream queue depth dropped | business metrics | anonymised and partly altered by its author; **do not cite the outage duration** (the post contradicts itself) |
| K-scene 1, **identity withheld** | See below | health checks under load, swallowed exceptions, silent rollback | **restricted** |

**K-scene 1, restricted.** A load test was run against a staging build with real sending switched off. Load made the health endpoint time out; the deployment silently rolled back to a build that did send messages; the pipeline still reported success; an exception handler swallowed the errors, so no alert fired. Real people received messages.
- Retell generically and kindly. Do **not** give the author, handle, employer, URL, clock time, tenure, or a Korean quote (searchable), and leave it out of the references. Write "a large number of messages" rather than figures.
- For accuracy: the source says about 300,000 *requests* and about 20,000 *real messages*. "300,000 text messages", as the research file's scene title has it, is wrong.

### 3.3 Large-scale references (sidebars at most)
- Cloudflare's Prometheus scale (2.3).
- Toss Securities, 2025-09-19 [web, S25]: broker request logs sampled at 0.1%, so they logged 100% of a few low-volume API types instead. "Sample by choosing *what* to keep." FURTHER.
- LY Corporation's metrics platform [web, S33]: outgrew MySQL and built its own time-series database. FURTHER. Its "over 200 billion metrics/day year on year since 2019" is ambiguous in our notes (total or yearly increase?): NEEDS CHECK, or leave out.

---

## 4. Disagreements

### 4.1 Real debates: show both sides

**Which OpenTelemetry route for Spring Boot?**
- *View A, Spring* [web, S3, Moritz Halbritter, 2025-11-18, written for 4.0]: "We may be biased, but this is our favorite option to get observability in a Spring Boot application." Against the agent: "The main problem with that approach is that the Java agent has to closely match your library versions because the agent modifies their bytecode."
- *View B, OpenTelemetry* [web, S4, read 2026-12-24]: "The default choice for instrumenting Spring Boot applications is the OpenTelemetry Java agent with bytecode instrumentation: More out of the box instrumentation than the OpenTelemetry starter". No code change, and the same setup in every language.
- The OpenTelemetry side is not uniform: a maintainer (trask, 2024-06-07, K-A) personally recommended the *community starter*. The current docs win as the project's position.
- *The user in the middle* [community, stevesea, 1100+ apps, 80%+ Spring Boot, 2024-12-19]:
  > "when most dev teams look up telemetry docs and advice from the Spring Community, they can find conflicting directions."
- *Common ground* [web, S6, CNCF, 2026-12-17]:
  > "Spring Boot's spring-boot-starter-opentelemetry and the OpenTelemetry community's opentelemetry-spring-boot-starter configure different instrumentation paths, so choose one before copying dependencies or properties."

  Running two at once gives duplicates (K6).
- Book's stance: Spring starter in examples, half a page on the agent, explicit that this is a choice. **Do not claim either is faster.**

**How much overhead?** No study covers Spring Boot with Micrometer Tracing.
- The Spring figure of **-19.55% throughput** (952.5 to 766.25 requests/s, mean over four endpoints) is from **Anders Nõu's master's thesis**, Table 3.6, not from the ICPE 2025 companion paper (R12, abstract only read). Conditions: OpenTelemetry Java Instrumentation 2.3.0 (agent), Java 17, one node, endpoints doing almost no work, load raised until the app container reached 75% CPU, repeated five times; sampling rate not confirmed. Median latency 0.84 to 0.93 ms (derived: +11%). Never write it as "what you will see" or as the cost of this book's stack.
- The paper's "19-80%" throughput loss covers all stacks; its 175% latency figure belongs to a short serverless function.
- Practical advice (inference): load-test your own service with tracing on and off.

**Self-host or SaaS?** [community, K-B] For: open source keeps both options open. Against: "Self-hosted log analysis tools are exceedingly complex to set up and maintain" (mleonhard, HN, 2020-05-10). Scale differs wildly; give no universal verdict. Emitting OTLP keeps the backend replaceable. FURTHER.

**Three pillars or wide events?** [community, K-C] For: one context-rich event per request. Against: cost; the event is lost if the request dies midway; accurate counts are hard once sampled. FURTHER.

**How much to sample?** A Korean guide suggests 0.05 to 0.1 in production (paraphrase, undated); others say do not bother until volume hurts. R3 and S18 settle it: it depends on volume.

**Is alert fatigue real?** One dissenter routes many alerts and pages only for critical ones (hyperadvanced, HN, 2026-05-03). Both sides agree on that separation.

**Database in the readiness probe?** Open (K9). Boot's default is no external checks.

### 4.2 Conflicts between the files, resolved
Rule: official docs or source for the targeted version (4.2.1) win on names and defaults; our observation wins on what a scrape shows.

| Topic | Conflict | Winner |
|---|---|---|
| **`@Async` with your own executor** | web.md (A6, S21) says register a `ContextPropagatingTaskDecorator` *bean*; community K3 (confirmed fix) calls `executor.setTaskDecorator(new ContextPropagatingTaskDecorator())` and reports the property has no effect once another executor bean exists | **Community, confirmed by L1.** In the v4.2.1 source a `TaskDecorator` bean is applied only through Boot's `ThreadPoolTaskExecutorBuilder` / `SimpleAsyncTaskExecutorBuilder`. An executor made with `new` gets nothing. Details in 5.5 |
| Does Boot export OpenTelemetry metrics automatically? | S1: "Spring Boot does not provide automatic exporting of OpenTelemetry metrics or logs."; B2 item 5 saw OTLP metrics pushed without being asked | **Both true (L2).** The sentence is about the OpenTelemetry *SDK* meter provider. *Micrometer* metrics go out through `OtlpMeterRegistry`: "By default, metrics are exported over the OpenTelemetry protocol (OTLP) to a consumer running on your local machine." Do not quote S1's sentence without this |
| Is heapdump open once `include=*` is set? | K12 quote (2025-05-21) says yes, "without authentication"; A5 and community's own docs check say no | Docs. Since 3.5, `management.endpoint.heapdump.access` defaults to `none`. The quote fits older versions only. `env` and `configprops` still need care |
| Fix for lost propagation over HTTP | K4 uses `RestTemplateBuilder`; 4.2 deprecates `RestTemplate` support | `RestClient.Builder` in examples; `RestTemplateBuilder` only in the 3.x table |
| Trace ids missing in logs | K2's accepted answer edits `logging.pattern.level` by hand | Not needed on current versions (S2). On 4.x the usual cause is a missing tracing starter (K1) |
| "300,000 text messages" | Scene title against its own body | Body: about 300,000 requests, about 20,000 real messages. Print neither (3.2) |
| Exemplar property | 4.1 release notes: `...exemplars.filter`; docs and source: `...exemplars.include` | `include` |
| Buckets per timer | Micrometer docs: 73; observed: 71 including `+Inf` and 2 SLO buckets | "about 70" |
| `uri` tag for a 404 | Framework docs: `NOT_FOUND`; observed: `/**` | Promise neither |
| Default web exposure | Wiz (2024): `/health` and `/info`; Boot 4.2.1: `health` only | Boot docs |
| Ticket alerts | Workbook table: 3 d / 6 h / 1x; its sample code adds 24 h / 2 h / 3x | Table |
| Low-traffic burn rate | Workbook text 1,000x; arithmetic 100x | Arithmetic (2.6) |
| Histogram type | Prometheus docs: "If you can, use native histograms and prefer them over both classic histograms and summaries."; Boot's `percentiles-histogram` gave classic buckets in our scrape | Teach classic, one line on native |

Checks made during synthesis (2026-12-24, raw files at tag `v4.2.1`):
- **L1**: `features/task-execution-and-scheduling.adoc` and `TaskExecutorConfigurations.java`.
- **L2**: `actuator/observability.adoc`, `actuator/metrics.adoc`, `OtlpMetricsExportAutoConfiguration.java`. The class carries `@ConditionalOnEnabledMetricsExport("otlp")`, which backs `management.otlp.metrics.export.enabled=false`. Read, not run.
- **L3**: `actuator/endpoints.adoc` (security) and `structured-console-appender.xml`.

---

## 5. Applying it: example tables and field know-how

Parts A and B are carried over from `web.md` unchanged, except that heading levels are lower and lines starting **[Lead note]** were added. Cross-references such as "S20" or "Part D" point to `web.md`.

**What was and was not run**

| Status | Items |
|---|---|
| **Observed** (Boot 4.2.1, Java 25.0.5.1, macOS, `otel-lgtm:0.44.0`, 30 sequential requests) | B1 app config with OTLP push of traces, metrics and logs; all seven B2 traps; B3 names; B4 counts; A7 names except the Kafka rows; `propagate-context` on platform and virtual threads; `/livez` returning 404 by default; exemplar line |
| **Syntax checked only** | `prometheus.yml` and `rules.yml` (`promtool check config`, Prometheus 3.17.0) |
| **Read in docs/source, not run** | A6 defaults; `management.otlp.metrics.export.enabled=false`; Actuator security sample; preStop and probes on Kubernetes |
| **Not run** | Alloy config; tail sampling config; Java agent; community starter on Boot 4; Kafka metric names and propagation; Reactor propagation; the recommended combination "scrape metrics + OTLP traces" as a whole |

### 5.1 Part A. Reference table for examples

#### A1. Versions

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

#### A2. Spring Boot support window (api.spring.io/projects/spring-boot/generations)

| Line | First release (API value) | OSS support ends | Commercial support ends | Latest OSS patch |
|---|---|---|---|---|
| 3.5.x | 2025-05-31 | **2026-06-30 (already over)** | 2032-06-30 | 3.5.16 |
| 4.0.x | 2025-11-30 | **2026-12-31** | 2027-12-31 | 4.0.11 |
| 4.1.x | 2026-06-30 | 2027-07-31 | 2028-07-31 | 4.1.4 |
| 4.2.x | 2026-11-30 | 2027-12-31 | 2028-12-31 | 4.2.1 |

- The API rounds first releases to month end. Actual GitHub release dates: 4.1.0 on 2026-06-10, 4.2.0 on 2026-11-19.
- So **no 3.x line has free support any more**. Readers will still meet 3.x at work, which is why A4 matters.
- Java: "Spring Boot 4.0 requires Java 17 or later." (4.0 Migration Guide). For virtual threads: "For the best experience, Java 24 or later is strongly recommended." (4.2.1 reference, spring-application)

#### A3. Dependencies (Gradle; Boot plugin manages the versions unless shown)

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

#### A4. What changed from 3.x to 4.x (observability only)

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

#### A5. Actuator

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

#### A6. Metrics, tracing and logging defaults (read from the property classes at tag v4.2.1)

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

##### Structured logging (`logging.structured.*`; introduced in 3.4)
- `logging.structured.format.console` / `logging.structured.format.file`: `ecs`, `gelf`, `logstash`, or a class name.
- `logging.structured.ecs.service.name` (falls back to `spring.application.name`), `.version`, `.environment`, `.node-name`.
- `logging.structured.json.include` / `exclude` / `rename.*` / `add.*` / `customizer`.
- `logging.structured.json.stacktrace.root` (`first`/`last`), `.max-length`, `.max-throwable-depth`, `.include-common-frames`, `.include-hashes`.
- MDC entries are added to the JSON automatically, so `traceId`/`spanId` appear when tracing is present.

##### Key API signatures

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
- **[Lead note]** The comment "Your own executor: register the decorator yourself" above is incomplete. The *bean* reaches only executors built by Boot's auto-configured builders. An executor made with `new` needs `executor.setTaskDecorator(...)`. See 4.2 and 5.5.
- **[Lead note]** The security sample alone leaves the rest of the application without rules and also locks probes and the scraper out. See 5.7.

#### A7. Metric names: Micrometer name -> Prometheus name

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

#### A8. `grafana/otel-lgtm` 0.44.0

- README: "The `grafana/otel-lgtm` Docker image is an open source backend for OpenTelemetry that's intended for development, demo, and testing environments."
- Bundles (Dockerfile v0.44.0): Grafana 13.4.0, Prometheus 3.17.0, Tempo 3.1.2, Loki 3.7.11, Pyroscope 2.5.1, OTel Collector 0.167.0, OBI 1.0.1.
- Ports: 3000 Grafana, 4317 OTLP/gRPC, 4318 OTLP/HTTP, 9090 Prometheus, 3200 Tempo, 4040 Pyroscope. Data under `/data`.
- Prometheus and Loki retention can be changed with `PROMETHEUS_EXTRA_ARGS`, `LOKI_EXTRA_ARGS`.

```sh
docker run --rm -p 3000:3000 -p 4317:4317 -p 4318:4318 grafana/otel-lgtm:0.44.0
```

#### A9. Backend settings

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

**[Lead note]** This tails a file; it does not read container stdout. See 5.4.

#### A10. Three ways to use OpenTelemetry with Spring Boot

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

### 5.2 Part B. Verified minimal setup, and the traps it exposed

**Conditions:** 2026-12-24; Spring Boot 4.2.1; Java 25.0.5.1 (Liberica); macOS; one controller calling itself through `RestClient`, one `@Async` method, H2 + HikariCP; 30 sequential requests; backend `grafana/otel-lgtm:0.44.0`. A functional check, **not** a performance measurement. Not covered: Kafka, WebFlux/Reactor, Kubernetes, Spring Security, the Java agent, Alloy, tail sampling.

#### B1. Configuration that delivered all three signals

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

**[Lead note]** In this run metrics arrived by OTLP push, so their names are the `milliseconds` ones in B3. For the book's scrape route, add `management.otlp.metrics.export.enabled: false` (5.4). The XML above uses Boot's structured encoder, so also set `logging.structured.format.console` (for example `ecs`); the YAML listing does not show it (7.2, item 5).

Simpler route for beginners: skip the appender, print JSON to stdout with `logging.structured.format.console`, and let a collector (Alloy) ship it.

#### B2. Traps, all observed

1. **`RestClient.Builder` is missing with only `starter-webmvc`.** Startup failed: "required a bean of type 'org.springframework.web.client.RestClient$Builder' that could not be found." Adding `spring-boot-starter-restclient` fixed it. The tempting workaround, `RestClient.create()`, silently breaks trace propagation (docs warning, S2).
2. **`@Async` loses the trace ID by default.** The worker's log line had an empty correlation field; with `propagate-context: true` it carried the request's trace ID.
3. **The container's 500 log line has no trace ID.** For an uncaught exception, Tomcat logs `Servlet.service() ... threw exception` outside the observation scope, so the line you most want to correlate is blank. This matches the Framework docs (S5). Fix (inference): log in an `@ExceptionHandler`/`@RestControllerAdvice`, which runs inside the scope.
4. **Log lines have a trace ID even when the trace was not sampled.** At the default 10%, most IDs copied from a log will not be found in Tempo.
5. **OTLP metrics are pushed even if you never asked.** With `starter-opentelemetry` and no endpoint, the app logged "Publishing metrics for OtlpMeterRegistry every 5s to http://localhost:4318/v1/metrics" and then an ERROR and a WARN, "Failed to publish metrics to OTLP receiver", at the first interval (default interval: 1 minute). If you scrape Prometheus instead, set `management.otlp.metrics.export.enabled=false`.
6. **A custom `logback-spring.xml` that includes `base.xml` silently ignores `logging.structured.format.console`.** Plain text came out, with no warning. Including `structured-console-appender.xml` fixed it.
7. **`/actuator/prometheus` returns 404** until the registry is on the classpath *and* the endpoint is exposed.

#### B3. The same metric has different names depending on the route

| Route | Name in Prometheus (observed) |
|---|---|
| Scrape `/actuator/prometheus` | `http_server_requests_seconds_count` |
| OTLP push, defaults | `http_server_requests_milliseconds_count` |
| OTLP push + `management.otlp.metrics.export.base-time-unit=seconds` + OTel conventions | `http_server_request_duration_seconds_count` |

Other names also differ (`jvm_threads_live_threads` scraped, `jvm_threads_live` over OTLP; `..._max_milliseconds` instead of `..._milliseconds_max`). Copied dashboards and alerts will show "No data". **The book should pick one route and use it for every PromQL example.**

#### B4. Histogram cost
With `percentiles-histogram: true` plus two SLO buckets, one route/status combination produced **71 `_bucket` series** (including `+Inf` and the two SLO buckets), plus `_count`, `_sum`, `_max`. Without a histogram it is 3 series. Whole app without histograms: 129 series.

### 5.3 "If you are not on 4.2" table [CORE, short]

| Need | 3.x | 4.0 / 4.1 | 4.2 |
|---|---|---|---|
| Dependencies | actuator + `micrometer-tracing-bridge-otel` + `opentelemetry-exporter-otlp`, by hand | `spring-boot-starter-opentelemetry` | same |
| Trace endpoint | `management.otlp.tracing.endpoint` | `management.opentelemetry.tracing.export.otlp.endpoint` (full path, `.../v1/traces`) | `management.opentelemetry.otlp.endpoint` (base URL) or the 4.0 name |
| Metrics over OTLP | `management.otlp.metrics.export.url` | same | same, or the common endpoint |
| Sampling | `management.tracing.sampling.probability` | same | same |
| `@Async` context | set a `ContextPropagatingTaskDecorator` | 4.0: same as 3.x; 4.1: `spring.task.execution.propagate-context=true` | `spring.task.execution.propagate-context=true` |
| Web starter | `spring-boot-starter-web` | `spring-boot-starter-webmvc` | same |
| HTTP client | inject `RestTemplateBuilder` / `RestClient.Builder` | `spring-boot-starter-restclient`, inject `RestClient.Builder` | same |
| Liveness/readiness probes | automatic only on Kubernetes | on by default | on by default |
| In-flight requests metric | present | present | off; `management.metrics.observations.include-active-long-task-timer=true` |

Source: A4, K1, K3. In the 4.2 column, the starter, common endpoint, sampling, `@Async` property, web starter and `RestClient.Builder` rows were run; the other rows and columns were not. The table is assembled from the changelogs; the 3.x client row rests on K4.

### 5.4 The recommended stack, and what is missing

Changes to B1 for "scrape metrics, push traces" (assembled from observed and documented pieces, **not run as a whole**):
```yaml
management:
  otlp:
    metrics:
      export:
        enabled: false        # metrics are scraped; do not also push them under other names
```
Keep `micrometer-registry-prometheus`, expose `prometheus`, and scrape with A9's `prometheus.yml`.

Open points the plan must settle:
1. **Backend.** The researched one-command backend, `otel-lgtm`, receives OTLP. Scraping needs either a separate Prometheus container or a documented way to add a scrape job to the bundle; neither was researched. No `docker-compose.yml`, Grafana data-source provisioning or dashboard JSON exists in the research.
2. **Target address.** `app:8080` in the scrape config assumes the app runs in the same container network. For an app on the host, the address is different (not researched).
3. **Logs.** Alloy as written tails `/var/log/app/*.log`. To match it, write JSON to a file with `logging.structured.format.file` plus a log file setting. Collecting container stdout needs a different Alloy component, not researched. Our observed query label `{service_name="demo"}` belongs to the OTLP route; do not assume it exists on the Alloy route.
4. **Moving between signals in Grafana** (log line to trace, trace to logs, exemplar to trace): data-source settings not researched.

**Recommendation:** run the whole example stack once before the chapters are written, and paste the working files into the plan as the shared example. Parallel writers will otherwise each invent a compose file.

### 5.5 Context propagation

| Boundary | What to do (Boot 4.2) | Status |
|---|---|---|
| HTTP, outgoing | inject the auto-configured `RestClient.Builder` / `WebClient.Builder`; never `new` or `.create()` | `RestClient` observed |
| `@Async`, Boot's executor | `spring.task.execution.propagate-context=true` | observed |
| `@Async`, your own executor | build it from the injected `ThreadPoolTaskExecutorBuilder`, or call `executor.setTaskDecorator(new ContextPropagatingTaskDecorator())` | L1 (source), K3 (confirmed by a user on Boot 3) |
| Virtual threads | same property | observed |
| Reactor | `spring.reactor.context-propagation=auto` | docs |
| Kafka | `spring.kafka.template.observation-enabled=true` **and** `spring.kafka.listener.observation-enabled=true`; a hand-made container factory needs `setObservationEnabled(true)` | docs, K5 |
| `new Thread(...)`, `CompletableFuture` on the common pool | nothing is automatic; wrap the task or use a managed executor | inference |

- **The hidden trap (L1, docs).** Registering any `Executor` bean makes Boot's auto-configured one back off: "By default, when a custom Executor bean is registered, the auto-configured AsyncTaskExecutor backs off". The property then has nothing to act on. Ways out in the docs: build yours with the auto-configured builder; mark it `@Bean(defaultCandidate = false)` and use `@Qualifier`; or set `spring.task.execution.mode: force`.
- What `@Async` falls back to depends on how many executors exist and their names. K3's report of `SimpleAsyncTaskExecutor` is one author's case; do not generalise.
- Why it is opt-in [community, Brian Clozel, Spring team, 2024-07-22]: "Setting up context propagation by default for all executors would create significant overhead, even if the use case doesn't require it."
- Kafka batch listeners do not continue a trace, by design: "When it is a batch, every record in that batch really belongs to different traces." (artembilan, 2025-04-28). FURTHER.

### 5.6 PromQL recipes (scrape route; names observed, queries not run against real traffic)

- Rate: `sum by (uri) (rate(http_server_requests_seconds_count[5m]))`
- Error ratio: `sum(rate(http_server_requests_seconds_count{outcome="SERVER_ERROR"}[5m])) / sum(rate(http_server_requests_seconds_count[5m]))`
- p95: `histogram_quantile(0.95, sum by (le, uri) (rate(http_server_requests_seconds_bucket[5m])))`
- Share under 500 ms: `sum(rate(http_server_requests_seconds_bucket{le="0.5"}[5m])) / sum(rate(http_server_requests_seconds_count[5m]))` (needs the `slo` bucket)

Pitfalls: "always take a rate() first, then aggregate. Otherwise rate() cannot detect counter resets when your target restarts." [web, S13]. Keep `le` in the `by` clause. With no 5xx yet, the error ratio shows "No data", not 0 (inference). Actuator traffic is counted too; add `uri!~"/actuator.*"` to numerator and denominator.

### 5.7 Actuator and security

- Expose an allowlist, never `*` on a public port. Woowahan Bros security, 2022-10-27 [web, S31]:
  > "Actuator endpoint expose(노출)가 필요한 경우, 꼭 필요한 것만 include하여 화이트리스트 형태로 운영한다. 또한 asterisk(*)를 이용하여 include하지 않는다."

  translation: "When Actuator endpoints must be exposed, include only the ones you truly need and run it as an allowlist. Also, do not include with an asterisk (*)."

  Its `management.endpoints.enabled-by-default` property is outdated (now `management.endpoints.access.default`). Boot's docs do show `include: "*"`, but for applications behind a firewall (L3).
- **Using the security sample in A6 (L3, docs):**
  - Any `SecurityFilterChain` bean makes Boot's security configuration back off completely, so "you need to configure an additional SecurityFilterChain bean with rules that apply to the rest of the application." Copying only the sample leaves the rest of the app without rules.
  - `toAnyEndpoint()` covers `health` and `prometheus` as well. Kubernetes probes and the Prometheus scraper would then need credentials or their own rule (inference; matching scrape config not researched).
  - With Spring Security and no custom chain, everything except `/health` is secured automatically. CSRF protection makes `POST /actuator/loggers/{name}` return 403 under default security.
- Exposure figures [web, S31, Wiz, vendor, 2024-12-16]: 60% of *cloud environments Wiz sees* have at least one Actuator instance; 11% *of those environments* have one publicly exposed; 2.3% *of exposed instances* have the heap dump endpoint open without authentication (4% for `env`). Keep each denominator.
- **CVE-2026-59409** (2026-11-19, Medium): heapdump writes a temporary file other local users can read. Affected: 4.1.0-4.1.2, 4.0.0-4.0.9, 3.5.0-3.5.17, 3.0.0-3.4.18, 2.7.35 and earlier. Free fixes: 4.1.3 and 4.0.10. The 3.5 fix (3.5.18) is "Enterprise Support Only". 4.2 is not in the affected list.

### 5.8 First-setup troubleshooting

| Symptom | Causes, in order to check | Source |
|---|---|---|
| Trace ids vanish after the Boot 4 upgrade; no error logged | `spring-boot-micrometer-tracing` alone has no real tracer, and the Brave/OTel module does not bring the bridge. Use a starter. Quick diagnosis: print the `Tracer` bean and look for a no-op (paraphrase, ReproFix) | K1 |
| `/actuator/prometheus` is 404 | registry dependency missing; endpoint not exposed; `spring.config.location` replaced your config; metrics export is off in tests | K7, B2 |
| No trace in the backend | sampling at 0.1; no OTLP endpoint set (then no exporter is created); gRPC port 4317 with the HTTP exporter (use 4318) | K6, A6 |
| Next service has a different trace id | client built with `new`, `.create()` or `.builder()` instead of the injected builder | K4, B2 |
| Bean `RestClient.Builder` / `WebClient.Builder` not found | add `spring-boot-starter-restclient` / `spring-boot-starter-webclient` | B2, K1 |
| Sampling property ignored | the OpenTelemetry community starter is on the classpath: it reads `otel.*`, not `management.*` | K6 |
| Every request recorded twice, or both `traceId` and `trace_id` | two instrumentations active; keep one | K6 |
| "Failed to publish metrics to OTLP receiver" | starter pushes metrics by default; disable or give an endpoint | B2 |
| "No data" on a copied dashboard | metric name differs by route, or the 4.2 long-task-timer change | B3, A4 |
| 500 log line without a trace id | Tomcat logs outside the observation scope; log in `@RestControllerAdvice` (the fix is inference) | B2, S5 |

### 5.9 Field habits
- Put a correlation id in structured logs early, and consider returning the trace id in a response header so a caller can report it (K-heur 4, 5).
- Define alert levels by required action: `error` = act now, `warn` = fix later, `info` = share (K10, Gitsunmin). Track which alerts anyone reacts to.
- Page on user impact, not CPU (K-heur 2). Dissent: "DB is down" can be more actionable than a symptom (falcolas, paraphrase).
- Watch the dashboard after you deploy, and learn to roll back before you hot-fix (S11, R8).
- Cost levers, in order of effect (inference): fewer series, histograms only where needed, trace sampling, shorter log retention.

---

## 6. References

### 6.1 Web
- S1, S2, L1-L3. Spring team. *Spring Boot 4.2.1 Reference*: Observability, Tracing, Metrics, Endpoints, Logging, Graceful Shutdown, Task Execution and Scheduling. https://docs.spring.io/spring-boot/reference/ , 2026-12-18.
- S3. Moritz Halbritter. "OpenTelemetry with Spring Boot." https://spring.io/blog/2025/11/18/opentelemetry-with-spring-boot/ , 2025-11-18.
- S4. OpenTelemetry. "Spring Boot starter"; "Java agent: Getting started." https://opentelemetry.io/docs/zero-code/java/spring-boot-starter/ ; https://opentelemetry.io/docs/zero-code/java/agent/getting-started/ , read 2026-12-24.
- S5. Spring team. *Spring Framework 7.1.1 Reference*: Observability Support. https://docs.spring.io/spring-framework/reference/integration/observability.html , 2026-12-17.
- S6. Aditya Reddy. "Instrumenting Spring Boot 4 with the OpenTelemetry starter and Micrometer." CNCF. https://www.cncf.io/blog/2026/12/17/instrumenting-spring-boot-4-with-the-opentelemetry-starter-and-micrometer/ , 2026-12-17.
- S7. Spring team. Spring Boot 4.0-4.2 release notes, migration guide, configuration changelogs. https://github.com/spring-projects/spring-boot/wiki , last edited 2026-12-21.
- S8. Rob Ewaschuk, ed. Betsy Beyer. "Monitoring Distributed Systems." *Site Reliability Engineering*, ch. 6. https://sre.google/sre-book/monitoring-distributed-systems/ , 2016.
- S9. Grafana Labs. "The RED Method: How to Instrument Your Services." https://grafana.com/blog/2018/08/02/the-red-method-how-to-instrument-your-services/ , 2018-08-02.
- S10. Brendan Gregg. "The USE Method." https://www.brendangregg.com/usemethod.html , undated.
- S11. 에덴 (Eden), Kakao Pay. "배포 직후 발생하는 응답 지연을 해결하기 위한 여정 (feat. JVM 웜업)." https://tech.kakaopay.com/post/jvm-warm-up/ , 2026-02-25.
- S12, S13, S27. Prometheus docs: Histograms and summaries; Query functions; Naming; Instrumentation; Alerting. https://prometheus.io/docs/practices/histograms/ ; https://prometheus.io/docs/prometheus/latest/querying/functions/ ; https://prometheus.io/docs/practices/naming/ ; https://prometheus.io/docs/practices/instrumentation/ ; https://prometheus.io/docs/practices/alerting/ , read 2026-12-24.
- S14. Micrometer 1.18.1 docs: Histograms and percentiles; High cardinality tags detector. https://docs.micrometer.io/micrometer/reference/concepts/histogram-quantiles.html , 2026-12.
- S15. Cloudflare. "How Cloudflare runs Prometheus at scale." https://blog.cloudflare.com/how-cloudflare-runs-prometheus-at-scale/ , 2023-03-03.
- S16. 오민철 (Oh Min-cheol), Woowahan Bros. "도움이 될수도 있는 JVM memory leak 이야기." https://techblog.woowahan.com/2628/ , 2019-05-24.
- S17. W3C. *Trace Context*. https://www.w3.org/TR/trace-context/ .
- S18. OpenTelemetry. "Sampling"; tail sampling processor README. https://opentelemetry.io/docs/concepts/sampling/ ; https://github.com/open-telemetry/opentelemetry-collector-contrib/tree/main/processor/tailsamplingprocessor , read 2026-12-24.
- S19. Grafana Labs. Loki docs: Promtail; Labels; OTLP; Retention. https://grafana.com/docs/loki/latest/send-data/promtail/ and siblings, read 2026-12-24.
- S20. Grafana Labs. Tempo 3.0 release notes. https://grafana.com/docs/tempo/latest/release-notes/v3-0/ .
- S21. Project Reactor. "Context propagation." https://projectreactor.io/docs/core/release/reference/advanced-contextPropagation.html . Spring for Apache Kafka 4.2.1, "Micrometer." https://docs.spring.io/spring-kafka/reference/kafka/micrometer.html .
- S22. Prometheus. Exemplars storage. https://prometheus.io/docs/prometheus/latest/feature_flags/#exemplars-storage .
- S23. 김용훈 (Kim Yong-hun), LINE. Ads platform tracing with Zipkin. https://engineering.linecorp.com/ko/blog/line-ads-msa-opentracing-zipkin/ , 2021-04-16.
- S24. Woowahan Bros. "배달의민족 최전방 시스템! '가게노출 시스템'을 소개합니다." https://techblog.woowahan.com/2667/ , 2020-02-19.
- S25. 강병수 (Kang Byeong-su), Toss Securities. "MSA 환경 Observability 높이기." https://toss.tech/article/MSA-observability , 2025-09-19. 하태호 (Ha Tae-ho), Toss Payments, SLASH 23 talk. https://toss.tech/article/27044 , 2023 (**abstract only**).
- S26. Google. "Alerting on SLOs." *The Site Reliability Workbook*, ch. 5. https://sre.google/workbook/alerting-on-slos/ , 2018.
- S28. Grafana docs: dashboard best practices. https://grafana.com/docs/grafana/latest/dashboards/build-dashboards/best-practices/ ; SRE Book ch. 1. https://sre.google/sre-book/introduction/ .
- S29. LY Corporation. SLI/SLO series. https://techblog.lycorp.co.jp/ko/sli-and-slo-for-improving-reliability-1 , 2025-02-21; https://techblog.lycorp.co.jp/ko/sli-and-slo-for-improving-reliability-3 , 2026-04-22.
- S30. Woowahan Bros SRE. "First Action" and the incident lifecycle. https://techblog.woowahan.com/25189/ , 2026-02-03.
- S31. Wiz. Actuator misconfigurations. https://www.wiz.io/blog/spring-boot-actuator-misconfigurations , 2024-12-16. CVE-2026-59409. https://spring.io/security/cve-2026-59409 , 2026-11-19. Woowahan Bros. "Actuator 안전하게 사용하기." https://techblog.woowahan.com/9232/ , 2022-10-27.
- S32. OWASP. *Logging Cheat Sheet*. https://cheatsheetseries.owasp.org/cheatsheets/Logging_Cheat_Sheet.html , read 2026-12-24.
- S33. Pyroscope Java. https://grafana.com/docs/pyroscope/latest/configure-client/language-sdks/java/ ; OBI. https://opentelemetry.io/docs/zero-code/obi/ ; JEP 491. https://openjdk.org/jeps/491 ; LY metrics platform. https://techblog.lycorp.co.jp/ko/the-evolution-of-the-ly-observability-platform , 2026-02-04.

### 6.2 Papers and survey
- R1. R. E. Kalman. "Mathematical Description of Linear Dynamical Systems." *J. SIAM Series A: Control* 1(2), 152-192, 1963. DOI 10.1137/0301010.
- R2. S. Niedermaier, F. Koetter, A. Freymann, S. Wagner. "On Observability and Monitoring of Distributed Systems - An Industry Interview Study." ICSOC 2019, 36-52. DOI 10.1007/978-3-030-33702-5_3.
- R3. B. H. Sigelman et al. "Dapper, a Large-Scale Distributed Systems Tracing Infrastructure." Google Technical Report dapper-2010-1, 2010. https://research.google.com/archive/papers/dapper-2010-1.pdf
- R4. L. Zhang, Z. Xie, V. Anand, Y. Vigfusson, J. Mace. "The Benefit of Hindsight: Tracing Edge-Cases in Distributed Systems." NSDI 2023, 321-339. https://www.usenix.org/conference/nsdi23/presentation/zhang-lei
- R5. J. Dean, L. A. Barroso. "The Tail at Scale." *Communications of the ACM* 56(2), 74-80, 2013. DOI 10.1145/2408776.2408794.
- R6. C. Masson, J. E. Rim, H. K. Lee. "DDSketch: A Fast and Fully-Mergeable Quantile Sketch with Relative-Error Guarantees." *PVLDB* 12(12), 2195-2205, 2019. DOI 10.14778/3352063.3352135.
- R7. T. Pelkonen et al. "Gorilla: A Fast, Scalable, In-Memory Time Series Database." *PVLDB* 8(12), 1816-1827, 2015. DOI 10.14778/2824032.2824078.
- R8. S. Ghosh, M. Shetty, C. Bansal, S. Nath. "How to Fight Production Incidents? An Empirical Study on a Large-scale Cloud Service." SoCC 2022, 126-141. DOI 10.1145/3542929.3563482.
- R9. T. Yang et al. "Characterizing and Mitigating Anti-patterns of Alerts in Industrial Cloud Systems." DSN 2022, 393-401. DOI 10.1109/DSN53405.2022.00047.
- R10. D. Yuan et al. "Simple Testing Can Prevent Most Critical Failures: An Analysis of Production Failures in Distributed Data-Intensive Systems." OSDI 2014. https://www.usenix.org/system/files/conference/osdi14/osdi14-paper-yuan.pdf
- R11. D. G. Reichelt, S. Yang, M. Hansson, W. Hasselbring. "Benchmarking the Overhead of Distributed Tracing Agents." ICPE 2026, 147-161. DOI 10.1145/3777884.3797004.
- R12. A. Nõu, S. Talluri, A. Iosup, D. Bonetta. "Investigating Performance Overhead of Distributed Tracing in Microservices and Serverless Systems." ICPE 2025 Companion, 162-166. DOI 10.1145/3680256.3721316 (**abstract only**). Spring figures: A. Nõu, master's thesis, Vrije Universiteit Amsterdam / Universiteit van Amsterdam. https://sacheendra.github.io/assets/pdf/theses/anders_msc.pdf
- R13. Grafana Labs. *4th annual Observability Survey*. https://grafana.com/observability-survey/2026/ , 2026-03-18.

### 6.3 Community (cited above; the rest are in `research/community.md`)
- K1. https://stackoverflow.com/questions/79830377 ; https://github.com/spring-projects/spring-boot/issues/49276
- K2. https://stackoverflow.com/questions/75965216 ; https://github.com/spring-projects/spring-boot/issues/33372
- K3. https://github.com/spring-projects/spring-boot/issues/34622 ; Honi. https://eroke.io/blog/p40-07-trace-propagation/ , 2026-10-29
- K4. https://stackoverflow.com/questions/77326592
- K5. https://stackoverflow.com/questions/74873384 ; https://github.com/spring-projects/spring-kafka/issues/3872
- K6. https://stackoverflow.com/questions/79371987 ; https://stackoverflow.com/questions/76435648 ; https://github.com/open-telemetry/opentelemetry-java-instrumentation/issues/13873
- K7. https://stackoverflow.com/questions/76941009
- K8. https://github.com/micrometer-metrics/micrometer/issues/3038 ; 이경진 (Lee Kyung-jin), 11st. https://11st-tech.github.io/2025/05/29/maxdsc-memory-issue/ ; hyeon9mak. https://hyeon9mak.github.io/fixing-netty-memory-leaks-unmanaged-metric-uri/ ; wedul. https://wedul.tistory.com/728 , 2026-01-23
- K9. https://foameraserblue.tistory.com/236 ; https://duksoo-tech-blog.pages.dev/kubernetes/liveness-probe-restart-loop-incident/
- K10. https://velog.io/@skynet/%EC%95%8C%EB%A6%BC-%EA%B0%9C%EC%88%98%EB%A5%BC-95.7-%EC%A0%88%EA%B0%90%ED%95%98%EC%97%AC-%EC%95%8C%EB%A6%BC-%ED%94%BC%EB%A1%9C%EB%A5%BC-%EA%B0%9C%EC%84%A0%ED%95%9C-%EC%9D%B4%EC%95%BC%EA%B8%B0 ; https://gitsunmin.github.io/work/sikbom/ ; https://news.ycombinator.com/item?id=41098280 ; https://news.ycombinator.com/item?id=48000061
- K11. https://kh-coding.tistory.com/56 ; https://news.ycombinator.com/item?id=46347339
- K12. https://news.ycombinator.com/item?id=44050703 ; https://github.com/spring-projects/spring-boot/pull/45624
- K13. https://stackoverflow.com/questions/78917650 ; https://medium.com/jongho-developer/spring-boot-meaningful-percentile-api-latency-metrics-58d1a78d91fb
- K14. https://velog.io/@awfjol2008/%EB%A1%9C%EA%B7%B8-%EB%AA%A8%EB%8B%88%ED%84%B0%EB%A7%81-%EC%8B%9C%EC%8A%A4%ED%85%9C-%EA%B5%AC%EC%B6%95%EA%B8%B0
- K-A. https://github.com/open-telemetry/opentelemetry-java-instrumentation/discussions/11403 ; https://github.com/open-telemetry/opentelemetry-java-instrumentation/issues/12934
- K-B. https://news.ycombinator.com/item?id=35867510 ; https://news.ycombinator.com/item?id=23136582
- K-C. https://news.ycombinator.com/item?id=46346796
- K-D. https://github.com/micrometer-metrics/tracing/issues/786 ; https://news.ycombinator.com/item?id=44292507
- K-heur 2, 3, 5. https://news.ycombinator.com/item?id=18907894 ; https://www.srue.kr/blog/spring-boot-actuator-monitoring ; https://github.com/spring-projects/spring-boot/issues/36272
- K-scene 3. https://medium.com/daangn/%EC%9E%85%EC%82%AC-2%EA%B0%9C%EC%9B%94%EC%B0%A8-%EB%B0%B1%EC%97%94%EB%93%9C-%EA%B0%9C%EB%B0%9C%EC%9E%90%EC%9D%98-%EC%9A%B0%EB%8B%B9%ED%83%95%ED%83%95-%EA%B0%9C%EB%B0%9C-%EC%84%B1%EC%9E%A5%EA%B8%B0-048b1e2403da
- K-scene 4. https://srivvs.com/insights/what-i-learned-from-my-first-incident
- K-scene 1. Source withheld on purpose.

---

## 7. Research limits, and the fact-checker's list

### 7.1 Do not state, or state only with its condition

| Item | Rule |
|---|---|
| Yuan 92% | only of the 48 **catastrophic** failures, in 5 distributed data systems |
| Tail at Scale 63% | arithmetic on a hypothetical, not a measurement |
| Microsoft incident percentages | "in one study of 152 Microsoft Teams incidents" |
| Grafana "65%" | the headline "65% are investing in both Prometheus and OpenTelemetry" counts "investigating" and proof-of-concept work; **not** production use. Production (derived sums): OpenTelemetry about 41%, Prometheus about 59%, of 1,363 self-selected respondents |
| -19.55% overhead | master's thesis, agent, trivial endpoints; cite the thesis |
| Kalman | no quotation marks around the modern definition |
| Netflix virtual threads (2024-07-29) | the original was blocked and secondary summaries disagree; **do not state the root cause**. Safe paraphrase: services on Java 21, Spring Boot 3 and embedded Tomcat stopped responding after virtual threads were enabled |
| SRE Workbook low-traffic 1,000x | wrong; 100x |
| Huawei survey | 18 engineers; give counts (17 of 18), not bare percentages |
| Dapper / Hindsight / MooBench numbers | give year, hardware or cluster, and conditions |
| MTTR 3x | Google's internal experience, no method |
| Averages | teaching, not evidence |
| Agent against starter speed | no benchmark; claim nothing |
| Our own test | functional only; no performance or cost conclusions |
| Citation counts | do not print |
| Karrot SRE Day 2026 session | title only; not evidence |
| K-scene 1 | anonymous and generic only |

### 7.2 NEEDS CHECK: open items in one place

**A. Affects what readers type (highest priority)**
1. The recommended stack end to end: scrape + OTLP traces + chosen log route + Grafana (5.4).
2. `management.otlp.metrics.export.enabled=false` with the starter: read in source, not run.
3. `prometheus.yml` and `rules.yml`: syntax only; the 6 h / 30 min rules were never written out.
4. Alloy: not run; file tailing against stdout; resulting labels and LogQL unknown.
5. B1's `logback-spring.xml` without `logging.structured.format.console`: that XML uses Boot's structured encoder and the listed YAML does not set the format. Expected fix is to set it; confirm behaviour.
6. Custom executor fix (5.5): source read, community confirmed on Boot 3; not run on 4.2.
7. Actuator security with Prometheus and probes (5.7): needs a tested second filter chain or `permitAll` rule.
8. The `@RestControllerAdvice` fix for the missing trace id on 500s (B2 item 3): inference.
9. Kafka metric names and `spring_kafka_*` Prometheus forms: derived, not observed.
10. Tail sampling YAML, preStop, Kubernetes probes, Reactor propagation: not run.
11. `logback_events_total` label values: letter case not recorded.
12. The 3.x and 4.0/4.1 columns of 5.3: from changelogs and community only.

**B. Wording and attribution**
13. Short quotes inside tables and bullets of `web.md` were not re-matched by script; match before printing.
14. The "maximum number of `uri` tags" WARN text: copy from a real run.
15. LY Corporation "over 200 billion metrics/day": meaning unclear.
16. OpenTelemetry agent creates spans at framework boundaries, not on every method: confirm in the OpenTelemetry docs before contrasting with R11.
17. Java agent and community starter "Logs over OTLP: included" (A10): paraphrase.
18. USE method "first published 2012": paraphrase.
19. Jaeger's 0.1% default sampling (R4): as of the paper; do not state as current.
20. Community starter on Boot 4: docs name only "2.6+ and 3.1+"; untested, so do not say it fails or works.
21. Naveen Metta's 24-pod numbers and all Medium posts: paraphrase, numbers unverified.

### 7.3 Not covered
- Missing building blocks: a compose file, Grafana data sources and dashboard JSON, an Alertmanager receiver config, LogQL beyond one selector, a sample custom business counter, Tempo retention, managed-cloud setups. These need writing from official docs plus a test run.
- No paper measures label cardinality. No study covers Spring Boot with Micrometer Tracing. Incident studies come from very large cloud providers.
- Reddit and OKKY refused access and contribute nothing; Lobsters appears only as a paraphrase; Medium posts are paraphrased. Hacker News leans senior, US and infrastructure.
- Nothing usable from Naver D2, Kakao's main tech blog, Coupang or Karrot on Spring Boot observability. The Toss Payments SLASH 23 talk was read as an abstract only.
- Little evidence on percentile or SLO practice in small teams.
- All three researchers delivered; none failed.

---

## Freshness ledger

All sources were searched or read on **2026-12-24**.

| Source | Published / version | Ageing risk |
|---|---|---|
| A1 tool versions | GitHub releases as of 2026-12-24 | **High**: recheck at publication |
| A2 support dates | api.spring.io, read 2026-12-24 | High: 4.0 free support ends 2026-12-31 |
| S1, S2, L1-L3 Boot reference and source | 4.2.1, 2026-12-18 | Medium: pinned to a tag |
| S3 Spring blog | 2025-11-18, written for 4.0 | Medium: predates the 4.2 common endpoint |
| S4 OpenTelemetry Java docs | unversioned, main branch | High |
| S5 Framework reference | 7.1.1, 2026-12-17 | Medium |
| S6 CNCF post | 2026-12-17 | Low |
| S7 Boot wiki | last edited 2026-12-21 | Medium |
| S8 SRE Book | 2016 | Low (classic) |
| S9 RED | 2018-08-02 | Low |
| S10 USE | undated | Low |
| S11 Kakao Pay | 2026-02-25 | Low |
| S12, S13, S27 Prometheus docs | functions at v3.17.0; "practices" pages unversioned | Medium |
| S14 Micrometer docs | 1.18.1 | Medium |
| S15 Cloudflare | 2023-03-03 | Scale figures dated 2023 |
| S16 Woowahan Bros leak | 2019-05-24 | Old stack |
| S17 W3C Trace Context | Recommendation, version 00 | Low |
| S18 OpenTelemetry sampling; tail processor | unversioned; processor is beta | High |
| S19 Loki docs | unversioned | Medium |
| S20 Tempo | 3.0 release notes | Medium |
| S21 Reactor; Spring Kafka | current; 4.2.1 | Medium |
| S22 Prometheus exemplars | unversioned | Medium |
| S23 LINE | 2021-04-16 | Old stack (Sleuth, B3) |
| S24 Woowahan Bros MDC | 2020-02-19 | Old stack |
| S25 Toss | 2023; 2025-09-19 | Low |
| S26 SRE Workbook | 2018 | Low |
| S28 Grafana dashboards docs | unversioned | Low |
| S29 LY SLO | 2025-02-21; 2026-04-22 | Low |
| S30 Woowahan Bros incidents | 2026-02-03 | Low |
| S31 Wiz; CVE; Woowahan Bros security | 2024-12-16; 2026-11-19; 2022-10-27 | The 2022 property name is outdated |
| S32 OWASP | unversioned | Low |
| S33 Pyroscope; OBI; JEP 491; LY platform | agent 2.9.2; 1.0.x; Java 24; 2026-02-04 | High for OBI |
| R1 | 1963 | none |
| R2 | 2019 | Low |
| R3 | 2010 | Numbers dated (hardware) |
| R4 | 2023 | Low; its Jaeger default may be stale |
| R5 | 2013 | Low |
| R6 | 2019 | Low |
| R7 | 2015 | Scale dated 2015 |
| R8 | 2022 | Low |
| R9 | 2022 | Low |
| R10 | 2014 | Low |
| R11 | 2026; agent 1.56.0 against current 2.34.0 | Medium |
| R12 and thesis | 2025; instrumentation 2.3.0, Java 17; Boot version not recorded | Medium |
| R13 | 2026-03-18; responses 1 Oct 2025 - 10 Jan 2026 | Yearly |
| K1 | 2025-11-26 to 2026-04-29; Boot 4.0+ | Medium |
| K2 | 2022-11 to 2023-06; Boot 3.0.x | **Old advice**; use docs |
| K3 | 2023-03 to 2026-10; docs check on 4.1 | Medium |
| K4 | 2023; Boot 3 | RestTemplate deprecated in 4.2 |
| K5 | 2022-12 to 2025-04; Boot 3 | Defaults rechecked |
| K6 | 2023-06 to 2025-05 | Property names differ by version |
| K7 | 2023-08 to 2024-05 | Low |
| K8 | 2022-02 to 2026-04; 11st on Boot 3.2.1 | Low |
| K9 | 2026-03-26; one undated | Low |
| K10 | 2024-07 to 2026-05; one undated | Low |
| K11 | 2022-01 to 2025-12 | Prices dated |
| K12 | 2020-10 to 2025-05 | Partly outdated since 3.5 |
| K13 | 2021-03 to 2024-08 | Low |
| K14 | 2025-07 to 2025-10 | Low |
| K-A to K-D | 2020 to 2026; most of K-A predates Boot 4's starter | Medium |
| K-scenes, K-heur | 2019 to 2026 | Low |
