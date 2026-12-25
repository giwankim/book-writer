# Integration notes (decisions made by writers outside the plan)

## Block A (1-4)
- Ch1 reading list: `saved_links`, `POST`/`GET /v1/saved-links`; N1 200 ms p99, N2 99.9%, N3 read your own save, N4 lose at most the last second of saves; 500 bytes/link, 2.5 GB/day.
- Ch2: size limit "plan the next step at a few terabytes", from an assumed 100 MB/s restore (2 TB 5.6 h; 5 TB 13.9 h).
- Ch3: two read replicas. "A replica may say yes, only the primary may say no." Disable = commit, wait for replicas to replay, purge, 204, second purge. Zero-row insert: look up (owner_id, idempotency_key) before `alias_taken`. Diagram says "CDN logs" (not topic `clicks`).
- Ch4: gateway re-reads policies every few seconds; stops asking Redis ~1 s after repeated timeouts; remembers refusals locally; takes 50 tokens at a time for very large limits; per-region limits. First choice for contention: "one conditional statement in the store that owns the data".
- Forward promises: Ch5 contended row and seat A-14; Ch6 1.5 s processor call, call that may or may not have happened, why losing a second is unacceptable for payments; Ch9 refuse-or-answer, latency-or-consistency; Ch10 WebSockets balanced once at connect; Ch13 CDN logs feed clicks; Ch14 unseen prompt.
- US spelling needed in Ch1 ("memorise", "practises").
## Block B (5-7)
- Commits wait for a synchronous standby in another zone (~1 ms). CHECK against Ch1/Ch2/Ch3 statements on replicas and Ch8/11/12 databases.
- Ch5: sweeper marks holds expired but never clears hold_id; consumer moves order out of pending_payment before touching seats; cancel only when no payment in progress; waiting room = keyed hash vs published threshold; shard by event_id.
- Ch6: same merchant_reference + new key = 409 with existing payment_id; unknown resolved by repeating the charge with the same processor key; recovery worker uses the same takeover; refunds lock the payments row; only completed keys dropped after 24 h; reconciliation day by processor timestamp; both transactions update the parent row before the outbox insert, so events per payment stay ordered.
- Ch7: `job_history` partitioned by day (jobs itself unpartitioned); third-attempt-plus jobs run one per process in a separate pool; tenant quota 30,000 starts/min, at most 20 of 100 slots per worker; misfire default run_once; at 10x batch completions, then shard by tenant. Closes with a three-row table (hold, key, lease); Ch14 adds offer.
## Block C (8-10)
- Ch8: databases capped at 10,000 reads/s per node, beyond that 503; posts on 16 databases, 64 logical shards, shard derivable from the worker bits of the ID; 28 fan-out workers, feed.fanout 64 partitions; 1 s in-process copy of `recent:`; every timeline primary has a replica.
- Ch9: item `version` = position in the partition log (rises, has gaps); one partition_key at most 10 GB; only eventual reads coalesce; nodes added three at a time; 5-minute rebuild rule suspended on zone loss; unseen writes after region failover kept in a list for the owner.
- Ch10: reconnect within about a minute; 30 channel servers, 5 s leases; ~200 sends/s per conversation; gateway hands to gateways before ack, waits at most 50 ms; at most 1,500 new connections/s per host; drain over 5 minutes; messages in their own cluster, separate from the Ch9 platform. CHECK: plan revision says Chat builds on the Ch9 store.
## Block D (11-14)
- Ch11: `blocks.state` fourth value `deleting`; errors `path_taken`, `block_being_deleted`; batches of 100 hashes; block rows in hash order, account counter last; no outbox (the `changes` row is durable). CHECK against the canon "events leave a service only through its outbox".
- Ch12: sweeps, 300 ms routing timeout, one wider search before no_driver, driver row before trip row, retried accept returns 200, H3 resolution 5 at 10x.
- Ch13: opening asked at 12:07; click server waits 100 ms for Kafka then spools to disk; redirect no-store; idle partition after 30 s; batch 06:00 UTC; corrections to finalized rows by adjustment.
- Ch14 crawler: 1 billion pages in 30 days (386/s), a host with 10 million pages at 1/s takes 116 days. Relies on: Ch1 quote about "I don't know"; Ch5 late payment wins; Ch6 claims with 30 s lease; Ch7 run_at/lease/token.

## After fact-check: items the editor must settle
1. Ch3 says CDN logs feed Ch13's pipeline; Ch13 uses its own click server with signed tokens. Soften Ch3 (link click counts can use the same kind of pipeline).
2. Commit durability: Ch5-7 wait for a synchronous standby. Ch3 is silent on whether a 201 survives primary failover. One sentence in Ch3, and make Ch1/Ch2/Ch8/Ch11/Ch12 agree.
3. Ch3: at 100M links/day the average 1,160 writes/s fits but the x5 peak (5,800/s) does not; align with Ch2.
4. Retry-After jitter rule is Ch4's: Retry-After + random(0, Retry-After).
5. Ch7 quota is 500 starts/s (not 30,000/min).
6. Mercator reference: Najork and Heydon, "High-Performance Web Crawling", September 2001 (the reference file has an error).
7. Canon amendments are listed at the end of 02_plan.md.
8. The snippets were run on PostgreSQL 18.7, Redis 8.4.10: the preface may say the printed SQL and Lua were executed.
