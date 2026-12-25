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

One pattern came back so often that it deserves a second look. A seat, a payment, a job, and a driver have little in common as businesses. In the database, each was a claim that somebody made, that ran out after a while, and that a latecomer might still try to use.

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

So the unit of work is a host and not a URL. A worker claims a host, fetches its next page, and sets the time at which the host is due again, and we already know that shape: a job with a `run_at`, a lease, and a token, from Chapter 7. The token protects our row and not the host, so the lease must be much longer than a fetch can take. Large sites need a priority order, since we will not finish them.

I would stop there and offer a deep dive on the "seen this URL before?" test. A Bloom filter fits, with the warning from Chapter 13 that every false positive is a page we silently never fetch.

Eight minutes, one number, and a design that already has a shape. None of it required having seen the answer.

## How to Practice

Reading a design feels like being able to produce it. The test is a blank page. Take a chapter you read last week, set a timer for 45 minutes, and use the clock from Chapter 1: 5 minutes of introductions, 5 for requirements, 3 for estimation, 7 for entities and API, 10 for the high-level design, 12 for deep dives, and 3 to wrap up. Talk aloud, even alone.

The second round is more useful. Take the same prompt and change one number: a tenth of the users, or a hundred times the size, or a promise of one second where there was a minute. See which boxes disappear. If none do, you were drawing from memory.

The third round is a prompt you have not seen, preferably with a colleague who interrupts. Afterwards, go through your drawing with four questions. Which requirement does each box serve? Which number put it there? What does the database row say if the process dies at each arrow? What did I assume without saying so? A box without an answer to the first question can go.

You will be wrong in the real interview too, somewhere. Most mistakes can be repaired if you say what you have noticed: "I partitioned by ad, and the popular ad breaks that. Let me change the key, and here is what it costs." Defending the first choice is harder to recover from. And some questions will simply find the edge of what you know. Chapter 1 quoted an interviewer who gets suspicious when a candidate never says "I don't know". So say it, and then say how you would find out, or what you would assume until you had. "I don't know how that product handles a lost node. If it can lose the last second of writes, I'd keep the orders in Postgres" moves the design forward, and a confident guess can sink the ten minutes that follow it.

## The Clock Starts Again

We began with a redirect that one database and a CDN could serve. We refused requests, sold a seat once, and charged a card that would not say whether it had been charged. We let a stalled worker come back without doing harm. After that came volume: posts copied to a million timelines, copies of a key that disagreed, ten million open connections, bytes that never touched our servers. In the last two designs the halves met, in a driver who may be in two places on the map but only on one trip, and in a count that changes twice before it is allowed on an invoice.

Through all of it the method stayed small. Ask what must be true, and put a number on it. Draw the least that makes it true. Find the first thing that breaks, before the interviewer does, and say what you would do and what it would cost. That works on a whiteboard, and it works just as well on Monday, in a design review where nobody is grading you.

Somewhere there is a prompt that neither of us has seen. When you hear it, you have five minutes to ask what it really requires. Start with those.
