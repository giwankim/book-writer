# Chapter 6. Payments: When a Timeout Is Not a No

In February 2020 a merchant complained on Hacker News about [duplicate card charges](https://news.ycombinator.com/item?id=22312172). A customer was making a payment of $8,200, and, as the merchant told it, "they must have hit the submit button over and over. 6 times actually, but luckily their bank blocked all but 3 of the payments." One reply was short: "Two words: idempotency keys."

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

5M a day is 57.9 payments a second on average and 580 at peak. Each payment needs two transactions of ours: one to claim it before the processor is called, one to record the outcome afterwards. That makes 1,160 transactions a second at peak, well inside the 5,000 we plan for a Postgres primary. One database is enough by rate, and we get to use its transactions. That's worth a lot here.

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
flowchart LR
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

Why commit the first phase before calling? Because a crash during the call would otherwise roll back the only evidence that a call was made. [An InfoWorld article](https://www.infoworld.com/article/4191741/why-an-idempotency-key-isnt-an-idempotency-guarantee.html) from July 2026, a composite with changed details by its author's own account, puts it this way: "Commit the claim before the provider call goes out. Otherwise, a crash rolls it back and erases the only record that a charge may be in flight." The commit has to survive the loss of the primary too, so it waits for a synchronous standby in another zone.

The number to watch is the age of the oldest `unknown` attempt, counting any still `started` after its lease, with an alert at 10 minutes. It guards N3: an attempt that stays unknown that long means the recovery path has stopped working, however healthy the request path looks. A second alert fires when the count of unbalanced ledger transactions is above zero.

## Deep Dive: The Life of an Idempotency Key

This is N1, seen from the client's side. Go back to the customer with six clicks. The key has to be created when the payment form is rendered, or when the order is formed, and sent with every submission of that form. If the browser code makes a new UUID inside the click handler, each click is a new intent as far as we can tell. The server can't repair that, except through `merchant_reference`: six payments for one order collide on the unique constraint, whatever their keys say.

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

What may the second server do with a key it has taken over? It must not start from the beginning. The row says `claims` = 2, so somebody got at least as far as committing the claim, and there may be a charge out there. It finds the attempt in state `started` and resolves it, as the next section describes. And if the first server was only paused, or is still waiting for the processor, it will come back and try to write an outcome. Its last statement says `AND claims = 1`, which now matches nothing, so it rolls back, even if its answer was a success. Nothing is lost: the new owner sends the same processor key, gets the same answer, and records it with `claims = 2`. As with `hold_id` in Chapter 5, the check is on whose claim it is, and the clock only decides when it may be taken.

That leaves the question of which answers to store. We replay definite outcomes, success and decline. If the request failed before any external call, because of a validation error or a database hiccup, we delete the key, with any payment and attempt rows created under it, and let the client try again. The delete says `AND claims = 1` too, because after a takeover nobody can be sure that nothing went out. Stripe's v1 API chose differently: "Retries with the same key return the saved response, [including 500 errors](https://docs.stripe.com/api/idempotent_requests)." Their rule is simple and safe, since a client can never cause a second execution with the same key, but a caller who got a 500 has to work out what happened and then use a new key. Ours is friendlier to callers and puts a burden on us, because we have to be sure that nothing went out before we release a key. The InfoWorld article goes further and stores only successes, because one of its later bugs was a soft decline, the kind that might succeed on another day, replayed from the cache. We keep declines, and give the customer a separate endpoint for a new attempt with a new key.

We drop completed keys after 24 hours. A retry that arrives after a week finds no key and still collides on `merchant_reference`, and we answer 409 with the existing `payment_id`.

## Deep Dive: Three Endings

This is N1 and N3 together. Look at what the server knows when the read timeout fires after 5 seconds. The request may have been lost on the way. It may have arrived and be waiting in the processor's queue. It may have been charged, with only the response lost. From our side the three look identical, and in one of them the customer has paid.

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
Figure 2. Silence is a state of its own, and only an answer from the processor ends it.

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

There is a deadline hidden here. The processor doesn't keep its keys forever either; Stripe removes them after at least 24 hours. Repeating a charge after that is a new charge, so nobody repeats an attempt older than 23 hours; reconciliation settles it. Alerting at 10 minutes leaves room to fix the worker long before the safe question turns into a dangerous one.

Walk through the crash points, because an interviewer will. If we die before the first commit, nothing happened, and the client's retry starts clean. If we die after that commit and before the call, the attempt says `started`, and repeating the charge does it for the first time. If we die after the call, the row still says `started`, and repeating returns the result we never saw. The last two cases look the same from the database, and they need the same action, so we never have to find out which one it was.

## Deep Dive: One Transaction for the Money and the Message

This is N2, and the last step of N3. The processor said yes. Now several things must become true, and a crash between any two of them would be a lie: a success without a ledger entry, or a ledger entry nobody hears about. All of them are rows in one database, so we write them in one transaction. The amount is $100.00, our fee is 2.9%, and the merchant is number 77:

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

The relay has a trap of its own. `outbox_id` is an increasing number, so it's tempting to remember the last one published and ask for anything greater. Numbers are handed out when a row is *inserted*, and rows become visible when their transaction *commits*. Transaction A takes 500 and is still working. Transaction B takes 501 and commits. The relay sees 501, publishes it, and remembers 501. Then A commits. Event 500 is now behind the bookmark, and it's never sent. An order somewhere stays in `pending_payment` with the customer's money taken. So the relay asks for rows where `published_at` is null, publishes, and then sets it. If it crashes between those two steps, the event goes out twice, which is why every consumer in this book has to tolerate repeats.

Two events for the *same* payment do keep their order, because both transactions lock the `payments` row before they insert into the outbox. The second has to wait for the first to commit.

Twilio's incident of July 2013 shows what the ledger is worth when the rest goes wrong. After a network partition, the Redis primary that held customers' balances was overloaded, restarted with a wrong configuration, and came up read-only with the balances gone. The auto-recharge code saw zero and charged the card to top it up. In the words of the [post-mortem](https://www.twilio.com/en-us/blog/company/communications/billing-incident-post-mortem-breakdown-analysis-and-root-cause-html), "the billing system charged customer credit cards to increase account balances without being able to update the balances themselves." The balance stayed at zero, so it charged again. About 1.4% of customers were affected.

They restored the balances from an independent double-entry store. Two habits follow. A cache may show a balance, but it may not be the only place that knows it. And code that moves money has to treat "I can't record this" as a reason to stop. Our first phase does that by construction: if the claim can't be committed, no call goes out.

## Deep Dive: Asking the Processor What Really Happened

This is N4. Everything so far makes our records consistent with each other, and they could all be wrong together. A processor may charge a card and give us a decline because of its own bug. Somebody may issue a refund by hand in the processor's dashboard. We may restore a backup and lose an hour. No constraint in our database sees any of that.

Once a day the processor produces a settlement file listing what it moved, with its reference and ours. The reconciler joins it with our attempts and refunds. Three kinds of difference come out:

| Difference | Likely cause | What we do |
|---|---|---|
| They have it, we say `unknown` or nothing | lost response, restored backup, manual action | record the outcome, or refund if the order is closed |
| We say `succeeded`, they don't have it | bug on either side, or the wrong day's file | hold the merchant's payout, ask |
| Both have it, amounts or fees differ | fee change, rounding | post a correcting ledger transaction |

"The wrong day's file" is the cause that will flood you with false alarms in the first week. A payment at 23:59:58 by our clock can be 00:00:03 by theirs, and then it's in tomorrow's file. Decide the day by the processor's timestamp, which we store with the outcome, and the same payment stops changing sides at midnight.

For each matched payment we post the settlement: `cash` +10,000 and `processor_receivable` −10,000. The receivable we opened at charge time goes back to zero. That gives a check of an entirely different kind, because it needs no file comparison. Any charge whose receivable is still open well past its settlement date is money we believe in and haven't received. Stripe builds its own ledger around this, with [clearing accounts that must return to zero](https://stripe.dev/blog/ledger-stripe-system-for-tracking-and-validating-money-movement), and reported in 2024 that 99.99% of its dollar volume is ingested and verified within four days. (Our example leaves out the processor's own fee, which would add one more entry.)

Corrections are always new transactions. The temptation to fix a wrong row with an `UPDATE` is strongest at two in the morning, and an auditor will ask about it a year later. Small, well-understood classes of difference can be repaired automatically. The rest go to a person, with both records side by side. N3 promised that *crashes* need no person; it said nothing about surprises.

## Mid-Level and Senior Answers

This division is our judgment. As far as we could find, no employer publishes how it scores a payment design.

A mid-level answer uses an idempotency key with a unique constraint, keeps the processor call out of the transaction, and has separate tables for payments and ledger entries. It knows that a retry must reuse the key. It may treat a timeout as a failure at first, and correct itself when asked, "And if the money was taken?"

A senior answer gets to `unknown` unprompted and can explain why "not found" doesn't settle it. It names the boundary of each guarantee: exactly-once *effect* in our database, at-least-once for events, and a dependence on the processor's key in between. It commits the claim first and gives the reason. It mentions reconciliation as part of the design, because it expects to be wrong in ways it hasn't thought of. And it doesn't try to make the ledger a separate service on day one, since that would replace the one transaction holding all this together with a distributed one.

Both answers improve with the same habit, and it works far beyond payments. For any call that leaves your system, stop at the line just before it and ask: if we die here, what will the row say? Then stop at the line just after, and ask again. If the two rows look the same, is the next action safe in both cases?
