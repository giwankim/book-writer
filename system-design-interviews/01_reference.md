# System Design Interviews: Reference

- genre: tech-book / language: en / slug: system-design-interviews / merged 2026-12-25
- Merged from `research/web.md`, `research/papers.md`, `research/community.md`. Those files stay in place and are the first check for fact-checking.
- Organisation: sections 1-4 are shared by all designs, section 5 has one part per candidate design, sections 6-8 cover conflicts, sources and limits.

## 0. How to use this file

### 0.1 Source labels
- **[Web Dn]**, **[Web PMn]** (postmortem): engineering blog, official documentation, specification or incident report. Quoted text was script-matched against the raw page.
- **[Paper n]**, **[Paper Sn]**: academic paper. Quoted text was matched against the linked PDF; page numbers are PDF pages. Full citations and URLs are in section 7.1.
- **[Community]**: opinion or self-reported experience. Never state it as fact; attribute it. Sub-labels: [OPINION], [EXPERIENCE] (first person, unverifiable), [MEASURED] (stated setup, usually one run or one company), [SURVEY].
- Community quote status: **V** = checked word for word. **P** = read through a summariser; **paraphrase only, never in quotation marks** unless the page is reopened. HN items are at `news.ycombinator.com/item?id=...`. Handles are public usernames; employers and roles are the commenter's own claims.
- **Derived**, [inference], [my reasoning], [my inference], [my division], [my sum]: arithmetic or advice by a researcher. Do not attribute it to the cited source.
- **[Synthesis]**: written during this merge to connect the sources. Not a sourced claim. **[Merge note]**: a correction or caution added during the merge.
- *Composed*: code assembled from documented syntax and **never executed**. Run it before printing.
- Quotes with `[...]` are elided. Some paper quotes are clauses; do not add a full stop or capital that changes them.

### 0.2 Recent changes that older books get wrong

- **Read first: things that changed recently and that older books get wrong**
  1. S3 GET/HEAD per partitioned prefix is **11,000 rps**, up from 5,500 (AWS, Nov 2026). Writes are still 3,500.
  2. S3 max object size is **50 TB** (48.8 TiB), up from 5 TB (AWS, Dec 2025). Parts: 5 MiB to 5 GiB, max 10,000.
  3. SQS max message is **1 MiB**, up from 256 KiB (AWS, Aug 2025).
  4. PostgreSQL **19** shipped 2026-11-19 and adds `ON CONFLICT DO SELECT` (get-or-create). PG 18 added `WITHOUT OVERLAPS` temporal keys (18.0 release notes).
  5. Redis 8.4 added `SET ... IFEQ` and `DELEX ... IFEQ`, so safe lock release no longer needs Lua. Valkey has its own `DELIFEQ`.
  6. Redis is tri-licensed (RSALv2 / SSPLv1 / AGPLv3) from version 8. Valkey is the Linux Foundation fork.
  7. Kafka is at 4.4.0. The idempotent producer is on by default. Share groups (queue semantics) are production-ready since 4.2.
  8. Both IETF drafts (`Idempotency-Key`, `RateLimit`) are **still Internet-Drafts, not RFCs**, but active: both were revised in Nov 2026.
  9. S3 has been strongly read-after-write consistent; "S3 is eventually consistent" is obsolete.

10. X said in March 2023 that it had recently stopped using its Fanout Service. "Twitter pushes every tweet to follower timelines" is history (section 5.3, D6).
11. PostgreSQL LISTEN/NOTIFY: the Recall.ai page reporting a global lock now says "Fixed in Postgres core". Which release has the fix is **unverified** (section 3.4).

### 0.3 Do not quote, or quote only after a check

| Item | Status | Do instead |
|---|---|---|
| Helland, "Idempotence Is Not a Medical Condition" (2012) | citation confirmed, full text blocked, content taken from search excerpts | quote Helland 2007 only |
| Yu, Pu & Koudas, ICDE 2005 (moving k-NN) | full text not obtained | cite existence only, do not quote |
| Garcia-Molina & Salem, "Sagas" (1987) quote | matched to a noisy scan after OCR correction | check the page image before printing |
| Community items marked **P** (Blind threads, Hello Interview "In a Hurry", Lobsters) | read through a summariser | paraphrase with attribution |
| Hello Interview text on estimation, taken from Barker's post | second-hand quote | attribute as "quoted by Barker", or open the original |
| IETF `Idempotency-Key`, `RateLimit`, resumable-upload drafts | Internet-Drafts, "work in progress" | give draft number and date; never write "RFC" |
| InfoWorld double-charge story (PM2) | a **composite**, details changed by its author | say it is a composite |
| Ticketmaster / Taylor Swift, November 2022 | thread gives no technical cause | do not use as a postmortem |
| HN `tyre` story (Pattern 1) | second-hand; names a real executive in the original | leave the name out |
| HN `Spivak` on Snowflake IDs | calls them strictly increasing, which is wrong across machines | "roughly time-ordered" |
| Bloom filter "about 10 bits per element for 1%" | later standard analysis, not in Bloom 1970 | do not attribute to Bloom |
| 3.6 ms MillWheel latency | measured with exactly-once **disabled** | use 33.7 ms median / 93.8 ms p95 with both features on |
| "Fencing token" | the term is in neither Gray & Cheriton nor Chubby (Chubby: "sequencer") | attribute the term to Kleppmann's post (D18) |
| Uber, X, Twitter, WhatsApp, Netflix, Airbnb pages | read via web.archive.org | link the live URL, note wording may have changed |
| Reddit | nothing collected | attribute nothing to Reddit |
| `Crawl-delay` is not in RFC 9309; exclusion-constraint predicate must be immutable | researcher's memory | check before printing |

### 0.4 Facts shared by several designs
Define each once in the book and refer back. Changing a value means changing every listed design.

| Shared fact | Where here | Designs |
|---|---|---|
| Cache get and in-memory primary-key lookup cost nearly the same at the client | 2.1 | URL shortener, feed, key-value store |
| Postgres primary: low thousands to ~10K+ simple writes/s on network disk (rule of thumb); one contended row: hundreds/s | 2.2 | URL shortener, ticket booking, payments, scheduler, leaderboard |
| Snowflake-style 64-bit IDs, roughly time-ordered | 3.4, D1, D2 | URL shortener, chat, feed |
| Per-partition ordering in Kafka; the key decides order and parallelism | 2.7, Paper 9 | chat, feed fan-out, notifications, ad clicks |
| Idempotency key tied to intent; effect and record in one transaction | 3.2 | payments, ticket booking, notifications, chat, ad clicks |
| Lease or expiry **plus** a token checked at write time | 3.1 | ticket booking, scheduler, ride matching, payments |
| `FOR UPDATE SKIP LOCKED` (interchangeable rows only) | 4.2, D16 | scheduler, notifications, inventory (not a specific seat) |
| Persisted state machine with compensations | 3.3, Paper 19 | ticket booking, payments, trip lifecycle |
| Push, pull or hybrid by producer rate vs consumer rate | 5.3, Paper 6 | feed, notifications, large chat channels |
| Request coalescing / leases on cache miss | 3.5, Paper 5, D12, D48, D51 | shortener, feed, chat, key-value store |
| Retry budget, backoff with jitter, load shedding | 3.6 | rate limiter, chat reconnects, notifications, crawler, payments |
| Connections per WebSocket host: about 10^5 in production | 2.8 | chat, in-app notifications, live location |
| Event time, watermark, late-data policy | 3.7 | ad clicks, top-K, metrics |
| Count-Min, Space-Saving, HyperLogLog, Bloom | 3.8 | top-K, ad dashboards, shortener analytics, crawler, key-value store |
| Direct upload with presigned URLs and multipart | 2.4, 4.3 | file and video storage |
| Tail latency amplification under fan-out | 3.6, Paper 11 | typeahead, feed, key-value store |
| Google's ad CTR walkthrough | 1.1 Source 8 | estimation chapter, ad clicks |

### 0.5 Which paper settles which design decision

| Design | Decision | Papers |
|---|---|---|
| URL shortener | cache-aside reads, negative lookups, analytics counts | 5, 14, 13, S3 |
| Rate limiter | token bucket per partition plus global; shed by priority | 8, 21, 11 |
| News feed | push vs pull per producer/consumer pair | 6, 4, 5 |
| Chat | per-partition ordering, client-visible dedup, fan-out | 9, 18, 20 |
| Ticket booking | optimistic validation vs locks; expiring holds | 17, 22, 8 |
| Payments / ledger | idempotency, sagas, entity boundaries | 18, 19, 20, S4 |
| Ride-hailing / proximity | frequently updated spatial index | S9 (thin, see section 8) |
| Video / file storage | small-file metadata, erasure coding, chunked transcode | S6, S7, S8 |
| Notifications / job scheduler | leases, at-least-once, deferral, back-pressure | 22, S5, 11 |
| Typeahead | precomputed top-k in a trie | S10 |
| Ad-click aggregation | event time, watermarks, dedup, checkpoints | 10, 16, 15, 9 |
| Web crawler | politeness queues, URL-seen set | 23, 14 |
| Top-K / leaderboard | sketches vs exact counters | 12, S2, 13 |
| Key-value store | partitioning, quorum, consensus, storage model | 1, 2, 3, 7, 8, 24, 25 |
| Metrics / monitoring | time-series compression, recent-data tier | S1 |
| Estimation (all designs) | concurrency, scaling limits, fan-out latency | S11, S12, 11 |

## 1. The interview: process, evaluation, selection

### 1.1 How it is structured and evaluated

**Bottom line:** I found one employer page with real detail (Amazon). Everything on time split and level differences comes from ex-interviewers who now sell preparation. No source shows a company rubric. Say "commonly described as", and attribute.

#### Source 1: Amazon, SDE II interview prep (official, hiring side)
- https://www.amazon.jobs/content/en/how-we-hire/sde-ii-interview-prep (redirects to atoz.amazon; checked 2026-12-25; undated)
- Reliability: high for process, thin on criteria
- Online assessment includes "20 minutes of Systems Design scenarios". The loop is four 55-minute interviews.
> "At Amazon, designing software systems is unique due to our size and speed of change. Expect at least one question on software systems design."
> "Your interviewer will ask questions related to your design, and you should ask questions to complete and validate your design."

#### Source 2: Evan King, Hello Interview, expectations at each level
- https://www.hellointerview.com/blog/the-system-design-interview-what-is-expected-at-each-level ; undated on page. Author: co-founder of Hello Interview, former Meta staff engineer; says he ran well over a hundred interviews there. Commercial prep site.
- Three axes: breadth, depth, proactiveness.

| | Mid | Senior | Staff+ |
|---|---|---|---|
| Breadth | tested, fundamentals probed | assumed unless you reveal a gap | assumed |
| Depth | limited, "academic lens" acceptable | go deep in around 2 places, from experience | several areas, may teach the interviewer |
| Who drives | candidate early, interviewer later | candidate mostly | candidate almost throughout |

> "I want to see you go deep in around 2 places, demonstrating this practical experience."
> "At this level, candidates should guide the early parts of the interview, focusing on gathering requirements, designing APIs, outlining schemas, and developing a high-level design."
> "They are expected to lead almost the entire interview, demonstrating a deep understanding of the system's complexities and navigating through them with expertise."

#### Source 3: Hello Interview, Delivery Framework
- https://www.hellointerview.com/learn/system-design/in-a-hurry/delivery ; published 2024-07-07. This is the closest published match to the book's own structure.
- Split: requirements ~5 min, core entities ~2, API ~5, optional data flow ~5, high-level design ~10-15, deep dives ~10. Sum 32-42 minutes, i.e. a 45-minute slot minus introductions [my sum].
> "The easiest way to sabotage your chances of getting an offer in your system design interview is to fail to deliver a working system. This is the most common reason that mid-level candidates fail these interviews"
> "The degree to which you're proactive in leading deep dives is a function of your seniority."
> "it's your job to identify and prioritize the top 3"

#### Source 4: Swizec Teller, "Why system design is my favorite interview"
- https://swizec.com/blog/why-system-design-is-my-favorite-interview/ ; 2024-12-18. Individual interviewer, "over 100 of these interviews".
> "If a candidate never says "I don't know" in a system design interview that's a yellow flag."
> "Does the candidate look at your scale numbers and design an appropriate system? Or do they rush to building the biggest baddest system they've read about online?"

#### Source 5: interviewing.io, "A Senior Engineer's Guide to the System Design Interview"
- https://interviewing.io/guides/system-design-interview ; 2022-09-27. Commercial, written with ex-FAANG interviewers.
> "In junior system design interviews, the interviewer expects to drive the interview, but as you reach senior levels the expectation shifts to the interviewee."

#### Source 6: Gergely Orosz, Pragmatic Engineer
- https://blog.pragmaticengineer.com/preparing-for-the-systems-design-and-coding-interviews/ ; 2021-03-03. Former Uber engineering manager.
> "Expectations are very different for an "entry-level" senior position than it is for staff or above positions."

#### Source 7: Fahim ul Haq, HackerNoon, on Meta system design interviews
- https://hackernoon.com/lite/i-led-dozens-of-meta-system-design-interviews-heres-the-right-way-to-prep ; 2024-08-05. Author runs Educative (prep vendor).
> "Your interview will be approximately 45 minutes long, with 5 minutes for introductions. You should budget no more than 30 minutes for the design process so you can have enough time for discussion at the end."

**Conflict to note:** Source 3 gives requirements-to-deep-dive about 32-42 minutes; Source 7 caps design at 30. Swizec and interviewing.io talk of an hour. The book should present one split as *its* split.

#### Source 8: Google SRE Workbook, ch. 12 "Introducing Non-Abstract Large System Design"
- https://sre.google/workbook/non-abstract-design/ (2018). Not interview advice, but the best primary model for "estimate, then iterate". It designs an ad click-through-rate system, so it doubles as the ad-aggregation chapter's source.
- Questions: Is it possible? Can we do better? Is it feasible? Is it resilient?
- Worked arithmetic: (5 x 10^5 queries/s) x (8.64 x 10^4 s/day) x (2 x 10^3 bytes) = 86.4 TB/day; 2,500 HDDs at 200 IOPS if one write per log entry; batches fail because a query and its click can land in different batches.
> "If a logged query is in batch 1, and its click is in batch 2, the click and query will never be joined."

### 1.2 Which designs get asked: evidence and its limits

#### Best available signal: Hello Interview "Most commonly asked" lists [SURVEY-like, self-reported] V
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
- [Community] Ticket booking: 6 of 8, across Meta, Amazon and Google. The strongest single case for a chapter.
- [Community] Top-K or trending: 3. Ad click aggregator: 3 (all Meta). Leaderboard: 3 (all Meta; a top-K relative). LeetCode/online judge: 3 (all Meta).
- [Community] Chat (Chat/Messaging, Slack): 2. Distributed cache (nearest to a key-value store): 2.
- [Community] URL shortener, Uber, YouTube, notifications, payments, Instagram (nearest to news feed): 1 each. GitHub Actions is close to a job scheduler: 1.
- [Community] **Not in any of these top fives: rate limiter, news feed by name, web crawler, typeahead, key-value store by name.** This does not show they are rarely asked; the lists stop at five.

Limits: the [questions index](https://www.hellointerview.com/community/questions) says reports are shared by its users and showed 15,050 total reports (P), covering all question types. Per-question counts were not visible. Users self-select, Meta is over-represented in prep culture, levels in one company are not independent samples, and the site sells preparation. The Meta E5 guide has a separate Product Architecture list: LeetCode, Top K Songs Widget for Spotify, Price Drop Tracker, Instagram Auction, Ticket Booking.

#### Forum reports [EXPERIENCE] P
- [Community] Blind, 2024-06-21 on, [Meta E6 question thread](https://www.teamblind.com/post/meta-e6-system-design-interview-questions-qquump5y). The post lists ad click aggregator, news feed, leaderboard, Uber, Twitter search, LeetCode with leaderboard, Ticketmaster, top K, YouTube, Yelp. Replies add Messenger, live comments, proximity service, street view. One replier reports getting Ticketmaster; another asks whether anyone has seen a web crawler.
- [Community] Blind, 2023-10-01 on, [E6 retry thread](https://www.teamblind.com/post/what-to-do-different-for-e6-system-design-at-meta-vge10vyj). The poster reports proximity service, memcache, messenger and Ticketmaster, and says Ticketmaster was the round that failed.

#### What study material treats as canon (supply, not demand) V
Repository contents show what people practise, not what is asked. Stars read 2026-12-25.
- [Community] [donnemartin/system-design-primer](https://github.com/donnemartin/system-design-primer), 381,395 stars. Worked solutions: Pastebin/Bit.ly, Twitter timeline and search, web crawler, Mint.com, social graph, key-value store for a search engine, sales rank, scaling on AWS.
- [Community] [ashishps1/awesome-system-design-resources](https://github.com/ashishps1/awesome-system-design-resources), 44,091 stars. Lists URL shortener, autocomplete, key-value store (easy); WhatsApp, notification service, job scheduler, rate limiter, payment system (medium); Uber, Dropbox, ticket booking, web crawler (hard).
- [Community] [karanpratapsingh/system-design](https://github.com/karanpratapsingh/system-design), 47,560 stars.

#### What this supports for selection
- [Community] Defensible on reports: ticket booking, top-K, ad-click aggregation, chat, payments, ride-hailing, notifications/jobs, URL shortener.
- [Community] Defensible on teaching value and canon, **not** on frequency data found here: rate limiter, news feed, crawler, typeahead, key-value store.
- [Community] Safe wording: "commonly reported by candidates on one large prep site". Avoid "the most asked questions".

### 1.3 Recurring pains (chapter-opening material)

#### Pattern 1: "Just use Postgres" is right, and fails the interview
- [Community] HN `nojvek`, 2024-05-20, [40420521](https://news.ycombinator.com/item?id=40420521) [EXPERIENCE] V: "I failed a system design interview for saying use postgres for the whole solution."
- [Community] HN `tyre`, 2026-03-04, [47247677](https://news.ycombinator.com/item?id=47247677) [EXPERIENCE, second-hand: the commenter's cofounder, Stripe acquihire] V: "He got the prompt, asked questions about throughput requirements (etc.), and said, “okay, I’d put it all in Postgres.” He was correct! Postgres could more than handle the load." It continues that he was told he had failed, then "They made him do it again and he passed." Names a real executive in the original; leave the name out.
- [Community] HN `vrosas`, 2026-03-04, [47247529](https://news.ycombinator.com/item?id=47247529) [EXPERIENCE] V: "I have 100% failed interviews by giving that answer when their definition of scale was 10,000!!!! req/sec."
- [Community] The opposite outcome, HN `domk` (interviewer), 2026-03-04, [47246968](https://news.ycombinator.com/item?id=47246968) V: "The top ever performance was someone who answered that by estimating that even at max theoretical scale, all you need a medium sized server and Postgres."
- [Community] How to say it, HN `danenania`, 2026-03-04, [47249404](https://news.ycombinator.com/item?id=47249404) V: "The correct answer is “Postgres would handle it, but if it needed to scale even higher, I’d…”"
- [Community] Why the bare answer fails, HN `Aurornis`, 2026-03-04, [47248608](https://news.ycombinator.com/item?id=47248608) V: "Saying “just use Postgres” and then providing no explanation for why you believe Postgres is sufficient for the job, a general explanation of what type of hardware and architecture you’d use, and other details is not answering the question."
- [Community] Community diagnosis: the prompt tests reasoning, but many interviewers do not say so, and some mark simplicity as ignorance.

#### Pattern 2: Real experience can score below rehearsed structure
- [Community] HN `ditonal`, 2023-03-02, [35001675](https://news.ycombinator.com/item?id=35001675) [OPINION] V: "the senior engineer might miss several important points on despite having the experience because they didn’t understand all the unwritten rules of the song and dance."
- [Community] HN `ldjkfkdsjnv`, 2023-03-03, [35006298](https://news.ycombinator.com/item?id=35006298) [OPINION] V: "Interviewers are looking for memorized answers from the same few prep materials."
- [Community] HN `blowski`, 2023-03-02, [35002523](https://news.ycombinator.com/item?id=35002523) [EXPERIENCE] V: "I’ve seen first hand people hired who’ve aced the system design interview but then fail to get much done."
- [Community] HN `gwbas1c`, 2023-03-03, [35004314](https://news.ycombinator.com/item?id=35004314) V: "Are these interviews turning into a "can you regurgitate some memorized information" formality?"

#### Pattern 3: The scale in the prompt is not the scale at work
- [Community] HN `strken`, 2026-02-06, [46908556](https://news.ycombinator.com/item?id=46908556) [EXPERIENCE] V, on proposing Redis for auth rate limiting where the largest installation had 20 concurrent users: "It's a ridiculous suggestion based purely on rote whiteboard interview cramming. Stick a token_bucket table in Postgres."
- [Community] HN `anivan_`, 2026-05-12, [48107130](https://news.ycombinator.com/item?id=48107130) V: "While the interview asks for 1160, the real systems have only 93 writes/s." See section 1.7 for the arithmetic.
- [Community] HN `Guid_NewGuid`, 2023-05-04, [35813779](https://news.ycombinator.com/item?id=35813779) [OPINION] V, on the URL shortener: "Rational first pass but wrong Answer: Have a monolith that chucks the URL in the database."

### 1.4 What interviewers say

#### Why candidates fail
- [Community] Calvin Barker (named public blog), 2025-12-22, ["Reflections and rantings from a system design interviewer"](https://www.calvinbarker.com/blog/reflections-and-rantings-from-a-system-design-interviewer) [OPINION] V:
  - Rigid frameworks: "candidates following its delivery framework tend to come up with better solutions than those who don't", yet some struggle "to deviate from the framework if I ask certain follow-up questions".
  - Needless complexity: "I need to figure out how much I can trust you to avoid needless complexity in my already-complex systems."
  - Other complaints (summary): no research on the company, not starting from the customer, ignoring cost.
- [Community] HN `moandcompany` (says former Google interviewer, L6+), 2023-03-03, [35004497](https://news.ycombinator.com/item?id=35004497) V: "When a candidate has a particular solution in mind for the presented problem, they better be prepared to explain and justify why."
- [Community] HN `tyre` (says has run many of these), 2026-08-29, [49492485](https://news.ycombinator.com/item?id=49492485) V: "the "I used these tools at my last job so I will use them for this completely different problem" is bamboozling."
- [Community] HN `blowski`, 2024-07-23, [41045130](https://news.ycombinator.com/item?id=41045130) V: "I interviewed somebody who was adamant they could prevent double-booking by polling an end-point and storing the state in Redux. Fantastic JavaScript skills, terrible knowledge of databases."
- [Community] Hello Interview, [In a Hurry introduction](https://www.hellointerview.com/learn/system-design/in-a-hurry/introduction) P: too little requirement gathering, getting stuck on one part, ignoring scale, weak grasp of core concepts, and arguing with feedback.

#### Mid, senior, staff [OPINION]
- [Community] Hello Interview (same page) P: mid-level candidates cover the basics without much depth; seniors move through the basics fast and spend the time on deep dives; staff interviews are described as different in kind.
- [Community] HN `moandcompany`, [35004497](https://news.ycombinator.com/item?id=35004497) V: "senior-level employees are expected to navigate through and resolve ambiguity."
- [Community] Blind, a self-described former Meta interviewer, 2023-11-18, [E6 thread](https://www.teamblind.com/post/what-to-do-different-for-e6-system-design-at-meta-vge10vyj) P: at E6 the candidate should clarify requirements, estimate, and do high- and low-level design without being prompted. The poster adds a benchmark: teach the interviewer two or three new ideas in 40 minutes.
- [Community] Barker V: ignoring money is "likely most relevant for differentiating between senior and staff candidates".
- [Community] HN `TotoHorner`, 2022-09-11, [32797652](https://news.ycombinator.com/item?id=32797652) V, on book-perfect answers: "If it's senior+ then yeah you might expect more."
- [Community] Limit: no rubric from an employer was found. These are individual views.

#### Interviewers who changed the format
- [Community] HN `rednerrus`, 2023-03-02, [35000034](https://news.ycombinator.com/item?id=35000034) V: "We ask people to diagram something technical they understand well and the team digs in and asks questions to understand depth and breadth of the candidates understanding."
- [Community] HN `wpietri`, 2026-03-04, [47254135](https://news.ycombinator.com/item?id=47254135) V: "it's much easier to train somebody on how to scale a basic system up in response to need than it is to get somebody who favors complexity to cut it back."

### 1.5 Memorised answers

- [Community] **Fair game.** HN `akg_67`, 2022-09-11, [32797655](https://news.ycombinator.com/item?id=32797655) V: "Canned questions deserve canned answers."
- [Community] HN `jstx1`, 2022-09-11, [32797814](https://news.ycombinator.com/item?id=32797814) V: "But it would be ridiculous to penalize people for preparing."
- [Community] **Meaningless signal.** HN `mlthoughts2018`, 2018-07-31, [17657676](https://news.ycombinator.com/item?id=17657676) V: "If someone looks good on a design question about e.g. a Twitter clone, it doesn’t tell you much."
- [Community] **Cannot be memorised, by design.** `moandcompany`, [35004497](https://news.ycombinator.com/item?id=35004497) V: "There are no specific "correct" answers. There is no book of solutions to be memorized for such questions."

### 1.6 AI assistants and design rounds, 2025-2026

- [Community] **[SURVEY]** interviewing.io, ["How is AI changing interview processes?"](https://interviewing.io/blog/how-is-ai-changing-interview-processes-not-much-and-a-whole-lot), 2025 V: "About a third of FAANG interviewers said that they’ve actually caught someone cheating during an interview, and 81% said that they suspected that candidates are using AI to cheat." 50% of FAANG interviewers predicted a return to in-person. An October 8, 2025 edit reports Google finishing an in-person pilot. **Small sample: 67 responses, 52 from FAANG.** Respondents come from the company's own interviewer pool and users, and it sells mock interviews. The survey is mainly about **algorithmic** rounds.
- [Community] **[EXPERIENCE]** Pragmatic Engineer, ["How GenAI changes tech hiring"](https://newsletter.pragmaticengineer.com/p/how-genai-changes-tech-hiring) V, a named engineering director: "During system design interviews, candidates type on a second monitor and read off responses in a robotic voice." The same article predicts more weight on system design.
- [Community] **[EXPERIENCE]** Barker, 2025-12-22 V: "Reducing yourself to an LLM's mouthpiece without sharing your own thoughts signals that you likely won't come up with novel solutions".
- [Community] **Kept AI out of this round:** HN `dakiol`, 2026-03-17, [47415788](https://news.ycombinator.com/item?id=47415788) V: "We keep the usual systems design interview in which usage of AI is not needed (or at least we don't allow it".
- [Community] **The opposite:** HN `stack_framer`, 2025-12-27, [46405147](https://news.ycombinator.com/item?id=46405147) V: "I once had an interviewer tell me I wouldn't be advancing to the next round because I didn't use enough AI."
- [Community] **Coding round changed, design round did not:** HN `sdevonoes`, 2026-08-31, [49508981](https://news.ycombinator.com/item?id=49508981) V: "The only difference is that in the Live coding session they now allow AI to be used."
- [Community] **Split on whether design resists cheating:** Blind, 2025-11-14, [thread](https://www.teamblind.com/post/will-system-design-be-more-important-tgqt2q58) P. Some say it is harder to game; one commenter claims ChatGPT got them through a design round.
- [Community] **Content shift [OPINION]:** DEV `topuzas`, 2026-08-31, [post](https://dev.to/topuzas/i-stopped-memorizing-system-design-answers-heres-what-actually-got-me-through-interviews-in-2026-2p8b) V: "Vague scaling answers that don’t reason about cost per request read as junior now". The author also sees AI features as follow-ups in ordinary prompts, and operations graded openly. One person's view.
- [Community] **What the evidence supports:** suspicion of cheating is widespread; design rounds persist; some employers ban AI there and some expect it. **What it does not:** any measured change in how often design rounds are used, their pass rate, or their questions. A staffing blog's figure that about half of senior loops have an ML question is a single recruiter's estimate and is left out.

### 1.7 Estimation: useful or theatre?

- [Community] **Mostly theatre.** Hello Interview's delivery framework, as quoted in Barker's post V: "Many candidates will calculate storage, DAU, and QPS, only to conclude, "ok, so it's a lot. Got it." As interviewers, we gain nothing from this except that you can perform basic arithmetic." It advises calculating only when the result will directly influence the design.
- [Community] **Useful, because it can remove components.** Barker V: "calculations should always directly influence your design" and "Just use realistic powers of 10 for your values and consider what happens with 10x growth."
- [Community] **It depends on the company.** HN `lazyant`, 2023-03-05, [35031626](https://news.ycombinator.com/item?id=35031626) [EXPERIENCE] V: "At Google they hate if you use a particular product to solve your problem and everything needs to be backed up by numbers". Same comment: "I've never seen anyone take one estimates about servers by computing processing (CPU/RAM) needed."
- [Community] The two camps agree more than they appear to: a number is worth computing when it changes a decision.
- [Community] **Worked example for the book.** ["Sane Engineer" URL shortener post](https://saneengineer.com/posts/2026-02-10-url-shortener/index.html), 2026-02-10 [MEASURED benchmark + DERIVED load] V. Interview prompt: 100 million URLs/day, about 1160 writes/s. Bitly's own marketing figures: 256M links and QR codes a month, 10 billion+ clicks and scans a month, which the author turns into 93 writes/s and 3820 reads/s. The author reports 2540 writes/s on a home NAS and 15900 on PostgreSQL on AWS, with 3 billion pre-filled rows ([HN comment](https://news.ycombinator.com/item?id=48107130)).
  - Check before use: 256M over 30 days is about 99/s; the author rounds to 8M/day first. These are averages, not peaks. The post also gives 365 TB for 365 billion records at 100 characters; at 1 byte per character that is **36.5 TB**. A real tenfold slip, useful in an estimation chapter.
- [Community] HN `rgoulter`, 2023-09-10, [37452475](https://news.ycombinator.com/item?id=37452475) V: "If you don't know the distribution of requests, assuming a constant rate simplifies calculations". The thread shows a novice asking what counts as a lot of traffic, a good reader proxy.

[Synthesis] The book's own estimation step can take the common ground: compute a number only when it can change a decision, and let it remove boxes as well as add them. Three devices are sourced: the Google CTR walkthrough (1.1, Source 8), Little's Law and the Universal Scalability Law below.

**[Paper S11] Little's Law as Viewed on Its 50th Anniversary** (Little, Operations Research 2011)

- **Use:** L = λW turns arrival rate and latency into concurrency: connections, threads, in-flight jobs.
  > "Little's Law says that the average number of items in a queuing system, denoted L, equals the average arrival rate of items to the system" (PDF p.1)
- **Numbers:** **Derived:** 10,000 requests/s x 0.05 s average = 500 in flight.
- **Avoid:** It relates averages, not percentiles, so do not plug in p99. Throughput and latency must cover the same boundary and period. It does not predict latency under load.

**[Paper S12] A General Theory of Computational Scalability Based on Rational Functions (USL)** (Gunther, arXiv 2008, preprint)

- **Use:** C(p) = p / (1 + σ(p-1) + κp(p-1)). Contention σ causes a plateau; coherency κ makes throughput fall past p* = sqrt((1-σ)/κ).
  > "The key distinction is that, unlike (2), (5) possesses a maximum at" (PDF p.3)
- **Numbers:** **Derived:** σ = 0.03 and κ = 0.0001 give a peak near p = 98.
- **Avoid:** It is a fitted model. Parameters must come from measurements, and extrapolating far beyond them is unsafe.

### 1.8 Practitioner heuristics (all [OPINION])

1. State the simple design, say what load it holds, then name the first thing that breaks (`danenania`, `Aurornis`).
2. Compute a number only if it can change a decision, and let it remove boxes as well as add them (Barker vs Hello Interview).
3. Prefer one atomic statement in the store to a distributed lock around it (`jroseattle`, antirez, `krishanu_das`).
4. If a lock guards correctness, the resource must be able to reject a stale holder (Kleppmann; `computerfan494`).
5. Assume at-least-once; make the effect idempotent; tie the key to the user's intent, not the HTTP attempt (`fizwhiz`, `celticmusic`).
6. Every reconnect and retry needs backoff and jitter (`jtokoph`, `Doxin` [42852190](https://news.ycombinator.com/item?id=42852190)).
7. Polling the table is the truth; notifications only reduce latency (`saltcured`).
8. Pool connections before replacing the database (garbagecollected.io).

## 2. Reference numbers

State the conditions with every number. "Checked" means 2026-12-25 unless another date is given.

### 2.1 Latency, orders of magnitude

Source for the whole table: sirupsen/napkin-math README, https://github.com/sirupsen/napkin-math (author Simon Eskildsen). Measured Oct-Nov 2026, averaged over GCP C4, AWS m8i and m8g, 48 vCPU each. Blob storage rows measured March 2026.

> "Below are numbers rounded for memorization, not faux precision."
> "Most cells are one run per machine, so trust the order of magnitude more than the digit."

| Operation | Latency | Conditions |
|---|---|---|
| L1 cache read | 2 ns | 64 B, 1 thread |
| L3 cache read | 50 ns | 64 B, 1 thread |
| Memory random read | 150 ns | 64 B, 1 thread |
| Local SSD random read | 200 us | 8 KiB, 1 thread |
| Local SSD sequential durable write | 40 us | 8 KiB, pwrite + fdatasync into a preallocated file |
| Network disk (zonal) random read | 1 ms | 8 KiB (Hyperdisk, EBS) |
| Network disk (zonal) durable write | 1 ms | 8 KiB |
| Network, same zone | 250 us | 32 KiB |
| Network, cross-zone | 1 ms | 64 KiB |
| Network, cross-region, same continent | 50 ms | 1 MiB |
| Network, cross-Atlantic | 100 ms | 1 MiB |
| Network, US to Singapore | 200 ms | 1 MiB |
| Cache get (Memcached, Redis) | 25 us + 1 RTT | server time only; the RTT dominates |
| Primary-key query (MySQL, Postgres) | 40 us + 1 RTT | server time only, i.e. data in memory [inference] |
| TLS 1.3 handshake | 300 us + 1 RTT | CPU |
| Blob storage read, regional | 100 ms | 128 KiB |
| Blob storage write, regional | 200 ms | 128 KiB |
| HDD random read | 25 ms | 256 KiB |

Useful teaching point: on this table (section 2.1) a cache get (25 us + RTT) and an in-memory primary-key lookup (40 us + RTT) are nearly the same at the client. A cache buys *throughput and protection of the primary*, not a large latency win on simple point reads [my inference from the two rows].

Cross-checks:
- AWS, S3 user guide (checked): small-object latency "roughly 100-200 milliseconds".
  > "These applications can achieve consistent small object latencies (and first-byte-out latencies for larger objects) of roughly 100–200 milliseconds."
  https://docs.aws.amazon.com/AmazonS3/latest/userguide/optimizing-performance.html
- AWS EBS guide (checked): general-purpose volumes are "single-digit millisecond"; the provisioned-IOPS io2a class is designed for an average under 500 us at 16 KiB. https://docs.aws.amazon.com/ebs/latest/userguide/general-purpose.html
- Hello Interview, "Numbers to Know" (2026; prep site, secondary): "sub-1ms within a single AZ, 1-2ms across AZs in the same region, and 50-150ms cross-region". https://www.hellointerview.com/learn/system-design/core-concepts/numbers-to-know
- AWS says AZs are up to 60 miles (about 100 km) apart (paraphrase). https://docs.aws.amazon.com/whitepapers/latest/aws-fault-isolation-boundaries/availability-zones.html
- The old list (Dean/Norvig, c. 2012) gives 500 us for a same-datacenter round trip; I did not fetch the original.

### 2.2 Throughput per node

| System | Number | What it measures / conditions | Source, date |
|---|---|---|---|
| PostgreSQL (RDS db.m8gd.4xlarge, 16 vCPU/64 GB, gp3 16K IOPS) | 8,133 TPS at ~100 GB; 5,092 TPS at ~500 GB | pgbench TPC-B-like read-write transactions (several statements each), 256 clients, default config, HA off, PG 17/18 | ClickHouse PostgresBench, 2026-07-10. Vendor benchmarking its own product; RDS is a competitor row |
| PostgreSQL on local NVMe (m8gd.4xlarge, 16 vCPU/64 GB) | 28,668 TPS at ~100 GB; 26,328 at ~500 GB | same test | same (this is the vendor's own service) |
| PostgreSQL small (4 vCPU/16 GB, RDS) | 4,882 TPS at ~100 GB, avg 52 ms | same test | same |
| PostgreSQL tiny (RDS db.t4g.medium, 2 vCPU/4 GB, PG 16) | 1,080 TPS write (4 clients); 416 TPS with **1** client (2.41 ms per commit); 13,261 TPS SELECT-only (8 clients) | pgbench; `synchronous_commit = on` | Hostim, 2026-07-07. Vendor, competitor row |
| PostgreSQL at the extreme | "millions of QPS", 1 primary + nearly 50 read replicas | read-heavy, fleet total, not per node | OpenAI, 2026-01-22 |
| Redis | 180,180 SET/s without pipelining; 1,536,098 SET/s with 16-command pipelining | redis-benchmark sample output in the docs. The pipelined run was on a MacBook Air 11", so the hardware is old; use as ratio, not absolute | Redis docs, checked |
| Valkey 8.0 | 1.19M SET/s, avg 0.542 ms (Valkey 7.2: 360K, 1.792 ms) | 8 I/O threads, 3M keys, 512 B values, 650 clients, persistence off. Part 1 says c7g.16xlarge, part 2 says c7g.4xlarge (16 cores) | Valkey blog, 2024-08-05 and 2024-09-13 |
| Valkey 9 cluster | 1 billion SET/s over 2,000 nodes | cluster total on r7g.2xlarge (8 cores) = ~500K/s per shard primary at most [my division; replicas are included in the node count] | Valkey blog, 2025-10-20 |
| Kafka (3 brokers, 6 cores, 6 SATA disks, **1 GbE**) | 2,024,032 records/s (193 MB/s) with 3 producers, 3x async replication; 421,823 records/s with 1 producer, 3x sync replication | 100-byte records; **cluster** total, network-bound | LinkedIn (Jay Kreps), 2014-04-27. Old hardware |
| Kafka (3 brokers, i3en.2xlarge, 8 vCPU, 2 NVMe) | 605 MB/s peak; p99 5 ms at 200 MB/s | cluster total, 1 KB messages, 3x replication, `acks=all`, `min.insync.replicas=2`; fsync off (Kafka default) | Confluent benchmark page, undated. Vendor; still used ZooKeeper, so pre-4.0 |
| DynamoDB | 89.2M requests/s peak, single-digit ms | service-wide, Amazon Prime Day 2021 (66 h) | USENIX ATC 2022 abstract |

Quotes:
> "Throughput increased by approximately 230%, rising from 360K to 1.19M requests per second compared to Valkey 7.2"
https://valkey.io/blog/unlock-one-million-rps/
> "Every transaction waits for a WAL flush (synchronous_commit = on is the default), so it mostly measures storage fsync latency."
https://dev.to/pavel-hostim/postgresql-benchmark-aws-rds-vs-hostim-vs-self-hosted-on-hetzner-2026-202

URLs: https://clickhouse.com/blog/postgresbench , https://redis.io/docs/latest/operate/oss_and_stack/management/optimization/benchmarks/ , https://valkey.io/blog/unlock-one-million-rps-part2/ , https://valkey.io/blog/1-billion-rps/ , https://engineering.linkedin.com/kafka/benchmarking-apache-kafka-2-million-writes-second-three-cheap-machines , https://developer.confluent.io/learn/kafka-performance/ , https://www.usenix.org/conference/atc22/presentation/elhemali , https://openai.com/index/scaling-postgresql/

**Suggested planning ranges for the book's estimates (my synthesis, label as rule of thumb):** Postgres primary, simple writes: low thousands to ~10K+ TPS on network disk, ~25K+ on local NVMe with 16 vCPU. Contended single row: bounded by commit latency, i.e. hundreds per second (416 TPS for one serial committer above). Redis/Valkey: ~100K+ ops/s without pipelining, up to ~1M with I/O threads or pipelining. Kafka: hundreds of MB/s per 3-broker cluster.

**[Merge note]** Valkey 9 row: 1 billion over 2,000 nodes is 500K/s per node *on average*. Because the node count includes replicas, the rate per shard **primary** is higher than that, not "at most" 500K. Print only the cluster total and node count unless the shard count is checked.

**[Merge note]** DynamoDB row: the web notes call 89.2M/s "service-wide", but the paper, read in full, says it is traffic from Amazon systems (section 6, item 2). Use the paper's wording.

**Postgres figures from single authors [Community, MEASURED]** measure other things, so do not put them in one column with the TPC-B rows: 2,540 URL inserts/s on a home NAS and 15,900/s on AWS (1.7); pub-sub and queue rates by instance size, ~375 jobs/s on 1 CPU (3.4).

### 2.3 PostgreSQL facts

- Current: 19.0 (2026-11-19), 18.7, 17.12, 16.16, 15.20 supported; PG 14 reached end of life 2026-11-12. https://www.postgresql.org/support/versioning/
- `max_connections` default "typically 100 connections". https://www.postgresql.org/docs/current/runtime-config-connection.html
- PgBouncer effect at OpenAI: average connection time 50 ms to 5 ms in their benchmark.

### 2.4 Amazon S3

| Limit | Value | Source |
|---|---|---|
| Max object size | 48.8 TiB (announced as "50 TB") | qfacts page; What's New Dec 2025 |
| Parts per upload | 10,000 | qfacts |
| Part size | 5 MiB to 5 GiB; no minimum on last part | qfacts |
| Use multipart from | 100 MB (recommendation) | qfacts |
| Request rate per **partitioned prefix** | at least 3,500 PUT/COPY/POST/DELETE or 11,000 GET/HEAD per second | user guide; What's New Nov 2026 |
| Scaling behaviour | gradual; 503 Slow Down while S3 repartitions | user guide |
| Consistency | strong read-after-write for PUT and DELETE, all regions | user guide |
| Presigned URL lifetime | up to 7 days (SigV4, IAM user); with temporary credentials it dies with the credentials | user guide |

> "Amazon S3 supports at least 3,500 PUT/COPY/POST/DELETE or 11,000 GET/HEAD requests per second per partitioned prefix and automatically scales to higher request rates as your traffic grows."
> "Scaling of partitioned prefixes happens gradually and is not instantaneous. While Amazon S3 is scaling to your new higher request rate, you might see some 503 (Slow Down) errors."
https://docs.aws.amazon.com/AmazonS3/latest/userguide/optimizing-performance.html
> "Amazon S3 now supports at least 11,000 GET/HEAD requests per second per partitioned prefix, up from 5,500, for general purpose buckets."
https://aws.amazon.com/about-aws/whats-new/2026/11/amazon-s3-increases-read-request-rate/ (third-party trackers date it 2026-11-20; some cached/translated AWS doc copies still say 5,500)
> "Amazon S3 increased the maximum object size to 50 TB, a 10x increase from the previous 5 TB limit."
https://aws.amazon.com/about-aws/whats-new/2025/12/amazon-s3-maximum-object-size-50-tb/
> "In general, a presigned URL expires when the credential you used to create it is revoked, deleted, or deactivated."
https://docs.aws.amazon.com/AmazonS3/latest/userguide/using-presigned-url.html
Limits table: https://docs.aws.amazon.com/AmazonS3/latest/userguide/qfacts.html

Arithmetic for examples: 10,000 parts x 5 GiB = 48.8 TiB. With 8 MiB parts the ceiling is ~78 GiB, so part size must grow with file size.

### 2.5 DynamoDB

| Limit | Value |
|---|---|
| Item size | 400 KB, attribute names included |
| Per-partition throughput | 3,000 read units/s and 1,000 write units/s |
| Read unit | 1 strongly consistent (or 2 eventually consistent) reads/s, item up to 4 KB |
| Write unit | 1 write/s, item up to 1 KB |
| Burst | up to 300 s of unused capacity |
| Default table quota | 40,000 RCU and 40,000 WCU (adjustable) |
| Query/Scan page | 1 MB per call |
| Transaction | 100 unique items, 4 MB, single region; transactional ops cost 2x units |
| TTL deletion | "within a few days", not on time |

> "Every partition in a DynamoDB table is designed to deliver a maximum capacity of 3,000 read units per second and 1,000 write units per second."
https://docs.aws.amazon.com/amazondynamodb/latest/developerguide/bp-partition-key-design.html
> "The maximum item size in DynamoDB is 400 KB, which includes both attribute name binary length (UTF-8 length) and attribute value lengths (again binary length)."
https://docs.aws.amazon.com/amazondynamodb/latest/developerguide/Constraints.html
> "DynamoDB automatically deletes expired items within a few days of their expiration time, without consuming write throughput."
https://docs.aws.amazon.com/amazondynamodb/latest/developerguide/TTL.html
Design consequence: do not release a seat hold by TTL deletion; compare the expiry timestamp in the condition expression. Write sharding with a key suffix: https://docs.aws.amazon.com/amazondynamodb/latest/developerguide/bp-partition-key-sharding.html

### 2.6 Amazon SQS

| Limit | Value |
|---|---|
| Message size | 1 MiB (was 256 KiB until Aug 2025) |
| Visibility timeout | default 30 s, 0 s to 12 h; extending does not reset the 12 h cap |
| Retention | default 4 days, 60 s to 14 days |
| Delay | 0 to 15 min |
| Batch | 10 messages |
| In flight, standard | ~120,000 |
| Standard throughput | "nearly unlimited" API calls/s |
| FIFO without high-throughput mode | 300 API calls/s per action (3,000 msg/s batched) per partition |
| FIFO high-throughput | up to 70,000 TPS non-batched, 700,000 msg/s batched in us-east-1, us-west-2, eu-west-1; lower elsewhere |
| FIFO dedup interval | 5 minutes |

> "The default visibility timeout for a message is 30 seconds. The minimum is 0 seconds. The maximum is 12 hours."
https://docs.aws.amazon.com/AWSSimpleQueueService/latest/SQSDeveloperGuide/quotas-messages.html
> "Extending the timeout doesn't reset this 12-hour limit."
https://docs.aws.amazon.com/AWSSimpleQueueService/latest/SQSDeveloperGuide/sqs-visibility-timeout.html
> "If you retry the SendMessage action within the 5-minute deduplication interval, Amazon SQS doesn't introduce any duplicates into the queue."
https://docs.aws.amazon.com/AWSSimpleQueueService/latest/SQSDeveloperGuide/FIFO-queues-exactly-once-processing.html
> "Amazon Simple Queue Service (Amazon SQS) has increased the maximum message payload size from 256 KiB to 1 MiB"
https://aws.amazon.com/about-aws/whats-new/2025/08/amazon-sqs-max-payload-size-1mib/

Consequence for the job-scheduler chapter: the 15-minute maximum delay means SQS alone cannot schedule "tomorrow 09:00"; a due-time store plus poller is needed (see Dropbox ATF, D34, section 5.9).

### 2.7 Kafka: version, ordering, exactly-once

- Versions (checked): 4.4.0 (2026-10-22), 4.3.2 (2026-10-23), 4.2.2 (2026-09-29). https://kafka.apache.org/community/downloads/
- Ordering is **per partition**; same key goes to the same partition. https://kafka.apache.org/44/getting-started/introduction/
  > "Events with the same event key (e.g., a customer or vehicle ID) are written to the same partition"
- Exactly-once covers Kafka-to-Kafka. External side effects need cooperation from the destination:
  > "Exactly-once delivery for other destination systems generally requires cooperation with such systems, but Kafka provides the primitives which makes implementing this feasible (see also Kafka Connect)."
  > "Otherwise, Kafka guarantees at-least-once delivery by default"
  > "Many systems claim to provide “exactly-once” delivery semantics, but it is important to read the fine print, because sometimes these claims are misleading"
  https://kafka.apache.org/44/design/design/
- Idempotent producer dedups **producer retries**, not application-level re-sends:
  > "To take advantage of the idempotent producer, it is imperative to avoid application level re-sends since these cannot be de-duplicated."
  https://kafka.apache.org/44/javadoc/org/apache/kafka/clients/producer/KafkaProducer.html
- Share groups:
  > "Queues for Kafka (KIP-932) is production-ready in Apache Kafka 4.2."
  Per-record ack and delivery counts, no per-partition exclusivity; dead-letter queues for share groups arrived later (KIP-1191). https://kafka.apache.org/44/getting-started/upgrade/

### 2.8 WebSocket connections per host

| Number | Conditions | Source, date |
|---|---|---|
| ~200,000 average per node, headroom to 400,000 | Netflix Pushy in production; previously autoscaled at 60,000. Hundreds of millions of concurrent connections in total, 300,000 messages/s | Netflix, 2024-09-10 |
| up to 500,000 live sessions per Erlang VM | Discord session servers, ~5M concurrent users | Discord, 2017-07-06 |
| 2,000,000 | Phoenix channels **benchmark**, one 40-core/128 GB box, mostly idle clients | Phoenix, Oct 2015 |
| over 2,000,000 TCP connections | WhatsApp, single server (FreeBSD/Erlang) | WhatsApp, 2012-01-06 |

> "we ended up with instances that handle an average of 200,000 connections per node, with breathing room to go up to 400,000 connections if we had to. This makes for a nice balance between CPU usage, memory usage, and the thundering herd when a device connects."
https://netflixtechblog.com/pushy-to-the-limit-evolving-netflixs-websocket-proxy-for-the-future-b468bc0ff658 (read via web.archive.org)
> "we are now able to easily push our systems to over 2 million tcp connections!!"
https://blog.whatsapp.com/1-million-is-so-2011 (read via web.archive.org)
> "An Erlang VM responsible for sessions can have up to 500,000 live sessions on it."
https://discord.com/blog/how-discord-scaled-elixir-to-5-000-000-concurrent-users
Phoenix: https://phoenixframework.org/blog/the-road-to-2-million-websocket-connections

Teaching point: benchmarks show millions; production runs at 10^5, because the limit is the blast radius of a reconnect storm, not sockets.

### 2.9 Redis / Valkey status

- Redis: latest 8.12.2 (2026-12-08), with maintained 8.10, 8.8, 8.6, 8.4, 8.2 lines. https://github.com/redis/redis/releases
- Valkey: latest 9.2.2 (2026-12-09); maintained 9.1, 9.0, 8.1, 8.0, 7.2 lines. https://github.com/valkey-io/valkey/releases
- License: up to 7.2 BSD-3-Clause; 7.4 RSALv2 or SSPLv1; 8+ adds AGPLv3.
  > "Redis 8 in Redis Open Source and later versions are available under our tri-license, allowing us to be both source-available and open source software."
  https://redis.io/legal/licenses/
- Valkey was launched by the Linux Foundation after the 2024 license change (paraphrase). https://www.linuxfoundation.org/press/linux-foundation-launches-open-source-valkey-community
- Durability default: AOF `everysec` can lose about one second.
  > "appendfsync everysec: fsync every second. Fast enough (since version 2.4 likely to be as fast as snapshotting), and you may lose 1 second of data if there is a disaster."
  https://redis.io/docs/latest/operate/oss_and_stack/management/persistence/

### 2.10 H3 cell sizes

| Resolution | Average cell area | Total cells |
|---|---|---|
| 5 | 252.90 km2 | 2,016,842 |
| 7 | 5.161 km2 | 98,825,162 |
| 8 | 0.737 km2 | 691,776,122 |
| 9 | 0.105 km2 | 4,842,432,842 |
| 10 | 0.015 km2 | 33,897,029,882 |

https://h3geo.org/docs/core-library/restable/ (checked)

### 2.11 Scale figures for estimation exercises

| Figure | What it is | Source, date |
|---|---|---|
| 300K timeline reads/s vs ~6,000 writes/s; 150M active users; 400M tweets/day | Twitter | High Scalability summary of a Twitter talk, 2013. Secondary source |
| ~500M posts/day; pipeline 5 billion runs/day, <1.5 s average, 220 CPU-seconds each | X For You timeline | X engineering, 2023-03-31 |
| >2 billion people, >1,000 candidate posts per user per day | Facebook News Feed ranking | Meta, 2021-01-26 |
| 120M messages/day; later trillions stored | Discord | 2017-01-13; 2023-03-06 |
| 1.4 billion jobs/day, peak 33,000/s | Slack job queue | 2017-12-06 |
| close to 1 trillion items/day | Meta FOQS | 2021-02-22 |
| 9,000 async tasks scheduled/s | Dropbox ATF | 2020-11-11 |
| $5.1M sales per minute at peak | Shopify merchants, Black Friday 2025 | 2026-05-12 |
| 5 billion ledger events/day; 300M transactions / $18.6B over BFCM 2023 [year inferred from the Feb 2024 date] | Stripe | 2024-02-16 |
| 500,000 queries/s, 10,000 ad clicks/s, 2 KB per log entry = 86.4 TB/day | **hypothetical** exercise numbers | Google SRE Workbook ch. 12 |

## 3. Cross-cutting patterns

### 3.1 Contention: locks, leases, optimistic checks

Used by: ticket booking, payments, job scheduler, ride matching.

[Synthesis] Order of preference the sources support: (1) one atomic conditional statement or a constraint in the store that owns the data; (2) optimistic version check when conflicts are rare; (3) row lock when conflicts are common and the critical section is short; (4) lease with an expiry **and** a token the resource checks, when work happens outside the database. A distributed lock alone is for efficiency, not correctness.

**[Paper 17] On Optimistic Methods for Concurrency Control** (Kung & Robinson, ACM TODS 1981)

- **Core claim:** When conflicts are rare, run without locks and validate before writing.
- **Decision it supports:** Version-checked updates for seat or inventory rows under normal load; a different approach (queue, reservation, single writer) for hot rows.
- **Quotes:**
  > "These methods are 'optimistic' in the sense that they rely for efficiency on the hope that conflicts between transactions will not occur." (PDF p.2)
- **Numbers:** A transaction has a read phase, a validation phase and possibly a write phase.
- **Misreadings to avoid:** Optimistic control is not generally faster. Under a flash sale for one seat, most attempts fail validation and retry, so useful work collapses. The paper's premise is low conflict.
- **Feeds:** ticket booking, payments balance updates.

**[Paper 22] Leases, and Chubby (sequencers, now called fencing tokens)** (Gray & Cheriton, SOSP 1989; Burrows, OSDI 2006)

- **Core claim:** A time-limited grant survives holder failure without manual cleanup. A holder that is paused or delayed can still act after expiry, so the protected resource must check a sequence number.
- **Decision it supports:** Job claims and seat holds use an expiry plus a monotonically increasing token that storage verifies.
- **Quotes:**
  > "A lease is a contract that gives its holder specified rights over property for a limited period of time." (PDF p.1)
  > "The recipient server is expected to test whether the sequencer is still valid and has the appropriate mode; if not, it should reject the request." (PDF p.5)
- **Numbers:** In the 1989 V-system workload, a 10 s term cut consistency traffic to 10% of the zero-term level at sharing degree 1.
- **Misreadings to avoid:** A lock with a timeout does not by itself guarantee mutual exclusion. The term "fencing token" does not appear in either paper; Chubby says "sequencer". Chubby is for coarse-grained locks held for perhaps hours or days, not per-request locks.
- **Feeds:** job scheduler, ticket booking, ride-hailing driver assignment.

**[Web D18] Martin Kleppmann, "How to do distributed locking"**, 2016-02-08 (date from URL). https://martin.kleppmann.com/2016/02/08/how-to-do-distributed-locking.html
> "In this context, a fencing token is simply a number that increases (e.g. incremented by the lock service) every time a client acquires the lock."

- [Community] **Against:** Kleppmann, [2016 post](https://martin.kleppmann.com/2016/02/08/how-to-do-distributed-locking.html). HN `tptacek`, 2016-02-09, [11066257](https://news.ycombinator.com/item?id=11066257) V: "when a sound system that relies on distributed locks fails, it doesn't silently corrupt data".
- [Community] **For:** antirez (Redis author), [reply post](http://antirez.com/news/101). On HN, 2016-02-09, [11066279](https://news.ycombinator.com/item?id=11066279) V: "When you have a way to avoid a mess when a race condition happens, it's better to avoid a distributed lock at all, to start with."
- [Community] **Common ground:** HN `computerfan494`, 2024-10-20, [41896517](https://news.ycombinator.com/item?id=41896517) V: "RedLock is not suitable for systems where correctness is paramount. It can get close, but it is not robust in all cases."
- [Community] **Skip the lock:** HN `jmull`, 2024-10-20, [41895002](https://news.ycombinator.com/item?id=41895002) V: "If you have something like what the article calls a fencing token, you don't need any locks." Contested in a reply by `bootsmann`, [41895382](https://news.ycombinator.com/item?id=41895382), for multi-node storage without a total order.
- [Community] **Advisory-lock trap:** HN `eknkc`, 2024-10-20, [41895577](https://news.ycombinator.com/item?id=41895577) V: "I just realised I never check if the db connection is still ok." For work outside the database, the lock may already be gone.

**[Web] Redis documentation** now recommends fencing tokens itself (quote and lock commands in 4.1).

**[Web PM7] AWS, "Summary of the Amazon DynamoDB Service Disruption in the Northern Virginia (US-EAST-1) Region"**, October 19-20, 2025. https://aws.amazon.com/message/101925/
- Two redundant DNS Enactors: the slow one checked freshness once at the start, stalled, then wrote an old plan over a new one; the other's clean-up deleted that plan and with it all IPs of the regional endpoint. DynamoDB impact 11:48 PM to 2:40 AM PDT; EC2 launches and NLB until the next afternoon.
> "The check that was made at the start of the plan application process, which ensures that the plan is newer than the previously applied plan, was stale by this time due to the unusually high delays in Enactor processing."
> "At this point, DWFM had entered a state of congestive collapse and was unable to make forward progress in recovering droplet leases."
- Lesson: exactly the fencing-token problem (D18); compare the version *at write time*. Second half: lease renewals that time out before completing re-queue themselves.

### 3.2 Idempotency and "exactly-once"

Used by: payments, ticket booking, chat, notifications and jobs, ad clicks.

[Synthesis] Delivery is at-least-once; the design makes the *effect* happen once. That needs a key chosen by the caller, a record of the key stored atomically with the effect, and a policy for in-flight, mismatched and expired keys. Stripe and Airbnb implementations are in 5.6, the HTTP draft in 4.6, Kafka's limits in 2.7.

**[Paper 20] End-to-End Arguments in System Design** (Saltzer, Reed & Clark, ACM TOCS 1984)

- **Core claim:** Reliability functions placed in lower layers cannot be complete, because only the endpoints know what correct means. Lower-layer versions are performance optimisations.
- **Decision it supports:** Carry an idempotency key from the client to the final write, whatever the broker promises. Send application-level acknowledgements in chat.
- **Quotes:**
  > "The function in question can completely and correctly be implemented only with the knowledge and help of the application standing at the end points of the communication system." (PDF p.2)
- **Numbers:** None.
- **Misreadings to avoid:** It does not say lower layers should do nothing. The authors allow partial lower-layer versions as a performance enhancement.
- **Feeds:** payments, chat, file upload checksums.

**[Paper 18] Life beyond Distributed Transactions, and Idempotence Is Not a Medical Condition** (Helland, CIDR 2007; Helland, ACM Queue 2012)

- **Core claim (a):** At very large scale, assume each transaction covers one entity. Entities talk by at-least-once messages and remember per-partner state, so business logic becomes tentative operations, confirmations and cancellations.
- **Core claim (b), not read in full:** Messages are lost and retried, so receivers must expect repeats; an idempotent operation has the same effect done once or many times. Taken from search excerpts because ACM blocked access.
- **Decision it supports:** Draw aggregate boundaries at what must change atomically. Keep a processed-message record inside the same transaction as the effect.
- **Quotes (a):**
  > "In a world where atomic transactions are not a possibility, tentative operations are used to negotiate a shared outcome." (PDF p.4)
  > "For these reasons, we see scale-agnostic applications are evolving to support idempotent processing of all application-visible messaging" (PDF p.7)
- **Quotes (b):** UNVERIFIED. Do not quote this article without opening it.
- **Misreadings to avoid:** Helland does not claim distributed transactions are impossible, and labels the piece an opinion; Spanner is the counter-argument. Idempotent does not mean "returns the same response" by itself: the response must be stored if clients need it.
- **Feeds:** payments, notifications, chat, ticket booking.

AWS guidance on caller-provided request IDs (D26) is in 5.6.

- [Community] **Impossible:** [bravenewgeek post, HN 2023-03-01](https://news.ycombinator.com/item?id=34986691). HN `paxys`, [34987197](https://news.ycombinator.com/item?id=34987197) V: "In a distributed system that needs exactly-once delivery, implementing perfect idempotence is equally impossible."
- [Community] **Possible:** [rongarret post, HN 2024-09-20](https://news.ycombinator.com/item?id=41598006). HN `jchw`, [41598484](https://news.ycombinator.com/item?id=41598484) V: "it's hard to meaningfully distinguish what part is actually delivery versus processing."
- [Community] **Where it settles:** HN `fizwhiz`, 2023-03-01, [34987145](https://news.ycombinator.com/item?id=34987145) V: "With idempotence, you shift the problem from "deliver X exactly once" to "make it seem like X was delivered exactly once"."
- [Community] **Why the wording matters:** HN `computerfan494`, 2024-09-20, [41598458](https://news.ycombinator.com/item?id=41598458) [EXPERIENCE] V: "I have seen many folks be confused by Kafka's "Exactly-Once Semantics" feature and introduce major bugs into message processing pipelines."
- [Community] **Why naive dedup fails:** HN `kevincox`, 2023-03-01, [34987926](https://news.ycombinator.com/item?id=34987926) V: "You usually can't just write the message ID to a DB and ignore messages with a matching ID because if you crash while processing then you need to start over again."

### 3.3 Work that spans several stores or services

Used by: ticket booking (reserve, charge, issue), payments, trip lifecycle.

**[Paper 19] Sagas** (Garcia-Molina & Salem, SIGMOD 1987)

- **Core claim:** Split a long-lived transaction into a sequence of smaller transactions, each with a compensating transaction. Either all complete, or compensation runs for the ones that did.
- **Decision it supports:** Reserve-seat, charge-card, issue-ticket as a persisted state machine with explicit compensations.
- **Quotes** (matched to the scan after correcting obvious OCR errors, e.g. "compensatmg"; recheck against the page image before printing):
  > "undoes, from a semantic point of view, any of the actions performed by" (PDF p.2)
- **Numbers:** None.
- **Misreadings to avoid:**
  - Compensation is not rollback. The paper says it does not necessarily return the database to its earlier state, and other transactions may already have seen partial effects. Sagas give up isolation.
  - The 1987 paper is about long transactions in a **centralized** database. Microservice sagas are a later adaptation.
  - Compensations must be retryable and must eventually succeed.
- **Feeds:** ticket booking, payments, ride-hailing trip lifecycle.

**[Paper S4] Distributed Transactions at Scale in Amazon DynamoDB** (Idziorek et al., USENIX ATC 2023)

- **Use:** One-shot multi-item transactions with timestamp ordering and no locks. Shows a production idempotency token. Feeds payments and ticket booking.
  > "TransactWriteItems uses a client request token to guarantee idempotency." (PDF p.4)
  > "To simplify the design and take advantage of low-contention workloads, DynamoDB uses an optimistic concurrency control scheme that avoids locking altogether." (PDF p.3)
- **Avoid:** No-lock does not mean no-conflict. Conflicting transactions are rejected and the client must handle it. The paper pairs well with Helland as evidence that vendors have added scoped transactions back.

Two sides to present: Helland and sagas (avoid distributed transactions) against Spanner and DynamoDB transactions (vendors put scoped ones back). Uber moved its trip and supply state from sagas and best-effort consistency to Spanner transactions (D28, section 5.7).

### 3.4 Partitioning, replication, IDs, and when one Postgres is enough

Used by: every design with a store. The consistency vocabulary (CAP, PACELC) belongs here once.

**[Paper 24] CAP: the proof, and "Twelve Years Later"** (Gilbert & Lynch, SIGACT News 2002; Brewer, IEEE Computer 2012)

- **Core claim:** While the network is partitioned, a service cannot both answer every request and stay linearizable. When there is no partition, CAP forces no choice.
- **Decision it supports:** Ask per operation: during a partition, do we refuse or do we answer and reconcile?
- **Quotes:**
  > "In a network subject to communication failures, it is impossible for any web service to implement an atomic read/write shared memory that guarantees a response to every request." (PDF p.3)
  > "CAP prohibits only a tiny part of the design space: perfect availability and consistency in the presence of partitions, which are rare." (web article)
- **Misreadings to avoid:**
  - "Pick two of three." Brewer: the formulation "was always misleading". You do not get to give up P; partitions happen to you.
  - The C is linearizability, not the C in ACID.
  - The A means every non-failing node answers; it is not an uptime percentage.
  - Labelling a whole system "CP" or "AP" hides that the choice can differ per operation. Brewer's ATM example allows bounded withdrawals while partitioned.
- **Feeds:** key-value store, payments, ticket booking, and the book's consistency vocabulary.

**[Paper 25] PACELC: Consistency Tradeoffs in Modern Distributed Database System Design** (Abadi, IEEE Computer 2012)

- **Core claim:** The trade-off you pay for every day is latency versus consistency from replication, not the partition case.
- **Decision it supports:** Justify asynchronous replication or local reads by latency, not by "because CAP".
- **Quotes:**
  > "if there is a partition (P), how does the system trade off availability and consistency (A and C); else (E), when the system is running normally in the absence of partitions, how does the system trade off latency (L) and consistency (C)?" (PDF p.5)
  > "Ignoring the consistency/latency tradeoff of replicated systems is a major oversight, as it is present at all times during system operation." (PDF p.5)
- **Numbers:** None. The classifications (Dynamo, Cassandra and Riak by default PA/EL; VoltDB and Megastore PC/EC) are as of 2012 defaults.
- **Misreadings to avoid:** The latency/consistency half applies only to systems that replicate data. Classifications depend on configuration, so do not reuse the 2012 labels for current products.
- **Feeds:** key-value store, news feed, chat.

**[Paper S13] Consistent hashing: the original and the bounded-load version** (Karger et al., STOC 1997; Mirrokni et al., SODA 2018)

- **Use:** Resharding moves few keys; the bounded version also caps each server at c times the average load and spills the rest to the next server.
  > "Roughly speaking, a consistent hash function is one which changes minimally as the range of the function changes." (PDF p.1)
  > "While consistent hashing schemes minimize the expected number of movements, they may result in hugely overloaded servers" (PDF p.2)
- **Numbers:** With c = 1 + ε, expected moves per insertion or deletion are within a factor O(1/ε²) of optimal for ε ≤ 1. Vimeo found c = 1.25 satisfactory.
- **Avoid:** Consistent hashing does not fix hot keys. One key still maps to one place. Virtual nodes even out key counts, not request rates.

**[Paper S14] The Power of Two Choices, and Prequal** (Mitzenmacher, IEEE TPDS 2001; Wydrowski et al., NSDI 2024)

- **Use:** Sample two servers and pick the less loaded. Prequal shows the signal matters: use requests in flight and latency, not CPU.
  > "Our analysis provides surprising implications" (PDF p.1)
  > "Prequal does not balance CPU load, but instead selects servers according to estimated latency and active requests-in-flight (RIF)." (PDF p.2)
- **Numbers:** In (a), two choices give an exponential improvement in expected time in the system over one choice; three choices are only a constant factor better than two. YouTube deployment (b): 2x lower tail latency, 5-10x lower tail RIF, 10-20% lower tail memory.
- **Avoid:** The gain in (a) is over purely random placement, in a model with Poisson arrivals and exponential service times. It is not a claim against an ideal least-loaded balancer.

#### Sharding in practice

**[Web D46] Notion, "Herding elephants: Lessons learned from sharding Postgres at Notion"**, 2021-10-06. https://www.notion.com/blog/sharding-postgres-at-notion
> "After crunching the numbers, we settled on an architecture consisting of 480 logical shards evenly distributed across 32 physical databases."

**[Web D47] Figma, "How Figma's databases team lived to tell the scale"**, 2024-03-14. https://www.figma.com/blog/how-figmas-databases-team-lived-to-tell-the-scale/
- Colocated table groups share a shard key; logical sharding before physical; no atomic cross-shard transactions.
> "For example, we chose not to support atomic cross-shard transactions because we could work around cross-shard transaction failures."

**[Web D48] OpenAI, "Scaling PostgreSQL to power 800 million ChatGPT users"**, 2026-01-22. https://openai.com/index/scaling-postgresql/
- Single primary, nearly 50 read replicas, five-nines availability, low double-digit ms p99 client-side. Shardable write-heavy workloads moved to CosmosDB. The counter-example to "shard first".
> "we implement a cache locking (and leasing) mechanism so that only a single reader that misses on a particular key fetches the data from PostgreSQL."

#### One Postgres is enough, and where it breaks

**For**
- [Community] OpenAI, ["Scaling PostgreSQL"](https://openai.com/index/scaling-postgresql/), January 2026 per search results [MEASURED, company-reported] V: "a single primary Azure PostgreSQL flexible server instance" with "nearly 50 read replicas", "millions of queries per second for 800 million users".
- [Community] ["Kafka is Fast – I'll use Postgres"](https://topicpartition.io/blog/postgres-pubsub-queue-benchmarks), 2025-10-29 ([HN, 561 points](https://news.ycombinator.com/item?id=45747018)) [MEASURED, one author] V. 1 KiB messages:

  | Setup | Pub-sub write | Pub-sub read (5x fanout) | Queue |
  |---|---|---|---|
  | 1x c7i.xlarge | 5036 msg/s | 25,183 msg/s | 2885 msg/s |
  | 3x c7i.xlarge, replicated | 5015 msg/s | 25,073 msg/s | 2397 msg/s |
  | 1x c7i.24xlarge | 243,000 msg/s | 1,200,000 msg/s | 20,144 msg/s |

- [Community] HN `marcosdumay`, 2025-10-29, [45748533](https://news.ycombinator.com/item?id=45748533) [OPINION] V: "a server from 10 years ago running postgres (with a backup) is enough for most applications to handle thousands of simultaneous users."
- [Community] The transaction argument, HN `strken`, 2025-11-02, [45794498](https://news.ycombinator.com/item?id=45794498) V: "you lose the ability to atomically commit changes to your database and send a message in one transaction."

**Where it breaks**
- [Community] *Writes on one primary.* OpenAI, same post V: "With only one writer, a single-primary setup can’t scale writes." They have moved shardable, write-heavy workloads to sharded systems such as Azure Cosmos DB, and "We also no longer allow adding new tables to the current PostgreSQL deployment." Quoting only the headline number misrepresents the post.
- [Community] *LISTEN/NOTIFY.* Recall.ai, ["Postgres LISTEN/NOTIFY does not scale"](https://www.recall.ai/blog/postgres-listen-notify-does-not-scale), 2025-07 ([HN, 574 points](https://news.ycombinator.com/item?id=44490510)) [EXPERIENCE, incident] V: "it acquires a global lock on the entire database" at commit; "our core Postgres database experienced three periods of downtime" between 2025-03-19 and 2025-03-22, with tens of thousands of simultaneous writers. **The page (updated 2026-05-08) now says "Fixed in Postgres core".** Check which release has the fix before warning readers.
- [Community] *Workers and connections.* ["Just how far can the FOR UPDATE SKIP LOCKED Postgres queue go?"](https://garbagecollected.io/posts/postgres-task-queue-where-it-breaks/), 2026-10-30 [MEASURED, 1 CPU cap, author says single run] V: "the queue peaked at ~375 jobs/s with 64 workers". With 20 pooled connections, 128 workers reached 652 jobs/s instead of 208. Pooling came before partitioning or Kafka.
- [Community] *Mixed workloads on one instance.* HN `derefr`, 2026-02-05, [46906401](https://news.ycombinator.com/item?id=46906401) [OPINION] V: "You can only truly tune a given Postgres instance to behave well for one type-of-[scaled-]workload at a time." The proposed fix is a second Postgres, not a new kind of store.
- [Community] *Operating cost.* HN `saisrirampur` (works at ClickHouse by own account, formerly Citus: interested party), 2026-02-05, [46906503](https://news.ycombinator.com/item?id=46906503) V: "we saw many customers with solid-sized teams of Postgres experts whose primary job was constant tuning, operating, and essentially babysitting the system to keep it performing at scale."
- [Community] *Poison rows.* HN `pdntspa`, 2022-12-10, [33934679](https://news.ycombinator.com/item?id=33934679) [EXPERIENCE] V, on a SKIP LOCKED queue: "every call to get more rows goes to the same broken rows and the queue becomes blocked."
- [Community] Lobsters, [What's your go-to message queue in 2025?](https://lobste.rs/s/uwp2hd/what_s_your_go_message_queue_2025) and [Just Use Postgres](https://lobste.rs/s/kjb4gb/just_use_postgres) P (search summary only): default to Postgres; the exceptions raised are very high update or delete rates and database-as-queue incidents.
- [Community] **Vague "scale" is the real problem.** HN `bcrosby95`, 2026-02-06, [46907371](https://news.ycombinator.com/item?id=46907371) V: ""Reasonable scale" to these people could mean dozens of inserts per second".

#### Hot partitions

**[Web PM5] Discord hot partitions** (D12), 2023-03-06.
> "One channel and bucket pair received a large amount of traffic, and latency in the node would increase as the node tried harder and harder to serve traffic and fell further and further behind."
- Quorum reads spread one node's pain across the cluster.

- [Community] **Hot partitions.** Discord, ["How Discord Stores Trillions of Messages"](https://discord.com/blog/how-discord-stores-trillions-of-messages), 2023-03 [MEASURED, company-reported] V: 12 Cassandra nodes in 2017, 177 by early 2022; "When we encountered a hot partition, it frequently affected latency across our entire database cluster."

#### Choosing IDs

Snowflake sources are D1 and D2 in section 5.1.

- [Community] **Random UUIDs cost something in Postgres too:** HN `masklinn`, 2024-07-05, [40885761](https://news.ycombinator.com/item?id=40885761) V: "random insertion causes increased index slack which translates to cache bloat and thus longer traversal and lower cache residency."
- [Community] **It rarely matters:** HN `oppositelock`, 2024-07-05, [40885808](https://news.ycombinator.com/item?id=40885808) V: "keeping Postgres happy isn't the only design goal."
- [Community] **Experience after switching:** HN `kevin_nisbet`, 2024-07-05, [40885976](https://news.ycombinator.com/item?id=40885976) V, moving v4 to v7: "a very noticeable reduction in insertion latencies". No numbers.
- [Community] **Snowflake's place:** HN `Spivak`, 2024-07-06, [40887181](https://news.ycombinator.com/item?id=40887181) V: "Which is really UUIDv7 but fits in your bigint column." The same comment calls snowflake IDs strictly increasing; across machines they are only roughly time-ordered, so do not repeat that part.
- [Community] **v7 is not a sequence:** HN `rcoder`, 2026-10-23, [50216113](https://news.ycombinator.com/item?id=50216113) V: "they are not magic, monotonic, un-guessable IDs".
- [Community] Stack Overflow, engine confusion: a [99-point answer](https://stackoverflow.com/a/7578500) (2011) says never use UUID primary keys, but is about **SQL Server**, which clusters on the key; it sits under a [MySQL question](https://stackoverflow.com/questions/2365132/uuid-performance-in-mysql) with 91,222 views. A [Heroku Postgres engineer's 69-point answer](https://stackoverflow.com/a/13146662) (2012) says "We use UUIDs as primary keys on a few systems and it works great." V

### 3.5 Caching

Used by: URL shortener, feed, chat, key-value store, any read-heavy design. Nearest material to the often-reported "distributed cache" question.

**[Paper 5] Scaling Memcache at Facebook** (Nishtala et al., NSDI 2013)

- **Core claim:** Look-aside caching at scale is mostly about protecting the database: leases for stampedes and stale sets, a Gutter pool for failed servers, regional pools for cold data, and invalidation driven from the database log.
- **Decision it supports:** Delete on write instead of updating the cache. Let one client refill a missing hot key while others wait briefly or accept stale data.
- **Quotes:**
  > "We choose to delete cached data instead of updating it because deletes are idempotent." (PDF p.2)
  > "With leases, the peak database query rate was 1.3K/s." (PDF p.4)
- **Numbers:** Peak database query rate fell from 17K/s to 1.3K/s with leases. The denominator matters: this was measured over one week, only for cache misses on a set of keys chosen as particularly prone to thundering herds. By default a lease token is issued once every 10 s per key. One popular page fetches an average of 521 distinct items.
- **Misreadings to avoid:**
  - Not "leases cut database load 13x" overall.
  - A memcache lease is a refill token, not a lock granting ownership (compare paper 22).
  - The system offers "best-effort eventual consistency"; it is not a consistent cache.
- **Feeds:** URL shortener, news feed, every read-heavy design.

**[Paper S3] Cache evidence: Twitter's cache study (OSDI 2020) and S3-FIFO (SOSP 2023)** (Yang et al., OSDI 2020; Yang et al., SOSP 2023)

- **Use:** Challenge two reflexes: "caches are read-heavy" and "use LRU".
  > "TTL must be considered in in-memory caching because it limits the effective (unexpired) working set size." (PDF p.2)
  > "The median one-hit-wonder ratio of all traces, when considering the entire trace, is 26%." (PDF p.1)
- **Numbers:** Over 35% of Twitter's 153 studied clusters were write-heavy, defined as a write ratio **above 30%** (over 20% of clusters exceeded 50%). S3-FIFO: 6,594 production traces from 14 datasets; for sequences covering 10% of a trace's unique objects, the median one-hit-wonder ratio is 72%. Throughput was 6x an optimised LRU at 16 threads, in the authors' Cachelib prototype.
- **Avoid:** "Write-heavy" here does not mean mostly writes. The 6x is multi-threaded throughput, not hit ratio.

**[Web D10] Meta, "Cache made consistent"**, 2022-06-08. https://engineering.fb.com/2022/06/08/core-infra/cache-made-consistent/
- The fill/invalidate race: the fill reads x=42, the DB moves to 43, the invalidation arrives first, the stale fill arrives last. Versions help until the entry is evicted. TAO consistency went from six nines to ten nines.
> "Now we have “x=43” in the database and “x=42” in the cache indefinitely."

**[Web D51] AWS Builders' Library, "Caching challenges and strategies"**, 2019-12-05. https://aws.amazon.com/builders-library/caching-challenges-and-strategies/
- Soft and hard TTL, negative caching, request coalescing.
> "To remedy this issue we use request coalescing, where the servers or external cache ensure that only one pending request is out for uncached resources."

**[Web D52] Cloudflare, "Sometimes I cache: implementing lock-free probabilistic caching"**, 2024-12-26. https://blog.cloudflare.com/sometimes-i-cache/ (probabilistic early revalidation vs a cache lock)

Coalescing in other sources: Discord data services (D12, 5.4), OpenAI cache locking and leasing (D48, 3.4). A 99.75% hit rate as a hidden dependency: Paper 8 (5.14).

**[Web PM3] Facebook, "More Details on Today's Outage"**, 2010-09-23, ~2.5 hours. https://engineering.fb.com/2010/09/23/uncategorized/more-details-on-today-s-outage/
> "that cluster was quickly overwhelmed by hundreds of thousands of queries a second."
> "every time a client got an error attempting to query one of the databases it interpreted it as an invalid value, and deleted the corresponding cache key."
- Lesson: never treat a backend *error* as a cache *miss*. Recovery needed all traffic stopped.

**[Web PM4] Slack, "Slack's Incident on 2-22-22"**, April 2022. https://slack.engineering/slacks-incident-on-2-22-22/
- A Consul agent rollout (25% of the fleet) cycled Memcached nodes at peak; hit rate fell; a group-DM membership query sharded by user had to hit every shard on a miss. Recovery: throttle client boots, then refill gradually.
> "The database was overwhelmed as the read load increased superlinearly in relation to the percentage of cache misses."
- Lesson: ask what each cached query costs uncached, and which shard key serves it.

### 3.6 Retries, overload, tail latency, metastable failure

Used by: every "what fails at 10x" section; most directly rate limiter, chat reconnects, notifications, crawler.

**[Paper 21] Metastable Failures (HotOS 2021, OSDI 2022)** (Bronson et al., HotOS 2021; Huang et al., OSDI 2022)

- **Core claim:** Some outages persist after their trigger is gone, because a feedback loop (retries, a cold cache) keeps the system overloaded. The loop is the root cause, not the trigger.
- **Decision it supports:** Retry budgets, exponential backoff with jitter, load shedding, and a rehearsed way to cut load sharply during recovery.
- **Quotes:**
  > "It is common for an outage that involves a metastable failure to be initially blamed on the trigger, but the true root cause is the sustaining effect." (PDF p.2)
  > "at least 4 out of 15 major outages in the last decade at Amazon Web Services were caused by metastable failures." (PDF p.2)
- **Numbers:** Worked example in (a): a database that handles 300 QPS, an app receiving 280 QPS, and one retry after 1 s. After a 10 s network outage, load stays at 560 QPS and never recovers by itself. In (b): 21 publicly reported failures studied; retries sustained more than 50% of them; load shedding was used in over 50%. The most common duration was 4 to 10 hours (35% of incidents that reported one).
- **Misreadings to avoid:** The sample is publicly reported incidents, so it does not give the share of all outages. "Vulnerable" does not mean broken: a system can run for years in that state, often because the efficient setting is also the vulnerable one.
- **Recent follow-up:** R. Isaacs et al., "Analyzing Metastable Failures," HotOS 2025, pp. 172-178, DOI 10.1145/3713082.3730380. It combines queueing models, simulation and emulation to predict where a service can tip over.
- **Feeds:** rate limiter, notifications, cache design, every "what fails at 10x" section.

**[Web D49] AWS Builders' Library, "Timeouts, retries, and backoff with jitter"**, 2019-12-05. https://aws.amazon.com/builders-library/timeouts-retries-and-backoff-with-jitter/
- Five-deep call stack, three retries per layer = 243x load on the database (3^5).
> "If each layer retries independently, the load on the database will increase 243x, making it unlikely to ever recover."

**[Web D50] Google SRE Book, ch. 21 "Handling Overload"**, 2016. https://sre.google/sre-book/handling-overload/
- Up to 3 attempts per request; retries below 10% of a client's requests; client-side adaptive throttling; criticality classes. Without the 10% budget worst-case load grows to just below 3x.
> "First, we implement a per-request retry budget of up to three attempts."
> "A request will only be retried as long as this ratio is below 10%."

Also collected, not detailed: AWS "Using load shedding to avoid overload" (2019-12-05), https://aws.amazon.com/builders-library/using-load-shedding-to-avoid-overload/

**[Paper 11] The Tail at Scale** (Dean & Barroso, CACM 2013)

- **Core claim:** Rare slow responses at one component become common at the service level once requests fan out. Tolerate variability instead of trying to remove all of it.
- **Decision it supports:** Budget latency at p99 per leaf when fanning out. Use hedged or tied requests for idempotent reads, and return partial results where acceptable.
- **Quotes:**
  > "If a user request must collect responses from 100 such servers in parallel, then 63% of user requests will take more than one second" (PDF p.3)
  > "sending a hedging request after a 10ms delay reduces the 99.9th-percentile latency for retrieving all 1,000 values from 1,800ms to 74ms while sending just 2% more requests." (PDF p.4)
- **Numbers:** The 63% case assumes each server has a 1-in-100 chance of taking over 1 s (**Derived:** 1 - 0.99^100 = 63.4%, assuming independence). The hedging result is one Google benchmark: 1,000 BigTable keys over 100 servers. In a real fan-out service, one random leaf had p99 of 10 ms, all leaves p99 of 140 ms, and 95% of leaves p99 of 70 ms.
- **Misreadings to avoid:** Hedging is not "send everything twice". Waiting for the 95th-percentile expected latency caps extra load at roughly 5%. Hedging an overloaded system makes it worse (see paper 21), and hedging non-idempotent writes is unsafe.
- **Feeds:** typeahead, news feed, key-value store, all fan-out reads.

**[Web PM6] Pokemon GO launch**, Google SRE Workbook ch. 11, 2018. https://sre.google/workbook/managing-load/
- Launch traffic near 50x the estimate (they had load-tested to 5x the most optimistic estimate). One immediate retry then *constant* backoff synchronised clients; spikes reached 20x the previous global RPS peak.
> "These error responses served to effectively synchronize client retries, producing a “thundering herd” problem, in which many client requests were issued at essentially the same time."

**[Web PM8] AWS Kinesis event in us-east-1**, November 25, 2020. https://aws.amazon.com/message/11201/
- Each front-end server kept a thread per peer; adding capacity pushed every server over the OS thread limit at once. Restart limited to a few hundred servers per hour.
> "the new capacity had caused all of the servers in the fleet to exceed the maximum number of threads allowed by an operating system configuration."
- Lesson: N-to-N meshes make scaling *out* the trigger.

- [Community] Slack, [outage of 2021-01-04](https://slack.engineering/slacks-outage-on-january-4th-2021/) [EXPERIENCE] V: tried to add 1,200 web servers between 7:01 and 7:15am PST; the provisioning service itself hit the Linux open files limit and an AWS quota. Autoscaling was a dependency, not a remedy. The post describes network saturation, not a WebSocket reconnect storm.

Others checked, less useful here: Slack 2021-01-04 (autoscaling down on low CPU while threads were blocked) https://slack.engineering/slacks-outage-on-january-4th-2021/ ; Meta 2021-10-04 (health checks withdrew all DNS routes) https://engineering.fb.com/2021/10/05/networking-traffic/outage-details/ ; Marqeta, February 2026, duplicate transaction postings caused by a release, no root-cause detail https://status.marqeta.com/incidents/0spgvdq783cy

**[Merge note]** The two notes on Slack 2021-01-04 describe different stages of one outage: autoscaling first *reduced* the fleet on low CPU while threads were blocked, then the attempt to add 1,200 servers hit provisioning limits. Reopen the post before telling it as one story.

### 3.7 Stream processing

Used by: ad-click aggregation, top-K / trending, metrics, feed and notification pipelines. Kafka versions and limits are in 2.7, client settings in 4.4.

**[Paper 9] Kafka: a Distributed Messaging System for Log Processing** (Kreps, Narkhede & Rao, NetDB 2011)

- **Core claim:** Treat messaging as an append-only partitioned log. Consumers track their own offset and brokers stay simple, so batching, page cache and zero-copy give high throughput.
- **Decision it supports:** The partition key decides both ordering and maximum parallelism. Choose it per conversation, account or ad.
- **Quotes:**
  > "Kafka guarantees that messages from a single partition are delivered to a consumer in order." (PDF p.4)
  > "In general, Kafka only guarantees at-least-once delivery." (PDF p.4)
- **Numbers:** One producer, 10 million messages of 200 bytes, two 8-core machines on a 1 Gb link: 50,000 msg/s at batch size 1 and 400,000 msg/s at batch size 50. The producer **did not wait for broker acknowledgements**, and there was no replication. Consumer: 22,000 msg/s, over 4x ActiveMQ and RabbitMQ of the time.
- **Misreadings to avoid:**
  - Do not cite these as modern replicated Kafka throughput.
  - Replication, idempotent producers and transactions came after this paper. Cite the Apache documentation for them.
  - No ordering across partitions.
- **Feeds:** chat, ad-click aggregation, notifications, news feed fan-out.

**[Paper 10] The Dataflow Model** (Akidau et al., PVLDB 2015)

- **Core claim:** Unbounded data is never known to be complete. Pipelines should state separately what is computed, where in event time, when results are emitted, and how later results refine earlier ones.
- **Decision it supports:** Window by event time, emit early results, and define a late-data policy (accumulate, discard, retract) before choosing an engine.
- **Quotes:**
  > "Never rely on any notion of completeness." (PDF p.10)
  > "As a result, most watermarks must be heuristically defined based on limited knowledge available." (PDF p.3)
- **Numbers:** None needed.
- **Misreadings to avoid:** A watermark is not a guarantee that no late events remain; it can be too fast (late data) or too slow (added latency). Streaming is not inherently less correct than batch.
- **Feeds:** ad-click aggregation, top-K, metrics.

**[Paper 15] Lightweight Asynchronous Snapshots for Distributed Dataflows (Flink)** (Carbone et al., arXiv 2015, preprint)

- **Core claim:** Barriers injected into the stream let each operator snapshot its state without stopping the job, giving a consistent global checkpoint to recover from.
- **Decision it supports:** Recover stream aggregation by restoring state and replaying from recorded source offsets, which requires a replayable source such as a log.
- **Quotes:**
  > "Our technique does not halt the streaming operation and it only introduces a small runtime overhead." (PDF p.1)
  > "In order to offer exactly-once semantics, duplicate records should be ignored in all" (PDF p.6)
- **Numbers:** None quoted; the evaluation is a small 2015 research cluster.
- **Misreadings to avoid:** "Exactly-once" here means exactly-once **effect on operator state**. Records can be reprocessed after failure. End-to-end exactly-once also needs an idempotent or transactional sink.
- **Feeds:** ad-click aggregation, top-K.

**[Paper S15] MillWheel, and WeChat overload control (DAGOR)** (Akidau et al., PVLDB 2013; Zhou et al., SoCC 2018)

- **Use:** (a) shows exactly-once built from per-key atomic checkpoints and deduplication. (b) shows shedding by consistent business and user priority, triggered by queuing time.
  > "All internal updates within the MillWheel framework resulting from record processing are atomically checkpointed per-key and records are delivered exactly once." (PDF p.3)
  > "In contrast, the queuing time is only affected by the capability of local processing of a server." (PDF p.5)
- **Numbers:** (a) single-stage latency over 200 CPUs: median 3.6 ms and p95 30 ms **with exactly-once and strong productions disabled**; 33.7 ms and 93.8 ms with both on. (b) Overload threshold is 20 ms average queuing time, against a 500 ms default task timeout, across more than 3,000 services and 20,000 machines.
- **Avoid:** Do not quote 3.6 ms as the cost of exactly-once. In (b), shedding randomly is the trap: if a request calls an overloaded service twice and each call passes 50% of the time, only 25% of requests succeed (the paper's own example, PDF p.4).

**[Web D40] Apache Flink docs** (stable, checked). https://nightlies.apache.org/flink/flink-docs-stable/docs/concepts/time/ , https://nightlies.apache.org/flink/flink-docs-stable/docs/dev/datastream/operators/windows/
> "A Watermark(t) declares that event time has reached time t in that stream"
> "By default, late elements are dropped when the watermark is past the end of the window."
> "Allowed lateness specifies by how much time elements can be late before they are dropped, and its default value is 0."
- Signatures: `.window(TumblingEventTimeWindows.of(Duration.ofSeconds(5)))`, `.allowedLateness(...)`, `.sideOutputLateData(tag)`.

### 3.8 Approximate data structures

Used by: top-K, ad dashboards, shortener analytics, crawler URL-seen test, SSTable lookups.

| Question | Structure | Error direction |
|---|---|---|
| How many of item x? | Count-Min | over-estimates only, relative to the stream total |
| Which are the top K? | Space-Saving, or Count-Min plus a heap; Redis Top-K uses HeavyKeeper | Space-Saving counts are over-estimates |
| How many distinct? | HyperLogLog | either way; the quoted 2% is a standard error |
| Seen before? | Bloom | false positives only |

None of these is acceptable for billing.

**[Paper 12] An Improved Data Stream Summary: The Count-Min Sketch and its Applications** (Cormode & Muthukrishnan, J. Algorithms 2005)

- **Core claim:** A small table of counters with a few hash functions estimates item frequencies in one pass, with an error bound independent of the number of distinct items.
- **Decision it supports:** Approximate counts when the number of keys is huge and only heavy items matter.
- **Quotes:**
  > "Our sketch allows fundamental queries in data stream summarization such as point, range, and inner product queries to be approximately answered very quickly" (PDF p.1)
- **Numbers:** Width w = ceil(e/ε), depth d = ceil(ln(1/δ)). With non-negative counts the estimate is never below the true count, and with probability at least 1-δ it exceeds it by at most ε times the **total count of the whole stream**. **Derived:** ε = 0.1% and δ = 1% give 2,719 x 5 = 13,595 counters, about 54 KB at 4 bytes each.
- **Misreadings to avoid:**
  - The error is relative to the stream total, not to the item's own count, so rare items can be badly overestimated.
  - A sketch alone does not list the top K; pair it with a heap or candidate set.
  - Not suitable for billing.
- **Feeds:** top-K, ad-click dashboards, hot-key detection, typeahead popularity.

**[Paper S2] Efficient Computation of Frequent and Top-k Elements in Data Streams (Space-Saving)** (Metwally et al., ICDT 2005)

- **Use:** Track a fixed number of counters and evict the smallest. Gives the actual top-K list, which a Count-Min Sketch alone does not.
  > "Our Space-Saving algorithm reports both frequent and top-k elements with tight guarantees on errors." (PDF p.2)
- **Avoid:** Counts are overestimates. Merging across shards needs more than adding each shard's top K, unless each key lives on one shard.

**[Paper 13] HyperLogLog, and HyperLogLog in Practice** (Flajolet et al., AofA 2007; Heule et al., EDBT 2013)

- **Core claim:** Distinct counts need only a few kilobytes. The 2013 paper adds a 64-bit hash, bias correction for small sets and a sparse representation.
- **Decision it supports:** Store one mergeable sketch per ad/hour or link/day instead of a set of user IDs.
- **Quotes:**
  > "The algorithm parallelizes optimally and adapts to the sliding window model." (PDF p.1)
  > "To fulfill the requirement of being able to estimate multisets of cardinalities beyond 1 billion, we use a 64 bit hash function." (PDF p.3)
- **Numbers:** Standard error is about 1.04/sqrt(m) for m registers. With m = 2,048 registers of 5 bits, cardinalities over 10^9 are estimated with typical accuracy of 2% using 1.5 kB. **Derived:** m = 16,384 gives 0.81%, at 12 KB with 6-bit registers.
- **Misreadings to avoid:** 2% is a standard error, not a maximum. HLL counts distinct items; it says nothing about how often each appeared (that is Count-Min). Sketches merge by union, but intersections by inclusion-exclusion can have large relative error.
- **Feeds:** URL shortener analytics, ad-click unique users, video unique viewers.

**[Paper 14] Space/Time Trade-offs in Hash Coding with Allowable Errors (Bloom filter)** (Bloom, CACM 1970)

- **Core claim:** If a small rate of false positives is acceptable, set membership needs far less memory, and most negative lookups never touch slow storage.
- **Decision it supports:** Put a filter in front of an expensive lookup when most lookups miss.
- **Quotes:**
  > "The reduction in space is accomplished by exploiting the possibility that a small fraction of errors of commission may be tolerable in some applications" (PDF p.1)
- **Numbers:** The well-known "about 10 bits per element for a 1% false-positive rate" is the later standard analysis, **not** a figure from this paper. **Derived** from (0.6185)^(bits/element): 9.6 bits for 1%.
- **Misreadings to avoid:** "Maybe present, definitely absent", never the reverse. A plain filter does not support deletion, and its error rate climbs past its design capacity. Used for crawler deduplication, a false positive means a page is silently never crawled.
- **Feeds:** web crawler, URL shortener (unknown codes, taken aliases), key-value store SSTables.

### 3.9 Fan-out at a glance

[Synthesis] "Fan-out" names four different problems. Keep them apart in the book.

| Kind | Cost driver | Design | Source |
|---|---|---|---|
| Write fan-out to inboxes | posts x followers, replicated | feed, notifications | Paper 6, D7 |
| Live fan-out to sessions | quadratic when everyone online talks | chat | D13, D14 |
| Read scatter-gather | tail latency of the slowest leaf; cost of a cache miss | typeahead, feed, sharded queries | Paper 11, PM4 |
| Peer mesh between servers | N-to-N connections or threads | chat gateways | PM8 (3.6) |

## 4. Syntax signatures

Example baseline table for code blocks, copied unchanged from the web research. Checked against official documentation on 2026-12-25. Code marked *composed* is **untested**.

Code marked *composed* is mine, assembled from documented syntax and not executed. Test before printing.

### 4.1 Redis (docs at 8.x) and Valkey

| Command | Signature | Notes |
|---|---|---|
| EVAL | `EVAL script numkeys [key [key ...]] [arg [arg ...]]` | Pass every key through `KEYS`; required for cluster correctness |
| SET (Redis) | `SET key value [NX \| XX \| IFEQ v \| IFNE v \| IFDEQ digest \| IFDNE digest] [GET] [EX s \| PX ms \| EXAT ts \| PXAT ms-ts \| KEEPTTL]` | `IFEQ`/`IFNE`/`IFDEQ`/`IFDNE` since 8.4.0 |
| SET (Valkey) | `SET key value [NX \| XX \| IFEQ v \| IFNE v] [GET] [EX s \| PX ms \| EXAT ts \| PXAT ms-ts \| KEEPTTL]` | no `IFDEQ`/`IFDNE` |
| Compare-and-delete | Redis 8.4+: `DELEX key IFEQ value`; Valkey: `DELIFEQ key value` | **not portable between the two**; Lua works on both |
| ZADD | `ZADD key [NX \| XX] [GT \| LT] [CH] [INCR] score member [score member ...]` | O(log N) per item |
| ZREVRANK | `ZREVRANK key member [WITHSCORE]` | O(log N); 0-based |
| ZRANGE | `ZRANGE key start stop [BYSCORE \| BYLEX] [REV] [LIMIT offset count] [WITHSCORES]` | O(log N + M) |
| GEOSEARCH | `GEOSEARCH key <FROMMEMBER member \| FROMLONLAT lon lat> <BYRADIUS r <M\|KM\|FT\|MI> \| BYBOX w h <M\|KM\|FT\|MI>> [ASC \| DESC] [COUNT n [ANY]] [WITHCOORD] [WITHDIST] [WITHHASH]` | since 6.2; replaces deprecated GEORADIUS. **Longitude first** |

Lock acquire and release, as documented:
```
SET resource_name my_random_value NX PX 30000
DELEX key IFEQ my_random_value          # Redis 8.4+
```
```lua
if redis.call("get",KEYS[1]) == ARGV[1] then
    return redis.call("del",KEYS[1])
else
    return 0
end
```
https://redis.io/docs/latest/develop/clients/patterns/distributed-locks/ . The same page now says:
> "You should implement fencing tokens. This is especially important for processes that can take significant time and applies to any distributed locking system."

Fixed-window limiter, atomic (*composed*, after the INCR page's Lua pattern):
```lua
local n = redis.call("INCR", KEYS[1])
if n == 1 then redis.call("EXPIRE", KEYS[1], ARGV[1]) end
return n
```
Why Lua, from the INCR page:
> "If for some reason the client performs the INCR command but does not perform the EXPIRE the key will be leaked until we'll see the same IP address again."
https://redis.io/docs/latest/commands/incr/

Leaderboard tie-breaking: equal scores sort lexicographically by member.
> "When multiple elements have the same score, they are ordered lexicographically"
https://redis.io/docs/latest/commands/zadd/ . Top-K sketch in Redis uses HeavyKeeper: https://redis.io/docs/latest/develop/data-types/probabilistic/top-k/

Other pages: commands/eval, commands/set, commands/geosearch, commands/zrevrank, commands/zrange on redis.io/docs/latest; https://valkey.io/commands/set/ , https://valkey.io/commands/delifeq/

### 4.2 PostgreSQL (docs "current" = 19)

Locking clause:
```
FOR { UPDATE | NO KEY UPDATE | SHARE | KEY SHARE } [ OF from_reference [, ...] ] [ NOWAIT | SKIP LOCKED ]
```
> "Skipping locked rows provides an inconsistent view of the data, so this is not suitable for general purpose work, but can be used to avoid lock contention with multiple consumers accessing a queue-like table."
https://www.postgresql.org/docs/current/sql-select.html

Queue claim (*composed*):
```sql
UPDATE jobs SET state = 'running', lease_until = now() + interval '30 seconds'
WHERE id IN (
  SELECT id FROM jobs
  WHERE state = 'ready' AND run_at <= now()
  ORDER BY run_at
  LIMIT 10
  FOR UPDATE SKIP LOCKED
)
RETURNING *;
```

Upsert:
```
INSERT INTO t (...) VALUES (...)
ON CONFLICT [ conflict_target ] { DO NOTHING | DO UPDATE SET ... [ WHERE ... ] | DO SELECT [ FOR UPDATE | ... ] [ WHERE ... ] }
[ RETURNING ... ]
```
> "ON CONFLICT DO UPDATE guarantees an atomic INSERT or UPDATE outcome; provided there is no independent error, one of those two outcomes is guaranteed, even under high concurrency."
> "ON CONFLICT DO SELECT similarly allows an atomic INSERT or SELECT outcome. This is also known as idempotent insert or get or create. For ON CONFLICT DO SELECT, a RETURNING clause must be provided."
- `DO SELECT` is **PG 19 only** (release notes: "Add support for INSERT ... ON CONFLICT DO SELECT ... RETURNING"). On PG 18 and older, `DO NOTHING RETURNING` returns no row on conflict, so a second `SELECT` is needed.
- `DO UPDATE` and `DO SELECT` need a `conflict_target`; it is optional for `DO NOTHING`.
https://www.postgresql.org/docs/current/sql-insert.html , https://www.postgresql.org/docs/19/release-19.html

Exclusion constraint, verbatim from the docs:
```sql
CREATE EXTENSION btree_gist;
CREATE TABLE room_reservation (
    room text,
    during tsrange,
    EXCLUDE USING GIST (room WITH =, during WITH &&)
);
```
A partial form is allowed: `EXCLUDE [ USING index_method ] ( exclude_element WITH operator [, ... ] ) index_parameters [ WHERE ( predicate ) ]`. The predicate must be immutable, so `WHERE (expires_at > now())` will not work for holds; use a status column [my knowledge, not re-checked here].
Temporal key alternative: `UNIQUE (id, valid_at WITHOUT OVERLAPS)`, which the docs say behaves like `EXCLUDE USING GIST (id WITH =, valid_at WITH &&)`.
https://www.postgresql.org/docs/current/rangetypes.html , https://www.postgresql.org/docs/current/sql-createtable.html

Retry on SQLSTATE `40001` (serialization_failure) and, where sensible, `40P01` (deadlock_detected). https://www.postgresql.org/docs/current/mvcc-serialization-failure-handling.html

**[Merge note]** The composed queue claim never re-selects a job stuck in `running` after its lease expires, and has no attempt counter or token. A printed version needs an expired-lease path, a poison-job limit (see `pdntspa`, 3.4) and a token check on completion (3.1). `RETURNING` order is not the claim order.

### 4.3 S3 multipart upload and other resumable protocols

| Step | HTTP | Returns / needs |
|---|---|---|
| CreateMultipartUpload | `POST /{Key+}?uploads` | `UploadId` |
| UploadPart | `PUT /Key+?partNumber=PartNumber&uploadId=UploadId` | `ETag` header per part; parts in parallel, any order |
| CompleteMultipartUpload | `POST /Key+?uploadId=UploadId` with `<Part><ETag/><PartNumber/></Part>` list | supports `If-None-Match` |
| AbortMultipartUpload | `DELETE /Key+?uploadId=UploadId` | 204 |

- ListParts tells a resuming client what is already stored. Unfinished uploads keep costing storage; add an abort-incomplete lifecycle rule: https://docs.aws.amazon.com/AmazonS3/latest/userguide/mpu-abort-incomplete-mpu-lifecycle-config.html
- `If-None-Match: *` prevents overwrite, `If-Match: <etag>` gives compare-and-swap. https://docs.aws.amazon.com/AmazonS3/latest/userguide/conditional-writes.html
  > "The If-None-Match header prevents overwrites of existing data by validating that there's not an object with the same key name already in your bucket."
- Sources: https://docs.aws.amazon.com/AmazonS3/latest/API/API_CreateMultipartUpload.html , API_UploadPart.html, API_CompleteMultipartUpload.html, API_AbortMultipartUpload.html

Other resumable protocols:
- YouTube resumable upload: status probe is an empty PUT with `Content-Range: bytes */CONTENT_LENGTH`; reply is **308 (Resume Incomplete)** with a `Range` header. Note the clash with RFC 9110's 308 Permanent Redirect. https://developers.google.com/youtube/v3/guides/using_resumable_upload_protocol
- tus 1.0: `HEAD` returns `Upload-Offset`, then `PATCH` with `Upload-Offset`. https://tus.io/protocols/resumable-upload
- IETF `draft-ietf-httpbis-resumable-upload`: still a draft, last revision 2026-11-22; defines status 104. https://datatracker.ietf.org/doc/draft-ietf-httpbis-resumable-upload/

### 4.4 Kafka 4.4 client settings

| Setting | Default / rule |
|---|---|
| `enable.idempotence` | `true` by default if no conflicting config; needs `acks=all`, `retries>0`, `max.in.flight.requests.per.connection<=5` |
| `transactional.id` | unset; setting it implies idempotence. Needs a cluster of at least 3 brokers by default |
| `isolation.level` (consumer) | `read_uncommitted` by default; set `read_committed` |
| `enable.auto.commit` (consumer) | must be `false` for read-process-write transactions |
| `delivery.timeout.ms` | upper bound for `send()` outcome; >= `request.timeout.ms` + `linger.ms` |
| `group.protocol` (consumer) | `classic` by default; `consumer` is the new protocol |

> "Note that enabling idempotence requires max.in.flight.requests.per.connection to be less than or equal to 5 (with message ordering preserved for any allowable value), retries to be greater than 0, and acks must be 'all'."
https://kafka.apache.org/44/configuration/producer-configs/ , https://kafka.apache.org/44/configuration/consumer-configs/

Transaction call order (Java): `initTransactions()` once, then per batch `beginTransaction()`, `send(...)`, `sendOffsetsToTransaction(offsets, consumer.groupMetadata())`, `commitTransaction()` or `abortTransaction()`. Signature: `sendOffsetsToTransaction(Map<TopicPartition, OffsetAndMetadata> offsets, ConsumerGroupMetadata groupMetadata)`.

### 4.5 HTTP status codes and headers

| Item | Spec text to rely on | Section |
|---|---|---|
| 202 | "accepted for processing, but the processing has not been completed"; response ought to point to a status monitor | RFC 9110 15.3.3 |
| 301 | permanent; UA **may** change POST to GET; heuristically cacheable | 15.4.2 |
| 302 | temporary; UA **may** change POST to GET; client keeps using the original URI | 15.4.3 |
| 307 | temporary; method MUST NOT change | 15.4.8 |
| 308 | permanent; method preserved; heuristically cacheable | 15.4.9 |
| 409 | conflict with current resource state; user might resolve and resubmit | 15.5.10 |
| 412 | a request precondition (`If-Match` etc.) evaluated to false | 15.5.13 |
| 429 | too many requests; MAY include `Retry-After`; MUST NOT be stored by a cache | RFC 6585 section 4 |
| `Retry-After` | `HTTP-date / delay-seconds` | RFC 9110 10.2.3 |

> "The 202 response is intentionally noncommittal."
> "A 301 response is heuristically cacheable; i.e., unless otherwise indicated by the method definition or explicit cache controls"
> "MUST NOT change the request method if it performs an automatic redirection to that URI."
> "Responses with the 429 status code MUST NOT be stored by a cache."
> "A client SHOULD NOT automatically retry a request with a non- idempotent method unless it has some means to know that the request semantics are actually idempotent"
https://www.rfc-editor.org/rfc/rfc9110 (June 2022), https://www.rfc-editor.org/rfc/rfc6585 (April 2012)

URL-shortener observation: on 2026-12-25 `curl -I https://bit.ly/3` returned `301` with `cache-control: private, max-age=90`. A 301 plus a short private max-age is a real middle ground between "301 kills analytics" and "302 costs every hit". One link, one request; describe as an observation, not Bitly policy.

### 4.6 IETF drafts (status 2026-12-25)

**Idempotency-Key**: `draft-ietf-httpapi-idempotency-key-header-09`, last updated 2026-11-21, expires 25 May 2027, active WG document, intended Standards Track. Not an RFC. https://datatracker.ietf.org/doc/draft-ietf-httpapi-idempotency-key-header/
- Missing key where required: 400. Same key, different payload: 422. Same key while the first is still running: 409 (SHOULD in each case).
> "If the request is retried, while the original request is still being processed, the resource SHOULD reply with an HTTP 409 status code with body containing problem description."
> "If there is an attempt to reuse an idempotency key with a different request payload, the resource SHOULD reply with an HTTP 422 status code"

**RateLimit fields**: `draft-ietf-httpapi-ratelimit-headers-12`, last updated 2026-11-20, expires 24 May 2027. Not an RFC. Fields are now `RateLimit-Policy` and `RateLimit` as structured lists (plus `RateLimit-Partition`), **not** the older `RateLimit-Limit` / `-Remaining` / `-Reset` trio. https://datatracker.ietf.org/doc/draft-ietf-httpapi-ratelimit-headers/
```
RateLimit-Policy: burst;q=100;w=60,"daily";q=1000;w=86400
```
Internet-Drafts say of themselves that it is inappropriate to cite them other than as "work in progress"; the book should name draft number and date.

## 5. Designs

Each part gives the demand evidence, a [Synthesis] spine in the book's own structure (requirements, estimation, entities and API, high-level design, deep dives), then the sources. The spines suggest what the evidence can carry. They are not sourced claims, and API paths and entity names are for the author to define.

| # | Design | In the 8 reported top-5 lists (1.2) | Source strength |
|---|---|---|---|
| 5.1 | URL shortener | 1 | thin on scale; good on estimation and HTTP |
| 5.2 | Rate limiter | 0 | strong |
| 5.3 | News feed | 0 by name (Instagram 1) | strong |
| 5.4 | Chat | 2 | strong |
| 5.5 | Ticket booking | 6 | strong on inventory, no ticketing company source |
| 5.6 | Payments / ledger | 1 | strongest first-hand set |
| 5.7 | Ride-hailing / proximity | 1 | medium; weak on papers |
| 5.8 | File / video storage | 1 (YouTube) | medium |
| 5.9 | Notifications / job scheduler | 1, plus GitHub Actions 1 | strong on jobs, **thin on notifications** |
| 5.10 | Typeahead | 0 | thin and old |
| 5.11 | Ad-click aggregation | 3 | strong |
| 5.12 | Web crawler | 0 | medium |
| 5.13 | Leaderboard / top-K | 3 and 3 | theory strong, no company story |
| 5.14 | Key-value store | 0 by name (distributed cache 2) | strong |

"0" means not in a top five on one self-reported prep site. It does not mean rarely asked.

### 5.1 URL shortener

**Spine [Synthesis]**
- Requirements: create, redirect, optional alias, expiry and analytics; reads far exceed writes; can links be taken back?
- Estimation: the 100M/day prompt (about 1,160 writes/s) against Bitly's own figures (author's 93 writes/s and 3,820 reads/s), averages not peaks; the 365 TB vs 36.5 TB slip (1.7).
- Entities + API: link; create returns the code, redirect returns 301, 302, 307 or 308 (4.5).
- High-level: one service and one database, then CDN, then perhaps a cache.
- Deep dives: ID generation and enumeration (D1, D2, 3.4); redirect status and Cache-Control; negative lookups with Bloom (3.8); unique visitors with HyperLogLog (3.8); stampedes (3.5).

**[Web D1] Twitter, "Announcing Snowflake"**, 2010 (year from URL). https://blog.twitter.com/engineering/en_us/a/2010/announcing-snowflake (read via web.archive.org)
- Uncoordinated 64-bit IDs. Rejected MySQL ticket servers, UUIDs (128 bits) and ZooKeeper sequential nodes.
> "To generate the roughly-sorted 64 bit ids in an uncoordinated manner, we settled on a composition of: timestamp, worker number and sequence number."

**[Web D2] Discord API reference, Snowflakes**, checked. https://docs.discord.com/developers/reference
- Bit layout: 42-bit ms timestamp, 5-bit worker, 5-bit process, 12-bit increment. IDs double as pagination cursors (`before`/`after`). IDs are serialised to JSON as strings.

Use for: ID generation, enumeration risk. Redirect semantics are in section 4.5. No first-party post on a real shortener's scale was found.

- [Community] **301 vs 302.** [learnitmyway, "I Built a URL Shortener"](https://learnitmyway.com/url-shortener/), 2026-11 [EXPERIENCE, practice project] V: "A 301 is permanent, so browsers can keep it indefinitely and you can’t easily take the link back. With a 302 that only the CDN caches, taking down a link is just a cache invalidation."
- [Community] HN `_Codemonkeyism`, 2016-02-19, [11132807](https://news.ycombinator.com/item?id=11132807) [OPINION] V: "The problem with 301 without cache headers is that some browsers cache this forever". The usual interview shorthand (301 saves load, 302 keeps analytics) omits that Cache-Control decides much of this.
- [Community] **Redis that earned nothing.** HN `learnitmyway`, 2026-11-24, [50628485](https://news.ycombinator.com/item?id=50628485) V: "Once the CDN was in place, Redis no longer added anything, so I removed it."

Observed Bitly response headers (301 with `max-age=90`) are in 4.5: one link, one request, an observation and not policy.

### 5.2 Rate limiter

**Spine [Synthesis]**
- Requirements: per-key limits, bursts, accuracy tolerance, fail open or closed, client feedback (429, `Retry-After`).
- Estimation: checks/s against one Redis or Valkey node (2.2); memory per key by algorithm.
- Entities + API: policy, counter or bucket; 429 rules in 4.5, draft headers in 4.6.
- High-level: check at the edge or gateway against a shared or local counter.
- Deep dives: atomicity (Lua in 4.1, *composed*); sliding-window approximation (D4); global plus local budgets (Paper 8 in 5.14, D4); limiter vs load shedder (D3, Paper S15b in 3.7); retry amplification (3.6).

**[Web D3] Stripe, "Scaling your API with rate limiters"**, 2017-03-30. https://stripe.com/blog/rate-limiters
- Four layers: request-rate limiter, concurrent-request limiter, fleet-usage load shedder, worker-utilisation load shedder. Monthly rejections at the time: millions / 12,000 / very small fraction / 100.
> "We use the token bucket algorithm to do rate limiting."
> "A load shedder makes its decisions based on the whole state of the system rather than the user who is making the request."

**[Web D4] Cloudflare, "How we built rate limiting capable of scaling to millions of domains"**, 2017-06-07. https://blog.cloudflare.com/counting-things-a-lot-of-different-things/
- Approximate sliding window from two counters, per-PoP counting in memcached rather than a global counter.
- Worked example: limit 50/min, 42 in the previous minute, 18 so far at 15 s: `42 * ((60-15)/60) + 18 = 49.5`.
- Accuracy over 400 million requests from 270,000 sources: 0.003% wrongly allowed or limited; 6% average difference between real and approximate rate.
> "0.003% of requests have been wrongly allowed or rate limited"

**[Web D5] Figma, "An alternative approach to rate limiting"**, 2017-04-12. https://www.figma.com/blog/an-alternative-approach-to-rate-limiting/
- Compares token bucket, fixed window and sliding log on Redis for accuracy and memory; settles on sliding window counters.
> "In a distributed environment, the “read-and-then-write” behavior creates a race condition, which means the rate limiter can at times be too lenient."

- [Community] **Read-compare-write race.** DEV `krishanu_das`, 2026-10-11, [post](https://dev.to/krishanu_das/designing-a-rate-limiter-for-an-sms-api-the-mistakes-i-made-along-the-way-1j6i) [EXPERIENCE of learning; no production system] V: "Each server reads the count (59), sees it's under 60, lets the request through and writes 60. Both got through, when only one should have." Same post covers per-server counters (3 servers turn 60 into 180) and the fixed-window boundary (120 requests in about 2 seconds).
- [Community] **Production.** GitHub, [2021-04-05](https://github.blog/2021-04-05-how-we-scaled-github-api-sharded-replicated-rate-limiter-redis/) [EXPERIENCE] V: with atomic Lua in place, two bugs still shipped. The reset header "wobbled" by a second, and some clients were rejected while headers said "X-RateLimit-Remaining: 5000". The fixes section names expiry handling on replicas. Atomicity was not the hard part.
- [Community] HN `junon`, 2021-04-08, [26740361](https://news.ycombinator.com/item?id=26740361) questions whether client-side sharding was worth the complexity.

### 5.3 News feed

**Spine [Synthesis]**
- Requirements: post, read feed, follow; freshness; is a lossy or stale feed acceptable?
- Estimation: historic Twitter read/write ratio 300K/s vs ~6,000/s (2013, secondary); Bluesky about 32M users, only six accounts above a million followers.
- Entities + API: user, post, follow edge, feed entry; cursor pagination by time-ordered ID (D2).
- High-level: push for low-rate producers, pull for high-rate ones, merge at read.
- Deep dives: per-pair push/pull; accounts that follow too many; graph store (TAO); cache consistency (D10, 3.5); cost of a cold cache (PM4).

**[Web D6] X, "Twitter's Recommendation Algorithm"**, 2023-03-31. https://blog.x.com/engineering/en_us/topics/open-source/2023/twitter-recommendation-algorithm (read via web.archive.org)
- Candidate sourcing (~1,500 from hundreds of millions), ranking, heuristics and filters. 50% in-network, 50% out-of-network on average.
> "We recently stopped using Fanout Service, a 12-year old service that was previously used to provide In-Network Tweets from a cache of Tweets for each user."
- This matters: the textbook "Twitter does push fan-out" is history as of 2023. Teach fan-out as a trade-off, not as Twitter's current design.

**[Web D7] High Scalability, "The Architecture Twitter Uses to Deal with 150M Active Users..."**, 2013. **Secondary** (summary of a talk by Raffi Krikorian). https://highscalability.com/the-architecture-twitter-uses-to-deal-with-150m-active-users/
> "Your home timeline sits in a Redis cluster and has a maximum of 800 entries."
> "Twitter is changing from doing all the work on writes to doing more work on reads for high value users."
- 20K followers means 20K inserts (each replicated 3x); up to 5 minutes for a post to reach 31 million followers.

**[Web D8] Meta, "How machine learning powers Facebook's News Feed ranking algorithm"**, 2021-01-26. https://engineering.fb.com/2021/01/26/core-infra/news-feed-ranking/
- Read-time aggregation: web tier, then feed aggregator, then feed leaf databases; multi-pass scoring.

**[Web D9] Meta, "TAO: The power of the graph"**, 2013-06-25. https://engineering.fb.com/2013/06/25/core-infra/tao-the-power-of-the-graph/
- Write-through graph cache over sharded MySQL; follower and leader tiers; single primary region per shard.
> "We chose eventual consistency as the default consistency model for TAO."

**[Paper 6] Feeding Frenzy: Selectively Materializing Users' Event Feeds** (Silberstein et al., SIGMOD 2010)

- **Core claim:** Push versus pull should be decided per producer/consumer pair by comparing how often the producer posts with how often the consumer reads. Those local decisions also minimise total cost.
- **Decision it supports:** Hybrid fan-out: materialise low-rate producers into the feed, pull high-rate producers at read time.
- **Quotes:**
  > "events from high-rate producers are retrieved at query time, while events from lower-rate producers are materialized in advance." (PDF p.1)
  > "A particularly useful result is that locally assigning each producer/consumer pair to push or pull produces the globally optimal solution." (PDF p.4)
- **Numbers:** Baseline synthetic workload: 67,921 producers, 200,000 consumers, average 15.0 consumers per producer, 1 event/hour per producer, 5.8 queries/hour per consumer. The latency target used was 95% of requests within 100 ms.
- **Misreadings to avoid:** The usual interview rule ("pull for celebrities because they have many followers") is not this paper's criterion. The paper compares the producer's **event rate** with the consumer's **query rate**, for each pair. High follower count adds write bursts and queue delay, which is a separate practical reason to pull.
- **Feeds:** news feed (primary source), notifications.

**[Paper 4] TAO: Facebook's Distributed Data Store for the Social Graph** (Bronson et al., USENIX ATC 2013)

- **Core claim:** A cache that understands objects and associations (typed nodes and time-ordered edges) replaces client-managed look-aside caching for the social graph, with sharded MySQL underneath.
- **Decision it supports:** Model the social graph as objects plus association lists queried newest-first. Split caches into leader and follower tiers so one leader serialises writes per shard.
- **Quotes:**
  > "It has a minimal API and explicitly favors availability and per-machine efficiency over strong consistency" (PDF p.1)
  > "TAO's overall hit rate for reads was 96.4%." (PDF p.10)
- **Numbers:** A billion reads and millions of writes per second across the whole deployment, not per cluster. Slave storage lag: under 1 s during 85% of the tracing window, under 3 s for 99%, under 10 s for 99.8%. Association queries are capped, typically at 6,000 edges.
- **Misreadings to avoid:** TAO is not a graph database for multi-hop traversal. Its API is point lookups and one-hop range queries.
- **Feeds:** news feed, chat membership.

- [Community] **Hybrid fan-out.** HN `techie128`, 2019-04-17, [19680419](https://news.ycombinator.com/item?id=19680419) V: "For high fan out, you don't write to the inbox of all their followers."
- [Community] **The other celebrity problem: people who follow too many.** Jaz (Bluesky engineer), ["Lossy Timelines"](https://jazco.dev/2025/02/19/imperfection/), 2025-02-19 ([HN, 785 points](https://news.ycombinator.com/item?id=43105028)) [MEASURED, company-reported] V: trades write consistency for speed and "reduced P99s by over 96%". About 32 million users at the time.
- [Community] **Know your distribution.** HN `steveklabnik`, 2025-02-19, [43107119](https://news.ycombinator.com/item?id=43107119) V: "There are only six users with over a million followers, and none with two million yet." The Twitter design was not needed yet.

**[Web PM4] Slack, "Slack's Incident on 2-22-22"**, April 2022. https://slack.engineering/slacks-incident-on-2-22-22/
- A Consul agent rollout (25% of the fleet) cycled Memcached nodes at peak; hit rate fell; a group-DM membership query sharded by user had to hit every shard on a miss. Recovery: throttle client boots, then refill gradually.
> "The database was overwhelmed as the read load increased superlinearly in relation to the percentage of cache misses."
- Lesson: ask what each cached query costs uncached, and which shard key serves it.

### 5.4 Chat / messaging

**Spine [Synthesis]**
- Requirements: 1:1 and group, ordering per conversation, delivery state, history, presence, offline delivery.
- Estimation: connections / ~200,000 per host (2.8); messages/day from Discord 2017 (120M); group fan-out multiplies sends.
- Entities + API: conversation, membership, message (client-generated ID for dedup), read cursor; WebSocket plus history endpoint.
- High-level: gateway holding sockets, conversation-partitioned channel servers, message store.
- Deep dives: partition key and buckets (D11); hot partitions and coalescing (D12, 3.4); huge groups (D13); application-level acknowledgement (Paper 20, 3.2); reconnect storms (2.8, 3.6); gateway mesh limits (PM8, 3.6).

**[Web D11] Discord, "How Discord Stores Billions of Messages"**, 2017-01-13. https://discord.com/blog/how-discord-stores-billions-of-messages
- Cassandra primary key `((channel_id, bucket), message_id)`; ~10-day buckets to stay under 100 MB per partition; Snowflake as clustering key.
- Tombstones: a channel with 1 live message and millions of deletes took 20 s to load. Writing nulls also creates tombstones (16 columns, 4 set on average).
> "We looked at the largest channels on Discord and determined if we stored about 10 days of messages within a bucket that we could comfortably stay under 100MB."

**[Web D12] Discord, "How Discord Stores Trillions of Messages"**, 2023-03-06. https://discord.com/blog/how-discord-stores-trillions-of-messages
- Rust data services with request coalescing, routed by consistent hash on channel ID; migration to ScyllaDB at up to 3.2M messages/s. 177 Cassandra nodes to 72 ScyllaDB nodes. Historical fetch p99 from 40-125 ms to 15 ms; insert p99 from 5-70 ms to 5 ms.
> "If multiple users are requesting the same row at the same time, we’ll only query the database once."

**[Web D13] Discord, "Maxjourney"**, 2023-10-25. https://discord.com/blog/maxjourney-pushing-discords-limits-with-a-million-plus-online-users-in-a-single-server
- One guild with over 1M online. Quadratic fan-out; relays split sessions; passive sessions receive less.
> "If a server has 1000 people online, and they all were to say “I love jello” once, that’s 1 million notifications."

**[Web D14] Slack, "Real-time Messaging"**, 2023-04-11. https://slack.engineering/real-time-messaging/
- Channel Servers (stateful, consistent hashing by channel), Gateway Servers (WebSockets, multi-region), Admin and Presence Servers. ~16M channels per host at peak; global delivery in 500 ms; replacement of a failed Channel Server in under 20 s. Typing indicators bypass the database.
> "At peak times, about 16 million channels are served per host."

**[Web D15] Netflix, "Pushy to the Limit"**, 2024-09-10. See section 2.8. Use for connection registry, autoscaling on connection count, reconnect storms.

- [Community] **Reconnect storms.** HN `axismundi`, 2026-02-13, [47001082](https://news.ycombinator.com/item?id=47001082) [EXPERIENCE] V: "For load balancing you either need sticky sessions or an L7 proxy that can route consistently, and reconnect storms amplify this."
- [Community] HN `jtokoph`, 2023-06-03, [36177663](https://news.ycombinator.com/item?id=36177663) V: "Otherwise, if the server goes down and comes back up, all clients will reconnect at the same time and overload the server." This replied to someone retrying every fixed 15 seconds.
- [Community] Counterweight, HN `bri3d`, 2021-12-22, [29654007](https://news.ycombinator.com/item?id=29654007) V: "Avoiding thundering herd on reconnect is a very explored problem and wasn't too bad."
- [Community] **Ordering: does anyone care?** HN `ZoomZoomZoom`, 2025-08-03, [44776116](https://news.ycombinator.com/item?id=44776116), answers a claim that nobody does with V: "regularly get dozens of messages in a shuffled order". HN `hambofus`, 2016-11-08, [12900363](https://news.ycombinator.com/item?id=12900363) [EXPERIENCE] V: their group left an encrypted messenger because it "didn't have consistent message ordering in group chats".

- [Community] Counter-reading, HN `pm90`, 2024-09-29, [41684022](https://news.ycombinator.com/item?id=41684022) V: teams get asked "why the company isn’t using cassandra / some other hot technology".

### 5.5 Ticket booking / seat reservation

**Spine [Synthesis]**
- Requirements: browse, hold, pay, confirm, release; no double-sell; fairness in a flash sale.
- Estimation: contended row is bounded by commit latency, hundreds/s (2.2), so hot inventory must be split or admission limited.
- Entities + API: event, seat or unit, hold with expiry, order; hold and confirm take an idempotency key.
- High-level: hold in the same database as the ledger of sales; payment outside the transaction; saga for confirm or release.
- Deep dives: specific seat (conditional update, unique or exclusion constraint) vs interchangeable units (`SKIP LOCKED`); hold expiry checked at claim time, never by TTL deletion (2.5); why optimistic control collapses on one hot seat (Paper 17, 3.1); waiting room (D17); late payment after expiry (3.3).

**[Web D16] Shopify, "We replaced Redis with MySQL for inventory reservations—and it scaled"**, 2026-05-12. https://shopify.engineering/scaling-inventory-reservations . **Best source for this chapter.**
- Moved holds from Redis (`DECR`/`INCR`) to MySQL because the hold and the ledger could not be updated atomically across two systems.
- One row per sellable unit plus `SKIP LOCKED`; pool capped at 1,000 rows per item/location and replenished under a lock.
- Lessons: composite primary key halves row locks (2 to 1); READ COMMITTED avoids gap locks; fixed lock order removes deadlocks; the real ceiling was connection hold time, not CPU.
> "Instead of one row per item with a quantity column, we use one row per sellable unit."
> "Those locks blocked the replenishment transaction from inserting new rows and could lead to deadlocks."
> "The claim step (payment processed, permanently deduct inventory) required updating MySQL and cleaning up Redis, and those two operations couldn't be wrapped in a single atomic step."
- Caveat: fungible inventory. For a *specific* seat, `SKIP LOCKED` does not apply; use a conditional update or unique/exclusion constraint on the seat [my reasoning].

**[Web D17] Cloudflare, "Building Waiting Room on Workers and Durable Objects"**, 2021-06-16. https://blog.cloudflare.com/building-waiting-room-on-workers-and-durable-objects/
- Admission control before the sale: global slot budget divided among data centres by recent traffic ratio, so late information limits the overshoot.

- [Community] **Best war story found.** HN `jroseattle`, 2024-10-20, [41895613](https://news.ycombinator.com/item?id=41895613) [EXPERIENCE] V: "We had failed campaigns in the past (over-allocation, under-allocation, duplicate allocation, etc.) so our concern was accuracy." They tried Redis locks, then: "We ultimately settled on...Postgres. Our "distributed lock" was just a composite UPDATE statement using some Postgres-specific features." Result: "not once did we ever have a campaign with ticket distribution failures."
- [Community] **Locking the wrong row.** Stack Overflow, [How to properly use transactions and locks](https://stackoverflow.com/questions/40749730/how-to-properly-use-transactions-and-locks-to-ensure-database-integrity), 2016 V. The asker locks the cart rows; the answer: "you may end up with multiple people buying the same item, if you aren't using SELECT ... FOR UPDATE on step 3." It also shows payment being taken inside the transaction.
- [Community] **Whose reservation is real?** HN `PaulHoule`, 2023-09-09, [37445009](https://news.ycombinator.com/item?id=37445009) V: "it is the real reservation at the hotel that matters, not the state of their system".
- [Community] **Interview framing.** Blind, 2023-10-06, [E6 thread](https://www.teamblind.com/post/what-to-do-different-for-e6-system-design-at-meta-vge10vyj) P: a commenter criticises a popular course's many-table SQL answer and says senior rounds should focus on the flash sale.
- [Community] **Ticketmaster and Taylor Swift, November 2022.** The [HN thread](https://news.ycombinator.com/item?id=33655762) (81 points) is almost wholly about monopoly and pricing. It gives no technical cause; do not cite it as an engineering post-mortem.

### 5.6 Payment system / ledger

**Spine [Synthesis]**
- Requirements: charge once, record every movement, reconcile, refund; correctness before latency.
- Estimation: Stripe 5 billion ledger events/day (2.11); Little's Law with processor timeouts (1.7).
- Entities + API: payment intent, attempt, idempotency record, ledger entry, account; `Idempotency-Key` is a draft (4.6).
- High-level: claim the key and commit, call the processor, record the outcome, post balanced entries, reconcile.
- Deep dives: a timeout is "unknown"; key lifecycle; balance race (locks in 3.1); immutable double entry (D23); reconciliation (D25); a cache must not be the authority for money (PM1).

**[Web D19] Stripe API docs, Idempotent requests**, checked. https://docs.stripe.com/api/idempotent_requests
- API v1: saves first status and body, **including 500s**; keys up to 255 characters; removed after at least 24 h; parameter mismatch is an error. API v2 differs: it re-executes failed work and returns an updated response.
> "For API v1, Stripe saves the status code and body of the first request made with a given idempotency key after endpoint execution begins. Retries with the same key return the saved response, including 500 errors."

**[Web D20] Stripe, "Designing robust and predictable APIs with idempotency"**, 2017-02-22. https://stripe.com/blog/idempotency (backoff, jitter, thundering herd)

**[Web D21] Brandur Leach, "Implementing Stripe-like Idempotency Keys in Postgres"**, 2017-10-27. https://brandur.org/idempotency-keys
> "An atomic phase is a set of local state mutations that occur in transactions between foreign state mutations."
> "once we make our first foreign state mutation, we’re committed one way or another"

**[Web D22] Airbnb, "Avoiding Double Payments in a Distributed Payments System"**, 2019-05-27. https://medium.com/airbnb-engineering/avoiding-double-payments-in-a-distributed-payments-system-2981f6b070bb (read via web.archive.org)
- "Orpheus" library: Pre-RPC, RPC, Post-RPC phases; no network calls allowed inside the Pre-RPC and Post-RPC phases; row-level lock on the key grants a lease with expiry; reads go to the primary only.
> "A good rule of thumb is to have a higher lease expiration than the RPC timeout."

**[Web D23] Stripe, "Ledger: Stripe's system for tracking and validating money movement"**, 2024-02-16. https://stripe.dev/blog/ledger-stripe-system-for-tracking-and-validating-money-movement
- Immutable double-entry log; clearing accounts must return to zero. 5 billion events/day; 99.99% of dollar volume ingested and verified within four days.
> "Transactions previously published into Ledger cannot be deleted or modified, and we can always reconstruct past state by processing all events up to that point."

**[Web D24] Uber, "How LedgerStore Supports Trillions of Indexes"**, 2024-04-04. https://www.uber.com/blog/how-ledgerstore-supports-trillions-of-indexes/ (read via web.archive.org)
- Two-phase index intents for strongly consistent indexes on authorisation holds; eventually consistent indexes for payment history.
> "A consequence of this is that a duplicate charge could be made on the user’s credit card while the original hold remains on the credit card."
- Companion: "Migrating Uber's Ledger Data from DynamoDB to LedgerStore", 2024-04-11. https://www.uber.com/blog/migrating-from-dynamodb-to-ledgerstore/

**[Web D25] Shopify, "10 Tips for Building Resilient Payment Systems"**, 2022-07-28. https://shopify.engineering/building-resilient-payment-systems
- Low timeouts (1 s open, 5 s read/write as a starting point), circuit breakers, Little's Law, ULIDs as idempotency keys for B-tree locality, reconciliation of records and of aggregates against financial partners.
> "With reconciliation we make sure that our records are consistent with those of our financial partners."

**[Web D26] AWS Builders' Library, "Making retries safe with idempotent APIs"**, undated in the fetched page. https://aws.amazon.com/builders-library/making-retries-safe-with-idempotent-APIs/
- Caller-provided request ID (`ClientToken`); semantically equivalent responses; same ID with different parameters is rejected.
> "At Amazon, our preferred approach is to incorporate a unique caller-provided client request identifier into our API contract."

**[Web PM1] Twilio billing incident**, incident 2013-07-18, post 2013-07-22. https://www.twilio.com/en-us/blog/company/communications/billing-incident-post-mortem-breakdown-analysis-and-root-cause-html
- A network partition made all Redis replicas full-resync at once; the overloaded primary was restarted with a wrong config, lost all balances and came up read-only. Auto-recharge saw zero balances and charged cards repeatedly. 1.4% of customers affected (1.1%, then another 0.3% on a premature restart). Balances were restored from an independent double-entry store.
> "the billing system charged customer credit cards to increase account balances without being able to update the balances themselves."
- Lesson: fail closed when state is missing; a cache-like store must not be the authority for money.

**[Web PM2] Violetta Pidvolotska, "Why an idempotency key isn't an idempotency guarantee"**, InfoWorld, 2026-07-02. https://www.infoworld.com/article/4191741/why-an-idempotency-key-isnt-an-idempotency-guarantee.html
- **A composite; numbers and details changed by the author.** Client timeout 2 s, provider answered in just over 3 s, retry charged again. Later gaps: check-then-insert race, key reused with a different amount, cached soft declines, claims stuck in "started".
> "What follows is a composite and doesn’t describe any single system or organization."
> "We tend to think of a network call as having two outcomes: it worked or it didn’t. A timeout is the third."
> "Commit the claim before the provider call goes out. Otherwise, a crash rolls it back and erases the only record that a charge may be in flight."
- Interesting tension: its rule "cache only success" contradicts Stripe v1, which replays even 500s (D19). Good discussion box.

- [Community] **Six clicks.** ["Stripe charged me $714 for duplicate transactions within seconds"](https://news.ycombinator.com/item?id=22312172), 2020-02-12 [EXPERIENCE] V: "they must have hit the submit button over and over. 6 times actually, but luckily their bank blocked all but 3 of the payments." An $8,200 payment. HN `rogerkirkness`, [22312292](https://news.ycombinator.com/item?id=22312292) V: "Two words: idempotency keys."
- [Community] **Key per attempt vs key per intent.** HN `leto_ii`, 2020-02-12, [22312910](https://news.ycombinator.com/item?id=22312910), notes that keys address network failures, not a customer submitting twice. HN `celticmusic`, [22313206](https://news.ycombinator.com/item?id=22313206) V: "You render a UUID into the browser form and send it along with the submission". That joins the two cases.
- [Community] **Mass retry after an outage.** HN `dps` (then Stripe CTO by own statement), 2019-07-12, [20424131](https://news.ycombinator.com/item?id=20424131) V: users without idempotency keys "who simply decided to re-charge all orders in their database during the event might inadvertently double charge some of their customers."
- [Community] **A ledger does not remove the race.** HN `amw-zero`, 2024-01-04, [38873040](https://news.ycombinator.com/item?id=38873040) V: "How can you store ledger operations without locking on the balance? The race condition still exists - you can't accept a withdrawal if the user doesn't have enough funds."
- [Community] **Summing history.** HN `GianFabien`, 2025-06-20, [44325246](https://news.ycombinator.com/item?id=44325246) [EXPERIENCE] V: "trying to determine the current balance of an account when all you have is thousands of prior transactions is tedious at best."

**[Merge note]** `leto_ii` ([22312910](https://news.ycombinator.com/item?id=22312910)) and `celticmusic` together give the rule used in 0.4: create the key when the user forms the intent, not per HTTP attempt.

### 5.7 Ride-hailing / proximity

**Spine [Synthesis]**
- Requirements: location updates, find nearby, match one driver to one trip, trip states, ETA.
- Estimation: drivers x update rate (choose and state it; no sourced rate here); cells by H3 resolution (2.10).
- Entities + API: driver location (ephemeral), rider, trip, offer.
- High-level: lossy in-memory location index, separate transactional match store.
- Deep dives: cell plus neighbours, then rank by travel time; geohash edges; `GEOSEARCH` takes **longitude first** (4.1); exclusive assignment (3.1); trip lifecycle as state machine or transaction (3.3).

**[Web D27] Uber, "H3: Uber's Hexagonal Hierarchical Spatial Index"**, 2018-06-27. https://www.uber.com/blog/h3/ (read via web.archive.org)
> "hexagons have only one distance between a hexagon centerpoint and its neighbors’, compared to two distances for squares or three distances for triangles."

**[Web D28] Uber, "Uber's Fulfillment Platform: Ground-up Re-architecture to Accelerate Uber's Go/Get Strategy"**, 2021-07-27. https://www.uber.com/blog/fulfillment-platform-rearchitecture/ (read via web.archive.org)
- Old: Ringpop consistent-hash ownership, Cassandra + Redis, sagas; split-brain during deploys and failovers could overwrite writes. New: Google Cloud Spanner with transactions across trip and supply entities. More than a million concurrent users.
> "The entire architecture was built on the premise that we should trade off consistency for availability and latency, so consistency was only achieved via a best-effort mechanism."
- Use for: location updates are lossy and high volume, but the *match* (driver accepts one trip) needs a transaction.

**[Paper S9] Nearest neighbours over moving objects (ride-hailing)** (Yu et al., ICDE 2005; Yu et al., arXiv 2023, preprint)

- **Use:** Supports the framing that updates, not queries, dominate, and that road-network distance differs from straight-line distance.
  > "Processing CkNN queries on the road network is central to many location-based services" (PDF p.1)
- **Avoid:** Grid cells (geohash, S2, H3) are candidate filters. Final ranking uses travel time. S2 and H3 have no canonical peer-reviewed paper; cite their documentation.

- [Community] **Geohash edges.** HN `romwell`, 2020-04-10, [22831797](https://news.ycombinator.com/item?id=22831797) V: "East and West London geohashes have no common prefix." The best plain example of why you must query neighbouring cells.
- [Community] **Why hexagons.** HN `ISV_Damocles` (says ex-Uber, worked on H3), 2018-01-12, [16136912](https://news.ycombinator.com/item?id=16136912) V: "hexagons have only one kind of neighbor, neighbors that border on an edge".
- [Community] **PostGIS first?** HN `systemizer`, 2013-09-27, [6454678](https://news.ycombinator.com/item?id=6454678), found PostGIS setup a hassle and liked geohashes for simplicity. Old.
- [Community] **Gap:** no first-hand account of a geo hot spot (stadium, airport) was found.

### 5.8 File / video storage

**Spine [Synthesis]**
- Requirements: resumable upload, sync or playback, dedup, sharing, retention.
- Estimation: part-size arithmetic, S3 limits per prefix (2.4).
- Entities + API: file, version, block or part, upload session; multipart calls in 4.3.
- High-level: metadata service, direct upload to object storage, event, chunked transcode, CDN.
- Deep dives: block lists and dedup (D29); resumption (4.3); parallel transcode (D31, Paper S8); storage tiers (Papers S6, S7); end-to-end checksums (Paper 20); presigned URL failure and expiry.

**[Web D29] Dropbox, "Streaming File Synchronization"**, 2014-07-10. https://dropbox.tech/infrastructure/streaming-file-synchronization
- 4 MB blocks, SHA-256 blocklist, commit returns "need blocks", upload missing blocks, commit again.
> "Every file in Dropbox is partitioned into 4MB blocks, with the final block potentially being smaller."

**[Web D30] Dropbox, "Inside the Magic Pocket"**, 2016-05-06. https://dropbox.tech/infrastructure/inside-the-magic-pocket
> "Magic Pocket is an immutable block storage system."

**[Web D31] Netflix, "Rebuilding Netflix Video Processing Pipeline with Microservices"**, 2024-01-10. https://netflixtechblog.com/rebuilding-netflix-video-processing-pipeline-with-microservices-4e5e6310e359 (read via web.archive.org)
> "We moved from centralized linear encoding to distributed chunk-based encoding. This architecture shift greatly reduced the processing latency and increased system resiliency."

**[Web D32] YouTube, "Reimagining video infrastructure to empower YouTube"**, 2021. https://blog.youtube/inside-youtube/new-era-video-infrastructure/ (custom transcoding chips, 20-33x compute efficiency vs. their previous CPU-based system [baseline paraphrased])

Protocol: HLS is RFC 8216 (2017). CloudFront signed URLs: https://docs.aws.amazon.com/AmazonCloudFront/latest/DeveloperGuide/private-content-signed-urls.html . Multipart in section 4.3.

**[Paper S6] Finding a Needle in Haystack: Facebook's Photo Storage** (Beaver et al., OSDI 2010)

- **Use:** Pack many small files into large volumes and keep the index in memory.
  > "Haystack achieves high throughput and low latency by requiring at most one disk operation per read." (PDF p.1)
- **Numbers:** Over 260 billion stored images (65 billion photos, each kept in several sizes), over 20 PB, and over one million images served per second at peak (2010; the CDN served most requests).
- **Avoid:** The problem was metadata I/O on spinning disks. With managed object storage you do not rebuild this, but small-object overhead still matters.

**[Paper S7] f4: Facebook's Warm BLOB Storage System** (Muralidhar et al., OSDI 2014)

- **Use:** Tier storage by access temperature; use erasure coding once content cools.
  > "f4 currently stores over 65PBs of logical BLOBs and reduces their effective-replication-factor from 3.6 to either 2.8 or 2.1." (PDF p.2)
- **Avoid:** Erasure coding is not free; reads during failure need reconstruction, which is why hot data stayed replicated in Haystack.

**[Paper S8] Warehouse-Scale Video Acceleration: Co-design and Deployment in the Wild** (Ranganathan et al., ASPLOS 2021)

- **Use:** Describes YouTube's pipeline: split into chunks, transcode variants in parallel, reassemble.
  > "breaking the video into chunks, sending them to parallel transcoder worker services, and assembling the results into playable videos." (PDF p.4)
- **Numbers:** 20-33x performance per cost over Google's own tuned CPU baseline. Uploads: "multiple hundreds of hours of video every minute".
- **Avoid:** The gain is from custom hardware, not from chunking.

- [Community] **Presigned URLs fail late.** HN `geekuillaume`, 2019-03-24, [19475702](https://news.ycombinator.com/item?id=19475702) V: "if your key is invalid for any reason, the URL will be signed but the error will only be raised when the client starts the upload."
- [Community] **Gap:** thin. No transcoding war story worth using.

### 5.9 Notifications / job scheduler

**Spine [Synthesis]**
- Requirements: run at a time, retry, priority, cancel; for notifications add channel, preference and dedup.
- Estimation: Dropbox 9,000 tasks scheduled/s, Slack 1.4 billion jobs/day (2.11).
- Entities + API: job (due time, state, lease, attempts, token), run, dead letter.
- High-level: due-time store, poller, queue, workers. SQS alone cannot delay past 15 minutes (2.6).
- Deep dives: claim query (4.2, *composed*); lease expiry with a paused worker (3.1); crash between effect and record (3.2); skip vs double launch (D36); backlogs (D37); priority and deferral (Paper S5); Kafka as a job queue before and after share groups (section 6, item 7).

**[Web D33] Slack, "Scaling Slack's Job Queue"**, 2017-12-06. https://slack.engineering/scaling-slacks-job-queue/
- Kafka placed in front of Redis so enqueue survives a consumer slowdown. Original failure: Redis was full, and dequeue also needed free memory.
> "because dequeuing also requires having enough memory to move the job into a processing list"

**[Web D34] Dropbox, "How we designed Dropbox ATF: an async task framework"**, 2020-11-11. https://dropbox.tech/infrastructure/asynchronous-task-scheduling-at-dropbox
- Task store polled by due time, then SQS, then workers. At-least-once; at most one concurrent execution; 95% of tasks start within five seconds of schedule; per-state timeouts re-enqueue lost tasks.
> "95% of tasks begin execution within five seconds from their scheduled execution time."

**[Web D35] Meta, "FOQS: Scaling a distributed priority queue"**, 2021-02-22. https://engineering.fb.com/2021/02/22/production-engineering/foqs-scaling-a-distributed-priority-queue/
- Sharded MySQL; `deliver_after`, lease, ack/nack; prefetch buffer proportional to per-topic demand.

**[Web D36] Google SRE Book, ch. 24 "Distributed Periodic Scheduling with Cron"**, 2016. https://sre.google/sre-book/distributed-periodic-scheduling/
> "In general, we favor skipping launches rather than risking double launches, as much as the infrastructure allows. This is because recovering from a skipped launch is more tenable than recovering from a double launch."
- Also: Paxos-replicated launch start and end; hash-spread minute (`?` in crontab) against midnight herds.

**[Web D37] AWS Builders' Library, "Avoiding insurmountable queue backlogs"**, 2019-12-05. https://aws.amazon.com/builders-library/avoiding-insurmountable-queue-backlogs/
> "a queue-based system has two modes of operation, or bimodal behavior."

**[Paper S5] XFaaS: Hyperscale and Low Cost Serverless Functions at Meta** (Sahraei et al., SOSP 2023)

- **Use:** The best recent source for a job scheduler: durable queues, criticality, deadlines, quotas, deferral to off-peak, back-pressure from downstream.
  > "To handle load spikes without over-provisioning resources, XFaaS defers the execution of delay-tolerant functions to off-peak hours and globally dispatches function calls across datacenter regions." (PDF p.1)
  > "This means that a DurableQ offers the at-least-once semantics." (PDF p.8)
- **Numbers:** Trillions of calls per day on more than 100,000 servers; 66% daily average CPU utilisation; peak demand 4.3x off-peak.
- **Avoid:** Meta's functions are internal and largely not user-facing, so its deferral freedom does not transfer to interactive work.

- [Community] **Crash between the call and the record.** [Ask HN, 2026-02-27](https://news.ycombinator.com/item?id=47175746) V: "Job crashes before recording success". HN `shineDaPoker`, [47178415](https://news.ycombinator.com/item?id=47178415) V: "just checking a DB flag isn't enough (process can freeze between check and execute, lease expires, another process takes over, both execute)."
- [Community] Ladder of answers, HN `stephenr`, [47177803](https://news.ycombinator.com/item?id=47177803): use the provider's idempotency; otherwise look up whether it already happened; otherwise decide how bad a duplicate is.
- [Community] **Kafka as a job queue.** HN `Xorlev`, 2016-11-01, [12843066](https://news.ycombinator.com/item?id=12843066) [EXPERIENCE] V: "One of the biggest problems with treating Kafka as a job queue is that you suffer from head-of-line blocking."
- [Community] Stack Overflow, [Kafka as a message queue for long running tasks](https://stackoverflow.com/questions/56594857/kafka-as-a-message-queue-for-long-running-tasks), 2019, 17,979 views V: "there is no way to distinguish between a livelock and a legitimate long process." These predate Kafka's share groups (queue semantics); check current Kafka docs before writing it as a present-day limit.
- [Community] **Overbuilt queues.** HN `strken`, 2025-11-03, [45805608](https://news.ycombinator.com/item?id=45805608) V: "companies which started using message queues for systems handling 5 requests per second often struggle to make their system sound and get features out the door."
- [Community] **Wake-up vs truth.** HN `saltcured`, 2025-07-10, [44526695](https://news.ycombinator.com/item?id=44526695) V: "you make sure the polling solution is complete and correct, and the notifier gets reduced to a wake-up signal."

### 5.10 Search typeahead

**Spine [Synthesis]**
- Requirements: top-k by prefix in tens of ms, freshness, filtering, privacy.
- Estimation: one query per keystroke; 10 million queries at 120 bits each is about 150 MB (Derived in this merge from Paper S10).
- Entities + API: phrase, score, prefix lookup.
- High-level: offline build of a static index, in-memory serving replicas, small mutable overlay.
- Deep dives: trie vs precomputed lists; tail latency on fan-out (3.6); popularity counts (3.8); client reuse and debounce.

**[Web D38] Facebook, "The Life of a Typeahead Query"**, 2010-05-17. https://engineering.fb.com/2010/05/17/web/the-life-of-a-typeahead-query/
- Preload first-degree connections into the browser; aggregator fans out to leaf services; privacy check at the web tier; cached results reused for longer prefixes; dark launch by sending a query per keystroke. Built for 400 million users. Old but the only first-hand source found.
> "Aggregators themselves are stateless and have no index of their own."

**[Paper S10] Space-Efficient Data Structures for Top-k Completion** (Hsu & Ottaviano, WWW 2013)

- **Use:** Typeahead: a trie with children ordered by best descendant score returns top-k without scanning the subtree, and fits in one machine's memory.
  > "To be effective, an auto-completion system needs to be responsive, since users expect instantaneous suggestions as they type." (PDF p.1)
- **Numbers:** On the AOL query log with 10 million unique queries, the Completion Trie took 120 bits per query including scores and averaged 3.7 µs to compute a top-10 completion, on a simulated workload.
- **Avoid:** These structures are static and rebuilt offline. Fresh trends need a small mutable overlay (**Derived**).

- [Community] HN `eropple`, 2015-07-26, [9951867](https://news.ycombinator.com/item?id=9951867) [EXPERIENCE] V: "we loaded the entire thing into a memory cache inside our typeahead service, because even relying on memcache was too slow."
- [Community] Privacy is the community's main typeahead topic, e.g. HN `JohnTHaller`, 2014-03-29, [7491441](https://news.ycombinator.com/item?id=7491441) V: "Every keystroke of the search box is sent to Google so the auto-complete results come up." Rarely raised in prep answers.
- [Community] Stack Overflow, [storing a trie for typeahead in distributed systems](https://stackoverflow.com/questions/64353322/what-is-the-most-optimal-way-to-store-a-trie-for-typeahead-suggestions-in-distri), 2020, 13,260 views: evidence of the confusion between the algorithm and its storage.

### 5.11 Ad-click / metrics aggregation

**Spine [Synthesis]**
- Requirements: counts per ad per minute, near-real-time view, billing-grade totals, late data.
- Estimation: the Google exercise numbers (hypothetical: 500,000 queries/s, 10,000 clicks/s, 86.4 TB/day) (1.1, Source 8).
- Entities + API: click event with ID, impression, aggregate window, correction.
- High-level: log, stream job with event-time windows, OLAP store, batch reconciliation.
- Deep dives: event time and watermarks (3.7); dedup by event ID with a bounded window (Paper 16); checkpoint interval bounds freshness (D39); hot ads and pre-aggregation; which totals may be approximate (3.8).

**[Web D39] Uber, "Real-Time Exactly-Once Ad Event Processing with Apache Flink, Kafka, and Pinot"**, 2021-09-23. https://www.uber.com/blog/real-time-exactly-once-ad-event-processing/ (read via web.archive.org)
- One-minute tumbling windows, checkpoint every 2 minutes, Kafka two-phase commit, record UUIDs, Pinot upsert and Hive dedup downstream.
> "The identifiers are used for idempotency and deduplication purposes in the downstream consumers."
> "Double counting clicks, results in overcharging advertisers and overreporting the success of ads."
- Lesson: even with exactly-once enabled end to end, they still carry idempotency IDs. Freshness is bounded by the checkpoint interval.

**[Web D41] Netflix, "Netflix's Distributed Counter Abstraction"**, 2024-11-21. https://netflixtechblog.com/netflixs-distributed-counter-abstraction-8d0c45eb66b2 (read via web.archive.org)
- Best-effort (cache increments) vs eventually consistent (event log plus rollups) vs experimental accurate counters; idempotency token on `AddCount`.
> "Additionally, idempotency is not natively supported, making it unsafe to retry or hedge requests."

SRE Workbook ch. 12 (section 1.1, Source 8) is the estimation companion.

**[Paper 16] Photon: Fault-tolerant and Scalable Joining of Continuous Data Streams** (Ananthanarayanan et al., SIGMOD 2013)

- **Core claim:** Google joined ad clicks with their queries across datacenters by recording joined event IDs in a Paxos-replicated registry, so duplicate workers cannot produce duplicate billable output.
- **Decision it supports:** Billing-grade click pipelines need a durable dedup key and a bounded dedup window. This is the closest published source for the ad-click design.
- **Quotes:**
  > "Before writing a joined event to output, each worker verifies whether the event id already exists in the IdRegistry." (PDF p.3)
  > "The output produced by Photon is used for billing advertisers, reporting revenue to investors in Wall Street, and so on." (PDF p.2)
- **Numbers:** Millions of events per minute at peak, average end-to-end latency under 10 s. Requirement: 99.9999% of events joined within a few seconds and 100% within a few hours.
- **Misreadings to avoid:** Not "exactly-once in real time". The guarantee is at-most-once at every moment, near-exact in real time, exactly-once eventually. Events later than N days are discarded because duplicates can no longer be detected.
- **Feeds:** ad-click aggregation, payments dedup.

- [Community] **How long do you wait?** HN `james_woods`, 2021-01-22, [25871743](https://news.ycombinator.com/item?id=25871743) [EXPERIENCE] V: "I know how long I want to wait, 30 minutes in one of my cases as I know that I've seen 95% of the important data by then."
- [Community] **Watermarks are not a cure.** HN `thom`, 2020-10-20, [24838068](https://news.ycombinator.com/item?id=24838068) V: "Streaming platforms with watermarks make it hard to deal with very late events or long term updates."
- [Community] **Two code paths.** HN `mashraf`, 2014-07-02, [7977222](https://news.ycombinator.com/item?id=7977222) V: "you almost always have to do your transformation logic twice one for batch and one for real time". Pre-dates current stream engines.
- [Community] **Gap:** nothing from ad-billing practitioners on disputes or reconciliation.

#### Metrics / monitoring variant

Google L5 and L6 lists include VM and server-health monitoring (1.2). Only one paper was collected for it.

**[Paper S1] Gorilla: A Fast, Scalable, In-Memory Time Series Database** (Pelkonen et al., PVLDB 2015)

- **Use:** Keep recent metrics in memory, compress with delta-of-delta timestamps and XOR values, and accept small data loss. Feeds metrics and ad dashboards.
  > "Gorilla optimizes for remaining highly available for writes and reads, even in the face of failures, at the expense of possibly dropping small amounts of data on the write path." (PDF p.1)
- **Numbers:** 16 bytes to an average 1.37 bytes per point (12x), at two-hour blocks on Facebook's data. At least 85% of queries were for the past 26 hours. Query latency 73x lower than Facebook's HBase-backed store.
- **Avoid:** Do not promise 1.37 bytes for arbitrary data: about 51% of values were identical to the previous one. The loss tolerance is wrong for billing.

### 5.12 Web crawler

**Spine [Synthesis]**
- Requirements: seed, fetch, extract, store, recrawl; politeness; scope.
- Estimation: pages/s x page size against bandwidth **and** parse CPU; 1999 Mercator vs 2025 single-author run.
- Entities + API: URL, host state, fetched document; mostly internal interfaces.
- High-level: frontier partitioned by host, fetchers, parser, URL-seen and content-seen tests.
- Deep dives: per-host queues; robots.txt rules (D42); adaptive rate (D43); Bloom false positives mean pages silently skipped (3.8); traps and duplicates.

**[Web D42] RFC 9309, Robots Exclusion Protocol**, September 2022. https://www.rfc-editor.org/rfc/rfc9309
- Longest (most specific) match wins; parse limit at least 500 KiB; cache no longer than 24 h unless unreachable; unreachable (5xx) means assume complete disallow. `Crawl-delay` is not in the RFC [from memory].
> "These rules are not a form of access authorization."

**[Web D43] Google, crawl budget docs**, checked. https://developers.google.com/crawling/docs/crawl-budget
> "or responds with server errors (5xx HTTP status codes) or rate-limiting signals (such as HTTP 429), the limit goes down and Google crawls less."
- Per-host politeness as a feedback loop: parallel connections x duration, starting from a conservative default.

**[Paper 23] Mercator: A Scalable, Extensible Web Crawler** (Heydon & Najork, World Wide Web 1999)

- **Core claim:** A crawler's hard parts are the URL frontier with politeness, the URL-seen test and the content-seen test, all of which must keep bounded memory.
- **Decision it supports:** Partition the frontier by host so that one worker owns each host's queue. Deduplicate URLs and content separately.
- **Quotes:**
  > "a web crawler should not attempt to download multiple pages from the same web server simultaneously; better, it should impose a limit on the portion of a web server's resources it consumes." (PDF p.7)
- **Numbers:** About 50 million documents per day over 17 days on four 666 MHz Alpha servers, saturating a 160 Mbit/s link. **Derived:** roughly 580 documents/s, bandwidth-bound rather than CPU-bound.
- **Misreadings to avoid:** A single FIFO frontier is not enough; many workers would hit the same host at once. DNS lookup was a real bottleneck and needs its own cache.
- **Feeds:** web crawler.

- [Community] **The bottleneck moved.** Andrew Chan, ["Crawling a billion web pages in just over 24 hours, in 2025"](https://andrewkchan.dev/posts/crawler.html) ([HN 2026-02-23, 199 points](https://news.ycombinator.com/item?id=47117886)) [MEASURED, one run] V: "I was really surprised by how much of a bottleneck parsing was." Reported P50 uncompressed page size 138KB; final setup about 950 pages/s per node. Prep answers usually name DNS and bandwidth.
- [Community] **Targeted crawls differ.** [Ask HN, 2026-04-24](https://news.ycombinator.com/item?id=47888857) V: DNS stops mattering "when you're only hitting a few hundred domains"; headless browsers and anti-bot systems dominate. States about 500M pages/day.
- [Community] **From the other side.** HN `HankStallone`, 2025-09-05, [45140047](https://news.ycombinator.com/item?id=45140047) V: "Bots that ignore all that and hammer my site dozens of times a second, no." Good opening for politeness.
- [Community] HN `komon`, 2026-10-10, [50028674](https://news.ycombinator.com/item?id=50028674), uses the crawler to list the scoping questions worth asking.

### 5.13 Leaderboard / top-K

**Spine [Synthesis]**
- Requirements: exact or approximate? all-time, windowed, or friends only? rank of an arbitrary user?
- Estimation: do the keys fit in memory? If so, count exactly.
- Entities + API: score event, score, board, window.
- High-level: leaderboard = durable scores plus sorted set; trending = stream plus sketch.
- Deep dives: `ZADD`, `ZREVRANK`, lexicographic ties (4.1); Redis durability, about one second at risk with `everysec` (2.9); sharded top-K merge (Paper S2, 3.8); windows (3.7).

Redis sorted sets (signatures in section 4.1) and Redis Top-K (HeavyKeeper). D41 for counting. No first-hand company post was collected.

- [Community] HN `rawnlq`, 2015-02-14, [9048883](https://news.ycombinator.com/item?id=9048883) V: "A key modeling assumption with streaming data structures is that the stream itself is much much larger than than available memory." If the keys fit in memory, exact counts are fine.
- [Community] HN `Lanzaa`, 2014-04-01, [7509498](https://news.ycombinator.com/item?id=7509498), separates count-min sketch (how many of each) from HyperLogLog (how many distinct), a recurring mix-up.
- [Community] **Gap:** no production count-min story found.

### 5.14 Key-value store (and sharding)

**Spine [Synthesis]**
- Requirements: get, put, delete; per-operation behaviour in a partition; latency target.
- Estimation: DynamoDB per-partition limits as a realistic unit: 3,000 read and 1,000 write units/s (2.5).
- Entities + API: key, value, version or context.
- High-level: partitioner, replicated partitions, log plus SSTables.
- Deep dives: leaderless quorum vs leader per partition; conflict resolution; CAP and PACELC, consistent hashing (3.4); hot keys (3.4); admission control; Bloom filters on SSTables (3.8); hedged reads (3.6).

**[Paper 1] Dynamo: Amazon's Highly Available Key-value Store** (DeCandia et al., SOSP 2007)

- **Core claim:** For some services (the shopping cart), rejecting a write costs more than reconciling conflicting versions later. Dynamo combines consistent hashing with virtual nodes, N/R/W replication, sloppy quorum with hinted handoff, vector clocks and Merkle-tree anti-entropy.
- **Decision it supports:** Choose leaderless, always-writable replication only when the application can merge conflicts. Tune N, R and W per workload.
- **Quotes:**
  > "To achieve this level of availability, Dynamo sacrifices consistency under certain failure scenarios." (PDF p.1)
  > "The common (N,R,W) configuration used by several instances of Dynamo is (3,2,2)." (PDF p.11)
- **Numbers:** Typical SLA is 99.9% of reads and writes within 300 ms (service contract level, not measured latency). In a 24-hour shopping-cart trace, 99.94% of requests saw exactly one version. Applications got successful responses, without timing out, for 99.9995% of requests.
- **Misreadings to avoid:**
  - Dynamo (2007, internal, leaderless) is not DynamoDB (Multi-Paxos leader per partition, see paper 8).
  - R + W > N does not by itself give linearizability. The paper says only that it "yields a quorum-like system", and Dynamo's quorum is sloppy.
  - Last-write-wins is one per-service option in the paper, not Dynamo's only conflict rule. It silently drops concurrent writes.
- **Feeds:** key-value store; cart-like state.

**[Paper 2] Bigtable: A Distributed Storage System for Structured Data** (Chang et al., OSDI 2006)

- **Core claim:** A sorted map, range-partitioned into tablets and stored as an in-memory table plus immutable SSTables, serves very different workloads if clients control locality through row-key design.
- **Decision it supports:** Row-key design is schema design. Range partitioning buys cheap scans; hashing buys even spread.
- **Quotes:**
  > "A Bigtable is a sparse, distributed, persistent multidimensional sorted map." (PDF p.1)
  > "Every read or write of data under a single row key is atomic (regardless of the number of different columns being read or written in the row)" (PDF p.2)
- **Numbers:** None needed; the 2006 benchmark figures are obsolete.
- **Useful detail:** Webtable reverses hostnames in row keys so pages of one domain sit together. Bloom filters let most lookups for non-existent rows or columns avoid disk.
- **Misreadings to avoid:** Bigtable does have transactions, for a single row. "Column store" is also misleading: column families group related columns, but the primary order is by row key.
- **Feeds:** key-value store, chat message storage, web crawler page store.

**[Paper 3] Spanner: Google's Globally-Distributed Database** (Corbett et al., OSDI 2012)

- **Core claim:** If clocks expose their uncertainty as an interval, a database can assign globally meaningful commit timestamps and provide externally consistent transactions, by waiting out the uncertainty before making a commit visible.
- **Decision it supports:** Pay for cross-shard ACID where the invariant needs it (money, inventory) and accept the write latency.
- **Quotes:**
  > "We believe it is better to have application programmers deal with performance problems due to overuse of transactions as bottlenecks arise, rather than always coding around the lack of transactions." (PDF p.4)
  > "After commit wait, the coordinator sends the commit timestamp to the client and all other participant leaders." (PDF p.8)
- **Numbers:** Clock uncertainty in production was typically a sawtooth from about 1 to 7 ms over each poll interval. The expected commit wait is at least twice the average uncertainty (PDF p.8), and is typically overlapped with Paxos communication.
- **Misreadings to avoid:**
  - TrueTime does not make clocks perfect or remove coordination. Read-write transactions still use two-phase locking, Paxos, and two-phase commit across groups.
  - Spanner does not "beat CAP". A minority partition cannot commit writes.
  - Read-only transactions are the lock-free part, not writes.
- **Feeds:** payments/ledger, ticket booking, key-value store.

**[Paper 7] Raft: In Search of an Understandable Consensus Algorithm** (Ongaro & Ousterhout, USENIX ATC 2014)

- **Core claim:** Consensus over a replicated log can be split into leader election, log replication and safety, which is easier to understand and implement than Paxos with equivalent results.
- **Decision it supports:** Use a majority-replicated log for state that needs one agreed order: metadata, leader election, shard maps, a ledger partition. Size at 3 or 5 nodes.
- **Quotes:**
  > "It produces a result equivalent to (multi-)Paxos, and it is as efficient as Paxos, but its structure is different from Paxos" (PDF p.1)
  > "They are fully functional (available) as long as any majority of the servers are operational and can communicate with each other and with clients." (PDF p.2)
- **Numbers:** In a user study, 33 of 43 students answered Raft questions better than Paxos questions; 15 of the 43 had prior Paxos experience. Suggested election timeout: 150-300 ms, assuming a low-latency network (broadcast time far below the timeout).
- **Misreadings to avoid:**
  - Adding nodes to one Raft group does not add write throughput. You scale by running many groups.
  - A leader cannot safely serve a read from local state just because it believes it is leader; Section 8 requires a heartbeat round or a lease.
  - Raft handles crashes, not Byzantine faults.
- **Feeds:** key-value store, job scheduler, payments.

**[Paper 8] Amazon DynamoDB: A Scalable, Predictably Performant, and Fully Managed NoSQL Database Service** (Elhemali et al., USENIX ATC 2022)

- **Core claim:** Predictable latency matters more than peak efficiency. Ten years of operation moved DynamoDB from static per-partition limits to global admission control, and from fragile caches to ones that load their backing store constantly.
- **Decision it supports:** Rate limiting in two layers: a global token budget per table plus local per-partition and per-node caps. Design caches so that losing them does not multiply backend load.
- **Quotes:**
  > "GAC builds on the same idea of token buckets." (PDF p.7)
  > "Thus, the new cache ensures the MemDS fleet is always serving a constant volume of traffic regardless of cache hit ratio." (PDF p.12)
- **Numbers:** Peak of 89.2 million requests/s from Amazon systems during the 66-hour Prime Day 2021. That is Amazon's own traffic, not all of DynamoDB. The metadata cache hit rate was about 99.75%, which is why a cold cache was dangerous (**Derived:** 0.25% misses becoming 100% is a 400x jump). Adaptive capacity eliminated over 99.99% of throttling due to skewed access, but was best-effort, so it was replaced.
- **Misreadings to avoid:** DynamoDB is not leaderless Dynamo: "The replication group uses Multi-Paxos". A high hit rate is a hidden dependency, not only a win.
- **Feeds:** rate limiter, key-value store, ticket booking.

**[Web D44] Apache Cassandra docs, Dynamo architecture**, checked. https://cassandra.apache.org/doc/latest/cassandra/architecture/dynamo.html
- Consistent hashing with vnodes; `W + R > RF`; last-write-wins depends on clocks.
> "Updates resolve according to the conflict resolution rule of last write wins."

**[Web D45] DynamoDB, USENIX ATC 2022** (abstract). https://www.usenix.org/conference/atc22/presentation/elhemali . Paper detail is in Paper 8, section 5.14.

- [Community] **Last write wins loses data.** HN `aphyr` (Jepsen author), 2017-02-09, [13604707](https://news.ycombinator.com/item?id=13604707) V: "Clustering columns do not make Cassandra updates any safer: they only reduce the scope of conflicts."
- [Community] Counter, HN `pkolaczk`, 2017-02-09, [13605270](https://news.ycombinator.com/item?id=13605270): Cassandra users can model around conflicts by putting a client id in the key.
- [Community] **Dynamo the paper is not DynamoDB the product.** HN `tibbar`, 2024-11-19, [42188147](https://news.ycombinator.com/item?id=42188147) V: "Amazon's original Dynamo paper required conflict resolution at the application level, which is a very strange framework to build applications on."

### 5.15 Reported by candidates, not researched

Collaborative editing (Google Docs), online judge (LeetCode; 3 of 8 lists, all Meta), online chess, GitHub Actions, blocking/denylist, parking lot and Amazon Lockers appear in the reported lists (1.2) and have no design-specific sources here. Distributed cache (2 of 8) is covered only through 3.5 and 5.14. Adding any of these needs more research.

### 5.16 Postmortem index

| # | Incident | Subtlety | Chapter fit |
|---|---|---|---|
| PM1 | Twilio, 2013-07-18 | **Repeated charge**: retry loop on a balance that cannot be written | Payments |
| PM2 | Composite, InfoWorld, 2026 | **Double charge**: timeout is "unknown", not "failed" | Payments |
| PM3 | Facebook, 2010-09-23 | **Cache stampede with feedback loop** | Feed, caching |
| PM4 | Slack, 2022-02-22 | **Cache loss plus scatter query** | Feed, chat, sharding |
| PM5 | Discord, 2022-23 | **Hot partition** | Chat, KV store |
| PM6 | Pokemon GO, 2016 | **Synchronised client retries** | Rate limiter, retries |
| PM7 | AWS DynamoDB, 2025-10-19/20 | **Stale check then write**, then congestive collapse | Locks, scheduler |
| PM8 | AWS Kinesis, 2020-11-25 | **All-to-all fan-out hits an OS limit** | Chat gateway mesh |

PM1-PM2 are in 5.6, PM3 in 3.5, PM4 in 5.3, PM5 in 3.4, PM6 and PM8 in 3.6, PM7 in 3.1.

## 6. Conflicts and competing views

1. **Length and split of the interview.** Hello Interview's steps sum to 32-42 minutes; ul Haq caps design at 30; Swizec and interviewing.io talk of an hour; Amazon's loop uses 55-minute interviews. No employer publishes a split. Present the book's split as the book's.
2. **DynamoDB 89.2M requests/s.** Web notes: "service-wide", from the abstract. Paper notes: traffic from Amazon systems during the 66-hour Prime Day 2021, not all of DynamoDB. **Use the paper.**
3. **Push vs pull criterion.** Feeding Frenzy compares producer event rate with consumer query rate per pair. Twitter (2013 talk summary) and HN practice use follower count or "high value users". Both can stand: the first is the cost model, the second a practical reason about write bursts.
4. **Is Twitter a push system?** The 2013 summary describes Redis timelines filled on write; X said in 2023 it had recently stopped using the Fanout Service. Date every statement.
5. **What to replay for an idempotency key.** Stripe API v1 replays the first response including 500s; Stripe v2 re-executes failed work; the InfoWorld composite says cache only success. A design choice, not one right answer.
6. **"Exactly-once".** Kafka, Flink and MillWheel use the term for effects inside their own boundary; Kafka's docs say other destinations need to cooperate; Photon promises at-most-once at every moment and exactly-once eventually; Uber keeps event UUIDs even with end-to-end exactly-once on. Practitioners split on delivery vs processing (3.2). Say "exactly-once effect" and name the boundary.
7. **Kafka as a job queue.** Community items from 2016 and 2019 report head-of-line blocking and long-task trouble. Share groups are production-ready since 4.2 and drop per-partition exclusivity. Present the complaints as true of classic consumer groups.
8. **Skip or repeat a scheduled job.** Google SRE's cron chapter prefers skipping to double launching; Dropbox ATF and XFaaS are at-least-once. Depends on what a duplicate costs.
9. **"At most one concurrent execution" (Dropbox ATF) vs paused workers.** `shineDaPoker` and the lease papers describe a worker resuming after its lease expires. Treat ATF's statement as its reported guarantee; a general design still needs a token or idempotent effect.
10. **Redlock.** Kleppmann: unsafe for correctness without fencing. antirez defends it. Redis docs now say to implement fencing tokens. `jmull`: with a fencing token no lock is needed; `bootsmann` disputes this for multi-node storage without a total order.
11. **Estimation.** Hello Interview (quoted by Barker): generic DAU/QPS arithmetic adds nothing. Barker, and one report about Google: numbers matter. Shared ground in 1.7.
12. **One Postgres vs sharding.** OpenAI: one primary, nearly 50 replicas, millions of QPS, **but** write-heavy work moved to Cosmos DB and no new tables there. Notion and Figma sharded. Interview outcomes for the bare answer "Postgres" also conflict (1.3, Pattern 1).
13. **Distributed transactions.** Helland (2007 opinion) and sagas vs Spanner, DynamoDB transactions and Uber's move to Spanner (3.3). Figma chose not to support atomic cross-shard transactions.
14. **Conflict resolution.** Cassandra: last write wins, clock-dependent. Dynamo 2007: application merge, with last-write-wins as an option. `aphyr` warns about losses; `pkolaczk` says modelling avoids them.
15. **Redis for holds.** Shopify moved from Redis to MySQL for atomicity with the ledger; `jroseattle` tried Redis locks and settled on a composite UPDATE in Postgres. The evidence here favours the database.
16. **YouTube transcoding, 20-33x.** YouTube's blog: compute efficiency against its previous CPU system. The paper: performance per cost over Google's own tuned CPU baseline. Use the paper's denominator. The gain is custom hardware, not chunking.
17. **S3 read rate.** Current AWS text: 11,000; some cached or translated AWS copies still say 5,500.
18. **WebSockets per host.** Benchmarks: 2 million (Phoenix 2015, WhatsApp 2012). Production: ~200,000 (Netflix 2024). Not contradictory, different questions.
19. **Rate-limit headers.** GitHub's post uses `X-RateLimit-Remaining`; the current draft uses `RateLimit-Policy` and `RateLimit`. Neither is an RFC.
20. **Crawler bottleneck.** Mercator (1999): DNS and bandwidth. Chan (2025, one run): parsing. A 2026 targeted crawler: headless browsers and anti-bot systems.
21. **UUID primary keys.** The 99-point "never" answer is about SQL Server clustering. Postgres opinion is split on v4; one team saw lower insert latency with v7, without numbers.
22. **Reconnect storms.** Several practitioners and Netflix treat them as a main risk; `bri3d` calls them well explored and not too bad.

## 7. References

### 7.1 Papers

Crossref counts are from 2026-12-25 and run well below Google Scholar. Throughput and hardware figures from 1997-2015 are historical. USENIX page ranges come from the USENIX site or PDF footers.

- **[Paper 1]** Dynamo: Amazon's Highly Available Key-value Store. G. DeCandia, D. Hastorun, M. Jampani, G. Kakulapati, A. Lakshman, A. Pilchin, S. Sivasubramanian, P. Vosshall, W. Vogels. SOSP 2007, pp. 205-220. DOI 10.1145/1294261.1294281. Crossref cites: 1,769. URL: https://www.allthingsdistributed.com/files/amazon-dynamo-sosp2007.pdf (section 5.14)
- **[Paper 2]** Bigtable: A Distributed Storage System for Structured Data. F. Chang, J. Dean, S. Ghemawat, W. C. Hsieh, D. A. Wallach, M. Burrows, T. Chandra, A. Fikes, R. E. Gruber. OSDI 2006. Journal version: ACM TOCS 26(2), 2008, pp. 1-26, DOI 10.1145/1365815.1365816. Crossref cites: 2,253 (journal). URL: https://static.googleusercontent.com/media/research.google.com/en//archive/bigtable-osdi06.pdf (section 5.14)
- **[Paper 3]** Spanner: Google's Globally-Distributed Database. J. C. Corbett, J. Dean, M. Epstein, A. Fikes, C. Frost et al. OSDI 2012, pp. 251-264. Journal version: ACM TOCS 31(3), 2013, DOI 10.1145/2491245. Crossref cites: 1,178 (journal). URL: https://www.usenix.org/system/files/conference/osdi12/osdi12-final-16.pdf (section 5.14)
- **[Paper 4]** TAO: Facebook's Distributed Data Store for the Social Graph. N. Bronson, Z. Amsden, G. Cabrera, P. Chakka, P. Dimov et al. USENIX ATC 2013, pp. 49-60. URL: https://www.usenix.org/system/files/conference/atc13/atc13-bronson.pdf (section 5.3)
- **[Paper 5]** Scaling Memcache at Facebook. R. Nishtala, H. Fugal, S. Grimm, M. Kwiatkowski, H. Lee et al. NSDI 2013, pp. 385-398. URL: https://www.usenix.org/system/files/conference/nsdi13/nsdi13-final170_update.pdf (section 3.5)
- **[Paper 6]** Feeding Frenzy: Selectively Materializing Users' Event Feeds. A. Silberstein, J. Terrace, B. F. Cooper, R. Ramakrishnan. SIGMOD 2010, pp. 831-842. DOI 10.1145/1807167.1807257. Crossref cites: 51. URL: https://jeffterrace.com/docs/feeding-frenzy-sigmod10-web.pdf (section 5.3)
- **[Paper 7]** Raft: In Search of an Understandable Consensus Algorithm. D. Ongaro, J. Ousterhout. USENIX ATC 2014, pp. 305-319 (Best Paper). Quotes come from the extended version. URL: https://raft.github.io/raft.pdf (section 5.14)
- **[Paper 8]** Amazon DynamoDB: A Scalable, Predictably Performant, and Fully Managed NoSQL Database Service. M. Elhemali, N. Gallagher, N. Gordon, J. Idziorek, R. Krog et al. USENIX ATC 2022, pp. 1037-1048. URL: https://www.usenix.org/system/files/atc22-elhemali.pdf (section 5.14)
- **[Paper 9]** Kafka: a Distributed Messaging System for Log Processing. J. Kreps, N. Narkhede, J. Rao. NetDB workshop 2011. DOI: none found. URL: https://notes.stephenholiday.com/Kafka.pdf (mirror; no publisher copy located) (section 3.7)
- **[Paper 10]** The Dataflow Model. T. Akidau, R. Bradshaw, C. Chambers, S. Chernyak, R. J. Fernández-Moctezuma et al. "The Dataflow Model: A Practical Approach to Balancing Correctness, Latency, and Cost in Massive-Scale, Unbounded, Out-of-Order Data Processing." PVLDB 8(12), 2015, pp. 1792-1803. DOI 10.14778/2824032.2824076. Crossref cites: 585. URL: https://www.vldb.org/pvldb/vol8/p1792-Akidau.pdf (section 3.7)
- **[Paper 11]** The Tail at Scale. J. Dean, L. A. Barroso. Communications of the ACM 56(2), 2013, pp. 74-80. DOI 10.1145/2408776.2408794. Crossref cites: 1,691. URL: https://www.barroso.org/publications/TheTailAtScale.pdf (section 3.6)
- **[Paper 12]** An Improved Data Stream Summary: The Count-Min Sketch and its Applications. G. Cormode, S. Muthukrishnan. Journal of Algorithms 55(1), 2005, pp. 58-75. DOI 10.1016/j.jalgor.2003.12.001. Crossref cites: 1,771. Quotes are from the LATIN 2004 version, LNCS pp. 29-38, DOI 10.1007/978-3-540-24698-5_7. URL: https://dsf.berkeley.edu/cs286/papers/countmin-latin2004.pdf (section 3.8)
- **[Paper 13]** HyperLogLog, and HyperLogLog in Practice. (a) P. Flajolet, É. Fusy, O. Gandouet, F. Meunier. "HyperLogLog: the analysis of a near-optimal cardinality estimation algorithm." AofA 2007, DMTCS Proceedings. DOI 10.46298/dmtcs.3545. **(b):** S. Heule, M. Nunkesser, A. Hall. "HyperLogLog in Practice: Algorithmic Engineering of a State of The Art Cardinality Estimation Algorithm." EDBT 2013, pp. 683-692. DOI 10.1145/2452376.2452456. URL: https://algo.inria.fr/flajolet/Publications/FlFuGaMe07.pdf ; https://static.googleusercontent.com/media/research.google.com/en//pubs/archive/40671.pdf (section 3.8)
- **[Paper 14]** Space/Time Trade-offs in Hash Coding with Allowable Errors (Bloom filter). B. H. Bloom. Communications of the ACM 13(7), 1970, pp. 422-426. DOI 10.1145/362686.362692. Crossref cites: 5,806. URL: https://crystal.uta.edu/~mcguigan/cse6350/papers/Bloom.pdf (section 3.8)
- **[Paper 15]** Lightweight Asynchronous Snapshots for Distributed Dataflows (Flink). P. Carbone, G. Fóra, S. Ewen, S. Haridi, K. Tzoumas. arXiv:1506.08603, 2015 (preprint). URL: https://arxiv.org/abs/1506.08603 (section 3.7)
- **[Paper 16]** Photon: Fault-tolerant and Scalable Joining of Continuous Data Streams. R. Ananthanarayanan, V. Basker, S. Das, A. Gupta, H. Jiang et al. SIGMOD 2013, pp. 577-588. DOI 10.1145/2463676.2465272. Crossref cites: 105. URL: https://static.googleusercontent.com/media/research.google.com/en//pubs/archive/41318.pdf (section 5.11)
- **[Paper 17]** On Optimistic Methods for Concurrency Control. H. T. Kung, J. T. Robinson. ACM TODS 6(2), 1981, pp. 213-226. DOI 10.1145/319566.319567. Crossref cites: 973. URL: https://www.eecs.harvard.edu/~htk/publication/1981-tods-kung-robinson.pdf (section 3.1)
- **[Paper 18]** Life beyond Distributed Transactions, and Idempotence Is Not a Medical Condition. (a) P. Helland. "Life beyond Distributed Transactions: an Apostate's Opinion." CIDR 2007. **(b):** P. Helland. "Idempotence Is Not a Medical Condition." ACM Queue 10(4), 2012, pp. 30-46, DOI 10.1145/2181796.2187821; reprinted CACM 55(5), 2012, pp. 56-65, DOI 10.1145/2160718.2160734. URL: https://www.cidrdb.org/cidr2007/papers/cidr07p15.pdf ; https://queue.acm.org/detail.cfm?id=2187821 (section 3.2)
- **[Paper 19]** Sagas. H. Garcia-Molina, K. Salem. SIGMOD 1987, pp. 249-259. DOI 10.1145/38713.38742. Crossref cites: 437. URL: https://www.cs.cornell.edu/andru/cs711/2002fa/reading/sagas.pdf (scan, noisy OCR) (section 3.3)
- **[Paper 20]** End-to-End Arguments in System Design. J. H. Saltzer, D. P. Reed, D. D. Clark. ACM TOCS 2(4), 1984, pp. 277-288. DOI 10.1145/357401.357402. Crossref cites: 1,265. URL: https://web.mit.edu/Saltzer/www/publications/endtoend/endtoend.pdf (section 3.2)
- **[Paper 21]** Metastable Failures (HotOS 2021, OSDI 2022). (a) N. Bronson, A. Aghayev, A. Charapko, T. Zhu. "Metastable Failures in Distributed Systems." HotOS 2021, pp. 221-227. DOI 10.1145/3458336.3465286. **(b):** L. Huang, M. Magnusson, A. B. Muralikrishna, S. Estyak, R. Isaacs et al. "Metastable Failures in the Wild." OSDI 2022, pp. 73-90. URL: https://sigops.org/s/conferences/hotos/2021/papers/hotos21-s11-bronson.pdf ; https://www.usenix.org/system/files/osdi22-huang-lexiang.pdf (section 3.6)
- **[Paper 22]** Leases, and Chubby (sequencers, now called fencing tokens). (a) C. G. Gray, D. R. Cheriton. "Leases: An Efficient Fault-Tolerant Mechanism for Distributed File Cache Consistency." SOSP 1989, pp. 202-210. DOI 10.1145/74850.74870. **(b):** M. Burrows. "The Chubby lock service for loosely-coupled distributed systems." OSDI 2006. URL: https://web.archive.org/web/2020/https://web.stanford.edu/class/cs240/readings/89-leases.pdf ; https://static.googleusercontent.com/media/research.google.com/en//archive/chubby-osdi06.pdf (section 3.1)
- **[Paper 23]** Mercator: A Scalable, Extensible Web Crawler. A. Heydon, M. Najork. World Wide Web 2(4), 1999, pp. 219-229. DOI 10.1023/A:1019213109274. Crossref cites: 293. The linked PDF is a longer author version covering later crawls. URL: https://www.cs.cornell.edu/courses/cs685/2002fa/mercator.pdf (section 5.12)
- **[Paper 24]** CAP: the proof, and "Twelve Years Later". (a) S. Gilbert, N. Lynch. "Brewer's Conjecture and the Feasibility of Consistent, Available, Partition-Tolerant Web Services." ACM SIGACT News 33(2), 2002, pp. 51-59. DOI 10.1145/564585.564601. The quote below is from their later review, "Perspectives on the CAP Theorem" (linked PDF). **(b):** E. Brewer. "CAP Twelve Years Later: How the 'Rules' Have Changed." IEEE Computer 45(2), 2012, pp. 23-29. DOI 10.1109/MC.2012.37. URL: https://groups.csail.mit.edu/tds/papers/Gilbert/Brewer2.pdf ; https://www.infoq.com/articles/cap-twelve-years-later-how-the-rules-have-changed/ (section 3.4)
- **[Paper 25]** PACELC: Consistency Tradeoffs in Modern Distributed Database System Design. D. J. Abadi. IEEE Computer 45(2), 2012, pp. 37-42. DOI 10.1109/MC.2012.33. Crossref cites: 347. URL: https://www.cs.umd.edu/~abadi/papers/abadi-pacelc.pdf (section 3.4)
- **[Paper S1]** Gorilla: A Fast, Scalable, In-Memory Time Series Database. T. Pelkonen, S. Franklin, J. Teller, P. Cavallaro, Q. Huang, J. Meza, K. Veeraraghavan. PVLDB 8(12), 2015, pp. 1816-1827. DOI 10.14778/2824032.2824078. URL: https://www.vldb.org/pvldb/vol8/p1816-teller.pdf (section Metrics)
- **[Paper S2]** Efficient Computation of Frequent and Top-k Elements in Data Streams (Space-Saving). A. Metwally, D. Agrawal, A. El Abbadi. ICDT 2005, LNCS, pp. 398-412. DOI 10.1007/978-3-540-30570-5_27. URL (technical report): https://www.cs.ucsb.edu/sites/default/files/documents/2005-23.pdf (section 3.8)
- **[Paper S3]** Cache evidence: Twitter's cache study (OSDI 2020) and S3-FIFO (SOSP 2023). (a) J. Yang, Y. Yue, K. V. Rashmi. "A large scale analysis of hundreds of in-memory cache clusters at Twitter." OSDI 2020, pp. 191-208. URL: https://www.usenix.org/system/files/osdi20-yang.pdf . **(b):** J. Yang, Y. Zhang, Z. Qiu, Y. Yue, K. V. Rashmi. "FIFO Queues are All You Need for Cache Eviction." SOSP 2023, pp. 130-149. DOI 10.1145/3600006.3613147. URL: https://jasony.me/publication/sosp23-s3fifo.pdf (section 3.5)
- **[Paper S4]** Distributed Transactions at Scale in Amazon DynamoDB. J. Idziorek, A. Keyes, C. Lazier, S. Perianayagam, P. Ramanathan et al. USENIX ATC 2023, pp. 705-717. URL: https://www.usenix.org/system/files/atc23-idziorek.pdf (section 3.3)
- **[Paper S5]** XFaaS: Hyperscale and Low Cost Serverless Functions at Meta. A. Sahraei, S. Demetriou, A. Sobhgol, H. Zhang et al. SOSP 2023, pp. 231-246. DOI 10.1145/3600006.3613155. URL: https://tangchq74.github.io/XFaaS-SOSP23-Final.pdf (section 5.9)
- **[Paper S6]** Finding a Needle in Haystack: Facebook's Photo Storage. D. Beaver, S. Kumar, H. C. Li, J. Sobel, P. Vajgel. OSDI 2010. URL: https://www.usenix.org/legacy/event/osdi10/tech/full_papers/Beaver.pdf (section 5.8)
- **[Paper S7]** f4: Facebook's Warm BLOB Storage System. S. Muralidhar, W. Lloyd, S. Roy, C. Hill, E. Lin et al. OSDI 2014, pp. 383-398. URL: https://www.usenix.org/system/files/conference/osdi14/osdi14-paper-muralidhar.pdf (section 5.8)
- **[Paper S8]** Warehouse-Scale Video Acceleration: Co-design and Deployment in the Wild. P. Ranganathan, D. Stodolsky, J. Calow, J. Dorfman et al. ASPLOS 2021, pp. 600-615. DOI 10.1145/3445814.3446723. URL: https://gwern.net/doc/cs/hardware/2021-ranganathan.pdf (mirror) (section 5.8)
- **[Paper S9]** Nearest neighbours over moving objects (ride-hailing). (a) X. Yu, K. Q. Pu, N. Koudas. "Monitoring k-Nearest Neighbor Queries over Moving Objects." ICDE 2005, pp. 631-642. DOI 10.1109/ICDE.2005.92. Metadata confirmed in Crossref; **full text not obtained, do not quote**. **(b):** Z. Yu, X. Yu, T. Zhou, Y. Chen, Y. Liu, B. Li. "ODIN: Object Density Aware Index for CkNN Queries over Moving Objects on Road Networks." arXiv:2312.12688v2, preprint (v2 dated 31 Dec 2025). URL: https://arxiv.org/abs/2312.12688 (section 5.7)
- **[Paper S10]** Space-Efficient Data Structures for Top-k Completion. B.-J. (Paul) Hsu, G. Ottaviano. WWW 2013, pp. 583-594. DOI 10.1145/2488388.2488440. URL: https://archives.iw3c2.org/www2013/proceedings/p583.pdf (section 5.10)
- **[Paper S11]** Little's Law as Viewed on Its 50th Anniversary. J. D. C. Little. Operations Research 59(3), 2011, pp. 536-549. DOI 10.1287/opre.1110.0940. URL: https://people.cs.umass.edu/~emery/classes/cmpsci691st/readings/OS/Littles-Law-50-Years-Later.pdf (mirror). Original proof: Little, Operations Research, 1961 (details not checked here). (section 1.7)
- **[Paper S12]** A General Theory of Computational Scalability Based on Rational Functions (USL). N. J. Gunther. arXiv:0808.1431v2, 2008 (preprint). URL: https://arxiv.org/abs/0808.1431 (section 1.7)
- **[Paper S13]** Consistent hashing: the original and the bounded-load version. (a) D. Karger, E. Lehman, T. Leighton, R. Panigrahy, M. Levine, D. Lewin. "Consistent Hashing and Random Trees." STOC 1997, pp. 654-663. DOI 10.1145/258533.258660. URL: https://www.cs.princeton.edu/courses/archive/fall09/cos518/papers/chash.pdf . **(b):** V. Mirrokni, M. Thorup, M. Zadimoghaddam. "Consistent Hashing with Bounded Loads." SODA 2018, pp. 587-604. DOI 10.1137/1.9781611975031.39. URL: https://arxiv.org/abs/1608.01350 (section 3.4)
- **[Paper S14]** The Power of Two Choices, and Prequal. (a) M. Mitzenmacher. "The Power of Two Choices in Randomized Load Balancing." IEEE TPDS 12(10), 2001, pp. 1094-1104. DOI 10.1109/71.963420. URL: https://www.eecs.harvard.edu/~michaelm/postscripts/tpds2001.pdf . **(b):** B. Wydrowski, R. Kleinberg, S. M. Rumble, A. Archer. "Load is not what you should balance: Introducing Prequal." NSDI 2024, pp. 1285-1299. URL: https://www.usenix.org/system/files/nsdi24-wydrowski.pdf (section 3.4)
- **[Paper S15]** MillWheel, and WeChat overload control (DAGOR). (a) T. Akidau, A. Balikov, K. Bekiroğlu, S. Chernyak et al. "MillWheel: Fault-Tolerant Stream Processing at Internet Scale." PVLDB 6(11), 2013, pp. 1033-1044. DOI 10.14778/2536222.2536229. URL: https://www.vldb.org/pvldb/vol6/p1033-akidau.pdf . **(b):** H. Zhou, M. Chen, Q. Lin, Y. Wang et al. "Overload Control for Scaling WeChat Microservices." SoCC 2018, pp. 149-161. DOI 10.1145/3267809.3267823. URL: https://arxiv.org/abs/1806.04075 (section 3.7)

### 7.2 Web sources

URLs for reference numbers and syntax are beside the entries in sections 2 and 4; interview sources are in 1.1.

- **[Web D1]** Twitter, "Announcing Snowflake", 2010 (year from URL). https://blog.twitter.com/engineering/en_us/a/2010/announcing-snowflake (read via web.archive.org)
- **[Web D2]** Discord API reference, Snowflakes, checked. https://docs.discord.com/developers/reference
- **[Web D3]** Stripe, "Scaling your API with rate limiters", 2017-03-30. https://stripe.com/blog/rate-limiters
- **[Web D4]** Cloudflare, "How we built rate limiting capable of scaling to millions of domains", 2017-06-07. https://blog.cloudflare.com/counting-things-a-lot-of-different-things/
- **[Web D5]** Figma, "An alternative approach to rate limiting", 2017-04-12. https://www.figma.com/blog/an-alternative-approach-to-rate-limiting/
- **[Web D6]** X, "Twitter's Recommendation Algorithm", 2023-03-31. https://blog.x.com/engineering/en_us/topics/open-source/2023/twitter-recommendation-algorithm (read via web.archive.org)
- **[Web D7]** High Scalability, "The Architecture Twitter Uses to Deal with 150M Active Users...", 2013. Secondary (summary of a talk by Raffi Krikorian). https://highscalability.com/the-architecture-twitter-uses-to-deal-with-150m-active-users/
- **[Web D8]** Meta, "How machine learning powers Facebook's News Feed ranking algorithm", 2021-01-26. https://engineering.fb.com/2021/01/26/core-infra/news-feed-ranking/
- **[Web D9]** Meta, "TAO: The power of the graph", 2013-06-25. https://engineering.fb.com/2013/06/25/core-infra/tao-the-power-of-the-graph/
- **[Web D10]** Meta, "Cache made consistent", 2022-06-08. https://engineering.fb.com/2022/06/08/core-infra/cache-made-consistent/
- **[Web D11]** Discord, "How Discord Stores Billions of Messages", 2017-01-13. https://discord.com/blog/how-discord-stores-billions-of-messages
- **[Web D12]** Discord, "How Discord Stores Trillions of Messages", 2023-03-06. https://discord.com/blog/how-discord-stores-trillions-of-messages
- **[Web D13]** Discord, "Maxjourney", 2023-10-25. https://discord.com/blog/maxjourney-pushing-discords-limits-with-a-million-plus-online-users-in-a-single-server
- **[Web D14]** Slack, "Real-time Messaging", 2023-04-11. https://slack.engineering/real-time-messaging/
- **[Web D15]** Netflix, "Pushy to the Limit", 2024-09-10. See section 2.8. Use for connection registry, autoscaling on connection count, reconnect storms.
- **[Web D16]** Shopify, "We replaced Redis with MySQL for inventory reservations—and it scaled", 2026-05-12. https://shopify.engineering/scaling-inventory-reservations .
- **[Web D17]** Cloudflare, "Building Waiting Room on Workers and Durable Objects", 2021-06-16. https://blog.cloudflare.com/building-waiting-room-on-workers-and-durable-objects/
- **[Web D18]** Martin Kleppmann, "How to do distributed locking", 2016-02-08 (date from URL). https://martin.kleppmann.com/2016/02/08/how-to-do-distributed-locking.html
- **[Web D19]** Stripe API docs, Idempotent requests, checked. https://docs.stripe.com/api/idempotent_requests
- **[Web D20]** Stripe, "Designing robust and predictable APIs with idempotency", 2017-02-22. https://stripe.com/blog/idempotency (backoff, jitter, thundering herd)
- **[Web D21]** Brandur Leach, "Implementing Stripe-like Idempotency Keys in Postgres", 2017-10-27. https://brandur.org/idempotency-keys
- **[Web D22]** Airbnb, "Avoiding Double Payments in a Distributed Payments System", 2019-05-27. https://medium.com/airbnb-engineering/avoiding-double-payments-in-a-distributed-payments-system-2981f6b070bb (read via web.archive.org)
- **[Web D23]** Stripe, "Ledger: Stripe's system for tracking and validating money movement", 2024-02-16. https://stripe.dev/blog/ledger-stripe-system-for-tracking-and-validating-money-movement
- **[Web D24]** Uber, "How LedgerStore Supports Trillions of Indexes", 2024-04-04. https://www.uber.com/blog/how-ledgerstore-supports-trillions-of-indexes/ (read via web.archive.org)
- **[Web D25]** Shopify, "10 Tips for Building Resilient Payment Systems", 2022-07-28. https://shopify.engineering/building-resilient-payment-systems
- **[Web D26]** AWS Builders' Library, "Making retries safe with idempotent APIs", undated in the fetched page. https://aws.amazon.com/builders-library/making-retries-safe-with-idempotent-APIs/
- **[Web D27]** Uber, "H3: Uber's Hexagonal Hierarchical Spatial Index", 2018-06-27. https://www.uber.com/blog/h3/ (read via web.archive.org)
- **[Web D28]** Uber, "Uber's Fulfillment Platform: Ground-up Re-architecture to Accelerate Uber's Go/Get Strategy", 2021-07-27. https://www.uber.com/blog/fulfillment-platform-rearchitecture/ (read via web.archive.org)
- **[Web D29]** Dropbox, "Streaming File Synchronization", 2014-07-10. https://dropbox.tech/infrastructure/streaming-file-synchronization
- **[Web D30]** Dropbox, "Inside the Magic Pocket", 2016-05-06. https://dropbox.tech/infrastructure/inside-the-magic-pocket
- **[Web D31]** Netflix, "Rebuilding Netflix Video Processing Pipeline with Microservices", 2024-01-10. https://netflixtechblog.com/rebuilding-netflix-video-processing-pipeline-with-microservices-4e5e6310e359 (read via web.archive.org)
- **[Web D32]** YouTube, "Reimagining video infrastructure to empower YouTube", 2021. https://blog.youtube/inside-youtube/new-era-video-infrastructure/ (custom transcoding chips, 20-33x compute efficiency vs. their previous CPU-based system [baseline paraphrased])
- **[Web D33]** Slack, "Scaling Slack's Job Queue", 2017-12-06. https://slack.engineering/scaling-slacks-job-queue/
- **[Web D34]** Dropbox, "How we designed Dropbox ATF: an async task framework", 2020-11-11. https://dropbox.tech/infrastructure/asynchronous-task-scheduling-at-dropbox
- **[Web D35]** Meta, "FOQS: Scaling a distributed priority queue", 2021-02-22. https://engineering.fb.com/2021/02/22/production-engineering/foqs-scaling-a-distributed-priority-queue/
- **[Web D36]** Google SRE Book, ch. 24 "Distributed Periodic Scheduling with Cron", 2016. https://sre.google/sre-book/distributed-periodic-scheduling/
- **[Web D37]** AWS Builders' Library, "Avoiding insurmountable queue backlogs", 2019-12-05. https://aws.amazon.com/builders-library/avoiding-insurmountable-queue-backlogs/
- **[Web D38]** Facebook, "The Life of a Typeahead Query", 2010-05-17. https://engineering.fb.com/2010/05/17/web/the-life-of-a-typeahead-query/
- **[Web D39]** Uber, "Real-Time Exactly-Once Ad Event Processing with Apache Flink, Kafka, and Pinot", 2021-09-23. https://www.uber.com/blog/real-time-exactly-once-ad-event-processing/ (read via web.archive.org)
- **[Web D40]** Apache Flink docs (stable, checked). https://nightlies.apache.org/flink/flink-docs-stable/docs/concepts/time/ , https://nightlies.apache.org/flink/flink-docs-stable/docs/dev/datastream/operators/windows/
- **[Web D41]** Netflix, "Netflix's Distributed Counter Abstraction", 2024-11-21. https://netflixtechblog.com/netflixs-distributed-counter-abstraction-8d0c45eb66b2 (read via web.archive.org)
- **[Web D42]** RFC 9309, Robots Exclusion Protocol, September 2022. https://www.rfc-editor.org/rfc/rfc9309
- **[Web D43]** Google, crawl budget docs, checked. https://developers.google.com/crawling/docs/crawl-budget
- **[Web D44]** Apache Cassandra docs, Dynamo architecture, checked. https://cassandra.apache.org/doc/latest/cassandra/architecture/dynamo.html
- **[Web D45]** DynamoDB, USENIX ATC 2022 (abstract). https://www.usenix.org/conference/atc22/presentation/elhemali . Paper detail is in Paper 8, section 5.14.
- **[Web D46]** Notion, "Herding elephants: Lessons learned from sharding Postgres at Notion", 2021-10-06. https://www.notion.com/blog/sharding-postgres-at-notion
- **[Web D47]** Figma, "How Figma's databases team lived to tell the scale", 2024-03-14. https://www.figma.com/blog/how-figmas-databases-team-lived-to-tell-the-scale/
- **[Web D48]** OpenAI, "Scaling PostgreSQL to power 800 million ChatGPT users", 2026-01-22. https://openai.com/index/scaling-postgresql/
- **[Web D49]** AWS Builders' Library, "Timeouts, retries, and backoff with jitter", 2019-12-05. https://aws.amazon.com/builders-library/timeouts-retries-and-backoff-with-jitter/
- **[Web D50]** Google SRE Book, ch. 21 "Handling Overload", 2016. https://sre.google/sre-book/handling-overload/
- **[Web D51]** AWS Builders' Library, "Caching challenges and strategies", 2019-12-05. https://aws.amazon.com/builders-library/caching-challenges-and-strategies/
- **[Web D52]** Cloudflare, "Sometimes I cache: implementing lock-free probabilistic caching", 2024-12-26. https://blog.cloudflare.com/sometimes-i-cache/ (probabilistic early revalidation vs a cache lock)
- **[Web PM1]** Twilio billing incident, incident 2013-07-18, post 2013-07-22. https://www.twilio.com/en-us/blog/company/communications/billing-incident-post-mortem-breakdown-analysis-and-root-cause-html
- **[Web PM2]** Violetta Pidvolotska, "Why an idempotency key isn't an idempotency guarantee", InfoWorld, 2026-07-02. https://www.infoworld.com/article/4191741/why-an-idempotency-key-isnt-an-idempotency-guarantee.html
- **[Web PM3]** Facebook, "More Details on Today's Outage", 2010-09-23, ~2.5 hours. https://engineering.fb.com/2010/09/23/uncategorized/more-details-on-today-s-outage/
- **[Web PM4]** Slack, "Slack's Incident on 2-22-22", April 2022. https://slack.engineering/slacks-incident-on-2-22-22/
- **[Web PM5]** Discord hot partitions (D12), 2023-03-06.
- **[Web PM6]** Pokemon GO launch, Google SRE Workbook ch. 11, 2018. https://sre.google/workbook/managing-load/
- **[Web PM7]** AWS, "Summary of the Amazon DynamoDB Service Disruption in the Northern Virginia (US-EAST-1) Region", October 19-20, 2025. https://aws.amazon.com/message/101925/
- **[Web PM8]** AWS Kinesis event in us-east-1, November 25, 2020. https://aws.amazon.com/message/11201/

### 7.3 Community sources

Linked inline where used. Longer pieces: Calvin Barker, "Reflections and rantings from a system design interviewer" (2025-12-22); "Sane Engineer" URL shortener post (2026-02-10); topicpartition.io, "Kafka is Fast – I'll use Postgres" (2025-10-29); Recall.ai, "Postgres LISTEN/NOTIFY does not scale" (2025-07, page updated 2026-05-08); garbagecollected.io on SKIP LOCKED queues (2026-10-30); Jaz, "Lossy Timelines" (2025-02-19); Andrew Chan, "Crawling a billion web pages in just over 24 hours, in 2025"; learnitmyway, "I Built a URL Shortener" (2026-11); GitHub, sharded rate limiter (2021-04-05); interviewing.io AI survey (2025); Hello Interview company guides (read 2026-12-25).

## 8. Research limits

All three researchers returned results; none failed. The limits that affect planning come first.

**Affecting chapter choice and depth [Synthesis]**
- **Notifications:** the sources cover queues and schedulers. Nothing was gathered on push providers, email or SMS delivery, user preferences or cross-channel dedup. Plan it as a job scheduler with notifications as the example, or research more.
- **Typeahead:** one 2010 company post and one 2013 paper. Better as a short chapter or part of another.
- **Leaderboard / top-K:** no company post and no production sketch story. Theory and command syntax are solid.
- **URL shortener:** no first-party account at scale. Its strength is estimation and HTTP semantics.
- **Ride-hailing:** no dispatch paper, no hot-spot account, no sourced location-update rate.
- **Ticket booking:** the most reported design, but no ticketing company's own design. Shopify's fungible inventory is the nearest and does not transfer directly to a specific seat.
- **Payments:** ledger design rests on company posts, with no paper; no schema was collected.
- **Not researched at all:** see 5.15. WebSocket protocol details, presence, HLS/DASH specifics and authentication are also thin.
- **All code marked *composed* is untested.**

**From the web research**

- **Not found first-hand:** a URL shortener at scale; a ticketing company's own seat-hold design (Shopify is the nearest); a public double-*booking* postmortem; a company leaderboard post; a modern typeahead post (Facebook 2010 only).
- **Interview criteria:** only Amazon publishes process detail; metacareers.com refused automated fetches. No verified company rubric. Level guidance is from prep vendors.
- **Benchmarks:** Postgres and Kafka figures are vendor-run; the LinkedIn Kafka test is from 2014; the Confluent page is undated and pre-KRaft. There is no neutral current Kafka number here.
- **Read through web.archive.org**, because the live site refused automated fetches: Uber, X, Twitter, WhatsApp, Netflix, Airbnb. Link readers to the live URL, but wording may have changed since the snapshot.
- Statements marked [from memory], [my reasoning], [my inference] or *composed* are not sourced; check before printing.
- **Fast-moving values to re-check at press time:** S3 request rates, Redis/Valkey versions, Kafka version, both IETF drafts, SQS regional quotas.
- Excluded on purpose: undated listicles, SEO system-design posts, and a DEV Community "Stripe webhook postmortem" whose statistics could not be traced.

**From the paper research**

- **Idempotence Is Not a Medical Condition:** citation confirmed, text blocked (ACM 403). Use Helland 2007 for quotes.
- **Ride-hailing/proximity:** weak peer-reviewed basis. No Uber, Lyft or DiDi dispatch paper was found in one search. Rely on official H3/S2 documentation and engineering blogs.
- **Chat and notifications:** no dedicated canonical paper; supported indirectly by Kafka, end-to-end, leases and XFaaS.
- **Payments ledger:** double-entry design has no systems paper here. Use processor documentation (for example, idempotency keys).
- **Token bucket:** no original algorithm paper was collected; DynamoDB 2022 is the production source.
- **Paxos original papers** were not opened. Raft covers the need.
- **Sagas** quote comes from a noisy scan; check the page image.

- Every quote was string-matched against the full text of the linked PDF (ligatures, hyphenation and spacing normalised). "PDF p.N" is the page of that PDF file, not the printed page number. Some quotes are clauses, not whole sentences; do not add a full stop or capital that changes them. Exceptions are marked UNVERIFIED.
- DOIs were resolved in Crossref; "Crossref cites" is Crossref's count on 2026-12-25 and runs well below Google Scholar. USENIX page ranges come from the USENIX site or the PDF footers.
- Lines marked **Derived** are arithmetic or advice from this researcher, not claims made by the paper. Do not attribute them to the authors.
- Throughput and hardware numbers in older papers (1997-2015) are historical. Use them for ratios and reasoning, not as today's capacity figures.

**From the community research**

- [Community] **Reddit: not collected.** Automated access returned 403 and the search tool is refused by the site. r/ExperiencedDevs, r/cscareerquestions, r/leetcode and r/softwarearchitecture are missing entirely. No Reddit quote here, and none should be attributed to it.
- [Community] **Lobsters:** a bot check blocked thread text; search summaries only. **Blind:** public pages through a summariser, so P. **LeetCode Discuss:** blocked.
- [Community] HN dominates, so the sample leans to experienced, US-centred, Postgres-friendly and interview-sceptical voices.
- [Community] GitHub was used for repository lists only; no GitHub Discussions threads were gathered.
- [Community] Thin or missing: geo hot spots, ad billing, count-min in production, video pipelines, a technical Ticketmaster account, employer rubrics.
- [Community] Old items (2011-2019) are kept for the confusion they show, not as current technical advice.

## Freshness ledger

Search and check date for everything: **2026-12-25**. Re-check the first block at press time.

| Item | State when checked | Source date |
|---|---|---|
| S3 GET/HEAD per partitioned prefix | 11,000/s (was 5,500) | AWS, Nov 2026 |
| S3 max object | 50 TB / 48.8 TiB (was 5 TB) | AWS, Dec 2025 |
| SQS max message | 1 MiB (was 256 KiB) | AWS, Aug 2025 |
| SQS FIFO throughput | regional quotas vary | AWS docs, checked |
| DynamoDB limits | AWS docs | checked |
| PostgreSQL | 19.0, `ON CONFLICT DO SELECT` new; 14 end of life 2026-11-12 | 2026-11-19 |
| Kafka | 4.4.0; share groups production-ready since 4.2 | 2026-10-22 |
| Redis | 8.12.2; `DELEX` and `SET IFEQ` since 8.4; tri-licence since 8 | 2026-12-08 |
| Valkey | 9.2.2; `DELIFEQ` | 2026-12-09 |
| Idempotency-Key | draft-09, not an RFC, expires 25 May 2027 | 2026-11-21 |
| RateLimit fields | draft-12, not an RFC, expires 24 May 2027 | 2026-11-20 |
| Resumable upload | IETF draft | 2026-11-22 |
| LISTEN/NOTIFY fix | page says fixed, release unknown | page updated 2026-05-08 |
| Napkin latency table | measured Oct-Nov 2026; blob rows March 2026 | README, checked |
| ClickHouse PostgresBench (vendor) | PG 17/18 | 2026-07-10 |
| Hostim Postgres benchmark (vendor) | PG 16 row | 2026-07-07 |
| Valkey benchmarks | 8.0; 9 | 2024-08-05, 2024-09-13; 2025-10-20 |
| Kafka benchmarks | LinkedIn, old hardware; Confluent, pre-4.0 | 2014-04-27; undated |
| Hello Interview lists and guides | live pages, may change | read 2026-12-25 |
| Amazon SDE II page | undated | checked |
| Hello Interview delivery framework | | 2024-07-07 |
| Google SRE Book / Workbook | | 2016 / 2018 |
| RFC 9110, 6585, 9309, 8216 | stable | 2022-06, 2012-04, 2022-09, 2017 |
| Bitly 301 header | one request | 2026-12-25 |
| Flink, Cassandra, Stripe API, Google crawl, Discord API docs | live docs | checked |

| Web source | Title | Date |
|---|---|---|
| D1 | Twitter, "Announcing Snowflake" | 2010 |
| D2 | Discord API reference, Snowflakes | checked |
| D3 | Stripe, "Scaling your API with rate limiters" | 2017-03-30 |
| D4 | Cloudflare, "How we built rate limiting capable of scaling to millions of domains" | 2017-06-07 |
| D5 | Figma, "An alternative approach to rate limiting" | 2017-04-12 |
| D6 | X, "Twitter's Recommendation Algorithm" | 2023-03-31 |
| D7 | High Scalability, "The Architecture Twitter Uses to Deal with 150M Active Users..." | 2013 |
| D8 | Meta, "How machine learning powers Facebook's News Feed ranking algorithm" | 2021-01-26 |
| D9 | Meta, "TAO: The power of the graph" | 2013-06-25 |
| D10 | Meta, "Cache made consistent" | 2022-06-08 |
| D11 | Discord, "How Discord Stores Billions of Messages" | 2017-01-13 |
| D12 | Discord, "How Discord Stores Trillions of Messages" | 2023-03-06 |
| D13 | Discord, "Maxjourney" | 2023-10-25 |
| D14 | Slack, "Real-time Messaging" | 2023-04-11 |
| D15 | Netflix, "Pushy to the Limit" | 2024-09-10 |
| D16 | Shopify, "We replaced Redis with MySQL for inventory reservations—and it scaled" | 2026-05-12 |
| D17 | Cloudflare, "Building Waiting Room on Workers and Durable Objects" | 2021-06-16 |
| D18 | Martin Kleppmann, "How to do distributed locking" | 2016-02-08 |
| D19 | Stripe API docs, Idempotent requests | checked |
| D20 | Stripe, "Designing robust and predictable APIs with idempotency" | 2017-02-22 |
| D21 | Brandur Leach, "Implementing Stripe-like Idempotency Keys in Postgres" | 2017-10-27 |
| D22 | Airbnb, "Avoiding Double Payments in a Distributed Payments System" | 2019-05-27 |
| D23 | Stripe, "Ledger: Stripe's system for tracking and validating money movement" | 2024-02-16 |
| D24 | Uber, "How LedgerStore Supports Trillions of Indexes" | 2024-04-04 |
| D25 | Shopify, "10 Tips for Building Resilient Payment Systems" | 2022-07-28 |
| D26 | AWS Builders' Library, "Making retries safe with idempotent APIs" | undated |
| D27 | Uber, "H3: Uber's Hexagonal Hierarchical Spatial Index" | 2018-06-27 |
| D28 | Uber, "Uber's Fulfillment Platform: Ground-up Re-architecture to Accelerate Uber's Go/Get Strategy" | 2021-07-27 |
| D29 | Dropbox, "Streaming File Synchronization" | 2014-07-10 |
| D30 | Dropbox, "Inside the Magic Pocket" | 2016-05-06 |
| D31 | Netflix, "Rebuilding Netflix Video Processing Pipeline with Microservices" | 2024-01-10 |
| D32 | YouTube, "Reimagining video infrastructure to empower YouTube" | 2021 |
| D33 | Slack, "Scaling Slack's Job Queue" | 2017-12-06 |
| D34 | Dropbox, "How we designed Dropbox ATF: an async task framework" | 2020-11-11 |
| D35 | Meta, "FOQS: Scaling a distributed priority queue" | 2021-02-22 |
| D36 | Google SRE Book, ch. 24 "Distributed Periodic Scheduling with Cron" | 2016 |
| D37 | AWS Builders' Library, "Avoiding insurmountable queue backlogs" | 2019-12-05 |
| D38 | Facebook, "The Life of a Typeahead Query" | 2010-05-17 |
| D39 | Uber, "Real-Time Exactly-Once Ad Event Processing with Apache Flink, Kafka, and Pinot" | 2021-09-23 |
| D40 | Apache Flink docs | checked |
| D41 | Netflix, "Netflix's Distributed Counter Abstraction" | 2024-11-21 |
| D42 | RFC 9309, Robots Exclusion Protocol | September 2022 |
| D43 | Google, crawl budget docs | checked |
| D44 | Apache Cassandra docs, Dynamo architecture | checked |
| D45 | DynamoDB, USENIX ATC 2022 | 2022 |
| D46 | Notion, "Herding elephants: Lessons learned from sharding Postgres at Notion" | 2021-10-06 |
| D47 | Figma, "How Figma's databases team lived to tell the scale" | 2024-03-14 |
| D48 | OpenAI, "Scaling PostgreSQL to power 800 million ChatGPT users" | 2026-01-22 |
| D49 | AWS Builders' Library, "Timeouts, retries, and backoff with jitter" | 2019-12-05 |
| D50 | Google SRE Book, ch. 21 "Handling Overload" | 2016 |
| D51 | AWS Builders' Library, "Caching challenges and strategies" | 2019-12-05 |
| D52 | Cloudflare, "Sometimes I cache: implementing lock-free probabilistic caching" | 2024-12-26 |
| PM1 | Twilio billing incident | 2013-07-18 |
| PM2 | Violetta Pidvolotska, "Why an idempotency key isn't an idempotency guarantee" | 2026-07-02 |
| PM3 | Facebook, "More Details on Today's Outage" | 2010-09-23 |
| PM4 | Slack, "Slack's Incident on 2-22-22" | April 2022 |
| PM5 | Discord hot partitions | 2023-03-06 |
| PM6 | Pokemon GO launch | 2018 |
| PM7 | AWS, "Summary of the Amazon DynamoDB Service Disruption in the Northern Virginia (US-EAST-1) Region" | October 19-20, 2025 |
| PM8 | AWS Kinesis event in us-east-1 | November 25, 2020 |

Papers carry their year in 7.1; preprints are Papers 15, S9b and S12. Community items carry dates inline.
