# Chapter 7. The Bottleneck Moves

In October 2023, a developer who goes by XcrigX joined a discussion on the HikariCP project about virtual threads. HikariCP is a widely used database connection pool, and the question was how it would behave once applications stopped using platform threads. The comment described a side effect that few people had thought about:

> In previous multi-threaded usages involving Hikari, there was likely a threadpool of platform threads which effectively throttled the number of requests to the connection pool. If applications simply switch from a fixed threadpool to virtual threads this throttling goes away.

If you wrote down a prediction at the end of Chapter 6, compare it with this. The threads had been doing a second job. They ran our code, and because there were only so many of them, they also protected whatever our code was calling. Remove the shortage and you remove the protection.

## The Limit Nobody Wrote Down

Nightjar's cheapest supplier has a rule: cobalt accepts at most ten calls at a time, and it rejects the eleventh immediately. Suppose the service used a pool of ten threads for supplier calls. Nobody would ever have seen a rejection, and quite possibly nobody on the team would remember that the rule exists.

Now we move those calls to virtual threads. The program below sends 200 calls to cobalt, each on a virtual thread of its own. For the experiments in this chapter, cobalt takes 50 ms to answer instead of its usual 400 ms.

```java
// SupplierOverload.java
static Quote unlimited(FakeSupplier cobalt) throws InterruptedException {
    return cobalt.quote("h-42");
}
```

Each task counts what happened to its call, and the program prints the totals.

```
no limit:              ok=10 rejected=190 gaveUp=0 maxConcurrent=10, 62 ms
```

Ten calls succeeded and 190 were turned away. Our side ran perfectly: 200 threads started at once, exactly as asked. And the whole thing took only 62 ms, so a dashboard that shows nothing but response times would call this a good day.

A real supplier may not be so polite. It might slow down, block our API key, or fall over. In each case the cause is the same. We removed a limit we didn't know we had.

The tempting reaction is to go back to a pool of ten threads for cobalt. That works, but it states the rule in a roundabout way. The rule is about cobalt, and we'd be writing it down as a fact about threads.

## Put the Limit Next to the Resource

What we need is something that counts to ten. The JDK has had it for a long time. A `Semaphore` holds a number of permits. `acquire()` takes one, waiting if none is free, and `release()` gives it back. With ten permits, at most ten threads can be between those two calls.

A rule about how many operations may be in progress at once is called a **concurrency limit**. Here is cobalt's.

```java
// SupplierOverload.java
private static final Semaphore cobaltPermits = new Semaphore(10);

static Quote limited(FakeSupplier cobalt) throws InterruptedException {
    cobaltPermits.acquire();
    try {
        return cobalt.quote("h-42");
    } finally {
        cobaltPermits.release();
    }
}
```

The shape is the same as the `ReentrantLock` code in Chapter 3. The `finally` block matters just as much: a permit that isn't released after an exception is gone for good, and after ten such failures no call gets through. Also note that `acquire()` stands outside the `try`. If the thread is interrupted while waiting, it never received a permit, and it shouldn't release one.

```
semaphore:             ok=200 rejected=0 gaveUp=0 maxConcurrent=10, 1088 ms
```

All 200 calls succeed. It takes about a second, and Little's law says it must: ten calls at a time, 50 ms each, comes to 200 calls per second. No setting on our side can improve on that, because it's cobalt's capacity. The virtual threads that wait for a permit are cheap, so waiting for it is no longer a problem in itself.

Use one semaphore per resource. Aurora and birch have their own rules, so they get their own permits, and a slow day at cobalt won't hold up calls to the others. Keep the semaphore inside the class that talks to the supplier, so that no caller can forget it. If two different classes call cobalt, they need to share one.

The limit covers one process only. If four instances of Nightjar run side by side, each with ten permits, cobalt can see 40 calls. You then have to divide the ten among the instances or enforce the limit somewhere they all pass through.

One more distinction, because suppliers' documentation often blurs it. A **rate limit** is a rule about how many calls may start per second. A semaphore doesn't enforce that. With our ten permits and 50 ms per call we start 200 calls each second, and if cobalt became twice as fast, we'd start 400. If your supplier's contract says "100 requests per second," you need a rate limiter, usually from a library.

## Don't Wait Forever

We've replaced rejections with waiting. Look at the last of those 200 calls, though. It spent about a second in line for an answer that takes 50 ms. If a new batch of 200 arrives every half second, the line grows without end.

This is Chapter 4's unbounded queue in a new place. The queue is now made of virtual threads parked in `acquire()`. They're cheap, but each holds its stack and everything its request has loaded so far, and behind each one a person is watching a page load. A line that grows is still a failure. It just takes longer to show.

So we decide how long a permit is worth waiting for. `tryAcquire` with a timeout returns `false` if none becomes free in time.

```java
// SupplierOverload.java
static Quote limitedWithPatience(FakeSupplier cobalt)
        throws InterruptedException, TimeoutException {
    if (!cobaltPermits.tryAcquire(300, TimeUnit.MILLISECONDS)) {
        throw new TimeoutException("no permit for cobalt within 300 ms");
    }
    try {
        return cobalt.quote("h-42");
    } finally {
        cobaltPermits.release();
    }
}
```

```
semaphore, 300 ms max: ok=60 rejected=0 gaveUp=140 maxConcurrent=10, 324 ms
```

In 300 ms there's room for six rounds of ten calls, so 60 succeed. The other 140 give up. Refusing some work early so that the rest can finish in reasonable time is called **load shedding**.

It can feel wrong to turn away 140 calls that the previous version served. But compare what the callers got. With unlimited waiting, some of them received an answer after a full second, and under steady load the next batch would wait longer still. With a time limit, every caller knows where they stand within about 300 ms. The page can leave out cobalt's price, as we did in Chapter 5, or it can ask the traveler to try again.

How long should the patience be? Start from the deadline of the whole operation. The time spent waiting for a permit and the time spent on the call have to fit inside it together. A page that promises an answer in 300 ms can't spend all 300 waiting for permission to ask.

Compare the three runs side by side and you can see that cobalt never worked on more than ten calls at once. In each of them the extra demand had to go somewhere. It was rejected by the supplier, or it waited in our memory, or we turned it away. We can choose among these. We can't choose to have no line at all.

## What About the Database?

The other scarce resource in most backends is the database connection. Should we put a semaphore in front of that too?

Oracle's guide to virtual threads says there's no need: "Database connection pools themselves serve as a semaphore. A connection pool limited to ten connections would block the eleventh thread attempting to acquire a connection." The pool already does what our `cobaltPermits` does.

People who run services sometimes see it differently. With the old thread pool gone, thousands of requests can pile up at the connection pool, wait until its timeout, and fail together. A commenter on Hacker News, cogman10, suggested in 2023 that with virtual threads "something like a blocking queue or semaphore is likely a better choice" for limiting concurrency. XcrigX, whose comment opened this chapter, pointed out the cost. If data access is spread over many places, wrapping each one in a `try`/`finally` gets ugly.

The two sides are answering different questions. One asks how many queries may run at once, and there the connection pool is the answer. Adding a semaphore with the same number gives you two limits to keep in step and nothing in return. The other asks how many requests we should let in when the database can't keep up. That's a decision about the entrance to the service, and it's best made once, near the entrance, for the whole request.

Our approach in this book is to let the connection pool limit the queries, give it a short timeout so that waiting requests fail early, and treat admission as a separate decision. Chapter 12 sets the actual numbers in the Spring Boot version of Nightjar.

## The Cache That Stopped Caching

Limits weren't the only thing tied to the old thread pool. Look for `ThreadLocal` in an older codebase and you'll often find something like this: a buffer or a formatter that's expensive to create and unsafe to share, so each thread keeps its own.

```java
// ThreadLocalCache.java
ThreadLocal<byte[]> buffer = ThreadLocal.withInitial(() -> {
    created.incrementAndGet();
    return new byte[64 * 1024];
});
try (executor) {
    for (int i = 0; i < 1_000; i++) {
        executor.submit(() -> buffer.get().length);
    }
}
```

The program runs 1,000 tasks on each kind of executor and counts how many buffers were created.

```
pool of 10 threads:          10 buffers
one virtual thread per task: 1000 buffers
```

With ten pooled threads, ten buffers serve all 1,000 tasks. A virtual thread runs one task and ends, so every task finds an empty slot and fills it. The code is still correct. It just isn't a cache anymore.

Sandeep Bharadwaj measured the same effect under load for an InfoQ article in July 2026. In a 60-second test with 500 simulated users, the initializer ran 200 times on platform threads and 443,267 times on virtual threads. His summary was that "ThreadLocal caching silently stops caching under virtual threads." The word to notice is "silently." No error appears. You see more allocation and more garbage collection, and you wonder why.

What should replace such a cache depends on the object. If an immutable equivalent exists, share a single instance, as you can with `DateTimeFormatter` instead of the older `SimpleDateFormat`. If the object is cheap to create, create it each time and delete the `ThreadLocal`. If it's truly expensive and can't be shared, keep a small pool of them, which is again a limit that belongs to the resource.

Using a `ThreadLocal` to carry context, such as the current user or a request id, still works with virtual threads. Chapter 8 has an alternative for that.

## Libraries Had Assumptions Too

Your own code isn't the only code that was written when threads were few. HikariCP itself gives us a good example, and it had nothing to do with pinning.

When a connection was returned to the pool in version 7.0.2, the code could spin for a moment, calling `Thread.yield()` in a loop until a waiting thread took the connection. With platform threads that was a sensible trick. With virtual threads, the waiting thread might need a carrier to come and collect the connection, while the carriers were busy with threads that were spinning.

In April 2026, a user reported thread dumps with "all 6 carrier threads simultaneously running virtual threads that are all stuck in the exact same requite() yield-spin." The report came from JDK 21, but the loop has nothing to do with `synchronized`, which is all that JDK 24 fixed. HikariCP changed the code, and version 7.1.0, released in June 2026, contains the repair. Spring Boot 4.2 manages that version by default.

You don't have to audit every dependency for loops like this one. Before you switch, check that the libraries that hold your scarce resources are up to date: the connection pool, the HTTP client, the messaging client. Read their release notes for the words "virtual threads."

## The Same Line in a Different Place

Before you turn on virtual threads in a service, make a short list. Write down each thing the service calls or shares, such as a supplier, a database, a disk, or a large block of memory. Next to each, write how many uses it can stand at once and where that number is enforced. For Nightjar, the first line reads "cobalt, 10, semaphore in the supplier client." Any row where the last column is empty, or says "the thread pool," needs work before you go on.

Figure 1 shows what the list is for.

```mermaid
flowchart TB
  subgraph A["After: limits at each resource"]
    direction LR
    R2["requests"] --> T2["a virtual thread each"]
    T2 --> L1["10 permits"] --> S2["cobalt"]
    T2 --> L2["connection pool"] --> D2["database"]
  end
  subgraph B["Before: one limit for everything"]
    direction LR
    R1["requests"] --> L0["thread pool"]
    L0 --> S1["cobalt"]
    L0 --> D1["database"]
  end
  B ~~~ A
```
Figure 1. The limit moves from the thread pool to the resources behind it

In the "before" part, requests line up for a thread. The thread pool is a limit on everything at once, chosen without any particular resource in mind. In the "after" part, they line up for cobalt or for a connection, and each line has a length and a patience that somebody chose.

The line itself was there all along. Cobalt could never serve more than ten callers at a time, and our waiting never changed that.
