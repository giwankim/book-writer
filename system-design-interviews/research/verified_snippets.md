# Verified snippets

Executed 2026-12-25 on PostgreSQL 18.7, Redis 8.4.10 (S2 also on Valkey 9.2.2), all in Docker. Printed SQL, Lua, and Redis code comes from here. Seed data may be shortened, logic may not. Snippet IDs do not appear in the book.

## S1 (Ch. 3)

```sql
INSERT INTO links (code, long_url, owner_id, idempotency_key)
VALUES ('q7Rk2Zb', 'https://example.com/a', 42, '0f8f…')
ON CONFLICT (code) DO NOTHING
RETURNING code;
```

**Observed:** First insert: 1 row. Same code, other owner/key: 0 rows, no error. Same owner/key, new code: error 23505 on the (owner_id, idempotency_key) constraint.

## S2 (Ch. 4)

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

**Observed:** Capacity 5, refill 1/s, six back-to-back calls: {1,4,0} {1,3,0} {1,2,0} {1,1,0} {1,0,0} {0,0,997} (retry value varies, 997-1000). Key TTL 5000 ms. After 1.1 s: allowed again. 50 parallel calls on a fresh key: exactly 5 allowed (in about 0.02 s). Same results on Valkey 9.2.2.

## S3 (Ch. 5)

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

**Observed:** A holds A-14, A-15. B asks for A-15, A-16 while A is uncommitted: B blocks, then gets only A-16 after A commits (fewer than asked: roll back). Confirm with a live hold: 2 rows. Confirm after expiry, nobody reclaimed: still 2 rows. After B reclaimed A-15 as hold 9002: confirm of 9001 returns only A-14. 720 holds from 12 sessions asking for the same three seats in opposite orders: 0 deadlocks.

## S4 (Ch. 5)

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

**Observed:** A gets units 1,2 and stays open; B gets 3,4 in 2 ms without waiting. 500 buyers of 2 units over 50 connections: 500 succeeded, 1,000 units held, every hold has exactly 2 units.

**Measurement (print with its conditions; it illustrates a ratio, it is not a capacity figure).** PostgreSQL 18.7 in Docker on an Apple M2 Pro laptop, pgbench, 32 clients, 8 s per run, two runs each, each transaction sleeps 5 ms while holding its lock. One counter row (`UPDATE counters SET remaining = remaining - 2 WHERE id = 1 AND remaining >= 2`): 136 and 139 transactions/s, average latency about 230 ms. Two rows per buyer with SKIP LOCKED: 5,562 and 5,190 transactions/s, average latency about 6 ms. About 40 times. The counter ceiling is roughly 1 / (5 ms sleep + commit time); 32 clients just queue.

## S5 (Ch. 6)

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

**Observed:** New key: claims 1. Repeat while leased: 0 rows. Lease expired, different hash: 0 rows. Lease expired, same hash: claims 2. Completed: 0 rows.

## S6 (Ch. 6)

```sql
CREATE UNIQUE INDEX one_live_attempt ON payment_attempts (payment_id)
WHERE status IN ('started', 'unknown', 'succeeded');
```

**Observed:** Second attempt while the first is started or unknown: 23505 on one_live_attempt. After the first is declined: allowed. After a success: 23505.

## S7 (Ch. 6)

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

**Observed:** First run commits: 3 entries, 1 outbox row, audit returns 0 rows. Second run (ledger_txn_id 402, same source_ref): the first UPDATE already touches 0 rows, then 23505 on source_ref; every later statement fails with 25P02 (transaction aborted). Still 3 entries and 1 outbox row. Final UPDATE with claims = 1 after a takeover (claims 2): 0 rows.

## S8 (Ch. 7)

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

**Observed:** Future run_at not claimed. Job 1 claimed with token 1, lease expired, reaped to ready; the job at 5 of 5 attempts reaped to dead. Completing with token 1 before the re-claim: 0 rows. Re-claimed with token 2: complete with token 1 gives 0 rows, with token 2 gives 1 row. Two concurrent claimers on 1,000,000 rows: 100 and 100 jobs, no overlap. The plan uses index jobs_due; execution about 0.4 ms (warm cache, laptop).

**Trap worth a paragraph in the chapter.** The widespread form `UPDATE jobs SET ... WHERE job_id IN (SELECT ... LIMIT 2 FOR UPDATE SKIP LOCKED)` lets the planner run the subquery more than once. With a nested-loop plan (other join methods, hash aggregation, sort, materialization, and index scans disabled in the session to provoke it) LIMIT 2 claimed 20 of 20 jobs. The CTE form under the same settings claimed 2. With normal settings the IN form happened to claim correctly in our test. Say it was provoked.

## S9 (Ch. 8)

```
ZADD tl:42 0 0132271570944000001
ZADD tl:42 0 0132271570944000002
ZADD tl:42 0 0132271570944000003
ZADD tl:42 0 0132271570944000003
ZRANGE tl:42 + - BYLEX REV LIMIT 0 2
ZRANGE tl:42 (0132271570944000002 - BYLEX REV LIMIT 0 2
ZREMRANGEBYRANK tl:42 0 -201
```

**Observed:** ZADD: 1, 1, 1, 0. First page: ...003, ...002. Second page: ...001. Trim with 3 members: 0; with 205 members: 5 removed, the oldest. As scores, 132271570944000001 and ...002 both print 1.32271570944e+17. 200 members use 21,198 bytes on Redis 8.4.10 (MEMORY USAGE), about 106 bytes each: agrees with the 100-byte planning assumption.

## S10 (Ch. 8)

```
SET refill:post:5 <random-token> NX PX 3000
```
```lua
if redis.call('GET', KEYS[1]) == ARGV[1] then
  return redis.call('DEL', KEYS[1])
end
return 0
```

**Observed:** First SET NX: OK; second: nil. Release with the wrong token 0, right token 1. DELEX ... IFEQ: 0 then 1. After 3 s expiry SET NX succeeds again.

## S11 (Ch. 11)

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

**Observed:** First commit: (58, 4). Second commit with base 3 waits for the first, then returns 0 rows; last_change_seq stays 58. Commits to files 89 and 90 of the same account: 59 then 60, the second waits for the first. 80 further concurrent commits over 8 files: 83 change rows, numbers 58-140, no gaps.

## S12 (Ch. 12)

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

**Observed:** New updates return 1; older or equal recorded_at returns 0 and leaves the position. GEOSEARCH from (-73.9857, 40.7484): 501 at 0.0452 km, 502 at 0.6113, 503 at 1.3402, 504 at 1.8755; driver 505, about 5 km away, absent. Swapped longitude/latitude: empty result, no error. GEOADD with latitude 86 does raise `invalid longitude,latitude pair`.

## S13 (Ch. 12)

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

**Observed:** Two dispatchers at once: 601 gets 1 row, 602 waits and gets 0 rows. Accept 601: 1 and 1 row. Late accept when nobody re-offered: 1 and 1 row. Re-offered as 602, accept 601: 0 rows. Accept for a cancelled trip: 1 row then 0 rows (roll back). A second active trip for driver 501: 23505.

## S14 (Ch. 13)

```sql
INSERT INTO click_counts AS c (ad_id, window_start, clicks, revision, finalized)
VALUES (71, '2026-12-01 12:04:00+00', 1840, 0, false)
ON CONFLICT (ad_id, window_start) DO UPDATE
  SET clicks = EXCLUDED.clicks, revision = EXCLUDED.revision, finalized = EXCLUDED.finalized
  WHERE NOT c.finalized AND EXCLUDED.revision >= c.revision;
```

**Observed:** 1840; replay stays 1840; revision 1 gives 1852; replay of revision 0 changes 0 rows (1852); batch row 1853 finalized; later stream writes change 0 rows, even with revision 2000.

## PostgreSQL 19 note (Payments)

`INSERT ... ON CONFLICT (k) DO SELECT RETURNING k, v` on PostgreSQL 19.0 returns the existing row on conflict. On 18.7 it is a syntax error (42601).
