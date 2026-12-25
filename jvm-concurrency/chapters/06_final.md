# Chapter 6. Virtual Threads: Cheap Waiting

Take 10,000 tasks that each sleep for one second. Run them on a pool of 200 threads and you finish 200 tasks per second. Give each task its own virtual thread instead and, after warming up, you finish about 10,000 per second.

Those figures come from JEP 444, the document that introduced virtual threads. They're an illustration rather than a benchmark, and you can check the first one with Little's law from Chapter 1: 200 workers, one second each, 200 tasks per second. The second figure follows from the same arithmetic. With 10,000 workers, the law gives you 10,000 per second.

So the tasks themselves are no faster. Each still takes one second. What changed is that we could afford 10,000 workers. Why couldn't we before, and what can we do with that now?

## Why Threads Were Expensive

For most of Java's history, a thread was a wrapper around a thread of the operating system. The JDK now calls this kind a **platform thread**. Each one reserves memory for its stack, and the operating system has to schedule it. A few hundred are fine. Tens of thousands usually aren't.

That's why we have thread pools, and why Chapter 4 spent so long on their size. It's also why a different style of server programming grew up, one that never blocks a thread and handles waiting through callbacks and events. The usual argument was that threads don't scale.

In 2003, Rob von Behren, Jeremy Condit, and Eric Brewer argued that this blamed the wrong thing: "the weaknesses of threads are artifacts of specific threading implementations and not inherent to the threading paradigm." Threads were a good way to write servers. The implementations were expensive.

A **virtual thread** is a cheaper implementation of the same idea. It's a `java.lang.Thread`, it runs ordinary Java code, and it has a stack trace, an interrupt flag, and a name if you give it one. But it doesn't own an operating system thread. The JDK keeps its stack in the heap and schedules it by itself. Virtual threads have been a final feature since JDK 21.

You can start one directly with `Thread.ofVirtual().start(task)`. In a backend you'll more often use an executor that starts a new one for each task you submit. This program runs the same waiting task on a fixed pool and on such an executor.

```java
// ManyWaits.java
static void run(String label, ExecutorService executor, int tasks,
        Callable<?> task) throws Exception {
    Console.timed(label, () -> {
        try (executor) {
            for (int i = 0; i < tasks; i++) {
                executor.submit(task);
            }
        } // close() waits for every task
        return null;
    });
}
// ...
Callable<?> wait = () -> { Thread.sleep(100); return null; };
run("200 platform threads",
        Executors.newFixedThreadPool(200), 10_000, wait);
run("one virtual thread per task",
        Executors.newVirtualThreadPerTaskExecutor(), 10_000, wait);
```

Notice that the task is the plainest blocking code there is, and that `run` can't tell which kind of thread it's using. Both arguments are an `ExecutorService`. Here is one run on one laptop.

```
200 platform threads: 5188 ms
one virtual thread per task: 138 ms
```

Little's law predicts the first line. Ten thousand tasks on 200 workers make 50 rounds of 100 ms, or 5 seconds. In the second case there's only one round, plus the cost of creating 10,000 threads.

## Carriers, Mounting, and Unmounting

A virtual thread still needs a real thread to execute its instructions. The JDK keeps a small set of platform threads for this purpose, and each of them is called a **carrier thread**, or carrier for short. By default there are as many as the machine has processors.

When a virtual thread has something to compute, the scheduler puts it on a carrier. We say the virtual thread is **mounted**. When it blocks, for example in `Thread.sleep`, on a socket read, or while waiting for a lock, the JDK saves its stack to the heap and takes it off the carrier. That's called **unmounting**. The carrier immediately picks up another virtual thread. When the sleep ends or the data arrives, our thread is queued to be mounted again, on any carrier that happens to be free.

```mermaid
flowchart LR
  subgraph W["Waiting, unmounted (heap)"]
    V4["request 4"]
    V5["request 5"]
    V6["hundreds more"]
  end
  subgraph C["Carriers (one per processor)"]
    C1["carrier 1: request 1"]
    C2["carrier 2: request 2"]
  end
  W -->|"ready again: mount"| C
  C -->|"blocks: unmount"| W
```
Figure 1. Many virtual threads share a few carriers and leave them while they wait

You can watch it happen. A virtual thread's `toString()` includes the carrier it's mounted on, so this task records its own description before and after a sleep. The program runs 1,000 of them and prints the first few.

```java
// CarrierWatch.java
executor.submit(() -> {
    String before = Thread.currentThread().toString();
    Thread.sleep(100);
    String after = Thread.currentThread().toString();
    carriers.add(carrier(before));
    carriers.add(carrier(after));
    // ...
});
```

```
VirtualThread[#26]/runnable@ForkJoinPool-1-worker-1  ->  worker-10
VirtualThread[#28]/runnable@ForkJoinPool-1-worker-2  ->  worker-1
VirtualThread[#31]/runnable@ForkJoinPool-1-worker-3  ->  worker-3
1000 virtual threads ran on 10 carriers (10 processors)
```

Thread 26 went to sleep on worker 1 and woke up on worker 10. Thread 31 happened to return to the carrier it had left. Your code doesn't notice either way: local variables are intact, and `Thread.currentThread()` is still the same virtual thread. All 1,000 threads managed with ten carriers because at almost any moment nearly all of them were asleep.

The name `ForkJoinPool-1` may remind you of Chapter 5. The scheduler is a `ForkJoinPool`, but a separate one from the common pool.

Two properties of virtual threads can surprise you. They are always daemon threads, so they don't keep the JVM alive. A `main` method that starts one and returns will exit without waiting for it. And JEP 444 notes that "The scheduler does not currently implement time sharing for virtual threads." The operating system will pause a platform thread that has computed for too long. Nothing does that for a virtual thread, so one that never blocks keeps its carrier until it's done.

## Scale, Not Speed

That last point explains where virtual threads don't help. We can give the same program a different task, one that does arithmetic in a loop and never waits, and submit it 1,000 times. The machine has ten processors.

```
10 platform threads: 2550 ms
one virtual thread per task: 2598 ms
```

There's no gain, and we shouldn't expect one. Ten processors can do ten things at once. A thousand threads that all want to compute just stand in line for them. The small gap between the two numbers doesn't mean anything either, coming from one run on one laptop.

JEP 444 puts it this way: "Virtual threads are not faster threads — they do not run code any faster than platform threads. They exist to provide scale (higher throughput), not speed (lower latency)."

So a single request isn't faster because it runs on a virtual thread. A supplier that takes 400 ms still takes 400 ms. Fanning out the five calls made the stay page faster in Chapter 4, and that works with either kind of thread. What virtual threads improve is how many of those requests a server can keep waiting at the same time.

Two conditions tell you whether your service stands to gain. The work must be mostly waiting, and there must be a lot of it at once. How much is a lot? The official sources give different thresholds. JEP 444 says the number of concurrent tasks should be "more than a few thousand." Oracle's guide for JDK 27 offers a rule of thumb: "if your application never has 10,000 virtual threads or more, it is unlikely to benefit from virtual threads."

Neither is a measurement of your service. You can estimate that yourself with Little's law. A service that receives 500 requests per second and spends 200 ms on each has about 100 requests in progress. A pool of 200 threads already covers that, and virtual threads would have little to add. If a slow partner API stretches each request to 5 seconds, the same traffic means 2,500 requests in progress, and the pool of 200 becomes the bottleneck.

Large numbers aren't the only reason to like virtual threads. They also let you stop calculating pool sizes for work that only waits. But that's a gain in simplicity, and it's good to be honest about which of the two you're after.

## One Thread per Task

Using virtual threads well mostly means writing simple code. Start one per task, block when you need to wait, and let the thread end with the task.

For the stay page, the change is one line. The page from Chapter 4 receives its `ExecutorService` from outside, so we pass `Executors.newVirtualThreadPerTaskExecutor()` instead of a fixed pool. There's no pool size to choose and no queue to overflow, and the code that calls the suppliers stays as it is.

Don't put virtual threads in a pool. Pools exist to share something expensive, and as JEP 444 says, "virtual threads are not expensive so there is never a need to pool them." A fixed pool with a virtual thread factory gives you the old limit back and hides it well. If you want the limit, there's a better way to express it, and Chapter 7 is about that.

It also helps to remember what moves to virtual threads and what doesn't. The Oracle guide says that "it's tasks that need to be converted." Replacing 200 pooled platform threads with 200 virtual ones changes little. Giving every request and every outgoing call its own thread changes how much can wait at once.

And the thread at the top doesn't decide where everything below it runs. In the last line of a Chapter 5 program, a virtual thread starts a parallel stream, and we print the platform threads that helped with it.

```
parallel stream started in a virtual thread also uses:
    [ForkJoinPool.commonPool-worker-N]
```

The virtual thread started the work, but the stream splits it over the common pool. A `supplyAsync` without an executor does the same thing. If your request handler is virtual and the code inside it is an asynchronous pipeline, most of the waiting may be happening somewhere else, and changing the handler's thread will bring you very little.

## Pinning, Then and Now

Search for virtual threads online and you'll find a warning: replace every `synchronized` with `ReentrantLock`, or your service will stall. That advice was right for a while. For current JDKs it's out of date, and it's useful to know why.

Unmounting has to be possible for the scheme to work. A virtual thread that blocks but can't leave its carrier is called **pinned**, and the condition is called **pinning**. A pinned thread occupies a carrier while it waits. With only as many carriers as processors, a few pinned threads can leave nothing for the rest.

Through JDK 23, blocking inside a `synchronized` block pinned the thread. This program shows the effect. It has no shared lock and therefore no competition. Every task locks an object of its own and sleeps.

```java
// PinningDemo.java
for (int i = 0; i < 40; i++) {
    Object ownLock = new Object(); // nobody competes for it
    executor.submit(() -> {
        synchronized (ownLock) {
            Thread.sleep(500);
        }
        return null;
    });
}
```

We ran the same file on two JDKs.

```
JDK 21, 10 processors: 40 tasks of 500 ms took 2022 ms
JDK 25, 10 processors: 40 tasks of 500 ms took 515 ms
```

On JDK 21, each sleeping task held its carrier. Ten carriers could take ten tasks at a time, so 40 tasks needed four rounds of 500 ms. On JDK 25, every task unmounted, and all 40 slept together.

The fix is JEP 491, which arrived in JDK 24. JDK 25 is the first long-term support release that has it. From there on, a virtual thread can block in `synchronized` or in `Object.wait()` and still leave its carrier. If you run JDK 25, choose between `synchronized` and `ReentrantLock` for the reasons in Chapter 3, and leave working `synchronized` code alone.

### A Stall on JDK 21

The best-known story about pinning comes from Netflix, whose engineers described it in July 2024. It concerns Java 21. Some of their Spring Boot instances stopped answering while the JVM stayed up. On a machine with four virtual CPUs, four virtual threads were pinned: each was inside a `synchronized` section of a tracing library, waiting for a `ReentrantLock`. A fifth virtual thread was next in line for that lock. It wasn't pinned, but it needed a carrier to run on, and all four were taken. Nobody could move.

The authors called it "a variation of the classic deadlock problem, but instead of 2 locks we have one lock and a semaphore with 4 permits as represented by the fork-join pool." Notice which lock they were waiting for. It was a `ReentrantLock`, the one people were told to switch to. The pinning came from the `synchronized` section around it, and JEP 491 removed that cause.

### What Still Pins

JEP 491 promised to eliminate "nearly all cases" of pinning, and "nearly" is there for a reason. A thread is still pinned if it blocks while a native method is on its stack, for instance when native code calls back into Java. It's pinned if it blocks while a class is being loaded, or inside a static initializer. On JDK 25 it's also pinned while it waits for another thread to finish a static initializer. JDK 26 removed most of that last case.

The JEP expects these cases to "rarely cause issues." They can still matter in a container with one or two processors, because then there are only one or two carriers to lose. Chapter 13 shows how to have the JVM report pinning, so you don't need to guess.

Reading files is a separate matter. Many file operations don't unmount the thread either, but the scheduler makes up for them by adding carriers temporarily.

## When It Didn't Pay Off

Success stories are easy to find, so here is a careful report that went the other way. In July 2024, engineers from IBM's Open Liberty team published a comparison on InfoQ. They set virtual threads on JDK 21 against Liberty's own thread pool, which adjusts its size automatically. For CPU-heavy work, throughput was 10-40% lower with virtual threads in some configurations. With thousands of threads waiting, the two were close, and the pool was 2-3% ahead. Virtual threads did win one round: they reacted faster when load arrived suddenly.

The team "decided against replacing the Liberty thread pool with virtual threads for the time being." Keep the comparison in mind, though. Their baseline was a pool that tunes itself, and most applications have a pool whose size somebody picked once. They also tested benchmark applications on JDK 21, before JEP 491.

What we can take from the report is a habit. Know what your current setup is before you replace it, and measure your own service before and after.

### Key Points

- A virtual thread is an ordinary `Thread` that leaves its carrier while it waits. There are about as many carriers as processors.
- Virtual threads let more work wait at the same time. They don't make a single request or a calculation faster.
- Start one virtual thread per task, write plain blocking code, and don't pool the threads.
- Since JDK 24, blocking in `synchronized` no longer pins. Native frames, class loading, and class initialization still can.

## A Prediction

Suppose the measurement looks promising and we switch Nightjar over. Until now, a pool of 200 threads stood between incoming requests and everything behind them. A 201st request waited in the queue, whether we'd planned it that way or not.

Tomorrow that pool is gone, and 5,000 requests can be in progress at once. Before you turn the page, write down one line: which part of the system will complain first?
