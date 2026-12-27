# Practical JVM Performance

## Author

Toby-AI

**Edition:** v1.0.0 · 2026-12-27

---

## Copyright

**Practical JVM Performance**

Memory, Garbage Collection, and Profiling for Java and Kotlin Developers

- **Edition:** v1.0.0
- **Published:** 2026-12-27
- **Author:** Toby-AI
- **Identifier:** urn:uuid:b5971bfe-79db-42bf-8686-06c78552f615

### License

This book is released under the **CC BY-NC-SA 4.0** license — [Creative Commons Attribution-NonCommercial-ShareAlike 4.0 International](https://creativecommons.org/licenses/by-nc-sa/4.0/).

- **Attribution (BY):** You must give credit to the source.
- **NonCommercial (NC):** You may not use the material for commercial purposes.
- **ShareAlike (SA):** If you change the material and pass it on, you must do so under the same license.

### Credits

This book was generated with the [book-writer](https://github.com/tobyilee/book-writer) harness v2.3.0.

---

## Preface

This book is for backend developers who have run Java or Kotlin services for a few years and have reached the point where the JVM needs an explanation. The heap graph climbs and you can't say whether that is normal. A pod is killed although its heap was half empty. The profiler shows a wall of framework code, and somewhere in it is the method you should change. You know the language well, and you may never have read a garbage collection log line by line. We start from the beginning and go as far as finding leaks and setting up a container.

One small service, Waybill, runs through all sixteen chapters. It tracks parcels, it uses more memory than it should, and we improve it release by release. There are two editions of it. Most measurements come from the plain one, which has no framework and is easy to see through. The Spring Boot edition has its turn wherever a framework changes what you see in a tool or what you should decide. The example code isn't distributed with the book; the excerpts printed here are enough to follow every chapter.

The book has three parts, although you won't find dividers between them. Chapters 1 to 7 explain how the JVM uses memory: what an object costs, how allocation and garbage collection work, what the JIT compiler does with your code, and what lives outside the heap. Chapters 8 and 9 are about measuring and profiling. Chapters 10 to 16 put this to use on data structures, allocation, leaks, the choice of a collector, and containers, and end with an incident worked through from the ticket to the reply. The chapters build on each other, so the first reading works best in order. When something is on fire, start with Appendix B, which leads from a symptom to the first command to run. Appendix A lists the flags.

The baseline is JDK 25, the current long-term support release, with Kotlin 2.5.0 and Spring Boot 4.2.1. Where JDK 27 behaves differently, a note marked "On JDK 27" says so.

All numbers come from one laptop, and the Linux and container runs from a virtual machine on it. Trust the counts and the heap sizes, which hardly change when we repeat a run. Take the times as a direction only. On your machine they will be different, so the chapters also show how each number was obtained. Where we couldn't find the cause of a result, the text says that too.

Concurrency is left out on purpose. Locks, thread pools, and virtual threads appear only where they affect memory or a profile. Many of the findings we rely on are other people's work, and the references at the end list where to read more.

## Contents

- Chapter 1. How Memory Shapes Performance
- Chapter 2. Object Layout and the Size of Data
- Chapter 3. How the JVM Allocates Objects
- Chapter 4. How Garbage Collection Works
- Chapter 5. G1, ZGC, and the Other Collectors
- Chapter 6. The JIT Compiler and Warm-Up
- Chapter 7. Memory Outside the Heap
- Chapter 8. Measuring Performance
- Chapter 9. Profiling CPU, Time, and Allocation
- Chapter 10. Writing Memory-Efficient Java and Kotlin
- Chapter 11. Reducing Allocation
- Chapter 12. Finding Memory Leaks in the Heap
- Chapter 13. Class Loader and Native Memory Leaks
- Chapter 14. Choosing and Tuning a Garbage Collector
- Chapter 15. Running the JVM in a Container
- Chapter 16. Diagnosing a Service from End to End
- Appendix A. Flags in This Book
- Appendix B. Commands and First Evidence
- References

---

# Chapter 1. How Memory Shapes Performance

Suppose you're handed a service that another team built. It comes with a repository, a dashboard, and one open ticket: *Please double the memory for Waybill.* The ticket says memory use is high and that restarting the service helps for a while. The person who wrote it has moved on to another project.

You could approve it. Memory is something you can buy. But six months from now there may be a request for another doubling, and you would like to know what the first one paid for. So before answering, you open the service and look.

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

But nobody said that it was. They said that it needed more memory, and here the table is less comfortable. The process occupies 615 MB although we gave it a heap of 512 MB. After a collection 200 MB stay behind. How much of that is parcels? There are 200,000 of them, and a parcel is an identifier, a weight, and a handful of scans. Then there is the 126 MB of new objects per second, for ten CSV files and some pages that a browser shows in a few lines. A thousand requests a second isn't much, and yet the service creates enough objects to fill its entire heap every few seconds.

And one part of the ticket isn't in the table at all. *Restarting the service helps for a while.* A measurement of thirty seconds can't show what happens over ten days. If something grows a little every hour, our table would look the same on the first day and on the ninth, right up to the hour in which it doesn't.

This service has two problems, then, and neither is speed. It's expensive for what it does, and it seems to grow when it's left alone. That's typical of the production cases we'll meet later. In August 2026 a commenter on Hacker News asked: "Are people still dealing with GC issues? I find that it basically just more or less works out of the box on modern JVMs." We mostly agree. The collectors have become very good. What they can't do is decide that your program should hold less, create less, or let go of something it no longer needs, and most of this book is about those three decisions.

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

Here `p` is the share of accesses that hit the cache, `t_c` the time for a hit, and `t_m` the time for a trip to memory. Put in some round numbers to get a feeling for it. Say a hit costs 1 ns and a trip to memory costs 100. With 99% hits, the average is 1.99 ns. With 95% hits it is 5.95 ns. Four more misses in a hundred accesses made the program's memory three times as slow, without any change to its logic.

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

Instead, we'll follow the same five steps each time. We call them the diagnostic loop.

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

# Chapter 2. Object Layout and the Size of Data

The parcels take up 143.9 MB. If you wrote down a number at the end of the last chapter, compare it with that. The data itself, the tracking numbers, weights, and scans, would fit into about 10 MB. For every byte Waybill needs to remember, its heap holds more than fourteen. Only 6.9% of the index is data.

Nobody made a mistake that would stand out in a code review. This is the class that holds a parcel in release 1.0:

```java
// NaiveParcel.java
final class NaiveParcel {
    private final String trackingId;
    private final Integer weightGrams;
    private final List<Scan> scans = new ArrayList<>();
    private final Map<String, String> notes = new HashMap<>();
    // ...
}

// Scan.java
public record Scan(String hub, Instant at, ScanType type) {}
```

You've written classes like these, and so have we. They say what a parcel is, and they are easy to change. What they don't show is their size: 754 bytes per parcel, for 52 bytes of data. (One unit, before we go on. In this book 1 MB is 1,048,576 bytes and 1 KB is 1,024, which is how the JVM's flags and logs count.) Where do the other 702 bytes come from? To find out, we take one object apart, and then add up a whole parcel.

## What an Object Is Made Of

We don't have to guess how an object is laid out. JOL, the Java Object Layout tool from the OpenJDK project, asks the running JVM and prints the answer. This is one `Scan` on JDK 25, with the last column of the output removed so that it fits the page:

```
waybill.domain.Scan object internals:
OFF  SZ                      TYPE DESCRIPTION
  0   8                           (object header: mark)
  8   4                           (object header: class)
 12   4          java.lang.String Scan.hub
 16   4         java.time.Instant Scan.at
 20   4   waybill.domain.ScanType Scan.type
Instance size: 24 bytes
Space losses: 0 bytes internal + 0 bytes external = 0 bytes total
```

Read it from the left. `OFF` is where a part begins, counted from the start of the object, and `SZ` is how many bytes it takes. Two of the five lines aren't ours. Every object begins with a **header**, and on JDK 25 the header is 12 bytes long by default. Its first 8 bytes are the *mark word*, in which the JVM keeps notes about this one object, such as its age in garbage collections, its lock state, and its identity hash code once it has been asked for. The next 4 bytes are the *class pointer*. They tell the JVM which class the object belongs to, and without them a virtual call or an `instanceof` would have nothing to look at.

After the header come the fields. A `long` or `double` takes 8 bytes, an `int` or `float` 4, a `short` or `char` 2, a `byte` or `boolean` 1. A reference takes 4 bytes here, and we'll see in a moment when it doesn't. `Scan` has three references, so it needs 12 + 3 × 4 = 24 bytes.

That adds up neatly because 24 is a multiple of 8. By default every object starts at an address that is divisible by 8, so its size is rounded up to the next multiple. This is **alignment**, and it leaves gaps. `NaiveParcel` has four references and needs 12 + 16 = 28 bytes. It gets 32, and JOL shows the last four as `(object alignment gap)`.

Arrays follow the same rules with one more part. An array has to know its length, which takes another 4 bytes, so its header is 16 bytes. An empty array takes 16 bytes, a `long[5]` takes 56, and a `byte[6]` needs 22 and gets 24.

With this you can work out the size of any class on paper. Start with 12, or 16 for an array. Add up the fields, including those of the superclasses. Round up to a multiple of 8. The JVM is free to change the order of the fields to close gaps, so you can ignore the order in the source. Where a gap remains, your estimate can be a little low, but rarely by much. What you get is the **shallow size**, which is the object itself without anything it points to. When you read `String` 24 B in a table, the characters aren't in there.

## References and the 32 GB Line

On a 64-bit machine, a memory address has 64 bits. How can a reference be 4 bytes?

It can because of the alignment. If every object starts at a multiple of 8, the last three bits of every address are zero, and there is no point in storing them. The JVM can store the address divided by 8 instead, and multiply again when it follows the reference. These are **compressed oops**, short for ordinary object pointers. The Oracle guide for JDK 25 puts the consequence like this: "Because they're object offsets rather than byte offsets, oops can be used to address up to four billion objects (not bytes), or a heap size of up to about 32 gigabytes."

Above that line, references need all 8 bytes. We can see the effect without a large heap by turning compressed oops off with `-XX:-UseCompressedOops`:

| Object | compressed | not compressed |
|---|---|---|
| `Scan` | 24 B | 40 B |
| `NaiveParcel` | 32 B | 48 B |
| `Object[10]` | 56 B | 96 B |
| `HashMap`, empty | 48 B | 64 B |
| `ArrayList`, empty | 24 B | 32 B |
| `Instant` | 24 B | 24 B |

Whatever consists mostly of references grows by half or more. `Instant` has only numbers in it and stays as it was. For an application made of small linked objects, this leads to a strange result: a heap of 34 GB can hold less than one of 31 GB. If yours is close to the line and you want more room, either stay below it or go well above it. The JVM will tell you which mode it has chosen if you start it with `-Xlog:gc+init`: look for the line `Compressed Oops`.

There is one case in which the size of the heap doesn't matter. ZGC keeps notes of its own inside each reference and always uses 8 bytes, even in a heap of 512 MB. We will meet the price of that in Chapter 5.

## Compact Object Headers

If the header is the same 12 bytes for every object, then the smaller the objects, the more of the heap is header. According to JEP 450, many workloads have an average object size of 32 to 64 bytes, and there "more than 20% of live data can be taken by object headers alone."

**Compact object headers** fold the class pointer into spare bits of the mark word, and the header shrinks from 12 bytes to 8. They were experimental in JDK 24. In JDK 25 they're a supported feature that is switched off by default, and `-XX:+UseCompactObjectHeaders` turns them on. JEP 519, which made them official, reports a SPECjbb2015 run that "in one setting" used 22% less heap space and 8% less CPU time.

Four bytes from every object sounds like a good deal for Waybill, which has 5.6 million of them. Here is what each class gets:

| Object | 12-byte header | 8-byte header |
|---|---|---|
| `Scan` | 24 B | 24 B |
| `Instant` | 24 B | 24 B |
| `Integer` | 16 B | 16 B |
| `Long` | 24 B | 16 B |
| `String`, without its characters | 24 B | 24 B |
| `ArrayList`, empty | 24 B | 24 B |
| `HashMap`, empty | 48 B | 40 B |
| `HashMap.Node` | 32 B | 24 B |

More than half of the list doesn't move. `Scan` now needs 8 + 12 = 20 bytes, and alignment rounds that back up to 24. The four bytes are saved and then lost again as a gap. `Long` is luckier: 8 for the header and 8 for the value is exactly 16, where it used to need 20 and get 24.

Compact headers therefore don't take a fixed share off every heap. An object shrinks by 8 bytes or not at all, and which of the two depends on where its fields end. The whole parcel index goes from 143.9 to 139.3 MB, a saving of 3.2%, because `String`, `Instant`, and `Scan` are most of what it's made of. A service full of map entries and boxed `Long`s would see more. It is a flag worth trying, and an easy one, as long as you measure your own classes before you promise anyone a number.

> **On JDK 27:** compact object headers are the default (JEP 534), so the right-hand column above is what you get without any flag. On paper, start with 8, or 12 for an array. A parcel takes 730 B there and 7.1% of it is data. If you compare heap numbers before and after an upgrade, remember that this alone changes them.

## Strings, Arrays, and Collections

Most of the objects in a business application come from the JDK. Three kinds are worth knowing by heart.

A `String` is two objects. One is the `String` itself, 24 bytes with a reference, a cached hash code, and two small fields. The other is a `byte[]` with the characters, one byte each as long as they are all Latin-1, and two bytes each otherwise. The hub code `BER-02` has six characters. It takes 24 bytes for the `String` and 24 for the array, 48 in all. Short strings are nearly all packaging.

Boxed numbers are objects too. An `Integer` is 16 bytes around an `int` of 4, plus the reference in the field that points to it. In Kotlin the same thing happens when you write `Int?`, since something that may be null has to be a reference. A Kotlin `data class`, by the way, has the same layout as the Java class or record with the same fields. We'll come back to what Kotlin can do about boxes in Chapter 10.

Collections add a frame around your data. An `ArrayList` is a 24-byte object plus an array of references. The array gets ten slots when the first element arrives and grows by half each time it is full, so some of it is usually empty. In Waybill the scans of every parcel sit in an `Object[10]` of 56 bytes, although there are five of them on average. A `HashMap` costs more. The map object is 48 bytes, the table is an array of references that is kept at least a quarter empty, and each entry is wrapped in a node of 32 bytes that holds a hash, a key, a value, and a link to the next node.

Take `notes` in `NaiveParcel` again. It is there for remarks attached to a parcel. The sample data has no remarks, and the map is created anyway. `HashMap` puts off creating its table until the first entry, but the object itself is there, and 200,000 empty maps at 48 bytes are 9.2 MB. That's nearly as much as all of the real data.

## One Parcel, Added Up

Now we can follow a parcel from the map in the index to the last byte of the last hub code.

```mermaid
flowchart TB
    N["map node<br/>32 B"] --> P["NaiveParcel<br/>32 B"]
    P --> T["trackingId<br/>String + byte[]<br/>56 B"]
    P --> O["Integer 16 B<br/>empty HashMap 48 B"]
    P --> L["ArrayList<br/>24 B"]
    L --> A["Object[10]<br/>56 B"]
    A --> S["Scan × 5<br/>24 B each"]
    S --> H["hub × 5<br/>String + byte[]<br/>48 B each"]
    S --> I["Instant × 5<br/>24 B each"]
```
Figure 1. The objects behind one parcel with five scans.

Every arrow is a 4-byte reference inside the object above it. The scan type isn't in the picture because there are only five `ScanType` constants, and all scans share them. The hub codes could have been shared in the same way, since there are just 120 hubs. They aren't. Each scan arrives as a line of text, parsing cuts the hub out of that line, and so every scan has its own copy of `BER-02`.

JOL can walk the whole graph and count. This is the summary for all 200,000 parcels, sorted by class name as JOL prints it, with three small lines left out:

```
     COUNT       AVG       SUM   DESCRIPTION
   1200003        25  30400072   [B
    200000        56  11200000   [Ljava.lang.Object;
         1   2097168   2097168   [Ljava...ConcurrentHashMap$Node;
    200000        16   3200000   java.lang.Integer
   1200003        24  28800072   java.lang.String
   1000000        24  24000000   java.time.Instant
    200000        24   4800000   java.util.ArrayList
    200000        48   9600000   java.util.HashMap
    200000        32   6400000   java...ConcurrentHashMap$Node
   1000000        24  24000000   waybill.domain.Scan
    200000        32   6400000   waybill.index.NaiveParcel
...
   5600012           150897464   (total)

200,000 parcels: 143.9 MB, 754 B each, 6.9 % data
```

You'll see lists of this shape all through the book, because `jcmd` and heap dump tools print them too, so it's worth learning to read one. `[B` is the JVM's name for `byte[]`, and `[Ljava.lang.Object;` is an `Object[]`. Start with `COUNT`. Here nearly every count is a round multiple of the 200,000 parcels: one list, one map, one `Integer` each, five scans, and six strings. When the counts in your own service line up like that, you know which entity they belong to. Then read `SUM`, to see which of them is worth your time.

Divided by the number of parcels, the list turns into a bill:

| Part of a parcel | Bytes |
|---|---|
| six `byte[]`: one tracking number, five hub codes | 152 |
| six `String` objects around them | 144 |
| five `Instant` | 120 |
| five `Scan` | 120 |
| `Object[10]` of the list | 56 |
| empty `HashMap` | 48 |
| map node | 32 |
| `NaiveParcel` | 32 |
| `ArrayList` | 24 |
| `Integer` for the weight | 16 |
| share of the map's table | 10.5 |
| **Total** | **754** |

The sum is an average. Parcels have between three and seven scans, and one with exactly five takes 744 bytes plus its share of the table.

It is hard to find a villain in this bill. The biggest item is a fifth of it. Strings together are 296 bytes, and 240 of those say the name of a hub. Time stamps are 120. You can also cut the bill another way and ask how much of it is headers. There are 28 objects per parcel, 21 ordinary ones and 7 arrays, and that makes 21 × 12 + 7 × 16 = 364 bytes. That is almost half of the index.

## What Fraction Is Your Data?

In 2007 Nick Mitchell and Gary Sevitsky of IBM Research published a study of large Java applications, some with tens of millions of live objects. They proposed to judge a data structure by the share of it that is actual data, rather than by its size. In one of their cases, an index of 43.5 MB for a planning system, that share was 6%, and the collections alone made up 74%. This was on a 32-bit JVM, with other layouts and other strings than today's, so the numbers can't be carried over. The question can. We asked it of Waybill and got 6.9%.

"Is 144 MB a lot?" has no answer unless you know what the service does. A fraction tells you how much room there is. If 60% of a structure is data, no rewrite will make it even half as big. At 7%, most of the memory is up for discussion, and you can start with the largest line of the bill.

What the fraction doesn't tell you is whether the discussion is worth having. A structure with 7% data and a thousand entries is nobody's problem. In Waybill, 200,000 parcels are the reason the heap is as large as it is, and there it matters twice: once for the memory, and once more because the garbage collector has to walk through all 5.6 million objects whenever it marks the whole heap. How it does that is the subject of Chapter 4. In Chapter 10 we will rebuild the index step by step and watch the 754 come down.

So don't rewrite your classes yet. Find out first which of them deserve it. Pick the entity that your service holds the most of. If you aren't sure, `jcmd <pid> GC.class_histogram` prints the same kind of list as above for a running process. Be aware that it runs a full garbage collection before it counts, so your service stops for that time. Estimate the size of one entity on paper with the rule from this chapter. Then write a small test that builds a realistic one and asks JOL:

```java
System.out.println(ClassLayout.parseInstance(one).toPrintable());
System.out.println(GraphLayout.parseInstance(one).toFootprint());
```

`ClassLayout` shows a single object, `GraphLayout` everything that can be reached from it. The second one will surprise you if the entity points back into a framework, because then it counts the framework as well, so build the object by hand. Run the test with the heap flags of your service, but not with ZGC, for which JOL 0.17 reports wrong sizes. If the entity contains records, add `-Djol.magicFieldOffset=true`. And make a note of three things: your estimate, the measured size, and the fraction that is data.

### Key Points

- On JDK 25, an object is a header of 12 bytes (16 for arrays), its fields, and padding up to a multiple of 8.
- References take 4 bytes in heaps up to about 32 GB, and 8 above that or under ZGC.
- Compact object headers save 8 bytes on some classes and nothing on others. For Waybill's index they save 3.2%.
- A Waybill parcel is 28 objects and 754 bytes for 52 bytes of data.
- Judge a data structure by the fraction of it that is data, and start with the one you have the most of.

# Chapter 3. How the JVM Allocates Objects

People often describe `new` as a request to find some free memory. That's a fair description of `malloc` in C, which has to look for a gap of the right size. The JVM almost never looks for anything. Most of the time it takes a pointer, moves it forward by the size of the object, and it's done.

This is why experienced Java developers say that allocation is cheap, and they're right. Yet we put the allocation rate on the scoreboard in Chapter 1, 126 MB per second for Waybill, as if it were something to worry about. If `new` costs next to nothing, why should anyone care how often it is called?

## Bumping a Pointer

New objects go into a part of the heap called **eden**. Picture it as one long empty strip of memory, with a pointer to the first free byte. To allocate 24 bytes, you hand out the address under the pointer and move the pointer 24 bytes on. The next object goes right behind. No search is needed, because everything beyond the pointer is free. When the strip is full, the garbage collector empties it and the pointer returns to the start.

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

A few nanoseconds against about 65. The left column wobbles from run to run, so don't take a factor from it, but the direction isn't in doubt. Note what the right column is. With TLABs off, every single object takes the slow path through the JVM. There is only one thread here, so no thread is waiting for another. We assume that the call into the JVM is most of the 65 ns.

How often does a normal program take that slow path? The JVM will tell you if you ask for `-Xlog:gc+tlab=trace`. These are the last lines before one collection, with the middle of each line cut out:

```
desired_size: 3470KB ... refill waste: 55520B ... refills: 50 waste  0.0%
desired_size: 3470KB ... refill waste: 55520B ... refills: 51 waste  0.0%
GC(33) TLAB totals: thrds: 1  refills: 51 max: 51 slow allocs: 0 ...
```

`desired_size` is how large the JVM wants this thread's buffer to be, here 3,470 KB. `refills` counts how many buffers the thread has used up since the last collection, and it stops at 51. A buffer of that size holds about 148,000 scans, so one allocation in 148,000 has to leave the short path. The JVM aims for about fifty refills per collection and adjusts the size for each thread as it learns how much the thread allocates. A busy thread gets large buffers, a quiet one small ones.

`slow allocs` counts the objects that didn't fit and went straight into shared eden. That is the box on the right in the figure. When an object is too large for the rest of the buffer, but the rest is worth keeping (more than `refill waste`), the JVM puts the object outside and keeps the buffer. `waste` is the share of memory lost in buffers that were given up before they were full. Zero is what you hope to see for both. If `slow allocs` is high, look for large arrays. In practice you'll rarely need this log. It's here because it shows that the machinery looks after itself, and there is usually nothing to tune.

## What the Short Path Leaves Out

The pointer costs a few nanoseconds. There are three costs it doesn't show.

The first is clearing. Java promises that every field of a new object starts as zero or `null`, so those zeros have to be written, unless the compiler can see that they'd be overwritten at once. The work grows with the bytes and not with the number of objects. For a scan you will never notice it. For a buffer of a few megabytes, clearing can be most of the price.

The second is the cache. Eden is usually far larger than the CPU's caches, and the pointer always moves on to the part that hasn't been touched for the longest time. How much this matters is disputed. Kirk Pepperdine argued in 2023 that an allocation nearly always misses the cache, and that "it is the frequency of an allocation that often matters much more than the size of the allocation." Shipilëv counts something else, the instructions on the short path, and there are few of those. HotSpot also tries to help by prefetching the memory ahead of the pointer, which Pepperdine's estimate leaves out. We haven't measured who is closer to the truth on a current machine. On either view, an object you don't create costs nothing.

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

Is 126 MB/s a lot? For the JVM it isn't. Our little loop above allocated gigabytes per second. For the service, the rate says as little as "144 MB" did in the last chapter until we divide it by something we understand.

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

Two things stand out. A tracking page creates 67,410 bytes of objects, and 92% of them come from the estimate, which computes two numbers. Rendering the page, with all its strings, is a small part. We'll open the code of that estimate in Chapter 11.

The second appears when we multiply by the load:

| Request | Per second | Bytes each | MB/s |
|---|---|---|---|
| tracking page | 800 | 67,410 | 51.4 |
| scan | 190 | 1,923 | 0.3 |
| manifest | 10 | 4,856,008 | 46.3 |
| **Sum** | 1,000 | | **98** |

Ten manifests per second create almost as much garbage as 800 tracking pages. One request in a hundred is responsible for 47% of the bytes in this calculation. If you had looked for the busiest endpoint and optimized that, you could have removed every last allocation from it and still kept nearly half. A rare request can set the allocation rate of a whole service. Ask for bytes per request and requests per second, and trust neither without the other.

The sum is 98 MB/s and the log says 126. The program calls the service directly, so the work of the HTTP server is missing, and so is the background job that compresses a manifest every five seconds. The log also counts a little too much, because G1 rounds the space for a very large array up to whole blocks of the heap (Chapter 5). We didn't divide the remaining 28 MB/s any further. A gap like this is normal. What matters is that the two ways of measuring are of the same size, and that you can say what the calculation leaves out.

## How Long an Object Lives

One more thing decides what an allocation costs, and it can't be seen at the moment of `new`. It's how long the object will live.

Nearly everything a tracking page creates is finished when the page has been sent. We'll call this **churn**: allocating objects that die soon. The scans from `POST /scans` are different. They go into the index and stay until the parcel is delivered or longer. A second of tracking pages leaves 51 MB of objects of which nothing is needed a moment later. A second of scans allocates a third of a megabyte, and part of that will be around for days. Which one is more expensive for the garbage collector? You might be tempted to say the 51 MB. The next chapter will show that for the collector itself, it's often the other way around.

There is an old habit that comes from confusing the two. If allocation costs something, the thinking goes, let's keep used objects in a pool and hand them out again. For small objects with a short life this usually makes things worse. The pool turns objects that would have died at once into objects that live forever, and it needs synchronization that `new` doesn't. Ron Pressler of Oracle's Java team put it this way on Hacker News in September 2026: "Don't try to help the GC by pooling objects. Mutating old objects can be expensive, while allocating new ones is cheap (at least for objects that don't do some exceptionally expensive initialisation)." Large buffers are the exception to consider, because of the clearing. Otherwise there's a better way to get rid of an allocation, which is to notice that you don't need the object. Sometimes the JIT compiler notices it for you, and Chapter 6 shows when.

`new` is cheap, and the bill arrives with the next collection. When collection 23 began, 356 MB of objects were in the heap, 160 MB of them were garbage, and nothing about an object said which kind it was. No one had called `free`, and no counter was kept. How does the JVM find out what is still in use?

# Chapter 4. How Garbage Collection Works

Why does a garbage collector never look at the garbage?

It sounds like a riddle, but it's a fair description of what happens. A full eden may contain a million dead objects, and the collector doesn't visit them, count them, or free them one by one. It asks the opposite question. Which objects are still in use? Once those are known and safe, everything else can be overwritten. This turns out to be the most useful thing to know about garbage collection, because it tells you what you're paying for.

## Finding What Is Alive

The JVM can't know which objects your program will use again. It settles for something it can check, which is whether the program could still get to them. The search starts from places that are in use by definition: local variables of methods that are running, static fields, and a few others. These are the **GC roots**. The collector follows every reference it finds there, then every reference in the objects it reaches, and so on. An object it arrives at is **reachable** and counts as alive. All the reachable objects together are the **live set**, and we measure it in bytes.

In eden, the collector copies each live object to another place as soon as it finds it. When no reference is left to follow, eden holds only things that have been moved and things that are no longer needed. The pointer from Chapter 3 goes back to the start, and the dead objects are simply forgotten. Their number made no difference.

We can see this in a log. For this chapter we use the Serial collector, which is the simplest one in the JDK: one thread, and everything happens in a pause. The program first loads the 200,000 parcels of Waybill 1.0 into a heap of 256 MB and then renders 200,000 tracking pages. Here is one collection from each phase, shortened:

```
GC(5) DefNew: 75096K(78656K)->4603K(78656K)
GC(5) Tenured: 18709K(174784K)->23851K(174784K)
GC(5) Pause Young (Allocation Failure) 91M->27M(247M) 9.663ms

GC(38) DefNew: 70889K(78656K)->931K(78656K)
GC(38) Tenured: 154760K(174784K)->154760K(174784K)
GC(38) Pause Young (Allocation Failure) 220M->152M(247M) 0.252ms
```

Start with the last line of each group. `GC(5)` is a running number, and all lines with that number belong to the same collection. `Pause Young` is the kind, and the reason comes in parentheses. `Allocation Failure` sounds alarming but isn't an error. It means that eden was full, which is the normal reason for a collection here. Then you find the heap before, the heap after, the total, and how long the program stood still. The total says 247M although we asked for 256, because one part of the heap is always kept empty and isn't counted. We'll get to that part shortly.

Now compare the two. Both collections emptied the same eden of 68 MB. The first took 9.7 ms and the second 0.25 ms, about forty times less, and this in a heap that was holding far *more*: 152 MB were left after the second one, 27 MB after the first.

The other lines explain it. `DefNew` is the part of the heap for young objects, `Tenured` the part for old ones. In GC(5) the program was loading parcels, and those stay. About 4.5 MB of survivors were kept in the young part, and 5 MB more moved to the old one. In GC(38) it was rendering pages. A page is garbage as soon as it's sent, and less than 1 MB survived. In both cases 68 MB of eden were cleared. The pause was set by what lived.

The answer to the question at the end of Chapter 3 is the uncomfortable one. For the collector, a second of tracking pages is cheap, and a second of scans that will be kept is the expensive part.

## Two Generations

If collecting is cheap when nearly everything is dead, it pays to collect where nearly everything is dead. In 1984 David Ungar measured the objects of Smalltalk programs and wrote: "Young objects die young. Therefore a reclamation algorithm should not waste time on old objects." Most of the JVM's collectors are built on that observation to this day.

The heap is divided into a **young generation** and an **old generation**. The young one consists of eden and two smaller **survivor** spaces, of which one is always empty. That is the missing part of the 247M. A **young collection** copies whatever is alive in eden and in the occupied survivor space into the empty one, and the two survivor spaces swap roles. Every object carries an age in its header, the number of collections it has been through. When it's old enough, or when the survivor space can't hold it, it is copied into the old generation instead. This is called **promotion**.

```mermaid
flowchart TB
    N["new"] --> E["Eden"]
    E -->|"alive"| S["Survivor space<br/>age 1, 2, 3 ..."]
    E -->|"dead"| X["Overwritten"]
    S -->|"alive: copied,<br/>one collection older"| S
    S -->|"old enough,<br/>or no room"| O["Old generation"]
    S -->|"dead"| X
```
Figure 1. The life of an object in a generational heap.

Do Waybill's objects die young? We ran release 1.0 under its usual load of a thousand requests a second, once more with the Serial collector, and added `-Xlog:gc+age=trace`. It prints what is in the survivor space after each collection, sorted by age. These are two collections in a row, shortened:

```
GC(48) - age   1:     267160 bytes,     267160 total
GC(48) - age   2:     155544 bytes,     422704 total
GC(48) - age   3:     149512 bytes,     572216 total
GC(48) - age   4:     155952 bytes,     728168 total
...
GC(48) - age  15:     162120 bytes,    2877224 total

GC(49) - age   1:     546152 bytes,     546152 total
GC(49) - age   2:     155928 bytes,     702080 total
GC(49) - age   3:     155544 bytes,     857624 total
GC(49) - age   4:     149512 bytes,    1007136 total
GC(49) - age   5:     155952 bytes,    1163088 total
...
```

Eden held about 137 MB before each of these collections. Of that, between a quarter and half a megabyte was still alive, which is the line for age 1. More than 99% was dead on the first visit. Ungar would have been pleased.

Now read diagonally. The objects of age 2 in collection 48 are the ones of age 3 in collection 49, and there are 155,544 bytes of them both times. Age 3 becomes age 4 with 149,512 bytes, and age 4 becomes age 5 with 155,952. Not a single byte has died. A few objects still go between the first and the second collection, probably those of requests that were being answered at that moment, and after that the numbers don't change up to age 15, when the group moves into the old generation.

This isn't the gentle curve you see in textbooks, with fewer objects at each age. There are two populations. One is made for a single request and is gone at once. The other is kept for good, and most collections bring about 155 KB more of it. When you read an age table of your own service, look for this. Numbers that fall quickly from age to age belong to temporary objects, whatever the program does. Numbers that stay the same down the table are something the program is holding on to. That can be right, as in an index of parcels. But if it never stops coming, it's worth asking who will ever let go of it, and we'll come back to this in Chapter 12.

Sooner or later the old generation needs collecting as well. The simplest way is a **full GC**, which processes the entire heap. In our small program it looks like this:

```
GC(46) Pause Full (System.gc()) 183M->152M(247M) 116.999ms
```

The program stood still for 117 ms where a young collection took a quarter of one. All of the 152 MB of live objects had to be marked and every reference to them checked. This is the pause that generations exist to avoid, and the first thing to search a log for is the word `Full`.

## Old Objects That Point to Young Ones

There is a gap in what we've said. To collect only the young generation, the collector must find every reference into it. Most come from the roots or from other young objects. But an old object can point to a young one too. When a scan arrives, a `Scan` that was just created goes into a list that has been in the old generation for hours. Searching the whole old generation for such references would cost what we wanted to save.

So the JVM takes notes as they are made. It divides the heap into small areas of 512 bytes, called *cards*, and keeps one byte for each. When your code stores a reference in a field, a few extra instructions run and mark the card of the object that was changed. These instructions are a **write barrier**. A young collection looks at the marked cards and ignores the rest of the old generation.

The JIT compiler adds the barrier, and you won't see it in your code. It means that assigning a reference costs a little more than assigning an `int`, and that changing references in old objects gives work to the next collection. That is one reason for the advice against pools in the last chapter. A pooled object is old, and storing references in it marks cards that a fresh object would never have touched. How much a barrier costs differs from one collector to the next, and it will be one of the three questions in Chapter 5.

## The Price of a Small Heap

What you pay for a collection depends on the live set. How often you pay depends on how much room there is above it. If 144 MB are alive in a heap of 288, the program can allocate up to 144 MB before the space must be reclaimed. In a heap of 192 MB, it gets a third of that. The room above the live set is the **heap headroom**.

This gives a rough rule. Each collection of the whole heap costs about the same, so twice the headroom means half as many of them, and half the CPU. JEP 546, which will let ZGC adjust its own heap size and is targeted to JDK 28 (due March 2027), says it in one sentence: "GC CPU usage, over time, varies inversely with heap size."

To see the shape, we took the index of release 1.0, with a live set of 144 MB, and replaced 500,000 parcels in it as fast as one thread could. Six heaps, the same work each time, with the Parallel collector:

| `-Xmx` | × live set | Collections | GC CPU, s | Elapsed, s |
|---|---|---|---|---|
| 192 MB | 1.3 | 148 | 38.9 | 12.1 |
| 216 MB | 1.5 | 99 | 24.3 | 7.7 |
| 288 MB | 2 | 127 | 4.1 | 2.8 |
| 432 MB | 3 | 43 | 2.2 | 2.3 |
| 576 MB | 4 | 34 | 2.0 | 2.2 |
| 864 MB | 6 | 24 | 1.7 | 2.3 |

GC CPU is all the processor time that wasn't spent in the working thread, so a little JIT compilation is included. A second round, in reverse order, gave nearly the same numbers.

The curve falls off a cliff and then goes flat. From one and a half times the live set to twice, the CPU for collecting drops to a sixth. From four times to six, it barely moves. The number of collections isn't as orderly, and the reason is their kind. In the two smallest heaps nearly all of them were full collections over the whole live set. From twice the live set on, most were young. When you count collections, always ask which ones.

The drop is steeper than our rule predicts. We think that's because Parallel reserves two thirds of the heap for the old generation, and in 216 MB that leaves exactly 144. Your cliff will be somewhere else. The shape is much older than this measurement, though. In 2005 Matthew Hertz and Emery Berger compared collectors with the same programs freeing their memory explicitly, on a research JVM and a simulated processor. With five times the memory, a generational collector was as fast. With three times, it was 17% slower, and with twice, nearly 70%. Don't use those figures for a JVM of today. Use the lesson, which is that memory buys CPU at a rate that gets worse the more you already have.

If a service spends a lot of CPU on collection, ask first how large its live set is and how that compares with the heap. A heap at one and a half times the live set is asking for trouble. The flat part of the curve, at three to four times, is a reasonable place to start measuring.

You may have noticed that we usually set `-Xms` and `-Xmx` to the same value. In an experiment that keeps the heap at the size we claim. In production it's a judgment. A service that has its memory to itself gains little from a heap that grows and shrinks, and with a fixed size you know from the start what you'll get. The other side is that the JVM can't correct a number you got wrong, and that memory your code no longer needs stays with the process. Our advice is to set them equal once you've measured the live set, and we'll come back to it in Chapter 15, where memory has a hard limit.

## References That Let Go

So far a reference has meant one thing: whatever it points to stays. Java has three more kinds, in `java.lang.ref`, and they tell the collector something different.

A **weak reference** doesn't keep its object alive at all. Once no ordinary reference leads there, the next collection that looks at the object clears the weak one. A **phantom reference** never gives you the object, and only tells you that it's gone. `java.lang.ref.Cleaner` is built on it. You register an action, and it runs after the object has become unreachable. The JDK uses this to release memory outside the heap, and one property will matter in Chapters 7 and 13: the action runs after a *collection* has noticed. If no collection happens, nothing is cleaned.

The third kind, the **soft reference**, is the one people build caches with. It promises to hold on to its object as long as there is enough memory. That sounds ideal, so let's try it. This program caches 40,000 labels of 40,000 bytes in a 512 MB heap, each behind a `SoftReference`, and nobody ever asks for one again:

```java
// SoftCache.java
for (int n = 1; n <= LABELS; n++) {
    labels.put(n, new SoftReference<>(new byte[LABEL_BYTES]));
    if (n % 10 == 0) {
        Thread.sleep(1);
    }
    // ...
}
```

```
 added   cached   used heap
  4000     4000      155 MB
  8000     8000      310 MB
 12000    12000      465 MB
 16000     2898      114 MB
 20000     6898      268 MB
 24000    10898      422 MB
 28000     1705       69 MB
...
```

The cache grows until the heap is full, and then nearly all of it disappears at once. The log shows how:

```
GC(13) Pause Full (G1 Compaction Pause) 511M->2M(512M) 5.488ms
GC(25) Pause Full (G1 Compaction Pause) 507M->505M(512M) 8.421ms
GC(28) Pause Full (G1 Compaction Pause) 511M->3M(512M) 5.233ms
```

The one in the middle is the worst line a GC log can contain. A full collection ran and freed 2 MB, because everything was still softly held.

What is the rule? HotSpot clears a soft reference when it hasn't been used for a while, and "a while" is one second for every free megabyte in the heap (`-XX:SoftRefLRUPolicyMSPerMB`, 1,000 by default). With 100 MB free that is 100 seconds. Our program is over in less than six, so nothing became old enough while there was room. Then the heap was full. With less than one free megabyte the rule allows zero seconds, and nearly every label was too old at the same moment. If even that isn't enough, there's a last resort: before the JVM throws an `OutOfMemoryError`, it must clear all soft references. If we lower the setting to 10 milliseconds per megabyte, labels start to go while about 100 MB are still free, and there's no full GC. The rule is time and free heap together, with a clean sweep before the JVM gives up.

As a cache, this is a poor bargain. It takes all the headroom you gave the collector. When the heap is full, the label that is needed every second is thrown out along with the unwanted ones, and that is the moment when you can least afford to paint them again. Limit a cache by the number or the size of its entries. Chapter 16 shows what happens to a service that doesn't.

One more habit belongs here. Setting a local variable to `null` to help the collector does nothing in compiled code, because the JIT compiler knows where a variable is used for the last time and stops treating it as a root after that. A field in an object that lives for days is another matter. There, taking out the reference is precisely how you let go.

The list of things you can do about the cost of garbage collection is short, then: keep less alive, give it more headroom, or create less.

### Key Points

- A collector finds what is alive and copies or keeps it. Dead objects cost nothing to collect, but they fill eden sooner.
- In a log line, read the kind and the reason first, then `before->after(total)`, then the duration. Look for `Full`.
- Collection gets expensive steeply when the heap is less than about twice the live set, and hardly cheaper above four times.
- An age table whose numbers stay the same from age to age shows memory the program is holding on to.
- Don't build caches on soft references. Bound them by count or by size.

# Chapter 5. G1, ZGC, and the Other Collectors

Chapter 4 left us with three handles: shrink the live set, give the heap more room, or allocate less. Turn all three as far as the budget allows, and a pause can still be too long for the request that happens to arrive in the middle of it. What's left to work on is the pause itself. A collection marks what is reachable, copies it somewhere else, and corrects the references that pointed to the old place. In Chapter 4 the application stood still for all of that. Some of it could happen while the application runs.

G1 moves part of the work out of the pause, and ZGC moves nearly all of it. The work doesn't disappear when it moves. It turns up as extra instructions in your code, as CPU time on other threads, and as heap you have to leave free. This chapter is about recognizing each of those charges in a log.

## Three Questions for Any Collector

Every collector in HotSpot can be placed by its answers to three questions.

1. When does it stop the application, and for what?
2. What does it do while the application runs?
3. What does it add to the application's own reads and writes?

Serial and Parallel give the short answers. They stop for everything, they do nothing while the application runs, and they charge one cheap write barrier: each store of a reference marks a card, so that a young collection can find references from old objects to young ones. Serial does the work of the pause with one thread and Parallel with a team. When nobody is waiting on an individual request, as in a nightly batch job, that's still a fine deal: the application's own code runs about as fast as it can, and the pauses only have to be short enough in total.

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

`Parallel Workers` is the number of threads G1 may use inside a pause, and `Concurrent Workers` the number that work beside the application. Both are derived from the CPU count. Name the collector explicitly in your start command, and check these lines after every JDK upgrade.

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

Look for the word `Pause` first. Every line that begins with it stopped the application for the time at its end. The two `Concurrent Mark Cycle` lines mark the beginning and the end of work that ran beside the application, so the 88 ms at the end of the second one didn't stop anybody, apart from the two short pauses listed between them.

Now the cycle itself. GC(31) is an ordinary young collection that also starts a marking cycle, because the old generation had crossed a threshold. The threshold begins at 45% of the heap, and G1 moves it as it learns how long marking takes. Marking finds out how much of each old region is still live. It works on the graph as it was at the Concurrent Start pause, a technique called snapshot-at-the-beginning (SATB), and the second part of the write barrier exists to preserve that snapshot while the program goes on overwriting references. An object that dies during marking counts as live until the next cycle.

`Remark` finishes the marking, and `Cleanup` decides whether mixed collections are worth it. Remark can also release regions that turned out to be completely empty. Ours released none, `314M->314M`, because replaced parcels are scattered over all regions and each region still has some survivors. That's why the copying step is needed.

GC(33), `Prepare Mixed`, is a young collection that ends the marking phase, and GC(34) is the first and only mixed one. G1 stops as soon as what is left isn't worth the copying. In GC(35), a normal young collection again, the old regions grow from 168 to 176: promotion is filling the old generation until the next cycle begins. One detail doesn't fit the tidy scheme. Old regions also shrank in GC(31) and GC(33), which aren't called mixed. The likely reason is that since JDK 22 G1 can go back to regions it failed to empty earlier (more on those failures below) in any young collection. We didn't trace it. The label alone doesn't tell you whether a collection touched the old generation, so read the `Old regions` line.

A healthy log repeats this shape. Heap after GC creeps up over some normal collections, a cycle comes, and it falls back to about the same level. If the level after each cycle is higher than after the one before, the live set is growing, and that's a question for Chapter 12. If marking cycles follow one another without a break, the heap is probably too small for its live set, unless the humongous objects described below are starting them.

With `gc*` logging, each pause is also broken into phases. The copying, `Evacuate Collection Set`, took 10.10 of the 10.996 ms of GC(34), and that's what a G1 pause is usually made of: live bytes to copy, divided among the workers. The rule from Chapter 4 still holds, applied to the chosen regions instead of a whole generation. When a different phase dominates, you've learned something. A large `Merge Heap Roots`, for instance, which gathers the remembered sets, points to many references between regions.

### When There Is Nowhere to Copy To

Copying needs free regions to copy into. We ran the same program, with half as many replacements, in 512 MB, and all four of its mixed collections looked like this one (wrapped to fit the page):

```
GC(38) Pause Young (Mixed) (G1 Evacuation Pause)
       (Evacuation Failure: Allocation) 485M->361M(512M) 21.311ms
GC(38) Old regions: 311->345
```

An **evacuation failure** marked `Allocation` means G1 ran out of free regions in the middle of a collection and had to leave some objects where they were. (The other mark, `Pinned`, exists since JDK 22. It means that native code was using an object in the region, and says nothing about free space.) The collection still completes, but it frees less: 124 MB here, where a young collection of the same run, two seconds earlier, freed 227 MB. The old generation even grew, since a region whose objects can't be moved out is kept as an old one.

The number to the left of the arrow shows the reason. G1 let the young generation grow until 485 of 512 MB were in use, about 95%, which left very little to copy survivors into. That's our reading of the region counts. The program recovered by itself, and no full GC followed. Even the 768 MB run had a few of these failures in the cycle before the one we printed. In a tighter heap or under a faster allocator, the next step can be `Pause Full`, G1's last resort, which marks and compacts the whole heap in one pause. One evacuation failure is a hint, and a log full of them says the headroom is gone.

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

The threshold depends on the region size, and the region size depends on the heap. A half-megabyte buffer is nothing special in a 32 GB heap and humongous in a small container. Code that behaved well for years can start to misbehave when the pod gets smaller.

Humongous allocations also show up as the reason for a collection. All 26 pauses of the release 1.0 scoreboard carry the same label. This is the last of them, shortened like the lines above:

```
[40.694s] GC(73) Pause Young (Concurrent Start)
          (G1 Humongous Allocation) 328M->200M(512M) 2.941ms
```

The first parenthesis says what kind of pause it was, and the second why it was started. `G1 Humongous Allocation` doesn't have to mean that an allocation failed. Whenever someone asks for a humongous object, G1 first checks the occupancy of the old generation, humongous regions included, and if it's over the marking threshold, it starts a collection there and then, without waiting for eden to fill up. That is what `Concurrent Start` tells you here. (G1 gives the same cause when it really finds no room for the object.) Waybill gets this in every one of its collections under moderate traffic, so something in it allocates big arrays regularly. Chapter 14 finds out what, and whether it matters.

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

Now the heap line. The log reports 13 MB live in the young generation and 175 MB in the old one, yet the collection ends at 332 MB. Part of that difference is what the program allocated during those 0.4 seconds. A collector that works beside you needs space for whatever you do in the meantime, and that's the main cost of ZGC.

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

`burst-4` is the name of the thread that waited. A stall never appears among the pauses, so a dashboard that only tracks GC pauses will show a perfect ZGC while requests wait. If you run ZGC, count these lines, or the `jdk.ZAllocationStall` event in a file from Flight Recorder, the event recorder built into the JDK (Chapter 9).

To provoke stalls we let ten threads compute 400,000 ETA estimates as fast as they could, with the 192 MB index loaded, in four heap sizes:

| Heap, × live set | Allocation stalls | Elapsed |
|---|---|---|
| 1.3 | 11,346 | 7.0 s |
| 1.5 | 4,386 | 5.5 s |
| 2 | 1,500 | 5.0 s |
| 4 | 181 | 4.5 s |

Going from 1.3 to 4 times the live set made stalls 63 times rarer in this run and 41 times in a second one, and the same work finished sooner. They never stopped completely, because this program allocates several gigabytes per second, tens of times as much as Waybill's 126 MB/s. In the steadier program of the previous table there wasn't one, in a heap less than three times the live set. A stall needs both a heap that is tight and an allocation rate that is high for it. Oracle's tuning guide puts the first half of that as a sizing rule: "you must select a maximum heap size such that the heap can accommodate the live-set of your application and there is enough headroom in the heap to allow allocations to be serviced while the GC is running" (JDK 25 edition).

## Shenandoah, and a Name You Can Forget

Shenandoah has the same goal as ZGC and also moves objects while the application runs, with barriers of its own. Its generational mode became a product feature in JDK 25, where you still have to ask for it with `-XX:ShenandoahGCMode=generational`. Not every JDK distribution includes Shenandoah, so check yours before you plan around it. We didn't measure it for this book.

The Concurrent Mark Sweep collector, CMS, was removed in JDK 14. If your start scripts still contain flags with `CMS` in their names, JDK 25 refuses to start with them.

## What Each Collector Charges

Here are the three questions again, with an answer for each collector:

| | Stops for | Does concurrently | Barriers |
|---|---|---|---|
| Serial | everything, one thread | nothing | card mark on writes |
| Parallel | everything, many threads | nothing | card mark on writes |
| G1 | copying, short marking steps | marking | heavier, on writes |
| ZGC | phase changes | marking, copying | on reads and writes |
| Shenandoah | phase changes | marking, copying | on reads and writes |

Going down the table, pauses get shorter while the application's own code does more bookkeeping and the heap needs more spare room. Which charge you can best afford depends on what your service is short of, so the choice waits until Chapter 14, after we've learned to measure.

### Key Points

- In a GC log, only lines that begin with `Pause` stopped the application. `Concurrent` durations are work done beside it.
- G1 copies regions inside a pause and marks outside it. The pause goal steers how many regions it takes, without guaranteeing the result.
- `Evacuation Failure: Allocation` means there was no free region to copy into. It's a sign of too little headroom.
- An object larger than half a G1 region is humongous and occupies whole regions. The region size follows from the heap size.
- ZGC trades pauses for a larger live set, more CPU (a little in our run; Chapter 14 counts the GC threads alone), and headroom. When headroom runs out, look for allocation stalls, because the pauses will still look perfect.

# Chapter 6. The JIT Compiler and Warm-Up

The deployment goes out at eleven. For a short while the new instances time out on requests that the old ones answered without effort, the error rate climbs, and somebody is asked to look. By the time they've attached a profiler, everything is fine, and it stays fine until the next deployment. The same jar on the same machine with the same traffic has behaved like two different programs.

In a sense it was two programs. The JVM starts by interpreting your bytecode, compiles the busy parts to machine code while they run, and replaces that code when it learns more. What it knows at any moment depends on what the service has done so far. This matters for memory too, because the best thing the compiler can do with an allocation is to remove it, and whether it does depends on the same history.

## From Interpreter to Machine Code

HotSpot has an interpreter and two compilers. C1 compiles quickly and does modest optimizations. C2 takes far longer and produces the fastest code. The JVM combines them as **tiered compilation**. A method starts in the interpreter, tier 0. When it gets busy, C1 compiles it at tier 3, with extra instructions that record a profile: how often each branch is taken, and which classes turn up at each call. If the method stays busy, C2 uses that profile to compile it again at tier 4. (Tiers 1 and 2 are C1 code with less profiling, used in special cases.)

How busy is busy? You may have learned that a method is compiled after 10,000 calls. That was a rule for the time before tiered compilation. By default a method goes to tier 3 after 200 calls and to tier 4 after 5,000 more, and trips around a loop count as well as calls, so a method called once with a long loop also gets there. These thresholds are scaled up while the compilers have a long queue. A service that has just started gives them hundreds of methods at once, and that queue is one of the reasons why the first requests are slow.

The compiled machine code is stored in the **code cache**, outside the heap. We'll count it in Chapter 7.

```mermaid
flowchart TB
  A["Interpreter<br/>tier 0"] -->|"busy"| B["C1 with profiling<br/>tier 3"]
  B -->|"still busy"| C["C2<br/>tier 4"]
  C -->|"a bet is lost"| D["Back to the interpreter<br/>for this call"]
  D -->|"compile again,<br/>with a better profile"| C
```
Figure 1. The life of a busy method. After a lost bet the method isn't thrown back to the beginning; it already has a profile.

### Watching One Method

The flag `-XX:+PrintCompilation` prints a line for each of these steps. We watched a method with a single line of real work:

```java
// TierWatch.java
static int pageLength(PageRenderer renderer) {
    return renderer.render(PARCEL, ETA).length();
}
```

The program calls it 300,000 times with Waybill's old page renderer, 300,000 times again, then with the new renderer from release 1.2, and at last with the old one again. These are the lines about `pageLength`, with the package names cut:

```
 64  327  3  TierWatch::pageLength (16 bytes)
 74  387  4  TierWatch::pageLength (16 bytes)
135  327  3  TierWatch::pageLength (16 bytes)   made not entrant: not used
--- concat: 54600000 characters, 186 ms
--- concat: 54600000 characters, 56 ms
284  387  4  TierWatch::pageLength (16 bytes)   made not entrant: uncommon trap
284  441  4  TierWatch::pageLength (16 bytes)
--- lean: 54600000 characters, 52 ms
--- concat: 54600000 characters, 60 ms
```

The columns are the milliseconds since the JVM started, an ID for this compilation, the tier, the method, and the size of its bytecode. You can now read the first two lines without help: C1 delivered its version at 64 ms, and C2 its own only 10 ms later. The first pass took 186 ms and the second 56 ms, and that difference is warm-up on a very small scale.

`made not entrant` means that a piece of compiled code won't be entered any more. The reason follows it on JDK 25, and it matters which one you see. At 135 ms, version 327 is `not used`: the tier 3 code has been replaced by the tier 4 code. That's the normal end of a tier 3 version once C2 has delivered, and the full log of this small program contains 88 such lines. At 284 ms, version 387 is retired because of an `uncommon trap`, and that needs a longer explanation.

### Bets

C2 optimizes for what it has seen. When it compiled `pageLength` for the first time, the renderer had always been the same class. It therefore produced code as if no other class existed, with a cheap check in front in case that turned out wrong. The same goes for branches: if the profile says that a branch was never taken, C2 doesn't compile it at all and leaves a marker there. Such a marker is an **uncommon trap**, a bet that this won't happen.

At 284 ms the new renderer arrived and the check failed. The JVM then did a **deoptimization**: it turned the running call back into an interpreter state, in the middle of the method, and continued there. After a few such calls (four, when we logged them in a second run) it discarded the code that was built on the wrong assumption. In the next line version 441 appears, at tier 4 straight away. It knows about both classes, and when the old renderer came back for the last pass, nothing was thrown away again.

Losing a bet is part of the design. In this run you can't see the cost in the pass times at all, and a healthy service loses quite a few bets while it warms up. It deserves attention when the same method keeps losing after hours of steady traffic. `jfr view deoptimizations-by-site` on a Flight Recorder file shows you where.

The practical consequence is about what you warm up with. If a deployment script warms a new instance with health checks and a single test parcel, C2 bets on health checks and that one parcel. Aleksey Shipilëv puts it this way: "to avoid sudden recompilation, you need to warm up with the similar profile as you would run later" (*JVM Anatomy Quark #29*).

## Inlining Opens the Door

If you could keep only one of C2's optimizations, you'd keep **inlining**: copying the body of a called method into the caller. Saving the call itself is the small part. The large part is that the compiler sees both bodies at once. A value that the caller passes and the callee checks for `null` needs no check. An object that the callee creates and the caller only reads from is, after inlining, an object created and used in one place, and that's what the next section depends on.

Two things decide whether a call is inlined. The first is size. Any method up to 35 bytecodes qualifies, and one that's called often qualifies up to 325. The nesting is limited too, to 15 levels. (A method of more than 8,000 bytecodes isn't even compiled.) Small methods are therefore cheap in Java and Kotlin, and the accessor or the three-line helper you extracted for readability usually costs nothing. The second is the number of receiver classes at the call. With one or two, C2 can inline each behind a check. When a call regularly meets three or more, it normally becomes a real virtual call through a table, and everything on the other side of it is invisible to the optimizer.

An interceptor chain where every element is another class is an ordinary example. It's rarely worth restructuring your code for, but it explains why a benchmark with one implementation can look so much better than the service with five.

## When the Compiler Removes an Allocation

In Chapter 3 the cost of an allocation was a few nanoseconds plus a share of the next collection. Sometimes it's zero. After inlining, C2 asks of each `new` whether the object can be seen by anything outside the compiled code: is it returned, stored in a field, passed to a call that wasn't inlined? This is **escape analysis**. If the answer is no, C2 can take the object apart and keep its fields in registers, as if they were local variables. That step is **scalar replacement**, and afterwards there is no object. You'll often hear that the JVM allocates such objects on the stack. HotSpot doesn't; it leaves the allocation out.

We measured four small cases with JMH, the benchmark harness that Chapter 8 introduces properly. The one to read is `mergedObject`:

```java
// EscapeEdges.java
record Trip(int minutes, int stops) {}

@Benchmark
public int mergedObject() {
    express = !express;
    Trip trip;
    if (express) {
        trip = new Trip(minutes, 0);
    } else {
        trip = new Trip(minutes, stops);
    }
    return trip.minutes() + trip.stops();
}
```

| Case | JDK 25, B/op | JDK 27, B/op |
|---|---|---|
| `localObject`: one local record | ≈ 0 | ≈ 0 |
| `mergedObject`: created in either branch | ≈ 0 | ≈ 0 |
| `array64`: a local `new int[64]` | ≈ 0 | ≈ 0 |
| `array65`: a local `new int[65]` | 280 | 272 |

B/op is bytes allocated per call. JMH prints the zeros as something like `≈ 10⁻⁵ B/op`. That's a little noise from the harness divided by many millions of calls, and there is no tiny object behind it.

The first row is what you'd hope for: a record used as a named pair of local values is free. The second used to be the standard example of what C2 couldn't do, since the variable `trip` can refer to either of two objects. Two improvements in JDK 22 and 23 changed that, and when we switch the optimization off with a diagnostic flag, 24 bytes per call come back. If you've read that a conditional `new` defeats escape analysis, the article is probably older than that. The last two rows show a plain limit. Local arrays of a constant length are replaced up to 64 elements, and the 65th brings the whole array back, 16 bytes of header plus 65 × 4, rounded up to 280.

### One Rare Path Is Enough

These zeros came from benchmarks that did the same thing every time. Here is a method closer to production. It weighs a parcel, and in the rare case that the parcel is too heavy, it keeps the record for later inspection:

```java
// RareEscape.java
record Weighing(int grams, int limit) {
    boolean tooHeavy() {
        return grams > limit;
    }
}

static Weighing lastRejected;

static int check(int grams) {
    var weighing = new Weighing(grams, 30_000);
    if (weighing.tooHeavy()) {
        lastRejected = weighing;
        return 0;
    }
    return weighing.grams();
}
```

`lastRejected` is a static field, so a rejected `Weighing` does escape. An accepted one never does. We ran 100 million calls per pass, four passes in one JVM after a warm-up pass without heavy parcels, and changed only how many of the parcels were too heavy:

```
1 in 0         too heavy:  0.00 B/call
1 in 1048576   too heavy: 23.39 B/call
1 in 0         too heavy: 24.00 B/call
1 in 0         too heavy: 24.00 B/call
```

In the first pass no parcel is too heavy, and the method allocates nothing. In the second, one parcel in a million is. About 95 of the 100 million objects really escape, and yet the average is over 23 bytes, almost a full 24-byte `Weighing` for every call. Then come two passes with exactly the same work as the first, no heavy parcel at all, and every call allocates.

Bets explain it. Up to the end of the first pass C2 had never seen the branch taken, so it left an uncommon trap there. In the code it compiled, no path let the object out, and the allocation could go. The first heavy parcel sprang the trap. The new version had to contain the branch, and now there was a path on which the object escapes. HotSpot's escape analysis looks at the method as a whole. If the object escapes on any compiled path, it is allocated on all of them, at the `new`. (Other compilers can be finer. Graal's *partial* escape analysis, described by Stadler and others in 2014, allocates only on the branch where the object escapes.)

Nothing in the last two passes told the JVM to reconsider. We can't say how long that lasts, since compiled code gets replaced for other reasons too, but we saw no recovery in 200 million calls. The numbers on JDK 27 follow the same pattern with 16 bytes, the size of a `Weighing` with the smaller header.

Think of the paths in your own code that look like this: an error object that is logged, a slow request that is recorded, a validation result that is stored when it fails. A microbenchmark that never takes them reports 0 B/op. In production the first failure of the day takes them, and from then on every request may pay. If such a method is hot, create the object for the error inside the error branch. The common path then has nothing to allocate, whatever the JIT decides. For everything else, escape analysis is still the reason why small records, iterators, and lambdas are as cheap as they are.

## Stopping at a Safepoint

Compiled code has one more duty, and its name is all over the logs. A garbage collector can only move objects when it knows where every thread keeps its references, and that is recorded only for certain places in the code. Such a place is a **safepoint**. Compiled code checks at these places, at the end of methods and in loops for example, whether the JVM wants it to stop.

A pause thus has two parts: the time until the last thread has arrived at a safepoint, called **time to safepoint**, and the time the JVM then spends on its work. The log from Chapter 5 records both, if you include `safepoint` in the `-Xlog` selection. This is one line from the 512 MB G1 run, with fields removed and wrapped:

```
Safepoint "G1CollectForAllocation", Reaching safepoint: 13042 ns,
At safepoint: 12073916 ns, Total: 12092792 ns
```

The threads needed 13 microseconds to stop, and the collection took 12 milliseconds. That is a healthy proportion. If `Reaching safepoint` ever makes up a large part of the total, no collector setting will help, because the JVM was waiting for one of your threads. Long loops used to be the classic cause. Since JDK 10 the JVM breaks them up for G1 and ZGC by default, so it's much rarer now. Safepoints will come back in Chapter 9, since some profilers can only look at a thread when it stands on one.

## Warm-Up, and What a Cache Can Carry Over

Back to the deployment from the beginning of the chapter. A new instance loads its classes, interprets nearly everything, waits for the compile queue, and loses its first bets, all while it's already serving traffic. How long does that take? We started Waybill 1.0 and sent it 2,000 requests one after the other. The median time fell from about 700 µs in the first 200 requests to about 190 µs in the last 200. In this service the curve has nearly flattened after 2,000 requests, a couple of seconds of traffic at its usual load. A larger application with more code paths needs more, and code that's only used at midnight is cold at midnight.

There are two things to do about it. You can keep users away from cold instances: send realistic warm-up traffic before the instance reports that it's ready, and add new instances to the load balancer gradually. Or you can let the JVM start with what an earlier run has learned.

The second is the **AOT cache** (ahead of time). You run the application once as a training run, and at the end the JVM writes a file with its classes in loaded and linked form and, since JDK 25, the method profiles it has collected. A later start reads the file instead of doing the work again:

```
java -XX:AOTCacheOutput=app.aot -jar app.jar    # training run
java -XX:AOTCache=app.aot -jar app.jar          # production
```

In JDK 25 the file contains no compiled machine code, so C1 and C2 still have to do their work. They just begin with a profile. The conditions are strict: production must use the same JDK build, processor architecture, and operating system as the training run, and the same class path, made of jars only. (You may append to it.) In practice you make the cache part of building the container image.

What do you gain? We tried it on both editions of release 1.0, with two starts for each case. The Spring Boot edition does the same job with about 11,300 loaded classes, against about 2,000 in the plain edition.

| | Start to first answer, ms | Requests 201–400, p50 µs | Requests 1,801–2,000, p50 µs |
|---|---|---|---|
| Plain | 1,229 / 1,143 | 449 / 421 | 188 / 194 |
| Plain, AOT cache | 1,209 / 1,211 | 255 / 303 | 177 / 188 |
| Spring Boot | 2,613 / 2,601 | 588 / 583 | 253 / 266 |
| Spring Boot, AOT cache | 1,846 / 1,903 | 398 / 426 | 222 / 228 |

Take the first column. The plain edition doesn't start any faster with the cache. We hadn't expected that. The reason lies in what its start consists of. It reads a million scans and builds the parcel index. When we cut the data to 1,000 parcels, it was ready in about 140 ms without the cache and in 102 to 124 ms with it, so there is a gain, but it disappears in a start that takes over a second for other reasons. The Spring edition loads the same parcels and also has to load, link, and wire up more than five times as many classes. The cache takes about 0.7 seconds off its start.

The second column improves for both. Early requests run on code that was compiled sooner and with a ready profile, and their median is roughly a third lower. In the last column most of the difference is gone. The cache gives the warm-up curve a lower beginning and nearly the same end.

The rule we take from this is that the cache pays in proportion to how much class loading and profiling it can move into the training run. A framework application has plenty of that. A start that spends its time reading data, opening connections, or filling caches won't change much, so find out what your startup consists of before you add a build step for it. The files aren't small, either: 19.8 MB for the plain edition and 76 MB for the Spring one.

Two details if you try this with Spring Boot. Boot's single executable jar loads the jars nested inside it with a class loader of its own, and the cache is made for the JVM's built-in loaders. When we tried it with the nested jar, JDK 25 took some of the Spring classes from the cache and JDK 27 hardly any. Unpack it first with `java -Djarmode=tools -jar app.jar extract`, as Spring's documentation says, and use the unpacked layout for both runs. And make the training run do real work. We sent it the same mix of requests that it gets later, because a profile from an idle application is a profile of idling. To find out whether your production command line can really use the cache, try it once in a test with `-XX:AOTMode=on`, which makes the JVM refuse to start when it can't. Leave that flag out in production, where a start without the cache is better than none.

> **On JDK 27:** The cache can also hold ready-made heap objects under any collector (JEP 516, since JDK 26). In JDK 25 that part doesn't work with ZGC, so ZGC users gain less from the cache there.

One caution to take into the measuring chapters. When a tool reports 0 B/op for a piece of your code, it has observed one JVM with one profile. The next rejected parcel can change the answer.

# Chapter 7. Memory Outside the Heap

`-Xmx` is usually described as the memory limit of the JVM. It's the limit of the heap. The process around that heap has no limit of its own, and it's the process that the operating system measures, the container runtime kills, and the invoice charges for. Waybill 1.0 makes the point: it runs with `-Xmx512m`, and the scoreboard from Chapter 1 shows a resident set size of 615 MB.

The difference isn't necessarily a leak. A JVM keeps class metadata, compiled code, thread stacks, and its collector's own records outside the heap, and your code or a library may put buffers there as well. The JVM's own accounts show most of this, but not all.

## Reserved, Committed, Resident

**Reserved** memory is a range of addresses that the process has set aside. Nothing stands behind it yet, so it costs almost nothing. **Committed** memory is the part of the reservation that the JVM has asked the operating system to back, and that it may use at any time. **Resident** memory is what actually occupies RAM. The operating system hands out a page of RAM only when it is touched for the first time, so committed memory that was never touched isn't resident. The total over the whole process is the **resident set size**, or **RSS**.

You can see the first two with **Native Memory Tracking** (NMT), the JVM's own bookkeeping of the memory it takes from the operating system. Start the JVM with `-XX:NativeMemoryTracking=summary`, which is part of our standard settings, and ask it while it's running:

```
jcmd <pid> VM.native_memory summary
```

We ran release 1.0 in a Linux container with 1 GB of memory and 2 CPUs, and took this summary 35 seconds after the load began. We've kept the largest lines:

```
Total: reserved=2072846KB, committed=615930KB
...
-            Java Heap (reserved=524288KB, committed=524288KB)
-                Class (reserved=1048767KB, committed=703KB)
                       (  Class space:)
                       (    reserved=1048576KB, committed=512KB)
-               Thread (reserved=110355KB, committed=5307KB)
                       (threads #54)
                       (stack: reserved=110160KB, committed=5112KB, ...
-                 Code (reserved=253956KB, committed=13256KB)
-                   GC (reserved=48277KB, committed=48277KB)
-               Symbol (reserved=1735KB, committed=1735KB)
-   Shared class space (reserved=16384KB, committed=14016KB, ...
-            Metaspace (reserved=65564KB, committed=4828KB)
```

Read the `Total` line first, and in it `committed`, because `reserved` is the number that frightens people without cause. Here 2,024 MB are reserved, in a container that has 1 GB. More than half of that is a single entry, the class space, which reserves 1 GB of addresses by default and has committed half a megabyte. Thread stacks are similar on a smaller scale: 54 threads reserve about 2 MB each and use about 5 MB together. When you hear that Java "takes 2 GB", ask which of the three numbers is meant.

Committed is 601.5 MB: the heap's 512 plus about 90 MB for everything else. So you'd expect a resident size somewhat below 600 MB, since not every committed page has been touched. The operating system says 721 MB.

Within any one range of memory, reserved is at least as large as committed, and committed at least as large as resident. But here the second number comes from the JVM and the third from the operating system. NMT sees only what the JVM itself has allocated, and the operating system sees the whole process. We'll find the missing 120 MB later in this chapter. It isn't the normal overhead of a JVM, either. On macOS, the scoreboard run of the same release had 617 MB committed and 615 MB resident.

## Who Owns What

For each line of the summary, it helps to know what makes it grow.

**Metaspace** holds what the JVM knows about your classes: methods, bytecode, constant pools. `Class`, with its class space, is the part of it that object headers point to. Classes don't leave one at a time. Thomas Stüfe, who works on this part of HotSpot, describes the rule like this: "The allocated Metaspace for a class is owned by its class loader. It is only released when that class loader itself is unloaded, not before" (2019). In a plain service all classes belong to loaders that live as long as the process, so Metaspace grows during startup and then stays level. If it keeps growing, something creates classes or class loaders over and over. Only the class space has a default limit, 1 GB. The rest can grow until the machine is full. Chapter 13 follows such a case.

`Code` is the code cache from Chapter 6 together with some data that the JVM keeps about the compiled methods. It fills while the service warms up and levels off, usually far below the 240 MB that are reserved by default.

`Thread` is mostly stacks. A stack reserves its full size, 1 MB or 2 MB depending on the platform, but only the pages that calls have reached are committed. In our summary that's about 95 KB per thread. You need a lot of platform threads, or very deep call chains, before this line matters.

`GC` is the collector's own data: card tables, remembered sets, marking information. It follows the size of the heap and the number of CPUs, and it's there from the first second. 47 MB for a heap of 512 MB isn't small, and other collectors need less or more.

`Symbol` holds the names of classes, methods, and fields. `Shared class space` is the JDK's archive of preprocessed core classes, a fixed 14 MB in both editions of Waybill. You may also see `Arena Chunk`: blocks of working memory, mostly from the JIT compilers, that have been handed back and wait to be used again. The line comes and goes, so a high value in one snapshot means little.

The stacks of virtual threads aren't in this list. JEP 444 says where they are: "The stacks of virtual threads are stored in Java's garbage-collected heap as stack chunk objects." They grow and shrink with the depth of the calls. A million blocked virtual threads therefore cost you heap, and whatever their frames refer to stays reachable as long as something can still wake the thread. The `Thread` line won't move. `-Xss` limits how deep such a stack can get, but it doesn't set aside any memory for it.

A single summary tells you what is large. To see what is growing, take two:

```
jcmd <pid> VM.native_memory baseline
# ... an hour of normal traffic ...
jcmd <pid> VM.native_memory summary.diff scale=MB
```

The second command prints every category with its change since the baseline. After warm-up, a healthy service shows changes near zero nearly everywhere. NMT itself costs a little memory and possibly a little time. Chapter 9 measures it.

## Direct Buffers

A **direct buffer** is a `ByteBuffer` whose bytes are outside the heap. Network and file code likes them, because the operating system can use them without another copy. You may never have called `ByteBuffer.allocateDirect` yourself and still have hundreds of megabytes of them, allocated by an HTTP client or a server framework.

On the heap there is only a small object, a few dozen bytes, that knows the address of the memory. When the garbage collector finds that object unreachable, a cleaner (Chapter 4) releases the memory behind it. The release of memory outside the heap therefore waits for a collection of the heap, and the heap has no idea how much is at stake. To the collector, a buffer of 100 MB looks like a tiny object.

The JDK has a safeguard for this. It counts the bytes of all direct buffers against a limit, `-XX:MaxDirectMemorySize`, which defaults to the maximum heap size. When an allocation would exceed the limit, the JDK calls `System.gc()` and waits a little, in the hope that the collection releases some buffers. Only if that doesn't help does it throw an `OutOfMemoryError`.

We tested that with a program that paints shipping labels of 40,000 bytes, up to 20,000 of them, each into its own direct buffer. The limit is 64 MB and the heap 256 MB.

```java
// DirectLimit.java
while (painted < LABELS) {
    var label = ByteBuffer.allocateDirect(LABEL_BYTES);
    painted++;
    if (cached) {
        cache.add(new SoftReference<>(label));
    }
}
```

In the first run nothing is cached, so every buffer is garbage as soon as the next one is painted. The log shows the safeguard at work:

```
[0.032s] GC(0) Pause Full (System.gc()) 2M->1M(14M) 1.729ms
[0.038s] GC(1) Pause Full (System.gc()) 1M->1M(8M) 1.753ms
...
[0.078s] GC(10) Pause Full (System.gc()) 1M->1M(8M) 1.441ms
20,000 labels painted, 0 still cached
```

There were eleven full collections, and look at the heap in all but the first: 1 MB before, 1 MB after. If you find a `Pause Full (System.gc())` in the log of a service whose heap is nearly empty, and nobody calls `System.gc()`, direct memory is the first suspect. The pauses are short here because there's almost nothing on this heap. With a few hundred megabytes of live objects, each of them would be a full collection of all that.

For the second run we changed one flag and added `-XX:+DisableExplicitGC`. It's in many old collections of tuning advice, as a protection against libraries that call `System.gc()` for no good reason.

```
[0.004s] Using G1
java.lang.OutOfMemoryError: Cannot reserve 40000 bytes of direct
  buffer memory (allocated: 67080000, limit: 67108864)
1,677 labels painted, 0 still cached
still running
```

The flag has disabled the safeguard. 1,677 buffers of 40,000 bytes are 67,080,000 bytes, and another one doesn't fit under 64 MB. All 1,677 are garbage, but the heap is nearly empty, so no collection ever runs and the JVM never finds out. In a service that uses direct buffers, leave that flag off.

In the third run the flag is gone again and the program keeps its buffers in a cache of soft references:

```
[0.033s] GC(0) Pause Full (System.gc()) 2M->1M(14M) 2.150ms
java.lang.OutOfMemoryError: Cannot reserve 40000 bytes of direct
  buffer memory (allocated: 67080000, limit: 67108864)
1,677 labels painted, 1,677 still cached
still running
```

The message is the same down to the last digit, and the cause is the opposite. This time the collection did run, but it couldn't release anything. Soft references are kept longer the more heap is free (Chapter 4), and this heap has 255 MB to spare. From the collector's point of view there's no emergency. The error message alone can't tell you which of the two situations you're in. The GC log can: a full collection just before the error means that the buffers are still being held.

The last line, `still running`, may surprise you too. We had started all three runs with `-XX:+ExitOnOutOfMemoryError`, and the JVM didn't exit. That flag covers errors raised by the JVM itself, whereas this one is thrown by Java code in the JDK. Our program catches the error. In a server, the request or the thread that hit it would fail, and the process would carry on, failing again with the next label. If you rely on the flag to get a fresh instance after running out of memory, you have a gap here.

When your own code needs memory outside the heap, you can avoid the dependency on the collector. Since JDK 22 the foreign memory API gives such memory an explicit lifetime:

```java
try (Arena arena = Arena.ofConfined()) {
    ByteBuffer label = arena.allocate(40_000).asByteBuffer();
    // ... fill it and write it out ...
}   // the 40,000 bytes are freed here
```

The memory is released at the closing brace, whatever the heap is doing. For a buffer that lives as long as a request, that's a better fit than waiting for a collection. But the safeguard is gone with the dependency: memory from a confined or shared arena isn't counted against `MaxDirectMemorySize`, so that flag won't stop you from allocating too much.

## What a Framework Adds

If you run Spring Boot, your summary looks different. This is the Spring Boot edition of release 1.0 next to the plain edition, with the same heap, the same load, and the same container (and without the plain edition's archive job, which the other doesn't have). Sizes are committed megabytes from NMT, except for the last two rows, which come from the operating system:

| MB | Plain | Spring Boot |
|---|---|---|
| Java heap | 512 | 512 |
| Metaspace and class | 5.3 | 48.7 |
| Code | 14.5 | 39.8 |
| GC | 47 | 48 |
| Threads | 5.1 | 11.6 |
| Symbols | 1.7 | 9.8 |
| Arena chunks | 3.3 | 10.0 |
| NMT itself | 0.8 | 4.3 |
| Shared class space | 13.7 | 13.7 |
| **NMT total** | **606** | **702** |
| **RSS** | **716** | **870** |
| of it, malloc arenas | 109 | 162 |

The Spring edition has loaded 11,284 classes, the plain one 2,001, and it has 104 threads where the plain one has 53. The rest follows from these two numbers. Five to six times the classes mean more metadata, more names, and more methods to compile. (Take the `Code` line as a rough value. Between two runs of the Spring edition it differed by 9 MB, probably because the compilers were still busy.) The heap and the collector's data are practically the same.

In total the framework adds about 95 MB by the JVM's accounts and about 150 MB in RSS, and all of it lies outside the heap. A heap graph won't show the difference, but the container's memory graph will. If you estimate a container size from the heap alone, the estimate will be too small, and for a Spring service it will be further off than for a small one. Most of this is paid once per process, whatever the size of the heap, so it weighs most when the container is small. In Chapter 15 we'll have to find room for it.

## What NMT Cannot See

Back to the missing 120 MB. "NMT tracks only the memory that the JVM or HotSpot VM uses, not the user's native memory", says Oracle's guide to JDK 25. A compression library or a database driver that calls `malloc` in its native code won't appear in any category. Neither do most of the files and libraries mapped into the process; in our run they were about 20 MB of the resident size.

NMT can't see the behavior of the allocator either. When native code asks for memory, the C library's `malloc` doesn't go to the operating system each time. On most Linux distributions that library is glibc, and to keep threads from waiting for each other it manages several separate pools, called **glibc malloc arenas**. Each takes memory in larger pieces and keeps what has been freed for later. NMT counts the bytes the JVM requested. It has no category for what the allocator holds on top of that.

On Linux you can list a process's memory regions in `/proc/<pid>/smaps` and pick out the arenas. In our container there were 55 of them, with 111 MB resident, while NMT knew of about 15 MB that the JVM had requested through `malloc`. That accounts for most of the gap. The size is tied to our environment, in particular to a memory setting of the virtual machine that Docker runs in. On your hosts it may be far smaller. Chapter 15 covers the cause, how to check your own hosts, and what to do about it.

The word "arena" has now appeared in three senses: the `Arena Chunk` line in NMT, the Java class `java.lang.foreign.Arena`, and the malloc arenas of the C library, which NMT doesn't know about. When a blog post recommends limiting arenas, it means the third.

```mermaid
flowchart TB
  P["Process: resident set size"] --> H["Java heap<br/>limited by -Xmx"]
  P --> N["JVM native memory<br/>visible in NMT"]
  P --> U["Not in NMT"]
  N --> N1["Metaspace, code,<br/>thread stacks, GC data"]
  N --> N2["Direct buffers"]
  U --> U1["malloc arenas,<br/>native libraries,<br/>mapped files"]
```
Figure 1. A map of process memory. The right-hand branch explains why RSS can exceed NMT's committed total.

Read as a sum, the map says that a process is the heap, plus the JVM's native memory, plus direct buffers, plus whatever malloc, native libraries, and mapped files hold. Some of these terms have a flag that limits them, and some you can only measure. Chapter 15 turns the sum into a budget that fits a container.

## Explaining Your Own Gap

Take a service you run, note its `-Xmx` and its RSS, and account for the difference in this order:

1. Turn on NMT in a test environment and take a summary under load, after warm-up. Is the heap fully committed? If `-Xms` is lower than `-Xmx`, start from the committed heap.
2. Add up the JVM's lines: Metaspace and class, code, threads, GC. Is any of them larger than in our table for no reason you can think of?
3. Look for direct buffers. The JVM publishes their count and total as the `java.nio` buffer pool MXBeans, and Micrometer, the metrics library that Spring Boot uses, as `jvm.buffer.memory.used`. Compare the total with the limit. NMT lists them under `Other`, together with memory that doesn't go through this count, such as that of a confined `Arena`. If `Other` is much larger than the pool, look for a library that allocates that way.
4. Subtract NMT's committed total from RSS. If what's left is more than some tens of megabytes, it belongs to the allocator, to native libraries, or to mapped files. The true share of these can be larger than the difference, because committed memory that was never touched isn't in RSS.
5. Repeat it an hour later, with a baseline. A large value that stays the same is a cost. One that grows is a question for Chapter 13.

### Key Points

- `-Xmx` limits the heap. RSS is what the process costs, and it can be larger than everything the JVM has committed.
- Reserved memory costs next to nothing. Read NMT's `committed` column, and compare it with RSS.
- Direct buffers are freed when their small heap objects are collected. `Pause Full (System.gc())` with a nearly empty heap is their signature.
- `DisableExplicitGC` turns off the safeguard that direct buffers rely on, and `ExitOnOutOfMemoryError` doesn't react when their limit is reached.
- Framework overhead is mostly classes and threads. It lies outside the heap, where a heap graph won't show it.

# Chapter 8. Measuring Performance

Say your dashboard shows a p99 of 40 ms, and it has been green all week. Then a customer writes that the tracking page took several seconds, more than once, and sends screenshots. You look at the graph again. It hasn't changed. One of you must be wrong, and it's easy to suspect the customer's network.

Both can be right. A percentile is computed from the requests that were measured, and it's possible to measure tens of thousands of requests while leaving out exactly the ones that suffered. The same thing happens on a smaller scale with benchmarks, where a number can be precise to the third decimal and describe work that the compiler removed. The rest of this book changes code and settings and claims that things got better. Before we do that, we need to know which numbers deserve belief.

## What an Average Leaves Out

Imagine a service that answers in 0.4 ms, except that 4% of its requests get caught behind a pause and wait 100 ms on average. The mean is about 4.4 ms. No request took 4.4 ms. The typical one was ten times faster and the unlucky ones more than twenty times slower, and from the mean you can't tell that there were two groups.

A **percentile** keeps them apart. A p99 of 100 ms says that 99% of requests took at most that long, and it leaves open how bad the last 1% was. That's why we print several: p50 for the usual case, p99 and p99.9 for the tail, and the maximum. A percentile also needs enough requests behind it. The p99.9 of 1,000 requests is a statement about one request.

A tail of one percent sounds negligible until you count how often a user meets it. If a page is assembled from 100 calls to servers, and each call has a 1% chance of taking longer than a second, then 1 − 0.99^100, or 63%, of the pages take longer than a second. That's arithmetic, with the assumption that the calls are independent. Jeffrey Dean and Luiz André Barroso also reported a measurement from a Google service in "The Tail at Scale" (2013): the p99 of a single server was 10 ms, and the p99 for all of the servers of one request to finish was 140 ms. The slowest calls set the pace of the page, so for a service at the bottom of such a tree the p99 is nearly the everyday case.

## The Requests Nobody Sent

Now to the dashboard and the customer. We can reproduce the disagreement. We start Waybill 1.0 and freeze the whole process for 200 ms every five seconds, using a signal from outside, for 30 seconds. That gives six pauses of known length, which a good measurement should find. (The server runs with `-Xmx512m` and otherwise default flags; the pauses that matter here are the ones we add.)

We measure with two load generators that send the same mix of requests at nearly the same rate. The first is a **closed loop**. It has ten clients, and each one sends a request, waits for the answer, thinks for 10 ms, and sends the next. Many load tools work this way by default. The second is an **open loop**. It has a timetable with a request due every 1.25 ms, 800 per second, and it measures each request from the time it was *due*. If the server or all connections are busy, the request waits in line and the clock is already running. All times are in milliseconds:

| | p50 | p99 | p99.9 | max |
|---|---|---|---|---|
| Closed loop, no pauses | 0.52 | 4.05 | 8.00 | 12.81 |
| Closed loop, pauses | 0.47 | **4.23** | 213.63 | 220.93 |
| Open loop, no pauses | 0.32 | 2.52 | 5.37 | 9.11 |
| Open loop, pauses | 0.31 | **165.12** | 208.13 | 218.75 |

By the closed loop's p99 the pauses might as well not exist. The open loop says that one request in a hundred waited more than 165 ms. It was the same server with the same pauses.

You can check with pencil and paper who is right. The server stands still for 200 ms out of every 5 seconds, which is 4% of the time. Requests arrive evenly, so 4% of them arrive during a pause: 160 in each, 960 of 24,000 in all. They wait anything between 200 ms, if they arrived at the beginning of the pause, and nothing, if they arrived at its end. The slowest quarter of these 960 waited more than about 150 ms, and a quarter of 4% is 1% of all requests. A p99 of 150 ms or a bit more is what this server really delivers.

```mermaid
flowchart TB
  S["Server stops for 200 ms"] --> C["Closed loop:<br/>10 clients, each waiting<br/>for its one answer"]
  S --> O["Open loop:<br/>160 requests come due<br/>and are timed from then"]
  C --> C2["10 slow samples<br/>per pause"]
  O --> O2["160 slow samples<br/>per pause"]
```
Figure 1. The same pause seen by two load generators. The closed loop stops asking while the server can't answer.

What happened to the 160 requests in the closed loop? All but ten were never sent. When the server froze, each of the ten clients had at most one request on its way, waited for the answer, and asked nothing in the meantime. Each pause therefore left ten slow samples, 60 of 23,270 in total, or 0.26%. That's too few for a p99 to notice. It isn't invisible everywhere, since the p99.9 and the maximum in the table do show the pauses. But p99 is what many dashboards and service agreements look at.

Gil Tene named this effect **coordinated omission**. Leaving out samples is harmless if they're left out at random. Here the load generator leaves them out exactly when the server is slow, because it has coordinated itself with the server by waiting.

Your production monitoring can have the same blind spot. A timer inside the service starts when a thread picks up the request. While the process is stopped, no thread picks up anything. The requests wait in the operating system's socket queue, and when the timer finally starts, the wait is already over and has gone unrecorded. Kirk Pepperdine describes this in "Is your reported p99 wrong?" (2023). So 40 ms on the dashboard and seconds for the customer can both be honest numbers, taken at different doors.

In load tests, use a tool that sends at a constant rate and measures from the intended start, such as wrk2. In production, also measure from outside, at the load balancer or in the client, and look at how long the JVM was stopped, which the GC and safepoint logs record without any such bias. (They record the JVM's own pauses. A freeze from outside, like the one in our experiment, isn't in them.) There's one exception. If your real clients form a closed loop, like a fixed set of batch workers that each wait for a result, then a closed-loop test describes them correctly.

This is why Chapter 1 defined latency from the moment a request should have started, and why the scoreboard is measured with an open loop.

## Wrong in the Same Way Every Time

It helps to have separate words for the ways in which a measurement can fail.

**Resolution** is the smallest difference that the instrument can show. `System.nanoTime()` returns nanoseconds but doesn't tick once per nanosecond. In 2014 Shipilëv found, on the Linux machine he used, that "you are unable to get a direct measurement of anything shorter than 30 ns". To measure something faster you have to time many repetitions and divide.

**Precision** is how closely repeated measurements agree. **Accuracy** is how close they are to the truth. When we ran the closed loop above a second time, its p99 was 7 ms instead of 4. The two runs agree well enough, and both are more than twenty times below the 150 ms that we worked out by hand.

That kind of error is called **bias**, and repeating the measurement does nothing against it. Noise averages out, while bias stays and even gains credibility as the results agree. Its sources can be absurdly remote. Mytkowicz and others showed in 2009 that the size of an unused environment variable changed the speed of a program, sometimes by a third. (They worked with C programs, so don't apply their numbers to Java.) Their remedy carries over: vary the things that shouldn't matter, such as the order of the runs, the machine, or the process, and see whether your conclusion survives.

A plainer source of bias is the measuring program itself. In a performance puzzle that Pepperdine published in 2025, most of the time went into reading the input through an unbuffered stream, and hardly any into the algorithm that people were trying to improve. Before you compare two versions of anything, profile the test once and make sure the time is spent in the thing you want to compare.

## Benchmarks That Look Fine

A **microbenchmark** measures a small piece of code on its own, and on the JVM that's surprisingly hard. The compiler from Chapter 6 doesn't know that you want to time a calculation. It knows only that the result isn't used, and that the fastest way to compute an unused result is not to.

JMH, the benchmark harness of the OpenJDK project, exists to deal with this. It starts a separate JVM for the measurement, runs warm-up iterations before it counts anything, times many calls at once, and consumes whatever your method returns, so that the compiler has to produce it. That last point depends on you. Here is the check digit of a tracking number, measured in three ways:

```java
// BenchmarkTraps.java
static int checkDigit(long id) {
    int sum = 0;
    for (int i = 0; i < 12; i++) {
        int digit = (int) (id % 10);
        sum += i % 2 == 0 ? 3 * digit : digit;
        id /= 10;
    }
    return (10 - sum % 10) % 10;
}

@Benchmark public void digitDropped()  { checkDigit(id); }
@Benchmark public int digitReturned()  { return checkDigit(id); }
@Benchmark public int digitConstant()  { return checkDigit(SAME_ID); }
```

For comparison we did the same with a second calculation, the distance between two hubs, which has no loop, and with an empty method:

| Benchmark | ns/op |
|---|---|
| `empty` | 0.31 |
| `distanceDropped` | 0.34 |
| `distanceReturned` | 3.91 |
| `digitDropped` | 2.88 |
| `digitReturned` | 15.05 |
| `digitConstant` | 13.62 |

Start with the distance. With its result dropped, it costs as much as an empty method. The calculation is gone, and the number is so small that you'd notice. That's why `empty` belongs in the table: it shows what nothing costs on this machine.

`digitDropped` is the dangerous one. It says 2.88 ns, for a loop over twelve digits with divisions. A little fast, perhaps, but nothing about it looks broken. The true cost is five times as much. C2 evidently removed part of the work here and not all of it, so the trap left no trace in the result. A zero makes you look for the mistake. A plausible number goes into the slides.

`digitConstant` warns about the opposite end. Its argument is a `static final`, so the compiler knows the input and could calculate the answer once, at compile time. By default it didn't, as 13.62 ns shows. When we raised a single compiler limit (`-XX:LoopUnrollLimit=1000`), it did, and the benchmark dropped to 0.31 ns. You can't rely on seeing this trap, and you can't rely on being spared by it. Read inputs from fields of the benchmark's state object, and return or consume every result.

### The Same Code, Another JVM

JMH's other habit that people like to switch off, because it takes time, is running several **forks**, meaning several fresh JVMs one after the other. Here are five forks of a benchmark that renders one small tracking page:

| Fork | ns/op | B/op |
|---|---|---|
| 1 | 161.2 | 1,600 |
| 2 | 162.8 | 1,600 |
| 3 | 166.0 | 1,600 |
| 4 | **177.6** | **1,648** |
| 5 | 164.3 | 1,600 |

Fork 4 wasn't just disturbed by another process. It allocated 48 bytes more for each page, in every one of its iterations, and even its fastest iteration was slower than the average of any other fork. The class file, the machine, and the flags were the same, and the JIT compiler still arrived at different code. (Why the 48 bytes, we haven't found out.) Had we run only this fork, more iterations would have made us more certain of the wrong number. In a second round, all five forks agreed on 1,600 bytes.

Forks *can* differ, then, though often they don't: the five forks of `digitReturned` were within a few tenths of a nanosecond. You find out only by running them. Georges, Buytaert, and Eeckhout made this case in 2007 for whole Java programs, and their advice is still good. Report the mean over several JVM runs with a confidence interval, and if two intervals overlap, don't announce a winner. Read the single iterations before you average them, too. Barrett and others (2017) found that across seven virtual machines, HotSpot among them, only 30.0–43.5% of the combinations of VM and benchmark reliably warmed up to a steady peak.

The bytes column has another use. `-prof gc` adds B/op to any JMH benchmark, and it's far steadier than time. The averages of the ten forks in the two rounds range from 161 to 178 ns, while nine of the ten agree on the byte. When this book compares two ways of writing the same code, it looks at B/op first and mentions time with caution. The tenth fork is a reminder that even B/op is a result of compilation and isn't fixed by the source.

Even a careful microbenchmark answers a small question. It tells you what a method costs when nothing else is going on. Whether that method matters to your service is a question for the profiler, in the next chapter.

## Rules for the Rest of the Book

When we compare two versions of Waybill from now on, we follow five rules, and we suggest them for your own comparisons too.

1. Write down what was held constant: the request rate and mix, the heap size, the JDK build, the machine. A latency without its load, or a GC cost without its heap size, can't be compared with anything.
2. Send at a constant rate and measure from the due time. Print p50, p99, p99.9, and the maximum.
3. Report CPU time beside elapsed time. A collector or a pool of threads can hide a lot of work on idle cores. Blackburn and others give an example from the DaCapo suite (2025, JDK 21): for the `cassandra` workload with G1, the overhead in elapsed time was below about 10% at twice the minimum heap, and the overhead in CPU time was still 60% at three times the minimum. On a laptop those cores are free. In a container they're your limit.
4. Repeat in new processes, in a different order, and believe a difference only if it points the same way every time.
5. Check the harness first. Make sure that the load generator keeps up, that nothing else is running, and that the benchmark does the work it claims to do.

The scoreboard follows them. We ran all its releases in three rounds, each in another order, and we print one round rather than the best values of all three. In those rounds the allocation rate, the heap after GC, and the number of pauses hardly moved. You can take them at face value. Total pause time and CPU time varied, but always in the same direction between the first release and the last, so we'll describe the direction and leave the exact ratio alone. The p99.9 of the tracking page changed so much from run to run that it supports a claim for a single step, from release 1.1 to 1.2, and for no other. Where we can't tell a result from noise in the chapters ahead, we'll say so.

# Chapter 9. Profiling CPU, Time, and Allocation

In 2010 Todd Mytkowicz and three colleagues gave seven Java benchmarks to four well-known profilers and asked each one for the hottest method. The four agreed on three of the seven programs. On the other four, the method you'd have spent the week on depended on which tool you happened to own.

The study is old (HotSpot 1.6), and the tools have improved. In 2023 Humphrey Burchell and others repeated the exercise with six profilers on HotSpot 17. All six named the same hottest method in 3 of 14 benchmarks, but async-profiler, JDK Flight Recorder, and Honest Profiler agreed with each other in 12 of 14. That is better, though still not good enough to act on a percentage without asking where it came from.

We'll use two of those tools, JDK Flight Recorder (JFR) and async-profiler, on Waybill 1.0. Two questions run through the chapter: which kind of profile answers what you're asking, and what does its 100% stand for?

## Choosing a Profile for the Symptom

A sampling profiler interrupts the program at intervals, writes down the stack it finds, and counts. Everything depends on when it interrupts. A CPU profile takes a sample after a thread has used a certain amount of processor time, so a method that computes shows up and a method that waits does not. A wall-clock profile samples threads at fixed intervals whether they are running or not, so it shows where time passes. An allocation profile samples after a certain number of allocated bytes. (There is a fourth kind, for lock contention, which you'll want when threads queue for a monitor or a `ReentrantLock`.)

The difference is easiest to see in a program that does two things. Ours has eight handler threads. Each request computes 200 arrival estimates and then waits 80 ms for a courier's API, played here by `Thread.sleep`. We profile it twice with async-profiler and give each sample to the first `waybill` method we meet when we walk down from the top of the stack.

| First `waybill` frame | CPU profile | Wall clock, handler threads |
|---|---|---|
| `ListEtaEstimator.estimate` | 98.9% | 15.7% |
| `askCourier` (waiting) | 0.2% | 84.3% |

Both columns are right. If the bill for CPU is too high, the estimator is the place to work, and nothing you do to `askCourier` will help. If the user is waiting too long, the estimator hardly matters. Open a CPU profile to explain slow requests, and you may well optimize the estimator without anybody noticing.

The wall-clock column needed one more step. A wall-clock profile samples every thread in the process, and most threads in a JVM are idle most of the time. Before we filtered, 75.0% of the samples had no `waybill` frame at all: they were compiler threads, collector threads, and others with nothing to do. The option `-t` splits the profile by thread, and we counted only the eight that handle requests.

```mermaid
flowchart TB
  S["What is the symptom?"]
  A["CPU is busy"]
  B["Slow, but the<br/>CPU is idle"]
  C["GC runs often"]
  A1["CPU profile"]
  B1["Wall-clock profile,<br/>request threads only"]
  C1["Allocation profile,<br/>counted in bytes"]
  D["Ask: 100%<br/>of what?"]
  S --> A --> A1 --> D
  S --> B --> B1 --> D
  S --> C --> C1 --> D
```
Figure 1. From the symptom to the profile. This is step 2 and step 3 of the diagnostic loop.

## Starting with a Flight Recording

JFR is part of the JDK, so it is the tool you can count on finding on a production machine. It records events into a ring of buffers inside the JVM: collections, sampled stacks, sampled allocations, compilations, and many others. You can start it on a running process and look at the file without a graphical tool.

```
jcmd <pid> JFR.start name=page settings=profile duration=60s \
    filename=page.jfr
jfr view --width 78 gc-pauses page.jfr
jfr view --width 78 allocation-by-class page.jfr
jfr view --width 78 hot-methods page.jfr
```

The recording is written when the 60 seconds are over, into the working directory of the process you're recording.

Two sets of settings come with the JDK. In JDK 25, `default` samples running Java threads every 20 ms and takes up to 150 allocation samples a second. `profile` halves the interval and doubles the allocation samples. Use `profile` for a minute when you're investigating, and `default` for a recording that stays on.

The three views below come from Waybill 1.0 under the usual 1,000 requests per second, recorded with `default`. The first is the summary of the pauses.

```
GC Pauses
Total Pause Time: 174 ms
Number of Pauses: 58
Median Pause Time: 1.69 ms
P99 Pause Time: 9.54 ms
Maximum Pause Time: 9.54 ms
```

Read the total first, against the length of the recording. This one covers about 42 seconds, so the application stood still for 0.4% of it. Then compare the maximum with the latency you promised. A bad version of this screen has a total of several percent, or a maximum in the hundreds of milliseconds far away from the median, which usually means that a different kind of pause is hiding among the ordinary ones. One caution about this file: we started the recording together with the JVM, so it includes loading 200,000 parcels and warming up. Don't compare it with the 26 pauses on Chapter 1's scoreboard, which counts only the 30 measured seconds.

```
                             Allocation by Class

Object Type                                               Allocation Pressure
--------------------------------------------------------- -------------------
java.lang.Object[]                                                     25.61%
byte[]                                                                 25.16%
java.lang.Integer                                                      15.58%
...
```

`byte[]` and `Object[]` are near the top of almost every such list, because they are what strings and collections are made of. The row worth stopping at is the third. Waybill keeps no lists of numbers in its domain model, yet a sixth of the sampled allocation is boxed integers. Some code is turning an `int[]` into objects. Leave the lower rows alone: in two identical runs `HashMap$Node[]` was 10.2% once and 0.8% the other time.

```
                      Java Methods that Execute the Most

Method                                                        Samples Percent
------------------------------------------------------------- ------- -------
java.util.ComparableTimSort.binarySort(...)                        53  15.77%
java.lang.Integer.compare(int, int)                                28   8.33%
java.util.ComparableTimSort.mergeLo(int, int, int, int)            25   7.44%
java.util.ComparableTimSort.mergeHi(int, int, int, int)            24   7.14%
kotlin.collections.ArraysKt___ArraysKt.toList(int[])               24   7.14%
...
```

Here the second column matters more than the third. The whole view rests on 336 samples, so a row with five would be noise. Together the rows say that the service spends its Java time sorting, and it sorts `Integer` objects. The view shows the method at the top of each stack and leaves out who called it, which is why no `waybill` name appears. To find the caller we need the stacks.

## Reading a Flame Graph

async-profiler is a separate download that attaches to a running JVM on Linux and macOS. It draws the stacks as a flame graph.

```
asprof -e cpu -d 30 -f cpu.html <pid>
asprof -e wall -t -i 50ms -d 30 -f wall.html <pid>
asprof -e alloc --total -d 30 -f alloc.html <pid>
asprof -e cpu -d 30 -o collapsed -f cpu.collapsed <pid>
```

The first three write HTML pages. With `--total` the allocation profile counts bytes; without it, samples. The last command writes text, one line per distinct stack with its count, which is easy to filter with the tools you already have.

![Figure 2. CPU profile of Waybill 1.0 under load, 719 samples. Redrawn for the page: thread-pool and HTTP plumbing frames and anything under 0.4% are left out. The widths are the real sample counts.](images/ch09-flame-graph.png){alt="Flame graph of Waybill 1.0. The widest tower, 44% of the samples, is ListEtaEstimator.estimate, and nearly all of it is sorting."}

Each box is a method. The box below it is its caller, the boxes above it are what it called, and its width is the share of samples in which it was on the stack. Start at the bottom and look for the widest tower. In Figure 2 that is `Routes.trackingPage` on the right, with 46% of the samples. Climb it, and at each level ask where the width goes. Almost all of it passes through `ListEtaEstimator.estimate`, which has 44%, and from there into `CollectionsKt.sorted` with 39%. So nearly nine tenths of the estimate is sorting.

Then look at the top edges. A box with nothing above it was running its own code when the sample was taken. A wide flat top is a method that is expensive in itself. A tower that splits into many thin columns has its cost spread over many callees, and the place to act is lower down, at the method that asked for all of it. Here that is `estimate`: we won't make the JDK's sort much faster, but we can stop sorting a thousand objects to answer with two numbers.

The gray and pale towers on the left deserve a look too. About a fifth of the samples are JVM threads, most of them the collector's. The two towers that end in `kevent` belong to the thread in the HTTP server that waits for sockets. They are probably wider than they should be. On macOS async-profiler's CPU mode uses a timer whose signals, according to its own documentation, "are often biased towards system calls."

### The Horizontal Axis Is Not Time

It is natural to read a graph from left to right as a sequence. A flame graph has none. We checked this with a program that sorts for four seconds, parses scans for four seconds, and sorts again for four, and we profiled ten seconds of it.

The graph has one box for sorting, at 56.0%, and one for parsing, at 35.9%, and parsing stands on the left. The two separate stretches of sorting were merged because their stacks are the same, and `parseScan` comes before `sortTrips` because p comes before s. If your question is about when something happened, you need a tool that keeps timestamps, and JFR events do.

## 100 Percent of What?

Now we put the two tools side by side. For 22 seconds both watched the same run of Waybill 1.0, and we counted the first `waybill` frame in each sample.

| First `waybill` frame | JFR | async-profiler |
|---|---|---|
| `ListEtaEstimator.estimate` | 69.6% | 44.2% |
| `BufferedManifestExporter`, both frames | 14.1% | 0.3% |
| `Routes.lambda$guard$0` (writes the response) | 0.0% | 5.1% |
| no `waybill` frame | 4.5% | 46.9% |
| samples | 313 | 719 |

They agree on the largest item and disagree wildly on how large it is. The row without a `waybill` frame explains most of it. The `hot-methods` view is built on `jdk.ExecutionSample`, and the text of JEP 509 says what that event covers: "It only samples threads that are currently executing Java code and not native code called from Java code." Collector threads, compiler threads, and system calls aren't in its 100%. async-profiler samples CPU use of the whole process, and its 100% includes them. Leave out the samples without a `waybill` frame on both sides, and the two figures for the estimator become 73 and 83%, which no longer looks like a contradiction. The exporter's row stays far apart even then, and we don't know why.

So the JFR figure means "70% of the samples taken in Java code." For the share of the service's CPU, async-profiler's denominator is the useful one, with a margin. In a second run on the same laptop it gave 29% instead of 44, and we don't know why the two runs differ so much. "Between about 30 and 45%" is what we can say.

A profile makes a prediction that can be checked. If the estimator uses between 30 and 45% of the CPU, a version that needs far less should lower the bill by nearly that much. Mytkowicz and his coauthors call a profile *actionable* when changing the hot method changes the run time as the profile predicted. The test needs no knowledge of how the profiler works. Chapter 11 replaces the estimator, together with the page renderer, and the CPU for 30 seconds of load falls from 7.4 to 5.1 seconds, a little under a third. In most of our other pairs of runs the drop was nearer a quarter. The renderer has a part in the saving, and the new estimator still has to sort, so this doesn't measure the old one's share exactly. But it agrees with the low end of async-profiler's range, and it is far from what 70% would have promised.

JDK 25 also has an experimental sampler that counts CPU time, `jdk.CPUTimeSample`. It is for Linux only and off by default.

## Allocation Profiles Rank Bytes

Allocation profilers have a denominator too, and it is bytes. We wrote a program whose allocations we know exactly. In each round it makes 1,000 small records of 24 bytes, 20 arrays of 4,016 bytes, and one array of 200,016 bytes.

| | Share of objects | Share of bytes | JFR | async-profiler |
|---|---|---|---|---|
| `Tick` (24 B) | 97.9% | 7.9% | 9.4% | 8.9% |
| `int[]` (4,016 B) | 2.0% | 26.4% | 35.5% | 29.7% |
| `byte[]` (200,016 B) | 0.1% | 65.7% | 55.1% | 61.5% |

The rankings by count and by bytes are exact opposites, and both tools follow the bytes, with an error of up to about ten points. The method that creates 98% of the objects comes last.

Usually bytes are what you want. The young generation fills by bytes, so the number of collections depends on them. But some costs go with the number of objects: each one has a header to write and a constructor to run. To estimate that number, divide: async-profiler attributed 29.5 billion bytes to `Tick`, and at 24 bytes each that is 1.23 billion objects in 12 seconds. The program really made about 1.25 billion in that time. The division works because we know the size of a `Tick`, which is what Chapter 2 was for. Don't take the count from the profiler's `samples` column. It is the bytes divided by the sampling interval.

## Finding Your Own Code in a Deep Stack

Waybill's stacks are short because there is little below our code. In a framework the picture is different, so here is the same question asked of the Spring Boot edition, release 1.0. The stack responsible for the most allocated bytes is 61 frames deep:

```
asprof -e alloc: the stack with the most bytes, by layer
   4 waybill
   4 Kotlin reflection
  20 Spring
  24 Tomcat
  10 JDK
waybill frames, counted from the bottom:
  57: waybill/spring/ParcelController.page
  58: waybill/spring/ParcelService.trackingPage
  59: waybill/spring/ParcelService.eta
  60: waybill/eta/ListEtaEstimator.estimate
```

(The layers add up to 62 because async-profiler puts the allocated class on top as one more frame.)

If you open the flame graph of such a service, you see Tomcat for most of the height of the screen and may conclude that Tomcat is the problem. JFR's `allocation-by-site` view goes wrong in the other direction. Its top eight rows are all JDK methods, led by `Integer.valueOf` with 32%, which is correct and still doesn't tell you where to go.

Counting by the first frame in our own package gives the answer:

| First `waybill` frame | Share of bytes |
|---|---|
| `ListEtaEstimator.estimate` | 45% |
| manifest export (three methods) | 38% |
| no `waybill` frame | 11% |
| everything else | 6% |

The framework fills the picture, but only about a ninth of the bytes come from stacks we don't appear in.

async-profiler can apply the filter while it records: `-I 'waybill/*'` keeps only the stacks that contain a matching frame. It makes a readable graph, and it changes the denominator again. The estimator goes from 45 to 51% without allocating one byte more. A package filter also keeps the framework's work that your code caused, such as the cache interceptor wrapped around one of your methods, and it drops what the framework does around your code. Note the unfiltered total once before you start to filter.

## Where Profiles Mislead

### Samples Taken at Convenient Places

Mytkowicz and his coauthors found one cause behind the disagreements of 2010. A fair profiler, they write, "should sample all points in a program run with equal probability." The four they tested could look at a thread only when it reached a safepoint, one of the places from Chapter 6 where compiled code checks whether it should stop. Compilers move and remove those checks as they optimize, so samples piled up where a check was left instead of where the time went. This is called *safepoint bias*.

async-profiler doesn't wait for safepoints. JFR's sampler was redesigned in JDK 25, and the author of that redesign is careful about what it achieves: "Our new approach does not entirely avoid safepoint bias" (JEP 518).

### Inlined Code and the Wrong Name

After inlining, one piece of machine code contains several methods, and the profiler needs a map from addresses back to source. By default the compiler records that map mainly at safepoints, and a sample that falls in between goes to a nearby place that is on record. The program below has one hot method that gets inlined into a loop.

```java
// InlinedHotSpot.java
static long invoice(long[] ids, int[] grams) {
    long total = 0;
    for (int i = 0; i < ids.length; i++) {
        total += postage(grams[i]);
        total += checkDigit(ids[i]);
    }
    return total;
}
```

We recorded it with JFR twice, without and with `-XX:+DebugNonSafepoints`, the option that makes the compiler write a denser map.

| `hot-methods` | Without the option | With the option |
|---|---|---|
| `invoice` | 99.85% | 9.86% |
| `checkDigit` | not listed | 89.52% |
| `postage` | not listed | 0.39% |

Without it the profile accuses the caller. You'd study the loop in `invoice` and never open `checkDigit`. We built this program to show the effect, and most code won't be hit so hard. Still, Burchell and Stefan Marr reported something similar in 2025 for real benchmarks, on JDK 21 with the Graal compiler: without the option, JFR found 7 of 12 methods they had slowed down on purpose. The option is off by default in both JDK 25 and JDK 27, so all our settings since Chapter 1 include it:

```
-XX:+UnlockDiagnosticVMOptions -XX:+DebugNonSafepoints
```

Set it when the JVM starts. async-profiler requests the same information when it attaches, but that can't help the methods that were compiled earlier.

When the decision is expensive, ask a second tool. Running the same one twice is no substitute: JProfiler was among the most consistent with itself in the 2023 study and the least accurate in the 2025 one.

## What It Costs to Keep Watching

The most useful recording is the one that was already running when the incident began. A bounded one takes a single option:

```
-XX:StartFlightRecording=filename=app.jfr,settings=default,\
maxsize=250m,maxage=1h
```

(Write it on one line.) The file stays empty until the JVM exits. To look at the recording during an incident, copy it out with `jcmd <pid> JFR.dump filename=incident.jfr`. (The `default` settings leave out one thing you may miss in Chapter 12, the allocation stacks of old objects. Only `profile` records them.)

Oracle's troubleshooting guide says the overhead is "very low, less than 1%," without saying under what conditions. We wanted to check that on Waybill's page code, and our first attempt is worth describing because it failed.

We started one JVM without JFR and one with it, and counted pages rendered per second. The JVM with JFR was faster. We repeated it in a different order, and it was faster again. Both times we had also started a third JVM with JFR on and every event switched off, so that it recorded nothing, and that JVM was the fastest of all: more than 49,000 pages per second against fewer than 39,000 without JFR. A recorder that records nothing can't be what we were measuring. Starting the JVM with JFR changes something else about the run, and we don't know what. It is the bias of Chapter 8 in our own data.

The second design used one JVM, already warm, with recordings switched on and off every four seconds, and compared each stretch with its neighbors:

```
off           38,654 pages/s
JFR default   38,680 pages/s
off           38,692 pages/s
JFR profile   38,130 pages/s
off           38,700 pages/s
JFR default   38,515 pages/s
off           38,633 pages/s
JFR profile   38,511 pages/s
...
```

This is the quietest of five runs. Over all five, the median change was minus 0.5% for `default` and the same for `profile`, about the size of the difference between two stretches with JFR off. That is consistent with Oracle's sentence without proving it, and it covers one CPU-bound loop. Our advice is to keep a bounded `default` recording on and to measure it once under your own load. In a small container, also give it room in the memory budget. Chapter 15 has a run where it had none.

For native memory tracking (NMT) we can say less. It can't be switched on in a running JVM, so the better design isn't available, and two identical fresh JVMs already differed by up to 7%. Oracle's guide states a "5% -10% performance overhead." Andrei Pangin, the author of async-profiler, called that "definitely a large overestimation" in 2022. We couldn't show a cost, and we couldn't show there is none. The `summary` level stays on in our settings because Chapter 7 showed what it is worth.

## Two Leads

Waybill 1.0 has now given us two leads. One is this chapter's tower of sorting, which turns a list of travel times into two numbers. The other was on the first scoreboard: 200 MB still in the heap after every collection, for 10 MB of data. The heap comes first, because Chapter 4's curve says every later collection gets cheaper when there is less to keep.

### Key Points

- Pick the profile by the symptom: CPU for a busy processor, wall clock on the request threads for slow requests, allocation for frequent collections.
- Before you quote a percentage, find out what the 100% contains. JFR's `hot-methods` counts samples in Java code; async-profiler's CPU mode counts the whole process.
- Allocation profiles rank by bytes. Divide by the object size when the number of objects is what matters.
- In a framework, count by the first frame from your own package.
- Turn on `DebugNonSafepoints`, use a second tool for expensive decisions, and check that the fix returned what the profile predicted.

# Chapter 10. Writing Memory-Efficient Java and Kotlin

The parcel company has signed a large customer, and from March on Waybill will track 400,000 parcels instead of 200,000. Does the service need twice the memory?

On release 1.0 the arithmetic is unpleasant. The index takes 143.9 MB for 200,000 parcels, so twice the parcels take about 288 MB. In a 512 MB heap that leaves too little of the headroom that Chapter 4 showed the collector needs, and the obvious answer is a bigger pod, or two. But Chapter 2 also found that only 6.9% of those 143.9 MB is the parcels' data. Before we buy memory for twice the overhead, it's worth finding out how much of the overhead has to be there.

A smaller live set pays twice. The process needs less memory, and the collector, whose work grows with what survives, has less to do and more room to do it in. The order of work is the same as for any other optimization: find the biggest item, change one thing, and measure again.

## Finding the Biggest Item

On a running service, the first question goes to the class histogram from Chapter 2, `jcmd <pid> GC.class_histogram`. The full collection it runs beforehand stops the service for a moment, and it means that the counts describe live objects. (The option `-all` skips it.) In a service with a framework the first screen is full of classes you didn't write, so scan down to the first class from your own package and note its count. That count is the ruler for all the other rows.

The table below has the same shape but covers only the index, because JOL counted it by walking from the index object. These are the 143.9 MB of `NaiveIndex`.

| Class | Objects per parcel | MB |
|---|---|---|
| `byte[]` | 6 | 29.0 |
| `String` | 6 | 27.5 |
| `Instant` | 5 | 22.9 |
| `Scan` | 5 | 22.9 |
| `Object[]` (inside the lists) | 1 | 10.7 |
| `HashMap` | 1 | 9.2 |
| map nodes, `NaiveParcel`, `ArrayList`, `Integer`, table | 4 | 21.8 |

The two columns ask different questions. Megabytes tell you where to look. Objects per parcel tell you whether something is wrong there, because you know what a parcel should contain. Six strings are odd. A parcel has one tracking number, so the other five must be the hub codes of its five scans. The company has 120 hubs, and the index holds a million copies of their names. They came in as text, one line per scan, and the parser made a new `String` for each line, as parsers do.

A `String` in a histogram never tells you what it says or who owns it. Dividing by the number of your entities often does.

Before changing the code, write down what the change should return. Chapter 2 gives us the sizes: a `String` is 24 bytes and the array behind a six-letter hub code another 24. Five of each make 240 bytes per parcel, or about 46 MB in all, nearly a third of the index. If the measurement afterwards says something else, we have misunderstood the structure.

## Six Changes, Measured One by One

We replaced one thing after another and let JOL count the bytes again after each step. Every row includes the changes above it.

| Step | B per parcel | Returned | MB | Data |
|---|---|---|---|---|
| `NaiveIndex` | 754 | | 143.9 | 7% |
| 1. Share the hub strings | 515 | 240 | 98.1 | 10% |
| 2. No empty `notes` map | 467 | 48 | 89.0 | 11% |
| 3. Lists for 4 scans, not 10 | 451 | 16 | 85.9 | 12% |
| 4. No `Instant`, no `Integer` | 355 | 96 | 67.6 | 15% |
| 5. A scan is one `long` | 198 | 157 | 37.7 | 26% |
| 6. `long` keys: `CompactIndex` | 131 | 67 | 24.9 | 40% |

(The returned bytes are computed before rounding.) Because the steps build on each other, the amount a step returns depends on what was done before it. If we had packed the scans first, for example, the million hub strings would have disappeared along with the scan records, and step 1 would have had nothing left to do.

### Share What Repeats

The largest single gain is also the smallest change. `HubCodes` is a map from hub name to a small number, and back. Passing each name through it hands every scan the same `String` object for the same hub:

```java
// IndexFootprint.java, step 1
index.addScan(scan.trackingId(), shared(hubs, scan.hub()),
        scan.at(), scan.type());
// ...
private static String shared(HubCodes hubs, String hub) {
    return hubs.codeOf(hubs.idOf(hub));
}
```

The parser's fresh copy still gets made, but now it dies young, and the 240 bytes per parcel are gone, as predicted. The rest of the program can't tell the difference. The same trick fits currency codes, country names, status texts, tenant ids, or any other field with few distinct values that arrives as text. Keep the lookup table limited to such fields. A table of values that never repeat is only another place to keep them. (`String.intern()` does the same job, but Aleksey Shipilëv measured it as slower than a map of your own.)

### Don't Build What Stays Empty

`NaiveParcel` creates a `HashMap` for the customer's notes in its constructor, and almost no parcel has notes. An empty `HashMap` is 48 bytes. Creating it on the first note returns 48 bytes from every parcel, and the code that reads the notes needs one null check. Empty collections are worth looking for in any large object graph. When Ohad Shacham and others examined the benchmark program bloat in 2009, about a quarter of its heap at one point consisted of the head entries of empty linked lists, and creating the lists on demand cut the heap it needed by 56%.

Step 3 is the change that everyone thinks of first, giving the list its size in advance. An `ArrayList` makes room for 10 elements when the first one arrives, and our parcels have between 3 and 7. Starting at 4 saves 16 bytes on average. If we had begun there and stopped, we'd have concluded that tuning collections doesn't pay.

### Fold Small Values Into Their Owner

An `Instant` holds a `long` and an `int`, and costs 24 bytes plus a reference to it. A scan needs seconds only, so it can hold one `long` itself. The scan record grows by 8 bytes, the 24 of the `Instant` disappear, and that happens five times per parcel. The boxed weight, an `Integer` where an `int` would do, returns another 16.

Up to this point nothing about the way the code reads has changed. Records are still records, a list is still a list, and the index is still a `ConcurrentHashMap` with a `String` key. The index is at less than half its size.

### Pack the Scan, Drop the Object Keys

The last two steps cost something in clarity. A scan consists of a time, one of 120 hubs, and one of five types. That fits into 64 bits with room to spare:

```java
// PackedScan.java
/** A scan in one long: 40 bits of seconds, 16 of hub, 8 of type. */
static long pack(long epochSecond, int hubId, ScanType type) {
    return epochSecond << 24 | (long) hubId << 8 | type.ordinal();
}

static Scan unpack(long packed, HubCodes hubs) {
    return new Scan(hubs.codeOf((int) (packed >>> 8) & 0xFFFF),
            Instant.ofEpochSecond(packed >>> 24),
            TYPES[(int) packed & 0xFF]);
}
```

A parcel then needs one array for all its scans:

```java
// CompactParcel.java
private final long id;
private final int weightGrams;
private int scanCount;
private long[] scans = new long[4];

void add(long packedScan) {
    if (scanCount == scans.length) {
        scans = Arrays.copyOf(scans, scanCount * 2);
    }
    scans[scanCount++] = packedScan;
}
```

Step 5 replaces five records, a list, and the list's array with one array of 48 or 80 bytes. Step 6 uses the fact that a tracking number is two letters and twelve digits, so the digits fit into a `long`. That removes the `String` and its array, and a map from the fastutil library that stores `long` keys directly in its table (`Long2ObjectOpenHashMap`) makes the map nodes unnecessary.

```mermaid
flowchart TB
  subgraph before["1.0: 28 objects, 754 B"]
    N["map node, key,<br/>table slot<br/>98 B"] --> P["NaiveParcel<br/>32 B"]
    P --> L["ArrayList and<br/>its array<br/>80 B"]
    P --> M["HashMap and<br/>Integer<br/>64 B"]
    L --> S["5 scans, each with an Instant<br/>and its own hub String<br/>480 B"]
  end
  subgraph after["1.1: 2 objects, 131 B"]
    T["table slot<br/>32 B"] --> C["CompactParcel<br/>32 B"] --> A["long[] with 5 scans<br/>67 B"]
  end
  before --> after
```
Figure 1. One parcel before and after. The sizes are averages over 200,000 parcels.

There are only two objects left per parcel, and 40% of the bytes are data. The remaining slack is in the map's table, which is 38% full.

### The Price of the Last Two Steps

Packing assumes things that must stay true: whole seconds, at most 65,536 hubs, at most 256 types. Write them where the next person will find them, as `PackedScan` does in its comment.

Reading gets more expensive too. The page wants `Scan` objects with an `Instant` and a hub name, and the compact index has to build them again on every lookup. Looking up one parcel allocated 212 bytes in release 1.0 and allocates 540 in 1.1. They die young, so this is a good trade for an index that holds everything and is asked for one parcel at a time. It would be a poor trade for a structure that is scanned from end to end many times a second. `CompactIndex` also guards every method with one lock, where `ConcurrentHashMap` let threads work side by side. At 1,000 requests per second that is not a problem we could see, but we haven't looked for the load at which it becomes one.

The study that found the empty lists has a warning about this as well. Its tool, Chameleon, picked collection implementations from a profile. Replacing the maps in seven places of one program cut the heap it needed by 54%. When the replacement was left to run fully automatically, another program, PMD, became six times slower. A smaller structure on a hot path needs a measurement of time as well as of bytes.

## Boxes in Kotlin Code

Kotlin hides the difference between `int` and `Integer`, which is pleasant until you store a million of them.

| 1,000,000 elements | B per element |
|---|---|
| `IntArray` | 4.0 |
| `Array<Int>` | 20.0 |
| `List<Int>` | 20.0 |
| `List<Int>`, all values below 100 | 4.0 |
| `HashMap<Long, Integer>` | 80.4 |
| fastutil `Long2IntOpenHashMap` | 25.2 |

`Array<Int>` is a Java `Integer[]`, and `IntArray` is an `int[]`. The 20 bytes are a 4-byte reference and a 16-byte `Integer`. The fourth row is a trap for tests. The JDK keeps one shared `Integer` for each value from -128 to 127, so a list of small numbers contains references to the same few objects and costs as little as the array. If your test data are the numbers 1 to 100, you won't see the cost that production pays.

The map is worse, because it has two boxes and a node per entry. The 80 bytes are a `Long` of 24, an `Integer` of 16, a node of 32, and about 8 for the entry's share of the table. A primitive map keeps the key and the value side by side in arrays and needs no objects at all. That is a good argument for a library such as fastutil or Eclipse Collections in the few places where a map has hundreds of thousands of entries, and no argument for replacing every `HashMap` in the program. A map with 50 entries would return about 3 KB.

A `data class` doesn't help with any of this. It generates `equals`, `hashCode`, and `copy` for you, and in memory it is an ordinary object with a header. A list of a million small data classes is a million objects and a million references. If such a list is large and long-lived, keep the fields in primitive arrays, one array per field, and build the data class when a row is asked for. `CompactIndex` does something similar for scans.

### When a Value Class Gets a Box

A value class gives a plain number a type of its own. `ParcelId` is a `long` at runtime, and the compiler still won't let you pass a weight where an id belongs.

```kotlin
@JvmInline
value class ParcelId(val raw: Long)
```

The Kotlin documentation gives the limits in one sentence: "As a rule of thumb, inline classes are boxed whenever they are used as another type." We stored the same number in fields of several types and measured what each store allocates.

| Stored as | Type in the class file | B per store, JDK 25 |
|---|---|---|
| `ParcelId` | `long` | 0 |
| `ParcelId?` | `ParcelId` object | 24 |
| element of `MutableList<ParcelId>` | `ParcelId` object | 24 |
| an interface that the value class implements | object | 24 |
| `data class ParcelKey(val raw: Long)` | object | 24 |
| `CourierRef?`, a value class around a `String` | `String` | 0 |

A boxed value class costs exactly what a data class costs. The nullable one is the easiest to write by accident, since a `long` has no spare value to stand for null and the compiler needs an object. The last row shows that the question mark alone isn't the reason. A value class around a non-null reference can use the null reference itself, so `CourierRef?` is a plain `String` field in the bytecode.

There is one case the table leaves out. If you pass a `ParcelId` through a generic function such as `fun <T> same(value: T): T`, the bytecode boxes it, and our measurement still shows 0 bytes, because the JIT inlined the call and removed the box. With escape analysis switched off the 24 bytes are back. For long-lived data that doesn't help you. A box that is stored in a field or a collection has escaped, and it stays.

A practical rule follows for identifiers. Use value classes freely in signatures and as plain fields, and look twice when one goes into a `List`, becomes a map key, or gets a question mark. In a large collection a `LongArray` of raw ids with a typed accessor in front of it gives you the type safety without the million boxes.

## What Two Flags Would Have Returned

Two JVM options reduce memory without a change to the code, and it is fair to ask why we didn't start there.

String deduplication (`-XX:+UseStringDeduplication`) lets a background thread look at strings that have survived a few collections and make equal ones share one `byte[]`. On `NaiveIndex` it took a parcel from 754 to 635 bytes. It can merge only the arrays. The million `String` objects stay, so it returned half of what sharing them in code did. The work happens on a thread of its own, outside the pauses: with `-Xlog:stringdedup` the longest cycle reports 968,175 strings inspected, 806,813 deduplicated, and 146 ms spent. And it can only act on strings that a collection has already come across. It is a sensible option for a program whose strings you can't get at, and it's worth reading that log to see whether your strings really repeat.

Compact object headers (`-XX:+UseCompactObjectHeaders`, off by default in JDK 25) shorten every header, but Chapter 2 showed that alignment gives most of that back for objects like ours.

> **On JDK 27:** Compact headers are the default. `NaiveIndex` drops from 754 to 730 bytes per parcel, or 3%. `CompactIndex` stays at 131. With two objects per parcel there are few headers left to shorten, and alignment takes back what they lose.

Flags and code changes have one limit in common. With a fixed heap size, heap you save often doesn't show up in the size of the process. JetBrains tested compact headers in IntelliJ IDEA in 2026 and reported: "At identical -Xmx limits, compact headers produced no statistically significant or consistent reduction in overall RSS." The heap has more free space inside, and the process keeps the pages it has touched. Keep that in mind for the last row of the next table.

## Release 1.1 on the Scoreboard

Release 1.1 is release 1.0 with `CompactIndex`. Nothing else changed: same load, same 512 MB heap. A test sends the same 5,000 requests to every release and compares the answers, because a smaller index that loses a scan would be no achievement.

| | 1.0 | 1.1 |
|---|---|---|
| page p50, ms | 0.35 | 0.37 |
| allocation rate, MB/s | 126 | 122 |
| heap after GC, MB | 200 | 57 |
| pauses in 30 s | 26 | 9 |
| pause time, ms in total | 68.4 | 39.8 |
| longest pause, ms | 3.7 | 6.0 |
| RSS, MB | 615 | 570 |

The heap row fell by even more than the index did. The two aren't the same measurement. The index is 119 MB smaller by JOL's count, while heap after GC is read from the log after young collections and includes whatever garbage the old generation still holds.

The interesting pair is the allocation rate and the number of pauses. The service produces garbage as fast as before and stops a third as often. G1 starts a collection when occupancy reaches a limit, and with less in the heap permanently there is more room below it. In 1.0 about 145 MB were allocated between two pauses (126 MB/s for 30 seconds, divided by 26). In 1.1 it is about 407 MB. A single pause has become longer, 4.4 ms on average instead of 2.6, and we didn't investigate why. The total is still down by two fifths.

RSS moved by only 45 MB, no more than release 1.0 differs from one run to the next, because G1 still lets the heap fill to about 450 MB before it collects, and with `-Xms512m` it keeps every page it has touched. The service doesn't cost less yet. Chapter 15 turns the free space into a smaller container.

And the new customer? At 131 bytes each, 400,000 parcels take about 50 MB, roughly a third of what 200,000 took at the start of the chapter.

Is there a step 7? The map's table is more than half empty, the ids are stored twice, once in the table and once in the parcel, and a cleverer layout could get rid of the parcel object altogether. Each of these might return a few megabytes. To decide, put the number next to its cost. Step 1 returned 46 MB for a handful of lines. A step that returns 3 MB has to pay for its review, for the bugs it may bring in, and for every reader who has to learn the format. Ours stops here, and the next megabytes are waiting somewhere else, in the objects that never get old.

# Chapter 11. Reducing Allocation

To tell a customer when a parcel will arrive, Waybill computes two integers, a typical travel time and a cautious one. To compute those two integers, it allocates 62,280 bytes.

All of them die within a millisecond, and Chapter 4 explained why that is cheap: a young collection pays for what survives. So before we fix anything, we should ask whether this needs fixing. Plenty of services allocate a few hundred megabytes per second and never have a reason to care.

## When It Is Worth the Work

There are three good reasons to reduce allocation. The first is that collections take a noticeable part of the CPU, which you can read from the GC log. The second is that pauses come so often that they show up in your latency percentiles. The third has little to do with the collector. An object that is created must be filled, copied, compared, and read, and a request that builds a thousand objects does those small pieces of work a thousand times, whether or not a collection ever runs.

The threshold for the first is a matter of proportion. If collections take 3% of the CPU, concurrent GC threads included, removing every allocation in the program would return 3%, and no more than that by way of the collector. Work it out before you start, because it is the ceiling.

Release 1.1 has no case for the first two. In 30 seconds of load the pauses use 0.23 of 7.4 CPU seconds, and there are nine of them. The third is the one we suspect, because Chapter 9's flame graph showed that a large part of the CPU goes into that same estimate. Its allocation view pointed the same way: a sixth of the sampled bytes were `Integer` objects, in a service whose domain has no lists of numbers.

It helps to set a budget, and bytes per request is the unit for it. Ask what the operation would need if you wrote it for the machine alone. The estimate reads 1,000 travel times from an `int[]`, drops the unusable ones, adds the time at the dock, sorts, and picks two values. It mustn't sort the original, so it needs one copy: an array of 1,000 ints, 4,016 bytes with its header. The answer is an object with two ints, 24 bytes. That gives a budget of 4,040 bytes, and the present code is at more than fifteen times that.

## The Estimate, Before and After

Here is the code. Nobody would object to it in a review.

```kotlin
// ListEtaEstimator.kt
override fun estimate(history: LegHistory): EtaRange {
    val sorted = history.minutes.toList()
        .filter { it in 1..MAX_MINUTES }
        .map { it + DOCK_MINUTES }
        .sorted()
    if (sorted.isEmpty()) return EtaRange.UNKNOWN
    return EtaRange(
        p50Minutes = sorted[rank(50, sorted.size)],
        p90Minutes = sorted[rank(90, sorted.size)],
    )
}
```

Follow the integers. `history.minutes` is an `IntArray`, so `toList()` has to box every element. `map` adds a constant to each, and the sums are new numbers in new boxes. That makes two sets of a thousand `Integer` objects, about 32,000 bytes. The other 30,000 are the lists between the steps: `filter` doesn't know how many elements will pass, so its list grows and is copied several times, and `sorted` makes one more copy. Then the sort compares boxes, following a reference for each one.

The replacement takes the budget literally.

```kotlin
// LeanEtaEstimator.kt
override fun estimate(history: LegHistory): EtaRange {
    val usable = IntArray(history.minutes.size)
    var size = 0
    for (minutes in history.minutes) {
        if (minutes in 1..MAX_MINUTES) {
            usable[size++] = minutes + DOCK_MINUTES
        }
    }
    if (size == 0) return EtaRange.UNKNOWN
    usable.sort(0, size)
    return EtaRange(usable[rank(50, size)], usable[rank(90, size)])
}
```

Release 1.2 contains this estimator and a leaner page renderer, which we'll come to. Measured with `ThreadMXBean` as in Chapter 3:

| Bytes per request | 1.0 | 1.2 |
|---|---|---|
| find the parcel | 212 | 540 |
| estimate the arrival | 62,280 | 4,040 |
| render the answer | 5,029 | 2,000 |
| tracking page, all of it | 67,410 | 6,633 |
| manifest | 4,856,008 | 4,856,008 |

The estimate meets its budget to the byte. (Finding a parcel costs more since the compact index of release 1.1.)

Before running the service, we use this table for step 4 of the diagnostic loop, the prediction. A page needs 60,777 bytes less, and there are 800 pages per second, so the allocation rate should fall by about 46 MB/s. On the scoreboard it goes from 122 to 75 MB/s, which is 47. When a prediction of this kind fails, the usual reasons are a path you forgot or a change that never reached production. Both are good to know about on the same day.

## Lists, Sequences, and Loops

The usual Kotlin advice for chains like this is to insert `asSequence()`, so that elements flow through one at a time and the intermediate lists disappear. We measured the bytes of three small pipelines at 1,000 elements, each written with lists, with a sequence, and as a single pass.

| Input and pipeline | List | Sequence | Single pass |
|---|---|---|---|
| `List<Int>`: filter, map, sum | 35,064 | 104 | 0 (`for` loop) |
| `List<Int>`: filter, map, sorted | 42,337 | 49,473 | 8,032 (sort an `IntArray`) |
| `IntArray`: filter, map, sum | 51,064 | 16,096 | 0 (`sumOf`) |

The first row is the case the advice was made for, and there it works. In the second it doesn't. Sorting needs all elements at once, so a sequence has to collect them into a list, and since it can't know their number, that list grows step by step. `toList()` then builds another one the same way. At 1,000 elements and above, the sequence allocated 12 to 17% more than the lists it was meant to save.

The third row is our own case, because travel times live in an `IntArray`. A sequence can only hand out objects, so each `int` is boxed as it comes out of the array, 16 bytes at a time, even though nothing is stored. Boxing is a matter of the element type, and laziness doesn't cure it.

For a total, the idiomatic answer is the function in the last column:

```kotlin
// Pipelines.kt
fun sumOf(minutes: IntArray): Int =
    minutes.sumOf { if (it > 0) it + 45 else 0 }
```

`sumOf` on an `IntArray` is an inline function. Its bytecode is the loop you'd have written by hand, and it allocates nothing.

Bytes and time are separate results here. For the sum, the loop was fastest and the list slowest. For the sort, the sequence allocated more than the list and still wasn't slower, while the `IntArray` version was several times faster than both. A pipeline that allocates less isn't automatically the quicker one. Measure what you want to improve.

### Why Benchmarks Are Kind to Sequences

The 104 bytes in the first row come with a condition. The sequence library calls your lambda through an interface, and those calls disappear only if the JIT can inline them. In a benchmark, a single lambda ever passes through that library code. A real service has dozens of pipelines that share it. We ran the same 100-element sum alone, and then again after three other pipelines had gone through the same functions.

| 100 elements | Alone, B | With other callers, B | Alone, ns | With others, ns |
|---|---|---|---|---|
| Sequence | 0 | 1,696 | 72 | 812 |
| List | 3,392 | 3,392 | 754 | 731 |

With other callers around, the sequence allocates a box per element again, and it takes about as long as the list. The list doesn't care, because `filter` and `map` on lists are inline functions, so each call site has its own copy. The sequence still allocates half as much, so it isn't a bad choice. But the benchmark's zero belonged to the benchmark.

A rule of thumb that fits these measurements: use list operations for small collections and don't think about it. Use a sequence over a large collection of objects when the chain ends in a sum or a count. It also suits an early exit such as `first`, which we didn't measure, because the elements after the match are never touched. On a hot path over primitive arrays, write an inline aggregate or a loop.

## Lambdas, Varargs, and Nullable Results

Kotlin's smaller conveniences raise the same question, and most of them turn out to be harmless.

- A lambda passed to an `inline` function costs nothing. The compiler copies the body into the caller, so there is no object.
- A lambda passed to an ordinary function allocated nothing in our measurement either, once compiled. With escape analysis off it was 1,616 bytes for 100 elements: 16 for the lambda that captures a variable and 1,600 for boxing each `Int` it receives. `inline` makes the zero certain. Without it, it depends on the JIT.
- A lambda that captures one `Int` and is stored in a field is an object of 16 bytes, once. That matters only if you store one per request.
- `vararg` copies. Calling `longest(*minutes)` with an array of 100 ints allocates 416 bytes for the copy.
- Passing the array by name, `longest(minutes = minutes)`, looks as if it avoided the copy. It allocates the same 416 bytes. If a function is called with ready-made arrays on a hot path, let it take an `IntArray`.
- A function that returns `Int?` allocated nothing once it was inlined, and 16 bytes without escape analysis. It's a fine return type everywhere except in the innermost loop.

Where one of these zeros depends on the JIT, Chapter 6's lesson about rare paths applies: a single object that escapes on an unusual path can bring back the allocation for every call. A figure in B/op also belongs to a JDK version. Headers are shorter on JDK 27, so compare it only with a figure from the same JDK.

## Strings and Maps

The first renderer built its JSON with `json += …` in a loop over the scans. Each `+=` creates a new string and copies everything written so far. It also wrapped the last scan in an `Optional` only to unwrap it on the next line. `LeanPageRenderer` appends to one `StringBuilder` whose size it estimates from the number of scans, uses an `if` for the missing scan, and goes from 5,029 to 2,000 bytes per page. That is worth doing in a loop. For a single expression such as `"hub=" + hub`, leave the concatenation as it is.

Maps that will be filled immediately can be given their size, and the constructor invites a mistake.

| Filling a map with 1,000 entries | B |
|---|---|
| `new HashMap<>()` | 48,496 |
| `new HashMap<>(1_000)` | 44,368 |
| `HashMap.newHashMap(1_000)` | 40,256 |

The argument of the constructor is the number of slots, and a map grows when it is three quarters full. `new HashMap<>(1_000)` makes 1,024 slots, so it has to double when the 769th entry arrives. `HashMap.newHashMap`, added in JDK 19, takes the number of entries you mean to store. Kotlin's `HashMap(n)` is the same constructor with the same trap.

The saving is 17% of the bytes, because the 1,000 nodes cost the same in every row. Mytkowicz and his coauthors had better luck in 2010: in the benchmark pmd, giving one hash map a sufficient initial size made the program 52% faster. That was on HotSpot 1.6, with a map sized for 100,000 entries on a hot path. None of the four profilers they were testing had put the resizing at the top, and one gave it no time at all. Expect the 17%, and be glad if your map is the other kind.

## The Floor

How far can this go? Our code now allocates 6,633 bytes for a page. That figure was measured inside the process, around our own methods. Measured from the outside, by sending 10,000 HTTP requests of one kind and reading the total for all threads, the picture has a floor.

| Bytes per request | Plain, 1.0 | Spring, 1.0 | Plain, 1.2 | Spring, 1.2 |
|---|---|---|---|---|
| tracking page | 79,635 | 86,514 | 18,838 | 23,855 |
| scan | 27,555 | 14,494 | 27,614 | 13,629 |

Take the Spring Boot edition first. In release 1.2 a page costs 23,855 bytes, of which our own code accounts for 6,633. The remaining 17,200 or so, 72%, belong to Tomcat, Spring, and Micrometer. In release 1.0 the same amount was a fifth of the page and wouldn't have stood out.

That doesn't make Spring wasteful. The plain edition has a floor of its own, around 12 KB per page, in the JDK's small HTTP server, and for a scan it needs twice as much as the Spring edition does. Every service has such a floor. What it tells you is when to stop. We could halve our 6,633 bytes with a week of work, and the page in the Spring edition would get 14% cheaper.

You can't find this floor by dividing the allocation rate by the request rate. We tried that first, and both editions came out nearly the same, because the ten manifests per second cover up everything else. When requests differ this much, measure one kind at a time.

## Should You Pool Objects?

Reusing objects looks like the logical last step, and for short-lived objects it is usually a step backward, as Ron Pressler's advice in Chapter 3 said. A pooled object lives long, so it moves to the old generation, every reference to a new object stored into it has to be recorded for the next young collection, and it adds to the live set. It also needs someone to give it back, once and only once.

Large buffers are the exception. A compression buffer of a megabyte has to be zeroed every time it is allocated, and in a heap with 1 MB regions G1 treats it as a humongous object. Reusing one of those per worker can pay.

Pepperdine described a case in 2023 that shows both sides of allocation. A client's service spent less than 1% of its time in GC, so tuning the collector couldn't improve the p99 latency the client cared about. The allocation profile led to `Optional` objects created by the way the application logged, and to a large temporary buffer for incoming data. He reports that fixing the two gave "a 20% increase in overall server capacity while reducing latency by 50%." The buffer was kept per thread, a pool of one. For the `Optional` objects the remedy was to change the code that created them, and that is the one to look for first.

## Release 1.2 on the Scoreboard

| | 1.1 | 1.2 |
|---|---|---|
| page p50, ms | 0.37 | 0.28 |
| page p99.9, ms | 2.85 | 1.02 |
| all requests p99.9, ms | 5.26 | 5.47 |
| allocation rate, MB/s | 122 | 75 |
| pauses in 30 s | 9 | 5 |
| pause time, ms in total | 39.8 | 12.9 |
| CPU, s in 30 s | 7.4 | 5.1 |
| CPU in pauses, s | 0.23 | 0.07 |
| heap after GC, MB | 57 | 60 |
| RSS, MB | 570 | 607 |

The page is faster in the middle and at its slow end, and all five pairs of runs we made agree on that direction. The slowest one in a thousand of all requests hasn't improved. In all five pairs it was even a few tenths of a millisecond slower. Those are mostly manifests, which we haven't touched. Heap after GC stays about where it was, as it should, since we changed only what dies young.

RSS went the wrong way, by 37 MB, and in all five pairs. The likely reason is that release 1.2 let the heap fill to 510 MB at one point, where 1.1 never went beyond 448, and G1 keeps the pages it has touched. Chapter 14 meets the same effect again.

The two CPU rows answer the question from the beginning of the chapter. The service saved 2.3 seconds of CPU, and only 0.16 of them come from shorter pauses. The other 2.1 are, as far as we can tell, work that a request no longer does: making boxes, copying lists, comparing objects through references. If we had judged the change by its effect on GC, we'd have called it a small success. The B/op column of a benchmark is therefore useful even in a service whose collector is idle, as a count of unnecessary work.

If you compare the two GC logs, the cause of the pauses has changed as well, from `G1 Evacuation Pause` in release 1.1 back to the `G1 Humongous Allocation` that Chapter 5 found in 1.0. In 1.1 the estimate helped to fill the young generation before humongous objects could carry the old one over its marking threshold. Now another allocation sets the pace.

Three things we leave alone, on purpose. The first is unfinished work, and the other two are finished.

- **The manifest.** Ten requests per second at 4.6 MB each make up most of the remaining 75 MB/s. It is the allocation that sets the pace now, and Chapter 14 deals with it.
- **The 540 bytes of the index lookup.** They are the price of an index that is 119 MB smaller.
- **The framework's floor.** Changing it means changing the framework, and no number in this chapter justifies that.

# Chapter 12. Finding Memory Leaks in the Heap

For two years somebody on the operations team had restarted the tracking service every ten days. It was in the calendar, between the backup test and the certificate check. Then she took parental leave, nobody inherited the entry, and seventeen days after the last restart the service stopped with `java.lang.OutOfMemoryError: Java heap space`. The first engineer to look at it found a graph of heap usage that went up and down all day, as heap graphs do.

The service in this story could be Waybill 1.2 with a heap of 256 MB. It has a compact index and a lean estimator, and on a 30-second scoreboard it looks better than any release before it. What's wrong with it takes days to see. We replayed ten of them.

## Is It a Leak?

A **memory leak** in Java is memory that is still reachable but no longer needed, and that keeps growing. All three parts count. The collector can't help, because the objects are reachable. A big cache that has reached its limit isn't a leak, however large it is. A structure that grows for an hour after the start and then stays level isn't one either.

The evidence for a leak is therefore a trend over time under a stable load, and the quantity to watch is what remains *after* a collection. Our replay accepts 50,000 parcels per simulated day, scans each one five times, shows its page once, and delivers it. Every night it forces a full collection and prints what is left. A delivered parcel is history, so the numbers should settle.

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

### What the Error Message Tells You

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

## The First Lens: Growth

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

The top of the list doesn't help. `[J` is a `long[]` and `[B` a `byte[]`, and a histogram can't say who owns an array. This is the limit of the growth lens. It costs one full collection per histogram and tells you what is accumulating, but not where it hangs.

In 2007 Maria Jump and Kathryn McKinley built the same comparison into a collector and pointed it at programs they didn't know. In the benchmark SPECjbb2000 it led them to orders that were completed and never removed from an order table, and they found and fixed the leak in a day. Our parcels have the same problem.

## The Second Lens: Age

A growing number leaves one question open. Perhaps every parcel does leave eventually, only slowly. To answer it, check how old the survivors are.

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

A healthy structure thins out toward the old end. Here day 1 is as complete as day 9. Not a single parcel has ever left.

We have seen this shape before. In Chapter 4 the age table of the young generation was flat from the second collection on: what survived twice survived every time, and a steady trickle moved into the old generation. We said then that we'd come back to it. Those were objects made for one request and kept for good, and this is where they went.

You need a timestamp or an increasing id for this lens, and most business objects have one. It also catches what the first lens misses. A cache that holds a constant 100,000 entries, all of them from last year, doesn't grow, so it isn't a leak by our definition, but the age tells you to ask whether anybody still has a use for it. Age alone doesn't prove it, since an old entry can be read every second. Michael Bond and Kathryn McKinley called objects that haven't been used for a long time *stale* in 2006 and built a detector around the idea.

## The Third Lens: Who Holds It?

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

Read it from the top and keep going down while the number barely changes. The thread `main` holds nearly 98% of the heap, all of it through one `DayReplay` object. MAT names that thread as its one suspect, which is true and useless. At the next level the number splits in two, and this is where to stop: 65.8 MB hang on `Counters` and 60.1 MB on the `Release`, almost all of it in the index.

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

We hadn't expected the larger share. For each parcel the counters keep 153 bytes to remember that its page was viewed once. The parcel itself, with its weight and five scans, takes 140. Anyone who had guessed would have opened `CompactIndex` first, and would have fixed the smaller half.

What do you ask once you have the big object? A maintainer of OpenTelemetry's Java instrumentation, laurit, gave a good list to someone reporting a leak on GitHub in 2024: "which map it is that is large - what kind of keys it has - why are there so many of them - can the keys be collected - if not, what keeps them alive." For our second map the answers take one minute. A key is `page.views{parcel=WB000001000001}`. There are so many because each parcel has its own. They can never be collected, because no code removes a counter.

One warning about the tree. MAT's documentation says that its edges "do not directly correspond to object references from the object graph." A parent in the dominator tree is the object everything must pass through, and there may be others in between. To learn the name of the field, ask for the path to the GC roots, the last box in Figure 1. For a parcel of day 1 it runs through `Long2ObjectOpenHashMap.value`, `CompactIndex.parcels`, and `Release.index` to the thread `main`. Now you have something to search for in the source.

## The Same Answer from a Flight Recording

A heap dump is large, it pauses the service, and as we'll see it contains secrets. If a JFR recording is running anyway, it may already have the answer. JFR keeps a small sample of allocated objects and drops those that get collected, so what remains in the sample is what survives. The event is called `jdk.OldObjectSample`.

```
jcmd <pid> JFR.dump path-to-gc-roots=true filename=paths.jfr
jfr print --events jdk.OldObjectSample paths.jfr
```

The option in the first line makes the difference. We dumped the same recording twice. Without the option it contained 235 samples, none with a path. With it, all 235 had one. You can add it at the time of the dump, without having foreseen the leak. Looking for the paths can pause the service for a short time. This is one of the samples:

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

## Fixing It, Twice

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

The middle row still climbs by about 7.5 MB a day. The crash moves from the third week to the second month, and by then the change is forgotten. That is why step 5 of the diagnostic loop says to measure again the same way, for as many days as before.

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

These two leaks are gone. We can't say more than that. The ledger behind the manifests also records every scan, 8 bytes each, and no release clears it. At 250,000 scans a day it grows by about 2 MB daily. Our replay doesn't go through it, so it doesn't appear in the table. A leak test covers the paths it exercises.

Both fixes follow one rule: anything that is filled by requests needs a limit. A limit on the number of entries is enough when the entries are similar in size. When they aren't, limit the bytes. In 2015 a Hibernate user asked on Stack Overflow why the heap had grown to 630 MB within an hour, more than three quarters of it under the session factory. The answers pointed to the cache of query plans. It was limited, but by a number of entries, and `IN` clauses of varying length had filled it with big ones. Soft references are no substitute for a limit. Ben Manes, the author of the Caffeine cache, wrote in 2021 that "soft references have tended to cause problems in practice," and Chapter 16 will supply an example.

## The Same Leaks in the Spring Boot Edition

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

We had expected the tree to be harder to read here, with everything buried under the bean factory, since it holds every singleton. It was the other way around. A bean is referenced by the factory and by each bean it was injected into, so there is no single object that all paths go through, and nothing dominates it. The three big ones stand next to each other at the top. What the tree no longer tells you is which bean uses them, and for that you ask for the path to the GC roots: the registry is held by `PageViews.meters`, among others.

Release 1.3 counts page views per hub, as in the plain edition, and gives the cache a limit:

```kotlin
// CacheConfiguration.kt
CaffeineCacheManager().apply {
    setCaffeine(Caffeine.newBuilder().maximumSize(10_000))
}
```

After that the heap stays at 32 MB for all ten days. For your own service, make it a habit in reviews. For each `@Cacheable`, ask where its limit is set. For each tag, ask how many different values it can have. Hubs, statuses, and HTTP methods are fine. Ids, URLs with ids in them, and user input are not.

The trend is easy to watch here. Micrometer publishes the number we need as `jvm.gc.live.data.size`. In the replay it matched the heap after the nightly full collection to the first decimal. We didn't measure how often G1 updates it when no collection is forced.

## A Heap Dump Is a Credential

A dump contains every string the process holds. We started the Spring edition with an API key for the courier in its configuration, took a dump, and searched it with `grep -a`. The key was there in plain text. No special tool was needed.

Treat a dump like a password file. Limit who can read the directory, delete dumps when the investigation is over, and don't upload them to a website that offers to analyze them. If a person outside the team has to look at one, let MAT write a redacted copy:

```
ParseHeapDump.sh heap.hprof -output=redacted.hprof \
    -redact=BASIC -map=redacted.map org.eclipse.mat.hprof:export
```

Our key no longer appeared in the copy. `BASIC` blanks strings but leaves numbers such as `long` fields; `FULL` blanks those too. The file named by `-map` holds the original names, so it stays at home.

Spring Boot's Actuator has a `heapdump` endpoint that hands the file to anyone who can reach it, and since Spring Boot 3.5 its defaults are sensible. We asked for it with the default settings and got a 404. We added it to the list of exposed endpoints and still got a 404, because access to `heapdump` has to be allowed separately. Only after setting `management.endpoint.heapdump.access=unrestricted` did we receive the dump, with the key inside. Leave that property alone, and take dumps with `jcmd` on the machine.

## An Alert for the Next Leak

One thing should outlive the investigation. Record the old generation's occupancy after collection once a day, next to the day's traffic, and raise an alert when five different readings in a row have each been higher than the last while traffic hasn't grown. Skip the zeros after a start, and skip the days that only repeat the previous value, because no collection has refreshed it. In our replay without forced collections the first value appeared on day 9, so for release 1.2 this alert would come only a few days before the crash. A larger heap would give you more warning.

The alert would never have fired while somebody restarted the service every ten days. If your team has an entry like that in its calendar, start there: leave one instance running a few days longer than usual, watch its heap after GC so that you can restart it in time, and take a histogram at each end.

### Key Points

- A leak is reachable, unneeded, and growing. Judge it by the heap *after* collections, under a stable load, over days.
- Read the message of an `OutOfMemoryError` first. It tells you which memory ran out.
- Growth says which classes accumulate, age says whether anything ever leaves, and the dominator tree says who holds it. The path to the GC roots gives you the field.
- Dump the flight recording with `path-to-gc-roots=true`. Without it the samples of old objects have no path.
- Everything that requests can fill needs a limit: caches, maps, and the values of metric tags.

# Chapter 13. Class Loader and Native Memory Leaks

The two leaks of Chapter 12 are gone. The heap after GC settles where you predicted, and the alert on it has been quiet since. Then the process dies anyway. The last heap figure in the log is unremarkable, and either the JVM reports `OutOfMemoryError: Metaspace` or the operating system kills it and your own logs say nothing at all.

The heap was fine, and something else in the process grew. In Chapter 12 a memory leak was memory that is reachable, no longer needed, and growing. That definition relies on a collector that walks the heap and frees whatever nobody reaches. Outside the heap no collector walks anything. A **native memory leak** is memory that nobody is going to free: its owner forgot, or its owner is a small dead object that no collection has come around to find.

## Four Places to Look

When the resident set size climbs, there are four places the growth can be. Visit them in a fixed order, cheapest check first.

```mermaid
flowchart TB
  A["RSS keeps growing"] --> B["Heap after GC<br/>rising?"]
  B -->|"yes"| B1["Heap leak<br/>(Chapter 12)"]
  B -->|"no"| C["Metaspace and<br/>class count rising?"]
  C -->|"yes"| C1["Class loader leak"]
  C -->|"no"| D["Another NMT<br/>category rising?"]
  D -->|"yes"| D1["Threads, code,<br/>direct buffers"]
  D -->|"no"| E["Native memory<br/>NMT can't see"]
```
Figure 1. Four places to look when resident memory grows.

The first check is the GC log or the metric you set up in Chapter 12. The second is `jcmd <pid> VM.metaspace`. The third is the native memory tracking comparison from Chapter 7: take a baseline, wait, and ask for `summary.diff`. Only when all three stay flat while RSS goes on growing do you need an allocation profiler for native code. In the diagnostic loop this is all step 2, *place it*.

A team at GOV.UK Verify published a walk down this path in 2015. "Java memory growth is outside the heap and can go as large as 3.5G before it causes an Out-Of-Memory and gets killed by the Linux kernel," they wrote. They worked inward from the heap and ended by profiling the allocator itself, using jemalloc. That profile put 43.4% of the process, 1.02 GB, under one method: `java.util.zip.Inflater.inflateBytes`. The service was serving static files out of a compressed jar.

Waybill 1.3 has one leak in the second box and one in the fourth.

## A Leak of Class Loaders

Each courier supplies an adapter, a small jar that knows how to build and sign that courier's tracking links. Waybill can replace an adapter without a restart: `POST /couriers` loads the new jar in its own class loader and drops the old one. The adapter for the courier Roadrunner looks harmless.

```java
// RoadrunnerAdapter.java
public final class RoadrunnerAdapter implements CourierAdapter {
    private static final ThreadLocal<LinkSigner> SIGNER =
            ThreadLocal.withInitial(LinkSigner::new);
    // ...
    @Override
    public String trackingUrl(String trackingId) {
        return "https://roadrunner.example/t/" + trackingId
                + "?sig=" + SIGNER.get().sign(trackingId);
    }
}
```

`LinkSigner` holds a SHA-256 digest, which isn't thread-safe, so the author gave each thread its own. That's the textbook use of `ThreadLocal`, and in an application that's loaded once it costs one small object per thread.

To see what it costs when the adapter is replaced, we use a program that does nothing but reload it. Four platform threads serve one request after each reload. Metaspace is capped at 64 MB so that the end comes quickly.

```
reloads  classes  unloaded  metaspace MB
   1000     4279         0           9.0
   2000     7371         0          15.6
   3000    10374         0          22.1
   4000    13376         0          28.5
   5000    16376         0          35.0
   6000    19377         0          41.4
java.lang.OutOfMemoryError: Metaspace
Dumping heap to out/P40/dumps/java_pid27082.hprof ...
Heap dump file created [78533695 bytes in 0.088 secs]
Terminating due to java.lang.OutOfMemoryError: Metaspace
```

Read the `unloaded` column first. Every reload adds three classes, which is expected, and not one class is ever given back, which isn't. As Chapter 7 explained, Metaspace is released only when a whole class loader is unloaded, so a column of zeros means that no loader has died.

The last row deserves a second look too. The program failed with a little over 41 MB in use, under a limit of 64. The limit applies to *committed* memory, and every loader owns chunks that it doesn't fill. Here each loader held 10,240 bytes of chunks for 6,776 bytes of metadata.

Without the flag there's no such error. Apart from the 1 GB class space, Metaspace is unlimited by default, so the same leak would most likely have gone on taking native memory until something outside the JVM objected. A cap gives the failure a name, which is why we set one in Chapter 15.

### Counting Loaders and Finding the Path

In production a handful of reloads is enough, if you count the right thing. After 1,000 reloads and a full GC, `jcmd <pid> VM.classloaders` prints the tree of loaders:

```
+-- <bootstrap>
      |     
      +-- "platform", jdk.internal.loader.ClassLoaders$PlatformClassLoader
            |     
            +-- "app", jdk.internal.loader.ClassLoaders$AppClassLoader
                  |     
                  +-- java.net.URLClassLoader (+ 999 more)
```

One adapter is in use and, says the last line, 1,000 loaders are alive. In a healthy process that number matches the plug-ins or web applications you actually have.

To learn what holds them, take a heap dump. The classes live in Metaspace, but the loader is an ordinary heap object, so the tools of Chapter 12 apply. MAT's "Duplicate Classes" query shows `LinkSigner` loaded 1,000 times, and the path from one of those loaders to a GC root reads like this (object addresses removed):

```
java.net.URLClassLoader
|- <classloader> class waybill.plugin.LinkSigner
|  |- <class> waybill.plugin.LinkSigner
|  |  |- value java.lang.ThreadLocal$ThreadLocalMap$Entry
|  |  |  |- [276] java.lang.ThreadLocal$ThreadLocalMap$Entry[512]
|  |  |  |  |- table java.lang.ThreadLocal$ThreadLocalMap
|  |  |  |  |  |- threadLocals java.lang.Thread  pool-1-thread-2 Thread
```

Each line is held by the one below it, so read from the bottom. A pool thread that never ends has a map of its thread-locals. One entry's value is a `LinkSigner`. An object keeps its class alive, a class keeps its loader alive, and a loader keeps every class it ever defined. One small forgotten object holds on to the entire previous version of the adapter.

The other usual holders have the same shape: a JDBC driver that registered itself, a thread the plug-in started and never stopped, a static cache in the parent that has the plug-in's classes as keys.

### Which Line Fixes It

Release 1.4 changes two things. The new adapter removes its value after every use, and the courier loader closes the `URLClassLoader` it retires.

```java
// TidyRoadrunnerAdapter.java
        try {
            return "https://roadrunner.example/t/" + trackingId
                    + "?sig=" + SIGNER.get().sign(trackingId);
        } finally {
            SIGNER.remove();
        }
```

With both in place the program finishes all 20,000 reloads. Metaspace swings between about 9 and 30 MB, and by the end 50,799 classes have been unloaded. That's bounded rather than flat: dead loaders pile up until a collection unloads them, so a count taken at a random moment can look alarming. Over the first 3,000 reloads the two versions print the same numbers, near enough. Always count after a GC.

Because two changes went in together, against our own rule, we also ran each alone, once:

| Loaders closed | Value removed | Outcome |
|---|---|---|
| no | no | dies after 6,000-odd reloads |
| yes | no | dies after 6,000-odd reloads |
| no | yes | alive at 12,000, 27,150 classes unloaded |
| yes | yes | finishes 20,000 |

Closing the loader does nothing for the leak. With only `close()`, not a single class was unloaded, and Metaspace followed the original's numbers to within half a megabyte. The name of the method invites the mistake. What `close()` releases is the jar file the loader has open, which is worth doing for its own sake. Memory comes back when the last reference goes, and that reference was in the thread. Write "fixed by closing the class loader" in the ticket, and the next plug-in author will copy the wrong line.

## The Same Leak on Tomcat's Threads

In the Spring Boot edition the adapter is the same and the thread belongs to Tomcat. Request threads return to the pool with their thread-locals. We ran 1.3 under the usual load, replacing the adapter once a second, and counted courier loaders after a forced full GC.

| Uptime | 1.3 | 1.3, virtual threads | 1.4 |
|---|---|---|---|
| 28 s | 26 loaders | 1 | 2 |
| 33 s | 32 | 1 | 1 |
| 38–39 s | 37 | 1 | 1 |

There is no error in this run. Three classes per loader come nowhere near the 160 MB of Metaspace we allowed, so the count is the evidence. In the dump, the path ends at `http-nio-8080-exec-16`, one of Tomcat's request threads.

Note what `remove()` can't do. As Chris Vest pointed out in a 2014 discussion of the same kind of leak around the HikariCP connection pool, "`ThreadLocal#remove()` only removes the value for the calling thread, not all threads." The reload endpoint can't clean up for the others, so in 1.4 each thread clears its own value, on every call.

Virtual threads bring the count down to one as well. Each request then has its own thread, and the value dies with it. The prices differ, though. Creating a signer for each use, as 1.4 does, adds about 270 B to a tracking page. Virtual threads add about 1,000 B to a page and some 750 B even to a scan, which never touches the adapter. Choose virtual threads for concurrency reasons, and fix the adapter regardless.

The number of classes can also grow while the loaders stay put. Anything that generates classes at run time, such as proxies and script engines, can add to a loader that never dies. A report against Spring Boot 4.2.0 in December 2026 (issue 53194) described new `$$SpringCGLIB$$N` classes for every new application context, usually defined in the application class loader, "so they are never unloaded." Watch the class count as well as the loader count.

## Memory That NMT Can't See

The second leak of 1.3 sits in the code that compresses manifests for the archive.

```java
// ManifestArchiver.java
    public byte[] compress(byte[] csv) {
        var deflater = new Deflater();
        deflater.setInput(csv);
        deflater.finish();
        // ...
        return out.toByteArray();
    }
```

`Deflater` is a thin Java object in front of zlib, a C library that keeps its working state in memory it gets from `malloc`. No code calls `end()` or `close()` here. The JDK has a safety net for that, the cleaner from Chapter 4: once a collection finds the `Deflater` dead, its cleaner frees the native part. But the net is only as prompt as the garbage collector, and the collector runs when the *heap* needs it.

So we wrote a program with a quiet heap. It compresses 3,000 manifests of 3.4 KB each on Linux, with 512 MB of heap and almost nothing else to do.

```
manifests  heap MB  RSS MB
        0        5      86
      500       10     219
     1000       16     353
     1500       20     485
     2000       25     617
     2500       30     749
     3000       34     881
```

The heap holds 34 MB, and the process holds 881. In all that time there wasn't a single garbage collection: 30 MB of new objects in a 512 MB heap is no reason to start one.

Now ask native memory tracking what changed between manifest 500 and manifest 3,000:

```
Total: reserved=1960MB -1MB, committed=600MB -1MB
malloc=22MB -1MB #13971 +164
```

RSS rose by 662 MB in that window and NMT reports a change of minus one. Compare the *changes*, by the way, and don't subtract one total from the other: NMT's 600 MB contains the whole 512 MB heap, most of which was committed and never touched. Chapter 7 quoted the reason: NMT tracks only what the JVM itself uses. zlib's memory is requested by the JDK's own `libzip`, which is outside HotSpot and so isn't counted.

We're in the fourth box, then, and a profiler that hooks `malloc` and `free` can name the owner. async-profiler does this with its `nativemem` event. Record to a JFR file, then ask the converter for what was allocated and never freed:

```
asprof -e nativemem --nativemem 512k -f native.jfr <pid>
jfrconv --total --nativemem --leak native.jfr leak.html
```

Without `-d` and a number of seconds, the recording lasts one minute, and it knows only allocations made while it runs, so give a slow leak more time. We attached the profiler at startup and recorded every allocation. For the 3,000 manifests, the report comes down to one stack, with the innermost frame at the top:

```
never freed: 768.9 MB, through our code: 768.0 MB

767.1 MB
  malloc_hook
  deflateInit2_
  Java_java_util_zip_Deflater_init
  ...
  java/util/zip/Deflater.<init>_[i]
  waybill/manifest/ManifestArchiver.compress_[1]
  ...
```

Go down the frames until you reach a name of your own. Here it's `ManifestArchiver.compress`, and the arithmetic agrees: 767 MB over 3,000 calls is about 268,000 bytes per `Deflater`, held by a Java object too small to notice. If the report had come out small while RSS kept climbing, the memory would most likely have been freed already, and the allocator would be the next suspect.

The fix in 1.4 is one line, `try (var deflater = new Deflater())`, which JDK 25 accepts because `Deflater` is `AutoCloseable` from that version on. (Before it, call `end()` in a `finally` block.) The same 3,000 manifests now end at 115 MB, and the profiler finds 1.5 MB never freed.

### When This Leak Hides

Whether you'd ever see this leak depends on how busy your heap is. When we compress blocks of 64 KB, close to what the real archive job handles, the same leaking code allocates enough heap to trigger a young collection after about 1,900 manifests. The collection finds the dead `Deflater` objects, the cleaners run, and RSS stays at 615 MB from there on. A service that collects every few seconds may hide the bug indefinitely. The programs that suffer are quiet batch jobs that compress and do little else.

## Leak, or Memory the Allocator Kept?

RSS can also grow without any leak. When native code calls `free`, glibc often keeps the memory for later instead of returning it to the system. Pieces of it end up scattered between blocks still in use. That's **fragmentation**, and from the outside it looks the same as a leak.

`jcmd <pid> System.trim_native_heap` asks glibc to return what it can, and a careful sequence of trims and collections tells the cases apart. We ran it right after the 3,000th manifest of release 1.3:

```
at 3,000            881 MB
after a trim        880 MB
after a full GC     850 MB
after another trim  149 MB
```

The first trim returns 1 MB. Free memory hoarded by the allocator would have come back here, so this memory still had an owner. The full GC comes next. It finds the dead `Deflater` objects, their cleaners call `free`, and RSS barely moves, because glibc keeps what it receives. (This third figure varied between runs, from 786 to 850 MB.) The second trim then returns 701 MB. The memory was owned by garbage the whole time. Either command alone would have told you that it doesn't help. The sequence separates three cases:

| What brings RSS down | What you have |
|---|---|
| the first trim | free memory the allocator kept |
| a full GC, then a trim | native memory owned by dead Java objects |
| neither | most likely a live owner: profile with `nativemem` |

`GC.run` stops the application, so do this on an instance that's out of rotation. And the trim command works only on Linux with glibc.

The first row is a real and common case. LinkedIn's Venice team described in 2021 how nodes ran out of memory when they were left running for a few weeks, while neither NMT nor a jemalloc profile showed a leak. The cause was how glibc handled the allocation pattern of RocksDB. "When we used jemalloc, the problem went away," Zac Policzer wrote. "Resident Memory was no longer perpetually increasing and remained stable." Others keep glibc and limit the number of its malloc arenas (Chapter 7) with the environment variable `MALLOC_ARENA_MAX`. A 2017 issue in the Presto project reports that this ended a cluster's out-of-memory failures.

Hold off on that variable until you've been through the steps above. In 2016 Lari Hotari, who had earlier recommended an arena limit on Stack Overflow, added a warning: "It's also possible that there is a native memory leak. A common problem is native memory leaks caused by not closing a ZipInputStream/GZIPInputStream." A limit on arenas slows a leak down and makes it harder to recognize. First rule the leak out, then decide about the allocator, which we do with numbers in Chapter 15.

## Who Lets Go of These Bytes?

Both bugs of this chapter would have been caught by a question in code review. The signer in the thread-local and the state inside zlib were each created by a line that looked complete, and nobody had written down when either should go away. On the heap you can often afford that, because the collector works it out.

For every allocation outside the heap, and for everything you put into a thread you don't own, ask who will let go of it, and when. "The `finally` block, at the end of this call" is a good answer. "The cleaner, whenever the heap next fills up" is a poor one, and it cost this chapter 767 MB. If the honest answer is that nobody knows, you've found the place where your process will grow.

# Chapter 14. Choosing and Tuning a Garbage Collector

In 2018 Michał Kosmulski, an engineer at the Polish marketplace Allegro, published an account of an outage under the title "A comedy of errors." The service had "full garbage collections happening once every 15 minutes and causing 20-second long [!] stop-the-world pauses." The team suspected the network and ZooKeeper first. When they had traced it to the collector, they changed the collector's flags, and things got worse. Only then did a colleague suggest looking at what was in the heap. "Lo and behold, we were actually loading all data into memory." With that fixed, a 12 GB heap could shrink to 3 GB, and later settled at 4.

"I started tuning garbage collection in order to avoid full GC before checking in detail what was really going on," Kosmulski wrote. "This is a common trap."

This book has followed his advice: four chapters went into the code before this one touches a flag. What is left for the collector to give us? For Waybill, not much, and we'll see why. Along the way we'll also need a more demanding program, because some flags have nothing to show on a service that is doing well.

## Decide What You Want First

Chapter 1 named three things a service can be good at: latency, throughput, and footprint. A collector can usually be tuned toward two of them at the expense of the third. Before opening the documentation, write down a goal in numbers. "Tracking pages under 5 ms at p99, in a 512 MB container" is a goal. "Less GC" isn't, since there is no point at which you could stop.

Then remove what you inherited. Many start scripts carry flags that were added for JDK 8 and haven't been measured since. Ron Pressler gave this advice for G1 in 2021: "if your G1 usage had flags other than maximum heap size, maybe minimum heap size, and maybe pause target, try again without them." Measure with the flags, measure without them, and keep only those that still earn their place.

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

Start by searching for `Pause Full`. With G1 a full collection is a last resort, and one in a day of steady load deserves an explanation. Next, search for `Evacuation Failure: Allocation`, which means that G1 found no room to copy survivors into. (`Pinned` says nothing about room, as Chapter 5 explained.) After that, go through the lines with `Humongous regions` for a large number on the left of the arrow. Then count the causes, the text in the parentheses after the kind of pause. Last, follow the figure to the right of the arrow over time: a floor that rises under steady load sends you back to Chapter 12.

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

Take the last line first: 487 MB before, 52 MB after, in a heap of 512, and two milliseconds to do it. There's room after the collection, and no word about a failure. The eden line adds something odd, though. Eden had 259 regions when the collection began, and G1 allows it 306 for the next round. This collection came early, for a reason other than a full eden, and the cause names it. The line for humongous regions says how big that reason is: 190 before the pause and 13 after. With a 512 MB heap a region is 1 MB, so any array above half a megabyte gets regions to itself, and 177 of them were garbage. We know who makes them. Chapter 11 ended with the note that the remaining allocation of the service is mostly the manifest export:

```java
// BufferedManifestExporter.java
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
// StreamingManifestExporter.java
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

The first two predictions hold. The flag hid the cause and left 68 MB/s of allocation in place; the code removed 41% of 1.4's, or 31 of those 46 MB/s. The third prediction is wrong. The collections with the alarming name were the *shortest* of the three, and a second round of runs agrees.

The reason is in the log. G1 doesn't copy humongous objects. When a young collection finds that nothing refers to one, it drops the regions as they are, and 177 regions cost almost nothing to give back. (JDK 25 can do this only for arrays of primitives, which `byte[]` is; since JDK 26 it applies to every kind of object.) In 1.5 those convenient packages are gone. Its collections had about 21 regions of survivors to copy, where 1.4's had one.

The last row holds a surprise we hadn't written a prediction for: the flag saved about as much resident memory as the code did. Over two runs it was 112 and 143 MB less with the flag, 125 and 113 MB less with release 1.5. The likely reason is the same for both. Release 1.4 let the heap fill to 510 MB at one point, and the other two never went beyond 340. Heap that is never touched isn't resident.

What only the code removed, then, is the allocation, and neither change made the pauses shorter. For this service, whose pauses were never the problem, 1.5 is still a good trade. The flag got rid of a frightening line in the log and made the pauses a few milliseconds longer. Set the region size when the large arrays come from code you can't change *and* you have measured a reason: evacuation failures or full collections in the log, or resident memory you want back from a heap that isn't pre-touched (Chapter 15).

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

> **On JDK 27:** G1 aims to spend less CPU on collecting. Its target share, set by `GCTimeRatio`, went from about 8% to about 4% in JDK 26. Where `-Xms` is below `-Xmx`, expect G1 to use more heap after an upgrade to get there.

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

Two columns repeat well enough to put the collectors in order. RSS follows how much of the heap a collector touches before it goes back to the start, with Serial at the bottom and ZGC, at 512 MB, highest. The CPU of the GC threads goes the same way: averaged over the two runs, ZGC uses three to five times what G1 does and eight to twelve times what Serial and Parallel do, because it does its work while the application runs. Treat the ratios as rough, since ZGC's own two runs at 512 MB, 8 and 19 ms, are more than a factor of two apart. They also don't contradict the "little" of Chapter 5. There we counted all CPU outside the working thread of a busy program, JIT compiler included; here we count only the GC threads, in a service that leaves them nearly idle. The ratio is large and the amount small: 19 ms per second is under two percent of one core.

Read the CPU column and not only the pauses when you compare. A tool that adds up CPU time in pauses reports close to zero for ZGC, which is true and useless. In the `cassandra` example of Chapter 8, most of G1's CPU cost didn't show in the elapsed time, and the authors' likely explanation is that idle cores had absorbed it. In a pod with a CPU quota you may not have any.

Why is there so little to choose here? Because the service gives a collector so little to do. It allocates 44 MB/s and keeps about 55 MB alive, so even 256 MB is more than four times the live set, on the flat part of the curve. Release 1.0, with three times the allocation and 200 MB left after each collection, would have offered more to tune. That work went into the code instead.

### When the Collector Does Matter

Other services do give the collector enough to do, and there the choice shows. Netflix reported in 2024 that more than half of its critical streaming video services ran on JDK 21 with generational ZGC. In the worst case they had evaluated, the older non-generational ZGC had used 36% more CPU than G1, and the generational one turned that into "a nearly 10% improvement." They also named the exceptions: workloads that did better with G1 "tend to be more throughput oriented, with very spiky allocation rates and long running tasks holding objects for unpredictable periods." Gunnar Morling showed both sides in 2025 with two programs. In a small service at a thousand requests a second, ZGC and G1 were equal up to p99 and ZGC was ahead beyond it. In a synthetic benchmark that kept all 16 cores busy and allocated about 30 GB/s, ZGC couldn't free memory fast enough, stalled the allocating threads, and G1 won. Those are the stalls of Chapter 5.

From these cases and our own table we'd suggest the following starting points.

| Your situation | Start with |
|---|---|
| no strong requirement, or you don't know yet | G1, with only a heap size |
| pauses show in your tail latency, and there is memory and CPU to spare | generational ZGC |
| batch work, where only total time counts | Parallel |
| one CPU and a small heap | Serial or G1; Chapter 15 compares them |

Treat the table as a list of what to measure first. BestGC, a research tool built to choose a collector automatically, picked the best one only about 52% of the time (2023). Two or three measured comparisons under your own load are worth more than any table. Two smaller costs of ZGC belong in the comparison as well: the larger references of Chapter 5, and leaks that have to be found without JFR's `OldObjectSample` from JDK 25.0.4 on (Chapter 12).

## Writing Down the Decision

A tuning decision outlives the memory of why it was made, and that's how start scripts fill up with flags. Three lines next to the setting prevent it: what you chose, what you rejected and on what evidence, and what would make you look again. This is the record for Waybill 1.5:

```
Chose:     G1, named explicitly, with -Xms = -Xmx.
           No other GC flags.
Rejected:  G1HeapRegionSize=8m (hid the cause, kept 68 MB/s;
           saved as much RSS as release 1.5 did)
           MaxGCPauseMillis=20 and 5 (no gain; 5 was worse)
           (both flags tried on release 1.4)
           Serial, Parallel, ZGC (no latency difference we
           could repeat; ZGC used the most memory and CPU)
Revisit:   when heap after GC or the allocation rate is
           several times today's 52 MB and 44 MB/s, or when
           GC pauses show up in the page's p99.
```

The last entry says when the decision expires, so the next person can check two numbers and leave the flags alone.

### Key Points

- Write the goal down in numbers, then remove inherited flags and measure again before you add any.
- Read a GC log from the worst down: full collections, evacuation failures, humongous regions, causes, and the floor after GC. A cause says what started a collection, and it may cost very little.
- Give the heap headroom first and lower the pause goal second. A lower goal buys shorter pauses with more of them and more CPU.
- Compare collectors by numbers that repeat. For a service that allocates little, those are memory and CPU, and "no difference" is a valid result.

# Chapter 15. Running the JVM in a Container

The pod reported ready after 1.4 seconds. Then the first requests arrived, and within a second it was dead. Kubernetes reports exit code 137 and the reason `OOMKilled`. The service's log contains no `OutOfMemoryError`. The heap dump directory, which you configured for exactly this occasion, is empty. That leaves the GC log. Its last pause, a moment before the pod was ready, reads:

```
GC(10) Pause Young (Normal) (G1 Evacuation Pause)
       359M->167M(410M) 19.542ms
```

After that collection the heap was 41% full. Nothing in the JVM's own records says that it was in trouble, and as far as the JVM knew, it wasn't. The limit it hit belongs to the container. The kernel enforces it by killing the process with signal 9 (137 is 128 plus 9), so there is no moment in which Java could throw, log, or dump anything.

The scene is staged, but the run is real: Waybill 1.0 in a container with 512 MB and two CPUs, with 80% of the memory given to the heap. We'll work out what went wrong and end with settings that hold.

## What the JVM Decides by Itself

A JVM in a container knows it's in one. It reads the limits from its cgroup, the Linux kernel's mechanism for limiting a group of processes, and derives its defaults from them, a process called ergonomics. We started a JVM without any flags in several boxes and asked what it had chosen:

| Box | JDK 25 | JDK 27 | Max heap |
|---|---|---|---|
| 1 CPU, 2 GB | Serial | G1 | 512 MB |
| 2 CPUs, 1700 MB | Serial | G1 | 426 MB |
| 2 CPUs, 1792 MB | G1 | G1 | 448 MB |
| 4 CPUs, 4 GB | G1 | G1 | 1,024 MB |
| 2 CPUs, 512 MB | Serial | G1 | 128 MB |

On JDK 25 you get G1 only with at least two CPUs and at least 1792 MB of memory. Below either line you get Serial, silently. The heap is a quarter of the container in every row. In our 512 MB pod that means 128 MB, leaving three quarters of what you pay for to chance.

Choosing for yourself starts with two flags, the collector by name and the heap size. Then check what the JVM made of them. Configured and effective values can differ: in 2025 a user of AWS Fargate with a 4 GB task, JDK 21.0.9, and `MaxRAMPercentage=70` found a maximum heap of 5.31 GB, "even more than the memory available for the ECS Fargate task." The cause was a bug in how the JVM read nested cgroup limits (JDK-8370572), fixed in 25.0.3 and 21.0.11. These commands show the effective values:

```
java -XX:+PrintFlagsFinal -version
java -Xlog:os+container=trace -version
jcmd <pid> VM.flags
```

> **On JDK 27:** The default collector is always G1, whatever the box. If you don't set `-Xms`, the heap starts at 8 MB in every box of this table. An upgrade from 25 can therefore change the collector of a small pod that never named one.

## Eighty Percent for the Heap

A quarter is wasteful, so people raise the share. `-XX:MaxRAMPercentage=80` is a common choice, and it often works, which is the trouble with it. We gave Waybill 1.5 an initial and maximum heap of 80%, 410 MB, in the 512 MB container, and it came through 40 seconds of load without an error. Its memory peaked at 475 MB. It had been 37 MB away from being killed, and no log, metric, or warning of the JVM mentions it.

Release 1.0, with the same settings, died within the first second of load. That's our opening scene. A third run died the same way: release 1.5 again, this time with `-XX:+AlwaysPreTouch`, which makes the JVM touch every page of the heap at startup. Its last collection left the heap 10% full. Without load all three start and idle happily.

The difference between the runs is how much of the 410 MB had become resident. With about 50 MB alive, G1 in the surviving run never got around to touching the whole heap. Release 1.0 filled it at once, and pre-touching filled it on purpose. Once the heap has really taken its 80%, about 100 MB remain for everything else, and "everything else" is a number we hadn't looked up.

Other teams have been here. Liran Mendelovich of Proofpoint described a series of load tests in 2025: "Even though the Java heap size limit was appropriate relative to the resources of the Docker pod, each test generated a Kubernetes OOMKilled error." In that case the missing part was direct memory. Eighty percent isn't always fatal, and there's no smaller percentage that is always safe. A percentage says nothing about the size of the rest.

## A Budget That Adds Up

Chapter 7 gave the sum: the process is the heap plus everything outside it. We can now fill it in. The plan is 256 MB for the heap, a limit for each part that accepts one, and a measurement for the parts that don't. This is release 1.5 under load:

| MB | Our limit | Default | Two arenas |
|---|---|---|---|
| Heap | 256 | 256 | 256 |
| Metaspace | 96 | 5.3 | 5.3 |
| Code | 64 | 11.9 | 11.8 |
| GC structures | – | 41.5 | 41.5 |
| Stacks of 54 threads | – | 5.1 | 5.1 |
| Shared class space | – | 13.7 | 13.7 |
| NMT total, committed | – | 339 | 339 |
| malloc arenas | – | 55, 111 MB | 2, 5 MB |
| RSS | – | 459 | 347 |
| `memory.current`, peak | 512 | 449 | 337 |

The column "Default" comes first. Native memory tracking (NMT) accounts for 339 MB, well inside the box. The kernel, whose opinion counts, sees 449. That leaves 63 MB, and we haven't yet used any of the 64 MB we intend to allow for direct buffers. The budget is broken although each line in it is fine.

The missing 111 MB are the glibc malloc arenas from Chapter 7, 55 of them for our 54 threads. NMT can't show them, because they belong to the C library. The environment variable `MALLOC_ARENA_MAX=2` limits their number, and the last column shows the result. NMT's total is the same to within 0.1 MB, and the process is 112 MB smaller.

This also explains the deaths in the last section, which happened with the default arenas. We repeated both runs with the variable set and the heap still at 80%, and both survived, with peaks of 494 and 503 MB. A margin of 9 MB is nothing to be proud of, but it shows where the memory had gone.

### Check Yours

Please don't copy that variable just because it's printed here. The arenas are this large in our runs for two reasons that may not apply to you. The service has many threads, and our Linux machine, the virtual machine behind Docker on a laptop, has transparent huge pages set to `always`. With that setting an arena that needs a few kilobytes can be given 2 MB at once. We also tried turning huge pages off for the process alone, in the Spring Boot edition, and most of the arena memory disappeared without the variable.

Find out in three steps:

1. Run `cat /sys/kernel/mm/transparent_hugepage/enabled` on the node. The active setting is in brackets. With `[madvise]` you may not have most of this problem.
2. Compare `VmRSS` in `/proc/<pid>/status` with NMT's committed total, under load and with `AlwaysPreTouch` on. Do this in a test pod with memory to spare, because the flag makes the whole heap resident at once. If RSS is far above it, something outside NMT's view is resident. Without pre-touching, a small difference proves nothing: heap that is committed but untouched can hide arenas of the same size. In that case, find the arenas in `smaps` (Chapter 7).
3. Rule out a native leak with the steps of Chapter 13. Then set the variable, and measure RSS again the same way.

If the third step changes nothing, take the variable out. It has a price in principle, since threads sharing two pools can wait for each other. We didn't measure that. In the Presto report of Chapter 13, CPU time rose by about 0.7%. An image based on Alpine uses musl instead of glibc, and there the variable means nothing.

## Settings for a 512 MB Pod

With the arenas under control, the budget closes:

```mermaid
flowchart TB
  subgraph P["Container limit: 512 MB"]
    H["Heap: 256"] --- N["Rest of NMT: about 83"]
    N --- A["malloc arenas: 5"]
    A --- D["Direct buffers: up to 64"]
    D --- F["Left free: about 100"]
  end
```
Figure 1. The 512 MB budget, in MB. The first three parts were measured, the fourth is a limit.

And these are the settings that produce it:

```
MALLOC_ARENA_MAX=2        # environment variable, not a JVM flag

-Xms256m -Xmx256m -XX:+UseG1GC -XX:+AlwaysPreTouch
-XX:MaxDirectMemorySize=64m
-XX:MaxMetaspaceSize=96m
-XX:ReservedCodeCacheSize=64m
```

The logging, NMT, and heap dump options from earlier chapters stay as they were.

We give the heap an absolute size because it came out of a sum. A percentage makes sense when one image runs in containers of several sizes, after you've done the sum for the smallest. `-Xms` equals `-Xmx` because this process has the container to itself and we know what it needs. The price is that memory the code no longer needs doesn't go back. On our scoreboard, heap after GC fell from 200 to 55 MB between releases 1.0 and 1.3, and RSS stayed around 600. It fell to about 480 with release 1.5, because G1 no longer filled the whole heap, but once `AlwaysPreTouch` has touched every page, even that saving is gone. The dependable way to a smaller bill is a smaller heap.

`AlwaysPreTouch` makes the heap's share visible from the start instead of letting it creep up over days. It covers only the heap: as we just saw, a process can pre-touch happily and still die when the requests arrive.

Can every release live in 256 MB? We put release 1.0 into the same pod. It survived our 30 seconds and answered every request, the tracking page with a p99 below 2 ms, but it was hard work. In two runs G1 paused 217 and 120 times, 20 and 28 of those collections reported evacuation failures, and 173 and 194 of the 256 MB were still in use after GC. Release 1.5 paused 9 times and came down to 52 MB. It wasn't quicker, though: in the run with two arenas the tracking page had a p99 of 6 ms. The smaller live set from Chapters 10 to 12 is what lets us choose the smaller heap.

## CPU Limits

The JVM derives its thread counts from the CPU *limit* and rounds up. It ignores Kubernetes CPU *requests*. In a container with only a request, on our host with ten processors, it started nine GC threads. If you leave the limit out on purpose, set `-XX:ActiveProcessorCount` yourself.

A limit is a quota of CPU time per period of 100 ms. When the process has used it up, all its threads wait for the next period, including those in the middle of a garbage collection. We could see that in a pod with one CPU at 4,000 requests a second: pauses that normally take 2 to 7 ms were stretched to between 84 and 89 ms, with Serial as well as with G1. When a pause in the log is long although its `User` and `Sys` times are small, check `nr_throttled` in the container's `cpu.stat` before you touch the collector. Check it as well when latency jumps while the pauses stay short. One of our runs in the 512 MB pod was throttled during the measurement even with two CPUs, and Chapter 16 shows what that did to it.

### Serial or G1 in a Small Pod

JDK 25 would have picked Serial for this box, and we overruled it. Was that right? There's an argument on record. In 2025, on the OpenJDK mailing list, Monica Beckwith reported SPECjbb2015 results from containers with one and two cores and 2 GB in which "G1GC consistently outperforms SerialGC." Pepperdine wrote in a later thread that he had "benchmarks that do better with the serial collector with smaller heaps." So we measured our own case, twice each, before we had limited the arenas:

| 2 CPUs, 1,000 requests/s | G1 | Serial |
|---|---|---|
| Pauses in 30 s | 9 / 9 | 19 / 19 |
| Pause time in total | 59 / 74 ms | 44 / 48 ms |
| `memory.current` | 441 / 446 MB | 416 / 418 MB |

Serial pauses twice as often and more briefly, and it saves about 25 MB. The latencies of the two overlapped so much that we can't put them in order. We keep G1. It's the default for this box from JDK 27 on, so an upgrade won't change the collector, and it will cope better if the live set grows one day. The 25 MB are the price, and it's fair to disagree about it.

With a single CPU, Serial is just as good a choice. In that box the collector made less difference than the first few seconds, when loading, JIT compilation, and the first requests competed for one processor and the quota ran out in period after period. More CPU at startup would have helped more than either collector.

## The Same Budget for the Spring Boot Edition

Will the settings carry over to the Spring Boot edition of release 1.5? Chapter 7 measured what the framework adds outside the heap: about 11,000 classes, 104 threads, and some 49 MB of Metaspace. Before reading on, go back to the limits above and guess which one gives way.

None of them does. In the 512 MB pod, Metaspace needs 49 of 96 MB and the code cache 20 of 64, and NMT's total comes to 438. By the budget it fits. But when we started it without `MALLOC_ARENA_MAX`, this happened:

```
  0.0 s   379 MB    20 threads
  1.0 s   437 MB    22 threads
  2.0 s   450 MB    22 threads
  2.5 s   511 MB    49 threads
  ...
  7.2 s   509 MB    49 threads
load starts
exit 137, OOMKilled true
```

The jump at 2.5 seconds is Tomcat creating its threads. The process then sits idle for five seconds, 3 MB below the limit, and the first requests kill it. Being at the limit isn't yet fatal, and that makes it treacherous: a readiness probe would have sent this pod its traffic.

With the variable set, the same pod survives at a peak of 457 MB. We still wouldn't run it that way. The 55 MB left over can't hold the 64 MB of direct buffers that our own settings permit. For the Spring edition we therefore change one number, `--memory=640m`, and keep everything else. The peak is then 452 MB, with room for the direct buffers and more. What carried over was the procedure: measure the parts, compare RSS with NMT, and add up what you've allowed.

## Before the Next Incident

A container takes its files with it when it goes. Put GC logs, heap dumps, and flight recordings on a volume, and restrict who can read it, since a dump contains whatever secrets the process held (Chapter 12). Check that the volume can hold a dump the size of the heap. Check the liveness probe as well. Writing a dump stops the application, and a probe that gives up too soon will have the container killed halfway through the evidence.

Diagnosis needs memory too. In one of our runs on a tight 512 MB budget, without the arena limit, a flight recording was on while `memory.current` reached 512 MB. The process survived the load and was killed while shutting down, as it wrote out the recording, and the file was useless. Even `jcmd` counts. It's a small JVM of its own, and when you start it with `kubectl exec` or `docker exec` it runs inside the same limit. Leave some of the budget unspent for the day you need to look inside.

## The Settings, Read Once More

Each line now has a reason and a chapter to go back to.

| Setting | Why | Chapter |
|---|---|---|
| `MALLOC_ARENA_MAX=2` | the C library's pools are invisible to NMT; measured first | 7, 13, 15 |
| `-Xms256m -Xmx256m` | about five times what stays after GC | 4, 10–12 |
| `-XX:+UseG1GC` | named, so that neither box nor version decides | 5, 14 |
| `-XX:+AlwaysPreTouch` | the heap's share is resident from the start | 7 |
| `MaxDirectMemorySize=64m` | without it, the limit is as large as the heap | 7 |
| `MaxMetaspaceSize=96m` | a class loader leak gets a name | 13 |
| `ReservedCodeCacheSize=64m` | room for compiled code, with a ceiling | 6, 7 |

The table is also the argument for having limits at all. A process that outgrows its container dies without a word. When the heap, Metaspace, or the direct buffers outgrow their own limit, you get an error that says which part it was. (A full code cache is quieter: the JVM logs a warning and compiles less.) In the next chapter, one of these lines does exactly that.

### Key Points

- Name the collector and size the heap yourself, then check the values the JVM really uses.
- Exit code 137 leaves no error and no dump. A half-empty heap in the last GC line fits an `OOMKilled` pod perfectly well.
- Budget the whole process, and compare RSS with NMT's total under load, with the heap pre-touched. If they differ by a lot, find out why before you change the heap.
- `MALLOC_ARENA_MAX=2` saved us over 100 MB on one kind of host. Check yours, after you've ruled out a leak.
- Leave memory unspent for direct buffers and for diagnosis.

# Chapter 16. Diagnosing a Service from End to End

Imagine it's Friday afternoon. Release 1.6 of Waybill went out after lunch with one new feature: `GET /labels/{trackingId}` returns the shipping label of a parcel as an image. The tests passed, and for a while the graphs looked as they always do. Now the label desk reports errors. The author of the feature is on a train, and the two of you still in the office have never opened the code.

In every earlier chapter we knew roughly what we'd find, because the chapter was about it. Here only the procedure is given, the five steps of the diagnostic loop from Chapter 1. We replay the afternoon in the pod from Chapter 15, with 512 MB, two CPUs, those settings, and a flight recording running. The load is the usual thousand requests a second plus 30 labels a second, each for a different parcel.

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

A tired person reads `Pause Full` and says that the heap is too small. It's a reasonable first guess, since full collections usually mean that G1 has run out of room. If it were right, the number before the arrow would be close to 256 and the one after it not far below. The log says 154 and 50. The next collection starts with 51 MB in a heap of 256, when there is nothing to collect at all. A bigger heap would be just as empty. And the cause in parentheses, `System.gc()`, means that a program asked for the collection. We search our code for the call and don't find one.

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

If you had looked only at the GC log and the tracking page, you would now go home. The log is clean, and the page has really improved. But the number of failed labels is the same to the last one, and they still take half a second to fail. The flag removed a consequence of the problem, along with the clearest evidence for it. In a week there would be a ticket about labels, and the GC log would have nothing to say.

This is why the loop asks for the symptom first. We began with label requests that fail, so a fix that leaves 423 failures isn't one. We take the flag out again.

There's a second reason to leave it out. In a service that uses direct buffers correctly, those collections are how memory from dropped buffers comes back in time. A Stack Overflow answer from 2015 warned that with the flag set, "memory allocated by direct buffers may accumulate for a long time before it is collected." In Chapter 7 a program that kept no buffer at all ran into the limit as soon as the flag was on.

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

Read it from the bottom. A label is requested, the label cache allocates a direct buffer, and the JDK itself calls `System.gc()`. That's the safeguard of Chapter 7: at the limit for direct memory, the JDK asks for a collection, hoping that it frees some buffers.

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

**4. Predict, then change one thing.** A cache needs a limit, and these entries should be limited by their bytes. Release 1.7 uses Caffeine and keeps the labels in ordinary heap buffers:

```java
// WeighedLabelCache.java
labels = Caffeine.newBuilder()
        .maximumWeight(maxBytes)
        .weigher((String id, ByteBuffer label) -> label.capacity())
        .build(this::paint);
```

`maxBytes` is 16 MB, room for about 400 labels. Caffeine offers soft values as well, but its author advises against them, as we saw in Chapter 12.

Our prediction, written down before the run: no failed labels, no `Pause Full`, and an overall p99.9 far below half a second, because no request waits for direct memory any more. Heap after GC must go *up*, by a good 16 MB at least, because the labels have moved there. If it doesn't, we've misunderstood something.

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

The work differs far more when both releases have to live in the 512 MB pod. In two runs of 30 seconds, release 1.0 paused 217 and 120 times, 20 and 28 collections couldn't find enough room to copy into, and up to 194 of the 256 MB stayed in use after GC. Release 1.7 paused 9 times in each of three runs, never had an evacuation failure, and came down to 52 MB under this load, which asks for no labels. It used 0.21 to 0.29 cores, where 1.0 used 0.34 and 0.63.

Latency in the pod didn't improve. The p99 of the tracking page was 1.1 and 1.7 ms with release 1.0, and 0.8, 1,326, and 3.7 ms with release 1.7. The p99.9 of all requests was higher in every run of release 1.7: 8.0, 1,519, and 27 ms, against 5.1 and 7.3. Its pauses are fewer but longer, up to 12 ms instead of 6, which can explain only a part of that. Five short runs are too few to call release 1.7 slower, and they don't show it to be faster.

The run of release 1.7 with a p99 of 1.3 seconds used the settings we recommend. The collector wasn't the cause, since the longest pause of that run took 11 ms. The pod had hit its CPU limit: `cpu.stat` counted 19 throttled periods during the measurement, against none in the other four runs. We didn't find what used up the quota. If you see a run like this, compare `nr_throttled` before and after it, and repeat the run several times before you credit or blame a release. If the throttling comes back, raise the CPU limit or profile the CPU while it happens.

Two of the most valuable changes can't be seen in the scoreboard. Release 1.3 stopped two leaks, and it took the ten days of Chapter 12 to show it, 146.3 MB on the last day against 5.9. Release 1.7 prevented the incident you've just read. A measurement of 30 seconds is good at measuring what a service does all the time, and blind to what it does eventually.

It's also worth asking where the improvements came from. Smaller parcels, less garbage, bounded caches, all of that was code. The settings gave us something else: a container that isn't exceeded by surprise, memory that isn't spent on malloc arenas, and a failure that came with a name. Only two flags in the whole book made the same data smaller. Compact object headers save 8 bytes on some objects, and string deduplication gave back half of what sharing the strings in code did.

The platform will go on taking over some of this work. Those headers are one example. The next may be value objects, which give up their identity so that the JVM can store them more densely. They're targeted to JDK 28 as a preview, due March 2027. When they arrive, you'll know how to find out what they're worth for your service, because the procedure for that is the one you've just used.

## Answering the Ticket

One thing has been open since the first page. *Please double the memory for Waybill.* The author has moved on to another project, but tickets deserve an answer:

> Hello,
>
> We looked into this and won't double the memory. You were right about both things you noticed. Memory use was high because each parcel was stored in far more objects than it needed. Restarting helped because two maps in the service grew with every new parcel and nothing ever removed an entry. Both are fixed. One thing still grows: the ledger behind the manifests keeps eight bytes for every scan and is never emptied. On a day like the ones we replayed, that's about 2 MB. The next release will put a limit on it.
>
> Waybill now runs in a pod with 512 MB. After a garbage collection it uses about 90 of its 256 MB of heap, labels included, so there's room for more parcels. The scheduled restarts can be further apart now, but please keep them on the calendar until the ledger has its limit.
>
> If memory grows again, please don't restart it first. Compare heap after GC today with the same number a week ago. If it has risen, take a heap dump and see who holds the objects. If it hasn't, look outside the heap: direct buffers, threads, class loaders. The dashboard has a panel for each of them now.
>
> We're closing this ticket. If you see something odd, open a new one and tell us what you saw. The first one was a good start.

# Appendix A. Flags in This Book

These are the main flags in this book, with their defaults in JDK 25. We read the defaults from a JVM of version 25.0.5.1 with `-XX:+PrintFlagsFinal`. "Ergonomic" means that the JVM chooses the value when it starts, by looking at the machine. A flag in this list isn't a recommendation. The chapter named beside it says when the flag helps and what it costs.

Ask your own JVM before you rely on any default. `java <your flags> -XX:+PrintFlagsFinal -version` prints the flags with the values they end up with (diagnostic and experimental ones only after you've unlocked them), and `jcmd <pid> VM.flags` prints those that you or the JVM have set in a process that is running.

Most flags are fixed once the JVM has started. A few can be changed while it runs, among them `HeapDumpOnOutOfMemoryError` and `HeapDumpPath`. If a service is about to run out of memory and you forgot to ask for a dump, `jcmd <pid> VM.set_flag HeapDumpOnOutOfMemoryError true` still helps. You'd lose that setting at the next restart, so put it in the startup script as well.

If you inherit a list of flags, go through it with this table and with the chapters named in it. For each one, ask what was measured when it was added. Where nobody knows, take it out in a test environment, run the same load, and compare. Many flags were set for a JDK whose defaults have long since changed.

## Heap and Collector

| Flag | Default in JDK 25 | What it does | Chapter |
|---|---|---|---|
| `-Xms`, `-Xmx` | 1/64 and 1/4 of memory | initial and maximum heap | 4, 15 |
| `-XX:+UseSerialGC`, `+UseParallelGC`, `+UseG1GC`, `+UseZGC` | ergonomic: G1 or Serial | names the collector | 5, 14, 15 |
| `MaxRAMPercentage` | 25 | maximum heap as a share of memory | 15 |
| `InitialRAMPercentage` | 1.5625 | initial heap as a share of memory | 15 |
| `AlwaysPreTouch` | off | touches every heap page at startup | 15 |
| `MaxGCPauseMillis` | 200 | G1's pause goal | 5, 14 |
| `G1HeapRegionSize` | ergonomic, 1 to 32 MB | size of a G1 region | 5, 14 |
| `SoftRefLRUPolicyMSPerMB` | 1000 | how long soft references last per free MB | 4, 16 |
| `ActiveProcessorCount` | detected from the CPU limit | overrides the number of processors | 15 |
| `DisableExplicitGC` | off | ignores `System.gc()` | 7, 16 |
| `UseTLAB` | on | thread-local allocation buffers | 3 |

## Object Layout and the JIT Compiler

| Flag | Default in JDK 25 | What it does | Chapter |
|---|---|---|---|
| `UseCompactObjectHeaders` | off | 8-byte object headers | 2, 10 |
| `UseCompressedOops` | on below about 32 GB, off with ZGC | 4-byte references | 2 |
| `UseStringDeduplication` | off | shares equal `byte[]` between strings | 10 |
| `DoEscapeAnalysis` | on | lets C2 remove allocations | 6, 11 |
| `PrintCompilation` | off | prints each compiled method | 6 |
| `AOTCacheOutput`, `AOTCache` | not set | writes or uses an AOT cache | 6 |
| `AOTMode` | not set | `on` refuses to start if the cache named in `AOTCache` can't be used; for tests, not production | 6 |

## Memory Outside the Heap

| Flag | Default in JDK 25 | What it does | Chapter |
|---|---|---|---|
| `MaxDirectMemorySize` | 0, meaning as much as the maximum heap | limit for direct buffers | 7, 15, 16 |
| `MaxMetaspaceSize` | unlimited | limit for class metadata | 13, 15 |
| `ReservedCodeCacheSize` | 240 MB | room for compiled code | 15 |
| `NativeMemoryTracking` | off | `summary` turns on NMT | 7, 9 |

`MALLOC_ARENA_MAX` belongs in this group but isn't a JVM flag. It's an environment variable read by glibc, the C library in most Linux images, and it limits the number of malloc arenas. Set it in the Dockerfile or the pod specification. It has no meaning in an image built on musl. Chapter 15 shows how to find out whether you need it.

## Logs, Dumps, and Profiling

| Flag | Default in JDK 25 | What it does | Chapter |
|---|---|---|---|
| `-Xlog` | warnings only | unified logging, GC log included | 2–6, 10, 14, 15 |
| `HeapDumpOnOutOfMemoryError`, `HeapDumpPath` | off | writes a heap dump | 12, 15 |
| `ExitOnOutOfMemoryError` | off | ends the process, with exceptions | 7, 12, 16 |
| `StartFlightRecording` | not set | starts JFR with the JVM | 9 |
| `DebugNonSafepoints` | off | more exact profiles of inlined code | 9 |

`DebugNonSafepoints` is a diagnostic flag. Write `-XX:+UnlockDiagnosticVMOptions` in front of it.

## Our Two Sets of Settings

From Chapter 1 to Chapter 14, Waybill runs with the first set. It's written here as an argument file, so that you can start the JVM with `java @waybill.opts`. In such a file the log option needs no quotes. On a command line, put single quotes around it, or a shell like zsh will try to expand the asterisk.

```
-Xms512m -Xmx512m -XX:+UseG1GC
-Xlog:gc*,safepoint:file=gc.log:time,uptime,level,tags:filecount=5,filesize=20m
-XX:NativeMemoryTracking=summary
-XX:+UnlockDiagnosticVMOptions -XX:+DebugNonSafepoints
-XX:+HeapDumpOnOutOfMemoryError -XX:HeapDumpPath=dumps
-XX:+ExitOnOutOfMemoryError
```

Chapter 15 works out the second set, for a container with 512 MB and two CPUs, and Chapter 16 uses it. The first line below replaces the first line above, the other two are new, and the rest stays the same. The environment also contains `MALLOC_ARENA_MAX=2`. These numbers fit Waybill. What you can carry over to your service is the way Chapter 15 arrives at them.

```
-Xms256m -Xmx256m -XX:+UseG1GC -XX:+AlwaysPreTouch
-XX:MaxDirectMemorySize=64m -XX:MaxMetaspaceSize=96m
-XX:ReservedCodeCacheSize=64m
```

## Moving from JDK 25 to JDK 27

Some defaults change without a word in your configuration changing:

| Setting | JDK 25 | JDK 27 |
|---|---|---|
| Default collector | G1 with at least 2 CPUs and 1,792 MB, otherwise Serial | always G1 |
| Compact object headers | off | on |
| Initial heap without `-Xms` | 1/64 of memory | 8 MB in every container we tried |
| G1's goal for GC CPU (`GCTimeRatio`) | 12, about 8% | 24, about 4% (since JDK 26) |

And some old flags are no longer accepted. We started both versions with each of these:

| Flag | JDK 25.0.5.1 | JDK 27.0.1.1 |
|---|---|---|
| `-XX:+ZGenerational` | ignored with a warning | **doesn't start** |
| `-XX:LockingMode=2` | warning | **doesn't start** |
| `-XX:PretenureSizeThreshold=1m` | accepted | **doesn't start** |
| `-XX:MaxRAM`, `-XX:+ParallelRefProcEnabled`, `-XX:+AggressiveHeap` | accepted | ignored with a warning |
| `-XX:InitiatingHeapOccupancyPercent=40` | accepted | works, with a warning that it's now `G1IHOP` |

You can find out in a second whether your own list is affected. Run the new JDK with your flags and nothing else, `java <your flags> -version`, before any service depends on it.

# Appendix B. Commands and First Evidence

When something is wrong, the first question is which screen to open. This appendix goes from the symptom to the first piece of evidence, and then lists the commands. It's the second and third step of the diagnostic loop from Chapter 1 in the form of a table: place the symptom, then pick the evidence that could prove you wrong.

## From Symptom to First Evidence

If your service uses Spring Boot's Actuator or Micrometer in some other way, the third column names a meter that shows the same thing, or part of it, on a dashboard. Where there is no name, we know of no meter that would do.

| Symptom | Look at this first | Meter | Chapter |
|---|---|---|---|
| Users wait, p99 is high | GC and safepoint log at the same minute, then a wall-clock profile | `jvm.gc.pause` | 8, 9 |
| CPU is high | a CPU profile, and the share of the GC threads | `process.cpu.usage` | 9 |
| Collections are frequent | allocation rate from two log lines, then an allocation profile | `jvm.gc.memory.allocated` | 3, 11 |
| `Pause Full` in the log | the reason in parentheses, and the heap before and after | `jvm.gc.pause`, tag `cause` | 4, 14, 16 |
| Heap after GC keeps rising | two class histograms some hours apart | `jvm.gc.live.data.size` | 12 |
| `OutOfMemoryError` | the rest of the message, which names the kind of memory | | 7, 12 |
| Exit code 137, no Java error | the container's limit against RSS, item by item | | 15 |
| RSS rises, heap doesn't | native memory tracking, baseline and difference | `jvm.buffer.memory.used`, tag `id:direct` | 7, 13 |
| Class count keeps rising | class loaders after a full collection | `jvm.classes.loaded` | 13 |
| Slow only after a deployment | latency of the first requests, compilation log | | 6 |

Two warnings about the meters. `jvm.gc.live.data.size` changes only when a collection has dealt with the old generation, so it can stand still, or stay at zero, for a long time in a healthy service. And the pause meter counts what the JVM reports to it. For the time a user waited, you need a measurement from outside, as Chapter 8 explains.

The `cause` tag of `jvm.gc.pause` has the same text as the log. An alert on `System.gc()` would have caught the incident in Chapter 16, and this is how to ask for it by hand (8081 is the management port of our example):

```
curl -sG localhost:8081/actuator/metrics/jvm.gc.pause \
    --data-urlencode 'tag=cause:System.gc()'
```

## Reading a GC Log

Go through a log in this order and stop at the first thing that is out of line. Chapters 4, 5, and 14 explain each of them.

1. `Pause Full`. There should be none, except those you asked for. If the numbers before and after are nearly the same and both close to the size in parentheses, the heap is full of live objects.
2. `Evacuation Failure: Allocation` or `Allocation Stall`. The collector ran out of room to work in.
3. The heap after each collection, the number to the right of the arrow. Compare it over hours.
4. The reasons in parentheses, and how often each one appears.
5. Only then the length of the pauses.

To get such a log:

```
java '-Xlog:gc*,safepoint:file=gc.log:time,uptime,level,tags' ...
```

Add `-Xlog:gc+age=trace` for the age table of Chapter 4. It goes to standard output unless you name a file for it as well.

## A Running JVM: `jcmd`

`jcmd` comes with the JDK. In a container, remember that it's a JVM too and counts against the same memory limit when you start it with `docker exec`.

| Command after `jcmd <pid>` | Shows |
|---|---|
| `GC.class_histogram` | objects and bytes per class |
| `GC.heap_dump <file>` | writes a heap dump |
| `GC.heap_info` | size and use of the heap |
| `GC.run` | asks for a collection, logged as `Diagnostic Command` |
| `VM.native_memory summary` | memory by category, if NMT is on |
| `VM.native_memory baseline` | remembers the current state |
| `VM.native_memory summary.diff scale=MB` | the change since the baseline |
| `VM.metaspace` | Metaspace, used and committed |
| `VM.classloaders` | the tree of class loaders |
| `VM.classloader_stats` | classes and bytes per loader |
| `Compiler.codecache` | room for compiled code |
| `System.trim_native_heap` | returns free memory from glibc (Linux only) |
| `Thread.print` | all platform threads with their stacks |
| `VM.flags` | the flags that you or the JVM have set |

The first two run a full collection before they start, unless you add `-all`, and `GC.run` is one by definition. Your service stands still while they work. A heap dump also contains everything the service had in memory, passwords and customer data included, so treat the file accordingly. A relative file name, here and in the next section, is resolved in the working directory of the JVM, not in yours.

## Recordings: JFR

Start a recording on a process that's already running, take a copy of it, and read it without leaving the terminal:

```
jcmd <pid> JFR.start name=app settings=default maxsize=250m maxage=1h
jcmd <pid> JFR.dump name=app filename=app.jfr

jfr summary app.jfr
jfr view gc-pauses app.jfr
jfr view hot-methods app.jfr
jfr view allocation-by-class app.jfr
jfr view allocation-by-site app.jfr
```

To look for a leak, ask for the paths to the GC roots when you dump. You don't have to know it when you start. Collecting the paths can stop the service for a moment. The line that allocated each object is recorded only with the `profile` settings. With ZGC the event is switched off from JDK 25.0.4 on, and the output is empty.

```
jcmd <pid> JFR.dump name=app path-to-gc-roots=true filename=leak.jfr
jfr print --events OldObjectSample leak.jfr
```

## Flame Graphs: async-profiler

These are for async-profiler 4.6. Start the JVM with `-XX:+UnlockDiagnosticVMOptions -XX:+DebugNonSafepoints` so that inlined methods show up under their own name.

```
asprof -e cpu -d 30 -f cpu.html <pid>
asprof -e wall -t -i 50ms -d 30 -f wall.html <pid>
asprof -e alloc --total -d 30 -f alloc.html <pid>
asprof -e alloc --live --total -d 60 -f live.html <pid>
asprof -e lock -d 30 -f lock.html <pid>
```

With `--total` the third counts bytes instead of samples, and so does the fourth, but only for the objects that are still alive at the end. For native memory, record to a file and ask the converter for what was never freed:

```
asprof -e nativemem -d 60 -f native.jfr <pid>
jfrconv --nativemem --leak --total native.jfr leak.html
```

## Heap Dumps: Eclipse MAT

MAT 1.17 can run without its window, on a server or in a container. Options go before the name of the report. Queries stop at 500 rows unless you raise the limit.

```
ParseHeapDump.sh app.hprof -format=txt -unzip \
    org.eclipse.mat.api:suspects
ParseHeapDump.sh app.hprof -format=txt -unzip -limit=1000000 \
    "-command=histogram" org.eclipse.mat.api:query
```

Before you pass a dump on, export a redacted copy. `BASIC` blanks characters and bytes, and with them all strings, but leaves numbers such as `long` fields. `FULL` blanks those too. Keep the map file to yourself, because it holds the original names.

```
ParseHeapDump.sh app.hprof -output=safe.hprof -redact=BASIC \
    -map=safe.map org.eclipse.mat.hprof:export
```

# References

## Papers

- Edd Barrett, Carl Friedrich Bolz-Tereick, Rebecca Killick, Sarah Mount, and Laurence Tratt. [Virtual Machine Warmup Blows Hot and Cold](https://doi.org/10.1145/3133876). OOPSLA, 2017.
- Stephen M. Blackburn and others. [Rethinking Java Performance Analysis](https://doi.org/10.1145/3669940.3707217). ASPLOS, 2025.
- Michael D. Bond and Kathryn S. McKinley. [Bell: Bit-Encoding Online Memory Leak Detection](https://doi.org/10.1145/1168857.1168866). ASPLOS, 2006.
- Humphrey Burchell, Octave Larose, Sophie Kaleba, and Stefan Marr. [Don't Trust Your Profiler: An Empirical Study on the Precision and Accuracy of Java Profilers](https://doi.org/10.1145/3617651.3622985). MPLR, 2023.
- Humphrey Burchell and Stefan Marr. [Divining Profiler Accuracy: An Approach to Approximate Profiler Accuracy through Machine Code-Level Slowdown](https://doi.org/10.1145/3763180). OOPSLA, 2025.
- Jeffrey Dean and Luiz André Barroso. [The Tail at Scale](https://doi.org/10.1145/2408776.2408794). Communications of the ACM 56(2), 2013.
- David Detlefs, Christine Flood, Steve Heller, and Tony Printezis. [Garbage-First Garbage Collection](https://doi.org/10.1145/1029873.1029879). ISMM, 2004.
- Andy Georges, Dries Buytaert, and Lieven Eeckhout. [Statistically Rigorous Java Performance Evaluation](https://doi.org/10.1145/1297027.1297033). OOPSLA, 2007.
- Matthew Hertz and Emery D. Berger. [Quantifying the Performance of Garbage Collection vs. Explicit Memory Management](https://doi.org/10.1145/1094811.1094836). OOPSLA, 2005.
- Maria Jump and Kathryn S. McKinley. [Cork: Dynamic Memory Leak Detection for Garbage-Collected Languages](https://doi.org/10.1145/1190216.1190224). POPL, 2007.
- Nick Mitchell and Gary Sevitsky. [The Causes of Bloat, the Limits of Health](https://doi.org/10.1145/1297027.1297046). OOPSLA, 2007.
- Todd Mytkowicz, Amer Diwan, Matthias Hauswirth, and Peter F. Sweeney. [Evaluating the Accuracy of Java Profilers](https://doi.org/10.1145/1806596.1806618). PLDI, 2010.
- Todd Mytkowicz, Amer Diwan, Matthias Hauswirth, and Peter F. Sweeney. [Producing Wrong Data Without Doing Anything Obviously Wrong!](https://doi.org/10.1145/1508244.1508275). ASPLOS, 2009.
- Ohad Shacham, Martin Vechev, and Eran Yahav. [Chameleon: Adaptive Selection of Collections](https://doi.org/10.1145/1542476.1542522). PLDI, 2009.
- Lukas Stadler, Thomas Würthinger, and Hanspeter Mössenböck. [Partial Escape Analysis and Scalar Replacement for Java](https://doi.org/10.1145/2544137.2544157). CGO, 2014.
- Sanaz Tavakolisomeh, Rodrigo Bruno, and Paulo Ferreira. [BestGC: An Automatic GC Selector](https://doi.org/10.1109/ACCESS.2023.3294398). IEEE Access 11, 2023.
- David Ungar. [Generation Scavenging: A Non-disruptive High Performance Storage Reclamation Algorithm](https://doi.org/10.1145/800020.808261). 1984.
- William A. Wulf and Sally A. McKee. [Hitting the Memory Wall: Implications of the Obvious](https://doi.org/10.1145/216585.216588). ACM SIGARCH Computer Architecture News 23(1), 1995.

## Official Documentation and Tools

- async-profiler. [Project page](https://github.com/async-profiler/async-profiler) and [CPU Sampling Engines](https://github.com/async-profiler/async-profiler/blob/master/docs/CpuSamplingEngines.md). Version 4.6.
- Eclipse Memory Analyzer. [Dominator Tree](https://help.eclipse.org/latest/topic/org.eclipse.mat.ui.help/concepts/dominatortree.html). Eclipse documentation.
- Kotlin. [Inline value classes](https://kotlinlang.org/docs/inline-classes.html). Kotlin documentation.
- OpenJDK. [Java Microbenchmark Harness (JMH)](https://github.com/openjdk/jmh) and [Java Object Layout (JOL)](https://github.com/openjdk/jol).
- OpenJDK. [JDK-8370572](https://bugs.openjdk.org/browse/JDK-8370572), the bug in reading nested cgroup limits. JDK Bug System.
- OpenJDK. JDK Enhancement Proposals: [JEP 439: Generational ZGC](https://openjdk.org/jeps/439), [JEP 444: Virtual Threads](https://openjdk.org/jeps/444), [JEP 450: Compact Object Headers (Experimental)](https://openjdk.org/jeps/450), [JEP 509: JFR CPU-Time Profiling (Experimental)](https://openjdk.org/jeps/509), [JEP 516: Ahead-of-Time Object Caching with Any GC](https://openjdk.org/jeps/516), [JEP 518: JFR Cooperative Sampling](https://openjdk.org/jeps/518), [JEP 519: Compact Object Headers](https://openjdk.org/jeps/519), [JEP 522: G1 GC: Improve Throughput by Reducing Synchronization](https://openjdk.org/jeps/522), [JEP 534: Compact Object Headers by Default](https://openjdk.org/jeps/534), [JEP 546: Adaptive Heap Sizing for ZGC](https://openjdk.org/jeps/546).
- Oracle. [HotSpot Virtual Machine Garbage Collection Tuning Guide, Release 25](https://docs.oracle.com/en/java/javase/25/gctuning/).
- Oracle. Java Virtual Machine Guide, Release 25: [Performance Enhancements](https://docs.oracle.com/en/java/javase/25/vm/java-hotspot-virtual-machine-performance-enhancements.html) and [Native Memory Tracking](https://docs.oracle.com/en/java/javase/25/vm/native-memory-tracking.html).
- Oracle. Troubleshooting Guide, Release 25: [Troubleshoot Memory Leaks](https://docs.oracle.com/en/java/javase/25/troubleshoot/troubleshooting-memory-leaks.html).
- Spring Boot reference documentation: [Caching](https://docs.spring.io/spring-boot/reference/io/caching.html), [Efficient Deployments](https://docs.spring.io/spring-boot/reference/packaging/efficient.html), [Endpoints](https://docs.spring.io/spring-boot/reference/actuator/endpoints.html).

## Articles

- GOV.UK Verify. [Using jemalloc to get to the bottom of a memory leak](https://technology.blog.gov.uk/2015/12/11/using-jemalloc-to-get-to-the-bottom-of-a-memory-leak/). December 11, 2015.
- Michał Kosmulski. [A comedy of errors. Debugging Java memory leaks](https://blog.allegro.tech/2018/05/a-comedy-of-errors-debugging-java-memory-leaks.html). Allegro, May 7, 2018.
- Igor Kulakov. [Where did the saved bytes go? Compact object headers in IntelliJ IDEA](https://blog.jetbrains.com/idea/2026/11/where-did-the-saved-bytes-go-compact-object-headers-in-intellij-idea/). JetBrains, November 2026.
- Liran Mendelovich. [Direct Memory and Container OOMKilled Errors](https://www.proofpoint.com/us/blog/engineering-insights/direct-memory-and-container-oomkilled-errors). Proofpoint, July 11, 2025.
- Gunnar Morling. [Lower Java Tail Latencies With ZGC](https://www.morling.dev/blog/lower-java-tail-latencies-with-zgc/). September 17, 2025.
- Kirk Pepperdine. [A Solution to a Puzzling Performance Puzzler](https://www.kodewerk.com/java/performance/2025/10/13/a-solution-to-a-puzzling-performance-puzzler.html). Kodewerk, October 13, 2025.
- Kirk Pepperdine. [Allocation Disruption](https://www.kodewerk.com/java/performance/2023/11/11/allocation_disruption.html). Kodewerk, November 11, 2023.
- Kirk Pepperdine. [Application Tuning](https://www.kodewerk.com/application-tuning/). Kodewerk.
- Kirk Pepperdine. [Is your reported p99 wrong?](https://www.kodewerk.com/java/performance/2023/08/23/wheres_the_latency.html) Kodewerk, August 23, 2023.
- Zac Policzer. [Taming memory fragmentation in Venice with Jemalloc](https://www.linkedin.com/blog/engineering/infrastructure/taming-memory-fragmentation-in-venice-with-jemalloc). LinkedIn, January 28, 2021.
- Aleksey Shipilëv. [JVM Anatomy Quarks](https://shipilev.net/jvm/anatomy-quarks/), numbers 4, 10, and 29.
- Aleksey Shipilëv. [Nanotrusting the Nanotime](https://shipilev.net/blog/2014/nanotrusting-nanotime/). 2014.
- Thomas Stüfe. [What is Metaspace?](https://stuefe.de/posts/metaspace/what-is-metaspace/) March 26, 2019.
- Danny Thomas. [Bending pause times to your will with Generational ZGC](https://netflixtechblog.com/bending-pause-times-to-your-will-with-generational-zgc-256629c9386b). Netflix, March 6, 2024.

## Discussions and Issue Reports

- Adoptium support, issue 1389. [Incorrect JVM heap size after upgrading to Temurin-21.0.9+10](https://github.com/adoptium/adoptium-support/issues/1389). December 4, 2025.
- Monica Beckwith. [RFC: G1 as default collector (for real this time)](https://mail.openjdk.org/pipermail/hotspot-gc-dev/2025-March/051557.html). hotspot-gc-dev mailing list, March 17, 2025.
- Lari Hotari. [Answer to "Growing resident memory usage (RSS) of Java Process"](https://stackoverflow.com/a/35610063). Stack Overflow, February 24, 2016.
- kasperni. [Comment on garbage collection in modern JVMs](https://news.ycombinator.com/item?id=49290419). Hacker News, August 13, 2026.
- LastElb. [Spring + Hibernate: Query Plan Cache Memory usage](https://stackoverflow.com/q/31557076). Stack Overflow, July 22, 2015.
- laurit. [Reply in "Otel Java Agent Causing Heap Memory Leak Issue"](https://github.com/open-telemetry/opentelemetry-java-instrumentation/issues/12303). OpenTelemetry Java instrumentation, issue 12303, September 20, 2024.
- Ben Manes. [Reply in "softValues and loading stategy"](https://github.com/ben-manes/caffeine/issues/637#issuecomment-998331405). Caffeine, issue 637, December 20, 2021.
- Micrometer, issue 4629. [MeterRegistry.meterMapLock contention with meters with high dimensionality](https://github.com/micrometer-metrics/micrometer/issues/4629#issuecomment-1940929206). February 13, 2024.
- Andrei Pangin. [Answer on the overhead of Java Native Memory Tracking](https://stackoverflow.com/a/73167790). Stack Overflow, July 29, 2022.
- Kirk Pepperdine. [Reply in "RFC: JEP draft: Ergonomics Always Select the G1 Garbage Collector as Default"](https://mail.openjdk.org/pipermail/hotspot-gc-dev/2025-June/052996.html). hotspot-gc-dev mailing list, June 2025.
- Presto, issue 8993. [Consider lowering MALLOC_ARENA_MAX to prevent native memory OOM](https://github.com/prestodb/presto/issues/8993). September 17, 2017.
- Ron Pressler. Comments on Hacker News, [September 4, 2026](https://news.ycombinator.com/item?id=49564909) and [March 23, 2021](https://news.ycombinator.com/item?id=26559310).
- Spring Boot, issue 53194. [FilteredMethodValidationPostProcessor's lambda class filter makes every application context generate new CGLIB proxy classes](https://github.com/spring-projects/spring-boot/issues/53194). December 15, 2026.
- Gil Tene. [Post on coordinated omission](https://groups.google.com/g/mechanical-sympathy/c/icNZJejUHfE). mechanical-sympathy group, 2013. See also his load generator [wrk2](https://github.com/giltene/wrk2).
- the8472. [Answer to "Impact of setting -XX:+DisableExplicitGC when NIO direct buffers are used"](https://stackoverflow.com/a/32913494). Stack Overflow, October 2, 2015.
- Chris Vest. [Reply in "Possible memory leak due to usage of ThreadLocals"](https://github.com/brettwooldridge/HikariCP/issues/148#issuecomment-57055737). HikariCP, issue 148, September 27, 2014.
