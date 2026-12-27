# Kodewerk workshops — topic outlines (user-supplied topic guide)
Source: https://www.kodewerk.com/workshops/ (retrieved 2026-12-26). Use as a coverage checklist, not as text to copy.

1. Memory Efficient Java: memory to CPU and back; allocations in Java heap; high memory churn (monitoring, tooling, resolving high allocations by example, problems with profilers); live set size reduction (tooling).
2. Solving Java Memory Leaks: managed and unmanaged memory; Java heap; monitoring; allocations; GC overview; diagnostic by generational counts; diagnostic by dominators; other leaks (classloaders/Metaspace).
3. Garbage Collection Tuning: OpenJDK collectors; heap structure; allocations; basic GC cycle; collector phases (Serial/Parallel/CMS, G1, ZGC, Shenandoah, DGC); Metaspace; reference processing; choosing a collector; tuning goals; container support; GC tooling for observability; GC log analysis; OutOfMemoryError.
4. Java Performance Tuning (3 days): Java Performance Diagnostic Methodology (JPDM); latency and throughput; measurements (accuracy, precision, resolution, bias); benchmarking; inside the JVM (GC, HotSpot optimizations); profiling fundamentals; Java Management Extensions; IPC.
