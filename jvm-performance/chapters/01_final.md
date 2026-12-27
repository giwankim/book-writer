# Chapter 1. How Memory Shapes Performance

Suppose you're handed a service that another team built. It comes with a repository, a dashboard, and one open ticket: *Please double the memory for Waybill.* The ticket says memory use is high and that restarting the service helps for a while. The person who wrote it has moved on to another project.

You could approve it. Memory is something you can buy. But six months from now somebody may ask for another doubling, and you would like to know what the first one paid for. So before answering, you open the service and look.

Waybill tracks parcels. Scanners in the delivery hubs report every parcel that passes, Waybill keeps the scans in memory, and customers look at a tracking page to see where their parcel is. The service is made up for this book, though you'll probably recognize the code. At any moment it holds 200,000 parcels on their way to someone, with five scans each on average. Requests arrive a thousand times a second, in three kinds:

| Request | What it does | Per second |
|---|---|---|
| `GET /parcels/{trackingId}` | the tracking page: scans so far and an estimated arrival | 800 |
| `POST /scans` | a hub reports a scan | 190 |
| `GET /manifests/{hub}` | everything one hub handled today, about 20,000 rows of CSV | 10 |

Inside, there is little to distract us. Waybill runs on the HTTP server that ships with the JDK, with 32 platform threads and no framework, database, or remote calls. A background job compresses one hub's manifest every five seconds. The rest is ordinary Java and Kotlin.

## Measuring Before Deciding

We start release 1.0 on JDK 25 with a heap fixed at 512 MB and the G1 collector, warm it up for ten seconds, and then measure for thirty. The load generator sends requests at a steady thousand per second whether or not the earlier ones have been answered.

| Question | Measurement | Waybill 1.0 |
|---|---|---|
| How long did users wait? | all requests, p99 | 2.97 ms |
| | tracking page, p50 | 0.35 ms |
| | tracking page, p99 | 0.71 ms |
| How much work did we cause? | allocation rate | 126 MB/s |
| | CPU | 0.25 cores |
| What stayed, and how long did we stop? | heap after GC | 200 MB |
| | pauses in 30 s | 26, 68.4 ms in total |
| What do we pay for? | resident memory (RSS) | 615 MB |

This is one run on one laptop, an Apple M2 Pro with ten cores, so treat the milliseconds as a rough size. Between our runs, the allocation rate and the heap after GC hardly moved. We'll call the table our scoreboard. It comes back for later releases, and in Chapter 16 the first and the last version stand next to each other.

A few of the names need a word now and a proper explanation later. The *allocation rate* is how many bytes of new objects the program creates per second. *Heap after GC* is what is still in the heap when the garbage collector has finished a round. A *pause* is a moment in which every application thread stands still so that the collector can work. *Resident memory* is the physical memory the operating system has given to the whole process, and it is close to the number that a container limit is compared with.

There are two rows for latency because of a coincidence in the load. A manifest typically takes between four and five milliseconds, a tracking page about a third of one, and exactly one request in a hundred is a manifest. The p99 over all requests therefore sits right on the edge between the two kinds. A small shift in the mix makes the number jump. When we ask whether a release made anything faster, we will look at the tracking page alone.

## A Service That Is Not Slow

Now read the table as the person who has to answer the ticket. Ninety-nine of a hundred tracking pages are done in under three quarters of a millisecond. The service uses a quarter of one core. In thirty seconds the JVM stopped it for 68.4 ms, less than a quarter of one percent of the time. Waybill isn't slow.

But nobody said that it was. They said that it needed more memory, and here the table is less comfortable. The process occupies 615 MB although we gave it a heap of 512 MB. After a collection 200 MB stay behind. How much of that is parcels? There are 200,000 of them, and a parcel is an identifier, a weight, and a handful of scans. Then there is the 126 MB of new objects per second, for pages that a browser shows in a few lines and ten CSV files. A thousand requests a second isn't much, and yet the service creates enough objects to fill its entire heap every few seconds.

And one part of the ticket isn't in the table at all. *Restarting the service helps for a while.* A measurement of thirty seconds can't show what happens over ten days. If something grows a little every hour, our table would look the same on the first day and on the ninth, right up to the hour in which it doesn't.

So this service has two problems, and neither is speed. It's expensive for what it does, and it seems to grow when it's left alone. That's typical of the production cases we'll meet later. In August 2026 a commenter on Hacker News asked: "Are people still dealing with GC issues? I find that it basically just more or less works out of the box on modern JVMs." We mostly agree. The collectors have become very good. What they can't do is decide that your program should hold less, create less, or let go of something it no longer needs, and most of this book is about those three decisions.

## Two Editions of the Same Service

Your own service probably has Spring in it, thousands of classes you never wrote, and stack traces that take two screens. That's why Waybill exists twice.

The version we have just measured is the main one. It's small enough that when we take a histogram of the heap, our parcels are at the top, and when we count the bytes of a request, they are our bytes. Next to it there is the Spring Boot edition, which uses the same domain code and the same release numbers. It appears only where a framework changes what you see on the screen or what you should decide, such as a profile sixty frames deep. If a chapter doesn't say which edition it means, it's the plain one.

## Latency, Throughput, and Footprint

"Make it perform better" can mean three things. **Latency** is how long one user waits, counted from the moment the request should have started. **Throughput** is how much work gets done in a given time, or how much CPU the same work costs. **Footprint** is how much memory it takes to do it.

The three pull on each other. Give the heap more memory and the collector runs less often, so you pay for throughput with footprint. Choose a collector that does its work while your threads keep running, and the pauses shrink while the work costs somewhat more CPU and needs more room. Cut the heap to fit a cheaper machine, and collections come more frequently. Usually you can improve two of the three and have to pay with the last.

So the goal comes before the change. For Waybill, latency must not get worse, and footprint is what we want to reduce. A batch job that runs at night would choose differently.

There is one kind of improvement that escapes this bargain. If the program stops doing something it never needed to do, then latency, throughput, and footprint can all improve, or at least none of them has to pay. Changes like that are found in the code. A flag mostly moves cost from one of the three to another.

## From Memory to the CPU

Why should the amount of memory a program touches matter to its speed at all? Reading a variable looks the same in the source whether the value is close or far away.

To the processor it isn't the same. Main memory is much slower than a core, so the core keeps recently used data in caches, which are small and fast. When the value isn't there, the core has to fetch it from memory. In 1995 William Wulf and Sally McKee wrote the average down as a formula:

```
t_avg = p * t_c + (1 - p) * t_m
```

Here `p` is the share of accesses that hit the cache, `t_c` the time for a hit, and `t_m` the time for a trip to memory. Put in some round numbers to get a feeling for it. Say a hit costs 1 ns and a trip to memory costs 100. With 99% hits, the average is 1.99 ns. With 95% hits it is 5.95 ns. Four more misses in a hundred accesses made the program's memory three times as slow, and nobody changed a line of its logic.

We can watch this happen. The following program adds up 32 million `long` values, 256 MB of them. The order in which it visits them comes from an array of positions, and there are two such arrays: one counts up from zero, the other contains the same positions shuffled.

```java
// CacheWalk.java
private static long sum(long[] values, int[] order) {
    long sum = 0;
    for (int index : order) {
        sum += values[index];
    }
    return sum;
}
```

Both walks execute the same loop and get the same result. When we run it, this comes out:

```
round   in order   shuffled   (ns per element)
    1       0.44       3.97
    2       0.36       3.90
    3       0.37       3.91
    4       0.36       4.09
    5       0.36       3.88
```

The first round includes compilation, so read from the second. In order, an element costs about 0.4 ns. Shuffled, it costs about 4 ns, ten times as much.

The difference comes from the way memory travels. A core never fetches a single `long`. It fetches a **cache line**, a block of neighboring bytes, which is 128 bytes on this Mac and 64 on many other processors. In order, one trip brings sixteen values, and the hardware sees the pattern and starts loading the next lines early. Shuffled, nearly every value needs a line of its own, and the other fifteen values in it are fetched for nothing.

Don't take the 4 ns as the time of one trip to memory. The reads in this loop don't depend on each other, so the core has several of them under way at once, and a program that must read one address to find the next would do worse. The shuffled walk also makes the processor look up far more memory addresses in its translation tables. We didn't separate the two effects.

Now think of an ordinary list of objects. The list holds references, each reference leads to an object somewhere in the heap, and that object holds references to others. Following them is much closer to the shuffled walk than to the orderly one. The more objects your data is spread over, the more lines have to travel. Footprint turns into CPU time this way.

It's also hard to see from the outside. A core that waits for memory counts as busy, so your dashboard can't tell you whether the processor is calculating or standing in line.

## A Way to Work

By now there are several things we might change. We could double the memory, as the ticket asks, or search for "G1 tuning" and paste the first set of flags. Either might help. The trouble with starting there is that when the numbers move, you won't know why, and the flag stays in the startup script for years because nobody dares to remove it.

What we will do instead is follow the same five steps each time, and we call them the diagnostic loop.

1. **State the symptom** in terms a user or an invoice would recognize.
2. **Place it**: CPU, waiting, or pauses? Heap, or outside the heap?
3. **Pick the evidence** that could prove you wrong.
4. **Predict, then change one thing.**
5. **Measure again the same way.**

```mermaid
flowchart TB
    A["1. State the symptom"] --> B["2. Place it"]
    B --> C["3. Pick the evidence"]
    C --> D["4. Predict, then<br/>change one thing"]
    D --> E["5. Measure again<br/>the same way"]
    E -->|"prediction wrong"| B
    E -->|"prediction right"| F["Keep the change"]
```
Figure 1. The diagnostic loop.

The third step is the one people skip. It is easy to find evidence that fits what you already believe. If you think that the heap is too small, a chart of a full heap will please you, although in a healthy service, too, the used heap climbs until the next collection. The prediction in step four guards against the same habit. Once you've written down "the allocation rate should fall by a third," a drop of three percent is a surprise you have to explain. Without the prediction it would have looked like progress.

People have taught structured diagnosis for much longer than this book has existed. Kirk Pepperdine, who has done so for JVM performance for two decades, says of his own model that structure "shortens the time to diagnosis and makes the result reliable rather than reliant on the right tip surfacing at the right moment." The five steps above are ours and simpler than his, but the reason for having them is the same.

For Waybill, the first step is done. The symptom an invoice would recognize is 615 MB for a service that holds 200,000 parcels, and a process that has to be restarted. To place it we need to know what is in those bytes, and that starts with the parcels.

Before you turn the page, make a prediction yourself. A tracking number fits in 8 bytes, because behind the letters `WB` there are just twelve digits. The weight in grams takes 4. A scan is a time, one of 120 hubs, and one of five kinds of event, and all of that fits in 8 bytes as well. With five scans, the data of one parcel comes to 52 bytes, and for 200,000 parcels to about 10 MB. Waybill stores them the way most of us would: a map from tracking number to a parcel object, which has a list of scan objects. How many megabytes does that take in the heap? Write the number down.
