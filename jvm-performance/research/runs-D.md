# Runs D: P28-P35 (chapters 10 and 11)

Platform M. JDK 25.0.5.1 unless a line says 27.0.1.1. Commands run in `jvm-performance/example/`; the full command is the first line of every capture.

Files. Code: `labs/.../ch10/IndexFootprint.java`, `PrimitiveCollections.java`, `StringDedup.java`; Kotlin functions in `labs-kotlin/src/main/kotlin/waybill/kt/` (`Numbers.kt`, `IdFields.kt`, `Pipelines.kt`, `Conveniences.kt`, `OtherCallers.kt`); benchmarks in `bench/.../bench/` (`ValueClassBoxing`, `KotlinPipelines`, `KotlinLambdas`, `SharedFunctions`, `PresizedMap`). JMH everywhere: `-f 1 -wi 3 -i 5 -w 300ms -r 300ms -prof gc`. B/op reads as exact; ns/op is one laptop.

JOL prints one `# WARNING: Unable to attach Serviceability Agent` line; drop it in print.

## P28 — the index, one change at a time (chapter 10)

`java @jol.flags -Xmx4g -cp 'labs/build/stage/*' waybill.ch10.IndexFootprint`. Captures `P28-index-footprint-25.txt`, `-27.txt`. Sizes are the object graph of the whole index as JOL walks it, not heap occupancy, so they are exact and repeat to the byte.

| step (each keeps the ones before it) | 25: B/parcel | saved | MB | objects/parcel | data | 27: B/parcel | saved |
|---|---|---|---|---|---|---|---|
| `NaiveIndex` | 754 | | 150.9 | 28 | 7% | 730 | |
| 1 share the hub strings | 515 | 240 | 102.9 | 18 | 10% | 491 | 240 |
| 2 no empty `notes` map | 467 | 48 | 93.3 | 17 | 11% | 451 | 40 |
| 3 list starts at 4, not 10 | 451 | 16 | 90.1 | 17 | 12% | 433 | 18 |
| 4 no `Instant`, no `Integer` | 355 | 96 | 70.9 | 11 | 15% | 297 | 136 |
| 5 a scan is one `long` in a `long[]` | 198 | 157 | 39.6 | 5 | 26% | 190 | 107 |
| 6 `long` keys: `CompactIndex` | 131 | 67 | 26.1 | 2 | 40% | 131 | 59 |

**Confirms the plan, with changes:** the end is 26 MB, not 30. There are six steps, not five: the plan's last step ("primitive arrays and a specialised map") is split so each half has its own number. "data" is 52 B / B per parcel.

Where the bytes go (checked against the layouts, JDK 25):
- Step 1: 5 scans x (24 B `String` + 24 B `byte[6]`). One line of code, and the biggest single saving.
- Step 3 is small: the backing array goes from 56 B to 40 B on average. Sizing lists is not where this index's money was.
- Step 4: `Integer` 16 + 5 x (`Instant` 24 - 8 by which the scan record grows). On 27 the record does not grow (the `long` fits into what was padding), hence 136.
- Step 5: five records (32 each), the `ArrayList` (24) and its array (40) become one `long[]` of 48 or 80 B.
- Step 6: id `String` + bytes (56), map node (32), share of the table (10.5) become 31.5 B of fastutil table. That table is only 38% full (524,288 slots), so it is the last visible slack.
- **JDK 27 box:** compact headers give `NaiveIndex` 24 B per parcel (3%) and `CompactIndex` **nothing** (130.7 both; alignment eats it). Fewer headers, less for the flag to win.

Easy to get wrong: the steps are cumulative, and what a step saves depends on the order. Steps 1-4 change nothing in how the code reads; 5 and 6 need `PackedScan` and an id parser. Reads get more expensive in allocation: `find` 112 -> 344 B (scratch figure, see P35; P06 is official).
Heap-difference measurement (used heap before/after `System.gc()`) gave the same order on G1, about 10 B per parcel higher; with Serial one step came out 66 B too low. So it is not used.

Print: the table. For code: `FlatParcel` or `PackedParcel.add`.

## P29 — boxed and primitive collections (chapter 10)

`java @jol.flags -Xmx1g -cp 'labs/build/stage/*' waybill.ch10.PrimitiveCollections`. Captures `P29-primitive-collections-25.txt`, `-27.txt`. One million elements.

| | 25: bytes | B/element | objects | 27: B/element |
|---|---|---|---|---|
| `IntArray` | 4,000,016 | 4.0 | 1 | 4.0 |
| fastutil `IntArrayList` | 4,000,040 | 4.0 | 2 | 4.0 |
| `Array<Int>` | 20,000,016 | 20.0 | 1,000,001 | 20.0 |
| `List<Int>` | 20,000,040 | 20.0 | 1,000,002 | 20.0 |
| `List<Int>`, all values below 100 | 4,001,640 | 4.0 | 102 | 4.0 |
| `HashMap<Long, Integer>` | 80,388,672 | 80.4 | 3,000,002 | 64.4 |
| fastutil `Long2IntOpenHashMap` | 25,165,936 | 25.2 | 3 | 25.2 |

**Confirms.** Bytecode: `Array<Int>` is `Integer[]` (`anewarray java/lang/Integer`), `IntArray` is `int[]` (`newarray int`), and `List(n) { }` calls `Integer.valueOf` per element.

Easy to get wrong: 20 B holds for values outside the `Integer` cache (-128..127). The row "all below 100" is the same `List<Int>` with cached boxes: 4 B. A test with small numbers hides the cost. The values here start at 1,000. Compact headers do nothing for `List<Int>` (`Integer` stays 16) and 20% for the `HashMap` (the node and the `Long` each lose 8 B). The maps were grown by `put`, not presized; both ended with 2^21 slots.

## P30 — when a value class is boxed (chapter 10)

`org.openjdk.jmh.Main ValueClassBoxing`. Captures `P30-value-class-boxing-25.txt`, `-27.txt`, `-25-no-ea.txt` (`-XX:-DoEscapeAnalysis`: what the bytecode asks for). Each benchmark stores the same number in a field of a different type (`IdFields.kt`), so the result is held and cannot be optimised away; `passedToGeneric` is the one that isn't kept.

| `ParcelId(raw: Long)` stored as | field in the class file | 25 B/op | 27 B/op | 25 without EA |
|---|---|---|---|---|
| `ParcelId` | `long` | 0 | 0 | 0 |
| `ParcelId?` | `waybill.eta.ParcelId` | 24 | 16 | 24 |
| element of `MutableList<ParcelId>` | box | 24 | 16 | 24 |
| an interface it implements (`Key`) | box | 24 | 16 | 24 |
| `data class ParcelKey(val raw: Long)` | object | 24 | 16 | 24 |
| passed through `fun <T> same(value: T)` and unwrapped | box | **0** | **0** | **24** |
| `CourierRef?`, a value class over `String` | `java.lang.String` | **0** | **0** | **0** |

**Confirms, with two additions the plan lacks:**
1. **Nullable does not always box.** `CourierRef?` wraps a non-null reference type, so null can be represented by the reference itself; `javap` shows the field as `java.lang.String`. Boxing on `?` is for value classes over primitives (`Long`, `Int`).
2. **The generic call boxes in the bytecode** (`box-impl`, `same`, `checkcast`, `unbox-impl`) but the JIT removes the box when it can inline the callee. Write "boxed in the bytecode, gone after compilation here", not "generic functions allocate".

A boxed value class costs exactly what the data class costs. It has no small-value cache.
The interface row uses `HubKey`, a value class in `IdFields.kt` that implements `Key`, because the canonical `ParcelId` implements nothing.

Print (javap, private fields of `IdFields`):
```
private long plain;
private waybill.eta.ParcelId nullable;
private waybill.kt.Key key;
private java.lang.String courier;
```

## P31 — string deduplication (chapter 10)

`java @jol.flags -Xms2g -Xmx2g -XX:+UseG1GC [-XX:+UseStringDeduplication -Xlog:stringdedup] -cp 'labs/build/stage/*' waybill.ch10.StringDedup`. Captures `P31a-no-dedup.txt`, `P31b-dedup.txt`.

| | without | with the flag | P28 step 1 (code) |
|---|---|---|---|
| B/parcel | 754 | 635 | 515 |
| `byte[]` objects | 1,200,003 | 200,123 | |
| `String` objects | 1,200,003 | 1,200,003 | |
| whole index, MB | 150.9 | 126.9 | 102.9 |

**Confirms.** The flag merges the arrays (24 MB) and leaves every `String` object; sharing in code removes both (48 MB). Exactly half.
The log's largest cycle: `968175 (inspected) ... 806813/18909.7K (deduped) ... 145.505ms of 146.989ms`, about 180 ms over the run, on a thread of its own, not in a pause.

Easy to get wrong: the heap is 2 GB here, not S, because JOL needs room to walk 5.6 million objects (it runs out at 512 MB without the flag). Deduplication happens only after strings have been seen by a collection, so the program calls `System.gc()` three times. The log counts strings of the whole JVM and in KiB (23,498.7K = 24.1 MB).

## P32 — List, Sequence, loop (chapter 11)

`org.openjdk.jmh.Main KotlinPipelines.sum | .sorted | .array`. Captures `P32a-pipelines-sum.txt`, `P32b-pipelines-sorted.txt`, `P32c-pipelines-int-array.txt`, each with a `-run2`. Values 200-5,999, all pass the filter. B/op identical in both runs.

| B/op | n = 5 | n = 1,000 | n = 100,000 |
|---|---|---|---|
| input `List<Int>`: `filter.map.sum`, List | 176 | 35,064 | 3,281,007 |
| same, Sequence | 0 | 104 | 2 |
| same, `for` loop | 0 | 0 | 1 |
| input `List<Int>`: `filter.map.sorted`, List | 240 | 42,337 | 4,142,9xx |
| same, Sequence | 216 | **49,473** | **4,637,3xx** |
| copy into an `IntArray`, sort | 80 | 8,032 | 800,1xx |
| input `IntArray`: `filter.map.sum`, List | 256 | 51,064 | 4,881,007 |
| same, Sequence | 80 | **16,096** | **1,600,1xx** |
| same, `sumOf { }` | 0 | 0 | 1 |

**Changes the plan's claim twice.**
1. With `sorted` the Sequence doesn't merely lose its advantage: above a handful of elements it allocates 12-17% **more** than the List chain. Bytecode: `Sequence.sorted()` copies into a growing list (`toMutableList`), and `.toList()` copies that into another growing list. `Iterable.sorted()` makes one exact array.
2. "Sequence is small and nearly constant" holds only when the elements are already objects. From an `IntArray` (which is what `LegHistory.minutes` is), `asSequence()` boxes each element as it comes out: `IntIterator.next()` calls `Integer.valueOf`. 16 B per element, although nothing is stored.
And a third caveat, P33b below: the 0 is the JIT's work, not Sequence's.

Where the List's 35 KB goes at n = 1,000: 16,000 for the boxes `map` creates, about 4,000 for `map`'s list (presized), about 15,000 for `filter`'s list growing from 10. `filter` adds the existing boxes and creates none, when the input is a list.

Time, order only. Sum: loop <= Sequence < List at every size (n = 1,000: about 0.6, 2.1, 6.5 us). Sorted: the `IntArray` version is 3-5x quicker than either; the Sequence was no slower than the List in all runs even though it allocated more. So bytes and time disagree here, which is the point of the section. This contradicts the 2020 community benchmark's direction (Sequence slower); different code and compiler, so don't combine them.

Noisy: `arraySequence` at 100,000 (error larger than the score), and its n = 1,000 time in run 2. Fractions of a byte at 100,000 are JMH's own overhead. `sumOf { }` is an inline function; its bytecode is a plain array loop. That makes it the idiomatic line to recommend instead of the hand-written loop.

## P33 — lambdas and conveniences (chapter 11)

`org.openjdk.jmh.Main KotlinLambdas`, again with `-jvmArgsAppend -XX:-DoEscapeAnalysis`. Captures `P33a-lambdas.txt`, `P33a-lambdas-no-ea.txt`. An `IntArray` of 100 minutes.

| | B/op | without escape analysis |
|---|---|---|
| `inline` higher-order function | 0 | 0 |
| non-capturing lambda to an ordinary function | 0 | 1,600 |
| capturing lambda to an ordinary function | 0 | 1,616 |
| non-capturing lambda, stored | 0 | 0 |
| capturing lambda, stored | 16 | 16 |
| `longest(*minutes)` | 416 | 416 |
| `longest(minutes = minutes)` | **416** | 416 |
| function returning `Int?` | 0 | 16 |

**Confirms, with surprises:**
- The lambda object is the small part. `(Int) -> Boolean` is `Function1<Integer, Boolean>`: the caller boxes **each element** (`Integer.valueOf`, `Function1.invoke`), 100 x 16 B. After full compilation both disappear; in code that isn't compiled by C2 yet, or not inlined, they are there. `inline` makes it certain rather than likely.
- **Passing the array by name copies too.** `longest(minutes = minutes)` looks like it hands over the array; `javap` shows `Arrays.copyOf` in both. 416 B = 16 + 100 x 4. To avoid the copy, the function must take an `IntArray` instead of `vararg`.
- Lambdas are `invokedynamic` in Kotlin 2.5.0, no class per lambda in the jar.
- `Int?` costs 16 B only if the caller isn't inlined, and nothing for values in the `Integer` cache.

### P33b — the same functions, used by others as well

`org.openjdk.jmh.Main SharedFunctions`; captures `P33b-shared-functions.txt`, `-run2`. `othersToo=true` first runs three other lambdas through the same `countIf` and three other Sequence pipelines (`OtherCallers.kt`), as any real service does. 100 elements.

| | alone B/op | with others | alone ns | with others |
|---|---|---|---|---|
| Sequence `filter.map.sum` | 0 | **1,696** | 72 | about 815 |
| List `filter.map.sum` | 3,392 | 3,392 | about 740 | about 715 |
| lambda to `countIf` | 0 | 0 | 22 | 39 |
| lambda to the `inline` version | 0 | 0 | 23 | 23 |

Not in the plan, and I think the most useful Kotlin result: **a benchmark flatters Sequence.** Its zero depends on the JIT seeing one lambda at the library's call site. With several, the boxes come back (16 B per element + 96) and the time is that of the List. It still allocates half as much as the List here. `List.filter/map` are `inline`, so their code belongs to the call site and other callers don't affect them.

Checked with `-XX:+PrintInlining` (`out/P33/inlining-sequence.txt`): alone, C2 inlines both lambdas into the pipeline, `inline (hot)`; with others, the calls inside the Sequence's iterators report `Function1::invoke ... failed to inline: virtual call`.
The plain lambda still allocates nothing with other callers (it only gets slower), so don't write that shared higher-order functions allocate. We couldn't make a lambda passed straight to a function allocate after compilation; only the EA-off run shows it.

## P34 — presizing a map (chapter 11)

`org.openjdk.jmh.Main PresizedMap`. Captures `P34-presized-map.txt`, `-run2`. 1,000 tracking ids; the entries' nodes are 32,000 B in every row.

| | B/op | tables built |
|---|---|---|
| `new HashMap<>()` | 48,496 | 16, 32, ... 2,048 (eight) |
| `new HashMap<>(1_000)` | 44,368 | 1,024, then 2,048 |
| `HashMap.newHashMap(1_000)` | 40,256 | 2,048 |

**Confirms.** `(1_000)` rounds up to 1,024 slots, whose limit at load factor 0.75 is 768, so it resizes once at the 769th entry. The bytes add up exactly from the table sizes. Savings are 17% of the bytes, no more: the nodes dominate.
Time: about 9, 6.3, 4 us in that order in both runs; the default's error bar is half its score, so give the order only.
Easy to get wrong: Kotlin's `HashMap(n)` is the same constructor with the same trap.

## P35 — service 1.1 vs 1.2 (chapter 11)

`./capture.sh P35-service-1.1 ./run-service.sh -n P35-1.1 -r 1.1 -q 1000 -w 10 -d 30`, same with 1.2. Order 1.1, 1.2, 1.1, 1.2. Captures `P35-service-1.1.txt`, `-1.1-run2`, `-1.2`, `-1.2-run2`; GC logs in `out/P35-1.1`, `out/P35-1.2` and `...-run2`.

| | 1.1 (run 1 / run 2) | 1.2 (run 1 / run 2) |
|---|---|---|
| allocation rate, MB/s | 122 / 122 | 75 / 76 |
| pauses in 30 s | 9 / 9 | 5 / 5 |
| pause time in total, ms | 33.0 / 34.9 | 9.7 / 11.7 |
| CPU in pauses, s | 0.19 / 0.25 | 0.05 / 0.07 |
| process CPU, s (30 s of load) | 6.3 / 6.8 | 4.4 / 5.3 |
| page p50, ms | 0.32 / 0.33 | 0.24 / 0.24 |
| page p99, ms | 0.60 / 0.56 | 0.41 / 0.51 |
| all requests p99, ms | 2.97 / 2.88 | 2.39 / 2.49 |
| all requests p99.9, ms | 4.66 / 4.93 | 4.97 / 5.07 |
| heap after GC, MB | 57 / 57 | 60 / 58 |
| RSS at the end, MB | 560 / 564 | 595 / 604 |

**Changes the plan's claim.** The rate falls by about 38%, not "a lot". What changed: allocation, number and length of pauses, CPU, page p50. What did not: p99.9, heap after GC, RSS (not lower; it was higher in both runs).

Easy to get wrong:
- **Most of the CPU saved is not GC.** Process CPU fell by 1.5-1.9 s, CPU in pauses by 0.14-0.18 s. The rest is work the request no longer does (boxing, copying, sorting boxed numbers). The split of that rest was not profiled.
- **Why only 38%:** the manifest exporter is untouched until 1.5. Bytes per call on the calling thread (scratch program, `getCurrentThreadAllocatedBytes`, second pass of each loop):

  | | 1.0 | 1.1 | 1.2 |
  |---|---|---|---|
  | `index.find` | 112 | 344 | 344 |
  | `estimate` | 62,280 | 62,280 | 4,040 |
  | `render` | 3,400 | 3,128 | 1,272 |
  | one manifest (BER-01) | 4,824,456 | (same code) | 4,824,456 |

  A page costs 65.8 KB in 1.1 and 5.7 KB in 1.2, before the HTTP server's own buffers. Times 800 pages/s: 53 -> 5 MB/s, a drop of 48 MB/s, and the log shows 46-47. Ten manifests per second are about 48 MB/s of what remains. P06 is the official source for per-request bytes; it counts a little more around each call (1.2: page 6,633 in all, manifest 4,856,008), so quote P06 and use this table only for the 1.1 column.
- `find` allocates **more** in 1.1 than in 1.0 (344 vs 112 B): the compact index builds `Scan` and `Instant` objects on every read. That is the price of the smaller live set, worth a sentence in chapter 10.
- **The GC cause changes.** 1.1: `Pause Young (Normal) (G1 Evacuation Pause)`. 1.2: `Pause Young (Concurrent Start) (G1 Humongous Allocation)`. In 1.2 eden fills more slowly, so the manifests' humongous regions pile up between pauses: old 42 + humongous 188 = 230 regions, which is 45% of 512 (the initiating threshold), while eden is at about 250 of 305. In 1.1 eden is full first (293 regions; old 30 + humongous 112). Each of the 1.2 cycles is a `Concurrent Undo Cycle` of about 0.15 ms, so no marking was done. A pointer to chapter 14.
- "all requests" p99 sits on the edge of the manifests, which are exactly 1% of the mix. Quote the page row for the effect of this release.
- 1.0 (P01) for comparison: 125 MB/s, 25 pauses, 66.6 ms, heap after GC 198 MB. So 1.0 -> 1.1 left the allocation rate alone and still cut the pauses from 25 to 9: that is chapter 10's effect. P01's p99.9 of 28 ms is a single run; do not build on it here.

- The remainder (roughly 75 - 48 - 5, about 20 MB/s) looks like the JDK's HTTP server and the reading and parsing of scans (not broken down exactly). A JFR recording of 1.2 (`out/P35-1.2-jfr/run.jfr`) names `InputStream.readNBytes`, `Headers`, `FixedLengthInputStream`; its percentages are sampled (it gives the estimate 12% where the byte count says about 4%), so don't quote shares from it.

Lines worth printing: `allocation rate`, `pauses`, `CPU in pauses`, `CPU`, `page` from each capture.
