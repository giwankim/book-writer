# Chapter 11. Reducing Allocation

To tell a customer when a parcel will arrive, Waybill computes two integers, a typical travel time and a cautious one. To compute those two integers, it allocates 62,280 bytes.

All of them die within a millisecond, and Chapter 4 explained why that is cheap: a young collection pays for what survives. So before we fix anything, we should ask whether this needs fixing. Plenty of services allocate a few hundred megabytes per second and never have a reason to care.

## When it is worth the work

There are three good reasons to reduce allocation. The first is that collections take a noticeable part of the CPU, which you can read from the GC log. The second is that pauses come so often that they show up in your latency percentiles. The third has little to do with the collector. An object that is created must be filled, copied, compared, and read, and a request that builds a thousand objects does those small pieces of work a thousand times, whether or not a collection ever runs.

The threshold for the first is a matter of proportion. If collections take 3 percent of the CPU, concurrent GC threads included, removing every allocation in the program would return 3 percent, and no more than that by way of the collector. Work it out before you start, because it is the ceiling.

Release 1.1 has no case for the first two. In 30 seconds of load the pauses use 0.23 of 7.4 CPU seconds, and there are nine of them. The third is the one we suspect, because Chapter 9's flame graph showed that a large part of the CPU goes into that same estimate. Its allocation view pointed the same way: a sixth of the sampled bytes were `Integer` objects, in a service whose domain has no lists of numbers.

It helps to set a budget, and bytes per request is the unit for it. Ask what the operation would need if you wrote it for the machine alone. The estimate reads 1,000 travel times from an `int[]`, drops the unusable ones, adds the time at the dock, sorts, and picks two values. It mustn't sort the original, so it needs one copy: an array of 1,000 ints, 4,016 bytes with its header. The answer is an object with two ints, 24 bytes. That gives a budget of 4,040 bytes, and the present code is at more than fifteen times that.

## The estimate, before and after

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

The estimate meets its budget to the byte. (Finding a parcel became more expensive with the compact index of release 1.1, as Chapter 10 explained.)

Before running the service, we use this table for step 4 of the diagnostic loop, the prediction. A page needs 60,777 bytes less, and there are 800 pages per second, so the allocation rate should fall by about 46 MB/s. On the scoreboard it goes from 122 to 75 MB/s, which is 47. When a prediction of this kind fails, the usual reasons are a path you forgot or a change that never reached production. Both are good to know about on the same day.

## Lists, sequences, and loops

The usual Kotlin advice for chains like this is to insert `asSequence()`, so that elements flow through one at a time and the intermediate lists disappear. We measured the bytes of three small pipelines at 1,000 elements, each written with lists, with a sequence, and as a single pass.

| Input and pipeline | List | Sequence | Single pass |
|---|---|---|---|
| `List<Int>`: filter, map, sum | 35,064 | 104 | 0 (`for` loop) |
| `List<Int>`: filter, map, sorted | 42,337 | 49,473 | 8,032 (sort an `IntArray`) |
| `IntArray`: filter, map, sum | 51,064 | 16,096 | 0 (`sumOf`) |

The first row is the case the advice was made for, and there it works. The second is a surprise. Sorting needs all elements at once, so a sequence has to collect them into a list, and since it can't know their number, that list grows step by step. `toList()` then builds another one the same way. At 1,000 elements and above, the sequence allocated 12 to 17 percent more than the lists it was meant to save.

The third row is our own case, because travel times live in an `IntArray`. A sequence can only hand out objects, so each `int` is boxed as it comes out of the array, 16 bytes at a time, even though nothing is stored. Boxing is a matter of the element type, and laziness doesn't cure it.

For a total, the idiomatic answer is the function in the last column:

```kotlin
// Pipelines.kt
fun sumOf(minutes: IntArray): Int =
    minutes.sumOf { if (it > 0) it + 45 else 0 }
```

`sumOf` on an `IntArray` is an inline function. Its bytecode is the loop you'd have written by hand, and it allocates nothing.

Bytes and time are separate results here. For the sum, the loop was fastest and the list slowest. For the sort, the sequence allocated more than the list and still wasn't slower, while the `IntArray` version was several times faster than both. So a pipeline that allocates less isn't automatically the quicker one. Measure what you want to improve.

### Why benchmarks are kind to sequences

The 104 bytes in the first row come with a condition. The sequence library calls your lambda through an interface, and those calls disappear only if the JIT can inline them. In a benchmark, a single lambda ever passes through that library code. A real service has dozens of pipelines that share it. We ran the same 100-element sum alone, and then again after three other pipelines had gone through the same functions.

| 100 elements | Alone, B | With other callers, B | Alone, ns | With others, ns |
|---|---|---|---|---|
| Sequence | 0 | 1,696 | 72 | 812 |
| List | 3,392 | 3,392 | 754 | 731 |

With other callers around, the sequence allocates a box per element again, and it takes about as long as the list. The list doesn't care, because `filter` and `map` on lists are inline functions, so each call site has its own copy. The sequence still allocates half as much, so it isn't a bad choice. But the benchmark's zero belonged to the benchmark.

A rule of thumb that fits these measurements: use list operations for small collections and don't think about it. Use a sequence over a large collection of objects when the chain ends in a sum or a count. It also suits an early exit such as `first`, which we didn't measure, because the elements after the match are never touched. On a hot path over primitive arrays, write an inline aggregate or a loop.

## Lambdas, varargs, and nullable results

Kotlin's smaller conveniences raise the same question, and most of them turn out to be harmless.

- A lambda passed to an `inline` function costs nothing. The compiler copies the body into the caller, so there is no object.
- A lambda passed to an ordinary function allocated nothing in our measurement either, once compiled. With escape analysis off it was 1,616 bytes for 100 elements: 16 for the lambda that captures a variable and 1,600 for boxing each `Int` it receives. `inline` makes the zero certain. Without it, it depends on the JIT.
- A lambda that captures one `Int` and is stored in a field is an object of 16 bytes, once. That matters only if you store one per request.
- `vararg` copies. Calling `longest(*minutes)` with an array of 100 ints allocates 416 bytes for the copy.
- Passing the array by name, `longest(minutes = minutes)`, looks as if it avoided the copy. It allocates the same 416 bytes. If a function is called with ready-made arrays on a hot path, let it take an `IntArray`.
- A function that returns `Int?` allocated nothing once it was inlined, and 16 bytes without escape analysis. It's a fine return type everywhere except in the innermost loop.

Chapter 6's lesson about rare paths applies here too. The method below allocates nothing as long as no parcel is too heavy, because the JIT removes the `Weighing` object.

```java
// RareEscape.java
static int check(int grams) {
    var weighing = new Weighing(grams, 30_000);
    if (weighing.tooHeavy()) {
        lastRejected = weighing;
        return 0;
    }
    return weighing.grams();
}
```

One parcel in a million that is too heavy was enough to change that, and it stayed changed after the heavy parcels were gone:

```
1 in 0         too heavy:  0.00 B/call
1 in 1048576   too heavy: 23.39 B/call
1 in 0         too heavy: 24.00 B/call
1 in 0         too heavy: 24.00 B/call
```

If such a method is hot, create the object for the error inside the error branch. The common path then has nothing to allocate, whatever the JIT decides.

> **On JDK 27:** The same program allocates 16 bytes per call instead of 24, because the object's header is shorter. A figure in B/op belongs to a JDK version. Compare it with a figure from the same one.

## Strings and maps

The first renderer built its JSON with `json += …` in a loop over the scans. Each `+=` creates a new string and copies everything written so far. It also wrapped the last scan in an `Optional` only to unwrap it on the next line. `LeanPageRenderer` appends to one `StringBuilder` whose size it estimates from the number of scans, uses an `if` for the missing scan, and goes from 5,029 to 2,000 bytes per page. That is worth doing in a loop. For a single expression such as `"hub=" + hub`, leave the concatenation as it is.

Maps that will be filled immediately can be given their size, and the constructor invites a mistake.

| Filling a map with 1,000 entries | B |
|---|---|
| `new HashMap<>()` | 48,496 |
| `new HashMap<>(1_000)` | 44,368 |
| `HashMap.newHashMap(1_000)` | 40,256 |

The argument of the constructor is the number of slots, and a map grows when it is three quarters full. `new HashMap<>(1_000)` makes 1,024 slots, so it has to double when the 769th entry arrives. `HashMap.newHashMap`, added in JDK 19, takes the number of entries you mean to store. Kotlin's `HashMap(n)` is the same constructor with the same trap.

The saving is 17 percent of the bytes, because the 1,000 nodes cost the same in every row. Mytkowicz and his coauthors had better luck in 2010: in the benchmark pmd, giving one hash map a sufficient initial size made the program 52 percent faster. That was on HotSpot 1.6, with a map sized for 100,000 entries on a hot path. None of the four profilers they were testing had put the resizing at the top, and one gave it no time at all. Expect the 17 percent, and be glad if your map is the other kind.

## The floor

How far can this go? Our code now allocates 6,633 bytes for a page. That figure was measured inside the process, around our own methods. Measured from the outside, by sending 10,000 HTTP requests of one kind and reading the total for all threads, the picture has a floor.

| Bytes per request | Plain, 1.0 | Spring, 1.0 | Plain, 1.2 | Spring, 1.2 |
|---|---|---|---|---|
| tracking page | 79,635 | 86,514 | 18,838 | 23,855 |
| scan | 27,555 | 14,494 | 27,614 | 13,629 |

Look at the Spring Boot edition first. In release 1.2 a page costs 23,855 bytes, of which our own code accounts for 6,633. The remaining 17,200 or so, 72 percent, belong to Tomcat, Spring, and Micrometer. In release 1.0 the same amount was a fifth of the page and nobody would have noticed it.

It would be wrong to conclude that Spring is wasteful. The plain edition has a floor of its own, around 12 KB per page, in the JDK's small HTTP server, and for a scan it needs twice as much as the Spring edition does. Every service has such a floor. What it tells you is when to stop. We could halve our 6,633 bytes with a week of work, and the page in the Spring edition would get 14 percent cheaper.

You can't find this floor by dividing the allocation rate by the request rate. We tried that first, and both editions came out nearly the same, because the ten manifests per second cover up everything else. When requests differ this much, measure one kind at a time.

## Should you pool objects?

Reusing objects looks like the logical last step, and for short-lived objects it is usually a step backward. Ron Pressler of Oracle's Java team put it this way in 2026: "Mutating old objects can be expensive, while allocating new ones is cheap (at least for objects that don't do some exceptionally expensive initialisation)." A pooled object lives long, so it moves to the old generation, every reference to a new object stored into it has to be recorded for the next young collection, and it adds to the live set. It also needs someone to give it back, once and only once.

Large buffers are the exception. A compression buffer of a megabyte has to be zeroed every time it is allocated, and in a heap with 1 MB regions G1 treats it as a humongous object. Reusing one of those per worker can pay.

Kirk Pepperdine described a case in 2023 that shows both sides of allocation. A client's service spent less than 1 percent of its time in GC, so tuning the collector couldn't improve the p99 latency the client cared about. The allocation profile led to `Optional` objects created by the way the application logged, and to a large temporary buffer for incoming data. He reports that fixing the two gave "a 20% increase in overall server capacity while reducing latency by 50%." The buffer was kept per thread, a pool of one. For the `Optional` objects the remedy was to change the code that created them, and that is the one to look for first.

## Release 1.2 on the scoreboard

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

RSS went the wrong way, by 37 MB, and in all five pairs. We don't know why. A table with nothing unwelcome in it would make us suspicious of the table.

The two CPU rows answer the question from the beginning of the chapter. The service saved 2.3 seconds of CPU, and only 0.16 of them come from shorter pauses. The other 2.1 are, as far as we can tell, work that a request no longer does: making boxes, copying lists, comparing objects through references. If we had judged the change by its effect on GC, we'd have called it a small success. It also means that the B/op column of a benchmark is useful even in a service whose collector is idle, as a count of work that nobody asked for.

Readers who compare the two GC logs will find that the cause of the pauses has changed as well, from `G1 Evacuation Pause` to `G1 Humongous Allocation`. The estimate used to fill the young generation before anything else could happen. Now another allocation sets the pace.

Three things we leave alone, on purpose. The first is unfinished work, and the other two are finished.

- **The manifest.** Ten requests per second at 4.6 MB each make up most of the remaining 75 MB/s. It is the allocation that sets the pace now, and because it involves the collector as well as the code, Chapter 14 deals with it.
- **The 540 bytes of the index lookup.** They are the price of an index that is 119 MB smaller.
- **The framework's floor.** Changing it means changing the framework, and no number in this chapter justifies that.
