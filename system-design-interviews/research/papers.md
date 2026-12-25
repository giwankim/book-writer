# Papers: system design for mid-to-senior backend developers

Collected 2026-12-25. 25 core papers in Part 1, 15 supporting papers in Part 2.

**How to read this ledger**
- Every quote was string-matched against the full text of the linked PDF (ligatures, hyphenation and spacing normalised). "PDF p.N" is the page of that PDF file, not the printed page number. Some quotes are clauses, not whole sentences; do not add a full stop or capital that changes them. Exceptions are marked UNVERIFIED.
- DOIs were resolved in Crossref; "Crossref cites" is Crossref's count on 2026-12-25 and runs well below Google Scholar. USENIX page ranges come from the USENIX site or the PDF footers.
- Lines marked **Derived** are arithmetic or advice from this researcher, not claims made by the paper. Do not attribute them to the authors.
- Throughput and hardware numbers in older papers (1997-2015) are historical. Use them for ratios and reasoning, not as today's capacity figures.

## Which paper settles which design decision

| Design | Decision | Papers |
|---|---|---|
| URL shortener | cache-aside reads, negative lookups, analytics counts | 5, 14, 13, S3 |
| Rate limiter | token bucket per partition plus global; shed by priority | 8, 21, 11 |
| News feed | push vs pull per producer/consumer pair | 6, 4, 5 |
| Chat | per-partition ordering, client-visible dedup, fan-out | 9, 18, 20 |
| Ticket booking | optimistic validation vs locks; expiring holds | 17, 22, 8 |
| Payments / ledger | idempotency, sagas, entity boundaries | 18, 19, 20, S4 |
| Ride-hailing / proximity | frequently updated spatial index | S9 (thin, see Gaps) |
| Video / file storage | small-file metadata, erasure coding, chunked transcode | S6, S7, S8 |
| Notifications / job scheduler | leases, at-least-once, deferral, back-pressure | 22, S5, 11 |
| Typeahead | precomputed top-k in a trie | S10 |
| Ad-click aggregation | event time, watermarks, dedup, checkpoints | 10, 16, 15, 9 |
| Web crawler | politeness queues, URL-seen set | 23, 14 |
| Top-K / leaderboard | sketches vs exact counters | 12, S2, 13 |
| Key-value store | partitioning, quorum, consensus, storage model | 1, 2, 3, 7, 8, 24, 25 |
| Metrics / monitoring | time-series compression, recent-data tier | S1 |
| Estimation (all designs) | concurrency, scaling limits, fan-out latency | S11, S12, 11 |

---

# Part 1. Core papers

## 1. Dynamo: Amazon's Highly Available Key-value Store
- **Citation:** G. DeCandia, D. Hastorun, M. Jampani, G. Kakulapati, A. Lakshman, A. Pilchin, S. Sivasubramanian, P. Vosshall, W. Vogels. SOSP 2007, pp. 205-220. DOI 10.1145/1294261.1294281. Crossref cites: 1,769.
- **URL:** https://www.allthingsdistributed.com/files/amazon-dynamo-sosp2007.pdf
- **Core claim:** For some services (the shopping cart), rejecting a write costs more than reconciling conflicting versions later. Dynamo combines consistent hashing with virtual nodes, N/R/W replication, sloppy quorum with hinted handoff, vector clocks and Merkle-tree anti-entropy.
- **Decision it supports:** Choose leaderless, always-writable replication only when the application can merge conflicts. Tune N, R and W per workload.
- **Quotes:**
  > "To achieve this level of availability, Dynamo sacrifices consistency under certain failure scenarios." (PDF p.1)
  > "The common (N,R,W) configuration used by several instances of Dynamo is (3,2,2)." (PDF p.11)
- **Numbers:** Typical SLA is 99.9% of reads and writes within 300 ms (service contract level, not measured latency). In a 24-hour shopping-cart trace, 99.94% of requests saw exactly one version. Applications got successful responses, without timing out, for 99.9995% of requests.
- **Misreadings to avoid:**
  - Dynamo (2007, internal, leaderless) is not DynamoDB (Multi-Paxos leader per partition, see paper 8).
  - R + W > N does not by itself give linearizability. The paper says only that it "yields a quorum-like system", and Dynamo's quorum is sloppy.
  - Last-write-wins is one per-service option in the paper, not Dynamo's only conflict rule. It silently drops concurrent writes.
- **Feeds:** key-value store; cart-like state.

## 2. Bigtable: A Distributed Storage System for Structured Data
- **Citation:** F. Chang, J. Dean, S. Ghemawat, W. C. Hsieh, D. A. Wallach, M. Burrows, T. Chandra, A. Fikes, R. E. Gruber. OSDI 2006. Journal version: ACM TOCS 26(2), 2008, pp. 1-26, DOI 10.1145/1365815.1365816. Crossref cites: 2,253 (journal).
- **URL:** https://static.googleusercontent.com/media/research.google.com/en//archive/bigtable-osdi06.pdf
- **Core claim:** A sorted map, range-partitioned into tablets and stored as an in-memory table plus immutable SSTables, serves very different workloads if clients control locality through row-key design.
- **Decision it supports:** Row-key design is schema design. Range partitioning buys cheap scans; hashing buys even spread.
- **Quotes:**
  > "A Bigtable is a sparse, distributed, persistent multidimensional sorted map." (PDF p.1)
  > "Every read or write of data under a single row key is atomic (regardless of the number of different columns being read or written in the row)" (PDF p.2)
- **Numbers:** None needed; the 2006 benchmark figures are obsolete.
- **Useful detail:** Webtable reverses hostnames in row keys so pages of one domain sit together. Bloom filters let most lookups for non-existent rows or columns avoid disk.
- **Misreadings to avoid:** Bigtable does have transactions, for a single row. "Column store" is also misleading: column families group related columns, but the primary order is by row key.
- **Feeds:** key-value store, chat message storage, web crawler page store.

## 3. Spanner: Google's Globally-Distributed Database
- **Citation:** J. C. Corbett, J. Dean, M. Epstein, A. Fikes, C. Frost et al. OSDI 2012, pp. 251-264. Journal version: ACM TOCS 31(3), 2013, DOI 10.1145/2491245. Crossref cites: 1,178 (journal).
- **URL:** https://www.usenix.org/system/files/conference/osdi12/osdi12-final-16.pdf
- **Core claim:** If clocks expose their uncertainty as an interval, a database can assign globally meaningful commit timestamps and provide externally consistent transactions, by waiting out the uncertainty before making a commit visible.
- **Decision it supports:** Pay for cross-shard ACID where the invariant needs it (money, inventory) and accept the write latency.
- **Quotes:**
  > "We believe it is better to have application programmers deal with performance problems due to overuse of transactions as bottlenecks arise, rather than always coding around the lack of transactions." (PDF p.4)
  > "After commit wait, the coordinator sends the commit timestamp to the client and all other participant leaders." (PDF p.8)
- **Numbers:** Clock uncertainty in production was typically a sawtooth from about 1 to 7 ms over each poll interval. The expected commit wait is at least twice the average uncertainty (PDF p.8), and is typically overlapped with Paxos communication.
- **Misreadings to avoid:**
  - TrueTime does not make clocks perfect or remove coordination. Read-write transactions still use two-phase locking, Paxos, and two-phase commit across groups.
  - Spanner does not "beat CAP". A minority partition cannot commit writes.
  - Read-only transactions are the lock-free part, not writes.
- **Feeds:** payments/ledger, ticket booking, key-value store.

## 4. TAO: Facebook's Distributed Data Store for the Social Graph
- **Citation:** N. Bronson, Z. Amsden, G. Cabrera, P. Chakka, P. Dimov et al. USENIX ATC 2013, pp. 49-60.
- **URL:** https://www.usenix.org/system/files/conference/atc13/atc13-bronson.pdf
- **Core claim:** A cache that understands objects and associations (typed nodes and time-ordered edges) replaces client-managed look-aside caching for the social graph, with sharded MySQL underneath.
- **Decision it supports:** Model the social graph as objects plus association lists queried newest-first. Split caches into leader and follower tiers so one leader serialises writes per shard.
- **Quotes:**
  > "It has a minimal API and explicitly favors availability and per-machine efficiency over strong consistency" (PDF p.1)
  > "TAO's overall hit rate for reads was 96.4%." (PDF p.10)
- **Numbers:** A billion reads and millions of writes per second across the whole deployment, not per cluster. Slave storage lag: under 1 s during 85% of the tracing window, under 3 s for 99%, under 10 s for 99.8%. Association queries are capped, typically at 6,000 edges.
- **Misreadings to avoid:** TAO is not a graph database for multi-hop traversal. Its API is point lookups and one-hop range queries.
- **Feeds:** news feed, chat membership.

## 5. Scaling Memcache at Facebook
- **Citation:** R. Nishtala, H. Fugal, S. Grimm, M. Kwiatkowski, H. Lee et al. NSDI 2013, pp. 385-398.
- **URL:** https://www.usenix.org/system/files/conference/nsdi13/nsdi13-final170_update.pdf
- **Core claim:** Look-aside caching at scale is mostly about protecting the database: leases for stampedes and stale sets, a Gutter pool for failed servers, regional pools for cold data, and invalidation driven from the database log.
- **Decision it supports:** Delete on write instead of updating the cache. Let one client refill a missing hot key while others wait briefly or accept stale data.
- **Quotes:**
  > "We choose to delete cached data instead of updating it because deletes are idempotent." (PDF p.2)
  > "With leases, the peak database query rate was 1.3K/s." (PDF p.4)
- **Numbers:** Peak database query rate fell from 17K/s to 1.3K/s with leases. The denominator matters: this was measured over one week, only for cache misses on a set of keys chosen as particularly prone to thundering herds. By default a lease token is issued once every 10 s per key. One popular page fetches an average of 521 distinct items.
- **Misreadings to avoid:**
  - Not "leases cut database load 13x" overall.
  - A memcache lease is a refill token, not a lock granting ownership (compare paper 22).
  - The system offers "best-effort eventual consistency"; it is not a consistent cache.
- **Feeds:** URL shortener, news feed, every read-heavy design.

## 6. Feeding Frenzy: Selectively Materializing Users' Event Feeds
- **Citation:** A. Silberstein, J. Terrace, B. F. Cooper, R. Ramakrishnan. SIGMOD 2010, pp. 831-842. DOI 10.1145/1807167.1807257. Crossref cites: 51.
- **URL:** https://jeffterrace.com/docs/feeding-frenzy-sigmod10-web.pdf
- **Core claim:** Push versus pull should be decided per producer/consumer pair by comparing how often the producer posts with how often the consumer reads. Those local decisions also minimise total cost.
- **Decision it supports:** Hybrid fan-out: materialise low-rate producers into the feed, pull high-rate producers at read time.
- **Quotes:**
  > "events from high-rate producers are retrieved at query time, while events from lower-rate producers are materialized in advance." (PDF p.1)
  > "A particularly useful result is that locally assigning each producer/consumer pair to push or pull produces the globally optimal solution." (PDF p.4)
- **Numbers:** Baseline synthetic workload: 67,921 producers, 200,000 consumers, average 15.0 consumers per producer, 1 event/hour per producer, 5.8 queries/hour per consumer. The latency target used was 95% of requests within 100 ms.
- **Misreadings to avoid:** The usual interview rule ("pull for celebrities because they have many followers") is not this paper's criterion. The paper compares the producer's **event rate** with the consumer's **query rate**, for each pair. High follower count adds write bursts and queue delay, which is a separate practical reason to pull.
- **Feeds:** news feed (primary source), notifications.

## 7. Raft: In Search of an Understandable Consensus Algorithm
- **Citation:** D. Ongaro, J. Ousterhout. USENIX ATC 2014, pp. 305-319 (Best Paper). Quotes come from the extended version.
- **URL:** https://raft.github.io/raft.pdf
- **Core claim:** Consensus over a replicated log can be split into leader election, log replication and safety, which is easier to understand and implement than Paxos with equivalent results.
- **Decision it supports:** Use a majority-replicated log for state that needs one agreed order: metadata, leader election, shard maps, a ledger partition. Size at 3 or 5 nodes.
- **Quotes:**
  > "It produces a result equivalent to (multi-)Paxos, and it is as efficient as Paxos, but its structure is different from Paxos" (PDF p.1)
  > "They are fully functional (available) as long as any majority of the servers are operational and can communicate with each other and with clients." (PDF p.2)
- **Numbers:** In a user study, 33 of 43 students answered Raft questions better than Paxos questions; 15 of the 43 had prior Paxos experience. Suggested election timeout: 150-300 ms, assuming a low-latency network (broadcast time far below the timeout).
- **Misreadings to avoid:**
  - Adding nodes to one Raft group does not add write throughput. You scale by running many groups.
  - A leader cannot safely serve a read from local state just because it believes it is leader; Section 8 requires a heartbeat round or a lease.
  - Raft handles crashes, not Byzantine faults.
- **Feeds:** key-value store, job scheduler, payments.

## 8. Amazon DynamoDB: A Scalable, Predictably Performant, and Fully Managed NoSQL Database Service
- **Citation:** M. Elhemali, N. Gallagher, N. Gordon, J. Idziorek, R. Krog et al. USENIX ATC 2022, pp. 1037-1048.
- **URL:** https://www.usenix.org/system/files/atc22-elhemali.pdf
- **Core claim:** Predictable latency matters more than peak efficiency. Ten years of operation moved DynamoDB from static per-partition limits to global admission control, and from fragile caches to ones that load their backing store constantly.
- **Decision it supports:** Rate limiting in two layers: a global token budget per table plus local per-partition and per-node caps. Design caches so that losing them does not multiply backend load.
- **Quotes:**
  > "GAC builds on the same idea of token buckets." (PDF p.7)
  > "Thus, the new cache ensures the MemDS fleet is always serving a constant volume of traffic regardless of cache hit ratio." (PDF p.12)
- **Numbers:** Peak of 89.2 million requests/s from Amazon systems during the 66-hour Prime Day 2021. That is Amazon's own traffic, not all of DynamoDB. The metadata cache hit rate was about 99.75%, which is why a cold cache was dangerous (**Derived:** 0.25% misses becoming 100% is a 400x jump). Adaptive capacity eliminated over 99.99% of throttling due to skewed access, but was best-effort, so it was replaced.
- **Misreadings to avoid:** DynamoDB is not leaderless Dynamo: "The replication group uses Multi-Paxos". A high hit rate is a hidden dependency, not only a win.
- **Feeds:** rate limiter, key-value store, ticket booking.

## 9. Kafka: a Distributed Messaging System for Log Processing
- **Citation:** J. Kreps, N. Narkhede, J. Rao. NetDB workshop 2011. DOI: none found.
- **URL:** https://notes.stephenholiday.com/Kafka.pdf (mirror; no publisher copy located)
- **Core claim:** Treat messaging as an append-only partitioned log. Consumers track their own offset and brokers stay simple, so batching, page cache and zero-copy give high throughput.
- **Decision it supports:** The partition key decides both ordering and maximum parallelism. Choose it per conversation, account or ad.
- **Quotes:**
  > "Kafka guarantees that messages from a single partition are delivered to a consumer in order." (PDF p.4)
  > "In general, Kafka only guarantees at-least-once delivery." (PDF p.4)
- **Numbers:** One producer, 10 million messages of 200 bytes, two 8-core machines on a 1 Gb link: 50,000 msg/s at batch size 1 and 400,000 msg/s at batch size 50. The producer **did not wait for broker acknowledgements**, and there was no replication. Consumer: 22,000 msg/s, over 4x ActiveMQ and RabbitMQ of the time.
- **Misreadings to avoid:**
  - Do not cite these as modern replicated Kafka throughput.
  - Replication, idempotent producers and transactions came after this paper. Cite the Apache documentation for them.
  - No ordering across partitions.
- **Feeds:** chat, ad-click aggregation, notifications, news feed fan-out.

## 10. The Dataflow Model
- **Citation:** T. Akidau, R. Bradshaw, C. Chambers, S. Chernyak, R. J. Fernández-Moctezuma et al. "The Dataflow Model: A Practical Approach to Balancing Correctness, Latency, and Cost in Massive-Scale, Unbounded, Out-of-Order Data Processing." PVLDB 8(12), 2015, pp. 1792-1803. DOI 10.14778/2824032.2824076. Crossref cites: 585.
- **URL:** https://www.vldb.org/pvldb/vol8/p1792-Akidau.pdf
- **Core claim:** Unbounded data is never known to be complete. Pipelines should state separately what is computed, where in event time, when results are emitted, and how later results refine earlier ones.
- **Decision it supports:** Window by event time, emit early results, and define a late-data policy (accumulate, discard, retract) before choosing an engine.
- **Quotes:**
  > "Never rely on any notion of completeness." (PDF p.10)
  > "As a result, most watermarks must be heuristically defined based on limited knowledge available." (PDF p.3)
- **Numbers:** None needed.
- **Misreadings to avoid:** A watermark is not a guarantee that no late events remain; it can be too fast (late data) or too slow (added latency). Streaming is not inherently less correct than batch.
- **Feeds:** ad-click aggregation, top-K, metrics.

## 11. The Tail at Scale
- **Citation:** J. Dean, L. A. Barroso. Communications of the ACM 56(2), 2013, pp. 74-80. DOI 10.1145/2408776.2408794. Crossref cites: 1,691.
- **URL:** https://www.barroso.org/publications/TheTailAtScale.pdf
- **Core claim:** Rare slow responses at one component become common at the service level once requests fan out. Tolerate variability instead of trying to remove all of it.
- **Decision it supports:** Budget latency at p99 per leaf when fanning out. Use hedged or tied requests for idempotent reads, and return partial results where acceptable.
- **Quotes:**
  > "If a user request must collect responses from 100 such servers in parallel, then 63% of user requests will take more than one second" (PDF p.3)
  > "sending a hedging request after a 10ms delay reduces the 99.9th-percentile latency for retrieving all 1,000 values from 1,800ms to 74ms while sending just 2% more requests." (PDF p.4)
- **Numbers:** The 63% case assumes each server has a 1-in-100 chance of taking over 1 s (**Derived:** 1 - 0.99^100 = 63.4%, assuming independence). The hedging result is one Google benchmark: 1,000 BigTable keys over 100 servers. In a real fan-out service, one random leaf had p99 of 10 ms, all leaves p99 of 140 ms, and 95% of leaves p99 of 70 ms.
- **Misreadings to avoid:** Hedging is not "send everything twice". Waiting for the 95th-percentile expected latency caps extra load at roughly 5%. Hedging an overloaded system makes it worse (see paper 21), and hedging non-idempotent writes is unsafe.
- **Feeds:** typeahead, news feed, key-value store, all fan-out reads.

## 12. An Improved Data Stream Summary: The Count-Min Sketch and its Applications
- **Citation:** G. Cormode, S. Muthukrishnan. Journal of Algorithms 55(1), 2005, pp. 58-75. DOI 10.1016/j.jalgor.2003.12.001. Crossref cites: 1,771. Quotes are from the LATIN 2004 version, LNCS pp. 29-38, DOI 10.1007/978-3-540-24698-5_7.
- **URL:** https://dsf.berkeley.edu/cs286/papers/countmin-latin2004.pdf
- **Core claim:** A small table of counters with a few hash functions estimates item frequencies in one pass, with an error bound independent of the number of distinct items.
- **Decision it supports:** Approximate counts when the number of keys is huge and only heavy items matter.
- **Quotes:**
  > "Our sketch allows fundamental queries in data stream summarization such as point, range, and inner product queries to be approximately answered very quickly" (PDF p.1)
- **Numbers:** Width w = ceil(e/ε), depth d = ceil(ln(1/δ)). With non-negative counts the estimate is never below the true count, and with probability at least 1-δ it exceeds it by at most ε times the **total count of the whole stream**. **Derived:** ε = 0.1% and δ = 1% give 2,719 x 5 = 13,595 counters, about 54 KB at 4 bytes each.
- **Misreadings to avoid:**
  - The error is relative to the stream total, not to the item's own count, so rare items can be badly overestimated.
  - A sketch alone does not list the top K; pair it with a heap or candidate set.
  - Not suitable for billing.
- **Feeds:** top-K, ad-click dashboards, hot-key detection, typeahead popularity.

## 13. HyperLogLog, and HyperLogLog in Practice
- **Citation (a):** P. Flajolet, É. Fusy, O. Gandouet, F. Meunier. "HyperLogLog: the analysis of a near-optimal cardinality estimation algorithm." AofA 2007, DMTCS Proceedings. DOI 10.46298/dmtcs.3545. **(b):** S. Heule, M. Nunkesser, A. Hall. "HyperLogLog in Practice: Algorithmic Engineering of a State of The Art Cardinality Estimation Algorithm." EDBT 2013, pp. 683-692. DOI 10.1145/2452376.2452456.
- **URL:** https://algo.inria.fr/flajolet/Publications/FlFuGaMe07.pdf ; https://static.googleusercontent.com/media/research.google.com/en//pubs/archive/40671.pdf
- **Core claim:** Distinct counts need only a few kilobytes. The 2013 paper adds a 64-bit hash, bias correction for small sets and a sparse representation.
- **Decision it supports:** Store one mergeable sketch per ad/hour or link/day instead of a set of user IDs.
- **Quotes:**
  > "The algorithm parallelizes optimally and adapts to the sliding window model." (PDF p.1)
  > "To fulfill the requirement of being able to estimate multisets of cardinalities beyond 1 billion, we use a 64 bit hash function." (PDF p.3)
- **Numbers:** Standard error is about 1.04/sqrt(m) for m registers. With m = 2,048 registers of 5 bits, cardinalities over 10^9 are estimated with typical accuracy of 2% using 1.5 kB. **Derived:** m = 16,384 gives 0.81%, at 12 KB with 6-bit registers.
- **Misreadings to avoid:** 2% is a standard error, not a maximum. HLL counts distinct items; it says nothing about how often each appeared (that is Count-Min). Sketches merge by union, but intersections by inclusion-exclusion can have large relative error.
- **Feeds:** URL shortener analytics, ad-click unique users, video unique viewers.

## 14. Space/Time Trade-offs in Hash Coding with Allowable Errors (Bloom filter)
- **Citation:** B. H. Bloom. Communications of the ACM 13(7), 1970, pp. 422-426. DOI 10.1145/362686.362692. Crossref cites: 5,806.
- **URL:** https://crystal.uta.edu/~mcguigan/cse6350/papers/Bloom.pdf
- **Core claim:** If a small rate of false positives is acceptable, set membership needs far less memory, and most negative lookups never touch slow storage.
- **Decision it supports:** Put a filter in front of an expensive lookup when most lookups miss.
- **Quotes:**
  > "The reduction in space is accomplished by exploiting the possibility that a small fraction of errors of commission may be tolerable in some applications" (PDF p.1)
- **Numbers:** The well-known "about 10 bits per element for a 1% false-positive rate" is the later standard analysis, **not** a figure from this paper. **Derived** from (0.6185)^(bits/element): 9.6 bits for 1%.
- **Misreadings to avoid:** "Maybe present, definitely absent", never the reverse. A plain filter does not support deletion, and its error rate climbs past its design capacity. Used for crawler deduplication, a false positive means a page is silently never crawled.
- **Feeds:** web crawler, URL shortener (unknown codes, taken aliases), key-value store SSTables.

## 15. Lightweight Asynchronous Snapshots for Distributed Dataflows (Flink)
- **Citation:** P. Carbone, G. Fóra, S. Ewen, S. Haridi, K. Tzoumas. arXiv:1506.08603, 2015 (preprint).
- **URL:** https://arxiv.org/abs/1506.08603
- **Core claim:** Barriers injected into the stream let each operator snapshot its state without stopping the job, giving a consistent global checkpoint to recover from.
- **Decision it supports:** Recover stream aggregation by restoring state and replaying from recorded source offsets, which requires a replayable source such as a log.
- **Quotes:**
  > "Our technique does not halt the streaming operation and it only introduces a small runtime overhead." (PDF p.1)
  > "In order to offer exactly-once semantics, duplicate records should be ignored in all" (PDF p.6)
- **Numbers:** None quoted; the evaluation is a small 2015 research cluster.
- **Misreadings to avoid:** "Exactly-once" here means exactly-once **effect on operator state**. Records can be reprocessed after failure. End-to-end exactly-once also needs an idempotent or transactional sink.
- **Feeds:** ad-click aggregation, top-K.

## 16. Photon: Fault-tolerant and Scalable Joining of Continuous Data Streams
- **Citation:** R. Ananthanarayanan, V. Basker, S. Das, A. Gupta, H. Jiang et al. SIGMOD 2013, pp. 577-588. DOI 10.1145/2463676.2465272. Crossref cites: 105.
- **URL:** https://static.googleusercontent.com/media/research.google.com/en//pubs/archive/41318.pdf
- **Core claim:** Google joined ad clicks with their queries across datacenters by recording joined event IDs in a Paxos-replicated registry, so duplicate workers cannot produce duplicate billable output.
- **Decision it supports:** Billing-grade click pipelines need a durable dedup key and a bounded dedup window. This is the closest published source for the ad-click design.
- **Quotes:**
  > "Before writing a joined event to output, each worker verifies whether the event id already exists in the IdRegistry." (PDF p.3)
  > "The output produced by Photon is used for billing advertisers, reporting revenue to investors in Wall Street, and so on." (PDF p.2)
- **Numbers:** Millions of events per minute at peak, average end-to-end latency under 10 s. Requirement: 99.9999% of events joined within a few seconds and 100% within a few hours.
- **Misreadings to avoid:** Not "exactly-once in real time". The guarantee is at-most-once at every moment, near-exact in real time, exactly-once eventually. Events later than N days are discarded because duplicates can no longer be detected.
- **Feeds:** ad-click aggregation, payments dedup.

## 17. On Optimistic Methods for Concurrency Control
- **Citation:** H. T. Kung, J. T. Robinson. ACM TODS 6(2), 1981, pp. 213-226. DOI 10.1145/319566.319567. Crossref cites: 973.
- **URL:** https://www.eecs.harvard.edu/~htk/publication/1981-tods-kung-robinson.pdf
- **Core claim:** When conflicts are rare, run without locks and validate before writing.
- **Decision it supports:** Version-checked updates for seat or inventory rows under normal load; a different approach (queue, reservation, single writer) for hot rows.
- **Quotes:**
  > "These methods are 'optimistic' in the sense that they rely for efficiency on the hope that conflicts between transactions will not occur." (PDF p.2)
- **Numbers:** A transaction has a read phase, a validation phase and possibly a write phase.
- **Misreadings to avoid:** Optimistic control is not generally faster. Under a flash sale for one seat, most attempts fail validation and retry, so useful work collapses. The paper's premise is low conflict.
- **Feeds:** ticket booking, payments balance updates.

## 18. Life beyond Distributed Transactions, and Idempotence Is Not a Medical Condition
- **Citation (a):** P. Helland. "Life beyond Distributed Transactions: an Apostate's Opinion." CIDR 2007. **(b):** P. Helland. "Idempotence Is Not a Medical Condition." ACM Queue 10(4), 2012, pp. 30-46, DOI 10.1145/2181796.2187821; reprinted CACM 55(5), 2012, pp. 56-65, DOI 10.1145/2160718.2160734.
- **URL:** https://www.cidrdb.org/cidr2007/papers/cidr07p15.pdf ; https://queue.acm.org/detail.cfm?id=2187821
- **Core claim (a):** At very large scale, assume each transaction covers one entity. Entities talk by at-least-once messages and remember per-partner state, so business logic becomes tentative operations, confirmations and cancellations.
- **Core claim (b), not read in full:** Messages are lost and retried, so receivers must expect repeats; an idempotent operation has the same effect done once or many times. Taken from search excerpts because ACM blocked access.
- **Decision it supports:** Draw aggregate boundaries at what must change atomically. Keep a processed-message record inside the same transaction as the effect.
- **Quotes (a):**
  > "In a world where atomic transactions are not a possibility, tentative operations are used to negotiate a shared outcome." (PDF p.4)
  > "For these reasons, we see scale-agnostic applications are evolving to support idempotent processing of all application-visible messaging" (PDF p.7)
- **Quotes (b):** UNVERIFIED. Do not quote this article without opening it.
- **Misreadings to avoid:** Helland does not claim distributed transactions are impossible, and labels the piece an opinion; Spanner is the counter-argument. Idempotent does not mean "returns the same response" by itself: the response must be stored if clients need it.
- **Feeds:** payments, notifications, chat, ticket booking.

## 19. Sagas
- **Citation:** H. Garcia-Molina, K. Salem. SIGMOD 1987, pp. 249-259. DOI 10.1145/38713.38742. Crossref cites: 437.
- **URL:** https://www.cs.cornell.edu/andru/cs711/2002fa/reading/sagas.pdf (scan, noisy OCR)
- **Core claim:** Split a long-lived transaction into a sequence of smaller transactions, each with a compensating transaction. Either all complete, or compensation runs for the ones that did.
- **Decision it supports:** Reserve-seat, charge-card, issue-ticket as a persisted state machine with explicit compensations.
- **Quotes** (matched to the scan after correcting obvious OCR errors, e.g. "compensatmg"; recheck against the page image before printing):
  > "undoes, from a semantic point of view, any of the actions performed by" (PDF p.2)
- **Numbers:** None.
- **Misreadings to avoid:**
  - Compensation is not rollback. The paper says it does not necessarily return the database to its earlier state, and other transactions may already have seen partial effects. Sagas give up isolation.
  - The 1987 paper is about long transactions in a **centralized** database. Microservice sagas are a later adaptation.
  - Compensations must be retryable and must eventually succeed.
- **Feeds:** ticket booking, payments, ride-hailing trip lifecycle.

## 20. End-to-End Arguments in System Design
- **Citation:** J. H. Saltzer, D. P. Reed, D. D. Clark. ACM TOCS 2(4), 1984, pp. 277-288. DOI 10.1145/357401.357402. Crossref cites: 1,265.
- **URL:** https://web.mit.edu/Saltzer/www/publications/endtoend/endtoend.pdf
- **Core claim:** Reliability functions placed in lower layers cannot be complete, because only the endpoints know what correct means. Lower-layer versions are performance optimisations.
- **Decision it supports:** Carry an idempotency key from the client to the final write, whatever the broker promises. Send application-level acknowledgements in chat.
- **Quotes:**
  > "The function in question can completely and correctly be implemented only with the knowledge and help of the application standing at the end points of the communication system." (PDF p.2)
- **Numbers:** None.
- **Misreadings to avoid:** It does not say lower layers should do nothing. The authors allow partial lower-layer versions as a performance enhancement.
- **Feeds:** payments, chat, file upload checksums.

## 21. Metastable Failures (HotOS 2021, OSDI 2022)
- **Citation (a):** N. Bronson, A. Aghayev, A. Charapko, T. Zhu. "Metastable Failures in Distributed Systems." HotOS 2021, pp. 221-227. DOI 10.1145/3458336.3465286. **(b):** L. Huang, M. Magnusson, A. B. Muralikrishna, S. Estyak, R. Isaacs et al. "Metastable Failures in the Wild." OSDI 2022, pp. 73-90.
- **URL:** https://sigops.org/s/conferences/hotos/2021/papers/hotos21-s11-bronson.pdf ; https://www.usenix.org/system/files/osdi22-huang-lexiang.pdf
- **Core claim:** Some outages persist after their trigger is gone, because a feedback loop (retries, a cold cache) keeps the system overloaded. The loop is the root cause, not the trigger.
- **Decision it supports:** Retry budgets, exponential backoff with jitter, load shedding, and a rehearsed way to cut load sharply during recovery.
- **Quotes:**
  > "It is common for an outage that involves a metastable failure to be initially blamed on the trigger, but the true root cause is the sustaining effect." (PDF p.2)
  > "at least 4 out of 15 major outages in the last decade at Amazon Web Services were caused by metastable failures." (PDF p.2)
- **Numbers:** Worked example in (a): a database that handles 300 QPS, an app receiving 280 QPS, and one retry after 1 s. After a 10 s network outage, load stays at 560 QPS and never recovers by itself. In (b): 21 publicly reported failures studied; retries sustained more than 50% of them; load shedding was used in over 50%. The most common duration was 4 to 10 hours (35% of incidents that reported one).
- **Misreadings to avoid:** The sample is publicly reported incidents, so it does not give the share of all outages. "Vulnerable" does not mean broken: a system can run for years in that state, often because the efficient setting is also the vulnerable one.
- **Recent follow-up:** R. Isaacs et al., "Analyzing Metastable Failures," HotOS 2025, pp. 172-178, DOI 10.1145/3713082.3730380. It combines queueing models, simulation and emulation to predict where a service can tip over.
- **Feeds:** rate limiter, notifications, cache design, every "what fails at 10x" section.

## 22. Leases, and Chubby (sequencers, now called fencing tokens)
- **Citation (a):** C. G. Gray, D. R. Cheriton. "Leases: An Efficient Fault-Tolerant Mechanism for Distributed File Cache Consistency." SOSP 1989, pp. 202-210. DOI 10.1145/74850.74870. **(b):** M. Burrows. "The Chubby lock service for loosely-coupled distributed systems." OSDI 2006.
- **URL:** https://web.archive.org/web/2020/https://web.stanford.edu/class/cs240/readings/89-leases.pdf ; https://static.googleusercontent.com/media/research.google.com/en//archive/chubby-osdi06.pdf
- **Core claim:** A time-limited grant survives holder failure without manual cleanup. A holder that is paused or delayed can still act after expiry, so the protected resource must check a sequence number.
- **Decision it supports:** Job claims and seat holds use an expiry plus a monotonically increasing token that storage verifies.
- **Quotes:**
  > "A lease is a contract that gives its holder specified rights over property for a limited period of time." (PDF p.1)
  > "The recipient server is expected to test whether the sequencer is still valid and has the appropriate mode; if not, it should reject the request." (PDF p.5)
- **Numbers:** In the 1989 V-system workload, a 10 s term cut consistency traffic to 10% of the zero-term level at sharing degree 1.
- **Misreadings to avoid:** A lock with a timeout does not by itself guarantee mutual exclusion. The term "fencing token" does not appear in either paper; Chubby says "sequencer". Chubby is for coarse-grained locks held for perhaps hours or days, not per-request locks.
- **Feeds:** job scheduler, ticket booking, ride-hailing driver assignment.

## 23. Mercator: A Scalable, Extensible Web Crawler
- **Citation:** A. Heydon, M. Najork. World Wide Web 2(4), 1999, pp. 219-229. DOI 10.1023/A:1019213109274. Crossref cites: 293. The linked PDF is a longer author version covering later crawls.
- **URL:** https://www.cs.cornell.edu/courses/cs685/2002fa/mercator.pdf
- **Core claim:** A crawler's hard parts are the URL frontier with politeness, the URL-seen test and the content-seen test, all of which must keep bounded memory.
- **Decision it supports:** Partition the frontier by host so that one worker owns each host's queue. Deduplicate URLs and content separately.
- **Quotes:**
  > "a web crawler should not attempt to download multiple pages from the same web server simultaneously; better, it should impose a limit on the portion of a web server's resources it consumes." (PDF p.7)
- **Numbers:** About 50 million documents per day over 17 days on four 666 MHz Alpha servers, saturating a 160 Mbit/s link. **Derived:** roughly 580 documents/s, bandwidth-bound rather than CPU-bound.
- **Misreadings to avoid:** A single FIFO frontier is not enough; many workers would hit the same host at once. DNS lookup was a real bottleneck and needs its own cache.
- **Feeds:** web crawler.

## 24. CAP: the proof, and "Twelve Years Later"
- **Citation (a):** S. Gilbert, N. Lynch. "Brewer's Conjecture and the Feasibility of Consistent, Available, Partition-Tolerant Web Services." ACM SIGACT News 33(2), 2002, pp. 51-59. DOI 10.1145/564585.564601. The quote below is from their later review, "Perspectives on the CAP Theorem" (linked PDF). **(b):** E. Brewer. "CAP Twelve Years Later: How the 'Rules' Have Changed." IEEE Computer 45(2), 2012, pp. 23-29. DOI 10.1109/MC.2012.37.
- **URL:** https://groups.csail.mit.edu/tds/papers/Gilbert/Brewer2.pdf ; https://www.infoq.com/articles/cap-twelve-years-later-how-the-rules-have-changed/
- **Core claim:** While the network is partitioned, a service cannot both answer every request and stay linearizable. When there is no partition, CAP forces no choice.
- **Decision it supports:** Ask per operation: during a partition, do we refuse or do we answer and reconcile?
- **Quotes:**
  > "In a network subject to communication failures, it is impossible for any web service to implement an atomic read/write shared memory that guarantees a response to every request." (PDF p.3)
  > "CAP prohibits only a tiny part of the design space: perfect availability and consistency in the presence of partitions, which are rare." (web article)
- **Misreadings to avoid:**
  - "Pick two of three." Brewer: the formulation "was always misleading". You do not get to give up P; partitions happen to you.
  - The C is linearizability, not the C in ACID.
  - The A means every non-failing node answers; it is not an uptime percentage.
  - Labelling a whole system "CP" or "AP" hides that the choice can differ per operation. Brewer's ATM example allows bounded withdrawals while partitioned.
- **Feeds:** key-value store, payments, ticket booking, and the book's consistency vocabulary.

## 25. PACELC: Consistency Tradeoffs in Modern Distributed Database System Design
- **Citation:** D. J. Abadi. IEEE Computer 45(2), 2012, pp. 37-42. DOI 10.1109/MC.2012.33. Crossref cites: 347.
- **URL:** https://www.cs.umd.edu/~abadi/papers/abadi-pacelc.pdf
- **Core claim:** The trade-off you pay for every day is latency versus consistency from replication, not the partition case.
- **Decision it supports:** Justify asynchronous replication or local reads by latency, not by "because CAP".
- **Quotes:**
  > "if there is a partition (P), how does the system trade off availability and consistency (A and C); else (E), when the system is running normally in the absence of partitions, how does the system trade off latency (L) and consistency (C)?" (PDF p.5)
  > "Ignoring the consistency/latency tradeoff of replicated systems is a major oversight, as it is present at all times during system operation." (PDF p.5)
- **Numbers:** None. The classifications (Dynamo, Cassandra and Riak by default PA/EL; VoltDB and Megastore PC/EC) are as of 2012 defaults.
- **Misreadings to avoid:** The latency/consistency half applies only to systems that replicate data. Classifications depend on configuration, so do not reuse the 2012 labels for current products.
- **Feeds:** key-value store, news feed, chat.

---

# Part 2. Supporting papers

## S1. Gorilla: A Fast, Scalable, In-Memory Time Series Database
- **Citation:** T. Pelkonen, S. Franklin, J. Teller, P. Cavallaro, Q. Huang, J. Meza, K. Veeraraghavan. PVLDB 8(12), 2015, pp. 1816-1827. DOI 10.14778/2824032.2824078. URL: https://www.vldb.org/pvldb/vol8/p1816-teller.pdf
- **Use:** Keep recent metrics in memory, compress with delta-of-delta timestamps and XOR values, and accept small data loss. Feeds metrics and ad dashboards.
  > "Gorilla optimizes for remaining highly available for writes and reads, even in the face of failures, at the expense of possibly dropping small amounts of data on the write path." (PDF p.1)
- **Numbers:** 16 bytes to an average 1.37 bytes per point (12x), at two-hour blocks on Facebook's data. At least 85% of queries were for the past 26 hours. Query latency 73x lower than Facebook's HBase-backed store.
- **Avoid:** Do not promise 1.37 bytes for arbitrary data: about 51% of values were identical to the previous one. The loss tolerance is wrong for billing.

## S2. Efficient Computation of Frequent and Top-k Elements in Data Streams (Space-Saving)
- **Citation:** A. Metwally, D. Agrawal, A. El Abbadi. ICDT 2005, LNCS, pp. 398-412. DOI 10.1007/978-3-540-30570-5_27. URL (technical report): https://www.cs.ucsb.edu/sites/default/files/documents/2005-23.pdf
- **Use:** Track a fixed number of counters and evict the smallest. Gives the actual top-K list, which a Count-Min Sketch alone does not.
  > "Our Space-Saving algorithm reports both frequent and top-k elements with tight guarantees on errors." (PDF p.2)
- **Avoid:** Counts are overestimates. Merging across shards needs more than adding each shard's top K, unless each key lives on one shard.

## S3. Cache evidence: Twitter's cache study (OSDI 2020) and S3-FIFO (SOSP 2023)
- **Citation (a):** J. Yang, Y. Yue, K. V. Rashmi. "A large scale analysis of hundreds of in-memory cache clusters at Twitter." OSDI 2020, pp. 191-208. URL: https://www.usenix.org/system/files/osdi20-yang.pdf . **(b):** J. Yang, Y. Zhang, Z. Qiu, Y. Yue, K. V. Rashmi. "FIFO Queues are All You Need for Cache Eviction." SOSP 2023, pp. 130-149. DOI 10.1145/3600006.3613147. URL: https://jasony.me/publication/sosp23-s3fifo.pdf
- **Use:** Challenge two reflexes: "caches are read-heavy" and "use LRU".
  > "TTL must be considered in in-memory caching because it limits the effective (unexpired) working set size." (PDF p.2)
  > "The median one-hit-wonder ratio of all traces, when considering the entire trace, is 26%." (PDF p.1)
- **Numbers:** Over 35% of Twitter's 153 studied clusters were write-heavy, defined as a write ratio **above 30%** (over 20% of clusters exceeded 50%). S3-FIFO: 6,594 production traces from 14 datasets; for sequences covering 10% of a trace's unique objects, the median one-hit-wonder ratio is 72%. Throughput was 6x an optimised LRU at 16 threads, in the authors' Cachelib prototype.
- **Avoid:** "Write-heavy" here does not mean mostly writes. The 6x is multi-threaded throughput, not hit ratio.

## S4. Distributed Transactions at Scale in Amazon DynamoDB
- **Citation:** J. Idziorek, A. Keyes, C. Lazier, S. Perianayagam, P. Ramanathan et al. USENIX ATC 2023, pp. 705-717. URL: https://www.usenix.org/system/files/atc23-idziorek.pdf
- **Use:** One-shot multi-item transactions with timestamp ordering and no locks. Shows a production idempotency token. Feeds payments and ticket booking.
  > "TransactWriteItems uses a client request token to guarantee idempotency." (PDF p.4)
  > "To simplify the design and take advantage of low-contention workloads, DynamoDB uses an optimistic concurrency control scheme that avoids locking altogether." (PDF p.3)
- **Avoid:** No-lock does not mean no-conflict. Conflicting transactions are rejected and the client must handle it. The paper pairs well with Helland as evidence that vendors have added scoped transactions back.

## S5. XFaaS: Hyperscale and Low Cost Serverless Functions at Meta
- **Citation:** A. Sahraei, S. Demetriou, A. Sobhgol, H. Zhang et al. SOSP 2023, pp. 231-246. DOI 10.1145/3600006.3613155. URL: https://tangchq74.github.io/XFaaS-SOSP23-Final.pdf
- **Use:** The best recent source for a job scheduler: durable queues, criticality, deadlines, quotas, deferral to off-peak, back-pressure from downstream.
  > "To handle load spikes without over-provisioning resources, XFaaS defers the execution of delay-tolerant functions to off-peak hours and globally dispatches function calls across datacenter regions." (PDF p.1)
  > "This means that a DurableQ offers the at-least-once semantics." (PDF p.8)
- **Numbers:** Trillions of calls per day on more than 100,000 servers; 66% daily average CPU utilisation; peak demand 4.3x off-peak.
- **Avoid:** Meta's functions are internal and largely not user-facing, so its deferral freedom does not transfer to interactive work.

## S6. Finding a Needle in Haystack: Facebook's Photo Storage
- **Citation:** D. Beaver, S. Kumar, H. C. Li, J. Sobel, P. Vajgel. OSDI 2010. URL: https://www.usenix.org/legacy/event/osdi10/tech/full_papers/Beaver.pdf
- **Use:** Pack many small files into large volumes and keep the index in memory.
  > "Haystack achieves high throughput and low latency by requiring at most one disk operation per read." (PDF p.1)
- **Numbers:** Over 260 billion stored images (65 billion photos, each kept in several sizes), over 20 PB, and over one million images served per second at peak (2010; the CDN served most requests).
- **Avoid:** The problem was metadata I/O on spinning disks. With managed object storage you do not rebuild this, but small-object overhead still matters.

## S7. f4: Facebook's Warm BLOB Storage System
- **Citation:** S. Muralidhar, W. Lloyd, S. Roy, C. Hill, E. Lin et al. OSDI 2014, pp. 383-398. URL: https://www.usenix.org/system/files/conference/osdi14/osdi14-paper-muralidhar.pdf
- **Use:** Tier storage by access temperature; use erasure coding once content cools.
  > "f4 currently stores over 65PBs of logical BLOBs and reduces their effective-replication-factor from 3.6 to either 2.8 or 2.1." (PDF p.2)
- **Avoid:** Erasure coding is not free; reads during failure need reconstruction, which is why hot data stayed replicated in Haystack.

## S8. Warehouse-Scale Video Acceleration: Co-design and Deployment in the Wild
- **Citation:** P. Ranganathan, D. Stodolsky, J. Calow, J. Dorfman et al. ASPLOS 2021, pp. 600-615. DOI 10.1145/3445814.3446723. URL: https://gwern.net/doc/cs/hardware/2021-ranganathan.pdf (mirror)
- **Use:** Describes YouTube's pipeline: split into chunks, transcode variants in parallel, reassemble.
  > "breaking the video into chunks, sending them to parallel transcoder worker services, and assembling the results into playable videos." (PDF p.4)
- **Numbers:** 20-33x performance per cost over Google's own tuned CPU baseline. Uploads: "multiple hundreds of hours of video every minute".
- **Avoid:** The gain is from custom hardware, not from chunking.

## S9. Nearest neighbours over moving objects (ride-hailing)
- **Citation (a):** X. Yu, K. Q. Pu, N. Koudas. "Monitoring k-Nearest Neighbor Queries over Moving Objects." ICDE 2005, pp. 631-642. DOI 10.1109/ICDE.2005.92. Metadata confirmed in Crossref; **full text not obtained, do not quote**. **(b):** Z. Yu, X. Yu, T. Zhou, Y. Chen, Y. Liu, B. Li. "ODIN: Object Density Aware Index for CkNN Queries over Moving Objects on Road Networks." arXiv:2312.12688v2, preprint (v2 dated 31 Dec 2025). URL: https://arxiv.org/abs/2312.12688
- **Use:** Supports the framing that updates, not queries, dominate, and that road-network distance differs from straight-line distance.
  > "Processing CkNN queries on the road network is central to many location-based services" (PDF p.1)
- **Avoid:** Grid cells (geohash, S2, H3) are candidate filters. Final ranking uses travel time. S2 and H3 have no canonical peer-reviewed paper; cite their documentation.

## S10. Space-Efficient Data Structures for Top-k Completion
- **Citation:** B.-J. (Paul) Hsu, G. Ottaviano. WWW 2013, pp. 583-594. DOI 10.1145/2488388.2488440. URL: https://archives.iw3c2.org/www2013/proceedings/p583.pdf
- **Use:** Typeahead: a trie with children ordered by best descendant score returns top-k without scanning the subtree, and fits in one machine's memory.
  > "To be effective, an auto-completion system needs to be responsive, since users expect instantaneous suggestions as they type." (PDF p.1)
- **Numbers:** On the AOL query log with 10 million unique queries, the Completion Trie took 120 bits per query including scores and averaged 3.7 µs to compute a top-10 completion, on a simulated workload.
- **Avoid:** These structures are static and rebuilt offline. Fresh trends need a small mutable overlay (**Derived**).

## S11. Little's Law as Viewed on Its 50th Anniversary
- **Citation:** J. D. C. Little. Operations Research 59(3), 2011, pp. 536-549. DOI 10.1287/opre.1110.0940. URL: https://people.cs.umass.edu/~emery/classes/cmpsci691st/readings/OS/Littles-Law-50-Years-Later.pdf (mirror). Original proof: Little, Operations Research, 1961 (details not checked here).
- **Use:** L = λW turns arrival rate and latency into concurrency: connections, threads, in-flight jobs.
  > "Little's Law says that the average number of items in a queuing system, denoted L, equals the average arrival rate of items to the system" (PDF p.1)
- **Numbers:** **Derived:** 10,000 requests/s x 0.05 s average = 500 in flight.
- **Avoid:** It relates averages, not percentiles, so do not plug in p99. Throughput and latency must cover the same boundary and period. It does not predict latency under load.

## S12. A General Theory of Computational Scalability Based on Rational Functions (USL)
- **Citation:** N. J. Gunther. arXiv:0808.1431v2, 2008 (preprint). URL: https://arxiv.org/abs/0808.1431
- **Use:** C(p) = p / (1 + σ(p-1) + κp(p-1)). Contention σ causes a plateau; coherency κ makes throughput fall past p* = sqrt((1-σ)/κ).
  > "The key distinction is that, unlike (2), (5) possesses a maximum at" (PDF p.3)
- **Numbers:** **Derived:** σ = 0.03 and κ = 0.0001 give a peak near p = 98.
- **Avoid:** It is a fitted model. Parameters must come from measurements, and extrapolating far beyond them is unsafe.

## S13. Consistent hashing: the original and the bounded-load version
- **Citation (a):** D. Karger, E. Lehman, T. Leighton, R. Panigrahy, M. Levine, D. Lewin. "Consistent Hashing and Random Trees." STOC 1997, pp. 654-663. DOI 10.1145/258533.258660. URL: https://www.cs.princeton.edu/courses/archive/fall09/cos518/papers/chash.pdf . **(b):** V. Mirrokni, M. Thorup, M. Zadimoghaddam. "Consistent Hashing with Bounded Loads." SODA 2018, pp. 587-604. DOI 10.1137/1.9781611975031.39. URL: https://arxiv.org/abs/1608.01350
- **Use:** Resharding moves few keys; the bounded version also caps each server at c times the average load and spills the rest to the next server.
  > "Roughly speaking, a consistent hash function is one which changes minimally as the range of the function changes." (PDF p.1)
  > "While consistent hashing schemes minimize the expected number of movements, they may result in hugely overloaded servers" (PDF p.2)
- **Numbers:** With c = 1 + ε, expected moves per insertion or deletion are within a factor O(1/ε²) of optimal for ε ≤ 1. Vimeo found c = 1.25 satisfactory.
- **Avoid:** Consistent hashing does not fix hot keys. One key still maps to one place. Virtual nodes even out key counts, not request rates.

## S14. The Power of Two Choices, and Prequal
- **Citation (a):** M. Mitzenmacher. "The Power of Two Choices in Randomized Load Balancing." IEEE TPDS 12(10), 2001, pp. 1094-1104. DOI 10.1109/71.963420. URL: https://www.eecs.harvard.edu/~michaelm/postscripts/tpds2001.pdf . **(b):** B. Wydrowski, R. Kleinberg, S. M. Rumble, A. Archer. "Load is not what you should balance: Introducing Prequal." NSDI 2024, pp. 1285-1299. URL: https://www.usenix.org/system/files/nsdi24-wydrowski.pdf
- **Use:** Sample two servers and pick the less loaded. Prequal shows the signal matters: use requests in flight and latency, not CPU.
  > "Our analysis provides surprising implications" (PDF p.1)
  > "Prequal does not balance CPU load, but instead selects servers according to estimated latency and active requests-in-flight (RIF)." (PDF p.2)
- **Numbers:** In (a), two choices give an exponential improvement in expected time in the system over one choice; three choices are only a constant factor better than two. YouTube deployment (b): 2x lower tail latency, 5-10x lower tail RIF, 10-20% lower tail memory.
- **Avoid:** The gain in (a) is over purely random placement, in a model with Poisson arrivals and exponential service times. It is not a claim against an ideal least-loaded balancer.

## S15. MillWheel, and WeChat overload control (DAGOR)
- **Citation (a):** T. Akidau, A. Balikov, K. Bekiroğlu, S. Chernyak et al. "MillWheel: Fault-Tolerant Stream Processing at Internet Scale." PVLDB 6(11), 2013, pp. 1033-1044. DOI 10.14778/2536222.2536229. URL: https://www.vldb.org/pvldb/vol6/p1033-akidau.pdf . **(b):** H. Zhou, M. Chen, Q. Lin, Y. Wang et al. "Overload Control for Scaling WeChat Microservices." SoCC 2018, pp. 149-161. DOI 10.1145/3267809.3267823. URL: https://arxiv.org/abs/1806.04075
- **Use:** (a) shows exactly-once built from per-key atomic checkpoints and deduplication. (b) shows shedding by consistent business and user priority, triggered by queuing time.
  > "All internal updates within the MillWheel framework resulting from record processing are atomically checkpointed per-key and records are delivered exactly once." (PDF p.3)
  > "In contrast, the queuing time is only affected by the capability of local processing of a server." (PDF p.5)
- **Numbers:** (a) single-stage latency over 200 CPUs: median 3.6 ms and p95 30 ms **with exactly-once and strong productions disabled**; 33.7 ms and 93.8 ms with both on. (b) Overload threshold is 20 ms average queuing time, against a 500 ms default task timeout, across more than 3,000 services and 20,000 machines.
- **Avoid:** Do not quote 3.6 ms as the cost of exactly-once. In (b), shedding randomly is the trap: if a request calls an overloaded service twice and each call passes 50% of the time, only 25% of requests succeed (the paper's own example, PDF p.4).

---

# Gaps and cautions

- **Idempotence Is Not a Medical Condition:** citation confirmed, text blocked (ACM 403). Use Helland 2007 for quotes.
- **Ride-hailing/proximity:** weak peer-reviewed basis. No Uber, Lyft or DiDi dispatch paper was found in one search. Rely on official H3/S2 documentation and engineering blogs.
- **Chat and notifications:** no dedicated canonical paper; supported indirectly by Kafka, end-to-end, leases and XFaaS.
- **Payments ledger:** double-entry design has no systems paper here. Use processor documentation (for example, idempotency keys).
- **Token bucket:** no original algorithm paper was collected; DynamoDB 2022 is the production source.
- **Paxos original papers** were not opened. Raft covers the need.
- **Sagas** quote comes from a noisy scan; check the page image.
