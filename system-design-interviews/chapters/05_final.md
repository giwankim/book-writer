# Chapter 5. Ticket Booking: One Seat, Many Buyers

At 10:00:00 the sale opens. Two people have the seat map of the same arena on screen, and both of them want A-14, front row, center aisle. They press the button within the same few milliseconds. Two requests arrive at two different servers, and each server asks the database whether A-14 is free. It is free, so both servers are told yes.

What happens next is the whole chapter. If both servers write "sold", two people will meet at A-14 on the night of the show, and the venue will have to sort out what the database could not. If the servers are too careful, everyone waits in line behind one lock while the clock runs, and the sale that should take ten minutes takes an hour.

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

Now turn it around and ask how many people we *need* inside. One visitor in three buys, so 16.7 orders a second needs 50 visitors a second. With three attempts each, that is 150 hold attempts a second. By Little's Law, 50 arrivals a second staying 300 seconds means 15,000 people inside at once. If each of them polls the seat map every 5 seconds, that is 3,000 reads a second, small enough for a cache in front of one database.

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
flowchart LR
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

One detail about that primary matters for N1. If it dies and we promote a replica that is a second behind, the last second of sold seats becomes available again. So commits wait for a synchronous standby in another zone, which costs about a millisecond each at Chapter 2's numbers.

To know whether N1 is holding, don't watch latency. Run an audit query every few minutes that counts sold seats without exactly one matching confirmed order, and confirmed orders with fewer seats than their hold asked for. The alert threshold is anything above zero, and it wakes somebody up, because each hit is a person who will arrive at an occupied seat or a customer who paid for nothing.

## Deep Dive: Holding A-14

This is N1. Start with the code most of us would write first: read the seat, check it in the application, write it back.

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

That one row is a trap. Ben asked for two seats together, and he got one of them. The statement succeeded as far as SQL is concerned, so the application has to compare the number of rows returned with the number of seats requested. Fewer means roll back, which also removes the hold row inserted a moment earlier, and answer 409 `seat_unavailable`. All of the seats or none of them is a rule you enforce with a count.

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

Shopify describes the same move in a [2026 post on inventory reservations](https://shopify.engineering/scaling-inventory-reservations): "Instead of one row per item with a quantity column, we use one row per sellable unit." They run MySQL, and they came from Redis counters, which handled the concurrency well. What Redis couldn't give them was one atomic step covering both the reservation and the permanent record of the sale. They also found that their real ceiling was how long each connection was held, and not CPU. That fits the table above.

With the waiting room in front, this section sees at most 150 attempts a second, so a counter with very short transactions might survive. I would still use rows, for a reason that has nothing to do with speed. A counter can't say *whose* two places were taken. When a hold expires, some process must add 2 back, exactly once, even if that process crashes halfway. With rows, the expired places are simply claimable by the next buyer. The price is storage and index entries for every place, plus a query that must walk past the sold ones as the section fills. An index covering only unsold places keeps that walk short.

`SKIP LOCKED` has an edge you should mention before the interviewer does. Near the end, a buyer may get fewer than two rows because the last places are locked by someone whose transaction is about to roll back. "Fewer rows than I asked for" therefore means "nothing I can take right now", which is weaker than "sold out". Roll back, try once more after a few milliseconds, and say "sold out" only when a plain read shows no place that is available or held. And use it only where places are interchangeable. For a buyer who wants A-14, skipping A-14 is no help.

## Deep Dive: The Payment That Arrives Late

This is N1 again, with N4 pulling in the other direction. Holds must expire, or abandoned carts would lock up the arena. Payments take as long as they take. Sooner or later somebody's payment succeeds after their hold has run out.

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

This does stretch the sale. A hold taken in the last minute and then abandoned comes back ten minutes later, so a ten-minute on-sale has a tail that can run past twenty. Shorter holds trim the tail and annoy people looking for their card. Ten minutes was our proposal, and it is a fair thing to offer the interviewer as a dial.

## Deep Dive: The Door

This is N3, and here we stop improving the database. Two designs can face a million people. In the first, everybody may try, and we make the hold path as fast as money can buy. In the second, we let in only as many people as could possibly be served.

Take the first seriously for a moment. Suppose sharding and tuning got us to 100,000 hold attempts a second. The arena still has 20,000 seats. Almost every one of those attempts is refused, and a refused buyer presses the button again. We've paid for a machine that says no very quickly, to people who have been given a reason to come back at once. And the front row is still a handful of rows, each limited to a few hundred updates a second, on whichever shard it landed.

The door does less work and gives a better answer. We admit 50 people a second and tell the rest where they stand. The million keep polling, though, and at one poll every 10 seconds that is 100,000 requests a second. It has to be cheap, which means that no poll may touch a database.

So let the ticket itself carry what is needed. When Ana joins, the edge computes a keyed hash of her user ID and the event ID and treats it as a number between 0 and 1. That is her place in the draw. Joining twice gives the same number, so refreshing the page gains nothing, and there is no row to store. A single value per event, "now admitting draws below 0.012", is published to every edge location once a second. Answering a poll means comparing two numbers. When the threshold passes hers, the edge signs an admission token.

A draw also settles a question of fairness that first come, first served gets wrong. If the order is arrival order, the winners are whoever has the shortest network path to us, and scripts. Everyone who was in the room before 10:00:00 goes into one draw; people who arrive later go into later groups behind it, and the signed ticket says which group. The order between two people is a matter of luck, and I think that is easier to defend than a race measured in milliseconds.

The threshold is moved by a small controller, and the rate can't simply be fixed at 50. Some people whose number comes up have gone home, so count admission tokens *used*, and advance faster when too few appear. In the other direction, watch how many people are inside. Suppose each visit takes ten minutes because the payment provider is slow. At 50 arrivals a second we'd have 30,000 people inside instead of 15,000, all polling the seat map, with holds expiring under them. Cap the number inside as well as the rate. When checkout slows down, the door slows with it.

Many edge locations sharing one budget will disagree for a second or so. Cloudflare describes this in its post on [building a waiting room](https://blog.cloudflare.com/building-waiting-room-on-workers-and-durable-objects/) in 2021: a global budget of slots is divided among data centers according to their recent traffic, which limits how far late information can overshoot. We can accept some overshoot, because the door protects capacity, and correctness is still guarded by the conditional update behind it. If 70 people get in during one second instead of 50, the database sees 210 attempts and doesn't mind.

What the door costs is honesty toward the people outside. Out of a million, 30,000 will be admitted in ten minutes, and 97% will not. The page should say so as soon as the numbers do, instead of showing a spinner until the last seat is gone.

## Mid-Level and Senior Answers

No employer we know of publishes a rubric for this question, so the split below is our own judgment.

A good mid-level answer finds the race on A-14 without help and fixes it with a condition in the write or with a row lock. It gives holds an expiry, keeps the payment out of the transaction, and draws a clear path from hold to confirmed order. When the interviewer asks what happens at a million users, it reaches for a queue in front, perhaps without sizing it.

A senior answer tends to do the arithmetic first and so arrives at the door on its own: 16.7 orders a second is small, 100,000 attempts a second is absurd, and the difference is people who can't be served. It separates numbered seats from standing places, because one needs a refusal and the other needs `SKIP LOCKED`. It brings up the late payment before being asked, and can say why the check uses `hold_id` and leaves the clock out. It notices the second delivery of the payment event.

Both can recover from a wrong turn. If you've proposed a Redis lock and the interviewer asks what happens when it expires, you don't have to defend it. "Then two servers think they own the seat, so the database has to decide anyway. Let me move the condition there and drop the lock." That is a better two minutes than never having made the mistake.

At 10:10 the arena is nearly sold, one buyer has A-14, and the other 970,000 people have seen a number that moved slowly, and then a page that told them the truth.
