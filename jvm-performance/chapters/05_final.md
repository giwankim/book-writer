# Chapter 5. G1, ZGC, and the Other Collectors

Chapter 4 left us with three handles: shrink the live set, give the heap more room, or allocate less. Suppose you've turned all three as far as the budget allows, and a pause is still too long for the request that happened to arrive in the middle of it. What's left is the pause itself. A collection marks what is reachable, copies it somewhere else, and corrects the references that pointed to the old place, and in Chapter 4 all of that happened while the application stood still. Some of it could happen while the application runs.

G1 moves part of the work out of the pause, and ZGC moves nearly all of it. The work doesn't disappear when it moves. It turns up as extra instructions in your code, as CPU time on other threads, and as heap you have to leave free. This chapter is about recognizing each of those charges in a log.

## Three Questions for Any Collector

Every collector in HotSpot can be placed by its answers to three questions.

1. When does it stop the application, and for what?
2. What does it do while the application runs?
3. What does it add to the application's own reads and writes?

Serial and Parallel give the short answers. They stop for everything, they do nothing while the application runs, and they charge one cheap write barrier: each store of a reference marks a card, so that a young collection can find references from old objects to young ones. That's the picture from Chapter 4 unchanged. Serial does the work of the pause with one thread and Parallel with a team. When nobody is waiting on an individual request, as in a nightly batch job, that's still a fine deal: the application's own code runs about as fast as it can, and the pauses only have to be short enough in total.

Before you compare anything, find out which collector you're running. The default depends on the JDK version and on the size of the machine or container (Chapter 15 has the rule), so a service can change collectors when only its pod size changed. The first lines of the GC log settle it. These are from the scoreboard run of release 1.0, with a few lines and the date, level, and tag columns removed:

```
[0.004s] Using G1
[0.005s] CPUs: 10 total, 10 available
[0.005s] Compressed Oops: Enabled (Zero based)
[0.005s] Heap Region Size: 1M
[0.005s] Heap Max Capacity: 512M
[0.005s] Parallel Workers: 9
[0.005s] Concurrent Workers: 2
```

`Parallel Workers` is the number of threads G1 may use inside a pause, and `Concurrent Workers` the number that work beside the application. Both are derived from the CPU count: up to eight CPUs you get one parallel worker each, beyond that five eighths of the rest, and a quarter of the result for concurrent work. Name the collector explicitly in your start command, and check these lines after every JDK upgrade.

## G1: Collecting the Heap in Pieces

G1 cuts the heap into equal **regions**. The size is chosen at startup, roughly the maximum heap divided by 2,048, rounded to a power of two between 1 MB and 32 MB. Our 512 MB heap gets the minimum, 1 MB. A region is free, or it's eden, survivor, or old, and that role changes over time. The young generation is whatever set of regions currently has that role, and G1 can resize it after every collection.

Regions make it possible to collect part of the old generation. In a pause, G1 picks a set of regions, copies the live objects out of them, and gets the whole regions back as free space. A **young collection** takes the eden and survivor regions. A **mixed collection** takes those plus some old regions, preferably the ones that hold the most garbage, because they cost little to copy and give a lot back. Hence the name Garbage-First.

To empty a region, G1 must find every reference into it without reading the whole heap. It keeps a **remembered set** for that, a record of the places outside the collected regions that point into them. The records have to be kept current as the program runs, so G1's write barrier does more than marking a card. It has one part for remembered sets and a second for concurrent marking, which we'll get to in a moment. This is G1's answer to the third question: storing a reference costs more than under Parallel.

> **On JDK 27:** G1 has a cheaper write barrier, introduced in JDK 26 by JEP 522. The JEP counts about 12 instructions on x64 instead of about 50, and reports throughput gains of 5–15% for applications that store references heavily. The price is a second card table, 0.2% of the heap. JDK 25 has the older barrier.

The flag everyone knows, `-XX:MaxGCPauseMillis`, is an input to this machinery. The default is 200 ms. G1 keeps statistics about how long it takes to copy a region, and picks the number of young regions and the number of old regions per mixed collection so that the next pause should fit. When the prediction is wrong, the pause is longer than the goal and nothing intervenes. The original G1 paper already called the goal a soft one (Detlefs and others, 2004).

### One Cycle, Line by Line

Waybill's old generation barely changes in 30 seconds, so we wrote a small program that keeps the 144 MB parcel index but replaces parcels all the time, 100 of them every 10 ms, and renders 400 tracking pages in between. To get a clean cycle for the page we gave this program a 768 MB heap, more than the 512 MB of the service.

```mermaid
flowchart TB
  A["Young collections (Normal)<br/>pause"] -->|"old generation past threshold"| B["Concurrent Start<br/>pause: young collection"]
  B --> C["Concurrent marking<br/>application runs"]
  C --> D["Remark<br/>short pause"]
  D --> E["Cleanup<br/>short pause"]
  E --> F["Prepare Mixed<br/>pause: young collection"]
  F --> G["Mixed<br/>pause: young + some old regions"]
  G -->|"enough reclaimed"| A
```
Figure 1. A G1 cycle. Copying always happens in a pause; only marking runs beside the application.

Here is that cycle in the log. We removed the cause, which is `(G1 Evacuation Pause)` on every `Pause Young` line, and moved the `Old regions` line of each collection below its summary:

```
[32.747s] GC(31) Pause Young (Concurrent Start) 728M->289M(768M) 11.395ms
          GC(31) Old regions: 417->260
[32.747s] GC(32) Concurrent Mark Cycle
[32.809s] GC(32) Pause Remark 314M->314M(768M) 1.021ms
[32.835s] GC(32) Pause Cleanup 320M->320M(768M) 0.041ms
[32.835s] GC(32) Concurrent Mark Cycle 88.391ms
[34.180s] GC(33) Pause Young (Prepare Mixed) 725M->226M(768M) 14.346ms
          GC(33) Old regions: 260->187
[35.578s] GC(34) Pause Young (Mixed) 653M->210M(768M) 10.996ms
          GC(34) Old regions: 187->168
[36.978s] GC(35) Pause Young (Normal) 633M->219M(768M) 21.654ms
          GC(35) Old regions: 168->176
```

Look for the word `Pause` first. Every line that begins with it stopped the application for the time at its end. The two `Concurrent Mark Cycle` lines mark the beginning and the end of work that ran beside the application, so the 88 ms at the end of the second one didn't stop anybody, apart from the two short pauses listed between them. Confusing the two is an easy way to misread a G1 log.

Now the cycle itself. GC(31) is an ordinary young collection that also starts a marking cycle, because the old generation had crossed a threshold. The threshold begins at 45% of the heap, and G1 moves it as it learns how long marking takes. Marking finds out how much of each old region is still live. It works on the graph as it was at the Concurrent Start pause, a technique called snapshot-at-the-beginning (SATB), and the second part of the write barrier exists to preserve that snapshot while the program goes on overwriting references. An object that dies during marking counts as live until the next cycle.

`Remark` finishes the marking, and `Cleanup` decides whether mixed collections are worth it. Remark can also release regions that turned out to be completely empty. Ours released none, `314M->314M`, because replaced parcels are scattered over all regions and each region still has some survivors. That's why the copying step is needed.

GC(33), `Prepare Mixed`, is a young collection that ends the marking phase, and GC(34) is the first and only mixed one. G1 stops as soon as what is left isn't worth the copying. In GC(35), a normal young collection again, the old regions grow from 168 to 176: promotion is filling the old generation until the next cycle begins. One detail doesn't fit the tidy scheme. Old regions also shrank in GC(31) and GC(33), which aren't called mixed. We didn't trace why, so don't conclude from the label alone that a collection left the old generation untouched. Look at the `Old regions` line.

A healthy log repeats this shape. Heap after GC creeps up over some normal collections, a cycle comes, and it falls back to about the same level. If the level after each cycle is higher than after the one before, the live set is growing, and that's a question for Chapter 12. If marking cycles follow one another without a break, the heap is probably too small for its live set, unless the humongous objects described below are starting them.

### Inside One Pause

With `gc*` logging, each pause is also broken into phases. This is GC(34), the mixed collection:

```
GC(34) Using 9 workers of 9 for evacuation
GC(34)   Pre Evacuate Collection Set: 0.13ms
GC(34)   Merge Heap Roots: 0.23ms
GC(34)   Evacuate Collection Set: 10.10ms
GC(34)   Post Evacuate Collection Set: 0.25ms
GC(34)   Other: 0.09ms
```

`Merge Heap Roots` gathers the remembered sets. `Evacuate Collection Set` is the copying, and here it's more than nine tenths of the pause. That's what a G1 pause is usually made of: live bytes to copy, divided among the workers. The rule from Chapter 4 still holds, applied to the chosen regions instead of a whole generation. When a different phase dominates, you've learned something. A large `Merge Heap Roots`, for instance, points to many references between regions.

### When There Is Nowhere to Copy To

Copying needs free regions to copy into. We ran the same program, with half as many replacements, in 512 MB, and all four of its mixed collections looked like this one (wrapped to fit the page):

```
GC(38) Pause Young (Mixed) (G1 Evacuation Pause)
       (Evacuation Failure: Allocation) 485M->361M(512M) 21.311ms
GC(38) Old regions: 311->345
```

An **evacuation failure** marked `Allocation` means G1 ran out of free regions in the middle of a collection and had to leave some objects where they were. (The other mark, `Pinned`, exists since JDK 22. It means that native code was using an object in the region, and says nothing about free space.) The collection still completes, but it frees less: 124 MB here, where a young collection of the same run, two seconds earlier, freed 227 MB. The old generation even grew, since a region whose objects can't be moved out is kept as an old one.

Look at the number to the left of the arrow for the reason. G1 let the young generation grow until 485 of 512 MB were in use, about 95%, which left very little to copy survivors into. That's our reading of the region counts. The program recovered by itself, and no full GC followed. Even the 768 MB run had a few of these failures in the cycle before the one we printed. In a tighter heap or under a faster allocator, the next step can be `Pause Full`, G1's last resort, which marks and compacts the whole heap in one pause. One evacuation failure is a hint, and a log full of them says the headroom is gone. Chapter 14 deals with that.

### Humongous Objects

One kind of allocation bypasses eden. An object larger than half a region is **humongous**. G1 gives it one or more contiguous regions of its own, doesn't move it in young collections, and leaves the unused rest of its last region empty.

The boundary is sharp enough to test. A small program allocates 20 byte arrays and asks for a collection, once with `byte[524272]` and once with an array one byte longer:

```
20 x byte[524272]
GC(0) Old regions: 2->13
GC(0) Humongous regions: 0->0
...
20 x byte[524273]
GC(0) Old regions: 2->3
GC(0) Humongous regions: 20->20
```

The first array is exactly 524,288 bytes with its 16-byte header, half of a 1 MB region, and it's an ordinary object. Twenty of them fit in 11 regions. The second is padded to 524,296 bytes, over the line, and each array occupies a whole region of which nearly half is wasted. Oracle's tuning guide for JDK 25 says "larger or equal the size of half a region". The log says larger than half. (On JDK 27 the array header is 4 bytes smaller, so the edge sits at `byte[524276]`.)

The threshold depends on the region size, and the region size depends on the heap. A half-megabyte buffer is nothing special in a 32 GB heap and humongous in a small container. Code that behaved well for years can start to misbehave when somebody shrinks the pod.

Humongous allocations also show up as the reason for a collection. All 26 pauses of the release 1.0 scoreboard carry the same label. This is the last of them, shortened like the lines above:

```
[40.694s] GC(73) Pause Young (Concurrent Start)
          (G1 Humongous Allocation) 328M->200M(512M) 2.941ms
```

The first parenthesis says what kind of pause it was, and the second why it was started. `G1 Humongous Allocation` doesn't have to mean that an allocation failed. Whenever someone asks for a humongous object, G1 first checks the occupancy of the old generation, humongous regions included, and if it's over the marking threshold, it starts a collection there and then, without waiting for eden to fill up. That is what `Concurrent Start` tells you here. (G1 gives the same cause when it really finds no room for the object.) Waybill gets this in every one of its collections under moderate traffic, so something in it allocates big arrays regularly. Finding out what, and whether it matters, waits until Chapter 14.

## ZGC: Moving Objects While the Program Runs

G1 marks beside the application but still copies inside a pause. The hard part of copying concurrently is this. Your thread holds a reference to a parcel, and the collector moves the parcel. What does your thread read next?

ZGC answers with the pointer itself. Every reference stored in the heap carries a few extra bits that say what the collector knows about it. JEP 439 calls these colored pointers. Whenever your code loads a reference from a field, a small piece of code that the JVM added, the **load barrier**, checks the color. If it's good, which is nearly always, execution goes on. If it's stale, the barrier finds out where the object lives now, corrects the field, and hands your code the new address. A thread never sees an old location, and the next reader of that field finds a good color.

The work of correcting references, which G1 does in its pause, is thus spread over the threads that run into them and the collector's next concurrent marking. In return ZGC charges your reads as well as your writes. A generational mode arrived in JDK 21, and since JDK 24 there is no other, so it needs a store barrier too.

```mermaid
flowchart TB
  P1["Pause Mark Start<br/>0.028 ms"] --> C1["Concurrent mark<br/>application runs"]
  C1 --> P2["Pause Mark End<br/>0.007 ms"]
  P2 --> C2["Choose pages to empty<br/>application runs"]
  C2 --> P3["Pause Relocate Start<br/>0.003 ms"]
  P3 --> C3["Concurrent relocate<br/>application runs"]
```
Figure 2. The young half of a ZGC collection, with the pauses of the log below. Each pause only switches from one phase to the next.

The pauses only coordinate, so their length doesn't depend on how much is live. A page in the figure is what ZGC calls its regions. This is one major collection, which covers both generations, from the same parcel-replacing program in 512 MB. `Y:` lines belong to the young generation and `O:` lines to the old one, and we left out about half of the phases:

```
[30.364s] GC(77) Y: Pause Mark Start (Major) 0.028ms
[30.404s] GC(77) Y: Concurrent Mark 40.311ms
[30.404s] GC(77) Y: Pause Mark End 0.007ms
[30.406s] GC(77) Y: Pause Relocate Start 0.003ms
[30.410s] GC(77) Y: Concurrent Relocate 4.747ms
[30.601s] GC(77) O: Concurrent Mark 189.808ms
[30.601s] GC(77) O: Pause Mark End 0.009ms
[30.610s] GC(77) O: Pause Relocate Start 0.005ms
[30.772s] GC(77) O: Concurrent Relocate 162.253ms
[30.772s] GC(77) Major Collection (Allocation Rate)
          448M(88%)->332M(65%) 0.409s
```

The habit from G1 carries over: only `Pause` lines stop the application. The `0.409s` at the end is the length of a concurrent collection, though it's easily reported as a pause. `Allocation Rate`, the cause, means ZGC estimated how fast the program allocates and started early enough to finish in time.

The heap line deserves a second look. The log reports 13 MB live in the young generation and 175 MB in the old one, yet the collection ends at 332 MB. Part of that difference is what the program allocated during those 0.4 seconds. A collector that works beside you needs space for whatever you do in the meantime, and that's the main cost of ZGC.

### What the Same Work Costs

We ran the identical 45 seconds of work under both collectors in 512 MB. The stopped time comes from the `safepoint` log, which includes the time to bring all threads to a halt and is the same source for both. Adding up ZGC's own `Pause` lines would have given it a flattering 2 ms.

| 512 MB, same work, 45 s | G1 | ZGC |
|---|---|---|
| Time stopped, total | 558 ms | 12 ms |
| Longest stop | 21.4 ms | 0.27 ms |
| CPU outside the working thread | 4.05 s | 5.30 s |
| Allocation stalls | – | 0 |

Half a second of pauses becomes about 10 ms, and the longest stop is a fraction of a millisecond. CPU time goes up a little, as you'd expect when the same marking and copying is done with more coordination. We wouldn't put a percentage on "a little", because a second pair of runs, with four times as many replacements, showed a much smaller difference than this one, and the figure also contains the JIT compiler's time.

Something else grew that the table doesn't show. ZGC needs the full 64 bits of every reference, so compressed oops are off, whatever the heap size. In Chapter 2 we saw what that does to a `Scan`, which goes from 24 to 40 bytes. For the whole index the live set rises from 144 MB to 192 MB (about 4 MB of that are ETA histories, which the program we measured this with also loads). The same parcels take a third more room under ZGC before you've added any headroom.

### When the Program Outruns the Collector

What happens when the free space runs out before a concurrent collection is done? ZGC doesn't fall back to a full pause. It stops the thread that wants memory until there is some. This is an **allocation stall**, and it has its own log line:

```
[1.560s] Allocation Stall (burst-4) 1.105ms
```

`burst-4` is the name of the thread that waited. A stall never appears among the pauses, so a dashboard that only tracks GC pauses will show a perfect ZGC while requests wait. If you run ZGC, count these lines, or the `jdk.ZAllocationStall` event in a Flight Recorder file.

To provoke stalls we let ten threads compute 400,000 ETA estimates as fast as they could, with the 192 MB index loaded, in four heap sizes:

| Heap, × live set | Allocation stalls | Elapsed |
|---|---|---|
| 1.3 | 11,346 | 7.0 s |
| 1.5 | 4,386 | 5.5 s |
| 2 | 1,500 | 5.0 s |
| 4 | 181 | 4.5 s |

Going from 1.3 to 4 times the live set made stalls 40 to 60 times rarer over two runs, and the same work finished sooner. They never stopped completely, because this program allocates several gigabytes per second, tens of times as much as Waybill's 126 MB/s. In the steadier program of the previous table there wasn't one, in a heap less than three times the live set. A stall needs both a heap that is tight and an allocation rate that is high for it. Oracle's tuning guide puts the first half of that as a sizing rule: "you must select a maximum heap size such that the heap can accommodate the live-set of your application and there is enough headroom in the heap to allow allocations to be serviced while the GC is running" (JDK 25 edition).

## Shenandoah, and a Name You Can Forget

Shenandoah has the same goal as ZGC by a different route. It works in regions, marks concurrently with a snapshot like G1, and also moves objects while the application runs, paying with barriers of its own. Its generational mode became a product feature in JDK 25, where you still have to ask for it with `-XX:ShenandoahGCMode=generational`. Not every JDK distribution includes Shenandoah, so check yours before you plan around it. We didn't measure it for this book.

The Concurrent Mark Sweep collector, CMS, was removed in JDK 14. If your start scripts still contain flags with `CMS` in their names, the advice behind them was for a JVM you no longer run, and JDK 25 refuses to start with them.

## What Each Collector Charges

Here are the three questions again, with an answer for each collector:

| | Stops for | Does concurrently | Barriers |
|---|---|---|---|
| Serial | everything, one thread | nothing | card mark on writes |
| Parallel | everything, many threads | nothing | card mark on writes |
| G1 | copying, short marking steps | marking | heavier, on writes |
| ZGC | phase changes | marking, copying | on reads and writes |
| Shenandoah | phase changes | marking, copying | on reads and writes |

Going down the table, pauses get shorter while the application's own code does more bookkeeping and the heap needs more spare room. Which charge is cheapest depends on whether your service is short of time, of CPU, or of memory, so the choice has to wait until Chapter 14, after we've learned to measure all three.

### Key Points

- In a GC log, only lines that begin with `Pause` stopped the application. `Concurrent` durations are work done beside it.
- G1 copies regions inside a pause and marks outside it. The pause goal steers how many regions it takes, without guaranteeing the result.
- `Evacuation Failure: Allocation` means there was no free region to copy into. It's a sign of too little headroom.
- An object larger than half a G1 region is humongous and occupies whole regions. The region size follows from the heap size.
- ZGC trades pauses for a larger live set, a little more CPU, and headroom. When headroom runs out, look for allocation stalls, because the pauses will still look perfect.
