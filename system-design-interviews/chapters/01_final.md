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

Put a number in each one and label it on the board: N1, N2, N3. The labels look fussy until the deep dives, when they turn "let me talk about caching" into "N1 is the one this diagram can't meet yet, so let me start there". Every deep dive in this book opens by naming the N it serves. If you can't name one, you are about to spend three minutes on something you happen to like.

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

You have made a decision, shown that you know which way it cuts, and offered a cheap way to correct you. Asking "how many users?" and waiting gives you none of that. The same trick works for loss and staleness, which candidates often forget to ask about: "If a machine dies, can we lose the last second of writes?" A product person will answer that question. Nobody can answer "how consistent should it be?"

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

Now kill the primary. The replica is promoted, and any save that committed but had not been copied is gone. As long as the replica stays less than a second behind, that is N4 exactly as we negotiated it. If the interviewer now says "make it zero", we can wait for the replica to confirm before answering each save. That adds a cross-zone round trip, about 1 ms, which N1 will never notice. The real price is that saves stop whenever the *replica* is down, unless we run a second one. So a stricter N4 costs us a machine or some of N2, and the interviewer can choose.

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
