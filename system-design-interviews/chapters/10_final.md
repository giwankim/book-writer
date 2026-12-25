# Chapter 10. Chat: Ten Million Open Connections

In 2023 an engineer at Discord explained the company's scaling problem with a very small message. "If a server has 1000 people online, and they all were to say 'I love jello' once, that's 1 million notifications" ([Discord, "Maxjourney"](https://discord.com/blog/maxjourney-pushing-discords-limits-with-a-million-plus-online-users-in-a-single-server)). A thousand short sentences are nothing to store. Delivering them is a thousand times as much work.

The multiplication is familiar from Chapter 8, where one post became many timeline writes. A feed, though, may be five seconds late, and nobody notices when two posts swap places. Chat is a conversation. The answer must not appear before the question, a message must not vanish after the phone has shown it as sent, and the person waiting for a reply is looking at the screen.

There is a second difference. In every design so far, a request came in, an answer went out, and the server forgot the client. Here the server has to be able to speak first, so the client keeps a connection open, and that connection lives in the memory of one machine. What happens to it when the machine goes away? With ten million of them, that question shapes the design.

## Requirements

### Functional

- Users send text messages in direct chats and in groups of up to 1,000 members.
- Members who are online receive messages as they are sent. Members who were offline catch up when they return.
- Users can scroll back through the history and see how far others have read.

Out of scope: media, end-to-end encryption, search, and push notifications to phones that aren't connected (a job for Chapter 7's scheduler).

Ask about the group limit early. A thousand members and a hundred thousand members are different systems, and the interviewer may not have thought about which one they mean.

### Non-Functional

- **N1.** A message reaches online members in the same region in under 500 ms at p99.
- **N2.** A message we have acknowledged to its sender is never lost.
- **N3.** Every conversation has one order, and all members see that order.
- **N4.** Losing a zone does not become an outage: clients are connected again within about a minute, and no surviving host goes over 100,000 connections.

## Estimation

| Assumption | Value |
|---|---|
| Daily users, messages each | 50M, 40 per day |
| Average recipients per message | 5 |
| Connections at the same time | 10M |
| Stored size of a message | 300 bytes |
| Peak factor | ×3 |

Messages arrive at 23,100/s on average and 69,300/s at peak. With five recipients each, that becomes 116,000 deliveries/s on average and 347,000/s at peak.

Could one Postgres store them? The peak is fourteen times our planning number for writes, and the volume settles it: 600 GB a day, 219 TB a year, 657 TB with three copies. So messages go to the store we built in Chapter 9, with a leader for each partition and three replicas. They get a cluster of their own, because that platform was sized for 10 TB. Conversations and memberships are small and relational, change rarely, and stay in Postgres, sharded by `conversation_id`.

Then the connections. Chapter 2 planned 100,000 per host, which suggests 100 hosts for 10 million. But if a zone fails, the hosts that are left must hold all 10 million, so we need 100 after losing a third: 150 hosts, 66,700 connections each on a normal day. Notice what sized this fleet. The message rate is only about 2,300 deliveries/s per host at peak, and heartbeats every 30 seconds add 2,220/s that never leave the host's memory.

## Entities and API

| Entity | Key columns |
|---|---|
| `conversations` (Postgres) | **conversation_id**, kind, created_by, idempotency_key |
| `conversation_members` (Postgres) | **conversation_id, user_id**, last_read_seq, joined_at |
| `messages` (partitioned store) | partition key **(conversation_id, bucket)**, sort key **seq**; sender_id, client_message_id, body, sent_at |
| `conn:{user_id}` (Redis) | IDs of the gateways where this user is connected |

A second copy of the memberships, keyed by user, serves the conversation list.

| Endpoint | Purpose | Responses |
|---|---|---|
| `GET /v1/ws` | upgrade to a WebSocket | 101 |
| `POST /v1/conversations` | create, with `Idempotency-Key` | 201 |
| `GET /v1/conversations` | the caller's conversations | 200 |
| `GET /v1/conversations/{conversation_id}/messages?after_seq=&limit=` | history and catching up (`before_seq` to scroll back) | 200 |

On the WebSocket, both sides send small JSON frames:

```json
{"type":"send","client_message_id":"5f0c…","conversation_id":"8001","body":"dinner at 7?"}
{"type":"ack","client_message_id":"5f0c…","seq":318}
{"type":"message","conversation_id":"8001","seq":318,"sender_id":"42","body":"dinner at 7?","sent_at":"2026-12-01T18:02:11Z"}
{"type":"read","conversation_id":"8001","up_to_seq":318}
```

The first and last come from clients, the middle two from the server. The client creates `client_message_id` when the user presses send and reuses it on every resend, so it plays the part of the idempotency key. `seq` is the message's number within its conversation: 1, 2, 3, with no gaps. Most of what follows depends on those two fields.

## High-Level Design

```mermaid
flowchart LR
  A[Sender] --> G1[Gateway 1]
  G1 --> O[Channel server]
  O --> M[(Messages)]
  O --> R[(Connection cache)]
  O --> G2[Gateway 2]
  G2 --> B[Recipient]
  O --> P[(Conversations)]
```
Figure 1. The sender's gateway hands the message to the conversation's owner, which stores it and delivers it.

Two kinds of servers do the work. **Gateways** hold the WebSockets. They know which users are connected to them and nothing about conversations. **Channel servers** each own a share of the conversations. The owner of a conversation numbers its messages, stores them, and sends them out. Slack describes a [similar split](https://slack.engineering/real-time-messaging/), with stateful channel servers behind gateway servers. We run 30 channel servers, ten per zone, for about 2,300 messages/s each at peak.

Follow a message. The sender's gateway finds the owner of conversation 8001 and forwards the frame. The owner checks that the sender is a member, gives the message `seq` 318, and writes it to the message store. When the store has it on two of three replicas, the owner looks up which gateways hold the other members, sends each gateway one copy with a list of its users, and acknowledges the sender. Members who aren't connected are skipped and will ask for what they missed.

Not everything deserves this care. "Ana is typing" and the green dot go from gateway to owner to gateways and are never stored. If one is lost, the next one corrects it. Read positions sit in between. The gateway holds `read` frames for a few seconds and passes on only the highest `up_to_seq`, so a user who scrolls through fifty messages causes one small update.

For operations, watch the rate of new connections per gateway and alert above 1,000 a second. On a normal day it is a tiny fraction of that. The planned loss of a zone brings 1,110/s to each surviving host, so the alert says that N4 is being tested right now, whatever the cause.

## Deep Dive: From Send to Ack

This is N2 and N3. The first idea for ordering is to sort by time. Whose time? Two phones disagree by seconds, so a reply can carry an earlier timestamp than its question. Server time is better but still comes from several machines: the question passes through a gateway whose clock is 40 ms ahead, the answer through one that isn't, and they swap again. Our Snowflake-style IDs are only roughly ordered across machines for the same reason.

So we let one process per conversation hand out numbers. That gives us order, and gaps in the numbers become visible to everyone, which turns out to be as useful. But "one process" is a wish. Chapter 7's worker taught us that the old owner may not know it has been replaced. Let's trace that.

```mermaid
sequenceDiagram
  participant A as Old owner A
  participant S as Message store
  participant B as New owner B
  Note over A: stalls, next seq 318
  B->>S: read the last messages
  S-->>B: 317 is the newest
  B->>S: insert 318 if absent
  S-->>B: stored
  Note over A: wakes up
  A->>S: insert 318 if absent
  S-->>A: 409 conflict
  Note over A: drops the conversation
```
Figure 2. Two servers believe they own the conversation, and the store settles it.

Every message is a conditional insert, `if_version: 0` in Chapter 9's terms: store this only if nothing exists under (conversation, bucket, 318). Both owners try, one succeeds, and the loser learns that it is out of date. It doesn't matter which one wins. If A had been slightly faster, B would have received the 409, reloaded, and continued at 319. The order stays single because the store decides it. Ownership only makes conflicts rare, and an owner that takes over reads with strong consistency, so it starts from the true end of the conversation.

There is a hole in this if you're generous with parallelism. Suppose A, before it stalled, had been allowed to send 318 and 319 at the same time. When it wakes, 318 is rejected, but 319 may be accepted if B hasn't used that number yet. Now A's second message sits in B's conversation. So an owner keeps only one insert in flight per conversation, and drops the conversation at the first 409. At about 5 ms per insert, a conversation can still take 200 messages a second. No group of people can read that fast.

A timeout is again a third outcome. If the store doesn't answer, the owner can't tell whether 318 exists, so it repeats the same insert. A 409 now has two possible meanings, and reading the item tells them apart. If 318 carries our own `client_message_id`, the first attempt worked. If it carries another one, someone else owns the conversation.

Now the sender's side. The phone sends, the train enters a tunnel, and no ack arrives. The client sends the same frame again with the same `client_message_id`. The owner remembers the IDs of the last 1,000 messages in each active conversation. It finds this one and answers with `seq` 318 instead of storing a second copy. A new owner rebuilds this memory from the store when it takes over, by reading those 1,000 messages. A resend that arrives more than 1,000 messages late can still get in twice, so clients also drop repeats by `client_message_id`.

When exactly should the owner acknowledge? Certainly after the store has confirmed, or N2 is a lie. But look at the crash right after that. If we acknowledge first and deliver second, the owner can die in between. The message is safe and the sender is content. The recipients, connected and healthy, know nothing, and if nobody writes again they won't find out for hours. So we hand the message to the gateways first and acknowledge second. If the owner dies before the ack, the client resends, the new owner finds 318 in its memory, sends it to the gateways again, and acknowledges. Recipients who already have 318 ignore the repeat. We give an unreachable gateway 50 ms and then acknowledge anyway, so that one sick host doesn't hold up everyone's sends. The owner keeps trying that gateway in the background. If it is dead, its clients reconnect and catch up.

What still slips through is caught by the numbers. A client that holds 317 and receives 319 knows that it is missing exactly one message and requests `after_seq=317`. It shows 319 once 318 has arrived. Without dense numbers, it could only suspect.

## Deep Dive: Two Billion Messages a Day

This is N2 on disk. Chapter 9's store asks one thing of us, a partition key and a sort key. It keeps items under one partition key together and sorted, and a partition key can't grow past one 10 GB partition, because its hash can't be split.

Try `conversation_id` as the partition key and `seq` as the sort key. Reading a page is perfect. But a conversation never ends, and at 300 bytes a message the limit arrives at 33 million messages. A busy automated channel could get there, and by then you'd be migrating it under load.

So each conversation is cut into buckets. By day is the natural idea. A family chat with three messages a week would then have a partition for each of those days, and loading its last 50 messages would mean asking for one mostly empty day after another. Discord groups by time as well, in longer steps. Its engineers looked at their largest channels and found that [about 10 days of messages](https://discord.com/blog/how-discord-stores-billions-of-messages) in a bucket stayed comfortably under 100 MB.

We have something Discord's timestamp-based message IDs don't provide, a dense number, so we can cut by count: `bucket = seq div 10,000`. Every full bucket holds 10,000 messages, or 3 MB, however slow or busy the conversation is. The reader computes where to look. Message 48,231 is in bucket 4. The latest 50 messages are in one bucket or two, never more. Nothing has to record which buckets exist. A new owner, which doesn't know the latest number, starts at the highest `last_read_seq` among the members and steps forward until a bucket is empty.

What about hot partitions? The one-insert-in-flight rule already limits a conversation to about 200 writes a second, well below the ceiling of 1,000. For reads, take the worst honest case: something happens, and all 1,000 members of a group open it within the same second. That is 1,000 page reads against a ceiling of 3,000. The group limit is doing this work. If a product manager lifts it, this paragraph has to be written again.

History pages use eventual reads, which spreads them over three replicas. That sounds risky with N3 in force, but here a stale answer is visible. If a page returns 48,229, 48,230, 48,232, then 48,231 hasn't reached that replica yet, and we read again from the leader. A replica that is behind may also end the page too early, which leaves no gap to see. The client notices that one only if it has already received a higher number over its socket. So a client that is catching up after a reconnect reads the last page from the leader. Chapter 9 made callers choose between fresh and cheap. For scrolling back, dense numbers let us take the cheap read and detect when it was wrong.

Capacity is dominated by the disks. With 657 TB of new data a year, the cluster grows by nodes even if traffic stays flat. Old buckets never change, which makes them easy to move to cheaper storage, and it's worth asking early how long history must be kept.

## Deep Dive: Finding the Owner and the Sockets

This is N1 and N3. A message needs two lookups: who owns this conversation, and where are its members?

For the first we use the ring from Chapter 9. The 30 channel servers have virtual nodes on it, and any gateway can compute the owner of conversation 8001 from the list of live servers alone. We don't need a partition map here. No data has to be copied when ownership moves, because the owner's state can be reloaded from the store, and nobody wants to maintain a table for hundreds of millions of conversations. The list of live servers comes from a small coordination service where each channel server keeps a 5-second lease.

Now a channel server dies. Its lease runs out, the list changes, and its conversations, one in thirty, scatter over the other 29. In those seconds, sends to them go unanswered and clients resend after a timeout. The first frame for a conversation makes its new owner load the last 1,000 messages, about 300 KB. Conversations that are silent load nothing, so the reload is spread out by the traffic itself. Slack reported that it replaces a failed channel server in under 20 seconds, so a pause like this is acceptable in a real product. N1 is broken for those conversations during the pause, and it's better to say so than to have the interviewer find it.

Gateways don't all learn of the change at the same moment. For a second or two, one still sends frames to the old server and another to the new one. That is the two-owner case from before, and the conditional insert handles it. This is why a ring without a referee is good enough here.

The second lookup is the **connection registry**. When a user connects, the gateway adds its own ID to `conn:{user_id}` in Redis. A phone and a laptop give two entries. Only then does the client catch up, because a message sent between an early catch-up and the registration would reach it by neither route. The write is easy. The trouble is removal, because a gateway that crashes removes nothing and leaves 66,700 wrong entries behind.

We don't try to clean them up at the moment of the crash. Each gateway keeps one key, `gateway:{gateway_id}`, alive with a short expiry. An entry in `conn` counts only while that key exists, so when the key expires, all 66,700 entries become invalid at once. This has one condition: a gateway must take a new ID each time its process starts. If it came back under its old name, it would revive every stale entry. And when a gateway receives a message for a user who has left, it says so, and the owner removes that one entry.

The owner groups recipients by gateway before it sends. A message to a 1,000-member group then costs at most 150 calls between servers, one per gateway, instead of 1,000.

Finally, count the connections among our own machines. Every channel server talks to every gateway: 30 × 150 = 4,500 pairs, held open and shared by many messages. That's fine now, but it grows on both axes. AWS learned in November 2020 how such a mesh fails. Each front-end server in Kinesis kept a thread for every other one. A routine capacity increase added servers, and "the new capacity had caused all of the servers in the fleet to exceed the maximum number of threads allowed by an operating system configuration" ([AWS, 2020](https://aws.amazon.com/message/11201/)). Adding servers was the trigger, and it hit all of them together. So don't spend a thread per peer, don't connect gateways to one another, and test with more hosts than you run today.

## Deep Dive: Three Million Clients Come Back at Once

This is N4. At 18:00 a zone loses power. It held 50 gateways and 3.33 million connections. The servers in the other two zones are healthy, the messages are safe, and the conversations owned by the ten lost channel servers find new owners as described above. What could turn this into an outage?

The clients could. They all notice within seconds, and if they all reconnect at once, each of the 100 surviving hosts receives 33,300 connection attempts in about a second. Each attempt needs a TLS handshake, a token check, and a registry write. Hosts fall behind, attempts time out, clients try again, and the hosts now do the work twice. It's the feedback loop from Chapter 4, started by our own software.

So the client waits first. The delay before the first attempt is random between 0 and 30 seconds, which spreads the crowd to 111,000/s over the fleet, or 1,110/s per host. Later attempts use full jitter with a base of 30 seconds and a cap of 120. The average user is offline for 15 seconds. That is the price, and a product manager should hear it from you. This rule also has to be in the app before the bad day, because you can't ship an update to clients that can't connect.

The server doesn't rely on good manners. Each gateway accepts at most 1,500 new connections a second and turns the rest away cheaply, before the TLS handshake. When it has 100,000 connections it accepts no more. At that point the fleet is exactly full: 100 hosts, 10 million connections. We paid for 50 extra hosts so that this sentence could be true.

Look for the next bottleneck, because the storm doesn't end at the gateway. Each reconnect writes to the registry. That is 111,000 writes/s, slightly more than the 100,000 we plan for one Redis node, so the registry gets four shards, although its data would fit on one. Token checks verify a signature locally and never call a database.

The largest wave is the one people forget: catching up. A client that was away wants to know what it missed. If each asked for its 20 most recent conversations at once, 111,000 reconnects/s would become 2.2 million history reads a second, more than twice what the entire platform in Chapter 9 handles at its peak. So the client asks at once only for the conversation on the screen, which is 111,000 reads/s. It spreads the other 19 over the next five minutes, or asks sooner if the user opens one. That adds about 211,000 reads/s during those minutes. The storm we designed for the connections would otherwise have arrived at the message store a few seconds later.

Two everyday cases use the same machinery. A deployment is a zone failure that you schedule. If a host drops its 66,700 connections in one go, it causes a small storm, so it drains over five minutes, at 222 clients/s. And a returning zone comes back empty. A WebSocket is balanced once, when it connects, so 50 fresh hosts sit idle next to 100 full ones until the full ones ask some clients to move.

Why not run fewer, larger hosts? Benchmarks have held 2 million connections on one machine. In production, Netflix reported in 2024 an average of 200,000 per node for its push service, with room for 400,000, and called it "a nice balance between CPU usage, memory usage, and the thundering herd when a device connects" ([Netflix, 2024](https://netflixtechblog.com/pushy-to-the-limit-evolving-netflixs-websocket-proxy-for-the-future-b468bc0ff658)). Every connection on a host is a client that comes back when it dies. The size of the host is the size of your smallest storm.

## Mid-Level and Senior Answers

No employer publishes a rubric for this, so take the following as my own judgment.

A solid mid-level answer has the connections and the numbers. It holds WebSockets on gateways, keeps a registry of who is where, stores before it acknowledges, and partitions messages by conversation. It sees that 219 TB a year rules out a single Postgres. Asked about order, it proposes a number per conversation, and asked about duplicates, it finds the client's message ID, perhaps after a hint.

A senior answer brings up the failures unprompted. It says there may be two owners for a moment and shows why that's harmless. It places the ack and explains what a crash on either side of it does. It sizes the gateway fleet for the day after a zone is lost, and it follows the reconnecting clients past the gateway to the registry and the message store. It also says what it gave up: 15 seconds of silence for the average affected user, and a few seconds without service for one conversation in thirty when a channel server dies.

The follow-up that separates the two is often, "What if a group has 100,000 members?" The limit of 1,000 was holding up several decisions. One message would become 100,000 deliveries, and if everyone said "I love jello" once, 10 billion. The page reads would exceed the partition ceiling the moment something interesting happened. So a large group becomes a different product with the same screen. Members who have it open get live messages, passed through a layer of relay servers so that one owner doesn't do all the sending. Everyone else gets at most a hint that something is new and pulls when they look. Discord does [a version of both](https://discord.com/blog/maxjourney-pushing-discords-limits-with-a-million-plus-online-users-in-a-single-server), with relays and with "passive" sessions that receive less. It's Chapter 8's choice between push and pull once more, made for a live connection.

Follow one message a last time. A phone sends "dinner at 7?" with an ID it made up itself, and a gateway passes it to the one server that currently numbers this conversation. That server calls it 318, and the store, which allows only one 318, confirms it from two zones. The owner passes it to the gateway where the other phone is connected, then tells the sender it is safe. The other phone, holding 317, sees that nothing is missing and lights up.
