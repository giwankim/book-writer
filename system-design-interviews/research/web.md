# Web research: System design for mid-to-senior backend engineers

- genre: tech-book / language: en / checked: 2026-12-25 (all "checked" dates below are this date unless stated)
- **Quote policy.** Everything inside `> "..."` was matched by script against the raw page text (curl to text, no summarising model). Text without quotation marks is a paraphrase. `[...]` marks an elision; each side of it was matched separately.
- **Read first: things that changed recently and that older books get wrong**
  1. S3 GET/HEAD per partitioned prefix is **11,000 rps**, up from 5,500 (AWS, Nov 2026). Writes are still 3,500.
  2. S3 max object size is **50 TB** (48.8 TiB), up from 5 TB (AWS, Dec 2025). Parts: 5 MiB to 5 GiB, max 10,000.
  3. SQS max message is **1 MiB**, up from 256 KiB (AWS, Aug 2025).
  4. PostgreSQL **19** shipped 2026-11-19 and adds `ON CONFLICT DO SELECT` (get-or-create). PG 18 added `WITHOUT OVERLAPS` temporal keys (18.0 release notes).
  5. Redis 8.4 added `SET ... IFEQ` and `DELEX ... IFEQ`, so safe lock release no longer needs Lua. Valkey has its own `DELIFEQ`.
  6. Redis is tri-licensed (RSALv2 / SSPLv1 / AGPLv3) from version 8. Valkey is the Linux Foundation fork.
  7. Kafka is at 4.4.0. The idempotent producer is on by default. Share groups (queue semantics) are production-ready since 4.2.
  8. Both IETF drafts (`Idempotency-Key`, `RateLimit`) are **still Internet-Drafts, not RFCs**, but active: both were revised in Nov 2026.
  9. S3 has been strongly read-after-write consistent; "S3 is eventually consistent" is obsolete.

---

# Part 1. Reference numbers for examples

Column "conditions" states what was measured and against what. Do not quote a number without them.

## 1.1 Latency, orders of magnitude

Source for the whole table: sirupsen/napkin-math README, https://github.com/sirupsen/napkin-math (author Simon Eskildsen). Measured Oct-Nov 2026, averaged over GCP C4, AWS m8i and m8g, 48 vCPU each. Blob storage rows measured March 2026.

> "Below are numbers rounded for memorization, not faux precision."
> "Most cells are one run per machine, so trust the order of magnitude more than the digit."

| Operation | Latency | Conditions |
|---|---|---|
| L1 cache read | 2 ns | 64 B, 1 thread |
| L3 cache read | 50 ns | 64 B, 1 thread |
| Memory random read | 150 ns | 64 B, 1 thread |
| Local SSD random read | 200 us | 8 KiB, 1 thread |
| Local SSD sequential durable write | 40 us | 8 KiB, pwrite + fdatasync into a preallocated file |
| Network disk (zonal) random read | 1 ms | 8 KiB (Hyperdisk, EBS) |
| Network disk (zonal) durable write | 1 ms | 8 KiB |
| Network, same zone | 250 us | 32 KiB |
| Network, cross-zone | 1 ms | 64 KiB |
| Network, cross-region, same continent | 50 ms | 1 MiB |
| Network, cross-Atlantic | 100 ms | 1 MiB |
| Network, US to Singapore | 200 ms | 1 MiB |
| Cache get (Memcached, Redis) | 25 us + 1 RTT | server time only; the RTT dominates |
| Primary-key query (MySQL, Postgres) | 40 us + 1 RTT | server time only, i.e. data in memory [inference] |
| TLS 1.3 handshake | 300 us + 1 RTT | CPU |
| Blob storage read, regional | 100 ms | 128 KiB |
| Blob storage write, regional | 200 ms | 128 KiB |
| HDD random read | 25 ms | 256 KiB |

Useful teaching point: on this table a cache get (25 us + RTT) and an in-memory primary-key lookup (40 us + RTT) are nearly the same at the client. A cache buys *throughput and protection of the primary*, not a large latency win on simple point reads [my inference from the two rows].

Cross-checks:
- AWS, S3 user guide (checked): small-object latency "roughly 100-200 milliseconds".
  > "These applications can achieve consistent small object latencies (and first-byte-out latencies for larger objects) of roughly 100–200 milliseconds."
  https://docs.aws.amazon.com/AmazonS3/latest/userguide/optimizing-performance.html
- AWS EBS guide (checked): general-purpose volumes are "single-digit millisecond"; the provisioned-IOPS io2a class is designed for an average under 500 us at 16 KiB. https://docs.aws.amazon.com/ebs/latest/userguide/general-purpose.html
- Hello Interview, "Numbers to Know" (2026; prep site, secondary): "sub-1ms within a single AZ, 1-2ms across AZs in the same region, and 50-150ms cross-region". https://www.hellointerview.com/learn/system-design/core-concepts/numbers-to-know
- AWS says AZs are up to 60 miles (about 100 km) apart (paraphrase). https://docs.aws.amazon.com/whitepapers/latest/aws-fault-isolation-boundaries/availability-zones.html
- The old list (Dean/Norvig, c. 2012) gives 500 us for a same-datacenter round trip; I did not fetch the original.

## 1.2 Throughput per node

| System | Number | What it measures / conditions | Source, date |
|---|---|---|---|
| PostgreSQL (RDS db.m8gd.4xlarge, 16 vCPU/64 GB, gp3 16K IOPS) | 8,133 TPS at ~100 GB; 5,092 TPS at ~500 GB | pgbench TPC-B-like read-write transactions (several statements each), 256 clients, default config, HA off, PG 17/18 | ClickHouse PostgresBench, 2026-07-10. Vendor benchmarking its own product; RDS is a competitor row |
| PostgreSQL on local NVMe (m8gd.4xlarge, 16 vCPU/64 GB) | 28,668 TPS at ~100 GB; 26,328 at ~500 GB | same test | same (this is the vendor's own service) |
| PostgreSQL small (4 vCPU/16 GB, RDS) | 4,882 TPS at ~100 GB, avg 52 ms | same test | same |
| PostgreSQL tiny (RDS db.t4g.medium, 2 vCPU/4 GB, PG 16) | 1,080 TPS write (4 clients); 416 TPS with **1** client (2.41 ms per commit); 13,261 TPS SELECT-only (8 clients) | pgbench; `synchronous_commit = on` | Hostim, 2026-07-07. Vendor, competitor row |
| PostgreSQL at the extreme | "millions of QPS", 1 primary + nearly 50 read replicas | read-heavy, fleet total, not per node | OpenAI, 2026-01-22 |
| Redis | 180,180 SET/s without pipelining; 1,536,098 SET/s with 16-command pipelining | redis-benchmark sample output in the docs. The pipelined run was on a MacBook Air 11", so the hardware is old; use as ratio, not absolute | Redis docs, checked |
| Valkey 8.0 | 1.19M SET/s, avg 0.542 ms (Valkey 7.2: 360K, 1.792 ms) | 8 I/O threads, 3M keys, 512 B values, 650 clients, persistence off. Part 1 says c7g.16xlarge, part 2 says c7g.4xlarge (16 cores) | Valkey blog, 2024-08-05 and 2024-09-13 |
| Valkey 9 cluster | 1 billion SET/s over 2,000 nodes | cluster total on r7g.2xlarge (8 cores) = ~500K/s per shard primary at most [my division; replicas are included in the node count] | Valkey blog, 2025-10-20 |
| Kafka (3 brokers, 6 cores, 6 SATA disks, **1 GbE**) | 2,024,032 records/s (193 MB/s) with 3 producers, 3x async replication; 421,823 records/s with 1 producer, 3x sync replication | 100-byte records; **cluster** total, network-bound | LinkedIn (Jay Kreps), 2014-04-27. Old hardware |
| Kafka (3 brokers, i3en.2xlarge, 8 vCPU, 2 NVMe) | 605 MB/s peak; p99 5 ms at 200 MB/s | cluster total, 1 KB messages, 3x replication, `acks=all`, `min.insync.replicas=2`; fsync off (Kafka default) | Confluent benchmark page, undated. Vendor; still used ZooKeeper, so pre-4.0 |
| DynamoDB | 89.2M requests/s peak, single-digit ms | service-wide, Amazon Prime Day 2021 (66 h) | USENIX ATC 2022 abstract |

Quotes:
> "Throughput increased by approximately 230%, rising from 360K to 1.19M requests per second compared to Valkey 7.2"
https://valkey.io/blog/unlock-one-million-rps/
> "Every transaction waits for a WAL flush (synchronous_commit = on is the default), so it mostly measures storage fsync latency."
https://dev.to/pavel-hostim/postgresql-benchmark-aws-rds-vs-hostim-vs-self-hosted-on-hetzner-2026-202

URLs: https://clickhouse.com/blog/postgresbench , https://redis.io/docs/latest/operate/oss_and_stack/management/optimization/benchmarks/ , https://valkey.io/blog/unlock-one-million-rps-part2/ , https://valkey.io/blog/1-billion-rps/ , https://engineering.linkedin.com/kafka/benchmarking-apache-kafka-2-million-writes-second-three-cheap-machines , https://developer.confluent.io/learn/kafka-performance/ , https://www.usenix.org/conference/atc22/presentation/elhemali , https://openai.com/index/scaling-postgresql/

**Suggested planning ranges for the book's estimates (my synthesis, label as rule of thumb):** Postgres primary, simple writes: low thousands to ~10K+ TPS on network disk, ~25K+ on local NVMe with 16 vCPU. Contended single row: bounded by commit latency, i.e. hundreds per second (416 TPS for one serial committer above). Redis/Valkey: ~100K+ ops/s without pipelining, up to ~1M with I/O threads or pipelining. Kafka: hundreds of MB/s per 3-broker cluster.

## 1.3 PostgreSQL facts

- Current: 19.0 (2026-11-19), 18.7, 17.12, 16.16, 15.20 supported; PG 14 reached end of life 2026-11-12. https://www.postgresql.org/support/versioning/
- `max_connections` default "typically 100 connections". https://www.postgresql.org/docs/current/runtime-config-connection.html
- PgBouncer effect at OpenAI: average connection time 50 ms to 5 ms in their benchmark.

## 1.4 Amazon S3

| Limit | Value | Source |
|---|---|---|
| Max object size | 48.8 TiB (announced as "50 TB") | qfacts page; What's New Dec 2025 |
| Parts per upload | 10,000 | qfacts |
| Part size | 5 MiB to 5 GiB; no minimum on last part | qfacts |
| Use multipart from | 100 MB (recommendation) | qfacts |
| Request rate per **partitioned prefix** | at least 3,500 PUT/COPY/POST/DELETE or 11,000 GET/HEAD per second | user guide; What's New Nov 2026 |
| Scaling behaviour | gradual; 503 Slow Down while S3 repartitions | user guide |
| Consistency | strong read-after-write for PUT and DELETE, all regions | user guide |
| Presigned URL lifetime | up to 7 days (SigV4, IAM user); with temporary credentials it dies with the credentials | user guide |

> "Amazon S3 supports at least 3,500 PUT/COPY/POST/DELETE or 11,000 GET/HEAD requests per second per partitioned prefix and automatically scales to higher request rates as your traffic grows."
> "Scaling of partitioned prefixes happens gradually and is not instantaneous. While Amazon S3 is scaling to your new higher request rate, you might see some 503 (Slow Down) errors."
https://docs.aws.amazon.com/AmazonS3/latest/userguide/optimizing-performance.html
> "Amazon S3 now supports at least 11,000 GET/HEAD requests per second per partitioned prefix, up from 5,500, for general purpose buckets."
https://aws.amazon.com/about-aws/whats-new/2026/11/amazon-s3-increases-read-request-rate/ (third-party trackers date it 2026-11-20; some cached/translated AWS doc copies still say 5,500)
> "Amazon S3 increased the maximum object size to 50 TB, a 10x increase from the previous 5 TB limit."
https://aws.amazon.com/about-aws/whats-new/2025/12/amazon-s3-maximum-object-size-50-tb/
> "In general, a presigned URL expires when the credential you used to create it is revoked, deleted, or deactivated."
https://docs.aws.amazon.com/AmazonS3/latest/userguide/using-presigned-url.html
Limits table: https://docs.aws.amazon.com/AmazonS3/latest/userguide/qfacts.html

Arithmetic for examples: 10,000 parts x 5 GiB = 48.8 TiB. With 8 MiB parts the ceiling is ~78 GiB, so part size must grow with file size.

## 1.5 DynamoDB

| Limit | Value |
|---|---|
| Item size | 400 KB, attribute names included |
| Per-partition throughput | 3,000 read units/s and 1,000 write units/s |
| Read unit | 1 strongly consistent (or 2 eventually consistent) reads/s, item up to 4 KB |
| Write unit | 1 write/s, item up to 1 KB |
| Burst | up to 300 s of unused capacity |
| Default table quota | 40,000 RCU and 40,000 WCU (adjustable) |
| Query/Scan page | 1 MB per call |
| Transaction | 100 unique items, 4 MB, single region; transactional ops cost 2x units |
| TTL deletion | "within a few days", not on time |

> "Every partition in a DynamoDB table is designed to deliver a maximum capacity of 3,000 read units per second and 1,000 write units per second."
https://docs.aws.amazon.com/amazondynamodb/latest/developerguide/bp-partition-key-design.html
> "The maximum item size in DynamoDB is 400 KB, which includes both attribute name binary length (UTF-8 length) and attribute value lengths (again binary length)."
https://docs.aws.amazon.com/amazondynamodb/latest/developerguide/Constraints.html
> "DynamoDB automatically deletes expired items within a few days of their expiration time, without consuming write throughput."
https://docs.aws.amazon.com/amazondynamodb/latest/developerguide/TTL.html
Design consequence: do not release a seat hold by TTL deletion; compare the expiry timestamp in the condition expression. Write sharding with a key suffix: https://docs.aws.amazon.com/amazondynamodb/latest/developerguide/bp-partition-key-sharding.html

## 1.6 Amazon SQS

| Limit | Value |
|---|---|
| Message size | 1 MiB (was 256 KiB until Aug 2025) |
| Visibility timeout | default 30 s, 0 s to 12 h; extending does not reset the 12 h cap |
| Retention | default 4 days, 60 s to 14 days |
| Delay | 0 to 15 min |
| Batch | 10 messages |
| In flight, standard | ~120,000 |
| Standard throughput | "nearly unlimited" API calls/s |
| FIFO without high-throughput mode | 300 API calls/s per action (3,000 msg/s batched) per partition |
| FIFO high-throughput | up to 70,000 TPS non-batched, 700,000 msg/s batched in us-east-1, us-west-2, eu-west-1; lower elsewhere |
| FIFO dedup interval | 5 minutes |

> "The default visibility timeout for a message is 30 seconds. The minimum is 0 seconds. The maximum is 12 hours."
https://docs.aws.amazon.com/AWSSimpleQueueService/latest/SQSDeveloperGuide/quotas-messages.html
> "Extending the timeout doesn't reset this 12-hour limit."
https://docs.aws.amazon.com/AWSSimpleQueueService/latest/SQSDeveloperGuide/sqs-visibility-timeout.html
> "If you retry the SendMessage action within the 5-minute deduplication interval, Amazon SQS doesn't introduce any duplicates into the queue."
https://docs.aws.amazon.com/AWSSimpleQueueService/latest/SQSDeveloperGuide/FIFO-queues-exactly-once-processing.html
> "Amazon Simple Queue Service (Amazon SQS) has increased the maximum message payload size from 256 KiB to 1 MiB"
https://aws.amazon.com/about-aws/whats-new/2025/08/amazon-sqs-max-payload-size-1mib/

Consequence for the job-scheduler chapter: the 15-minute maximum delay means SQS alone cannot schedule "tomorrow 09:00"; a due-time store plus poller is needed (see Dropbox ATF).

## 1.7 Kafka: version, ordering, exactly-once

- Versions (checked): 4.4.0 (2026-10-22), 4.3.2 (2026-10-23), 4.2.2 (2026-09-29). https://kafka.apache.org/community/downloads/
- Ordering is **per partition**; same key goes to the same partition. https://kafka.apache.org/44/getting-started/introduction/
  > "Events with the same event key (e.g., a customer or vehicle ID) are written to the same partition"
- Exactly-once covers Kafka-to-Kafka. External side effects need cooperation from the destination:
  > "Exactly-once delivery for other destination systems generally requires cooperation with such systems, but Kafka provides the primitives which makes implementing this feasible (see also Kafka Connect)."
  > "Otherwise, Kafka guarantees at-least-once delivery by default"
  > "Many systems claim to provide “exactly-once” delivery semantics, but it is important to read the fine print, because sometimes these claims are misleading"
  https://kafka.apache.org/44/design/design/
- Idempotent producer dedups **producer retries**, not application-level re-sends:
  > "To take advantage of the idempotent producer, it is imperative to avoid application level re-sends since these cannot be de-duplicated."
  https://kafka.apache.org/44/javadoc/org/apache/kafka/clients/producer/KafkaProducer.html
- Share groups:
  > "Queues for Kafka (KIP-932) is production-ready in Apache Kafka 4.2."
  Per-record ack and delivery counts, no per-partition exclusivity; dead-letter queues for share groups arrived later (KIP-1191). https://kafka.apache.org/44/getting-started/upgrade/

## 1.8 WebSocket connections per host

| Number | Conditions | Source, date |
|---|---|---|
| ~200,000 average per node, headroom to 400,000 | Netflix Pushy in production; previously autoscaled at 60,000. Hundreds of millions of concurrent connections in total, 300,000 messages/s | Netflix, 2024-09-10 |
| up to 500,000 live sessions per Erlang VM | Discord session servers, ~5M concurrent users | Discord, 2017-07-06 |
| 2,000,000 | Phoenix channels **benchmark**, one 40-core/128 GB box, mostly idle clients | Phoenix, Oct 2015 |
| over 2,000,000 TCP connections | WhatsApp, single server (FreeBSD/Erlang) | WhatsApp, 2012-01-06 |

> "we ended up with instances that handle an average of 200,000 connections per node, with breathing room to go up to 400,000 connections if we had to. This makes for a nice balance between CPU usage, memory usage, and the thundering herd when a device connects."
https://netflixtechblog.com/pushy-to-the-limit-evolving-netflixs-websocket-proxy-for-the-future-b468bc0ff658 (read via web.archive.org)
> "we are now able to easily push our systems to over 2 million tcp connections!!"
https://blog.whatsapp.com/1-million-is-so-2011 (read via web.archive.org)
> "An Erlang VM responsible for sessions can have up to 500,000 live sessions on it."
https://discord.com/blog/how-discord-scaled-elixir-to-5-000-000-concurrent-users
Phoenix: https://phoenixframework.org/blog/the-road-to-2-million-websocket-connections

Teaching point: benchmarks show millions; production runs at 10^5, because the limit is the blast radius of a reconnect storm, not sockets.

## 1.9 Redis / Valkey status

- Redis: latest 8.12.2 (2026-12-08), with maintained 8.10, 8.8, 8.6, 8.4, 8.2 lines. https://github.com/redis/redis/releases
- Valkey: latest 9.2.2 (2026-12-09); maintained 9.1, 9.0, 8.1, 8.0, 7.2 lines. https://github.com/valkey-io/valkey/releases
- License: up to 7.2 BSD-3-Clause; 7.4 RSALv2 or SSPLv1; 8+ adds AGPLv3.
  > "Redis 8 in Redis Open Source and later versions are available under our tri-license, allowing us to be both source-available and open source software."
  https://redis.io/legal/licenses/
- Valkey was launched by the Linux Foundation after the 2024 license change (paraphrase). https://www.linuxfoundation.org/press/linux-foundation-launches-open-source-valkey-community
- Durability default: AOF `everysec` can lose about one second.
  > "appendfsync everysec: fsync every second. Fast enough (since version 2.4 likely to be as fast as snapshotting), and you may lose 1 second of data if there is a disaster."
  https://redis.io/docs/latest/operate/oss_and_stack/management/persistence/

## 1.10 H3 cell sizes (ride-hailing)

| Resolution | Average cell area | Total cells |
|---|---|---|
| 5 | 252.90 km2 | 2,016,842 |
| 7 | 5.161 km2 | 98,825,162 |
| 8 | 0.737 km2 | 691,776,122 |
| 9 | 0.105 km2 | 4,842,432,842 |
| 10 | 0.015 km2 | 33,897,029,882 |

https://h3geo.org/docs/core-library/restable/ (checked)

## 1.11 Scale figures for estimation exercises

| Figure | What it is | Source, date |
|---|---|---|
| 300K timeline reads/s vs ~6,000 writes/s; 150M active users; 400M tweets/day | Twitter | High Scalability summary of a Twitter talk, 2013. Secondary source |
| ~500M posts/day; pipeline 5 billion runs/day, <1.5 s average, 220 CPU-seconds each | X For You timeline | X engineering, 2023-03-31 |
| >2 billion people, >1,000 candidate posts per user per day | Facebook News Feed ranking | Meta, 2021-01-26 |
| 120M messages/day; later trillions stored | Discord | 2017-01-13; 2023-03-06 |
| 1.4 billion jobs/day, peak 33,000/s | Slack job queue | 2017-12-06 |
| close to 1 trillion items/day | Meta FOQS | 2021-02-22 |
| 9,000 async tasks scheduled/s | Dropbox ATF | 2020-11-11 |
| $5.1M sales per minute at peak | Shopify merchants, Black Friday 2025 | 2026-05-12 |
| 5 billion ledger events/day; 300M transactions / $18.6B over BFCM 2023 [year inferred from the Feb 2024 date] | Stripe | 2024-02-16 |
| 500,000 queries/s, 10,000 ad clicks/s, 2 KB per log entry = 86.4 TB/day | **hypothetical** exercise numbers | Google SRE Workbook ch. 12 |

---

# Part 2. Syntax signatures (checked against current official docs, 2026-12-25)

Code marked *composed* is mine, assembled from documented syntax and not executed. Test before printing.

## 2.1 Redis (docs at 8.x) and Valkey

| Command | Signature | Notes |
|---|---|---|
| EVAL | `EVAL script numkeys [key [key ...]] [arg [arg ...]]` | Pass every key through `KEYS`; required for cluster correctness |
| SET (Redis) | `SET key value [NX \| XX \| IFEQ v \| IFNE v \| IFDEQ digest \| IFDNE digest] [GET] [EX s \| PX ms \| EXAT ts \| PXAT ms-ts \| KEEPTTL]` | `IFEQ`/`IFNE`/`IFDEQ`/`IFDNE` since 8.4.0 |
| SET (Valkey) | `SET key value [NX \| XX \| IFEQ v \| IFNE v] [GET] [EX s \| PX ms \| EXAT ts \| PXAT ms-ts \| KEEPTTL]` | no `IFDEQ`/`IFDNE` |
| Compare-and-delete | Redis 8.4+: `DELEX key IFEQ value`; Valkey: `DELIFEQ key value` | **not portable between the two**; Lua works on both |
| ZADD | `ZADD key [NX \| XX] [GT \| LT] [CH] [INCR] score member [score member ...]` | O(log N) per item |
| ZREVRANK | `ZREVRANK key member [WITHSCORE]` | O(log N); 0-based |
| ZRANGE | `ZRANGE key start stop [BYSCORE \| BYLEX] [REV] [LIMIT offset count] [WITHSCORES]` | O(log N + M) |
| GEOSEARCH | `GEOSEARCH key <FROMMEMBER member \| FROMLONLAT lon lat> <BYRADIUS r <M\|KM\|FT\|MI> \| BYBOX w h <M\|KM\|FT\|MI>> [ASC \| DESC] [COUNT n [ANY]] [WITHCOORD] [WITHDIST] [WITHHASH]` | since 6.2; replaces deprecated GEORADIUS. **Longitude first** |

Lock acquire and release, as documented:
```
SET resource_name my_random_value NX PX 30000
DELEX key IFEQ my_random_value          # Redis 8.4+
```
```lua
if redis.call("get",KEYS[1]) == ARGV[1] then
    return redis.call("del",KEYS[1])
else
    return 0
end
```
https://redis.io/docs/latest/develop/clients/patterns/distributed-locks/ . The same page now says:
> "You should implement fencing tokens. This is especially important for processes that can take significant time and applies to any distributed locking system."

Fixed-window limiter, atomic (*composed*, after the INCR page's Lua pattern):
```lua
local n = redis.call("INCR", KEYS[1])
if n == 1 then redis.call("EXPIRE", KEYS[1], ARGV[1]) end
return n
```
Why Lua, from the INCR page:
> "If for some reason the client performs the INCR command but does not perform the EXPIRE the key will be leaked until we'll see the same IP address again."
https://redis.io/docs/latest/commands/incr/

Leaderboard tie-breaking: equal scores sort lexicographically by member.
> "When multiple elements have the same score, they are ordered lexicographically"
https://redis.io/docs/latest/commands/zadd/ . Top-K sketch in Redis uses HeavyKeeper: https://redis.io/docs/latest/develop/data-types/probabilistic/top-k/

Other pages: commands/eval, commands/set, commands/geosearch, commands/zrevrank, commands/zrange on redis.io/docs/latest; https://valkey.io/commands/set/ , https://valkey.io/commands/delifeq/

## 2.2 PostgreSQL (docs "current" = 19)

Locking clause:
```
FOR { UPDATE | NO KEY UPDATE | SHARE | KEY SHARE } [ OF from_reference [, ...] ] [ NOWAIT | SKIP LOCKED ]
```
> "Skipping locked rows provides an inconsistent view of the data, so this is not suitable for general purpose work, but can be used to avoid lock contention with multiple consumers accessing a queue-like table."
https://www.postgresql.org/docs/current/sql-select.html

Queue claim (*composed*):
```sql
UPDATE jobs SET state = 'running', lease_until = now() + interval '30 seconds'
WHERE id IN (
  SELECT id FROM jobs
  WHERE state = 'ready' AND run_at <= now()
  ORDER BY run_at
  LIMIT 10
  FOR UPDATE SKIP LOCKED
)
RETURNING *;
```

Upsert:
```
INSERT INTO t (...) VALUES (...)
ON CONFLICT [ conflict_target ] { DO NOTHING | DO UPDATE SET ... [ WHERE ... ] | DO SELECT [ FOR UPDATE | ... ] [ WHERE ... ] }
[ RETURNING ... ]
```
> "ON CONFLICT DO UPDATE guarantees an atomic INSERT or UPDATE outcome; provided there is no independent error, one of those two outcomes is guaranteed, even under high concurrency."
> "ON CONFLICT DO SELECT similarly allows an atomic INSERT or SELECT outcome. This is also known as idempotent insert or get or create. For ON CONFLICT DO SELECT, a RETURNING clause must be provided."
- `DO SELECT` is **PG 19 only** (release notes: "Add support for INSERT ... ON CONFLICT DO SELECT ... RETURNING"). On PG 18 and older, `DO NOTHING RETURNING` returns no row on conflict, so a second `SELECT` is needed.
- `DO UPDATE` and `DO SELECT` need a `conflict_target`; it is optional for `DO NOTHING`.
https://www.postgresql.org/docs/current/sql-insert.html , https://www.postgresql.org/docs/19/release-19.html

Exclusion constraint, verbatim from the docs:
```sql
CREATE EXTENSION btree_gist;
CREATE TABLE room_reservation (
    room text,
    during tsrange,
    EXCLUDE USING GIST (room WITH =, during WITH &&)
);
```
A partial form is allowed: `EXCLUDE [ USING index_method ] ( exclude_element WITH operator [, ... ] ) index_parameters [ WHERE ( predicate ) ]`. The predicate must be immutable, so `WHERE (expires_at > now())` will not work for holds; use a status column [my knowledge, not re-checked here].
Temporal key alternative: `UNIQUE (id, valid_at WITHOUT OVERLAPS)`, which the docs say behaves like `EXCLUDE USING GIST (id WITH =, valid_at WITH &&)`.
https://www.postgresql.org/docs/current/rangetypes.html , https://www.postgresql.org/docs/current/sql-createtable.html

Retry on SQLSTATE `40001` (serialization_failure) and, where sensible, `40P01` (deadlock_detected). https://www.postgresql.org/docs/current/mvcc-serialization-failure-handling.html

## 2.3 S3 multipart upload

| Step | HTTP | Returns / needs |
|---|---|---|
| CreateMultipartUpload | `POST /{Key+}?uploads` | `UploadId` |
| UploadPart | `PUT /Key+?partNumber=PartNumber&uploadId=UploadId` | `ETag` header per part; parts in parallel, any order |
| CompleteMultipartUpload | `POST /Key+?uploadId=UploadId` with `<Part><ETag/><PartNumber/></Part>` list | supports `If-None-Match` |
| AbortMultipartUpload | `DELETE /Key+?uploadId=UploadId` | 204 |

- ListParts tells a resuming client what is already stored. Unfinished uploads keep costing storage; add an abort-incomplete lifecycle rule: https://docs.aws.amazon.com/AmazonS3/latest/userguide/mpu-abort-incomplete-mpu-lifecycle-config.html
- `If-None-Match: *` prevents overwrite, `If-Match: <etag>` gives compare-and-swap. https://docs.aws.amazon.com/AmazonS3/latest/userguide/conditional-writes.html
  > "The If-None-Match header prevents overwrites of existing data by validating that there's not an object with the same key name already in your bucket."
- Sources: https://docs.aws.amazon.com/AmazonS3/latest/API/API_CreateMultipartUpload.html , API_UploadPart.html, API_CompleteMultipartUpload.html, API_AbortMultipartUpload.html

Other resumable protocols:
- YouTube resumable upload: status probe is an empty PUT with `Content-Range: bytes */CONTENT_LENGTH`; reply is **308 (Resume Incomplete)** with a `Range` header. Note the clash with RFC 9110's 308 Permanent Redirect. https://developers.google.com/youtube/v3/guides/using_resumable_upload_protocol
- tus 1.0: `HEAD` returns `Upload-Offset`, then `PATCH` with `Upload-Offset`. https://tus.io/protocols/resumable-upload
- IETF `draft-ietf-httpbis-resumable-upload`: still a draft, last revision 2026-11-22; defines status 104. https://datatracker.ietf.org/doc/draft-ietf-httpbis-resumable-upload/

## 2.4 Kafka 4.4 client settings

| Setting | Default / rule |
|---|---|
| `enable.idempotence` | `true` by default if no conflicting config; needs `acks=all`, `retries>0`, `max.in.flight.requests.per.connection<=5` |
| `transactional.id` | unset; setting it implies idempotence. Needs a cluster of at least 3 brokers by default |
| `isolation.level` (consumer) | `read_uncommitted` by default; set `read_committed` |
| `enable.auto.commit` (consumer) | must be `false` for read-process-write transactions |
| `delivery.timeout.ms` | upper bound for `send()` outcome; >= `request.timeout.ms` + `linger.ms` |
| `group.protocol` (consumer) | `classic` by default; `consumer` is the new protocol |

> "Note that enabling idempotence requires max.in.flight.requests.per.connection to be less than or equal to 5 (with message ordering preserved for any allowable value), retries to be greater than 0, and acks must be 'all'."
https://kafka.apache.org/44/configuration/producer-configs/ , https://kafka.apache.org/44/configuration/consumer-configs/

Transaction call order (Java): `initTransactions()` once, then per batch `beginTransaction()`, `send(...)`, `sendOffsetsToTransaction(offsets, consumer.groupMetadata())`, `commitTransaction()` or `abortTransaction()`. Signature: `sendOffsetsToTransaction(Map<TopicPartition, OffsetAndMetadata> offsets, ConsumerGroupMetadata groupMetadata)`.

## 2.5 HTTP status codes and headers

| Item | Spec text to rely on | Section |
|---|---|---|
| 202 | "accepted for processing, but the processing has not been completed"; response ought to point to a status monitor | RFC 9110 15.3.3 |
| 301 | permanent; UA **may** change POST to GET; heuristically cacheable | 15.4.2 |
| 302 | temporary; UA **may** change POST to GET; client keeps using the original URI | 15.4.3 |
| 307 | temporary; method MUST NOT change | 15.4.8 |
| 308 | permanent; method preserved; heuristically cacheable | 15.4.9 |
| 409 | conflict with current resource state; user might resolve and resubmit | 15.5.10 |
| 412 | a request precondition (`If-Match` etc.) evaluated to false | 15.5.13 |
| 429 | too many requests; MAY include `Retry-After`; MUST NOT be stored by a cache | RFC 6585 section 4 |
| `Retry-After` | `HTTP-date / delay-seconds` | RFC 9110 10.2.3 |

> "The 202 response is intentionally noncommittal."
> "A 301 response is heuristically cacheable; i.e., unless otherwise indicated by the method definition or explicit cache controls"
> "MUST NOT change the request method if it performs an automatic redirection to that URI."
> "Responses with the 429 status code MUST NOT be stored by a cache."
> "A client SHOULD NOT automatically retry a request with a non- idempotent method unless it has some means to know that the request semantics are actually idempotent"
https://www.rfc-editor.org/rfc/rfc9110 (June 2022), https://www.rfc-editor.org/rfc/rfc6585 (April 2012)

URL-shortener observation: on 2026-12-25 `curl -I https://bit.ly/3` returned `301` with `cache-control: private, max-age=90`. A 301 plus a short private max-age is a real middle ground between "301 kills analytics" and "302 costs every hit". One link, one request; describe as an observation, not Bitly policy.

## 2.6 IETF drafts (status 2026-12-25)

**Idempotency-Key**: `draft-ietf-httpapi-idempotency-key-header-09`, last updated 2026-11-21, expires 25 May 2027, active WG document, intended Standards Track. Not an RFC. https://datatracker.ietf.org/doc/draft-ietf-httpapi-idempotency-key-header/
- Missing key where required: 400. Same key, different payload: 422. Same key while the first is still running: 409 (SHOULD in each case).
> "If the request is retried, while the original request is still being processed, the resource SHOULD reply with an HTTP 409 status code with body containing problem description."
> "If there is an attempt to reuse an idempotency key with a different request payload, the resource SHOULD reply with an HTTP 422 status code"

**RateLimit fields**: `draft-ietf-httpapi-ratelimit-headers-12`, last updated 2026-11-20, expires 24 May 2027. Not an RFC. Fields are now `RateLimit-Policy` and `RateLimit` as structured lists (plus `RateLimit-Partition`), **not** the older `RateLimit-Limit` / `-Remaining` / `-Reset` trio. https://datatracker.ietf.org/doc/draft-ietf-httpapi-ratelimit-headers/
```
RateLimit-Policy: burst;q=100;w=60,"daily";q=1000;w=86400
```
Internet-Drafts say of themselves that it is inappropriate to cite them other than as "work in progress"; the book should name draft number and date.

---

# Part 3. How the interview is structured and evaluated

**Bottom line:** I found one employer page with real detail (Amazon). Everything on time split and level differences comes from ex-interviewers who now sell preparation. No source shows a company rubric. Say "commonly described as", and attribute.

## Source 1: Amazon, SDE II interview prep (official, hiring side)
- https://www.amazon.jobs/content/en/how-we-hire/sde-ii-interview-prep (redirects to atoz.amazon; checked 2026-12-25; undated)
- Reliability: high for process, thin on criteria
- Online assessment includes "20 minutes of Systems Design scenarios". The loop is four 55-minute interviews.
> "At Amazon, designing software systems is unique due to our size and speed of change. Expect at least one question on software systems design."
> "Your interviewer will ask questions related to your design, and you should ask questions to complete and validate your design."

## Source 2: Evan King, Hello Interview, expectations at each level
- https://www.hellointerview.com/blog/the-system-design-interview-what-is-expected-at-each-level ; undated on page. Author: co-founder of Hello Interview, former Meta staff engineer; says he ran well over a hundred interviews there. Commercial prep site.
- Three axes: breadth, depth, proactiveness.

| | Mid | Senior | Staff+ |
|---|---|---|---|
| Breadth | tested, fundamentals probed | assumed unless you reveal a gap | assumed |
| Depth | limited, "academic lens" acceptable | go deep in around 2 places, from experience | several areas, may teach the interviewer |
| Who drives | candidate early, interviewer later | candidate mostly | candidate almost throughout |

> "I want to see you go deep in around 2 places, demonstrating this practical experience."
> "At this level, candidates should guide the early parts of the interview, focusing on gathering requirements, designing APIs, outlining schemas, and developing a high-level design."
> "They are expected to lead almost the entire interview, demonstrating a deep understanding of the system's complexities and navigating through them with expertise."

## Source 3: Hello Interview, Delivery Framework
- https://www.hellointerview.com/learn/system-design/in-a-hurry/delivery ; published 2024-07-07. This is the closest published match to the book's own structure.
- Split: requirements ~5 min, core entities ~2, API ~5, optional data flow ~5, high-level design ~10-15, deep dives ~10. Sum 32-42 minutes, i.e. a 45-minute slot minus introductions [my sum].
> "The easiest way to sabotage your chances of getting an offer in your system design interview is to fail to deliver a working system. This is the most common reason that mid-level candidates fail these interviews"
> "The degree to which you're proactive in leading deep dives is a function of your seniority."
> "it's your job to identify and prioritize the top 3"

## Source 4: Swizec Teller, "Why system design is my favorite interview"
- https://swizec.com/blog/why-system-design-is-my-favorite-interview/ ; 2024-12-18. Individual interviewer, "over 100 of these interviews".
> "If a candidate never says "I don't know" in a system design interview that's a yellow flag."
> "Does the candidate look at your scale numbers and design an appropriate system? Or do they rush to building the biggest baddest system they've read about online?"

## Source 5: interviewing.io, "A Senior Engineer's Guide to the System Design Interview"
- https://interviewing.io/guides/system-design-interview ; 2022-09-27. Commercial, written with ex-FAANG interviewers.
> "In junior system design interviews, the interviewer expects to drive the interview, but as you reach senior levels the expectation shifts to the interviewee."

## Source 6: Gergely Orosz, Pragmatic Engineer
- https://blog.pragmaticengineer.com/preparing-for-the-systems-design-and-coding-interviews/ ; 2021-03-03. Former Uber engineering manager.
> "Expectations are very different for an "entry-level" senior position than it is for staff or above positions."

## Source 7: Fahim ul Haq, HackerNoon, on Meta system design interviews
- https://hackernoon.com/lite/i-led-dozens-of-meta-system-design-interviews-heres-the-right-way-to-prep ; 2024-08-05. Author runs Educative (prep vendor).
> "Your interview will be approximately 45 minutes long, with 5 minutes for introductions. You should budget no more than 30 minutes for the design process so you can have enough time for discussion at the end."

**Conflict to note:** Source 3 gives requirements-to-deep-dive about 32-42 minutes; Source 7 caps design at 30. Swizec and interviewing.io talk of an hour. The book should present one split as *its* split.

## Source 8: Google SRE Workbook, ch. 12 "Introducing Non-Abstract Large System Design"
- https://sre.google/workbook/non-abstract-design/ (2018). Not interview advice, but the best primary model for "estimate, then iterate". It designs an ad click-through-rate system, so it doubles as the ad-aggregation chapter's source.
- Questions: Is it possible? Can we do better? Is it feasible? Is it resilient?
- Worked arithmetic: (5 x 10^5 queries/s) x (8.64 x 10^4 s/day) x (2 x 10^3 bytes) = 86.4 TB/day; 2,500 HDDs at 200 IOPS if one write per log entry; batches fail because a query and its click can land in different batches.
> "If a logged query is in batch 1, and its click is in batch 2, the click and query will never be joined."

---

# Part 4. Primary material per design

Each entry: source, date, what the architecture does, quotes, where it helps. Reliability is high (first-hand engineering blog or official doc) unless noted.

## 4.1 URL shortener (thinnest topic)
**D1. Twitter, "Announcing Snowflake"**, 2010 (year from URL). https://blog.twitter.com/engineering/en_us/a/2010/announcing-snowflake (read via web.archive.org)
- Uncoordinated 64-bit IDs. Rejected MySQL ticket servers, UUIDs (128 bits) and ZooKeeper sequential nodes.
> "To generate the roughly-sorted 64 bit ids in an uncoordinated manner, we settled on a composition of: timestamp, worker number and sequence number."

**D2. Discord API reference, Snowflakes**, checked. https://docs.discord.com/developers/reference
- Bit layout: 42-bit ms timestamp, 5-bit worker, 5-bit process, 12-bit increment. IDs double as pagination cursors (`before`/`after`). IDs are serialised to JSON as strings.

Use for: ID generation, enumeration risk. Redirect semantics are in 2.5. No first-party post on a real shortener's scale was found.

## 4.2 Rate limiter
**D3. Stripe, "Scaling your API with rate limiters"**, 2017-03-30. https://stripe.com/blog/rate-limiters
- Four layers: request-rate limiter, concurrent-request limiter, fleet-usage load shedder, worker-utilisation load shedder. Monthly rejections at the time: millions / 12,000 / very small fraction / 100.
> "We use the token bucket algorithm to do rate limiting."
> "A load shedder makes its decisions based on the whole state of the system rather than the user who is making the request."

**D4. Cloudflare, "How we built rate limiting capable of scaling to millions of domains"**, 2017-06-07. https://blog.cloudflare.com/counting-things-a-lot-of-different-things/
- Approximate sliding window from two counters, per-PoP counting in memcached rather than a global counter.
- Worked example: limit 50/min, 42 in the previous minute, 18 so far at 15 s: `42 * ((60-15)/60) + 18 = 49.5`.
- Accuracy over 400 million requests from 270,000 sources: 0.003% wrongly allowed or limited; 6% average difference between real and approximate rate.
> "0.003% of requests have been wrongly allowed or rate limited"

**D5. Figma, "An alternative approach to rate limiting"**, 2017-04-12. https://www.figma.com/blog/an-alternative-approach-to-rate-limiting/
- Compares token bucket, fixed window and sliding log on Redis for accuracy and memory; settles on sliding window counters.
> "In a distributed environment, the “read-and-then-write” behavior creates a race condition, which means the rate limiter can at times be too lenient."

## 4.3 News feed
**D6. X, "Twitter's Recommendation Algorithm"**, 2023-03-31. https://blog.x.com/engineering/en_us/topics/open-source/2023/twitter-recommendation-algorithm (read via web.archive.org)
- Candidate sourcing (~1,500 from hundreds of millions), ranking, heuristics and filters. 50% in-network, 50% out-of-network on average.
> "We recently stopped using Fanout Service, a 12-year old service that was previously used to provide In-Network Tweets from a cache of Tweets for each user."
- This matters: the textbook "Twitter does push fan-out" is history as of 2023. Teach fan-out as a trade-off, not as Twitter's current design.

**D7. High Scalability, "The Architecture Twitter Uses to Deal with 150M Active Users..."**, 2013. **Secondary** (summary of a talk by Raffi Krikorian). https://highscalability.com/the-architecture-twitter-uses-to-deal-with-150m-active-users/
> "Your home timeline sits in a Redis cluster and has a maximum of 800 entries."
> "Twitter is changing from doing all the work on writes to doing more work on reads for high value users."
- 20K followers means 20K inserts (each replicated 3x); up to 5 minutes for a post to reach 31 million followers.

**D8. Meta, "How machine learning powers Facebook's News Feed ranking algorithm"**, 2021-01-26. https://engineering.fb.com/2021/01/26/core-infra/news-feed-ranking/
- Read-time aggregation: web tier, then feed aggregator, then feed leaf databases; multi-pass scoring.

**D9. Meta, "TAO: The power of the graph"**, 2013-06-25. https://engineering.fb.com/2013/06/25/core-infra/tao-the-power-of-the-graph/
- Write-through graph cache over sharded MySQL; follower and leader tiers; single primary region per shard.
> "We chose eventual consistency as the default consistency model for TAO."

**D10. Meta, "Cache made consistent"**, 2022-06-08. https://engineering.fb.com/2022/06/08/core-infra/cache-made-consistent/
- The fill/invalidate race: the fill reads x=42, the DB moves to 43, the invalidation arrives first, the stale fill arrives last. Versions help until the entry is evicted. TAO consistency went from six nines to ten nines.
> "Now we have “x=43” in the database and “x=42” in the cache indefinitely."

## 4.4 Chat / messaging
**D11. Discord, "How Discord Stores Billions of Messages"**, 2017-01-13. https://discord.com/blog/how-discord-stores-billions-of-messages
- Cassandra primary key `((channel_id, bucket), message_id)`; ~10-day buckets to stay under 100 MB per partition; Snowflake as clustering key.
- Tombstones: a channel with 1 live message and millions of deletes took 20 s to load. Writing nulls also creates tombstones (16 columns, 4 set on average).
> "We looked at the largest channels on Discord and determined if we stored about 10 days of messages within a bucket that we could comfortably stay under 100MB."

**D12. Discord, "How Discord Stores Trillions of Messages"**, 2023-03-06. https://discord.com/blog/how-discord-stores-trillions-of-messages
- Rust data services with request coalescing, routed by consistent hash on channel ID; migration to ScyllaDB at up to 3.2M messages/s. 177 Cassandra nodes to 72 ScyllaDB nodes. Historical fetch p99 from 40-125 ms to 15 ms; insert p99 from 5-70 ms to 5 ms.
> "If multiple users are requesting the same row at the same time, we’ll only query the database once."

**D13. Discord, "Maxjourney"**, 2023-10-25. https://discord.com/blog/maxjourney-pushing-discords-limits-with-a-million-plus-online-users-in-a-single-server
- One guild with over 1M online. Quadratic fan-out; relays split sessions; passive sessions receive less.
> "If a server has 1000 people online, and they all were to say “I love jello” once, that’s 1 million notifications."

**D14. Slack, "Real-time Messaging"**, 2023-04-11. https://slack.engineering/real-time-messaging/
- Channel Servers (stateful, consistent hashing by channel), Gateway Servers (WebSockets, multi-region), Admin and Presence Servers. ~16M channels per host at peak; global delivery in 500 ms; replacement of a failed Channel Server in under 20 s. Typing indicators bypass the database.
> "At peak times, about 16 million channels are served per host."

**D15. Netflix, "Pushy to the Limit"**, 2024-09-10. See 1.8. Use for connection registry, autoscaling on connection count, reconnect storms.

## 4.5 Ticket booking / seat reservation
**D16. Shopify, "We replaced Redis with MySQL for inventory reservations—and it scaled"**, 2026-05-12. https://shopify.engineering/scaling-inventory-reservations . **Best source for this chapter.**
- Moved holds from Redis (`DECR`/`INCR`) to MySQL because the hold and the ledger could not be updated atomically across two systems.
- One row per sellable unit plus `SKIP LOCKED`; pool capped at 1,000 rows per item/location and replenished under a lock.
- Lessons: composite primary key halves row locks (2 to 1); READ COMMITTED avoids gap locks; fixed lock order removes deadlocks; the real ceiling was connection hold time, not CPU.
> "Instead of one row per item with a quantity column, we use one row per sellable unit."
> "Those locks blocked the replenishment transaction from inserting new rows and could lead to deadlocks."
> "The claim step (payment processed, permanently deduct inventory) required updating MySQL and cleaning up Redis, and those two operations couldn't be wrapped in a single atomic step."
- Caveat: fungible inventory. For a *specific* seat, `SKIP LOCKED` does not apply; use a conditional update or unique/exclusion constraint on the seat [my reasoning].

**D17. Cloudflare, "Building Waiting Room on Workers and Durable Objects"**, 2021-06-16. https://blog.cloudflare.com/building-waiting-room-on-workers-and-durable-objects/
- Admission control before the sale: global slot budget divided among data centres by recent traffic ratio, so late information limits the overshoot.

**D18. Martin Kleppmann, "How to do distributed locking"**, 2016-02-08 (date from URL). https://martin.kleppmann.com/2016/02/08/how-to-do-distributed-locking.html
> "In this context, a fencing token is simply a number that increases (e.g. incremented by the lock service) every time a client acquires the lock."

## 4.6 Payment system / ledger
**D19. Stripe API docs, Idempotent requests**, checked. https://docs.stripe.com/api/idempotent_requests
- API v1: saves first status and body, **including 500s**; keys up to 255 characters; removed after at least 24 h; parameter mismatch is an error. API v2 differs: it re-executes failed work and returns an updated response.
> "For API v1, Stripe saves the status code and body of the first request made with a given idempotency key after endpoint execution begins. Retries with the same key return the saved response, including 500 errors."

**D20. Stripe, "Designing robust and predictable APIs with idempotency"**, 2017-02-22. https://stripe.com/blog/idempotency (backoff, jitter, thundering herd)

**D21. Brandur Leach, "Implementing Stripe-like Idempotency Keys in Postgres"**, 2017-10-27. https://brandur.org/idempotency-keys
> "An atomic phase is a set of local state mutations that occur in transactions between foreign state mutations."
> "once we make our first foreign state mutation, we’re committed one way or another"

**D22. Airbnb, "Avoiding Double Payments in a Distributed Payments System"**, 2019-05-27. https://medium.com/airbnb-engineering/avoiding-double-payments-in-a-distributed-payments-system-2981f6b070bb (read via web.archive.org)
- "Orpheus" library: Pre-RPC, RPC, Post-RPC phases; no network calls allowed inside the Pre-RPC and Post-RPC phases; row-level lock on the key grants a lease with expiry; reads go to the primary only.
> "A good rule of thumb is to have a higher lease expiration than the RPC timeout."

**D23. Stripe, "Ledger: Stripe's system for tracking and validating money movement"**, 2024-02-16. https://stripe.dev/blog/ledger-stripe-system-for-tracking-and-validating-money-movement
- Immutable double-entry log; clearing accounts must return to zero. 5 billion events/day; 99.99% of dollar volume ingested and verified within four days.
> "Transactions previously published into Ledger cannot be deleted or modified, and we can always reconstruct past state by processing all events up to that point."

**D24. Uber, "How LedgerStore Supports Trillions of Indexes"**, 2024-04-04. https://www.uber.com/blog/how-ledgerstore-supports-trillions-of-indexes/ (read via web.archive.org)
- Two-phase index intents for strongly consistent indexes on authorisation holds; eventually consistent indexes for payment history.
> "A consequence of this is that a duplicate charge could be made on the user’s credit card while the original hold remains on the credit card."
- Companion: "Migrating Uber's Ledger Data from DynamoDB to LedgerStore", 2024-04-11. https://www.uber.com/blog/migrating-from-dynamodb-to-ledgerstore/

**D25. Shopify, "10 Tips for Building Resilient Payment Systems"**, 2022-07-28. https://shopify.engineering/building-resilient-payment-systems
- Low timeouts (1 s open, 5 s read/write as a starting point), circuit breakers, Little's Law, ULIDs as idempotency keys for B-tree locality, reconciliation of records and of aggregates against financial partners.
> "With reconciliation we make sure that our records are consistent with those of our financial partners."

**D26. AWS Builders' Library, "Making retries safe with idempotent APIs"**, undated in the fetched page. https://aws.amazon.com/builders-library/making-retries-safe-with-idempotent-APIs/
- Caller-provided request ID (`ClientToken`); semantically equivalent responses; same ID with different parameters is rejected.
> "At Amazon, our preferred approach is to incorporate a unique caller-provided client request identifier into our API contract."

## 4.7 Ride-hailing / proximity
**D27. Uber, "H3: Uber's Hexagonal Hierarchical Spatial Index"**, 2018-06-27. https://www.uber.com/blog/h3/ (read via web.archive.org)
> "hexagons have only one distance between a hexagon centerpoint and its neighbors’, compared to two distances for squares or three distances for triangles."

**D28. Uber, "Uber's Fulfillment Platform: Ground-up Re-architecture to Accelerate Uber's Go/Get Strategy"**, 2021-07-27. https://www.uber.com/blog/fulfillment-platform-rearchitecture/ (read via web.archive.org)
- Old: Ringpop consistent-hash ownership, Cassandra + Redis, sagas; split-brain during deploys and failovers could overwrite writes. New: Google Cloud Spanner with transactions across trip and supply entities. More than a million concurrent users.
> "The entire architecture was built on the premise that we should trade off consistency for availability and latency, so consistency was only achieved via a best-effort mechanism."
- Use for: location updates are lossy and high volume, but the *match* (driver accepts one trip) needs a transaction.

## 4.8 File / video storage
**D29. Dropbox, "Streaming File Synchronization"**, 2014-07-10. https://dropbox.tech/infrastructure/streaming-file-synchronization
- 4 MB blocks, SHA-256 blocklist, commit returns "need blocks", upload missing blocks, commit again.
> "Every file in Dropbox is partitioned into 4MB blocks, with the final block potentially being smaller."

**D30. Dropbox, "Inside the Magic Pocket"**, 2016-05-06. https://dropbox.tech/infrastructure/inside-the-magic-pocket
> "Magic Pocket is an immutable block storage system."

**D31. Netflix, "Rebuilding Netflix Video Processing Pipeline with Microservices"**, 2024-01-10. https://netflixtechblog.com/rebuilding-netflix-video-processing-pipeline-with-microservices-4e5e6310e359 (read via web.archive.org)
> "We moved from centralized linear encoding to distributed chunk-based encoding. This architecture shift greatly reduced the processing latency and increased system resiliency."

**D32. YouTube, "Reimagining video infrastructure to empower YouTube"**, 2021. https://blog.youtube/inside-youtube/new-era-video-infrastructure/ (custom transcoding chips, 20-33x compute efficiency vs. their previous CPU-based system [baseline paraphrased])

Protocol: HLS is RFC 8216 (2017). CloudFront signed URLs: https://docs.aws.amazon.com/AmazonCloudFront/latest/DeveloperGuide/private-content-signed-urls.html . Multipart in 2.3.

## 4.9 Notifications / job scheduler
**D33. Slack, "Scaling Slack's Job Queue"**, 2017-12-06. https://slack.engineering/scaling-slacks-job-queue/
- Kafka placed in front of Redis so enqueue survives a consumer slowdown. Original failure: Redis was full, and dequeue also needed free memory.
> "because dequeuing also requires having enough memory to move the job into a processing list"

**D34. Dropbox, "How we designed Dropbox ATF: an async task framework"**, 2020-11-11. https://dropbox.tech/infrastructure/asynchronous-task-scheduling-at-dropbox
- Task store polled by due time, then SQS, then workers. At-least-once; at most one concurrent execution; 95% of tasks start within five seconds of schedule; per-state timeouts re-enqueue lost tasks.
> "95% of tasks begin execution within five seconds from their scheduled execution time."

**D35. Meta, "FOQS: Scaling a distributed priority queue"**, 2021-02-22. https://engineering.fb.com/2021/02/22/production-engineering/foqs-scaling-a-distributed-priority-queue/
- Sharded MySQL; `deliver_after`, lease, ack/nack; prefetch buffer proportional to per-topic demand.

**D36. Google SRE Book, ch. 24 "Distributed Periodic Scheduling with Cron"**, 2016. https://sre.google/sre-book/distributed-periodic-scheduling/
> "In general, we favor skipping launches rather than risking double launches, as much as the infrastructure allows. This is because recovering from a skipped launch is more tenable than recovering from a double launch."
- Also: Paxos-replicated launch start and end; hash-spread minute (`?` in crontab) against midnight herds.

**D37. AWS Builders' Library, "Avoiding insurmountable queue backlogs"**, 2019-12-05. https://aws.amazon.com/builders-library/avoiding-insurmountable-queue-backlogs/
> "a queue-based system has two modes of operation, or bimodal behavior."

## 4.10 Search typeahead
**D38. Facebook, "The Life of a Typeahead Query"**, 2010-05-17. https://engineering.fb.com/2010/05/17/web/the-life-of-a-typeahead-query/
- Preload first-degree connections into the browser; aggregator fans out to leaf services; privacy check at the web tier; cached results reused for longer prefixes; dark launch by sending a query per keystroke. Built for 400 million users. Old but the only first-hand source found.
> "Aggregators themselves are stateless and have no index of their own."

## 4.11 Ad-click / metrics aggregation
**D39. Uber, "Real-Time Exactly-Once Ad Event Processing with Apache Flink, Kafka, and Pinot"**, 2021-09-23. https://www.uber.com/blog/real-time-exactly-once-ad-event-processing/ (read via web.archive.org)
- One-minute tumbling windows, checkpoint every 2 minutes, Kafka two-phase commit, record UUIDs, Pinot upsert and Hive dedup downstream.
> "The identifiers are used for idempotency and deduplication purposes in the downstream consumers."
> "Double counting clicks, results in overcharging advertisers and overreporting the success of ads."
- Lesson: even with exactly-once enabled end to end, they still carry idempotency IDs. Freshness is bounded by the checkpoint interval.

**D40. Apache Flink docs** (stable, checked). https://nightlies.apache.org/flink/flink-docs-stable/docs/concepts/time/ , https://nightlies.apache.org/flink/flink-docs-stable/docs/dev/datastream/operators/windows/
> "A Watermark(t) declares that event time has reached time t in that stream"
> "By default, late elements are dropped when the watermark is past the end of the window."
> "Allowed lateness specifies by how much time elements can be late before they are dropped, and its default value is 0."
- Signatures: `.window(TumblingEventTimeWindows.of(Duration.ofSeconds(5)))`, `.allowedLateness(...)`, `.sideOutputLateData(tag)`.

**D41. Netflix, "Netflix's Distributed Counter Abstraction"**, 2024-11-21. https://netflixtechblog.com/netflixs-distributed-counter-abstraction-8d0c45eb66b2 (read via web.archive.org)
- Best-effort (cache increments) vs eventually consistent (event log plus rollups) vs experimental accurate counters; idempotency token on `AddCount`.
> "Additionally, idempotency is not natively supported, making it unsafe to retry or hedge requests."

SRE Workbook ch. 12 (Part 3, Source 8) is the estimation companion.

## 4.12 Web crawler
**D42. RFC 9309, Robots Exclusion Protocol**, September 2022. https://www.rfc-editor.org/rfc/rfc9309
- Longest (most specific) match wins; parse limit at least 500 KiB; cache no longer than 24 h unless unreachable; unreachable (5xx) means assume complete disallow. `Crawl-delay` is not in the RFC [from memory].
> "These rules are not a form of access authorization."

**D43. Google, crawl budget docs**, checked. https://developers.google.com/crawling/docs/crawl-budget
> "or responds with server errors (5xx HTTP status codes) or rate-limiting signals (such as HTTP 429), the limit goes down and Google crawls less."
- Per-host politeness as a feedback loop: parallel connections x duration, starting from a conservative default.

## 4.13 Leaderboard / top-K
Redis sorted sets (signatures in 2.1) and Redis Top-K (HeavyKeeper). D41 for counting. No first-hand company post was collected.

## 4.14 Key-value store and sharding
**D44. Apache Cassandra docs, Dynamo architecture**, checked. https://cassandra.apache.org/doc/latest/cassandra/architecture/dynamo.html
- Consistent hashing with vnodes; `W + R > RF`; last-write-wins depends on clocks.
> "Updates resolve according to the conflict resolution rule of last write wins."

**D45. DynamoDB, USENIX ATC 2022** (abstract). https://www.usenix.org/conference/atc22/presentation/elhemali . Paper detail belongs to papers.md.

**D46. Notion, "Herding elephants: Lessons learned from sharding Postgres at Notion"**, 2021-10-06. https://www.notion.com/blog/sharding-postgres-at-notion
> "After crunching the numbers, we settled on an architecture consisting of 480 logical shards evenly distributed across 32 physical databases."

**D47. Figma, "How Figma's databases team lived to tell the scale"**, 2024-03-14. https://www.figma.com/blog/how-figmas-databases-team-lived-to-tell-the-scale/
- Colocated table groups share a shard key; logical sharding before physical; no atomic cross-shard transactions.
> "For example, we chose not to support atomic cross-shard transactions because we could work around cross-shard transaction failures."

**D48. OpenAI, "Scaling PostgreSQL to power 800 million ChatGPT users"**, 2026-01-22. https://openai.com/index/scaling-postgresql/
- Single primary, nearly 50 read replicas, five-nines availability, low double-digit ms p99 client-side. Shardable write-heavy workloads moved to CosmosDB. The counter-example to "shard first".
> "we implement a cache locking (and leasing) mechanism so that only a single reader that misses on a particular key fetches the data from PostgreSQL."

## 4.15 Cross-cutting: retries, overload, caching
**D49. AWS Builders' Library, "Timeouts, retries, and backoff with jitter"**, 2019-12-05. https://aws.amazon.com/builders-library/timeouts-retries-and-backoff-with-jitter/
- Five-deep call stack, three retries per layer = 243x load on the database (3^5).
> "If each layer retries independently, the load on the database will increase 243x, making it unlikely to ever recover."

**D50. Google SRE Book, ch. 21 "Handling Overload"**, 2016. https://sre.google/sre-book/handling-overload/
- Up to 3 attempts per request; retries below 10% of a client's requests; client-side adaptive throttling; criticality classes. Without the 10% budget worst-case load grows to just below 3x.
> "First, we implement a per-request retry budget of up to three attempts."
> "A request will only be retried as long as this ratio is below 10%."

**D51. AWS Builders' Library, "Caching challenges and strategies"**, 2019-12-05. https://aws.amazon.com/builders-library/caching-challenges-and-strategies/
- Soft and hard TTL, negative caching, request coalescing.
> "To remedy this issue we use request coalescing, where the servers or external cache ensure that only one pending request is out for uncached resources."

**D52. Cloudflare, "Sometimes I cache: implementing lock-free probabilistic caching"**, 2024-12-26. https://blog.cloudflare.com/sometimes-i-cache/ (probabilistic early revalidation vs a cache lock)

Also collected, not detailed: AWS "Using load shedding to avoid overload" (2019-12-05), https://aws.amazon.com/builders-library/using-load-shedding-to-avoid-overload/

---

# Part 5. Postmortems that illustrate one subtlety

| # | Incident | Subtlety | Chapter fit |
|---|---|---|---|
| P1 | Twilio, 2013-07-18 | **Repeated charge**: retry loop on a balance that cannot be written | Payments |
| P2 | Composite, InfoWorld, 2026 | **Double charge**: timeout is "unknown", not "failed" | Payments |
| P3 | Facebook, 2010-09-23 | **Cache stampede with feedback loop** | Feed, caching |
| P4 | Slack, 2022-02-22 | **Cache loss plus scatter query** | Feed, chat, sharding |
| P5 | Discord, 2022-23 | **Hot partition** | Chat, KV store |
| P6 | Pokemon GO, 2016 | **Synchronised client retries** | Rate limiter, retries |
| P7 | AWS DynamoDB, 2025-10-19/20 | **Stale check then write**, then congestive collapse | Locks, scheduler |
| P8 | AWS Kinesis, 2020-11-25 | **All-to-all fan-out hits an OS limit** | Chat gateway mesh |

**P1. Twilio billing incident**, incident 2013-07-18, post 2013-07-22. https://www.twilio.com/en-us/blog/company/communications/billing-incident-post-mortem-breakdown-analysis-and-root-cause-html
- A network partition made all Redis replicas full-resync at once; the overloaded primary was restarted with a wrong config, lost all balances and came up read-only. Auto-recharge saw zero balances and charged cards repeatedly. 1.4% of customers affected (1.1%, then another 0.3% on a premature restart). Balances were restored from an independent double-entry store.
> "the billing system charged customer credit cards to increase account balances without being able to update the balances themselves."
- Lesson: fail closed when state is missing; a cache-like store must not be the authority for money.

**P2. Violetta Pidvolotska, "Why an idempotency key isn't an idempotency guarantee"**, InfoWorld, 2026-07-02. https://www.infoworld.com/article/4191741/why-an-idempotency-key-isnt-an-idempotency-guarantee.html
- **A composite; numbers and details changed by the author.** Client timeout 2 s, provider answered in just over 3 s, retry charged again. Later gaps: check-then-insert race, key reused with a different amount, cached soft declines, claims stuck in "started".
> "What follows is a composite and doesn’t describe any single system or organization."
> "We tend to think of a network call as having two outcomes: it worked or it didn’t. A timeout is the third."
> "Commit the claim before the provider call goes out. Otherwise, a crash rolls it back and erases the only record that a charge may be in flight."
- Interesting tension: its rule "cache only success" contradicts Stripe v1, which replays even 500s (D19). Good discussion box.

**P3. Facebook, "More Details on Today's Outage"**, 2010-09-23, ~2.5 hours. https://engineering.fb.com/2010/09/23/uncategorized/more-details-on-today-s-outage/
> "that cluster was quickly overwhelmed by hundreds of thousands of queries a second."
> "every time a client got an error attempting to query one of the databases it interpreted it as an invalid value, and deleted the corresponding cache key."
- Lesson: never treat a backend *error* as a cache *miss*. Recovery needed all traffic stopped.

**P4. Slack, "Slack's Incident on 2-22-22"**, April 2022. https://slack.engineering/slacks-incident-on-2-22-22/
- A Consul agent rollout (25% of the fleet) cycled Memcached nodes at peak; hit rate fell; a group-DM membership query sharded by user had to hit every shard on a miss. Recovery: throttle client boots, then refill gradually.
> "The database was overwhelmed as the read load increased superlinearly in relation to the percentage of cache misses."
- Lesson: ask what each cached query costs uncached, and which shard key serves it.

**P5. Discord hot partitions** (D12), 2023-03-06.
> "One channel and bucket pair received a large amount of traffic, and latency in the node would increase as the node tried harder and harder to serve traffic and fell further and further behind."
- Quorum reads spread one node's pain across the cluster.

**P6. Pokemon GO launch**, Google SRE Workbook ch. 11, 2018. https://sre.google/workbook/managing-load/
- Launch traffic near 50x the estimate (they had load-tested to 5x the most optimistic estimate). One immediate retry then *constant* backoff synchronised clients; spikes reached 20x the previous global RPS peak.
> "These error responses served to effectively synchronize client retries, producing a “thundering herd” problem, in which many client requests were issued at essentially the same time."

**P7. AWS, "Summary of the Amazon DynamoDB Service Disruption in the Northern Virginia (US-EAST-1) Region"**, October 19-20, 2025. https://aws.amazon.com/message/101925/
- Two redundant DNS Enactors: the slow one checked freshness once at the start, stalled, then wrote an old plan over a new one; the other's clean-up deleted that plan and with it all IPs of the regional endpoint. DynamoDB impact 11:48 PM to 2:40 AM PDT; EC2 launches and NLB until the next afternoon.
> "The check that was made at the start of the plan application process, which ensures that the plan is newer than the previously applied plan, was stale by this time due to the unusually high delays in Enactor processing."
> "At this point, DWFM had entered a state of congestive collapse and was unable to make forward progress in recovering droplet leases."
- Lesson: exactly the fencing-token problem (D18); compare the version *at write time*. Second half: lease renewals that time out before completing re-queue themselves.

**P8. AWS Kinesis event in us-east-1**, November 25, 2020. https://aws.amazon.com/message/11201/
- Each front-end server kept a thread per peer; adding capacity pushed every server over the OS thread limit at once. Restart limited to a few hundred servers per hour.
> "the new capacity had caused all of the servers in the fleet to exceed the maximum number of threads allowed by an operating system configuration."
- Lesson: N-to-N meshes make scaling *out* the trigger.

Others checked, less useful here: Slack 2021-01-04 (autoscaling down on low CPU while threads were blocked) https://slack.engineering/slacks-outage-on-january-4th-2021/ ; Meta 2021-10-04 (health checks withdrew all DNS routes) https://engineering.fb.com/2021/10/05/networking-traffic/outage-details/ ; Marqeta, February 2026, duplicate transaction postings caused by a release, no root-cause detail https://status.marqeta.com/incidents/0spgvdq783cy

---

# Part 6. Gaps and cautions

- **Not found first-hand:** a URL shortener at scale; a ticketing company's own seat-hold design (Shopify is the nearest); a public double-*booking* postmortem; a company leaderboard post; a modern typeahead post (Facebook 2010 only).
- **Interview criteria:** only Amazon publishes process detail; metacareers.com refused automated fetches. No verified company rubric. Level guidance is from prep vendors.
- **Benchmarks:** Postgres and Kafka figures are vendor-run; the LinkedIn Kafka test is from 2014; the Confluent page is undated and pre-KRaft. There is no neutral current Kafka number here.
- **Read through web.archive.org**, because the live site refused automated fetches: Uber, X, Twitter, WhatsApp, Netflix, Airbnb. Link readers to the live URL, but wording may have changed since the snapshot.
- Statements marked [from memory], [my reasoning], [my inference] or *composed* are not sourced; check before printing.
- **Fast-moving values to re-check at press time:** S3 request rates, Redis/Valkey versions, Kafka version, both IETF drafts, SQS regional quotas.
- Excluded on purpose: undated listicles, SEO system-design posts, and a DEV Community "Stripe webhook postmortem" whose statistics could not be traced.
