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
flowchart LR
  C[Client] --> A[Job API]
  A --> D[(Jobs Postgres)]
  S[Cron planner] --> D
  W[Workers] --> D
  R[Reaper] --> D
  W --> E{{Email provider}}
```
Figure 1. Every component meets in the jobs table, and no other component holds a job's state.

The API inserts a row in state `ready` and answers 201 after the commit has reached a synchronous standby. N2 starts there: a job acknowledged from memory, or from a primary whose last second can vanish in a failover, is a job we may lose.

Each worker asks once a second, with some jitter, for jobs that are due, and takes as many as it has free slots. A claimed job becomes `running` and carries a *lease*, a claim limited to 30 seconds. While the job runs, the worker renews the lease every 10 seconds in one statement for all its jobs, so two renewals can fail before the lease is gone. When the job is done, the worker marks it `succeeded`. The reaper looks for expired leases and puts those jobs back. The cron planner turns schedules into ordinary jobs.

Watch how long the oldest due job in state `ready` has been waiting, and alert when that is over 5 seconds for a minute. It guards N1. Queue length is the number people usually reach for, and it says little: 10,000 waiting jobs may be four seconds of work or a disaster, and the age tells you which.

## Deep Dive: A Table as a Queue

This is N1. The claim is Chapter 5's standing section again: any due job will do, so workers skip the rows that others have locked.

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

A worker holds a connection only for the claim and for the completion, never while a job runs. That matters more than most of the tuning people try first. A [test from October 2026](https://garbagecollected.io/posts/postgres-task-queue-where-it-breaks/), a single run limited to one CPU, had such a queue peak at about 375 jobs a second with 64 workers. At 128 workers it had fallen to 208 (29 of them couldn't connect), and putting those same 128 workers behind 20 pooled connections gave 652. Fewer connections did more work.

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

What the lease can't do is inform A. Worker A was frozen, by a long garbage collection or a paused virtual machine. When it wakes, its next instruction runs as if no time had passed. Suppose A is careful and checks the clock before it writes. It reads 09:00:29, decides that its lease is good for another second, and freezes *there*. A check made by the worker is always a check in the past. A shorter lease makes this more likely, and a longer one delays recovery for every real crash. No lease length makes the problem go away.

The way out is to let the thing being written to do the checking. Every claim adds one to `lease_token`, and completing a job requires the number you were given:

```sql
UPDATE jobs SET state = 'succeeded', lease_until = NULL
WHERE job_id = 1 AND lease_token = 1 AND state = 'running'
RETURNING job_id;
```

When we ran the sequence, completing with token 1 after the second claim returned no row, and with token 2 it returned one. Worker A learns that it lost, throws its result away, and asks for more work. Renewals carry the same condition, so a worker whose renewal matches no row knows that it should stop.

Notice what the statement doesn't mention: `lease_until`. If A comes back at 09:00:30.5, late but before the reaper, its token is still current and its result counts. This is the rule from Chapter 5, where the late payment won because nobody had claimed the seats. The clock says when a claim may be taken away, and the claim's identity says whether it has been. (Once the reaper has put the job back to `ready`, A's completion fails even if B hasn't claimed it yet. We lose a finished run, and nothing worse.)

Martin Kleppmann called this number a [fencing token](https://martin.kleppmann.com/2016/02/08/how-to-do-distributed-locking.html) in 2016. Google's Chubby had the same thing in 2006 under the name of sequencer, with the instruction that the recipient of a request "is expected to test whether the sequencer is still valid" and refuse the request if it isn't.

It would be comfortable to call this a problem for people who write their own schedulers. On October 19, 2025, it took down DynamoDB in Amazon's us-east-1 region. According to [Amazon's report](https://aws.amazon.com/message/101925/), two redundant processes were applying DNS plans. One of them checked that its plan was newer than the current one, and was then held up for an unusually long time. When it finally wrote, an old plan replaced a new one. The report's explanation: "The check that was made at the start of the plan application process, which ensures that the plan is newer than the previously applied plan, was stale by this time". The other process's cleanup then deleted the old plan, and with it every IP address of the regional endpoint. The first process's check was correct, and it was made too early. Comparing the version in the same step as the write is what our `WHERE` clause does.

Interviewers like to ask about Redlock at this point, the Redis algorithm for locks across several nodes. Kleppmann argued that it is unsafe where correctness depends on it, for the reason in Figure 2. Salvatore Sanfilippo, who wrote Redis, [defended it](http://antirez.com/news/101). You don't have to settle that. The Redis documentation now says of its own lock pattern, ["You should implement fencing tokens,"](https://redis.io/docs/latest/develop/clients/patterns/distributed-locks/) and once the database checks a token, the lock is only saving duplicate effort. We have the token, so we leave the lock out.

Now the part that candidates tend to skip. The token protects *our row*. It does nothing for the reminder email. Return to Figure 2 and suppose that A froze just before calling the email provider. On waking it sends the email, tries to complete, and gets no rows. B has sent it too. The database is perfectly consistent, and the customer has two reminders. Checking the token before sending only narrows the gap, since A can freeze between the check and the call.

So the effect needs its own protection at the place where it happens. We send `job_id` as the idempotency key to the provider, which is the same for A, for B, and for every retry. It's the arrangement we had with the card processor in Chapter 6. If a provider doesn't support keys, ask it whether the message has already gone out, knowing that this check has the "not yet" weakness we saw there. If it can't answer either, decide what a duplicate costs. Two reminder emails cost an apology. Two bank transfers are a reason to pick another provider.

## Deep Dive: The Job That Kills Its Worker

This is N4, and also N2, because "set aside" must never mean "lost". The reaper is one more statement:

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

This is N1 and N2 for recurring jobs, whose hardest property is that people like round numbers. A schedule is a row with a cron expression and a `next_run_at`. Every second the planner picks the schedules that are due, and for each one, in a single transaction, inserts an ordinary job and moves `next_run_at` to the next occurrence. A crash in the middle undoes both. If two planners run during a deployment, the unique constraint on `(schedule_id, scheduled_for)` lets one of them win. So the planner needs no leader election.

The herd comes next. Our peak factor of 10 assumed that work spreads over the seconds around the hour. In cron syntax, "once a day" is most easily written as midnight, and ten thousand tenants who don't care about the time will all have written it. Google's [distributed cron](https://sre.google/sre-book/distributed-periodic-scheduling/) lets users put a `?` in a field, meaning that any value will do, and one is picked by hashing, so that such jobs spread evenly and each still runs at the same time every day. Offer that, and make it the default in your user interface. Don't move jobs silently. Somebody's midnight is the end of an accounting day.

What about the runs we missed? Say the planner was down from 02:00 to 05:30, and a schedule runs every hour on the hour. Occurrences at 02:00, 03:00, 04:00, and 05:00 have passed. (Being a second or two late doesn't count as missed.) Running all four at once is almost never wanted, and after a long outage it's a herd of our own making. The schedule's `misfire` setting chooses between two answers: `run_once` creates one job, for the most recent occurrence, and `skip` waits for 06:00.

Which should be the default? Google's SRE book takes a side: "In general, we favor skipping launches rather than risking double launches, as much as the infrastructure allows." Its argument is that recovering from a skipped launch is easier. Dropbox went the other way and promises at-least-once, so its users write jobs that can stand being repeated. The two are answering for different jobs. A cache refresh can be skipped, because another comes along soon. A monthly invoice run that nobody noticed was missing is worse than one that ran twice against idempotent invoices. We default to `run_once`, because N2 says accepted work isn't lost and every job has a `job_id` to protect its effect. A tenant whose effect can't be protected should choose `skip`.

One last trap is hidden in `time_zone`. "Every day at 02:30" in New York doesn't exist on one night in spring, and 01:30 happens twice on one night in autumn. Compute the next occurrence in the schedule's own time zone, store `scheduled_for` in UTC, and pick a rule for the odd nights. Ours is that a missing time runs at the first valid moment after it, and a repeated time runs once, at the first of the two.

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
| Job lease (Chapter 7) | `lease_until` has passed | `lease_token` is still my number |

If the last column is empty, or contains a time, you have found the worker that will come back.
