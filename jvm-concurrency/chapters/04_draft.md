# Chapter 4. Executors and the Queue You Didn't See

Most of us picture a thread pool as a bag of threads. You ask for one, use it, and put it back. It's more useful to picture a line of people with a few clerks at the front. You never touch the clerks. You join the line, and what happens next depends on how long it is, how many clerks are working, and what the shop does when the line reaches the door.

If you hold on to the picture of the line, the settings of a thread pool start to make sense, and so do the ways it fails. In Chapter 1 we saw a hundred requests share ten workers. Now we can open that up, and then use it to get the stay page down to 400 ms.

## Handing work to someone else

You could start a new thread for each supplier call. Creating a platform thread costs time and memory, though, and nothing would stop a busy server from creating thousands. An **executor** separates the two concerns. Your code describes *what* to do, as a task, and the executor decides *which thread* does it and when. An executor that keeps a set of threads and reuses them is a **thread pool**.

In Java, the interface is `ExecutorService`. You hand it a task with `submit`, which returns at once with a `Future`. A **future** is a claim ticket for a result that may not exist yet. Calling `get()` on it waits until the task is done and gives you the result, or throws if the task failed.

Here is the stay page again, rebuilt with a pool:

```java
// ExecutorStayPage.java
StayPage load(String hotelId) throws InterruptedException, ExecutionException {
    Future<Hotel> hotel = pool.submit(() -> catalog.find(hotelId));
    Future<Integer> score = pool.submit(() -> reviews.scoreTenths(hotelId));
    List<Future<Quote>> pending = new ArrayList<>();
    for (QuoteSupplier supplier : suppliers) {
        pending.add(pool.submit(() -> supplier.quote(hotelId)));
    }
    List<Quote> quotes = new ArrayList<>();
    for (Future<Quote> quote : pending) {
        quotes.add(quote.get());
    }
    return new StayPage(hotel.get(), score.get(), quotes);
}
```

The method has two halves. The first submits all five tasks without waiting for any of them, and the second collects the answers. Splitting one request into several concurrent calls like this is called a **fan-out**. The order of the halves matters. If you wrote `pool.submit(...).get()` on each line, every call would wait for the one before it, and you'd be back to a full second.

With a pool of ten threads, we get:

```text
stay page: 408 ms
best: Quote[supplier=cobalt, hotelId=h-42, cents=12900]
```

The page now takes as long as `cobalt`, just as the timeline in Chapter 1 promised. It needs no locks, either. Each task returns its own result, and only the calling thread touches the `quotes` list. Submitting a task happens-before the task runs, and the task happens-before `get()` returns, so the data is visible where it needs to be.

You could close the ticket here. But we chose that ten without thinking about it, so let's look inside the pool.

## A pool is a queue with workers

When all the threads in a pool are busy, new tasks wait in a queue. `ThreadPoolExecutor`, the class behind most Java pools, has three settings that decide how this goes: the **core** size, the **maximum** size, and the queue.

Try predicting what they do. The core size is 2 and the maximum is 8. You submit 16 tasks, and all of them get stuck. How many threads will there be? Many people say eight, reasoning that the pool grows when it's under pressure. We try it with two different queues. The first has no size limit and the second holds four tasks.

```java
// PoolGrowth.java
ThreadPoolExecutor pool =
        new ThreadPoolExecutor(2, 8, 30, TimeUnit.SECONDS, queue);
// ... 16 calls to pool.execute(...), counting the rejected ones

fill("unbounded queue:", new LinkedBlockingQueue<>());
fill("queue of 4:", new ArrayBlockingQueue<>(4));
```

The result:

```text
unbounded queue: threads=2 queued=14 rejected=0
queue of 4:      threads=8 queued=4 rejected=4
```

With the unlimited queue, the pool stayed at two threads while fourteen tasks waited. The maximum of 8 did nothing. The reason is the order in which the pool makes its decisions.

```mermaid
flowchart TD
    T["New task"] --> C{"Fewer than<br/>core threads?"}
    C -->|yes| N["Start a thread"]
    C -->|no| Q{"Room in<br/>the queue?"}
    Q -->|yes| W["Wait in the queue"]
    Q -->|no| M{"Fewer than<br/>max threads?"}
    M -->|yes| N2["Start an<br/>extra thread"]
    M -->|no| R["Reject"]
```
Figure 1. What a `ThreadPoolExecutor` does with a new task

The queue comes before the extra threads. The Javadoc says it plainly: "the Executor always prefers queuing a request rather than adding a new thread." Extra threads appear only when the queue is full, and a queue without a limit is never full. In the second run, two tasks went to the core threads and four into the queue. The next six forced the pool up to eight threads, and the last four were turned away.

### The long line hides the problem

This matters because of a very common line of code. `Executors.newFixedThreadPool(10)` gives you ten threads and an unlimited queue. When work arrives faster than ten threads can finish it, nothing fails. The line gets longer, the response times get longer with it, and the tasks in line hold on to memory. By the time anyone notices, the server may be working hard on requests whose guests left a minute ago.

A queue with a limit turns that slow decline into an event. When the queue is full and all threads are busy, `submit` throws a `RejectedExecutionException`. That looks like a worse outcome, but **rejection** is information. It tells you, at the moment it happens, that more is coming in than you can handle. You can answer with an HTTP 503, show the page without that supplier, or trigger an alarm.

To choose the limit, work backward from how long a task may reasonably wait. Say ten workers each take 100 ms per task, which is a hundred tasks per second. With a hundred tasks in the queue, the last one waits about a second before it even starts. If a second is too long, the queue is too long.

For a pool that lives as long as the application, then, it's worth spelling out the choices:

```java
ThreadPoolExecutor pool = new ThreadPoolExecutor(
        20, 20, 0, TimeUnit.SECONDS,
        new ArrayBlockingQueue<>(100),
        Thread.ofPlatform().name("supplier-", 0).factory(),
        new ThreadPoolExecutor.AbortPolicy());
```

There are twenty threads and a line of at most a hundred. `AbortPolicy` is the default behavior, throwing on overflow, and naming it shows the reader that it's on purpose. The thread factory on the line above it gives the threads names: `supplier-0`, `supplier-1`, and so on. You'll be grateful for them the first time you read a thread dump.

## How many threads?

Now back to that ten. A good number depends on what the tasks do, so we ask the first of our four questions: what waits?

For CPU work, use about as many threads as there are processor cores. A core can run one thread at a time. Extra threads only take turns, and switching between them costs a little each time.

For work that waits, a thread spends most of its life idle, so you can afford many more. Brian Goetz gave a rule of thumb in 2002 that still holds for pools of platform threads. If a task spends WT waiting and ST computing, a machine with N cores needs about N × (1 + WT/ST) threads to stay busy.

Let's try it. On an 8-core machine, a task waits 90 ms for a database and computes for 10 ms. The formula gives 8 × (1 + 90/10) = 80 threads. Little's law from Chapter 1 lets us check. Eighty threads finishing a 100 ms task each make 800 tasks per second. Every task needs 10 ms of CPU, so that's 8 seconds of CPU time per second, which is what eight cores provide.

For supplier calls that compute almost nothing, the formula gives a huge number, and this is where it stops being helpful. It tells you what would keep *your* processors busy. It knows nothing about the other side. If a supplier accepts only a few calls at a time, or your database has twenty connections, eighty threads will just move the line from your queue to theirs.

So treat the formula as a starting point. Count how many calls each request makes, too. A stay page uses five threads at once, so our pool of ten can serve two pages at full speed, and the third waits. Then compare with the limits downstream, measure under realistic load, and adjust.

### Don't wait for your own pool

One sizing mistake can't be fixed by tuning. Suppose the requests themselves run in a pool, and each one submits its supplier calls to that same pool and waits for them. Under load, every thread holds a request that is waiting for a supplier call, and every supplier call is in the queue waiting for a thread. Nothing moves again.

It's a deadlock like the one in Chapter 3, except that the scarce thing is a thread and not a lock. The rule is simple: a task shouldn't wait for another task in the same limited pool. Give the two layers separate pools.

## Stopping politely

Threads in a pool don't disappear when your method returns. Somebody has to shut the pool down. `ExecutorStayPage` does it with try-with-resources:

```java
// ExecutorStayPage.java
try (ExecutorService pool = Executors.newFixedThreadPool(10)) {
    ExecutorStayPage page = new ExecutorStayPage(suppliers, pool);
    // ... load the page and print the result
} // close() waits here for whatever is still running
```

`ExecutorService` has had a `close()` method since JDK 19. It stops accepting new tasks and then waits until every submitted task has finished. That's tidy, and it has a sharp edge: there's no time limit. If a task never ends, `close()` never returns.

For a pool that belongs to the whole application, you usually want a limit on your patience:

```java
pool.shutdown();
if (!pool.awaitTermination(10, TimeUnit.SECONDS)) {
    pool.shutdownNow(); // interrupts the workers, drops the queue
}
```

`shutdown()` closes the door, `awaitTermination` gives the people inside ten seconds, and `shutdownNow()` asks them to leave.

### An interrupt is a request

"Asks" is the right word. Java has no safe way to kill a thread. What it has is **interruption**: one thread sets a flag on another that means "please stop." If the other thread is in a blocking call such as `sleep` or `get()`, that call ends early with an `InterruptedException`. If it's busy computing, nothing happens unless the code checks the flag.

This is why the exception deserves better than an empty `catch` block. Throwing it clears the flag, so if you swallow it, the request to stop is lost and the thread carries on as if no one had asked. When you can, let the exception travel up, as `load` does. When you can't, because you're inside a `Runnable` for example, set the flag again:

```java
// PoolGrowth.java
try {
    release.await();
} catch (InterruptedException e) {
    Thread.currentThread().interrupt();
}
```

Code further up can then still find out that it was asked to stop. Kotlin needs a little extra attention here. It has no checked exceptions, so the compiler won't remind you that a call can be interrupted.

## When a supplier fails

So far, all five calls have succeeded. Let's take `birch` down. In this variant it throws a `SupplierException` after 100 ms. For now, Nightjar's product decision is strict: if one supplier fails, the whole page fails. At the moment of failure, only the catalog has answered. The reviews, `aurora`, and `cobalt` are still running.

Our fake suppliers keep count of what happened to their calls, so we can look at `cobalt` twice: when the caller gets its exception, and again after the pool has closed. (We've cut two counters that don't matter here.)

```text
stay page: 158 ms
caller got: nightjar.common.SupplierException: birch is down
cobalt when the caller left: CallStats[started=1, completed=0, interrupted=0, ...]
cobalt after close():        CallStats[started=1, completed=1, interrupted=0, ...]
```

Two things here should bother us.

The first is the time. `birch` failed at 100 ms, but the caller found out at 158 ms. The loop calls `get()` on the futures in order, and `aurora` comes first. Until `aurora` had answered at about 150 ms, nobody looked at `birch`. If the order were different and `cobalt` came first, the page would wait 400 ms to report a failure that had happened long before.

The second is `cobalt`. When the caller left, its call was started and not completed. After `close()`, it's completed, and `interrupted` is 0. So the call ran to the end, used a thread and a connection for 400 ms, and delivered a quote to a future that nobody would ever read.

We'll call this an **orphaned task**: work that keeps going after the code that wanted it has gone. One orphan is harmless. But think of a bad afternoon when `birch` fails on every request. Each guest gets an error quickly, presses reload, and leaves another `cobalt` call behind. The pool fills with work for people who aren't there, and new guests wait behind it.

You can patch this by hand. Catch the exception, call `cancel(true)` on every other future, and the pool interrupts those tasks. But you have to remember it in each fan-out you write, and it doesn't cure the late discovery, because the loop still looks at one future at a time.

## A pool for work that splits

There's one more executor you should recognize. `ForkJoinPool` is made for CPU work that divides into pieces, such as summing a huge array. A task splits itself in two, the halves split again, and small pieces are computed directly. Parallel streams run on it by default.

Instead of one shared queue, each worker has its own. A worker takes tasks from one end of its own queue, and when it runs out, it takes one from the opposite end of another worker's. This is called **work stealing**. Doug Lea, who designed the framework, explained in 2000 why the ends differ: it "reduces contention by having stealers operate on the opposite side of the deque as owners." (A *deque* is a queue you can use from both ends.)

The most common mistake is splitting too far, until managing the tasks costs more than the work in them. Mattias De Wael and his colleagues looked at 120 open-source Java projects that used the framework in 2014. In 55 of them they found an explicit threshold for when to stop splitting, and in 54 they found none.

For a backend developer, the practical advice is short. Use it for heavy calculations on data you already have in memory, and keep blocking calls out of it. A few workers, about one per core, are shared by everything that uses the common pool, and Chapter 5 will show how easily your code ends up there without your asking.

## Who told cobalt to stop?

Look back at the four questions. We know what waits, and we've stopped it from waiting in line. The tasks share nothing. We've found the scarce thing, threads, and put a visible limit on the queue in front of them. The fourth question is still open.

The caller of `load` has its answer after 158 ms and has moved on. Somewhere in the pool, `cobalt` is still working on a quote for a page that no longer exists. The pool knows about five tasks. It doesn't know that they belonged together, that one of them failed, or that the reason for the others is gone. Nothing in our code says so either.
