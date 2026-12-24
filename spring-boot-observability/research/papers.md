# Paper Research: Observability for the Spring Boot Ecosystem

- Genre: tech-book / Language: en / Collected: 2026-12-24
- Selected: 12 papers, plus 1 industry survey (not peer reviewed, kept separate)
- Citation counts: OpenAlex, 2026-12-24. They differ from Google Scholar; do not print them in the book.
- Access labels: **Full text** = the paper's own text was opened and quotes were copied from it (relevant sections read, not necessarily every page). **Abstract only** and **secondary citation** as named.
- Quotes: line-break hyphens and ligatures from PDF extraction were repaired; wording is unchanged. Items marked "(derived)" are my arithmetic, not a figure printed in the source.

## Quick map: which claim can lean on which paper

| Claim in the book | Source | Strength / caution |
|---|---|---|
| "Observability" comes from control theory | 1 | Strong for the origin; the popular one-line definition is a paraphrase, not a Kalman quote |
| Observability is an organisational problem as well as a tooling one | 2 | Qualitative, 28 interviews |
| Sampling exists because tracing costs something | 3, 4, 12 | Strong; numbers are environment-specific |
| Head sampling misses rare errors; tail sampling costs more | 4 | Strong; the authors are promoting a third approach |
| Averages mislead; fan-out amplifies slow calls | 5, 6 | Strong |
| You cannot average percentiles; use mergeable histograms/sketches | 6 | Supports mergeability; does not test Micrometer or Prometheus |
| Every unique time series costs something | 7 | Shows scale and design; not a study of label cardinality |
| Not every incident is a code bug; many are reported by people, not monitors | 8 | One Microsoft service, 152 incidents |
| Noisy or vague alerts wear out on-call engineers | 9, 13 | Survey of 18 engineers at one cloud provider; vendor survey |
| Handle and log exceptions properly | 10 | Strong, 4 of the 5 systems are Java; data systems, not web apps |
| Agent overhead on Spring Boot | 11, 12 | Benchmarks; never quote the percentages as "what you will see" |

---

## Paper 1: Mathematical Description of Linear Dynamical Systems
- Authors, year: R. E. Kalman, 1963
- Venue: Journal of the Society for Industrial and Applied Mathematics, Series A: Control, 1(2), pp. 152-192
- DOI: 10.1137/0301010
- Citations: 2,404
- Access: **Full text** (scanned copy hosted at Duke: https://people.duke.edu/~hpgavin/SystemID/References/Kalman-JSIAM-1963.pdf)
- Related original, **not seen**: R. E. Kalman, "On the General Theory of Control Systems", 1st IFAC Congress, Moscow, 1960. Known here only through Kalman's own 1963 reference list (Butterworths, London, 1961, Vol. 1, pp. 481-492) and Crossref (10.1016/S1474-6670(17)70094-8, IFAC Proceedings Volumes 1(1), pp. 491-502). The two page ranges disagree. Cite the 1963 paper for wording; mention 1960 only as the earlier appearance.
- Summary: Compares two ways of describing a system: by its internal state, and by its input/output behaviour. Shows that, for linear systems, input/output behaviour reveals only the part of the system that is both controllable and observable. Observability is a yes/no mathematical property of a model, not a set of tools.
- Quotable:
  > "the input/output relations determine only one part of a system, that which is completely observable and completely controllable." (Abstract, p. 152)

  > "The 'dual' of controllability is observability, which depends only on the outputs but not on the inputs." (p. 162; scan has OCR damage in "dual" and "observability", restored here)
- Caution: "how well internal state can be inferred from external outputs" is the common modern paraphrase. It does **not** appear in the passages read here, so do not put it in quotation marks as Kalman's words. In software the word is used as a matter of degree, by analogy.
- What it means for a junior reader: your service has internal state you cannot see in production. If the outputs (logs, metrics, traces) do not reflect some part of it, no dashboard will show it. Two or three sentences of history is enough; no equations.

## Paper 2: On Observability and Monitoring of Distributed Systems - An Industry Interview Study
- Authors, year: Sina Niedermaier, Falko Koetter, Andreas Freymann, Stefan Wagner, 2019
- Venue: Service-Oriented Computing (ICSOC 2019), LNCS, pp. 36-52
- DOI/arXiv: 10.1007/978-3-030-33702-5_3 / arXiv:1907.12240
- Citations: 145
- Access: **Full text** (arXiv v1; page numbers below are arXiv pages)
- Method: 28 semi-structured interviews, 45 minutes on average, February-April 2019. Participants came from monitoring-tool users and providers across software/IT services, IoT, telecom, insurance and consulting. Recruited through personal contacts and developer conferences; mostly conducted in German.
- Findings: the challenges include growing and underestimated system complexity, company culture, no central view, a flood of data, dependence on experts, lack of experience and time, and unclear non-functional requirements. The study reports themes, not percentages, so do not attach numbers to them.
- Quotable:
  > "The volume and amount of alerts are currently challenging, we are not able to prioritize the customer impacting ones." (interviewee E17, p. 8)

  > "Most participants mentioned the limited time as reason for an iterative, often reactive development of system observability and monitoring." (p. 9)

  > "Monitoring is a prerequisite for any development and operation. Many interviewees indicated to consider monitoring from the start." (p. 13)
- What it means for a junior reader: teams commonly add observability after something hurts. Adding health checks, metrics and correlation IDs while the service is small is the cheaper habit. Good for the preface or first chapter.

## Paper 3: Dapper, a Large-Scale Distributed Systems Tracing Infrastructure
- Authors, year: Benjamin H. Sigelman, Luiz André Barroso, Mike Burrows, Pat Stephenson, Manoj Plakal, Donald Beaver, Saul Jaspan, Chandan Shanbhag, 2010
- Venue: Google Technical Report dapper-2010-1 (April 2010). A technical report, not a peer-reviewed paper.
- DOI: none. https://research.google.com/archive/papers/dapper-2010-1.pdf
- Citations: 1,010
- Access: **Full text**
- Summary: Google's in-house tracer, organised around traces, spans and annotations. Instrumentation sits in a few shared libraries so application teams do little. Its three design goals include low overhead and application-level transparency. Sampling is what made always-on tracing affordable.
- Key numbers:
  - Effect of sampling on a Google **web search cluster**, compared with no tracing (Table 2, p. 7). Experimental error is 2.5% for latency and 0.15% for throughput:

    | Sampled | Avg latency | Avg throughput |
    |---|---|---|
    | 1/1 | +16.3% | -1.48% |
    | 1/2 | +9.40% | -0.73% |
    | 1/4 | +6.38% | -0.30% |
    | 1/8 | +4.12% | -0.23% |
    | 1/16 | +2.12% | -0.08% |
    | 1/1024 | -0.20% | -0.06% |

  - Creating and destroying a root span: 204 ns on average; non-root span: 176 ns; on a 2.2 GHz x86 server (p. 6).
  - The first production version sampled 1 in 1,024 candidates uniformly (p. 7).
- Quotable:
  > "a sample of just one out of thousands of requests provides sufficient information for many common uses of the tracing data." (p. 2)

  > "If a notable execution pattern surfaces once in such systems, it will surface thousands of times. Services with lower volume – perhaps dozens rather than tens of thousands of requests per second – can afford to trace every request" (p. 8)
- Caution: 2010 hardware and Google's own libraries. The table shows the shape of the trade-off, not today's Java overhead.
- What it means for a junior reader: sampling is a volume decision. A low-traffic service can keep every trace; copying a big company's tiny rate onto it leaves nothing to look at.

## Paper 4: The Benefit of Hindsight: Tracing Edge-Cases in Distributed Systems
- Authors, year: Lei Zhang, Zhiqiang Xie, Vaastav Anand, Ymir Vigfusson, Jonathan Mace, 2023
- Venue: 20th USENIX NSDI, pp. 321-339. https://www.usenix.org/conference/nsdi23/presentation/zhang-lei
- arXiv ID: 2202.05769 (preprint, 2022). DOI: not found.
- Citations: 44 (preprint record)
- Access: **Full text**
- Summary: Gives a clear account of the head/tail trade-off, then proposes a third option: keep trace data briefly on each node and collect it only when a problem is detected.
- Key numbers (93-service topology derived from Alibaba traces, 544-core private cluster, 1% of requests randomly marked as edge cases, Jaeger clients with an OpenTelemetry collector; pp. 328-329):
  - 1% head sampling: captured about 1% of edge cases; peak throughput and latency comparable to no tracing; at most 1.4 MB/s of network traffic.
  - Tail sampling: captured about 100% at 1,000 requests/s, but 71% at 2,000 and 28% at 3,000, because an overloaded pipeline dropped spans; 14% lower peak throughput; up to 78 MB/s.
  - Separate worst case, two services doing no other work (p. 331): 71.0k requests/s with no tracing, 70.2k with 1% head sampling, 41.4k with tail sampling (-41.7%).
- Quotable:
  > "a low head-sampling probability (e.g. 0.1%) means a trace of the problem will exist with low probability (i.e. 0.1%)." (p. 323)

  > "Unlike head sampling, the application will still trace all requests and will incur all expenses of generating and ingesting the trace data" (p. 323)
- Caution: the authors are arguing for their own system, and the tail numbers come from one test setup deliberately pushed to overload. Not a verdict on tail sampling in general. The paper also says head sampling is on by default in Jaeger at 0.1%; that is as of the paper, so check current docs.
- What it means for a junior reader: with 1% head sampling, the one failed request a customer complains about is probably not recorded. Tail sampling can keep errors and slow requests, but the application still produces every span and the collector must be sized for all of them.

## Paper 5: The Tail at Scale
- Authors, year: Jeffrey Dean, Luiz André Barroso, 2013
- Venue: Communications of the ACM, 56(2), pp. 74-80
- DOI: 10.1145/2408776.2408794
- Citations: 2,940
- Access: **Full text** (https://www.barroso.org/publications/TheTailAtScale.pdf)
- Summary: Rare slowness in one component becomes common slowness for users once a request touches many components. Lists causes of variability and techniques that tolerate it, such as hedged requests.
- Key numbers:
  - Hypothetical model (p. 76): each server typically answers in 10 ms with a p99 of 1 s. One server: 1 in 100 requests is slow. Waiting for 100 in parallel: 63% are slow. (derived: 1 - 0.99^100 = 63.4%, assuming independence)
  - Same model with only 1 in 10,000 slow, 2,000 servers: almost one in five user requests exceeds 1 s.
  - Real Google service (p. 76, Table 1): p99 of a single random leaf request, measured at the root, 10 ms; p99 for all leaves to finish, 140 ms.
  - Hedged requests, BigTable benchmark reading 1,000 keys over 100 servers (p. 77): a hedge after 10 ms cut p99.9 from 1,800 ms to 74 ms with 2% more requests.
- Quotable:
  > "If a user request must collect responses from 100 such servers in parallel, then 63% of user requests will take more than one second" (p. 76)
- Caution: the 63% is arithmetic on an idealised example, not a measurement. Say so.
- What it means for a junior reader: "only 1% of calls are slow" is not reassuring when one page makes many calls. A scaled-down version suits a Spring Boot reader: 10 parallel calls, each 1% slow, gives about 1 slow page in 10 (derived: 1 - 0.99^10 = 9.6%).

## Paper 6: DDSketch: A Fast and Fully-Mergeable Quantile Sketch with Relative-Error Guarantees
- Authors, year: Charles Masson, Jee E. Rim, Homin K. Lee (Datadog), 2019
- Venue: Proceedings of the VLDB Endowment, 12(12), pp. 2195-2205
- DOI/arXiv: 10.14778/3352063.3352135 / arXiv:1908.10693
- Citations: 125
- Access: **Full text**
- Summary: Explains why monitoring needs percentiles, why exact percentiles are too expensive, and why compact summaries must be mergeable across hosts and time windows. Proposes a sketch that bounds the error of the value itself (say, within 1%) rather than the error in rank.
- Key numbers:
  - Example set of 2 million web request response times (Figure 3, p. 2196): a sketch with rank accuracy 0.005 asked for p99 may return anything between p98.5 and p99.5, which here means "anywhere from 2 to 20 seconds".
  - Figure 2 (p. 2195): one endpoint's average latency sits closer to p75 than to p50.
- Quotable:
  > "the median response time might be in the milliseconds whereas there could be a couple of outlying responses that take minutes (Figure 3). A simple average, while easy to monitor can be easily skewed by outlying values" (p. 2196)

  > "Quantiles are famously impossible to compute exactly without holding on to all the data" (p. 2196)

  > "several combined sketches must be as accurate as a single sketch of the same data." (Abstract, on mergeability)
- Family context: the paper calls HDR Histogram "the only relative-error sketch in the literature to our knowledge" before its own: fully mergeable, but limited to a bounded range. t-digest: Ted Dunning and Otmar Ertl, "Computing Extremely Accurate Quantiles Using t-Digests", arXiv:1902.04023 (2019; citations 105; first page read only), which also supports combining separately computed summaries.
- Caution: vendor authors. The paper does not evaluate Prometheus histograms or Micrometer; take those behaviours from their docs.
- What it means for a junior reader: sums and counts from three instances add up to a correct overall average, but three p99 values cannot be combined into an overall p99. Publish mergeable data (histogram buckets) and compute the percentile afterwards.

## Paper 7: Gorilla: A Fast, Scalable, In-Memory Time Series Database
- Authors, year: Tuomas Pelkonen, Scott Franklin, Justin Teller, Paul Cavallaro, Qi Huang, Justin Meza, Kaushik Veeraraghavan (Facebook), 2015
- Venue: Proceedings of the VLDB Endowment, 8(12), pp. 1816-1827
- DOI: 10.14778/2824032.2824078
- Citations: 440
- Access: **Full text**
- Summary: Facebook's in-memory store for recent monitoring data. Neighbouring points in a series resemble each other, so timestamps (delta-of-delta) and values (XOR) compress very well. Recent data matters most for operations.
- Key numbers (Facebook, spring 2015):
  - More than 2 billion unique time series, about 12 million points per second (p. 1817).
  - 16 bytes per point down to 1.37 on average, a 12x reduction (p. 1817); the 1.37 figure uses two-hour blocks.
  - At least 85% of queries to the older system (ODS) were for the past 26 hours (p. 1817).
  - 73x lower query latency and 14x higher query throughput than the HBase-backed store it replaced (p. 1816).
  - 26 hours of data fit in 1.3 TB of RAM across 20 machines at launch; the cluster later grew to 80 machines through data growth (p. 1819).
- Quotable:
  > "We noticed that at least 85% of all queries to ODS was for data collected in the past 26 hours." (p. 1817)
- Caution: the paper does **not** study label cardinality and does not use the term as Prometheus users do. It supports "a series is the unit of storage, and points inside a series are cheap". The step to "so a userId tag is dangerous" needs the Prometheus/Micrometer docs.
- What it means for a junior reader: more points in an existing series compress to almost nothing; a new series brings its own key and its own buffers. A tag with unbounded values creates series, which is the expensive direction.

## Paper 8: How to Fight Production Incidents? An Empirical Study on a Large-scale Cloud Service
- Authors, year: Supriyo Ghosh, Manish Shetty, Chetan Bansal, Suman Nath (Microsoft), 2022
- Venue: ACM Symposium on Cloud Computing (SoCC '22), pp. 126-141
- DOI: 10.1145/3542929.3563482
- Citations: 123
- Access: **Full text** (Microsoft Research PDF)
- Method: 152 high-severity incidents (severity 0-2) in Microsoft Teams with complete postmortems, labelled by hand. All percentages below are of these 152 unless stated.
- Key numbers:
  - Root cause (Figure 1, p. 129): code bug 27.0%, dependency failure 16.4%, infrastructure 15.8%, deployment error 13.2%, config bug 12.5%, database/network 10.5%, authentication failure 4.6%.
  - Mitigation (Figure 2): rollback 22.4%, infrastructure change 21.1%, external fix 15.8%, config fix 13.2%, ad-hoc fix 11.8%, code fix 7.9%, transient 7.9%.
  - Detection (p. 133): about 55% by automated watchdogs; 29% reported by external users or customers; 10% by partner teams; 6% by the service team itself.
  - Detection failures (Figure 4, p. 133): monitor bug 10.5%, no monitors 8.6%, telemetry coverage gap 8.6%.
- Quotable:
  > "While 40% incidents were root caused to code or configuration bugs, a majority (60%) were caused due to non-code related issues in infrastructure, deployment, and service dependencies." (Finding 1, p. 129)

  > "Although 40% incidents were caused by code/configuration bugs, nearly 80% of incidents were mitigated without a code or configuration fix." (Finding 2, p. 131)

  > "≈17% of incidents either lacked monitors or telemetry coverage, both of which result in significant detection delays." (Finding 7, p. 134)
- Caution: one very large service. The authors excluded about 35% of recent high-severity incidents for lacking a complete postmortem, and say the results may not carry over to other cloud systems (p. 129). Write "in one study of 152 Microsoft Teams incidents", never "X% of incidents".
- Companion: Ganatra et al., "Detection Is Better Than Cure: A Cloud Incidents Perspective", ESEC/FSE 2023, pp. 1891-1902, DOI 10.1145/3611643.3613898. **Abstract only**: studies a year of Microsoft incidents to find monitoring gaps. No numbers taken.
- What it means for a junior reader: a green unit-test suite does not cover the majority of these causes. Watch dependencies, deployments and resources too, and learn to roll back before you learn to hot-fix. Annotating deployments on dashboards follows naturally.

## Paper 9: Characterizing and Mitigating Anti-patterns of Alerts in Industrial Cloud Systems
- Authors, year: Tianyi Yang, Jiacheng Shen, Yuxin Su, Xiaoxue Ren, Yongqiang Yang, Michael R. Lyu, 2022
- Venue: IEEE/IFIP DSN 2022, pp. 393-401
- DOI/arXiv: 10.1109/DSN53405.2022.00047 / arXiv:2204.09670
- Citations: 18
- Access: **Full text** (arXiv; page numbers mapped from its 9 pages onto pp. 393-401)
- Method: over 4 million alerts across two years from Huawei Cloud (11 services, 192 microservices, 2,010 alert strategies), plus a survey of 18 on-call engineers.
- Findings: four individual anti-patterns (A1 unclear name or description, A2 misleading severity, A3 improper or outdated rule, A4 transient and toggling alerts) and two collective ones (A5 repeating, A6 cascading).
- Key numbers (denominator is 18 engineers):
  - 17 of 18 say alert storms greatly fatigue them. The study counts more than 100 alerts per hour in a region as a storm, and reports storms weekly or even daily (p. 397).
  - All agree unclear names have an impact; 61.1% rate it high (p. 396).
  - 94.4% agree that transient/toggling alerts, and repeating alerts, have an impact (p. 397).
  - One storm, 7:00-11:59 AM: 2,751 alerts; a single lowest-level WARNING rule made up around 30% of the alerts each hour (p. 397).
- Quotable:
  > "on-call engineers being hindered from quickly locating and fixing faulty cloud services because of the vast existence of misleading, non-informative, non-actionable alerts." (Abstract, p. 393)

  > Examples of unclear names: "Elastic Computing Service is abnormal", "Instance x is abnormal" (p. 396)
- What it means for a junior reader: the six patterns work as a review checklist for alert rules. Rename "Instance x is abnormal" to say what is broken, for whom, and what to do first; add a duration condition so brief spikes do not page anyone.

## Paper 10: Simple Testing Can Prevent Most Critical Failures: An Analysis of Production Failures in Distributed Data-Intensive Systems
- Authors, year: Ding Yuan, Yu Luo, Xin Zhuang, Guilherme Renna Rodrigues, Xu Zhao, Yongle Zhang, Pranay U. Jain, Michael Stumm, 2014
- Venue: 11th USENIX OSDI. https://www.usenix.org/system/files/conference/osdi14/osdi14-paper-yuan.pdf
- DOI: none verified
- Citations: 302
- Access: **Full text**
- Method: 198 randomly sampled user-reported failures from Cassandra, HBase, HDFS, MapReduce (all Java) and Redis (C). 48 of them were catastrophic.
- Key numbers:
  - 92% of the 48 **catastrophic** failures came from incorrect handling of non-fatal errors that software had explicitly signalled (Finding 10, p. 256). For non-catastrophic failures the figure is 25%.
  - 35% of catastrophic failures involved trivial handler faults: empty or log-only handler, aborting on an over-general exception, or a FIXME/TODO in the handler (p. 250).
  - 76% of the 198 printed an explicit failure-related error message (Finding 6); in 84%, all triggering events were logged (Finding 7) (p. 254).
  - Median log messages printed per failure: 824, from 73 of the 198 failures reproduced with a minimal workload, start-up and shut-down excluded (Finding 8, pp. 254-255).
- Quotable:
  > "almost all (92%) of the catastrophic system failures are the result of incorrect handling of non-fatal errors explicitly signaled in software." (p. 250)

  > "the error handler is simply empty or only contains a log printing statement" (p. 250)

  > "Logs are noisy: the median of the number of log messages printed by each failure is 824." (Finding 8, p. 254)
- Caution: distributed data systems, not Spring web services, and bug-tracker failures only. The "92%" applies to catastrophic failures, not all failures.
- What it means for a junior reader: `catch (Exception e) { log.error(...); }` is on the list of dangerous patterns, because logging is not handling. The evidence is usually in the logs already; the hard part is finding it, which is the case for structured logs and trace IDs.

## Paper 11: Benchmarking the Overhead of Distributed Tracing Agents
- Authors, year: David Georg Reichelt, Shinhyung Yang, Marcel Hansson, Wilhelm Hasselbring, 2026
- Venue: 17th ACM/SPEC ICPE '26, Florence, pp. 147-161
- DOI: 10.1145/3777884.3797004. Dataset: 10.5281/zenodo.17639772
- Citations: 9
- Access: **Full text** (conference preprint: https://icpe2026.spec.org/preprint/Benchmarking_the_Overhead_of_Distributed_Tracing_Agents_2.pdf; page numbers mapped from the preprint)
- Method: MooBench microbenchmark, seven Java agents, **every method call traced**. 2,000,000 executions, 10 JVM starts per configuration, call depth 10. AMD Ryzen 7 5700G with OpenJDK 21.0.8, and a Raspberry Pi 5. OpenTelemetry Java Agent 1.56.0.
- Key numbers (x86_64):
  - Added cost per traced method call, from regression over call depth (Table 3, p. 152): Kieker 134 ns, OpenTelemetry 315 ns, Elastic APM 385 ns, SkyWalking 392 ns, inspectIT 657 ns. (Pinpoint 93 ns and Scouter 134 ns are not comparable: both lost records.)
  - Whole benchmark call at depth 10 (Table 2, p. 151): OpenTelemetry exporting to Zipkin 3,621 ns, against roughly 64 ns uninstrumented (that baseline is printed under the Elastic APM configuration).
- Quotable:
  > "the industry standard implementation of OpenTelemetry is comparably slow, while the Kieker agent has the lowest overhead among the functionally correct frameworks" (Abstract)

  > "practitioners should be cautious when extrapolating the exact overhead values to real-world workloads." (p. 156)
- Caution: some authors work on Kieker, the winner. Tracing every method is not how the OpenTelemetry agent is normally used; it normally creates spans at framework boundaries such as HTTP and JDBC (check the wording against the OpenTelemetry docs).
- What it means for a junior reader: a span costs well under a microsecond, tiny next to a database query. Trouble starts when spans go on small methods called thousands of times. (derived: 20 spans per request x 315 ns is about 6 microseconds, ignoring export and GC)

## Paper 12: Investigating Performance Overhead of Distributed Tracing in Microservices and Serverless Systems
- Authors, year: Anders Nõu, Sacheendra Talluri, Alexandru Iosup, Daniele Bonetta, 2025
- Venue: Companion of the 16th ACM/SPEC ICPE, pp. 162-166
- DOI: 10.1145/3680256.3721316
- Citations: 28
- Access: paper **abstract only**. The Spring figures below come from the **full text of the first author's master's thesis** on the same work (Anders Nõu, Vrije Universiteit Amsterdam / Universiteit van Amsterdam, https://sacheendra.github.io/assets/pdf/theses/anders_msc.pdf). Cite the thesis for them, not the paper.
- Method: TechEmpower web benchmarks in Flask, **Java Spring**, Go and Node.js, with and without auto-instrumentation; load raised until the app container reached 75% CPU; repeated five times. One node, Intel Xeon Silver 4416+, 256 GB RAM, Java 17, OpenTelemetry Java Instrumentation 2.3.0 (thesis pp. 18-19, 26-27).
- Key numbers:
  - Paper abstract, all stacks: throughput down 19-80%, latency up by as much as 175%. The thesis ties the 175% to a short **serverless** function, not a web service.
  - Java Spring, mean over four endpoints (thesis Table 3.6, p. 41): 952.5 requests/s plain, 766.25 with OpenTelemetry (-19.55%), 737.5 with Elastic APM (-22.57%). Smallest drop of the four stacks; Node.js was worst.
  - Java Spring latency (thesis Table 3.7, p. 44): median 0.84 ms to 0.93 ms with OpenTelemetry (derived: +11%); mean 81.13 to 112.85 ms (+39%); p95 6.75 to 19.06 ms.
- Quotable:
  > "Our findings reveal that serializing trace data for export is the largest cause of overhead." (Paper abstract)

  > "Java Spring exhibits the lowest overhead with microservice applications, while Node.js shows the most significant impact on throughput." (Thesis, MF3.2, p. 39)
- Caution: endpoints do almost no work (JSON "Hello, World!", small queries), so relative overhead looks large. The sampling rate for the web experiment was not confirmed in the sections read. The gap between Spring's mean (81 ms) and median (0.84 ms) points to extreme outliers; prefer the median and throughput figures.
- What it means for a junior reader: tracing is not free, and Spring Boot fared best in this test. The right response is to load-test your own service with the agent on and off. The Spring row also happens to be a good real example of a mean that misleads.

---

## Industry survey (not a paper)

### 13. Grafana Labs, 4th annual Observability Survey (2026)
- Source: https://grafana.com/observability-survey/2026/ (press release dated 2026-03-18). Page read in full, 2026-12-24.
- Method: 1,363 responses, online and in person, 1 Oct 2025 - 10 Jan 2026, promoted through Grafana's own website, newsletters, social channels and events. **Self-selected and vendor-run**, so expect a tilt towards Grafana, Prometheus and open source.
- Key numbers (share of respondents):
  - Biggest obstacle to faster incident response: alert fatigue, 30%, the top answer across all roles.
  - Biggest concerns: complexity/overhead 38%, signal-to-noise 34%, cost 31%.
  - OpenTelemetry in production: 20% a few workloads, 10.9% a majority, 10.3% all (derived sum: about 41%).
  - Prometheus in production: 20.3%, 17.6%, 21.3% (derived sum: about 59%).
  - OpenTelemetry used for metrics 57%, traces about half, logs 48%, profiles 9%.
- Quotable:
  > "30% of respondents cite alert fatigue—the most common response by a wide margin."
- Caution: the headline "65% are investing in both Prometheus and OpenTelemetry" counts "investigating" and proof-of-concept work. Do not restate it as production use.
- What it means for a junior reader: the stack in this book is mainstream, and the usual complaint is too much noise and complexity rather than too little data.

---

## Gaps and limitations

- **Label cardinality**: no paper chosen here measures it. Use official Prometheus/Micrometer docs from the web research.
- **"Three pillars" and the software definition of observability**: no original academic source collected; treat as industry vocabulary.
- **Logging practice**: covered through paper 10. Yuan, Park, Zhou, "Characterizing Logging Practices in Open-Source Software" (ICSE 2012, pp. 102-112, DOI 10.1109/ICSE.2012.6227202) exists, but its PDF could not be opened, so nothing is quoted from it.
- **Incident studies** come from very large cloud providers; a small Spring Boot team will see different proportions.
- **Overhead**: no study found of Spring Boot with Micrometer Tracing (rather than an agent), and none on a current Spring Boot release was confirmed. The thesis's Spring Boot version was not recorded here.
