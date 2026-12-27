# Waybill: the companion example

Waybill is a made-up parcel-tracking service. It inherits its problems in
release 1.0 and loses them one release at a time.

| Module | What is in it |
|---|---|
| `domain` (Java) | `waybill.domain`, `index`, `page`, `manifest`, `label`, `courier`, `metrics`, and `sample` (the data set) |
| `eta` (Kotlin) | `waybill.eta`: the ETA calculation, `ParcelId` |
| `courier-plugin` (Java) | `RoadrunnerAdapter`, `TidyRoadrunnerAdapter`; its jar is never on the class path of the service |
| `service` (Java) | `WaybillServer`, `Releases`, `WaybillService` |
| `spring-app` (Kotlin) | `waybill.spring`: the Spring Boot edition, on the same `domain` and `eta` |
| `load` (Java) | `OpenLoopLoad`, `ClosedLoopLoad`, `RequestMix`, `GcLogSummary` |
| `labs` (Java) | `waybill.ch01` ... `ch16` |
| `labs-kotlin` (Kotlin) | `waybill.kt` |
| `bench` (Java) | `waybill.bench`, JMH |

`domain` and `eta` know nothing about the HTTP server, so another front end
can be added next to `service`.

## Build

```
./build.sh              # all modules, each into <module>/build/stage/
./build.sh labs         # one module and what it depends on
./with-lock.sh ./gradlew test
```

`build.sh` takes the measurement lock. **Do not run `./gradlew stage`
without it**: it replaces jars that another run may have open.
`ReleaseEquivalenceTest` sends the same 5,000 requests to every release and
compares status, `Link` header, and body.

Class path wildcards must reach `java` unexpanded, so quote them:

```
java -cp 'labs/build/stage/*' waybill.ch02.OneParcel
java -cp 'bench/build/stage/*' org.openjdk.jmh.Main EscapeEdges \
    -f 1 -wi 3 -i 5 -w 300ms -r 300ms -prof gc
java @jol.flags -cp 'labs/build/stage/*' waybill.ch02.LayoutTour
```

`jol.flags` is needed for JOL on both JDKs: without it, JOL 0.17 cannot
read records. While other people's half-written files break the `labs`
build, run a single file from source against the staged jars:
`java -cp 'labs/build/stage/*' labs/src/main/java/waybill/ch02/OneParcel.java`
(the launcher and compiler then share the JVM; use the staged class for the
capture).

## Run the service

```
./run-service.sh -r 1.0                      # 10 s warm-up, 30 s measured
./run-service.sh -r 1.4 -n P42-20ms -- -XX:MaxGCPauseMillis=20
./run-service.sh -r 1.5 -- -XX:+UseZGC       # replaces G1
./run-service.sh -r 1.0 -m 'jcmd $PID GC.class_histogram | head -20'
./run-service.sh -r 1.0 -d 0 -t 20           # no load
```

The options are described at the top of the script. The defaults are the
book's S settings, 200,000 parcels, and **1,000 requests/s for 30 s after
10 s of warm-up**. Later flags win over earlier ones. Everything lands in
`out/<name>/`: `gc.log`, `nmt.txt`, `rss.txt`, `load.txt`, `server.log`,
`dumps/`. The directory is emptied at the start of the next run with the
same name.

In a container:

```
# server and load together, for NMT or RSS on Linux
docker run --rm -v "$PWD":/work -w /work eclipse-temurin:25-jdk \
    ./run-service.sh -r 1.0

# server alone in a box with limits, load in a second container (C settings)
./run-container.sh -r 1.6 -l 100 -M 512m -c 2
```

The Spring Boot edition takes the same options and settings:

```
./build.sh spring-app        # unpacks to spring-app/build/extracted/
./run-spring.sh -r 1.0
./run-spring.sh container -r 1.5 -M 640m -e MALLOC_ARENA_MAX=2
./run-spring.sh -r 1.3 -- -Dwaybill.courier.reload-every=1s
```

Its actuator (`health`, `metrics`) is on port 8081. It has no archive job;
for a comparison, run the plain edition with `-Dwaybill.archiveEvery=0s`.
`SpringEquivalenceTest` compares the answers of the two editions.

Server properties: `waybill.release`, `port` (8080), `runFor` (40s),
`parcels`, `courierJar`, `archiveDir`, `archiveEvery` (5s, `0s` = off).

| Request | Answer |
|---|---|
| `GET /parcels/{trackingId}` | JSON; the courier's link is in the `Link` header |
| `POST /scans` | lines of `trackingId,hub,time,type[,weight]`; 202 |
| `GET /manifests/{hub}` | CSV; about 20,000 rows for the 20 main hubs |
| `GET /labels/{trackingId}` | 40,000 bytes (1.6 and later) |
| `POST /couriers` | loads the courier adapter again; 204 |

## Conventions for labs

- One program is one file with one `main`. Every program ends by itself, in
  less than a minute.
- Only add files. The build files already have JOL, JMH, fastutil, Caffeine
  and HdrHistogram.
- Lines of 80 characters at most: the code is printed.
- Wrong and corrected versions stand side by side as separate classes.
- `out/` is ignored by git: GC logs, JFR recordings, heap dumps. `captures/`
  is for small text evidence, named after the run list: `P05a-tlab.txt`.
- Measure under the lock. `capture.sh`, `run-service.sh`, `run-container.sh`
  and `build.sh` take it themselves; anything else goes through
  `./with-lock.sh`. Nested calls do not wait. Take the lock on the host, not
  in a container.

```
./capture.sh P02-cache-walk java -cp 'labs/build/stage/*' \
    waybill.ch01.CacheWalk
WAYBILL_NOTE='shortened run' ./capture.sh P11-edge ...
```

The header of a capture holds the command, date, JVM and platform. For a
container, run `capture.sh` inside it (`docker run ... ./capture.sh ...`,
under `./with-lock.sh`) so that the header describes the container; the
header of `./capture.sh name ./run-container.sh ...` describes the host.

Sample data: `ParcelFeed.fill(index)` loads the 200,000 parcels and
1,000,000 scans into any `TrackingIndex`. Every scan arrives as a line of
text and is parsed, so each one carries its own `String` for the hub.
`SampleNetwork.legHistories()` has the ETA data: 960 legs of 1,000 trips.

## Tools

- JDK 25: `java` on the PATH (25.0.5.1). JDK 27:
  `~/.sdkman/candidates/java/27.0.1.1+5-librca/bin/java`. For the scripts:
  `WAYBILL_JAVA=<path to java> ./run-service.sh ...`
- Linux: `eclipse-temurin:25-jdk`, `eclipse-temurin:27-jdk` (no `ps`)
- async-profiler 4.6, Eclipse MAT 1.17 (Linux aarch64) and the JOL command
  line were unpacked outside the repository. `$TOOLS` is
  `/private/tmp/claude-501/-Users-gwk--t3-worktrees-book-writer-t3-cc94c660-745fc2ea61c5da19/852a7490-3cb7-4b5b-9f2e-d127e78755b0/scratchpad/tools`

```
$TOOLS/ap-mac/async-profiler-4.6-macos/bin/asprof
$TOOLS/ap-linux/async-profiler-4.6-linux-arm64/bin/asprof
docker run --rm -v "$TOOLS/mat":/mat -v "$PWD/out":/out \
    eclipse-temurin:25-jdk /mat/mat/ParseHeapDump.sh /out/x.hprof \
    org.eclipse.mat.api:suspects
```

`./environment.sh` rewrites `captures/ENVIRONMENT.txt`.
