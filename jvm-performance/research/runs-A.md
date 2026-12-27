# Runs A: P02–P13 (chapters 1–5)

Machine: macOS 27.3 arm64, Apple M2 Pro, 10 cores, 32 GB; JDK 25.0.5.1 and 27.0.1.1 (`captures/ENVIRONMENT.txt`). All programs are in `example/labs/src/main/java/waybill/`. Every capture carries its exact command in the header. MB = 1,048,576 bytes unless noted.

The machine was not otherwise idle (IDE, other builders waiting for the lock), so milliseconds are one run on one laptop. Most captures ran as zsh background jobs, which zsh starts at nice 5 (see the end of runs-S.md). Both sides of every comparison below ran the same way, except P05a-run2 and P10c, which ran at normal priority.

## P02 Cache walk — confirmed

- Code `ch01/CacheWalk.java`; captures `P02-cache-walk`, `P02-cache-walk-run2`. `java -cp 'labs/build/stage/*' waybill.ch01.CacheWalk`
- Sum of 32 M `long`s (256 MB), index taken from an `int[]` that is either in order or shuffled. Both loops run the same code and read the same data.
- **In order about 0.4 ns per element, shuffled about 4 ns: ten times slower** (rounds 2-5: 0.36-0.42 against 3.88-4.42). A trial run gave 0.38 / 4.4.
- Print: the five-line table of run 2. Round 1 includes compilation.
- Easy to get wrong: 4 ns is not "the latency of a DRAM access". The loads do not depend on each other, so the core has several under way at once; a pointer chase would be slower still (not measured). The shuffled walk also misses in the TLB, not only in the caches; we did not separate the two. This Mac has 128-byte cache lines, so one line holds 16 `long`s, not 8.

## P03 Object layout — confirmed, with a sharper point

- Code `ch02/LayoutTour.java`. Command: `java [flags] @jol.flags -cp 'labs/build/stage/*' waybill.ch02.LayoutTour`
- Captures `P03a-layout-25`, `P03b-layout-25-compact-headers`, `P03c-layout-27`, `P03d-layout-25-no-coops`.

| Object (B) | a: 25 | b: 25 +COH | c: 27 | d: 25 no coops |
|---|---|---|---|---|
| `Scan` | 24 | 24 | 24 | 40 |
| `Instant` | 24 | 24 | 24 | 24 |
| `Integer` | 16 | 16 | 16 | 16 |
| `Long` | 24 | 16 | 16 | 24 |
| `String`, without its bytes | 24 | 24 | 24 | 32 |
| `byte[6]` | 24 | 24 | 24 | 24 |
| `long[5]` | 56 | 56 | 56 | 56 |
| `Object[10]` | 56 | 56 | 56 | 96 |
| `ArrayList` | 24 | 24 | 24 | 32 |
| `HashMap`, empty | 48 | 40 | 40 | 64 |
| `HashMap.Node` | 32 | 24 | 24 | 40 |
| `NaiveParcel` | 32 | 24 | 24 | 48 |

- b and c give the same sizes.
- **`Scan` and `Instant` do not shrink with compact headers**: `Scan` is 12 + 3×4 = 24 with no gap on 25, and 8 + 3×4 = 20, padded to 24, on 27. `Long`, `HashMap`, `HashMap.Node` and `NaiveParcel` do shrink.
- Print: the `Scan` table of capture a (six lines), the size list of a and c side by side. The `NaiveParcel` table shows a 4-byte alignment gap on 25 and none on 27.
- Easy to get wrong: the first line of the output is a JOL warning about the Serviceability Agent; leave it out with `...`. In c, JOL labels the header "(Lilliput)", the project name of compact headers. The String row is the `String` object only, its `byte[]` is separate.

## P04 One parcel — changes the plan's number slightly

- Code `ch02/OneParcel.java`; captures `P04a-one-parcel-25`, `P04b-one-parcel-27`.
- **25: 150,897,464 bytes for 200,000 parcels = 143.9 MB = 754 B per parcel, 6.9 % data (52 B).** 5,600,012 objects, 28 per parcel.
- 27: 146,097,464 bytes = 139.3 MB = 730 B per parcel, 7.1 % data. **Compact headers save only 3.2 % on this structure**, because `String`, `Instant`, `Scan` and `ArrayList`, which make up most of it, stay the same size.
- Plan said "about 740 B, about 148 MB". Use 754 B and 144 MB. The plan's 148 was in units of 10^6 bytes; in those units the capture says 150.9.
- One parcel with five scans is 744 B: the one-parcel graph is 1,120 B, minus 160 B for the empty index (`NaiveIndex` 16 + map 64 + table 80) and 216 B for the three shared `ScanType` constants with their names. The other 10.5 B of the 754 are its share of the map's table (2,097,168 B).
- Where the 754 B go, from capture a (B per parcel): `String` 144 and their `byte[]` 152 (six strings: one tracking id, five hub codes), `Instant` 120, `Scan` 120, `Object[10]` 56, empty `HashMap` 48, map node 32, `NaiveParcel` 32, `ArrayList` 24, `Integer` 16, table 10.5.
- Print: the five feed lines, the footprint of all parcels, the last line.
- Easy to get wrong: the scan count is 3 to 7, five on average; the `Object[]` is always 10 slots. The key of the map and `trackingId` are the same `String`, counted once.
- Runs D (P28) prints the same bytes in units of 10^6 (150.9 MB). The book's rule is 1,024, so chapter 10 should say 143.9 MB, or both chapters should quote B per parcel.

## P05 Allocation path — confirmed, the gap is larger than planned

- Code `ch03/AllocationPath.java`: 50 million `Scan` records of 24 B, five rounds, one thread, `-XX:+UseParallelGC`.
- Captures: `P05a-tlab`, `P05a-tlab-run2`, `P05b-no-tlab` (`-XX:-UseTLAB`), `P05c-tlab-log` (`-Xmx512m -Xlog:gc+tlab=trace`, excerpt; the full 4,414 lines are in `out/P05/`).
- **With TLABs 1.6-5.1 ns per object (noisy between runs), without about 65 ns (64.6-66.6, very steady).** Say "a few nanoseconds against about 65", not a precise factor. The direction is beyond doubt.
- P05c, one eden's worth: `desired_size: 3470KB`, **`refills: 51`, `waste 0.0%`** at each collection. 3,470 KB is about 148,000 `Scan`s per TLAB, so one allocation in about 148,000 leaves the fast path. Next line: `TLAB new size: ... refills 50`: the JVM sizes TLABs for about 50 refills per collection (target 100 / (2 x `TLABWasteTargetPercent`)).
- Print: the last two `fill thread` lines, the `TLAB totals` line and the `TLAB new size` line, cut after `waste`. They are 170 characters wide.
- Easy to get wrong: `-XX:-UseTLAB` measures the whole slow path (a call into the VM for every object), not just "a shared pointer with contention". There is one thread here, so nothing contends. That the VM call is most of the 65 ns is our guess. Do not use the times in `P05c` (tracing on; one round took 1,024 ms).
- The program stores every object in a static field, so escape analysis cannot remove it.

## P06 Bytes per request — confirmed; the three sources agree

- Code `ch03/BytesPerRequest.java <release>`; captures `P06a-bytes-1.0`, `P06b-bytes-1.2`. In process, no HTTP.

| Bytes per request | 1.0 | 1.2 |
|---|---|---|
| page: find the parcel | 212 | 540 |
| page: estimate the arrival | 62,280 | 4,040 |
| page: render the answer | 5,029 | 2,000 |
| **page, all of it** | **67,410** | **6,633** |
| scan | 1,923 | 1,910 |
| manifest (about 20,000 rows) | 4,856,008 | 4,856,008 |

- **The ETA is 92 % of a 1.0 page.** 1.2 needs a tenth.
- The lookup gets *more* expensive in 1.2 (212 to 540 B): `CompactIndex` unpacks the scans into new objects on each read.
- Check against the log, 1,000 requests/s = 800 pages, 190 scans, 10 manifests: 53.9 + 0.4 + 48.6 = 102.9 million B/s = **98 MB/s** by calculation. P01's log says **125 MB/s**; the same load under Serial (P07c) says 114. The remainder is what the program leaves out: the HTTP server and the archive job. G1 also counts the unused tail of humongous regions as used, which probably explains the difference between the collectors (not checked).
- Stronger check: from 1.1 to 1.2 the calculation predicts 800 x (67,410 - 6,633) = 46 MB/s less. The logs of P35 say 122 against 75-76: **46-47 less**.
- **Half of the calculated rate is ten manifests per second.** 1 % of the requests makes 47 % of the bytes. The plan's "mostly ETA" holds for a page, not for the service.
- Print: both outputs side by side.
- Easy to get wrong: the parts do not add up to "all of it" exactly, because the parts use one fixed parcel and leg, and the whole adds the counter name. The first pass of each measurement is thrown away as warm-up; without it the numbers are higher.

## P07 Serial cycle — a and full GC confirmed; the age table changes the claim

- Code `ch04/SerialCycle.java`: loads the 1.0 index, renders 200,000 pages while 2,000 slow clients still hold theirs, then `System.gc()`. `-XX:+UseSerialGC -Xms256m -Xmx256m`.
- Captures `P07a-serial-cycle` (`gc*`), `P07b-serial-ages` (`gc,gc+age=trace`), and the **real service** under Serial: `P07c-service-ages`, with two age tables in `P07c-service-ages-log`.
- **The pair to print, same eden, same 68 MB emptied (P07a):**
  - loading, GC(5): `DefNew: 75096K->4603K`, `Tenured: 18709K->23851K`, `91M->27M(247M) 9.663ms`
  - rendering, GC(38): `DefNew: 70889K->931K`, `Tenured: 154760K->154760K`, `220M->152M(247M) 0.252ms`
  - **About forty times shorter although the heap holds 150 MB instead of 27.** The pause follows what survives in the young generation, not the garbage and not the size of the old generation.
- Full GC at the end: `Pause Full (System.gc()) 183M->152M(247M) 116.999ms`: mark 57 ms, compute addresses 30, adjust pointers 30, move 0.3. It works on the whole live set.
- P07b, loading: age 1 holds 8,912,896 B, the whole survivor space (8,704 KB); `new threshold 1`. The survivors do not fit, so parcels go straight to old. Rendering: age 1 about 950 KB, age 2 about 1-2 KB. That decline comes from the 2,000 clients we built in. Use it to explain how to read the table, **not as evidence** for the generational hypothesis.
- **P07c is the evidence, and it differs from the plan's "falls steeply with age".** Of about 139 MB in eden, 0.15-0.55 MB survives the first collection. After that **nothing dies**: GC(48) age 3 = 149,512 B and GC(49) age 4 = 149,512 B, age 4 = 155,952 and then age 5 = 155,952, up to age 15. The steep drop is between eden and age 1; then the curve is flat. Two populations: things for one request and things kept for good.
- The kept part is about 155 KB per collection and ends in old (`Tenured 185369K->185517K->185676K`). This is release 1.0 never forgetting anything: "we'll come back to this in Chapter 12". One table row is larger (551,960 B); probably a ledger array that grew (guess).
- P07c numbers: 25 young pauses in 30 s, 112.5 ms in total, longest 8.5 ms.
- Easy to get wrong: the log says 247M for `-Xmx256m` because one survivor space is not counted. `Desired survivor size` is half a survivor space. `Allocation Failure` is the normal reason for a young collection, not an error.

## P08 Heap size sweep — confirmed as a shape

- Code `ch04/HeapSizeSweep.java`: 1.0 index (live set 144 MB), 200,000 parcels replaced as warm-up, then 500,000 replaced at full speed. Parallel, `-Xms = -Xmx`. Captures `P08-heap-size-sweep` and `-run2` (sizes in reverse order).

| `-Xmx` | x live set | collections | GC CPU, s (run 1 / 2) | elapsed, s | full / young in the whole run |
|---|---|---|---|---|---|
| 192m | 1.3 | 148 / 148 | 38.9 / 38.2 | 12.1 / 11.8 | 213 / 44 |
| 216m | 1.5 | 99 / 99 | 24.3 / 23.8 | 7.7 / 7.4 | 139 / 44 |
| 288m | 2 | 127 / 134 | 4.1 / 4.2 | 2.8 / 2.6 | 11 / 178 |
| 432m | 3 | 43 / 43 | 2.2 / 2.2 | 2.3 / 2.2 | 3 / 84 |
| 576m | 4 | 34 / 34 | 2.0 / 1.9 | 2.2 / 2.2 | 2 / 66 |
| 864m | 6 | 24 / 24 | 1.7 / 1.7 | 2.3 / 2.3 | 1 / 47 |

- **Steep, then flat, and repeatable.** From 1.5 to 2 times the live set GC CPU falls to a sixth; from 4 to 6 times it saves 0.3 s.
- The *number* of collections is not monotone (99, then 127): below 2x nearly every one is a full GC of 50-70 ms over the whole live set, above it most are young. Count and kind belong together.
- The cliff is steeper than 1/headroom. Parallel's old generation gets two thirds of the heap by default (144 MB of 216), so below 2x the live set does not comfortably fit there. That is our reading of the log. The flat end does not reach zero because surviving parcels must be copied at any heap size.
- "GC CPU" = CPU time of the process minus that of the working thread, so it includes the JIT compiler. Checked against `gc+cpu` in `out/P08/`: the same shape (56.6, 34.7, 5.8, 3.3, 3.3, 2.9 s for the whole runs, loading included).
- Elapsed is much smaller than GC CPU because Parallel uses nine threads. On two CPUs the elapsed time would suffer far more (not measured).
- Print: the six lines. Do not print the `bash -c` loop.

## P09 Soft cache — default confirmed; "0 empties it" changes

- Code `ch04/SoftCache.java`: 40,000 labels of 40,000 B, each behind a `SoftReference`, nobody uses them. G1, 512 MB. Captures `P09a-soft-1000` (default), `P09b-soft-0`, `P09c-soft-10` (`-XX:SoftRefLRUPolicyMSPerMB=10`). Logs in `out/P09/`.
- **a, default: a sawtooth against the ceiling.** 4,000 / 8,000 / 12,000 labels cached and 155 / 310 / 465 MB used, then 2,898 and 114 MB. Nothing is cleared until the heap is full; then everything goes at once: `Pause Full (G1 Compaction Pause) 511M->2M(512M)`. Three times in 5.4 s; the second and third time one full GC achieves nothing (`507M->505M`) and the next clears all (`511M->3M`).
- **b, 0: not empty, but no full GC.** 3,400-8,500 labels and 304-371 MB. A soft reference survives until a collection looks at it; labels that reached the old generation seem to wait for the next marking cycle (our reading of the log: `Pause Remark 369M->230M`, while the young collections before it free nothing). Do not write that 0 means "cleared at once".
- **c, 10: the rule at work.** Labels go while about 100 MB are still free, no full GC, 5,400-10,800 cached. With 10 ms per free MB a label lasts about a second; with the default 1,000 and 100 MB free it would last 100 s, longer than this program runs.
- So for the plan's sentence "time and free heap, not pressure": c shows it. **a does not: there the references went under pressure**, because the time limit was never reached. HotSpot clears all soft references before it throws an `OutOfMemoryError`.
- Print: the ten lines of a next to those of b; the two full GC lines.
- Easy to get wrong: `used heap` includes labels already cleared but not yet collected. The program counts with `refersTo(null)`, because `get()` would renew the reference.

## P10 G1 cycle — confirmed, with evacuation failures at 512 MB

- **Name differs from the plan:** `ch05/BusyIndex.java [parcels replaced per 10 ms] [seconds]` replaces both `ch05.G1Cycle` and `ch05.ZgcCycle`, because P10 and P12 must be the same work. Defaults 200 and 20 (used by P42 in runs-F). Every 10 ms it replaces random parcels and renders 400 pages; live set constant.

| Capture | heap | arguments | what it shows |
|---|---|---|---|
| `P10a-g1-cycle` | 512 MB (S) | 50 45 | the partner of P12a |
| `P10b-g1-four-times-the-updates` | 512 MB | 200 20 | ten cycles in 20 s, under strain |
| **`P10c-g1-cycle-768m`**, log in `P10c-g1-cycle-768m-log` | 768 MB | 100 45 | **the clean cycle to print** |

- The cycle from P10c, GC(31) to GC(35):

```
[32.747s] GC(31) Pause Young (Concurrent Start) (G1 Evacuation Pause) 728M->289M(768M) 11.395ms
[32.747s] GC(32) Concurrent Mark Cycle
[32.809s] GC(32) Pause Remark 314M->314M(768M) 1.021ms
[32.835s] GC(32) Pause Cleanup 320M->320M(768M) 0.041ms
[32.835s] GC(32) Concurrent Mark Cycle 88.391ms
[34.180s] GC(33) Pause Young (Prepare Mixed) (G1 Evacuation Pause) 725M->226M(768M) 14.346ms
[35.578s] GC(34) Pause Young (Mixed) (G1 Evacuation Pause) 653M->210M(768M) 10.996ms
[36.978s] GC(35) Pause Young (Normal) (G1 Evacuation Pause) 633M->219M(768M) 21.654ms
```

  Old regions: 417->260 (GC 31), 260->187, 187->168 (mixed), then 168->176 in the normal one: **only here does old grow again.** The excerpt file also has the phases: Pre Evacuate, Merge Heap Roots, Evacuate Collection Set (the bulk, 10-20 ms), Post Evacuate.
- Print: the eight lines above; the `Old regions` lines; one pause with its phases.
- **Unexpected: `(Evacuation Failure: Allocation)`.** At 512 MB all four mixed collections of P10a carry it, and most of P10b. P10c has it in the cycle before the printed one (`727M->475M`: much less freed than usual). G1 lets the young generation grow until about 95 % of the heap is used (484 of 512, 728 of 768), so little is left to copy survivors into (our reading of the region counts). No full GC followed in any run. This is a ready example for the chapter's "evacuation failure". Say that the 768 MB run is not the S setting.
- Easy to get wrong: old regions also shrink in GC(31) and GC(33), which are not called "Mixed". We did not trace why; do not claim that only mixed collections reclaim old regions. Remark freed nothing here because the dead parcels are spread over all regions. Only one mixed collection follows: G1 stops when enough is reclaimed.
- `slowest batch` was 140.7 ms in P10c with a longest pause of 27 ms. Not explained; do not quote it as a pause.

## P11 Humongous edge — confirmed

- Code `ch05/HumongousEdge.java <length>`: 20 arrays, then `System.gc()`. `-Xms512m -Xmx512m`, region 1 MB (chosen by the JVM, see `Heap Region Size: 1M`).

| Capture | array | size | log |
|---|---|---|---|
| `P11a-half-region` | 25, `byte[524272]` | 524,288 B, exactly half | `Humongous regions: 0->0`, Old 2->13 |
| `P11b-half-region-plus-one` | 25, `byte[524273]` | 524,296 B | `Humongous regions: 20->20`, Old 2->3 |
| `P11c-half-region-27` | 27, `byte[524276]` | 524,288 B | `0->0` |
| `P11d-half-region-27-plus-one` | 27, `byte[524277]` | 524,296 B | `20->20` |

- One byte more: 20 arrays take 20 MB in whole regions instead of 11 regions. Half of each region is lost.
- On 27 the edge moves by four bytes, because the array header is 12 B, not 16.
- Print: the `Humongous regions` and `Old regions` lines of a and b.

## P12 The same work under ZGC — confirmed

- `BusyIndex 50 45` in 512 MB, `-XX:+UseZGC`. Captures `P12a-zgc-cycle` (partner of P10a), `P12a-zgc-cycle-log` (one major collection), `P12b-zgc-four-times-the-updates` (partner of P10b).

| | G1 (P10a) | ZGC (P12a) | G1 (P10b) | ZGC (P12b) |
|---|---|---|---|---|
| stopped after loading, `safepoint` log, ms | 558 | 12 | 469 | 10 |
| longest stop, ms | 21.4 | 0.27 | 20.0 | 0.15 |
| CPU outside the working thread, s | 4.05 | 5.30 | 5.74 | 5.92 |
| allocation stalls | – | 0 | – | 0 |

- **Pauses fall from half a second to about 10 ms in total; CPU does not fall, it rises a little.** The size of the CPU difference is noisy (31 % in one pair, 3 % in the other). Say "a little more", no factor. The figure includes the JIT compiler.
- ZGC's own `Pause` lines add up to only 2.2 ms (311 pauses, longest 0.03 ms). The table uses the safepoint log, which includes reaching the safepoint. Use the same source for both collectors.
- Print from the excerpt, GC(77): `Y: Pause Mark Start (Major) 0.028ms`, `Y: Concurrent Mark 40.311ms`, `O: Concurrent Mark 189.808ms`, `O: Pause Mark End 0.009ms`, `O: Concurrent Relocate 162.253ms`, `Major Collection (Allocation Rate) 448M(88%)->332M(65%) 0.409s`.
- Easy to get wrong: 0.409s is the duration of a concurrent collection, not a pause. `Y:`/`O:` are the generations in a major collection; a minor one uses a small `y:`.
- **The same data takes a third more room under ZGC:** live set 192 MB in P13 against 144 MB. P03 d explains it: without compressed oops `Scan` is 40 B, `Object[10]` 96, `String` 32. (About 4 MB of the 192 are the ETA histories.)

## P13 ZGC headroom — the shape is confirmed, "only in the tight heap" is not

- Code `ch05/ZgcHeadroom.java`: live set 192 MB, then ten threads make 400,000 1.0 estimates as fast as they can. That is about 3.5-6 GB/s, far above any load on Waybill (125 MB/s). Captures `P13-zgc-headroom`, `-run2` (reverse order).

| `-Xmx` | x live set | stalls (run 1 / 2) | elapsed, s | CPU, s |
|---|---|---|---|---|
| 256m | 1.3 | 11,346 / 9,036 | 7.0 / 6.1 | 47.7 / 51.3 |
| 288m | 1.5 | 4,386 / 3,772 | 5.5 / 5.5 | 43.6 / 47.7 |
| 384m | 2 | 1,500 / 1,453 | 5.0 / 4.7 | 41.6 / 42.0 |
| 768m | 4 | 181 / 221 | 4.5 / 4.0 | 38.0 / 36.9 |

- **At this rate stalls happen in every heap; four times the live set makes them 40 to 60 times rarer than 1.3 times.** The plan expected none in the larger heaps.
- With four threads instead of ten (trial, not a capture) and 320 MB or more there were none, and at Waybill's kind of rate (P12) none in 512 MB. Stalls need both a tight heap and a high rate.
- One stall lasts about 1 ms on average, longest 34 ms (256m, run 1). It hits the allocating thread, not all threads, and shows up as `Allocation Stall (burst-4) 1.169ms` in the `gc` log, never as a pause.
- Print: the table, or the eight output lines of run 1; one stall line from `out/P13/gc-256m.log`.
- Easy to get wrong: multiples are of ZGC's live set (192 MB), not of the 144 MB in chapter 2.

## For others

- `BusyIndex` is shared with P42. Its defaults must stay 200 and 20.
- All raw logs quoted here are in `example/out/P05, P07c, P08, P08-run2, P09, P10, P10b, P10c, P12, P12b, P13, P13-run2`. In `out/P12`, use `gc.log`; `gc.log.0` is from an older run.
