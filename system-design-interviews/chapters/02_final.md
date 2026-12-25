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

**Sharding** splits the rows among several primaries by a key, such as the account. Each shard then takes its own part of the writes and the data. What you lose is everything that used to be easy across keys: joins, unique constraints, transactions. [Notion](https://www.notion.com/blog/sharding-postgres-at-notion) sharded in 2021 into 480 logical shards on 32 physical databases, 15 on each, so that growing later means moving whole logical shards and not rehashing rows. [Figma](https://www.figma.com/blog/how-figmas-databases-team-lived-to-tell-the-scale/) went the same way and chose not to support atomic transactions across shards, leaving product code to handle the failures. Both are Postgres shops that stayed Postgres shops. In an interview, the shard key matters more than the word "shard". Say which key you would use, which queries it keeps on one machine, and which one it breaks.

## Refuse or Answer

Once data has more than one copy, the network between the copies can fail, and a request will arrive on the wrong side of the break. The server has two choices. It can refuse, because it can't check with the others. Or it can answer from what it has and accept that the answer may be wrong. That choice is what the CAP theorem is about. Gilbert and Lynch proved in 2002, and [reviewed a decade later](https://groups.csail.mit.edu/tds/papers/Gilbert/Brewer2.pdf), that during a partition no system can both answer every request and behave as though there were a single up-to-date copy.

"Pick two of three" is the popular summary, and Eric Brewer, whose conjecture it was, [later said](https://www.infoq.com/articles/cap-twelve-years-later-how-the-rules-have-changed/) that it "was always misleading". Partitions happen to you; you don't get to decline them. He also notes that they are rare, and that the choice needn't be made once for a whole system. His example is a cash machine that has lost contact with the bank. It can keep dispensing up to a limit and settle the difference later.

So ask it per operation. For a seat purchase during a partition we refuse, since selling a seat twice is worse than an error page. For the list of events we answer, and a slightly stale list hurts nobody. The two sit side by side in the same product. "This is an AP system" is an answer to a question the interviewer should not have asked. "Purchases refuse and browsing answers" is a design.

The rest of the time there is no partition, and there is still a price. Daniel Abadi's [PACELC](https://www.cs.umd.edu/~abadi/papers/abadi-pacelc.pdf) formulation adds the missing half: if there is a partition, choose between availability and consistency; else, choose between latency and consistency. Waiting for a copy in another zone costs about 1 ms per write. Waiting for one across the continent costs 50 ms, every time, on days when nothing is broken. That is usually the real reason a system replicates asynchronously, and it is the reason to give. Chapter 9 applies both questions to a store with three copies of everything.

## Spreading the Work

Every diagram in this book has several copies of each stateless service, and something has to choose among them. A layer-4 load balancer forwards connections without reading the requests inside them. A layer-7 balancer reads each request, so it can route by path, retry, and spread requests individually. The difference shows with long-lived connections. A WebSocket is balanced once, when it opens, and stays put however busy its host becomes. That will matter in Chapter 10.

For choosing a host, sample two at random and take the one with fewer requests in flight. [Mitzenmacher's analysis](https://www.eecs.harvard.edu/~michaelm/postscripts/tpds2001.pdf) of an idealized queueing model shows that the second choice improves the expected time in the system exponentially over purely random placement, while a third adds only a constant factor.

Health checks remove a host after several failures in a row. Keep them shallow. A check that asks "can you answer?" catches a dead process. A check that also queries the database can fail on every host at once when the database is slow, and the balancer may then remove your entire fleet over a problem none of them has. [Amazon's advice](https://aws.amazon.com/builders-library/implementing-health-checks/) is to let the balancer act only on faults local to one server. As a last guard, if every host looks unhealthy, distrust the check and send traffic to all of them. AWS's balancers do this and call it failing open.

## One Question for Any Number

There are about thirty numbers in this chapter, and nobody expects you to recite them. Interviewers accept a rough capacity if you say that it is rough and what it assumes. Eight or ten will stick after you have used them a few times: 86,400 seconds, 5,000 writes, 10,000 reads, a few hundred on one row, 1 ms between zones, 50 ms between regions.

What helps more is a test you can apply while the marker is still in your hand. Whenever you are about to compute something, or have just been given a figure, ask: *if this were ten times larger, what would I draw differently?* If the answer is "nothing", leave it off the board and use the minute elsewhere.
