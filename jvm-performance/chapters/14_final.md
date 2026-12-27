# Chapter 14. Choosing and Tuning a Garbage Collector

In 2018 Michał Kosmulski, an engineer at the Polish marketplace Allegro, published an account of an outage under the title "A comedy of errors." The service had "full garbage collections happening once every 15 minutes and causing 20-second long [!] stop-the-world pauses." The team suspected the network and ZooKeeper first. When they had traced it to the collector, they changed the collector's flags, and things got worse. Only then did a colleague suggest looking at what was in the heap. "Lo and behold, we were actually loading all data into memory." With that fixed, a 12 GB heap could shrink to 3 GB, and later settled at 4.

"I started tuning garbage collection in order to avoid full GC before checking in detail what was really going on," Kosmulski wrote. "This is a common trap."

We've taken his advice in the order of this book. Four chapters went into the code before this one touches a flag. So what is left for the collector to give us? For Waybill, the honest answer is not much, and we'll look at why. Along the way we'll also need a more demanding program, because some flags have nothing to show on a service that is doing well.

## Decide What You Want First

Chapter 1 named three things a service can be good at: latency, throughput, and footprint. A collector can usually be tuned toward two of them at the expense of the third. Before opening the documentation, write down a goal in numbers. "Tracking pages under 5 ms at p99, in a 512 MB container" is a goal. "Less GC" isn't, since there is no point at which you could stop.

Then remove what you inherited. Many start scripts carry flags that somebody added for JDK 8 and nobody has measured since. Ron Pressler of Oracle's Java team gave this advice for G1 in 2021: "if your G1 usage had flags other than maximum heap size, maybe minimum heap size, and maybe pause target, try again without them." Measure with the flags, measure without them, and keep only those that still earn their place.

> **On JDK 27:** Some old flags no longer produce a warning; they keep the JVM from starting. In our check, `-XX:+ZGenerational`, `-XX:LockingMode=2`, and `-XX:PretenureSizeThreshold` were tolerated by JDK 25.0.5 and refused by 27.0.1. Before an upgrade, run `java <your flags> -version` with the new JDK.

What remains is a short list of things to try, and an order to try them in.

```mermaid
flowchart TB
  A["Goal in numbers"] --> B["Remove old flags,<br/>measure"]
  B --> C["Fix what the<br/>log names, in code"]
  C --> D["Give the heap<br/>headroom"]
  D --> E["Adjust the<br/>pause goal"]
  E --> F["Compare another<br/>collector"]
  F --> G["Write down<br/>the decision"]
```
Figure 1. A tuning order. Stop at the first step that meets the goal.

## Reading a GC Log in Order

You've read single GC log lines since Chapter 4. A log from production has thousands, and it helps to go through it with a fixed list of questions, the worst first.

Start by searching for `Pause Full`. With G1 a full collection is a last resort, and one in a day of steady load deserves an explanation. Next, search for `Evacuation Failure: Allocation`, which means that G1 found no room to copy survivors into. (Since JDK 22 the reason can also be `Pinned`: native code was holding an array in place, and that says nothing about room.) After that, look at the lines with `Humongous regions` for a large number on the left of the arrow. Then count the causes, the text in the parentheses after the kind of pause. Last, follow the figure to the right of the arrow over time: a floor that rises under steady load sends you back to Chapter 12.

The cause tells you what started a collection. It's easily read as a diagnosis, which it is only sometimes.

| Cause in the log | What it says | What it doesn't say |
|---|---|---|
| `G1 Evacuation Pause` | eden was full; the normal reason | that anything is wrong |
| `G1 Humongous Allocation` | a large object was requested, and G1 decided to start marking | that an allocation failed |
| `G1 Compaction Pause` | a full GC, because nothing else freed enough | what filled the heap |
| `System.gc()` | someone called it: a library, a tool, or the JDK itself | that the heap was full |
| `Metadata GC Threshold` | Metaspace crossed its threshold | that classes are leaking |

`System.gc()` can hide a caller you may not think of. The JDK calls it when direct buffers reach their limit, as in Chapter 7, and in a process that uses Java RMI, its distributed garbage collection requests a collection once an hour by default.

Between incidents you won't be reading logs. `GarbageCollectorMXBean` offers the number of collections and the accumulated time of each collector, and most monitoring agents already export it.

## Humongous Manifests

Release 1.4 has a log with something in it. Every collection in our thirty seconds looks like this one (date and level removed):

```
[40.173s] GC(22) Eden regions: 259->0(306)
[40.173s] GC(22) Old regions: 40->40
[40.173s] GC(22) Humongous regions: 190->13
[40.173s] GC(22) Pause Young (Concurrent Start)
          (G1 Humongous Allocation) 487M->52M(512M) 1.962ms
```

Take the last line first: 487 MB before, 52 MB after, in a heap of 512, and two milliseconds to do it. Nothing there is worrying. There's room after the collection, and no word about a failure. The eden line adds something odd, though. Eden had 259 regions when the collection began, and G1 allows it 306 for the next round. So this collection came early, for a reason other than a full eden, and the cause names it. The line for humongous regions says how big that reason is: 190 before the pause and 13 after. With a 512 MB heap a region is 1 MB, so any array above half a megabyte gets regions to itself, and 177 of them were garbage. We know who makes them. Chapter 11 ended with the note that the remaining allocation of the service is mostly the manifest export:

```java
// waybill/manifest/BufferedManifestExporter.java
        var csv = new StringBuilder("tracking_id,scanned_at,type\n");
        ledger.forEachRow(hub, (trackingId, epochSecond, type) ->
                csv.append(trackingId).append(',')
                   .append(epochSecond).append(',')
                   .append(type.name()).append('\n'));
        out.write(csv.toString().getBytes(StandardCharsets.UTF_8));
```

A `StringBuilder` grows by copying itself into a larger array, `toString` copies the result, and `getBytes` copies it once more. For 20,000 rows that adds up to 4.6 MB per manifest, nearly all of it in arrays too big for a normal region.

There are two ways to make the humongous allocations go away. A flag can raise the bar: with `-XX:G1HeapRegionSize=8m` an object must exceed 4 MB to count as humongous. Or the code can stop building the document in memory, as release 1.5 does:

```java
// waybill/manifest/StreamingManifestExporter.java
        var csv = new BufferedWriter(
                new OutputStreamWriter(out, StandardCharsets.UTF_8));
        csv.write("tracking_id,scanned_at,type\n");
        ledger.forEachRow(hub, (trackingId, epochSecond, type) ->
                csv.append(trackingId).append(',')
                   .append(Long.toString(epochSecond)).append(',')
                   .append(type.name()).append('\n'));
        csv.flush();
```

Before measuring, a prediction. Both should remove the cause from the log. The flag leaves the garbage where it was, so the allocation rate should hardly move. Streaming should remove most of ten manifests a second, some 46 MB/s at the most. And with the humongous collections gone, the pauses should get shorter. Here is one run of each:

| | 1.4 | 1.4, 8 MB regions | 1.5 |
|---|---|---|---|
| Pause cause | `G1 Humongous Allocation` | `G1 Evacuation Pause` | `G1 Evacuation Pause` |
| Humongous regions at a GC | 190→13 | 1→1 | 13→13 |
| Allocation rate | 75 MB/s | 68 MB/s | 44 MB/s |
| Pauses in 30 s | 5, 8.3 ms | 7, 32.5 ms | 5, 16.3 ms |
| Longest pause | 2.0 ms | 5.6 ms | 4.4 ms |
| RSS | 591 MB | 479 MB | 466 MB |

The first two predictions hold. The flag hid the cause and left 68 MB/s of allocation in place; the code removed 41 percent of 1.4's, or 31 of those 46 MB/s, along with about 120 MB of resident memory. The third prediction is wrong. The collections with the alarming name were the *shortest* of the three, and a second round of runs agrees.

The reason is in the log. G1 doesn't copy humongous objects. When a young collection finds that nothing refers to one, it drops the regions as they are, and 177 regions cost almost nothing to give back. (JDK 25 can do this only for arrays of primitives, which `byte[]` is; since JDK 26 it applies to every kind of object.) In 1.5 those convenient packages are gone. Its collections had about 21 regions of survivors to copy, where 1.4's had one.

So 1.5 bought us memory and allocation, and no shorter pauses. That's still a good trade for this service, whose pauses were never the problem. But a flag chosen to get rid of a frightening line in the log would have made matters slightly worse while appearing to work. Set the region size only when the large arrays come from code you can't change *and* the log shows damage from them, such as evacuation failures or full collections.

The 13 regions that never go away are long-lived arrays. From their size we'd guess that they belong to the hash table of the parcel index, which nobody would want to stream.

## The Pause Goal

G1 has one flag that everybody knows, `-XX:MaxGCPauseMillis`, 200 by default. Would a lower goal give Waybill shorter pauses? We tried 20 and 5 on release 1.4. At 20 ms G1 collected seven times instead of five and the longest pause stayed at about 2 ms, so there was nothing to save. At 5 ms G1 became cautious, collected about three times as often, and its longest pause rose from 2 ms to between 5 and 6.

To see the flag work we need a program under strain. The one from Chapter 5, which keeps replacing parcels in an index and allocates about 500 MB a second, will do. With a heap of 2 GB:

| Pause goal | 200 ms | 20 ms | 5 ms |
|---|---|---|---|
| Pauses in about 20 s | 11 | 30 | 90 |
| Longest pause | 78 ms | 25 ms | 11 ms |
| Pause time in total | 330 ms | 372 ms | 452 ms |
| CPU spent in pauses | 2.1 s | 2.5 s | 3.1 s |

This is the trade in its clean form. A lower goal makes G1 choose a smaller young generation, so each pause has less to do and there are more of them. The longest pause falls by a factor of seven here, and by a factor of three in the two other rounds we ran, whose longest pause at 200 ms was shorter. The CPU bill rises by roughly half to two thirds. Note also that the longest pause is two to three times the goal of 5 ms. The value goes into G1's planning; it isn't a promise.

In 512 MB the same program contradicts the table. With goals of 200 and 20 ms the longest pauses are much the same, between 19 and 25 ms, and more than twenty collections report `Evacuation Failure: Allocation`. With 5 ms there are none, and the CPU cost goes *down*. This program keeps over 200 MB alive, so in 512 MB the shortage of room decides everything. As we read the log, the smaller young generation happened to leave space for survivors. A result like that doesn't carry over to the next heap size.

Two pieces of advice follow. Give the heap headroom before you discuss the goal. In Chapter 4's measurement with the Parallel collector, the CPU time spent outside the working thread, nearly all of it on collecting, fell from 38.9 seconds with a heap of 1.3 times the live set to 4.1 seconds at twice the live set, and only a little further after that. No pause goal buys anything comparable. And leave the size of the young generation alone. Oracle's guide explains that it "is the main means for G1 to allow it to meet the pause-time," and that fixing it with `-Xmn` or `-XX:NewRatio` "overrides and practically disables pause-time control."

> **On JDK 27:** G1 aims to spend less CPU on collecting. Its target share, set by `GCTimeRatio`, went from about 8 percent to about 4 percent in JDK 26. Where `-Xms` is below `-Xmx`, expect G1 to use more heap after an upgrade to get there.

## Comparing Collectors

Chapter 5 ended with a table of what each collector charges. Now we can fill in the amounts for our service: release 1.5, the usual thousand requests a second, four collectors, and two heap sizes. Each cell shows two runs of the same configuration where they differ.

| Collector, heap | Page p99, ms | Pauses in 25 s | GC threads, CPU per s | RSS, MB |
|---|---|---|---|---|
| Serial, 256 MB | 8.6 / 3.4 | 16, about 40 ms | 1.2–1.5 ms | 263–264 |
| Parallel, 256 MB | 6.1 / 1.1 | 14, 12–22 ms | 1.9–2.0 ms | 265–272 |
| G1, 256 MB | 1.1 / 1.5 | 8, 19–22 ms | 4.9–5.6 ms | 326–328 |
| ZGC, 256 MB | 2.5 / 1.6 | 38–44, 0.3 ms | 15–18 ms | 329–364 |
| Serial, 512 MB | 3.3 / 4.1 | 8, 27–36 ms | 1.3–1.6 ms | 307–325 |
| Parallel, 512 MB | 1.4 / 9.7 | 8–9, 5–16 ms | 1.3–1.4 ms | 334–354 |
| G1, 512 MB | 1.6 / 4.3 | 4, 12 ms | 2.5–3.4 ms | 449–477 |
| ZGC, 512 MB | 2.9 / 4.3 | 18–23, 0.2 ms | 8–19 ms | 585–586 |

Try to pick a winner from the first column of numbers. Parallel has the worst figure and, to the digit we print, shares the best, depending on which run you believe. At p99.9 over all requests, two runs of one configuration differ by up to nine times. And the longest pause in any of these sixteen runs was 14.2 ms, while p99.9 reached 70. Whatever causes the slowest requests here, collections can't account for it, so latency can't rank the collectors. Had we made one run of each, we'd have had a clear and worthless winner.

Two columns repeat well enough to put the collectors in order. RSS follows how much of the heap a collector touches before it goes back to the start, with Serial at the bottom and ZGC, at 512 MB, highest. The CPU of the GC threads goes the same way: averaged over the two runs, ZGC uses three to five times what G1 does and eight to twelve times what Serial and Parallel do, because it does its work while the application runs. Treat the ratios as rough, since ZGC's own two runs at 512 MB, 8 and 19 ms, are more than a factor of two apart. Even so, that's under two percent of one core.

Read the CPU column and not only the pauses when you compare. A tool that adds up CPU time in pauses reports zero for ZGC, which is true and useless. Blackburn and colleagues, measuring OpenJDK 21 in 2025, showed how well the cost can hide. For their Cassandra workload with G1, the elapsed-time overhead was about 10 percent or less in a heap of twice the minimum, while the overhead in CPU time was still 60 percent at three times the minimum. The authors' likely explanation is that idle cores had absorbed it. In a pod with a CPU quota you may not have any.

Why is there so little to choose here? Because the service gives a collector so little to do. It allocates 44 MB/s and keeps about 55 MB alive, so even 256 MB is more than four times the live set, on the flat part of the curve. Release 1.0, with three times the allocation and 200 MB left after each collection, would have offered more to tune. That work went into the code instead.

### When the Collector Does Matter

Other services do give the collector enough to do, and there the choice shows. Netflix reported in 2024 that more than half of its critical streaming video services ran on JDK 21 with generational ZGC. In the worst case they had evaluated, the older non-generational ZGC had used 36 percent more CPU than G1, and the generational one turned that into "a nearly 10% improvement." They also named the exceptions: workloads that did better with G1 "tend to be more throughput oriented, with very spiky allocation rates and long running tasks holding objects for unpredictable periods." Gunnar Morling showed both sides in 2025 with two programs. In a small service at a thousand requests a second, ZGC and G1 were equal up to p99 and ZGC was ahead beyond it. In a synthetic benchmark that kept all 16 cores busy and allocated about 30 GB/s, ZGC couldn't free memory fast enough, stalled the allocating threads, and G1 won. Those are the stalls of Chapter 5.

From these cases and our own table we'd suggest the following starting points.

| Your situation | Start with |
|---|---|
| no strong requirement, or you don't know yet | G1, with only a heap size |
| pauses show in your tail latency, and there is memory and CPU to spare | generational ZGC |
| batch work, where only total time counts | Parallel |
| one CPU and a small heap | Serial or G1; Chapter 15 compares them |

Treat the table as a list of what to measure first. BestGC, a research tool built to choose a collector automatically, picked the best one only about 52 percent of the time (2023). Two or three measured comparisons under your own load are worth more than any table. Two smaller costs of ZGC belong in the comparison as well. It can't use compressed oops, so objects that hold references are usually larger, as Chapter 5 showed with the parcel index. And JFR's `OldObjectSample` doesn't work with it from JDK 25.0.4 on, so leaks have to be found by the other routes of Chapter 12.

## Writing Down the Decision

A tuning decision outlives the memory of why it was made, and that's how start scripts fill up with flags. Three lines next to the setting prevent it: what you chose, what you rejected and on what evidence, and what would make you look again. This is the record for Waybill 1.5:

```
Chose:     G1, named explicitly, with -Xms = -Xmx.
           No other GC flags.
Rejected:  G1HeapRegionSize=8m (hid the cause, kept 68 MB/s)
           MaxGCPauseMillis=20 and 5 (no gain; 5 was worse)
           (both flags tried on release 1.4)
           Serial, Parallel, ZGC (no latency difference we
           could repeat; ZGC used the most memory and CPU)
Revisit:   when heap after GC or the allocation rate is
           several times today's 52 MB and 44 MB/s, or when
           GC pauses show up in the page's p99.
```

The most useful line is the last. It says when the decision expires, so the next person can check two numbers and leave the flags alone.

### Key Points

- Write the goal down in numbers, then remove inherited flags and measure again before you add any.
- Read a GC log from the worst down: full collections, evacuation failures, humongous regions, causes, and the floor after GC. A cause says what started a collection, and it may cost very little.
- Give the heap headroom first and lower the pause goal second. A lower goal buys shorter pauses with more of them and more CPU.
- Compare collectors by numbers that repeat. For a service that allocates little, those are memory and CPU, and "no difference" is a valid result.
