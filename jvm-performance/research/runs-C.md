# Runs C: P21-P27 (chapter 9)

All on 2026-12-27. **M** = macOS 27.3 arm64, Apple M2 Pro, OpenJDK 25.0.5.1+5. **L** = `eclipse-temurin:25-jdk` (Temurin 25.0.5.1+2) in Docker on the same laptop, 10 processors, no limits. async-profiler 4.6. Code in `example/labs/src/main/java/waybill/ch09/`, captures in `example/captures/`, raw data in `example/out/P2x/`. Figure in `images/`.

Helper scripts (new, not meant for print): `cpu-twice.sh` + `profile-twice.sh` (P21), `jfr-lab.sh` (P22, P23), `profile-lab.sh` + `own-frames.sh` (P23-P25), `observer-toggle.sh`, `observer-cost.sh`, `observer-fresh.sh` (P27). Scripts that use async-profiler expect `ASPROF=<path to asprof>`.

| Run | Verdict on the plan's claim |
|---|---|
| P21 | Confirmed on M for the methods, but **the shares differ far more than "order and ratio"**: 70% vs 44% on M, 75% vs 13% on L. Reason: the two count different things |
| P22 | Confirmed, strongly |
| P23 | Confirmed |
| P24 | Confirmed |
| P25 | Confirmed |
| P26 | Works; two traps for the reader (start-up is in the recording; heavy, rare samples) |
| P27 | **Changed.** Switching JFR on in a running JVM: median cost 0.5%, inside the noise. Starting the JVM with JFR made this program about 30% *faster*, even with every event off. NMT: direction not decidable |

---

## P21. The same load, two profilers

Commands (22 s of both profilers at once, in one run of release 1.0, S settings, 1,000 requests/s):

```
ASPROF=... ./capture.sh P21-cpu-twice-mac ./cpu-twice.sh P21-mac
# L, inside the container:
./capture.sh P21-cpu-twice-linux ./cpu-twice.sh P21-linux 'jdk.CPUTimeSample#enabled=true'
```

What a reader would type: `jcmd <pid> JFR.start settings=profile duration=22s filename=cpu.jfr` and `asprof -e cpu -d 22 -o collapsed -f cpu.collapsed <pid>`. `CpuTwice` only puts the two files in one table; it need not be printed.

Captures: `P21-cpu-twice-mac.txt`, `P21-cpu-twice-linux.txt`. A first run of each is in `out/P21-mac-1`, `out/P21-linux-1` (no capture).

Share of all samples whose first `waybill` frame is `ListEtaEstimator.estimate`:

| | JFR `ExecutionSample` | JFR `CPUTimeSample` | asprof `cpu` |
|---|---|---|---|
| M, capture | 69.6% of 313 | not available on macOS | 44.2% of 719 |
| M, first run | 79.6% of 284 | | 29.0% of 668 |
| L, capture | 75.2% of 246 | 19.6% of 276 | 13.0% of 463 |
| L, first run | 72.3% of 235 | 24.1% of 436 | 16.4% of 651 |

- **They agree on** the sorting: `ComparableTimSort.binarySort`, `mergeHi`, `mergeLo` and `Integer.compare` are near the top in both on M. In both tools and on both runs on M, `ListEtaEstimator.estimate` is the largest `waybill` frame.
- **They disagree on how much it matters.** `jfr view hot-methods` counts only `ExecutionSample`, taken from threads that are running Java code. GC threads, JIT threads, the kernel and native methods are not in its 100%. async-profiler counts CPU use of the whole process: on M 46.9% of the samples have no `waybill` frame at all (JVM threads 20.6%, the HTTP dispatcher 18.4%, which is mostly `kevent`).
- So "70% in `hot-methods`" means "70% of the samples that were in Java code", not "70% of the CPU". Safe sentence for the book.
- **Check against a change** (another builder's captures `P35-service-1.1*`, `P35-service-1.2*`, 30 s each): CPU 6.3 and 6.8 s in 1.1, 4.4 and 5.3 s in 1.2, about a quarter less. 1.2 replaces the ETA estimator *and* the renderer, and the new estimator still sorts, so this is a sanity check, not a measurement of the ETA share. It does rule out reading JFR's 70-80% as a share of the process CPU that a fix could return.
- On L the ranking itself changes: in the first run, asprof and the CPU-time sampler both put `Routes.lambda$guard$0` (closing the exchange, i.e. socket writes) above the ETA. In the capture the manifest path is above it in asprof.

Lines worth printing (M capture, second table, first four rows + samples row).

Easy to get wrong:
- **On macOS, asprof `cpu` is `itimer`.** Its documentation (docs/CpuSamplingEngines.md, v4.6) says the signals "are often biased towards system calls" there. The two M runs gave 29% and 44% for the same method. Quote ranges, not a decimal.
- On L, `-e cpu` falls back to `ctimer` when perf_events is blocked, as Docker usually does; the engine in use was not recorded, but the stacks hold no kernel frames, which points to `ctimer`. Then asprof and `CPUTimeSample` both rest on per-thread CPU timers, so their agreement is not two independent witnesses.
- `CPUTimeSample` is experimental and Linux only (JEP 509). In the first L run `cpu-time-statistics` reported 39 lost samples and 377 "biased" ones out of 436.
- Both profilers ran at the same time, so each sees the other's (small) work. Samples per run are few (250-700): a method with 5 samples is noise.
- The `RSS 1 MB` line in the M capture is an artifact of `run-service.sh` sampling `ps` while the process exits. Ignore it.

## P22. DebugNonSafepoints off and on

```
./capture.sh P22-debug-off ./jfr-lab.sh waybill.ch09.InlinedHotSpot out/P22/off.jfr hot-methods \
    -XX:+UnlockDiagnosticVMOptions -XX:-DebugNonSafepoints
./capture.sh P22-debug-on  ...  -XX:+DebugNonSafepoints
```

Code `InlinedHotSpot.java`: `invoice` loops over 200,000 parcels and calls `postage` and `checkDigit`; both are small and get inlined. Captures `P22-debug-off.txt`, `P22-debug-on.txt`. Two runs of each, same picture.

| `hot-methods` | off | on |
|---|---|---|
| `invoice` | **99.85%** (1,305 samples) | 9.86% (128) |
| `checkDigit` | not listed | **89.52%** (1,162) |
| `postage` | not listed | 0.39% (5) |

First run: off 99.85% `invoice`, on 90.44% `checkDigit`. By line, off: 1,288 of 1,291 samples on line 22, the `for` line of `invoice`; on: lines 8, 9, 10 inside `checkDigit`.

**Confirms the claim.** Without the flag the profile blames the caller, and the wrong line in it. The invoices done in 15 s were 4,702 / 4,624 (off) and 4,672 / 4,425 (on): no useful statement about the cost of the flag.

Mechanism, checked only this far: the flag makes the compiler record debug information at places other than safepoints; without it a sample is mapped to a nearby recorded place. That this place is here the loop's safepoint poll is a **guess** that fits line 22.

Easy to get wrong: this is a program built to show the effect (one hot method in one loop). Don't write "without the flag JFR is 90% wrong". The flag must be set at JVM start for code compiled before the profiler attaches.

## P23. Allocation: bytes or count?

```
./capture.sh P23-alloc-jfr ./jfr-lab.sh waybill.ch09.AllocRanking out/P23/alloc.jfr allocation-by-class
ASPROF=... ./capture.sh P23-alloc-asprof ./profile-lab.sh waybill.ch09.AllocRanking -e alloc -d 12 -o flat=5
```

Code `AllocRanking.java`: each round makes 1,000 `Tick` records (24 B), 20 `int[1000]` (4,016 B), one `byte[200000]` (200,016 B). Separate runs, because async-profiler's sampling could disturb what JFR sees (not tested). Two runs of JFR, three of asprof, stable.

| | objects | bytes | JFR `allocation-by-class` | asprof `alloc` |
|---|---|---|---|---|
| `Tick` | **97.9%** | 7.9% | 9.4% (first run 6.9%) | 8.9% |
| `int[]` | 2.0% | 26.4% | 35.5% (35.9%) | 29.7% |
| `byte[]` | 0.1% | **65.7%** | 55.1% (57.2%) | 61.5% |

**Confirms the claim**: the two rankings are exact opposites, and both tools follow bytes. They are not exact: both understate the big array, JFR by about 10 points. Why is not checked.

- The `samples` column of asprof is **not** a count of objects. `bytes` is simply samples x 524,288, the default interval. The number of JFR events isn't one either: 2,950 `byte[]`, 2,375 `int[]`, 582 `Tick`.
- Useful trick: bytes / object size gives the count. asprof: 29,522,076,683 B / 24 B = 1.23 billion `Tick`s in 12 s; the program made 2.08 billion in 20 s, i.e. 1.25 billion in 12 s. Works only if you know the size (chapter 2).
- The program allocates about 30 GB/s. That is a stress program, not a service; don't quote the rate as normal.
- Printing: the program's own table + the asprof `flat` table, or JFR's; not all three in full.

## P24. Wall clock versus CPU

```
./capture.sh P24-cpu  bash -c './profile-lab.sh waybill.ch09.WallVersusCpu -e cpu     -d 12 -o collapsed -f ... && ./own-frames.sh ...'
./capture.sh P24-wall bash -c './profile-lab.sh waybill.ch09.WallVersusCpu -e wall -t -d 12 -o collapsed -f ... && ./own-frames.sh ...'
```

Code `WallVersusCpu.java`: 8 handler threads; each request computes 200 ETAs, then `askCourier()` waits 80 ms (`Thread.sleep` stands in for the call; say so). A request takes 105-108 ms. Captures `P24-cpu.txt`, `P24-wall.txt`; two runs each.

| First `waybill` frame | cpu | wall, the 8 handler threads only |
|---|---|---|
| `ListEtaEstimator.estimate` | **98.9%** | 15.7% |
| `askCourier` | 0.2% (5 samples of 2,048) | **84.3%** |

First run: cpu 98.8 / 0.3, wall 14.4 / 85.6.

**Confirms the claim**, and the direction reverses completely.

**Biggest trap:** the unfiltered wall profile (this is what the capture prints) is 75.0% "(no waybill frame)": idle JVM threads. `askCourier` is 18.7%, `estimate` 3.5%, `main` 2.8%. Wall mode samples every thread, working or not, 242 samples each (12 s at 50 ms). The plan's "widest in wall" holds only for our own frames or when you look at the handler threads, which is what `-t` is for. The 84.3 / 15.7 split is computed from `out/P24/wall.collapsed`, lines starting with `[pool-`.

`84% of 108 ms` is about 91 ms, not 80: on this Mac the sleep ends late. Don't explain it, just don't write that it is 80 ms.

## P25. The x axis is not time

```
./capture.sh P25-timeline bash -c 'WAIT=1 ./profile-lab.sh waybill.ch09.TimelineFlame -n -e cpu -d 10 -o collapsed -f ... && ./own-frames.sh ...'
```

Code `TimelineFlame.java`: sorts for 4 s, parses for 4 s, sorts for 4 s. The profile covers seconds 1 to 11: 3 s sort, 4 s parse, 3 s sort, so 60% / 40%.

Result (`P25-timeline.txt`, 1,071 samples): under `sortTrips` 56.0%, under `parseScan` 35.9%, rest mostly JVM threads. In the graph the sort is **one** box, not two, and `parseScan` stands to the left of `sortTrips` because p comes before s, although sorting ran first.

**Confirms the claim.** The capture lists the first waybill frame, so parsing shows as `ScanMessage.parse` 35.2% plus a few small rows. `-n` matters: without it the two lambdas get generated names, and those decide the order.

### Figure for the chapter

`images/ch09-flame-graph.png` (2400 x 1364, light background, checked at 600 px) and `images/ch09-flame-graph.svg` (Helvetica/Arial, no external fonts). Source `images/ch09-flame-graph.collapsed` = the 719 samples of the P21 M capture; drawn by `images/flamegraph.py`:

```
python3 images/flamegraph.py images/ch09-flame-graph.collapsed images/ch09-flame-graph.svg
```

Say in the caption that it is redrawn: thread-pool and HTTP plumbing frames are left out, package names dropped, stacks cut after 14 rows, slivers under 0.4% not drawn. Widths are the real counts.

The same in text, inclusive shares, bottom to top:

```
all samples                              719  100.0%
  JVM threads (GC, JIT, ...)             148   20.6%
  ServerImpl$Dispatcher.run              132   18.4%
  Routes.trackingPage                    332   46.2%
    ListEtaEstimator.estimate            318   44.2%
      CollectionsKt.sorted               282   39.2%
        ComparableTimSort.sort           272   37.8%
```

Reading it: the wide orange tower on the right is the ETA; what is on top of it is sorting boxed `Integer`s. The two `kevent` towers are the HTTP dispatcher's system calls, inflated by macOS (see P21). Suggested alt text: "Flame graph of Waybill 1.0. The widest tower, 44 percent of the samples, is ListEtaEstimator.estimate, and nearly all of it is sorting."

## P26. Three `jfr view` screens

```
./capture.sh P26-service-with-jfr ./run-service.sh -n P26 -r 1.0 -q 1000 -w 10 -d 30 -- \
    -XX:StartFlightRecording=filename=out/P26/app.jfr,settings=default,maxsize=250m,maxage=1h
jfr view --width 78 gc-pauses out/P26/app.jfr      # then allocation-by-class, hot-methods
```

P01 itself had no recording, so this is P01's load with JFR `default` added. Captures `P26-service-with-jfr.txt`, `P26-jfr-views.txt`, and for print `P26-jfr-views-excerpt.txt`.

- `gc-pauses`: 58 pauses, 174 ms in total, median 1.69 ms, P99 and maximum 9.54 ms
- `allocation-by-class`: `Object[]` 25.6%, `byte[]` 25.2%, `Integer` 15.6%
- `hot-methods`: `ComparableTimSort.binarySort` 15.8%, `Integer.compare` 8.3%, 336 samples in total
- The file is 2.8 MB for 42 s.

**The screens work without a GUI and point at the ETA's sorting and boxing.** Traps:
- **The recording starts with the JVM**, so loading 200,000 parcels and the warm-up are in it. That is why it shows 58 pauses / 174 ms while the service report for the measured 30 s shows 35 / 73.1 ms. Don't put the two side by side without saying so.
- Small rows are unstable. `HashMap$Node[]` was 10.2% here and 0.8% in an identical earlier run; `HashMap$Node` 8.2% and 1.0%. The top three stayed at 24-27%, 25-27%, 16%. Quote the top three only.
- In the steady state (the P21 recording, `profile` settings, 22 s under load): `Object[]` 35.9%, `byte[]` 28.3%, `Integer` 24.5%.
- The default width cuts names; `--width` helps.
- CPU with JFR on: 8.0 s (7.7 s in an earlier run at lower priority) against 6.9 s in the single P01 run. One against two runs, minutes apart: not a measurement of JFR's cost. p99.9 was 41.5 ms here and 4.8 ms in the earlier run, so the tail is noise too.

## P27. What observation costs

Work: 4 threads compute an ETA and render a page, as fast as they can (`ObserverCost.java`). All on L, 512 MB heap, G1.

**The planned design failed, and why is the interesting part.** Comparing fresh JVMs with and without `-XX:StartFlightRecording`, the one *with* JFR was faster, every time:

`observer-fresh.sh`, captures `P27-jfr-fresh-jvm-run1.txt`, `-run2.txt` (order changed between runs, two 4 s readings each):

| JVM started with | run 1, pages/s | run 2, pages/s |
|---|---|---|
| no JFR | 38,918 / 38,857 | 38,553 / 36,295 |
| JFR, settings `none` (every event off) | 49,235 / 49,713 | 49,247 / 49,932 |
| JFR, settings `default` | 45,991 / 49,574 | 48,792 / 47,134 |

About 30% faster with every event off. So the difference isn't observation; it is a side effect of starting the JVM differently. The compile logs differ in order and timing (`out/P27/diag-off-inline.txt`, `diag-jfr-inline.txt`), so JIT decisions are a plausible cause, but **the cause is not established**. Write "we don't know why". It is a live example of measurement bias (Mytkowicz 2010, chapter 8).

**Corrected design:** one JVM, already warm, JFR recordings switched on and off, 4 s a phase (`observer-toggle.sh`). Five runs, `P27-jfr-toggle-run1.txt` ... `run5.txt`, 15 phases per setting, each compared with the mean of the "off" phases around it:

| | median | middle half | extremes |
|---|---|---|---|
| JFR `default` | -0.5% | -4.2% ... 0.0% | -17.4% ... +5.4% |
| JFR `profile` | -0.5% | -1.3% ... 0.0% | -4.3% ... +3.0% |
| off against off (25) | 0.0% | -0.6% ... +0.7% | -11.7% ... +9.6% |

In the quietest run (run 3, the one to print) every phase lies between 38,130 and 38,700 pages/s; `default` costs 0.0 to 0.5%, `profile` 0.0 to 1.5%. Runs 1 and 2 are noisy (in run 1, off alone ranges from 31,776 to 38,628), and most of the extremes come from them.

Sentence the data supports: "In our workload, switching JFR on cost about half a percent, which is no more than the difference between two stretches without it." `profile` was not measurably dearer than `default`. This is compatible with Oracle's "less than 1%" but does not prove it.

**NMT** can only be set at start, so it had to be fresh JVMs in pairs (`observer-cost.sh`, `P27-nmt-pairs.txt`, 20 s each):

| pair | change, three pairs |
|---|---|
| nothing against nothing | +7.4%, +0.6%, -2.3% |
| nothing against NMT `summary` | +4.0%, +1.7%, +5.1% |
| nothing against NMT `detail` | -4.8%, +0.8%, +1.0% |

**We couldn't show a cost, and we couldn't show there is none**: identical JVMs differ by up to 7%. The plus signs do not mean NMT speeds anything up. We saw nothing near Oracle's "5% - 10%" slowdown, but this work rarely calls `malloc`, where NMT does its bookkeeping, so it is a mild test for NMT. Chapters 7 and 15 should say no more than that.

Easy to get wrong:
- Don't quote a JFR cost from the fresh-JVM runs, and don't write "JFR makes programs faster".
- Pages/s is one number for one CPU-bound loop. It says nothing about latency or about a service with many threads or deep stacks.
- The header of these captures describes the host; the `# note:` line names the container. In `run1`-`run5` that note was added by hand afterwards.
- The first pairs (13:01-13:38) ran with an earlier build of `ObserverCost` with the same work loop; within a pair both sides used the same build.
