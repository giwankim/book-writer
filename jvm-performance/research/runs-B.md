# Runs B: P14–P20 (chapters 6–8)

Machine M: macOS 27.3 arm64, Apple M2 Pro, 10 cores, 32 GB; JDK 25.0.5.1 and 27.0.1.1.
Captures: `example/captures/`. Every capture starts with its exact command, date, JVM and platform.

## P14 Escape analysis edges — confirmed

- Code: `example/bench/src/main/java/waybill/bench/EscapeEdges.java`
- Command: `java -cp 'bench/build/stage/*' org.openjdk.jmh.Main EscapeEdges -f 1 -wi 3 -i 5 -w 300ms -r 300ms -prof gc`

| Benchmark | JDK 25 B/op | JDK 27 B/op | JDK 25 ns/op |
|---|---|---|---|
| `localObject` | ≈ 0 | ≈ 0 | 0.42 |
| `mergedObject` (if/else, two `new`) | ≈ 0 | ≈ 0 | 1.96 |
| `array64` (`new int[64]`) | ≈ 0 | ≈ 0 | 0.42 |
| `array65` (`new int[65]`) | **280** | **272** | 15.2 ± 7.9 |

- Print the `gc.alloc.rate.norm` lines. JMH writes "≈ 10⁻⁵ B/op": noise from the harness divided by many operations, not a small object.
- 280 = 16-byte array header + 65 × 4 = 276, padded to 8. JDK 27: 12 + 260 = 272.
- Easy to get wrong: `mergedObject` is slower than `localObject` because it also flips a field on every call (so that both branches are really taken). That is not an allocation cost.
- Control, `P14-escape-edges-25-no-merge-reduction.txt`: the same `mergedObject` with `-XX:+UnlockDiagnosticVMOptions -XX:-ReduceAllocationMerges` allocates **24 B/op**. So the merge really is there, and the optimization that removes it (JDK 22/23) is on by default. (01_reference.md says 16 B; that was another class with a smaller object.)
- The ns of `array65` are noisy (± 7.9 and, on 27, ± 40.6). Use the bytes.

## P15 Rare escape — confirmed, and the stronger claim too

- Code: `example/labs/src/main/java/waybill/ch06/RareEscape.java`. `check(int grams)` creates a `Weighing(grams, limit)` and stores it in a static field only when the parcel is too heavy. 100 million calls over an array of 1,048,576 weights; every n-th weight is too heavy.
- Command: `java -cp 'labs/build/stage/*' waybill.ch06.RareEscape 1048576`. Each row of the table is its own JVM. In every JVM an unprinted first pass sees no heavy parcel.

| Too heavy | JDK 25 B/call | JDK 27 B/call |
|---|---|---|
| never | 0.00 | 0.00 |
| 1 in 1,048,576 | 23.72 | 15.80 |
| 1 in 1,024 | 24.00 | 16.00 |
| every one | 24.00 | 16.00 |

- Captures: `P15-rare-escape-25.txt`, `P15-rare-escape-27.txt`.
- `P15-rare-escape-no-way-back.txt` is the one for the "production" argument: one JVM, four passes with 0, 1-in-1,048,576, 0, 0 heavy parcels → **0.00, 23.39, 24.00, 24.00 B/call**. After the first rejections the method allocates on every call, and it goes on allocating when no parcel is rejected any more. The passes 1, 3 and 4 do exactly the same work.
- The 1-in-1,048,576 row is just under 24 because the first calls of that pass still run the old code; after the first heavy parcel HotSpot throws it away and compiles again. Write "about 24".
- Easy to get wrong: only about 95 objects out of 100 million really escape in that row. The bytes come from the other 99,999,905.
- "It goes on allocating" is what we observed for two passes. The compiled code can be replaced later for other reasons, so do not write "for ever".
- How the first version misled us: it generated the weight inside the loop with `i % n == 0`, and then the method went back to 0 B once n was 0. My reading (not checked in the compiler's output) is that C2 could then prove that branch dead. The weights now come from an array.

## P16 Tier watch — confirmed

- Code: `example/labs/src/main/java/waybill/ch06/TierWatch.java`. `pageLength(PageRenderer)` is called 300,000 times per pass: concat, concat, lean, concat.
- Command: `java -XX:+PrintCompilation -cp 'labs/build/stage/*' waybill.ch06.TierWatch`, filtered to two methods. The complete output (549 lines) is in `out/P16/full.txt`.
- Capture `P16-tier-watch.txt`. Lines worth printing (columns: ms since start, compile id, tier, method, bytecode size):

```
64  327       3       waybill.ch06.TierWatch::pageLength (16 bytes)
74  387       4       waybill.ch06.TierWatch::pageLength (16 bytes)
135  327       3       waybill.ch06.TierWatch::pageLength (16 bytes)   made not entrant: not used
--- concat: 54600000 characters, 186 ms
--- concat: 54600000 characters, 56 ms
284  387       4       waybill.ch06.TierWatch::pageLength (16 bytes)   made not entrant: uncommon trap
284  441       4       waybill.ch06.TierWatch::pageLength (16 bytes)
--- lean: 54600000 characters, 52 ms
--- concat: 54600000 characters, 60 ms
```

- `P16b-deoptimization.txt` (`-Xlog:deoptimization=debug`) names the reason: `class_check maybe_recompile` at `trap_bci=7`, the call to `render`. It appears four times before the code is replaced.
- Easy to get wrong: `made not entrant` appears twice with different meanings. `not used` = the tier 3 version retired because tier 4 replaced it, no harm. `uncommon trap` = the lost bet. The last two words are printed by JDK 25; older JDKs print only `made not entrant`.
- The recompilation goes straight to tier 4: there is no second tier 3 line for `pageLength`. A figure "deoptimize → interpreter → C1 → C2" would not match this output.
- No second trap when concat comes back: the new code handles both classes. We did not test a third class.
- The deoptimization is invisible in the pass times (52 ms and 60 ms against 56). Do not claim a cost from this run. 186 against 56 ms is warm-up: one run on one laptop.
- PrintCompilation tier 4 appears after 10 ms, long before 300,000 calls; nothing here supports "10,000 calls".

## P17 First requests, AOT cache — half changed: the early requests are faster, the start is not

- Code: `example/labs/src/main/java/waybill/ch06/FirstRequests.java`. It warms up its own HTTP client against a stub, starts the server given as arguments, and sends the first 2,000 requests of the usual mix one after another.
- Server: `-Xms512m -Xmx512m -XX:+UseG1GC`, 1.0, 200,000 parcels, no GC log or NMT. b adds `-XX:AOTCache=out/P17/waybill.aot -XX:AOTMode=on` (`on` = fail if the cache can't be used, so we know it was).
- Training: `./run-service.sh -s none -r 1.0 -n P17-train -w 5 -d 15 -- -Xms512m -Xmx512m -XX:+UseG1GC -XX:AOTCacheOutput=out/P17/waybill.aot`: 20 s at 1,000 requests/s, ended with SIGTERM. Cache file **20,758,528 bytes (about 21 MB)**. Log: `out/P17/train.txt`.
- Captures: `P17a-first-requests`, `P17b-first-requests-aot`, each with `-run2`; the four ran back to back, a b a b.

| | a: run 1 / run 2 | b: run 1 / run 2 |
|---|---|---|
| start → first answer, ms | 1,229 / 1,143 | 1,209 / 1,211 |
| requests 1–200, p50 µs | 697 / 686 | 499 / 549 |
| 201–400 | 449 / 421 | 255 / 303 |
| 401–600 | 322 / 289 | 220 / 239 |
| 801–1,000 | 200 / 238 | 191 / 216 |
| 1,801–2,000 | 188 / 194 | 177 / 188 |

- **Changed claim:** "b starts sooner" does not hold for Waybill. The start is almost all parsing and indexing of 1,000,000 scans, and the cache did not make that faster. `P17c-ready-by-parcels.txt` separates the two ("ready after", three starts each):

| | no cache | with cache |
|---|---|---|
| 1,000 parcels | 143, 138, 139 ms | 124, 102, 102 ms |
| 200,000 parcels | 1,145, 1,105, 1,108 ms | 1,145, 1,134, 1,128 ms |

- What holds: requests 201–400 have a p50 about a third lower with the cache, and by request 2,000 the two are alike. The warm-up curve gets a lower beginning, not another end.
- With S02 (Spring edition, 2.6 → 1.9 s, runs-S.md) this makes the chapter's point: the cache moves class loading, linking and profiles into the training run, so it pays in proportion to how much of that there is (2,000 classes here, about 11,300 there).
- Easy to get wrong: "a: no cache" still uses the JDK's default CDS archive. The comparison is app cache against default archive, not against nothing.
- Easy to get wrong: loading the index also warms up shared code (string parsing, maps), so request 1 does not meet a cold JVM.
- 200 requests per group, sequential, one connection. Print p50 only; p90 jumps around.

## P18 Process memory in a Linux container — confirmed

- Command: `./run-container.sh -r 1.0 -n P18 -s S -M 1g -c 2 -m './container-memory.sh 10'` (S settings; box 1 GB and 2 CPUs; `container-memory.sh` is builder S's script). Captures: `P18-process-memory.txt`, and the lines to print in `P18-nmt-excerpt.txt`. Raw `nmt.txt`, `smaps.txt`, `status.txt` in `out/P18/`.
- Taken 35 s after the load started, at 1,000 requests/s.

| MB | reserved | committed |
|---|---|---|
| Java heap | 512.0 | 512.0 |
| Class (class space) | 1,024.2 | 0.7 |
| Metaspace | 64.0 | 4.7 |
| Thread (54 threads) | 107.8 | 5.2 |
| Code | 248.0 | 12.9 |
| GC | 47.1 | 47.1 |
| Shared class space | 16.0 | 13.7 |
| Symbol | 1.7 | 1.7 |
| **NMT total** | **2,024.3** | **601.5** |

RSS **721 MB**, `memory.current` **707 MB** (peak 709), 2,006 classes.

- Three numbers, three questions: 2,024 MB of addresses, 601.5 MB the JVM has committed, 721 MB in RAM. More than half of "reserved" is the class space: 1 GB reserved, 0.5 MB committed.
- **RSS is larger than NMT's committed total** by 120 MB. A reader expects reserved > committed > resident, which is not a rule across tools: NMT does not see all of the process. In `smaps`, 55 glibc malloc arenas hold 111 MB resident; NMT knows about only 15 MB of malloc in all. Another 23 MB of RSS is file-backed (`RssFile`: libraries, jars, the class archive).
- Why the arenas are that big: builder S traced it to many threads times huge pages set to `always` in this Docker VM (runs-S.md, S08). On another host the gap can be much smaller. Don't present 120 MB as normal JVM overhead.
- On macOS (P01) it was the other way round: RSS 556 MB, NMT committed 615 MB.
- The heap is resident almost completely (510 of 512 MB) without `AlwaysPreTouch`, because G1 had already used the regions by then.
- `memory.current` is below RSS. My guess, not checked: the file pages of the image are charged to another cgroup (`memory.stat` shows `file` 0 MB).
- An earlier run with 4 CPUs gave the same picture: NMT 604.6 (GC 51.1), RSS 723. The GC line depends on the CPU count.
- For the table with both editions use S01-plain and S01-spring, not P18 beside S01-spring: S01 switches the archive job off. NMT differs by 2–5 MB between P18 and S01-plain. If the chapter should not carry two almost equal tables, print only the excerpt from P18 (reserved against committed) and S01 for the comparison.
- The table printed by `container-memory.sh` leaves out categories with less than 1 MB committed, so it has no "Class" line. The 1 GB is only in `P18-nmt-excerpt.txt`.

## P19 Direct memory limit — confirmed

- Code: `example/labs/src/main/java/waybill/ch07/DirectLimit.java`. Up to 20,000 buffers of 40,000 bytes (800 MB in total) under a 64 MB limit.
- Flags: `-Xmx256m -XX:+UseG1GC -XX:MaxDirectMemorySize=64m -XX:+ExitOnOutOfMemoryError -Xlog:gc`

| Run | Program | Result | Capture |
|---|---|---|---|
| a | drops each buffer | all 20,000 painted, **11** × `Pause Full (System.gc())`, 1.4–1.8 ms each, heap 1–2 MB | `P19a-direct-dropped.txt` |
| b | same + `-XX:+DisableExplicitGC` | OOM after **1,677** buffers, no GC at all | `P19b-direct-dropped-disable-explicit-gc.txt` |
| c | keeps them in soft references | one full GC, then OOM after 1,677; **all 1,677 still cached** | `P19c-direct-soft-cache.txt` |

- Message in b and c: `java.lang.OutOfMemoryError: Cannot reserve 40000 bytes of direct buffer memory (allocated: 67080000, limit: 67108864)`. 1,677 × 40,000 = 67,080,000.
- `ExitOnOutOfMemoryError` was on and did nothing: the program caught the error, printed `still running`, and exited 0. This is true of b as well as c.
- Easy to get wrong: the program catches the error. In a server an uncaught one would end only its thread or request. The point is that the flag did not end the JVM.
- The full GCs are short because the heap is nearly empty. In Waybill the same cause would mean a full GC of the whole index; do not reuse "1.5 ms".
- The heap never comes under pressure (1 MB of 256 MB). That is why, with explicit GC off, no collection ever runs and nothing frees the buffers.

## P20 a, b Coordinated omission — confirmed

- Code: `example/labs/src/main/java/waybill/ch08/PausedServer.java`. It starts Waybill 1.0 (`-Xmx512m`, otherwise default flags) and a load generator, then stops the server with `SIGSTOP` for 200 ms every 5 s during the 30 s measured. Six pauses.
- Command: `java -cp 'labs/build/stage/*' waybill.ch08.PausedServer closed 200` (or `open`; `0` = control without pauses)
- Both generators use 10 connections. Closed loop: 10 ms think time, about 776 requests/s. Open loop: 800 requests/s.

| ms, all requests | count | p50 | p99 | p99.9 | max | Capture |
|---|---|---|---|---|---|---|
| closed, no pauses | 23,720 | 0.52 | 4.05 | 8.00 | 12.81 | `P20a-closed-loop-no-pause.txt` |
| closed, pauses | 23,270 | 0.47 | **4.23** | 213.63 | 220.93 | `P20a-closed-loop.txt` |
| open, no pauses | 24,000 | 0.32 | 2.52 | 5.37 | 9.11 | `P20b-open-loop-no-pause.txt` |
| open, pauses | 24,000 | 0.31 | **165.12** | 208.13 | 218.75 | `P20b-open-loop.txt` |

- Repeats: `P20a-closed-loop-run2.txt` p99 7.20, p99.9 213.76; `P20b-open-loop-run2.txt` p99 166.02, p99.9 208.26. The closed p99 moves between 4 and 7 ms, also without pauses (4.05); the direction is never in doubt.
- Arithmetic a reader can check: 200 ms out of 5 s is 4 % of the time, so 4 % of scheduled requests fall into a pause and wait 200 ms or less, evenly spread; the slowest 1 % of all are those that waited more than about 150 ms. The closed loop has at most 10 requests in flight per pause: 60 slow samples of 23,270 = 0.26 %, less than 1 %, so p99 cannot see them.
- Easy to get wrong: the closed loop is not blind everywhere. Its p99.9 and max do show the pause. Say "p99", not "the closed loop hides the pause".
- The first trial of this program had 1,600 "no answer" in both runs because the server's `runFor` ended before the load did. Fixed; the captures all say `no answer: 0`.

## P20 c Benchmark traps — confirmed for one calculation, weaker for the other

- Code: `example/bench/src/main/java/waybill/bench/BenchmarkTraps.java` (it also holds d). `kilometers` = distance between two hubs, no loop. `checkDigit` = check digit of a tracking number, a loop over 12 digits.
- Command: `java -cp 'bench/build/stage/*' org.openjdk.jmh.Main 'BenchmarkTraps.(empty|distance.*|digit.*)' -f 1 -wi 3 -i 5 -w 300ms -r 300ms`. Captures `P20c-benchmark-traps.txt`, `-run2`, `-unrolled`.

| ns/op | run 1 | run 2 | `-XX:LoopUnrollLimit=1000` |
|---|---|---|---|
| `empty` | 0.313 | 0.320 | – |
| `distanceDropped` | 0.339 ± 0.209 | 0.316 | – |
| `distanceReturned` | 3.91 | 3.98 | – |
| `digitDropped` | **2.88** | **2.91** | 0.314 |
| `digitReturned` | 15.05 | 15.02 | 13.10 |
| `digitConstant` (argument is a `static final`) | 13.62 | 13.59 | 0.313 |

- `distanceDropped` costs as much as an empty method: C2 removed the calculation. Compare with `empty`, not with zero.
- **Changes the plan:** a dropped result is not always "almost 0". `digitDropped` shows a plausible 2.9 ns, a fifth of the true cost, and nothing about it looks wrong. That is the better warning.
- **Constant folding did not happen by default** in `digitConstant` (13.6 against 15.0). With a higher unrolling limit both `digitDropped` and `digitConstant` fall to the empty method. So the reason is that C2 does not unroll this loop completely by default. That is a conclusion from the flag; we did not read the generated code. Don't write that JMH "always" folds constants; write that it can, and that one flag turned 13.6 ns into 0.3 ns.
- A loop-free variant tried in scratch only (no capture): constant arguments 0.31, returned 0.79 ± 0.51.
- The first capture of this run used `checkDigit` alone; I added `kilometers` after seeing that it was only partly removed. Both are reported.

## P20 d Five forks — confirmed, clearest in bytes

- Command: `java -cp 'bench/build/stage/*' org.openjdk.jmh.Main 'BenchmarkTraps.(digitReturned|page)' -f 5 -wi 3 -i 5 -w 300ms -r 300ms -prof gc -rf json -rff out/P20/forks.json`. Captures `P20d-five-forks.txt` and `-run2`. `page` renders one tracking page with one scan (`ConcatPageRenderer`).

| `page`, mean per fork | 1 | 2 | 3 | 4 | 5 | JMH's line |
|---|---|---|---|---|---|---|
| run 1, ns/op | 161.2 | 162.8 | 166.0 | **177.6** | 164.3 | 166.4 ± 5.0 |
| run 1, B/op | 1,600 | 1,600 | 1,600 | **1,648** | 1,600 | 1,609.6 ± 14.7 |
| run 2, ns/op | 169.7 | 171.6 | 170.5 | 160.6 | 161.7 | 166.8 ± 6.8 |
| run 2, B/op | 1,600 | 1,600 | 1,600 | 1,600 | 1,600 | 1,600.0 |

- Fork 4 of run 1 is another program: its fastest iteration (177.3 ns) is slower than the mean of every other fork in the run, and it allocates 48 bytes more per page in every iteration. Same class file, same machine, same flags; the JIT ended up with different code. More iterations in that fork would only have confirmed the wrong number; only another fork shows it.
- An earlier five-fork run (overwritten, same `page` method) had one such fork too: 1,648 B/op and 189 ns. So 2 of 15 forks.
- Why 48 bytes: not checked. My guess is a different inlining decision that lets one small object escape.
- `digitReturned`: forks 14.83–14.98 and 14.84–15.16. Here one fork would have done. Say "forks can differ", not "forks differ".
- "B/op is steadier than ns" holds: 1,600 exactly in 9 of 10 forks, while ns range from 160 to 178. But B/op is not a constant of the source code either.

## For other chapters and builders

- **P15 → ch. 11:** use `P15-rare-escape-no-way-back.txt`; the last two passes are the argument.
- **P19 → ch. 16:** the message and the 1,677 buffers match the plan. b and c print the same error for opposite reasons: in b nobody collected dead buffers, in c the full GC could not free live ones.
- **P18 → ch. 15:** 2-CPU box; see the note on arenas before using RSS in a budget.
- New files: `labs`: `ch06/RareEscape`, `ch06/TierWatch`, `ch06/FirstRequests` (also used by `spring-start.sh`), `ch07/DirectLimit`, `ch08/PausedServer`; `bench`: `EscapeEdges`, `BenchmarkTraps`. No shared file was changed.
- `PausedServer` starts the staged `service` and `load` jars with relative paths: run it from `example/`.
- The AOT cache in `out/P17/` is tied to the exact jars in `service/build/stage/`. After a rebuild that changes them, `AOTMode=on` refuses to start; train again.
