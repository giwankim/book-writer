# Appendix A. Flags in This Book

These are the main flags in this book, with their defaults in JDK 25. We read the defaults from a JVM of version 25.0.5.1 with `-XX:+PrintFlagsFinal`. "Ergonomic" means that the JVM chooses the value when it starts, by looking at the machine. A flag in this list isn't a recommendation. The chapter named beside it says when the flag helps and what it costs.

Look at your own JVM before you rely on any default. `java <your flags> -XX:+PrintFlagsFinal -version` prints the flags with the values they end up with (diagnostic and experimental ones only after you've unlocked them), and `jcmd <pid> VM.flags` prints those that you or the JVM have set in a process that is running.

Most flags are fixed once the JVM has started. A few can be changed while it runs, among them `HeapDumpOnOutOfMemoryError` and `HeapDumpPath`. If a service is about to run out of memory and you forgot to ask for a dump, `jcmd <pid> VM.set_flag HeapDumpOnOutOfMemoryError true` still helps. You'd lose that setting at the next restart, so put it in the startup script as well.

If you inherit a list of flags, go through it with this table and with the chapters named in it. For each one, ask what was measured when it was added. Where nobody knows, take it out in a test environment, run the same load, and compare. Many flags were set for a JDK whose defaults have long since changed.

## Heap and Collector

| Flag | Default in JDK 25 | What it does | Chapter |
|---|---|---|---|
| `-Xms`, `-Xmx` | 1/64 and 1/4 of memory | initial and maximum heap | 4, 15 |
| `-XX:+UseSerialGC`, `+UseParallelGC`, `+UseG1GC`, `+UseZGC` | ergonomic: G1 or Serial | names the collector | 5, 14, 15 |
| `MaxRAMPercentage` | 25 | maximum heap as a share of memory | 15 |
| `InitialRAMPercentage` | 1.5625 | initial heap as a share of memory | 15 |
| `AlwaysPreTouch` | off | touches every heap page at startup | 7, 15 |
| `MaxGCPauseMillis` | 200 | G1's pause goal | 5, 14 |
| `G1HeapRegionSize` | ergonomic, 1 to 32 MB | size of a G1 region | 5, 14 |
| `SoftRefLRUPolicyMSPerMB` | 1000 | how long soft references last per free MB | 4, 16 |
| `ActiveProcessorCount` | detected from the CPU limit | overrides the number of processors | 15 |
| `DisableExplicitGC` | off | ignores `System.gc()` | 7, 16 |
| `UseTLAB` | on | thread-local allocation buffers | 3 |

## Object Layout and the JIT Compiler

| Flag | Default in JDK 25 | What it does | Chapter |
|---|---|---|---|
| `UseCompactObjectHeaders` | off | 8-byte object headers | 2 |
| `UseCompressedOops` | on below about 32 GB, off with ZGC | 4-byte references | 2 |
| `UseStringDeduplication` | off | shares equal `byte[]` between strings | 10 |
| `DoEscapeAnalysis` | on | lets C2 remove allocations | 6, 11 |
| `PrintCompilation` | off | prints each compiled method | 6 |
| `AOTCacheOutput`, `AOTCache` | not set | writes or uses an AOT cache | 6 |
| `AOTMode` | not set | `on` refuses to start if the cache named in `AOTCache` can't be used | 6 |

## Memory Outside the Heap

| Flag | Default in JDK 25 | What it does | Chapter |
|---|---|---|---|
| `MaxDirectMemorySize` | 0, meaning as much as the maximum heap | limit for direct buffers | 7, 15, 16 |
| `MaxMetaspaceSize` | unlimited | limit for class metadata | 13, 15 |
| `ReservedCodeCacheSize` | 240 MB | room for compiled code | 15 |
| `NativeMemoryTracking` | off | `summary` turns on NMT | 7, 9 |

`MALLOC_ARENA_MAX` belongs in this group but isn't a JVM flag. It's an environment variable read by glibc, the C library in most Linux images, and it limits the number of malloc arenas. Set it in the Dockerfile or the pod specification. It has no meaning in an image built on musl. Chapter 15 shows how to find out whether you need it.

## Logs, Dumps, and Profiling

| Flag | Default in JDK 25 | What it does | Chapter |
|---|---|---|---|
| `-Xlog` | warnings only | unified logging, GC log included | 3, 4, 5, 14 |
| `HeapDumpOnOutOfMemoryError`, `HeapDumpPath` | off | writes a heap dump | 12, 15 |
| `ExitOnOutOfMemoryError` | off | ends the process, with exceptions | 7, 12, 16 |
| `StartFlightRecording` | not set | starts JFR with the JVM | 9 |
| `DebugNonSafepoints` | off | more exact profiles of inlined code | 9 |

`DebugNonSafepoints` is a diagnostic flag. Write `-XX:+UnlockDiagnosticVMOptions` in front of it.

## Our Two Sets of Settings

From Chapter 1 to Chapter 14, Waybill runs with the first set. It's written here as an argument file, so that you can start the JVM with `java @waybill.opts`. In such a file the log option needs no quotes. On a command line, put single quotes around it, or a shell like zsh will try to expand the asterisk.

```
-Xms512m -Xmx512m -XX:+UseG1GC
-Xlog:gc*,safepoint:file=gc.log:time,uptime,level,tags:filecount=5,filesize=20m
-XX:NativeMemoryTracking=summary
-XX:+UnlockDiagnosticVMOptions -XX:+DebugNonSafepoints
-XX:+HeapDumpOnOutOfMemoryError -XX:HeapDumpPath=dumps
-XX:+ExitOnOutOfMemoryError
```

Chapter 15 works out the second set, for a container with 512 MB and two CPUs, and Chapter 16 uses it. The first line below replaces the first line above, the other two are new, and the rest stays the same. The environment also contains `MALLOC_ARENA_MAX=2`. These numbers fit Waybill. What you can carry over to your service is the way Chapter 15 arrives at them.

```
-Xms256m -Xmx256m -XX:+UseG1GC -XX:+AlwaysPreTouch
-XX:MaxDirectMemorySize=64m -XX:MaxMetaspaceSize=96m
-XX:ReservedCodeCacheSize=64m
```

## Moving from JDK 25 to JDK 27

Some defaults change without a word in your configuration changing:

| Setting | JDK 25 | JDK 27 |
|---|---|---|
| Default collector | G1 with at least 2 CPUs and 1,792 MB, otherwise Serial | always G1 |
| Compact object headers | off | on |
| Initial heap without `-Xms` | 1/64 of memory | 8 MB in every container we tried |
| G1's goal for GC CPU (`GCTimeRatio`) | 12, about 8% | 24, about 4% (since JDK 26) |

And some old flags are no longer accepted. We started both versions with each of these:

| Flag | JDK 25.0.5.1 | JDK 27.0.1.1 |
|---|---|---|
| `-XX:+ZGenerational` | ignored with a warning | **doesn't start** |
| `-XX:LockingMode=2` | warning | **doesn't start** |
| `-XX:PretenureSizeThreshold=1m` | accepted | **doesn't start** |
| `-XX:MaxRAM`, `-XX:+ParallelRefProcEnabled`, `-XX:+AggressiveHeap` | accepted | ignored with a warning |
| `-XX:InitiatingHeapOccupancyPercent=40` | accepted | works, with a warning that it's now `G1IHOP` |

You can find out in a second whether your own list is affected. Run the new JDK with your flags and nothing else, `java <your flags> -version`, before any service depends on it.
