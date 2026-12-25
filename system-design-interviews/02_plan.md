# System Design Interviews 저술 계획

## 제목 후보
1. **Eleven Systems on a Whiteboard: System Design Interviews for Backend Engineers** — 톤: 구체적·담백, 포지셔닝: 열한 개의 설계를 끝까지 풀어 보이는 책
2. **Where It Breaks: Designing Backend Systems in an Interview and After It** — 톤: 실무자, 포지셔닝: 요구사항이 깨지는 지점을 깊게 파는 책
3. **Requirements First: A Backend Engineer's Guide to System Design Interviews** — 톤: 방법론, 포지셔닝: 숫자가 있는 요구사항에서 설계를 끌어내는 책

**추천:** 1번. The scope is honest (eleven designs, exactly Chapters 3-13), the subtitle carries the search terms, and nothing promises an outcome.
**확정 제목:** Eleven Systems on a Whiteboard — System Design Interviews for Backend Engineers

## 책 특성
- 장르: tech-book
- 언어: en
- 분량: 42,000 words (14장 합계, 지난 영어책 비율로 약 170쪽; 저술이 7% 짧게 나오면 약 39,000 words, 약 160쪽)
- 난이도: 중급~고급 (mid to senior backend developers)
- 독자 여정: "I build services and know the names (cache, queue, shard) but cannot defend a design under questions" → "I can turn a prompt into numbered requirements, build the smallest design that meets them, and explain what breaks first, how, and what I would do"

## 내러티브 아크
Chapters 1-2 give the reader a clock and a set of numbers. The clock is the skeleton every design follows; the numbers are what lets a simple design win an argument.

Chapters 3-4 are the shorter warm-up designs. The URL shortener shows that one database plus a CDN meets a large-looking prompt, and introduces IDs and cache lifetimes. The rate limiter introduces atomic check-and-act in a shared store, and what happens when clients retry.

Chapters 5-7 are the correctness core. Ticket booking takes check-and-act into a relational database, where two people want one row. Payments keeps that and adds an external system that can answer "I don't know", which forces idempotency, a ledger and an outbox. The job scheduler generalises both: work claimed by a process that may stall, so expiry needs a token.

Chapters 8-11 are the volume core. The feed turns one write into many and introduces the partitioned log and cache stampedes; it ends with the database exposed when the cache is cold. The key-value store then opens the box the earlier designs treated as given: how data is placed, copied, repaired, and what a store promises when copies disagree. Chat builds on that store and adds stateful connections, one order per conversation, and live fan-out. File storage moves the bytes out of our servers and leaves a metadata problem that reuses Chapter 5's compare-and-set.

Chapters 12-13 recombine. Ride-hailing joins a lossy, high-rate index (volume) to an exclusive assignment (correctness). Click aggregation asks how to count exactly over a stream that is late, duplicated and skewed. Chapter 14 gathers the patterns by the requirement that calls for them and gives a practice plan.

## 설계 근거
- **채택한 구조:** (1) Each design adds one new pattern family and reuses earlier ones, so the reader learns about a dozen transferable moves instead of eleven answers. (2) Eleven designs at 2,700-3,700 words leave room for 3-4 real deep dives; the request asks for subtleties at scale, and depth is the scarce thing. (3) Correctness before volume: contention and idempotency are cheap to demonstrate with runnable SQL and are then prerequisites for the rest.
- **기각한 대안 1:** Patterns-first book (a part on caching, queues, sharding, then short designs) — 기각 사유: the reader asked for designs worked from requirements; patterns without a requirement repeat the memorised-answer problem the book argues against.
- **기각한 대안 2:** Broad catalogue of 15-16 designs (add crawler, typeahead, notifications, leaderboard, metrics) — 기각 사유: about 2,200 words each, too thin for deep dives. Typeahead, notifications and leaderboard also have thin sources (reference section 8). Top-K survives as a deep dive in Chapter 13; notifications survive as the example job in Chapter 7.
- **기각했다가 채택한 대안 3:** An eleventh design, a key-value store — 처음에는 "infrastructure most backend engineers operate rather than build"라는 이유로 기각했으나, 사용자 승인 단계에서 추가하기로 했다. It is Chapter 9. Placement, quorums, hot partitions and replication are explained there once, and Chat (Chapter 10) shrinks to what is particular to chat. Cost: 3,100 words, minus 300 from Chat.
- **기각한 대안 4:** Order by reported frequency (ticket booking first, then top-K, clicks) — 기각 사유: the evidence is one self-reported prep site and does not support a ranking; it would also put stream time before idempotency.

## 용어 표기
- 문체: plain active US English; "you" for the reader, "we" for reasoning together; "Let's" at most three times per chapter. Contractions are fine. Serial comma. No Korean-style devices translated literally. No "In this chapter we will..." openings.
- idempotency key; header `Idempotency-Key` (never "RFC": draft-ietf-httpapi-idempotency-key-header-09, November 2026)
- at-least-once, exactly-once effect (not "exactly-once delivery")
- hold (a temporary claim on a seat; not "reservation" or "lock"); lease (a time-limited claim by a process); offer (ride-hailing)
- fencing token (attribute the term to Kleppmann; Chubby said "sequencer")
- hot row (one contended row, Ch. 5), hot key (one popular key, cache side in Ch. 8), hot partition (one overloaded storage partition, Ch. 9). Do not interchange.
- fan-out (noun), fan out (verb); follower, followee; timeline = a user's materialized list, feed = what the API returns
- leader / follower replica only for the replicas of a partition (Ch. 9; write "follower replica" because "follower" alone is a feed term); last write wins (LWW after first use); quorum
- primary / replica (Postgres); shard = one physical database, partition = one slice of a log or table
- p50, p99; requests/s, writes/s; KB/MB/GB/TB = powers of ten, KiB/MiB/GiB = powers of two
- presigned URL, multipart upload, look-aside cache (first use: "look-aside, also called cache-aside"), thundering herd (many clients), cache stampede (many misses on one key)
- PostgreSQL in formal/version statements, Postgres elsewhere; Redis (say once, in Ch. 4, that Valkey runs the same Lua)
- mid-level, senior; high-level design; watermark; tumbling window; ledger entry, ledger transaction

## 공유 정전

Everything in this section is fixed. A writer who needs something that is not here chooses the smallest thing that works and reports it as new canon in the return message.

### C1. Section skeleton of every design chapter (Chapters 3-13)
H2 headings, in this order and wording:
1. (opening prose, no heading, 120-250 words)
2. `## Requirements` — with `### Functional` and `### Non-Functional`. Non-functional requirements are a numbered list labelled **N1, N2, ...** with a number in each. Include one line "Out of scope:".
3. `## Estimation` — assumptions in a table, then only the arithmetic that changes a decision, and a sentence saying which decision.
4. `## Entities and API` — entity table (name, key columns) and endpoint table (method + path, purpose, notable responses).
5. `## High-Level Design` — one mermaid diagram plus the request walk-through.
6. `## Deep Dive: ...` ×3-4 — each first paragraph names the requirement it serves ("This is N2.").
7. One end section, as assigned per chapter: `## Mid-Level and Senior Answers`, `## What Breaks at Ten Times the Load`, or `## If the Interviewer Changes the Prompt`.
8. An operations passage of 2-4 sentences, without its own heading, at the end of `## High-Level Design` or in the end section: the one metric assigned in C16, its alert threshold, and the N-requirement it guards.
9. Closing prose sits at the end of that last section or after it without a heading.

No "Key Points" box anywhere. Shape of deep dives varies: some start from a wrong solution, some from an incident, some compare two options, some follow one request through a failure. Within one chapter use at least three shapes. An H2 or H3 section stays under 1,200 words of prose.
Mid/senior material is the author's judgement. Each such section says so in one sentence, once, and mentions that no employer rubric is published.

### C2. Interview clock (owner: Ch. 1; Ch. 14 repeats it)
45 minutes: introductions 5, requirements 5, estimation 3, entities and API 7, high-level design 10, deep dives 12, wrap-up 3 (sum 45). It is this book's split; published splits differ (reference 1.1).

### C3. Estimation conventions (owner: Ch. 2)
- 1 day = 86,400 s. Average = daily total / 86,400. Round to three significant figures and use the rounded value afterwards. Always state average and peak, and the peak factor.
- Year = 365 days. Storage figures are before replication unless stated.
- Rule: compute a number only if it can change a decision; it may remove boxes as well as add them.
- Little's Law: concurrency = arrival rate × average time. Averages only, never p99.
- Availability: 99.9% = 43.2 minutes per 30 days; 99.99% = 4.32 minutes.

**Planning capacities** (rules of thumb this book uses; Ch. 2 derives them from reference 2.1-2.8, other chapters quote them "from Chapter 2" without a source):

| Resource | Planning number |
|---|---|
| Postgres primary, simple write transactions | 5,000/s |
| Postgres, one contended row | a few hundred updates/s (one serial committer measured 416/s) |
| Postgres primary-key reads from memory, one node | 10,000/s |
| Redis node, no pipelining | 100,000 operations/s |
| Redis node, usable memory | 50 GB |
| Kafka, three brokers | 200 MB/s |
| WebSocket connections per host | 100,000 |
| S3 per partitioned prefix | 3,500 writes/s, 11,000 reads/s |
| Round trip | same zone 0.25 ms; cross-zone 1 ms; cross-region same continent 50 ms; US-Singapore 200 ms |

**Load balancing** (Ch. 2, one passage of 150-200 words, no figure): a layer-4 balancer forwards connections without reading requests; a layer-7 balancer reads the request, so it can route by path, retry, and spread requests rather than connections. Long-lived WebSockets are balanced once, at connect time (matters in Ch. 10). Choice rule: sample two hosts at random and take the one with fewer requests in flight ("power of two choices"; reference Paper S14, gain is over purely random placement). Health checks take a host out after repeated failures; a shallow check ("can I answer?") is safer than one that tests shared dependencies, because a failing database would remove every host at once. If all hosts fail, send traffic to all of them. L4/L7 and health-check advice is general knowledge, not in the reference: state it as this book's advice. Later chapters draw one "Load balancer" node, or omit it, and do not explain it.

### C4. API conventions (owner: Ch. 1, stated once in a table; others only use them)
- JSON over HTTPS, prefix `/v1`, plural nouns, snake_case fields. `Authorization: Bearer <token>`. The caller's identity comes from the token and never from the body.
- IDs are strings in JSON even when they are 64-bit integers in the database. Times are RFC 3339 UTC. Money is `{"amount_minor": 10000, "currency": "USD"}` (integers in the minor unit).
- `Idempotency-Key: <client-generated UUID>` is required on every POST that creates something with a cost: links, holds, orders, payments, payment attempts, refunds, jobs, posts, conversations, trips. Missing: 400 `idempotency_key_required`. Same key, different body: 422 `idempotency_key_reused`. First request still running: 409 `request_in_progress`. The key is created when the user forms the intent, not per HTTP attempt.
- Where the key lives: if the effect is one local transaction, a unique `(owner, idempotency_key)` on the created row is enough (links, holds, orders, jobs, posts, conversations, trips). If the effect reaches an external system, a separate `idempotency_keys` table (Ch. 6 only: payments, attempts, refunds). Exempt because a repeat is naturally harmless: waiting-room tickets (one per user and event), the file endpoints of Ch. 11, and the PUTs of Ch. 9 (a PUT states the final value).
- Pagination: `?limit=20&cursor=<opaque>`; response has `items` and `next_cursor` (null at the end). Two named exceptions: chat history uses `after_seq` / `before_seq`, and file changes use `after_change_seq`.
- Error shape: `{"error": {"code": "seat_unavailable", "message": "...", "details": {}}}`.
- Status use: 201 created, 202 accepted but not finished, 400 malformed, 404 unknown, 409 state conflict, 410 gone, 422 key reused with different body, 429 over a caller's limit (with `Retry-After`), 503 shedding load (with `Retry-After`).

### C5. IDs (owner: Ch. 3)
- Default entity ID: 64-bit integer generated in the application: 41 bits of milliseconds since 2026-01-01T00:00:00Z, 10 bits worker, 12 bits sequence (4,096 per millisecond per worker; 2^41 ms is 69.7 years). Roughly time-ordered across machines, never "strictly increasing". Called "a Snowflake-style ID". Column type `bigint`.
- Exceptions: short-link codes (random base62, because time-ordered IDs can be enumerated and need 11 base62 characters); client-generated keys (UUID); chat messages (identified by `conversation_id` + `seq`); blocks (SHA-256).
- Example IDs in snippets are small hand-picked integers. Say once in Ch. 3 that this is for readability.

### C6. Retry policy (owner: Ch. 4)
- Wait before retry n (n = 1, 2, ...) = random between 0 and min(cap, base × 2^(n-1)) ("exponential backoff with full jitter").
- Service-to-service calls: 3 attempts in total, base 100 ms, cap 2 s, retries at most 10% of a client's requests, and only **one** layer of the stack retries.
- WebSocket reconnects: first delay is uniform over 0-30 s, later ones full jitter with base 30 s, cap 120 s.
- Background jobs: 5 attempts in total, base 10 s, cap 1 hour (so at most 10 + 20 + 40 + 80 = 150 s of waiting).
- Never retry a non-idempotent call without a key. 429 and 503: honour `Retry-After`, plus jitter.

### C7. Stack and versions (as of December 2026)
- PostgreSQL 18 is the baseline and all SQL runs on it. PostgreSQL 19 (2026-11-19) is mentioned once, in Ch. 6, for `ON CONFLICT DO SELECT`. Isolation level: READ COMMITTED (the default) in every snippet.
- Redis 8.x (8.12.2 checked); Lua scripts also run on Valkey. `DELEX ... IFEQ` (Redis 8.4+) is a one-sentence note in Ch. 8.
- Kafka 4.4; Apache Flink stable documentation; S3 limits as of December 2026 (50 TB objects, 11,000 GET/s).
- Code languages: SQL, Lua, Redis CLI, and plain language-neutral **pseudocode** for application logic (indentation, no types; at most one block of up to 20 lines per chapter). No Java, no CQL, no Kafka or Flink client code, no AWS SDK code.
- Printed SQL, Lua, and Redis code comes only from `research/verified_snippets.md`. Writers may shorten seed data but not logic.
- LISTEN/NOTIFY: do not claim a current limitation (the fix release is unverified). Say only that notifications are a wake-up signal and polling is the truth.

### C8. Diagram conventions
- ` ```mermaid ` then a blank-free next line `Figure N. Caption.`; N restarts at 1 in every chapter. Each design chapter has 2-3 figures: one `flowchart LR` for the high-level design, plus a `sequenceDiagram` or `stateDiagram-v2` where a deep dive needs it. Ch. 1 one figure, Ch. 2 none or one, Ch. 14 one.
- Node labels at most four words; databases `[(Name)]`; caches `[(Name cache)]`; queues/logs `[[topic.name]]`; external systems `{{Name}}`. Solid arrows are synchronous, dotted `-.->` asynchronous. At most 12 nodes. No colours or HTML in labels.
- Tables: at most four columns so they fit a phone.

### C9. Kafka topics and shared services
- `payments.events` (key `payment_id`), `trips.events` (key `trip_id`), `posts.created` (key `author_id`), `feed.fanout` (key `follower batch`), `clicks` (key `impression_id`).
- The payment service of Ch. 6 is the one Ch. 5 and Ch. 12 call. For tickets `merchant_reference` = `order_id`; for rides `merchant_reference` = `trip_id`.
- Events leave a service only through its `outbox` table (Ch. 6). Consumers are at-least-once and make their effect idempotent.

### C10. Per-design numbers (final; do not recompute with other assumptions)

**Ch. 2 worked examples:** Google's exercise: 500,000 queries/s × 86,400 s × 2,000 bytes = 86.4 TB/day. Storage slip: 365 billion records × 100 bytes = 36.5 TB, printed as 365 TB in a 2026 blog post. Bitly's marketing 256M links a month ≈ 99/s over 30 days. Little: 10,000 requests/s × 0.05 s = 500 in flight. Fan-out: 1 - 0.99^100 = 63.4%.

**Ch. 1 mini-example, a reading list (save a link, list my links):** 1M daily users; 5 saves/user/day = 5M/day = 57.9 writes/s average, peak ×5 = 290/s; 10 list views/user/day = 10M/day = 116 reads/s average, 580/s peak. Verdict: one Postgres primary plus a replica for availability.

**Ch. 3 URL shortener**
- 10M new links/day = 116/s average, peak ×5 = 580/s. 1B redirects/day = 11,600/s average, peak ×5 = 58,000/s. Ratio 100:1.
- CDN hit rate assumed 90%: origin sees 1,160/s average, 5,800/s peak → within one Postgres node's 10,000/s, no Redis.
- 300 bytes/link with index: 3 GB/day, 1.1 TB/year, 5.5 TB in 5 years. Size, not rate, is the first thing to break.
- Links in 5 years: 18.25 billion. 62^7 = 3.52 trillion codes. Occupied after 5 years: 0.52%, so about 1 insert in 190 collides and retries.
- The interview classic of 100M/day is 1,160 writes/s; mention that it still fits the write planning number but gives 55 TB in 5 years.

**Ch. 4 Rate limiter**
- 1M active API keys; 40,000 requests/s average (3.46B/day), 100,000/s peak (×2.5). 20 gateway hosts: 5,000/s each at peak.
- One Redis operation per request = 100,000/s peak, equal to one node's planning number → 4 Redis shards, 25,000/s each.
- Policy: capacity 100, refill 10 tokens/s (600/minute). At most 700 requests in any 60 s window (100 burst + 600 refilled).
- Memory: token bucket about 100 bytes/key = 100 MB in total. A sliding log at 600 entries × 50 bytes = 30 KB/key = 30 GB. 
- Fixed window worst case: 1,200 requests around a boundary for a 600/minute limit.

**Ch. 5 Ticket booking**
- Whole platform: 500,000 tickets/day = 5.79/s average. Trivial. The design is driven by one on-sale.
- One on-sale: 20,000 seats, 1,000,000 people. Average order 2 seats → 10,000 orders. Target: sell in 10 minutes = 600 s → 16.7 orders/s.
- One admitted visitor in three buys → admit 50 visitors/s; 30,000 admitted in 10 minutes; 970,000 never get in (97%).
- Average visit 5 minutes = 300 s → 50 × 300 = 15,000 people inside at once.
- Each admitted visitor tries 3 holds → 150 hold attempts/s. Without the waiting room, a million people pressing in the first 10 s = 100,000 attempts/s.
- Seat map polled every 5 s by 15,000 people = 3,000 reads/s, served from a 1-second cache. Waiting-room polls: 1,000,000 every 10 s = 100,000/s, served at the edge.
- Hold lasts 10 minutes. Expired holds lengthen the tail beyond 10 minutes; say so.

**Ch. 6 Payments**
- 5M payments/day = 57.9/s average, peak ×10 = 580/s (579, written as 580 everywhere).
- Processor call averages 1.5 s → 87 in flight on average, 870 at peak. Never hold a database connection across the call.
- Two transactions per payment (claim, outcome) = 1,160 transactions/s at peak: one primary.
- Ledger: 3 entries at charge + 2 at settlement = 5 per payment = 25M entries/day = 289/s average; at peak 580 × 3 = 1,740 entries/s written inside the outcome transactions; settlement is a nightly batch. 200 bytes each = 5 GB/day = 1.8 TB/year.
- Processor client: connect timeout 1 s, read timeout 5 s, 3 attempts → 18 s + at most 0.3 s of waiting. Key lease 30 s, longer than that.
- Worked amount: charge 10,000 (USD 100.00); fee 2.9% = 290; merchant receives 9,710.

**Ch. 7 Job scheduler**
- 20M jobs/day = 231/s average; peak ×10 at the top of the hour = 2,310/s.
- Average run 2 s → 462 running on average, 4,620 at peak → 50 worker processes × 100 slots = 5,000 slots.
- Transactions at peak: 2,310 inserts + 2,310 completions + 50 batch claims (each worker claims up to 100 once a second; about 46 at peak) = 4,670/s, just under the 5,000/s planning number. This is what breaks first.
- 1 KB/job = 20 GB/day; 30 days kept = 600 GB, dropped by daily partition.
- Lease 30 s, renewed every 10 s. Max 5 attempts.

**Ch. 8 News feed**
- 100M daily users × 10 feed opens = 1B/day = 11,600/s average, peak ×3 = 34,800/s.
- 20M posts/day = 231/s average, peak ×3 = 693/s. Average 200 followers → 4B timeline writes/day = 46,300/s average, 139,000/s peak.
- Timeline: 200 newest post IDs per user × about 100 bytes per sorted-set entry (planning assumption) = 20 KB; × 100M = 2 TB → 40 Redis primaries at 50 GB. Per primary at peak: 3,480 writes/s and 870 reads/s. Memory, not operations, sets the node count.
- Hydration: 34,800 × 20 posts = 696,000 post reads/s at peak. At 99% cache hits the database sees 6,960/s; at 90%, 69,600/s (ten times as many).
- Push for authors up to 100,000 followers; pull above. One 10M-follower post pushed at 100,000 writes/s of spare capacity = 100 s.
- 20 billion follow edges × 50 bytes = 1 TB per direction, stored in both directions. Posts 1 KB each = 20 GB/day = 7.3 TB/year.
- Fan-out batches of 1,000 followers: at most 100 batches per pushed post.

**Ch. 9 Key-value store** (an internal platform serving other teams: sessions, carts, preferences, messages)
- 400,000 requests/s average, peak ×2.5 = 1,000,000/s: 800,000 reads and 200,000 writes (4:1). Average writes 80,000/s.
- 10 billion items × 1 KB = 10 TB, three replicas = 30 TB.
- Partition limit 10 GB → 1,000 partitions, 3,000 replicas. If load were even: 800 reads/s and 200 writes/s per partition at peak.
- Per-partition ceiling: 3,000 reads/s and 1,000 writes/s (DynamoDB's published per-partition units, borrowed as a realistic figure). So the average partition has room for 3.75× the reads and 5× the writes; only skew breaks it.
- 36 nodes, 12 in each of three zones: 833 GB, about 83 replicas and 28 leaders per node. (2 TB disks.)
- Each write lands on three replicas = 600,000/s; reads go to leaders. Per node at peak: 16,700 writes + 22,200 reads = 38,900 operations/s. With a zone lost, 24 nodes: 400,000 / 24 = 16,700 writes + 33,300 reads = 50,000/s. Assumed node capacity 60,000 small operations/s, stated as our assumption.
- Growing from 36 to 37 nodes: `hash mod N` moves 36/37 = 97.3% of keys; an even ring or partition map moves 1/37 = 2.7% = 811 GB of the 30 TB.
- Repairing a lost node (833 GB; copies must land in the same zone): 11 receivers × 100 MB/s = 757 s, about 13 minutes; a single replacement at 100 MB/s = 8,330 s, about 2.3 hours.
- Two regions, 50 ms round trip. Synchronous replication adds at least 50 ms to every write. Asynchronous with 1 s of lag risks 80,000 acknowledged writes at average load, 200,000 at peak. One second is the assumed typical lag; N5 allows 5 s, so the worst accepted loss is five times that.
- Hot-key example: one item read 9,000 times/s, three times the partition ceiling; eventual reads over its three replicas = 3,000/s each, exactly at the limit.

**Ch. 10 Chat**
- 50M daily users × 40 messages = 2B/day = 23,100/s average, peak ×3 = 69,300/s. Average 5 recipients → 116,000 deliveries/s average, 347,000/s peak.
- 10M concurrent connections. Zone-loss sizing: 100 hosts at 100,000 must remain after losing one of three zones → 150 hosts, 66,700 connections each in normal operation.
- Losing a zone: 3.33M clients reconnect; spread uniformly over 30 s = 111,000/s, 1,110/s per surviving host.
- 300 bytes/message = 600 GB/day = 219 TB/year; three replicas 657 TB/year. Volume rules out one Postgres; it stays for conversations and membership.
- Partition bucket = 10,000 messages = 3 MB. Group limit 1,000 members.
- Heartbeat every 30 s: 333,000/s fleet-wide, 2,220/s per host, handled in gateway memory.

**Ch. 11 File storage**
- 10M daily users × 2 files × 5 MB = 20M files/day and 100 TB/day. Files: 231/s average, peak ×5 = 1,160/s. Bandwidth 1.16 GB/s = 9.26 Gbit/s average, 46.3 Gbit/s peak → bytes must not pass through our servers. 36.5 PB/year.
- Block 8 MiB. Average 1.2 blocks/file → 24M block PUTs/day = 278/s average, 1,390/s peak, below 3,500/s even for a single prefix.
- Maximum file 50 GB = 5,961 blocks; 32-byte hashes = 191 KB list.
- Metadata: two API requests per file (missing blocks, commit) = 2,320/s at peak; one primary by rate. 500 bytes/version = 10 GB/day = 3.65 TB/year → shard by `account_id` for size.
- Multipart arithmetic (comparison only): 10,000 parts × 8 MiB = 78 GiB maximum; 10,000 × 5 GiB = 48.8 TiB.

**Ch. 12 Ride-hailing** (no sourced update rate exists: label as our assumption)
- 1M drivers online at peak, one update every 4 s = 250,000 updates/s. 100 bytes each = 25 MB/s and 100 MB of live state. Operations, not memory: 6 Redis shards = 41,700/s each.
- Largest city assumed 10% of drivers = 100,000 → 25,000 updates/s, fits one node, so shard by city.
- 10M trips/day = 116/s average, peak ×5 = 580/s. About 2 nearby searches per trip = 1,160/s. About 6 database transactions per trip = 3,480/s at peak over all cities.
- Trip 20 minutes = 1,200 s → 696,000 trips in progress at peak (of 1M drivers).
- Offer lifetime 15 s. Driver considered stale after 20 s without an update.

**Ch. 13 Click aggregation** (Google's 10,000 clicks/s is the hypothetical exercise it borrows)
- 10,000 clicks/s average = 864M/day; peak ×3 = 30,000/s. 500 bytes = 5 MB/s average, 15 MB/s peak, 432 GB/day; 90 days kept = 38.9 TB.
- 48 partitions: 625 clicks/s each at peak. If keyed by `ad_id`, an ad with 20% of peak traffic = 6,000/s on one partition, which carries 6,500/s against 500/s elsewhere (13×).
- 200,000 distinct ads clicked per minute → 288M minute rows/day, 3,330 rows/s; 50 bytes = 14.4 GB/day. 600,000 clicks per average minute become 200,000 rows: only a 3:1 reduction.
- Dedup window 24 h × 864M × 50 bytes = 43.2 GB of state over 48 subtasks = 0.9 GB each. Click token valid 1 h, shorter than the window.
- One-minute tumbling windows, watermark 10 s behind the largest event time, allowed lateness 5 min, checkpoint every 60 s. Worst on-time freshness: 60 + 10 + 60 = 130 s; requirement 3 minutes.
- Count-Min for ε = 0.1%, δ = 1%: 2,719 × 5 = 13,595 counters, 54 KB at 4 bytes. Exact: 200,000 ads × 16 bytes = 3.2 MB. So exact wins here.

### C11. Entities and endpoints

Types: IDs `bigint`, times `timestamptz`, unless stated. PK in bold.

**Ch. 3** — `links`(**code** text, long_url text, owner_id, idempotency_key uuid, created_at, expires_at null, disabled_at null; unique (owner_id, idempotency_key)).
`POST /v1/links` {long_url, alias?, expires_at?} → 201 {code, short_url}; 409 `alias_taken`. `GET /{code}` (on the short domain, no `/v1`) → 302, 404, or 410. `DELETE /v1/links/{code}` → 204, sets `disabled_at` and purges the CDN.
Decisions: 302 with `Cache-Control: public, max-age=0, s-maxage=300`; 404 with `s-maxage=30`; redirect reads go to a replica, and a miss there is checked on the primary before answering 404. A user alias is a `code` too. Click counts come from CDN logs, forwarded to Ch. 13's pipeline.

**Ch. 4** — `policies`(**policy_id** text, capacity int, refill_per_s int, on_store_failure text 'local'|'deny') in Postgres, cached in the gateway; bucket in Redis hash `rl:{policy_id:api_key_id}` with fields `tokens`, `ts`. 
The check is a library call in the gateway: `check(policy_id, api_key_id, cost) → allowed, remaining, retry_after_ms`. `PUT /v1/policies/{policy_id}`, `GET /v1/policies/{policy_id}` (internal admin). Blocked requests: 429 `rate_limited` + `Retry-After` in whole seconds, rounded up.
Decisions: token bucket; atomic by Lua; Redis clock (`TIME`), not gateway clocks; if Redis is unreachable or slower than 5 ms, ordinary policies fall back to a local bucket of 1/20 of the limit per gateway, while login and paid-message policies deny.

**Ch. 5** — `event_seats`(**event_id, seat_id** text, status 'available'|'held'|'sold', hold_id null, hold_expires_at null, order_id null). `ga_units`(**event_id, section** text, **unit_no** int, same status columns) for general admission. `holds`(**hold_id**, event_id, user_id, idempotency_key, status 'active'|'converted'|'released'|'expired', expires_at; unique (user_id, idempotency_key)). `orders`(**order_id**, hold_id unique, user_id, status 'pending_payment'|'confirmed'|'refunding'|'refunded'|'cancelled', amount_minor, currency, idempotency_key; unique (user_id, idempotency_key)).
`POST /v1/events/{event_id}/queue-tickets` and `GET /v1/queue-tickets/{id}` → position, then `admission_token`; `GET /v1/events/{event_id}/seats`; `POST /v1/events/{event_id}/holds` {seat_ids} with `Admission-Token` header → 201 {hold_id, expires_at} or 409 `seat_unavailable`; `DELETE /v1/holds/{hold_id}`; `POST /v1/orders` {hold_id, payment_method_token} → 202; `GET /v1/orders/{order_id}`.
Decisions: all seats of a request or none, locked in `seat_id` order. An expired hold is reclaimed lazily by the next buyer's statement; a sweeper only tidies up. **Confirming checks `hold_id`, not the clock:** expiry makes a seat claimable, and only a new claim invalidates the old one. So a late payment still wins if nobody took the seats; otherwise the order goes to `refunding`. Seats stay in one database; payment happens outside any transaction; the order is a persisted state machine (saga) driven by `payments.events`.

**Ch. 6** — `payments`(**payment_id**, merchant_id, merchant_reference text, amount_minor, currency, status 'processing'|'succeeded'|'declined'; unique (merchant_id, merchant_reference)). `payment_attempts`(**attempt_id**, payment_id, status 'started'|'succeeded'|'declined'|'unknown', processor_ref null). `idempotency_keys`(**merchant_id, idem_key** uuid, request_hash text, status 'in_progress'|'completed', locked_until, claims int, payment_id null, response_code int null, response_body jsonb null, created_at). `refunds`(**refund_id**, payment_id, amount_minor, status 'processing'|'succeeded'|'failed'). `ledger_transactions`(**ledger_txn_id**, source_ref text unique, payment_id, created_at). `ledger_entries`(**ledger_txn_id, entry_no** smallint, account text, amount_minor, currency). `outbox`(**outbox_id** bigint identity, topic, message_key, payload jsonb, created_at, published_at null).
`POST /v1/payments` {merchant_reference, amount_minor, currency, payment_method_token} → 201 with status `succeeded` or `declined`, or 202 `processing`. `POST /v1/payments/{payment_id}/attempts` after a decline, with a new key. `GET /v1/payments/{payment_id}`. `POST /v1/payments/{payment_id}/refunds`.
Decisions: a timeout makes the attempt `unknown`, never `declined`. Resolve it by asking the processor with the same processor key (= `attempt_id`). Only one attempt per payment may be open or successful (partial unique index). Replayed: definite outcomes, including declines. Not stored: a failure before any external call (key released). In progress: 409; unknown after the wait: 202. State openly that Stripe API v1 replays even 500s and that ours is a different choice. HTTP keys are kept 24 hours; `merchant_reference` keeps protecting after that. `claims` acts as the token for a worker whose lease was taken over.
Ledger sign rule: **debit positive, credit negative, every transaction sums to zero.** Accounts: `processor_receivable`, `merchant_payable:{merchant_id}`, `fee_revenue`, `cash`. Charge: +10000 / -9710 / -290. Settlement: cash +10000 / processor_receivable -10000. Entries are never updated; refunds are new transactions.

**Ch. 7** — `jobs`(**job_id**, tenant_id, job_type text, payload jsonb, run_at, state 'ready'|'running'|'succeeded'|'dead'|'cancelled', attempts int, max_attempts int, lease_until null, lease_token bigint, schedule_id null, scheduled_for null, idempotency_key; unique (tenant_id, idempotency_key); unique (schedule_id, scheduled_for)). `schedules`(**schedule_id**, tenant_id, cron_expr, time_zone, next_run_at, misfire 'run_once'|'skip').
`POST /v1/jobs` {job_type, payload, run_at} → 201; `GET /v1/jobs/{job_id}`; `DELETE /v1/jobs/{job_id}` → 204, or 409 `job_running`; `PUT /v1/schedules/{schedule_id}`.
Decisions: workers claim straight from Postgres; no broker at this size. Polling every second with jitter is the truth. Claim raises `attempts` and `lease_token`; completing requires the same `lease_token`. A reaper returns expired leases to `ready`, or `dead` at the attempt limit. Delivery is at-least-once: the token protects our row, and the job's external effect needs its own idempotency key (`job_id`). Example job: a reminder email.

**Ch. 8** — `posts`(**post_id**, author_id, body text, idempotency_key, created_at, deleted_at null; unique (author_id, idempotency_key)), sharded by `author_id`. `follows_by_follower`(**follower_id, followee_id**), sharded by follower, and `follows_by_followee`(**followee_id, follower_id**), sharded by followee and fed asynchronously from the first. Redis: `tl:{user_id}` sorted set; `post:{post_id}` cache, 1 h ± 10% TTL; `recent:{author_id}` newest 200 post IDs for pulled authors.
`POST /v1/posts`; `DELETE /v1/posts/{post_id}`; `GET /v1/feed?limit=20&cursor=`; `PUT` / `DELETE /v1/users/{user_id}/followers/me`.
Decisions: chronological merge; ranking is out of scope but its place is named. Timeline members are the 19-digit zero-padded `post_id` with score 0, read by `BYLEX REV`, because a sorted-set score is a double and cannot hold a 64-bit ID exactly. Users inactive for 30 days are not pushed to; their timeline is rebuilt on return. Deleted posts vanish at hydration. Writes delete cache entries, never update them. Redis timelines can be lost and rebuilt; Postgres is the truth.

**Ch. 9** — item: (**partition_key** string, **sort_key** string, may be empty), value bytes, version bigint, expires_at null, updated_at; at most 400 KB. Partition map: (**partition_id**, hash range, replicas, leader node, epoch). Table settings: home region, `replication` 'async' (default) | 'sync', `writers` 'one_region' (default) | 'every_region'.
`GET /v1/tables/{table}/items/{partition_key}/{sort_key}?consistency=strong|eventual` → 200 {value, version} or 404. `PUT` same path {value, expires_at?, if_version?} → 200 {version} or 409 `version_conflict` {current_version}. `DELETE` same path, optional `if_version`. `GET /v1/tables/{table}/items/{partition_key}?from=&to=&limit=&cursor=` → items in sort-key order. 429 `partition_throttled`.
Decisions:
- **Leader per partition, not leaderless.** Three replicas in three zones; a write is acknowledged when two of three have it in their logs (a majority-replicated log, as in Raft). Strong reads go to the leader, which holds a lease; eventual reads go to any replica. Reason: N3 needs conditional writes, and one ordering point gives them. Dynamo-style leaderless replication is the worked alternative: it keeps accepting writes when a leader is unreachable, and pays with conflicts the application must merge.
- `if_version: 0` means "only if the item does not exist". This is the conditional insert that Chat uses. A retried conditional PUT that already succeeded gets 409; the client reads and compares.
- Placement: hash of `partition_key` → partition → partition map → nodes. Many small partitions with an explicit map do the job of virtual nodes. The ring with virtual nodes is explained first, because Chat uses it for servers where nobody wants to maintain a map. Bounded loads (cap 1.25 × average) get a short paragraph.
- R + W > N (3, 2, 2) makes read and write sets overlap. It does not by itself give linearizability, does not order concurrent writes, and does not hold under a sloppy quorum. Never call N/R/W settings "strong consistency".
- Hot partition: a partition splits when it is large or busy, which helps when many keys share it and does nothing for one hot key. For one key: eventual reads, request coalescing in front of the store, or write sharding with a key suffix. Throttle per partition and per table (DynamoDB's global admission control).
- Failure: a node is suspected after missed heartbeats, the leader's lease (2 s) expires, a follower replica with the full committed log is elected; the epoch in the map rejects an old leader (Ch. 7's token). Writes resume within 5 s. After 5 minutes the node is declared lost and its replicas are rebuilt in the same zone. Leaderless stores and cross-region copies compare hash trees (Merkle) to find differences.
- Region: asynchronous by default, one home region per table. Failover can lose the writes still in flight (typically the last second, at most 5 s); say this in the requirements. With `every_region`, conflicts resolve by last write wins on (timestamp, region), which silently drops one of two concurrent writes.
- Storage engine: LSM (log, memory table, sorted files, compaction, Bloom filter per file) because writes land three times and are small; one paragraph against the B-tree (Postgres). A delete is a tombstone until compaction. No numbers beyond the reference.

**Ch. 10** — Postgres, sharded by `conversation_id`: `conversations`(**conversation_id**, kind 'direct'|'group', created_by, idempotency_key, created_at; unique (created_by, idempotency_key)), `conversation_members`(**conversation_id, user_id**, last_read_seq, joined_at), plus a by-user copy for the conversation list. Partitioned store of the shape built in Ch. 9: `messages`(partition key (conversation_id, bucket), sort key seq; sender_id, client_message_id uuid, body, sent_at), bucket = seq div 10,000. Redis: `conn:{user_id}` → gateway IDs, valid only while `gateway:{gateway_id}` is alive.
`GET /v1/ws` (upgrade). Frames: client `{"type":"send","client_message_id","conversation_id","body"}`; server `{"type":"ack","client_message_id","seq"}`; server `{"type":"message","conversation_id","seq","sender_id","body","sent_at"}`; client `{"type":"read","conversation_id","up_to_seq"}`. `POST /v1/conversations`; `GET /v1/conversations`; `GET /v1/conversations/{conversation_id}/messages?after_seq=&limit=`.
Decisions: one channel server owns a conversation (ring with virtual nodes, Ch. 9) and assigns `seq`. The insert is conditional (`if_version: 0` in Ch. 9's terms), so a stale owner loses and reloads. Ack only after the store acknowledges (two of three replicas, Ch. 9). History pages use eventual reads, because a gap in `seq` exposes a stale page; an owner taking over uses strong reads. A new owner reloads the last 1,000 messages to rebuild `seq` and the dedup window; a resend older than that may appear twice, and the client also drops repeats by `client_message_id`. A client that sees a gap in `seq` fetches the missing range. Presence and typing are lossy and never stored.

**Ch. 11** — `accounts`(**account_id**, last_change_seq). `files`(**file_id**, account_id, path text, current_version int, deleted_at null; unique (account_id, path)). `file_versions`(**file_id, version_no** int, size_bytes, created_at). `file_version_blocks`(**file_id, version_no, block_no** int, block_hash text). `blocks`(**account_id, block_hash**, size_bytes, state 'pending'|'stored'|'condemned', updated_at). `changes`(**account_id, change_seq**, file_id, version_no). All sharded by `account_id`.
`POST /v1/block-uploads` {block_hashes} → 200 {missing: [{block_hash, upload_url, expires_at}]}. `POST /v1/files` {path, size_bytes, block_hashes} → 201 version 1. `POST /v1/files/{file_id}/versions` {base_version, size_bytes, block_hashes} → 201, 409 `version_conflict`, or 409 `blocks_missing`. `GET /v1/files/{file_id}` → signed download URLs. `GET /v1/changes?after_change_seq=&limit=`.
(These two POSTs need no `Idempotency-Key`: the unique path and `base_version` already make a repeat harmless. Say so; it is why they are absent from the C4 list.)
Decisions: object key `{account_id}/{block_hash}`; upload with a one-hour presigned PUT and `If-None-Match: *`. Deduplicate inside one account only, because cross-account dedup reveals whether someone else has a file (author's judgement). Conflict: the later writer saves a conflicted copy as a new file. Blocks are condemned 7 days after their last reference disappears and deleted a day later; a commit that uses a condemned block revives it.

**Ch. 12** — Redis, per city: `geo:{city:31}` (GEO set of available drivers), `seen:{city:31}` (sorted set of last update in ms). Postgres, sharded by city: `drivers`(**driver_id**, city_id, status 'offline'|'available'|'offered'|'on_trip', current_offer_id null, offer_expires_at null). `offers`(**offer_id**, trip_id, driver_id, status 'pending'|'accepted'|'declined'|'expired'). `trips`(**trip_id**, city_id, rider_id, driver_id null, status 'matching'|'driver_assigned'|'in_progress'|'completed'|'cancelled'|'no_driver', idempotency_key; unique (rider_id, idempotency_key); partial unique (driver_id) where status in ('driver_assigned','in_progress')).
Driver connection (as Ch. 10) frame `{"type":"location","lat","lon","recorded_at"}`. `POST /v1/trips`; `GET /v1/trips/{trip_id}`; `POST /v1/offers/{offer_id}/accept` → 200 or 409 `offer_expired`; `POST /v1/offers/{offer_id}/decline`; `POST /v1/trips/{trip_id}/cancel`.
Decisions: the geo index is a hint, the database decides. One offer at a time per trip. Making an offer is Ch. 5's hold; accepting checks `current_offer_id`, not the clock (same rule as Ch. 5). If the trip is no longer `matching`, roll back. Search 3 km, 20 nearest by straight line, ranked by travel time from a routing service. H3 cells are the next step if one city outgrows a node.

**Ch. 13** — click event {impression_id, ad_id, event_time, user_hash}; `event_time` is the click server's receive time, because client clocks cannot be trusted. `click_counts`(**ad_id, window_start**, clicks bigint, revision int, finalized boolean) in an OLAP store with upserts (shown in Postgres for semantics). Raw events in object storage, by hour.
`GET /v1/click?token=` → 302 to the advertiser (token: signed, carries impression_id and ad_id, valid 1 h). `GET /v1/ads/{ad_id}/clicks?from=&to=&granularity=minute`. `GET /v1/top-ads?window=5m&k=10`.
Decisions: a billable click is at most one per `impression_id`. Partition by `impression_id` (even load, dedup is local), pre-aggregate per ad in each of the 48 subtasks, then combine by `ad_id` (at most 48 partial counts per ad and window). The sink writes the absolute count, not an increment. On-time result is `revision` 0; each late firing adds 1. Events later than 5 minutes go to a side output; a daily batch over raw events recomputes and sets `finalized`. Bills use finalized rows only, never sketches.

### C12. Which chapter owns which cross-cutting fact
The owner explains and cites it. Others use it in at most two sentences and point to the owner.

| Fact | Owner | Used by |
|---|---|---|
| Interview split, level expectations, API conventions | 1 | 14 |
| Latency and capacity numbers, Little's Law, "one Postgres" (OpenAI, Notion, Figma), CAP/PACELC as "refuse or answer, per operation" (Ch. 9 applies it to a design), load balancing and health checks | 2 | all |
| ID scheme, 302/301 and Cache-Control, CDN and negative caching, replica lag | 3 | 8, 11, 13 |
| Atomic check-and-act (Lua), backoff/jitter/retry budget, 243× amplification, metastable failure, load shedding, Pokemon GO (PM6) | 4 | 6, 7, 10 |
| Hot row, row locks, optimistic vs pessimistic, `SKIP LOCKED`, hold with a claim ID, waiting room | 5 | 7, 12 |
| Idempotency key life cycle, timeout = unknown, end-to-end argument, saga and compensation, outbox, double-entry ledger, Twilio (PM1), InfoWorld composite (PM2) | 6 | 5 (forward pointer), 7, 12, 13 |
| Lease, fencing token, DynamoDB 2025 outage (PM7), Redlock debate, poison jobs, cron misfires, SQS limits | 7 | 9, 10, 12 |
| Fan-out write/read, partitioned log basics (key, order, consumer lag), hot key, stampede and refill lease, delete-on-write, cold cache (PM3, PM4) | 8 | 9, 10, 13 |
| Consistent hashing (virtual nodes, bounded loads) and partition maps, quorum N/R/W and its limits, leader vs leaderless, conflict handling (LWW, versions), hot partition (PM5), request coalescing at Discord, tombstones, LSM vs B-tree, failure detection and repair, cross-region replication and the lost write | 9 | 10, 11, 12, 13 |
| WebSocket capacity, connection registry, reconnect storms, per-conversation order, server mesh limits (PM8) | 10 | 11, 12 |
| S3 limits, presigned URLs, multipart, content addressing, compare-and-set commit, transcoding | 11 | — |
| Geospatial index, longitude-first, trip state machine, Uber's move to transactions | 12 | — |
| Event time, watermark, checkpoint, exactly-once effect, partition skew, Count-Min/Space-Saving/HyperLogLog/Bloom table, top-K | 13 | — |

Ch. 5 comes before Ch. 6: it uses the `Idempotency-Key` header, calls the payment service "Chapter 6's service", and does not explain key storage beyond the unique column.

### C13. Statements that must agree across chapters
1. Order of preference for contention: one conditional statement in the store that owns the data; then row locks in a short transaction; then a lease **with** a token when work happens outside the database. A distributed lock alone is never the correctness mechanism (Ch. 4, 5, 7, 8, 12).
2. The refill lease in Ch. 8 is for efficiency. Losing it costs an extra query, not correctness. Say so, or it contradicts item 1.
3. Validity checks use the claim's identity (`hold_id`, `lease_token`, `claims`, `current_offer_id`, item `version`, partition epoch); clocks only decide when something becomes claimable.
4. Redis never holds the only copy of money, seats, trips, or messages. It may hold buckets, timelines, caches, presence, and driver positions.
5. Add a cache only when a number requires it: none at the origin in Ch. 3, a 1-second seat-map cache in Ch. 5, needed in Ch. 8. In Ch. 9 the store itself is the answer to a hot key first; a cache comes after.
6. Simple start: every design states what one Postgres would carry and which number ends that.
7. "Twitter pushes to every follower" is history: X said in March 2023 that it had recently stopped using Fanout Service. Date every Twitter figure.
8. Kafka gives ordering per partition and at-least-once by default; "exactly-once" names its boundary.
9. Selection wording: "commonly reported by candidates on one large prep site". Never "the most asked questions". Never promise interview success.
10. DynamoDB (2022: leader per partition, Multi-Paxos) is not Dynamo (2007: leaderless). 89.2 million requests/s is traffic from Amazon systems on Prime Day 2021. Name the right one every time.
11. A hash ring evens out keys, not requests; it never fixes a hot key (Ch. 9, 10, 13).
12. "Strong" always names its scope: one key, one region (Ch. 9). A dashed claim such as "the store is consistent" is not used.
13. Nothing is attributed to Reddit. Items marked P in the reference are paraphrased. No Hacker News handle is needed in prose; "one commenter on Hacker News" plus a References entry is enough.

### C14. Code snippets to verify (14)
Run on PostgreSQL 18 and Redis 8.x. Tables have the columns in C11 (only those a snippet needs). "A/B" are two sessions. Snippet IDs do not appear in the book.

**S1 (Ch. 3) Create a link with a random code**
```sql
INSERT INTO links (code, long_url, owner_id, idempotency_key)
VALUES ('q7Rk2Zb', 'https://example.com/a', 42, '0f8f…')
ON CONFLICT (code) DO NOTHING
RETURNING code;
```
Expected: 1 row the first time; same code with a different owner/key returns 0 rows and no error (application draws a new code). Also record: same `(owner_id, idempotency_key)` with a new code raises 23505 on that unique constraint, so the application then reads the existing link. (Use full valid UUIDs in tests.)

**S2 (Ch. 4) Token bucket**
```lua
-- KEYS[1] bucket; ARGV: capacity, refill per second, cost
local capacity, rate, cost = tonumber(ARGV[1]), tonumber(ARGV[2]), tonumber(ARGV[3])
local t = redis.call('TIME')
local now = t[1] * 1000 + math.floor(t[2] / 1000)
local b = redis.call('HMGET', KEYS[1], 'tokens', 'ts')
local tokens = tonumber(b[1]) or capacity
local ts = tonumber(b[2]) or now
tokens = math.min(capacity, tokens + math.max(0, now - ts) * rate / 1000)
local allowed, retry_ms = 0, 0
if tokens >= cost then
  allowed, tokens = 1, tokens - cost
else
  retry_ms = math.ceil((cost - tokens) * 1000 / rate)
end
redis.call('HSET', KEYS[1], 'tokens', tokens, 'ts', now)
redis.call('PEXPIRE', KEYS[1], math.ceil(capacity * 1000 / rate))
return {allowed, math.floor(tokens), retry_ms}
```
Expected with capacity 5, rate 1, cost 1, called back to back: allowed five times with remaining 4,3,2,1,0; sixth returns `{0, 0, r}` with 0 < r ≤ 1000; after waiting 1.1 s one more is allowed. 50 parallel calls on a fresh key: exactly 5 allowed (6 if a second passes; record elapsed time). Key has a TTL of at most 5 s. Run once on Valkey if convenient.

**S3 (Ch. 5) Hold specific seats, then confirm.** Seed event 7001 with A-14, A-15, A-16 available.
```sql
-- (a) hold
WITH wanted AS (
  SELECT event_id, seat_id FROM event_seats
  WHERE event_id = 7001 AND seat_id = ANY ('{A-14,A-15}')
    AND (status = 'available' OR (status = 'held' AND hold_expires_at <= now()))
  ORDER BY seat_id
  FOR UPDATE
)
UPDATE event_seats s
SET status = 'held', hold_id = 9001, hold_expires_at = now() + interval '10 minutes'
FROM wanted w
WHERE s.event_id = w.event_id AND s.seat_id = w.seat_id
RETURNING s.seat_id;
-- (b) confirm
UPDATE event_seats
SET status = 'sold', order_id = 5001, hold_expires_at = NULL
WHERE event_id = 7001 AND hold_id = 9001 AND status = 'held'
RETURNING seat_id;
```
Expected (a): 2 rows. B asking for A-15 and A-16 with hold 9002 while A is uncommitted blocks, then gets only A-16 (1 row, fewer than asked, so it rolls back). Opposite-order requests do not deadlock. Force expiry of 9001, B holds A-15 as 9002: succeeds. Expected (b): 2 rows with a live hold; still 2 rows if expired but not reclaimed; only A-14 if A-15 was reclaimed (count mismatch → roll back, refund).

**S4 (Ch. 5) General admission.** Seed 1,000 units in section FLOOR.
```sql
WITH picked AS (
  SELECT event_id, section, unit_no FROM ga_units
  WHERE event_id = 7001 AND section = 'FLOOR'
    AND (status = 'available' OR (status = 'held' AND hold_expires_at <= now()))
  ORDER BY unit_no
  LIMIT 2
  FOR UPDATE SKIP LOCKED
)
UPDATE ga_units g
SET status = 'held', hold_id = 9101, hold_expires_at = now() + interval '10 minutes'
FROM picked p
WHERE (g.event_id, g.section, g.unit_no) = (p.event_id, p.section, p.unit_no)
RETURNING g.unit_no;
```
Expected: A gets 1,2 and stays open; B returns 3,4 at once without waiting. 500 concurrent buyers of 2 take exactly 1,000 units with no unit twice; any buyer that gets fewer than 2 rolls back. Optional measurement: pgbench rate of this against `UPDATE counters SET remaining = remaining - 2 WHERE ... AND remaining >= 2` on one row, same client count (report hardware).

**S5 (Ch. 6) Claim an idempotency key**
```sql
INSERT INTO idempotency_keys AS k
  (merchant_id, idem_key, request_hash, status, locked_until, claims)
VALUES (77, '…uuid…', 'sha256:ab12', 'in_progress', now() + interval '30 seconds', 1)
ON CONFLICT (merchant_id, idem_key) DO UPDATE
  SET locked_until = EXCLUDED.locked_until, claims = k.claims + 1
  WHERE k.status = 'in_progress' AND k.locked_until < now()
    AND k.request_hash = EXCLUDED.request_hash
RETURNING k.claims;
```
Expected: new key → claims 1; repeat while leased → 0 rows; after `locked_until` passes → claims 2; different hash → 0 rows; completed → 0 rows. On 0 rows the application SELECTs the row and chooses 422 / replay / 409.

**S6 (Ch. 6) One open or successful attempt**
```sql
CREATE UNIQUE INDEX one_live_attempt ON payment_attempts (payment_id)
WHERE status IN ('started', 'unknown', 'succeeded');
```
Expected: second attempt while the first is `started` or `unknown` → 23505; after the first becomes `declined` → allowed; after `succeeded` → 23505.

**S7 (Ch. 6) Record the outcome in one transaction**
```sql
BEGIN;
UPDATE payment_attempts SET status = 'succeeded', processor_ref = 'pr_881'
WHERE attempt_id = 301 AND status IN ('started', 'unknown');
UPDATE payments SET status = 'succeeded' WHERE payment_id = 201;
INSERT INTO ledger_transactions (ledger_txn_id, source_ref, payment_id)
VALUES (401, 'charge:301', 201);
INSERT INTO ledger_entries (ledger_txn_id, entry_no, account, amount_minor, currency) VALUES
  (401, 1, 'processor_receivable', 10000, 'USD'),
  (401, 2, 'merchant_payable:77',  -9710, 'USD'),
  (401, 3, 'fee_revenue',           -290, 'USD');
INSERT INTO outbox (topic, message_key, payload)
VALUES ('payments.events', '201', '{"type":"payment.succeeded","payment_id":"201"}');
UPDATE idempotency_keys
SET status = 'completed', response_code = 201, response_body = '{"payment_id":"201","status":"succeeded"}'
WHERE merchant_id = 77 AND idem_key = '…uuid…' AND claims = 1;
COMMIT;
-- audit
SELECT ledger_txn_id, sum(amount_minor) FROM ledger_entries
GROUP BY ledger_txn_id, currency HAVING sum(amount_minor) <> 0;
```
Expected: commits; audit returns 0 rows. Running it again with ledger_txn_id 402 but the same `source_ref` → 23505, whole transaction aborted, still 3 entries and 1 outbox row. With `claims = 1` after a takeover (claims 2) the last UPDATE touches 0 rows (application must roll back).

**S8 (Ch. 7) Claim, complete, reap**
```sql
-- (a) claim
WITH due AS (
  SELECT job_id FROM jobs
  WHERE state = 'ready' AND run_at <= now()
  ORDER BY run_at
  LIMIT 100
  FOR UPDATE SKIP LOCKED
)
UPDATE jobs j SET state = 'running', attempts = j.attempts + 1,
  lease_token = j.lease_token + 1, lease_until = now() + interval '30 seconds'
FROM due d
WHERE j.job_id = d.job_id
RETURNING j.job_id, j.job_type, j.payload, j.lease_token;
-- (b) complete
UPDATE jobs SET state = 'succeeded', lease_until = NULL
WHERE job_id = 1 AND lease_token = 1 AND state = 'running'
RETURNING job_id;
-- (c) reap
UPDATE jobs SET
  state = CASE WHEN attempts >= max_attempts THEN 'dead' ELSE 'ready' END,
  run_at = now() + random() * least(interval '1 hour', interval '10 seconds' * power(2, attempts - 1)),
  lease_until = NULL
WHERE state = 'running' AND lease_until < now()
RETURNING job_id, state;
```
Partial index: `CREATE INDEX jobs_due ON jobs (run_at) WHERE state = 'ready';`
Expected: two concurrent claimers get disjoint sets. Job 1 claimed (token 1), lease forced to expire, reaped, `run_at` forced due, reclaimed (token 2): (b) with token 1 → 0 rows, with token 2 → 1 row. A job at attempts = 5 of 5 is reaped to `dead`. A future `run_at` is never claimed. Confirm (a) uses `jobs_due` with 1M rows.

**S9 (Ch. 8) Timeline**
```
ZADD tl:42 0 0132271570944000001
ZADD tl:42 0 0132271570944000002
ZADD tl:42 0 0132271570944000003
ZADD tl:42 0 0132271570944000003
ZRANGE tl:42 + - BYLEX REV LIMIT 0 2
ZRANGE tl:42 (0132271570944000002 - BYLEX REV LIMIT 0 2
ZREMRANGEBYRANK tl:42 0 -201
```
Expected: 1, 1, 1, 0; then …003, …002; then …001; trim removes 0 with three members, and with 205 members removes the 5 oldest. Also show why: `ZADD bad 132271570944000001 a 132271570944000002 b` then `ZRANGE bad 0 -1 WITHSCORES` gives both the same score (record exact output; doubles are exact only to 2^53).

**S10 (Ch. 8) Refill lease**
```
SET refill:post:5 <random-token> NX PX 3000
```
```lua
if redis.call('GET', KEYS[1]) == ARGV[1] then
  return redis.call('DEL', KEYS[1])
end
return 0
```
Expected: first SET OK, second nil; release with wrong token 0, with right token 1; after 3 s the SET works again. Also check `DELEX refill:post:5 IFEQ <token>` on Redis 8.4+ gives 1 / 0.

**S11 (Ch. 11) Commit a version with compare-and-set.** Seed account 11 (last_change_seq 57), file 88 at version 3.
```sql
WITH bumped AS (
  UPDATE files SET current_version = current_version + 1
  WHERE file_id = 88 AND account_id = 11 AND current_version = 3
  RETURNING file_id, account_id, current_version
), version AS (
  INSERT INTO file_versions (file_id, version_no, size_bytes)
  SELECT file_id, current_version, 5242880 FROM bumped
), seq AS (
  UPDATE accounts a SET last_change_seq = last_change_seq + 1
  FROM bumped b WHERE a.account_id = b.account_id
  RETURNING a.account_id, a.last_change_seq
)
INSERT INTO changes (account_id, change_seq, file_id, version_no)
SELECT b.account_id, s.last_change_seq, b.file_id, b.current_version
FROM bumped b JOIN seq s USING (account_id)
RETURNING change_seq, version_no;
```
Expected: (58, 4). Two concurrent commits with base 3: the second waits, then returns 0 rows and leaves last_change_seq at 58. Concurrent commits to different files of account 11 get consecutive numbers with no gaps, in commit order.

**S12 (Ch. 12) Location update and search**
```lua
-- KEYS: geo set, last-seen set; ARGV: recorded_at ms, lon, lat, driver id
local newer = redis.call('ZADD', KEYS[2], 'GT', 'CH', ARGV[1], ARGV[4])
if newer == 1 then
  redis.call('GEOADD', KEYS[1], ARGV[2], ARGV[3], ARGV[4])
end
return newer
```
```
GEOSEARCH geo:{city:31} FROMLONLAT -73.9857 40.7484 BYRADIUS 3 km ASC COUNT 20 WITHDIST
```
Expected: first update 1; older or equal `recorded_at` returns 0 and position is unchanged; newer returns 1. Seed about five drivers around that point, one about 5 km away: the search returns the near ones in distance order, not the far one. Swapping lat and lon in FROMLONLAT with these values: the swapped pair is still legal, so expect an empty result and no error (the silent failure the chapter warns about); record the exact output. Stale list: `ZRANGE seen:{city:31} -inf (<now-20000> BYSCORE`.

**S13 (Ch. 12) Offer and accept**
```sql
-- (a) offer
UPDATE drivers SET status = 'offered', current_offer_id = 601,
  offer_expires_at = now() + interval '15 seconds'
WHERE driver_id = 501
  AND (status = 'available' OR (status = 'offered' AND offer_expires_at <= now()))
RETURNING driver_id;
-- (b) accept
BEGIN;
UPDATE drivers SET status = 'on_trip', current_offer_id = NULL, offer_expires_at = NULL
WHERE driver_id = 501 AND status = 'offered' AND current_offer_id = 601;
UPDATE trips SET status = 'driver_assigned', driver_id = 501
WHERE trip_id = 701 AND status = 'matching';
COMMIT;
```
Expected: two dispatchers offering driver 501 at once: one gets 1 row, the other 0. Accept: 1 row each. Accept of 601 after the driver was re-offered as 602: first UPDATE 0 rows. Accept when trip 701 was cancelled: second UPDATE 0 rows → roll back. The partial unique index on `trips(driver_id)` rejects a second active trip with 23505.

**S14 (Ch. 13) Idempotent window upsert**
```sql
INSERT INTO click_counts AS c (ad_id, window_start, clicks, revision, finalized)
VALUES (71, '2026-12-01 12:04:00+00', 1840, 0, false)
ON CONFLICT (ad_id, window_start) DO UPDATE
  SET clicks = EXCLUDED.clicks, revision = EXCLUDED.revision, finalized = EXCLUDED.finalized
  WHERE NOT c.finalized AND EXCLUDED.revision >= c.revision;
```
Expected: insert; the same statement again leaves 1840 (contrast `clicks = c.clicks + EXCLUDED.clicks`, which gives 3680); revision 1 with 1852 → 1852; replayed revision 0 afterwards → unchanged, 1852; batch row (1853, revision 1000, finalized true) → 1853; any later stream write → unchanged.

### C15. Known gaps in sources (write carefully)
- The conditional insert in Ch. 10 is the one Ch. 9 designs; do not claim how a named product implements it beyond the reference. LSM vs B-tree, node capacity, repair rates, lease lengths and Merkle details in Ch. 9 are general knowledge or our assumptions unless the reference has them. S3's checksum validation on a signed upload (Ch. 11), and any S3 durability figure are not in the reference. Describe generically or leave `(fact check needed)` for the fact-checker. Token-bucket authorship: do not attribute.
- Ticket booking: Shopify's inventory is interchangeable units; it supports the general-admission deep dive, not specific seats. Ride-hailing update rate, notification providers, and geo hot spots have no source.
- "Fencing token", Bloom's 10 bits, 3.6 ms MillWheel, Discord's snowflake wording: follow reference 0.3.
- The first link in each chapter to a source that was read from an archive uses the live URL.

### C16. What to measure, one metric per design
Thresholds are this book's choices, derived from the requirement. Each chapter names its own metric first; a second one is optional. Do not substitute request latency.

| Ch. | Metric | Alert when | Guards |
|---|---|---|---|
| 3 | time from `DELETE` to completed CDN purge | over 60 s | N3 |
| 4 | share of checks answered by the local fallback | over 1% for 1 minute | N3 |
| 5 | sold seats without exactly one matching order (audit query) | above 0 | N1 |
| 6 | age of the oldest `unknown` attempt (second: unbalanced ledger transactions, above 0) | over 10 minutes | N3 |
| 7 | how long the oldest due `ready` job has waited | over 5 s for 1 minute | N1 |
| 8 | post-cache hit ratio | below 98% (database reads double from the 99% plan) | N4 |
| 9 | partitions with fewer than three healthy replicas | any for more than 30 minutes (5 to declare the node lost, 13 to repair, plus margin) | N2 |
| 10 | new connections per second per gateway | over 1,000 (planned zone loss is 1,110) | N4 |
| 11 | committed versions that reference a missing block (sampled audit) | above 0 | N5 |
| 12 | share of nearby candidates that the database refuses at the offer step, per city | over 10% | N2 |
| 13 | difference between streamed and finalized daily counts | over 0.1% | N2 |

## 챕터 목록

### 1장. Forty-Five Minutes
- **핵심 질문:** What is an interviewer watching while you draw?
- **주요 내용:**
  - Why "just use Postgres" can be right and still fail: the reasoning is the answer (reference 1.3 Pattern 1)
  - The clock (C2), the seven steps, and what each produces; proposing numbers when the interviewer will not give any
  - Functional vs non-functional requirements, and why every deep dive answers a numbered N
  - A complete small pass: the reading list, ending at one Postgres
  - API conventions table (C4); how mid-level and senior expectations are commonly described, by whom, and what is not known; memorised answers and AI in brief
- **독자가 얻는 것:** A repeatable order of work, and one worked example of a deliberately small answer.
- **전제·인계:** none → clock, N-labels, API conventions, "state the simple design, what it holds, what breaks first"
- **오프닝 기법:** 인용·일화 (candidate says "okay, I'd put it all in Postgres" and is failed, then passes; second-hand Hacker News story, no names)
- **클로징 기법:** a small exercise (run the clock on something you built)
- **스캐폴드 유형:** 개념 도입형
- **예상 분량:** 2,500 words

### 2장. Numbers That Change the Design
- **핵심 질문:** Which arithmetic is worth doing in the room?
- **주요 내용:**
  - Compute only what can change a decision; averages, peaks, units, and the tenfold slip
  - Latency table (short) and why a cache is mostly about protecting the primary
  - Planning capacities and how honest each is (vendor benchmarks, conditions); one contended row
  - Little's Law, fan-out tail (63%), availability minutes
  - What one Postgres carries and what ends it (size, write rate, one row, connections); replicas, sharding (OpenAI, Notion, Figma); "refuse or answer" during a partition, PACELC in a paragraph
  - Load balancing in 150-200 words (C3): layer 4 or 7, two random choices, health checks that do not remove everyone
- **독자가 얻는 것:** A one-page set of numbers and the habit of using them to remove boxes.
- **전제·인계:** clock from Ch. 1 → conventions and capacities (C3), replication/sharding vocabulary, refuse-or-answer, load balancer
- **오프닝 기법:** 충격적 수치 (365 TB that should have been 36.5 TB)
- **클로징 기법:** a one-line test to apply to any number: "what would I draw differently?"
- **스캐폴드 유형:** 비교 대조형
- **예상 분량:** 2,900 words

### 3장. URL Shortener: A Redirect You Can Take Back
- **핵심 질문:** How little infrastructure can serve a billion redirects a day?
- **주요 내용:**
  - NFRs: N1 redirect p99 under 100 ms at the edge; N2 redirects 99.99% available; N3 a disabled link stops within 1 minute (purge; 5 minutes worst case if a purge fails); N4 a new link works immediately; N5 codes cannot be enumerated
  - Deep dive: choosing the code (counter, Snowflake-style, hash, random; S1) — N5
  - Deep dive: 301 or 302, and who may cache it — N1, N3
  - Deep dive: the 404 that was cached too early (replica lag, negative caching, aliases) — N4
  - End section: `## Mid-Level and Senior Answers`
- **독자가 얻는 것:** ID choice, HTTP cache control as a design tool, and a design without Redis defended by numbers.
- **전제·인계:** Ch. 2 capacities, replicas → ID scheme, CDN and negative caching, replica lag
- **오프닝 기법:** 정의 뒤집기 (it is not about short; it is a promise to redirect that must be revocable)
- **클로징 기법:** a removed box (what we did not draw and which number would bring it back)
- **스캐폴드 유형:** 비교 대조형
- **예상 분량:** 2,700 words

### 4장. Rate Limiter: Saying No in Two Milliseconds
- **핵심 질문:** How do you refuse work cheaply, correctly, and without causing more of it?
- **주요 내용:**
  - NFRs: N1 adds at most 2 ms p99 inside a zone (5 ms timeout before fallback); N2 no over-admission from races; N3 losing Redis does not take the API down; N4 a refused client knows when to return
  - Deep dive: algorithms by memory and boundary error (fixed window, log, Cloudflare's two-counter estimate, token bucket) — N2
  - Deep dive: the read-then-write race and the Lua script (S2); GitHub's bugs after atomicity — N2
  - Deep dive: when the limiter's store fails: local fallback or deny — N1, N3
  - Deep dive: what refused clients do next: backoff, jitter, budgets, metastable failure; limiter vs load shedder — N4
  - End section: `## What Breaks at Ten Times the Load`
- **독자가 얻는 것:** Atomic check-and-act and a retry policy reused throughout the book.
- **전제·인계:** Ch. 2 Redis capacity → atomic check-and-act, C6 retry policy, load shedding
- **오프닝 기법:** 실패 장면 (Pokemon GO clients retrying in step)
- **클로징 기법:** an open question (the counter forgives a small error; what if the thing counted is a seat?)
- **스캐폴드 유형:** 문제-해결형
- **예상 분량:** 2,700 words

### 5장. Ticket Booking: One Seat, Many Buyers
- **핵심 질문:** How do you sell each seat exactly once when a million people arrive together?
- **주요 내용:**
  - NFRs: N1 a seat is never sold to two orders; N2 hold answer p99 under 300 ms during an on-sale; N3 survive 1,000,000 arrivals; N4 an abandoned hold frees its seats within 10 minutes plus one attempt; N5 seat map at most 2 s stale
  - Deep dive: holding a specific seat (S3a): naive read-then-write, optimistic version, conditional update; all-or-nothing and lock order — N1
  - Deep dive: general admission and the hot row (S4; Shopify) — N2
  - Deep dive: the payment that arrives after the hold expired (S3b, order state machine) — N1, N4
  - Deep dive: the waiting room as the real scaling step — N3
  - End section: `## Mid-Level and Senior Answers`
- **독자가 얻는 것:** The contention toolkit, and admission control as an alternative to a faster database.
- **전제·인계:** Ch. 2 contended row, Ch. 4 atomicity; forward pointer to Ch. 6 → hold with claim ID, `SKIP LOCKED`, identity-not-clock rule, waiting room
- **오프닝 기법:** 상황 가정 (10:00:00, seat A-14, two people)
- **클로징 기법:** one sentence of aftertaste (what the 970,000 saw)
- **스캐폴드 유형:** 문제-해결형
- **예상 분량:** 3,500 words

### 6장. Payments: When a Timeout Is Not a No
- **핵심 질문:** How do you charge once when the other side may not answer?
- **주요 내용:**
  - NFRs: N1 at most one successful charge per payment; N2 every movement is recorded and balances to zero; N3 a crash at any point is recoverable without a person; N4 differences with the processor are found within 24 hours; latency is secondary (p99 bounded by the processor)
  - Deep dive: life of an idempotency key (S5): in progress, mismatch, takeover, what to replay; Stripe v1's different choice — N1
  - Deep dive: three outcomes of a call (S6); the unknown attempt and its resolution; Little's Law on connections — N1, N3
  - Deep dive: ledger and outbox in one transaction (S7); relay reads unpublished rows, not "greater than last ID"; Twilio 2013 — N2, N3
  - Deep dive: reconciliation — N4
  - End section: `## Mid-Level and Senior Answers`
- **독자가 얻는 것:** A complete, defensible exactly-once *effect*, down to the rows.
- **전제·인계:** Ch. 4 retries, Ch. 5 conditional updates and order saga → idempotency life cycle, outbox, saga/compensation, ledger
- **오프닝 기법:** 인용·일화 (the customer who pressed submit six times; reported on Hacker News, 2020)
- **클로징 기법:** a checklist question to ask of any external call ("what will the row say if we die here?")
- **스캐폴드 유형:** 사례 분석형
- **예상 분량:** 3,700 words

### 7장. Job Scheduler: The Worker That Came Back
- **핵심 질문:** Who may finish a job when nobody can tell slow from dead?
- **주요 내용:**
  - NFRs: N1 95% of jobs start within 5 s of `run_at`; N2 an accepted job is never lost; N3 a stale worker cannot overwrite a newer result; N4 one tenant or one bad job cannot stop the others
  - Deep dive: a table as a queue (S8a), index, batches, pooling, polling as the truth — N1
  - Deep dive: leases and fencing tokens (S8b): the paused worker, DynamoDB's October 2025 outage; Redlock debate in a paragraph; what the token does not protect — N3
  - Deep dive: retries, poison jobs, dead letters, per-tenant limits (S8c) — N2, N4
  - Deep dive: cron: midnight herds, misfires, skip or repeat (Google SRE vs Dropbox) — N1, N2
  - End section: `## What Breaks at Ten Times the Load` (shard by tenant, or poller plus queue; SQS 15-minute limit; Kafka share groups since 4.2)
- **독자가 얻는 것:** The lease-plus-token pattern, and a queue design with a stated ceiling.
- **전제·인계:** Ch. 5 `SKIP LOCKED` and identity rule, Ch. 6 idempotency, Ch. 4 backoff → lease, fencing token, at-least-once work
- **오프닝 기법:** 수사적 질문 (two workers both say they finished; which one do you believe?)
- **클로징 기법:** a principle restated as a table row for the reader's own code review (three claims so far: hold, key, lease)
- **스캐폴드 유형:** 문제-해결형
- **예상 분량:** 3,400 words

### 8장. News Feed: Pay on Write or Pay on Read
- **핵심 질문:** When should one post become a million writes?
- **주요 내용:**
  - NFRs: N1 feed p99 under 200 ms; N2 a pushed post reaches 95% of its followers' timelines within 5 s; N3 no single author can delay everyone else's posts; N4 losing the cache slows the feed but does not take the database down
  - Deep dive: push, pull, hybrid; the published cost model (rate vs rate) against the follower-count rule — N2, N3
  - Deep dive: the partitioned log and fan-out workers (key, order, lag, batches of 1,000) — N2, N3
  - Deep dive: paging a list that moves (cursor, S9 and the double-precision trap, deletions) — N1
  - Deep dive: the cold cache (S10; Facebook 2010, Slack 2022): stampede, refill lease, error is not a miss — N4
  - End section: `## What Breaks at Ten Times the Load`
- **독자가 얻는 것:** Fan-out as a calculation, and caches treated as a dependency.
- **전제·인계:** Ch. 3 IDs, Ch. 6 outbox, Ch. 2 tail → fan-out, log basics, hot key, stampede, "the database behind the cache" that Ch. 9 opens up
- **오프닝 기법:** 충격적 사실 (in 2023 X said it had stopped using the service every textbook draws)
- **클로징 기법:** a reversal (the best fan-out is the one for the user who never opens the app: none)
- **스캐폴드 유형:** 비교 대조형
- **예상 분량:** 3,300 words

### 9장. Key-Value Store: When the Copies Disagree
- **핵심 질문:** What can a store promise about a key that lives on three machines?
- **주요 내용:**
  - NFRs: N1 in-region p99 under 10 ms for reads and 20 ms for writes; N2 after a node failure writes resume within 5 s, and losing a zone loses no acknowledged write; N3 a conditional write never overwrites a version its caller has not seen (per key, within a region); N4 adding a node moves only its fair share of data, without downtime; N5 the second region is at most 5 s behind at p99, and losing a region may lose those writes
  - High-level design: router, partition map, three replicas; follow one put to disk (log, memory table, sorted files; LSM vs B-tree in about 200 words)
  - Deep dive: which node has the key: `mod N`, ring, virtual nodes, bounded loads, partition map — N4
  - Deep dive: a quorum is not a promise: R + W > N and its limits, leader vs leaderless, last write wins vs versions vs siblings; Dynamo's cart, `if_version` — N3
  - Deep dive: one partition is on fire: Discord's hot partition, DynamoDB's admission control, what splitting cannot fix — N1
  - Deep dive: losing a node, a zone, a region: detection, election, repair time, sync or async, the write you may lose — N2, N5
  - End section: `## If the Interviewer Changes the Prompt` (a distributed cache: drop the log and one replica, add eviction and TTL, accept misses; what changes in N1-N5)
- **독자가 얻는 것:** The vocabulary to say what any partitioned store guarantees, and to choose one for the later designs.
- **전제·인계:** Ch. 2 replication words and refuse-or-answer, Ch. 5 conditional update, Ch. 7 lease and token, Ch. 8 cache and stampede → consistent hashing, quorum, leader per partition, `if_version`, hot partition, cross-region lag
- **오프닝 기법:** 정의 뒤집기 (get and put look like a hash map; the design is entirely about the second copy)
- **클로징 기법:** read one product sentence again (Cassandra documentation: "Updates resolve according to the conflict resolution rule of last write wins.") and say what it now tells you
- **스캐폴드 유형:** 개념 도입형
- **예상 분량:** 3,100 words

### 10장. Chat: Ten Million Open Connections
- **핵심 질문:** How do messages stay in order and arrive when connections do not stay up?
- **주요 내용:**
  - NFRs: N1 delivery to online members p99 under 500 ms in region; N2 an acknowledged message is never lost; N3 one order per conversation, the same for everyone; N4 losing a zone does not become an outage
  - Deep dive: from send to ack: who assigns `seq`, conditional insert, resend, gap repair — N2, N3
  - Deep dive: storing 2 billion messages a day on Ch. 9's store: choosing partition key and bucket (by message count here, by about 10 days at Discord), reading history, why no conversation reaches the partition ceiling. Do not re-explain quorums, tombstones or hot partitions — N2
  - Deep dive: finding the owner and the sockets: the ring from Ch. 9 applied to channel servers, what happens when ownership moves, connection registry, mesh limits (Kinesis 2020) — N1, N3
  - Deep dive: three million clients come back at once — N4
  - End section: `## Mid-Level and Senior Answers` (include when a group grows past 1,000 members)
- **독자가 얻는 것:** Stateful services: ownership, ordering, and recovery.
- **전제·인계:** Ch. 4 jitter, Ch. 7 fencing, Ch. 8 fan-out, Ch. 9 ring, acknowledged writes, `if_version`, hot partition → live connections, connection registry, order by `seq`
- **오프닝 기법:** 인용·일화 (Discord: 1,000 people each say "I love jello" once)
- **클로징 기법:** follow one message a last time, phone to phone, in four sentences
- **스캐폴드 유형:** 사례 분석형
- **예상 분량:** 3,300 words

### 11장. File Storage and Sync: Moving the Bytes Elsewhere
- **핵심 질문:** What is left to design when object storage holds the bytes?
- **주요 내용:**
  - NFRs: N1 a broken upload repeats at most one 8 MiB block per parallel transfer; N2 file bytes never pass through our servers; N3 no silent overwrite when two devices edit; N4 another online device learns of a change within 5 s; N5 every committed version can be downloaded
  - Deep dive: blocks and presigned uploads (hash, missing list, expiry, late failures), compared with S3 multipart — N1, N2
  - Deep dive: committing a version (S11), conflicted copies, and why `change_seq` is a counter in a row and not a sequence — N3, N4
  - Deep dive: deleting blocks without deleting someone's file — reference counting against concurrent commits; per-account dedup — N5
  - End section: `## If the Interviewer Changes the Prompt` (the files are videos: chunked transcoding, renditions, CDN; Netflix, YouTube paper)
- **독자가 얻는 것:** Separating data path from control path, and optimistic commits.
- **전제·인계:** Ch. 5 conditional update, Ch. 10 connections for notifications → nothing required later
- **오프닝 기법:** 실패 장면 (an upload dies at 96% in a tunnel)
- **클로징 기법:** a contrast (100 TB a day outside, a few thousand small rows a second inside)
- **스캐폴드 유형:** 개념 도입형
- **예상 분량:** 2,900 words

### 12장. Ride-Hailing: Seats That Drive Around
- **핵심 질문:** How do you find someone near and give them to exactly one rider?
- **주요 내용:**
  - NFRs: N1 first offer within 2 s of a request; N2 positions used for matching at most 20 s old; N3 a driver has at most one active trip and a trip at most one driver; N4 a failure in one city stays there
  - Deep dive: a quarter of a million updates a second: overwrite not append, out-of-order updates, stale drivers (S12) — N2
  - Deep dive: near on a map: geohash edges, longitude first, H3 cells, travel time — N1
  - Deep dive: offer and accept (S13); two late accepts traced — N3
  - Deep dive: the trip as a state machine; Uber's move from best-effort consistency to transactions; charging through Ch. 6 — N3, N4
  - End section: `## What Breaks at Ten Times the Load`
- **독자가 얻는 것:** Combining a lossy index with a strict decision.
- **전제·인계:** Ch. 5 hold, Ch. 6 payments and outbox, Ch. 7 identity rule, Ch. 10 connections → index-as-hint
- **오프닝 기법:** 앞 장 콜백 (Chapter 5's seat, now moving at 40 km/h)
- **클로징 기법:** a two-line split the reader can reuse (what may be lost / what may not)
- **스캐폴드 유형:** 문제-해결형
- **예상 분량:** 3,200 words

### 13장. Click Aggregation: Counting What Arrives Late
- **핵심 질문:** How many clicks did one ad get at 12:04, and when may you say so?
- **주요 내용:**
  - NFRs: N1 dashboards at most 3 minutes behind; N2 a billed count includes each valid impression's click once; N3 one very popular ad does not delay the rest; N4 bills can be recomputed for 90 days
  - Deep dive: event time, windows, watermarks, late events — N1
  - Deep dive: counting once through crashes: token and dedup key, checkpoint, absolute upsert (S14), Uber's IDs despite exactly-once; Photon — N2
  - Deep dive: the ad with a fifth of the traffic: key choice and two-stage aggregation — N3
  - Deep dive: top-K and other questions: exact first, then sketches (table of four); what may never be billed from a sketch — N1, N2, with daily recomputation for N4
  - End section: `## Mid-Level and Senior Answers`
- **독자가 얻는 것:** Stream time, exactly-once effect with its boundary named, and skew.
- **전제·인계:** Ch. 6 idempotency, Ch. 8 log basics, Ch. 3 redirect → event time, watermark, sketches
- **오프닝 기법:** 수사적 질문 (the core question, asked at 12:05, 12:15, and the next morning, with three answers)
- **클로징 기법:** answer the opening question with all three numbers from S14 (1,840 / 1,852 / 1,853)
- **스캐폴드 유형:** 사례 분석형
- **예상 분량:** 3,500 words

### 14장. The Next Prompt
- **핵심 질문:** What do you do with a prompt this book does not contain?
- **주요 내용:**
  - The patterns by the requirement that calls for them (one table, pointing to chapters)
  - The four recurring claims (hold, key, lease, offer) seen as one idea
  - A short cold start on an unseen prompt (web crawler): requirements, one number, first break; about 300 words, no full design
  - A practice plan and how to review yourself; wrong answers you can recover from; saying "I don't know"
- **독자가 얻는 것:** A way to continue without memorising.
- **전제·인계:** all chapters → none; adds no new technical claim beyond the crawler sketch (Mercator, RFC 9309)
- **오프닝 기법:** 앞 장 콜백 (back to Chapter 1's room, with the same one-line answer now defended)
- **클로징 기법:** 닫는 매듭 (the journey gathered; last line returns to the clock)
- **스캐폴드 유형:** 종합 정리형
- **예상 분량:** 1,300 words

## 저술 묶음 제안
| Writer | Chapters | Words |
|---|---|---|
| A | 1-4 | 10,800 |
| B | 5-7 | 10,600 |
| C | 8-10 | 9,700 |
| D | 11-14 | 10,900 |

Sum 42,000. Chapters 8-10 stay with one writer because Ch. 10 leans directly on Ch. 9, and Ch. 9 on Ch. 8. Writer D depends most on canon from other blocks (C11 for Ch. 5-7 and 9-10), so it reads C11-C13 first.

## 개정 이력
- 2026-12-25: initial plan.
- 2026-12-25: 사용자 승인 반영 — 제목 확정(Eleven Systems on a Whiteboard), 9장 Key-Value Store 추가와 뒤 장 번호 이동(Chat 10, File Storage 11, Ride-Hailing 12, Click Aggregation 13, The Next Prompt 14), Chat 3,600→3,300, 2장에 load balancing(2,700→2,900), C16 측정 지표 추가, 11장 N5 추가, 총 39,000→42,000 words. 스니펫 S1-S14의 로직은 그대로다. 이전 판은 `02_plan_v1.md`.
- 2026-12-25: S1-S14 executed, all as expected; S8(a) rewritten as a CTE after the IN (... LIMIT) form over-claimed in a test. Results: research/verified_snippets.md.
- 2026-12-25: canon amended after fact-check. These replace the earlier text where they differ:
  - Ch. 5: `holds.seat_count`; order may go `cancelled` -> `refunding`; confirm locks seats in `seat_id` order first.
  - Ch. 6: `payment_attempts.payment_method_token`; N4 is "within 24 hours of the end of the processor's day"; alert also counts attempts still `started` after their lease; no attempt is repeated after 23 hours.
  - Ch. 7: tenant quota 500 starts/s; workers with a backlog claim again once ten slots are free (about 4,850 transactions/s at peak; 4,670 is the base estimate); ordinary pool claims `attempts < 2`.
  - Ch. 9: messages are not stored on the shared platform; list endpoint reads in either direction and takes `consistency`. Ch. 10: messages use the Ch. 9 store design (leader per partition, three replicas) in a separate cluster.
  - Ch. 11: `blocks.state` adds `deleting`; `blocks.object_version`, bucket versioning; optional version on `GET /v1/files/{file_id}`; no outbox because the `changes` row is the durable record.
  - Ch. 13: opening question asked at 12:07.
