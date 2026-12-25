# Chapter 13. Click Aggregation: Counting What Arrives Late

How many clicks did ad 71 get in the minute that began at 12:04?

Ask at 12:07 and the system has one answer. Ask at 12:15 and it has a slightly larger one. Ask the next morning and there is a third, which is the one the advertiser will be charged for. All three come from the same correct system, and nobody clicked on 12:04 after 12:04 was over.

Counting looks like the easiest job in this book. A click arrives, a number goes up. Then a click server loses its network for three minutes and delivers its clicks late. A worker crashes and reads the last minute's input again. One ad runs during a football final and takes a fifth of the world's clicks for itself. Each of these changes the number, and here the number becomes an invoice. We have to decide which answer to give at which moment, and how to say honestly how final it is.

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

The click rate is borrowed from a design exercise in [Google's SRE Workbook](https://sre.google/workbook/non-abstract-design/), where it is hypothetical too.

| Assumption | Value |
|---|---|
| Clicks | 10,000/s average, peak factor 3 |
| Event size | 500 bytes |
| Distinct ads clicked per minute | 200,000 |
| Largest ad | 20% of clicks at peak |

That is 864 million clicks a day and 30,000/s at peak. One Postgres primary, inserting one row per click, takes about 5,000/s from Chapter 2, half of our average. Below that, I would insert each click with a unique key on the impression and count with a query, and most of this chapter would be unnecessary.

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

The token is created when the ad is shown. It is signed, carries `impression_id` and `ad_id`, and is valid for one hour. A click with a forged token gets no redirect, and one with an expired token is redirected without being counted. The redirect is a 302 marked `no-store`. In Chapter 3 we wanted caches to answer for us, and here an answer from a cache is a click we never see.

`event_time` is the moment our click server receives the request. The browser's clock would be closer to the truth on a good day, but a wrong one is off by hours, and somebody could set it on purpose.

## High-Level Design

```mermaid
flowchart LR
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

The click server checks the token, appends an event to the Kafka topic `clicks`, and sends the 302. It waits for the broker's acknowledgement up to 100 ms. Without one, it writes the event to a file on its own disk, redirects the user anyway, and sends the file when Kafka is reachable again. The person who clicked should not wait for our bookkeeping. Remember that file, because it is where late events come from. If the disk dies first, its clicks are lost and we charge too little. I would admit that gap in N2.

The stream job reads the topic, drops repeats, counts per ad and minute, and writes rows. In parallel, every event is copied to object storage. At 06:00 UTC a batch job reads the previous day's raw events, counts them again without any hurry, and writes the final rows. Bills are computed from finalized rows only.

The difference between the two paths is also our metric. Before the batch overwrites a day, it saves the streamed total, and we alert when that differs from the finalized total by more than 0.1%. The bill is still right, but a gap of that size means the stream is dropping or repeating clicks in a way its designers did not plan for, and N2 is the requirement it warns about.

## Deep Dive: When Is 12:04 Over?

This is N1. The simplest job counts whatever arrives between 12:04 and 12:05 on its own clock. It never waits, and it is wrong whenever it falls behind. If the job stops for ten minutes and then catches up, ten minutes of clicks land in one enormous minute, and the chart shows a spike that never happened.

So the window has to follow the event's own time. We use tumbling windows of one minute: fixed, side by side, each event in exactly one. A click stamped 12:04:37 belongs to 12:04 whenever it is read, and rereading the log puts it there again. This solves the spike and creates a question that the simple job never had. If 12:04 clicks can arrive at any time, when do we publish 12:04?

The mechanism is a watermark, a running claim about how far event time has progressed. Apache Flink's documentation puts it this way: "[A Watermark(t) declares that event time has reached time t in that stream](https://nightlies.apache.org/flink/flink-docs-stable/docs/concepts/time/)." Ours is the largest event time seen so far minus 10 seconds. When an event stamped 12:05:10 comes by, the watermark reaches 12:05:00, and the job emits 12:04 for every ad. For ad 71 it emits 1,840.

The 10 seconds are a guess about how disordered our input is. Google's paper on the Dataflow model gives the advice that matters: "[Never rely on any notion of completeness](https://www.vldb.org/pvldb/vol8/p1792-Akidau.pdf)." A watermark can be wrong, so there has to be a plan for what it missed. By default Flink [drops elements](https://nightlies.apache.org/flink/flink-docs-stable/docs/dev/datastream/operators/windows/) that arrive after their window has fired, and a design that says "we use watermarks" and stops there is losing clicks quietly.

Our plan has three tiers:

| The click arrives | What we do | Ad 71 |
|---|---|---|
| Before the watermark passes 12:05:00 | count it in the first result, revision 0 | 1,840 |
| Within the next 5 minutes of event time | emit a corrected total, revision 1, 2, ... | 1,852 |
| Later than that | set it aside; the daily batch counts it | 1,853 |

The twelve extra clicks came from a click server that lost Kafka for three minutes. The last one came from a server that died a few minutes later, with the click in a file on its disk, and was repaired that evening. Corrections are collected and sent once per checkpoint, which is why twelve clicks make one revision and not twelve.

Why five minutes? While a window can still change, the job keeps its counts in memory. A longer allowance costs state and catches fewer and fewer clicks. One engineer on Hacker News [described waiting 30 minutes](https://news.ycombinator.com/item?id=25871743) because by then 95% of the important data had arrived. Such a number comes from measuring your own delays, and it will differ for yours.

Now check N1. A click at 12:04:00 waits 60 seconds for its window to end, 10 for the watermark, and up to 60 for the next checkpoint, for reasons we'll see in a moment. That adds up to 130 seconds, inside the 3 minutes, with 50 to spare for completing the checkpoint, the write, and the query. After a crash, N1 can be missed until the job catches up.

### Two ways a watermark misbehaves

A job reading many partitions can only be as far along as the slowest of them, so its watermark is the minimum over its inputs. If one partition stops delivering, the minimum stops, and no window closes for any ad. Late data was handled with care, and missing data freezes the dashboard. Decide in advance how long a silent partition may hold everybody back. After 30 seconds without data we mark it idle and go on without it, and its events count as late when they come. Those 30 seconds still fit in what N1 has left.

The opposite failure comes from one fast clock. Suppose a click server's clock jumps an hour ahead. Its events are spread over all partitions, so every partition now has seen 13:04, every watermark leaps to 13:03:50, and each honest click after that is an hour late and set aside. One bad machine has emptied the dashboard. The job therefore compares `event_time` with the time at which the broker stored the event, and any event claiming to be more than a few seconds from the future is set aside for the batch before it can move the watermark.

## Deep Dive: Counted Once, Despite Crashes

This is N2. Follow one click and list where it can double. The user clicks twice. The browser repeats the request. The click server sends an event, misses the acknowledgement, writes it to disk, and sends it again. The stream job crashes and rereads its input. The job writes a result, crashes before recording that it did, and writes it again.

Kafka's idempotent producer removes only the repeats that the producer library itself creates when it retries. A click server that replays a file after a restart is sending new messages, as far as Kafka can tell. So the first defense is ours, and it is Chapter 6's: a key chosen where the intent begins. The `impression_id` is created when the ad is shown, and every copy of that click carries it.

The stream job remembers the impressions it has seen and drops repeats. We partition the topic by `impression_id`, so all copies of a click reach the same subtask and a local lookup is enough. The memory has to be bounded. At 50 bytes per entry, 24 hours of clicks is 43.2 GB, or 0.9 GB for each of the 48 subtasks. Twenty-four hours is far longer than the token's one hour, because Flink [expires such state by the wall clock](https://nightlies.apache.org/flink/flink-docs-stable/docs/dev/datastream/fault-tolerance/state/) and not by event time. If the job is down for three hours, a one-hour memory would have forgotten a click before reading its repeat, though the two are minutes apart in the log.

Google described the same constraint in [Photon](https://static.googleusercontent.com/media/research.google.com/en//pubs/archive/41318.pdf), a system whose output is used for billing advertisers. "Before writing a joined event to output, each worker verifies whether the event id already exists in the IdRegistry." The registry keeps IDs for a limited number of days, and events older than that are discarded, since nobody can tell any more whether they are duplicates.

### A crash in the middle

Remembering impressions is of no use if a crash erases the memory. Every 60 seconds the job takes a checkpoint: a consistent copy of its state (seen impressions, open windows, revision counters, results waiting to be written) together with the exact position in each partition that this state reflects. After a crash it restores the copy, returns to those positions, and reads forward again. Events are processed twice. Their effect on the state happens once, because the first effect was discarded with the crashed process.

That covers the job's inside. The rows in `click_counts` are outside, and restoring a checkpoint does not take them back.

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

Had the crash come before the write, the restored job would act the same way. The waiting result is in the checkpoint, so it is sent, whether or not it was sent before.

If the write were "add 1,840", the second one would make 3,680 and the advertiser would pay double. We send the total for the window instead, with its revision:

```sql
INSERT INTO click_counts AS c (ad_id, window_start, clicks, revision, finalized)
VALUES (71, '2026-12-01 12:04:00+00', 1840, 0, false)
ON CONFLICT (ad_id, window_start) DO UPDATE
  SET clicks = EXCLUDED.clicks, revision = EXCLUDED.revision, finalized = EXCLUDED.finalized
  WHERE NOT c.finalized AND EXCLUDED.revision >= c.revision;
```

We ran the whole story against PostgreSQL 18, which shows the semantics even if your analytics store spells them differently. The replay leaves 1,840. Revision 1 raises it to 1,852. A replayed revision 0 after that changes no row, so an old result cannot replace a newer one. The batch writes 1,853 with `finalized` set and revision 1000, far above the stream's, to pass the same condition. From then on every write from the stream is refused, whatever its revision.

Notice in the figure that the row is written after the checkpoint that contains it. Writing immediately would make the dashboard up to a minute fresher, and it hides a bug. Revisions number the late results in the order the job produced them. Suppose the job corrects 12:04 as soon as late clicks arrive. It writes revision 1 with 1,845 and revision 2 with 1,849, and crashes before a checkpoint. On the second reading, all twelve late clicks happen to be there when the correction fires, so it produces a single one: revision 1 with 1,852. The table already holds revision 2 and refuses it. The count stays at 1,849 until the batch runs. If a result leaves the job only once a completed checkpoint has recorded it, no revision the outside world has seen can be produced differently after a restart. That is what the 60 seconds in our freshness sum pay for.

So where does "exactly once" hold? From the `clicks` log to the rows in `click_counts`. Before the log, the `impression_id` does the work, and after the rows, whoever reads them is responsible. Uber's [ad pipeline](https://www.uber.com/blog/real-time-exactly-once-ad-event-processing/), described in 2021, runs with exactly-once processing switched on in both Flink and Kafka and still attaches a unique ID to every record: "The identifiers are used for idempotency and deduplication purposes in the downstream consumers." They had set the boundary and knew something lay beyond it.

### Closing the day

The batch counts by the same rule, one click per impression, over a full day of raw events. Six hours after midnight nearly every stray file has arrived. A click that turns up later still is kept with the raw events and has to be billed as an adjustment. Midnight needs care. A click at 23:50 and a repeat at 00:20 belong to different days, so each day's run would count one. The batch therefore also reads the last hour of the previous day, to know which impressions were already counted. One hour is enough because the token expires after one.

For N4, a bug found in week six can be corrected by running the batch again over the raw files. The statement above would refuse the result, since the rows are finalized, and it should. Changing a number somebody has paid for is a deliberate act. A separate procedure writes the corrected count and hands the difference to billing as an adjustment. Chapter 6 treats its ledger the same way.

There is a cost to having two paths. The rule for a valid click exists twice and will drift apart if two teams maintain it, so both jobs should call one shared function.

## Deep Dive: The Ad With a Fifth of the Traffic

This is N3. The first design most people draw partitions the log by `ad_id`. It looks natural: all clicks of an ad arrive in one place, and one subtask holds the full count.

Put the peak through it. Thirty thousand clicks a second over 48 partitions would be 625/s each. But the ad from the football final has 6,000/s by itself, and all of it goes to one partition. The other 24,000 spread evenly, 500 to each. One subtask gets 6,500/s and the others 500, a factor of 13.

More partitions do not help, since one key still has one partition. The harm also spreads beyond that ad. Once the overloaded subtask falls behind, it is the slowest input, the watermark is a minimum, and everybody's 12:04 waits for one advertiser's success.

Partitioning by `impression_id` gives each partition 625/s whatever is popular. The price is that an ad's clicks are now scattered over all 48 subtasks, and somebody has to put them together. We count in two stages. Each subtask keeps a partial count per ad and minute for the clicks it sees. When the watermark passes the end of the minute, it sends its partial counts on, now keyed by `ad_id`, and a second stage adds them up. For late clicks a subtask sends only the difference, or the second stage would add the earlier ones again.

Look at what the second stage receives. The hot ad has 360,000 clicks in a peak minute, and they arrive as at most 48 partial counts. An ad with two clicks sends one or two, so small ads gain nothing from the first stage, but they were never the problem. The work per ad is capped at 48 additions per minute.

A common alternative is to keep `ad_id` and append a random suffix to hot keys, so that `71#0` to `71#15` go to different partitions. It balances the load. But two copies of one click can draw different suffixes, land in different places, and both be counted. Hashing the impression spreads the load and keeps the copies together, so N2 and N3 are served by the same choice.

## Deep Dive: Top Ten, Exactly

This is N1 again, for the other dashboard. "Top-K" makes many candidates reach at once for a Count-Min sketch, a small table of counters that estimates how often each key occurred. It is a lovely structure. Compute first whether you need it.

Exact counting means one entry per ad. With 200,000 ads in a minute at 16 bytes each, that is 3.2 MB. A Count-Min sketch with an error of 0.1% and 1% chance of exceeding it needs 13,595 counters, or 54 KB. We would be giving up exactness to save three megabytes. Our second stage has the exact counts already.

Getting the top 10 out of them has one trap. In the second stage each ad lives in one subtask with its full total, so every subtask can report its own top 10, and the best 10 of those 480 are the true answer. In the first stage, where an ad is spread out, the same trick fails: an ad that is eleventh in every partition is on nobody's list and may still be first overall. For `window=5m` we add up the five latest minute rows of each ad before ranking.

Sketches earn their place when the keys are too many to hold, for example when counting every combination of ad and web page.

| Question | Structure | How it errs |
|---|---|---|
| How often did x occur? | Count-Min | only too high |
| Which are the top K? | Space-Saving | counts too high |
| How many distinct users? | HyperLogLog | either way |
| Seen this before? | Bloom filter | "maybe" for something new |

Read the error of the first one carefully. The [guarantee](https://dsf.berkeley.edu/cs286/papers/countmin-latin2004.pdf) is relative to the whole stream. In a minute with 600,000 clicks, 0.1% is 600. For an ad with 100,000 clicks nobody would notice, while an ad with 3 clicks could be shown with 603.

HyperLogLog would be my choice if advertisers asked for unique users. The [original paper](https://doi.org/10.46298/dmtcs.3545) reaches a typical accuracy of 2% with a sketch of 1.5 KB, and hourly sketches can be merged into a daily one without counting anybody twice. The plain alternative, adding up hourly unique users, counts a person again for every hour she comes back.

A Bloom filter could sit in front of the deduplication state and save lookups, because its "definitely new" can be trusted. Its "maybe seen" has to be checked against the real state. Dropping a click on the strength of a "maybe" would lose money that is owed to us, and no log would show it.

That gives a simple rule for invoices. A sketch may decide what to show or what to look at more closely. It never supplies a number that anyone pays.

## Mid-Level and Senior Answers

No employer that I know of publishes a rubric for this, so take what follows as my judgment.

A mid-level answer finds the pipeline: a log, a job that counts per minute, a store, a dashboard. It says that events can be repeated and proposes a unique ID. With a prompt from the interviewer, it reaches event time and accepts that some clicks come late. That is a working design, and small flaws in it are recoverable. A candidate who has partitioned by `ad_id` and is asked about a very popular ad can say "then that partition gets most of the work, so let me partition by impression and add a second stage", and has turned the mistake into a deep dive.

A senior answer separates the two readers of the number in the first five minutes, and the rest follows from that. It says what the dashboard shows and what the bill uses. It names the boundary when it says "exactly once". It asks what happens after the watermark is wrong, and it does the subtraction that shows a sketch is not needed. I would also hope to hear one doubt about its own design, perhaps that the batch and the stream may disagree, together with a way to notice.

If time is short, choose the crash. Drawing the write that happens twice, and showing why the row does not mind, takes three minutes and demonstrates more than a tour of stream-processing products.

So, how many clicks did ad 71 get at 12:04? At 12:07 the answer is 1,840, on time and marked as revision 0. At 12:15 it is 1,852, because a server came back with twelve clicks in a file. The next morning it is 1,853, finalized, and that is the number on the invoice.
