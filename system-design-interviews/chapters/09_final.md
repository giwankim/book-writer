# Chapter 9. Key-Value Store: When the Copies Disagree

A key-value store looks like a hash map with a network cable: `put(key, value)`, `get(key)`, and a few machines because it doesn't fit on one. If that were the whole problem, you could solve it before the interviewer finished the sentence, by hashing the key and picking a machine.

The trouble begins with the second copy. One machine will fail, so you keep each value on three. From then on `get` is a harder question than it looks, because the three may not agree. One missed the last write. One is a second behind and doesn't know it. Two clients wrote at the same moment and the copies saw them in opposite orders. A hash map never has to say which of its answers is right.

So the design is about what the store promises when copies differ, and what each promise costs in latency, lost writes, or refused requests. Our earlier designs treated the store as given. This time we build one.

## Requirements

Our store is an internal platform. Other teams keep sessions, shopping carts, and preferences in it. Their needs differ, so ask early: may a read be stale? May a write be lost? The answer is "sometimes" to both, which tells us that the caller should choose for each request or each table.

### Functional

- Put, get, and delete an item by key, with an optional expiry time.
- Write only if the item hasn't changed since the caller read it.
- Group items under one partition key, and list them in order of a second key.

Out of scope: secondary indexes, transactions over several items, and a query language.

### Non-Functional

- **N1.** Inside a region, reads finish in under 10 ms and writes in under 20 ms at p99.
- **N2.** After a node failure, writes to the affected keys resume within 5 seconds. Losing a whole zone loses no acknowledged write.
- **N3.** A conditional write never overwrites a version its caller has not seen. The promise covers one key within one region.
- **N4.** Adding a node moves only that node's fair share of the data, without downtime.
- **N5.** A second region is at most 5 seconds behind at p99. If we lose the first region, the writes in that gap may be lost.

Say N5 aloud and wait for a reaction. Someone has to accept that sentence, and it had better not be you alone.

## Estimation

| Assumption | Value |
|---|---|
| Requests | 400,000/s average, 1,000,000/s peak (×2.5) |
| Mix | 4 reads to 1 write |
| Items | 10 billion of 1 KB |
| Copies | 3, one in each of three zones |
| Partition size limit | 10 GB |

At peak that is 800,000 reads and 200,000 writes a second over 10 TB of data. One Postgres primary was planned at 5,000 writes/s, so we'd need forty of them for the writes alone. This prompt asks for partitioning from the start.

At 10 GB each, 10 TB makes 1,000 partitions, and three copies make 3,000 replicas, or 30 TB. Suppose load were spread evenly. One partition would then see 800 reads and 200 writes a second. For its ceiling we borrow a published figure: a DynamoDB partition delivers at most [3,000 read units and 1,000 write units a second](https://docs.aws.amazon.com/amazondynamodb/latest/developerguide/bp-partition-key-design.html), and for 1 KB items a unit is one strong read or one write. The average partition has room for 3.75 times its reads and 5 times its writes. Only uneven load can hurt us, and one deep dive is about that.

For machines, take 36 nodes, 12 per zone. Each holds 833 GB, which is about 83 replicas, and leads about 28 of them. Every write lands on three nodes and every strong read goes to one, so a node handles 16,700 writes and 22,200 reads a second at peak. If a zone disappears, the other 24 nodes carry 50,000 operations/s each. We assume a node can do 60,000 small operations/s. The loss of a zone set the size of this cluster, and normal load didn't.

## Entities and API

| Entity | Key columns |
|---|---|
| Item | **partition_key, sort_key** (may be empty), value, version, expires_at, updated_at; at most 400 KB |
| Partition map | **partition_id**, hash range, replicas, leader node, epoch |
| Table settings | home region, `replication` async or sync, `writers` one_region or every_region |

| Endpoint | Purpose | Responses |
|---|---|---|
| `GET /v1/tables/{table}/items/{partition_key}/{sort_key}?consistency=` | read one item, `strong` or `eventual` | 200 {value, version}, 404 |
| `PUT` same path {value, expires_at?, if_version?} | write one item | 200 {version}, 409 `version_conflict` |
| `DELETE` same path, optional `if_version` | delete one item | 204, 409 |
| `GET /v1/tables/{table}/items/{partition_key}?from=&to=&limit=&cursor=` | list in sort-key order, up or down, with the same `consistency` choice | 200 |

Any call can get 429 `partition_throttled`. A strong read returns the latest acknowledged write to that key, within its home region; an eventual read may return an older one. `if_version` carries the version the caller last read, and `if_version: 0` means "only if the item does not exist". A 409 includes the `current_version`.

A PUT needs no idempotency key, because it states the final value and repeating it does no harm. That holds only while nobody else writes. If your first attempt succeeded but the response was lost, and another client has since stored something newer, your retry puts the old value back. Callers who care send `if_version`.

## High-Level Design

```mermaid
flowchart LR
  C[Client] --> R[Request router]
  M[Partition map service] -.-> R
  R --> A[(Leader, zone A)]
  A --> B[(Replica, zone B)]
  A --> D[(Replica, zone C)]
  A -.-> E[(Second region)]
```
Figure 1. One partition. The leader orders writes and copies them to two zones, and later to another region.

Follow one PUT. A router hashes the partition key, finds the partition in its cached copy of the map, and sends the request to that partition's leader. The leader checks `if_version`, gives the write the next position in the partition's log, writes it to its own log, and sends it to both follower replicas. When one of them confirms, two of three copies have the write on disk, and the client gets its 200. The wait includes one cross-zone round trip of about 1 ms, which leaves most of N1's 20 ms for disks and queues. The version we return is the log position, so within a region a key's version never repeats, not even after an item is deleted and created again.

Below the log, each node keeps an LSM tree (log-structured merge tree). A write goes to the log and into a sorted table in memory. When that table fills up, it is written out as an immutable sorted file, and a background task called compaction merges files and drops old versions. Writes never wait to find and change a page on disk, which suits a store where each write lands three times. Reads pay for it: the item may be in memory or in any of several files. A small Bloom filter per file answers "definitely not here" and saves most of the useless lookups. Postgres makes the opposite trade. Its B-tree finds a row in one place and updates that place, giving steadier reads for more work per small write.

A delete in an LSM tree is also a write. It adds a marker, a **tombstone**, that hides older versions until compaction removes both. Until then, reads have to step over it. Discord once had a channel with a single live message behind millions of deleted ones, and it took [20 seconds to load](https://discord.com/blog/how-discord-stores-billions-of-messages). Expiry works the same way: we check `expires_at` when we read, because removal from disk happens whenever compaction gets there.

The number to watch is how many partitions have fewer than three healthy replicas. Alert when any partition stays that way for more than 30 minutes, since declaring a node lost and rebuilding it should take about 18. A partition with two copies serves traffic normally, so nobody will complain, but it is one failure away from refusing writes and two from losing acknowledged ones.

## Deep Dive: Which Node Has This Key?

This is N4. Begin with the obvious rule, `hash(key) mod 36`. It spreads keys evenly and needs no lookup table. Then you buy node 37 and the rule becomes `mod 37`. A key stays put only if both remainders agree, so 97.3% of all keys now belong somewhere else. To add 1/37 of capacity you'd copy 29 of your 30 TB.

**Consistent hashing** removes that. Picture the hash values as a ring. Each node sits at some point on it, and a key belongs to the first node clockwise from its hash. A new node takes over only the arc between itself and its predecessor. [Karger and colleagues](https://www.cs.princeton.edu/courses/archive/fall09/cos518/papers/chash.pdf) described it in 1997 as a hash function "which changes minimally as the range of the function changes".

One point per node isn't enough. Random points cut the ring into unequal arcs, and when a node dies its entire arc falls on a single neighbor. So each node gets many points, called virtual nodes. The arcs average out, and a dead node's keys scatter over all survivors. Now node 37 takes 1/37 of the data, 2.7% or 811 GB, a little from everyone.

Even that evens out keys, not requests. When any server may take a request, as in a cache tier, you can add a cap: if a server already has 1.25 times the average load, pass the request on to the next one along the ring. That is [consistent hashing with bounded loads](https://arxiv.org/abs/1608.01350), and the paper reports that Vimeo found 1.25 satisfactory. It doesn't suit us, because the next node along doesn't have the data.

A ring needs no coordinator beyond a list of members. Chapter 10 uses one for exactly that reason. Our store needs coordination anyway, to know who leads each partition, so it can afford something plainer: a table. The hash space is cut into 1,000 fixed ranges, and the **partition map** says which three nodes hold each. Small partitions with a map do the job of virtual nodes, and an operator can also move one partition by hand. In practice we'd add nodes in threes, one per zone, to keep the zones level.

How does a partition move without downtime? The new node copies a snapshot while the old replicas keep serving, then replays the log until it has caught up, and only then replaces an old replica in the map. The change raises that partition's **epoch**, a counter in the map. A router with an outdated map will send a request to the old place. The node there answers "not mine, the epoch is 19", and the router refreshes and tries again.

## Deep Dive: A Quorum Is Not a Promise

This is N3. A claim you'll hear often goes like this: with N = 3 copies, wait for W = 2 on writes and R = 2 on reads. Since R + W > N, every read overlaps every write, so the store is consistent.

The overlap is real. Now trace a write in progress. A client is changing a value from 1 to 2, and so far only copy A has it. Reader one asks A and B, sees 2, and takes the newer. A moment later, reader two asks B and C, and both still say 1. Reader two came later and saw the older value. No machine failed, and every request followed the rule. (Readers can close this gap by writing the newer value back to a quorum before they answer.)

Two writers are worse off. One client's write reaches A and then B, while another's reaches C and then B. Each has its two confirmations. Which one wins? A **quorum** counts copies and gives no order to concurrent writes. And if the store accepts writes on stand-in nodes when the proper ones are unreachable, a sloppy quorum, even the overlap is gone.

This is the leaderless design from Amazon's 2007 paper on [Dynamo](https://www.allthingsdistributed.com/files/amazon-dynamo-sosp2007.pdf), whose common setting for (N, R, W) was (3, 2, 2). It was a deliberate choice, made for the shopping cart, where refusing a write costs more than sorting things out later. When versions conflict, the store keeps both and hands them to the application, which merges them. A merged cart contains every item from both sides. It may also contain something the customer had removed, because a union can't tell "removed here" from "never seen there". How often does it happen? In a 24-hour trace of the cart service, 99.94% of requests saw exactly one version. (Dynamo the paper is not DynamoDB the product, which has a leader for each partition.)

The other common rule is **last write wins** (LWW): each write carries a timestamp, and the higher one stays. The other write is thrown away. If node B's clock is 200 ms behind, a write that B accepts just after one on node A loses to it, though the client was told "OK". For a last-seen time, nobody cares. For a cart or a balance, that is a lost update with a success code.

N3 rules both out, since "only if the version is 7" needs one agreed order of the writes to a key. The plainest way to get it is a leader for each partition. All writes pass through the leader's log, replicated to a majority as in [Raft](https://raft.github.io/raft.pdf).

```text
put(key, value, if_version, epoch):
  if epoch != my_epoch or not lease_is_valid():
    return WRONG_LEADER
  lock key
  current = version(key), or 0 if absent
  if if_version is given and if_version != current:
    return 409 (current)
  position = append_to_log(key, value)
  wait until 2 of 3 logs have position
  apply(key, value, version = position)
  return 200 (position)
```

Take two support agents who open the same preferences at version 7. Both press save, and both requests say `if_version: 7`. The leader handles one first, and the item is now at version 12. The second finds 12 where it expected 7 and gets a 409. The agent sees the change and decides again. This is Chapter 5's conditional update, moved into the store.

Two edges are worth raising before you're asked. If the wait for the second log times out, the leader doesn't know whether the write will survive. It must answer "unknown", like the payment processor in Chapter 6, and keep the key locked until the entry commits or another leader takes over. Otherwise the next `if_version` would be checked against a version that is about to change. And a retry of a conditional write that did succeed gets a 409, caused by its own first attempt. The client reads the item and compares. If its value is there, it's done.

Strong reads go to the leader as well, with one precaution: a leader that has been replaced and doesn't know it would answer from old data. It therefore answers only while it holds a **lease** that its follower replicas have agreed to and that it keeps renewing. Eventual reads go to any replica.

What did we pay? If a leader is unreachable, its keys accept no writes for a few seconds, where Dynamo would have carried on. In Chapter 2's terms, we refuse rather than answer, and our reason is N3. A platform that only stored carts could reasonably choose the other way.

## Deep Dive: One Partition Is on Fire

This is N1 for everybody else. Discord described the symptom in 2023: "One channel and bucket pair received a large amount of traffic, and latency in the node would increase as the node tried harder and harder to serve traffic and fell further and further behind" ([Discord, 2023](https://discord.com/blog/how-discord-stores-trillions-of-messages)). Reads needed a quorum, so queries that touched the slow node for other channels slowed down too, and one busy channel was felt across the cluster.

The first defense is to refuse. A partition gets a token bucket (Chapter 4) set to its ceiling, and requests above that receive 429. It's harsh on one customer and keeps the 27 other partitions this node leads within N1. A second bucket limits the whole table. DynamoDB began with only static limits per partition. Divide a table's 40,000 reads/s over 1,000 partitions and each may do 40/s, so a mildly popular key is throttled while the table sits idle. Its engineers moved to [global admission control](https://www.usenix.org/system/files/atc22-elhemali.pdf), a table-wide token budget with caps for partitions and nodes behind it.

The next step is to split a **hot partition**. If its load comes from many keys, cutting its hash range in half sends half of them to another node. But if one key takes all the traffic, the split puts that key in one half and leaves an empty partition beside it. Neither a split nor a ring can divide one key.

Say a single item is read 9,000 times a second, three times the ceiling. What is left?

- Eventual reads. Spread over three replicas, that is 3,000/s each, exactly at the limit and with no headroom.
- Coalescing. If a router already has a read for this key in flight, later requests wait for its result. Discord does this in front of its database: "If multiple users are requesting the same row at the same time, we'll only query the database once." With 5 ms per read, one router sends at most 200 reads a second for one key, so ten routers send at most 2,000/s however many people ask.
- A cache, once those two are not enough.

Coalescing has a catch. A read leaves the leader with value 1, a write of 2 completes, and then a new strong read arrives at the router and joins the one in flight. It gets 1, although the write finished before it asked. So only eventual reads may join a read in progress. Strong ones have to wait for the next.

Hot writes are harder, since every copy must take every write. If the item is a counter, spread it over ten keys, `sale#0` to `sale#9`, add to a random one, and sum all ten when reading. Each key takes a tenth of the writes. You give up the conditional write on the total, because no single version covers it, so this fits likes and not seats. Often the better cure is in the key itself. A partition key of today's date sends every write in the company to one partition until midnight.

## Deep Dive: Losing a Node, a Zone, a Region

This is N2 and N5, taken as one failure that keeps getting bigger.

```mermaid
sequenceDiagram
  participant A as Leader A
  participant B as Replica B
  participant C as Replica C
  participant M as Partition map
  A->>B: log entry 12
  B-->>A: stored
  Note over A: stalls
  Note over B,C: heartbeats missed, lease ends after 2 s
  B->>C: vote for me, last entry 12
  C-->>B: yes
  B->>M: leader is B, epoch 19
  A->>C: log entry 13, epoch 18
  C-->>A: rejected
```
Figure 2. A stalled leader returns after its partition has moved on.

A **node** stalls. Its follower replicas miss several heartbeats, wait until the 2-second lease must have expired (plus a margin for clocks that run at different speeds), and elect a new leader. Only a replica whose log is complete enough for a majority can win. Every acknowledged write is on two of three copies, and any two copies that vote include at least one that has it. The new leader records itself with epoch 19 and commits an entry of its own, which also settles whatever the old leader left unfinished, such as entry 12. Then writes resume, within 5 seconds.

Then the old leader wakes up, still sure of itself. Its lease has expired, so it won't serve reads. Its log entries carry epoch 18 and the others reject them. This is Chapter 7's fencing token under another name: the clock decided when a new leader could be chosen, and the epoch decides whose writes count.

We don't rebuild anything yet, because most nodes that vanish are rebooting. After 5 minutes the node is declared lost and its 83 replicas are copied to the other 11 nodes in the same zone. At 100 MB/s each, 833 GB takes about 13 minutes. Copying to one replacement machine would take 2.3 hours. Many small partitions pay off here. (A replica that was merely away for a while replays the log. Leaderless stores, which have no single log to replay, compare trees of hashes, called Merkle trees, and copy only the ranges whose hashes differ.)

A **zone** goes dark. Each partition loses one copy, the remaining two form a majority, and acknowledged writes are safe. But two of two must now confirm each write, so one slow node is enough to slow its partitions. And don't let the 5-minute rule fire for 12 nodes at once. The copies belong in the zone that is down, so there is nowhere to put them until it returns.

A **region** is different, because the distance is. Our second region is 50 ms away. Wait for it, and every write takes at least 50 ms, which breaks N1's 20 ms. Don't wait, and you may lose whatever is in flight. With a typical lag of 1 second, that is 80,000 acknowledged writes at average load and 200,000 at peak. At the 5 seconds that N5 allows, it is five times as many. No quorum setting gets around this. The table setting `replication` lets each team choose, with asynchronous as the default, and a team that chooses `sync` accepts a slower write.

Failing over is also a decision to abandon those writes. Stop the first region before promoting the second. If it is only cut off, it still has its majorities and goes on acknowledging writes that will be abandoned too. When the first region comes back, it holds entries that the second never saw. Its epoch is out of date, so it can't resume as the home region. We keep the orphaned writes in a list for the table's owner, because a store can't know whether a two-hour-old preference should replace a newer one.

Some teams will ask to write in both regions. With `writers` set to `every_region` they can, and conflicts are settled by last write wins on (timestamp, region). Both regions end up agreeing. Of two concurrent writes, one silently disappears, and N3 no longer holds between regions, which is why N3 says "within one region".

## If the Interviewer Changes the Prompt

"Good. Now make it a distributed cache." This is a common turn, and it tests whether you know which part of the design served which requirement. Go down the list.

N1 gets tighter: a cache should answer in about a millisecond, so values stay in memory and a write waits for no other zone. N2 changes the most. Nothing in a cache is the only copy, so the log goes, and "no acknowledged write is lost" becomes "a miss is always allowed". You drop at least one of the three replicas. Keep a second only if the database behind the cache couldn't survive the misses from one dead node, which is the calculation we did for timelines in Chapter 8. N3 usually goes too, though a version on each entry is cheap and stops a late refill from replacing newer data. N4 stays, and gets easier, because a key that moves can simply be missed once. That makes the ring attractive again, bounded loads included. N5 disappears: each region fills its own cache.

Then add what a store didn't need. Memory is finite, so entries must be evicted, and each one needs a time to live. A miss on a popular key now causes a stampede, so the refill lease from Chapter 8 comes with the design. The hot key hasn't gone anywhere either: one very popular key still lands on one node.

Then test the vocabulary on a real product. The [Cassandra documentation](https://cassandra.apache.org/doc/latest/cassandra/architecture/dynamo.html) says: "Updates resolve according to the conflict resolution rule of last write wins." You may have read past that sentence before. Now it tells you that two concurrent writes to the same cell leave one survivor, that clocks choose which, that the loser was told it had succeeded, and that raising R and W won't change any of it.
