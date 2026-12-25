# Chapter 12. Ride-Hailing: Seats That Drive Around

In Chapter 5 two people wanted seat A-14. We knew where A-14 was, it stayed there, and the hard part was giving it to one of them. Now put the seat in a car doing 40 km/h. It moves 11 meters every second, so any answer to "which seats are near this rider?" starts going wrong while it is being computed. And two riders can still want the same one.

A ride-hailing system therefore keeps two kinds of facts about a driver. Where she is changes every few seconds, and an old value is worthless. Whether she is taken changes a few times an hour, and a wrong value sends two riders to one car. A single table that serves both ends up slow for the first or careless with the second. Most of this design is deciding which side of that line each piece of data belongs on, and then making the two sides work together when they disagree, which they will do all day.

## Requirements

We might ask: do we match one driver to one rider, or pool several riders? Does the rider choose a car, or do we? How far may a driver be? Is pricing ours? Say the interviewer wants single rides, chosen by us, within a few kilometers, with prices given.

### Functional

- A driver's app reports position while online.
- A rider requests a trip, and we offer it to nearby drivers until one accepts.
- A driver accepts or declines an offer, starts the trip, and completes it.
- The rider follows the car, may cancel, and is charged at the end.

### Non-Functional

- **N1.** The first offer goes out within 2 seconds of a request.
- **N2.** Positions used for matching are at most 20 seconds old.
- **N3.** A driver has at most 1 active trip, and a trip has at most 1 driver.
- **N4.** A failure in 1 city stays in that city.

Out of scope: pooled rides, surge pricing, maps and routing, driver onboarding.

## Estimation

I have found no published figure for how often such apps report position, so the update rate is our assumption, and I would say that aloud.

| Assumption | Value |
|---|---|
| Drivers online at peak | 1 million |
| Position update | every 4 s, 100 bytes |
| Largest city | 10% of drivers |
| Trips | 10 million a day, peak factor 5 |
| Average trip | 20 minutes |

One million drivers reporting every 4 seconds is 250,000 updates/s. At 5,000 writes/s, one Postgres primary keeps up with 20,000 drivers. For a company in one mid-sized city, I would put everything in Postgres and stop there. A million drivers would need fifty primaries just to overwrite positions nobody will read again, and this number moves positions into memory.

The live state is only 100 MB, so memory is not the constraint. Operations are: at 100,000 per node, 250,000 updates/s needs a minimum of three Redis nodes, and we take six, at 41,700/s each. The spare room matters because each update runs a small script that does two writes. The largest city has 100,000 drivers and 25,000 updates/s, which fits on one node, so a whole city can live on one shard.

Trips are the quiet part. Ten million a day is 116/s on average and 580/s at peak. Each takes about six database transactions (create, offer, accept, start, complete, record the payment), or 3,480/s at peak over all cities. One primary would carry that. We will shard by city anyway, for N4, and it is worth being clear that the reason is isolation and not load.

With Little's Law, 580 trips/s lasting 1,200 seconds means 696,000 trips in progress at peak, out of a million drivers. Seven in ten online drivers are busy at that moment, which makes "nearby and free" a much smaller set than "nearby".

## Entities and API

| Entity | Key columns |
|---|---|
| `drivers` | **driver_id**, city_id, status, current_offer_id, offer_expires_at |
| `offers` | **offer_id**, trip_id, driver_id, status |
| `trips` | **trip_id**, city_id, rider_id, driver_id, status, idempotency_key; unique (rider_id, idempotency_key) |
| `geo:{city:31}` | Redis geospatial set: available drivers in city 31 |
| `seen:{city:31}` | Redis sorted set: last update per driver, in ms |

The three tables live in Postgres, sharded by city. A partial unique index on `trips (driver_id)`, covering trips that are assigned or in progress, states the first half of N3 as a constraint.

| Endpoint | Purpose | Responses |
|---|---|---|
| `POST /v1/trips` | request a ride | 201, status `matching` |
| `GET /v1/trips/{trip_id}` | trip status | 200 |
| `POST /v1/offers/{offer_id}/accept` | driver accepts | 200, 409 `offer_expired` |
| `POST /v1/offers/{offer_id}/decline` | driver declines | 200 |
| `POST /v1/trips/{trip_id}/cancel` | cancel a trip | 200, 409 |

Positions arrive as frames on the driver's WebSocket, `{"type":"location","lat","lon","recorded_at"}`, through gateways like those of Chapter 10. Offers go out on the same connection.

## High-Level Design

```mermaid
flowchart LR
  D[Driver app] -->|location| G[Gateway]
  G --> R[(Positions cache)]
  U[Rider app] --> T[Trip service]
  T --> P[(Trips by city)]
  T -->|nearby| R
  T -->|travel times| X{{Routing service}}
  T -.->|offer| G
  T -.-> E[[trips.events]]
  E -.-> Y[Payment service]
```
Figure 1. Positions stay on the upper path. The trip service searches there and decides in Postgres.

A rider requests a trip. The trip service inserts it with status `matching`, asks Redis for up to 20 available drivers within 3 km, drops any whose last update is too old, and asks a routing service for travel times. It takes the best candidate and tries to claim that driver in Postgres. If the claim succeeds, the offer goes to the driver's phone, and she has 15 seconds. If she declines or the time runs out, the list is too old to use, so we search again and skip drivers who have already had this trip's offer.

If the process handling a trip dies, the trip must not wait forever. Once a second, each city's trip service picks up trips that are still `matching` and have no live offer, using the claim query from Chapter 7. The rows say everything needed to continue. If the first process was only slow, two drivers may get offers for one trip, which N3 survives, as we will see.

The metric to watch sits exactly between the two stores: the share of candidates from Redis that Postgres refuses at the offer step, per city. I would expect a few percent, since a position is always slightly behind. Over 10% means the index is lying, usually because positions are stale or busy drivers are not being removed, and N2 is the requirement at risk.

## Deep Dive: A Quarter of a Million Updates a Second

This is N2. The natural first design treats each position as an event: put it on a log, consume it, store it. For a trip's route on a receipt that may be right. For matching it makes work, because at 25 MB/s the log grows by 2.16 TB a day, and only the newest entry for each driver has any value. If the consumer falls 30 seconds behind, every position it writes is already too old to use, and it will process all of them faithfully before reaching a good one.

So we overwrite in place. There is no history, no queue between the gateway and Redis, and nothing to catch up on.

Overwriting brings one subtlety. Updates from one phone can arrive out of order, because the phone drops one connection, opens another through a different gateway, and flushes a buffer. A plain write would move the car back to where it was ten seconds ago. The check and the write have to happen together, as in Chapter 4:

```lua
-- KEYS: geo set, last-seen set; ARGV: recorded_at ms, lon, lat, driver id
local newer = redis.call('ZADD', KEYS[2], 'GT', 'CH', ARGV[1], ARGV[4])
if newer == 1 then
  redis.call('GEOADD', KEYS[1], ARGV[2], ARGV[3], ARGV[4])
end
return newer
```

`GT` updates the timestamp only if the new one is greater, and `CH` makes the command report whether anything changed. We ran it on Redis 8.4: a newer update returns 1, and an older or equal one returns 0 and leaves the position alone. The braces in both key names keep a city's two keys on the same shard, which a script touching both requires.

`recorded_at` is a phone's clock, and phones can be wrong. One that runs an hour fast would look fresh for an hour after its driver went home, and after correcting itself it would have every update ignored for an hour. The gateway therefore compares the phone's clock with its own when the connection opens, corrects each timestamp by the difference, and never writes a time later than its own.

### Drivers who go quiet

A driver who loses signal simply stops sending, so nothing removes her. Every 5 seconds a sweeper takes members of the `seen` set older than 20 seconds and deletes them from both sets. That alone allows a position to be almost 25 seconds old, so the search also reads the last-seen times of its candidates and discards the old ones. The sweep keeps the set small, and the check at read time is what meets N2. At 40 km/h, 20 seconds is 222 meters.

Busy drivers need care too. The set holds available drivers only, so accepting an offer removes the driver from it. Her phone keeps reporting, however, and the next update would put her back. The gateway knows the status of each driver connected to it and, during a trip, sends her positions to the rider and skips the shared set. There is a moment after an accept when the gateway has not heard yet, and one update slips through. The database will refuse her if she is picked. And because her later updates bypass `seen` as well, she turns stale and the sweeper drops her within about 25 seconds.

Losing a city's Redis shard is mild for the same reason that made the log pointless. Four seconds after an empty replacement starts, every connected driver has reported again. Nothing needs restoring from a backup, and matching in that city pauses for as long as the replacement takes to appear.

## Deep Dive: Near on a Map

This is N1. A B-tree index sorts by one value and a position has two. An index on latitude gives a band around the whole planet, and most of the band is not in our city.

The usual answer is to cut the map into cells and give each cell an ID, so that "near" becomes "in this cell". A geohash does it by interleaving the bits of longitude and latitude, so places that share a long prefix are close together. The reverse fails at the edges. A commenter on Hacker News has the best example: "[East and West London geohashes have no common prefix](https://news.ycombinator.com/item?id=22831797)." They sit on either side of the zero meridian. A search that looks only in the rider's own cell misses the driver across the street, and it does so silently, so every cell search has to include the neighboring cells and then filter by real distance.

Redis does this for us. Its geospatial set is a sorted set scored by such an interleaved value, and the search covers the surrounding cells:

```
GEOSEARCH geo:{city:31} FROMLONLAT -73.9857 40.7484 BYRADIUS 3 km ASC COUNT 20 WITHDIST
```

With five test drivers around that point, it returned four in order, at 0.05, 0.61, 1.34, and 1.88 km, and left out the one about 5 km away.

Look at the argument order, longitude first. Most people say "lat, long", and our own WebSocket frame is written in that order. When we swapped the two values, Redis returned an empty list and no error, because (40.7, -74.0) is a perfectly legal place where we have no drivers. Redis complains only when a value is out of range, such as a latitude of 86. In production this bug looks like "no cars available" in New York, so it deserves a test with a known driver near a known point.

[H3](https://www.uber.com/blog/h3/), which Uber published in 2018, uses hexagons, and the reason is distance: "hexagons have only one distance between a hexagon centerpoint and its neighbors’, compared to two distances for squares or three distances for triangles." Rings of cells around a rider then approximate a circle. At resolution 8 a cell averages 0.737 km², so a 3 km circle covers about 38 cells plus the partial ones at its rim. As long as a city fits one node, `GEOSEARCH` gives the same answer with less to build. H3 becomes useful when a city has to be split, and we will get there.

### The nearest car can be the wrong car

Straight-line distance ignores rivers and one-way streets. A car 600 meters away on the far bank may need twelve minutes, while one at 1.3 km on the same road needs three. So distance selects the candidates and travel time ranks them.

Travel time is the expensive part. At peak we run about 1,160 searches/s, and with 20 candidates each that is 23,200 estimates/s. This is why the search stops at 20. We send them as one batched request with a timeout of 300 ms. If the routing service does not answer, we rank by straight line and make the offer anyway, because N1 promises an offer within 2 seconds and a slightly worse driver is better than none. If 3 km yields nobody, we search once more with a wider radius before setting the trip to `no_driver`.

## Deep Dive: One Driver, One Trip

This is N3. Two riders leave a theater at the same moment. Their requests go to two trip-service processes, both search, and both find driver 501 at the top. Nothing in Redis prevents that, and we do not ask it to. The index is a hint. The driver's row decides.

An offer is Chapter 5's hold with a driver in place of a seat:

```sql
UPDATE drivers SET status = 'offered', current_offer_id = 601,
  offer_expires_at = now() + interval '15 seconds'
WHERE driver_id = 501
  AND (status = 'available' OR (status = 'offered' AND offer_expires_at <= now()))
RETURNING driver_id;
```

When we ran two of these at once for offers 601 and 602, one got its row, and the other waited and got none. The process that got nothing moves to its next candidate. An expired offer needs no cleanup job, since the next claim simply takes over.

Accepting touches two rows, the driver's and the trip's, which live in the same city's database, so an ordinary transaction covers both:

```sql
BEGIN;
UPDATE drivers SET status = 'on_trip', current_offer_id = NULL, offer_expires_at = NULL
WHERE driver_id = 501 AND status = 'offered' AND current_offer_id = 601;
UPDATE trips SET status = 'driver_assigned', driver_id = 501
WHERE trip_id = 701 AND status = 'matching';
COMMIT;
```

The application checks the row count after each update. If either is 0, it rolls back instead of committing and answers 409 `offer_expired`. The `WHERE` clause does not look at `offer_expires_at`, and that is deliberate. Two late accepts show why.

In the first, driver 501 taps "accept" at second 16. Nobody has claimed her in the meantime, so offer 601 is still the current one, and trip 701 is still looking. Both updates touch one row and she has the trip. Refusing her on the grounds of one second would leave a willing driver idle and a rider waiting.

In the second, trip 701 did not wait. At second 15 it was offered to driver 502 as offer 603. Driver 501 taps at second 16 and still wins, because the trip is `matching`. When 502 accepts at second 18, the update of his own row succeeds and the update of the trip finds 0 rows, so everything rolls back, and the trip service releases him from offer 603. If instead 501 had been claimed for another trip as offer 602, her late accept of 601 would stop at the first update. The identity of the claim decides every one of these cases, and the clock only opened the door.

For a while, then, trip 701 had two drivers looking at it. We send one offer at a time because it is considerate to drivers. N3 would hold if we sent five.

Two details remain. Any transaction that changes both rows takes the driver's row first, including a cancellation, so an accept and a cancel cannot deadlock. A cancel reads the trip to learn whether there is a driver to lock. If an accept commits in between, the cancel's `WHERE status = 'matching'` finds 0 rows, and it starts over with the driver. And the same transaction marks the `offers` row `accepted`. When a driver's phone loses the response and sends the accept again, the first update finds nothing, because `current_offer_id` is already empty. The server then reads the offer, sees `accepted`, and returns 200. Without that lookup, we would tell the winning driver that she was too late.

## Deep Dive: A Trip Is a Row With Rules

This is N3 over the life of the trip, and N4.

```mermaid
stateDiagram-v2
  [*] --> matching
  matching --> driver_assigned: offer accepted
  matching --> no_driver: nobody found
  matching --> cancelled
  driver_assigned --> in_progress: rider picked up
  driver_assigned --> cancelled
  in_progress --> completed
```
Figure 2. States of a trip. Each arrow is one conditional update.

Every arrow is an `UPDATE` whose `WHERE` names the state it leaves. If the rider cancels while the driver taps "start", one of them changes the row and the other finds 0 rows and is told what happened. A transition that frees the driver, such as completing the trip, sets her row back to `available` in the same transaction. There is no moment at which the trip is over and she is still busy, or the reverse.

Uber's own history shows what the alternative costs. Its [2021 account of rebuilding this platform](https://www.uber.com/blog/fulfillment-platform-rearchitecture/) says the earlier architecture "was built on the premise that we should trade off consistency for availability and latency, so consistency was only achieved via a best-effort mechanism." Ownership of a trip was assigned by consistent hashing, with Cassandra and Redis behind it and sagas connecting trip and driver. During deployments and failovers two processes could each believe they owned the same entity and overwrite each other. The new version runs on Google Cloud Spanner and updates the trip and the driver in one transaction. We get the same property more cheaply, because a driver and the trip she takes are in one city and one city is in one Postgres shard.

Money leaves the city. When a trip completes, the transaction also writes an outbox row, which becomes an event on `trips.events`. The payment service from Chapter 6 charges with `merchant_reference` set to the `trip_id`. The event may arrive twice, and the unique reference stops the second: it gets a 409 with the existing `payment_id`, which the consumer treats as done. A declined card does not reopen the trip. The ride happened, so the debt is a matter between the payment service and the rider, and the driver is free to take the next request.

N4 is mostly about what cities share. Each has its own Redis keys and its own rows, so a bad query in city 31 hurts the cities on its shard and no others. If the requirement is meant literally, the largest cities get a shard to themselves. The gateways, the routing service, and the deployment pipeline are shared by everyone. We give each city its own limit on concurrent routing calls, so one city in a snowstorm cannot use up the pool, and we roll out new versions a few cities at a time. The weak point is a trip near a boundary between two cities, where driver and trip would be in different shards. We avoid it by drawing a city as a whole metropolitan area and matching only inside it.

## What Breaks at Ten Times the Load

Ten million drivers send 2.5 million updates/s. In total that is only 60 Redis shards. The trouble is the largest city, which now sends 250,000/s to one key on one node, and adding nodes does not divide a key.

So the big city's set is split by H3 cell. Resolution 5 cells average 253 km², so by area about two in five 3 km searches touch one cell and the rest touch two or three. If a downtown cell is still too busy for one node, we split that cell further. A driver crossing an edge is added to the new cell and removed from the old in two steps, because the cells may be on different nodes. For a moment she is in both. The search keeps the entry with the newer timestamp, and the offer step would catch a duplicate anyway. That is what we bought by calling the index a hint: it can be split carelessly.

Before splitting, I would send fewer updates. A driver parked at a rank does not need to report every 4 seconds. If parked cars report every 9 seconds, one lost update still leaves them inside the 20-second limit, and load falls with no new machines.

Transactions reach 34,800/s, or seven primaries at the planning number, and the largest city's 3,480/s still fits on one. The matching rules do not change at all. The routing service is likely to hurt first, with 232,000 estimates/s, and the cheapest relief is to rank ten candidates instead of twenty.

Before the interviewer moves on, I would write two lines in the corner of the board, because they decide where any new piece of data goes:

May be lost: positions, last-seen times, an offer's push message, the car moving on the rider's map.

May not be lost: who holds the driver, who has the trip, and what the rider owes.
