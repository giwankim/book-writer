# Eleven Systems on a Whiteboard

*System Design Interviews for Backend Engineers*

## Author

Toby-AI

**Edition:** v1.0.0 · 2026-12-25

---

## Copyright

**Eleven Systems on a Whiteboard: System Design Interviews for Backend Engineers**

**Edition:** v1.0.0\
**Published:** 2026-12-25\
**Author:** Toby-AI\
**Identifier:** urn:uuid:3cef154e-0c28-4f86-8567-ec2cf61785c1

### License

This book is released under the **CC BY-NC-SA 4.0** license — [Creative Commons Attribution-NonCommercial-ShareAlike 4.0 International](https://creativecommons.org/licenses/by-nc-sa/4.0/).

- **Attribution (BY):** You must give appropriate credit.
- **NonCommercial (NC):** You may not use the material for commercial purposes.
- **ShareAlike (SA):** If you change the material and share it, you must use the same license.

### Credits

This book was generated with the [book-writer](https://github.com/tobyilee/book-writer) harness v2.3.0.

---

## Preface

This book is for backend engineers who build services for a living and have a system design interview coming. You know what a cache, a queue, and a shard are. What tends to be missing is practice at defending a choice while somebody questions it: why this box, at what load does it stop working, what happens if the process dies on that line.

The book answers with eleven designs, each worked from its requirements. Every one starts with a few numbered promises, does only the arithmetic that could change the drawing, and puts up the simplest design that keeps the promises. The larger part of each chapter then goes to the places where that design breaks. In several of them, one PostgreSQL database lasts far longer than the prompt suggests.

**How to read it.** Start with Chapters 1 and 2, because every later chapter uses their clock, their API conventions, and their planning numbers. After that the order is deliberate. Chapters 5 to 7 are about giving one thing to one owner, and Chapters 8 to 11 are about volume. Chapters 12 and 13 need both. If your interview is on Thursday, read 1, 2, 5, 6, and 8, then practice with Chapter 14. When a chapter leans on an earlier one, it says which. Before each deep dive, close the book for five minutes and try the problem yourself.

**What the numbers mean.** User counts, message sizes, peak factors, and latency targets in the designs are assumptions, chosen to be plausible and easy to check by hand. They describe no real company. The capacities in Chapter 2 are cautious rules of thumb drawn from published benchmarks, with their sources beside them, and your hardware will differ. Where a figure comes from a real system, the text names the source and, for figures that age, the date. Versions and service limits are as of December 2026, so check anything you intend to rely on.

**What was run.** The SQL, Lua, and Redis commands printed here were executed on PostgreSQL 18.7 and Redis 8.4, and results described as ours are what we observed. A few long identifiers are shortened on the page with an ellipsis. Blocks of pseudocode are there to explain and were not run.

**What nobody can promise.** Employers don't publish how they score these interviews. The passages on mid-level and senior answers are judgment, informed by what interviewers have written in public, and no book can guarantee you a result. The reasoning is also worth having on an ordinary working day, when the design review is real and the system will have to run.

---

## Contents

- Chapter 1. Forty-Five Minutes
- Chapter 2. Numbers That Change the Design
- Chapter 3. URL Shortener: A Redirect You Can Take Back
- Chapter 4. Rate Limiter: Saying No in Two Milliseconds
- Chapter 5. Ticket Booking: One Seat, Many Buyers
- Chapter 6. Payments: When a Timeout Is Not a No
- Chapter 7. Job Scheduler: The Worker That Came Back
- Chapter 8. News Feed: Pay on Write or Pay on Read
- Chapter 9. Key-Value Store: When the Copies Disagree
- Chapter 10. Chat: Ten Million Open Connections
- Chapter 11. File Storage and Sync: Moving the Bytes Elsewhere
- Chapter 12. Ride-Hailing: Seats That Drive Around
- Chapter 13. Click Aggregation: Counting What Arrives Late
- Chapter 14. The Next Prompt
- Appendix A. The Eleven Designs on One Page
- References

---

# Chapter 1. Forty-Five Minutes

In March 2026 a commenter on Hacker News [told a story about their cofounder](https://news.ycombinator.com/item?id=47247677), who had once been interviewed on system design as part of an acquisition. "He got the prompt, asked questions about throughput requirements (etc.), and said, “okay, I’d put it all in Postgres.” He was correct! Postgres could more than handle the load."

He was told he had failed. When he explained himself, the company allowed that he might be right, but asked him to remember what the interview was for. Then, the commenter goes on, "They made him do it again and he passed."

It is a second-hand story, and we don't know what he said differently the second time. But nothing in it suggests that the load was different the second time, so Postgres was already the right database in the interview he failed.

If you have run production systems for years, this is probably the part of the process that irritates you. You know how far one well-kept relational database will carry a business. You also know that saying so can cost you the offer, while someone who draws eleven boxes and a message broker gets a nod. This book is written for that irritation. It works through eleven designs, and in several of them the simple answer survives much longer than the prompt suggests. The work lies in showing why it survives, and in knowing the load at which it stops.

## The Answer Is the Reasoning

What was missing from "I'd put it all in Postgres"? Another commenter, replying in the same discussion, [put it this way](https://news.ycombinator.com/item?id=47248608): "Saying “just use Postgres” and then providing no explanation for why you believe Postgres is sufficient for the job, a general explanation of what type of hardware and architecture you’d use, and other details is not answering the question."

The interviewer in that room can't see what you know. A bare "Postgres" sounds the same from someone who has done the arithmetic and from someone who knows only one database. An interviewer in the same discussion described [their top performer ever](https://news.ycombinator.com/item?id=47246968): "someone who answered that by estimating that even at max theoretical scale, all you need a medium sized server and Postgres." That candidate gave the same answer with the estimate attached.

So the unit of a good answer has three parts. State the simplest design that could work. Say what load it holds, with a number. Then name what breaks first and what you would do about it. "One Postgres primary takes the writes. We need 290 a second at peak and I plan on 5,000 for one node, so rate is fine for years. Size gets us first, at around a terabyte a year, and then I'd move old rows out or partition." That takes twenty seconds to say, and it gives the interviewer three places to push.

It won't work on everyone. The same discussion includes a candidate who reports having "[100% failed interviews by giving that answer](https://news.ycombinator.com/item?id=47247529) when their definition of scale was 10,000!!!! req/sec." Some interviewers have a particular diagram in mind and mark its absence. If you sense that, ask for the load that would justify the diagram: "At what traffic should I design this?" You either get a number that changes the design, or you get the interviewer to agree that the current one is enough.

## The Clock

A design interview is commonly 45 minutes, though some run to an hour, and [Amazon's preparation page](https://www.amazon.jobs/content/en/how-we-hire/sde-ii-interview-prep) describes loops of 55-minute interviews. Published advice on dividing the time disagrees. [Hello Interview's delivery framework](https://www.hellointerview.com/learn/system-design/in-a-hurry/delivery) adds up to somewhere between 32 and 42 minutes. An interviewer who ran dozens of these rounds at Meta [advises no more than 30](https://hackernoon.com/lite/i-led-dozens-of-meta-system-design-interviews-heres-the-right-way-to-prep) for the design itself, so that there is time to talk. What follows is this book's split, and every design chapter is laid out in its order.

| Step | Minutes | What is on the board at the end |
|---|---|---|
| Introductions | 5 | Nothing |
| Requirements | 5 | Three or four functions; numbered non-functional requirements |
| Estimation | 3 | The two or three numbers that decide something |
| Entities and API | 7 | Tables with their keys; endpoints with their failure responses |
| High-level design | 10 | One diagram that serves every function |
| Deep dives | 12 | Two or three requirements proven, including the failure cases |
| Wrap-up | 3 | What breaks first as load grows |

The clock matters because the steps feed one another. A deep dive needs a requirement to defend, and a diagram needs an API to serve. Hello Interview calls failing to deliver a working system "the most common reason that mid-level candidates fail these interviews." Its evidence is its own experience, but the mechanism is easy to believe: twelve pleasant minutes on database choice come out of the only ten you had for the diagram.

Two checkpoints are enough to steer by. By minute 13, counting introductions, you should have finished estimating. By minute 30 there should be a complete diagram, even an embarrassing one. If you are late, cut entities to the key columns and draw. You can add detail to a finished diagram, but you can't deep-dive into a missing one.

For an hour, give the extra time to the deep dives. Don't extend the requirements.

## Requirements That Can Fail

Functional requirements say what the system does: save a link, list my links. Three or four are enough. The rest go on a line that says "Out of scope", which costs one sentence and shows you thought of them.

Non-functional requirements say how well it must do it, and this is where many answers go soft. "It should be scalable, highly available, and low latency" can't be wrong, so it can't guide anything either. Compare "A redirect takes under 100 ms at p99." A design can fail that. It rules out some diagrams and it tells you what to measure.

Put a number in each one and label it on the board: N1, N2, N3. The labels look fussy until the deep dives, when they turn "let me talk about caching" into "N1 is the one this diagram can't meet yet, so let me start there". Every deep dive in this book names the N it serves in its first lines. If you can't name one, you are about to spend three minutes on something you happen to like.

```mermaid
flowchart TB
  P[Prompt] --> F[Functional requirements]
  P --> N[Numbered N-requirements]
  F --> A[Entities and API]
  A --> H[High-level design]
  N --> E[Estimation]
  E --> H
  H --> Q[Which N fails?]
  N --> Q
  Q --> D[Deep dive]
  D --> H
```
Figure 1. Non-functional requirements enter twice: they size the first design, then choose what to examine.

Where do the numbers come from when the interviewer says "you tell me"? Propose one, attach the consequence, and move on:

> "I'll assume a million daily users. If it's ten million, the design below still holds on writes but not on storage. Does a million sound right?"

You have made a decision, shown that you know which way it cuts, and offered a cheap way to correct you. Asking "how many users?" and waiting gives you none of that. The same move works for loss and staleness, which candidates often forget to ask about: "If a machine dies, can we lose the last second of writes?" A product person will answer that question. Nobody can answer "how consistent should it be?"

## A Whole Answer, Small

Here is a complete pass on a deliberately modest prompt: *design a reading list. Users save links and see them later.*

**Requirements.** Two functions: save a link, and list my links, newest first. Out of scope: sharing, full-text search, fetching the pages. After a short exchange with the interviewer, four numbers go on the board:

- **N1.** Saving and listing take under 200 ms at p99, measured at our servers.
- **N2.** 99.9% available, which allows about 43 minutes of downtime in 30 days.
- **N3.** A saved link appears in the user's own list immediately.
- **N4.** If a machine dies, we may lose at most the last second of saves.

N4 is the interesting one. We asked, and the answer was that losing a second of saved links once in a while is annoying and acceptable. For payments it would be neither, and Chapter 6 is a different design because of it.

**Estimation.** Assume a million daily users who save five links and open the list ten times.

| Quantity | Average | Peak (×5) |
|---|---|---|
| Saves: 5 million a day | 57.9/s | 290/s |
| List views: 10 million a day | 116/s | 580/s |

One Postgres primary is good for about 5,000 simple write transactions and 10,000 indexed reads a second, planning numbers that Chapter 2 derives. We are at 6% of each. (A list view reads twenty rows where the planning number assumes one, but there is room for that.) A cache would be protecting a database that has nothing to do. At an assumed 500 bytes per saved link with its indexes, storage grows by 2.5 GB a day, or about 0.9 TB a year. That is the number to watch.

**Entities and API.** One table: `saved_links`(**saved_link_id**, user_id, url, title, created_at, idempotency_key), with an index on (user_id, saved_link_id) for the list and a unique constraint on (user_id, idempotency_key).

| Endpoint | Purpose | Responses worth naming |
|---|---|---|
| `POST /v1/saved-links` | Save a link | 201; a repeat with the same key returns the same row |
| `GET /v1/saved-links?limit=20&cursor=` | List mine, newest first | 200 with `next_cursor` |

The user comes from the token, so neither endpoint takes a `user_id`. If one did, anyone could read anyone's list by editing a number.

**High-level design.** A load balancer, two or three identical API servers, one Postgres primary, and one replica in another zone that takes over if the primary dies. Saves and lists both go to the primary.

**Deep dive: N3 and N4, which want different things from the replica.** The habit is to send reads to the replica. Try it here. A user saves a link, the primary commits, and the app immediately fetches the list. The replica receives changes a moment after they commit, so the list can come back without the new link. The user saves it again. We broke N3 to take 580 reads a second off a machine rated for 10,000, so the replica gets no reads and exists only for failover.

Now kill the primary. The replica is promoted, and any save that committed but had not been copied is gone. As long as the replica stays less than a second behind, that is N4 exactly as we negotiated it. If the interviewer now says "make it zero", we can wait for the replica to confirm before answering each save. That adds about 2 ms, a round trip between zones and a write to the replica's disk, which N1 will never notice. The real price is that saves stop whenever the *replica* is down, unless we run a second one. So a stricter N4 costs us a machine or some of N2, and the interviewer can choose.

**Wrap-up.** "Rates are at 6% of one node. At ten times the users we'd be near 3,000 writes a second, still one primary but no longer comfortable, and storage would grow by 9 TB a year. Size is what breaks first. I'd shard by user before I'd add any cache."

The whole pass has four boxes, and each absent one has a number explaining its absence. This is the shape of a good answer to a small prompt. The later chapters have larger prompts and the same shape.

## Conventions We'll Reuse

Interviewers rarely care whether you write `/v1`. They do care about where identity comes from, what happens on a retry, and what a client sees when it loses a race. The design chapters share one set of conventions, so that we argue about them once.

| Topic | Convention |
|---|---|
| Shape | JSON over HTTPS, prefix `/v1`, plural nouns, snake_case fields |
| Identity | `Authorization: Bearer <token>`; the caller is never taken from the body |
| Values | IDs are strings in JSON, even when they are 64-bit integers in the database; times are RFC 3339 in UTC; money is `{"amount_minor": 10000, "currency": "USD"}` |
| Safe retries | `Idempotency-Key: <client-generated UUID>` on every POST that creates something with a cost, such as a link, a hold, an order, a payment, or a job |
| Pagination | `?limit=20&cursor=<opaque>`; responses carry `items` and `next_cursor`, null at the end |
| Errors | `{"error": {"code": "seat_unavailable", "message": "...", "details": {}}}` |

The idempotency key deserves a sentence more. The client creates it when the user forms the intention, for example when the checkout form opens, and sends the same key on every retry of that intention. A key generated per HTTP attempt protects nothing. A missing key gets 400 `idempotency_key_required`. The same key with a different body gets 422 `idempotency_key_reused`, and a key whose first request is still running gets 409 `request_in_progress`. The three status codes follow an [IETF Internet-Draft](https://datatracker.ietf.org/doc/draft-ietf-httpapi-idempotency-key-header/) (version 09, November 2026), which is still work in progress and not a standard. The error names are ours.

If creating the thing is one local transaction, a unique column on the new row is all the storage a key needs, as in the reading list. When the effect leaves our database, as with a card charge, the key needs a life of its own. Chapter 6 gives it one.

The remaining status codes are used strictly, because each tells the client to do something different.

| Status | Meaning here | What the client does |
|---|---|---|
| 201 / 202 | Created / accepted but not finished | Continue / poll the resource |
| 400 / 404 / 410 | Malformed / unknown / gone | Stop |
| 409 | Conflicts with current state | Re-read, then decide |
| 422 | Key reused with a different body | Fix the client |
| 429 | This caller is over its limit | Wait for `Retry-After`, plus a random delay |
| 503 | We are shedding load | Wait for `Retry-After`, plus a random delay |

## What They Are Watching For

What is the interviewer writing down? Nobody outside knows for certain, because no employer we could find publishes its rubric for this round. Amazon's page is the most detailed hiring-side text among them, and on evaluation it stays general: "Your interviewer will ask questions related to your design, and you should ask questions to complete and validate your design." The more specific descriptions come from former interviewers, many of whom now sell preparation. They agree with one another fairly well, which is worth something, but read them as informed opinion.

Evan King, a former Meta staff engineer and cofounder of Hello Interview, [describes three axes](https://www.hellointerview.com/blog/the-system-design-interview-what-is-expected-at-each-level): breadth, depth, and how much of the conversation you drive. In his account a mid-level candidate has the fundamentals probed, may be somewhat academic about depth, and leads the early steps while the interviewer leads later. For a senior candidate breadth is assumed until something reveals a gap. "I want to see you go deep in around 2 places," he writes, "demonstrating this practical experience." Interviewing.io's guide [says much the same](https://interviewing.io/guides/system-design-interview) about who drives: "as you reach senior levels the expectation shifts to the interviewee."

This is why the clock gives the largest block to deep dives, and why the design chapters give them the most room. A senior candidate who produces a flawless diagram and then waits to be asked something has, on this account, given a mid-level interview.

Two habits are worth unlearning. One is bluffing. Swizec Teller, who has given more than a hundred of these interviews, [writes](https://swizec.com/blog/why-system-design-is-my-favorite-interview/): "If a candidate never says "I don't know" in a system design interview that's a yellow flag." Say it, then say how you would find out.

The other is reciting. You can memorize the eleven designs in this book, and the first follow-up question will find you. Calvin Barker, [writing about interviews he has given](https://www.calvinbarker.com/blog/reflections-and-rantings-from-a-system-design-interviewer), says candidates who follow a delivery framework "tend to come up with better solutions than those who don't", and also that some occasionally struggle to leave it when he asks something the framework didn't expect. Relaying what a model tells you is worse, because then even the first answer isn't yours. Barker's phrase for it is "an LLM's mouthpiece". In [a 2025 survey by interviewing.io](https://interviewing.io/blog/how-is-ai-changing-interview-processes-not-much-and-a-whole-lot), 81% of the FAANG interviewers who answered said they suspected candidates of using AI to cheat. It had 67 respondents, 52 of them from FAANG, and was mostly about coding rounds, so take it as a sign of the mood in the room. Employers differ on whether AI is allowed at all. Ask the recruiter beforehand.

A word on the choice of designs. Ticket booking, chat, payments, ad-click aggregation, and ride-hailing are commonly reported by candidates on [one large prep site](https://www.hellointerview.com/community/questions). The rate limiter, the news feed, and the key-value store are here because of what they teach. If your interview brings something else, the parts should still be useful, and Chapter 14 practices exactly that.

## Before You Read On

Pick a system you have built, one you could describe in your sleep. Set a timer for 45 minutes and answer its prompt as though a stranger had asked: five minutes on requirements, with an N and a number on each; three on arithmetic; then the API, the diagram, and the deep dives.

You may find that the diagram takes four minutes and the numbers take twenty. How many writes a second does your busiest table take at peak? How far behind does the replica run? What did you promise about losing data, and to whom? Write down every question you couldn't answer. That list is the best guide you will get to which chapters to read slowly.

# Chapter 2. Numbers That Change the Design

365 terabytes. That is the ten-year storage estimate in [a careful blog post about URL shorteners](https://saneengineer.com/posts/2026-02-10-url-shortener/index.html) from February 2026: 100 million links a day, 365 billion records, 100 characters each. Multiply it out and you get 36.5 trillion bytes, which is 36.5 terabytes. A factor of ten crept in somewhere between the billions and the tera.

It is an easy slip, and the author is in good company. This is also someone who benchmarks a database before arguing about it. What interests us is how you would notice. Nothing about "365 TB" looks wrong, and in an interview it would go on the whiteboard, and everything after it would be ten times too big.

You catch it by asking what the number is for. Suppose we decide not to let one database grow past 2 TB. Then 36.5 TB means 19 databases and 365 TB means 183. Those are two different projects with two different staffing plans, and saying either aloud makes you go back and check. A number that is attached to a decision gets checked, because the decision looks absurd when the number is wrong.

## Compute What Can Change a Decision

Interviewers disagree about estimation. Hello Interview's guide, [as quoted by Calvin Barker](https://www.calvinbarker.com/blog/reflections-and-rantings-from-a-system-design-interviewer), describes the ritual version: "Many candidates will calculate storage, DAU, and QPS, only to conclude, "ok, so it's a lot. Got it."" Barker himself defends the arithmetic, but his condition is that "calculations should always directly influence your design". The two positions are closer than they sound. Compute a number if it could change what you draw, and skip it otherwise.

The best worked example in print is probably Google's, in the [SRE Workbook](https://sre.google/workbook/non-abstract-design/). The exercise is a hypothetical advertising system that logs 500,000 queries a second at 2,000 bytes each:

500,000 queries/s × 86,400 s × 2,000 bytes = 86.4 TB a day

That is a lot of disk, but Google notes that you could still attach it to one machine. The next line is better. If every log entry were its own disk write, and a hard disk manages 200 writes a second, we would need 2,500 disks simply to keep up. Even ten entries to a write leaves several hundred. One machine is out, and the work has to be spread over many. The estimate has chosen an architecture.

It works in the other direction too. The interview version of the URL shortener asks for 100 million new links a day, about 1,160 writes a second. Bitly's own marketing, cited in the same blog post, says 256 million links and QR codes a month, which is about 99 a second. One Postgres takes Bitly's rate without strain, and the number has just removed a sharded database from the board. The interview version is less comfortable: five times the average is 5,800 a second at peak, and the 36.5 TB is still there.

A few conventions keep the arithmetic honest. They hold for the rest of the book.

- A day is 86,400 seconds and a year is 365 days. Average rate is the daily total over 86,400.
- State the average and the peak, and say which multiple you assumed. Traffic at an even rate all day is a simplification no real system has granted anyone.
- Round to three significant figures once, then keep using the rounded value.
- KB, MB, GB, and TB are powers of ten. KiB and MiB are powers of two.
- Storage is before replication unless we say otherwise.

The peak multiple is usually the weakest number on the board. It is also the one that sizes the hardware, because machines are bought for the busiest minute. This book uses 2.5 to 5 for products that people use through the day and 10 for work that bunches up, such as payments on a sale day or jobs scheduled on the hour. If you have a real traffic graph, use its ratio. If you don't, say the multiple aloud and check whether doubling it would change the diagram. When it wouldn't, nobody needs to argue about it.

For the tenfold slip, write units on every factor and do the powers of ten separately: 365 × 10⁹ records times 10² bytes is 365 × 10¹¹ bytes, or 36.5 × 10¹². *Tera* is 10¹². It takes four seconds longer than doing it in your head.

## How Long Things Take

Most latency tables people quote are descended from one that is well over a decade old. The figures below come from [Simon Eskildsen's napkin-math project](https://github.com/sirupsen/napkin-math), measured in 2026 on current cloud machines. He asks readers to trust the order of magnitude more than the digit.

| Operation | Time | Remember it as |
|---|---|---|
| Random read from memory | 150 ns | Free |
| Random read, local SSD | 200 µs | About a trip across the zone |
| Durable write, network disk | 1 ms | The floor for a commit on cloud storage |
| Round trip, same zone | 0.25 ms | Cheap |
| Round trip, between zones | 1 ms | Cheap once, noticeable ten times |
| Round trip, regions on one continent | 50 ms | A visible part of a page load |
| Round trip, US to Singapore | 200 ms | The whole latency budget |
| Small read from object storage | 100 ms | Never inside a loop |

Two rows missing from the table deserve a paragraph of their own. A cache lookup in Redis takes about 25 µs of server time plus the round trip. A primary-key lookup in Postgres, with the page already in memory, takes about 40 µs plus the round trip. In the same zone that is 275 µs against 290 µs. The user can't tell, and neither can your dashboard.

So why does everyone put a cache in front of a database? Because the database has other work to do. Each lookup the cache absorbs is one that isn't competing with writes on the only machine that can accept writes. For point reads a cache buys throughput and protection of the primary. It buys latency only when the database would have to go to disk or work hard for the answer, or when the cache sits closer to the reader, as a CDN does. That gives us a test before drawing one: which number says the database can't do this by itself? Several designs in this book never find that number.

## What One Machine Holds

These are the planning numbers for the rest of the book. They are deliberately conservative, and they are rules of thumb. The third column says how much weight each will bear.

| Resource | Planning number | Where it comes from |
|---|---|---|
| Postgres primary, simple write transactions | 5,000/s | Vendor benchmark, 2026 |
| Postgres, one contended row | a few hundred updates/s | Follows from commit time |
| Postgres primary-key reads from memory, one node | 10,000/s | Small-instance benchmark, 2026 |
| Redis node, no pipelining | 100,000 operations/s | Redis documentation, rounded down |
| Redis node, usable memory | 50 GB | Our choice, for recovery time |
| Kafka, three brokers | 200 MB/s | LinkedIn 2014 and a vendor test |
| WebSocket connections per host | 100,000 | Production reports, halved |
| S3, per partitioned prefix | 3,500 writes/s, 11,000 reads/s | AWS, December 2026 |

The Postgres write figure leans on [ClickHouse's PostgresBench](https://clickhouse.com/blog/postgresbench) from July 2026. It measured 8,133 transactions a second on a 16-vCPU RDS instance with about 100 GB of data, and 5,092 with about 500 GB. Look at what moved. The hardware was the same and the data was five times larger, and more than a third of the throughput went. ClickHouse sells a competing service, and its own machines with local NVMe reached 28,668 in the same test. So the honest statement is "low thousands to about ten thousand on network disks", and 5,000 sits near the cautious end. Each of those transactions also runs several statements, so a plain insert should do better.

For reads, [Hostim](https://dev.to/pavel-hostim/postgresql-benchmark-aws-rds-vs-hostim-vs-self-hosted-on-hetzner-2026-202) measured 13,261 a second in July 2026 on a two-vCPU instance, so 10,000 is low for a serious machine. That is intentional. Real nodes also run the query someone forgot to index.

Redis documents about [180,000 `SET` operations a second](https://redis.io/docs/latest/operate/oss_and_stack/management/optimization/benchmarks/) without pipelining. Valkey, the open-source fork of Redis, [reported 1.19 million](https://valkey.io/blog/unlock-one-million-rps/) with eight I/O threads and persistence off. If an interviewer objects that 100,000 is out of date, agree, and ask whether the design should rely on the difference. For Kafka, [LinkedIn's 2014 test](https://engineering.linkedin.com/kafka/benchmarking-apache-kafka-2-million-writes-second-three-cheap-machines) reached 193 MB/s on three machines with one-gigabit networking, and an undated [Confluent test](https://developer.confluent.io/learn/kafka-performance/) peaked at 605 MB/s. For WebSockets, Netflix [reported in 2024](https://netflixtechblog.com/pushy-to-the-limit-evolving-netflixs-websocket-proxy-for-the-future-b468bc0ff658) an average of 200,000 per node. Benchmarks reach two million on one host. Production stays well below that, because everyone on a failed host reconnects at once. [S3's read limit](https://docs.aws.amazon.com/AmazonS3/latest/userguide/optimizing-performance.html) was 5,500 until November 2026, and older books and some cached AWS pages still say so.

### The row everyone wants

The second line of that table will do more work than any other in the first half of the book. Why should a database that takes 5,000 transactions a second manage only a few hundred on one row?

A transaction that updates a row holds the row's lock until it commits, and committing means waiting for the log to reach disk. The next writer can't start until then. Hostim's test of RDS with a single client shows the cost: 2.41 ms per transaction, mostly the commit, or 416 a second. A thousand clients that all want the same row form a queue behind one serial committer, and they do little better. More CPUs don't help, and neither do more replicas, since they don't take writes. Sharding doesn't help either, because one row lives on one shard.

A global counter, a "tickets remaining" column, a popular account's balance: when you see one, 5,000 is the wrong number to reach for. The question becomes how to stop everyone needing the same row, and Chapter 5 takes that up.

## How Many at Once

Rates tell you how much work arrives. Pools, threads, and connections are sized by how much work is *in progress*, and one line of arithmetic connects the two. [Little's Law](https://people.cs.umass.edu/~emery/classes/cmpsci691st/readings/OS/Littles-Law-50-Years-Later.pdf) says the average number of items in a system equals the arrival rate times the average time each one spends there.

At 10,000 requests a second and 50 ms each, 500 requests are in flight. Postgres typically allows 100 connections by default. Is that a problem? It depends on what those 50 ms contain. If a request needs the database for 5 ms, then 10,000 × 0.005 = 50 connections are busy on average, and a pool works. If the code takes a connection at the start of the request and holds it while calling somebody else's API, it needs all 500. The traffic is the same and the outcome is opposite, and the only change was the line where the connection is borrowed. That mistake returns in Chapter 6, where the somebody else is a payment processor that takes 1.5 seconds.

The law relates averages. Putting p99 latency into it gives a number that means nothing. An average also says nothing about bursts, so leave headroom above the result.

A different piece of arithmetic governs requests that split into many. Dean and Barroso's [The Tail at Scale](https://www.barroso.org/publications/TheTailAtScale.pdf) supposes a server that is slow for one request in a hundred. Ask one such server and 1% of users wait. Ask 100 in parallel, and wait for all of them, and the chance that at least one is slow is 1 − 0.99¹⁰⁰, which is 63%. The rare case has become the usual case with no server getting any worse. When a design fans one request out to many shards, the user experiences the shards' p99 as something like a median. Either touch fewer shards or be willing to answer without the slowest.

Availability percentages are easier to argue about as minutes. In 30 days, 99.9% allows 43.2 minutes of downtime and 99.99% allows 4.32. A person who is paged, wakes up, and finds a laptop has used the second budget before typing anything, so four nines means failover without a human. Dependencies in series also add up. Two components that must both work, each at 99.9%, give you 99.8%, or about 86 minutes. That is a respectable argument for a box you didn't draw.

## What Ends One Postgres

In January 2026 [OpenAI described](https://openai.com/index/scaling-postgresql/) the PostgreSQL deployment behind ChatGPT's 800 million users: one primary and nearly 50 read replicas, serving millions of queries a second. If you need permission to start with one Postgres, there it is. Quote the rest as well, though. The same post says "With only one writer, a single-primary setup can’t scale writes", and reports that write-heavy workloads that could be sharded were moved to other systems, and that new tables no longer go into that database. It works because they keep things out of it.

Four things end a single primary, and they need different treatment.

| What runs out | How you notice | What to do first |
|---|---|---|
| Connections | Errors while the CPU is idle | Pool them; hold them for less time |
| One row | A few hundred updates/s and a growing queue | Redesign the row; hardware won't help |
| Write rate | Sustained thousands of transactions/s | Batch, move a workload out, then shard |
| Size | Slow restores, slow index builds, falling throughput | Partition and drop old data, then shard |

Size deserves a number, since it is what gives out first in several of our designs. Postgres won't refuse your fifth terabyte. But suppose you have to restore the database from backup, and data comes back at 100 MB/s, a figure assumed here for illustration. Restoring 2 TB takes 5.6 hours, and 5 TB takes 13.9. How long may this system be down while someone waits for a restore? Your answer is the size limit. In this book we start planning the next step at a few terabytes.

**Replicas** come before shards. A replica is a full copy that follows the primary's log. It adds read capacity and a machine to fail over to. It adds no write capacity, because every replica applies every write. And it lags. It is usually milliseconds behind and occasionally much more, so a reader sent to a replica may not see what they just wrote. Chapter 3 follows one such reader into real trouble.

Lag also matters when the primary dies, because a commit that no replica had received is gone. So the Postgres databases in Chapters 3 to 13 wait: a write is acknowledged once a synchronous standby, a replica in another zone, has it on disk. A single standby would stop all writes whenever it was down, so we run two and wait for either, which makes every database three machines.

The acknowledgment then proves that one of the two has the commit, and failover has to find out which. First cut both off from the old primary, which may be slow rather than dead, so that it can't acknowledge anything more. Then compare their logs and promote the longer one. If only one can be reached, don't promote it automatically, because the other may hold commits it has never seen. Writes stay down until the second standby, or the old primary, is back to compare.

The wait costs about 2 ms: a round trip between zones, then the standby's disk. Commits wait side by side, so 5,000 a second still holds. A single contended row does feel it and drops from 416 a second to about 230, which is still a few hundred. The reading list in Chapter 1 skipped all this, because its N4 allowed it to lose a second.

**Sharding** splits the rows among several primaries by a key, such as the account. Each shard then takes its own part of the writes and the data. What you lose is everything that used to be easy across keys: joins, unique constraints, transactions. [Notion](https://www.notion.com/blog/sharding-postgres-at-notion) sharded in 2021 into 480 logical shards on 32 physical databases, 15 on each, so that growing later means moving whole logical shards instead of rehashing rows. [Figma](https://www.figma.com/blog/how-figmas-databases-team-lived-to-tell-the-scale/) went the same way and chose not to support atomic transactions across shards, leaving product code to handle the failures. In an interview, the shard key matters more than the word "shard". Say which key you would use, which queries it keeps on one machine, and which one it breaks.

## Refuse or Answer

Once data has more than one copy, the network between the copies can fail, and a request will arrive on the wrong side of the break. The server has two choices. It can refuse, because it can't check with the others. Or it can answer from what it has and accept that the answer may be wrong. That choice is what the CAP theorem is about. Gilbert and Lynch proved in 2002, and [reviewed a decade later](https://groups.csail.mit.edu/tds/papers/Gilbert/Brewer2.pdf), that during a partition no system can both answer every request and behave as though there were a single up-to-date copy.

"Pick two of three" is the popular summary, and Eric Brewer, whose conjecture it was, [later said](https://www.infoq.com/articles/cap-twelve-years-later-how-the-rules-have-changed/) that it "was always misleading". Partitions happen to you; you don't get to decline them. He also notes that they are rare, and that the choice needn't be made once for a whole system. His example is a cash machine that has lost contact with the bank. It can keep dispensing up to a limit and settle the difference later.

So ask it per operation. For a seat purchase during a partition we refuse, since selling a seat twice is worse than an error page. For the list of events we answer, and a slightly stale list hurts nobody. The two sit side by side in the same product. "This is an AP system" is an answer to a question the interviewer should not have asked. "Purchases refuse and browsing answers" is a design.

The rest of the time there is no partition, and there is still a price. Daniel Abadi's [PACELC](https://www.cs.umd.edu/~abadi/papers/abadi-pacelc.pdf) formulation adds the missing half: if there is a partition, choose between availability and consistency; else, choose between latency and consistency. Waiting for a copy in another zone costs about 2 ms per write. Waiting for one across the continent costs 50 ms, every time, on days when nothing is broken. That is usually the real reason a system replicates asynchronously, and it is the reason to give. Chapter 9 applies both questions to a store with three copies of everything.

## Spreading the Work

Every diagram in this book has several copies of each stateless service, and something has to choose among them. A layer-4 load balancer forwards connections without reading the requests inside them. A layer-7 balancer reads each request, so it can route by path, retry, and spread requests individually. The difference shows with long-lived connections. A WebSocket is balanced once, when it opens, and stays put however busy its host becomes. That will matter in Chapter 10.

For choosing a host, sample two at random and take the one with fewer requests in flight. [Mitzenmacher's analysis](https://www.eecs.harvard.edu/~michaelm/postscripts/tpds2001.pdf) of an idealized queueing model shows that the second choice improves the expected time in the system exponentially over purely random placement, while a third adds only a constant factor.

Health checks remove a host after several failures in a row. Keep them shallow. A check that asks "can you answer?" catches a dead process. A check that also queries the database can fail on every host together when the database is slow, and the balancer may then remove your entire fleet over a problem none of them has. [Amazon's advice](https://aws.amazon.com/builders-library/implementing-health-checks/) is to let the balancer act only on faults local to one server. As a last guard, if every host looks unhealthy, distrust the check and send traffic to all of them. AWS's balancers do this and call it failing open.

## One Question for Any Number

There are about thirty numbers in this chapter, and nobody expects you to recite them. Interviewers accept a rough capacity if you say that it is rough and what it assumes. Eight or ten will stick after you have used them a few times: 86,400 seconds, 5,000 writes, 10,000 reads, a few hundred on one row, 1 ms between zones, 50 ms between regions.

What helps more is a test you can apply while the marker is still in your hand. Whenever you are about to compute something, or have just been given a figure, ask: *if this were ten times larger, what would I draw differently?* If the answer is "nothing", leave it off the board and use the minute elsewhere.

# Chapter 3. URL Shortener: A Redirect You Can Take Back

A URL shortener isn't really about making things short. The short code is a row key, and any scheme that fits in seven characters will do. What the service sells is a promise: for years to come, this address will lead there, quickly, for anyone who asks. And the person who made the link must be able to break that promise on short notice, because the page moved, or the campaign ended, or the link turned out to lead to malware.

The two halves pull against each other. To keep the promise quickly, you let copies of the answer spread across the world. To break it, you have to get every copy back. Most of the design is a negotiation between them, and it turns out to need surprisingly little hardware. We'll serve a billion redirects a day from one database and a CDN.

## Requirements

### Functional

The prompt is usually one line: "Design something like Bitly." A few questions settle the scope. Can users choose their own code? Yes, an alias. Can links expire? Yes. Can they be withdrawn? The interviewer may not have thought about it, and it is the question that shapes the design, so ask.

- Create a short link for a long URL, optionally with an alias and an expiry.
- Follow a short link to its destination.
- Disable a link.

Out of scope: editing a destination, user accounts, and the click dashboard. Chapter 13 is about counting clicks.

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

Some interviewers hand you the classic figure of 100 million new links a day. That is 1,160 writes a second on average, which one primary can take, but 5,800 at the same ×5 peak, which is more than we plan for, and 55 TB after five years. You shard by code from early on, and the rest of the chapter stands.

The 90% deserves suspicion, since everything rests on it. If the hit rate were 80%, the origin would see 11,600 reads a second at peak, more than one node's worth, and we'd add a replica.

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
flowchart TB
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

A visitor asks for `/q7Rk2Zb`. If the nearest CDN location has the answer, it returns a 302 and we never hear about it. Otherwise the request reaches the link service, which looks the code up on a replica and answers with headers that say how long the CDN may keep the reply. Creating and disabling go to the primary. There are two replicas, and either can carry the 5,800 reads alone, so losing a machine doesn't touch N2. A commit waits until one of them has it on disk, so a link we answered 201 for survives the loss of the primary. Having a change on disk is a step before showing it to readers, and that gap will matter below.

Look at N1 again with the hit rate in mind. If 10% of redirects miss, the 99th percentile *is* a miss. A fast edge can't rescue it, and the slow path has to fit in 100 ms by itself. On one continent it does: a 50 ms round trip between regions, plus a few milliseconds for the lookup, provided the CDN keeps its connections to us open. From Singapore to a US origin the round trip alone is 200 ms. To make the same promise to a second continent, we'd put a replica and a copy of the service there.

Clicks aren't counted here. The CDN already logs every request it serves, including those we never see, and a pipeline like the one in Chapter 13 can turn the logs into a dashboard. When a count decides somebody's bill, that chapter keeps the redirect out of the cache instead.

One operational number matters more than request latency: the time from a `DELETE` to its completed CDN purge. Alert when it passes 60 seconds, because at that point N3 is already broken for somebody. A purge API that begins failing quietly produces no slow requests and no errors for visitors, so nothing else on the dashboard will tell you.

## Deep Dive: Choosing the Code

There are four usual ways to produce a code, and N5, which says that codes can't be enumerated, eliminates them faster than taste does.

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

Random it is. But the statement above goes wrong when a retry and an alias meet, and it is a good case to raise yourself. Suppose the owner requests the alias `spring-sale`. The row is inserted, and the response is lost on a bad connection. The client retries with the same `Idempotency-Key`. The code already exists, so `ON CONFLICT (code)` quietly returns no rows. If the service reads "no rows" as "alias taken", it tells the owner that someone else has their alias. The someone else is them.

So on zero rows, look up `(owner_id, idempotency_key)` before concluding anything. If that row exists, this is a retry: compare the stored URL, expiry, and any requested alias with the request, return the original link when they match, and 422 when they don't. Only then is it a collision, meaning a new draw for a random code and 409 for an alias. With a random code the retry looks different, because the second attempt draws a different code. The code doesn't conflict, but the unique constraint on the key does, and PostgreSQL raises error 23505. The remedy is the same lookup.

There is one more thing to say about N5. Random codes can't be walked, but they can be guessed. At 0.52% occupancy, a script trying random codes finds a live link every 190 or so attempts. An eighth character makes that one in about 12,000 and costs every user a keystroke. We'd rather keep seven, put a rate limit on callers who collect 404s (Chapter 4), and tell customers plainly that a short link is not an access control.

## Deep Dive: 301 or 302, and Who May Keep It

The usual interview answer is that 301 is permanent and saves load, while 302 is temporary and keeps your analytics. That is half of it. The status code sets a default. The `Cache-Control` header sets the policy, and N1 and N3 both depend on that policy.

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

This comparison is our own judgment; no employer we know of publishes a rubric for it.

A solid mid-level answer reaches Figure 1, probably with a Redis cache in it, picks a code scheme, handles collisions with a unique constraint, and knows what 301 and 302 mean. If the interviewer asks about disabling links, it finds the browser-cache problem after a hint.

A senior answer does three further things without being led. It asks early whether links can be withdrawn, because the answer decides the caching. It notices that a 90% hit rate leaves p99 on the miss path. And it treats the commit and the purge as two events with a gap between them, then goes looking for what can happen in the gap. Figure 2 comes from one habit: asking what a stale replica could do to each cached answer.

If you are asked about analytics, mention that CDN logs arrive late and in batches, and that this suits a dashboard. If you are asked for custom domains, the key becomes (domain, code) and little else changes.

Before you put the marker down, say which box is missing. There is no Redis between the service and the database. A replica can answer 10,000 lookups a second and we send it 5,800 at the busiest moment, so a cache would save about 15 µs of server time on requests that spend 50 ms crossing a continent. Watch the CDN hit rate. At 80% we add a replica. If it fell to 50%, the origin would face 29,000 reads a second at peak, which takes three replicas and a spare, and then the comparison between two more replicas and one Redis node would be worth making.

# Chapter 4. Rate Limiter: Saying No in Two Milliseconds

Pokemon GO launched in 2016 to nearly fifty times the traffic its makers had estimated. They had load-tested, but only to five times their most optimistic guess. Servers began returning errors, and the game did what its code told it to do with an error: retry at once, and after that retry at a fixed interval. Phones that had failed together now came back together. Google's [account of the launch](https://sre.google/workbook/managing-load/) says the errors "served to effectively synchronize client retries", and that the resulting spikes reached twenty times the previous global peak.

The refusals had created more work than the original requests. So a system that says no has two jobs. It has to refuse cheaply and correctly, and it has to shape what the refused client does next. Most interview answers cover the first and stop. We'll do both.

## Requirements

### Functional

"Design a rate limiter for our API." Ask who is being limited (an API key, a user, an IP address), whether bursts are allowed, and what should happen when the limiter itself is broken. That last question gives the best conversation.

- Limit each API key according to a policy: a sustained rate and a burst size.
- Refuse a request over the limit, and say when to come back.
- Let operators change a policy without a deployment.

Out of scope: defense against volumetric attacks, which belongs at the network edge, and billing quotas, which need exact counts.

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

Every request is one operation that reads and writes a counter. One Postgres primary at 5,000 simple writes a second would be eight times too small for the average. That holds for this prompt. If the biggest installation has twenty users at a time, put a token-bucket table in Postgres and go home.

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
flowchart TB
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

The sliding log stores the time of every request and counts those in the last 60 seconds. It is exact, and it costs up to 600 entries of about 50 bytes. It adds up to 30 KB for a busy key and 30 GB for a million of them, to answer a yes-or-no question.

Cloudflare's [2017 design](https://blog.cloudflare.com/counting-things-a-lot-of-different-things/) sits neatly between the two. Keep one counter for this minute and one for the last, and weight the last by how much of it still overlaps the sliding window. In their example the limit is 50 a minute, the previous minute saw 42 requests, and 15 seconds into this one there have been 18. The estimate is 42 × 45/60 + 18 = 49.5, just under the limit. Across 400 million requests, they found 0.003% wrongly allowed or refused.

A token bucket holds up to 100 tokens and gains 10 a second. Each request takes one, and an empty bucket refuses. It needs two numbers, the tokens and the time they were last counted, because the refill can be computed when someone asks. [Stripe described using it](https://stripe.com/blog/rate-limiters) in 2017. It also fits how people use APIs: a page that fires twenty calls at once and then goes quiet is fine, while a loop that never stops settles at 10 a second. The price is that a full bucket plus a minute of refill lets 700 requests through in some 60-second windows. Write that in the documentation, or a customer will find it and report a bug.

We take the token bucket. If the contract said "never more than 600 in any minute", the two-counter estimate would be the better fit.

## Deep Dive: Two Gateways, One Token

The other half of N2 is a race. The obvious implementation reads the bucket, computes the refill, decides, and writes the bucket back. It passes every test you run from one machine.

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

Redis is unreachable, or it is taking 40 ms. N3 says that the API stays up, and N1 says that the answer is due in 5 ms. What does the gateway do with the request in its hand?

Letting everything through is the usual answer, called failing open. It keeps the API up. It also removes all protection at a moment when something is already wrong, and an attacker who can slow your Redis has found the off switch. Refusing everything, or failing closed, turns the loss of a helper into the loss of the product.

For ordinary policies we do something in between. After 5 ms the gateway stops waiting and uses a bucket in its own memory with one twentieth of the limit, because there are twenty gateways: capacity 5, refill 0.5 per second. If a client's requests are spread evenly, the local buckets add up to about the original policy. No client can exceed that sum. Each switch does hand out an extra burst: the local buckets start full, and the Redis bucket has refilled by the time we go back to it.

The weakness is in "spread evenly". A client that keeps one connection open to one gateway gets a twentieth of its limit and is refused for traffic it is entitled to. A balancer that spreads requests rather than connections helps (Chapter 2). An export with a cost of 50 can't pass a bucket that holds 5, so it is refused until Redis is back. Some customers will still notice. That is the cost, and it is better than either extreme for the minutes it lasts.

For some policies a twentieth is the wrong answer. A limit on login attempts is a security control, and a limit on sending paid text messages is a spending control. Those carry `on_store_failure = 'deny'`. During a Redis outage nobody new logs in, while people already signed in carry on. Say this aloud in an interview and let the interviewer object. A business might well prefer the opposite, and then it is one column in a table.

Two costs remain. While Redis is timing out, each check holds its request for the full 5 ms, so after a run of failures the gateway should stop asking for a second or so, and then try a single request. And a check that timed out may still have run and taken its token. We won't go looking for it. One lost token is harmless, but a call that may or may not have happened will be far less harmless in Chapter 6.

## Deep Dive: What Refused Clients Do Next

N4 says that refusals don't multiply the load. To see how they could, suppose a database can take 300 queries a second and normally gets 280. Every client that sees a failure retries once, a second later. The network drops for ten seconds and recovers. The trigger is gone, so the system should be too, back to normal. It isn't. Each second now brings 280 new requests and 280 retries of the previous second's failures. Against a capacity of 300, those 560 fail too, and the load stays at 560 until somebody intervenes.

The example comes from [a 2021 paper](https://sigops.org/s/conferences/hotos/2021/papers/hotos21-s11-bronson.pdf) by Bronson and colleagues, who call this a **metastable failure**: the outage outlives its cause because the system's reaction to it keeps it going. In [a follow-up study](https://www.usenix.org/system/files/osdi22-huang-lexiang.pdf) of 21 publicly reported incidents, retries sustained more than half.

Layers make it worse. If a request passes through five services and each tries its call three times, a failing database at the bottom receives 3⁵ = 243 attempts for one click, [an example AWS uses](https://aws.amazon.com/builders-library/timeouts-retries-and-backoff-with-jitter/). So the retry policy for this book has a shape as well as numbers.

| Situation | Attempts | First delay (base) | Longest delay (cap) |
|---|---|---|---|
| Call between services | 3 in total | 100 ms | 2 s |
| WebSocket reconnect | Until connected | Random over 0-30 s, then base 30 s | 120 s |
| Background job | 5 in total | 10 s | 1 hour |

The wait before retry *n* is random between zero and min(cap, base × 2ⁿ⁻¹). This is exponential backoff with **full jitter**. Exponential growth reduces the load, and the randomness breaks up the crowd. Pokemon GO's clients had a delay but no randomness, so they stayed in step.

Backoff alone wouldn't save the database in our example, since each request is still retried eventually. Two rules cap the total. Only one layer of the stack retries, and the others pass the error up. And retries may be at most 10% of what a client sends, a budget [Google's SRE book describes](https://sre.google/sre-book/handling-overload/). With it, 280 requests a second become about 308 instead of 560. That is still slightly over 300, but the overload is small, and the system can climb out once new traffic dips below about 270. Without the budget it would have to fall below 150.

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

It doesn't, for large limits. A gateway can take 50 tokens at once from the bucket of a customer who is allowed 5,000 a second, spend them from memory, and return for more. One operation replaces fifty. The cost is precision, because tokens held by one gateway are unavailable at the others. For our 100-token policy it would be foolish. With 200 gateways, the first two to ask would empty the bucket. Batching belongs to the few big callers, who are also the ones generating the load. DynamoDB does something related: a [global service built on token buckets](https://www.usenix.org/system/files/atc22-elhemali.pdf) hands out capacity for a whole table, with separate caps close to the storage.

One key is the other thing that breaks. Its bucket lives on one shard, so a runaway script sending 50,000 requests a second triples that shard's load, though nearly every request is refused. A refusal still costs an operation. Let the gateway remember it: until `retry_after_ms` has passed, refuse that key from memory. For requests of the same cost this is safe, because other traffic can only drain the bucket further in the meantime, and it turns the most abusive caller into the cheapest one to serve.

With a second region, keep the buckets separate and give each region its own limit. A shared bucket would add a 50 ms round trip to a check that is allowed 2.

All through this design we have forgiven small errors. A failover admits a few extra requests, the fallback refuses a few it shouldn't, and nobody files a complaint. The structure was still sound: check and act in one step, in the place that owns the number. Now suppose the bucket holds one token, the token is seat A-14 on Saturday night, and it can never be refilled. Which of our compromises would you keep?

# Chapter 5. Ticket Booking: One Seat, Many Buyers

At 10:00:00 the sale opens. Two people have the seat map of the same arena on screen, and both of them want A-14, front row, center aisle. They press the button within the same few milliseconds. Two requests arrive at two different servers, and each server asks the database whether A-14 is free. It is free, so both servers are told yes.

What happens next is half of this chapter. If both servers write "sold", two people will meet at A-14 on the night of the show, and the venue will have to sort out what the database could not. If the servers are too careful, everyone waits in line behind one lock while the clock runs, and the sale that should take ten minutes takes an hour.

Around this small race there is a much larger one. A million people have come for 20,000 seats. The database can be right about A-14 and still fall over because of the 970,000 people who were never going to get in. An interviewer who asks for a ticketing system usually wants to see both problems, and wants to see that you know they are different. The first is solved in one SQL statement. The second is solved before the request gets anywhere near SQL.

## Requirements

A candidate might start by asking what kind of seats we sell. "Numbered seats, standing room, or both?" Both, says the interviewer. "Do buyers pick the seat, and is it theirs while they pay?" Yes, for a while. "How long?" You propose ten minutes, and the interviewer accepts. "Is this an ordinary Tuesday or the big on-sale?" Design for the on-sale.

### Functional

- See the seat map of an event, with free and taken seats.
- Hold specific seats, or a number of places in a standing section, for 10 minutes.
- Pay for a hold and receive a confirmed order.
- Release a hold, or let it lapse.

### Non-Functional

- **N1.** A seat is never sold to two orders. The allowed number is zero.
- **N2.** A buyer who asks for a hold gets a yes or a no in under 300 ms at p99, during an on-sale.
- **N3.** The system survives 1,000,000 people arriving for one event.
- **N4.** An abandoned hold frees its seats within 10 minutes, plus the one attempt that claims them.
- **N5.** The seat map we serve is at most 2 seconds old.

Out of scope: event search, dynamic pricing, resale, seat recommendations, and stopping bots beyond giving each account one place in line.

N5 deserves a remark while you are writing it down. The map is allowed to be wrong for a moment, because the map doesn't sell anything. Only the hold does. Saying this early lets you cache the map without a debate later.

## Estimation

| Assumption | Value |
|---|---|
| Tickets sold, whole platform | 500,000 a day |
| One large on-sale | 20,000 seats, 1,000,000 people |
| Average order | 2 seats |
| Target time to sell out | 10 minutes |
| Admitted visitors who buy | 1 in 3 |
| Average visit | 5 minutes |
| Hold attempts per visitor | 3 |

The platform total is 5.79 tickets a second. Nothing in this design is decided by that number, so we leave it and look at the one event.

20,000 seats at 2 per order make 10,000 orders, and over 600 seconds that is 16.7 orders a second. This is a tiny write load. The trouble is the crowd. If a million people press "hold" during the first 10 seconds, we get 100,000 attempts a second, twenty times the 5,000 simple write transactions we allow a Postgres primary in Chapter 2. Worse, most of those attempts aim at the same few front rows, and for one contended row our planning number is only a few hundred updates a second.

Now turn it around and ask how many people we *need* inside. One visitor in three buys, so 16.7 orders a second needs 50 visitors a second. With three attempts each, that is 150 hold attempts a second. By Little's Law, 50 arrivals a second staying 300 seconds means 15,000 people inside at any moment. If each of them polls the seat map every 5 seconds, that is 3,000 reads a second, small enough for a cache in front of one database.

The arithmetic has decided the design. We can build something that takes 100,000 contended attempts a second and answers no to nearly all of them, or we can let 50 people a second through a door. We'll build the door.

## Entities and API

| Entity | Key columns |
|---|---|
| `event_seats` | **event_id, seat_id**, status (`available`, `held`, `sold`), hold_id, hold_expires_at, order_id |
| `ga_units` | **event_id, section, unit_no**, then the same status columns |
| `holds` | **hold_id**, event_id, user_id, seat_count, idempotency_key, status (`active`, `converted`, `released`, `expired`), expires_at; unique (user_id, idempotency_key) |
| `orders` | **order_id**, hold_id (unique), user_id, status, amount_minor, currency, idempotency_key; unique (user_id, idempotency_key) |

`ga_units` is for general admission, the standing section. It has one row per place, which looks wasteful until we get to its deep dive.

| Endpoint | Purpose | Responses |
|---|---|---|
| `POST /v1/events/{event_id}/queue-tickets` | join the waiting room | 201 |
| `GET /v1/queue-tickets/{id}` | position in line | position, later `admission_token` |
| `GET /v1/events/{event_id}/seats` | seat map | 200, up to 2 s old |
| `POST /v1/events/{event_id}/holds` | hold `seat_ids`; needs `Admission-Token` | 201 `{hold_id, expires_at}`, 409 `seat_unavailable` |
| `DELETE /v1/holds/{hold_id}` | release early | 204 |
| `POST /v1/orders` | pay: `{hold_id, payment_method_token}` | 202 |
| `GET /v1/orders/{order_id}` | order status | 200 |

Holds and orders carry the `Idempotency-Key` header from our API conventions, and the unique columns store it. If a phone loses the response and sends the request again, the insert hits the unique constraint and we return the hold that already exists. A repeated queue ticket is harmless anyway, because there is one per user and event.

`POST /v1/orders` answers 202, accepted but not finished. We are about to depend on a payment processor, and we don't get to decide how long it takes.

## High-Level Design

```mermaid
flowchart TB
  B[Buyer] --> E[Edge waiting room]
  E --> K[Booking service]
  K --> M[(Seat map cache)]
  K --> D[(Booking Postgres)]
  K --> P[Payment service]
  P -.-> T[[payments.events]]
  T -.-> K
```
Figure 1. The crowd stops at the edge; only admitted buyers reach the booking service.

Follow one buyer. She joins the waiting room and polls for her position. That poll is answered at the edge and costs the booking service nothing. When her turn comes she receives an admission token, a signed statement that this user may shop for this event until a given time. The booking service checks the signature and lets her in.

She loads the seat map, which comes from a cache refreshed once a second, and picks A-14 and A-15. `POST /holds` runs one short transaction: insert the hold, mark both seats. She has 10 minutes. `POST /orders` checks that the seats still carry her hold, inserts an order in state `pending_payment`, and commits. Only then does the booking service call the payment service, which we build in Chapter 6. The result comes back as an event on `payments.events`, and a consumer confirms the seats and the order together in a second short transaction.

Seats, holds, and orders live in one Postgres database, because "this seat is held by that hold and sold to that order" has to change in one step. At 150 hold attempts a second one primary is nowhere near its limit, and it could serve many ordinary events at the same time. What ends the simple design is one popular event without a door in front of it. If you ever do outgrow the machine, shard by `event_id`: no transaction here touches two events.

One detail about that primary matters for N1. If it dies and we promote a replica that is a second behind, the last second of sold seats becomes available again. So commits wait for a standby and failover promotes the longer log, as Chapter 2 laid down. The extra 2 ms isn't up for negotiation.

To know whether N1 is holding, don't watch latency. Run an audit query every few minutes that counts sold seats without exactly one matching confirmed order, and confirmed orders with fewer seats than their hold asked for. The alert threshold is anything above zero, and it wakes somebody up, because each hit is a person who will arrive at an occupied seat or a customer who paid for nothing.

## Deep Dive: Holding A-14

N1 allows no seat to be sold twice. Start with the code most of us would write first: read the seat, check it in the application, write it back.

| Time | Server for Ana | Server for Ben |
|---|---|---|
| 1 | reads A-14: `available` | |
| 2 | | reads A-14: `available` |
| 3 | writes `held`, hold 9001 | |
| 4 | commits, answers yes | |
| 5 | | writes `held`, hold 9002 |
| 6 | | commits, answers yes |

Both updates are valid SQL and both transactions commit. Wrapping each side in `BEGIN` and `COMMIT` doesn't help at Postgres's default isolation level, READ COMMITTED, because Ben's write never says what it believed when it started. By time 5 his server's knowledge is out of date, and nothing in the statement lets the database notice.

One repair is optimistic: put a `version` column on the seat, and write with "where version is still 7". Ben's update matches zero rows, and his server knows it lost. The idea goes back to [Kung and Robinson's 1981 paper](https://www.eecs.harvard.edu/~htk/publication/1981-tods-kung-robinson.pdf), which is frank about the assumption underneath. Optimistic methods "rely for efficiency on the hope that conflicts between transactions will not occur." In the first minute of an on-sale, conflicts are the normal case. For a named seat the loser at least has nothing to retry, because A-14 is gone and the right answer is no. The version column has a smaller flaw too: any change to the row bumps it, so an edit that has nothing to do with availability can make a buyer lose.

What Ben's server really wants to say is "take it if it is still free". So say that, in the same statement that writes:

```sql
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
```

`FOR UPDATE` takes a row lock on each seat that passes the condition. Suppose Ana's transaction has A-14 and A-15 and hasn't committed yet, and Ben asks for A-15 and A-16. Ben's statement stops at A-15 and waits. When Ana commits, Postgres looks at the new version of the row, finds that it no longer satisfies the `WHERE` clause, and drops it. We ran exactly this on PostgreSQL 18: Ben's statement came back with one row, A-16.

That one row is dangerous. Ben asked for two seats together, and he got one of them. The statement succeeded as far as SQL is concerned, so the application has to compare the number of rows returned with the number of seats requested. Fewer means roll back, which also removes the hold row inserted a moment earlier, and answer 409 `seat_unavailable`. All of the seats or none of them is a rule you enforce with a count.

The `ORDER BY` looks decorative and isn't. If Ana asks for A-14 then A-15 while Ben asks for A-15 then A-14, and each lock is taken in the order requested, they can end up holding one seat each and waiting for the other. Postgres detects such a deadlock and kills one of the transactions, but by default it only starts looking after a full second, and N2 allowed 300 ms. When everybody locks in `seat_id` order, the second buyer waits at the first shared seat while holding nothing the first one needs. In our test, 720 holds from 12 sessions asking for the same three seats in opposite orders produced no deadlocks.

A waiting buyer waits only as long as the winner's transaction stays open, so N2 depends on keeping it short. The mistake to avoid is calling the payment processor inside it. A Stack Overflow question from 2016 about [transactions and locks](https://stackoverflow.com/questions/40749730/how-to-properly-use-transactions-and-locks-to-ensure-database-integrity) shows a checkout doing this, and the pattern looks tidy: lock, charge, record, commit. With a processor that takes 1.5 seconds, everyone behind that lock has missed N2 before the charge is done.

You may be asked why there is no distributed lock in Redis. The seat's truth is in Postgres, so a lock elsewhere is a second opinion that can expire, or be lost in a failover, while the first server still believes in it. One commenter on Hacker News described trying Redis locks for ticket campaigns and [ending up with Postgres](https://news.ycombinator.com/item?id=41895613): "Our "distributed lock" was just a composite UPDATE statement using some Postgres-specific features." Prefer a conditional statement in the store that owns the data, then row locks in a short transaction. Work that has to happen outside the database needs something more, and Chapter 7 gets to it.

## Deep Dive: The Standing Section and the Hot Row

This is N2, for the part of the arena where nobody cares which place they get. The floor has a capacity, so the natural model is a counter: `remaining`, decremented by 2 if at least 2 are left. It's a conditional update and it never oversells. Is anything wrong with it?

Every buyer updates the same row. Row locks are held until commit, so the buyers go through one at a time, however many CPU cores the database has. That is a *hot row*, and its ceiling is one divided by how long each transaction keeps the lock.

We measured the effect on a laptop: PostgreSQL 18.7 in Docker on an Apple M2 Pro, pgbench with 32 clients, two runs of 8 seconds per variant. Each transaction slept 5 ms while holding its lock, to stand in for the application's round trips.

| Model | Transactions/s (two runs) | Average latency |
|---|---|---|
| One counter row | 136 and 139 | about 230 ms |
| One row per place, two rows per buyer | 5,562 and 5,190 | about 6 ms |

Read the ratio, about 40 times, and forget the absolute values; they belong to that laptop and that sleep. The latency column is the interesting one. A single transaction took about 7 ms, and the other 220 or so were spent in line behind 31 competitors. The *average* had already used up most of N2's 300 ms, with only 32 buyers.

The faster model gives each place its own row and tells the database not to wait:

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

`SKIP LOCKED` means "if someone else has this row, pretend it isn't there". With the first buyer's transaction still open on places 1 and 2, the second buyer got 3 and 4 in 2 ms. We then sent 500 buyers of two places each at 1,000 places over 50 connections. All 500 succeeded, and every hold had exactly two places.

Shopify describes the same move in a [2026 post on inventory reservations](https://shopify.engineering/scaling-inventory-reservations): "Instead of one row per item with a quantity column, we use one row per sellable unit." They run MySQL, and they came from Redis counters, which handled the concurrency well. What Redis couldn't give them was one atomic step covering both the reservation and the permanent record of the sale. They also found that their real ceiling was how long each connection was held, not CPU.

With the waiting room in front, this section sees at most 150 attempts a second, so a counter with very short transactions might survive. I would still use rows, for a reason that has nothing to do with speed. A counter can't say *whose* two places were taken. When a hold expires, some process must add 2 back, exactly once, even if that process crashes halfway. With rows, the expired places are simply claimable by the next buyer. The price is storage and index entries for every place, plus a query that must walk past the sold ones as the section fills. An index covering only unsold places keeps that walk short.

`SKIP LOCKED` has an awkward edge. Near the end, a buyer may get fewer than two rows because the last places are locked by someone whose transaction is about to roll back. "Fewer rows than I asked for" therefore means "nothing I can take right now", which is weaker than "sold out". Roll back, try once more after a few milliseconds, and say "sold out" only when a plain read shows no place that is available or held. And use it only where places are interchangeable. For a buyer who wants A-14, skipping A-14 is no help.

## Deep Dive: The Payment That Arrives Late

N1 and N4 pull in opposite directions here. Holds must expire, or abandoned carts would lock up the arena. Payments take as long as they take. Sooner or later somebody's payment succeeds after their hold has run out.

Start with who does the expiring. The tempting answer is a background job that wakes up every minute and frees old holds. Then N4 depends on that job being alive during the busiest ten minutes of the year. Look again at the condition in both statements above: `status = 'held' AND hold_expires_at <= now()`. The next buyer's own statement treats an expired hold as free. No cleanup has to run first, and that is why N4 says "plus one attempt". The seat map applies the same rule when it is drawn. A sweeper still runs, to mark old rows in `holds` as `expired` for support staff and reports, and it leaves the seats alone. The reason for that restraint comes next.

Now the payment. Ana holds A-14 and A-15 as hold 9001 and presses pay at 9 minutes 50 seconds. The processor is slow. The event `payment.succeeded` reaches us at 10 minutes 20 seconds. What should the confirming statement check?

The obvious answer is that the hold is still valid, meaning `hold_expires_at > now()`. By that rule Ana loses, we refund her, and the two seats go back on sale. But nobody else had asked for them. We've turned down a paid order for a seat that is empty, because of a clock. Here is the statement we use:

```sql
UPDATE event_seats
SET status = 'sold', order_id = 5001, hold_expires_at = NULL
WHERE event_id = 7001 AND hold_id = 9001 AND status = 'held'
RETURNING seat_id;
```

It asks whether the seats still carry Ana's `hold_id`, and says nothing about time. Expiry makes a seat *claimable*. Only a new claim, which overwrites `hold_id`, takes it away. (An `UPDATE` promises no lock order, so first lock the same rows with `ORDER BY seat_id FOR UPDATE`; otherwise this can deadlock with a claim on the expired pair.) The three possible outcomes, as observed on PostgreSQL 18:

| Situation when the payment arrives | Rows returned |
|---|---|
| Hold still live | 2: confirm |
| Hold expired, nobody claimed the seats | 2: confirm |
| Hold expired, Ben now holds A-15 as 9002 | 1: roll back and refund |

If the sweeper cleared `hold_id` on expired seats, the second row of that table would become a refund as well, for no reason except that a cleaning job ran at a bad moment. So the sweeper doesn't.

The third case is the unpleasant one. Ana paid, and one of her seats belongs to Ben. The count check catches it: one row back, but `seat_count` says two. We roll back, and a new transaction moves the order from `pending_payment` to `refunding`. We don't keep A-14 for her, because she bought a pair. The order is what remembers how far we got:

```mermaid
stateDiagram-v2
  state "pending payment" as pending_payment
  [*] --> pending_payment
  pending_payment --> confirmed: paid, seats still ours
  pending_payment --> refunding: paid, seats lost
  pending_payment --> cancelled: no payment in progress
  cancelled --> refunding: paid after all
  refunding --> refunded: refund succeeded
```
Figure 2. The order is a persisted state machine, so any server can continue it after a crash.

A sequence of local transactions, each with a planned way to undo it, is called a saga. Chapter 6 looks at how the undo steps behave. What matters here is that each arrow is one committed transaction. If the booking service dies after the refund was decided and before it was requested, the row says `refunding`, and another server picks it up and asks again with the same idempotency key.

There is one more way to get this wrong, and it is expensive. Events are delivered at least once, so `payment.succeeded` for order 5001 can arrive twice. The first delivery sells the seats. The second runs the same statement, finds no row with status `held`, and gets zero rows back. A consumer that reads "zero rows" as "seats lost" now refunds an order it has just confirmed, and the audit finds two sold seats with no paid order. So the confirming transaction must touch the order first, moving it out of `pending_payment` with the same kind of conditional update. If *that* matches nothing, read the order: `confirmed`, `refunding`, or `refunded` means this event has been handled before and there is nothing to do. Only when we own the transition do we go on to the seats.

`cancelled` needs a similar rule. An order may be cancelled when its hold has expired and no payment is in progress. A payment whose outcome is unknown counts as in progress. Cancel early and you'll have to explain money that arrived for an order you had closed. It can still happen, when a server stalls just before calling the payment service and wakes up after the cancellation. So a `payment.succeeded` that finds the order `cancelled` moves it to `refunding`. Dropping that event would mean keeping her money.

This does stretch the sale. A hold taken in the last minute and then abandoned comes back ten minutes later, so a ten-minute on-sale has a tail that can run past twenty. Shorter holds trim the tail and annoy people looking for their card.

## Deep Dive: The Door

To meet N3 we stop improving the database. Two designs can face a million people. In the first, everybody may try, and we make the hold path as fast as money can buy. In the second, we let in only as many people as could possibly be served.

Take the first seriously for a moment. Suppose sharding and tuning got us to 100,000 hold attempts a second. The arena still has 20,000 seats. Almost every one of those attempts is refused, and a refused buyer presses the button again. We've paid for a machine that says no very quickly, to people who have been given a reason to come back at once.

The door does less work and gives a better answer. We admit 50 people a second and tell the rest where they stand. The million keep polling, though, and at one poll every 10 seconds that is 100,000 requests a second. It has to be cheap, which means that no poll may touch a database.

So let the ticket itself carry what is needed. When Ana joins, the edge computes a keyed hash of her user ID and the event ID and treats it as a number between 0 and 1. That is her place in the draw. Joining twice gives the same number, so refreshing the page gains nothing, and there is no row to store. A single value per event, "now admitting draws below 0.012", is published to every edge location once a second. Answering a poll means comparing two numbers. When the threshold passes hers, the edge signs an admission token.

A draw also settles a question of fairness that first come, first served gets wrong. If the order is arrival order, the winners are whoever has the shortest network path to us, and scripts. Everyone who was in the room before 10:00:00 goes into one draw; people who arrive later go into later groups behind it, and the signed ticket says which group. The order between two people is a matter of luck, and I think that is easier to defend than a race measured in milliseconds.

The threshold is moved by a small controller, and the rate can't simply be fixed at 50. Some people whose number comes up have gone home, so count admission tokens *used*, and advance faster when too few appear. In the other direction, watch how many people are inside. Suppose each visit takes ten minutes because the payment provider is slow. At 50 arrivals a second we'd have 30,000 people inside instead of 15,000, all polling the seat map, with holds expiring under them. Cap the number inside as well as the rate.

Many edge locations sharing one budget will disagree for a second or so. Cloudflare describes this in its post on [building a waiting room](https://blog.cloudflare.com/building-waiting-room-on-workers-and-durable-objects/) in 2021: a global budget of slots is divided among data centers according to their recent traffic, which limits how far late information can overshoot. We can accept some overshoot, because the door protects capacity, and correctness is still guarded by the conditional update behind it. If 70 people get in during one second instead of 50, the database sees 210 attempts and doesn't mind.

What the door costs is honesty toward the people outside. Out of a million, 30,000 will be admitted in ten minutes, and 97% will not. The page should say so as soon as the numbers do, instead of showing a spinner until the last seat is gone.

## Mid-Level and Senior Answers

A good mid-level answer finds the race on A-14 without help and fixes it with a condition in the write or with a row lock. It gives holds an expiry, keeps the payment out of the transaction, and draws a clear path from hold to confirmed order. When the interviewer asks what happens at a million users, it reaches for a queue in front, perhaps without sizing it.

A senior answer tends to do the arithmetic first and so arrives at the door on its own: 16.7 orders a second is small, 100,000 attempts a second is absurd, and the difference is people who can't be served. It separates numbered seats from standing places, because one needs a refusal and the other needs `SKIP LOCKED`. It brings up the late payment before being asked, and can say why the check uses `hold_id` and leaves the clock out. It notices the second delivery of the payment event.

Both can recover from a wrong turn. If you've proposed a Redis lock and the interviewer asks what happens when it expires, you don't have to defend it. "Then two servers think they own the seat, so the database has to decide anyway. Let me move the condition there and drop the lock."

At 10:10 the arena is nearly sold, one buyer has A-14, and the other 970,000 people have seen a number that moved slowly, and then a page that told them the truth.

# Chapter 6. Payments: When a Timeout Is Not a No

In February 2020 a merchant complained on Hacker News about [duplicate card charges](https://news.ycombinator.com/item?id=22312172). A customer was making a payment of $8,200, and, as the merchant told it, "they must have hit the submit button over and over. 6 times actually, but luckily their bank blocked all but 3 of the payments." [One reply](https://news.ycombinator.com/item?id=22312292) was short: "Two words: idempotency keys."

The reply is right, and it leaves most of the work undone. Who creates the key, and when? Six clicks can carry six different keys, and then each of them is a fresh and perfectly valid payment. What does the server do when the second click arrives while the first is still waiting for the card processor? What does it do when it has sent the charge, waited, and heard nothing?

That last question makes this chapter different from the previous one. In Chapter 5 every fact that mattered was a row in our own database, and one conditional statement could settle an argument. Here the money moves in somebody else's system. We send a request, and there are three possible endings: yes, no, and silence. The design is mostly about what to do with silence.

## Requirements

"Are we the payment processor, or do we use one?" We use one. "Card payments only?" Yes, a single processor is fine. "Who calls us?" Our own products and external merchants. "Do we keep the books, or does finance have a system for it?" We keep the ledger. "And if I have to choose between answering quickly and answering correctly?" The interviewer smiles at that one, so you write correctness first and say it aloud.

### Functional

- Charge a payment once, and report whether it succeeded, was declined, or is still processing.
- Try again with another card after a decline.
- Refund all or part of a payment.
- Record every movement of money in a ledger, and compare it with the processor's records.

### Non-Functional

- **N1.** At most one successful charge per payment.
- **N2.** Every movement is recorded, and every ledger transaction sums to exactly 0.
- **N3.** A crash at any point is recoverable without a person: 0 payments need manual repair because a process died.
- **N4.** Any difference between our records and the processor's is found within 24 hours of the end of the processor's day.

Latency is secondary. The p99 of a payment is bounded by the processor, and nothing we build will make a bank faster.

Out of scope: storing card numbers (the client sends a `payment_method_token`), fraud scoring, currency conversion, and payouts to merchants' bank accounts.

## Estimation

| Assumption | Value |
|---|---|
| Payments | 5M a day |
| Peak factor | ×10 |
| Processor call, average | 1.5 s |
| Ledger entries per payment | 3 at charge, 2 at settlement |
| Size of an entry | 200 bytes |

5M a day is 57.9 payments a second on average and 580 at peak. Each payment needs two transactions of ours: one to claim it before the processor is called, one to record the outcome afterwards. That makes 1,160 transactions a second at peak, well inside the 5,000 we plan for a Postgres primary. One database is enough by rate, and we get to use its transactions.

The processor call changes a decision. By Little's Law, 57.9 a second times 1.5 seconds is 87 calls in flight on average, and 870 at peak. If every call kept a database transaction open while it waited, we'd need 870 connections doing nothing, against a Postgres default of typically 100. So no connection is held across the call.

The ledger gets 25M entries a day, 289 a second on average. At peak, 580 payments write 1,740 entries a second inside their outcome transactions; settlement entries are written by a nightly batch. At 5 GB a day the ledger grows by 1.8 TB a year. Size will end the single database, a few years from now, and old months of an append-only table are easy to move elsewhere.

## Entities and API

| Entity | Key columns |
|---|---|
| `payments` | **payment_id**, merchant_id, merchant_reference, amount_minor, currency, status (`processing`, `succeeded`, `declined`); unique (merchant_id, merchant_reference) |
| `payment_attempts` | **attempt_id**, payment_id, payment_method_token, status (`started`, `succeeded`, `declined`, `unknown`), processor_ref |
| `idempotency_keys` | **merchant_id, idem_key**, request_hash, status (`in_progress`, `completed`), locked_until, claims, payment_id, response_code, response_body, created_at |
| `refunds` | **refund_id**, payment_id, amount_minor, status (`processing`, `succeeded`, `failed`) |
| `ledger_transactions` | **ledger_txn_id**, source_ref (unique), payment_id, created_at |
| `ledger_entries` | **ledger_txn_id, entry_no**, account, amount_minor, currency |
| `outbox` | **outbox_id**, topic, message_key, payload, created_at, published_at |

| Endpoint | Purpose | Responses |
|---|---|---|
| `POST /v1/payments` | charge | 201 `succeeded` or `declined`; 202 `processing` |
| `POST /v1/payments/{payment_id}/attempts` | another card after a decline, new key | as above |
| `GET /v1/payments/{payment_id}` | current status | 200 |
| `POST /v1/payments/{payment_id}/refunds` | refund all or part | 201, 202 |

A decline is a 201. The payment was created and the bank said no, which is a definite answer. An error status would invite client libraries to retry it.

`merchant_reference` is the caller's own name for the thing being paid for. Chapter 5's booking service sends its `order_id`. It is a second fence behind the idempotency key, and it doesn't expire.

## High-Level Design

```mermaid
flowchart TB
  C[Merchant client] --> S[Payment service]
  S --> D[(Payments Postgres)]
  S --> X{{Card processor}}
  R[Recovery worker] --> D
  R --> X
  O[Outbox relay] --> D
  O -.-> T[[payments.events]]
  F[Reconciler] --> D
  X -.->|settlement file| F
```
Figure 1. One database holds keys, attempts, ledger, and outbox; everything around it can crash.

A payment runs in three phases. First, a transaction claims the idempotency key, creates the payment, and creates an attempt in state `started`. It commits. Second, with no transaction open, we call the processor. Third, another transaction records the outcome: attempt, payment, ledger entries, outgoing event, and the stored response, all at once.

Brandur Leach calls the database parts of such a design [atomic phases](https://brandur.org/idempotency-keys), "a set of local state mutations that occur in transactions between foreign state mutations." Airbnb's payment library [draws the same line](https://medium.com/airbnb-engineering/avoiding-double-payments-in-a-distributed-payments-system-2981f6b070bb), and does not allow network calls inside the phases before and after the remote call.

Why commit the first phase before calling? Because a crash during the call would otherwise roll back the only evidence that a call was made. [An InfoWorld article](https://www.infoworld.com/article/4191741/why-an-idempotency-key-isnt-an-idempotency-guarantee.html) from July 2026, a composite with changed details by its author's own account, puts it this way: "Commit the claim before the provider call goes out. Otherwise, a crash rolls it back and erases the only record that a charge may be in flight." The commit has to survive the loss of the primary too, so this is one of the waits for a standby that we can't do without.

In operation, track the age of the oldest `unknown` attempt, counting any still `started` after its lease, and alert at 10 minutes. It guards N3: an attempt that stays unknown that long means the recovery path has stopped working, however healthy the request path looks. A second alert fires when the count of unbalanced ledger transactions is above zero.

## Deep Dive: The Life of an Idempotency Key

Go back to the customer with six clicks, who is N1 seen from the client's side. The key has to be created when the payment form is rendered, or when the order is formed, and sent with every submission of that form. If the browser code makes a new UUID inside the click handler, each click is a new intent as far as we can tell. The server can't repair that, except through `merchant_reference`: six payments for one order collide on the unique constraint, whatever their keys say.

On arrival, the service claims the key in one statement:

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

A new key returns `claims` = 1, and we go ahead. If two copies of the request arrive together, the unique key lets only one insert succeed. The other falls through to `DO UPDATE`, whose `WHERE` clause turns it away. Checking with a `SELECT` first and inserting afterwards would let both through, which is Chapter 5's race again.

When the statement returns no row, somebody was here before us. We read the row and decide:

```text
on request(merchant, key, body):
  repeat up to 3 times:
    claims = claim(merchant, key, hash(body))
    if claims == 1: return start_new_payment()
    if claims > 1:  return resume_open_attempt(claims)
    row = read(merchant, key)
    if row is missing: continue          // released just now
    if row.request_hash != hash(body):
      return 422 idempotency_key_reused
    if row.status == completed:
      return row.response_code, row.response_body
    return 409 request_in_progress
  return 409 request_in_progress
```

The 422 is for a client bug that would otherwise hide: the same key with a different amount. Replaying the old answer would tell the caller that a payment of $50 succeeded when it was the $100 one. These three responses follow the IETF draft for the header, `draft-ietf-httpapi-idempotency-key-header-09` of November 2026. It is a [work in progress](https://datatracker.ietf.org/doc/draft-ietf-httpapi-idempotency-key-header/) and may still change. PostgreSQL 19, released the same month, adds `ON CONFLICT DO SELECT`, which fetches the existing row in the same statement when all you need is get-or-create. We need the takeover, so the update stays.

The takeover is the line with `locked_until`. The first server may have died, so its claim is good for 30 seconds only. That number has to be longer than the longest call it covers. Our processor client has a connect timeout of 1 second and a read timeout of 5, and it tries 3 times with the same processor key: 18 seconds, plus at most 0.3 seconds of waiting between tries under Chapter 4's backoff. Airbnb states the same rule: "A good rule of thumb is to have a higher lease expiration than the RPC timeout."

What may the second server do with a key it has taken over? It must not start from the beginning. The row says `claims` = 2, so somebody got at least as far as committing the claim, and there may be a charge out there. It finds the attempt in state `started` and resolves it, as the next section describes. And if the first server was only paused, or is still waiting for the processor, it will come back and try to write an outcome. Its last statement says `AND claims = 1`, which now matches nothing, so it rolls back, even if its answer was a success. Nothing is lost: the new owner sends the same processor key, gets the same answer, and records it with `claims = 2`. The check is on whose claim it is, as with `hold_id` in Chapter 5.

That leaves the question of which answers to store. We replay definite outcomes, success and decline. If the request failed before any external call, because of a validation error or a database hiccup, we delete the key, with any payment and attempt rows created under it, and let the client try again. The delete says `AND claims = 1` too, because after a takeover nobody can be sure that nothing went out. Stripe's v1 API chose differently: "Retries with the same key return the saved response, [including 500 errors](https://docs.stripe.com/api/idempotent_requests)." Their rule is simple and safe, since a client can never cause a second execution with the same key, but a caller who got a 500 has to work out what happened and then use a new key. Ours is friendlier to callers and puts a burden on us, because we have to be sure that nothing went out before we release a key. The InfoWorld article goes further and stores only successes, because one of its later bugs was a soft decline, the kind that might succeed on another day, replayed from the cache. We keep declines, and give the customer a separate endpoint for a new attempt with a new key.

We drop completed keys after 24 hours. A retry that arrives after a week finds no key and still collides on `merchant_reference`, and we answer 409 with the existing `payment_id`.

## Deep Dive: Three Endings

Look at what the server knows when the read timeout fires after 5 seconds. The request may have been lost on the way. It may have arrived and be waiting in the processor's queue. It may have been charged, with only the response lost. From our side the three look identical, and in one of them the customer has paid. N1 and N3 both depend on what we write down next.

Writing `declined` here is the classic bug. The customer sees "payment failed", enters the card again, and pays twice. So a timeout gives the attempt its own status, `unknown` (written only over `started`, so a late server can't erase an answer), and a constraint makes sure nobody can walk around it:

```sql
CREATE UNIQUE INDEX one_live_attempt ON payment_attempts (payment_id)
WHERE status IN ('started', 'unknown', 'succeeded');
```

A payment can have many declined attempts and at most one that is open or successful. In our test, a second attempt was refused with a unique violation while the first was `started` or `unknown`, allowed after a decline, and refused again after a success. Whatever the application code believes, the database won't open a second attempt next to an unresolved one.

```mermaid
stateDiagram-v2
  [*] --> started
  started --> succeeded: processor says yes
  started --> declined: processor says no
  started --> unknown: no answer
  unknown --> succeeded: repeat, same key
  unknown --> declined: repeat, same key
```
Figure 2. Silence is a state of its own. While we can still ask, only an answer from the processor ends it; after that, reconciliation decides.

How do we resolve an `unknown`? Ask the processor, says almost everyone, and the subtlety is in how you ask. Suppose we look the charge up:

| Time | Payment service | Processor |
|---|---|---|
| 0 s | sends charge for attempt 301 | |
| 5 s | times out, marks 301 `unknown` | request still queued |
| 6 s | "do you have a charge for 301?" | "no such charge" |
| 7 s | marks 301 `declined`, opens attempt 302 | the queued request for 301 runs: charged |
| 8 s | | 302 runs: charged |

"Not found" meant "not yet". The lookup was truthful, and it was useless as evidence. The safe question is to send the same charge again with the same processor key, which is our `attempt_id`. If the first request was already executed, the processor returns its result. If it never arrived, this one does the work. If it is still queued, both carry key 301 and only one can win. A reply that key 301 is still being processed is not a decline; the attempt stays `unknown` and we ask again later. The order of events stops mattering, so repeating is better than looking.

This moves part of N1 to the processor, and you should say so. Our key protects the path from the client to us, theirs protects the path from us to them, and neither covers the other's stretch. Saltzer, Reed, and Clark made the general point in [1984](https://web.mit.edu/Saltzer/www/publications/endtoend/endtoend.pdf): such a function "can completely and correctly be implemented only with the knowledge and help of the application standing at the end points of the communication system." If a processor offers no idempotency key, no amount of care on our side gives N1. All we can do is wait before trusting a lookup, and leave the rest to reconciliation. I'd ask that question before signing the contract.

In the common case the customer is still on the page. After a little over 18 seconds at most we answer 202 with status `processing`, and the client polls `GET /v1/payments/{payment_id}`. The key stays `in_progress`. A retry by the client takes it over once the lease runs out. If the client has gone, the recovery worker does the same job: every few seconds it looks for attempts that have been `started` or `unknown` for longer than the lease, takes over the key with the very statement above, and repeats the charge with key 301 and the stored `payment_method_token`. It has no special powers. It is one more caller, and the rules that protect us from two servers protect us from a server and a worker.

There is a deadline hidden here. The processor doesn't keep its keys forever either; Stripe removes them after at least 24 hours. Repeating a charge after that is a new charge, so nobody repeats an attempt older than 23 hours, and reconciliation settles it either way. Alerting at 10 minutes leaves room to fix the worker long before the safe question turns into a dangerous one.

Walk through the crash points, because an interviewer will. If we die before the first commit, nothing happened, and the client's retry starts clean. If we die after that commit and before the call, the attempt says `started`, and repeating the charge does it for the first time. If we die after the call, the row still says `started`, and repeating returns the result we never saw. The last two cases look the same from the database, and they need the same action, so we never have to find out which one it was.

## Deep Dive: One Transaction for the Money and the Message

The processor said yes. Now several things must become true, and a crash between any two of them would be a lie: a success without a ledger entry, or a ledger entry nobody hears about. All of them are rows in one database, so we write them in one transaction, which gives us N2 and the last step of N3. The amount is $100.00, our fee is 2.9%, and the merchant is number 77:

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

The ledger is double-entry. In this book debits are positive, credits are negative, and every transaction sums to zero. The processor owes us 10,000 cents. We owe the merchant 9,710, and we've earned 290. If a bug drops one of the three lines, the audit query finds the transaction, because money that came from somewhere has to have gone somewhere. A single `balance` column can't tell you that.

What happens if this runs twice, once by a recovered server and once by the worker? We tried it on PostgreSQL 18. The first `UPDATE` already matched no rows, and the insert with the same `source_ref`, `charge:301`, failed with a unique violation. Postgres then rejected every later statement in that transaction. Three ledger entries and one outbox row remained. The application should stop at the first `UPDATE` when it matches nothing, and check the last one for the same reason. The unique `source_ref` is there for the day somebody forgets.

Entries are never updated or deleted. A refund is a new ledger transaction in the opposite direction. That makes it a compensation in the sense of [Garcia-Molina and Salem's 1987 paper on sagas](https://www.cs.cornell.edu/andru/cs711/2002fa/reading/sagas.pdf): it reverses the meaning of an earlier step, and it doesn't pretend that the step never happened. The customer saw a charge, and will see a refund. When Chapter 5's order moves to `refunding`, this is what it is waiting for. A compensation has to succeed eventually, so a refund carries its own processor key, `refund_id`, and silence leaves it `processing` until a repeat gets an answer.

An append-only ledger doesn't remove races, though, and refunds are where it shows. Two support agents each refund $60 of our $100 payment at the same moment. Each transaction adds up the previous refunds, sees zero, and goes ahead, and we've returned $120. The inserts don't conflict, so nothing stops them. Lock the `payments` row, sum in a separate statement (under READ COMMITTED each statement gets a fresh snapshot), and count refunds that are still `processing`. The second agent then sees $60 already on its way and is refused.

Now the message. Chapter 5 is waiting for `payment.succeeded`. If we commit and then publish to Kafka, a crash in between loses the event. If we publish first, a rollback leaves an event for something that never happened. The outbox avoids the choice: the event is a row in the same transaction, and a separate relay reads the rows and publishes them.

The relay can lose events too. `outbox_id` is an increasing number, so it's tempting to remember the last one published and ask for anything greater. Numbers are handed out when a row is *inserted*, and rows become visible when their transaction *commits*. Transaction A takes 500 and is still working. Transaction B takes 501 and commits. The relay sees 501, publishes it, and remembers 501. Then A commits. Event 500 is now behind the bookmark, and it's never sent. An order somewhere stays in `pending_payment` with the customer's money taken. So the relay asks for rows where `published_at` is null, publishes, and then sets it. If it crashes between those two steps, the event goes out twice, which is why every consumer in this book has to tolerate repeats.

Two events for the *same* payment do keep their order, because both transactions lock the `payments` row before they insert into the outbox. The second has to wait for the first to commit.

Twilio's incident of July 2013 shows what the ledger is worth when the rest goes wrong. After a network partition, the Redis primary that held customers' balances was overloaded, restarted with a wrong configuration, and came up read-only with the balances gone. The auto-recharge code saw zero and charged the card to top it up. In the words of the [post-mortem](https://www.twilio.com/en-us/blog/company/communications/billing-incident-post-mortem-breakdown-analysis-and-root-cause-html), "the billing system charged customer credit cards to increase account balances without being able to update the balances themselves." The balance stayed at zero, so it charged again. About 1.4% of customers were affected.

They restored the balances from an independent double-entry store. Two habits follow. A cache may show a balance, but it may not be the only place that knows it. And code that moves money has to treat "I can't record this" as a reason to stop. Our first phase does that by construction: if the claim can't be committed, no call goes out.

## Deep Dive: Asking the Processor What Really Happened

Everything so far makes our records consistent with each other, and they could all be wrong together. N4 is there to find out. A processor may charge a card and give us a decline because of its own bug. Somebody may issue a refund by hand in the processor's dashboard. We may restore a backup and lose an hour. No constraint in our database sees any of that.

Once a day the processor produces a settlement file listing what it moved, with its reference and ours. The reconciler joins it with our attempts and refunds. Four kinds of difference come out:

| Difference | Likely cause | What we do |
|---|---|---|
| They have it, we say `started`, `unknown`, `declined`, or nothing | lost response, restored backup, manual action, their bug | record the outcome, or refund if the order is closed or already paid |
| We say `started` or `unknown`, and it is in neither the file for the day we last sent it nor the next one | the request never got through | close the attempt as `declined`, so the customer can try again |
| We say `succeeded`, they don't have it | bug on either side, or the wrong day's file | hold the merchant's payout, ask |
| Both have it, amounts or fees differ | fee change, rounding | post a correcting ledger transaction |

The second row is a judgment, not a proof. After 23 hours nothing of ours sends that charge again, but the processor could still run a copy it had queued. If the charge turns up in a later file, the first row catches it, and we refund it if the customer has paid again.

"The wrong day's file" is the cause that will flood you with false alarms in the first week. A payment at 23:59:58 by our clock can be 00:00:03 by theirs, and then it's in tomorrow's file. Decide the day by the processor's timestamp, which we store with the outcome, and the same payment stops changing sides at midnight.

For each matched payment we post the settlement: `cash` +10,000 and `processor_receivable` −10,000. The receivable we opened at charge time goes back to zero. That gives a check of an entirely different kind, because it needs no file comparison. Any charge whose receivable is still open well past its settlement date is money we believe in and haven't received. Stripe builds its own ledger around this, with [clearing accounts that must return to zero](https://stripe.dev/blog/ledger-stripe-system-for-tracking-and-validating-money-movement), and reported in 2024 that 99.99% of its dollar volume is ingested and verified within four days. (Our example leaves out the processor's own fee, which would add one more entry.)

Corrections are always new transactions. The temptation to fix a wrong row with an `UPDATE` is strongest at two in the morning, and an auditor will ask about it a year later. Small, well-understood classes of difference can be repaired automatically. The rest go to a person, with both records side by side. N3 promised that *crashes* need no person; it said nothing about surprises.

## Mid-Level and Senior Answers

A mid-level answer uses an idempotency key with a unique constraint, keeps the processor call out of the transaction, and has separate tables for payments and ledger entries. It knows that a retry must reuse the key. It may treat a timeout as a failure at first, and correct itself when asked, "And if the money was taken?"

A senior answer gets to `unknown` unprompted and can explain why "not found" doesn't settle it. It names the boundary of each guarantee: exactly-once *effect* in our database, at-least-once for events, and a dependence on the processor's key in between. It commits the claim first and gives the reason. It mentions reconciliation as part of the design, because it expects to be wrong in ways it hasn't thought of. And it doesn't try to make the ledger a separate service on day one, since that would replace the one transaction holding all this together with a distributed one.

Both answers improve with the same habit, and it works far beyond payments. For any call that leaves your system, stop at the line just before it and ask: if we die here, what will the row say? Then stop at the line just after, and ask again. If the two rows look the same, is the next action safe in both cases?

# Chapter 7. Job Scheduler: The Worker That Came Back

Two workers report that they have finished job 1. The first started it at nine o'clock, went quiet for the better part of a minute, and has just come back with a result. The second was given the same job while the first was silent, and it has a result too. Which one do you believe?

You might want to believe the first, since it was the original owner. You might prefer the second, because it was put in charge later. The tempting way out is to make sure this never happens, by checking that the first worker is really dead before handing its job to anyone else. That check doesn't exist. From the outside, a worker that has crashed, a worker frozen by its virtual machine, and a worker behind a broken network cable all look the same: nothing is heard from them.

So we have to give the job away without knowing, and accept that the first worker may return. Everything interesting in a scheduler follows from that. Our example job is a reminder email, which is small enough to understand and, once sent, can't be taken back.

## Requirements

"What are the jobs?" the candidate asks. Reminders, reports, cleanup tasks, some of them recurring. "How punctual must they be?" Within a few seconds. "Can a job run twice?" The interviewer asks what you think. A good reply is that it will run twice now and then, that we can keep it from *recording* two results, and that you'd like to talk about the email itself later.

### Functional

- Submit a job to run now or at a given time, and look up its state.
- Cancel a job that hasn't started.
- Retry failed jobs, and set aside the ones that keep failing.
- Run recurring jobs from a cron expression.

### Non-Functional

- **N1.** 95% of jobs start within 5 seconds of their `run_at`.
- **N2.** An accepted job is never lost: once we answer 201, the job runs or ends in a visible failed state.
- **N3.** A stale worker can't overwrite a newer result. The allowed number of such overwrites is zero.
- **N4.** One tenant or one bad job can't stop the others: they still get N1.

Out of scope: dependencies between jobs, running untrusted code, and building an email provider.

N1 is a realistic figure. Dropbox reported in 2020 that in [its async task framework](https://dropbox.tech/infrastructure/asynchronous-task-scheduling-at-dropbox) "95% of tasks begin execution within five seconds from their scheduled execution time."

## Estimation

| Assumption | Value |
|---|---|
| Jobs | 20M a day |
| Peak, at the top of the hour | ×10 |
| Average run | 2 s |
| Size of a job row | 1 KB |
| Retention | 30 days |

20M a day is 231 jobs a second on average and 2,310 at peak. Little's Law gives the size of the fleet: 2,310 a second times 2 seconds is 4,620 jobs running at once, so 50 worker processes with 100 slots each, 5,000 slots, cover the peak with little to spare.

Then the question that decides the architecture: can Postgres itself be the queue? Count transactions at peak. There are 2,310 inserts and 2,310 completions a second. Claims are made in batches, one per worker per second, so they add only 50. The sum is 4,670 a second, against a planning number of 5,000. It fits, just barely, and we have learned what breaks first. For 20M jobs a day we don't need a broker, and we get to insert a job in the same transaction as the business data that caused it, if the caller shares our database.

Storage is 20 GB a day, 600 GB for 30 days. That's fine for one machine, provided we can get rid of old rows cheaply.

## Entities and API

| Entity | Key columns |
|---|---|
| `jobs` | **job_id**, tenant_id, job_type, payload, run_at, state (`ready`, `running`, `succeeded`, `dead`, `cancelled`), attempts, max_attempts |
| `jobs`, claim columns | lease_until, lease_token |
| `jobs`, origin columns | schedule_id, scheduled_for, idempotency_key; unique (tenant_id, idempotency_key); unique (schedule_id, scheduled_for) |
| `schedules` | **schedule_id**, tenant_id, cron_expr, time_zone, next_run_at, misfire (`run_once`, `skip`) |

| Endpoint | Purpose | Responses |
|---|---|---|
| `POST /v1/jobs` | submit `{job_type, payload, run_at}` | 201 |
| `GET /v1/jobs/{job_id}` | state and attempts | 200 |
| `DELETE /v1/jobs/{job_id}` | cancel | 204, or 409 `job_running` |
| `PUT /v1/schedules/{schedule_id}` | create or replace a schedule | 200 |

Cancelling is a conditional update from `ready` to `cancelled`. Once a job is running we refuse, because we can't promise to stop an email halfway.

## High-Level Design

```mermaid
flowchart TB
  C[Client] --> A[Job API]
  A --> D[(Jobs Postgres)]
  S[Cron planner, reaper] --> D
  W[Workers] --> D
  W --> E{{Email provider}}
```
Figure 1. Every component meets in the jobs table, and no other component holds a job's state.

The API inserts a row in state `ready` and answers 201 after the commit has reached a standby. N2 starts there: a job acknowledged from memory, or from a primary whose last second can vanish in a failover, is a job we may lose.

Each worker asks once a second, with some jitter, for jobs that are due, and takes as many as it has free slots. A claimed job becomes `running` and carries a *lease*, a claim limited to 30 seconds. While the job runs, the worker renews the lease every 10 seconds in one statement for all its jobs, so two renewals can fail before the lease is gone. When the job is done, the worker marks it `succeeded`. The reaper looks for expired leases and puts those jobs back. The cron planner turns schedules into ordinary jobs.

Watch how long the oldest due job in state `ready` has been waiting, and alert when that is over 5 seconds for a minute. It guards N1. Queue length is the number people usually reach for, and it says little: 10,000 waiting jobs may be four seconds of work or a disaster, and the age tells you which.

## Deep Dive: A Table as a Queue

To start jobs on time (N1), workers need a cheap way to claim them. The claim is Chapter 5's standing section again: any due job will do, so workers skip the rows that others have locked.

```sql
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
```

With a million rows in the table, two concurrent claimers received 100 jobs each and no job twice, and the statement took about 0.4 ms on a laptop with a warm cache. It is that fast because of a partial index: `run_at`, only for rows in state `ready`. Finished jobs aren't in it, so the claim costs the same whether the table remembers a day or a month, as long as autovacuum keeps up with the dead entries that claimed jobs leave behind.

You will find a shorter form of this query in many blog posts: `UPDATE jobs ... WHERE job_id IN (SELECT ... LIMIT 2 FOR UPDATE SKIP LOCKED)`. Be careful with it. SQL doesn't promise that the subquery runs only once. If the planner chooses a nested loop and runs it again for each outer row, every run may lock a different pair, and the limit applies to each run separately. We provoked this on PostgreSQL 18 by disabling the other join methods, materialization, hash aggregation, sorting, and index scans for the session. `LIMIT 2` then claimed 20 jobs out of 20. The form with the `WITH` clause, under the same settings, claimed 2. With normal settings the short form behaved correctly in our test, which is what makes it unpleasant. It would pass your tests too, and might change its mind when the table's statistics do.

The limit should be the worker's number of free slots, up to 100. If a worker with 5 free slots takes 100 jobs, 95 of them sit in its memory with their leases running, while the worker next to it is idle. An emptied slot, though, waits half a second on average for the next poll, and at peak that would cut the fleet from 2,500 jobs a second to 2,000. So while its claims come back full, a worker asks again once ten slots are free. That makes about 230 claims a second instead of 50, and the total of 4,850 still fits.

A worker holds a connection only for the claim and for the completion, never while a job runs. That matters more than most of the tuning people try first. A [test from October 2026](https://garbagecollected.io/posts/postgres-task-queue-where-it-breaks/), a single run limited to one CPU, had such a queue peak at about 375 jobs a second with 64 workers. At 128 workers it had fallen to 208 (29 of them couldn't connect), and putting those same 128 workers behind 20 pooled connections gave 652.

Polling once a second may feel crude. Postgres can notify listeners when a row is inserted, and that is a fine way to wake a worker early. It can't replace the poll. A notification reaches those who are listening at that moment, and a job due tomorrow at nine has nobody inserting a row at nine. Treat the notification as a hint and the query as the truth. The poll adds half a second on average, and N1 allows five.

Old rows need a way out. Deleting 20M rows a day one by one would cost as much as inserting them. The usual trick is a table partitioned by day, where dropping a day is one cheap command. There's a catch: a unique constraint on a partitioned Postgres table has to include the partition key, so "one row per tenant and idempotency key" can't be enforced across days. We keep `jobs` unpartitioned, and once a job has succeeded or been cancelled and its `run_at` is more than a day old, a background task moves it to a `job_history` table partitioned by day, in large batches and outside the peak. Lookups check both. The key protects against repeats for as long as the row stays in `jobs`, which is at least a day. Chapter 6 made its HTTP keys last equally long.

## Deep Dive: The Lease and the Token

This is N3, and the question from the first page. Here is a timeline, with worker A pausing at a bad moment:

```mermaid
sequenceDiagram
  participant A as Worker A
  participant D as Jobs table
  participant B as Worker B
  A->>D: claim job 1
  D-->>A: token 1, lease to 09:00:30
  Note over A: frozen at 09:00:05
  D->>D: 09:00:31 reaper, back to ready
  B->>D: 09:00:36 claim job 1
  D-->>B: token 2
  Note over A: wakes at 09:00:50
  A->>D: complete with token 1
  D-->>A: 0 rows
  B->>D: complete with token 2
  D-->>B: 1 row
```
Figure 2. The lease lets worker B start; the token stops worker A from finishing.

Gray and Cheriton defined the idea in [1989](https://web.archive.org/web/2020/https://web.stanford.edu/class/cs240/readings/89-leases.pdf): "A lease is a contract that gives its holder specified rights over property for a limited period of time." It solves the problem of the silent worker, because once the 30 seconds are up the reaper makes the job available again, and nobody has to decide whether A is dead.

What the lease can't do is inform A. Worker A was frozen, by a long garbage collection or a paused virtual machine. When it wakes, its next instruction runs as if no time had passed. Suppose A is careful and checks the clock before it writes. It reads 09:00:29, decides that its lease is good for another second, and freezes *there*. A check made by the worker is always a check in the past. A shorter lease makes this more likely, and a longer one delays recovery for every real crash.

The way out is to let the thing being written to do the checking. Every claim adds one to `lease_token`, and completing a job requires the number you were given:

```sql
UPDATE jobs SET state = 'succeeded', lease_until = NULL
WHERE job_id = 1 AND lease_token = 1 AND state = 'running'
RETURNING job_id;
```

When we ran the sequence, completing with token 1 after the second claim returned no row, and with token 2 it returned one. Worker A learns that it lost, throws its result away, and asks for more work. Renewals carry the same condition, so a worker whose renewal matches no row knows that it should stop.

Notice what the statement doesn't mention: `lease_until`. If A comes back at 09:00:30.5, late but before the reaper, its token is still current and its result counts. This is the rule from Chapter 5, where the late payment won because nobody had claimed the seats. The clock says when a claim may be taken away, and the claim's identity says whether it has been. (Once the reaper has put the job back to `ready`, A's completion fails even if B hasn't claimed it yet. We lose a finished run, and nothing worse.)

Martin Kleppmann called this number a [fencing token](https://martin.kleppmann.com/2016/02/08/how-to-do-distributed-locking.html) in 2016. [Google's Chubby](https://static.googleusercontent.com/media/research.google.com/en//archive/chubby-osdi06.pdf) had the same thing in 2006 under the name of sequencer, with the instruction that the recipient of a request "is expected to test whether the sequencer is still valid" and refuse the request if it isn't.

It would be comfortable to call this a problem for people who write their own schedulers. On October 19, 2025, it took down DynamoDB in Amazon's us-east-1 region. According to [Amazon's report](https://aws.amazon.com/message/101925/), two redundant processes were applying DNS plans. One of them checked that its plan was newer than the current one, and was then held up for an unusually long time. When it finally wrote, an old plan replaced a new one. The report's explanation: "The check that was made at the start of the plan application process, which ensures that the plan is newer than the previously applied plan, was stale by this time". The other process's cleanup then deleted the old plan, and with it every IP address of the regional endpoint. The first process's check was correct, and it was made too early. Comparing the version in the same step as the write is what our `WHERE` clause does.

Interviewers like to ask about Redlock at this point, the Redis algorithm for locks across several nodes. Kleppmann argued that it is unsafe where correctness depends on it, for the reason in Figure 2. Salvatore Sanfilippo, who wrote Redis, [defended it](http://antirez.com/news/101). You don't have to settle that. The Redis documentation now says of its own lock pattern, ["You should implement fencing tokens,"](https://redis.io/docs/latest/develop/clients/patterns/distributed-locks/) and once the database checks a token, the lock is only saving duplicate effort. We leave it out.

Now the part that candidates tend to skip. The token protects *our row*. It does nothing for the reminder email. Return to Figure 2 and suppose that A froze just before calling the email provider. On waking it sends the email, tries to complete, and gets no rows. B has sent it too. The database is perfectly consistent, and the customer has two reminders. Checking the token before sending only narrows the gap, since A can freeze between the check and the call.

So the effect needs its own protection at the place where it happens. We send `job_id` as the idempotency key to the provider, which is the same for A, for B, and for every retry. It's the arrangement we had with the card processor in Chapter 6. If a provider doesn't support keys, ask it whether the message has already gone out, knowing that this check has the "not yet" weakness we saw there. If it can't answer either, decide what a duplicate costs. Two reminder emails cost an apology. Two bank transfers are a reason to pick another provider.

## Deep Dive: The Job That Kills Its Worker

N4 says that one bad job can't stop the others, and N2 says that setting it aside must never mean losing it. The reaper serves both, in one more statement:

```sql
UPDATE jobs SET
  state = CASE WHEN attempts >= max_attempts THEN 'dead' ELSE 'ready' END,
  run_at = now() + random() * least(interval '1 hour', interval '10 seconds' * power(2, attempts - 1)),
  lease_until = NULL
WHERE state = 'running' AND lease_until < now()
RETURNING job_id, state;
```

A worker that catches an exception reports the failure itself, with the same arithmetic and its token in the `WHERE` clause. The wait is Chapter 4's full jitter with a base of 10 seconds. With five attempts there are four waits, of at most 10, 20, 40, and 80 seconds, so a job that always fails quickly is declared dead after no more than 150 seconds of waiting. Moving `run_at` forward also takes the failing job away from the front of the line. In a queue that returns failed jobs to where they were, a few broken rows are claimed again and again. One [Hacker News commenter](https://news.ycombinator.com/item?id=33934679) who ran such a table described the end state: "every call to get more rows goes to the same broken rows and the queue becomes blocked."

`attempts` goes up when a job is *claimed*. It would seem more natural to count failures. But consider a report job that needs more memory than the process has. The operating system kills the worker, nobody catches an exception, and no failure is ever recorded. Count failures, and this job is claimed, kills a process, and is claimed again, forever. Counted at the claim, it has five lives.

Those five lives are still expensive. A worker runs up to 100 jobs at a time, and when it is killed, 99 innocent neighbors lose their run and wait for the reaper. Each of them has used up an attempt as well. Under a run of bad luck, a healthy job could end up `dead` for having had the wrong company. So ordinary workers add `attempts < 2` to the claim, and a job's third and later attempts are left to a small separate pool of workers that run one job per process. If the process dies there, we know who did it.

`dead` is a state in the table, visible through the API, and somebody should be told when jobs enter it. After the bug is fixed, an operator sets the job back to `ready` with `attempts` at zero. It keeps its `job_id`, and so keeps its idempotency key at the email provider. A job that had actually sent its email before dying won't send another one, as long as the provider still remembers the key.

The other half of N4 is the tenant who does nothing wrong and submits a million jobs for nine o'clock. Our fleet runs 5,000 slots at 2 seconds a job, or 2,500 jobs a second. The claim orders by `run_at`, and these million are first. Everybody else's 09:00:01 reminder waits 400 seconds.

Filtering the busy tenant out inside the claim query looks easy, but the query would then have to walk past a million index entries to find the next eligible job. We act earlier, at submission. Each tenant has a quota of starts per second, 500 by default, which is a fifth of the fleet. A counter per tenant and second, incremented by an atomic script like the one in Chapter 4, says whether 09:00:00 still has room. Jobs that don't fit are given a `run_at` in the next second that does, and the 201 response contains the time that was actually granted. The million now take a little over 33 minutes, their owner knows it in advance, and the others get their five seconds. The cron planner asks the same counter before it inserts a job. If Redis loses the counters, we lose some spacing and no jobs.

A quota on starts says nothing about duration. A tenant with 30,000 jobs of ten minutes each would still fill every slot. So each worker also gives one tenant at most 20 of its 100 slots, and returns surplus jobs with a `run_at` a few seconds ahead, without charging them an attempt. This costs some churn, and jobs over the limit start late. N1 is a promise to tenants within their limits, and it's better to have that written in the contract than discovered.

## Deep Dive: Midnight

Recurring jobs have to meet N1 and N2 as well, and their hardest property is that people like round numbers. A schedule is a row with a cron expression and a `next_run_at`. Every second the planner picks the schedules that are due, and for each one, in a single transaction, inserts an ordinary job and moves `next_run_at` to the next occurrence. A crash in the middle undoes both. If two planners run during a deployment, the unique constraint on `(schedule_id, scheduled_for)` lets one of them win. So the planner needs no leader election.

The herd comes next. Our peak factor of 10 assumed that work spreads over the seconds around the hour. In cron syntax, "once a day" is most easily written as midnight, and ten thousand tenants who don't care about the time will all have written it. Google's [distributed cron](https://sre.google/sre-book/distributed-periodic-scheduling/) lets users put a `?` in a field, meaning that any value will do, and one is picked by hashing, so that such jobs spread evenly and each still runs at the same time every day. Offer that, and make it the default in your user interface. Don't move jobs silently. Somebody's midnight is the end of an accounting day.

What about the runs we missed? Say the planner was down from 02:00 to 05:30, and a schedule runs every hour on the hour. Occurrences at 02:00, 03:00, 04:00, and 05:00 have passed. (Being a second or two late doesn't count as missed.) Running all four at once is almost never wanted, and after a long outage it's a herd of our own making. The schedule's `misfire` setting chooses between two answers: `run_once` creates one job, for the most recent occurrence, and `skip` waits for 06:00.

Which should be the default? Google's SRE book takes a side: "In general, we favor skipping launches rather than risking double launches, as much as the infrastructure allows." Its argument is that recovering from a skipped launch is easier. Dropbox went the other way and promises at-least-once, so its users write jobs that can stand being repeated. The two are answering for different jobs. A cache refresh can be skipped, because another comes along soon. A monthly invoice run that nobody noticed was missing is worse than one that ran twice against idempotent invoices. We default to `run_once`, because N2 says accepted work isn't lost and every job has a `job_id` to protect its effect. A tenant whose effect can't be protected should choose `skip`.

One last problem is hidden in `time_zone`. "Every day at 02:30" in New York doesn't exist on one night in spring, and 01:30 happens twice on one night in the fall. Compute the next occurrence in the schedule's own time zone, store `scheduled_for` in UTC, and pick a rule for the odd nights. Ours is that a missing time runs at the first valid moment after it, and a repeated time runs once, at the first of the two.

## What Breaks at Ten Times the Load

200 million jobs a day are 23,100 a second at peak. The fleet grows to 500 processes, which is only money. The database would need nearly 47,000 transactions a second, more than nine times our planning number, and that is where this design ends.

Before splitting anything, look at the transactions. We batch claims, and we complete jobs one at a time. If each worker reports its finished jobs once a second in a single statement, 23,100 commits a second become 500. The risk is that a worker dies with a second of unreported results, and those jobs run again. At-least-once already allows that, and the idempotency key at the provider absorbs it. This alone roughly halves the load. Inserts remain, at 23,100 a second, and a bulk endpoint helps only if tenants use it.

Then shard by `tenant_id`. Jobs of different tenants never share a transaction, each shard is the design we have just built, and uniqueness per tenant still works. Ten shards would do it, with room for a tenant too large for its neighbors to get a shard of its own.

The alternative is to keep the table as the store of future work and put a real queue between it and the workers. A poller moves due jobs into the queue, and workers no longer touch the database to find work. This is Dropbox's shape, with Amazon SQS as the queue. The store has to stay in either case, because SQS can delay a message for 15 minutes at most and "tomorrow at nine" is beyond it. What you pay is a second system with a lease of its own: SQS calls it the visibility timeout, 30 seconds by default. A crash between enqueuing a job and marking it enqueued sends it twice, so the token check in the table stays as well.

Would Kafka do? With classic consumer groups it was an awkward fit, since one slow job holds up everything behind it in its partition. Share groups, [production-ready since Kafka 4.2](https://kafka.apache.org/44/getting-started/upgrade/), acknowledge records one by one and remove that objection. Kafka still has no idea of "at nine tomorrow", so the table stays there too.

That makes three claims in three chapters, and they fit in one table. The next time you review code that says "I own this for a while", yours or somebody else's, try to fill in a row for it.

| Claim | Can be taken when | Checked at the end |
|---|---|---|
| Seat hold (Chapter 5) | `hold_expires_at` has passed | `hold_id` is still mine |
| Idempotency key (Chapter 6) | `locked_until` has passed | `claims` is still my number |
| Job lease (this chapter) | `lease_until` has passed | `lease_token` is still my number |

If the last column is empty, or contains a time, you have found the worker that will come back.

# Chapter 8. News Feed: Pay on Write or Pay on Read

In March 2023, X published a description of its recommendation system, and one sentence in it retired a diagram that many candidates still draw: "We recently stopped using Fanout Service, a 12-year old service that was previously used to provide In-Network Tweets from a cache of Tweets for each user" ([X Engineering, 2023](https://blog.x.com/engineering/en_us/topics/open-source/2023/twitter-recommendation-algorithm)). The service that copied each post into every follower's cached timeline, the centerpiece of the standard answer, was gone.

That doesn't make copying wrong. It means "Twitter does it" was never a reason. Copying a post to every follower is a bet that those followers will come and read it, and the bet pays off or doesn't depending on how often people post, how often they read, and how many followers one author has. With those three numbers you can work out the answer in the room, and you can also say when it stops being the answer.

The bill for being fast arrives later. Once reads are served from memory, the database behind that memory is sized for the small share of requests that miss. What happens on the day they all miss? We'll price the copying first and come back to that day at the end.

## Requirements

### Functional

The interviewer says "design a news feed". Ask what a feed contains and in what order, because "ranked by a model" and "newest first" are different interviews. Suppose the answer is newest first, from people you follow.

- A user publishes a short text post and can delete it.
- A user follows and unfollows other users.
- A user reads a feed of posts from the people they follow, newest first, page by page.

Out of scope: ranking, recommendations from strangers, comments, and media files (a post carries text and links). We'll still mark where ranking would go.

### Non-Functional

- **N1.** A feed page returns in under 200 ms at p99.
- **N2.** A post that we push reaches 95% of its followers' timelines within 5 seconds.
- **N3.** No single author can delay everyone else's posts: N2 holds for the others while the largest account is posting.
- **N4.** Losing the cache may slow the feed or turn some requests away for a few minutes, but the databases never receive more than the 10,000 reads/s per node that we plan for.

N2 is a deliberate concession. If the product owner insisted that a post appear everywhere immediately, much of what follows would not be allowed. Five seconds of staleness is what we trade for speed.

## Estimation

| Assumption | Value |
|---|---|
| Daily users, feed opens each | 100M, 10 per day |
| New posts | 20M per day |
| Average followers per author | 200 |
| Peak factor, page size | ×3, 20 posts |

Feed opens come to 1 billion a day: 11,600/s on average, 34,800/s at peak. Posts are 231/s on average and 693/s at peak.

Start with one Postgres and no copies. A feed open looks up the newest posts of about 200 followed people, so the peak is 34,800 × 200, roughly 7 million index lookups a second. Chapter 2 gave one node 10,000 reads/s from memory. That number ends the simple design, and it's a read number. Posting would have fit easily.

Now copy every post ID into a list per follower. That is 20M × 200 = 4 billion writes a day, 46,300/s on average and 139,000/s at peak, and a feed open becomes one list read. Large, but these are tiny writes to memory. If a timeline keeps the newest 200 post IDs at about 100 bytes per entry, one user costs 20 KB and 100M users cost 2 TB: 40 Redis primaries at 50 GB each. At peak each of them handles 3,480 writes/s and 870 reads/s, far below what a node can do. Memory sets the node count.

The third number is easy to forget. The list holds IDs, and somebody has to turn them into posts. At peak that is 34,800 × 20 = 696,000 post reads/s. The post cache therefore needs seven Redis nodes of its own, and we run eight so that it can lose one. Memory isn't the limit there, since a full day of posts is only about 20 GB. With 99% of the reads answered by that cache, the database sees 6,960/s. With 90%, it sees 69,600/s. Nine points of hit rate are a factor of ten at the database, which is what N4 is about.

## Entities and API

| Entity | Key columns |
|---|---|
| `posts` | **post_id**, author_id, body, idempotency_key, created_at, deleted_at |
| `follows_by_follower` | **follower_id, followee_id** |
| `follows_by_followee` | **followee_id, follower_id** |
| `tl:{user_id}` (Redis) | newest 200 post IDs, a sorted set |
| `post:{post_id}` (Redis) | cached post, TTL 1 hour ± 10% |
| `recent:{author_id}` (Redis) | newest 200 post IDs of a large author |

Follow edges are stored twice because we ask two questions: "whom do I follow?" and "who follows me?". There are 20 billion of them at about 50 bytes, 1 TB in each direction. Each copy is sharded by its first column, so each question touches one shard, and the second copy is fed asynchronously from the first. `posts` is sharded by `author_id` and grows by 7.3 TB a year. We spread it over 16 databases.

| Endpoint | Purpose | Responses |
|---|---|---|
| `POST /v1/posts` | publish, with `Idempotency-Key` | 201 |
| `DELETE /v1/posts/{post_id}` | delete own post | 204, 404 |
| `GET /v1/feed?limit=20&cursor=` | read the feed | 200 with `items`, `next_cursor` |
| `PUT /v1/users/{user_id}/followers/me` | follow | 204 |
| `DELETE /v1/users/{user_id}/followers/me` | unfollow | 204 |

## High-Level Design

```mermaid
flowchart TB
  C[Client] --> P[Post service]
  C --> F[Feed service]
  P --> D[(Posts)]
  D -.-> K1[[posts.created]]
  K1 -.-> S[Fan-out splitter]
  G[(Follow edges)] --> S
  S -.-> K2[[feed.fanout]]
  K2 -.-> W[Timeline workers]
  W --> T[(Timeline cache)]
  F --> T
  F --> H[(Post cache)]
  H --> D
```
Figure 1. Writes flow through two topics into timelines; reads merge timelines and hydrate posts.

Publishing is one transaction in Postgres: the post row and an outbox row, the pattern from Chapter 6. The author gets a 201 as soon as it has committed and reached a standby. Everything after that is asynchronous. A relay moves the event to the `posts.created` topic, a splitter looks up the author's followers and cuts them into batches, and timeline workers add the post ID to each follower's list.

Reading goes the other way. The feed service reads the user's timeline, merges in posts from a few very large authors, takes the newest 20 IDs, and fetches their bodies from the post cache. This last step is called hydration, and it is where deleted posts disappear: the ID may still sit in up to 100,000 timelines, but the body says `deleted_at` and the post is dropped. If you later add ranking, it goes between the merge and hydration, over a few hundred candidates instead of 20.

Postgres holds the truth. Any timeline can be thrown away and rebuilt from posts and follow edges, so we don't push to users who have been away for 30 days. When one comes back, we rebuild the list.

That rebuild needs some care. A worker that adds a post to a timeline that doesn't exist would create a list with one entry, and the feed service would take it for the user's whole feed. So the worker checks that the key exists and adds the ID in one atomic script, as in Chapter 4, and otherwise skips the user. The rebuild then has to cover the moment before its key appeared: it queries Postgres, writes the list, and queries once more for the last minute's posts. Following or unfollowing someone uses the same path: we delete the timeline, and the next read rebuilds it.

Operationally, watch the hit ratio of the post cache and alert below 98%. That sounds healthy until you do the subtraction: 2% of 696,000 is 13,920 reads/s, twice the database load that the 99% plan allows for. The alert guards N4 while there is still room.

## Deep Dive: Push, Pull, or Both

Pushing (fan-out on write) does the work when a post is created. Pulling (fan-out on read) does it when a feed is opened. Which costs less, and which one keeps N2 and N3?

The clearest published treatment is Feeding Frenzy, by [Silberstein and colleagues at SIGMOD 2010](https://jeffterrace.com/docs/feeding-frenzy-sigmod10-web.pdf). It decides separately for every pair of one author and one follower, by comparing two rates: how often this author posts and how often this follower reads. If the reader opens the feed more often than the author posts, push, because each copy is written once and read many times. If the author posts more often than the reader looks, pull. The authors also show that making this local choice for each pair gives the lowest total cost.

Put our averages in. An author posts 0.2 times a day and a reader opens the feed 10 times a day, so reads outnumber posts fifty to one and pushing wins by a wide margin. Swap in a news bot that posts 50 times a day and a reader who opens the app twice a week, and pushing writes 175 copies between two visits, many of which are trimmed before anyone sees them.

Notice what the model leaves out: the number of followers. The usual interview rule says "pull for celebrities", and on total cost alone that isn't what the paper found. A celebrity who posts rarely to followers who read constantly is a fine case for pushing. The reason to pull is the burst. Say the workers have 100,000 writes/s to spare. A post to 10 million followers takes them 100 seconds, which breaks N2 for that author, and during those 100 seconds everybody else's posts wait in the same queues, which breaks N3. An old secondhand figure shows the size of the problem: a [2013 summary of a Twitter talk](https://highscalability.com/the-architecture-twitter-uses-to-deal-with-150m-active-users/) reported up to 5 minutes for a post to reach 31 million followers.

So we push for authors with up to 100,000 followers, where one post takes a second of spare capacity, and pull above that. For a pulled author the fan-out is a single write to `recent:{author_id}`. Each feed open then reads the `recent` lists of the large authors that this user follows, kept as a short list next to the timeline, and merges them with it.

What does the pull side cost? An author with 10 million followers who each open the feed 10 times a day gets 100 million reads a day on one key, about 3,480/s at peak. One Redis node can take that. An author followed by everybody would get all 34,800/s, a third of a node's planned capacity on a single key. That is a **hot key**: adding Redis nodes doesn't help, because the key lives on one of them. The fix is a copy in the memory of each feed server, kept for one second. The reads on the key then depend on how many feed servers there are, not how many followers.

An author who crosses 100,000 needs a transition. We start writing the `recent` list, add the author to the followers' short lists in the background, and stop pushing only when that is done. In between, a post can arrive by both routes. The merge drops duplicates by `post_id`, so nobody sees it twice.

## Deep Dive: The Fan-Out Pipeline

Seen from the workers' side, N2 and N3 come down to who waits behind whom. Take a post by an author with 100,000 followers. The first version of the pipeline had one topic: a worker read "author 9 posted 5", looped over the followers, and wrote. Assume one worker manages 10,000 timeline writes a second. That event keeps it busy for 10 seconds.

Who waits for those 10 seconds? A Kafka topic is a **partitioned log**. Each partition is an append-only sequence, and an event's key decides which partition it goes to: "Events with the same event key (e.g., a customer or vehicle ID) are written to the same partition" ([Kafka documentation](https://kafka.apache.org/44/getting-started/introduction/)). Within a consumer group, each partition is read by one worker at a time, in order. So the key buys you order, and the price is that everything behind a slow event waits. Authors who share a partition with author 9 are now 10 seconds late, and N2 is broken for people who did nothing unusual.

The second version splits the work. `posts.created` is keyed by `author_id`, so one author's posts are handled in order. Its consumer, the splitter, writes to no timelines. It pages through the followers 1,000 at a time and emits one event per page to `feed.fanout`, keyed by the batch. A post becomes at most 100 batches, scattered over all partitions, and each occupies its worker for about 0.1 seconds. With 64 partitions, the largest pushed post adds only a couple of batches to a typical queue.

Capacity follows from the estimate. A peak of 139,000 writes/s at 10,000 per worker needs 14 workers. We'd run 28, because a pipeline that needs all its workers to keep up can never catch up after a pause.

What about crashes? Kafka gives at-least-once delivery by default: a worker that dies after writing 600 of its 1,000 timelines, but before recording its position in the log, leaves the batch to be processed again from the start. That is harmless here, because adding an ID that is already in the set changes nothing. The splitter is safe for the same reason. If it dies halfway and starts over, it emits some batches twice.

The number that tells you whether N2 holds is **consumer lag**, and it helps to express it in seconds. "Lag is 40,000 events" says nothing on its own. "The oldest unprocessed batch was created 9 seconds ago" says the requirement is broken.

## Deep Dive: Paging a List That Moves

This is N1, plus a promise nobody writes down: scrolling shouldn't repeat posts. With `OFFSET 20`, it will. A user reads the first 20 posts, 10 new ones arrive, and "skip 20" now lands 10 posts higher than it should. Half of page two is a rerun.

The fix is to page from a position in the data, so the cursor holds the last ID of the page. Post IDs are Snowflake-style (Chapter 3), roughly ordered by time, so "older than this ID" is close enough to "older than this post".

The obvious structure is a Redis sorted set with the post ID as its score. It works in every test you're likely to write, and then it breaks. A sorted-set score is a double, exact for integers only up to 2^53. With 22 bits below the timestamp, our IDs pass 2^53 about 25 days after the epoch. We tried two neighboring IDs from one year in, 132271570944000001 and 132271570944000002, on Redis 8.4, and both scores came back as `1.32271570944e+17`. The cursor can no longer tell the two posts apart, and a page boundary that falls between them repeats one or skips one.

So we keep the ID out of the score. The score is always 0 and the member is the ID, padded with zeros to 19 digits. Members with equal scores sort as strings, and for fixed-width digits string order is numeric order.

```
ZADD tl:42 0 0132271570944000001
ZADD tl:42 0 0132271570944000002
ZADD tl:42 0 0132271570944000003
ZADD tl:42 0 0132271570944000003
ZRANGE tl:42 + - BYLEX REV LIMIT 0 2
ZRANGE tl:42 (0132271570944000002 - BYLEX REV LIMIT 0 2
ZREMRANGEBYRANK tl:42 0 -201
```

The first three `ZADD` commands return 1. The fourth, a redelivered batch, returns 0 and leaves the set as it was, which is the harmless repeat we relied on above. The first `ZRANGE` returns the posts ending in 3 and 2. The second starts strictly below the cursor (the parenthesis means "excluding") and returns the post ending in 1. The last line trims the list to the newest 200. With 205 members it removed the five oldest. A list of 200 took 21,198 bytes in our test, about 106 bytes per entry, so the 100-byte assumption holds.

Two details follow. The `recent` lists use the same format, so one cursor bounds every list in the merge. And hydration may drop deleted posts, so a page of 20 IDs can yield 17 posts. We return 17, with a cursor taken from the twentieth ID. A client that treats a short page as the end of the feed has a bug, because only a null `next_cursor` means the end. A reader who scrolls past 200 leaves the cache and pulls older posts from Postgres. That is slower, and rare enough to accept.

## Deep Dive: The Day the Cache Is Cold

What N4 forbids has happened to larger teams than yours. In September 2010 Facebook was down for about two and a half hours. The stored copy of a configuration value had been changed to one that clients judged invalid. Every client that saw it tried to repair the cache by querying the databases, which only held the same bad value. The databases were overwhelmed and returned errors, and "every time a client got an error attempting to query one of the databases it interpreted it as an invalid value, and deleted the corresponding cache key" ([Facebook Engineering, 2010](https://engineering.fb.com/2010/09/23/uncategorized/more-details-on-today-s-outage/)). Each failure emptied more of the cache, which caused more queries, even after the value had been corrected. They had to stop all traffic to those databases, which meant turning off the site.

The first rule comes from there: an error is not a miss. When the database fails to answer, leave the cache alone, and don't let the request count as a reason to query again.

The second problem is one popular post whose entry expires. Post 5 is being read 5,000 times a second, the entry disappears, and a refill takes 20 ms. In that window 100 requests miss, and all 100 ask Postgres for the same row. This is a **cache stampede**. Random TTLs (our ± 10%) stop many keys from expiring together, but they don't help with one key. For that, let one request do the refill and make the others wait. The service sends this command with a token it has just drawn at random:

```
SET refill:post:5 <random-token> NX PX 3000
```

The first caller gets `OK` and queries Postgres. The others get nil, wait a few tens of milliseconds, and read the cache again. When the winner has stored the post, it releases the lease:

```lua
if redis.call('GET', KEYS[1]) == ARGV[1] then
  return redis.call('DEL', KEYS[1])
end
return 0
```

Why compare the token? Suppose request A takes the lease and stalls for 4 seconds. The lease expires after 3, and B takes a new one. A wakes up and deletes the key. Without the comparison, A has removed B's lease and a third request starts another query. With it, the script returns 0 and B is undisturbed. (Redis 8.4 and later can do the same with a single command, `DELEX refill:post:5 IFEQ <random-token>`.)

After the way Chapter 7 treated locks, this one may look careless: A and B can both be refilling. They can, and it costs one extra query. This lease exists to save work, and nothing would be wrong with the data if it failed every time. Facebook's memcache paper reports what such leases save. On a set of keys chosen because they were prone to this problem, measured over a week, the peak query rate fell from 17,000/s to 1,300/s ([Nishtala et al., NSDI 2013](https://www.usenix.org/system/files/conference/nsdi13/nsdi13-final170_update.pdf)).

Correctness needs its own answer. When a post is deleted we delete the cache entry; we never write a new value into it, because deletes can be repeated in any order. One race remains. A refill reads the live row, the author deletes the post and the cache entry, and then the refill stores the old body, which stays visible until its TTL runs out, about an hour. We send a second delete 5 seconds later to clear such late refills. It isn't airtight, and the TTL bounds what is left.

The third problem is the whole cache going at once, where one lease per key does nothing. The demand is 696,000 different reads a second at peak, and 16 databases can serve 160,000. Slack met this in February 2022, when a rollout cycled its cache nodes at a busy hour: "The database was overwhelmed as the read load increased superlinearly in relation to the percentage of cache misses" ([Slack Engineering, 2022](https://slack.engineering/slacks-incident-on-2-22-22/)). One cause of "superlinearly" was a query whose table was sharded by a different column. On a miss it had to ask every shard.

Look for that in our own design. A timeline holds post IDs, and `posts` is sharded by author. Given only a post ID, which shard do we ask? If the answer is "all 16", then every miss costs 16 queries and N4 is lost before the outage starts. So we put the answer in the ID. A Snowflake-style ID has 10 worker bits, or 1,024 worker numbers. We split `posts` into 64 logical shards, give each one 16 worker numbers, and generate a post's ID with a number that belongs to its author's shard. (That allows 16 post servers, each holding one number per shard.) A fixed table then turns any post ID into a logical shard, and one miss costs one read.

What remains is a limit. Each feed server caps the reads per second it sends to each database, so that all of them together stay under 10,000/s per node, and past the cap it answers 503 with `Retry-After`. Popular posts come back first, because most requests want them. Even in the worst case, where every read is for a different post, 160,000/s reloads a full day of posts (20 million) in 125 seconds. Then the cap stops mattering and the feed recovers without anyone touching it.

Timelines deserve the same suspicion. Losing one of the 40 Redis primaries means up to 870 rebuilds a second, each looking up about 200 authors: 174,000 lookups a second, more than all 16 databases can serve. One dead cache node out of 40 could take down the feed for everybody. So every primary has a replica, although nothing in Redis is precious, and rebuilds run under their own cap, inside the same 10,000 reads/s per node.

## What Breaks at Ten Times the Load

A billion daily users means 348,000 feed opens and 1.39 million timeline writes a second at peak. Neither breaks the design. Both spread over more nodes, and no single key gets hotter with the one-second copies in place.

Memory goes first, or rather the bill for it. Timelines grow to 20 TB, which is 400 primaries and as many replicas. Before you buy them, ask who uses them. The estimate gives a timeline to every daily user, but someone who opens the feed once a day gains little from 200 entries prepared in advance. Shorten the 30-day cutoff, or keep 50 entries for light readers and pull the rest.

Next come the readers who follow too many accounts. We've worried about authors with many followers, but a user who follows 100,000 people receives a constant stream of writes and can read almost none of it. Bluesky, with about 32 million users in early 2025, decided that such timelines may lose entries. Its write-up of [lossy timelines](https://jazco.dev/2025/02/19/imperfection/) says that dropping some of these writes cut the p99 time to fan out a post by over 96%. That figure is the company's own, but the idea travels well: the requirement never said that a feed nobody can finish has to be complete.

The databases behind the cache are the third problem, and they come with a trap. At 6.96 million post reads a second, a 99% hit rate leaves 69,600/s for Postgres. That is comfortable for 16 nodes in normal operation, so nothing forces you to grow them. Meanwhile a cold cache now asks for more than forty times what they can serve. Size and rehearse for the cold day. The next chapter opens up the kind of store you would build if you wanted that layer to spread its load by itself.

All of this has been about how to deliver a post to a follower cheaply. The cheapest delivery is the one to the person who hasn't opened the app in a month. We found out how to do that one early on: we don't.

# Chapter 9. Key-Value Store: When the Copies Disagree

A key-value store looks like a hash map with a network cable: `put(key, value)`, `get(key)`, and a few machines because it doesn't fit on one. If that were the whole problem, you could solve it before the interviewer finished the sentence, by hashing the key and picking a machine.

The trouble begins with the second copy. One machine will fail, so you keep each value on three. From then on `get` is a harder question than it looks, because the three may not agree. One missed the last write. One is a second behind and doesn't know it. Two clients wrote at the same moment and the copies saw them in opposite orders. A hash map never has to say which of its answers is right.

So the design is about what the store promises when copies differ, and what each promise costs in latency, lost writes, or refused requests. Our earlier designs treated the store as given, and this time we build one.

## Requirements

Our store is an internal platform. Other teams keep sessions, shopping carts, and preferences in it. Their needs differ, so ask early: may a read be stale? May a write be lost? The answer is "sometimes" to both, which tells us that the caller should choose for each request or each table.

### Functional

- Put, get, and delete an item by key, with an optional expiry time.
- Write only if the item hasn't changed since the caller read it.
- Group items under one partition key, and list them in order of a second key.

Out of scope: secondary indexes, transactions over several items, and a query language.

### Non-Functional

- **N1.** Inside a region, reads finish in under 10 ms and writes in under 20 ms at p99.
- **N2.** After a node failure, writes to the affected keys resume within 5 seconds. Losing a whole zone loses no acknowledged write.
- **N3.** A conditional write never overwrites a version its caller has not seen. The promise covers one key within one region.
- **N4.** Adding a node moves only that node's fair share of the data, without downtime.
- **N5.** A second region is at most 5 seconds behind at p99. If we lose the first region, the writes in that gap may be lost.

Say N5 aloud and wait for a reaction. Someone has to accept that sentence, and it had better not be you alone.

## Estimation

| Assumption | Value |
|---|---|
| Requests | 400,000/s average, 1,000,000/s peak (×2.5) |
| Mix | 4 reads to 1 write |
| Items | 10 billion of 1 KB |
| Copies | 3, one in each of three zones |
| Partition size limit | 10 GB |

At peak that is 800,000 reads and 200,000 writes a second over 10 TB of data. One Postgres primary was planned at 5,000 writes/s, so we'd need forty of them for the writes alone. This prompt asks for partitioning from the start.

At 10 GB each, 10 TB makes 1,000 partitions, and three copies make 3,000 replicas, or 30 TB. Suppose load were spread evenly. One partition would then see 800 reads and 200 writes a second. For its ceiling we borrow a published figure: a DynamoDB partition delivers at most [3,000 read units and 1,000 write units a second](https://docs.aws.amazon.com/amazondynamodb/latest/developerguide/bp-partition-key-design.html), and for 1 KB items a unit is one strong read or one write. The average partition has room for 3.75 times its reads and 5 times its writes. Only uneven load can hurt us, and one deep dive is about that.

For machines, take 36 nodes, 12 per zone. Each holds 833 GB, which is about 83 replicas, and leads about 28 of them. Every write lands on three nodes and every strong read goes to one, so a node handles 16,700 writes and 22,200 reads a second at peak. If a zone disappears, the other 24 nodes carry 50,000 operations/s each. We assume a node can do 60,000 small operations/s. The loss of a zone set the size of this cluster, and normal load didn't.

## Entities and API

| Entity | Key columns |
|---|---|
| Item | **partition_key, sort_key** (may be empty), value, version, expires_at, updated_at; at most 400 KB |
| Partition map | **partition_id**, hash range, replicas, leader node, epoch |
| Table settings | home region, `replication` async or sync, `writers` one_region or every_region |

| Endpoint | Purpose | Responses |
|---|---|---|
| `GET /v1/tables/{table}/items/{partition_key}/{sort_key}?consistency=` | read one item, `strong` or `eventual` | 200 {value, version}, 404 |
| `PUT` same path {value, expires_at?, if_version?} | write one item | 200 {version}, 409 `version_conflict` |
| `DELETE` same path, optional `if_version` | delete one item | 204, 409 |
| `GET /v1/tables/{table}/items/{partition_key}?from=&to=&limit=&cursor=` | list in sort-key order, up or down, with the same `consistency` choice | 200 |

Any call can get 429 `partition_throttled`. A strong read returns the latest acknowledged write to that key, within its home region; an eventual read may return an older one. `if_version` carries the version the caller last read, and `if_version: 0` means "only if the item does not exist". A 409 includes the `current_version`.

A PUT needs no idempotency key, because it states the final value and repeating it does no harm. That holds only while nobody else writes. If your first attempt succeeded but the response was lost, and another client has since stored something newer, your retry puts the old value back. Callers who care send `if_version`.

## High-Level Design

```mermaid
flowchart TB
  C[Client] --> R[Request router]
  M[Partition map service] -.-> R
  R --> A[(Leader, zone A)]
  A --> B[(Replica, zone B)]
  A --> D[(Replica, zone C)]
  A -.-> E[(Second region)]
```
Figure 1. One partition. The leader orders writes and copies them to two zones, and later to another region.

A PUT takes this path. A router hashes the partition key, finds the partition in its cached copy of the map, and sends the request to that partition's leader. The leader checks `if_version`, gives the write the next position in the partition's log, writes it to its own log, and sends it to both follower replicas. When one of them confirms, two of three copies have the write on disk, and the client gets its 200. The wait includes one cross-zone round trip of about 1 ms, which leaves most of N1's 20 ms for disks and queues. The version we return is the log position, so within a region a key's version never repeats, not even after an item is deleted and created again.

Below the log, each node keeps an LSM tree (log-structured merge tree). A write goes to the log and into a sorted table in memory. When that table fills up, it is written out as an immutable sorted file, and a background task called compaction merges files and drops old versions. Writes never wait to find and change a page on disk, which suits a store where each write lands three times. Reads pay for it: the item may be in memory or in any of several files. A small Bloom filter per file answers "definitely not here" and saves most of the useless lookups. Postgres makes the opposite trade. Its B-tree finds a row in one place and updates that place, giving steadier reads for more work per small write.

A delete in an LSM tree is also a write. It adds a marker, a **tombstone**, that hides older versions until compaction removes both. Until then, reads have to step over it. Discord once had a channel with a single live message behind millions of deleted ones, and it took [20 seconds to load](https://discord.com/blog/how-discord-stores-billions-of-messages). Expiry works the same way: we check `expires_at` when we read, because removal from disk happens whenever compaction gets there.

Count the partitions that have fewer than three healthy replicas, and alert when any of them stays that way for more than 30 minutes, since declaring a node lost and rebuilding it should take about 18. A partition with two copies serves traffic normally, so nobody will complain, but N2 is already thin: it is one failure away from refusing writes and two from losing acknowledged ones.

## Deep Dive: Which Node Has This Key?

Begin with the obvious rule, `hash(key) mod 36`. It spreads keys evenly and needs no lookup table. Then you buy node 37 and the rule becomes `mod 37`. A key stays put only if both remainders agree, so 97.3% of all keys now belong somewhere else. To add 1/37 of capacity you'd copy 29 of your 30 TB, where N4 allows a new node only its fair share.

**Consistent hashing** removes that. Picture the hash values as a ring. Each node sits at some point on it, and a key belongs to the first node clockwise from its hash. A new node takes over only the arc between itself and its predecessor. [Karger and colleagues](https://www.cs.princeton.edu/courses/archive/fall09/cos518/papers/chash.pdf) described it in 1997 as a hash function "which changes minimally as the range of the function changes".

One point per node isn't enough. Random points cut the ring into unequal arcs, and when a node dies its entire arc falls on a single neighbor. So each node gets many points, called virtual nodes. The arcs average out, and a dead node's keys scatter over all survivors. Now node 37 takes 1/37 of the data, 2.7% or 811 GB, a little from everyone.

Even that evens out keys, not requests. When any server may take a request, as in a cache tier, you can add a cap: if a server already has 1.25 times the average load, pass the request on to the next one along the ring. That is [consistent hashing with bounded loads](https://arxiv.org/abs/1608.01350), and the paper reports that Vimeo found 1.25 satisfactory. It doesn't suit us, because the next node along doesn't have the data.

A ring needs no coordinator beyond a list of members. Chapter 10 uses one for exactly that reason. Our store needs coordination anyway, to know who leads each partition, so it can afford something plainer: a table. The hash space is cut into 1,000 fixed ranges, and the **partition map** says which three nodes hold each. Small partitions with a map do the job of virtual nodes, and an operator can also move one partition by hand. In practice we'd add nodes in threes, one per zone, to keep the zones level.

How does a partition move without downtime? The new node copies a snapshot while the old replicas keep serving, then replays the log until it has caught up, and only then replaces an old replica in the map. The change raises that partition's **epoch**, a counter in the map. A router with an outdated map will send a request to the old place. The node there answers "not mine, the epoch is 19", and the router refreshes and tries again.

## Deep Dive: A Quorum Is Not a Promise

A conditional write (N3) has to know which version is current. A claim you'll hear often is that quorums settle that: with N = 3 copies, wait for W = 2 on writes and R = 2 on reads. Since R + W > N, every read overlaps every write, so the store is consistent.

The overlap is real. Now trace a write in progress. A client is changing a value from 1 to 2, and so far only copy A has it. Reader one asks A and B, sees 2, and takes the newer. A moment later, reader two asks B and C, and both still say 1. Reader two came later and saw the older value. No machine failed, and every request followed the rule. (Readers can close this gap by writing the newer value back to a quorum before they answer.)

Two writers are worse off. One client's write reaches A and then B, while another's reaches C and then B. Each has its two confirmations. Which one wins? A **quorum** counts copies and gives no order to concurrent writes. And if the store accepts writes on stand-in nodes when the proper ones are unreachable, a sloppy quorum, even the overlap is gone.

This is the leaderless design from Amazon's 2007 paper on [Dynamo](https://www.allthingsdistributed.com/files/amazon-dynamo-sosp2007.pdf), whose common setting for (N, R, W) was (3, 2, 2). It was a deliberate choice, made for the shopping cart, where refusing a write costs more than sorting things out later. When versions conflict, the store keeps both and hands them to the application, which merges them. A merged cart contains every item from both sides. It may also contain something the customer had removed, because a union can't tell "removed here" from "never seen there". How often does it happen? In a 24-hour trace of the cart service, 99.94% of requests saw exactly one version. (Dynamo the paper is not DynamoDB the product, which has a leader for each partition.)

The other common rule is **last write wins** (LWW): each write carries a timestamp, and the higher one stays. The other write is thrown away. If node B's clock is 200 ms behind, a write that B accepts just after one on node A loses to it, though the client was told "OK". For a last-seen time, nobody cares. For a cart or a balance, that is a lost update with a success code.

N3 rules both out, since "only if the version is 7" needs one agreed order of the writes to a key. The plainest way to get it is a leader for each partition. All writes pass through the leader's log, replicated to a majority as in [Raft](https://raft.github.io/raft.pdf).

```text
put(key, value, if_version, epoch):
  if epoch != my_epoch or not lease_is_valid():
    return WRONG_LEADER
  lock key
  current = version(key), or 0 if absent
  if if_version is given and if_version != current:
    return 409 (current)
  position = append_to_log(key, value)
  wait until 2 of 3 logs have position
  apply(key, value, version = position)
  return 200 (position)
```

Take two support agents who open the same preferences at version 7. Both press save, and both requests say `if_version: 7`. The leader handles one first, and the item is now at version 12. The second finds 12 where it expected 7 and gets a 409. The agent sees the change and decides again. This is Chapter 5's conditional update, moved into the store.

Two edges are worth raising before you're asked. If the wait for the second log times out, the leader doesn't know whether the write will survive. It must answer "unknown", like the payment processor in Chapter 6, and keep the key locked until the entry commits or another leader takes over. Otherwise the next `if_version` would be checked against a version that is about to change. And a retry of a conditional write that did succeed gets a 409, caused by its own first attempt. The client reads the item and compares. If its value is there, it's done.

Strong reads go to the leader as well, with one precaution: a leader that has been replaced and doesn't know it would answer from old data. It therefore answers only while it holds a **lease** that its follower replicas have agreed to and that it keeps renewing. Eventual reads go to any replica.

What did we pay? If a leader is unreachable, its keys accept no writes for a few seconds, where Dynamo would have carried on. In Chapter 2's terms, we refuse rather than answer, and our reason is N3. A platform that stored only carts could choose the other way.

## Deep Dive: One Partition Is on Fire

Discord described the symptom in 2023: "One channel and bucket pair received a large amount of traffic, and latency in the node would increase as the node tried harder and harder to serve traffic and fell further and further behind" ([Discord, 2023](https://discord.com/blog/how-discord-stores-trillions-of-messages)). Reads needed a quorum, so queries that touched the slow node for other channels slowed down too, and one busy channel was felt across the cluster.

The first defense is to refuse. A partition gets a token bucket (Chapter 4) set to its ceiling, and requests above that receive 429. It's harsh on one customer and keeps the 27 other partitions this node leads within N1. A second bucket limits the whole table. DynamoDB began with only static limits per partition. Divide a table's 40,000 reads/s over 1,000 partitions and each may do 40/s, so a mildly popular key is throttled while the table sits idle. Its engineers moved to [global admission control](https://www.usenix.org/system/files/atc22-elhemali.pdf), a table-wide token budget with caps for partitions and nodes behind it.

The next step is to split a **hot partition**. If its load comes from many keys, cutting its hash range in half sends half of them to another node. But if one key takes all the traffic, the split puts that key in one half and leaves an empty partition beside it. No split can divide one key, and neither can a ring.

Say a single item is read 9,000 times a second, three times the ceiling. What is left?

- Eventual reads. Spread over three replicas, that is 3,000/s each, exactly at the limit and with no headroom.
- Coalescing. If a router already has a read for this key in flight, later requests wait for its result. Discord does this in front of its database: "If multiple users are requesting the same row at the same time, we'll only query the database once." With 5 ms per read, one router sends at most 200 reads a second for one key, so ten routers send at most 2,000/s however many people ask.
- A cache, once those two are not enough.

Coalescing has a catch. A read leaves the leader with value 1, a write of 2 completes, and then a new strong read arrives at the router and joins the one in flight. It gets 1, although the write finished before it asked. So only eventual reads may join a read in progress. Strong ones have to wait for the next.

Hot writes are harder, since every copy must take every write. If the item is a counter, spread it over ten keys, `sale#0` to `sale#9`, add to a random one, and sum all ten when reading. Each key takes a tenth of the writes. You give up the conditional write on the total, because no single version covers it, so this works for likes but not for seats. Often the better cure is in the key itself. A partition key of today's date sends every write in the company to one partition until midnight.

## Deep Dive: Losing a Node, a Zone, a Region

This is N2 and N5, taken as one failure that keeps getting bigger.

```mermaid
sequenceDiagram
  participant A as Leader A
  participant B as Replica B
  participant C as Replica C
  participant M as Partition map
  A->>B: log entry 12
  B-->>A: stored
  Note over A: stalls
  Note over B,C: heartbeats missed, lease ends after 2 s
  B->>C: vote for me, last entry 12
  C-->>B: yes
  B->>M: leader is B, epoch 19
  A->>C: log entry 13, epoch 18
  C-->>A: rejected
```
Figure 2. A stalled leader returns after its partition has moved on.

A **node** stalls. Its follower replicas miss several heartbeats, wait until the 2-second lease must have expired (plus a margin for clocks that run at different speeds), and elect a new leader. Only a replica whose log is complete enough for a majority can win. Every acknowledged write is on two of three copies, and any two copies that vote include at least one that has it. The new leader records itself with epoch 19 and commits an entry of its own, which also settles whatever the old leader left unfinished, such as entry 12. Then writes resume, within 5 seconds.

Then the old leader wakes up, still sure of itself. Its lease has expired, so it won't serve reads. Its log entries carry epoch 18 and the others reject them. The epoch is Chapter 7's fencing token under another name.

We don't rebuild anything yet, because most nodes that vanish are rebooting. After 5 minutes the node is declared lost and its 83 replicas are copied to the other 11 nodes in the same zone. At 100 MB/s each, 833 GB takes about 13 minutes. Copying to one replacement machine would take 2.3 hours. (A replica that was merely away for a while replays the log. Leaderless stores, which have no single log to replay, compare trees of hashes, called Merkle trees, and copy only the ranges whose hashes differ.)

A **zone** goes dark. Each partition loses one copy, the remaining two form a majority, and acknowledged writes are safe. But two of two must now confirm each write, so one slow node is enough to slow its partitions. And don't let the 5-minute rule fire for 12 nodes at once. The copies belong in the zone that is down, so there is nowhere to put them until it returns.

A **region** is different, because the distance is. Our second region is 50 ms away. Wait for it, and every write takes at least 50 ms, which breaks N1's 20 ms. Don't wait, and you may lose whatever is in flight. With a typical lag of 1 second, that is 80,000 acknowledged writes at average load and 200,000 at peak. At the 5 seconds that N5 allows, it is five times as many. No quorum setting gets around this. The table setting `replication` lets each team choose, with asynchronous as the default, and a team that chooses `sync` accepts a slower write.

Failing over is also a decision to abandon those writes. Stop the first region before promoting the second. If it is only cut off, it still has its majorities and goes on acknowledging writes that will be abandoned too. When the first region comes back, it holds entries that the second never saw. Its epoch is out of date, so it can't resume as the home region. We keep the orphaned writes in a list for the table's owner, because a store can't know whether a two-hour-old preference should replace a newer one.

Some teams will ask to write in both regions. With `writers` set to `every_region` they can, and conflicts are settled by last write wins on (timestamp, region). Both regions end up agreeing. Of two concurrent writes, one silently disappears, and N3 no longer holds between regions, which is why N3 says "within one region".

## If the Interviewer Changes the Prompt

"Good. Now make it a distributed cache." This is a common turn, and it tests whether you know which part of the design served which requirement.

N1 gets tighter: a cache should answer in about a millisecond, so values stay in memory and a write waits for no other zone. N2 changes the most. Nothing in a cache is the only copy, so the log goes, and "no acknowledged write is lost" becomes "a miss is always allowed". You drop at least one of the three replicas. Keep a second only if the database behind the cache couldn't survive the misses from one dead node, which is the calculation we did for timelines in Chapter 8. N3 usually goes too, though a version on each entry is cheap and stops a late refill from replacing newer data. N4 stays, and gets easier, because a key that moves can simply be missed once. That makes the ring attractive again, bounded loads included. N5 disappears: each region fills its own cache.

Then add what a store didn't need. Memory is finite, so entries must be evicted, and each one needs a time to live. A miss on a popular key now causes a stampede, so the refill lease from Chapter 8 comes with the design. The hot key hasn't gone anywhere either: one very popular key still lands on one node.

Then test the vocabulary on a real product. The [Cassandra documentation](https://cassandra.apache.org/doc/latest/cassandra/architecture/dynamo.html) says: "Updates resolve according to the conflict resolution rule of last write wins." You may have read past that sentence before. Now it tells you that two concurrent writes to the same cell leave one survivor, that clocks choose which, that the loser was told it had succeeded, and that raising R and W won't change any of it.

# Chapter 10. Chat: Ten Million Open Connections

In 2023 an engineer at Discord explained the company's scaling problem with a very small message. "If a server has 1000 people online, and they all were to say 'I love jello' once, that's 1 million notifications" ([Discord, "Maxjourney"](https://discord.com/blog/maxjourney-pushing-discords-limits-with-a-million-plus-online-users-in-a-single-server)). A thousand short sentences are nothing to store. Delivering them is a thousand times as much work.

The multiplication is familiar from Chapter 8, where one post became many timeline writes. A feed, though, may be five seconds late, and nobody notices when two posts swap places. Chat is a conversation. The answer must not appear before the question, a message must not vanish after the phone has shown it as sent, and the person waiting for a reply is looking at the screen.

There is a second difference. In every design so far, a request came in, an answer went out, and the server forgot the client. Here the server has to be able to speak first, so the client keeps a connection open, and that connection lives in the memory of one machine. What happens to it when the machine goes away? With ten million of them, that question shapes the design.

## Requirements

### Functional

- Users send text messages in direct chats and in groups of up to 1,000 members.
- Members who are online receive messages as they are sent. Members who were offline catch up when they return.
- Users can scroll back through the history and see how far others have read.

Out of scope: media, end-to-end encryption, search, and push notifications to phones that aren't connected (a job for Chapter 7's scheduler).

Ask about the group limit early. A thousand members and a hundred thousand members are different systems, and the interviewer may not have thought about which one they mean.

### Non-Functional

- **N1.** A message reaches online members in the same region in under 500 ms at p99.
- **N2.** A message we have acknowledged to its sender is never lost.
- **N3.** Every conversation has one order, and all members see that order.
- **N4.** Losing a zone does not become an outage: clients are connected again within about a minute, and no surviving host goes over 100,000 connections.

## Estimation

| Assumption | Value |
|---|---|
| Daily users, messages each | 50M, 40 per day |
| Average recipients per message | 5 |
| Connections at the same time | 10M |
| Stored size of a message | 300 bytes |
| Peak factor | ×3 |

Messages arrive at 23,100/s on average and 69,300/s at peak. With five recipients each, that becomes 116,000 deliveries/s on average and 347,000/s at peak.

Could one Postgres store them? The peak is fourteen times our planning number for writes, and the volume settles it: 600 GB a day, 219 TB a year, 657 TB with three copies. So messages go to the store we built in Chapter 9, with a leader for each partition and three replicas. They get a cluster of their own, because that platform was sized for 10 TB. Conversations and memberships are small and relational, change rarely, and stay in Postgres, sharded by `conversation_id`. How far each member has read changes all day, so that goes to the message cluster as well.

Then the connections. Chapter 2 planned 100,000 per host, which suggests 100 hosts for 10 million. But if a zone fails, the hosts that are left must hold all 10 million, so we need 100 after losing a third: 150 hosts, 66,700 connections each on a normal day. Notice what sized this fleet. The message rate is only about 2,300 deliveries/s per host at peak, and heartbeats every 30 seconds add 2,220/s that never leave the host's memory.

## Entities and API

| Entity | Key columns |
|---|---|
| `conversations` (Postgres) | **conversation_id**, kind, created_by, idempotency_key |
| `conversation_members` (Postgres) | **conversation_id, user_id**, joined_at |
| `messages` (partitioned store) | partition key **(conversation_id, bucket)**, sort key **seq**; sender_id, client_message_id, body, sent_at |
| `read_positions` (partitioned store) | partition key **conversation_id**, sort key **user_id**; last_read_seq |
| `conn:{user_id}` (Redis) | IDs of the gateways where this user is connected |

A second copy of the memberships, keyed by user, serves the conversation list.

| Endpoint | Purpose | Responses |
|---|---|---|
| `GET /v1/ws` | upgrade to a WebSocket | 101 |
| `POST /v1/conversations` | create, with `Idempotency-Key` | 201 |
| `GET /v1/conversations` | the caller's conversations | 200 |
| `GET /v1/conversations/{conversation_id}/messages?after_seq=&limit=` | history and catching up (`before_seq` to scroll back) | 200 |
| `GET /v1/conversations/{conversation_id}/read-positions` | how far each member has read | 200 |

On the WebSocket, both sides send small JSON frames:

```json
{"type":"send","client_message_id":"5f0c…","conversation_id":"8001","body":"dinner at 7?"}
{"type":"ack","client_message_id":"5f0c…","seq":318}
{"type":"message","conversation_id":"8001","seq":318,"sender_id":"42","body":"dinner at 7?","sent_at":"2026-12-01T18:02:11Z"}
{"type":"read","conversation_id":"8001","up_to_seq":318}
```

The first and last come from clients, the middle two from the server. The client creates `client_message_id` when the user presses send and reuses it on every resend, so it plays the part of the idempotency key. `seq` is the message's number within its conversation: 1, 2, 3, with no gaps. Most of what follows depends on those two fields.

## High-Level Design

```mermaid
flowchart TB
  A[Sender] --> G1[Gateway 1]
  G1 --> O[Channel server]
  O --> M[("Messages, read positions")]
  O --> R[(Connection cache)]
  O --> G2[Gateway 2]
  G2 --> B[Recipient]
  O --> P[(Conversations)]
```
Figure 1. The sender's gateway hands the message to the conversation's owner, which stores it and delivers it.

Two kinds of servers do the work. **Gateways** hold the WebSockets. They know which users are connected to them and nothing about conversations. **Channel servers** each own a share of the conversations. The owner of a conversation numbers its messages, stores them, and sends them out. Slack describes a [similar split](https://slack.engineering/real-time-messaging/), with stateful channel servers behind gateway servers. We run 30 channel servers, ten per zone, for about 2,300 messages/s each at peak.

A message travels like this. The sender's gateway finds the owner of conversation 8001 and forwards the frame. The owner checks that the sender is a member, gives the message `seq` 318, and writes it to the message store. When the store has it on two of three replicas, the owner looks up which gateways hold the other members, sends each gateway one copy with a list of its users, and acknowledges the sender. Members who aren't connected are skipped and will ask for what they missed.

Not everything deserves this care. "Ana is typing" and the green dot go from gateway to owner to gateways and are never stored. If one is lost, the next one corrects it. Read positions sit in between. One write per message read could reach the 347,000/s of the deliveries. So the gateway holds `read` frames for a few seconds and passes on only the highest `up_to_seq`. If one update covers five messages, that leaves 23,200/s on average and 69,400/s at peak, about as many writes as the messages themselves. The message cluster, sized by its disks, has room for them. The owner never moves a position backward or past its latest message, and writes it as one small item per member. Losing an update is harmless: something looks unread until the next one. The app fetches the positions when a user opens a conversation. An eventual read is enough, and simultaneous requests for the same list can share one read, as in Chapter 9. Pushing every change to the other members would add another round of fan-out, so we leave that out and say so.

For operations, watch the rate of new connections per gateway and alert above 1,000 a second. On a normal day it is a tiny fraction of that. The planned loss of a zone brings 1,110/s to each surviving host, so the alert says that N4 is being tested right now, whatever the cause.

## Deep Dive: From Send to Ack

Two promises meet here, one order (N3) and no lost message (N2). Take order first. The natural idea is to sort by time. Whose time? Two phones disagree by seconds, so a reply can carry an earlier timestamp than its question. Server time is better but still comes from several machines: the question passes through a gateway whose clock is 40 ms ahead, the answer through one that isn't, and they swap again. Our Snowflake-style IDs are only roughly ordered across machines for the same reason.

So we let one process per conversation hand out numbers. That gives us order, and gaps in the numbers become visible to everyone, which turns out to be as useful. But "one process" is a wish. Chapter 7's worker taught us that the old owner may not know it has been replaced. Let's trace that.

```mermaid
sequenceDiagram
  participant A as Old owner A
  participant S as Message store
  participant B as New owner B
  Note over A: stalls, next seq 318
  B->>S: read the last messages
  S-->>B: 317 is the newest
  B->>S: insert 318 if absent
  S-->>B: stored
  Note over A: wakes up
  A->>S: insert 318 if absent
  S-->>A: 409 conflict
  Note over A: drops the conversation
```
Figure 2. Two servers believe they own the conversation, and the store settles it.

Every message is a conditional insert, `if_version: 0` in Chapter 9's terms: store this only if nothing exists under (conversation, bucket, 318). Both owners try, one succeeds, and the loser learns that it is out of date. It doesn't matter which one wins. If A had been slightly faster, B would have received the 409, reloaded, and continued at 319. The order stays single because the store decides it. Ownership only makes conflicts rare, and an owner that takes over reads with strong consistency, so it starts from the true end of the conversation.

There is a hole in this if you're generous with parallelism. Suppose A, before it stalled, had been allowed to send 318 and 319 at the same time. When it wakes, 318 is rejected, but 319 may be accepted if B hasn't used that number yet. Now A's second message sits in B's conversation. So an owner keeps only one insert in flight per conversation, and drops the conversation at the first 409. At about 5 ms per insert, a conversation can still take 200 messages a second. No group of people can read that fast.

A timeout is again a third outcome. If the store doesn't answer, the owner can't tell whether 318 exists, so it repeats the same insert. A 409 now has two possible meanings, and reading the item tells them apart. If 318 carries our own `client_message_id`, the first attempt worked. If it carries another one, someone else owns the conversation.

Now the sender's side. The phone sends, the train enters a tunnel, and no ack arrives. The client sends the same frame again with the same `client_message_id`. The owner remembers the IDs of the last 1,000 messages in each active conversation. It finds this one and answers with `seq` 318 instead of storing a second copy. A new owner rebuilds this memory from the store when it takes over, by reading those 1,000 messages. A resend that arrives more than 1,000 messages late can still get in twice, so clients also drop repeats by `client_message_id`.

When exactly should the owner acknowledge? Certainly after the store has confirmed, or N2 is a lie. But look at the crash right after that. If we acknowledge first and deliver second, the owner can die in between. The message is safe and the sender is content. The recipients, connected and healthy, know nothing, and if nobody writes again they won't find out for hours. So we hand the message to the gateways first and acknowledge second. If the owner dies before the ack, the client resends, the new owner finds 318 in its memory, sends it to the gateways again, and acknowledges. Recipients who already have 318 ignore the repeat. We give an unreachable gateway 50 ms and then acknowledge anyway, so that one sick host doesn't hold up everyone's sends. The owner keeps trying that gateway in the background. If it is dead, its clients reconnect and catch up.

What still slips through is caught by the numbers. A client that holds 317 and receives 319 knows that it is missing exactly one message and requests `after_seq=317`. It shows 319 once 318 has arrived. Without dense numbers, it could only suspect.

## Deep Dive: Two Billion Messages a Day

This is N2 on disk. Chapter 9's store asks one thing of us, a partition key and a sort key. It keeps items under one partition key together and sorted, and a partition key can't grow past one 10 GB partition, because its hash can't be split.

Try `conversation_id` as the partition key and `seq` as the sort key. Reading a page is perfect. But a conversation never ends, and at 300 bytes a message the limit arrives at 33 million messages. A busy automated channel could get there, and by then you'd be migrating it under load.

So each conversation is cut into buckets. By day is the natural idea. A family chat with three messages a week would then have a partition for each of those days, and loading its last 50 messages would mean asking for one mostly empty day after another. Discord groups by time as well, in longer steps. Its engineers looked at their largest channels and found that [about 10 days of messages](https://discord.com/blog/how-discord-stores-billions-of-messages) in a bucket stayed comfortably under 100 MB.

We have something Discord's timestamp-based message IDs don't provide, a dense number, so we can cut by count: `bucket = seq div 10,000`. Every full bucket holds 10,000 messages, or 3 MB, however slow or busy the conversation is. The reader computes where to look. Message 48,231 is in bucket 4. The latest 50 messages are in one bucket or two, never more. Nothing has to record which buckets exist. A new owner, which doesn't know the latest number, lists the members' read positions and starts at the bucket of the highest, or at bucket 0 if nobody has read anything. It steps forward, doubling the step each time, until a bucket is empty, then narrows down to the last bucket that isn't. Positions may lag, and a start that is too early only costs a few more reads: about 24 even for 33 million unread messages.

What about hot partitions? The one-insert-in-flight rule already limits a conversation to about 200 writes a second, well below the ceiling of 1,000. For reads, take the worst honest case: something happens, and all 1,000 members of a group open it within the same second. That is 1,000 page reads against a ceiling of 3,000. The group limit is doing this work. If a product manager lifts it, this paragraph has to be written again.

History pages use eventual reads, which spreads them over three replicas. That sounds risky with N3 in force, but here a stale answer is visible. If a page returns 48,229, 48,230, 48,232, then 48,231 hasn't reached that replica yet, and we read again from the leader. A replica that is behind may also end the page too early, which leaves no gap to see. The client notices that one only if it has already received a higher number over its socket. So a client that is catching up after a reconnect reads the last page from the leader. Chapter 9 made callers choose between fresh and cheap. For scrolling back, dense numbers let us take the cheap read and detect when it was wrong.

Capacity is dominated by the disks. With 657 TB of new data a year, the cluster grows by nodes even if traffic stays flat. Old buckets never change, which makes them easy to move to cheaper storage. Leave a marker in place of each, or a new owner may take it for empty and number from there. It's also worth asking early how long history must be kept.

## Deep Dive: Finding the Owner and the Sockets

To arrive in order (N3) and on time (N1), a message needs two lookups: who owns this conversation, and where are its members?

For the first we use the ring from Chapter 9. The 30 channel servers have virtual nodes on it, and any gateway can compute the owner of conversation 8001 from the list of live servers alone. We don't need a partition map here. No data has to be copied when ownership moves, because the owner's state can be reloaded from the store, and nobody wants to maintain a table for hundreds of millions of conversations. The list of live servers comes from a small coordination service where each channel server keeps a 5-second lease.

Now a channel server dies. Its lease runs out, the list changes, and its conversations, one in thirty, scatter over the other 29. In those seconds, sends to them go unanswered and clients resend after a timeout. The first frame for a conversation makes its new owner load the last 1,000 messages, about 300 KB. Conversations that are silent load nothing, so the reload is spread out by the traffic itself. Slack reported that it replaces a failed channel server in under 20 seconds, so a pause like this is acceptable in a real product. N1 is broken for those conversations during the pause, so say it.

Gateways don't all learn of the change at the same moment. For a second or two, one still sends frames to the old server and another to the new one. That is the two-owner case from before, and the conditional insert handles it. This is why a ring without a referee is good enough here.

The second lookup is the **connection registry**. When a user connects, the gateway adds its own ID to `conn:{user_id}` in Redis. A phone and a laptop give two entries. Only then does the client catch up, because a message sent between an early catch-up and the registration would reach it by neither route. The write is easy. The trouble is removal, because a gateway that crashes removes nothing and leaves 66,700 wrong entries behind.

We don't try to clean them up at the moment of the crash. Each gateway keeps one key, `gateway:{gateway_id}`, alive with a short expiry. An entry in `conn` counts only while that key exists, so when the key expires, all 66,700 entries become invalid at once. This has one condition: a gateway must take a new ID each time its process starts. If it came back under its old name, it would revive every stale entry. And when a gateway receives a message for a user who has left, it says so, and the owner removes that one entry. Owners keep a copy of the 150 `gateway` keys and refresh it every second, so checking them adds almost no load. A new gateway waits two seconds after writing its key before it accepts clients, so that every owner knows it by then.

The registry can fail too. When one of its shards dies, a replica takes over, perhaps without the last second of entries, and a user without an entry looks offline although the socket is open. So after a failover, or if a shard comes back empty, every gateway writes its connections on that shard again, spread over a minute, and asks those clients to catch up. With the eight shards we'll arrive at below, that is 20,800 extra writes/s. Until an entry is back, the user's messages wait in the store and arrive late.

The owner groups recipients by gateway before it sends. A message to a 1,000-member group then costs at most 150 calls between servers, one per gateway, instead of 1,000.

Finally, count the connections among our own machines. Every channel server talks to every gateway: 30 × 150 = 4,500 pairs, held open and shared by many messages. That's fine now, but it grows on both axes. AWS learned in November 2020 how such a mesh fails. Each front-end server in Kinesis kept a thread for every other one. A routine capacity increase added servers, and "the new capacity had caused all of the servers in the fleet to exceed the maximum number of threads allowed by an operating system configuration" ([AWS, 2020](https://aws.amazon.com/message/11201/)). Adding servers was the trigger, and it hit all of them together. So don't spend a thread per peer, don't connect gateways to one another, and test with more hosts than you run today.

## Deep Dive: Three Million Clients Come Back at Once

At 18:00 a zone loses power. It held 50 gateways and 3.33 million connections. The servers in the other two zones are healthy, the messages are safe, and the conversations owned by the ten lost channel servers find new owners as described above. What could still turn this into the outage that N4 rules out?

The clients could. They all notice within seconds, and if they all reconnect at once, each of the 100 surviving hosts receives 33,300 connection attempts in about a second. Each attempt needs a TLS handshake, a token check, and a registry write. Hosts fall behind, attempts time out, clients try again, and the hosts now do the work twice. It's the feedback loop from Chapter 4, started by our own software.

So the client waits first. The delay before the first attempt is random between 0 and 30 seconds, which spreads the crowd to 111,000/s over the fleet, or 1,110/s per host. Later attempts use full jitter with a base of 30 seconds and a cap of 120. The average user is offline for 15 seconds. That is the price, and a product manager should hear it from you. This rule also has to be in the app before the bad day, because you can't ship an update to clients that can't connect.

The server doesn't rely on good manners. Each gateway accepts at most 1,500 new connections a second and turns the rest away cheaply, before the TLS handshake. When it has 100,000 connections it accepts no more. At that point the fleet is exactly full: 100 hosts, 10 million connections.

Look for the next bottleneck, because the storm doesn't end at the gateway. Each reconnect writes to the registry, 111,000/s in all, and at peak the owners are already looking up 347,000 recipients a second there. Together that is 458,000/s against the 100,000 we plan for one Redis node. The data would fit on one, but we run eight shards: 43,400/s each at a normal peak and 57,300/s during the storm. Token checks verify a signature locally and never call a database.

The largest wave is the one people forget: catching up. A client that was away wants to know what it missed. If each asked for its 20 most recent conversations at once, 111,000 reconnects/s would become 2.2 million history reads a second, more than twice what the entire platform in Chapter 9 handles at its peak. So the client immediately asks only for the conversation on the screen, which is 111,000 reads/s. It spreads the other 19 over the next five minutes, or asks sooner if the user opens one. That adds about 211,000 reads/s during those minutes.

Two everyday cases use the same machinery. A deployment is a zone failure that you schedule. If a host drops its 66,700 connections in one go, it causes a small storm, so it drains over five minutes, at 222 clients/s. And a returning zone comes back empty. A WebSocket is balanced once, when it connects, so 50 fresh hosts sit idle next to 100 full ones until the full ones ask some clients to move.

Why not run fewer, larger hosts? Benchmarks have held 2 million connections on one machine. In production, Netflix reported in 2024 an average of 200,000 per node for its push service, with room for 400,000, and called it "a nice balance between CPU usage, memory usage, and the thundering herd when a device connects" ([Netflix, 2024](https://netflixtechblog.com/pushy-to-the-limit-evolving-netflixs-websocket-proxy-for-the-future-b468bc0ff658)). Every connection on a host is a client that comes back when the host dies, so larger hosts mean larger storms.

## Mid-Level and Senior Answers

A solid mid-level answer has the connections and the numbers. It holds WebSockets on gateways, keeps a registry of who is where, stores before it acknowledges, and partitions messages by conversation. It sees that 219 TB a year rules out a single Postgres. Asked about order, it proposes a number per conversation, and asked about duplicates, it finds the client's message ID, perhaps after a hint.

A senior answer brings up the failures itself. It says there may be two owners for a moment and shows why that's harmless. It places the ack and explains what a crash on either side of it does. It sizes the gateway fleet for the day after a zone is lost, and it follows the reconnecting clients past the gateway to the registry and the message store. It also says what it gave up: 15 seconds of silence for the average affected user, and a few seconds without service for one conversation in thirty when a channel server dies.

The follow-up that separates the two is often, "What if a group has 100,000 members?" The limit of 1,000 was holding up several decisions. One message would become 100,000 deliveries, and if everyone said "I love jello" once, 10 billion. The page reads would exceed the partition ceiling the moment something interesting happened. So a large group becomes a different product with the same screen. Members who have it open get live messages, passed through a layer of relay servers so that one owner doesn't do all the sending. Everyone else gets at most a hint that something is new and pulls when they look. Discord does [a version of both](https://discord.com/blog/maxjourney-pushing-discords-limits-with-a-million-plus-online-users-in-a-single-server), with relays and with "passive" sessions that receive less. It's Chapter 8's choice between push and pull once more, made for a live connection.

Follow one message a last time. A phone sends "dinner at 7?" with an ID it made up itself, and a gateway passes it to the one server that currently numbers this conversation. That server calls it 318, and the store, which allows only one 318, confirms it from two zones. The owner passes it to the gateway where the other phone is connected, then tells the sender it is safe. The other phone, holding 317, sees that nothing is missing and lights up.

# Chapter 11. File Storage and Sync: Moving the Bytes Elsewhere

The upload has been running for almost eight minutes. It's a 1.2 GB video on a 20 Mbit/s mobile connection, the progress bar says 96%, and the train goes into a tunnel. When the signal returns, the progress bar says 0%.

Nothing exotic failed. The app sent one HTTP request with one enormous body, the connection died, and the server had nothing it could call a file. The bytes that did arrive passed through an application server on their way to a disk, so our side paid for them too, and threw them away.

The prompt is "design a file storage service that syncs across devices". Most candidates reach for object storage within a minute, and they're right to. That answers where the bytes go. It leaves open how they get there through tunnels, what happens when a laptop and a phone edit the same file, and how we ever delete anything without deleting a piece of somebody's document. All of that lives in a database far smaller than the files it describes.

## Requirements

A few questions settle the scope. How large can one file be? Do several devices edit the same file? Do we keep old versions? Is sharing between users part of this? Suppose the answers are 50 GB, yes, yes, and "leave sharing for later".

### Functional

- Upload a file from any device, and resume after a broken connection.
- Edit a file, which creates a new version.
- See changes made on another device and download them.
- Restore an older version while it's retained.

### Non-Functional

- **N1.** A broken upload repeats at most one 8 MiB block per parallel transfer.
- **N2.** File bytes never pass through our servers.
- **N3.** When two devices edit the same version, zero edits are silently overwritten.
- **N4.** Another online device learns of a change within 5 seconds.
- **N5.** 100% of committed versions can be downloaded.

Out of scope: sharing and permissions between accounts, live co-editing inside a document, full-text search.

N2 looks like a solution disguised as a requirement, and an interviewer may say so. The estimate is what earns it a place on the list.

## Estimation

| Assumption | Value |
|---|---|
| Daily users | 10 million |
| Files per user per day | 2 |
| Average file | 5 MB, or 1.2 blocks of 8 MiB |
| Metadata per version | 500 bytes |
| Peak factor | 5 |

That is 20 million files and 100 TB a day: 231 files/s on average and 1,160/s at peak. In bandwidth it is 9.26 Gbit/s on average and 46.3 Gbit/s at peak, in one direction, before anybody downloads anything. If application servers relayed the traffic, we'd run a fleet whose only work is copying bytes between sockets, and every deploy would cut thousands of uploads. This is the number behind N2: clients talk to object storage directly.

Object storage takes it easily. The files become 24 million block uploads a day, 278/s on average and 1,390/s at peak, below the 3,500 writes/s from Chapter 2 for a single S3 prefix.

The metadata is small by comparison. Each file costs two API requests, one asking which blocks are missing and one committing the version, so 2,320 requests/s at peak. One Postgres primary carries that rate. Size is what ends the single database: 500 bytes per version is 10 GB a day, or 3.65 TB a year. We start with one primary and plan to shard by `account_id`, which every query in this design already has in hand.

## Entities and API

| Entity | Key columns |
|---|---|
| `accounts` | **account_id**, last_change_seq |
| `files` | **file_id**, account_id, path, current_version, deleted_at; unique (account_id, path) |
| `file_versions` | **file_id, version_no**, size_bytes, created_at |
| `file_version_blocks` | **file_id, version_no, block_no**, block_hash |
| `blocks` | **account_id, block_hash**, size_bytes, state, object_version, updated_at |
| `changes` | **account_id, change_seq**, file_id, version_no |

A version is an ordered list of block hashes. The file has no other physical form.

| Endpoint | Purpose | Responses |
|---|---|---|
| `POST /v1/block-uploads` | send hashes, learn which are missing | 200 with upload URLs, 409 `block_being_deleted` |
| `POST /v1/files` | commit version 1 at a path | 201, 409 `path_taken`, 409 `blocks_missing` |
| `POST /v1/files/{file_id}/versions` | commit on top of `base_version` | 201, 409 `version_conflict`, 409 `blocks_missing` |
| `GET /v1/files/{file_id}` | signed download URLs for the current or a named version | 200 |
| `GET /v1/changes?after_change_seq=&limit=` | what this device has not seen | 200 |

The two commit endpoints carry no `Idempotency-Key`. A repeated create collides with the unique path, and a repeated version collides with `base_version`. In both cases the server compares the request's block list with that of the version it would have created. If they match, the caller is repeating itself after a lost response, and it gets its original 201. A create whose path began with different content gets 409 `path_taken`.

## High-Level Design

```mermaid
flowchart TB
  A[Device A] -->|hashes, commit| API[Metadata API]
  API --> DB[(Metadata)]
  A -->|blocks| S{{Object storage}}
  API -->|check block| S
  API -.->|change hint| G[Gateway]
  G -.-> B[Device B]
  B -->|changes, file| API
  B -->|blocks| S
  C[Block collector] --> DB
  C --> S
```
Figure 1. Blocks travel straight to and from object storage; every decision travels through the metadata API.

Here is one save from start to finish. Device A splits the file into 8 MiB blocks and hashes each with SHA-256. It sends the hashes to `POST /v1/block-uploads` and receives a presigned URL for each block we don't have. A presigned URL is an ordinary object-storage URL with a signature and an expiry attached, so whoever holds it can perform that one operation without credentials of their own. The device uploads the blocks in parallel, then commits a version by sending the ordered hash list. Before it opens a transaction, the server checks storage for any listed block it hasn't yet confirmed.

After the commit, which waits for a standby as usual, a hint goes to the account's other devices over the connections from Chapter 10. Device B asks for the changes after the last one it saw, fetches the file's block list, and downloads only the blocks it lacks.

N5 supplies the metric. A sampled audit takes recent versions, checks that every block they name exists in object storage, and pages somebody when the count of broken versions is above 0. There's no healthy percentage here, because each one is a file its owner believes is safe.

## Deep Dive: An Upload That Survives a Tunnel

Go back to the train. The video is 144 blocks, and at 96% the device had finished 137 of them. With blocks as separate objects, the phone comes out of the tunnel and asks its first question again: which of these hashes are missing? The answer is 7. With four transfers in flight when the signal died, at most four blocks, about 34 MB, are sent twice. That meets N1, and since every block goes straight to object storage, N2 holds as well.

The server needs no upload session for this. The state of an upload is the set of blocks that exist, and the resume call is the same as the first call. For each hash the server looks at the `blocks` row. A `stored` block isn't missing. A `pending` one was promised earlier but never confirmed, so the server asks object storage whether the object is there. If so, it marks the row `stored`, provided the row hasn't changed meanwhile. S3 reads are strongly consistent after a write, so a block that finished uploading a moment ago is found.

Large files need care with expiry. Our URLs live for one hour. A 50 GB file is 5,961 blocks, and on that 20 Mbit/s uplink it takes more than five hours. If we signed everything at once, most of the URLs would be dead before the phone reached them. So the client asks in batches of 100 hashes, about 839 MB and under six minutes of uploading on this connection, and requests the next batch when it gets there. An expired URL costs one more question.

URLs also fail late. As one commenter on Hacker News [put it](https://news.ycombinator.com/item?id=19475702), with an invalid key "the URL will be signed but the error will only be raised when the client starts the upload." Signing is local arithmetic, and nobody checks the credential until the bytes arrive. AWS documents a second trap: "[In general, a presigned URL expires when the credential you used to create it is revoked, deleted, or deactivated](https://docs.aws.amazon.com/AmazonS3/latest/userguide/using-presigned-url.html)." A service that signs with credentials rotating in twenty minutes hands out one-hour URLs that live for twenty minutes. The client should treat a refused upload as a reason to ask for a new URL, once or twice, before showing an error.

Then there's the question of whether the bytes match their name. The object key is `{account_id}/{block_hash}`, but our servers never saw the bytes, so a buggy client could store garbage under a perfectly good hash. The signature therefore covers an `x-amz-checksum-sha256` header holding the hash, and S3 [fails the upload](https://docs.aws.amazon.com/AmazonS3/latest/userguide/checking-object-integrity-upload.html) with `BadDigest` if the body doesn't match. The upload also carries a signed `If-None-Match: *`, which [refuses to overwrite](https://docs.aws.amazon.com/AmazonS3/latest/userguide/conditional-writes.html) an existing object with a 412. The device treats a 412 as done. Whoever downloads the block hashes it again, because only the endpoint can tell that the whole path worked.

### Why not multipart upload?

S3 already has a resumable protocol. [Multipart upload](https://docs.aws.amazon.com/AmazonS3/latest/API/API_CreateMultipartUpload.html) starts an upload, takes numbered parts in any order, lists the parts it has, and joins them into one object. If the prompt were "accept large files once", I'd use it and delete half of this section.

| | S3 multipart | Our blocks |
|---|---|---|
| Resume | ask for the parts of one upload ID | ask which hashes are missing |
| Changing 1 byte of 1 GB | upload again, or copy the unchanged ranges | upload one block |
| Size limit with 8 MiB pieces | 10,000 parts, 78 GiB | none from storage |
| Left behind by quitters | unfinished upload, billed until aborted | unreferenced blocks |

The second row decides it, because sync is mostly small edits to files we already hold. S3 can [copy ranges](https://docs.aws.amazon.com/AmazonS3/latest/API/API_UploadPartCopy.html) from an old object, but the client still needs block hashes to find them, and every version is stored whole. Dropbox described the same shape in [2014](https://dropbox.tech/infrastructure/streaming-file-synchronization), with 4 MB blocks identified by SHA-256 and a server that answers a commit with the blocks it still needs.

Fixed blocks have a limit worth volunteering. Overwrite a byte in the middle and one hash changes. Insert a byte at the front and every boundary moves by one, so every hash changes and the whole file goes up again. The known remedy is to cut blocks where the content says so, using a rolling hash. I'd name it and wait to be asked, since most large media files are replaced whole or appended to.

## Deep Dive: Two Devices, One Version

A laptop on a plane and a phone on the ground both hold version 3 of file 88. Both edit it. The phone commits and creates version 4. An hour later the laptop lands and commits. N3 says that neither edit may vanish.

If the server accepts whatever arrives last, the phone's work vanishes from the current version and nobody is told. Locking the file doesn't suit devices that spend hours offline. What we have is Chapter 5's problem with rare conflicts, so we use the same tool: a conditional update that states which version the writer started from.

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

On PostgreSQL 18, with the account's counter at 57, the first commit returns change 58 and version 4. A second commit with base 3, sent at the same time, waits for the first and then returns no row. The counter stays at 58, because every later step reads from `bumped` and `bumped` is empty.

No row becomes 409 `version_conflict`. The server can't merge two versions of an arbitrary binary file, so the laptop's app keeps both: it downloads version 4 and commits its own edit as a new file, "report (conflicted copy)". That commit is quick, since the blocks are already stored. The user has some tidying to do and has lost nothing.

### Why the change number is a counter in a row

`changes` is what the other devices read. Each remembers the last `change_seq` it processed and asks for everything after it. The obvious source for that number is a database sequence, which is faster than updating a row in `accounts`. It also loses changes, for the reason that Chapter 6's relay couldn't use the last `outbox_id` as a bookmark. If the transaction for file 89 draws 59 and stalls while the one for file 90 draws 60 and commits, the phone stores 60 as its position. It never asks for 59, and file 89 stays stale on that device until somebody edits it again.

With the counter in the account's row, the first transaction's update holds the row lock until it commits. The second waits, then takes the next number. We ran 80 concurrent commits over eight files of one account, and together with the three before them they produced changes 58 to 140 without a gap.

The price is that commits within one account are serial, a few hundred per second by Chapter 2's figure for a contended row. For one person's devices that is plenty. It would be the wrong choice for a shared folder with ten thousand writers. Because the lock is on the account, the transaction does its long work first: block rows, then the version's block list, then this statement, then commit. Two rivals for version 4 collide on the block list's primary key first, so that insert uses `ON CONFLICT DO NOTHING` and leaves the verdict to this statement.

### Telling the other device

Polling every 5 seconds would satisfy N4, and 10 million devices doing it would send 2 million requests/s to learn that nothing happened. We push a small message carrying the new `change_seq` and let the device fetch the rest.

The push may be lost, and we let it be: N4 slips for one change, and the change survives. The push needs no outbox, because the `changes` row is already the durable record. A device that misses hint 58 and receives hint 59 asks for everything after 57 and gets both. Devices also ask when they reconnect and once an hour. If the hint says 58 and the answer stops at 57, the device has read from a lagging replica and asks again.

## Deep Dive: Deleting Blocks Without Deleting Someone's File

This is N5, and it's where I'd expect a strong interviewer to push. Old versions pass their retention period and files are removed for good. At some point a block belongs to no version, and at 100 TB a day we can't keep it forever. A collector has to delete it.

Here is the straightforward collector, running against an ordinary save:

1. The collector finds that block `9c1e` has no references.
2. A phone asks which blocks it must upload. The row for `9c1e` says `stored`, so the server answers "none".
3. The collector deletes the object.
4. The phone commits version 5, which names `9c1e`.

Version 5 is committed, looks healthy, and can't be downloaded. The user finds out months later. Waiting a week before deleting makes this rare, and it still happens to a laptop that sleeps for eight days between steps 2 and 4.

What closes the gap is making both sides write the same row. A commit, inside its transaction, updates the `blocks` row of every block it names, if the row is `stored` or `condemned`: set `state` to `stored`, set `updated_at` to now. It takes the rows in hash order so two commits can't deadlock. Removing an expired version touches its rows too, so the clock starts when the reference goes. The collector works in stages. A stored block without references whose `updated_at` is more than 7 days old becomes `condemned`. If it's still condemned a day later, the collector moves it to `deleting`, deletes the object, and finally removes the row. A `pending` row 7 days past its last URL is checked against storage and becomes `stored` or is removed.

```mermaid
stateDiagram-v2
  [*] --> pending: URL issued
  pending --> stored: object found
  pending --> [*]: no object after 7 days
  stored --> condemned: unreferenced for 7 days
  condemned --> stored: used by a commit
  condemned --> deleting: one day later
  deleting --> [*]: object and row removed
```
Figure 2. The life of a block. A commit can rescue it until deletion begins.

Now try to break it. If the commit gets to the row first, the collector's conditional update waits for the lock, sees a fresh `updated_at`, and changes nothing. If the collector gets there first, the commit waits, finds `condemned`, and sets the block back to `stored`. If deletion has begun, the commit finds `deleting`, a new `pending` row, or no row at all, rolls back, and returns 409 `blocks_missing`, and the client uploads the block again. Without the shared row there would be a third outcome. The collector's check for references can't see a reference that another transaction has inserted and not yet committed, so it would condemn a block that was coming back into use.

The week and the day keep `blocks_missing` rare. Correctness comes from the row that both sides write, as it did for the late payment in Chapter 5.

`deleting` exists because the object is outside our transaction. If the collector removed the row first and the object second, a device could be told the block is missing, attempt the upload, be refused because the old object is still there, and commit just before the object disappears. While a block is in `deleting`, a device that asks for it gets 409 `block_being_deleted` with a `Retry-After` of a few seconds. If the collector crashes halfway, the next run repeats the delete. A stalled collector could even send its delete after a device has put the block back. So the bucket has versioning on, `object_version` holds the ID found when the block was confirmed, and the collector [deletes only that version](https://docs.aws.amazon.com/AmazonS3/latest/userguide/DeletingObjectVersions.html).

I'd also resist a reference counter on the block. It looks cheaper than searching `file_version_blocks` by hash. One missed decrement leaks storage, though, and one missed increment destroys a file, and a counter keeps no evidence of how it went wrong.

Deduplication stops at the account, which is why the object key begins with `account_id`. Sharing blocks across all accounts would save space, and it would let anyone learn whether somebody else already has a given file: send its hashes and see whether the server says "missing". Accepting less deduplication to close that channel is my judgment, and a private company archive could reasonably decide the other way.

## If the Interviewer Changes the Prompt

"Now the files are videos, and people watch them." It sounds like the same system with bigger files, but the requirements move. A video is uploaded once and never edited, so N3 and most of the sync machinery go. Playback has to start quickly on any device and any network, and that's the new hard part.

Uploading becomes simpler. With no small edits to exploit, S3 multipart does the whole job, and N1 and N2 still hold. The version commit turns into one row and one event: "original is complete".

The work moves behind the upload. The original must become several renditions, one per resolution and bitrate, each cut into short segments that a player can switch between. Encoding a long video from start to finish on one machine takes too long and loses everything if the machine dies. Netflix [described its move](https://netflixtechblog.com/rebuilding-netflix-video-processing-pipeline-with-microservices-4e5e6310e359) "from centralized linear encoding to distributed chunk-based encoding", and a [2021 paper on YouTube's pipeline](https://gwern.net/doc/cs/hardware/2021-ranganathan.pdf) describes "breaking the video into chunks, sending them to parallel transcoder worker services, and assembling the results into playable videos." The paper is also known for a gain of 20 to 33 times in performance per cost over a tuned CPU baseline. That came from custom chips, so don't credit chunking with it.

Chunks are Chapter 7's jobs. A ten-minute video cut into 10-second chunks with five renditions is 300 jobs, each writing to an output key derived from video, chunk, and rendition, so running one twice overwrites a file with an equivalent file. The video becomes playable when a manifest listing the segments is published, and publishing it last means nobody sees half a video. The transcoding chunks are cut by time, at points where decoding can start. Our 8 MiB upload blocks fall anywhere, so the two shouldn't be confused on the whiteboard.

Segments never change after publishing, so a CDN can cache them for as long as it likes, and reads almost never reach storage.

In both versions of the prompt, the split is the same. Outside our servers, 100 TB a day moves between devices and a service built to hold it. Inside, a few thousand small requests a second change rows of a few hundred bytes, and those rows decide whether the 100 TB is still anybody's file.

# Chapter 12. Ride-Hailing: Seats That Drive Around

In Chapter 5 two people wanted seat A-14. We knew where A-14 was, it stayed there, and the hard part was giving it to one of them. Now put the seat in a car doing 40 km/h. It moves 11 meters every second, so any answer to "which seats are near this rider?" starts going wrong while it's being computed. And two riders can still want the same one.

A ride-hailing system therefore keeps two kinds of facts about a driver. Where she is changes every few seconds, and an old value is worthless. Whether she's taken changes a few times an hour, and a wrong value sends two riders to one car. A single table that serves both ends up slow for the first or careless with the second. Most of this design is deciding which side of that line each piece of data belongs on, and then making the two sides work together when they disagree, which they will do all day.

## Requirements

We might ask: do we match one driver to one rider, or pool several riders? Does the rider choose a car, or do we? How far may a driver be? Is pricing ours? Say the interviewer wants single rides, chosen by us, within a few kilometers, with prices given.

### Functional

- A driver's app reports position while online.
- A rider requests a trip, and we offer it to nearby drivers until one accepts.
- A driver accepts or declines an offer, starts the trip, and completes it.
- The rider follows the car, may cancel, and is charged at the end.

### Non-Functional

- **N1.** The first offer goes out within 2 seconds of a request.
- **N2.** Positions used for matching are at most 20 seconds old.
- **N3.** A driver has at most 1 active trip, and a trip has at most 1 driver.
- **N4.** A failure in 1 city stays in that city.

Out of scope: pooled rides, surge pricing, maps and routing, driver onboarding.

## Estimation

I haven't found a published figure for how often such apps report position, so the update rate is our assumption, and I'd say that aloud.

| Assumption | Value |
|---|---|
| Drivers online at peak | 1 million |
| Position update | every 4 s, 100 bytes |
| Largest city | 10% of drivers |
| Trips | 10 million a day, peak factor 5 |
| Average trip | 20 minutes |

One million drivers reporting every 4 seconds is 250,000 updates/s. At 5,000 writes/s, one Postgres primary keeps up with 20,000 drivers. For a company in one mid-sized city, I'd put everything in Postgres and stop there. A million drivers would need fifty primaries just to overwrite positions nobody will read again, and this number moves positions into memory.

The live state is only 100 MB, so memory isn't the constraint. Operations are: at 100,000 per node, 250,000 updates/s needs a minimum of three Redis nodes, and we take six, at 41,700/s each. The spare room matters because each update runs a small script that does two writes. The largest city has 100,000 drivers and 25,000 updates/s, which fits on one node, so a whole city can live on one shard.

Trips are the quiet part. Ten million a day is 116/s on average and 580/s at peak. Each takes about six database transactions (create, offer, accept, start, complete, record the payment), or 3,480/s at peak over all cities. One primary would carry that. We'll shard by city anyway, for N4, and it's worth saying that the reason is isolation, not load.

With Little's Law, 580 trips/s lasting 1,200 seconds means 696,000 trips in progress at peak, out of a million drivers. Seven in ten online drivers are busy at that moment, which makes "nearby and free" a much smaller set than "nearby". Busy drivers will skip the shared set, so its real load at that moment is about 76,000 updates/s. The six nodes are sized for the worst case, with every driver online and free.

## Entities and API

| Entity | Key columns |
|---|---|
| `drivers` | **driver_id**, city_id, status, current_offer_id, offer_expires_at |
| `offers` | **offer_id**, trip_id, driver_id, status |
| `trips` | **trip_id**, city_id, rider_id, driver_id, status, idempotency_key; unique (rider_id, idempotency_key) |
| `geo:{city:31}` | Redis geospatial set: available drivers in city 31 |
| `seen:{city:31}` | Redis sorted set: last update per driver, in ms |

The three tables live in Postgres, sharded by city. A partial unique index on `trips (driver_id)`, covering trips that are assigned or in progress, states the first half of N3 as a constraint.

| Endpoint | Purpose | Responses |
|---|---|---|
| `POST /v1/trips` | request a ride, with `Idempotency-Key` | 201, status `matching` |
| `GET /v1/trips/{trip_id}` | trip status | 200 |
| `POST /v1/offers/{offer_id}/accept` | driver accepts | 200, 409 `offer_expired` |
| `POST /v1/offers/{offer_id}/decline` | driver declines | 200 |
| `POST /v1/trips/{trip_id}/cancel` | cancel a trip | 200, 409 |

Positions arrive as frames on the driver's WebSocket, `{"type":"location","lat","lon","recorded_at"}`, through gateways like those of Chapter 10. Offers go out on the same connection.

## High-Level Design

```mermaid
flowchart TB
  U[Rider app] --> T[Trip service]
  D[Driver app] -->|location| G[Gateway]
  T -.->|offer| G
  T -->|nearby| R[(Positions cache)]
  G --> R
  T --> P[(Trips by city)]
  T -->|times| X{{Routing service}}
  P -.-> E[[trips.events]]
  E -.-> Y[Payment service]
```
Figure 1. Positions live only in the cache. The trip service searches there and decides in Postgres.

A rider requests a trip. The trip service inserts it with status `matching`, asks Redis for up to 20 available drivers within 3 km, drops any whose last update is too old, and asks a routing service for travel times. It takes the best candidate and tries to claim that driver in Postgres, where a commit waits for a standby so that a failover can't forget who has whom. If the claim succeeds, the offer goes to the driver's phone, and she has 15 seconds. If she declines or the time runs out, the list is too old to use, so we search again and skip drivers who have already had this trip's offer.

If the process handling a trip dies, the trip can't wait forever. Once a second, each city's trip service picks up trips that are still `matching` and have no live offer, using the claim query from Chapter 7. The rows say everything needed to continue. If the first process was only slow, two drivers may get offers for one trip, which N3 survives, as we'll see.

The most telling metric sits between the two stores: the share of candidates from Redis that Postgres refuses at the offer step, per city. I'd expect a few percent, since a position is always slightly behind. Over 10% means the index is lying, usually because positions are stale or busy drivers aren't being removed, and N2 is the requirement at risk.

## Deep Dive: A Quarter of a Million Updates a Second

N2 asks for fresh positions, and the natural first design works against it. It treats each position as an event: put it on a log, consume it, store it. For a trip's route on a receipt that may be right. For matching it makes work, because at 25 MB/s the log grows by 2.16 TB a day, and only the newest entry for each driver has any value. If the consumer falls 30 seconds behind, every position it writes is already too old to use, and it will process all of them faithfully before reaching a good one.

So we overwrite in place. There's no history, no queue between the gateway and Redis, and nothing to catch up on.

Overwriting brings one subtlety. Updates from one phone can arrive out of order, because the phone drops one connection, opens another through a different gateway, and flushes a buffer. A plain write would move the car back to where it was ten seconds ago. The check and the write have to happen together, as in Chapter 4:

```lua
-- KEYS: geo set, last-seen set; ARGV: recorded_at ms, lon, lat, driver id
local newer = redis.call('ZADD', KEYS[2], 'GT', 'CH', ARGV[1], ARGV[4])
if newer == 1 then
  redis.call('GEOADD', KEYS[1], ARGV[2], ARGV[3], ARGV[4])
end
return newer
```

`GT` updates the timestamp only if the new one is greater, and `CH` makes the command report whether anything changed. We ran it on Redis 8.4: a newer update returns 1, and an older or equal one returns 0 and leaves the position alone. The braces in both key names keep a city's two keys on the same shard, which a script touching both requires.

`recorded_at` is a phone's clock, and phones can be wrong. One that runs an hour fast would look fresh for an hour after its driver went home, and after correcting itself it would have every update ignored for an hour. The gateway therefore compares the phone's clock with its own when the connection opens, corrects each timestamp by the difference, and never writes a time later than its own.

### Drivers who go quiet

A driver who loses signal simply stops sending, so nothing removes her. Every 5 seconds a sweeper takes members of the `seen` set older than 20 seconds and deletes them from both sets. That alone allows a position to be almost 25 seconds old, so the search also reads the last-seen times of its candidates and discards the old ones. The sweep keeps the set small, and the check at read time is what meets N2. At 40 km/h, 20 seconds is 222 meters.

Busy drivers need care too. The set holds available drivers only, so accepting an offer removes the driver from it. Her phone keeps reporting, however, and the next update would put her back. The gateway knows the status of each driver connected to it and, during a trip, sends her positions to the rider and skips the shared set. There's a moment after an accept when the gateway hasn't heard yet, and one update slips through. The database will refuse her if she's picked. And because her later updates bypass `seen` as well, she turns stale and the sweeper drops her within about 25 seconds.

Losing a city's Redis shard is mild for the same reason that made the log pointless. Four seconds after an empty replacement starts, every connected driver has reported again. Nothing needs restoring from a backup, and matching in that city pauses for as long as the replacement takes to appear.

## Deep Dive: Near on a Map

N1 leaves 2 seconds to find someone near and make an offer, so the search has to be cheap. A B-tree index sorts by one value and a position has two. An index on latitude gives a band around the whole planet, and most of the band isn't in our city.

The usual answer is to cut the map into cells and give each cell an ID, so that "near" becomes "in this cell". A geohash does it by interleaving the bits of longitude and latitude, so places that share a long prefix are close together. The reverse fails at the edges. A commenter on Hacker News has the best example: "[East and West London geohashes have no common prefix](https://news.ycombinator.com/item?id=22831797)." They sit on either side of the zero meridian. A search that looks only in the rider's own cell misses the driver across the street, and it does so silently, so every cell search has to include the neighboring cells and then filter by real distance.

Redis does this for us. Its geospatial set is a sorted set scored by such an interleaved value, and the search covers the surrounding cells:

```
GEOSEARCH geo:{city:31} FROMLONLAT -73.9857 40.7484 BYRADIUS 3 km ASC COUNT 20 WITHDIST
```

With five test drivers around that point, it returned four in order, at 0.05, 0.61, 1.34, and 1.88 km, and left out the one about 5 km away.

Look at the argument order, longitude first. Most people say "lat, long", and our own WebSocket frame is written in that order. When we swapped the two values, Redis returned an empty list and no error, because (40.7, -74.0) is a perfectly legal place where we have no drivers. Redis complains only when a value is out of range, such as a latitude of 86. In production this bug looks like "no cars available" in New York, so it deserves a test with a known driver near a known point.

[H3](https://www.uber.com/blog/h3/), which Uber published in 2018, uses hexagons, and the reason is distance: "hexagons have only one distance between a hexagon centerpoint and its neighbors’, compared to two distances for squares or three distances for triangles." Rings of cells around a rider then approximate a circle. At resolution 8 a cell averages 0.737 km², so a 3 km circle covers about 38 cells plus the partial ones at its rim. As long as a city fits one node, `GEOSEARCH` gives the same answer with less to build. H3 becomes useful when a city has to be split, and we'll get there.

### The nearest car can be the wrong car

Straight-line distance ignores rivers and one-way streets. A car 600 meters away on the far bank may need twelve minutes, while one at 1.3 km on the same road needs three. So distance selects the candidates and travel time ranks them.

Travel time is the expensive part. At peak we run about 1,160 searches/s, and with 20 candidates each that is 23,200 estimates/s. This is why the search stops at 20. We send them as one batched request with a timeout of 300 ms. If the routing service doesn't answer, we rank by straight line and make the offer anyway, because N1 promises an offer within 2 seconds and a slightly worse driver is better than none. If 3 km yields nobody, we search once more with a wider radius before setting the trip to `no_driver`.

## Deep Dive: One Driver, One Trip

Two riders leave a theater at the same moment. Their requests go to two trip-service processes, both search, and both find driver 501 at the top. N3 lets only one of them have her. Nothing in Redis prevents the clash, and we don't ask it to. The index is a hint. The driver's row decides.

An offer is Chapter 5's hold with a driver in place of a seat:

```sql
UPDATE drivers SET status = 'offered', current_offer_id = 601,
  offer_expires_at = now() + interval '15 seconds'
WHERE driver_id = 501
  AND (status = 'available' OR (status = 'offered' AND offer_expires_at <= now()))
RETURNING driver_id;
```

When we ran two of these at once for offers 601 and 602, one got its row, and the other waited and got none. The process that got nothing moves to its next candidate. An expired offer needs no cleanup job, since the next claim simply takes over.

Accepting touches two rows, the driver's and the trip's, which live in the same city's database, so an ordinary transaction covers both:

```sql
BEGIN;
UPDATE drivers SET status = 'on_trip', current_offer_id = NULL, offer_expires_at = NULL
WHERE driver_id = 501 AND status = 'offered' AND current_offer_id = 601;
UPDATE trips SET status = 'driver_assigned', driver_id = 501
WHERE trip_id = 701 AND status = 'matching';
COMMIT;
```

The application checks the row count after each update. If either is 0, it rolls back instead of committing and answers 409 `offer_expired`. The `WHERE` clause doesn't look at `offer_expires_at`, and that's deliberate. Two late accepts show why.

In the first, driver 501 taps "accept" at second 16. Nobody has claimed her in the meantime, so offer 601 is still the current one, and trip 701 is still looking. Both updates touch one row and she has the trip. Refusing her on the grounds of one second would leave a willing driver idle and a rider waiting.

In the second, trip 701 didn't wait. At second 15 it was offered to driver 502 as offer 603. Driver 501 taps at second 16 and still wins, because the trip is `matching`. When 502 accepts at second 18, the update of his own row succeeds and the update of the trip finds 0 rows, so everything rolls back, and the trip service releases him from offer 603. If instead 501 had been claimed for another trip as offer 602, her late accept of 601 would stop at the first update. Every one of these cases is settled by which offer is current.

For a while, then, trip 701 had two drivers looking at it. We send one offer at a time because it's considerate to drivers. N3 would hold if we sent five.

Two details remain. Any transaction that changes both rows takes the driver's row first, including a cancellation, so an accept and a cancel can't deadlock. A cancel reads the trip to learn whether there's a driver to lock. If an accept commits in between, the cancel's `WHERE status = 'matching'` finds 0 rows, and it starts over with the driver. And the same transaction marks the `offers` row `accepted`. When a driver's phone loses the response and sends the accept again, the first update finds nothing, because `current_offer_id` is already empty. The server then reads the offer, sees `accepted`, and returns 200. Without that lookup, we'd tell the winning driver that she was too late.

## Deep Dive: A Trip Is a Row With Rules

N3 has to hold for the whole life of a trip, and N4 for the city around it.

```mermaid
stateDiagram-v2
  [*] --> matching
  matching --> driver_assigned: offer accepted
  matching --> no_driver: nobody found
  matching --> cancelled
  driver_assigned --> in_progress: rider picked up
  driver_assigned --> cancelled
  in_progress --> completed
```
Figure 2. States of a trip. Each arrow is one conditional update.

Every arrow is an `UPDATE` whose `WHERE` names the state it leaves. If the rider cancels while the driver taps "start", one of them changes the row and the other finds 0 rows and is told what happened. A transition that frees the driver, such as completing the trip, sets her row back to `available` in the same transaction. There's no moment at which the trip is over and she's still busy, or the reverse.

Uber's own history shows what the alternative costs. Its [2021 account of rebuilding this platform](https://www.uber.com/blog/fulfillment-platform-rearchitecture/) says the earlier architecture "was built on the premise that we should trade off consistency for availability and latency, so consistency was only achieved via a best-effort mechanism." Ownership of a trip was assigned by consistent hashing, with Cassandra and Redis behind it and sagas connecting trip and driver. During deployments and failovers two processes could each believe they owned the same entity and overwrite each other. The new version runs on Google Cloud Spanner and updates the trip and the driver in one transaction. We get the same property more cheaply, because a driver and the trip she takes are in one city and one city is in one Postgres shard.

Money leaves the city. When a trip completes, the transaction also writes an outbox row, which becomes an event on `trips.events`. The payment service from Chapter 6 charges with `merchant_reference` set to the `trip_id`. The event may arrive twice, and the unique reference stops the second: it gets a 409 with the existing `payment_id`, which the consumer treats as done. A declined card doesn't reopen the trip. The ride happened, so the debt is a matter between the payment service and the rider, and the driver is free to take the next request.

N4 is mostly about what cities share. Each has its own Redis keys and its own rows, so a bad query in city 31 hurts the cities on its shard and no others. If the requirement is meant literally, the largest cities get a shard to themselves. The gateways, the routing service, and the deployment pipeline are shared by everyone. We give each city its own limit on concurrent routing calls, so one city in a snowstorm can't use up the pool, and we roll out new versions a few cities at a time. The weak point is a trip near a boundary between two cities, where driver and trip would be in different shards. We avoid it by drawing a city as a whole metropolitan area and matching only inside it.

## What Breaks at Ten Times the Load

Ten million drivers send 2.5 million updates/s. In total that's only 60 Redis shards. The trouble is the largest city, which now sends 250,000/s to one key on one node, and adding nodes doesn't divide a key.

So the big city's set is split by H3 cell. Resolution 5 cells average 253 km², so by area about two in five 3 km searches touch one cell and the rest touch two or three. If a downtown cell is still too busy for one node, we split that cell further. A driver crossing an edge is added to the new cell and removed from the old in two steps, because the cells may be on different nodes. For a moment she's in both. The search keeps the entry with the newer timestamp, and the offer step would catch a duplicate anyway. That's what we bought by calling the index a hint: it can be split carelessly.

Before splitting, I'd send fewer updates. A driver parked at a taxi stand doesn't need to report every 4 seconds. If parked cars report every 9 seconds, one lost update still leaves them inside the 20-second limit, and load falls with no new machines.

Transactions reach 34,800/s, or seven primaries at the planning number, and the largest city's 3,480/s still fits on one. The matching rules don't change at all. The routing service is likely to hurt first, with 232,000 estimates/s, and the cheapest relief is to rank ten candidates instead of twenty.

Before the interviewer moves on, I'd write two lines in the corner of the board, because they decide where any new piece of data goes:

May be lost: positions, last-seen times, an offer's push message, the car moving on the rider's map.

May not be lost: who holds the driver, who has the trip, and what the rider owes.

# Chapter 13. Click Aggregation: Counting What Arrives Late

How many clicks did ad 71 get in the minute that began at 12:04?

Ask at 12:07 and the system has one answer. Ask at 12:15 and it has a slightly larger one. Ask the next morning and there's a third, which is the one the advertiser will be charged for. All three come from the same correct system, and nobody clicked on 12:04 after 12:04 was over.

Counting looks like the easiest job in this book. A click arrives, a number goes up. Then a click server loses its network for three minutes and delivers its clicks late. A worker crashes and reads the last minute's input again. One ad runs during a championship game and takes a fifth of the world's clicks for itself. Each of these changes the number, and here the number becomes an invoice. We have to decide which answer to give at which moment, and how to say honestly how final it is.

## Requirements

The question that splits this problem is "who reads the count?" If an advertiser watches a campaign, she wants it fresh. If finance sends a bill, it has to be right. Suppose the interviewer says "both", and adds that disputes can come up to three months later.

### Functional

- Record a click and send the browser on to the advertiser's page.
- Show clicks per ad per minute.
- Show the top 10 ads of the last few minutes.
- Produce daily totals for billing.

### Non-Functional

- **N1.** Dashboards are at most 3 minutes behind.
- **N2.** A billed count includes the click of each valid impression exactly 1 time.
- **N3.** One ad with 20% of all clicks does not delay the others.
- **N4.** Any bill can be recomputed from raw events for 90 days.

Out of scope: choosing which ad to show, fraud models, the billing system itself.

N2 needs a definition, so ask for one. We'll say an ad shown once can produce at most one billable click. A nervous triple-click on the same impression counts once.

## Estimation

The click rate is borrowed from a design exercise in [Google's SRE Workbook](https://sre.google/workbook/non-abstract-design/), where it's hypothetical too.

| Assumption | Value |
|---|---|
| Clicks | 10,000/s average, peak factor 3 |
| Event size | 500 bytes |
| Distinct ads clicked per minute | 200,000 |
| Largest ad | 20% of clicks at peak |

That is 864 million clicks a day and 30,000/s at peak. One Postgres primary, inserting one row per click, takes about 5,000/s from Chapter 2, half of our average. Below that, I'd insert each click with a unique key on the impression and count with a query, and most of this chapter would be unnecessary.

Bytes are no problem: 15 MB/s at peak, against 200 MB/s for a small Kafka cluster. Raw events add up to 432 GB a day, so keeping 90 days for N4 is 38.9 TB of object storage, which is ordinary.

The next number is less obvious. An average minute has 600,000 clicks on 200,000 different ads, so per-minute rows shrink the data by only 3 to 1. We still write 3,330 rows/s, 288 million a day, or 14.4 GB at 50 bytes each. Aggregation helps here mainly because a row per minute can be replaced and queried, and the reduction is a modest bonus. An analytics (OLAP) store that supports upserts suits it, since the reads are sums over many ads and long ranges.

## Entities and API

| Entity | Key columns |
|---|---|
| Click event | impression_id, ad_id, event_time, user_hash |
| `click_counts` | **ad_id, window_start**, clicks, revision, finalized |
| Raw events | files in object storage, one folder per hour of event_time |

| Endpoint | Purpose | Responses |
|---|---|---|
| `GET /v1/click?token=` | record the click, redirect | 302 |
| `GET /v1/ads/{ad_id}/clicks?from=&to=&granularity=minute` | counts, with `revision` and `finalized` | 200 |
| `GET /v1/top-ads?window=5m&k=10` | top ads now | 200 |

The token is created when the ad is shown. It's signed, carries `impression_id` and `ad_id`, and is valid for one hour. A click with a forged token gets no redirect, and one with an expired token is redirected without being counted. The redirect is a 302 marked `no-store`. In Chapter 3 we wanted caches to answer for us, and here an answer from a cache is a click we never see.

`event_time` is the moment our click server receives the request. The browser's clock would be closer to the truth on a good day, but a wrong one is off by hours, and somebody could set it on purpose.

## High-Level Design

```mermaid
flowchart TB
  B[Browser] --> C[Click server]
  C --> K[[clicks]]
  K --> J[Stream job]
  J --> O[(Click counts)]
  K --> R{{Raw events}}
  R --> D[Daily batch]
  D --> O
  O --> A[Query API]
```
Figure 1. The stream gives an early answer and the daily batch gives the final one, in the same table.

The click server checks the token, appends an event to the Kafka topic `clicks`, and sends the 302. It waits for the broker's acknowledgment up to 100 ms. Without one, it writes the event to a file on its own disk, redirects the user anyway, and sends the file when Kafka is reachable again. The person who clicked shouldn't wait for our bookkeeping. Remember that file, because it's where late events come from. If the disk dies first, its clicks are lost and we charge too little. I'd admit that gap in N2.

The stream job reads the topic, drops repeats, counts per ad and minute, and writes rows. In parallel, every event is copied to object storage. At 06:00 UTC a batch job reads the previous day's raw events, counts them again without any hurry, and writes the final rows. Bills are computed from finalized rows only.

The difference between the two paths is also our metric. Before the batch overwrites a day, it saves the streamed total, and we alert when that differs from the finalized total by more than 0.1%. The bill is still right, but a gap of that size means the stream is dropping or repeating clicks in a way its designers didn't plan for, and N2 is the requirement it warns about.

## Deep Dive: When Is 12:04 Over?

How fresh can a count be (N1) before it's simply wrong? The simplest job counts whatever arrives between 12:04 and 12:05 on its own clock. It never waits, and it's wrong whenever it falls behind. If the job stops for ten minutes and then catches up, ten minutes of clicks land in one enormous minute, and the chart shows a spike that never happened.

So the window has to follow the event's own time. We use tumbling windows of one minute: fixed, side by side, each event in exactly one. A click stamped 12:04:37 belongs to 12:04 whenever it's read, and rereading the log puts it there again. This solves the spike and creates a question that the simple job never had. If 12:04 clicks can arrive at any time, when do we publish 12:04?

The mechanism is a watermark, a running claim about how far event time has progressed. Apache Flink's documentation puts it this way: "[A Watermark(t) declares that event time has reached time t in that stream](https://nightlies.apache.org/flink/flink-docs-stable/docs/concepts/time/)." Ours is the largest event time seen so far minus 10 seconds. When an event stamped 12:05:10 comes by, the watermark reaches 12:05:00, and the job emits 12:04 for every ad. For ad 71 it emits 1,840.

The 10 seconds are a guess about how disordered our input is. Google's paper on the Dataflow model gives the advice that matters: "[Never rely on any notion of completeness](https://www.vldb.org/pvldb/vol8/p1792-Akidau.pdf)." A watermark can be wrong, so there has to be a plan for what it missed. By default Flink [drops elements](https://nightlies.apache.org/flink/flink-docs-stable/docs/dev/datastream/operators/windows/) that arrive after their window has fired, and a design that says "we use watermarks" and stops there is losing clicks quietly.

Our plan has three tiers:

| The click arrives | What we do | Ad 71 |
|---|---|---|
| Before the watermark passes 12:05:00 | count it in the first result, revision 0 | 1,840 |
| Within the next 5 minutes of event time | emit a corrected total, revision 1, 2, ... | 1,852 |
| Later than that | set it aside; the daily batch counts it | 1,853 |

The twelve extra clicks came from a click server that lost Kafka for three minutes. The last one came from a server that died a few minutes later, with the click in a file on its disk, and was repaired that evening. Corrections are collected and sent once per checkpoint, which is why twelve clicks make one revision instead of twelve.

Why five minutes? While a window can still change, the job keeps its counts in memory. A longer allowance costs state and catches fewer and fewer clicks. One engineer on Hacker News [described waiting 30 minutes](https://news.ycombinator.com/item?id=25871743) because by then 95% of the important data had arrived. Such a number comes from measuring your own delays, and it will differ for yours.

Now check N1. A click at 12:04:00 waits 60 seconds for its window to end, 10 for the watermark, and up to 60 for the next checkpoint, for reasons we'll see in a moment. That adds up to 130 seconds, inside the 3 minutes, with 50 to spare for completing the checkpoint, the write, and the query. After a crash, N1 can be missed until the job catches up.

### Two ways a watermark misbehaves

A job reading many partitions can only be as far along as the slowest of them, so its watermark is the minimum over its inputs. If one partition stops delivering, the minimum stops, and no window closes for any ad. Decide in advance how long a silent partition may hold everybody back. After 30 seconds without data we mark it idle and go on without it, and its events count as late when they come. Those 30 seconds still fit in what N1 has left.

The opposite failure comes from one fast clock. Suppose a click server's clock jumps an hour ahead. Its events are spread over all partitions, so every partition now has seen 13:04, every watermark leaps to 13:03:50, and each honest click after that is an hour late and set aside. One bad machine has emptied the dashboard. The job therefore compares `event_time` with the time at which the broker stored the event, and any event claiming to be more than a few seconds from the future is set aside for the batch before it can move the watermark.

## Deep Dive: Counted Once, Despite Crashes

To bill each click once (N2), start by listing where one click can double. The user clicks twice. The browser repeats the request. The click server sends an event, misses the acknowledgment, writes it to disk, and sends it again. The stream job crashes and rereads its input. The job writes a result, crashes before recording that it did, and writes it again.

Kafka's idempotent producer removes only the repeats that the producer library itself creates when it retries. A click server that replays a file after a restart is sending new messages, as far as Kafka can tell. So the first defense is ours, and it is Chapter 6's: a key chosen where the intent begins. The `impression_id` is created when the ad is shown, and every copy of that click carries it.

The stream job remembers the impressions it has seen and drops repeats. We partition the topic by `impression_id`, so all copies of a click reach the same subtask and a local lookup is enough. The memory has to be bounded. At 50 bytes per entry, 24 hours of clicks is 43.2 GB, or 0.9 GB for each of the 48 subtasks. Twenty-four hours is far longer than the token's one hour, because Flink [expires such state by the wall clock](https://nightlies.apache.org/flink/flink-docs-stable/docs/dev/datastream/fault-tolerance/state/), not by event time. If the job is down for three hours, a one-hour memory would have forgotten a click before reading its repeat, though the two are minutes apart in the log.

Google described the same constraint in [Photon](https://static.googleusercontent.com/media/research.google.com/en//pubs/archive/41318.pdf), a system whose output is used for billing advertisers. "Before writing a joined event to output, each worker verifies whether the event id already exists in the IdRegistry." The registry keeps IDs for a limited number of days, and events older than that are discarded, since nobody can tell any more whether they are duplicates.

### A crash in the middle

Remembering impressions is of no use if a crash erases the memory. Every 60 seconds the job takes a checkpoint: a consistent copy of its state (seen impressions, open windows, revision counters, results waiting to be written) together with the exact position in each partition that this state reflects. After a crash it restores the copy, returns to those positions, and reads forward again. Events are processed twice. Their effect on the state happens once, because the first effect was discarded with the crashed process.

That covers the job's inside. The rows in `click_counts` are outside, and restoring a checkpoint doesn't take them back.

```mermaid
sequenceDiagram
  participant K as clicks log
  participant J as Stream job
  participant S as Checkpoint store
  participant T as click_counts
  K->>J: events up to position 900
  J->>S: checkpoint: position 900, to write 12:04 = 1840
  J->>T: 12:04 = 1840, revision 0
  Note over J: crash before noting the write
  S->>J: restore position 900, to write 12:04 = 1840
  J->>T: 12:04 = 1840, revision 0 (again)
```
Figure 2. The write happens twice, so the row must survive receiving it twice.

Had the crash come before the write, the restored job would act the same way. The waiting result is in the checkpoint, so it's sent, whether or not it was sent before.

If the write were "add 1,840", the second one would make 3,680 and the advertiser would pay double. We send the total for the window instead, with its revision:

```sql
INSERT INTO click_counts AS c (ad_id, window_start, clicks, revision, finalized)
VALUES (71, '2026-12-01 12:04:00+00', 1840, 0, false)
ON CONFLICT (ad_id, window_start) DO UPDATE
  SET clicks = EXCLUDED.clicks, revision = EXCLUDED.revision, finalized = EXCLUDED.finalized
  WHERE NOT c.finalized AND EXCLUDED.revision >= c.revision;
```

We ran the whole story against PostgreSQL 18, which shows the semantics even if your analytics store spells them differently. The replay leaves 1,840. Revision 1 raises it to 1,852. A replayed revision 0 after that changes no row, so an old result can't replace a newer one. The batch writes 1,853 with `finalized` set and revision 1000, far above the stream's, to pass the same condition. From then on every write from the stream is refused, whatever its revision.

Notice in the figure that the row is written after the checkpoint that contains it. Writing immediately would make the dashboard up to a minute fresher, and it hides a bug. Revisions number the late results in the order the job produced them. Suppose the job corrects 12:04 as soon as late clicks arrive. It writes revision 1 with 1,845 and revision 2 with 1,849, and crashes before a checkpoint. On the second reading, all twelve late clicks happen to be there when the correction fires, so it produces a single one: revision 1 with 1,852. The table already holds revision 2 and refuses it. The count stays at 1,849 until the batch runs. If a result leaves the job only once a completed checkpoint has recorded it, no revision the outside world has seen can be produced differently after a restart. That's what the 60 seconds in our freshness sum pay for.

So where does "exactly once" hold? From the `clicks` log to the rows in `click_counts`. Before the log, the `impression_id` does the work, and after the rows, whoever reads them is responsible. Uber's [ad pipeline](https://www.uber.com/blog/real-time-exactly-once-ad-event-processing/), described in 2021, runs with exactly-once processing switched on in both Flink and Kafka and still attaches a unique ID to every record: "The identifiers are used for idempotency and deduplication purposes in the downstream consumers."

### Closing the day

The batch counts by the same rule, one click per impression, over a full day of raw events. Six hours after midnight nearly every stray file has arrived. A click that turns up later still is kept with the raw events and has to be billed as an adjustment. Midnight needs care. A click at 23:50 and a repeat at 00:20 belong to different days, so each day's run would count one. The batch therefore also reads the last hour of the previous day, to know which impressions were already counted. One hour is enough because the token expires after one.

For N4, a bug found in week six can be corrected by running the batch again over the raw files. The statement above would refuse the result, since the rows are finalized, and it should. Changing a number somebody has paid for is a deliberate act. A separate procedure writes the corrected count and hands the difference to billing as an adjustment. Chapter 6 treats its ledger the same way.

There's a cost to having two paths. The rule for a valid click exists twice and will drift apart if two teams maintain it, so both jobs should call one shared function.

## Deep Dive: The Ad With a Fifth of the Traffic

The first design most people draw partitions the log by `ad_id`, and N3 is where it fails. It looks natural: all clicks of an ad arrive in one place, and one subtask holds the full count.

Put the peak through it. Thirty thousand clicks a second over 48 partitions would be 625/s each. But the ad from the championship game has 6,000/s by itself, and all of it goes to one partition. The other 24,000 spread evenly, 500 to each. One subtask gets 6,500/s and the others 500, a factor of 13.

More partitions don't help, since one key still has one partition. The harm also spreads beyond that ad. Once the overloaded subtask falls behind, it's the slowest input, the watermark is a minimum, and everybody's 12:04 waits for one advertiser's success.

Partitioning by `impression_id` gives each partition 625/s whatever is popular. The price is that an ad's clicks are now scattered over all 48 subtasks, and somebody has to put them together. We count in two stages. Each subtask keeps a partial count per ad and minute for the clicks it sees. When the watermark passes the end of the minute, it sends its partial counts on, now keyed by `ad_id`, and a second stage adds them up. For late clicks a subtask sends only the difference, or the second stage would add the earlier ones again.

Look at what the second stage receives. The hot ad has 360,000 clicks in a peak minute, and they arrive as at most 48 partial counts. An ad with two clicks sends one or two, so small ads gain nothing from the first stage, but they were never the problem. The work per ad is capped at 48 additions per minute.

A common alternative is to keep `ad_id` and append a random suffix to hot keys, so that `71#0` to `71#15` go to different partitions. It balances the load. But two copies of one click can draw different suffixes, land in different places, and both be counted. Hashing the impression spreads the load and keeps the copies together, so N2 and N3 are served by the same choice.

## Deep Dive: Top Ten, Exactly

This is N1 again, for the other dashboard. "Top-K" makes many candidates reach at once for a Count-Min sketch, a small table of counters that estimates how often each key occurred. It's a lovely structure. Compute first whether you need it.

Exact counting means one entry per ad. With 200,000 ads in a minute at 16 bytes each, that is 3.2 MB. A Count-Min sketch with an error of 0.1% and 1% chance of exceeding it needs 13,595 counters, or 54 KB. We'd be giving up exactness to save three megabytes. Our second stage has the exact counts already.

Getting the top 10 out of them has one pitfall. In the second stage each ad lives in one subtask with its full total, so every subtask can report its own top 10, and the best 10 of those 480 are the true answer. In the first stage, where an ad is spread out, the same trick fails: an ad that's eleventh in every partition is on nobody's list and may still be first overall. For `window=5m` we add up the five latest minute rows of each ad before ranking.

Sketches earn their place when the keys are too many to hold, for example when counting every combination of ad and web page.

| Question | Structure | How it errs |
|---|---|---|
| How often did x occur? | Count-Min | only too high |
| Which are the top K? | Space-Saving | counts too high |
| How many distinct users? | HyperLogLog | either way |
| Seen this before? | Bloom filter | "maybe" for something new |

Read the error of the first one carefully. The [guarantee](https://dsf.berkeley.edu/cs286/papers/countmin-latin2004.pdf) is relative to the whole stream. In a minute with 600,000 clicks, 0.1% is 600. For an ad with 100,000 clicks nobody would notice, while an ad with 3 clicks could be shown with 603.

HyperLogLog would be my choice if advertisers asked for unique users. The [original paper](https://doi.org/10.46298/dmtcs.3545) reaches a typical accuracy of 2% with a sketch of 1.5 KB, and hourly sketches can be merged into a daily one without counting anybody twice. The plain alternative, adding up hourly unique users, counts a person again for every hour she comes back.

A Bloom filter could sit in front of the deduplication state and save lookups, because its "definitely new" can be trusted. Its "maybe seen" has to be checked against the real state. Dropping a click on the strength of a "maybe" would lose money that's owed to us, and no log would show it.

So here's a simple rule for invoices. A sketch may decide what to show or what to look at more closely. It never supplies a number that anyone pays.

## Mid-Level and Senior Answers

A mid-level answer finds the pipeline: a log, a job that counts per minute, a store, a dashboard. It says that events can be repeated and proposes a unique ID. With a prompt from the interviewer, it reaches event time and accepts that some clicks come late. That's a working design, and a partition key of `ad_id` can still be repaired when the interviewer asks about a popular ad.

A senior answer separates the two readers of the number in the first five minutes, and the rest follows from that. It says what the dashboard shows and what the bill uses. It names the boundary when it says "exactly once". It asks what happens after the watermark is wrong, and it does the subtraction that shows a sketch isn't needed. I'd also hope to hear one doubt about its own design, perhaps that the batch and the stream may disagree, together with a way to notice.

So, how many clicks did ad 71 get at 12:04? At 12:07 the answer is 1,840, on time and marked as revision 0. At 12:15 it is 1,852, because a server came back with twelve clicks in a file. The next morning it is 1,853, finalized, and that's the number on the invoice.

# Chapter 14. The Next Prompt

Go back to the room in Chapter 1. The candidate listens to the prompt, asks about throughput, and says, "okay, I'd put it all in Postgres."

Here is the same sentence after thirteen chapters. "At peak we have 580 writes a second, and I plan on 5,000 for one primary, so I'd put it all in Postgres. Storage grows by a terabyte a year, so size is what ends this, in a few years, and then I'd shard by account, because every query already has it. The one thing I can't scale that way is a single row everybody updates. Is there one here?"

The database is the same. But now the interviewer has a load to change, a limit to question, and a question to answer. That is what the eleven designs were practice for. The next prompt will probably be one this book does not contain, so it is worth collecting what carries over.

## Start From the Requirement

You will not remember eleven diagrams under pressure, and you don't need to. What helps is the step from a requirement to the first idea worth trying. Read this table from the left. When you hear something like the first column, you have a place to begin and a chapter to reread.

| When the requirement says | Reach first for | Worked out in |
|---|---|---|
| many reads of things that rarely change | a CDN, with a way to take answers back | Chapter 3 |
| refuse the excess, cheaply | an atomic check, and advice on when to return | Chapter 4 |
| one of these, and two people want it | one conditional update in the database that owns it | Chapters 5, 12 |
| more people than the system can serve | a waiting room in front | Chapter 5 |
| happens once, though the other side may not answer | an idempotency key and an `unknown` state | Chapter 6 |
| must run later, on machines that may stall | a lease and a token | Chapter 7 |
| one write, many readers | fan-out on write, on read, or a mix, by rate | Chapter 8 |
| more data than one machine holds | partitions, replicas, and a stated promise | Chapter 9 |
| the same order for everyone | one owner per conversation, who numbers the messages | Chapter 10 |
| large files | bytes to object storage, decisions in a database | Chapter 11 |
| changes too fast to store | overwrite in memory, and treat it as a hint | Chapter 12 |
| a count somebody pays for | event time, one key per event, totals that replace | Chapter 13 |

Real prompts combine rows. Ride-hailing took the third and the eleventh. When two rows pull in different directions, split the data, as we did with a driver's position and a driver's status.

## Four Claims, One Idea

One pattern came back so often that it deserves a second look. A seat, a payment, a job, and a driver have little in common as businesses. In the database, each was a claim that somebody made, that ran out after a while, and that a latecomer might still try to use. Chapter 7 filled in three rows of this table, and the driver adds the fourth.

| Claim | Time limit | What proves it is still yours |
|---|---|---|
| Hold on a seat (Chapter 5) | 10 minutes | `hold_id` |
| Lease on a payment key (Chapter 6) | 30 seconds | `claims` |
| Lease on a job (Chapter 7) | 30 seconds, renewed | `lease_token` |
| Offer to a driver (Chapter 12) | 15 seconds | `current_offer_id` |

The time limit exists because a holder can vanish without saying goodbye. It answers one question only: when may somebody else try? Whether the old holder may still finish is answered by the third column, in the `WHERE` clause of the write itself. Several designs elsewhere have the same shape. The `if_version` of Chapter 9 and the `base_version` of Chapter 11 are claims without a clock.

If you can explain why the late payment wins when nobody took the seat, you can explain all four, and you will recognize the fifth when a prompt hides it.

## A Cold Start: The Web Crawler

Take one we have not solved. "Design a web crawler." The aim here is requirements and estimation, the first eight minutes of design, and no more.

*What is it for, and how many pages?* Say it feeds a search index with a billion pages every 30 days. *May we be a nuisance?* No. So N1 is a billion pages in 30 days, N2 is at most one request at a time to any host, and N3 is that we follow each site's `robots.txt`. The [standard for that file](https://www.rfc-editor.org/rfc/rfc9309), RFC 9309, contains rules worth knowing. A cached copy should not normally be used for more than 24 hours, and if a server error keeps us from reading the file, we must assume that everything is forbidden.

One number: a billion pages in 30 days is 386 pages/s on average. In December 2000 the authors of [Mercator](https://www.cs.cornell.edu/courses/cs685/2002fa/mercator.pdf) fetched about 50 million documents a day on four machines, around 580 a second. A [run from 2025](https://andrewkchan.dev/posts/crawler.html) reports about 950 pages/s per node, with parsing as the surprising bottleneck. Fetching is not going to decide this design.

What breaks first, then? N2 does. Suppose one host has 10 million pages and answers one request a second. That is 116 days for one site, and no number of machines shortens it. A plain queue of URLs makes things worse, because links cluster, and a hundred workers would soon be standing at the same door.

So the unit of work is a host, not a URL. A worker claims a host, fetches its next page, and sets the time at which the host is due again, and we already know that shape: a job with a `run_at`, a lease, and a token, from Chapter 7. The token protects our row, not the host, so the lease must be much longer than a fetch can take. Large sites need a priority order, since we will not finish them.

I would stop there and offer a deep dive on the "seen this URL before?" test. A Bloom filter fits, with the warning from Chapter 13 that every false positive is a page we silently never fetch.

Eight minutes, one number, and a design that already has a shape. None of it required having seen the answer.

## How to Practice

Reading a design feels like being able to produce it. The test is a blank page. Take a chapter you read last week, set a timer for 45 minutes, and use the clock from Chapter 1: 5 minutes of introductions, 5 for requirements, 3 for estimation, 7 for entities and API, 10 for the high-level design, 12 for deep dives, and 3 to wrap up. Talk aloud, even alone.

The second round is more useful. Take the same prompt and change one number: a tenth of the users, or a hundred times the size, or a promise of one second where there was a minute. See which boxes disappear. If none do, you were drawing from memory.

The third round is a prompt you have not seen, preferably with a colleague who interrupts. Afterwards, go through your drawing with four questions. Which requirement does each box serve? Which number put it there? What does the database row say if the process dies at each arrow? What did I assume without saying so? A box without an answer to the first question can go.

You will be wrong in the real interview too, somewhere. Most mistakes can be repaired if you say what you have noticed: "I partitioned by ad, and the popular ad breaks that. Let me change the key, and here is what it costs." Defending the first choice is harder to recover from. And some questions will simply find the edge of what you know. Chapter 1 quoted an interviewer who gets suspicious when a candidate never says "I don't know". So say it, and then say how you would find out, or what you would assume until you had. "I don't know how that product handles a lost node. If it can lose the last second of writes, I'd keep the orders in Postgres" moves the design forward, and a confident guess can sink the ten minutes that follow it.

## The Clock Starts Again

We began with a redirect that one database and a CDN could serve. We refused requests, sold a seat once, and charged a card that would not say whether it had been charged. We let a stalled worker come back without doing harm. After that came volume: posts copied to a hundred thousand timelines, copies of a key that disagreed, ten million open connections, bytes that never touched our servers. In the last two designs the halves met, in a driver who may be in two places on the map but only on one trip, and in a count that changes twice before it is allowed on an invoice.

Through all of it the method stayed small. Ask what must be true, and put a number on it. Draw the least that makes it true. Find the first thing that breaks, before the interviewer does, and say what you would do and what it would cost. That works on a whiteboard, and it works just as well on Monday, in a design review where nobody is grading you.

Somewhere there is a prompt that neither of us has seen. When you hear it, you have five minutes to ask what it really requires. Start with those.

# Appendix A. The Eleven Designs on One Page

For revision. Cover the last two columns and see whether you can fill them in. The planning capacities behind these judgments are in Chapter 2.

| Design | Load that matters, at peak | What shapes the design | What gives out first |
|---|---|---|---|
| URL shortener (3) | 58,000 redirects/s, of which 5,800 reach us | a link must be revocable everywhere | size: 5.5 TB in five years |
| Rate limiter (4) | 100,000 checks/s | check and act in one step | Redis operations: 40 shards at ten times the load |
| Ticket booking (5) | 150 hold attempts/s with a waiting room, 100,000 without | most of the crowd can't be served | the database, if the door is missing |
| Payments (6) | 580 payments/s | silence from the processor isn't a no | size: 1.8 TB of ledger a year |
| Job scheduler (7) | 2,310 jobs/s | a stalled worker may return | transactions: about 4,850/s against 5,000 |
| News feed (8) | 34,800 feed opens/s, 139,000 timeline writes/s | how often people post, read, and follow | memory: 2 TB of timelines, 20 TB at ten times the users |
| Key-value store (9) | 1,000,000 requests/s | three copies can disagree | one hot partition, long before the cluster |
| Chat (10) | 69,300 messages/s over 10 million connections | connections die with their host | the reconnect storm: 111,000/s, on top of 347,000 registry lookups/s |
| File storage (11) | 46.3 Gbit/s outside, 2,320 requests/s inside | bytes bypass our servers | size: 3.65 TB of metadata a year |
| Ride-hailing (12) | 250,000 positions/s, 580 trips/s | the index is a hint, the row decides | the largest city's key |
| Click aggregation (13) | 30,000 clicks/s | input is late, repeated, and skewed | one popular ad, if the log is keyed by ad |

# References

Sources are listed under the chapter that first uses them. Undated pages were read in December 2026.

## Sources for Chapter 1

- Comments on Hacker News, March 4, 2026: [the cofounder's interview](https://news.ycombinator.com/item?id=47247677), [on the unexplained answer](https://news.ycombinator.com/item?id=47248608), [an interviewer's best candidate](https://news.ycombinator.com/item?id=47246968), and [on failing with the same answer](https://news.ycombinator.com/item?id=47247529).
- Amazon. [Software Development Engineer II interview preparation](https://www.amazon.jobs/content/en/how-we-hire/sde-ii-interview-prep).
- Hello Interview. [System design delivery framework](https://www.hellointerview.com/learn/system-design/in-a-hurry/delivery). 2024. Also its [index of reported questions](https://www.hellointerview.com/community/questions).
- Fahim ul Haq. [I Led Dozens of Meta System Design Interviews: Here's the Right Way to Prep](https://hackernoon.com/lite/i-led-dozens-of-meta-system-design-interviews-heres-the-right-way-to-prep). HackerNoon, 2024.
- IETF. [The Idempotency-Key HTTP Header Field](https://datatracker.ietf.org/doc/draft-ietf-httpapi-idempotency-key-header/). Internet-Draft, version 09, November 2026. Also used in Chapter 6.
- Evan King. [The System Design Interview: What Is Expected at Each Level](https://www.hellointerview.com/blog/the-system-design-interview-what-is-expected-at-each-level). Hello Interview.
- interviewing.io. [System design interview guide](https://interviewing.io/guides/system-design-interview). 2022.
- interviewing.io. [How is AI changing interview processes?](https://interviewing.io/blog/how-is-ai-changing-interview-processes-not-much-and-a-whole-lot). 2025.
- Swizec Teller. [Why system design is my favorite interview](https://swizec.com/blog/why-system-design-is-my-favorite-interview/). 2024.
- Calvin Barker. [Reflections and rantings from a system design interviewer](https://www.calvinbarker.com/blog/reflections-and-rantings-from-a-system-design-interviewer). 2025. Also used in Chapter 2.

## Sources for Chapter 2

- Sane Engineer. [Post on designing a URL shortener](https://saneengineer.com/posts/2026-02-10-url-shortener/index.html). February 2026.
- Google. [Introducing Non-Abstract Large System Design](https://sre.google/workbook/non-abstract-design/). *The Site Reliability Workbook*, 2018. Also used in Chapter 13.
- Simon Eskildsen. [napkin-math](https://github.com/sirupsen/napkin-math). Measurements from 2026.
- ClickHouse. [PostgresBench](https://clickhouse.com/blog/postgresbench). July 2026.
- Hostim. [PostgreSQL benchmark: AWS RDS vs Hostim vs self-hosted on Hetzner](https://dev.to/pavel-hostim/postgresql-benchmark-aws-rds-vs-hostim-vs-self-hosted-on-hetzner-2026-202). July 2026.
- Redis. [Redis benchmark](https://redis.io/docs/latest/operate/oss_and_stack/management/optimization/benchmarks/). Documentation.
- Valkey. [Unlock one million requests per second](https://valkey.io/blog/unlock-one-million-rps/).
- LinkedIn. [Benchmarking Apache Kafka: 2 million writes per second on three cheap machines](https://engineering.linkedin.com/kafka/benchmarking-apache-kafka-2-million-writes-second-three-cheap-machines). 2014.
- Confluent. [Kafka performance](https://developer.confluent.io/learn/kafka-performance/).
- Netflix. [Pushy to the Limit: Evolving Netflix's WebSocket proxy for the future](https://netflixtechblog.com/pushy-to-the-limit-evolving-netflixs-websocket-proxy-for-the-future-b468bc0ff658). 2024. Also used in Chapter 10.
- AWS. [Optimizing Amazon S3 performance](https://docs.aws.amazon.com/AmazonS3/latest/userguide/optimizing-performance.html). Documentation.
- J. D. C. Little. [Little's Law as Viewed on Its 50th Anniversary](https://people.cs.umass.edu/~emery/classes/cmpsci691st/readings/OS/Littles-Law-50-Years-Later.pdf). *Operations Research* 59(3), 2011.
- J. Dean, L. A. Barroso. [The Tail at Scale](https://www.barroso.org/publications/TheTailAtScale.pdf). *Communications of the ACM* 56(2), 2013.
- OpenAI. [Scaling PostgreSQL to power 800 million ChatGPT users](https://openai.com/index/scaling-postgresql/). January 2026.
- Notion. [Herding elephants: Lessons learned from sharding Postgres at Notion](https://www.notion.com/blog/sharding-postgres-at-notion). 2021.
- Figma. [How Figma's databases team lived to tell the scale](https://www.figma.com/blog/how-figmas-databases-team-lived-to-tell-the-scale/). 2024.
- S. Gilbert, N. Lynch. [Perspectives on the CAP Theorem](https://groups.csail.mit.edu/tds/papers/Gilbert/Brewer2.pdf). A later review of their 2002 proof in *ACM SIGACT News* 33(2).
- E. Brewer. [CAP Twelve Years Later: How the "Rules" Have Changed](https://www.infoq.com/articles/cap-twelve-years-later-how-the-rules-have-changed/). *IEEE Computer* 45(2), 2012.
- D. J. Abadi. [Consistency Tradeoffs in Modern Distributed Database System Design](https://www.cs.umd.edu/~abadi/papers/abadi-pacelc.pdf). *IEEE Computer* 45(2), 2012.
- M. Mitzenmacher. [The Power of Two Choices in Randomized Load Balancing](https://www.eecs.harvard.edu/~michaelm/postscripts/tpds2001.pdf). *IEEE Transactions on Parallel and Distributed Systems* 12(10), 2001.
- AWS. [Implementing health checks](https://aws.amazon.com/builders-library/implementing-health-checks/). Amazon Builders' Library.

## Sources for Chapter 3

- Comment on Hacker News, November 24, 2026: [on removing Redis from a practice shortener](https://news.ycombinator.com/item?id=50628485).
- Twitter. [Announcing Snowflake](https://blog.twitter.com/engineering/en_us/a/2010/announcing-snowflake). 2010.
- IETF. [RFC 9110: HTTP Semantics](https://www.rfc-editor.org/rfc/rfc9110) and [RFC 9111: HTTP Caching](https://www.rfc-editor.org/rfc/rfc9111). 2022.

## Sources for Chapter 4

- Google. [Managing Load](https://sre.google/workbook/managing-load/). *The Site Reliability Workbook*, 2018.
- Cloudflare. [How we built rate limiting capable of scaling to millions of domains](https://blog.cloudflare.com/counting-things-a-lot-of-different-things/). 2017.
- Stripe. [Scaling your API with rate limiters](https://stripe.com/blog/rate-limiters). 2017.
- Figma. [An alternative approach to rate limiting](https://www.figma.com/blog/an-alternative-approach-to-rate-limiting/). 2017.
- GitHub. [How we scaled the GitHub API with a sharded, replicated rate limiter in Redis](https://github.blog/2021-04-05-how-we-scaled-github-api-sharded-replicated-rate-limiter-redis/). 2021.
- N. Bronson, A. Aghayev, A. Charapko, T. Zhu. [Metastable Failures in Distributed Systems](https://sigops.org/s/conferences/hotos/2021/papers/hotos21-s11-bronson.pdf). HotOS 2021.
- L. Huang, M. Magnusson, A. B. Muralikrishna, S. Estyak, R. Isaacs, et al. [Metastable Failures in the Wild](https://www.usenix.org/system/files/osdi22-huang-lexiang.pdf). OSDI 2022.
- AWS. [Timeouts, retries, and backoff with jitter](https://aws.amazon.com/builders-library/timeouts-retries-and-backoff-with-jitter/). Amazon Builders' Library, 2019.
- Google. [Handling Overload](https://sre.google/sre-book/handling-overload/). *Site Reliability Engineering*, 2016.
- IETF. [RateLimit header fields for HTTP](https://datatracker.ietf.org/doc/draft-ietf-httpapi-ratelimit-headers/). Internet-Draft, version 12, November 2026.
- H. Zhou, M. Chen, Q. Lin, Y. Wang, et al. [Overload Control for Scaling WeChat Microservices](https://arxiv.org/abs/1806.04075). SoCC 2018.
- M. Elhemali, N. Gallagher, N. Gordon, J. Idziorek, R. Krog, et al. [Amazon DynamoDB: A Scalable, Predictably Performant, and Fully Managed NoSQL Database Service](https://www.usenix.org/system/files/atc22-elhemali.pdf). USENIX ATC 2022. Also used in Chapter 9.

## Sources for Chapter 5

- H. T. Kung, J. T. Robinson. [On Optimistic Methods for Concurrency Control](https://www.eecs.harvard.edu/~htk/publication/1981-tods-kung-robinson.pdf). *ACM Transactions on Database Systems* 6(2), 1981.
- Stack Overflow. [How to properly use transactions and locks to ensure database integrity](https://stackoverflow.com/questions/40749730/how-to-properly-use-transactions-and-locks-to-ensure-database-integrity). 2016.
- Comment on Hacker News, October 20, 2024: [on ticket campaigns and locks](https://news.ycombinator.com/item?id=41895613).
- Shopify. [We replaced Redis with MySQL for inventory reservations—and it scaled](https://shopify.engineering/scaling-inventory-reservations). May 2026.
- Cloudflare. [Building Waiting Room on Workers and Durable Objects](https://blog.cloudflare.com/building-waiting-room-on-workers-and-durable-objects/). 2021.

## Sources for Chapter 6

- Discussion on Hacker News, February 12, 2020: [on duplicate card charges](https://news.ycombinator.com/item?id=22312172), with [the short reply](https://news.ycombinator.com/item?id=22312292).
- Brandur Leach. [Implementing Stripe-like Idempotency Keys in Postgres](https://brandur.org/idempotency-keys). 2017.
- Airbnb. [Avoiding Double Payments in a Distributed Payments System](https://medium.com/airbnb-engineering/avoiding-double-payments-in-a-distributed-payments-system-2981f6b070bb). 2019.
- Violetta Pidvolotska. [Why an idempotency key isn't an idempotency guarantee](https://www.infoworld.com/article/4191741/why-an-idempotency-key-isnt-an-idempotency-guarantee.html). InfoWorld, July 2026.
- Stripe. [Idempotent requests](https://docs.stripe.com/api/idempotent_requests). API documentation.
- J. H. Saltzer, D. P. Reed, D. D. Clark. [End-to-End Arguments in System Design](https://web.mit.edu/Saltzer/www/publications/endtoend/endtoend.pdf). *ACM Transactions on Computer Systems* 2(4), 1984.
- H. Garcia-Molina, K. Salem. [Sagas](https://www.cs.cornell.edu/andru/cs711/2002fa/reading/sagas.pdf). SIGMOD 1987.
- Twilio. [Billing incident post-mortem](https://www.twilio.com/en-us/blog/company/communications/billing-incident-post-mortem-breakdown-analysis-and-root-cause-html). July 2013.
- Stripe. [Ledger: Stripe's system for tracking and validating money movement](https://stripe.dev/blog/ledger-stripe-system-for-tracking-and-validating-money-movement). 2024.

## Sources for Chapter 7

- Dropbox. [How we designed Dropbox ATF: an async task framework](https://dropbox.tech/infrastructure/asynchronous-task-scheduling-at-dropbox). 2020.
- garbagecollected.io. [Just how far can the FOR UPDATE SKIP LOCKED Postgres queue go?](https://garbagecollected.io/posts/postgres-task-queue-where-it-breaks/). October 2026.
- C. G. Gray, D. R. Cheriton. [Leases: An Efficient Fault-Tolerant Mechanism for Distributed File Cache Consistency](https://web.archive.org/web/2020/https://web.stanford.edu/class/cs240/readings/89-leases.pdf). SOSP 1989.
- M. Burrows. [The Chubby lock service for loosely-coupled distributed systems](https://static.googleusercontent.com/media/research.google.com/en//archive/chubby-osdi06.pdf). OSDI 2006.
- Martin Kleppmann. [How to do distributed locking](https://martin.kleppmann.com/2016/02/08/how-to-do-distributed-locking.html). 2016.
- AWS. [Summary of the Amazon DynamoDB Service Disruption in the Northern Virginia (US-EAST-1) Region](https://aws.amazon.com/message/101925/). October 2025.
- Salvatore Sanfilippo. [Reply on the safety of Redlock](http://antirez.com/news/101). 2016.
- Redis. [Distributed locks with Redis](https://redis.io/docs/latest/develop/clients/patterns/distributed-locks/). Documentation.
- Comment on Hacker News, December 10, 2022: [on broken rows in a queue table](https://news.ycombinator.com/item?id=33934679).
- Google. [Distributed Periodic Scheduling with Cron](https://sre.google/sre-book/distributed-periodic-scheduling/). *Site Reliability Engineering*, 2016.
- Apache Kafka. [Upgrading to 4.4](https://kafka.apache.org/44/getting-started/upgrade/). Documentation.

## Sources for Chapter 8

- X. [Twitter's Recommendation Algorithm](https://blog.x.com/engineering/en_us/topics/open-source/2023/twitter-recommendation-algorithm). March 2023.
- A. Silberstein, J. Terrace, B. F. Cooper, R. Ramakrishnan. [Feeding Frenzy: Selectively Materializing Users' Event Feeds](https://jeffterrace.com/docs/feeding-frenzy-sigmod10-web.pdf). SIGMOD 2010.
- High Scalability. [The Architecture Twitter Uses to Deal with 150M Active Users](https://highscalability.com/the-architecture-twitter-uses-to-deal-with-150m-active-users/). 2013. A summary of a talk.
- Apache Kafka. [Introduction](https://kafka.apache.org/44/getting-started/introduction/). Documentation, version 4.4.
- Facebook. [More Details on Today's Outage](https://engineering.fb.com/2010/09/23/uncategorized/more-details-on-today-s-outage/). September 2010.
- R. Nishtala, H. Fugal, S. Grimm, M. Kwiatkowski, H. Lee, et al. [Scaling Memcache at Facebook](https://www.usenix.org/system/files/conference/nsdi13/nsdi13-final170_update.pdf). NSDI 2013.
- Slack. [Slack's Incident on 2-22-22](https://slack.engineering/slacks-incident-on-2-22-22/). 2022.
- Jaz. [Lossy Timelines](https://jazco.dev/2025/02/19/imperfection/). February 2025.

## Sources for Chapter 9

- AWS. [Designing partition keys for DynamoDB](https://docs.aws.amazon.com/amazondynamodb/latest/developerguide/bp-partition-key-design.html). Documentation.
- Discord. [How Discord Stores Billions of Messages](https://discord.com/blog/how-discord-stores-billions-of-messages). 2017. Also used in Chapter 10.
- Discord. [How Discord Stores Trillions of Messages](https://discord.com/blog/how-discord-stores-trillions-of-messages). 2023.
- D. Karger, E. Lehman, T. Leighton, R. Panigrahy, M. Levine, D. Lewin. [Consistent Hashing and Random Trees](https://www.cs.princeton.edu/courses/archive/fall09/cos518/papers/chash.pdf). STOC 1997.
- V. Mirrokni, M. Thorup, M. Zadimoghaddam. [Consistent Hashing with Bounded Loads](https://arxiv.org/abs/1608.01350). SODA 2018.
- G. DeCandia, D. Hastorun, M. Jampani, G. Kakulapati, A. Lakshman, et al. [Dynamo: Amazon's Highly Available Key-value Store](https://www.allthingsdistributed.com/files/amazon-dynamo-sosp2007.pdf). SOSP 2007.
- D. Ongaro, J. Ousterhout. [In Search of an Understandable Consensus Algorithm](https://raft.github.io/raft.pdf). USENIX ATC 2014, extended version.
- Apache Cassandra. [Dynamo](https://cassandra.apache.org/doc/latest/cassandra/architecture/dynamo.html). Documentation.

## Sources for Chapter 10

- Discord. [Maxjourney: Pushing Discord's Limits with a Million+ Online Users in a Single Server](https://discord.com/blog/maxjourney-pushing-discords-limits-with-a-million-plus-online-users-in-a-single-server). 2023.
- Slack. [Real-time Messaging](https://slack.engineering/real-time-messaging/). 2023.
- AWS. [Summary of the Amazon Kinesis Event in the Northern Virginia (US-EAST-1) Region](https://aws.amazon.com/message/11201/). November 2020.

## Sources for Chapter 11

- Comment on Hacker News, March 24, 2019: [on presigned URLs that fail late](https://news.ycombinator.com/item?id=19475702).
- AWS. Amazon S3 documentation: [presigned URLs](https://docs.aws.amazon.com/AmazonS3/latest/userguide/using-presigned-url.html), [checking object integrity on upload](https://docs.aws.amazon.com/AmazonS3/latest/userguide/checking-object-integrity-upload.html), [conditional writes](https://docs.aws.amazon.com/AmazonS3/latest/userguide/conditional-writes.html), [CreateMultipartUpload](https://docs.aws.amazon.com/AmazonS3/latest/API/API_CreateMultipartUpload.html), [UploadPartCopy](https://docs.aws.amazon.com/AmazonS3/latest/API/API_UploadPartCopy.html), and [deleting object versions](https://docs.aws.amazon.com/AmazonS3/latest/userguide/DeletingObjectVersions.html).
- Dropbox. [Streaming File Synchronization](https://dropbox.tech/infrastructure/streaming-file-synchronization). 2014.
- Netflix. [Rebuilding Netflix Video Processing Pipeline with Microservices](https://netflixtechblog.com/rebuilding-netflix-video-processing-pipeline-with-microservices-4e5e6310e359). 2024.
- P. Ranganathan, D. Stodolsky, J. Calow, J. Dorfman, et al. [Warehouse-Scale Video Acceleration: Co-design and Deployment in the Wild](https://gwern.net/doc/cs/hardware/2021-ranganathan.pdf). ASPLOS 2021.

## Sources for Chapter 12

- Comment on Hacker News, April 10, 2020: [on geohashes in London](https://news.ycombinator.com/item?id=22831797).
- Uber. [H3: Uber's Hexagonal Hierarchical Spatial Index](https://www.uber.com/blog/h3/). 2018.
- Uber. [Uber's Fulfillment Platform: Ground-up Re-architecture to Accelerate Uber's Go/Get Strategy](https://www.uber.com/blog/fulfillment-platform-rearchitecture/). 2021.

## Sources for Chapter 13

- Apache Flink. Documentation, stable release: [event time and watermarks](https://nightlies.apache.org/flink/flink-docs-stable/docs/concepts/time/), [windows](https://nightlies.apache.org/flink/flink-docs-stable/docs/dev/datastream/operators/windows/), and [working with state](https://nightlies.apache.org/flink/flink-docs-stable/docs/dev/datastream/fault-tolerance/state/).
- T. Akidau, R. Bradshaw, C. Chambers, S. Chernyak, R. J. Fernández-Moctezuma, et al. [The Dataflow Model](https://www.vldb.org/pvldb/vol8/p1792-Akidau.pdf). *PVLDB* 8(12), 2015.
- Comment on Hacker News, January 22, 2021: [on waiting 30 minutes](https://news.ycombinator.com/item?id=25871743).
- R. Ananthanarayanan, V. Basker, S. Das, A. Gupta, H. Jiang, et al. [Photon: Fault-tolerant and Scalable Joining of Continuous Data Streams](https://static.googleusercontent.com/media/research.google.com/en//pubs/archive/41318.pdf). SIGMOD 2013.
- Uber. [Real-Time Exactly-Once Ad Event Processing with Apache Flink, Kafka, and Pinot](https://www.uber.com/blog/real-time-exactly-once-ad-event-processing/). 2021.
- G. Cormode, S. Muthukrishnan. [An Improved Data Stream Summary: The Count-Min Sketch and its Applications](https://dsf.berkeley.edu/cs286/papers/countmin-latin2004.pdf). LATIN 2004.
- P. Flajolet, É. Fusy, O. Gandouet, F. Meunier. [HyperLogLog: the analysis of a near-optimal cardinality estimation algorithm](https://doi.org/10.46298/dmtcs.3545). AofA 2007.

## Sources for Chapter 14

- IETF. [RFC 9309: Robots Exclusion Protocol](https://www.rfc-editor.org/rfc/rfc9309). 2022.
- M. Najork, A. Heydon. [High-Performance Web Crawling](https://www.cs.cornell.edu/courses/cs685/2002fa/mercator.pdf). SRC Research Report 173, September 2001. The Mercator crawler.
- Andrew Chan. [Crawling a billion web pages in just over 24 hours, in 2025](https://andrewkchan.dev/posts/crawler.html).
