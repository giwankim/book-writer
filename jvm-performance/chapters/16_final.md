# Chapter 16. Diagnosing a Service from End to End

Imagine it's Friday afternoon. Release 1.6 of Waybill went out after lunch with one new feature: `GET /labels/{trackingId}` returns the shipping label of a parcel as an image. The tests passed, and for a while the graphs looked as they always do. Now the label desk reports errors. The author of the feature is on a train, and the two of you still in the office have never opened the code.

In every earlier chapter we knew roughly what we'd find, because the chapter was about it. Here only the procedure is given, the five steps of the diagnostic loop from Chapter 1. To have something to work on, we replay the afternoon in the pod from Chapter 15, with 512 MB, two CPUs, those settings, and a flight recording running. The load is the usual thousand requests a second plus 30 labels a second, each for a different parcel.

## State the Symptom, Then Place It

**1. State the symptom.** For the first 56 seconds nothing is wrong. After that, requests for new labels wait for half a second or more and then receive a 500. At the end of the run there are 423 of them. The tracking page, which nobody complained about, has a p50 of 0.32 ms, as always, and a p99.9 of 95 ms, which is far too high. The process is alive and accepting connections.

**2. Place it.** Is this CPU, waiting, or pauses? The GC log is the cheapest place to look, and it changes character at a precise moment:

```
[56.189s] GC(33) Pause Young (Normal)
          (G1 Evacuation Pause) 214M->63M(256M) 5.590ms
[58.167s] GC(34) Pause Full (System.gc())
          154M->50M(256M) 38.120ms
[58.191s] GC(35) Pause Full (System.gc())
          51M->50M(256M) 21.427ms
[58.213s] GC(36) Pause Full (System.gc())
          55M->50M(256M) 17.386ms
[58.244s] GC(37) Pause Full (System.gc())
          53M->50M(256M) 14.587ms
```

One ordinary young collection, and two seconds later the full collections begin, about thirty of them a second. There are 423 of them by the end, and together with the few young collections they stop the service for 6.9 seconds. We've placed the symptom. The tracking page is slow at the top because of pauses.

A tired person reads `Pause Full` and says that the heap is too small. It's a reasonable first guess, since full collections usually mean that G1 has run out of room. If it were right, the number before the arrow would be close to 256 and the one after it not far below. The log says 154 and 50. The next collection starts with 51 MB in a heap of 256, when there is nothing to collect at all. A bigger heap would be just as empty.

The cause in parentheses has told us as much. `System.gc()` means that a program asked for the collection. We search our code for the call and don't find one.

## The Fix That Almost Works

There's a flag for exactly this, and search results will offer it within a minute. `-XX:+DisableExplicitGC` turns `System.gc()` into a call that does nothing. We tried it on release 1.6, with everything else unchanged:

| | 1.6 | with the flag |
|---|---|---|
| Label requests failed | 423 | 423 |
| `Pause Full (System.gc())` | 423 | 0 |
| Pause time in total | 6.9 s | 0.12 s |
| Tracking page, p50 | 0.32 ms | 0.29 ms |
| Tracking page, p99.9 | 95 ms | 18 ms |
| All requests, p99.9 | 583 ms | 514 ms |

If you had looked only at the GC log and the tracking page, you would now go home. The log is clean, and the page has really improved, because those pauses were real and they're gone. But the number of failed labels is the same to the last one, and they still take half a second to fail. The flag removed a consequence of the problem, along with the clearest evidence for it. In a week somebody would open a ticket about labels, and the GC log would have nothing to say.

This is why the loop asks for the symptom first. We began with label requests that fail, so a fix that leaves 423 failures isn't one. We take the flag out again.

There's a second reason to leave it out. In a service that uses direct buffers correctly, those collections are how memory from dropped buffers comes back in time. A Stack Overflow answer from 2015 warned that with the flag set, "memory allocated by direct buffers may accumulate for a long time before it is collected." We saw the end of that road in Chapter 7, where a program that kept no buffer at all ran into the limit as soon as the flag was on.

## Who Called System.gc()?

**3. Pick the evidence.** We need something that can tell us who asks for the collections. JDK Flight Recorder has an event for it, `jdk.SystemGC`, which carries a stack trace and is on by default:

```
$ jfr print --events jdk.SystemGC --stack-depth 20 \
    recording.jfr
```

It prints 423 events. This is one of them, without its lower frames:

```
jdk.SystemGC {
  duration = 38.5 ms
  invokedConcurrent = false
  eventThread = "pool-1-thread-31"
  stackTrace = [
    java.lang.Runtime.gc()
    java.lang.System.gc() line: 1571
    java.nio.Bits.reserveMemory(long, long) line: 143
    java.nio.DirectByteBuffer.<init>(int) line: 108
    java.nio.ByteBuffer.allocateDirect(int) line: 367
    waybill.label.SoftDirectLabelCache.label(String) line: 19
    waybill.service.WaybillService.label(String) line: 94
    ...
```

Read it from the bottom. A label is requested, the label cache allocates a direct buffer, and the JDK itself calls `System.gc()`. That's the behavior we saw in Chapter 7. When the limit for direct memory is reached, the JDK asks for a collection, hoping that it frees some buffer objects and with them their memory outside the heap.

A second witness confirms it. The event `jdk.DirectBufferStatistics` is in the same recording:

```
maxCapacity = 64.0 MB
count = 1677
memoryUsed = 64.0 MB
```

The limit is 64 MB, and it's all used by 1,677 buffers. This event also appears in the recording made with `DisableExplicitGC`, so the flag hadn't hidden everything. The error in the server's log agrees as well: `Cannot reserve 40000 bytes of direct buffer memory (allocated: 67080000, limit: 67108864)`.

What would a heap dump have shown? Here are three rows from a class histogram of the live objects:

```
 num   #instances     #bytes  class name
   1:      202627   26626344  [J
  12:        1736     111104  java.nio.DirectByteBuffer
  13:        1811      72440  java.lang.ref.SoftReference
```

The culprit is in twelfth place with 0.1 MB. From the heap's side, 64 MB of labels look like next to nothing, since only the small Java objects that own the memory live there. When you suspect direct buffers, read the count column. And 1,811 soft references next to 1,736 direct buffers are a hint of what comes next.

```mermaid
flowchart TB
  S["Labels fail,<br/>full GCs in a row"] --> A["Heap too small?"]
  S --> B["Our code calls<br/>System.gc()?"]
  S --> C["Outside<br/>the heap?"]
  A --> A1["No: 50 of 256 MB<br/>after GC"]
  B --> B1["No: the JDK<br/>calls it"]
  C --> C1["Direct buffers:<br/>64 of 64 MB"]
  C1 --> D["Held by soft<br/>references"]
```
Figure 1. Two branches eliminated, one left.

## Why the Collections Freed Nothing

The stack trace has given us the class, so we can read the code at last:

```java
// SoftDirectLabelCache.java
SoftReference<ByteBuffer> cached = labels.get(trackingId);
ByteBuffer label = cached == null ? null : cached.get();
if (label == null) {
    label = ByteBuffer.allocateDirect(LabelPainter.LABEL_BYTES);
    painter.paint(trackingId, label);
    labels.put(trackingId, new SoftReference<>(label));
}
```

You can see the thinking. Labels are large, so keep them off the heap. Memory is limited, so hold them softly and let the JVM drop them when it runs short. Each idea sounds fine, and together they fail. Whether a soft reference is cleared depends on free *heap*: a second of patience for each free megabyte (Chapter 4). About 200 MB of this heap are free, so a label would have to lie unused for some 200 seconds before a collection let go of it. We calculated that and didn't run it. Our run lasts 70 seconds. The memory that ran out was the direct memory, and the rule never looks at it.

Now the numbers fall into place. A label has 40,000 bytes, and 1,677 of them come to 67,080,000, with less than one label's worth of space left. At 30 new labels a second that takes 56 seconds. The load asked for 2,100 labels in all. The first 1,677 fit, and the other 423 failed, each after triggering one full collection. The half second is explained too. Before `Bits.reserveMemory` gives up, it retries with growing sleeps in between, and in this JDK they add up to 511 ms.

Two of our precautions need a comment. `ExitOnOutOfMemoryError` stayed silent, because Java code throws this error and not the JVM (Chapter 7). The limit on direct memory did its job. The pod's memory peaked at 406 of 512 MB, and it was never killed. Without the limit the labels would have been free to grow up to the size of the heap, another 256 MB, and the pod doesn't have those. We'd have had exit code 137 on a Friday afternoon and no stack trace.

## Predict, Change One Thing, Measure Again

**4. Predict, then change one thing.** A cache needs a limit that somebody chose, and these entries should be limited by their bytes. Release 1.7 uses Caffeine and keeps the labels in ordinary heap buffers:

```java
// WeighedLabelCache.java
labels = Caffeine.newBuilder()
        .maximumWeight(maxBytes)
        .weigher((String id, ByteBuffer label) -> label.capacity())
        .build(this::paint);
```

`maxBytes` is 16 MB, room for about 400 labels. Caffeine offers soft values as well, but its own author, Ben Manes, wrote in 2021: "It is always preferred to use maximumSize because soft references have tended to cause problems in practice."

Our prediction, written down before the run: no failed labels, no `Pause Full`, and an overall p99.9 far below half a second, because nobody waits for direct memory any more. Heap after GC must go *up*, by a good 16 MB at least, because the labels have moved there. If it doesn't, we've misunderstood something.

**5. Measure again the same way.**

| | 1.6 | 1.7 |
|---|---|---|
| Label requests failed | 423 | 0 |
| `Pause Full (System.gc())` | 423 | 0 |
| Pause time in total | 6.9 s | 0.07 s |
| Label, p99 | 651 ms | 9 ms |
| All requests, p99.9 | 583 ms | 35 ms |
| Heap after GC | 50 MB | 90 MB |
| Container memory, peak | 406 MB | 359 MB |

A second run agrees. The failures and the full collections are gone, and heap after GC has risen, by more than we had predicted: 40 MB instead of 16. Part of that may be the way the figure is taken. In 1.6 it follows a full collection, which leaves no garbage behind, while in 1.7 it follows a young one, which leaves some. We haven't separated the two. The heap still has well over half its space free, so it doesn't change the decision, and it does belong in the release notes.

Look back at how the diagnosis went. Until we had the stack trace, we had searched Waybill's code for one call and read none of it, and nobody needed to know the release. The numbers in the log ruled out the heap. The count of failed requests ruled out the flag. The recording named the class. Each step used evidence that the pod had been writing all along, because the GC log and the flight recording were on before the release went out. An ordinary Friday would have ended with a restart, which clears the cache and buys another 56 seconds at this load, and perhaps a quiet weekend at a lower one.

## The Same Incident on a Dashboard

In the Spring Boot edition you would probably see the incident first as metrics. We put the same load on release 1.6 there, in its 640 MB pod:

| Second | Heap | Direct buffers | GC pauses | Failed |
|---|---|---|---|---|
| 0 | 141 MB | 2.1 MB | 1 | 0 |
| 16 | 88 MB | 20.4 MB | 7 | 0 |
| 32 | 85 MB | 38.7 MB | 12 | 0 |
| 48 | 86 MB | 57.0 MB | 17 | 0 |
| 56 | 77 MB | 64.0 MB | 74 | 25 |
| 64 | 81 MB | 64.0 MB | 296 | 252 |

The third column is the whole story, a straight line that stops at 64.0. It comes from the meter `jvm.buffer.memory.used` with the tag `id:direct`, which many dashboards don't show. The heap panel, which all of them show, looks *better* during the incident. With almost thirty full collections a second, its usual sawtooth flattens out at 80 MB. An alert on heap usage would never fire.

Two alerts would have helped. One compares direct buffer memory with its limit, and here it would have warned us before the first failure. The other fires when `jvm.gc.pause` reports the cause `System.gc()`, which in most services should never happen.

## The First and the Last Release

That was the last change to Waybill in this book. Here is the scoreboard we started in Chapter 1, with the same load, the same machine, and the original 512 MB heap:

| Measurement | 1.0 | 1.1 | 1.2 | 1.7 |
|---|---|---|---|---|
| All requests, p99.9 (ms) | 5.33 | 5.26 | 5.47 | 5.39 |
| Tracking page, p50 (ms) | 0.35 | 0.37 | 0.28 | 0.30 |
| Tracking page, p99 (ms) | 0.71 | 0.76 | 0.48 | 0.55 |
| Allocation rate (MB/s) | 126 | 122 | 75 | 44 |
| CPU (cores) | 0.25 | 0.25 | 0.17 | 0.19 |
| Heap after GC (MB) | 200 | 57 | 60 | 53 |
| Pauses in 30 s | 26 | 9 | 5 | 5 |
| Pause time in total (ms) | 68.4 | 39.8 | 12.9 | 20.5 |
| RSS (MB) | 615 | 570 | 607 | 490 |

Release 1.1 stored the parcels in fewer objects and cut the heap after GC to less than a third. Release 1.2 stopped creating much of what each request threw away, and 1.5 brought the allocation rate down to its final 44 MB/s. The CPU followed, by about a quarter.

Latency moved little. The tracking page is slightly quicker, and the p99.9 of all requests didn't move, because that one belongs to the manifests. We said in Chapter 1 that this service wasn't slow, and it still isn't. What we have reduced is the work it does to be that fast.

What did that buy? You see it when both releases have to live in the 512 MB pod. In two runs of 30 seconds, release 1.0 paused 217 and 120 times, 20 and 28 collections couldn't find enough room to copy into, and up to 194 of the 256 MB stayed in use after GC. Release 1.7 paused 9 times, never had an evacuation failure, and came down to 52 MB. Four fifths of its heap are free.

Two of the most valuable changes can't be seen in this table. Release 1.3 stopped two leaks, and it took the ten days of Chapter 12 to show it, 146.3 MB on the last day against 5.9. Release 1.7 prevented the incident you've just read. A scoreboard of 30 seconds is good at measuring what a service does all the time, and blind to what it does eventually.

It's also worth asking where the improvements came from. Smaller parcels, less garbage, bounded caches, all of that was code. The settings gave us something else: a container that isn't exceeded by surprise, memory that isn't spent on malloc arenas, and a failure that came with a name. Only two flags in the whole book made the same data smaller. Compact object headers save 8 bytes on some objects, and string deduplication gave back half of what sharing the strings in code did.

The platform will go on taking over some of this work. Those headers are one example. The next may be value objects, which give up their identity so that the JVM can store them more densely. They're targeted to JDK 28 as a preview, due March 2027. When they arrive, you'll know how to find out what they're worth for your service, because the procedure for that is the one you've just used.

## Answering the Ticket

One thing has been open since the first page. *Please double the memory for Waybill.* The author has moved on to another project, but tickets deserve an answer:

> Hello,
>
> We looked into this and won't double the memory. You were right about both things you noticed. Memory use was high because each parcel was stored in far more objects than it needed. Restarting helped because two maps in the service grew with every new parcel and nothing ever removed an entry. Both are fixed. One thing still grows: the ledger behind the manifests keeps eight bytes for every scan and is never emptied.
>
> Waybill now runs in a pod with 512 MB. After a garbage collection it uses 52 of its 256 MB of heap, so there's room for more parcels. Please keep the scheduled restarts until the ledger has a limit too. After that they can go.
>
> If memory grows again, please don't restart it first. Compare heap after GC today with the same number a week ago. If it has risen, take a heap dump and see who holds the objects. If it hasn't, look outside the heap: direct buffers, threads, class loaders. The dashboard has a panel for each of them now.
>
> We're closing this ticket. If you see something odd, open a new one and tell us what you saw. The first one was a good start.
