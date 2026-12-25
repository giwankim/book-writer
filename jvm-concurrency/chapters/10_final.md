# Chapter 10. Cancellation, Timeouts, and Errors in Coroutines

Every night, Nightjar has a job that refreshes the price of each hotel. One night a deployment canceled the job halfway through. In the morning, Harbor Lane Hotel was listed at $0.

Nobody had written code to save a zero after a cancellation. The failure is adapted from issue #1814 in the kotlinx.coroutines repository, open since February 2020, where a canceled piece of work goes on to store a 0 in a database. Moved to Nightjar, the code looks harmless:

```kotlin
// SwallowedCancellation.kt
/** Wrong on purpose: runCatching also catches CancellationException. */
suspend fun refreshPriceBroken() {
    val cents = runCatching { cobalt.quote("h-42").cents }
        .getOrElse { 0 }
    save(cents)
}
```

If cobalt fails, use 0. That default is a poor choice, but it isn't what caused the damage that night. cobalt was fine. To see why the zero was saved, we need to know what canceling a coroutine does.

## Canceling Is a Request

When you cancel a coroutine, nothing stops it from the outside. Its `Job` is marked as canceled, and the coroutine is expected to notice. The official guide says it plainly:

> This means that coroutines only react to cancellation when they cooperate by suspending or checking for cancellation explicitly.

This is called **cooperative cancellation**. You've met the idea in Java, where `interrupt()` is a request that a thread has to respond to. In coroutines the request is delivered at suspension points. If a coroutine is paused in `delay` or `await()` when it's canceled, the call doesn't return normally. It throws a **`CancellationException`**, which travels up through your code like any other exception. `finally` blocks run, resources close, and the coroutine ends.

Who makes the request? Often it isn't your code. A scope cancels the siblings of a failed child, a timeout cancels the block it wraps, and a service that shuts down cancels the scopes it owns. When you do it by hand, you call `cancel()` on the job. Keep in mind that `cancel()` returns right away, while the coroutine may still be on its way out. If the next step depends on it being gone, call `cancelAndJoin()`, which also waits for it to finish.

Most backend code calls suspending functions all the time, so it cooperates without trying. A loop that only computes doesn't. It has no suspension point, so it needs to check for itself.

```kotlin
suspend fun cheapestNight(prices: List<Int>): Int {
    var best = Int.MAX_VALUE
    for ((i, cents) in prices.withIndex()) {
        if (i % 1_000 == 0) currentCoroutineContext().ensureActive()
        best = minOf(best, cents)
    }
    return best
}
```

`ensureActive()` throws a `CancellationException` if the coroutine has been canceled and does nothing otherwise. Checking every thousand items keeps the cost low. If you'd rather leave a loop quietly than throw, read the `isActive` property. There is also `yield()`, which checks for cancellation and gives other coroutines a turn on the thread.

## A Timeout Is a Cancellation

`withTimeout` runs a block and cancels it when time is up. Since it works by canceling, it has the same weakness. The block has to notice.

The next program waits 500 ms in three ways, each under a 100 ms timeout.

```kotlin
// Timeouts.kt
suspend fun attempt(label: String, block: suspend () -> String) {
    timed(label) {
        try {
            println("result: " + withTimeout(100.milliseconds) { block() })
        } catch (e: TimeoutCancellationException) {
            println("timed out: ${e.message}")
        }
    }
}

fun main() = runBlocking {
    attempt("delay") { delay(500); "done" }
    attempt("Thread.sleep") { Thread.sleep(500); "done" }
    attempt("runInterruptible") {
        runInterruptible(Dispatchers.IO) { Thread.sleep(500); "done" }
    }
}
```

`timed` prints how long each attempt took, after the attempt's own line.

```text
timed out: Timed out waiting for 100 ms
delay: 107 ms
result: done
Thread.sleep: 505 ms
timed out: Timed out waiting for 100 ms
runInterruptible: 106 ms
```

With `delay`, the timeout works as you'd hope. The middle attempt is the troubling one. It ran for the full 505 ms and then returned `done`, with no exception. The timeout did fire at 100 ms, but the coroutine was inside `Thread.sleep` and never reached a point where it could find out.

Now imagine a JDBC query in place of the sleep. You wrote `withTimeout(100.milliseconds)` around it, the reviewer nodded, and the timeout protects nobody. Moving the query to `Dispatchers.IO` doesn't fix this. It frees the caller's thread, but the blocking call still runs to its end, and `withContext` waits for it. You do get an exception in that case, only it arrives after 500 ms and not after 100.

The third attempt does work. `runInterruptible` runs a blocking block and, if the coroutine is canceled, interrupts the thread that is running it. In other words, it translates a coroutine cancellation into the Java kind. The blocking code must respond to interruption, as `Thread.sleep` does. Code that ignores interrupts still can't be hurried, so set the timeout that your driver or client offers as well.

### When a Timeout Should Be an Error

`withTimeout` throws a `TimeoutCancellationException`, and that class is a `CancellationException`. To the coroutine machinery, it looks like an ordinary cancellation, which isn't considered a failure. This can hide a timeout completely. Take a scope that starts one child:

```kotlin
// FailurePropagation.kt
val child = launch { withTimeout(10.milliseconds) { delay(1_000) } }
```

When we run it, the child is canceled after 10 ms, as `child.isCancelled` confirms. The scope around it finishes as if all was well, and no exception shows up anywhere.

If running out of time counts as a failure in your program, say so with an exception of your own. `withTimeoutOrNull` makes that easy, since it returns `null` instead of throwing.

```kotlin
suspend fun quoteOrFail(supplier: SuspendingSupplier): Quote =
    withTimeoutOrNull(300.milliseconds) { supplier.quote("h-42") }
        ?: throw SupplierException("${supplier.name} took too long")
```

Now a slow supplier is a `SupplierException`, just like a broken one, and it takes the normal route for failures.

## The Swallowed Cancellation

Back to the $0 hotel. When the job was canceled, it was paused inside `cobalt.quote`. That call threw a `CancellationException`, as it should. But `runCatching` catches everything, this exception included. It wrapped the exception as a failed `Result`, `getOrElse` turned that into 0, and the function continued to the next line as if a supplier had simply been down. `save(0)` isn't a suspending call, so there was no further point at which the cancellation could be noticed.

The fix is to catch only the failure we expect.

```kotlin
// SwallowedCancellation.kt
suspend fun refreshPrice() {
    val cents = try {
        cobalt.quote("h-42").cents
    } catch (e: SupplierException) { // only the failure we expect
        println("  no price: ${e.message}")
        return
    }
    save(cents)
}
```

We start each version, cancel it after 100 ms while cobalt is still working, and wait for it to end.

```text
runCatching:
  saved price 0
  canceled
catch SupplierException:
  canceled
```

The first version saved a zero on its way out. The second one saved nothing.

This mistake is common. In the study we met in Chapter 9, Brockbernd and coauthors (2024) attributed 14 of their 55 confirmed coroutine-specific bugs to a swallowed `CancellationException`, more than to any other pattern they named.

### What If You Have to Catch Everything?

As a default, don't wrap suspending calls in `runCatching`, and don't write `catch (e: Exception)` around them. Name the exceptions you can handle. That covers nearly all application code.

Now and then you do need a broad catch, perhaps at the top of a worker that must survive any single failure. The official guide's advice is to let cancellation through: "If you must catch it, rethrow it to let the cancellation propagate correctly through the coroutine hierarchy."

In the discussion on #1814, a maintainer of the library, dkhalanskyjb, draws a finer line. A `CancellationException` can reach you when your own coroutine is alive and well. For example, you may be awaiting a `Deferred` that somebody else canceled. Rethrowing in that situation would end your coroutine quietly for no good reason. For ordinary calls, the maintainer therefore suggests asking whether *you* have been canceled:

```kotlin
suspend fun refresh(supplier: SuspendingSupplier): Quote? = try {
    supplier.quote("h-42")
} catch (e: Exception) {
    if (e is CancellationException) {
        currentCoroutineContext().ensureActive()
    }
    println("  no price: $e")
    null
}
```

If this coroutine was canceled, `ensureActive()` throws and the cancellation continues on its way. If it wasn't, the exception came from somewhere else and is treated like any other failure.

There's one exception to that suggestion. Inside a `Flow`, which Chapter 11 introduces, a `CancellationException` thrown by `emit` should always be rethrown. If you can't tell which case you're in, rethrowing is the safer mistake. At worst you stop work that could have continued, and you don't save zeros.

## Which Way Does a Failure Travel?

So far we've looked at cancellation, which starts at a parent and moves down to its children. Failures go in the other direction. Figure 1 shows both for a stay page where birch throws.

```mermaid
flowchart TD
    R["request"] --> S["coroutineScope"]
    S --> A["aurora"]
    S --> B["birch: fails"]
    S --> C["cobalt"]
    B -. "1. failure goes up" .-> S
    S -. "2. cancel goes down" .-> A
    S -. "2. cancel goes down" .-> C
    S -. "3. exception reaches caller" .-> R
```

Figure 1. A failure travels up to the scope, and cancellation travels down from it

birch's coroutine fails and tells its parent, the scope. The scope cancels the children that are still running and waits until they have ended. Only then does it throw birch's exception to whoever called the function. The exception arrives as it was thrown, a plain `SupplierException`. You don't have to unwrap it the way you unwrap an `ExecutionException` in Java.

This is the all-or-nothing policy, and `coroutineScope` gives it to you without extra code. A cancellation takes a different path. If a child ends with a `CancellationException`, its parent treats that as a normal way to finish, and the siblings carry on.

Sometimes the children don't depend on each other, and one failure shouldn't bring down the rest. That's what **`supervisorScope`** is for. Its children fail alone.

```kotlin
// FailurePropagation.kt
/** A failure stays in its own child until somebody awaits it. */
suspend fun independently(services: SuspendingServices) = supervisorScope {
    val birch = async { services.birchDown.quote("h-42") }
    val cobalt = async { services.cobalt.quote("h-42") }
    try {
        println("  birch: ${birch.await()}")
    } catch (e: SupplierException) {
        println("  birch: ${e.message}")
    }
    println("  cobalt: ${cobalt.await()}")
}
```

To compare the two, we ask birch and cobalt for quotes in a `coroutineScope` and then in the `supervisorScope` above. In both cases birch goes down after 100 ms. The last line of each group is cobalt's own count of its calls.

```text
coroutineScope
  took: 113 ms
  caller got: birch is down
  cobalt started=1 completed=0 canceled=1
supervisorScope
  birch: birch is down
  cobalt: Quote[supplier=cobalt, hotelId=h-42, cents=12900]
  took: 414 ms
  cobalt started=1 completed=1 canceled=0
```

With `coroutineScope`, the caller heard about the failure after 113 ms and cobalt's call was canceled. With `supervisorScope`, cobalt finished its work, and birch's exception appeared only when we awaited it.

Notice where the `try` is in the second function. The same `try` in a `coroutineScope` wouldn't have saved the page. By the time `await()` throws, the failed child has already told the scope, and the scope is on its way down. You can catch the exception, and the whole scope will still fail with it. To handle one child's failure inside a `coroutineScope`, catch it within that child, before it gets out. We'll do that shortly.

How do you choose? Ask whether the remaining results are of any use after one child has failed. A stay page with quotes but no hotel is of no use to anyone, so those calls belong in a `coroutineScope`. Ten price refreshes for ten different hotels have nothing to do with each other, and a `supervisorScope` lets nine of them finish.

A supervisor isn't a way to ignore errors. If the body of the `supervisorScope` itself throws, for instance through an `await()` you didn't guard, the scope is canceled along with everything in it.

### `launch`, `async`, and the Last Resort

A coroutine started with `launch` has no result, so nobody is going to call `await()` on it. When it fails, the exception goes to the parent. If it has no parent to go to, or the parent is a supervisor, it counts as uncaught.

With `async`, the exception is also stored in the `Deferred` and thrown to whoever awaits it. Under a supervisor that is the *only* way to hear about it. An `async` in a `supervisorScope` that nobody awaits can fail in complete silence.

For uncaught exceptions from `launch` you can install a **`CoroutineExceptionHandler`**. Treat it as the last place to log something. By the time it's called, the coroutine is already finished, so there's nothing left to recover. It only works on a root coroutine or directly under a supervisor. Put it on an ordinary child and it's ignored, since that child has a parent to report to.

### `join()` Waits, `await()` Tells

There's one more way for a failure to go unnoticed. The next program starts coroutines that fail, in a scope with a `SupervisorJob` and a handler that prints what it sees. A `SupervisorJob` gives a long-lived scope the same policy that `supervisorScope` gives a block.

```kotlin
// FailurePropagation.kt
val failed = scope.launch { throw SupplierException("birch is down") }
println("join():    " + runCatching { failed.join() })
println("joinAll(): " + runCatching { joinAll(failed) })
println("isCompleted=${failed.isCompleted} isCancelled=${failed.isCancelled}")

val deferred = scope.async { throw SupplierException("birch is down") }
println("Deferred.join():  " + runCatching { deferred.join() })
println("Deferred.await(): " + runCatching<Unit> { deferred.await() })
```

`runCatching` is acceptable here because we want to print whatever comes out, and nothing cancels this demo.

```text
  handler saw: birch is down
join():    Success(kotlin.Unit)
joinAll(): Success(kotlin.Unit)
isCompleted=true isCancelled=true
Deferred.join():  Success(kotlin.Unit)
Deferred.await(): Failure(nightjar.common.SupplierException: birch is down)
```

`join()` returned normally although the job had failed. It answers the question "is it over?" and says nothing about how it went. The same goes for `joinAll()`. `isCompleted` is true for a failed job as well, and `isCancelled` is true for one that failed, not only for one that somebody canceled.

If the outcome matters, use `async` and `await()`, or let the work run in a `coroutineScope`, which throws for you.

## Cleaning Up After Cancellation

A canceled coroutine still runs its `finally` blocks, so ordinary cleanup works. Closing a file or releasing a lock there is fine.

Cleanup that *suspends* is different. Suppose Nightjar puts a hold on a room while the guest types in card details, and releasing the hold is a suspending call. When the coroutine is canceled, `finally` runs, `release()` reaches its first suspension point, and the coroutine is still canceled. So that call throws too, and the hold stays.

```kotlin
suspend fun withHold(hold: Hold, block: suspend () -> Unit) {
    try {
        block()
    } finally {
        withContext(NonCancellable) { hold.release() }
    }
}
```

`withContext(NonCancellable)` runs its block as if nobody had canceled anything. Keep it to short cleanup in `finally`, and give calls inside it a timeout. While it runs, whoever canceled you has to wait. `NonCancellable` isn't meant for `launch` or `async` either, because it would cut the new coroutine off from its parent. (This is the kotlinx.coroutines 1.11.0 form. Release candidates of 1.12.0 introduce a dedicated function for it, so check the documentation of the version you use.)

## A Stay Page That Settles for Less

Now we can put the pieces together. The product team at Nightjar has decided that showing two quotes on time is better than showing three late. The page should wait 300 ms, use whatever has arrived, and survive a broken supplier. That's the best-effort policy from Chapter 5, and it's the opposite of what `coroutineScope` does by itself.

```kotlin
// BestEffortQuotes.kt
suspend fun bestEffortQuotes(
    suppliers: List<SuspendingSupplier>,
    hotelId: String,
    deadline: Duration,
): List<Quote> = coroutineScope {
    suppliers.map { supplier ->
        async {
            try {
                withTimeoutOrNull(deadline) { supplier.quote(hotelId) }
            } catch (e: SupplierException) {
                null
            }
        }
    }.awaitAll().filterNotNull()
}
```

Each child deals with its own bad news. If it runs out of time, `withTimeoutOrNull` returns `null`. If the supplier is broken, the `catch` returns `null`. Neither problem ever leaves the child, so the scope has no failure to react to, and plain `coroutineScope` is enough.

Everything else is allowed out, on purpose. If the request that asked for the quotes is canceled, the `CancellationException` passes the `catch` and all three calls stop. If there's a bug and a child throws a `NullPointerException`, the page fails and you hear about it. The function gives up on two specific things and on nothing more.

The position of the timeout matters too. It would be shorter to write one `withTimeoutOrNull` around the whole `coroutineScope`. But then a late cobalt would cancel everything, including the two quotes that had already arrived, and the function would return nothing at all. With a timeout inside each child, every supplier gets the same 300 ms. They all start together, so the page as a whole is done in about that time.

We run it once with all suppliers up and once with birch down, with a deadline of 300 ms.

```text
all suppliers up: 317 ms
  [aurora=14900, birch=13900], best 13900
  cobalt started=1 completed=0 canceled=1
birch down: 306 ms
  [aurora=14900]
```

In the first run, cobalt misses the deadline and the best price is $139 instead of $129. That's the same trade we made with `completeOnTimeout` in Chapter 5. Back then, cobalt kept working for a caller who had left. This time its count says `canceled=1`.

### Key Points

- Cancellation is a request. A coroutine notices it at a suspension point or when it checks with `ensureActive()`.
- `withTimeout` can't stop a blocking call. Use `runInterruptible`, and set the client's own timeout too.
- Catch the exceptions you expect. A broad catch or `runCatching` around a suspending call also catches cancellation.
- In a `coroutineScope`, one failed child cancels the rest. In a `supervisorScope`, children fail alone, and someone has to look at each result.
- `join()` doesn't report failure. `await()` does.

When you next review coroutine code, there's one question you can ask of every `catch`, every timeout, and every `launch`: who finds out if this is canceled?
