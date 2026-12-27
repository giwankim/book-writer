# Appendix B. Commands and First Evidence

When something is wrong, the first question is which screen to open. This appendix goes from the symptom to the first piece of evidence, and then lists the commands. It's the second and third step of the diagnostic loop from Chapter 1 in the form of a table: place the symptom, then pick the evidence that could prove you wrong.

## From Symptom to First Evidence

If your service uses Spring Boot's Actuator or Micrometer in some other way, the third column names a meter that shows the same thing, or part of it, on a dashboard. Where there is no name, we know of no meter that would do.

| Symptom | Look at this first | Meter | Chapter |
|---|---|---|---|
| Users wait, p99 is high | GC and safepoint log at the same minute, then a wall-clock profile | `jvm.gc.pause` | 8, 9 |
| CPU is high | a CPU profile, and the share of the GC threads | `process.cpu.usage` | 9 |
| Collections are frequent | allocation rate from two log lines, then an allocation profile | `jvm.gc.memory.allocated` | 3, 11 |
| `Pause Full` in the log | the reason in parentheses, and the heap before and after | `jvm.gc.pause`, tag `cause` | 4, 14, 16 |
| Heap after GC keeps rising | two class histograms some hours apart | `jvm.gc.live.data.size` | 12 |
| `OutOfMemoryError` | the rest of the message, which names the kind of memory | | 7, 12 |
| Exit code 137, no Java error | the container's limit against RSS, item by item | | 15 |
| RSS rises, heap doesn't | native memory tracking, baseline and difference | `jvm.buffer.memory.used`, tag `id:direct` | 7, 13 |
| Class count keeps rising | class loaders after a full collection | `jvm.classes.loaded` | 13 |
| Slow only after a deployment | latency of the first requests, compilation log | | 6 |

Two warnings about the meters. `jvm.gc.live.data.size` changes only when a collection has dealt with the old generation, so it can stand still, or stay at zero, for a long time in a healthy service. And the pause meter counts what the JVM reports to it. For the time a user waited, you need a measurement from outside, as Chapter 8 explains.

The `cause` tag of `jvm.gc.pause` has the same text as the log. An alert on `System.gc()` would have caught the incident in Chapter 16, and this is how to ask for it by hand (8081 is the management port of our example):

```
curl -sG localhost:8081/actuator/metrics/jvm.gc.pause \
    --data-urlencode 'tag=cause:System.gc()'
```

## Reading a GC Log

Go through a log in this order and stop at the first thing that is out of line. Chapters 4, 5, and 14 explain each of them.

1. `Pause Full`. There should be none, except those you asked for. If the numbers before and after are nearly the same and both close to the size in parentheses, the heap is full of live objects.
2. `Evacuation Failure: Allocation` or `Allocation Stall`. The collector ran out of room to work in.
3. The heap after each collection, the number to the right of the arrow. Compare it over hours.
4. The reasons in parentheses, and how often each one appears.
5. Only then the length of the pauses.

To get such a log:

```
java '-Xlog:gc*,safepoint:file=gc.log:time,uptime,level,tags' ...
```

Add `-Xlog:gc+age=trace` for the age table of Chapter 4. It goes to standard output unless you name a file for it as well.

## A Running JVM: `jcmd`

`jcmd` comes with the JDK. In a container, remember that it's a JVM too and counts against the same memory limit when you start it with `docker exec`.

| Command after `jcmd <pid>` | Shows |
|---|---|
| `GC.class_histogram` | objects and bytes per class |
| `GC.heap_dump <file>` | writes a heap dump |
| `GC.heap_info` | size and use of the heap |
| `GC.run` | asks for a collection, logged as `Diagnostic Command` |
| `VM.native_memory summary` | memory by category, if NMT is on |
| `VM.native_memory baseline` | remembers the current state |
| `VM.native_memory summary.diff scale=MB` | the change since the baseline |
| `VM.metaspace` | Metaspace, used and committed |
| `VM.classloaders` | the tree of class loaders |
| `VM.classloader_stats` | classes and bytes per loader |
| `Compiler.codecache` | room for compiled code |
| `System.trim_native_heap` | returns free memory from glibc (Linux only) |
| `Thread.print` | all platform threads with their stacks |
| `VM.flags` | the flags that you or the JVM have set |

The first two run a full collection before they start, unless you add `-all`, and `GC.run` is one by definition. Your service stands still while they work. A heap dump also contains everything the service had in memory, passwords and customer data included, so treat the file accordingly. A relative file name, here and in the next section, is resolved in the working directory of the JVM, not in yours.

## Recordings: JFR

Start a recording on a process that's already running, take a copy of it, and look at it without leaving the terminal:

```
jcmd <pid> JFR.start name=app settings=default maxsize=250m maxage=1h
jcmd <pid> JFR.dump name=app filename=app.jfr

jfr summary app.jfr
jfr view gc-pauses app.jfr
jfr view hot-methods app.jfr
jfr view allocation-by-class app.jfr
jfr view allocation-by-site app.jfr
```

To look for a leak, ask for the paths to the GC roots when you dump. You don't have to know it when you start. Collecting the paths can stop the service for a moment. With ZGC the event is switched off from JDK 25.0.4 on, and the output is empty.

```
jcmd <pid> JFR.dump name=app path-to-gc-roots=true filename=leak.jfr
jfr print --events OldObjectSample leak.jfr
```

## Flame Graphs: async-profiler

These are for async-profiler 4.6. Start the JVM with `-XX:+UnlockDiagnosticVMOptions -XX:+DebugNonSafepoints` so that inlined methods show up under their own name.

```
asprof -e cpu -d 30 -f cpu.html <pid>
asprof -e wall -t -i 50ms -d 30 -f wall.html <pid>
asprof -e alloc --total -d 30 -f alloc.html <pid>
asprof -e alloc --live --total -d 60 -f live.html <pid>
asprof -e lock -d 30 -f lock.html <pid>
```

With `--total` the third counts bytes instead of samples, and so does the fourth, but only for the objects that are still alive at the end. For native memory, record to a file and ask the converter for what was never freed:

```
asprof -e nativemem -d 60 -f native.jfr <pid>
jfrconv --nativemem --leak --total native.jfr leak.html
```

## Heap Dumps: Eclipse MAT

MAT 1.17 can run without its window, on a server or in a container. Options go before the name of the report. Queries stop at 500 rows unless you raise the limit.

```
ParseHeapDump.sh app.hprof -format=txt -unzip \
    org.eclipse.mat.api:suspects
ParseHeapDump.sh app.hprof -format=txt -unzip -limit=1000000 \
    "-command=histogram" org.eclipse.mat.api:query
```

Before you pass a dump on, export a redacted copy. `BASIC` blanks characters and bytes, and with them all strings, but leaves numbers such as `long` fields. `FULL` blanks those too. Keep the map file to yourself, because it holds the original names.

```
ParseHeapDump.sh app.hprof -output=safe.hprof -redact=BASIC \
    -map=safe.map org.eclipse.mat.hprof:export
```
