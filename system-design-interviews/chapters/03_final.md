# Chapter 3. URL Shortener: A Redirect You Can Take Back

A URL shortener isn't really about making things short. The short code is a row key, and any scheme that fits in seven characters will do. What the service sells is a promise: for years to come, this address will lead there, quickly, for anyone who asks. And the person who made the link must be able to break that promise on short notice, because the page moved, or the campaign ended, or the link turned out to lead to malware.

The two halves pull against each other. To keep the promise quickly, you let copies of the answer spread across the world. To break it, you have to get every copy back. Most of the design is a negotiation between them, and it turns out to need surprisingly little hardware. We'll serve a billion redirects a day from one database and a CDN.

## Requirements

### Functional

The prompt is usually one line: "Design something like Bitly." A few questions settle the scope. Can users choose their own code? Yes, an alias. Can links expire? Yes. Can they be withdrawn? The interviewer may not have thought about it, and it is the question that shapes the design, so ask.

- Create a short link for a long URL, optionally with an alias and an expiry.
- Follow a short link to its destination.
- Disable a link.

Out of scope: editing a destination, user accounts, and the click dashboard. Chapter 13 builds the counting.

### Non-Functional

- **N1.** A redirect takes under 100 ms at p99, measured at the CDN edge, for visitors on the same continent as our servers.
- **N2.** Redirects are 99.99% available. Creating links may be less so.
- **N3.** A disabled link stops working within 1 minute. If a purge fails, 5 minutes is the worst case.
- **N4.** A new link works immediately after its creator receives it.
- **N5.** Codes cannot be enumerated. Holding one tells you nothing about any other.

N2 separates reading from writing on purpose. If creation is down for ten minutes, some marketers wait. If redirects are down, every link ever printed on a poster is broken.

## Estimation

| Quantity | Assumption | Result |
|---|---|---|
| New links | 10 million a day | 116/s average, 580/s at peak (×5) |
| Redirects | 1 billion a day, 100 per new link | 11,600/s average, 58,000/s at peak |
| CDN hit rate | 90% | 1,160/s reach us, 5,800/s at peak |
| Storage | 300 bytes per link with its index | 3 GB a day, 1.1 TB a year |

Peak origin reads of 5,800 a second fit the 10,000 primary-key reads we plan on for one Postgres node (Chapter 2). So there is no Redis in this design. An engineer who built a practice shortener [reported the same](https://news.ycombinator.com/item?id=50628485) in November 2026: "Once the CDN was in place, Redis no longer added anything, so I removed it." Creation at 580 a second is far below the 5,000 a primary can take.

Size is what gives out first. After five years there are 18.25 billion links and 5.5 TB, which is past the point where Chapter 2 starts to worry about restores. We can live with that for a while, and we know when it ends.

Some interviewers hand you the classic figure of 100 million new links a day. That is 1,160 writes a second on average, still within one primary by rate, but 55 TB after five years. At that size you shard by code from early on, and the rest of the chapter stands.

The 90% deserves suspicion, since everything rests on it. If the hit rate were 80%, the origin would see 11,600 reads a second at peak, more than one node's worth, and we'd add a replica. That is an acceptable way to be wrong.

## Entities and API

| Entity | Key columns |
|---|---|
| `links` | **code** text, long_url, owner_id, idempotency_key, created_at, expires_at, disabled_at; unique (owner_id, idempotency_key) |

An alias is simply a `code` that a person chose. Giving it a separate column would mean two lookups per redirect and two ways for the same word to be taken.

| Endpoint | Purpose | Responses |
|---|---|---|
| `POST /v1/links` | Create: {long_url, alias?, expires_at?} | 201 {code, short_url}; 409 `alias_taken` |
| `GET /{code}` | Follow, on the short domain | 302, 404, or 410 if disabled or expired |
| `DELETE /v1/links/{code}` | Disable | 204, once the CDN copy is purged |

## High-Level Design

```mermaid
flowchart LR
  V[Visitor] --> C[CDN]
  C -->|miss| S[Link service]
  S -->|redirect read| R[(Replicas)]
  S -->|not found, recheck| P[(Primary)]
  P -.-> R
  O[Link owner] --> S
  S -->|create, disable| P
  S -->|purge| C
  C -.-> L[[CDN logs]]
```
Figure 1. Nine redirects in ten end at the CDN. The primary sees writes and the occasional missing code.

A visitor asks for `/q7Rk2Zb`. If the nearest CDN location has the answer, it returns a 302 and we never hear about it. Otherwise the request reaches the link service, which looks the code up on a replica and answers with headers that say how long the CDN may keep the reply. Creating and disabling go to the primary. There are two replicas, and either can carry the 5,800 reads alone, so losing a machine doesn't touch N2.

Look at N1 again with the hit rate in mind. If 10% of redirects miss, the 99th percentile *is* a miss. A fast edge can't rescue it, and the slow path has to fit in 100 ms by itself. On one continent it does: a 50 ms round trip between regions, plus a few milliseconds for the lookup, provided the CDN keeps its connections to us open. From Singapore to a US origin the round trip alone is 200 ms. To make the same promise to a second continent, we'd put a replica and a copy of the service there.

Clicks aren't counted here. The CDN already logs every request it serves, including those we never see, and those logs feed the pipeline of Chapter 13.

One operational number matters more than request latency: the time from a `DELETE` to its completed CDN purge. Alert when it passes 60 seconds, because at that point N3 is already broken for somebody. A purge API that begins failing quietly produces no slow requests and no errors for visitors, so nothing else on the dashboard will tell you.

## Deep Dive: Choosing the Code

This is N5. There are four usual ways to produce a code, and the requirement eliminates them faster than taste does.

**A counter.** Take the next number and write it in base 62, using digits and both cases of letters. Codes are short, unique, and need no retry. They also run in order. Anyone holding `q7Rk2Zb` can try `q7Rk2Zc`, and walk through every private document that anyone ever shortened. You can encrypt the counter so that the outputs look random, which works. Then you have a key to protect and a counter that every server depends on.

**A time-ordered ID.** Most entities in this book use a 64-bit ID that each server can generate alone, in the style [Twitter described in 2010](https://blog.twitter.com/engineering/en_us/a/2010/announcing-snowflake) under the name Snowflake. Ours has 41 bits of milliseconds since 1 January 2026, 10 bits for the worker, and 12 bits of sequence. That allows 4,096 IDs per millisecond per worker and lasts 69.7 years. The IDs are *roughly* time-ordered. Two machines' clocks disagree a little, so an ID made later can be smaller, and nothing should depend on strict order.

We'll use these as "Snowflake-style IDs" from here on, stored as `bigint` and sent as strings in JSON, because a JavaScript number is exact only up to 2⁵³. (The IDs printed in examples, like 42, are small so that you can read them.) For short links they are wrong twice. A full-size value needs 11 base-62 characters. And if you can guess roughly when a link was created, you have most of its bits.

**A hash of the URL.** Hash the destination and keep seven characters. Now two customers who shorten the same page get the same code, so when one of them disables it, the other's link dies as well. Add the owner to the hash to fix that and you have a random code with extra steps, since truncation makes collisions possible and you need a retry anyway.

**A random code.** Draw seven base-62 characters from a cryptographic random source, and let the database decide whether they are taken:

```sql
INSERT INTO links (code, long_url, owner_id, idempotency_key)
VALUES ('q7Rk2Zb', 'https://example.com/a', 42, '0f8f…')
ON CONFLICT (code) DO NOTHING
RETURNING code;
```

There are 62⁷ = 3.52 trillion codes. After five years 0.52% are occupied, so about one insert in 190 collides, returns no row, and draws again. The check and the claim are a single statement. There is no moment between "is it free?" and "take it" in which another server can slip in.

Random it is. But the statement above has a trap once a retry and an alias meet, and it is a good one to raise yourself. Suppose the owner requests the alias `spring-sale`. The row is inserted, and the response is lost on a bad connection. The client retries with the same `Idempotency-Key`. The code already exists, so `ON CONFLICT (code)` quietly returns no rows. If the service reads "no rows" as "alias taken", it tells the owner that someone else has their alias. The someone else is them.

So on zero rows, look up `(owner_id, idempotency_key)` before concluding anything. If that row exists, this is a retry: compare the stored URL, expiry, and any requested alias with the request, return the original link when they match, and 422 when they don't. Only then is it a collision, meaning a new draw for a random code and 409 for an alias. With a random code the retry looks different, because the second attempt draws a different code. The code doesn't conflict, but the unique constraint on the key does, and PostgreSQL raises error 23505. The remedy is the same lookup.

There is one more thing to say about N5. Random codes can't be walked, but they can be guessed. At 0.52% occupancy, a script trying random codes finds a live link every 190 or so attempts. An eighth character makes that one in about 12,000 and costs every user a keystroke. We'd rather keep seven, put a rate limit on callers who collect 404s (Chapter 4), and tell customers plainly that a short link is not an access control.

## Deep Dive: 301 or 302, and Who May Keep It

This is N1 and N3. The usual interview answer is that 301 is permanent and saves load, while 302 is temporary and keeps your analytics. That is half of it. The status code sets a default. The `Cache-Control` header sets the policy.

Consider what happens when a phishing link goes out with a bare 301. [RFC 9110](https://www.rfc-editor.org/rfc/rfc9110) lets caches store a 301 without being told to, and [RFC 9111](https://www.rfc-editor.org/rfc/rfc9111) leaves the lifetime to the cache's own guess. You disable the link. Your database is right, your CDN is right, and a hundred thousand browsers go on sending people to the phishing page without asking you. You have no way to reach them. Any copy in a browser is a copy you have given up control of.

A copy in the CDN is different, because you can delete it. So allow one and forbid the other:

```
HTTP/1.1 302 Found
Location: https://example.com/a
Cache-Control: public, max-age=0, s-maxage=300
```

`max-age=0` makes a browser's copy stale at once, so it has to ask again. `s-maxage=300` overrides that for shared caches and lets the CDN answer for five minutes. The visitor's request goes to a nearby CDN location, which is what makes N1 possible, and each click appears in the CDN's logs. A purge withdraws the answer from every CDN location in one operation. It can't reach a shared cache that isn't ours, such as a company proxy. There, or if the purge fails, the copy dies by itself after 300 seconds, which is where the "5 minutes" in N3 comes from. When a link has an expiry less than five minutes away, send the remaining seconds instead of 300, or the CDN will keep it alive past its end.

You will meet other settings in the wild. On 25 December 2026 one Bitly link returned a 301 with `private, max-age=90`: the browser may keep it for a minute and a half, and shared caches may not. That is one response to one request, so read nothing into their policy. It does show that a 301 needn't be forever.

Now the subtle part. Disabling a link takes two steps, a commit and a purge, and our replicas lag. Follow the times in Figure 2.

```mermaid
sequenceDiagram
  participant O as Owner
  participant S as Link service
  participant P as Primary
  participant R as Replica
  participant C as CDN
  O->>S: DELETE link
  S->>P: set disabled_at
  S->>C: purge code
  C->>S: next visitor misses
  S->>R: read code
  R-->>S: still active
  S-->>C: 302, keep 300 s
  P-->>R: replays the change
```
Figure 2. The purge succeeded, and the disabled link is cached again.

Every component did its job. The purge emptied the cache, a visitor arrived a few milliseconds later, the replica hadn't yet heard about the change, and the old answer went back into the CDN for a fresh five minutes. The more popular the link, the more certain it is that somebody lands in that gap, and a link being taken down for abuse is likely to be popular.

The fix is an order of operations. Commit on the primary, wait until the replicas have replayed that commit, then purge, then return 204. If a replica is far behind, take it out of rotation rather than keep the owner waiting. One narrow gap remains: a request that read the replica just before the change and is slow to reach the CDN. A second purge a few seconds later closes nearly all of it, and the 300-second lifetime bounds the rest.

What if the service crashes between the commit and the purge? The owner never gets the 204, so the client sends the `DELETE` again. It is harmless to repeat, provided a repeat purges again even when `disabled_at` is already set. It is easy to write the handler so that it returns early in that case, and then the retry achieves nothing. A purge call that fails gets the same treatment: return 503, not 204.

## Deep Dive: The 404 That Was Cached Too Early

This is N4, and it starts with a support ticket. *I created a link, clicked it straight away, and got "not found". My colleague gets it too. It's fine now.*

The creator's `POST` committed on the primary at time zero. She clicked 40 ms later. Her request missed the CDN, went to a replica that was 80 ms behind, and found nothing. The service said 404. That much is ordinary replica lag, and her second click would have worked. But we had also told the CDN to cache 404s, so everyone served by that location got "not found" until the cached copy expired.

Why cache a 404 at all? Because people post mistyped links on busy pages, and each click on one would otherwise reach the database. Caching the absence of something is called **negative caching**, and it is worth having. It needs a short lifetime and a trustworthy source. We use `public, max-age=0, s-maxage=30`, and one rule: *a replica may say yes, but only the primary may say no.* When the replica doesn't have a code, look on the primary before answering 404. (Keep the `max-age=0`. A 404 or a 410 without it may be stored by browsers, just like a bare 301.)

The rule is cheap because misses are rare. It would stop being cheap if somebody requested thousands of random codes a second. Every one is different, so negative caching never helps, and every one now costs two lookups, the second on our only writer. That is the other reason for the rate limit on 404s.

The rule also has to survive the primary being down. If the replica finds nothing and the primary can't be reached, the honest answer is 503, uncached. We don't know that the link is missing. We only know that we couldn't check, and a cached 404 would turn a failover of a few seconds into a wrong answer.

Aliases bring one more version of the same problem. A marketing team announces that `spring-sale` is coming, and people try it before it exists. Each try stores a correct 404 for up to 30 seconds. Then the owner creates the alias, opens it, and sees the 404 from before. No replica was involved and nobody answered wrongly. The fact changed. So creating an alias commits, purges that path, and only then returns 201. A retry that finds the row must purge again too. There is no need to wait for the replicas, because the primary has the last word on a miss. Random codes can skip the purge, since it is very unlikely that anyone asked for one seconds before it was drawn.

## Mid-Level and Senior Answers

This comparison is our own judgement; no employer we know of publishes a rubric for it.

A solid mid-level answer reaches Figure 1, probably with a Redis cache in it, picks a code scheme, handles collisions with a unique constraint, and knows what 301 and 302 mean. If the interviewer asks about disabling links, it finds the browser-cache problem after a hint. That is a working system.

A senior answer does three further things without being led. It asks early whether links can be withdrawn, because the answer decides the caching. It notices that a 90% hit rate leaves p99 on the miss path. And it treats the commit and the purge as two events with a gap between them, then goes looking for what can happen in the gap. You don't need the exact sequence from Figure 2 to do well. You need the habit of asking what a stale replica could do to each cached answer.

If you are asked about analytics, mention that CDN logs arrive late and in batches, and that this suits a dashboard. If you are asked for custom domains, the key becomes (domain, code) and little else changes.

Before you put the marker down, say which box is missing. There is no Redis between the service and the database. A replica can answer 10,000 lookups a second and we send it 5,800 at the busiest moment, so a cache would save about 15 µs of server time on requests that spend 50 ms crossing a continent. Watch the CDN hit rate. At 80% we add a replica. If it fell to 50%, the origin would face 29,000 reads a second at peak, which takes three replicas and a spare, and then the comparison between two more replicas and one Redis node would be worth making. We would draw the box that day.
