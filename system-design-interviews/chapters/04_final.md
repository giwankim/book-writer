# Chapter 4. Rate Limiter: Saying No in Two Milliseconds

Pokemon GO launched in 2016 to nearly fifty times the traffic its makers had estimated. They had load-tested, but only to five times their most optimistic guess. Servers began returning errors, and the game did what its code told it to do with an error: retry at once, and after that retry at a fixed interval. Phones that had failed together now came back together. Google's [account of the launch](https://sre.google/workbook/managing-load/) says the errors "served to effectively synchronize client retries", and that the resulting spikes reached twenty times the previous global peak.

The refusals had created more work than the original requests. So a system that says no has two jobs. It has to refuse cheaply and correctly, and it has to shape what the refused client does next. Most interview answers cover the first and stop. We'll do both.

## Requirements

### Functional

"Design a rate limiter for our API." Ask who is being limited (an API key, a user, an IP address), whether bursts are allowed, and what should happen when the limiter itself is broken. That last question gives the best conversation.

- Limit each API key according to a policy: a sustained rate and a burst size.
- Refuse a request over the limit, and say when to come back.
- Let operators change a policy without a deployment.

Out of scope: defence against volumetric attacks, which belongs at the network edge, and billing quotas, which need exact counts.

### Non-Functional

- **N1.** The check adds at most 2 ms at p99 inside a zone. After 5 ms we give up and use a fallback.
- **N2.** Concurrent requests never get more through than the policy allows.
- **N3.** Losing the limiter's store does not take the API down.
- **N4.** A refused client knows when to return, and refusals don't multiply the load.

## Estimation

| Quantity | Value |
|---|---|
| Active API keys | 1 million |
| Requests | 40,000/s average, 100,000/s at peak (×2.5) |
| Gateway hosts | 20, so 5,000/s each at peak |
| Policy | burst of 100, refill of 10 per second (600 a minute) |

Every request is one operation that reads and writes a counter. One Postgres primary at 5,000 simple writes a second would be eight times too small for the average. That is a statement about this prompt. If the biggest installation has twenty users at a time, put a token-bucket table in Postgres and go home.

One Redis node is planned at 100,000 operations a second, exactly our peak, which leaves no margin at all. Four shards at 25,000 each leave plenty. Memory is trivial if we choose the right algorithm: about 100 bytes per key, or 100 MB in total. The wrong algorithm needs 30 GB, as we'll see.

## Entities and API

| Entity | Where | Key fields |
|---|---|---|
| `policies` | Postgres, cached in each gateway | **policy_id**, capacity, refill_per_s, on_store_failure ('local' or 'deny') |
| Bucket | Redis hash `rl:{policy_id:api_key_id}` | tokens, ts |

The limiter isn't a service with its own network hop. It is a library inside the gateway, with one call:

`check(policy_id, api_key_id, cost) → allowed, remaining, retry_after_ms`

| Endpoint | Purpose | Responses |
|---|---|---|
| `PUT /v1/policies/{policy_id}` | Operators change a policy | 200 |
| `GET /v1/policies/{policy_id}` | Read it back | 200, 404 |
| Any limited endpoint | Refused by the gateway | 429 `rate_limited` with `Retry-After` |

`cost` is usually 1. It lets one expensive export count as fifty cheap reads without a second mechanism.

## High-Level Design

```mermaid
flowchart LR
  C[Client] --> G[Gateway with limiter]
  G -->|check| R[(Buckets cache)]
  G -->|allowed| A[API services]
  G -->|429| C
  P[(Policies)] -.->|refresh| G
  O[Operator] --> P
```
Figure 1. The check happens in the gateway, before a request can cost anything downstream.

A request arrives at a gateway. The gateway identifies the API key, finds the policy in its own memory, and sends one script call to the Redis shard that holds the bucket. The answer is either "allowed", and the request goes on, or "not allowed, come back in so many milliseconds". Inside a zone the network round trip is about 0.25 ms, so N1 has room. Policies are re-read every few seconds, and a change takes that long to reach every gateway.

The number to watch is the share of checks answered by the local fallback, which we'll build below. Alert when it stays above 1% for a minute. It guards N3, and it needs its own alarm because the fallback hides the problem from everybody else: requests keep flowing, latency looks normal, and the limits are being enforced only approximately.

## Deep Dive: What Exactly Are We Counting?

This is the first half of N2, since "more than the policy allows" depends on how the policy counts. Take a limit of 600 requests a minute and compare four ways to enforce it.

| Algorithm | State per key | Where it is wrong |
|---|---|---|
| Fixed window | One counter | Up to 1,200 requests around a boundary |
| Sliding log | Up to 600 timestamps, 30 KB | Exact |
| Two-counter estimate | Two counters | Assumes the last window was evenly spread |
| Token bucket | Two numbers, about 100 bytes | Allows its burst on top of the rate |

The fixed window resets on the minute. A client sends 600 requests at 12:00:59 and 600 more at 12:01:00. Both windows are within the limit, and we have just served 1,200 requests in two seconds. If the limit exists to protect a database, the database didn't get much protection.

The sliding log stores the time of every request and counts those in the last 60 seconds. It is exact, and it costs up to 600 entries of about 50 bytes. That is 30 KB for a busy key and 30 GB for a million of them, to answer a yes-or-no question.

Cloudflare's [2017 design](https://blog.cloudflare.com/counting-things-a-lot-of-different-things/) sits neatly between the two. Keep one counter for this minute and one for the last, and weight the last by how much of it still overlaps the sliding window. In their example the limit is 50 a minute, the previous minute saw 42 requests, and 15 seconds into this one there have been 18. The estimate is 42 × 45/60 + 18 = 49.5, just under the limit. Across 400 million requests, they found 0.003% wrongly allowed or refused.

A token bucket holds up to 100 tokens and gains 10 a second. Each request takes one, and an empty bucket refuses. It needs two numbers, the tokens and the time they were last counted, because the refill can be computed when someone asks. [Stripe described using it](https://stripe.com/blog/rate-limiters) in 2017. It also fits how people use APIs: a page that fires twenty calls at once and then goes quiet is fine, while a loop that never stops settles at 10 a second. The price is that a full bucket plus a minute of refill lets 700 requests through in some 60-second windows. Write that in the documentation, or a customer will find it and report a bug.

We take the token bucket. If the contract said "never more than 600 in any minute", the two-counter estimate would be the better fit.

## Deep Dive: Two Gateways, One Token

This is N2 proper. Here is the obvious implementation: read the bucket, compute the refill, decide, write the bucket back. It passes every test you run from one machine.

```mermaid
sequenceDiagram
  participant A as Gateway A
  participant R as Redis
  participant B as Gateway B
  A->>R: read bucket
  R-->>A: 1 token
  B->>R: read bucket
  R-->>B: 1 token
  A->>R: write 0 tokens
  B->>R: write 0 tokens
  Note over A,B: both requests allowed
```
Figure 2. One token is spent twice, and the bucket looks correct afterwards.

Both gateways saw one token, both spent it, and the final state is a perfectly plausible zero. Nothing in the data will ever tell you that this happened. A client that opens fifty parallel connections isn't being malicious, and it turns this from a rare coincidence into the normal case. Figma [pointed out the same race](https://www.figma.com/blog/an-alternative-approach-to-rate-limiting/) in 2017, noting that the limiter "can at times be too lenient".

The first instinct is a lock around the read and the write. That means extra round trips, a decision about what happens when the lock's holder dies, and a queue for every busy key. The better move is to send the decision to the data. Redis runs a Lua script to completion before it serves anyone else, so the read, the arithmetic, and the write become one step:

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

We ran it on Redis 8.4 with a capacity of 5 and a refill of one per second. Six calls in a row returned five yeses, with 4, 3, 2, 1, and 0 tokens left, and then a refusal with a wait of 997 ms. Fifty parallel calls against a fresh bucket admitted exactly five. Valkey 9.2 runs the same script with the same results, so wherever this book says Redis, either will do.

Three details are easy to miss on a whiteboard.

The clock is Redis's own. If each gateway sent its local time, a gateway running two seconds fast would credit 20 tokens that nobody had earned. The `math.max(0, …)` handles a clock that steps backwards, for example after failover to a machine that is slightly behind: the refill is zero for a moment, and never negative.

The key expires after the time an empty bucket takes to fill, 10 seconds for our policy. An idle bucket that long is full, and a missing bucket is treated as full, so forgetting it loses nothing. This keeps memory proportional to active callers. It also means that anything that loses a bucket, such as an eviction or a failover to a replica that hadn't received the last writes, errs toward admitting. N2 promises that races don't over-admit. It makes no promise about a lost machine, and for a rate limit that is the right place to draw the line.

The script returns all three answers from one evaluation, which may look like tidiness until you read [GitHub's 2021 account](https://github.blog/2021-04-05-how-we-scaled-github-api-sharded-replicated-rate-limiter-redis/) of its own limiter. Its Lua was atomic, and two bugs shipped anyway. The reset time in the headers wobbled by a second between requests, and some clients were refused while the headers told them "X-RateLimit-Remaining: 5000". The counting was atomic, and what clients were told still didn't match what was done to them. Never build those headers from a second read. And round the wait *up* to whole seconds, because `Retry-After` has no fractions: 997 ms rounded down is zero, which invites the client to come straight back.

You'll meet this move again. When a check and an act must not be separated, first try to make them one conditional statement in the store that owns the data. Chapter 3's insert did that for codes, and Chapter 5 will do it for seats.

## Deep Dive: When the Limiter Can't Answer

This is N3, with N1 supplying the deadline. Redis is unreachable, or it is taking 40 ms. What does the gateway do with the request in its hand?

Letting everything through is the usual answer, called failing open. It keeps the API up. It also removes all protection at a moment when something is already wrong, and an attacker who can slow your Redis has found the off switch. Refusing everything, or failing closed, turns the loss of a helper into the loss of the product.

For ordinary policies we do something in between. After 5 ms the gateway stops waiting and uses a bucket in its own memory with one twentieth of the limit, because there are twenty gateways: capacity 5, refill 0.5 per second. If a client's requests are spread evenly, the local buckets add up to about the original policy. No client can exceed that sum. Each switch does hand out an extra burst: the local buckets start full, and the Redis bucket has refilled by the time we go back to it.

The weakness is in "spread evenly". A client that keeps one connection open to one gateway gets a twentieth of its limit and is refused for traffic it is entitled to. A balancer that spreads requests and not connections helps (Chapter 2). An export with a cost of 50 can't pass a bucket that holds 5, so it is refused until Redis is back. Some customers will still notice. That is the cost, and it is better than either extreme for the minutes it lasts.

For some policies a twentieth is the wrong answer. A limit on login attempts is a security control, and a limit on sending paid text messages is a spending control. Those carry `on_store_failure = 'deny'`. During a Redis outage nobody new logs in, while people already signed in carry on. Say this aloud in an interview and let the interviewer object. A business might well prefer the opposite, and then it is one column in a table.

Two costs remain. While Redis is timing out, each check holds its request for the full 5 ms, so after a run of failures the gateway should stop asking for a second or so, and then try a single request. And a check that timed out may still have run and taken its token. We won't go looking for it. One lost token is harmless, but a call that may or may not have happened will be far less harmless in Chapter 6.

## Deep Dive: What Refused Clients Do Next

This is N4. Suppose a database can take 300 queries a second and normally gets 280. Every client that sees a failure retries once, a second later. The network drops for ten seconds and recovers. The trigger is gone, so the system should be too, back to normal. It isn't. Each second now brings 280 new requests and 280 retries of the previous second's failures. That is 560 against a capacity of 300, so they fail too, and the load stays at 560 until somebody intervenes.

The example comes from [a 2021 paper](https://sigops.org/s/conferences/hotos/2021/papers/hotos21-s11-bronson.pdf) by Bronson and colleagues, who call this a **metastable failure**: the outage outlives its cause because the system's reaction to it keeps it going. In [a follow-up study](https://www.usenix.org/system/files/osdi22-huang-lexiang.pdf) of 21 publicly reported incidents, retries sustained more than half.

Layers make it worse. If a request passes through five services and each tries its call three times, a failing database at the bottom receives 3⁵ = 243 attempts for one click, [an example AWS uses](https://aws.amazon.com/builders-library/timeouts-retries-and-backoff-with-jitter/). So the retry policy for this book has a shape as well as numbers.

| Situation | Attempts | First delay (base) | Longest delay (cap) |
|---|---|---|---|
| Call between services | 3 in total | 100 ms | 2 s |
| WebSocket reconnect | Until connected | Random over 0-30 s, then base 30 s | 120 s |
| Background job | 5 in total | 10 s | 1 hour |

The wait before retry *n* is random between zero and min(cap, base × 2ⁿ⁻¹). This is exponential backoff with **full jitter**. Exponential growth reduces the load, and the randomness breaks up the crowd. Pokemon GO's clients had a delay but no randomness, so they stayed in step.

Backoff alone wouldn't save the database in our example, since each request is still retried eventually. Two rules cap the total. Only one layer of the stack retries, and the others pass the error up. And retries may be at most 10% of what a client sends, a budget [Google's SRE book describes](https://sre.google/sre-book/handling-overload/). With it, 280 requests a second can become about 308 and not 560. That is still slightly over 300, but the overload is small, and the system can climb out once new traffic dips below about 270. Without the budget it would have to fall below 150.

```text
function call_with_retry(request):
    for attempt in 1..3:
        response = send(request)
        if response succeeded or is not retryable:
            return response
        if attempt == 3 or retries_sent > 10% of requests_sent:
            return response
        delay = random(0, min(2 s, 100 ms * 2^(attempt - 1)))
        if response has Retry-After:
            delay = Retry-After + random(0, Retry-After)
        sleep(delay)
```

Only an operation that is safe to repeat belongs in that loop. A `POST` without an idempotency key isn't.

`Retry-After` needs the random part added too. If fifty workers share an API key and all are refused in the same second, all are told "1 second", and all return together to a bucket that has gained 10 tokens. The usual 100 ms of jitter would hardly separate them, so the loop spreads them over as long again as the wait itself. (An IETF draft, [`RateLimit` header fields](https://datatracker.ietf.org/doc/draft-ietf-httpapi-ratelimit-headers/) version 12 of November 2026, would let clients see their budget before they run out. It is work in progress, so check it before building on it.)

One distinction finishes this part. A rate limiter asks whether *this caller* has had its share. It can't help when a million well-behaved callers together exceed what you can serve. That is the job of a **load shedder**, which, in Stripe's words, "makes its decisions based on the whole state of the system rather than the user who is making the request." It answers 503 where the limiter answers 429.

What should it drop? Not requests at random. WeChat's engineers [give the arithmetic](https://arxiv.org/abs/1806.04075): if serving a user takes two calls to an overloaded service and each passes half the time, only a quarter of users get a result, and the work spent on the others is thrown away. Shed by priority instead, consistently, so that the same low-value requests lose everywhere. WeChat's trigger is an average queueing time above 20 ms, which tells you a server is falling behind whatever its CPU graph says.

## What Breaks at Ten Times the Load

At 10 million keys and a million requests a second, memory reaches 1 GB, which is nothing. Operations are what breaks: forty shards at the same 25,000 each. Forty is ugly and possible, so ask first why each request needs its own trip.

It doesn't, for large limits. A gateway can take 50 tokens at once from the bucket of a customer who is allowed 5,000 a second, spend them from memory, and return for more. That is one operation where there were fifty. The cost is precision, because tokens held by one gateway are unavailable at the others. For our 100-token policy it would be foolish. With 200 gateways, the first two to ask would empty the bucket. Batching belongs to the few big callers, who are also the ones generating the load. DynamoDB does something related: a [global service built on token buckets](https://www.usenix.org/system/files/atc22-elhemali.pdf) hands out capacity for a whole table, with separate caps close to the storage.

One key is the other thing that breaks. Its bucket lives on one shard, so a runaway script sending 50,000 requests a second triples that shard's load, though nearly every request is refused. A refusal still costs an operation. Let the gateway remember it: until `retry_after_ms` has passed, refuse that key from memory. For requests of the same cost this is safe, because other traffic can only drain the bucket further in the meantime, and it turns the most abusive caller into the cheapest one to serve.

With a second region, keep the buckets separate and give each region its own limit. A shared bucket would add a 50 ms round trip to a check that is allowed 2.

All through this design we have forgiven small errors. A failover admits a few extra requests, the fallback refuses a few it shouldn't, and nobody files a complaint. The structure was still sound: check and act in one step, in the place that owns the number. Now suppose the bucket holds one token, the token is seat A-14 on Saturday night, and it can never be refilled. Which of our compromises would you keep?
