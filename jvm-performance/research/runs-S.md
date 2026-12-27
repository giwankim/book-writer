# Runs S: S01–S09, the Spring Boot edition

Builder S, 2026-12-27. Code: `example/spring-app/` (Kotlin, Spring Boot 4.2.1). Captures: `example/captures/S*.txt`. Raw evidence: `example/out/S*/`.

## The edition itself

- `./build.sh spring-app` builds the boot jar and unpacks it to `spring-app/build/extracted/` (`spring-app.jar` + `lib/`, 51 jars). `./run-spring.sh` takes the options of `run-service.sh`; `./run-spring.sh container …` those of `run-container.sh`.
- `SpringEquivalenceTest` sends 5,000 requests of the usual mix, unknown and malformed ids, and (from 1.6) 20 labels to both editions, for all eight releases: same status, same `Link` header, same body. Passes 8/8.
- **Does less than the plain edition in one respect:** there is no archive job (the plan's contract has none). Whenever the two are put side by side the plain edition runs with `-Dwaybill.archiveEvery=0s`.
- Classes besides those in the plan's table: `ParcelService` (what `WaybillService` does), `WaybillProperties`, `BadRequests` (malformed id → 400).

## S08. Release 1.5 in the C settings, and the CS settings

**CS depends on whether the orchestrator accepts F's change of the C settings (`MALLOC_ARENA_MAX=2`, see runs-F.md). I recommend accepting it.** Only `--memory` differs from C either way; metaspace 96m, code cache 64m, heap 256m, direct 64m and G1 stay. The plan's provisional metaspace 160m and code cache 96m are not needed: neither cap was ever close.

| C is … | Spring 1.5 at 512m | CS |
|---|---|---|
| with `MALLOC_ARENA_MAX=2` (recommended) | lives, peak 457 MB. The 55 MB left do not cover the 64 MB of direct memory in the budget | **`--memory=640m`** (S09 runs with this) |
| without it (as in the plan) | dies, OOMKilled | `--memory=768m` |

| run | command | result |
|---|---|---|
| a | `./run-spring.sh container -r 1.5` (512m, no arena limit) | becomes ready, then **exit 137, OOMKilled true** (2 of 2 with the usual load) |
| a, timeline | `./spring-oom-timeline.sh` | 441 MB with 22 threads → **511 of 512 MB with 49 threads** once both Tomcats have started → sits there idle for 5 s → killed when the first load arrives (2 of 2) |
| b | `… -M 768m` | lives. RSS 611 MB, `memory.current` 593–598 MB at the end, peak 598 |
| c | `… -e MALLOC_ARENA_MAX=2` (512m) | lives. RSS 463–465 MB, `memory.current` peak 457 MB (3 runs: 446 in a 1 GB box, 457, 457) |
| d | `… -M 640m -e MALLOC_ARENA_MAX=2` = CS | lives. RSS 459 MB, peak 452 MB; 188 MB free, 124 MB once direct memory is full |

Captures: `S08a-spring-1.5-in-C`, `S08a-timeline`, `S08b-spring-1.5-in-CS` (the 768m variant), `S08c-spring-1.5-in-C-two-arenas`, `S08d-spring-1.5-in-640m-two-arenas`. In S08a's load report every line says "no answer: 30,000": those latencies are refused connections, do not print them.

**Which line overflows? None of NMT's.** NMT (S08b, MB committed): total **434**, heap 256, GC 42, metaspace 42.5 + class 7.3 (**49 of 96**), code 40 (code cache used **21 of 64**), thread 11.7, shared class space 14, symbol 10, NMT 4.4. The plain 1.5 in the same settings: NMT 339, RSS 459 (F's P46b). By NMT the edition fits 512 MB with 78 MB to spare. RSS is 611. The missing ~160 MB are glibc malloc arenas:

- 104 threads, 10 processors visible → **80 arenas** in `smaps` with **162 MB** resident, one 2 MB huge page each (`/sys/kernel/mm/transparent_hugepage/enabled` is `[always]` in this Docker VM).
- Two counter-checks (1 GB box, 20 s, scratch runs, not captured): `MALLOC_ARENA_MAX=2` → arenas 6 MB, RSS 455 MB. Huge pages off for this process only (`prctl(PR_SET_THP_DISABLE)`) → still 80 arenas but 15 MB, RSS 460 MB.
- So it is the product of the two: many threads **and** huge pages always on. A host with `madvise` would not see most of this. The plain edition has it as well, with fewer threads (S01: 55 arenas, 109 MB).
- 80 = 8 × 10 processors matches glibc's documented default limit on 64-bit; that glibc counts the machine's 10 processors and not the `--cpus=2` quota is inferred from the number, not checked in its source.

**Claim:** confirmed and sharper than planned. The budget did not carry over although every line that NMT names would have fitted. "Metaspace or the total?" → the total.

Easy to get wrong: (1) `docker exec … jcmd 1 …` starts a second JVM **inside the same cgroup**; in a 640 MB box my own diagnostic got the server OOMKilled. `container-memory.sh` runs jcmd from a second container that shares only the PID namespace. (2) An OOMKill leaves no Java error, no heap dump and no last line in the log. (3) `memory.current` at the limit does not kill at once: the server idled at 509–511 MB for five seconds. Probably page cache was being given back (not checked).

Lines to print: `S08a-timeline` (17 lines, trim the plateau); from `S08d` or `S08b` the NMT table and the block `classes … malloc arenas`.

## S01. The two editions of 1.0 side by side (Linux)

`./run-container.sh -s S -M 1g -r 1.0 … -- -Dwaybill.archiveEvery=0s` and `./run-spring.sh container -s S -M 1g -r 1.0 …`, 2 CPUs, usual load, each twice. Captures `S01-plain-1.0`, `S01-spring-1.0` and `-run2`. Values of run 1 / run 2, taken 38 s after the load started:

| MB committed (NMT) | plain | Spring |
|---|---|---|
| Java heap | 512 | 512 |
| Metaspace + class | 5.3 / 5.4 | 48.7 / 49.0 |
| Code | 14.5 / 13.2 | 39.8 / 30.9 |
| GC | 47 | 48 |
| Shared class space | 13.7 | 13.7 |
| Thread (stacks touched) | 5.1 | 11.6 |
| Symbol | 1.7 | 9.8 |
| Arena chunk (JIT, passing) | 3.3 / 1.1 | 10.0 / 13.5 |
| NMT itself | 0.8 | 4.3 / 4.0 |
| **Total** | **606 / 603** | **702 / 697** |
| classes loaded | 2,001 / 2,008 | 11,284 / 11,338 |
| threads | 53 | 104 |
| **RSS** | **716** | **870 / 867** |
| of it malloc arenas | 109 | 162 |

**Changes the claim:** the class count is **five to six times** as high, not an order of magnitude. The rest holds: about 95 MB more by NMT, all of it outside the heap; about 150 MB more RSS, the other 55 being malloc arenas. The live heap is 30–40 MB larger too (heap after GC 173–180 against 208–217 MB): the cache and the meters of 1.0 grow with every new parcel, so that is our code, not the framework.

Easy to get wrong: "Code" in NMT is more than the code cache in use (28–40 MB used in Spring, 11–14 in plain, still moving after 40 s). The two Spring runs differ by 9 MB there. Don't give the code line to the megabyte. The RSS numbers contain this Docker VM's huge pages (S08).


## S02. Start of 1.0 with and without an AOT cache (macOS)

`./capture.sh S02-start ./spring-start.sh`: drives `ch06.FirstRequests` (P17's program) with `java -Xms512m -Xmx512m -XX:+UseG1GC -Dlogging.level.root=warn … -jar spring-app/build/extracted/spring-app.jar`. Training: one run with `-XX:AOTCacheOutput=…` that serves the same 2,000 requests and ends on SIGTERM. The cache file is **76 MB**.

| | start → first answer | requests 201–400, p50 | requests 1,801–2,000, p50 |
|---|---|---|---|
| a: no cache | 2,613 / 2,601 ms | 588 / 583 µs | 253 / 266 µs |
| b: cache | 1,846 / 1,903 ms | 398 / 426 µs | 222 / 228 µs |

**Confirmed in direction, modest in size:** about 0.7 s (28 %) off the start, and the early requests are about 30 % faster. The start contains the loading of 200,000 parcels, which the cache hardly helps, so do not quote the percentage as "what AOT does for Spring Boot". Compare milliseconds with P17's, not percentages. The very first group (1–200) is noisy, 0.7–1.3 ms either way. Needs the extracted layout and the same class path as in training.

## S03. Allocation profile of 1.0 (macOS)

`ASPROF=… ./run-spring.sh -n S03 -r 1.0 -d 60 -m ./spring-alloc.sh`, then `./capture.sh S03-alloc-report ./spring-alloc-report.sh`. Two async-profiler windows of 12 s (`-e alloc --total`, the second with `-I 'waybill/*'`), JFR `profile` over both.

- **The stack with the most bytes is 61 frames deep plus the allocated class**: 24 Tomcat, 20 Spring, 4 Kotlin reflection, 9 JDK, **4 waybill, at positions 57–60** from the bottom (`ParcelController.page` → `ParcelService.trackingPage` → `ParcelService.eta` → `ListEtaEstimator.estimate`).
- By the first waybill frame: ETA **45 %** of the bytes; the manifest export 38 % (`TrackingIds.format` 16.7 + lambda 11.3 + `export` 9.7); page renderer about 4 %; **no waybill frame 11 %**. So Tomcat and Spring fill the picture and allocate a ninth of the bytes.
- With `-I 'waybill/*'`: ETA 51 %, manifest 43 %, renderer about 4 %. Same order, the 11 % gone.
- JFR `allocation-by-site` names only JDK methods in its top 8 (`Integer.valueOf` 32 %, `Arrays.copyOf(Object[])` 17 %): right, and no help in finding your code.

**Confirmed.** Easy to get wrong: a filter by package keeps framework allocations that our code asked for (`CourierLinks$$SpringCGLIB$$0.urlFor` counts as ours, cache interceptor and all) and drops what the framework allocates around the call. The renderer is small here because it is small; do not expect it next to ETA. Bytes, not counts: `--total`.

Lines to print: the whole report is 45 lines; the layer count plus the four waybill frames, and the "first waybill frame" table.

## S04. Bytes per request, both editions (macOS)

The plan's method (allocation rate ÷ request rate), usual load, archive job off:

| | plain | Spring | per request |
|---|---|---|---|
| 1.0 | 124 MB/s | 125 MB/s | 127 / 128 KB |
| 1.2 | 74 / 74 MB/s | 76 / 78 MB/s | 76 against 78–80 KB |

**This cannot show the framework's floor**: ten manifests a second of 4.75 MB each are more than 60 % of the rate in 1.2. So I measured one kind of request at a time: `./capture.sh S04-request-bytes-1.0 ./request-bytes.sh 1.0` (new program `waybill.ch11.RequestBytes`: 10,000 requests of a kind after 10,000 to warm up, 200 for manifests; difference of `ThreadMXBean.getTotalThreadAllocatedBytes()` read over JMX).

| B per request | plain 1.0 | Spring 1.0 | plain 1.2 | Spring 1.2 |
|---|---|---|---|---|
| tracking page | 79,635 | 86,514 | 18,838 / 18,980 | 23,855 / 23,746 |
| scan | 27,555 | 14,494 | 27,614 / 27,797 | 13,629 / 13,620 |
| manifest | 4,981,398 | 4,985,551 | 4,981,494 / 4,981,678 | 4,975,787 / 4,975,748 |

P06 b says our own code allocates 6,633 B for a page in 1.2. So of a page in the Spring edition, **about 17,200 of 23,800 B (72 %) is Tomcat, Spring and Micrometer in 1.2, and about a fifth in 1.0** (taking the same 17,200 B). The claim holds for the page. It changes in two ways:

1. The plain edition has a floor too: 12 KB per page, and 25 KB per scan, belong to the JDK's own HTTP server. Spring costs 5 KB more per page and 14 KB *less* per scan. Do not write "the framework costs X, without it zero".
2. "Stop here" is right for the page and wrong for the service: 10 manifests a second × 4.75 MB = 47 of 76–78 MB/s. The next fix is the manifest (1.5), not the framework.

## S05. Ten days in the Spring edition (macOS)

`./capture.sh S05-day-replay-1.2 ./spring-leak.sh 1.2 -Xmx512m`, the same with 1.3, and 1.2 with `-Xmx256m`. Same days as P36 (50,000 parcels, five scans, one page view, one courier link each), index empty at the start, `System.gc()` every night.

| live MB after a full GC, day | 1 | 3 | 5 | 7 | 9 | 10 |
|---|---|---|---|---|---|---|
| 1.2, 512 MB | 64 | 131 | 199 | 258 | 334 | 364 |
| 1.2, 256 MB | 64 | 131 | 199 | 254 | **`OutOfMemoryError: Java heap space` on day 8** | |
| 1.3, 512 MB | 31 | 32 | 32 | 32 | 32 | 32 |

- **Plan change: `-Xmx512m`, not 256m**, for the ten days. The 256 MB run is worth a sentence: the plain edition survives the same ten days in 256 MB (P36: 146 MB on day 10), this one does not. About 33 MB a day against about 14.
- `jvm.gc.live.data.size` equals the used heap after the full GC to the first decimal every night: a usable trend metric. It moved only because the replay forces a full GC; how often it moves in G1 without one I did not measure.
- MAT, day 9 (`S05-mat`, `TOOLS=… ./mat-spring.sh`): `SimpleMeterRegistry` **149 MB** (156,611,416 B), `ConcurrentMapCacheManager` **86 MB** (90,594,768 B), `CompactIndex` **60 MB** (62,994,456 B, byte for byte the number of the plain edition in P38). MAT prints bytes; MB here are 1024-based like everywhere in the book. Per parcel: meter 348 B, cached link 201 B, index 140 B. The invisible leaks are four fifths of it.
- **Changes the plan's expectation of the tree.** The three owners are not under the application context; they stand side by side at the top level of the dominator tree. `DefaultListableBeanFactory`, whose `singletonObjects` map does hold them, retains 2 MB: every one of them is also referenced by the beans it was injected into, so nobody dominates it. The paths show it: `CompactIndex` ← `DayReplayRunner.index` and ← a `ConcurrentHashMap$Node` (the bean factory's map); the registry has four holders. Good news for the reader: the leaking object is easier to find, not harder; what is lost is "which bean uses it", and that takes a path to GC roots.
- The heap of 1.2 has no waybill class at the top except the index: the two bigger owners carry framework names. That is the contrast with the plain edition.

Lines to print: first three lines of `dominator_tree` plus the `DefaultListableBeanFactory` line; the ten rows of 1.2 beside those of 1.3.

## S06. The `heapdump` endpoint (macOS)

`TOOLS=… ./capture.sh S06-heapdump ./spring-heapdump.sh` (release 1.0, 5,000 parcels, to keep the dump small).

| | answer |
|---|---|
| a: defaults (`health,metrics` exposed) | 404 |
| a2: `heapdump` added to `exposure.include`, access left alone | **404 as well** |
| b: also `management.endpoint.heapdump.access=unrestricted` | 200, 53 MB; `demo-key-not-a-secret` found **once** in clear text |
| c: the dump exported by MAT with `-redact=BASIC` | 0 times, also 0 in the `.map` file |

**Confirmed**, and a2 is the point to make: since access defaults to none, exposing alone is not enough. The key is found with `grep -a`, no tool needed. In (b) the key is in the dump because it is a property the application read; it needs no log line and no use. The `.map` file of the redaction is 5 MB and holds the original names: keep it at home (what exactly it maps I did not read).

## S07. Replacing the adapter while requests run (macOS)

`./run-spring.sh -r 1.3 -m ./courier-loaders.sh -- -XX:MaxMetaspaceSize=160m -Dwaybill.courier.reload-every=1s` (S settings, 1,000 requests/s; the script forces a full GC and counts). Captures `S07a-reload-1.3`, `S07b-reload-1.3-virtual`, `S07c-reload-1.4`.

| courier class loaders left after a full GC, uptime | 28 s | 33 s | 38–39 s |
|---|---|---|---|
| a: 1.3, platform threads | 26 (78 classes) | 32 (96) | 37 (111) |
| b: 1.3, `spring.threads.virtual.enabled=true` | 1 | 1 | 1 |
| c: 1.4 | 2 (one replaced a moment before) | 1 | 1 |

**Confirmed.** Three classes a loader, so 160 MB of metaspace is far away in 40 s: the evidence is the count, not an error.

The path, from a dump (`S07a-mat-loader`, `./mat-spring-loader.sh`): `java.net.URLClassLoader` ← class `waybill.plugin.LinkSigner` ← a `LinkSigner` ← `value` of a `ThreadLocalMap$Entry` ← `threadLocals` of Tomcat's `TaskThread` **`http-nio-8080-exec-16`**. 37 copies of the class `LinkSigner`, 37 loaders, and 65 instances of their classes for each of the four loaders MAT lists. (My guess: the adapter itself plus a `LinkSigner` for every request thread that met it. I did not break the number down.)

The price of the two cures (`S07-bytes-1.3`, `S07-bytes-1.3-virtual`, `S07-bytes-1.4`; `RequestBytes` as in S04; one run each):

| B/request | 1.3 | 1.3, virtual threads | 1.4 |
|---|---|---|---|
| page | 23,875 | 24,883 (+1,008, 4 %) | 24,144 (+269, 1 %) |
| scan | 13,630 | 14,384 (+754) | 13,630 |
| manifest | 4,975,601 | 4,976,613 (+1,012) | 4,975,631 |

So creating a signer for each use (1.4) costs about 270 B a page. Virtual threads cost more, about 750 B even on a scan, which never meets the adapter. Under the service's load neither shows: 78, 78 and 77 MB/s in `S07a`–`S07c`.

Easy to get wrong: virtual threads do not fix the adapter; the `ThreadLocal` value dies with the request's thread. The plan's "per-thread buffer" is a `LinkSigner` with a SHA-256 digest here. Say why the misses matter: with 200,000 parcels and 10,000 cached links most requests reach the adapter.

## S09. The incident of 1.6 in the Spring edition's own metrics (Linux)

`./capture.sh S09-incident-1.6 ./spring-incident.sh 1.6` (and `-run2`; `S09-incident-1.7`): CS settings with 640m and `MALLOC_ARENA_MAX=2`, the load of P48 (1,000 requests/s plus 30 labels/s, 60 s after 10 s of warm-up). `waybill.load.ActuatorPoll`, in a second container, reads `/actuator/metrics` every 4 s.

| | 1.6 | 1.6, run 2 | 1.7 |
|---|---|---|---|
| 5xx | **423** | **423** | 0 |
| page p50 / p99, ms | 0.32 / 1,177 | 0.34 / 190 | 0.27 / 15 |
| `jvm.buffer.memory.used{id:direct}` | climbs 1.14 MB/s, reads **64.0 MB** from the poll at 56 s on | the same | 0.0 throughout |
| `jvm.gc.pause` | 18 pauses, 0.13 s up to second 52; then 26 a second | 19 pauses, 0.14 s; then 30 a second | 25 pauses, 0.12 s in 68 s |
| `jvm.memory.used{area:heap}` | 85–196 MB, then 77–82 MB | 99–213 MB, then 76–82 MB | 95–223 MB |
| `memory.current` peak | 531 MB | 530 MB | 462 MB |

**Confirmed.** The same 423 failures as the plain edition (P48 a): 1,677 labels × 40,000 B = 67,080,000 of 67,108,864 bytes.

- The heap panel does not only stay calm, it looks **better** once the trouble starts: a flat line at 80 of 256 MB, because a full GC runs 26–30 times a second. A heap alert would never fire.
- `jvm.gc.pause` has three tags: `cause` (here `G1 Evacuation Pause`, `System.gc()`, `CodeCache GC Threshold`), `action` (`end of minor GC`, `end of major GC`), `gc` (`G1 Young Generation`, `G1 Old Generation`). **`cause` = `System.gc()` is the alert.** `System.gc()` contains parentheses; the URL is `…/jvm.gc.pause?tag=cause:System.gc()`.
- 5xx: `http.server.requests?tag=outcome:SERVER_ERROR`.
- **Tomcat's share of the direct memory is zero.** 67,080,000 is an exact multiple of 40,000, and the meter shows 0.0 MB in 1.7 and in 1.2 under load. Tomcat's own socket buffers are on the heap by default, and since JDK 24 (JDK-8344882 [JBS checked]) the temporary direct buffers of NIO do not count against `MaxDirectMemorySize`. The heap-buffer default of Tomcat is from memory, not looked up.
- **Where the error is caught:** `DispatcherServlet` wraps it (`Handler dispatch failed: java.lang.OutOfMemoryError: Cannot reserve 40000 bytes of direct buffer memory (allocated: 67080000, limit: 67108864)`), Tomcat's `StandardWrapperValve` logs it at ERROR with the whole stack ("Servlet.service() for servlet [dispatcherServlet] … threw exception … with root cause") and answers 500. The process lives on; `ExitOnOutOfMemoryError` did nothing, no heap dump was written. The stack begins `Bits.reserveMemory` ← `DirectByteBuffer.<init>` ← `ByteBuffer.allocateDirect` ← `SoftDirectLabelCache.label(:19)` ← `ParcelController.label`.
- Lines to print: the poll table, rows 0, 16, 32, 48, 52, 56, 60, 64, 68.

At 100 labels/s in a 768 MB box without the arena limit (`S09-100rps-*`): the direct limit is reached 14–16 s into the poll, 2,323 of 4,000 labels fail (run 2: 2,244 and 79 unanswered because the server's `runFor` ended first), page p50 226 and 361 ms. **One of three runs of 1.7 at that rate (`S09-100rps-1.7-saturated`) used both CPUs from start to finish, 587 s of throttling, page p50 25.6 s, without a single 5xx. Later runs did not repeat it (`S09-100rps-1.7`: p50 0.28 ms, no throttling) and I do not know the cause.** Nothing in the book should rest on the 100/s runs.

## Shared files changed

- `settings.gradle.kts`: `include("spring-app")`. `README.md`: a table row and a section.
- `run-service.sh`: `WAYBILL_APP` may replace class path and main class; `run-container.sh` passes it on. Default behaviour unchanged.
- New: `run-spring.sh`, `container-memory.sh` (NMT, RSS, arenas of a container; F uses it too), `spring-oom-timeline.sh`, `spring-start.sh`, `spring-alloc.sh`, `spring-alloc-report.sh`, `request-bytes.sh`, `spring-leak.sh`, `mat-spring.sh`, `spring-heapdump.sh`, `courier-loaders.sh`, `mat-spring-loader.sh`, `spring-incident.sh`; `load/…/ActuatorPoll.java`, `labs/…/ch11/RequestBytes.java`.

## A trap for whoever measures on this Mac

zsh gives background jobs nice 5. Runs started with `&` from zsh ran at lower priority than those started from bash. My timing captures S02, S04 (all but `S04-spring-1.2`) and S07 were started from bash (nice 0). Sizes, counts and container runs are not affected.
