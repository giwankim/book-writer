# 웹 리서치: JVM Concurrency (virtual threads, structured concurrency, Kotlin coroutines)

- 확인일: 2026-12-24. All versions and "latest" statements are as of this date.
- Quote rule: every `> "..."` line was matched against the downloaded source text (markup such as backticks, KDoc brackets and links removed; `[...]` marks a cut). Anything not matched is written without quotation marks and labelled 의역.
- **[LOCAL]** = run on this machine (macOS aarch64, 10 CPUs; JDK 21, 25.0.5.1, 27.0.1.1; Kotlin 2.5.0; kotlinx.coroutines 1.11.0). Single runs that demonstrate behaviour. They are not benchmarks.
- `javap` signatures live in `primary/toolchain-javap.md` and are not repeated here.

---

# 1. Virtual threads

## 자료 1: JEP 444: Virtual Threads
- 출처: https://openjdk.org/jeps/444
- 저자·날짜: Ron Pressler & Alan Bateman; created 2023-03-06, updated 2025-10-30. Final in **JDK 21** (previews: JEP 425 in 19, JEP 436 in 20)
- 신뢰성: 최상
- 핵심 주장:
  - A virtual thread is a `java.lang.Thread` that does not hold an OS thread for its whole life. The JDK scheduler is a FIFO, work-stealing `ForkJoinPool`, separate from the common pool, with parallelism = available processors by default.
  - They help when there are many concurrent tasks (more than a few thousand) AND the work is not CPU-bound.
  - Always daemon; priority fixed at NORM_PRIORITY; no time sharing (a CPU-bound virtual thread is not preempted by the JDK scheduler).
  - Stacks live in the heap as stack chunk objects and are not GC roots.
  - Some blocking operations (many filesystem operations) do not unmount; the scheduler compensates by temporarily adding carriers.
- 인용 가능한 구절:
  > "Virtual threads are not faster threads — they do not run code any faster than platform threads. They exist to provide scale (higher throughput), not speed (lower latency)."
  > "The number of concurrent tasks is high (more than a few thousand), and"
  > "The workload is not CPU-bound, since having many more threads than processor cores cannot improve throughput in that case."
  > "A thread pool, like any resource pool, is intended to share expensive resources, but virtual threads are not expensive so there is never a need to pool them."
  > "The scheduler does not currently implement time sharing for virtual threads."
  > "Virtual threads are always daemon threads."
- 수치 (illustrative, inside the JEP; not a published benchmark): 10,000 tasks that each sleep 1 s. A 200-thread platform pool reaches 200 tasks/s; virtual threads about 10,000 tasks/s "after sufficient warmup". Baseline = `Executors.newFixedThreadPool(200)`.
- **구버전 정보일 수 있음:** the JEP's pinning section (synchronized pins; replace with `ReentrantLock`; `jdk.tracePinnedThreads`; `Object.wait()` captures the carrier) describes JDK 21–23. JEP 491 changed all of it in JDK 24. Its statement that the new dump omits locks is also superseded (see 자료 3).

## 자료 2: JEP 491: Synchronize Virtual Threads without Pinning
- 출처: https://openjdk.org/jeps/491
- 저자·날짜: Patricio Chilano Mateo & Alan Bateman; created 2024-07-29, updated 2025-11-27. Delivered in **JDK 24**; so **JDK 25 is the first LTS that has it**
- 신뢰성: 최상
- 핵심 주장:
  - Blocking in `synchronized` and in `Object.wait()` now unmounts the virtual thread.
  - `jdk.tracePinnedThreads` was removed; setting it does nothing. Use the JFR event `jdk.VirtualThreadPinned`.
  - Still pins: native code (JNI/FFM) that calls back into Java that blocks; blocking while loading a class during symbolic-reference resolution; blocking inside a class initializer; waiting for another thread to initialize a class.
  - The old advice "replace synchronized with ReentrantLock" is withdrawn for JDK 24+. Migrated code need not be reverted.
- 인용 가능한 구절:
  > "This will eliminate nearly all cases of virtual threads being pinned to platform threads"
  > "Once the synchronized keyword no longer pins virtual threads, such migration will no longer be necessary."
  > "Use synchronized where practical, since it is more convenient and less error prone, and use ReentrantLock and the other APIs in java.util.concurrent.locks when more flexibility is required."
  > "We will therefore remove this system property; setting it on the command line will have no effect."
  > "These cases should rarely cause issues but we will revisit them if they prove to be problematic."
- **[LOCAL]** 40 virtual threads on 10 CPUs, each `synchronized(own lock){ Thread.sleep(500) }`: JDK 21 = 2,022 ms; JDK 25 = 512 ms; JDK 27 = 510 ms. On JDK 25 `-Djdk.tracePinnedThreads=short` printed nothing; on 21 it printed the pinned frame. Good "same code, two JDKs" demo.

## 자료 3: Oracle Java SE 27 Core Libraries guide: Virtual Threads
- 출처: https://docs.oracle.com/en/java/javase/27/core/virtual-threads.html (JDK 25 edition: same path with `/25/`)
- 저자·날짜: Oracle; JDK 27/2026 기준
- 신뢰성: 최상
- 핵심 주장: write blocking code in the thread-per-request style; one virtual thread per task, never pool; limit with `Semaphore`; a connection pool already is a semaphore; do not cache expensive objects in thread-locals; adding virtual threads under an async pipeline gains little.
- 인용 가능한 구절:
  > "Virtual threads can significantly improve the throughput—not the latency—of servers written in the thread-per-request style."
  > "Converting n platform threads to n virtual threads would yield little benefit; rather, it's tasks that need to be converted."
  > "As a rule of thumb, if your application never has 10,000 virtual threads or more, it is unlikely to benefit from virtual threads."
  > "Pools are designed to share scarce resources, and virtual threads aren’t scarce and therefore should never be pooled!"
  > "Database connection pools themselves serve as a semaphore. A connection pool limited to ten connections would block the eleventh thread attempting to acquire a connection. There is no need to add an additional semaphore on top of the connection pool."
  > "This use of thread-local variables is perfectly reasonable with virtual threads. However, consider using the safer and more efficient scoped values."
  > "However, virtual threads are never pooled and never reused by unrelated tasks."
- 진단 도구 (JDK 27 guide):
  - `jcmd <pid> Thread.print` (same content as `jstack`): platform threads and **mounted** virtual threads only.
  - `jcmd <pid> Thread.dump_to_file -format=json <file>`: all threads, not stop-the-world, not a consistent snapshot, **no deadlock detection**. It now includes `java.util.concurrent` lock information.
  > "It also includes lock information, but it doesn't perform deadlock detection."
  - `jcmd <pid> Thread.vthread_scheduler` and `Thread.vthread_pollers`: scheduler state, and threads blocked in socket I/O. **[LOCAL]** both exist in JDK 25 and 27.
  - `jdk.management.VirtualThreadSchedulerMXBean`: read and change parallelism at run time.
  - JFR: `jdk.VirtualThreadPinned` (on, 20 ms threshold), `jdk.VirtualThreadSubmitFailed` (on), `jdk.VirtualThreadStart` / `jdk.VirtualThreadEnd` (off by default). **[LOCAL]** the 20 ms threshold was confirmed in JDK 27 `lib/jfr/default.jfc`.

## 자료 4: `java.lang.Thread` Javadoc and `VirtualThread.java` (scheduler properties)
- 출처: https://docs.oracle.com/en/java/javase/25/docs/api/java.base/java/lang/Thread.html ; https://github.com/openjdk/jdk/blob/jdk-27-ga/src/java.base/share/classes/java/lang/VirtualThread.java
- 저자·날짜: Oracle/OpenJDK; JDK 25 and 27 기준
- 신뢰성: 최상
- 인용 가능한 구절:
  > "The number of platform threads available for scheduling virtual threads. It defaults to the number of available processors."
  > "The maximum number of platform threads available to the scheduler. It defaults to 256."
- 세부: properties are `jdk.virtualThreadScheduler.parallelism` and `jdk.virtualThreadScheduler.maxPoolSize`. In source the default max is `max(parallelism, 256)`. A third property, `minRunnable`, exists in source but is not in the Javadoc table; do not teach it.

---

# 2. Structured concurrency and scoped values

## 자료 5: JDK 28 project page and JEP 543: Structured Concurrency (final)
- 출처: https://openjdk.org/projects/jdk/28/ ; https://openjdk.org/jeps/543
- 저자·날짜: Alan Bateman, Viktor Klang, Ron Pressler; created 2026-08-05, updated 2026-10-17; project page updated 2026-12-03
- 신뢰성: 최상
- 핵심 주장: **Structured concurrency becomes final in JDK 28, unchanged from the JDK 27 preview.** JEP status is "Integrated". JDK 28 is in Rampdown Phase One since 2026-12-03 with a frozen feature set; planned GA is **2027-03-09**. JDK 28 is not released as of today.
- 인용 가능한 구절:
  > "We here propose to finalize Structured Concurrency in JDK 28, without further change."
  > "JDK 28 is in Rampdown Phase One. The overall feature set is frozen. No further JEPs will be targeted to this release."
  > "All of the subtasks' threads are guaranteed to have terminated once the scope is closed, and no thread is left behind when the block exits."
  > "To allow for cancellation, subtasks must be coded so that they finish as soon as possible when interrupted."
  > "When using any kind of Joiner, it is critical to create a new Joiner for each StructuredTaskScope."
- 집필 시사점: teach the JDK 27 shape as the main form (it is the final shape), and give a JDK 25 box for LTS users.
- 표현 주의: until 2027-03-09 write "scheduled to be final in JDK 28", not "is final".

### JEP history (each row from that JEP's own History section)
| JDK (GA) | JEP | Stage | Change |
|---|---|---|---|
| 19 | 428 | Incubator | first delivery |
| 20 | 437 | 2nd incubator | inherits scoped values |
| 21 | 453 | Preview 1 | in `java.util.concurrent`; `fork` returns `Subtask`, not `Future` |
| 22 | 462 | Preview 2 | no change |
| 23 | 480 | Preview 3 | no change |
| 24 | 499 | Preview 4 | no change |
| 25 | 505 | Preview 5 | constructors replaced by `StructuredTaskScope.open(...)`; `Joiner` policies replace `ShutdownOnFailure`/`ShutdownOnSuccess` |
| 26 (2026-03-17) | 525 | Preview 6 | `Joiner.onTimeout()` added; `allSuccessfulOrThrow()` returns a list of results, not a stream of subtasks; `anySuccessfulResultOrThrow()` renamed `anySuccessfulOrThrow()`; config parameter is `UnaryOperator`, not `Function` |
| 27 (2026-09-15) | 533 | Preview 7 | third type parameter `R_X` (exception type of `join()`); new `open(UnaryOperator)`; joiners make `join()` throw `ExecutionException`, with overloads taking a `Function`; `awaitAll()` removed; `onTimeout()` replaced by `timeout()` |
| 28 (planned 2027-03-09) | 543 | **Final** | no change |

URLs: `https://openjdk.org/jeps/{number}`.

### JDK 25 vs JDK 27: what a caller sees (**[LOCAL]** outputs)
| Situation | JDK 25 | JDK 27 |
|---|---|---|
| subtask fails | `StructuredTaskScope$FailedException` (unchecked), cause = subtask exception | `java.util.concurrent.ExecutionException` (checked), cause = subtask exception |
| timeout, `awaitAllSuccessfulOrThrow` joiner | `StructuredTaskScope$TimeoutException` | `ExecutionException` caused by `StructuredTaskScope$CancelledByTimeoutException` |
| `allSuccessfulOrThrow()` result | `Stream<Subtask<T>>`, so `.map(Subtask::get).toList()` | `List<T>`; the JDK 25 code fails to compile ("cannot find symbol: method map") |

- Enabling the preview in Java: `javac --release 27 --enable-preview Main.java`, then `java --enable-preview Main`; or `java --enable-preview Main.java` in source-launcher mode. (Command pattern from JEP 525, written there with `--release 26`.)
- **[LOCAL] Kotlin is not gated:** `kotlinc` 2.5.0 compiled a call to `StructuredTaskScope.open()` against JDK 27 with no warning seen, and the class ran on 27 **without** `--enable-preview`. The same jar also ran on JDK 25 for that trivial case. The preview check is made by `javac` and the class-file mark it writes. Warn readers: no flag does not mean stable API. Not found in official Kotlin docs, so present it as observed behaviour.

## 자료 6: JEP 533: Structured Concurrency (Seventh Preview)
- 출처: https://openjdk.org/jeps/533
- 저자·날짜: Bateman, Klang, Pressler; created 2025-12-12, updated 2026-08-19; JDK 27
- 신뢰성: 최상
- 인용 가능한 구절:
  > "The StructuredTaskScope and Joiner interfaces now have a third type parameter, R_X, for the type of the exception that the join() method of StructuredTaskScope can throw."
  > "The Joiner factory method awaitAll() has been removed."

## 자료 7: JEP 525 (Sixth Preview, JDK 26) and JEP 505 (Fifth Preview, JDK 25)
- 출처: https://openjdk.org/jeps/525 ; https://openjdk.org/jeps/505
- 신뢰성: 최상
- 핵심 주장: best official motivation text. `handle()` with `ExecutorService` leaks a thread when a sibling fails, when the caller is interrupted, or when the first `get()` blocks while the second task has already failed.
- 인용 가능한 구절:
  > "Structured concurrency derives from a simple principle: If a task splits into concurrent subtasks then they all return to the same place, namely the task's code block."
  > "The term \"structured concurrency\" was coined by Martin Sústrik and popularized by Nathaniel J. Smith."
  > "It is not a goal to replace any of the concurrency constructs in the java.util.concurrent package, such as ExecutorService or Future."

## 자료 8: JEP 506: Scoped Values
- 출처: https://openjdk.org/jeps/506
- 저자·날짜: **final in JDK 25**. History: 429 (20, incubator), 446 (21), 464 (22, no change), 481 (23, `getWhere` removed), 487 (24, `callWhere`/`runWhere` removed), 506 (25, final)
- 신뢰성: 최상
- 핵심 주장: one-way, immutable, bounded sharing from caller to callees. Bindings are inherited by `StructuredTaskScope` children only, not by ordinary executors.
- 인용 가능한 구절:
  > "Scoped values are easier to reason about than thread-local variables. They also have lower space and time costs, especially when used together with virtual threads (JEP 444) and structured concurrency (JEP 505)."
  > "The ScopedValue.orElse method no longer accepts null as its argument."
  > "Legacy thread management classes such as ForkJoinPool do not support inheritance of scoped values"
- **함정:** JEP 506's own example still shows `new StructuredTaskScope.ShutdownOnFailure()` and `throwIfFailed()`, which JDK 25 removed. Do not copy it.
- **[LOCAL]** JDK 25 and 27: inside `scope.fork`, ScopedValue = visible, InheritableThreadLocal = visible, plain ThreadLocal = null. Inside `newVirtualThreadPerTaskExecutor().submit`, ScopedValue = **unbound**, InheritableThreadLocal = visible. Unbound `get()` throws `NoSuchElementException`; `orElse(null)` throws `NullPointerException`.

---

# 3. Memory model, locks, atomics, executors, CompletableFuture

## 자료 9: JLS SE 25, Chapter 17: Threads and Locks
- 출처: https://docs.oracle.com/javase/specs/jls/se25/html/jls-17.html
- 저자·날짜: Oracle; Java SE 25 기준
- 신뢰성: 최상
- 핵심 주장: §17.4.5 happens-before; a data race is two conflicting accesses not ordered by happens-before; race-free programs appear sequentially consistent; §17.5 final-field guarantee as long as `this` does not escape the constructor; §17.7 non-volatile `long`/`double` writes may be split.
- 인용 가능한 구절:
  > "If one action happens-before another, then the first is visible to and ordered before the second."
  > "An unlock on a monitor happens-before every subsequent lock on that monitor."
  > "A write to a volatile field (§8.3.1.4) happens-before every subsequent read of that field."
  > "A call to start() on a thread happens-before any actions in the started thread."
  > "All actions in a thread happen-before any other thread successfully returns from a join() on that thread."
  > "If a program is correctly synchronized, then all executions of the program will appear to be sequentially consistent"
  > "It is important to note that neither Thread.sleep nor Thread.yield have any synchronization semantics."
  > "Set the final fields for an object in that object's constructor; and do not write a reference to the object being constructed in a place where another thread can see it before the object's constructor is finished."
  > "It should be noted that the presence of a happens-before relationship between two actions does not necessarily imply that they have to take place in that order in an implementation."
- 최신 변화: JEP 500 "Prepare to Make Final Mean Final" (JDK 26) warns on mutation of final fields by deep reflection. https://openjdk.org/jeps/500

## 자료 10: `java.util.concurrent` package Javadoc: memory consistency properties
- 출처: https://docs.oracle.com/en/java/javase/25/docs/api/java.base/java/util/concurrent/package-summary.html
- 신뢰성: 최상 (JDK 25 기준)
- 인용 가능한 구절:
  > "Writes and reads of volatile fields have similar memory consistency effects as entering and exiting monitors, but do not entail mutual exclusion locking."
  > "Actions in a thread prior to placing an object into any concurrent collection happen-before actions subsequent to the access or removal of that element from the collection in another thread."
  > "Actions in a thread prior to the submission of a Runnable to an Executor happen-before its execution begins."
  > "Actions taken by the asynchronous computation represented by a Future happen-before actions subsequent to the retrieval of the result via Future.get() in another thread."

## 자료 11: Javadoc: `ReentrantLock`, `LongAdder`, `ConcurrentHashMap`
- 출처: `https://docs.oracle.com/en/java/javase/25/docs/api/java.base/java/util/concurrent/` + `locks/ReentrantLock.html`, `atomic/LongAdder.html`, `ConcurrentHashMap.html`
- 신뢰성: 최상 (JDK 25 기준)
- 인용 가능한 구절:
  > "Programs using fair locks accessed by many threads may display lower overall throughput (i.e., are slower; often much slower) than those using the default setting, but have smaller variances in times to obtain locks and guarantee lack of starvation."
  > "This class is usually preferable to AtomicLong when multiple threads update a common sum that is used for purposes such as collecting statistics, not for fine-grained synchronization control."
  > "The returned value is NOT an atomic snapshot"
  > "Some attempted update operations on this map by other threads may be blocked while computation is in progress, so the computation should be short and simple."
  > "The mapping function must not modify this map during computation."
  > "Like Hashtable but unlike HashMap, this class does not allow null to be used as a key or value."
- 예제 관용구: `freqs.computeIfAbsent(key, k -> new LongAdder()).increment();` (given in the Javadoc).

## 자료 12: `CompletableFuture` Javadoc and JDK 25 release notes
- 출처: https://docs.oracle.com/en/java/javase/25/docs/api/java.base/java/util/concurrent/CompletableFuture.html ; https://www.oracle.com/java/technologies/javase/25-relnote-issues.html (JDK-8319447)
- 신뢰성: 최상 (JDK 25 기준)
- 핵심 주장:
  - **Changed in JDK 25:** async methods without an executor always use the common pool. JDK 21 created a new thread per task when common-pool parallelism was below 2 (small containers).
  - `cancel(true)` does not interrupt the running work.
  - `join()` throws unchecked `CompletionException`; `get()` throws checked `ExecutionException`.
- 인용 가능한 구절:
  > "All async methods without an explicit Executor argument, as well as those involving delays are performed using the ForkJoinPool.commonPool()."
  > "this value has no effect in this implementation because interrupts are not used to control processing."
  > "Since (unlike FutureTask) this class has no direct control over the computation that causes it to be completed, cancellation is treated as just another form of exceptional completion."
  > "This differs to previous releases where a new thread was created for each async task when the ForkJoinPool common pool was configured with parallelism less than 2."
- **문서 내 모순:** the JDK 25 Javadoc for `defaultExecutor()` still describes the old fallback ("or else an Executor using one thread per async task"). **[LOCAL]** with `-Djava.util.concurrent.ForkJoinPool.common.parallelism=1`, JDK 21 ran on `Thread-0` (ThreadPerTaskExecutor); JDK 25 and 27 ran on `ForkJoinPool.commonPool-worker-1`. Trust the release note.
- **[LOCAL]** (25 and 27): `join()` gives `CompletionException: IllegalStateException`; `get()` gives `ExecutionException: IllegalStateException`; `cancel(true)` left a sleeping task uninterrupted; `orTimeout(50ms)` surfaces `TimeoutException` wrapped in `CompletionException` (`join`) or `ExecutionException` (`get`).
- Related signatures: `orTimeout(long, TimeUnit)`, `completeOnTimeout(T, long, TimeUnit)`.

## 자료 13: `ExecutorService.close()` and `ThreadPoolExecutor` Javadoc
- 출처: `https://docs.oracle.com/en/java/javase/25/docs/api/java.base/java/util/concurrent/` + `ExecutorService.html`, `ThreadPoolExecutor.html`
- 신뢰성: 최상 (JDK 25 기준; `close()` since 19)
- 핵심 주장: `close()` waits with no time limit. With an unbounded queue, `maximumPoolSize` has no effect.
- 인용 가능한 구절:
  > "This method waits until all tasks have completed execution and the executor has terminated."
  > "If interrupted while waiting, this method stops all executing tasks as if by invoking shutdownNow()."
  > "If corePoolSize or more threads are running, the Executor always prefers queuing a request rather than adding a new thread."
  > "Thus, no more than corePoolSize threads will ever be created. (And the value of the maximumPoolSize therefore doesn't have any effect.)"

## 자료 14: Brian Goetz, "Java theory and practice: Thread pools and work queues" (고전)
- 출처: http://www.ibm.com/developerworks/java/library/j-jtp0730/index.html (via web.archive.org)
- 저자·날짜: Brian Goetz, IBM developerWorks, 2002-07-01. Old; the sizing reasoning still applies to platform-thread pools
- 신뢰성: 최상 (고전 레퍼런스)
- 인용 가능한 구절:
  > "If we call this ratio WT/ST, for an N-processor system, you'll want to have approximately N*(1+WT/ST) threads to keep the processors fully utilized."

---

# 4. Kotlin coroutines (kotlinx.coroutines 1.11.0 기준)

> 버전 주의: the repo's `master` branch and README already describe **1.12.0-rc01**. Quotes below come from tag `1.11.0` unless noted.

## 자료 15: kotlinx.coroutines releases
- 출처: https://github.com/Kotlin/kotlinx.coroutines/releases
- 저자·날짜: **1.11.0 stable, 2026-05-08**; 1.12.0-rc01 pre-release, 2026-12-18
- 신뢰성: 최상
- 핵심 주장:
  - 1.11.0: built with Kotlin 2.2.20; new lint marks passing a `Job` to a coroutine builder as deprecated (#4435); structured-concurrency and error-handling KDoc rewritten.
  - 1.12.0-rc01 (do not use in examples): adds `nonCancellable { }` as the replacement for `NonCancellable`; fixes dispatcher bugs that could stop progress; fixes `limitedParallelism` starving `Dispatchers.Default`; fixes a thread local left behind by `runBlocking`.
- 인용 가능한 구절:
  > "Introduced nonCancellable as the structured-concurrency replacement for NonCancellable"
  > "Fixed several bugs in Dispatchers.IO and Dispatchers.Default that would sometimes lead to no progress being made"
- **함정:** current docs on `master` use `nonCancellable { }`; with 1.11.0 the code is `withContext(NonCancellable) { }`.
- **[LOCAL]** 1.11.0 compiles and runs with Kotlin 2.5.0 on JDK 27.

## 자료 16: Cancellation and timeouts guide
- 출처: https://github.com/Kotlin/kotlinx.coroutines/blob/1.11.0/docs/topics/cancellation-and-timeouts.md (published at https://kotlinlang.org/docs/cancellation-and-timeouts.html)
- 신뢰성: 최상
- 인용 가능한 구절:
  > "This means that coroutines only react to cancellation when they cooperate by suspending or checking for cancellation explicitly."
  > "Catching CancellationException can break the cancellation propagation."
  > "If you must catch it, rethrow it to let the cancellation propagate correctly through the coroutine hierarchy."
  > "However, when you call them from a coroutine, cancellation doesn't interrupt the thread."
  > "A call to a suspend function is a suspension point, but it doesn't always suspend."
- API: `isActive`, `ensureActive()`, `yield()`, `cancelAndJoin()`, `awaitCancellation()`, `runInterruptible(context) { }`.

## 자료 17: `withTimeout` KDoc
- 출처: https://github.com/Kotlin/kotlinx.coroutines/blob/1.11.0/kotlinx-coroutines-core/common/src/Timeout.kt
- 신뢰성: 최상
- 핵심 주장: `TimeoutCancellationException` is a `CancellationException`, so a timeout inside `launch` does not fail the parent. To treat a timeout as an error use `withTimeoutOrNull(...) ?: error(...)`.
- 인용 가능한 구절:
  > "It only cancels the running block, but it's up to the block to notice that it was cancelled, for example, by suspending or checking isActive."
  > "The reason is that when coroutines finish with a CancellationException, the error does not get propagated to the parent, just like it doesn't when a child actually gets cancelled."
- **[LOCAL]**
  - `withTimeout(100.milliseconds) { Thread.sleep(500); "done" }` took about 510 ms and **returned "done" with no exception**, in `runBlocking` and on `Dispatchers.Default`.
  - With `runInterruptible(Dispatchers.IO) { Thread.sleep(1000) }` inside, it timed out at 103 ms.
  - `runCatching { withTimeout(...) { delay(...) } }` captured `TimeoutCancellationException` as a plain failure (the swallowing pitfall).
  - `coroutineScope { launch { withTimeout(10.milliseconds) { delay(1.seconds) } } }`: the parent finished normally.

## 자료 18: `coroutineScope` / `supervisorScope` KDoc and the exception guide
- 출처: https://github.com/Kotlin/kotlinx.coroutines/blob/1.11.0/kotlinx-coroutines-core/common/src/CoroutineScope.kt ; `Supervisor.kt` in the same folder ; https://kotlinlang.org/docs/exception-handling.html
- 신뢰성: 최상
- 인용 가능한 구절:
  > "Failing with a CancellationException only cancels the coroutine itself and its children. It does not affect the parent or sibling coroutines and is not considered a failure."
  > "If a child coroutine launched in the new scope fails, it will not affect the other children of the scope."
  > "However, if the block finishes with an exception, it will cancel the scope and all its children."
  > "supervisorScope is a good choice for launching multiple coroutines where some failures are acceptable and should not affect the others."
  > "Coroutine builders come in two flavors: propagating exceptions automatically (launch) or exposing them to users (async and produce)."
- 세부: `CoroutineExceptionHandler` works only on root coroutines (and direct children of a supervisor); it has no effect on `async`. First exception wins, later ones become suppressed.

## 자료 19: Dispatchers KDoc (`IO`, `Default`, `limitedParallelism`)
- 출처: https://github.com/Kotlin/kotlinx.coroutines/blob/1.11.0/kotlinx-coroutines-core/jvm/src/Dispatchers.kt ; https://github.com/Kotlin/kotlinx.coroutines/blob/1.11.0/kotlinx-coroutines-core/common/src/CoroutineDispatcher.kt
- 신뢰성: 최상
- 핵심 주장: `IO` shares threads with `Default`. Views of `IO` are elastic: they are not capped by 64, so 64 + 100 + 60 threads may run. `limitedParallelism(1)` is not a mutex, because other coroutines run while one is suspended. Stable since 1.9.0.
- 인용 가능한 구절:
  > "It defaults to the limit of 64 threads or the number of cores (whichever is larger)."
  > "Dispatchers.IO has a unique property of elasticity: its views obtained with CoroutineDispatcher.limitedParallelism are not restricted by the Dispatchers.IO parallelism."
  > "limitedParallelism limits how many threads can execute some code in parallel, but does not limit how many coroutines execute concurrently!"
  > "This is an appropriate choice for compute-intensive coroutines that consume CPU resources."
- 설정 키: `-Dkotlinx.coroutines.io.parallelism=N`.
- **[LOCAL]** peak concurrent `Thread.sleep(200)` blocks: `Dispatchers.IO` = 64; `Dispatchers.IO.limitedParallelism(100)` = **100**; `Dispatchers.Default` = 10 (CPU count).

## 자료 20: `runBlocking` KDoc and issue #3983
- 출처: https://github.com/Kotlin/kotlinx.coroutines/blob/1.11.0/kotlinx-coroutines-core/concurrent/src/Builders.concurrent.kt ; https://github.com/Kotlin/kotlinx.coroutines/issues/3983 (open, 2023-12-11)
- 신뢰성: 최상
- 인용 가능한 구절:
  > "It is designed to bridge regular blocking code to libraries that are written in suspending style, to be used in main functions, in tests, and in non-suspend callbacks when suspend functions need to be called."
  > "Calling runBlocking from a suspend function is redundant."
  > "Nested runBlocking calls may execute other coroutines' tasks from the same event loop instead of running their own tasks."
- **[LOCAL]** on 10 CPUs, 10 coroutines on `Dispatchers.Default`, each doing `runBlocking { withContext(Dispatchers.Default) { delay(10) } }`: the program **deadlocked** and was killed after 25 s. An outer `withTimeoutOrNull(3000.milliseconds)` did not rescue it, because the scope waits for children that never finish.

## 자료 21: Shared state, `Mutex`, `Semaphore`
- 출처: https://kotlinlang.org/docs/shared-mutable-state-and-concurrency.html ; https://github.com/Kotlin/kotlinx.coroutines/blob/1.11.0/kotlinx-coroutines-core/common/src/sync/Mutex.kt ; `Semaphore.kt` in the same folder
- 신뢰성: 최상
- 핵심 주장: `Mutex` is **not reentrant** (unlike `synchronized` and `ReentrantLock`); both types are fair (FIFO). Use `mutex.withLock { }` and `semaphore.withPermit { }`.
- 인용 가능한 구절:
  > "It is non-reentrant, that is invoking lock even from the same thread/coroutine that currently holds the lock still suspends the invoker."
  > "An unlock operation on a Mutex happens-before every subsequent successful lock on that Mutex."
  > "There is a common misconception that making a variable volatile solves concurrency problem."

## 자료 22: Flow, StateFlow, channels
- 출처: https://kotlinlang.org/docs/flow.html ; https://kotlinlang.org/docs/channels.html ; https://github.com/Kotlin/kotlinx.coroutines/blob/1.11.0/kotlinx-coroutines-core/common/src/flow/StateFlow.kt
- 신뢰성: 최상
- 인용 가능한 구절:
  > "State flow never completes."
  > "So a slow collector skips fast updates, but always collects the most recently emitted value."
  > "By default, Channel() function creates a \"Rendezvous\" channel"
- 세부: flows are cold; `StateFlow` drops values equal to the current one (`equals`), so it is a state holder, not an event queue. `MutableStateFlow.update { }` is atomic. Buffered channel: `Channel<Int>(4)`; `send` suspends when the buffer is full.

## 자료 23: ThreadLocal, MDC and coroutine context
- 출처: https://github.com/Kotlin/kotlinx.coroutines/blob/1.11.0/integration/kotlinx-coroutines-slf4j/src/MDCContext.kt ; `ThreadContextElement.kt` in core/jvm
- 신뢰성: 최상
- 인용 가능한 구절:
  > "Note that you cannot update MDC context from inside the coroutine simply using MDC.put."
  > "These updates are going to be lost on the next suspension and reinstalled to the MDC context that was captured or explicitly specified in contextMap when this object was created on the next resumption."
- API: `withContext(MDCContext()) { }`; `ThreadLocal<T>.asContextElement(value: T = get())`.

## 자료 24: KEEP note 0011: "kotlinx.coroutines on top of Project Loom Virtual Threads" (가장 가까운 공식 입장)
- 출처: https://github.com/Kotlin/KEEP/blob/main/notes/0011-virtual-threads-coroutines.md
- 저자·날짜: committed by GitHub user InversionSpaces in the official Kotlin/KEEP repository; last commits 2026-10-20/21
- 신뢰성: 최상 (official repo research note; not a product announcement)
- 핵심 주장:
  - Question studied: cost of running coroutines on virtual threads when the app uses suspending APIs that do **not** block. All approaches lost throughput against `Dispatchers.Default`.
  - There will be no out-of-the-box virtual-thread dispatcher at this point; the choice stays with the developer.
  - The case for blocking code was explicitly not measured.
- 인용 가능한 구절:
  > "These results do not support out-of-the-box VT integration in kotlinx.coroutines at this point."
  > "VTs may still benefit code that blocks threads, but that potential benefit was not measured here."
  > "If an application uses Kotlin-first libraries and APIs that appropriately use async calls and adapt them for Kotlin coroutines, then using Virtual Threads might provide no benefits at all."
  > "Virtual Threads still can provide overall benefit depending on the codebase, but it should remain a mindful developer's choice."
  > "Use Virtual Threads directly where they fit."
- 수치 (분모: `Dispatchers.Default`, rsocket-kotlin request-stream, patched Ktor, Apple M3 Max, four workers or carriers, JVM 21.0.10): VT-per-task −39.7% (6.155 vs 3.714 ops/s); VT-per-coroutine −37.1%; best custom batching −12.5% (JVM 21) and −7.9% (JVM 26). "ops" are complete benchmark invocations, not requests.
- 예제 코드 (from the note): `val virtualThreadDispatcher = Executors.newVirtualThreadPerTaskExecutor().asCoroutineDispatcher()`, used as an alternative to `Dispatchers.IO` for blocking calls. **[LOCAL]** 300 blocking tasks ran at once on it, versus 64 on `Dispatchers.IO`. The resulting dispatcher is closeable.
- Related: https://github.com/Kotlin/kotlinx.coroutines/issues/3606 (open since 2023-01). The kotlinx.coroutines 1.11.0 docs I read contain no guidance on virtual threads.

## 자료 25: `kotlinx-coroutines-test`
- 출처: https://github.com/Kotlin/kotlinx.coroutines/blob/1.11.0/kotlinx-coroutines-test/README.md
- 신뢰성: 최상
- 핵심 주장: `runTest` skips `delay` using virtual time and times out after 60 s of real time by default. Inject dispatchers; code on a real `Dispatchers.IO` does not use virtual time.
- 인용 가능한 구절:
  > "Runs the test code, automatically skipping delays and handling uncaught exceptions."
- API: `runTest(timeout = 30.seconds) { }`, `StandardTestDispatcher(testScheduler)`, `UnconfinedTestDispatcher(testScheduler)`, `testScheduler.advanceUntilIdle()`, `advanceTimeBy(2.seconds)`, `runCurrent()`, `backgroundScope`.

## 자료 26: Coroutine debugging
- 출처: https://kotlinlang.org/docs/coroutines-debugging.html (2026-09-07) ; https://github.com/Kotlin/kotlinx.coroutines/blob/1.11.0/kotlinx-coroutines-debug/README.md
- 신뢰성: 최상
- 핵심 주장: `-Dkotlinx.coroutines.debug` adds the coroutine id to thread names. `kotlinx-coroutines-debug` provides `DebugProbes.install()` and `dumpCoroutines()`. On JDK 21+ load it with `-javaagent` to avoid the dynamic-agent warning. A suspended coroutine is on no thread, so an ordinary thread dump does not show it.
- 인용 가능한 구절:
  > "With creation stack-traces disabled, the typical overhead of enabled debug probes is a single-digit percentage of the total application throughput."
  > "To avoid this overhead, set DebugProbes.enableCreationStackTraces to false."

---

# 5. Backend frameworks

## 자료 27: Spring Boot 4.2 reference: virtual threads
- 출처: https://github.com/spring-projects/spring-boot/blob/v4.2.1/documentation/spring-boot-docs/src/docs/antora/modules/reference/pages/features/spring-application.adoc (section "Virtual threads") ; https://docs.spring.io/spring-boot/reference/features/task-execution-and-scheduling.html ; https://docs.spring.io/spring-boot/system-requirements.html
- 저자·날짜: Spring team; **Boot 4.2.1, released 2026-12-18**
- 신뢰성: 최상
- 핵심 주장: off by default. When `spring.threads.virtual.enabled=true` on Java 21+: Tomcat gets a `VirtualThreadExecutor`, Jetty has its own customizer; the auto-configured task executor becomes `SimpleAsyncTaskExecutor`; the scheduler becomes `SimpleAsyncTaskScheduler`; Kafka, RabbitMQ/AMQP and Redis auto-configurations also react (seen in source). Pool-size properties stop having an effect. Boot 4.2 needs Java 17+ and supports up to Java 27.
- 인용 가능한 구절:
  > "For the best experience, Java 24 or later is strongly recommended."
  > "If virtual threads are enabled, properties which configure thread pools don't have an effect anymore."
  > "One side effect of virtual threads is that they are daemon threads."
  > "To keep the JVM running in all cases, it is recommended to set the property spring.main.keep-alive to true."
  > "When virtual threads are enabled (using Java 21+ and spring.threads.virtual.enabled set to true) this will be a SimpleAsyncTaskExecutor that uses virtual threads."
- 함정: `SimpleAsyncTaskExecutor` is unlimited by default. Bound it with `spring.task.execution.simple.concurrency-limit` (in the Boot properties appendix; -1 = no limit) or `setConcurrencyLimit`. This limits the task executor, not Tomcat requests (inference: Tomcat uses its own `VirtualThreadExecutor`).

## 자료 28: Spring Framework 7.1 resilience: `@ConcurrencyLimit`
- 출처: https://docs.spring.io/spring-framework/reference/core/resilience.html
- 저자·날짜: Spring Framework 7.1.1 기준; the feature arrived in 7.0
- 신뢰성: 최상
- 인용 가능한 구절:
  > "Such limiting is particularly useful with Virtual Threads where there is generally no thread pool limit in place."
- 사용: `@ConcurrencyLimit(10)`; must be switched on with `@EnableResilientMethods`.

## 자료 29: Spring Framework reference: Kotlin coroutines
- 출처: https://docs.spring.io/spring-framework/reference/languages/kotlin/coroutines.html
- 저자·날짜: Spring Framework 7.1 기준
- 신뢰성: 최상
- 핵심 주장: `suspend` controllers and `Flow` returns work when `kotlinx-coroutines-core` and `kotlinx-coroutines-reactor` are on the classpath. Transactions go through **reactive** transaction management (`TransactionalOperator.executeAndAwait`, `Flow.transactional`). Trace ids need `PropagationContextElement` or `Hooks.enableAutomaticContextPropagation()`.
- 인용 가능한 구절:
  > "Transactions on Coroutines are supported via the programmatic variant of the Reactive transaction management."
  > "Without that, the current \"traceId\" will not be automatically prepended to logged statements from coroutines."
- 함정 1 (source v7.1.1, `CoroutinesUtils`): suspending controller functions start on `Dispatchers.Unconfined`, not on `IO`. A blocking JDBC call in a `suspend` controller blocks the calling thread; wrap it in `withContext(...)`.
- 함정 2 (source v7.1.1, `TransactionAspectSupport.invokeWithinTransaction`): suspending functions get special handling **only when the manager is a `ReactiveTransactionManager`** (R2DBC etc.). With a `PlatformTransactionManager` (JDBC/JPA), the ordinary path runs. That path wraps only the synchronous part and is bound to the thread. Inference from source: `@Transactional suspend fun` over JDBC may commit at the first suspension. The local machine did not test it; fact-checker should run it before the book states it.

## 자료 30: HikariCP: configuration, pool sizing, and the virtual-thread spin bug
- 출처: https://github.com/brettwooldridge/HikariCP ; https://github.com/brettwooldridge/HikariCP/wiki/About-Pool-Sizing (last edited 2021-12-07) ; https://github.com/brettwooldridge/HikariCP/issues/2398 ; https://github.com/brettwooldridge/HikariCP/pull/2402
- 신뢰성: 최상
- 핵심 주장:
  - Defaults: `maximumPoolSize` 10; `connectionTimeout` 30000 ms; `minimumIdle` = `maximumPoolSize`; `maxLifetime` 1800000 ms; `leakDetectionThreshold` 0 (off).
  - A small pool with threads waiting is the goal. Virtual threads do not change that; only the queue moves.
  - Pool-locking minimum: `Tn x (Cm - 1) + 1`. With virtual threads `Tn` is unbounded, so never hold one connection while asking for a second.
  - **Pinning was not the only trap:** HikariCP 7.0.2 spun on `Thread.yield()` when returning connections and saturated all carriers. Fixed in **7.1.0** (June 2026), the version Boot 4.2 manages.
- 인용 가능한 구절:
  > "You want a small pool, saturated with threads waiting for connections."
  > "connections = ((core_count * 2) + effective_spindle_count)"
  > "If you have 10,000 front-end users, having a connection pool of 10,000 would be shear insanity."
  > "calls to getConnection() will block for up to connectionTimeout milliseconds before timing out."
  > "all 6 carrier threads simultaneously running virtual threads that are all stuck in the exact same requite() yield-spin"
- 수치:
  - Wiki: response time ~100 ms to ~2 ms when only the pool size was reduced (Oracle Real-World Performance video; pool from 2048 to 96 connections).
  - PR #2402 (author's local harness, JDK 25.0.3, 2,000 virtual workers contending for 50 bag entries, 20 s): 7.0.2 = 6.66M borrows/s; patched = 11.63M borrows/s. Pool-only microbenchmark, no database.
- 주의: the wiki formula comes from the PostgreSQL project and predates common SSD use; the wiki says so itself. Use it as a starting point for a load test.

---

# 6. Production stories

## 자료 31: Netflix, "Java 21 Virtual Threads - Dude, Where's My Lock?"
- 출처: https://netflixtechblog.com/java-21-virtual-threads-dude-wheres-my-lock-3052540e231d (read through web.archive.org; the live site returned 403)
- 저자·날짜: Vadim Filanovsky, Mike Huang, Danny Thomas, Martin Chalupa; 2024-07-29. **Java 21 기준, 구버전 정보일 수 있음** (JEP 491 removed this pinning in JDK 24)
- 신뢰성: 최상
- 핵심 주장: Spring Boot 3 + Tomcat instances stopped serving while the JVM stayed up; sockets piled up in `closeWait`; `jstack` showed an idle JVM. `jcmd Thread.dump_to_file` showed thousands of blank virtual threads. On a 4-vCPU instance, 4 virtual threads were pinned inside `synchronized` (Brave `RealSpan.finish`) waiting for a `ReentrantLock`. A fifth, unpinned virtual thread had been signalled as next owner but had no carrier to run on.
- 인용 가능한 구절:
  > "The instances that experienced the issue simply stopped serving traffic even though the JVM on those instances remained up and running."
  > "It’s a variation of the classic deadlock problem, but instead of 2 locks we have one lock and a semaphore with 4 permits as represented by the fork-join pool."
  > "Despite some sharp edges as of Java 21, virtual threads largely deliver on their promise."
- 교정할 통념: the lock they waited on was a `ReentrantLock`. "Use ReentrantLock and you are safe" was not enough; the enclosing `synchronized` in a library did the pinning. The article gives no throughput numbers.

## 자료 32: IBM Open Liberty, "Java Virtual Threads: a Case Study" (수치 있음, 부정적 결과)
- 출처: https://www.infoq.com/articles/java-virtual-threads-a-case-study/
- 저자·날짜: Gary DeVal, Vijay Sundaresan, Rich Hagarty, Laura Cowen; 2024-07-11. Liberty 23.0.0.10, Temurin 21.0.1_12
- 신뢰성: 최상 (vendor performance team; benchmark apps, not live production traffic)
- 인용 가능한 구절:
  > "For some configurations, workloads had 10-40% lower throughput when using virtual threads than when using Liberty’s thread pool."
  > "The throughput on virtual threads was as low as 50-55% of the throughput on Liberty’s thread pool"
  > "we decided against replacing the Liberty thread pool with virtual threads for the time being"
- 수치 (분모: Liberty's self-tuning platform-thread pool):
  - CPU-heavy apps: 10-40% lower throughput.
  - `mp-ping` with 0.05-0.10 ms responses on **2 CPUs**, Linux 4.18: 50-55% of the pool's throughput; on Linux 5.14/6.2: 20-30% lower. Cause traced to ForkJoinPool and Linux scheduler interaction.
  - A few thousand threads: pool 2-3% faster, with about 10% less CPU.
  - Ramp-up under sudden load: virtual threads faster.
- 주의: JDK 21 era, and the baseline is an adaptive pool most applications do not have.

## 자료 33: Cashfree Payments, "7 Key Lessons from Using Java 21 Virtual Threads in Production"
- 출처: https://www.cashfree.com/blog/java-21-virtual-threads-lessons-production/
- 저자·날짜: Cashfree Payments engineering; 2025-07-01; Java 21 기준
- 신뢰성: 중상 (named company, few numbers)
- 핵심 주장: good fit for bank API calls that take 2-5 s; heap use rose clearly after replacing Tomcat threads, because stacks moved from native memory to the heap; concurrency was then bounded with a semaphore.
- 인용 가능한 구절:
  > "there’s a significant increase in heap memory usage after moving to Virtual Threads"
- 주의: no figure is given for the heap growth. It advises keeping a fixed pool for ThreadLocal caches, and it says Scoped Values came in Java 21 (they were preview then; final in 25).

## 자료 34: InfoQ, "Virtual Threads after JDK 24: What Changed for Production Java"
- 출처: https://www.infoq.com/articles/virtual-threads-after-jdk24
- 저자·날짜: Sandeep Bharadwaj; 2026-07-31; Temurin 25.0.3
- 신뢰성: 중 (useful thesis; **several statements failed my checks, see below**)
- 인용 가능한 구절:
  > "The main production risk has shifted from carrier-thread starvation to downstream-resource exhaustion."
  > "ThreadLocal caching silently stops caching under virtual threads."
- 수치 (author's benchmark: c7i.2xlarge, 8 vCPU, 500 users, 60 s): `ThreadLocal.withInitial` ran 200 times with platform threads and 443,267 times with virtual threads.
- **쓰지 말 것 / 검증에서 걸린 항목:**
  1. Throughput 3,594 to 7,426 req/s and p99 147 to 53 ms are given for an endpoint described as backed by a 300 ms delay. 500 closed-loop users with a 300 ms wait cannot exceed about 1,667 req/s, nor show p99 below 300 ms. The description and the numbers do not fit together. The ThreadLocal counts are unaffected.
  2. JDBC table (+147%) compares pool = 20 with pool = 50 and has a ~37% error rate on both sides, so it does not isolate virtual threads.
  3. It says `InheritableThreadLocal` is null in `StructuredTaskScope.fork()` children. **[LOCAL]** on JDK 25 and 27 the value **was inherited**.
  4. It says HikariCP had no virtual-thread fix merged as of mid-2026. PR #2402 was merged 2026-06-11 and shipped in 7.1.0.
  5. It lists local file I/O as pinning. JEP 444 describes it as capturing the carrier **with compensation** by the scheduler, which is different from pinning.

---

# 7. Testing and diagnosis

## 자료 35: Lincheck 4.0
- 출처: https://github.com/JetBrains/lincheck/releases/tag/lincheck-4.0 ; https://kotlinlang.org/docs/lincheck-guide.html (2026-08-15)
- 저자·날짜: JetBrains; **4.0, 2026-11-27**
- 신뢰성: 최상
- 핵심 주장: explores thread interleavings and prints the failing trace. **New in 4.0:** a relaxed Java Memory Model mode, so missing `@Volatile` and unsafe publication can now be found. `Lincheck.runConcurrentTest` serves both lambda and data-structure tests, configured by `LincheckSettings`.
- 인용 가능한 구절:
  > "Lincheck's model checker can now explore relaxed shared-memory behaviors allowed by the Java Memory Model."
  > "Lincheck handles the rest"
- **구버전 주의:** the group id moved from `org.jetbrains.kotlinx` (last 2.39) to `org.jetbrains.lincheck`; packages moved to `org.jetbrains.lincheck`. Most tutorials show the 2.x API (`ModelCheckingOptions().check(...)`).

## 자료 36: jcstress
- 출처: https://github.com/openjdk/jcstress
- 저자·날짜: OpenJDK; latest on Maven Central 0.16 (2023-02-27)
- 신뢰성: 최상
- 핵심 주장: runs actors millions of times and counts observed results; probabilistic. The easiest setup is the Maven archetype. Samples: `API_01_Simple`, plus JMM and Concurrency groups.
- 인용 가능한 구절:
  > "Most of the tests are probabilistic, and require substantial time to catch all the cases."
- 수치 (sample output in the source comment of `API_01_Simple`, `++v` from two actors): result `1, 1` (lost update) in 46,946,789 samples = 10.1%.

## 자료 37: async-profiler
- 출처: https://github.com/async-profiler/async-profiler ; docs/ProfilingModes.md
- 저자·날짜: **v4.6, 2026-10-19**
- 신뢰성: 최상
- 명령: `asprof -d 30 -f flamegraph.html <PID>`; `asprof -e wall -t -i 50ms -f result.html <PID>`; `asprof -e lock -t --lock 5ms -f result.html <PID>`.
- 인용 가능한 구절:
  > "option tells async-profiler to sample all threads equally every given period of time regardless of thread status: Running, Sleeping or Blocked."

## 자료 38: JUnit parallel execution
- 출처: https://docs.junit.org/6.1.3/writing-tests/parallel-execution.html
- 신뢰성: 최상 (JUnit 6.1.3 기준)
- 핵심 주장: tests run sequentially by default; opt in with `junit.jupiter.execution.parallel.enabled=true`. Running tests in parallel is not a concurrency test.
- Deterministic Java tests: use latches and barriers rather than `Thread.sleep` (JLS §17.3 quote in 자료 9), and Awaitility for asynchronous conditions.

---

# 예제용 기준표

Versions read from Maven Central metadata, GitHub releases and openjdk.org on **2026-12-24**.

| 도구 | 최신 안정 버전 (확인일 2026-12-24) | 핵심 설정·명령·시그니처 | 출처 |
|---|---|---|---|
| JDK (LTS) | 25 (local 25.0.5.1) | Final: virtual threads, scoped values. Preview: STS (JEP 505) | openjdk.org |
| JDK (latest) | 27, GA 2026-09-15 (local 27.0.1.1) | STS preview 7; `--enable-preview --release 27` | openjdk.org/projects/jdk/27 |
| JDK (next) | 28, planned GA 2027-03-09 | STS final (JEP 543) | openjdk.org/projects/jdk/28 |
| Kotlin / Gradle plugin | **2.5.0** (2026-12-02); 2.5.20-Beta1 exists | `kotlin("jvm") version "2.5.0"` | github.com/JetBrains/kotlin/releases |
| Gradle | 9.9.4 (2026-12-10) | `java { toolchain { languageVersion = JavaLanguageVersion.of(25) } }` (의역, not re-read today) | github.com/gradle/gradle/releases |
| kotlinx-coroutines | **1.11.0** (2026-05-08); 1.12.0-rc01 is pre-release | `org.jetbrains.kotlinx:kotlinx-coroutines-core:1.11.0`, also `-test`, `-slf4j`, `-reactor`, `-debug` | Maven Central |
| Spring Boot | **4.2.1** (2026-12-18); also 4.1.4, 4.0.11 | `spring.threads.virtual.enabled=true` (default false), `spring.main.keep-alive=true` (default false) | GitHub releases, properties appendix |
| Spring Framework | 7.1.1 | `@ConcurrencyLimit(10)` + `@EnableResilientMethods`; `PropagationContextElement()` | docs.spring.io |
| Boot 4.2 managed versions | Kotlin **2.4.21**, coroutines 1.11.0, JUnit 6.1.3, HikariCP 7.1.0, Micrometer 1.18.0, context-propagation 1.2.1, Awaitility 4.3.0 | To use Kotlin 2.5.0, override `kotlin.version` | Boot dependency-versions page (4.2.0), v4.2.1 `gradle.properties` |
| HikariCP | **7.1.0** (2026-06-14) | `spring.datasource.hikari.maximum-pool-size` (10), `connection-timeout` (30000), `leak-detection-threshold` (0) | Maven Central, README |
| JUnit | **6.1.3** (2026-08-07); 6.2.0-M1 pre-release; 5.x line at 5.14.5 | `org.junit:junit-bom:6.1.3` | GitHub releases |
| Lincheck | **4.0** (2026-11-27) | `testImplementation("org.jetbrains.lincheck:lincheck:4.0")` | GitHub releases, Maven Central |
| jcstress | **0.16** (2023-02-27) | `mvn archetype:generate -DinteractiveMode=false -DarchetypeGroupId=org.openjdk.jcstress -DarchetypeArtifactId=jcstress-java-test-archetype -DgroupId=org.sample -DartifactId=test -Dversion=1.0`; then `java -jar target/jcstress.jar` | README |
| Awaitility | 4.4.1 (Boot manages 4.3.0) | `org.awaitility:awaitility` | Maven Central |
| Turbine (Flow tests) | 1.2.1 (2025-06-11) | `app.cash.turbine:turbine` | Maven Central |
| JMH | 1.37 (2023-08-03) | `org.openjdk.jmh:jmh-core` | Maven Central |
| async-profiler | 4.6 (2026-10-19) | `asprof -e wall -t -i 50ms -f result.html <PID>` | GitHub |

### System properties and flags
| Key | Default | Note |
|---|---|---|
| `jdk.virtualThreadScheduler.parallelism` | available processors | set at startup; the MXBean can change it at run time |
| `jdk.virtualThreadScheduler.maxPoolSize` | 256 | source: `max(parallelism, 256)` |
| `jdk.tracePinnedThreads` | removed in JDK 24 | no effect on 25/27 |
| `java.util.concurrent.ForkJoinPool.common.parallelism` | see Javadoc | Javadoc discourages use; prefer `setParallelism` |
| `kotlinx.coroutines.io.parallelism` | max(64, cores) | `Dispatchers.IO` only; its views are elastic |
| `kotlinx.coroutines.debug` | off | adds coroutine id to thread names |

### API signatures (Kotlin, tag 1.11.0)
```kotlin
suspend fun <R> coroutineScope(block: suspend CoroutineScope.() -> R): R
suspend fun <T> withTimeout(timeout: Duration, block: suspend CoroutineScope.() -> T): T
suspend fun <T> withTimeoutOrNull(timeout: Duration, block: suspend CoroutineScope.() -> T): T?
suspend fun <T> runInterruptible(context: CoroutineContext = EmptyCoroutineContext, block: () -> T): T
fun <T> runBlocking(context: CoroutineContext = EmptyCoroutineContext, block: suspend CoroutineScope.() -> T): T
open fun limitedParallelism(parallelism: Int, name: String? = null): CoroutineDispatcher
fun ExecutorService.asCoroutineDispatcher(): ExecutorCoroutineDispatcher
fun <T> ThreadLocal<T>.asContextElement(value: T = get()): ThreadContextElement<T>
suspend inline fun <T> Mutex.withLock(owner: Any? = null, action: () -> T): T
suspend inline fun <T> Semaphore.withPermit(action: () -> T): T
```

### Diagnosis commands
```
jcmd <pid> Thread.print
jcmd <pid> Thread.dump_to_file -format=json <file>      # -overwrite to replace
jcmd <pid> Thread.vthread_scheduler
jcmd <pid> Thread.vthread_pollers
java -XX:StartFlightRecording:dumponexit=true,filename=recording.jfr Application
jfr print --events jdk.VirtualThreadPinned recording.jfr
```

---

# 통념과 어긋나는 사실 (저술 시 우선 확인)

1. Structured concurrency is **scheduled to be final in JDK 28** (2027-03-09), with the JDK 27 API unchanged. "Still in preview, may change" will date quickly.
2. "Avoid `synchronized` with virtual threads" is outdated from JDK 24. JEP 491 recommends `synchronized` where practical.
3. "Virtual threads need only a flag" is wrong: a pool library that spins (HikariCP 7.0.2) saturated all carriers without pinning.
4. `Dispatchers.IO.limitedParallelism(100)` can exceed 64 threads.
5. `withTimeout` around a blocking call can return a normal result long after the deadline.
6. `CompletableFuture.cancel(true)` does not interrupt. The small-container fallback of thread per task is gone since JDK 25.
7. Kotlin's `Mutex` is not reentrant, and `limitedParallelism(1)` is not a mutex.
8. JetBrains' own measurements found coroutines on virtual threads **slower** than `Dispatchers.Default` for non-blocking workloads.
9. Kotlin code can call the `StructuredTaskScope` preview without `--enable-preview`.
10. Netflix's stuck threads were waiting for a `ReentrantLock`, not for a monitor.

---

# 수집 한계
- 접근 실패: netflixtechblog.com returned 403 (used the web.archive.org copy of the same article). The exa search tool rejected its API key, so discovery used WebSearch only. dev.mysql.com, toss.tech and Helidon's Medium post were not readable.
- Production write-ups with trustworthy before/after numbers are scarce. The only measured, named-vendor case is IBM Liberty, on benchmark apps with JDK 21. No live-traffic throughput gain from a named company was verified.
- Excluded: DEV Community posts claiming Google and Amazon case studies (no verifiable source); vendor blogs quoting 2,400 vs 8,700 req/s (no method); Kakao Pay's coroutine/virtual-thread timing (https://tech.kakaopay.com/post/coroutine_virtual_thread_wayne/, Korean, small synthetic test).
- Not verified: `@Transactional suspend fun` over JDBC (read from source only); any quote from Java Concurrency in Practice beyond what JEP 491 cites.
- JDBC driver behaviour on virtual threads (pgjdbc, MySQL Connector/J) was not researched. No Spring application was run.
- Academic papers and community threads are left to the other researchers. GitHub issues here are used only as primary evidence of a bug or an official position.
