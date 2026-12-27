# Runs E: P36-P41 (chapters 12 and 13)

Machine M unless stated: JDK 25.0.5.1 (Liberica), macOS arm64, M2 Pro. L = `eclipse-temurin:25-jdk` in Docker on the same laptop.
All code is in `example/`, all captures in `example/captures/`. `$TOOLS` as in `example/README.md`.

## P36 — ten days replayed (ch. 12) — CONFIRMS

Code: `labs/src/main/java/waybill/ch12/DayReplay.java`. It takes two release numbers: which release's index and delivery hook to use, and which release's counter name to use. So the halfway fix needs no extra class.

| Capture | Command: `java -Xmx256m -XX:+UseG1GC -cp 'labs/build/stage/*' waybill.ch12.DayReplay …` |
|---|---|
| `P36a-day-replay-1.2.txt` | `1.2 1.2` |
| `P36b-day-replay-window-only.txt` | `1.3 1.2` (window fixed, counters not) |
| `P36c-day-replay-1.3.txt` | `1.3 1.3` |

One day = 50,000 parcels accepted, scanned five times, looked up once, delivered. After each day: `System.gc()`, then live MB.

| Day | 1.2 | window only | 1.3 |
|---|---|---|---|
| 1 | 20.0 | 13.4 | 5.6 |
| 3 | 47.8 | 28.6 | 5.9 |
| 6 | 88.8 | 50.5 | 5.9 |
| 9 | 134.0 | 73.6 | 5.9 |
| 10 | 146.3 MB | 80.5 MB | 5.9 MB |

- Slope: 1.2 about 14 MB/day, window only about 7.5 MB/day, 1.3 zero. The second leak is about half the first line's slope: clearly visible, no need for longer names or more views.
- At 14 MB/day a 256 MB heap is gone in roughly 17 days (arithmetic, not run).
- Repeats agree to 0.3 MB.

Easy to get wrong
- **Steps are not equal** (+15.6, +12.2, +16.6, +12.2, +12.2, +12.3, +20.7 …). The extra on days 2, 4 and 8 is the hash tables doubling (day 4 passes 196,608 entries, day 8 passes 393,216: 0.75 × a power of two; inferred from the load factor, and MAT shows tables of 1,048,576 slots on day 9). Say "every day adds 12 to 21 MB", not "the same step every day".
- The two MB columns are equal **because the program calls `System.gc()`**. Without it (`P36d-no-explicit-gc.txt`: the same command as P36a plus `-XX:+DisableExplicitGC`) `getCollectionUsage()` of `G1 Old Gen` read **0.0 for the first eight days** and then 127.6 and 138.1 MB: it is only set by a collection that treats the old generation. So the metric is right, but on a young service it reads 0, and an alert must tolerate that. Heap *used* in that run went 37, 107, 86, 74, 136, 118, 180, 156, 209, 204 MB: no trend to read by eye until late. That is the argument for "after GC".
- The pool is called `G1 Old Gen`, `ZGC Old Generation`, `PS Old Gen`; the program matches `Old Gen`. Serial's is `Tenured Gen` and would not match.

## P37 — two histograms (ch. 12) — CONFIRMS

`./capture.sh P37-histograms ./heap-leak.sh` → `P37-histograms.txt`; full histograms in `out/P38/day3.txt`, `day9.txt`. The script runs P36 1.2, calls `jcmd <pid> GC.class_histogram` on days 3 and 9, dumps the heap on day 9, and prints the difference. Print the last block:

```
growth from day 3 to day 9, largest first
 instances        bytes  class
   +300000    +30291456  [J
   +300000    +16800000  [B
   +300000     +9600000  waybill.index.CompactParcel
   +300000     +9600000  java.util.concurrent.atomic.LongAdder
   +300000     +9600000  java.util.concurrent.ConcurrentHashMap$Node
   +300000     +7200000  java.lang.String
```

- 300,000 = 6 days × 50,000 parcels: six classes grew by exactly the number of parcels delivered. Two of them are ours to recognize: `CompactParcel` (index) and `LongAdder` (counters).
- The biggest rows are `[J` and `[B` (long[] and byte[]), which say nothing about the owner. That is why the next lens is needed.

Easy to get wrong
- `GC.class_histogram` runs a full GC first (without `-all`), so it pauses the service.
- `[Ljdk.internal.vm.FillerElement;` (+37,170 instances, 1.3 MB) is not application data; as far as I know HotSpot uses it to fill gaps in regions (not checked here). It varies between runs. Leave it out, or drop it with `...`.

## P38 — the dump in Eclipse MAT (ch. 12) — CONFIRMS

`TOOLS=… ./capture.sh P38-mat ./mat-leak.sh` → `P38-mat.txt`. MAT 1.17 runs headless in a Linux container on `out/P38/day9.hprof` (177 MB, 2.78 million objects) and takes a few seconds per question.

Dominator (from `suspects`):

```
java.lang.Thread @ 0x127692f80  main        |  131,990,744 |  97.59%
|- waybill.ch12.DayReplay                   |  131,990,168 |  97.59%
|  |- waybill.metrics.Counters              |   68,994,400 |  51.01%
|  |- waybill.service.Release               |   62,994,792 |  46.57%
```

- `Counters` retains 69.0 million bytes (65.8 MB), `CompactIndex` 63.0 million (60.1 MB). **The counters are the bigger of the two**: 153 bytes per parcel to remember that a page was viewed once, 140 bytes for the parcel itself with its five scans.
- Between them the plan's `CompactIndex` sits one level down, inside `Release` (the record that holds the parts of a release). The OQL query with `@retainedHeapSize` names it directly.
- Age by day of acceptance: `50000` for each of days 1 to 9. Nothing delivered was ever let go. (The day is the parcel number / 1,000,000, by construction of `DayReplay`.)
- Path from parcel 1000001 of day 1: `CompactParcel` ← `Object[1048577]` ← `Long2ObjectOpenHashMap.value` ← `CompactIndex.parcels` ← `Release.index` ← `DayReplay.parcels` ← local variable of thread `main`.
- Path from its counter: `ConcurrentHashMap$Node` ← `Node[1048576]` ← `ConcurrentHashMap.table` ← `Counters.counters` ← `DayReplay.counters` ← `main`.
- Key: `page.views{parcel=WB000001000001}`. That answers "what kind of keys it has".

Commands for the reader:

```
ParseHeapDump.sh day9.hprof -format=txt -unzip org.eclipse.mat.api:suspects
ParseHeapDump.sh day9.hprof -format=txt -unzip -limit=1000000 \
  '-command=oql "SELECT s.id FROM waybill.index.CompactParcel s"' \
  org.eclipse.mat.api:query
```

Easy to get wrong
- **Batch reports stop at 500 rows.** Without `-limit` the age count said "day 1: 500 parcels" and nothing else. Options go before the report id, or they are ignored.
- MAT's leak report names **one** suspect here (thread `main`), because both leaks hang from one local variable. The two leaks are one level down. In a service they would hang from different fields too, but do not promise two suspects.
- MAT prints retained sizes in bytes with commas; MB in the book are 1024-based.
- Addresses change with every dump.
- `top_components` was not run: it splits by class loader, and everything of ours has the same one.

## P39 — finding the leak without a dump (ch. 12) — CONFIRMS, with one trap added

There is no `OldObjects` program: the same `DayReplay 1.2 1.2` leaks, so JFR is pointed at that. Heap `-Xmx512m` here (ZGC has no compressed oops and needs the room).

| Capture | Command | Result |
|---|---|---|
| `P39a-old-objects-g1.txt` | `./old-objects.sh -XX:+UseG1GC` | the dump without the option: 235 events, **0** with a GC root. The dump with `path-to-gc-roots=true`: another 235, **all** with a root |
| `P39b-old-objects-zgc.txt` | `./old-objects.sh -XX:+UseZGC` | **0** events both times (25.0.5.1) |
| `P39c-live-zgc.txt` | `./live-objects.sh` | async-profiler `alloc,live` works under ZGC and names the allocating stacks, but not who holds the objects |

One recording runs; on day 9 it is dumped twice, `jcmd <pid> JFR.dump filename=plain.jfr` and `jcmd <pid> JFR.dump path-to-gc-roots=true filename=paths.jfr`. So the option can be given at the dump; you need not have known at the start.

Worth printing (from P39a; the counter event is the other one):

```
jdk.OldObjectSample {
  objectSize = 80 bytes
  objectAge = 15.1 s
  object =  [
    long[8]
    scans : waybill.index.CompactParcel
    [970701] : java.lang.Object[1048577]
    value : it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap Size: 450000
    parcels : waybill.index.CompactIndex
    index : waybill.service.Release
    parcels : waybill.ch12.DayReplay
  ]
  root = {
    description = "Thread Name: main"
    system = "Threads"
    type = "Stack Variable"
  }
```

It is the same chain MAT showed, plus the allocation stack, from a recording of about 1 MB instead of a 177 MB dump.

Easy to get wrong
- `paths.jfr` holds 470 events because the first dump's 235 are in it too.
- **A recording written when the JVM exits can miss the path.** With `-XX:StartFlightRecording=…,path-to-gc-roots=true` and no `jcmd`, 222 of 224 events came out with `root = N/A`: `main` had already returned, so nothing held them. A server that is dumped while running does not have this problem. (Seen in a trial run; the explanation is my inference.)
- `objectAge` is the time since allocation. It is an age, not proof of a leak.
- Events with paths carry `duration = 163 ms`; events without paths print no duration. I take it for the time of the path search, but did not measure whether the service was paused for that long.
- async-profiler's `bytes` and `percent` columns are dominated by a single 1.4 MB zip directory. Read **samples**: `long[]` 45, `Node` 34, `byte[]` 29, `CompactParcel` 27, `String` 26, `LongAdder` 21.

## P40 — reloading the courier adapter (ch. 13) — CONFIRMS the leak; CHANGES the wording for 1.4

Code: `labs/src/main/java/waybill/ch13/CourierReload.java` (arguments: release, number of reloads). Four platform threads serve one request after each reload. Flags: S settings' heap and OOM options plus `-XX:MaxMetaspaceSize=64m`.

| Capture | What | Result |
|---|---|---|
| `P40a-reload-1.3.txt` | 1.3, up to 20,000 reloads | dies after 6,000-odd: `java.lang.OutOfMemoryError: Metaspace`, dump written, exit 3. 3 classes and 6.6 KB of Metaspace per reload, 0 classes ever unloaded |
| `P40b-reload-1.4.txt` | 1.4, 20,000 reloads | finishes. Metaspace saws between 9 and 30 MB; 50,799 classes unloaded by the end |
| `P40c-loaders-1.3.txt`, `P40c-loaders-1.4.txt` | 1,000 reloads, `GC.run`, then `VM.classloader_stats`, `VM.classloaders`, `VM.metaspace` | **1,000** `URLClassLoader`s left in 1.3, **0** in 1.4 |
| `P40d-mat-loader.txt` | MAT on the 1.3 dump: `suspects`, `duplicate_classes`, `path2gc` | the path below |

```
java.net.URLClassLoader @ 0x12fa04278
|- <classloader> class waybill.plugin.LinkSigner
|  |- <class> waybill.plugin.LinkSigner
|  |  |- value java.lang.ThreadLocal$ThreadLocalMap$Entry
|  |  |  |- [276] java.lang.ThreadLocal$ThreadLocalMap$Entry[512]
|  |  |  |  |- table java.lang.ThreadLocal$ThreadLocalMap
|  |  |  |  |  |- threadLocals java.lang.Thread  pool-1-thread-2
```

`VM.classloaders` folds the leak into one line, the best single line to print: `+-- java.net.URLClassLoader (+ 999 more)`.

Easy to get wrong
- **1.4's loader count is not constant.** Dead loaders pile up until a collection unloads them, which happens when Metaspace crosses its threshold (`Metadata GC Threshold` in `out/P40/gc-1.4.log`). In the first 3,000 reloads 1.3 and 1.4 look the same: the first few marking cycles ran and unloaded nothing. I did not find out why. Count loaders after a GC. "Bounded", not "flat".
- **`remove()` is the fix, `close()` is not.** I tried each alone (`out/P40/ablation.txt`, scratch program, not in the example): closing the loader but leaving the `ThreadLocal` value dies at the same place as 1.3; removing the value without closing survives 12,000 reloads. `close()` releases the jar file; the JVM had 1 open handle on it in 1.3 and 0 in 1.4 (not one per loader).
- The OOM comes at about 43 MB *used*, not 64: the limit is on committed memory, and each loader owns chunks it does not fill (`ChunkSz` 10,240 against `BlockSz` 6,776 per loader).
- `Metaspace` in `VM.metaspace` and in the program's column includes class space.
- Without `ExitOnOutOfMemoryError` the same failure surfaces as `ExecutionException` → `BootstrapMethodError` → `StringConcatException`, with `OutOfMemoryError: Metaspace` only in the last `Caused by`. Useful for the reader: read the last cause.
- The heap grows too (about 5 KB per loader); a heap histogram shows `URLClassLoader` climbing.

## P41 — `Deflater` never closed (ch. 13), L — CONFIRMS, and shows more than planned

Code: `labs/src/main/java/waybill/ch13/DeflaterGrowth.java` (arguments: release, CSV rows per manifest). 100 rows = 3.4 KB, so 3,000 manifests allocate only about 30 MB of heap. Run in `eclipse-temurin:25-jdk` with the lock held on the host:

```
./with-lock.sh docker run --rm -v "$PWD":/work -w /work \
  -v $TOOLS/ap-linux/async-profiler-4.6-linux-arm64:/ap \
  -e WAYBILL_LOCK_HELD=/tmp/waybill-measure.lock \
  eclipse-temurin:25-jdk ./capture.sh P41a-deflater-1.3 ./deflater-growth.sh 1.3
```

| Capture | Script | Result |
|---|---|---|
| `P41a-deflater-1.3.txt` | `deflater-growth.sh 1.3` | 3,000 manifests: heap 34 MB, RSS 86 → 881 MB, no collection at all |
| `P41b-deflater-1.4.txt` | `deflater-growth.sh 1.4` | same heap, RSS 86 → 115 MB |
| `P41c-nativemem-1.3.txt` | `nativemem.sh 1.3` | never freed: 768.9 MB, 767.1 MB of it on one stack |
| `P41d-nativemem-1.4.txt` | `nativemem.sh 1.4` | never freed: 1.5 MB |
| `P41e-deflater-1.3-64k-blocks.txt` | `DeflaterGrowth 1.3 1900` | RSS stops growing after the first young collection |

RSS in 1.3 (from P41a), the most useful four lines of the chapter:

```
at 3,000            881 MB
after a trim        880 MB
after a full GC     850 MB
after another trim  149 MB
```

1. `System.trim_native_heap` alone gives nothing back: the memory is still owned, so this is not fragmentation.
2. A full GC finds the dead `Deflater`s, their cleaners free the zlib state. RSS falls only a little, because glibc keeps freed memory. (This line is noisy: 786, 849 and 850 MB in three runs, read 0.3 to 0.5 s after the GC, while the cleaner thread may still be working. The other three lines repeat to 1 MB.)
3. The second trim hands it back to the system.

NMT, `baseline` at 500 and `summary.diff` at 3,000: `Total: … committed=600MB -1MB`, `malloc=22MB -1MB`, while RSS grew by 662 MB. The zlib memory is allocated by the JDK's `libzip`, which NMT does not count.

nativemem (P41c), about 268,000 bytes per `Deflater`:

```
never freed: 768.9 MB, through our code: 768.0 MB

767.1 MB
  malloc_hook
  deflateInit2_
  Java_java_util_zip_Deflater_init
  java/util/zip/Deflater.init_[j]
  java/util/zip/Deflater.<init>_[1]
  java/util/zip/Deflater.<init>_[i]
  waybill/manifest/ManifestArchiver.compress_[1]
  ...
```

Easy to get wrong
- **The leak needs a quiet heap.** With 64 KB blocks, the size the service really compresses, the same 1.3 code allocates enough heap for a young collection after about 1,900 manifests, and RSS stays at 615 MB from there. Under the book's load the service collects often (P01, release 1.0: 25 pauses in 30 s), so I expect the bug to stay hidden there. I did not run 1.3 under load to check: do not claim that `run-service.sh -r 1.3` shows it, nor that it does not. It bites a job that compresses and does little else.
- NMT's total (600 MB) includes the 512 MB heap, committed but mostly never touched. Do not subtract it from RSS; compare the *change*.
- `jfrconv --leak` ignores allocations of the last 10% of the recording by default (`--tail`), so its total is a floor.
- RSS under the profiler is higher (927 MB) than without it (881 MB).
- In 1.4, a full GC makes RSS go **up** by 30 MB (115 → 146): probably because the collection touches heap pages for the first time (inference). Not a leak: 1.4 holds 1.5 MB in `nativemem`.
- The trims work on Linux with glibc only (`System.trim_native_heap`); Alpine/musl behaves differently (not tested).

## Notes for others

- **`HubLedger` never rolls over.** `WaybillService.accept` records every scan in it (8 B each), and no release clears it; scans more than about 24 days after the ledger opened throw `IllegalArgumentException`. `DayReplay` works on the index and the counters directly, so P36's 1.3 is flat. The Spring edition's `DayReplayRunner` (S05) leaves the ledger out too, so its 1.3 is flat as well. But a replay through `WaybillService.accept`, or a real service left running, would still grow by about 2 MB per replayed day in every release (computed, not run): do not write that 1.3 has *no* growth left, only that these two leaks are gone. Not a foundation file I should change.
- S07 can reuse `reload-stats.sh`'s commands and `mat-loader.sh`'s queries.
- The plan names a program `ch12.OldObjects`; it does not exist, `old-objects.sh` runs `DayReplay` instead.
- New scripts in `example/`: `heap-leak.sh`, `mat-leak.sh`, `old-objects.sh`, `live-objects.sh`, `reload-stats.sh`, `mat-loader.sh`, `deflater-growth.sh`, `nativemem.sh`. No shared file was changed.
