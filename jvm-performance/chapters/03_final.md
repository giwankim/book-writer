# Chapter 3. How the JVM Allocates Objects

People often describe `new` as a request to find some free memory. That's a fair description of `malloc` in C, which has to look for a gap of the right size. The JVM almost never looks for anything. Most of the time it takes a pointer, moves it forward by the size of the object, and it's done.

This is why experienced Java developers say that allocation is cheap, and they're right. Yet we put the allocation rate on the scoreboard in Chapter 1, 126 MB per second for Waybill, as if it were something to worry about. If `new` costs next to nothing, why should anyone care how often it is called?

## Bumping a Pointer

New objects go into a part of the heap called **eden**. Picture it as one long empty strip of memory, with a pointer to the first free byte. To allocate 24 bytes, you hand out the address under the pointer and move the pointer 24 bytes on. The next object goes right behind. Nobody searches, because everything beyond the pointer is free. When the strip is full, the garbage collector empties it and the pointer returns to the start.

A server has many threads, though, and if they all moved the same pointer they would have to take turns. So each thread gets a piece of eden for itself, called a **thread-local allocation buffer**, or **TLAB**. Inside its own TLAB a thread moves its own pointer without asking anyone. The JIT compiler puts these few instructions directly into the compiled method, and there isn't even a call. As Aleksey Shipilëv writes in his *JVM Anatomy Quarks*, the allocation path "does not require calling into GC to allocate the object."

```mermaid
flowchart TB
    N["new Scan(...)"] --> Q{"Fits into<br/>this TLAB?"}
    Q -->|"yes"| B["Move the pointer"]
    Q -->|"no"| W{"Much room<br/>left in it?"}
    W -->|"no"| R["Take a new TLAB<br/>from eden"]
    W -->|"yes"| D["Allocate in<br/>shared eden"]
    R -->|"eden is full"| G["Collect garbage"]
    D -->|"eden is full"| G
```
Figure 1. What happens at `new`.

How much does the short path save? We can switch TLABs off and compare. The program creates 50 million scans in a loop, on a single thread with the Parallel collector, and stores each one in a static field so that the compiler can't remove it:

```java
// AllocationPath.java
private static void allocate() {
    Instant at = Instant.parse("2026-12-26T08:15:30Z");
    for (int i = 0; i < OBJECTS; i++) {
        latest = new Scan("BER-02", at, ScanType.ARRIVED);
    }
}
```

| Round | with TLABs, ns per object | with `-XX:-UseTLAB` |
|---|---|---|
| 2 | 2.0 | 64.9 |
| 3 | 3.1 | 64.8 |
| 4 | 2.5 | 64.6 |
| 5 | 1.6 | 64.7 |

A few nanoseconds against about 65. The left column wobbles from run to run, so don't take a factor from it, but the direction isn't in doubt. Note what the right column is. With TLABs off, every single object takes the slow path through the JVM. There is only one thread here, so nobody is waiting for anybody. We assume that the call into the JVM is most of the 65 ns.

How often does a normal program take that slow path? The JVM will tell you if you ask for `-Xlog:gc+tlab=trace`. These are the last lines before one collection, with the middle of each line cut out:

```
desired_size: 3470KB ... refill waste: 55520B ... refills: 50 waste  0.0%
desired_size: 3470KB ... refill waste: 55520B ... refills: 51 waste  0.0%
GC(33) TLAB totals: thrds: 1  refills: 51 max: 51 slow allocs: 0 ...
```

`desired_size` is how large the JVM wants this thread's buffer to be, here 3,470 KB. `refills` counts how many buffers the thread has used up since the last collection, and it stops at 51. A buffer of that size holds about 148,000 scans, so one allocation in 148,000 has to leave the short path. The JVM aims for about fifty refills per collection and adjusts the size for each thread as it learns how much the thread allocates. A busy thread gets large buffers, a quiet one small ones.

`slow allocs` counts the objects that didn't fit and went straight into shared eden. That is the box on the right in the figure. When an object is too large for the rest of the buffer, but the rest is worth keeping (more than `refill waste`), the JVM puts the object outside and keeps the buffer. `waste` is the share of memory lost in buffers that were given up before they were full. Zero is what you hope to see for both. If `slow allocs` is high, look for large arrays. In practice you'll rarely need this log. It's here because it shows that the machinery looks after itself, and there is usually nothing to tune.

## What the Short Path Leaves Out

So the pointer costs a few nanoseconds. There are three costs it doesn't show.

The first is clearing. Java promises that every field of a new object starts as zero or `null`, so somebody has to write those zeros, unless the compiler can see that they'd be overwritten at once. The work grows with the bytes and not with the number of objects. For a scan you will never notice it. For a buffer of a few megabytes, clearing can be most of the price.

The second is the cache. Eden is usually far larger than the CPU's caches, and the pointer always moves on to the part that hasn't been touched for the longest time. How much this matters is disputed. Kirk Pepperdine argued in 2023 that an allocation nearly always misses the cache, and that "it is the frequency of an allocation that often matters much more than the size of the allocation." Shipilëv counts something else, the instructions on the short path, and there are few of those. HotSpot also tries to help by prefetching the memory ahead of the pointer, which Pepperdine's estimate leaves out. We haven't measured who is closer to the truth on a current machine, so take it as two views of the same operation. On either view, an object you don't create costs nothing.

The third is that every byte brings the next collection closer. This is the cost we'll be able to see in all of our measurements. When eden is full, the program stops and the collector runs. If you allocate half as much, eden takes twice as long to fill, and there are half as many collections. That leads to a number you can read from any service without a profiler.

## Reading the Allocation Rate from a Log

The **allocation rate** is how many bytes of new objects a program creates per second. You need two lines of the garbage collection log to find it. These come from the run behind the table in Chapter 1, with date, level, and part of the text removed:

```
[12.395s] GC(23) Pause Young ... 356M->196M(512M) 3.406ms
[13.695s] GC(25) Pause Young ... 357M->196M(512M) 3.420ms
```

Read `356M->196M(512M)` as "before, after, and total." The heap held 356 MB when this collection began, 196 MB when it ended, and it is 512 MB large. The time in brackets at the start is seconds since the JVM started, and the one at the end is how long the program stood still. Chapter 5 reads the rest of this line. Number 24 is missing because it was a piece of work beside the running program, and it freed nothing.

Now go from the end of the first line to the beginning of the second. After collection 23 the heap held 196 MB. Just before collection 25 it held 357. Nothing was freed in between, so the program must have added those 161 MB. It took 1.300 seconds.

```
(357 MB - 196 MB) / (13.695 s - 12.395 s) = 124 MB/s
```

Over the whole thirty seconds the average is 126 MB/s, the number in our table. Two lines are enough for a first estimate. For anything you want to compare later, take a longer stretch under steady load, and leave out the first minutes after a start.

Is 126 MB/s a lot? For the JVM it isn't. Our little loop above allocated gigabytes per second. But the rate alone can't answer the question any more than "144 MB" could in the last chapter. We need to divide it by something we understand.

## Bytes per Request

A thousand requests a second share those 126 MB, which makes about 130 KB for each on average. That average is misleading, because the three kinds of requests have little in common. It's better to measure them one at a time.

The JDK keeps a counter of allocated bytes for every thread. Read it, do the work, and read it again:

```java
// BytesPerRequest.java
private static long bytesEach(int times, Request request)
        throws IOException {
    long before = THREADS.getCurrentThreadAllocatedBytes();
    for (int n = 0; n < times; n++) {
        lastAnswer = request.answer(n);
    }
    return (THREADS.getCurrentThreadAllocatedBytes() - before) / times;
}
```

`THREADS` is the `ThreadMXBean` from `com.sun.management`, which adds this method to the standard interface. For Waybill 1.0 we get:

```
release 1.0, bytes per request
page: find the parcel                 212
page: estimate the arrival         62,280
page: render the answer             5,029
page, all of it                    67,410
scan                                1,923
manifest                        4,856,008
```

There are two surprises in here. A tracking page creates 67,410 bytes of objects, and 92% of them come from the estimate, which computes two numbers. Rendering the page, with all its strings, is a small part. We'll look at the code of that estimate in Chapter 11.

The second surprise appears when we multiply by the load:

| Request | Per second | Bytes each | MB/s |
|---|---|---|---|
| tracking page | 800 | 67,410 | 51.4 |
| scan | 190 | 1,923 | 0.3 |
| manifest | 10 | 4,856,008 | 46.3 |
| **Sum** | 1,000 | | **98** |

Ten manifests per second create almost as much garbage as 800 tracking pages. One request in a hundred is responsible for 47% of the bytes in this calculation. If you had looked for the busiest endpoint and optimized that, you could have removed every last allocation from it and still kept nearly half. **A rare request can set the allocation rate of a whole service.** So ask for bytes per request and requests per second, and trust neither without the other.

The sum is 98 MB/s and the log says 126. The program calls the service directly, so the work of the HTTP server is missing, and so is the background job that compresses a manifest every five seconds. The log also counts a little too much, because G1 rounds the space for a very large array up to whole blocks of the heap (Chapter 5). We didn't divide the remaining 28 MB/s any further. A gap like this is normal. What matters is that the two ways of measuring are of the same size, and that you can say what the calculation leaves out.

## How Long an Object Lives

One more thing decides what an allocation costs, and it can't be seen at the moment of `new`. It's how long the object will live.

Nearly everything a tracking page creates is finished when the page has been sent. We'll call this **churn**: allocating objects that die soon. The scans from `POST /scans` are different. They go into the index and stay until the parcel is delivered or longer. A second of tracking pages leaves 51 MB of objects of which nothing is needed a moment later. A second of scans allocates a third of a megabyte, and part of that will be around for days. Which one is more expensive for the garbage collector? You might be tempted to say the 51 MB. The next chapter will show that for the collector itself, it's often the other way around.

There is an old habit that comes from confusing the two. If allocation costs something, the thinking goes, let's keep used objects in a pool and hand them out again. For small objects with a short life this usually makes things worse. The pool turns objects that would have died at once into objects that live forever, and it needs synchronization that `new` doesn't. Ron Pressler of Oracle's Java team put it this way on Hacker News in September 2026: "Don't try to help the GC by pooling objects. Mutating old objects can be expensive, while allocating new ones is cheap (at least for objects that don't do some exceptionally expensive initialisation)." Large buffers are the exception to consider, because of the clearing. Otherwise there's a better way to get rid of an allocation, which is to notice that you don't need the object. Sometimes the JIT compiler notices it for you, and Chapter 6 shows when.

So `new` is cheap, and the bill arrives when eden is full. At that point 356 MB of objects are in the heap, 160 MB of them are garbage, and nothing about an object says which kind it is. No one has called `free`, and no counter was kept. How does the JVM find out what is still in use?
