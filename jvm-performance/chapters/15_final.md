# Chapter 15. Running the JVM in a Container

The pod reported ready after 1.4 seconds. Then the first requests arrived, and within a second it was dead. Kubernetes reports exit code 137 and the reason `OOMKilled`. The service's log contains no `OutOfMemoryError`. The heap dump directory, which you configured for exactly this occasion, is empty. That leaves the GC log. Its last pause, a moment before the pod was ready, reads:

```
GC(10) Pause Young (Normal) (G1 Evacuation Pause)
       359M->167M(410M) 19.542ms
```

After that collection the heap was 41 percent full. Nothing in the JVM's own records says that it was in trouble, and as far as the JVM knew, it wasn't. The limit it hit belongs to the container. The kernel enforces it by killing the process with signal 9 (137 is 128 plus 9), so there is no moment in which Java could throw, log, or dump anything.

The scene is staged, but the run is real: Waybill 1.0 in a container with 512 MB and two CPUs, with 80 percent of the memory given to the heap. We'll work out what went wrong and end with settings that hold.

## What the JVM Decides by Itself

A JVM in a container knows it's in one. It reads the limits from the cgroup and derives its defaults from them, a process called ergonomics. The results can surprise you. We started a JVM without any flags in several boxes and asked what it had chosen:

| Box | JDK 25 | JDK 27 | Max heap |
|---|---|---|---|
| 1 CPU, 2 GB | Serial | G1 | 512 MB |
| 2 CPUs, 1700 MB | Serial | G1 | 426 MB |
| 2 CPUs, 1792 MB | G1 | G1 | 448 MB |
| 4 CPUs, 4 GB | G1 | G1 | 1,024 MB |
| 2 CPUs, 512 MB | Serial | G1 | 128 MB |

On JDK 25 you get G1 only with at least two CPUs and at least 1792 MB of memory. Below either line you get Serial, silently. The heap is a quarter of the container in every row. In our 512 MB pod that means 128 MB, leaving three quarters of what you pay for to chance.

Choosing for yourself starts with two flags, the collector by name and the heap size. Then check what the JVM made of them. Configured and effective values can differ: in 2025 a user of AWS Fargate with a 4 GB task, JDK 21.0.9, and `MaxRAMPercentage=70` found a maximum heap of 5.31 GB, "even more than the memory available for the ECS Fargate task." The cause was a bug in how the JVM read nested cgroup limits (JDK-8370572), fixed in 25.0.3 and 21.0.11. These commands show the effective values:

```
java -XX:+PrintFlagsFinal -version
java -Xlog:os+container=trace -version
jcmd <pid> VM.flags
```

> **On JDK 27:** The default collector is always G1, whatever the box. If you don't set `-Xms`, the heap starts at 8 MB in every box of this table. An upgrade from 25 can therefore change the collector of a small pod that never named one.

## Eighty Percent for the Heap

A quarter is wasteful, so people raise the share. `-XX:MaxRAMPercentage=80` is a common choice, and it often works, which is the trouble with it. We gave Waybill 1.5 an initial and maximum heap of 80 percent, 410 MB, in the 512 MB container, and it came through 40 seconds of load without an error. Its memory peaked at 475 MB. It had been 37 MB away from being killed, and no log, metric, or warning of the JVM mentions it.

Release 1.0, with the same settings, died within the first second of load. That's our opening scene. A third run died the same way: release 1.5 again, this time with `-XX:+AlwaysPreTouch`, which makes the JVM touch every page of the heap at startup. Its last collection left the heap 10 percent full. Without load all three start and idle happily.

The difference between the runs is how much of the 410 MB had become resident. With about 50 MB alive, G1 in the surviving run never got around to touching the whole heap. Release 1.0 filled it at once, and pre-touching filled it on purpose. Once the heap has really taken its 80 percent, about 100 MB remain for everything else, and "everything else" is a number that nobody had looked up.

Other teams have been here. Liran Mendelovich of Proofpoint described a series of load tests in 2025: "Even though the Java heap size limit was appropriate relative to the resources of the Docker pod, each test generated a Kubernetes OOMKilled error." In that case the missing part was direct memory. So 80 percent isn't always fatal, and there's no smaller percentage that is always safe. A percentage says nothing about the size of the rest.

## A Budget That Adds Up

Chapter 7 gave the formula: the process is the heap plus everything outside it. We can now fill it in. The plan is 256 MB for the heap, a limit for each part that accepts one, and a measurement for the parts that don't. This is release 1.5 under load:

| MB | Our limit | Default | Two arenas |
|---|---|---|---|
| Heap | 256 | 256 | 256 |
| Metaspace | 96 | 5.3 | 5.3 |
| Code | 64 | 11.9 | 11.8 |
| GC structures | – | 41.5 | 41.5 |
| Stacks of 54 threads | – | 5.1 | 5.1 |
| Shared class space | – | 13.7 | 13.7 |
| NMT total, committed | – | 339 | 339 |
| malloc arenas | – | 55, 111 MB | 2, 5 MB |
| RSS | – | 459 | 347 |
| `memory.current`, peak | 512 | 449 | 337 |

Look at the column "Default" first. Native memory tracking (NMT) accounts for 339 MB, well inside the box. The kernel, whose opinion counts, sees 449. That leaves 63 MB, and we haven't yet used any of the 64 MB we intend to allow for direct buffers. The budget is broken although each line in it is fine.

The missing 111 MB are the glibc malloc arenas from Chapter 7. To keep threads from waiting for each other, glibc gives them separate pools to allocate from, and our 54 threads had 55 of these. NMT can't show them, because they belong to the C library. The environment variable `MALLOC_ARENA_MAX=2` limits their number, and the last column shows the result. NMT's total is the same to within 0.1 MB, and the process is 112 MB smaller.

This also explains the deaths in the last section, which happened with the default arenas. We repeated both runs with the variable set and the heap still at 80 percent, and both survived, with peaks of 494 and 503 MB. A margin of 9 MB is nothing to be proud of, but it shows where the memory had gone.

### Check Yours

Please don't copy that variable just because it's printed here. The arenas are this large in our runs for two reasons that may not apply to you. The service has many threads, and our Linux machine, the virtual machine behind Docker on a laptop, has transparent huge pages set to `always`. With that setting an arena that needs a few kilobytes can be given 2 MB at once. We also tried turning huge pages off for the process alone, in the Spring Boot edition, and most of the arena memory disappeared without the variable.

So find out in three steps:

1. Run `cat /sys/kernel/mm/transparent_hugepage/enabled` on the node. The active setting is in brackets. With `[madvise]` you may not have most of this problem.
2. Compare `VmRSS` in `/proc/<pid>/status` with NMT's committed total, under load. If RSS is far above it, something outside NMT's view is resident.
3. Rule out a native leak with the steps of Chapter 13. Then set the variable, and measure RSS again the same way.

If the third step changes nothing, take the variable out. It has a price in principle, since threads sharing two pools can wait for each other. We didn't measure that. In the Presto report of Chapter 13, CPU time rose by about 0.7 percent. An image based on Alpine uses musl instead of glibc, and there the variable means nothing.

## Settings for a 512 MB Pod

With the arenas under control, the budget closes:

```mermaid
flowchart TB
  subgraph P["Container limit: 512 MB"]
    H["Heap: 256"] --- N["Rest of NMT: about 83"]
    N --- A["malloc arenas: 5"]
    A --- D["Direct buffers: up to 64"]
    D --- F["Left free: about 100"]
  end
```
Figure 1. The 512 MB budget, in MB. The first three parts were measured, the fourth is a limit.

And these are the settings that produce it:

```
MALLOC_ARENA_MAX=2        # environment variable, not a JVM flag

-Xms256m -Xmx256m -XX:+UseG1GC -XX:+AlwaysPreTouch
-XX:MaxDirectMemorySize=64m
-XX:MaxMetaspaceSize=96m
-XX:ReservedCodeCacheSize=64m
```

The logging, NMT, and heap dump options from earlier chapters stay as they were.

We give the heap an absolute size because it came out of a sum. A percentage makes sense when one image runs in containers of several sizes, after you've done the sum for the smallest. `-Xms` equals `-Xmx` because this process has the container to itself and we know what it needs. The price is that memory the code no longer needs doesn't go back. On our scoreboard, heap after GC fell from 200 to 55 MB between releases 1.0 and 1.3, and RSS stayed around 600. Better code turns into a smaller bill only when somebody makes the heap smaller.

`AlwaysPreTouch` makes the heap's share visible from the start instead of letting it creep up over days. It covers only the heap: as we just saw, a process can pre-touch happily and still die when the requests arrive.

Can every release live in 256 MB? We put release 1.0 into the same pod. It survived our 30 seconds, and it was hard work. In two runs G1 paused 217 and 120 times, 20 and 28 of those collections reported evacuation failures, and 173 and 194 of the 256 MB were still in use after GC. Release 1.5 paused 9 times and came down to 52 MB. This is where the work of Chapters 10 to 12 is paid out. The smaller live set is what lets us choose the smaller heap.

## CPU Limits

The JVM derives its thread counts from the CPU *limit* and rounds up. It ignores Kubernetes CPU *requests*. In a container with only a request, on our host with ten processors, it started nine GC threads. If you leave the limit out on purpose, set `-XX:ActiveProcessorCount` yourself.

A limit is a quota of CPU time per period of 100 ms. When the process has used it up, all its threads wait for the next period, including those in the middle of a garbage collection. We could see that in a pod with one CPU at 4,000 requests a second: pauses that normally take 2 to 7 ms were stretched to between 84 and 89 ms, with Serial as well as with G1. When a pause in the log is long although its `User` and `Sys` times are small, look at `nr_throttled` in the container's `cpu.stat` before you touch the collector.

### Serial or G1 in a Small Pod

JDK 25 would have picked Serial for this box, and we overruled it. Was that right? There's an argument on record. In 2025, on the OpenJDK mailing list, Monica Beckwith reported SPECjbb2015 results from containers with one and two cores and 2 GB in which "G1GC consistently outperforms SerialGC." Kirk Pepperdine wrote in a later thread that he had "benchmarks that do better with the serial collector with smaller heaps." So we measured our own case, twice each, before we had limited the arenas:

| 2 CPUs, 1,000 requests/s | G1 | Serial |
|---|---|---|
| Pauses in 30 s | 9 / 9 | 19 / 19 |
| Pause time in total | 59 / 74 ms | 44 / 48 ms |
| `memory.current` | 441 / 446 MB | 416 / 418 MB |

Serial pauses twice as often and more briefly, and it saves about 25 MB. The latencies of the two overlapped so much that we can't put them in order. We keep G1. It's the default for this box from JDK 27 on, so an upgrade won't change the collector, and it will cope better if the live set grows one day. The 25 MB are the price, and it's fair to disagree about it.

With a single CPU, Serial is just as good a choice. In that box the collector made less difference than the first few seconds, when loading, JIT compilation, and the first requests competed for one processor and the quota ran out in period after period. More CPU at startup would have helped more than either collector.

## The Same Budget for the Spring Boot Edition

Will the settings carry over to the Spring Boot edition of release 1.5? Chapter 7 measured what the framework adds outside the heap: about 11,000 classes, 104 threads, and some 49 MB of Metaspace. Before reading on, look at the limits above and guess which one gives way.

None of them does. In the 512 MB pod, Metaspace needs 49 of 96 MB and the code cache 20 of 64, and NMT's total comes to 438. By the budget it fits. But when we started it without `MALLOC_ARENA_MAX`, this happened:

```
  0.0 s   379 MB    20 threads
  1.0 s   437 MB    22 threads
  2.0 s   450 MB    22 threads
  2.5 s   511 MB    49 threads
  ...
  7.2 s   509 MB    49 threads
load starts
exit 137, OOMKilled true
```

The jump at 2.5 seconds is Tomcat creating its threads. The process then sits idle for five seconds, 3 MB below the limit, and the first requests kill it. Being at the limit isn't yet fatal, and that makes it treacherous: a readiness probe would have sent this pod its traffic.

With the variable set, the same pod survives at a peak of 457 MB. We still wouldn't run it that way. The 55 MB left over can't hold the 64 MB of direct buffers that our own settings permit. So for the Spring edition we change one number, `--memory=640m`, and keep everything else. The peak is then 452 MB, with room for the direct buffers and more. What carried over was the procedure: measure the parts, compare RSS with NMT, and add up what you've allowed.

## Before the Next Incident

A container takes its files with it when it goes. Put GC logs, heap dumps, and flight recordings on a volume, and restrict who can read it, since a dump contains whatever secrets the process held (Chapter 12). Check that the volume can hold a dump the size of the heap. Check the liveness probe as well. Writing a dump stops the application, and a probe that gives up too soon will have the container killed halfway through the evidence.

Diagnosis needs memory too. In one of our runs on a tight 512 MB budget, without the arena limit, a flight recording was on while `memory.current` reached 512 MB. The process survived the load and was killed while shutting down, as it wrote out the recording, and the file was useless. Even `jcmd` counts. It's a small JVM of its own, and when you start it with `kubectl exec` or `docker exec` it runs inside the same limit. Leave some of the budget unspent for the day you need to look inside.

## The Settings, Read Once More

Each line now has a reason and a chapter to go back to.

| Setting | Why | Chapter |
|---|---|---|
| `MALLOC_ARENA_MAX=2` | the C library's pools are invisible to NMT; measured first | 7, 13, 15 |
| `-Xms256m -Xmx256m` | about five times what stays after GC | 4, 10–12 |
| `-XX:+UseG1GC` | named, so that neither box nor version decides | 5, 14 |
| `-XX:+AlwaysPreTouch` | the heap's share is resident from the start | 7 |
| `MaxDirectMemorySize=64m` | without it, the limit is as large as the heap | 7 |
| `MaxMetaspaceSize=96m` | a class loader leak gets a name | 13 |
| `ReservedCodeCacheSize=64m` | room for compiled code, with a ceiling | 6, 7 |

The table is also the argument for having limits at all. A process that outgrows its container dies without a word. When the heap, Metaspace, or the direct buffers outgrow their own limit, you get an error that says which part it was. (A full code cache is quieter: the JVM logs a warning and compiles less.) In the next chapter, one of these lines does exactly that.

### Key Points

- Name the collector and size the heap yourself, then check the values the JVM really uses.
- Exit code 137 leaves no error and no dump. A half-empty heap in the last GC line fits an `OOMKilled` pod perfectly well.
- Budget the whole process, and compare RSS with NMT's total under load. If they differ by a lot, find out why before you change the heap.
- `MALLOC_ARENA_MAX=2` saved us over 100 MB on one kind of host. Check yours, after you've ruled out a leak.
- Leave memory unspent for direct buffers and for diagnosis.
