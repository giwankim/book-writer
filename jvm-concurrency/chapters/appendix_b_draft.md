# Appendix B. Decision Cheat Sheet

These four tables condense the book for quick reference. They leave out the reasons, so follow the chapter number when a row surprises you. Each table answers a different question: what to start with, what to limit, what to run, and what to stop believing.

## From Situation to Tool

Start with the row that matches the work, and check the last column before you commit. Where a row names two tools, let the libraries you already use decide.

| Situation | Start with | Watch out for | Chapter |
|---|---|---|---|
| One request, calls that depend on each other | Plain sequential code | Adding concurrency that saves nothing | 1 |
| Many requests, each mostly waiting on blocking calls | Virtual threads, one per task | The limit your old thread pool imposed is gone | 6, 7 |
| One request that needs several independent answers (Java) | `StructuredTaskScope` | A preview API through JDK 27 | 8 |
| One request that needs several independent answers (Kotlin) | `coroutineScope` with `async` | Blocking calls on the wrong dispatcher | 9 |
| "Whatever arrives in time" | A timeout per call, or a joiner that keeps partial results | Losing the best answer: $129 becomes $139 | 8, 10 |
| Heavy computation | Fixed pool, about one thread per core | Sharing that pool with waiting work | 4 |
| Values that arrive over time | `Flow` | A cold flow runs again for each collector | 11 |
| Only the latest value matters | `StateFlow` | Skipped values are normal | 11 |
| Each item handed over exactly once, in one process | `Channel` | A full buffer makes the sender wait | 11 |
| Asynchronous Java library or callback API | `CompletableFuture` at the boundary | The default executor, and `cancel` that doesn't interrupt | 5 |
| Simple counter or flag | Atomic variable | Rules that span two variables | 3 |
| Several fields under one rule | `synchronized` or `ReentrantLock` | Slow calls inside the lock | 3 |
| Shared state between coroutines | `Mutex` | It isn't reentrant | 11 |
| State shared by several service instances | Conditional update in the database | JVM locks don't reach other instances | 12 |

## From Resource to Limit

A limit belongs next to the resource it protects. Pick the size from the resource's capacity, and give every wait an end. All of these limits work inside one service instance, so if you run several, divide the number among them or lower it.

| Resource | Limit it with | Chapter |
|---|---|---|
| CPU | Size of a fixed thread pool | 4 |
| Database connections | Size of the connection pool, plus a connection timeout | 7, 12 |
| Supplier with a concurrency limit, called from Java threads | `Semaphore`, with a timed `tryAcquire` | 7 |
| The same supplier, in Spring | `@ConcurrencyLimit` | 12 |
| The same supplier, called from coroutines | Coroutine `Semaphore` | 11 |
| Blocking calls made from coroutines | `Dispatchers.IO.limitedParallelism(n)`, one view per resource | 9 |
| Tasks started by Spring's executor in virtual-thread mode | `spring.task.execution.simple.concurrency-limit` | 12 |
| Response time | A deadline for the page and a timeout for each call | 5, 8, 10 |

## From Symptom to First Step

Collect the evidence before you restart anything. Chapter 13 shows how to read each result. The commands need the tools from the JDK, so check that your container image includes them.

| Symptom | First step | What to look for |
|---|---|---|
| No answers, CPU idle, virtual threads on | `jcmd <pid> Thread.dump_to_file -format=json <file>` | Many threads on one line; the `owner` in `parkBlocker` |
| The same, and the locks look innocent | `jcmd <pid> Thread.vthread_scheduler` | All carriers busy while tasks queue up |
| Platform threads frozen | `jcmd <pid> Thread.print` | "Found one Java-level deadlock" |
| Slow under load, CPU idle | Wait times for connections and limits | A line in front of one resource |
| Slow, and nothing obvious is waiting | async-profiler in wall mode | Where threads spend elapsed time |
| Pinning suspected | `jfr print --events jdk.VirtualThreadPinned <file>` | `pinnedReason` |
| A coroutine never finishes | `DebugProbes.dumpCoroutines()` | State `SUSPENDED`, and the line below it |
| Coroutines stuck, `runBlocking` in use | Search for nested `runBlocking` | All dispatcher threads blocked inside it |
| Data wrong now and then | A test that forces the suspected order | Check-then-act on shared state |

## Common Beliefs, Corrected

Each of these sounds reasonable, which is why they last. When one comes up in a code review, the chapter listed beside it has the program or the source that shows otherwise. The rows about virtual threads describe JDK 25 and later, and the transaction row describes Spring Boot 4.2.1 with the JDBC transaction manager.

| You may hear | What this book found | Chapter |
|---|---|---|
| Virtual threads make code faster | They let more tasks wait at once. One request takes as long as before | 6 |
| Avoid `synchronized` with virtual threads | Outdated from JDK 24. A few rare pinning cases remain | 6 |
| Pool your virtual threads | Create one per task, and limit the resource | 6, 7 |
| `volatile` makes `count++` safe | It makes writes visible. It doesn't make three steps one | 2 |
| A timeout stops the work | It may only stop the waiting. Check what happens to the call | 5, 10 |
| `CompletableFuture.cancel(true)` interrupts the task | It doesn't | 5 |
| `suspend` makes a function non-blocking | A blocking call inside still blocks its thread | 9 |
| `runCatching` is a safe wrapper for suspending calls | It also catches cancellation | 10 |
| `limitedParallelism(1)` works like a mutex | Another coroutine can run at every suspension point | 11 |
| `@Transactional` protects any method | With JDBC, a `suspend` function's body ran after the commit | 12 |
| An empty `Thread.print` means an idle service | It leaves out waiting virtual threads | 13 |
| Structured concurrency is final | It's scheduled to be final in JDK 28 | 8, 14 |
