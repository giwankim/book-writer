# Chapter 5. Composing Results with CompletableFuture

Which thread runs the method `where()` in this code?

```java
// FutureSurprises.java
CompletableFuture<String> slow = CompletableFuture.supplyAsync(() -> {
    pause(50);
    return "done";
}, pool);
slow.thenApply(x -> where());
```

There are two plausible answers: the thread that called `thenApply`, or a thread from `pool`. Both are possible, and nothing on that last line tells you which one you'll get. If `slow` has already finished when `thenApply` is called, the calling thread does the work. If it hasn't, the pool thread that finishes `slow` does it.

`CompletableFuture` is full of small facts like this one. It's a useful class, and you'll meet it in almost any Java codebase written in the last decade, so it's worth learning to read well. We'll rebuild the stay page with it, then look for the places where such code tends to hide a missing executor, a lost failure, or work that never stopped.

## Describe the Result, Then Wait Once

In Chapter 4 the stay page submitted five tasks and called `get()` on each future in turn. Every `get()` parked the calling thread, and the order of those calls decided when we noticed a failure.

A `CompletableFuture` lets us describe what should happen when a result arrives. We can attach the next step without waiting for the previous one, and that step produces another future. Building a larger result out of smaller futures this way is called **future composition**.

Four methods cover most of what you'll read. `supplyAsync` starts a task and returns a future for its result. `thenApply` transforms one result. `thenCombine` joins two independent futures when both are done. `allOf` completes once every future you gave it has completed.

Here is the core of the stay page, built from those four.

```java
// FutureStayPage.java
CompletableFuture<StayPage> loadAll(String hotelId) {
    return page(hotelId,
            suppliers.stream().map(s -> quoteAsync(s, hotelId)).toList());
}

private CompletableFuture<StayPage> page(
        String hotelId, List<CompletableFuture<Quote>> pending) {
    CompletableFuture<Hotel> hotel = CompletableFuture.supplyAsync(
            unchecked(() -> catalog.find(hotelId)), pool);
    CompletableFuture<Integer> score = CompletableFuture.supplyAsync(
            unchecked(() -> reviews.scoreTenths(hotelId)), pool);
    CompletableFuture<List<Quote>> quotes =
            CompletableFuture.allOf(pending.toArray(CompletableFuture[]::new))
                    .thenApply(done -> pending.stream()
                            .map(CompletableFuture::join)
                            .filter(Objects::nonNull)
                            .toList());
    return hotel
            .thenCombine(score, (h, s) -> new StayPage(h, s, List.of()))
            .thenCombine(quotes, (p, q) ->
                    new StayPage(p.hotel(), p.reviewTenths(), q));
}
```

Read it from the bottom. The page is the combination of a hotel, a score, and a list of quotes. The first `thenCombine` makes a page with no quotes, and the second makes a new page with the quotes filled in. The list itself comes from `allOf`, which returns a `CompletableFuture<Void>`. It tells us that everything is done but hands us no values, so we go back to the original futures and call `join()` on each. Those calls don't wait, because by then every future has completed.

There is a fifth method worth knowing. If one step needs the result of another before it can start, use `thenCompose`, which takes a function that returns a future. Fetching a hotel and then using its city to look up nearby events would need it. If you use `thenApply` there, you end up with a future inside a future.

When we run the page with all five services healthy, the result looks familiar.

```
stay page: 413 ms
quotes: [aurora, birch, cobalt]
best: Quote[supplier=cobalt, hotelId=h-42, cents=12900]
```

That's one run on one laptop, and it shows the same shape as the executor version in Chapter 4: the page takes about as long as cobalt, the slowest supplier.

You may have noticed the call to `unchecked`. Our services throw `InterruptedException`, a checked exception, and `supplyAsync` takes a `Supplier`, whose `get` method can't throw one. The program needs this helper to bridge the gap.

```java
// FutureStayPage.java
private static <T> Supplier<T> unchecked(Callable<T> call) {
    return () -> {
        try {
            return call.call();
        } catch (RuntimeException e) {
            throw e;
        } catch (Exception e) {
            if (e instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            throw new CompletionException(e);
        }
    };
}
```

It isn't pretty, and most projects that use `CompletableFuture` with blocking calls grow something similar. When you find one in your own code, check that it restores the interrupt, as Chapter 4 recommended.

## Know Where Each Step Runs

Every `supplyAsync` in the stay page passes `pool` as its second argument. Leave it out and the code still compiles, still works on your machine, and runs somewhere else. We can make the program tell us where by printing the thread name from each kind of step.

```
supplyAsync(task):            ForkJoinPool.commonPool-worker-1
supplyAsync(task, pool):      supplier-1
thenApply, already finished:  main
thenApply, not finished yet:  supplier-2
thenApplyAsync:               ForkJoinPool.commonPool-worker-1
```

The first line shows the default. The **common pool** is one `ForkJoinPool` shared by the whole JVM, and any `...Async` method without an executor argument uses it. Parallel streams use it too. It is sized for the machine's processors, because it was designed for the short, divisible CPU work we saw at the end of Chapter 4.

Now imagine a supplier call that blocks for 400 ms. Put a few dozen of those on the common pool and every worker is soon asleep. Unrelated code elsewhere in the process, perhaps an async task in a library you didn't write, has to wait behind them. For blocking calls, pass an executor you own.

Small containers used to behave differently. According to the JDK 25 release notes, previous releases created a new thread for each async task when the common pool's parallelism was less than 2. Since JDK 25 the default is always the common pool. If a service on a one-CPU container got away with blocking calls in `supplyAsync` for years, an upgrade can turn those extra threads into a single queue.

The middle two lines of the output answer the question that opened this chapter. A plain `thenApply` runs on whichever thread is convenient: the caller if the future has finished, or the completing thread if it hasn't. That's fine for a quick transformation such as extracting a price. It's a poor place for a database call, because you may block the web request thread or occupy one of the supplier threads without meaning to.

The last line has a small trap in it. `thenApplyAsync` without an executor goes to the common pool, even when the stage before it ran on yours. If a step has to run on a particular executor, pass that executor to that step.

## Failures Travel, and Sometimes Vanish

What happens when birch is down? Its future completes with an exception. Every stage that depends on it is skipped and fails with the same cause, all the way to the page. This is convenient, since one handler at the end can cover the whole chain.

The type you catch depends on how you wait. `join()` throws `CompletionException`, which is unchecked. `get()` throws `ExecutionException`, which is checked. In both cases the exception that matters is the cause. In a small test with birch down, the two printed this.

```
join: java.util.concurrent.CompletionException:
      nightjar.common.SupplierException: birch is down
get:  java.util.concurrent.ExecutionException:
      nightjar.common.SupplierException: birch is down
```

To recover inside the chain, use `exceptionally` to replace a failure with a value, or `handle` to see both outcomes in one function. The exception you receive there may also be wrapped in a `CompletionException`, as it was in our test, so don't write `if (e instanceof SupplierException)` without looking at the cause first.

Now look at what happens if nobody waits. Suppose a method starts a future to record a page view and returns without keeping a reference to it. If that task throws, the exception is stored in the future, and the future is forgotten. There's no log line and no stack trace. When you review code that drops a `CompletableFuture`, ask who will hear about its failure. The simplest repair is a final `whenComplete` or `exceptionally` that logs.

Timing holds a second surprise. `allOf` waits for all of its futures even when one has already failed. The same goes for `thenCombine`: it needs both sides to complete. So when birch dies after 100 ms, `loadAll` doesn't fail after 100 ms. It fails when cobalt finally finishes, at around 400 ms. The caller waits the full time and receives nothing for it.

Nor do the other tasks learn that they have become pointless. Cobalt's call keeps its thread to the end. This is the orphaned task from Chapter 4 again, and composing the futures hasn't changed it.

## A Deadline Changes the Answer

So far the stay page has needed every quote. If one supplier fails, the page fails. We'll call that policy **all-or-nothing**. It's the right one for booking a room and charging a card, where half a result is worse than none.

A page that compares prices could do something else. It could show whatever has arrived in time and leave out the rest. That policy is **best effort**. Neither policy is a technical default. Someone who knows the product has to choose, and the code should make the choice visible.

For a best-effort page with a deadline of 300 ms, only one line changes.

```java
// FutureStayPage.java
CompletableFuture<StayPage> loadBy300Ms(String hotelId) {
    return page(hotelId, suppliers.stream()
            .map(s -> quoteAsync(s, hotelId)
                    .completeOnTimeout(null, 300, TimeUnit.MILLISECONDS))
            .toList());
}
```

`completeOnTimeout` supplies a value if the future hasn't completed by itself in time. We use `null` to mean "no quote," and the `filter(Objects::nonNull)` in `page` drops it. Its sibling `orTimeout` completes the future with a `TimeoutException` instead, which suits an all-or-nothing page.

Here is what the traveler gets.

```
stay page: 308 ms
quotes: [aurora, birch]
best: Quote[supplier=birch, hotelId=h-42, cents=13900]
cobalt when the page was ready: CallStats[started=1, completed=0, ...]
cobalt after close():           CallStats[started=1, completed=1, ...]
```

The page is about 100 ms faster, and the best price has gone from $129 to $139. The cheapest supplier is also the slowest one, so the deadline cut off the best answer. Whether that's a good trade depends on how many travelers leave during those 100 ms and how many would have booked at $129. The code can't tell you that.

Two details deserve attention before you copy this pattern. The clock starts when `completeOnTimeout` is called, so time spent waiting in the pool's queue counts against the 300 ms. For a page deadline, that's what you want. And we covered only the quotes. If the catalog hangs, this page still hangs with it. A deadline that covers four of the five calls isn't a deadline for the page.

The last two lines of the output show what the timeout did not do. When the page was ready, cobalt had started and not completed. After `close()`, it had completed. We stopped waiting at 300 ms, and the call carried on for another 100 ms, holding a pool thread for a result nobody would read.

A hundred milliseconds is harmless. But suppose cobalt has a bad day and takes 30 seconds. At first, every page view still returns in about 300 ms, so the response time looks healthy, but each one leaves a blocked thread behind. Then the pool fills up with these calls. New quotes sit in the queue until their own deadline passes. The hotel and review calls share that pool and have no deadline, so they sit there too, and the whole page hangs behind a supplier we thought we'd stopped waiting for.

## Canceling Doesn't Interrupt

The obvious repair is to cancel the late call, and `CompletableFuture` has a method for it: `cancel(boolean mayInterruptIfRunning)`. In Chapter 4 we said that `cancel(true)` on a future from `submit` interrupts the thread that runs the task. We can start the same cobalt call both ways and cancel both after 100 ms.

```java
// FutureSurprises.java
CompletableFuture<Object> completable =
        CompletableFuture.supplyAsync(() -> call(viaCompletable), pool);
// ...
Future<?> submitted = pool.submit(() -> call(viaSubmit));

Thread.sleep(100);
completable.cancel(true);
submitted.cancel(true);
```

The two suppliers report different fates.

```
CompletableFuture.cancel(true):
    CallStats[started=1, completed=1, interrupted=0, ...]
Future from submit:
    CallStats[started=1, completed=0, interrupted=1, ...]
```

The call behind the submitted task was interrupted. The one behind the `CompletableFuture` ran to completion. The Javadoc is direct about the `mayInterruptIfRunning` parameter: "this value has no effect in this implementation because interrupts are not used to control processing."

There's a reason for it. A `CompletableFuture` is a slot for a result, and any code may fill it: a task in a pool, a network callback, a timer. The future doesn't know which thread, if any, is working on its behalf, so it has nobody to interrupt. Canceling fills the slot with a `CancellationException`, and whoever was computing the real value goes on computing.

If you need to stop the work, you need the `Future` that `submit` returned, or a timeout on the call itself. Most HTTP clients and database drivers let you set one. Set it even when the page has its own deadline, because it's what gets the thread back.

## Where It Still Fits

Given all this, should you still use `CompletableFuture`? For some jobs, yes.

It fits well where the work is asynchronous already. Many client libraries return a `CompletableFuture` because no thread is blocked while they wait, and composing those results is what the class is best at. It's also a good adapter for callback APIs. Create an empty future, have the success callback call `complete(value)` and the error callback call `completeExceptionally(error)`, then return the future to code that would rather not deal with callbacks.

It fits less well as the way to fan out blocking calls, which is how we've used it here. We wrapped checked exceptions, passed an executor to every step, and still can't stop the work we no longer want. Chapters 6 and 8 give us simpler tools for that, so we won't make it the default for new code.

Existing code won't disappear, though, and now you know what to look for in it. Find the `...Async` calls without an executor, the futures that nobody waits for, and the timeouts that leave a call running underneath. Those three account for much of the trouble.

As for our page, it's fast, it can keep a deadline, and its results flow neatly from one step to the next. The pipeline connects the results. It doesn't make anyone responsible for the work that produces them, and when the page returns after 300 ms, cobalt is still running with nobody waiting for it.
