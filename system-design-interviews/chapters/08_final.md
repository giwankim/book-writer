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

N2 is a deliberate concession. If the product owner insisted that a post appear everywhere at once, much of what follows would not be allowed. Five seconds of staleness is what we trade for speed.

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

The third number is easy to forget. The list holds IDs, and somebody has to turn them into posts. At peak that is 34,800 × 20 = 696,000 post reads/s. With 99% of them answered by a cache, the database sees 6,960/s. With 90%, it sees 69,600/s. Nine points of hit rate are a factor of ten at the database, which is what N4 is about.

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
flowchart LR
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

Publishing is one transaction in Postgres: the post row and an outbox row, the pattern from Chapter 6. The author gets a 201 as soon as it commits. Everything after that is asynchronous. A relay moves the event to the `posts.created` topic, a splitter looks up the author's followers and cuts them into batches, and timeline workers add the post ID to each follower's list.

Reading goes the other way. The feed service reads the user's timeline, merges in posts from a few very large authors, takes the newest 20 IDs, and fetches their bodies from the post cache. This last step is called hydration, and it is where deleted posts disappear: the ID may still sit in a million timelines, but the body says `deleted_at` and the post is dropped. If you later add ranking, it goes between the merge and hydration, over a few hundred candidates instead of 20.

Postgres holds the truth. Any timeline can be thrown away and rebuilt from posts and follow edges, so we don't push to users who have been away for 30 days. When one comes back, we rebuild the list.

That rebuild hides a small trap. A worker that adds a post to a timeline that doesn't exist would create a list with one entry, and the feed service would take it for the user's whole feed. So the worker checks that the key exists and adds the ID in one atomic script, as in Chapter 4, and otherwise skips the user. The rebuild then has to cover the moment before its key appeared: it queries Postgres, writes the list, and queries once more for the last minute's posts. Following or unfollowing someone uses the same path: we delete the timeline, and the next read rebuilds it.

Operationally, watch the hit ratio of the post cache and alert below 98%. That sounds healthy until you do the subtraction: 2% of 696,000 is 13,920 reads/s, twice the database load that the 99% plan allows for. The alert guards N4 while there is still room.

## Deep Dive: Push, Pull, or Both

This is N2 and N3. Pushing (fan-out on write) does the work when a post is created. Pulling (fan-out on read) does it when a feed is opened. Which costs less?

The clearest published treatment is Feeding Frenzy, by [Silberstein and colleagues at SIGMOD 2010](https://jeffterrace.com/docs/feeding-frenzy-sigmod10-web.pdf). It decides separately for every pair of one author and one follower, by comparing two rates: how often this author posts and how often this follower reads. If the reader opens the feed more often than the author posts, push, because each copy is written once and read many times. If the author posts more often than the reader looks, pull. The authors also show that making this local choice for each pair gives the lowest total cost.

Put our averages in. An author posts 0.2 times a day and a reader opens the feed 10 times a day, so reads outnumber posts fifty to one and pushing wins by a wide margin. Swap in a news bot that posts 50 times a day and a reader who opens the app twice a week, and pushing writes 175 copies between two visits, many of which are trimmed before anyone sees them.

Notice what the model leaves out: the number of followers. The usual interview rule says "pull for celebrities", and on total cost alone that isn't what the paper found. A celebrity who posts rarely to followers who read constantly is a fine case for pushing. The reason to pull is the burst. Say the workers have 100,000 writes/s to spare. A post to 10 million followers takes them 100 seconds, which breaks N2 for that author, and during those 100 seconds everybody else's posts wait in the same queues, which breaks N3. An old secondhand figure shows the size of the problem: a [2013 summary of a Twitter talk](https://highscalability.com/the-architecture-twitter-uses-to-deal-with-150m-active-users/) reported up to 5 minutes for a post to reach 31 million followers.

So we push for authors with up to 100,000 followers, where one post takes a second of spare capacity, and pull above that. For a pulled author the fan-out is a single write to `recent:{author_id}`. Each feed open then reads the `recent` lists of the large authors that this user follows, kept as a short list next to the timeline, and merges them with it.

What does the pull side cost? An author with 10 million followers who each open the feed 10 times a day gets 100 million reads a day on one key, about 3,480/s at peak. One Redis node can take that. An author followed by everybody would get all 34,800/s, a third of a node's planned capacity on a single key. That is a **hot key**: adding Redis nodes doesn't help, because the key lives on one of them. The fix is a copy in the memory of each feed server, kept for one second. The number of reads on the key then depends on how many feed servers there are, and no longer on how many followers the author has.

An author who crosses 100,000 needs a transition. We start writing the `recent` list, add the author to the followers' short lists in the background, and stop pushing only when that is done. In between, a post can arrive by both routes. The merge drops duplicates by `post_id`, so nobody sees it twice.

## Deep Dive: The Fan-Out Pipeline

This one also serves N2 and N3, from the workers' side. Follow a post by an author with 100,000 followers. The first version of the pipeline had one topic: a worker read "author 9 posted 5", looped over the followers, and wrote. Assume one worker manages 10,000 timeline writes a second. That event keeps it busy for 10 seconds.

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

This is N4, and it has happened to larger teams than yours. In September 2010 Facebook was down for about two and a half hours. The stored copy of a configuration value had been changed to one that clients judged invalid. Every client that saw it tried to repair the cache by querying the databases, which only held the same bad value. The databases were overwhelmed and returned errors, and "every time a client got an error attempting to query one of the databases it interpreted it as an invalid value, and deleted the corresponding cache key" ([Facebook Engineering, 2010](https://engineering.fb.com/2010/09/23/uncategorized/more-details-on-today-s-outage/)). Each failure emptied more of the cache, which caused more queries, even after the value had been corrected. They had to stop all traffic to those databases, which meant turning off the site.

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
