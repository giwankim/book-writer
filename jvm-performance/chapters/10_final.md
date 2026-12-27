# Chapter 10. Writing Memory-Efficient Java and Kotlin

Suppose the parcel company signs a large customer, and from March on Waybill will track 400,000 parcels instead of 200,000. Does the service need twice the memory?

On release 1.0 the arithmetic is unpleasant. The index takes 143.9 MB for 200,000 parcels, so twice the parcels take about 288 MB. In a 512 MB heap that leaves too little of the headroom that Chapter 4 showed the collector needs, and the obvious answer is a bigger pod, or two. But Chapter 2 also found that only 6.9 percent of those 143.9 MB is the parcels' data. Before we buy memory for twice the overhead, it's worth finding out how much of the overhead has to be there.

A smaller live set pays twice. The process needs less memory, and the collector, whose work grows with what survives, has less to do and more room to do it in. The order of work is the same as for any other optimization: find the biggest item, change one thing, and measure again.

## Finding the biggest item

On a running service, the first question goes to the class histogram:

```
jcmd <pid> GC.class_histogram
```

It prints one line per class with the number of instances and their shallow bytes, largest first. Without the option `-all` it runs a full collection beforehand, so the counts describe live objects, and so the service pauses. Take it when a pause is acceptable. In a service with a framework the first screen is full of classes you didn't write, so scan down to the first class from your own package and note its count. That count is the ruler for all the other rows.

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

Before changing the code, write down what the change should return. Chapter 2 gives us the sizes: a `String` is 24 bytes and the array behind a six-letter hub code another 24. Five of each make 240 bytes per parcel, or about 46 MB in all, nearly a third of the index. If the measurement afterwards says something else, we have misunderstood the structure, and it's better to learn that on the first step.

## Six changes, measured one by one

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

### Share what repeats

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

### Don't build what stays empty

`NaiveParcel` creates a `HashMap` for the customer's notes in its constructor, and almost no parcel has notes. An empty `HashMap` is 48 bytes. Creating it on the first note returns 48 bytes from every parcel, and the code that reads the notes needs one null check. Empty collections are worth looking for in any large object graph. When Ohad Shacham and others examined the benchmark program bloat in 2009, about a quarter of its heap at one point consisted of the head entries of empty linked lists, and creating the lists on demand cut the heap it needed by 56 percent.

Step 3 is the change that everyone thinks of first, giving the list its size in advance. An `ArrayList` makes room for 10 elements when the first one arrives, and our parcels have between 3 and 7. Starting at 4 saves 16 bytes on average. It's right to do and it is a small thing. If we had begun there and stopped, we'd have concluded that tuning collections doesn't pay.

### Fold small values into their owner

An `Instant` holds a `long` and an `int`, and costs 24 bytes plus a reference to it. A scan needs seconds only, so it can hold one `long` itself. The scan record grows by 8 bytes, the 24 of the `Instant` disappear, and that happens five times per parcel. The boxed weight, an `Integer` where an `int` would do, returns another 16.

Up to this point nothing about the way the code reads has changed. Records are still records, a list is still a list, and the index is still a `ConcurrentHashMap` with a `String` key. The index is at less than half its size.

### Pack the scan, drop the object keys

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

There are only two objects left per parcel, and 40 percent of the bytes are data. The remaining slack is in the map's table, which is 38 percent full.

### The price of the last two steps

Packing assumes things that must stay true: whole seconds, at most 65,536 hubs, at most 256 types. Write them where the next person will find them, as `PackedScan` does in its comment.

Reading gets more expensive too. The page wants `Scan` objects with an `Instant` and a hub name, and the compact index has to build them again on every lookup. Looking up one parcel allocated 212 bytes in release 1.0 and allocates 540 in 1.1. They die young, so this is a good trade for an index that holds everything and is asked for one parcel at a time. It would be a poor trade for a structure that is scanned from end to end many times a second. `CompactIndex` also guards every method with one lock, where `ConcurrentHashMap` let threads work side by side. At 1,000 requests per second that is not a problem we could see, but we haven't looked for the load at which it becomes one.

The study that found the empty lists has a warning about this as well. Its tool, Chameleon, picked collection implementations from a profile. Replacing the maps in seven places of one program cut the heap it needed by 54 percent. When the replacement was left to run fully automatically, another program, PMD, became six times slower. A smaller structure on a hot path needs a measurement of time as well as of bytes.

## Boxes in Kotlin code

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

A `data class` doesn't help with any of this. It generates `equals`, `hashCode`, and `copy` for you, and in memory it is an ordinary object with a header. A list of a million small data classes is a million objects and a million references. If such a list is large and long-lived, keep the fields in primitive arrays, one array per field, and build the data class when somebody asks for a row. `CompactIndex` does something similar for scans.

### When a value class gets a box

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

## What two flags would have returned

Two JVM options reduce memory without a change to the code, and it is fair to ask why we didn't start there.

String deduplication (`-XX:+UseStringDeduplication`) lets a background thread look at strings that have survived a few collections and make equal ones share one `byte[]`. On `NaiveIndex` it took a parcel from 754 to 635 bytes. It can merge only the arrays. The million `String` objects stay, so it returned half of what sharing them in code did. The work happens on a thread of its own, outside the pauses: with `-Xlog:stringdedup` the longest cycle reports 968,175 strings inspected, 806,813 deduplicated, and 146 ms spent. And it can only act on strings that a collection has already come across. It is a sensible option for a program whose strings you can't get at, and it's worth reading that log to see whether your strings really repeat.

Compact object headers (`-XX:+UseCompactObjectHeaders`, off by default in JDK 25) shorten every header, but Chapter 2 showed that alignment gives most of that back for objects like ours.

> **On JDK 27:** Compact headers are the default. `NaiveIndex` drops from 754 to 730 bytes per parcel, or 3 percent. `CompactIndex` stays at 131. With two objects per parcel there are few headers left to shorten, and alignment takes back what they lose.

Flags and code changes have one limit in common. With a fixed heap size, saved heap doesn't show up in the size of the process. JetBrains tested compact headers in IntelliJ IDEA in 2026 and reported: "At identical -Xmx limits, compact headers produced no statistically significant or consistent reduction in overall RSS." The heap has more free space inside, and the process keeps the pages it has touched. Keep that in mind for the last row of the next table.

## Release 1.1 on the scoreboard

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

The interesting pair is the allocation rate and the number of pauses. The service produces garbage as fast as before and stops a third as often. G1 starts a collection when occupancy reaches a limit (Chapter 14 looks at which one), and with less in the heap permanently there is more room below it. In 1.0 about 145 MB were allocated between two pauses (126 MB/s for 30 seconds, divided by 26). In 1.1 it is about 407 MB. A single pause has become longer, 4.4 ms on average instead of 2.6, and we didn't investigate why. The total is still down by two fifths.

RSS moved by only 45 MB, no more than release 1.0 differs from one run to the next. The reason was given above: `-Xms512m` holds on to the heap whether we fill it or not. Nobody pays less for this service yet. Chapter 15 turns the free space into a smaller container.

And the new customer? At 131 bytes each, 400,000 parcels take about 50 MB, roughly a third of what 200,000 took at the start of the chapter.

Is there a step 7? The map's table is more than half empty, the ids are stored twice, once in the table and once in the parcel, and a cleverer layout could get rid of the parcel object altogether. Each of these might return a few megabytes. To decide, put the number next to its cost. Step 1 returned 46 MB for a handful of lines. A step that returns 3 MB has to pay for its review, for the bug somebody will put into it, and for every reader who has to learn the format. Ours stops here, and the next megabytes are waiting somewhere else, in the objects that never get old.
