# Community Research: System Design Interviews

> Collected 2026-12-25. Everything here is community opinion or self-reported experience and **needs verification** before the book states it as fact.
> Labels: **[OPINION]** view or anecdote. **[EXPERIENCE]** first-person report, unverifiable. **[MEASURED]** numbers with a stated setup, usually one run or one company. **[SURVEY]** respondents' answers.
> Quote status: **V** = checked word for word against the original text (HN API, Stack Exchange API, DEV API, or the page's own HTML). **P** = read through a summarising tool or search result; treat as paraphrase and do not put in quotation marks in the book without reopening the page.
> HN links: `news.ycombinator.com/item?id=...`. "HN handle" means the public username only. Claimed employers and roles are the commenter's own.

## 1. Which designs get asked: evidence and its limits

### 1.1 Best available signal: Hello Interview "Most commonly asked" lists [SURVEY-like, self-reported] V
Read on 2026-12-25 from the public interview guides. Order is the site's.

| Guide (site's level label) | 1 | 2 | 3 | 4 | 5 |
|---|---|---|---|---|---|
| [Meta E4](https://www.hellointerview.com/guides/meta/e4) (Mid-level) | LeetCode | Ticket Booking | Online Game Leaderboard | Ad Click Aggregator | Instagram |
| [Meta E5](https://www.hellointerview.com/guides/meta/e5) (Senior) | LeetCode | Ad Click Aggregator | Online Game Leaderboard | Ticket Booking | Top-K |
| [Meta E6](https://www.hellointerview.com/guides/meta/e6) (Staff) | LeetCode | Ticket Booking | Ad Click Aggregator | Online Game Leaderboard | Chat/Messaging |
| [Amazon L5](https://www.hellointerview.com/guides/amazon/l5) (Mid-level) | Parking Lot | Amazon Lockers | Uber | YouTube | Notification System |
| [Amazon L6](https://www.hellointerview.com/guides/amazon/l6) (Senior) | URL Shortener | Google Docs | Amazon Lockers | Ticket Booking | Ad Server |
| [Google L5](https://www.hellointerview.com/guides/google/l5) (Senior) | Blocking/Denylist | Distributed Cache | Global VM monitoring | Trending Hashtags | Ticket Booking |
| [Google L6](https://www.hellointerview.com/guides/google/l6) (Staff) | Blocking/Denylist | Distributed Cache | Trending Hashtags | Ticket Booking | Server Health Monitoring |
| [OpenAI L5](https://www.hellointerview.com/guides/openai/l5) (Staff) | Online Chess | Payment System | GitHub Actions | Slack | ChatGPT |

Our tally over these 8 lists (derived, not published by the site):
- Ticket booking: 6 of 8, across Meta, Amazon and Google. The strongest single case for a chapter.
- Top-K or trending: 3. Ad click aggregator: 3 (all Meta). Leaderboard: 3 (all Meta; a top-K relative). LeetCode/online judge: 3 (all Meta).
- Chat (Chat/Messaging, Slack): 2. Distributed cache (nearest to a key-value store): 2.
- URL shortener, Uber, YouTube, notifications, payments, Instagram (nearest to news feed): 1 each. GitHub Actions is close to a job scheduler: 1.
- **Not in any of these top fives: rate limiter, news feed by name, web crawler, typeahead, key-value store by name.** This does not show they are rarely asked; the lists stop at five.

Limits: the [questions index](https://www.hellointerview.com/community/questions) says reports are shared by its users and showed 15,050 total reports (P), covering all question types. Per-question counts were not visible. Users self-select, Meta is over-represented in prep culture, levels in one company are not independent samples, and the site sells preparation. The Meta E5 guide has a separate Product Architecture list: LeetCode, Top K Songs Widget for Spotify, Price Drop Tracker, Instagram Auction, Ticket Booking.

### 1.2 Forum reports [EXPERIENCE] P
- Blind, 2024-06-21 on, [Meta E6 question thread](https://www.teamblind.com/post/meta-e6-system-design-interview-questions-qquump5y). The post lists ad click aggregator, news feed, leaderboard, Uber, Twitter search, LeetCode with leaderboard, Ticketmaster, top K, YouTube, Yelp. Replies add Messenger, live comments, proximity service, street view. One replier reports getting Ticketmaster; another asks whether anyone has seen a web crawler.
- Blind, 2023-10-01 on, [E6 retry thread](https://www.teamblind.com/post/what-to-do-different-for-e6-system-design-at-meta-vge10vyj). The poster reports proximity service, memcache, messenger and Ticketmaster, and says Ticketmaster was the round that failed.

### 1.3 What study material treats as canon (supply, not demand) V
Repository contents show what people practise, not what is asked. Stars read 2026-12-25.
- [donnemartin/system-design-primer](https://github.com/donnemartin/system-design-primer), 381,395 stars. Worked solutions: Pastebin/Bit.ly, Twitter timeline and search, web crawler, Mint.com, social graph, key-value store for a search engine, sales rank, scaling on AWS.
- [ashishps1/awesome-system-design-resources](https://github.com/ashishps1/awesome-system-design-resources), 44,091 stars. Lists URL shortener, autocomplete, key-value store (easy); WhatsApp, notification service, job scheduler, rate limiter, payment system (medium); Uber, Dropbox, ticket booking, web crawler (hard).
- [karanpratapsingh/system-design](https://github.com/karanpratapsingh/system-design), 47,560 stars.

### 1.4 What this supports for selection
- Defensible on reports: ticket booking, top-K, ad-click aggregation, chat, payments, ride-hailing, notifications/jobs, URL shortener.
- Defensible on teaching value and canon, **not** on frequency data found here: rate limiter, news feed, crawler, typeahead, key-value store.
- Safe wording: "commonly reported by candidates on one large prep site". Avoid "the most asked questions".

## 2. Recurring pains (chapter-opening material)

### Pattern 1: "Just use Postgres" is right, and fails the interview
- HN `nojvek`, 2024-05-20, [40420521](https://news.ycombinator.com/item?id=40420521) [EXPERIENCE] V: "I failed a system design interview for saying use postgres for the whole solution."
- HN `tyre`, 2026-03-04, [47247677](https://news.ycombinator.com/item?id=47247677) [EXPERIENCE, second-hand: the commenter's cofounder, Stripe acquihire] V: "He got the prompt, asked questions about throughput requirements (etc.), and said, “okay, I’d put it all in Postgres.” He was correct! Postgres could more than handle the load." It continues that he was told he had failed, then "They made him do it again and he passed." Names a real executive in the original; leave the name out.
- HN `vrosas`, 2026-03-04, [47247529](https://news.ycombinator.com/item?id=47247529) [EXPERIENCE] V: "I have 100% failed interviews by giving that answer when their definition of scale was 10,000!!!! req/sec."
- The opposite outcome, HN `domk` (interviewer), 2026-03-04, [47246968](https://news.ycombinator.com/item?id=47246968) V: "The top ever performance was someone who answered that by estimating that even at max theoretical scale, all you need a medium sized server and Postgres."
- How to say it, HN `danenania`, 2026-03-04, [47249404](https://news.ycombinator.com/item?id=47249404) V: "The correct answer is “Postgres would handle it, but if it needed to scale even higher, I’d…”"
- Why the bare answer fails, HN `Aurornis`, 2026-03-04, [47248608](https://news.ycombinator.com/item?id=47248608) V: "Saying “just use Postgres” and then providing no explanation for why you believe Postgres is sufficient for the job, a general explanation of what type of hardware and architecture you’d use, and other details is not answering the question."
- Community diagnosis: the prompt tests reasoning, but many interviewers do not say so, and some mark simplicity as ignorance.

### Pattern 2: Real experience can score below rehearsed structure
- HN `ditonal`, 2023-03-02, [35001675](https://news.ycombinator.com/item?id=35001675) [OPINION] V: "the senior engineer might miss several important points on despite having the experience because they didn’t understand all the unwritten rules of the song and dance."
- HN `ldjkfkdsjnv`, 2023-03-03, [35006298](https://news.ycombinator.com/item?id=35006298) [OPINION] V: "Interviewers are looking for memorized answers from the same few prep materials."
- HN `blowski`, 2023-03-02, [35002523](https://news.ycombinator.com/item?id=35002523) [EXPERIENCE] V: "I’ve seen first hand people hired who’ve aced the system design interview but then fail to get much done."
- HN `gwbas1c`, 2023-03-03, [35004314](https://news.ycombinator.com/item?id=35004314) V: "Are these interviews turning into a "can you regurgitate some memorized information" formality?"

### Pattern 3: The scale in the prompt is not the scale at work
- HN `strken`, 2026-02-06, [46908556](https://news.ycombinator.com/item?id=46908556) [EXPERIENCE] V, on proposing Redis for auth rate limiting where the largest installation had 20 concurrent users: "It's a ridiculous suggestion based purely on rote whiteboard interview cramming. Stick a token_bucket table in Postgres."
- HN `anivan_`, 2026-05-12, [48107130](https://news.ycombinator.com/item?id=48107130) V: "While the interview asks for 1160, the real systems have only 93 writes/s." See 4.1 for the arithmetic.
- HN `Guid_NewGuid`, 2023-05-04, [35813779](https://news.ycombinator.com/item?id=35813779) [OPINION] V, on the URL shortener: "Rational first pass but wrong Answer: Have a monolith that chucks the URL in the database."

## 3. What interviewers say

### 3.1 Why candidates fail
- Calvin Barker (named public blog), 2025-12-22, ["Reflections and rantings from a system design interviewer"](https://www.calvinbarker.com/blog/reflections-and-rantings-from-a-system-design-interviewer) [OPINION] V:
  - Rigid frameworks: "candidates following its delivery framework tend to come up with better solutions than those who don't", yet some struggle "to deviate from the framework if I ask certain follow-up questions".
  - Needless complexity: "I need to figure out how much I can trust you to avoid needless complexity in my already-complex systems."
  - Other complaints (summary): no research on the company, not starting from the customer, ignoring cost.
- HN `moandcompany` (says former Google interviewer, L6+), 2023-03-03, [35004497](https://news.ycombinator.com/item?id=35004497) V: "When a candidate has a particular solution in mind for the presented problem, they better be prepared to explain and justify why."
- HN `tyre` (says has run many of these), 2026-08-29, [49492485](https://news.ycombinator.com/item?id=49492485) V: "the "I used these tools at my last job so I will use them for this completely different problem" is bamboozling."
- HN `blowski`, 2024-07-23, [41045130](https://news.ycombinator.com/item?id=41045130) V: "I interviewed somebody who was adamant they could prevent double-booking by polling an end-point and storing the state in Redux. Fantastic JavaScript skills, terrible knowledge of databases."
- Hello Interview, [In a Hurry introduction](https://www.hellointerview.com/learn/system-design/in-a-hurry/introduction) P: too little requirement gathering, getting stuck on one part, ignoring scale, weak grasp of core concepts, and arguing with feedback.

### 3.2 Mid, senior, staff [OPINION]
- Hello Interview (same page) P: mid-level candidates cover the basics without much depth; seniors move through the basics fast and spend the time on deep dives; staff interviews are described as different in kind.
- HN `moandcompany`, [35004497](https://news.ycombinator.com/item?id=35004497) V: "senior-level employees are expected to navigate through and resolve ambiguity."
- Blind, a self-described former Meta interviewer, 2023-11-18, [E6 thread](https://www.teamblind.com/post/what-to-do-different-for-e6-system-design-at-meta-vge10vyj) P: at E6 the candidate should clarify requirements, estimate, and do high- and low-level design without being prompted. The poster adds a benchmark: teach the interviewer two or three new ideas in 40 minutes.
- Barker V: ignoring money is "likely most relevant for differentiating between senior and staff candidates".
- HN `TotoHorner`, 2022-09-11, [32797652](https://news.ycombinator.com/item?id=32797652) V, on book-perfect answers: "If it's senior+ then yeah you might expect more."
- Limit: no rubric from an employer was found. These are individual views.

### 3.3 Interviewers who changed the format
- HN `rednerrus`, 2023-03-02, [35000034](https://news.ycombinator.com/item?id=35000034) V: "We ask people to diagram something technical they understand well and the team digs in and asks questions to understand depth and breadth of the candidates understanding."
- HN `wpietri`, 2026-03-04, [47254135](https://news.ycombinator.com/item?id=47254135) V: "it's much easier to train somebody on how to scale a basic system up in response to need than it is to get somebody who favors complexity to cut it back."

## 4. Debates

### 4.1 Back-of-envelope estimation: useful or theatre?
- **Mostly theatre.** Hello Interview's delivery framework, as quoted in Barker's post V: "Many candidates will calculate storage, DAU, and QPS, only to conclude, "ok, so it's a lot. Got it." As interviewers, we gain nothing from this except that you can perform basic arithmetic." It advises calculating only when the result will directly influence the design.
- **Useful, because it can remove components.** Barker V: "calculations should always directly influence your design" and "Just use realistic powers of 10 for your values and consider what happens with 10x growth."
- **It depends on the company.** HN `lazyant`, 2023-03-05, [35031626](https://news.ycombinator.com/item?id=35031626) [EXPERIENCE] V: "At Google they hate if you use a particular product to solve your problem and everything needs to be backed up by numbers". Same comment: "I've never seen anyone take one estimates about servers by computing processing (CPU/RAM) needed."
- The two camps agree more than they appear to: a number is worth computing when it changes a decision.
- **Worked example for the book.** ["Sane Engineer" URL shortener post](https://saneengineer.com/posts/2026-02-10-url-shortener/index.html), 2026-02-10 [MEASURED benchmark + DERIVED load] V. Interview prompt: 100 million URLs/day, about 1160 writes/s. Bitly's own marketing figures: 256M links and QR codes a month, 10 billion+ clicks and scans a month, which the author turns into 93 writes/s and 3820 reads/s. The author reports 2540 writes/s on a home NAS and 15900 on PostgreSQL on AWS, with 3 billion pre-filled rows ([HN comment](https://news.ycombinator.com/item?id=48107130)).
  - Check before use: 256M over 30 days is about 99/s; the author rounds to 8M/day first. These are averages, not peaks. The post also gives 365 TB for 365 billion records at 100 characters; at 1 byte per character that is **36.5 TB**. A real tenfold slip, useful in an estimation chapter.
- HN `rgoulter`, 2023-09-10, [37452475](https://news.ycombinator.com/item?id=37452475) V: "If you don't know the distribution of requests, assuming a constant rate simplifies calculations". The thread shows a novice asking what counts as a lot of traffic, a good reader proxy.

### 4.2 Memorised answers
- **Fair game.** HN `akg_67`, 2022-09-11, [32797655](https://news.ycombinator.com/item?id=32797655) V: "Canned questions deserve canned answers."
- HN `jstx1`, 2022-09-11, [32797814](https://news.ycombinator.com/item?id=32797814) V: "But it would be ridiculous to penalize people for preparing."
- **Meaningless signal.** HN `mlthoughts2018`, 2018-07-31, [17657676](https://news.ycombinator.com/item?id=17657676) V: "If someone looks good on a design question about e.g. a Twitter clone, it doesn’t tell you much."
- **Cannot be memorised, by design.** `moandcompany`, [35004497](https://news.ycombinator.com/item?id=35004497) V: "There are no specific "correct" answers. There is no book of solutions to be memorized for such questions."

### 4.3 One Postgres is enough, and where it breaks

**For**
- OpenAI, ["Scaling PostgreSQL"](https://openai.com/index/scaling-postgresql/), January 2026 per search results [MEASURED, company-reported] V: "a single primary Azure PostgreSQL flexible server instance" with "nearly 50 read replicas", "millions of queries per second for 800 million users".
- ["Kafka is Fast – I'll use Postgres"](https://topicpartition.io/blog/postgres-pubsub-queue-benchmarks), 2025-10-29 ([HN, 561 points](https://news.ycombinator.com/item?id=45747018)) [MEASURED, one author] V. 1 KiB messages:

  | Setup | Pub-sub write | Pub-sub read (5x fanout) | Queue |
  |---|---|---|---|
  | 1x c7i.xlarge | 5036 msg/s | 25,183 msg/s | 2885 msg/s |
  | 3x c7i.xlarge, replicated | 5015 msg/s | 25,073 msg/s | 2397 msg/s |
  | 1x c7i.24xlarge | 243,000 msg/s | 1,200,000 msg/s | 20,144 msg/s |

- HN `marcosdumay`, 2025-10-29, [45748533](https://news.ycombinator.com/item?id=45748533) [OPINION] V: "a server from 10 years ago running postgres (with a backup) is enough for most applications to handle thousands of simultaneous users."
- The transaction argument, HN `strken`, 2025-11-02, [45794498](https://news.ycombinator.com/item?id=45794498) V: "you lose the ability to atomically commit changes to your database and send a message in one transaction."

**Where it breaks**
- *Writes on one primary.* OpenAI, same post V: "With only one writer, a single-primary setup can’t scale writes." They have moved shardable, write-heavy workloads to sharded systems such as Azure Cosmos DB, and "We also no longer allow adding new tables to the current PostgreSQL deployment." Quoting only the headline number misrepresents the post.
- *LISTEN/NOTIFY.* Recall.ai, ["Postgres LISTEN/NOTIFY does not scale"](https://www.recall.ai/blog/postgres-listen-notify-does-not-scale), 2025-07 ([HN, 574 points](https://news.ycombinator.com/item?id=44490510)) [EXPERIENCE, incident] V: "it acquires a global lock on the entire database" at commit; "our core Postgres database experienced three periods of downtime" between 2025-03-19 and 2025-03-22, with tens of thousands of simultaneous writers. **The page (updated 2026-05-08) now says "Fixed in Postgres core".** Check which release has the fix before warning readers.
- *Workers and connections.* ["Just how far can the FOR UPDATE SKIP LOCKED Postgres queue go?"](https://garbagecollected.io/posts/postgres-task-queue-where-it-breaks/), 2026-10-30 [MEASURED, 1 CPU cap, author says single run] V: "the queue peaked at ~375 jobs/s with 64 workers". With 20 pooled connections, 128 workers reached 652 jobs/s instead of 208. Pooling came before partitioning or Kafka.
- *Mixed workloads on one instance.* HN `derefr`, 2026-02-05, [46906401](https://news.ycombinator.com/item?id=46906401) [OPINION] V: "You can only truly tune a given Postgres instance to behave well for one type-of-[scaled-]workload at a time." The proposed fix is a second Postgres, not a new kind of store.
- *Operating cost.* HN `saisrirampur` (works at ClickHouse by own account, formerly Citus: interested party), 2026-02-05, [46906503](https://news.ycombinator.com/item?id=46906503) V: "we saw many customers with solid-sized teams of Postgres experts whose primary job was constant tuning, operating, and essentially babysitting the system to keep it performing at scale."
- *Poison rows.* HN `pdntspa`, 2022-12-10, [33934679](https://news.ycombinator.com/item?id=33934679) [EXPERIENCE] V, on a SKIP LOCKED queue: "every call to get more rows goes to the same broken rows and the queue becomes blocked."
- Lobsters, [What's your go-to message queue in 2025?](https://lobste.rs/s/uwp2hd/what_s_your_go_message_queue_2025) and [Just Use Postgres](https://lobste.rs/s/kjb4gb/just_use_postgres) P (search summary only): default to Postgres; the exceptions raised are very high update or delete rates and database-as-queue incidents.
- **Vague "scale" is the real problem.** HN `bcrosby95`, 2026-02-06, [46907371](https://news.ycombinator.com/item?id=46907371) V: ""Reasonable scale" to these people could mean dozens of inserts per second".

### 4.4 Exactly-once
- **Impossible:** [bravenewgeek post, HN 2023-03-01](https://news.ycombinator.com/item?id=34986691). HN `paxys`, [34987197](https://news.ycombinator.com/item?id=34987197) V: "In a distributed system that needs exactly-once delivery, implementing perfect idempotence is equally impossible."
- **Possible:** [rongarret post, HN 2024-09-20](https://news.ycombinator.com/item?id=41598006). HN `jchw`, [41598484](https://news.ycombinator.com/item?id=41598484) V: "it's hard to meaningfully distinguish what part is actually delivery versus processing."
- **Where it settles:** HN `fizwhiz`, 2023-03-01, [34987145](https://news.ycombinator.com/item?id=34987145) V: "With idempotence, you shift the problem from "deliver X exactly once" to "make it seem like X was delivered exactly once"."
- **Why the wording matters:** HN `computerfan494`, 2024-09-20, [41598458](https://news.ycombinator.com/item?id=41598458) [EXPERIENCE] V: "I have seen many folks be confused by Kafka's "Exactly-Once Semantics" feature and introduce major bugs into message processing pipelines."
- **Why naive dedup fails:** HN `kevincox`, 2023-03-01, [34987926](https://news.ycombinator.com/item?id=34987926) V: "You usually can't just write the message ID to a DB and ignore messages with a matching ID because if you crash while processing then you need to start over again."

### 4.5 Redlock and distributed locks
- **Against:** Kleppmann, [2016 post](https://martin.kleppmann.com/2016/02/08/how-to-do-distributed-locking.html). HN `tptacek`, 2016-02-09, [11066257](https://news.ycombinator.com/item?id=11066257) V: "when a sound system that relies on distributed locks fails, it doesn't silently corrupt data".
- **For:** antirez (Redis author), [reply post](http://antirez.com/news/101). On HN, 2016-02-09, [11066279](https://news.ycombinator.com/item?id=11066279) V: "When you have a way to avoid a mess when a race condition happens, it's better to avoid a distributed lock at all, to start with."
- **Common ground:** HN `computerfan494`, 2024-10-20, [41896517](https://news.ycombinator.com/item?id=41896517) V: "RedLock is not suitable for systems where correctness is paramount. It can get close, but it is not robust in all cases."
- **Skip the lock:** HN `jmull`, 2024-10-20, [41895002](https://news.ycombinator.com/item?id=41895002) V: "If you have something like what the article calls a fencing token, you don't need any locks." Contested in a reply by `bootsmann`, [41895382](https://news.ycombinator.com/item?id=41895382), for multi-node storage without a total order.
- **Advisory-lock trap:** HN `eknkc`, 2024-10-20, [41895577](https://news.ycombinator.com/item?id=41895577) V: "I just realised I never check if the db connection is still ok." For work outside the database, the lock may already be gone.

### 4.6 UUID, UUIDv7, snowflake
- **Random UUIDs cost something in Postgres too:** HN `masklinn`, 2024-07-05, [40885761](https://news.ycombinator.com/item?id=40885761) V: "random insertion causes increased index slack which translates to cache bloat and thus longer traversal and lower cache residency."
- **It rarely matters:** HN `oppositelock`, 2024-07-05, [40885808](https://news.ycombinator.com/item?id=40885808) V: "keeping Postgres happy isn't the only design goal."
- **Experience after switching:** HN `kevin_nisbet`, 2024-07-05, [40885976](https://news.ycombinator.com/item?id=40885976) V, moving v4 to v7: "a very noticeable reduction in insertion latencies". No numbers.
- **Snowflake's place:** HN `Spivak`, 2024-07-06, [40887181](https://news.ycombinator.com/item?id=40887181) V: "Which is really UUIDv7 but fits in your bigint column." The same comment calls snowflake IDs strictly increasing; across machines they are only roughly time-ordered, so do not repeat that part.
- **v7 is not a sequence:** HN `rcoder`, 2026-10-23, [50216113](https://news.ycombinator.com/item?id=50216113) V: "they are not magic, monotonic, un-guessable IDs".
- Stack Overflow, engine confusion: a [99-point answer](https://stackoverflow.com/a/7578500) (2011) says never use UUID primary keys, but is about **SQL Server**, which clusters on the key; it sits under a [MySQL question](https://stackoverflow.com/questions/2365132/uuid-performance-in-mysql) with 91,222 views. A [Heroku Postgres engineer's 69-point answer](https://stackoverflow.com/a/13146662) (2012) says "We use UUIDs as primary keys on a few systems and it works great." V

## 5. By design: mistakes, confusions, war stories

### URL shortener
- **301 vs 302.** [learnitmyway, "I Built a URL Shortener"](https://learnitmyway.com/url-shortener/), 2026-11 [EXPERIENCE, practice project] V: "A 301 is permanent, so browsers can keep it indefinitely and you can’t easily take the link back. With a 302 that only the CDN caches, taking down a link is just a cache invalidation."
- HN `_Codemonkeyism`, 2016-02-19, [11132807](https://news.ycombinator.com/item?id=11132807) [OPINION] V: "The problem with 301 without cache headers is that some browsers cache this forever". The usual interview shorthand (301 saves load, 302 keeps analytics) omits that Cache-Control decides much of this.
- **Redis that earned nothing.** HN `learnitmyway`, 2026-11-24, [50628485](https://news.ycombinator.com/item?id=50628485) V: "Once the CDN was in place, Redis no longer added anything, so I removed it."

### Rate limiter
- **Read-compare-write race.** DEV `krishanu_das`, 2026-10-11, [post](https://dev.to/krishanu_das/designing-a-rate-limiter-for-an-sms-api-the-mistakes-i-made-along-the-way-1j6i) [EXPERIENCE of learning; no production system] V: "Each server reads the count (59), sees it's under 60, lets the request through and writes 60. Both got through, when only one should have." Same post covers per-server counters (3 servers turn 60 into 180) and the fixed-window boundary (120 requests in about 2 seconds).
- **Production.** GitHub, [2021-04-05](https://github.blog/2021-04-05-how-we-scaled-github-api-sharded-replicated-rate-limiter-redis/) [EXPERIENCE] V: with atomic Lua in place, two bugs still shipped. The reset header "wobbled" by a second, and some clients were rejected while headers said "X-RateLimit-Remaining: 5000". The fixes section names expiry handling on replicas. Atomicity was not the hard part.
- HN `junon`, 2021-04-08, [26740361](https://news.ycombinator.com/item?id=26740361) questions whether client-side sharding was worth the complexity.

### News feed
- **Hybrid fan-out.** HN `techie128`, 2019-04-17, [19680419](https://news.ycombinator.com/item?id=19680419) V: "For high fan out, you don't write to the inbox of all their followers."
- **The other celebrity problem: people who follow too many.** Jaz (Bluesky engineer), ["Lossy Timelines"](https://jazco.dev/2025/02/19/imperfection/), 2025-02-19 ([HN, 785 points](https://news.ycombinator.com/item?id=43105028)) [MEASURED, company-reported] V: trades write consistency for speed and "reduced P99s by over 96%". About 32 million users at the time.
- **Know your distribution.** HN `steveklabnik`, 2025-02-19, [43107119](https://news.ycombinator.com/item?id=43107119) V: "There are only six users with over a million followers, and none with two million yet." The Twitter design was not needed yet.

### Chat
- **Reconnect storms.** HN `axismundi`, 2026-02-13, [47001082](https://news.ycombinator.com/item?id=47001082) [EXPERIENCE] V: "For load balancing you either need sticky sessions or an L7 proxy that can route consistently, and reconnect storms amplify this."
- HN `jtokoph`, 2023-06-03, [36177663](https://news.ycombinator.com/item?id=36177663) V: "Otherwise, if the server goes down and comes back up, all clients will reconnect at the same time and overload the server." This replied to someone retrying every fixed 15 seconds.
- Counterweight, HN `bri3d`, 2021-12-22, [29654007](https://news.ycombinator.com/item?id=29654007) V: "Avoiding thundering herd on reconnect is a very explored problem and wasn't too bad."
- **Ordering: does anyone care?** HN `ZoomZoomZoom`, 2025-08-03, [44776116](https://news.ycombinator.com/item?id=44776116), answers a claim that nobody does with V: "regularly get dozens of messages in a shuffled order". HN `hambofus`, 2016-11-08, [12900363](https://news.ycombinator.com/item?id=12900363) [EXPERIENCE] V: their group left an encrypted messenger because it "didn't have consistent message ordering in group chats".
- **Hot partitions.** Discord, ["How Discord Stores Trillions of Messages"](https://discord.com/blog/how-discord-stores-trillions-of-messages), 2023-03 [MEASURED, company-reported] V: 12 Cassandra nodes in 2017, 177 by early 2022; "When we encountered a hot partition, it frequently affected latency across our entire database cluster."
- Counter-reading, HN `pm90`, 2024-09-29, [41684022](https://news.ycombinator.com/item?id=41684022) V: teams get asked "why the company isn’t using cassandra / some other hot technology".

### Ticket booking
- **Best war story found.** HN `jroseattle`, 2024-10-20, [41895613](https://news.ycombinator.com/item?id=41895613) [EXPERIENCE] V: "We had failed campaigns in the past (over-allocation, under-allocation, duplicate allocation, etc.) so our concern was accuracy." They tried Redis locks, then: "We ultimately settled on...Postgres. Our "distributed lock" was just a composite UPDATE statement using some Postgres-specific features." Result: "not once did we ever have a campaign with ticket distribution failures."
- **Locking the wrong row.** Stack Overflow, [How to properly use transactions and locks](https://stackoverflow.com/questions/40749730/how-to-properly-use-transactions-and-locks-to-ensure-database-integrity), 2016 V. The asker locks the cart rows; the answer: "you may end up with multiple people buying the same item, if you aren't using SELECT ... FOR UPDATE on step 3." It also shows payment being taken inside the transaction.
- **Whose reservation is real?** HN `PaulHoule`, 2023-09-09, [37445009](https://news.ycombinator.com/item?id=37445009) V: "it is the real reservation at the hotel that matters, not the state of their system".
- **Interview framing.** Blind, 2023-10-06, [E6 thread](https://www.teamblind.com/post/what-to-do-different-for-e6-system-design-at-meta-vge10vyj) P: a commenter criticises a popular course's many-table SQL answer and says senior rounds should focus on the flash sale.
- **Ticketmaster and Taylor Swift, November 2022.** The [HN thread](https://news.ycombinator.com/item?id=33655762) (81 points) is almost wholly about monopoly and pricing. It gives no technical cause; do not cite it as an engineering post-mortem.

### Payments and ledger
- **Six clicks.** ["Stripe charged me $714 for duplicate transactions within seconds"](https://news.ycombinator.com/item?id=22312172), 2020-02-12 [EXPERIENCE] V: "they must have hit the submit button over and over. 6 times actually, but luckily their bank blocked all but 3 of the payments." An $8,200 payment. HN `rogerkirkness`, [22312292](https://news.ycombinator.com/item?id=22312292) V: "Two words: idempotency keys."
- **Key per attempt vs key per intent.** HN `leto_ii`, 2020-02-12, [22312910](https://news.ycombinator.com/item?id=22312910), notes that keys address network failures, not a customer submitting twice. HN `celticmusic`, [22313206](https://news.ycombinator.com/item?id=22313206) V: "You render a UUID into the browser form and send it along with the submission". That joins the two cases.
- **Mass retry after an outage.** HN `dps` (then Stripe CTO by own statement), 2019-07-12, [20424131](https://news.ycombinator.com/item?id=20424131) V: users without idempotency keys "who simply decided to re-charge all orders in their database during the event might inadvertently double charge some of their customers."
- **A ledger does not remove the race.** HN `amw-zero`, 2024-01-04, [38873040](https://news.ycombinator.com/item?id=38873040) V: "How can you store ledger operations without locking on the balance? The race condition still exists - you can't accept a withdrawal if the user doesn't have enough funds."
- **Summing history.** HN `GianFabien`, 2025-06-20, [44325246](https://news.ycombinator.com/item?id=44325246) [EXPERIENCE] V: "trying to determine the current balance of an account when all you have is thousands of prior transactions is tedious at best."

### Ride-hailing and proximity
- **Geohash edges.** HN `romwell`, 2020-04-10, [22831797](https://news.ycombinator.com/item?id=22831797) V: "East and West London geohashes have no common prefix." The best plain example of why you must query neighbouring cells.
- **Why hexagons.** HN `ISV_Damocles` (says ex-Uber, worked on H3), 2018-01-12, [16136912](https://news.ycombinator.com/item?id=16136912) V: "hexagons have only one kind of neighbor, neighbors that border on an edge".
- **PostGIS first?** HN `systemizer`, 2013-09-27, [6454678](https://news.ycombinator.com/item?id=6454678), found PostGIS setup a hassle and liked geohashes for simplicity. Old.
- **Gap:** no first-hand account of a geo hot spot (stadium, airport) was found.

### Video and file storage
- **Presigned URLs fail late.** HN `geekuillaume`, 2019-03-24, [19475702](https://news.ycombinator.com/item?id=19475702) V: "if your key is invalid for any reason, the URL will be signed but the error will only be raised when the client starts the upload."
- **Gap:** thin. No transcoding war story worth using.

### Notifications and job scheduler
- **Crash between the call and the record.** [Ask HN, 2026-02-27](https://news.ycombinator.com/item?id=47175746) V: "Job crashes before recording success". HN `shineDaPoker`, [47178415](https://news.ycombinator.com/item?id=47178415) V: "just checking a DB flag isn't enough (process can freeze between check and execute, lease expires, another process takes over, both execute)."
- Ladder of answers, HN `stephenr`, [47177803](https://news.ycombinator.com/item?id=47177803): use the provider's idempotency; otherwise look up whether it already happened; otherwise decide how bad a duplicate is.
- **Kafka as a job queue.** HN `Xorlev`, 2016-11-01, [12843066](https://news.ycombinator.com/item?id=12843066) [EXPERIENCE] V: "One of the biggest problems with treating Kafka as a job queue is that you suffer from head-of-line blocking."
- Stack Overflow, [Kafka as a message queue for long running tasks](https://stackoverflow.com/questions/56594857/kafka-as-a-message-queue-for-long-running-tasks), 2019, 17,979 views V: "there is no way to distinguish between a livelock and a legitimate long process." These predate Kafka's share groups (queue semantics); check current Kafka docs before writing it as a present-day limit.
- **Overbuilt queues.** HN `strken`, 2025-11-03, [45805608](https://news.ycombinator.com/item?id=45805608) V: "companies which started using message queues for systems handling 5 requests per second often struggle to make their system sound and get features out the door."
- **Wake-up vs truth.** HN `saltcured`, 2025-07-10, [44526695](https://news.ycombinator.com/item?id=44526695) V: "you make sure the polling solution is complete and correct, and the notifier gets reduced to a wake-up signal."

### Typeahead
- HN `eropple`, 2015-07-26, [9951867](https://news.ycombinator.com/item?id=9951867) [EXPERIENCE] V: "we loaded the entire thing into a memory cache inside our typeahead service, because even relying on memcache was too slow."
- Privacy is the community's main typeahead topic, e.g. HN `JohnTHaller`, 2014-03-29, [7491441](https://news.ycombinator.com/item?id=7491441) V: "Every keystroke of the search box is sent to Google so the auto-complete results come up." Rarely raised in prep answers.
- Stack Overflow, [storing a trie for typeahead in distributed systems](https://stackoverflow.com/questions/64353322/what-is-the-most-optimal-way-to-store-a-trie-for-typeahead-suggestions-in-distri), 2020, 13,260 views: evidence of the confusion between the algorithm and its storage.

### Ad-click aggregation
- **How long do you wait?** HN `james_woods`, 2021-01-22, [25871743](https://news.ycombinator.com/item?id=25871743) [EXPERIENCE] V: "I know how long I want to wait, 30 minutes in one of my cases as I know that I've seen 95% of the important data by then."
- **Watermarks are not a cure.** HN `thom`, 2020-10-20, [24838068](https://news.ycombinator.com/item?id=24838068) V: "Streaming platforms with watermarks make it hard to deal with very late events or long term updates."
- **Two code paths.** HN `mashraf`, 2014-07-02, [7977222](https://news.ycombinator.com/item?id=7977222) V: "you almost always have to do your transformation logic twice one for batch and one for real time". Pre-dates current stream engines.
- **Gap:** nothing from ad-billing practitioners on disputes or reconciliation.

### Web crawler
- **The bottleneck moved.** Andrew Chan, ["Crawling a billion web pages in just over 24 hours, in 2025"](https://andrewkchan.dev/posts/crawler.html) ([HN 2026-02-23, 199 points](https://news.ycombinator.com/item?id=47117886)) [MEASURED, one run] V: "I was really surprised by how much of a bottleneck parsing was." Reported P50 uncompressed page size 138KB; final setup about 950 pages/s per node. Prep answers usually name DNS and bandwidth.
- **Targeted crawls differ.** [Ask HN, 2026-04-24](https://news.ycombinator.com/item?id=47888857) V: DNS stops mattering "when you're only hitting a few hundred domains"; headless browsers and anti-bot systems dominate. States about 500M pages/day.
- **From the other side.** HN `HankStallone`, 2025-09-05, [45140047](https://news.ycombinator.com/item?id=45140047) V: "Bots that ignore all that and hammer my site dozens of times a second, no." Good opening for politeness.
- HN `komon`, 2026-10-10, [50028674](https://news.ycombinator.com/item?id=50028674), uses the crawler to list the scoping questions worth asking.

### Top-K
- HN `rawnlq`, 2015-02-14, [9048883](https://news.ycombinator.com/item?id=9048883) V: "A key modeling assumption with streaming data structures is that the stream itself is much much larger than than available memory." If the keys fit in memory, exact counts are fine.
- HN `Lanzaa`, 2014-04-01, [7509498](https://news.ycombinator.com/item?id=7509498), separates count-min sketch (how many of each) from HyperLogLog (how many distinct), a recurring mix-up.
- **Gap:** no production count-min story found.

### Key-value store
- **Last write wins loses data.** HN `aphyr` (Jepsen author), 2017-02-09, [13604707](https://news.ycombinator.com/item?id=13604707) V: "Clustering columns do not make Cassandra updates any safer: they only reduce the scope of conflicts."
- Counter, HN `pkolaczk`, 2017-02-09, [13605270](https://news.ycombinator.com/item?id=13605270): Cassandra users can model around conflicts by putting a client id in the key.
- **Dynamo the paper is not DynamoDB the product.** HN `tibbar`, 2024-11-19, [42188147](https://news.ycombinator.com/item?id=42188147) V: "Amazon's original Dynamo paper required conflict resolution at the application level, which is a very strange framework to build applications on."

### Any design: cascading failure
- Slack, [outage of 2021-01-04](https://slack.engineering/slacks-outage-on-january-4th-2021/) [EXPERIENCE] V: tried to add 1,200 web servers between 7:01 and 7:15am PST; the provisioning service itself hit the Linux open files limit and an AWS quota. Autoscaling was a dependency, not a remedy. The post describes network saturation, not a WebSocket reconnect storm.

## 6. AI assistants and system design interviews, 2025-2026

- **[SURVEY]** interviewing.io, ["How is AI changing interview processes?"](https://interviewing.io/blog/how-is-ai-changing-interview-processes-not-much-and-a-whole-lot), 2025 V: "About a third of FAANG interviewers said that they’ve actually caught someone cheating during an interview, and 81% said that they suspected that candidates are using AI to cheat." 50% of FAANG interviewers predicted a return to in-person. An October 8, 2025 edit reports Google finishing an in-person pilot. **Small sample: 67 responses, 52 from FAANG.** Respondents come from the company's own interviewer pool and users, and it sells mock interviews. The survey is mainly about **algorithmic** rounds.
- **[EXPERIENCE]** Pragmatic Engineer, ["How GenAI changes tech hiring"](https://newsletter.pragmaticengineer.com/p/how-genai-changes-tech-hiring) V, a named engineering director: "During system design interviews, candidates type on a second monitor and read off responses in a robotic voice." The same article predicts more weight on system design.
- **[EXPERIENCE]** Barker, 2025-12-22 V: "Reducing yourself to an LLM's mouthpiece without sharing your own thoughts signals that you likely won't come up with novel solutions".
- **Kept AI out of this round:** HN `dakiol`, 2026-03-17, [47415788](https://news.ycombinator.com/item?id=47415788) V: "We keep the usual systems design interview in which usage of AI is not needed (or at least we don't allow it".
- **The opposite:** HN `stack_framer`, 2025-12-27, [46405147](https://news.ycombinator.com/item?id=46405147) V: "I once had an interviewer tell me I wouldn't be advancing to the next round because I didn't use enough AI."
- **Coding round changed, design round did not:** HN `sdevonoes`, 2026-08-31, [49508981](https://news.ycombinator.com/item?id=49508981) V: "The only difference is that in the Live coding session they now allow AI to be used."
- **Split on whether design resists cheating:** Blind, 2025-11-14, [thread](https://www.teamblind.com/post/will-system-design-be-more-important-tgqt2q58) P. Some say it is harder to game; one commenter claims ChatGPT got them through a design round.
- **Content shift [OPINION]:** DEV `topuzas`, 2026-08-31, [post](https://dev.to/topuzas/i-stopped-memorizing-system-design-answers-heres-what-actually-got-me-through-interviews-in-2026-2p8b) V: "Vague scaling answers that don’t reason about cost per request read as junior now". The author also sees AI features as follow-ups in ordinary prompts, and operations graded openly. One person's view.
- **What the evidence supports:** suspicion of cheating is widespread; design rounds persist; some employers ban AI there and some expect it. **What it does not:** any measured change in how often design rounds are used, their pass rate, or their questions. A staffing blog's figure that about half of senior loops have an ML question is a single recruiter's estimate and is left out.

## 7. Practitioner heuristics (all [OPINION])
1. State the simple design, say what load it holds, then name the first thing that breaks (`danenania`, `Aurornis`).
2. Compute a number only if it can change a decision, and let it remove boxes as well as add them (Barker vs Hello Interview).
3. Prefer one atomic statement in the store to a distributed lock around it (`jroseattle`, antirez, `krishanu_das`).
4. If a lock guards correctness, the resource must be able to reject a stale holder (Kleppmann; `computerfan494`).
5. Assume at-least-once; make the effect idempotent; tie the key to the user's intent, not the HTTP attempt (`fizwhiz`, `celticmusic`).
6. Every reconnect and retry needs backoff and jitter (`jtokoph`, `Doxin` [42852190](https://news.ycombinator.com/item?id=42852190)).
7. Polling the table is the truth; notifications only reduce latency (`saltcured`).
8. Pool connections before replacing the database (garbagecollected.io).

## 8. Collection limits
- **Reddit: not collected.** Automated access returned 403 and the search tool is refused by the site. r/ExperiencedDevs, r/cscareerquestions, r/leetcode and r/softwarearchitecture are missing entirely. No Reddit quote here, and none should be attributed to it.
- **Lobsters:** a bot check blocked thread text; search summaries only. **Blind:** public pages through a summariser, so P. **LeetCode Discuss:** blocked.
- HN dominates, so the sample leans to experienced, US-centred, Postgres-friendly and interview-sceptical voices.
- GitHub was used for repository lists only; no GitHub Discussions threads were gathered.
- Thin or missing: geo hot spots, ad billing, count-min in production, video pipelines, a technical Ticketmaster account, employer rubrics.
- Old items (2011-2019) are kept for the confusion they show, not as current technical advice.
