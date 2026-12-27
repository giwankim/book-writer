# Runs F: P42–P49 (chapters 14–16)

All captures 2026-12-27, JDK 25.0.5.1 unless noted. Service runs send 1,000 requests/s after 10 s of warm-up. The captures of `run-container.sh` carry the host in their header; the container is in the first line of the output.

**Shared file changed: `run-container.sh`** (header comment explains it)
- The server gets `-Dsun.net.httpserver.nodelay=true`. Without it the JDK's HTTP server on Linux holds the end of a streamed response back for 40 ms (Nagle + delayed ACK): p99 of manifests was 45–48 ms and p99.9 of everything 44–45 ms in all ten runs, whatever the collector; with it, in the 2-CPU box, 8–20 ms and 8–23 ms. (That Nagle and delayed ACK are the reason is inferred from the 40 ms and from the property curing it; we did not capture packets.) macOS does not show it. Tomcat is not affected by the property.
- New option `-e NAME=value` for an environment variable of the server.
- The `throttled` line counts the measured time; startup and warm-up are in parentheses.

New scripts: `ergonomics.sh` (P45), `killed-pod.sh` (P46 a), `container-cpu.sh`, `gc-threads.sh` (CPU of the collector's threads, concurrent work included), `pause-goal.sh` (P42).

## Proposed change to the C settings: `MALLOC_ARENA_MAX=2`

The C settings do not add up without it. 1.5 in the 512 MB box: NMT committed 339 MB, RSS 459 MB, `memory.current` 449 MB; 111 MB of it is 55 glibc malloc arenas (runs-S.md, S08, has the mechanism: many threads and huge pages `always`). That leaves 63 MB, exactly what the 64 MB of direct memory needs. In the 1.6 incident `memory.current` reached 482 MB without JFR and **510–511 of 512 MB with JFR on**, and in four of six such runs the JVM died while it wrote the recording at shutdown and the `.jfr` was unreadable (one of them checked: `exit 137, OOMKilled true`). With `MALLOC_ARENA_MAX=2` the same incident peaks at 396–418 MB and every recording is whole. It is an environment variable, not a JVM flag, so it belongs in the Dockerfile or the pod spec. P48 below runs with it; P46 b exists both ways.

## P45. What the JVM picks by itself — confirmed

`./capture.sh P45-ergonomics ./ergonomics.sh` → `P45-ergonomics.txt` (12 rows, print whole or the pairs below).

| Box | JDK 25 | JDK 27 |
|---|---|---|
| 2 CPU, 512 MB | **Serial**, max 128 MB, initial 8 MB | **G1**, max 128 MB, initial 8 MB, 2 GC threads |
| 2 CPU, 1700 MB | Serial, 426 / 28 | G1, 426 / 8 |
| 2 CPU, 1792 MB | G1, 448 / 28 | G1, 448 / 8 |
| 1 CPU, 2 GB | Serial, 512 / 32 | G1, 512 / 8, 1 GC thread |
| 2 CPU, 2 GB | G1, 512 / 32 | G1, 512 / 8 |
| 4 CPU, 4 GB | G1, 1024 / 64, 4 GC threads | G1, 1024 / 8 |

Easy to get wrong: the initial heap of 8 MB is not special to 27 in the smallest box; 25 also starts there with 512 MB. "0 parallel GC threads" just means Serial has none; it collects on the VM thread.

## P46. The pod budget — a changed, b confirmed

**a. The plan's version did not die.** 1.5 with `InitialRAMPercentage=80 MaxRAMPercentage=80`, G1, no pretouch survived the 40 s at 470 MB, peak 475 of 512 (`P46a-percentage-80.txt`): with a live set near 50 MB, G1 had not touched all of its 410 MB. Two variants died, each in its only official run and in one earlier trial, within the first second of load, so before the first memory sample:

| | What | Capture | Last GC line |
|---|---|---|---|
| a1 | 1.5, 80 %, `+AlwaysPreTouch` | `P46a-killed-1.5-pretouch.txt` | `Pause Young … 265M->41M(410M)` |
| a2 | **1.0**, 80 %, no pretouch | `P46a-killed-1.0.txt` | `Pause Young … 359M->167M(410M)` |

Both: `exit 137, OOMKilled true`, 0 lines with `OutOfMemoryError`, 0 dumps although `HeapDumpOnOutOfMemoryError` was on. The last GC says the heap was 10 % (a1) or 41 % (a2) full. Without load both start and run: the budget breaks when requests arrive.
Command: `./killed-pod.sh P46a-killed-1.0 1.0` (settings in the script). Print lines: `server died: …` and the three `$` blocks of the capture; take the `Pause Young` line from `out/P46a-killed-*/gc.log`.
Suggested order for the chapter: the surviving run first (37 MB from the limit, nothing in any log), then a2. Do not print the latency rows of a killed run: "no answer: 30,000" are refused connections.
**The malloc arenas tip it over.** With `MALLOC_ARENA_MAX=2` both variants live through the 40 s, 9 to 18 MB from the limit: peak 494 MB (1.0, `P46a-two-arenas-1.0.txt`) and 503 MB (1.5 + pretouch, `P46a-two-arenas-1.5.txt`), one run each. So write "80 % leaves no room for what the heap graph does not show", not "80 % always dies", and say that the killed runs used the default arenas.

**b. C settings, 1.5: survives.** `P46b-pod-budget.txt` (JVM default arenas) and `P46b-two-arenas.txt` (`MALLOC_ARENA_MAX=2`). MB:

| | limit we set | default | two arenas |
|---|---|---|---|
| heap | 256 | 256 | 256 |
| metaspace (committed) | 96 | 5.3 | 5.3 |
| code (NMT committed / cache used) | 64 | 11.9 / 6.5 | 11.8 / 6.4 |
| GC structures | – | 41.5 | 41.5 |
| threads (54) | – | 5.1 | 5.1 |
| shared class space | – | 13.7 | 13.7 |
| **NMT total committed** | | **339** | **339** |
| malloc arenas (RSS) | – | **55, 111 MB** | **2, 5 MB** |
| **RSS** | 512 | **459** | **347** |

NMT cannot show the difference: its total is the same to 0.1 MB. In the header of `P46b-two-arenas` the image is `waybill-arena2`, which is `eclipse-temurin:25-jdk` plus that variable.

## P47. Serial or G1 in the small box — keep G1

`./capture.sh P47-<gc>-<n>cpu[-4000rps][-run2] ./run-container.sh -r 1.5 -c <n> -q <rate> -m './container-cpu.sh 12' -- -XX:+Use…GC`. C settings, `--memory=512m`, two runs each (`x / y`).

2 CPUs:

| | G1 1,000/s | Serial 1,000/s | G1 4,000/s | Serial 4,000/s |
|---|---|---|---|---|
| page p99, ms | 2.7 / 7.6 | 3.7 / 2.1 | 9.9 / 3.5 | 6.0 / 3.2 |
| page p99.9, ms | 9.2 / 22.8 | 14.7 / 7.8 | 62 / 13 | 14 / 17 |
| pauses | 9 / 9 | 19 / 19 | 34 / 34 | 77 / 77 |
| pause time in 30 s, ms | 59 / 74 | 44 / 48 | 95 / 115 | 119 / 104 |
| longest, ms | 8.6 / 11.4 | 4.8 / 5.3 | 7.1 / 14.0 | 5.4 / 1.9 |
| `memory.current`, MB | 441 / 446 | 416 / 418 | 436 / 437 | 413 / 416 |
| cores used | 0.13–0.17 | 0.15 | 0.44–0.47 | 0.45–0.48 |
| throttled while measured | 0 | 0 | 0 | 0 |

- No full GC in any run. The latencies of the two overlap; no order can be claimed. Serial pauses twice as often and shorter, and saves about 22 MB.
- Serial's old generation grew by about 20 KB per young GC. The long-run risk (one full GC on one thread when it is full) is an inference; no run lasted long enough.
- **Why G1 stays:** no difference a user would see, JDK 27 makes it the default for this box, and it brings no surprise later when the live set grows. The price is about 22 MB and it should be named.

1 CPU: the collector is not the story, warm-up is.
- Startup and warm-up were throttled in 94–162 periods of 100 ms, with either collector.
- At 4,000/s both entered the measurement with a backlog of seconds: page p99 9.9 / 10.1 s with G1, 6.4 / 5.2 s with Serial. One Serial run at 1,000/s also carried a backlog in (p99 4.7 s); its repeat did not (2.8 ms). Do not quote a 1-CPU percentile as a property of a collector.
- Stable at 1,000/s: pause time in 30 s 110 / 111 ms with G1, 60 / 65 ms with Serial.
- **Throttling stretches pauses**, whoever collects: at 4,000/s pauses that normally take 2–7 ms reached 89 and 88 ms with G1 and 84 ms with Serial (second run) in the measured time.
- So for a 1-CPU pod Serial is a fair choice, and more CPU at startup helps more than either.
- `nr_throttled` counts periods of 100 ms; `throttled_usec` adds up over threads, so "93 s" in a 40 s run is right.

## P42. The pause goal — confirmed, but not with the service

**1.4 cannot show it.** `P42-goal-{200,20,5}ms.txt` + `-run2`: pauses are about 2 ms whatever the goal, because few objects survive and humongous allocations start most collections.

| 1.4, S settings | 200 | 20 | 5 |
|---|---|---|---|
| pauses in 30 s | 5 / 5 | 7 / 7 | 14 / 15 |
| in total, ms | 8 / 7 | 11 / 10 | 20 / 28 |
| longest, ms | 2.0 / 1.8 | 2.0 / 2.1 | 5.0 / 6.0 |

A goal of 5 ms made G1 cautious: three times the collections, and longer ones. Printable as a warning; the latencies are noise.

**`waybill.ch05.BusyIndex` (P11's program: 500 MB/s, 20 s) with a 2 GB heap shows it.** `./capture.sh P42-busy-index-2g-run3 ./pause-goal.sh 2g 20 200 5`; more rounds `P42-busy-index-2g.txt`, `-run2`.

| `-Xmx2g`, goal (three rounds) | 200 (default) | 20 | 5 |
|---|---|---|---|
| pauses in about 20 s | 11 / 11 / 11 | 29 / 26 / 30 | 95 / 96 / 90 |
| longest, ms | 42 / 46 / 78 | 26 / 41 / 25 | 13 / 16 / 11 |
| pause time in total, ms | 278 / 284 / 330 | 353 / 343 / 372 | 512 / 505 / 452 |
| CPU in pauses, s | 2.2 / 2.1 / 2.1 | 2.4 / 2.3 / 2.5 | 3.3 / 3.5 / 3.1 |

(The third round is the tidiest to print. "slowest batch" is noisy: 45–83, 33–51, 16–56 ms.)

Shorter, eight to nine times as often, about 50 % more GC CPU, and the 5 ms goal is missed by the longest pause two to three times over; the average is 5.0–5.4 ms. The 20 ms goal is missed by the longest pause as well. This is the plan's claim.

**In 512 MB the same program contradicts it** (`P42-busy-index.txt`, `-run2`): with 200 and 20 the longest pauses are the same (19 / 19 and 20 / 25 ms) and there are 22–24 collections with `Evacuation Failure: Allocation`; with 5 there are none, the longest is 10.5 / 10.6 ms and the CPU is *lower* (3.3 / 2.9 against 3.9–4.2 s). With a live set above 200 MB in 512 MB the shortage of room decides, not the goal; the smaller young generation happened to leave room for survivors (our reading of the log, not measured separately). Good for one sentence: first give the heap room, then discuss goals.

## P43. Humongous manifests — confirmed, with a surprise

a = `P42-goal-200ms.txt` (same run as 1.4 with S settings), b = `P43-region-8m.txt`, c = `P43-streaming.txt` (1.5); `-run2` each.

| | a: 1.4 | b: 1.4 + `G1HeapRegionSize=8m` | c: 1.5 |
|---|---|---|---|
| cause | `Pause Young (Concurrent Start) (G1 Humongous Allocation)` | `Pause Young (Normal) (G1 Evacuation Pause)` | same as b |
| humongous regions at a GC | 190→13 (1 MB each) | 1→1 (8 MB) | 13→13 |
| regions in the heap | 512 | 64 (eden 35) | 512 (eden 286) |
| allocation rate | 75 / 76 MB/s | 68 / 68 | **44 / 44** |
| pauses in 30 s | 5, 7–8 ms in total | 7, 26–33 ms | 5, 16–19 ms |
| longest | 1.8–2.0 ms | 4.7–5.6 ms | 4.4–4.9 ms |
| RSS | 583–591 MB | 440–479 MB | 466–470 MB |

- **The humongous pauses were not expensive here.** They were the cheapest of the three: G1 threw 177 dead regions away without copying them (`190->13`), and the concurrent cycle was cancelled at once (`Concurrent Undo Cycle 0.150ms`). What 1.5 buys is 41 % less allocation and about 120 MB less RSS, not shorter pauses. The plan's "플래그로 가린 것과 코드로 없앤 것" holds for the cause and the bytes: b hides the cause and still allocates 68 MB/s.
- The 13 regions that stay are long-lived arrays, not manifests. That they are the arrays of `CompactIndex`'s hash table is a guess from their size.
- Print: from `out/P42-goal-200ms/gc.log` the GC(22) lines `Eden regions`, `Humongous regions: 190->13`, `Pause Young (Concurrent Start) (G1 Humongous Allocation) 487M->52M(512M) 1.962ms`; from `out/P43-region-8m` GC(18); from `out/P43-streaming` GC(14).

## P44. Four collectors, two heaps, release 1.5 — filled in; latency cannot choose

`./capture.sh P44-<GC>-<heap>m[-run2] ./run-service.sh -r 1.5 -d 25 -m './gc-threads.sh 10' -- -XX:+Use<GC>GC -Xms<heap>m -Xmx<heap>m`. macOS, S settings otherwise, `x / y` = two runs.

| | page p99 | p99.9 (all) | pauses | in total | GC threads' CPU | RSS |
|---|---|---|---|---|---|---|
| Serial 256 | 8.6 / 3.4 | 59 / 9 | 16 | 38–40 ms | 1.2–1.5 ms/s | **263** |
| Parallel 256 | 6.1 / 1.1 | 29 / 9 | 14 | 12–22 ms | 1.9–2.0 ms/s | **265–272** |
| G1 256 | 1.1 / 1.5 | 15 / 5 | 8 | 19–22 ms | 4.9–5.6 ms/s | **327** |
| ZGC 256 | 2.5 / 1.6 | 8 / 6 | 38–44 | 0.3 ms | **15–18 ms/s** | 329–364 |
| Serial 512 | 3.3 / 4.1 | 8 / 70 | 8 | 27–36 ms | 1.3–1.6 ms/s | 307–325 |
| Parallel 512 | 1.4 / 9.7 | 19 / 32 | 8–9 | 5–16 ms | 1.3–1.4 ms/s | 334–354 |
| G1 512 | 1.6 / 4.3 | 5 / 45 | 4 | 12 ms | 2.5–3.4 ms/s | 449–477 |
| ZGC 512 | 2.9 / 4.3 | 6 / 24 | 18–23 | 0.2 ms | 8–19 ms/s | **586** |

- **The latency columns are noise.** Runs of the same configuration differ by up to nine times at p99.9, and p99.9 lies far above the longest pause (at most 14.2 ms). At 45 MB/s with a live set near 55 MB no collector works hard enough to show. That is the result: for this service, choose by memory and CPU.
- Stable: RSS (it follows the heap a collector gets to touch) and the CPU of the GC threads. ZGC used 3 to 10 times G1's or Serial's, still under 2 % of one core. Process CPU was 0.12–0.17 cores throughout.
- `CPU in pauses` in the captures is 0.00 for ZGC because its work is concurrent: compare the `CPU of GC threads` line.
- No full GC, no allocation stall anywhere.

## P48. The incident of 1.6 — confirmed, at 30 labels/s

`./capture.sh P48a-incident-1.6 ./run-container.sh -r 1.6 -e MALLOC_ARENA_MAX=2 -l 30 -d 60 -- -XX:StartFlightRecording:filename=…` ; b adds `-XX:+DisableExplicitGC`, c is `-r 1.7`. C settings, 70 s of load, 1,000 requests/s plus 30 labels/s, every label a different parcel. Two runs each, `x / y`.

| | a: 1.6 | b: 1.6 + `DisableExplicitGC` | c: 1.7 |
|---|---|---|---|
| 5xx | **423 / 423** | **423 / 423** | 0 / 0 |
| `Pause Full (System.gc())` | **423 / 423** | 0 | 0 |
| pause time in 60 s | 6.9 / 7.4 s | 0.12 / 0.10 s | 0.07 / 0.06 s |
| page p50, ms | 0.32 / 0.26 | 0.29 / 0.28 | 0.31 / 0.27 |
| page p99, ms | 32 / 49 | 4.8 / 7.8 | 8.8 / 8.6 |
| page p99.9, ms | 95 / 114 | 18 / 27 | 35 / 44 |
| all p99.9, ms | **583 / 585** | **514 / 515** | 35 / 44 |
| label p99, ms | 651 / 691 | 517 / 523 | 9 / 8 |
| heap after GC | 50 MB | 64 MB | 90 / 93 MB |
| `memory.current` peak | 406 / 418 MB | 405 / 402 MB | 359 / 366 MB |

What to say
- 2,100 labels were asked for, **1,677** fit in 64 MB (67,080,000 of 67,108,864 bytes), the other 423 failed. Everything is fine for 56 s; the last 14 s ruin the percentiles while p50 does not move. The server stays up (`ExitOnOutOfMemoryError` does not act).
- One failed label = one full GC, exactly (423 `jdk.SystemGC` events, 423 full pauses, 423 errors). Each failed request takes 0.5 s and more: `Bits.reserveMemory` retries with growing sleeps before it gives up. The source of 25.0.5.1 has nine sleeps from 1 to 256 ms, 511 ms together; b's label p99 of 517–523 ms fits.
- **b is a more tempting fix than the plan thought:** the log is clean *and* tracking pages get better (p99.9 from about 100 to about 20 ms), because those pauses were real. The errors and the overall p99.9 do not move at all.
- First full GC: `[58.167s] GC(34) Pause Full (System.gc()) 154M->50M(256M) 38.120ms`. 154 of 256 MB before and 50 after rejects "the heap is too small".
- Stack: `jfr print --events jdk.SystemGC --stack-depth 20 out/P48a-incident-1.6/recording.jfr` → `Runtime.gc` ← `System.gc` ← `Bits.reserveMemory` ← `DirectByteBuffer.<init>` ← `ByteBuffer.allocateDirect` ← `SoftDirectLabelCache.label` line 19. All events of the run have that frame.
- **A second witness the plan does not have:** `jfr print --events jdk.DirectBufferStatistics` shows `maxCapacity = 64.0 MB, count = 1677, memoryUsed = 64.0 MB`. It is in the default JFR settings and is also there in b, where no `SystemGC` event exists.
- 1.7 keeps labels in heap buffers up to 16 MB, hence the higher heap after GC.
- Histogram, 7 s after the first failure (`P48d-histogram-1.6.txt`, live objects): 1,736 `DirectByteBuffer`, 111 KB, rank 12; 1,677 `DirectByteBuffer$Deallocator`; whole heap 48 MB. So 64 MB of memory shows up as about 0.1 MB in the heap: the line to read is the count. (The histogram adds one full GC of its own, cause `Heap Inspection Initiated GC`.)
- The full GCs cannot help while the soft references count as recently used: 1,000 ms per free MB, with about 200 MB free some 200 s. Calculated; no run lasted that long. A longer incident may therefore come in waves.

At the plan's faster rate the picture is different (kept in `out/P48-100rps/`, not in captures): 100 labels/s hold all 32 request threads in retries, the whole service stops (page p50 **50 s**, 2,323 errors, 2,266 full GCs). 40/s sits on the edge: one run like the table, one with p99 19 s. `P48a-30rps-1.6{,-run2,-run3}.txt` are case a **without** `MALLOC_ARENA_MAX=2`: `memory.current` 509–512 MB, and the first ends with `exit 137, OOMKilled true` while the JVM writes its recording.

## P49. The scoreboard, 1.0 to 1.7 — confirmed for the work, small for the latency

`./capture.sh P49-scoreboard-1.0 ./run-service.sh -n P49-scoreboard-1.0 -r 1.0 -q 1000 -w 10 -d 30`, S settings, macOS. Three rounds of all six releases in different orders, on a quiet machine: `P49-scoreboard-<r>{,-run2,-run3}.txt`. Median of three (allocation, heap and pause counts differ by at most 1–3 between rounds).

| | 1.0 | 1.1 | 1.2 | 1.3 | 1.5 | 1.7 |
|---|---|---|---|---|---|---|
| page p50, ms | 0.35 | 0.36 | 0.28 | 0.27 | 0.28 | 0.28 |
| page p99, ms | 0.71 | 0.66 | 0.48 | 0.53 | 0.44 | 0.40 |
| page p99.9, ms | 3.0 | 2.8 | 1.1 | 1.6 | 1.1 | 1.8 |
| all p99.9, ms | 5.3 | 5.2 | 5.5 | 5.6 | 4.8 | 4.8 |
| allocation rate, MB/s | **126** | 122 | **75** | 75 | **44** | 44 |
| heap after GC, MB | **199** | **57** | 59 | 54 | 52 | 53 |
| pauses in 30 s | 26 | 9 | 5 | 5 | 5 | 5 |
| pause time, ms | **68** | 37 | 13 | 11 | 18 | 17 |
| longest pause, ms | 3.7 | 5.0 | 3.2 | 2.5 | 4.6 | 4.7 |
| CPU, cores | **0.25** | 0.25 | 0.17 | 0.18 | 0.17 | 0.17 |
| RSS, MB | 615 | 568 | 607 | 594 | **484** | 492 |

- What the code gave: live heap down 73 %, allocation down 65 %, pause time down 75 %, CPU down about 30 %. All rounds agree.
- What it did not give: the overall p99.9 did not move, and the page p50 went from 0.35 to 0.28 ms. This service was never slow at 1,000 requests/s. The order of page p99.9 among 1.2–1.7 is noise (0.5–2.7 ms).
- 1.3 and 1.7 cannot show their worth here: a 40 s run without labels is too short for the leaks and never touches the label cache. Their evidence is P36 and P48. The pause time goes *up* a little from 1.3 to 1.5 (11 → 18 ms), see P43.
- RSS stays near 500–600 MB because `-Xms512m` keeps the heap: the code's saving becomes money only when the heap is made smaller (next table).
- **P01 and P49 do not match in the tail.** P01 (`P01-scoreboard-1.0.txt`, taken while builds were running) has p99.9 28 ms and max 52 ms; the three quiet runs of the same command have 5.2–12 ms. Chapter 1 and Chapter 16 must quote the same kind of run: take `P49-scoreboard-1.0-run3.txt` for the first scoreboard, or repeat P01. Its allocation, heap, pauses, CPU agree.

**The same releases in the pod of Chapter 15** (not in the plan; two runs each): C settings with `MALLOC_ARENA_MAX=2`, `P49-pod-1.0{,-run2}.txt`, `P49-pod-1.7{,-run2}.txt`.

| 512 MB, 2 CPUs, `-Xmx256m` | 1.0 | 1.7 (three runs) |
|---|---|---|
| cores used | **0.63 / 0.34** | 0.21 / 0.29 / 0.21 |
| pauses in 30 s | **217 / 120** | 9 / 9 / 9 |
| concurrent cycles (`Pause Remark`) | 60 / 24 | 0 |
| collections with `Evacuation Failure` | 20 / 28 | 0 |
| pause time, ms | 274 / 228 | 86 / 81 / 85 |
| heap after GC | 173 / 194 of 256 MB | 52 MB |
| page p99, ms | 1.1 / 1.7 | 0.8 / **1326** / 3.7 |

1.0 survives in the small box, on its last regions: G1 runs one cycle after another and has evacuation failures. 1.7 has four fifths of the heap free. **The latency does not show the difference.** The 1.3 s in the second 1.7 run came from a burst of CPU throttling in the measured time (19 periods, 3.1 s), not from GC (longest pause 11 ms); we did not find what used the quota. Use the counts and the heap from these runs, not the percentiles. 1.0 also leaks (P36), so a longer run should end worse; not measured.


## Housekeeping
- Superseded runs are in the git-ignored `out/`: `P47-without-nodelay`, `P42-release-1.5` (goals 200/5/2 on 1.5: no trend), `P48-100rps`.
- `P48a-30rps-1.6-run3` and `P48a-30rps-1.6` have unreadable or empty recordings: that is the finding above.
- `memory.current` can include page cache; in P46 b it did not (`cgroup file 0 MB`).
