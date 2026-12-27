# Chapter 12. Finding Memory Leaks in the Heap

For two years somebody on the operations team had restarted the tracking service every ten days. It was in the calendar, between the backup test and the certificate check. Then she took parental leave, nobody inherited the entry, and seventeen days after the last restart the service stopped with `java.lang.OutOfMemoryError: Java heap space`. The first engineer to look at it found a graph of heap usage that went up and down all day, as heap graphs do.

The service in this story could be Waybill 1.2 with a heap of 256 MB. It has a compact index and a lean estimator, and on a 30-second scoreboard it looks better than any release before it. What's wrong with it takes days to see. We replayed ten of them.

## Is it a leak?

A **memory leak** in Java is memory that is still reachable but no longer needed, and that keeps growing. All three parts count. The collector can't help, because the objects are reachable. A big cache that has reached its limit isn't a leak, however large it is. A structure that grows for an hour after the start and then stays level isn't one either.

So the evidence for a leak is a trend over time under a stable load, and the quantity to watch is what remains *after* a collection. Our replay accepts 50,000 parcels per simulated day, scans each one five times, shows its page once, and delivers it. Every night it forces a full collection and prints what is left. A delivered parcel is history, so the numbers should settle.

| Day | Heap after GC, MB | Used heap when we don't force a GC, MB |
|---|---|---|
| 1 | 20.0 | 37 |
| 2 | 35.6 | 107 |
| 3 | 47.8 | 86 |
| 4 | 64.4 | 74 |
| 5 | 76.6 | 136 |
| 6 | 88.8 | 118 |
| 8 | 121.8 | 156 |
| 10 | 146.3 | 204 |

The middle column leaves no doubt. Each day adds between 12 and 21 MB. (The larger steps fall on the days when a hash table has to double.) At that rate a 256 MB heap lasts about seventeen days. The right column is the same program without the nightly collection, and it's what a dashboard of used heap shows. Compare day 2 with day 4 and you'd report that memory is going down.

The JVM keeps the right number for you. Every memory pool has a `MemoryPoolMXBean`, and `getCollectionUsage()` returns the occupancy right after the last collection that dealt with that pool. For the old generation it is the number to graph. It has one awkward property. Until such a collection has happened, it reads zero, and in the run without forced collections it did so for eight days. Between two such collections it stands still. An alert on it has to tolerate both. The name of the pool depends on the collector, too: `G1 Old Gen`, `ZGC Old Generation`, `PS Old Gen`.

Oracle's troubleshooting guide phrases the test carefully: "If the live set increases over time after the application has reached a stable state and is under a stable load, that could be a strong indication of a memory leak." Before you believe the trend, rule out the harmless causes. Traffic may have grown. A cache may still be filling up. The heap may be too small for a service that is perfectly healthy, and soft references, as we saw in Chapter 4, fill any heap you give them.

### What the error message tells you

If the first sign is an `OutOfMemoryError`, read the text behind the colon. It names the kind of memory that ran out, and in most rows of this table that isn't the heap.

| Message | What ran out | Continue in |
|---|---|---|
| `Java heap space` | the heap | this chapter |
| `GC overhead limit exceeded` | the heap, nearly: the JVM does little but collect | this chapter |
| `Requested array size exceeds VM limit` | nothing yet; one array was too large | the code that asked |
| `Metaspace`, `Compressed class space` | class metadata | Chapter 13 |
| `Cannot reserve … bytes of direct buffer memory` | the direct buffer limit | Chapters 7 and 16 |
| `… Out of swap space?`, `… (Native method)` | native memory | Chapter 13 |
| none; the process is gone, exit code 137 | the container's limit | Chapter 15 |

(Until JDK 25.0.2 only the Parallel collector reported the second one. Since 25.0.3 G1 does as well.)

Even the first line proves less than it seems to. It says that the heap was full, and a full heap can also mean one enormous query result. The heap dump written at that moment settles it, which is why our settings contain `-XX:+HeapDumpOnOutOfMemoryError`. They also contain `-XX:+ExitOnOutOfMemoryError`. After such an error some thread has failed in the middle of its work, and a fresh process is easier to trust than one that carries on without it. (That second option doesn't react when the direct buffer limit is hit, as we saw in Chapter 7.)

```mermaid
flowchart TB
  A["Heap after GC,<br/>day by day"]
  B["The heap is fine:<br/>Chapter 13"]
  C["Growth: which<br/>classes increase?"]
  D["Age: does anything<br/>ever leave?"]
  E["Dominators: who<br/>holds them?"]
  F["Path to the GC root:<br/>through which field?"]
  A -->|"level"| B
  A -->|"rising"| C
  C --> D --> E --> F
```
Figure 1. From a rising line to the field that causes it.

## The first lens: growth

Take two class histograms with `jcmd <pid> GC.class_histogram` some time apart and subtract them. We took ours after day 3 and day 9 of release 1.2:

```
growth from day 3 to day 9, largest first
 instances        bytes  class
   +300000    +30291456  [J
   +300000    +16800000  [B
   +300000     +9600000  waybill.index.CompactParcel
   +300000     +9600000  java.util.concurrent.atomic.LongAdder
   +300000     +9600000  java.util.concurrent.ConcurrentHashMap$Node
   +300000     +7200000  java.lang.String
...
```

Start with the left column. The first six classes all grew by exactly 300,000 instances. That is six days times 50,000 parcels, so one of each is left behind for every parcel we delivered. In a real service the numbers won't be this neat, but the method is the same: look for classes that grow in step with each other, and ask which business event happens that often.

Next, find the classes you know. `CompactParcel` belongs to the index. The `LongAdder` is a counter, and Waybill counts page views. We already have two suspects where most people would have expected one.

The top of the list doesn't help. `[J` and `[B` are the JVM's names for `long[]` and `byte[]`, and a histogram can't say who owns an array. This is the limit of the growth lens. It costs one full collection per histogram and tells you what is accumulating, but not where it hangs.

The method has a respectable history. In 2007 Maria Jump and Kathryn McKinley built the same comparison into a collector and pointed it at programs they didn't know. In the benchmark SPECjbb2000 it led them to orders that were completed and never removed from an order table, and they found and fixed the leak in a day. Our parcels have the same problem.

## The second lens: age

A growing number leaves one question open. Perhaps every parcel does leave eventually, only slowly. To find out, look at how old the survivors are.

We dumped the heap on day 9 and asked for the id of every `CompactParcel` in it. In the replay the day of acceptance is part of the id, so we could count the parcels by day.

```
day  parcels
  1    50000
  2    50000
  3    50000
  ...
  8    50000
  9    50000
```

A healthy structure thins out toward the old end. Here day 1 is as complete as day 9. Not a single parcel has ever left, and the question about slowness is answered.

We have seen this shape before. In Chapter 4 the age table of the young generation was flat from the second collection on: what survived twice survived every time, and a steady trickle moved into the old generation. We said then that we'd come back to it. Those were objects made for one request and kept for good, and this is where they went.

You need a timestamp or an increasing id for this lens, and most business objects have one. It also catches what the first lens misses. A cache that holds a constant 100,000 entries, all of them from last year, doesn't grow, so it isn't a leak by our definition, but the age tells you to ask whether anybody still has a use for it. Age alone doesn't prove it, since an old entry can be read every second. Michael Bond and Kathryn McKinley called objects that haven't been used for a long time *stale* in 2006 and built a detector around the idea.

## The third lens: who holds it?

Two more terms are needed to read a heap dump. An object X **dominates** an object Y if every path from the GC roots to Y goes through X. Remove X, and Y is garbage. The **retained size** of X is the sum of X's own shallow size and that of everything it dominates, in other words, the memory you'd get back by letting go of X. Shallow size tells you how much an object weighs. Retained size tells you how much hangs on it.

Eclipse Memory Analyzer (MAT) computes both for every object in a dump. It has a graphical interface, and it runs without one, which is convenient when the dump lives on a server.

```
jcmd <pid> GC.heap_dump /var/dumps/day9.hprof
ParseHeapDump.sh day9.hprof -format=txt -unzip \
    org.eclipse.mat.api:suspects
ParseHeapDump.sh day9.hprof -format=txt -unzip -limit=1000000 \
    '-command=oql "SELECT s.id FROM waybill.index.CompactParcel s"' \
    org.eclipse.mat.api:query
```

The first command pauses the service while it writes, here 169 MB. The third is the question from the previous section. Without `-limit` a report stops at 500 rows and doesn't look incomplete, and options have to come before the report's name.

This is the core of the first report, with addresses and a column removed:

```
Class Name                         | Retained Heap | Percentage
--------------------------------------------------------------
java.lang.Thread  main             |   131,990,744 |     97.59%
|- waybill.ch12.DayReplay          |   131,990,168 |     97.59%
|  |- waybill.metrics.Counters     |    68,994,400 |     51.01%
|  |- waybill.service.Release      |    62,994,792 |     46.57%
...
```

Read it from the top and keep going down while the number barely changes. The thread `main` holds nearly 98 percent of the heap, all of it through one `DayReplay` object. MAT names that thread as its one suspect, which is true and useless. At the next level the number splits in two, and this is where to stop: 65.8 MB hang on `Counters` and 60.1 MB on the `Release`, almost all of it in the index.

```mermaid
flowchart TB
  M["Thread main<br/>126 MB"] --> D["DayReplay<br/>126 MB"]
  D --> C["Counters<br/>65.8 MB"]
  D --> R["Release<br/>60.1 MB"]
  C --> CN["450,000 names<br/>with a LongAdder each"]
  R --> I["CompactIndex<br/>60.1 MB"]
  I --> P["450,000 parcels"]
```
Figure 2. The dominator tree of release 1.2 on day 9. The two leaks are side by side, one level below the only suspect MAT reports.

The larger share is a surprise. For each parcel the counters keep 153 bytes to remember that its page was viewed once. The parcel itself, with its weight and five scans, takes 140. Anyone who had guessed would have opened `CompactIndex` first, and would have fixed the smaller half.

What do you ask once you have the big object? A maintainer of OpenTelemetry's Java instrumentation, laurit, gave a good list to someone reporting a leak on GitHub in 2024: "which map it is that is large - what kind of keys it has - why are there so many of them - can the keys be collected - if not, what keeps them alive." For our second map the answers take one minute. A key is `page.views{parcel=WB000001000001}`. There are so many because each parcel has its own. They can never be collected, because no code removes a counter.

One warning about the tree. MAT's documentation says that its edges "do not directly correspond to object references from the object graph." A parent in the dominator tree is the object everything must pass through, and there may be others in between. To learn the name of the field, ask for the path to the GC roots, the last box in Figure 1. For a parcel of day 1 it runs through `Long2ObjectOpenHashMap.value`, `CompactIndex.parcels`, and `Release.index` to the thread `main`. Now you have something to search for in the source.

## The same answer from a flight recording

A heap dump is large, it pauses the service, and as we'll see it contains secrets. If a JFR recording is running anyway, it may already have the answer. JFR keeps a small sample of allocated objects and drops those that get collected, so what remains in the sample is what survives. The event is called `jdk.OldObjectSample`.

```
jcmd <pid> JFR.dump path-to-gc-roots=true filename=paths.jfr
jfr print --events jdk.OldObjectSample paths.jfr
```

The option in the first line makes the difference. We dumped the same recording twice. Without the option it contained 235 samples, none with a path. With it, all 235 had one. You can add it at the time of the dump, so nobody had to foresee the leak. Looking for the paths can pause the service for a short time. This is one of the samples:

```
jdk.OldObjectSample {
  objectSize = 56 bytes
  objectAge = 15.1 s
  object =  [
    byte[33]
    value : java.lang.String
    key : java.util.concurrent.ConcurrentHashMap$Node
    [635131] : java.util.concurrent.ConcurrentHashMap$Node[1048576]
    table : java.util.concurrent.ConcurrentHashMap
    counters : waybill.metrics.Counters
    counters : waybill.ch12.DayReplay
  ]
  ...
  stackTrace = [
    ...
    waybill.service.Releases.viewsByParcel(ParcelView) line: 91
  ]
}
```

Read `object` downward, from the sampled array to its holders: the bytes of a string, which is the key of a map entry, in the `counters` map of `Counters`. The stack trace adds what no heap dump can know, the line that allocated it. We recorded with the `profile` settings. The `default` ones give you the path but leave this stack trace out. The file is about 1 MB.

There are limits. The sample is small, and `objectAge` is only an age. Old objects are normal in any service, so look for many samples with the same path. And under ZGC the event is switched off, in JDK 25 since update 25.0.4 and in JDK 27 altogether. We got no events at all there. With ZGC you can use async-profiler's `alloc` mode with the option `--live`, which lists where the surviving objects were allocated but not who holds them, or you go back to histograms and dumps.

## Fixing it, twice

The index first. Customers do look at a page after the delivery, so the product owner decides how long a delivered parcel stays. The decision was the most recent 10,000:

```java
// DeliveredWindow.java
public synchronized void delivered(String trackingId) {
    delivered.add(trackingId);
    while (delivered.size() > keep) {
        index.remove(delivered.remove());
    }
}
```

If we had started with the index and gone home, this is what we'd have shipped:

| Heap after GC, MB | Day 1 | Day 3 | Day 6 | Day 9 | Day 10 |
|---|---|---|---|---|---|
| 1.2 | 20.0 | 47.8 | 88.8 | 134.0 | 146.3 |
| window only | 13.4 | 28.6 | 50.5 | 73.6 | 80.5 |
| 1.3 | 5.6 | 5.9 | 5.9 | 5.9 | 5.9 |

The middle row still climbs by about 7.5 MB a day. The crash moves from the third week to the second month, and by then nobody remembers the change. That is why step 5 of the diagnostic loop says to measure again the same way, for as many days as before.

The counters need a different name:

```java
// Releases.java
static String viewsByParcel(ParcelView parcel) {      // until 1.2
    return "page.views{parcel=" + parcel.trackingId() + "}";
}

static String viewsByHub(ParcelView parcel) {         // 1.3
    var last = parcel.lastScan();
    return "page.views{hub=" + (last == null ? "" : last.hub()) + "}";
}
```

There are 120 hubs, so there are 120 counters, for good. Release 1.3 has both fixes, and the line is level at 5.9 MB.

These two leaks are gone. We can't say more than that. The ledger behind the manifests also records every scan, 8 bytes each, and no release clears it. Our replay doesn't go through it, so it doesn't appear in the table, and it would take a longer or different test to show it. A leak test covers the paths it exercises.

Both fixes follow one rule: anything that is filled by requests has a limit that somebody chose. A limit on the number of entries is enough when the entries are similar in size. When they aren't, limit the bytes. In 2015 a Hibernate user asked on Stack Overflow why the heap had grown to 630 MB within an hour, more than three quarters of it under the session factory. The answers pointed to the cache of query plans. It was limited, but by a number of entries, and `IN` clauses of varying length had filled it with big ones. Soft references are no substitute for a limit. Ben Manes, the author of the Caffeine cache, wrote in 2021 that "soft references have tended to cause problems in practice," and Chapter 16 will supply an example.

## The same leaks in the Spring Boot edition

In the plain edition you could find both leaks by reading the code, because there is a map in a field. In the Spring Boot edition you have to know what to look for:

```kotlin
// CourierLinks.kt
@Cacheable("courier-links")
fun urlFor(trackingId: String): String =
    couriers.current.trackingUrl(trackingId)
```

```kotlin
// PageViews.kt
fun count(parcel: ParcelView) {
    val (tag, value) =
        if (byHub) "hub" to (parcel.lastScan()?.hub ?: "none")
        else "parcel" to parcel.trackingId      // until 1.2
    meters.counter("page.views", tag, value).increment()
}
```

There is no collection in sight, and in release 1.2 both functions keep one entry per parcel. `@Cacheable` stores results in whatever cache the application context provides. If no cache library is on the classpath, Spring Boot supplies a `ConcurrentHashMap` without any limit, of which its documentation says that it "is not really recommended for production usage." (Spring Boot prefers Caffeine when it finds it on the classpath. Release 1.3 needs it there, so our 1.2 asks for the simple cache explicitly.) `PageViews` creates a new Micrometer meter for each tag value, and meters don't expire. A user described the consequence in Micrometer's issue tracker in 2024 with a list of meter counts. The largest was 6,764,525, for `gql.query`.

We replayed the same ten days. Heap after GC went from 64 MB on day 1 to 364 MB on day 10, about 33 MB per day against 14 in the plain edition. (This replay needed a 512 MB heap. With 256 MB it died on day 8.) The top of the dominator tree on day 9, with the bean factory from a few lines further down, and MAT's bytes converted to MB:

| Object | Retained, MB | Per parcel, B |
|---|---|---|
| `SimpleMeterRegistry` | 149 | 348 |
| `ConcurrentMapCacheManager` | 86 | 201 |
| `CompactIndex` | 60 | 140 |
| `DefaultListableBeanFactory` | 2 | |

The two leaks without a visible collection make up four fifths of what the first three hold, and neither carries a name from our code. That is what a leak in a framework application usually looks like. The first class to recognize is a registry or a cache manager, and the work is to find out who fills it.

We had expected the tree to be harder to read here, with everything buried under the bean factory, since it holds every singleton. It was the other way around. A bean is referenced by the factory and by each bean it was injected into, so there is no single object that all paths go through, and nobody dominates it. The three big ones stand next to each other at the top. What the tree no longer tells you is which bean uses them, and for that you ask for the path to the GC roots: the registry is held by `PageViews.meters`, among others.

Release 1.3 counts page views per hub, as in the plain edition, and gives the cache a limit:

```kotlin
// CacheConfiguration.kt
CaffeineCacheManager().apply {
    setCaffeine(Caffeine.newBuilder().maximumSize(10_000))
}
```

After that the heap stays at 32 MB for all ten days. For your own service, make it a habit in reviews. For each `@Cacheable`, ask where its limit is set. For each tag, ask how many different values it can have. Hubs, statuses, and HTTP methods are fine. Ids, URLs with ids in them, and user input are not.

The trend is easy to watch here, because Micrometer publishes the number we need as `jvm.gc.live.data.size`. In the replay it matched the heap after the nightly full collection to the first decimal. How often G1 updates it when nobody forces a collection, we didn't measure.

## A heap dump is a credential

A dump contains every string the process holds. We started the Spring edition with an API key for the courier in its configuration, took a dump, and searched it with `grep -a`. The key was there in plain text. No special tool was needed.

So treat a dump like a password file. Limit who can read the directory, delete dumps when the investigation is over, and don't upload them to a website that offers to analyze them. If somebody outside the team has to look at one, let MAT write a redacted copy:

```
ParseHeapDump.sh heap.hprof -output=redacted.hprof \
    -redact=BASIC -map=redacted.map org.eclipse.mat.hprof:export
```

Our key no longer appeared in the copy. The file named by `-map` holds the original names, so it stays at home.

Spring Boot's Actuator has a `heapdump` endpoint that hands the file to anyone who can reach it, and since Spring Boot 3.5 its defaults are sensible. We asked for it with the default settings and got a 404. We added it to the list of exposed endpoints and still got a 404, because access to `heapdump` has to be allowed separately. Only after setting `management.endpoint.heapdump.access=unrestricted` did we receive the dump, with the key inside. Leave that property alone, and take dumps with `jcmd` on the machine.

### Key Points

- A leak is reachable, unneeded, and growing. Judge it by the heap *after* collections, under a stable load, over days.
- Read the message of an `OutOfMemoryError` first. It tells you which memory ran out.
- Growth says which classes accumulate, age says whether anything ever leaves, and the dominator tree says who holds it. The path to the GC roots gives you the field.
- Dump the flight recording with `path-to-gc-roots=true`. Without it the samples of old objects have no path.
- Everything that requests can fill needs a limit: caches, maps, and the values of metric tags.

One thing should outlive the investigation. Record the old generation's occupancy after collection once a day, next to the day's traffic, and raise an alert when five different readings in a row have each been higher than the last while traffic hasn't grown. Skip the zeros after a start, and skip the days that only repeat the previous value, because no collection has refreshed it. In our replay without forced collections the first value appeared on day 9, so for release 1.2 this alert would come only a few days before the crash. A larger heap would give you more warning. It would never have fired while somebody restarted the service every ten days. If your team has an entry like that in its calendar, start there: leave one instance running a few days longer than usual, watch its heap after GC so that you can restart it in time, and take a histogram at each end.
