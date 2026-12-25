# Chapter 11. Flow, Channels, and Shared State

Imagine the product team comes back a week after you ship the 300 ms page. Guests like the speed, but some of them have noticed that the cheapest supplier, cobalt, is often missing. Could the page show aurora's price as soon as it's there, then birch's, and add cobalt's when it finally answers?

Nothing we've written so far can do that. A suspending function returns once. `bestEffortQuotes` has to decide at some point that it's finished, and whatever comes later is lost. The new page needs a function that can answer several times.

## A Stream of Quotes

In Kotlin, a series of values that arrive over time is a **`Flow`**. The function that offers one isn't a suspending function. It returns a `Flow<Quote>`, a description of how to produce quotes, and somebody else decides when to start it.

```kotlin
// QuoteStream.kt
/** Emits each quote as it arrives. Nothing runs until collected. */
fun quoteStream(
    services: SuspendingServices, hotelId: String,
): Flow<Quote> = channelFlow {
    for (supplier in services.suppliers) {
        launch { send(supplier.quote(hotelId)) }
    }
}
```

`channelFlow` is a builder for flows whose values come from several coroutines at once. It starts one child per supplier, and each child sends its quote when it has one. If there is only a single source, use the simpler `flow { emit(...) }`.

To receive the values, you **collect** the flow. `collect` is a suspending function that runs its block once for each value and returns when the flow is complete. The next program creates a flow, collects it twice, and then takes only the first value of a fresh one.

```kotlin
// QuoteStream.kt
val quotes = quoteStream(services, "h-42")
println("flow created: ${services.cobalt}")
// ...
quotes.collect { /* print the time, supplier, and price */ }
quotes.collect { }
println("collected twice: ${services.cobalt}")

val again = SuspendingServices()
timed("first()") { println("  ${quoteStream(again, "h-42").first()}") }
println("after first(): ${again.cobalt}")
```

```text
flow created: cobalt started=0 completed=0 canceled=0
  164 ms  aurora 14900
  265 ms  birch 13900
  415 ms  cobalt 12900
collected twice: cobalt started=2 completed=2 canceled=0
  Quote[supplier=aurora, hotelId=h-42, cents=14900]
first(): 171 ms
after first(): cobalt started=1 completed=0 canceled=1
```

The three prices came in one by one, each about when its supplier answered. The guest sees $149 almost immediately and watches it improve.

cobalt's counters tell us more. After the flow was created, cobalt had been called zero times. A flow like this is **cold**: it does nothing until someone collects it. After two collections, cobalt had been called twice, since each collection runs the whole thing again. That surprises people who pass a flow to two consumers and find twice the traffic at the supplier.

The last line shows the reverse. `first()` takes one value and stops collecting, and that canceled the calls still in progress. The rules from Chapters 9 and 10 apply here as well. The coroutines inside the flow belong to whoever is collecting it, so when the collector leaves, they're canceled too.

Failures follow those rules too. If birch goes down in this version, its child fails, the other children are canceled, and `collect` throws. The page that wanted to show whatever it could get is suddenly all-or-nothing. For a best-effort stream, catch `SupplierException` inside the `launch`, as we did in `bestEffortQuotes`, so that a broken supplier simply sends nothing. A deadline can go around the collection. With `withTimeoutOrNull` outside `collect`, the quotes that arrived in time have already been shown when the rest is canceled.

Flows also come with operators you know from collections, such as `map`, `filter`, and `take`. They're applied to each value as it passes through. The collector sets the pace. In a simple `flow { ... }`, `emit` doesn't return until the collector's block is done with the value, so a slow reader slows down the producer instead of being buried. That slowing-down has a name, **backpressure**, and we'll see it in numbers in a moment.

## State and Events Are Different Things

Now suppose Nightjar's front desk has a screen with cobalt's current price for one hotel. The price changes a few times a minute. The screen opens at any time, and it needs to know the price *now*, not the next time it happens to change.

A cold flow doesn't fit, because it starts from the beginning for every collector. **`StateFlow`** does. It's an object that always holds exactly one value, the latest. Anyone who collects it gets the current value first and then the updates. It exists whether or not anyone is watching, and it never completes.

There is a second kind of consumer, and it's easy to confuse with the first. An audit log wants to record *every* price change. Can it collect the same `StateFlow`? Let's give ten quick changes, 10 ms apart, to a reader that needs 50 ms per value.

```kotlin
// PriceWatch.kt
val price = MutableStateFlow(12900)
val seen = mutableListOf<Int>()
val screen = launch { price.collect { seen += it; delay(50) } }
delay(10)
for (i in 1..10) {
    price.value = 12900 + i * 100
    delay(10)
}
```

```text
StateFlow reader saw: [12900, 13300, 13700, 13900]
```

There were eleven values, counting the initial one, and the reader saw four. While it was busy, newer prices replaced older ones. It did see the last price, and that's a guarantee. The documentation says:

> So a slow collector skips fast updates, but always collects the most recently emitted value.

For the screen, this is ideal. Nobody wants to look at outdated prices in order to reach the current one. For the audit log it means lost records. A `StateFlow` holds a state. It isn't a queue of events, even though both look like a series of values when you test them slowly. It also skips a new value that equals the current one, so two identical events in a row would count as one.

Give the rest of the program only the read side. Keep the `MutableStateFlow` private and expose it as a `StateFlow`, using `asStateFlow()`. Then the price can change in one class only, and you know where to look when it's wrong.

When several coroutines change a `StateFlow` based on its old value, use `update { it + 100 }`, which is atomic. Reading `value` and then writing it back is the check-then-act race from Chapter 2.

### A Channel Delivers Every Value

The audit log needs a **`Channel`**, which is a queue for coroutines. One side calls `send`, the other calls `receive` or loops over the channel, and each value is delivered to one receiver and then gone. Here the same slow reader is behind a channel with room for four values.

```kotlin
// PriceWatch.kt
val changes = Channel<Int>(capacity = 4)
// ...
val audit = launch {
    val received = mutableListOf<Int>()
    for (cents in changes) { received += cents; delay(50) }
    println("Channel reader got:   $received")
}
for (i in 1..10) {
    // ...
    changes.send(12900 + i * 100)
    // print the time, and whether send had to wait
}
changes.close()
```

```text
  send  1 at   0 ms
  send  2 at   8 ms
  send  3 at   8 ms
  send  4 at   8 ms
  send  5 at   8 ms
  send  6 at  64 ms  (waited)
  send  7 at 117 ms  (waited)
  send  8 at 171 ms  (waited)
  send  9 at 226 ms  (waited)
  send 10 at 279 ms  (waited)
Channel reader got:   [13000, 13100, 13200, 13300, 13400,
    13500, 13600, 13700, 13800, 13900]
```

All ten changes arrived, and the sender paid for it. The first five sends went through at once, one value to the reader and four into the buffer. From the sixth on, `send` had to pause until the reader took something out, roughly every 50 ms. That's backpressure. The sender's coroutine was suspended while it waited, so no thread was blocked.

The capacity is a decision, just like the queue in front of a thread pool in Chapter 4. `Channel()` without an argument has no buffer, and every `send` waits for a receiver. `Channel.UNLIMITED` never makes a sender wait, and it hides an overload until memory runs out. Pick a small number and be ready to explain it.

### Do You Need the Channel at All?

Channels are attractive, and it's tempting to build with them because they look like the "real" concurrency tool. In application code a `Flow` is usually enough. It starts when it's collected, it's canceled along with its collector, and it closes itself. With a bare channel, all of that is your job. If you forget `close()`, the loop on the receiving side waits forever.

A channel is the better fit when separate, long-lived coroutines hand work to each other, as with the audit log or a pool of workers that share a queue. Remember that the values live in memory. If the process dies, so do the records in the buffer. An audit log that must survive a crash belongs in a database or a message broker.

Message passing isn't a guarantee of safety either. In 2019, Tu and coauthors studied 171 concurrency bugs in six Go projects. Go is a language built around channels, and yet of the 85 bugs in which code got stuck waiting, about 58% came from message passing. The numbers are about Go. The mistakes, such as waiting for a message that nobody will send, are just as possible in Kotlin.

## Sharing State Between Coroutines

Coroutines run on threads, so everything in Chapter 2 still holds. Two coroutines on `Dispatchers.Default` can be running on two threads at the same time, and an unguarded `count++` loses updates. The atomic classes and concurrent collections from Chapter 3 work exactly as they did, since none of them blocks for long.

One thing is new. A coroutine can lose its turn in the *middle* of an operation, at any suspension point. This counter has one between its read and its write.

```kotlin
// SharedStateGates.kt
class SearchCounter {
    var count = 0

    suspend fun increment() {
        val seen = count
        yield() // any suspension point will do
        count = seen + 1
    }
}
```

In real code, a database read or a remote call would be in place of `yield()`. We protect this counter in two ways. The first uses a dispatcher view that never runs more than one coroutine at a time. The second uses a **`Mutex`**, a lock made for coroutines. In both cases, a thousand coroutines increment once.

```kotlin
// SharedStateGates.kt
val oneAtATime = Dispatchers.Default.limitedParallelism(1)
val unguarded = SearchCounter()
coroutineScope {
    repeat(1_000) { launch(oneAtATime) { unguarded.increment() } }
}
// ...
val mutex = Mutex()
val guarded = SearchCounter()
coroutineScope {
    repeat(1_000) {
        launch(Dispatchers.Default) { mutex.withLock { guarded.increment() } }
    }
}
```

```text
limitedParallelism(1): 9 of 1000
Mutex:                 1000 of 1000
```

The view did what its name says, and it still lost almost everything. It allows one coroutine to *execute* at a time. When a coroutine pauses at `yield()`, it's no longer executing, so the next one runs and reads the same old count. A view with a parallelism of 1 protects code only if there's no suspension point inside. A `Mutex` stays locked across the pause, which is what this counter needs.

### Using a Mutex

`mutex.withLock { ... }` acquires the lock, runs the block, and releases it even when the block throws or is canceled. A coroutine that has to wait for the lock is suspended and holds no thread. That's why you use a `Mutex` and not `synchronized` when the critical section suspends.

There is one trap for people who come from Java. In Java, a thread that already holds a lock can take it again. A `Mutex` doesn't allow that. The same program tries it, with a timeout around it.

```kotlin
// SharedStateGates.kt
val nested = withTimeoutOrNull(200.milliseconds) {
    mutex.withLock { mutex.withLock { "got it twice" } }
}
println("Mutex inside itself:   $nested after 200 ms")
```

```text
Mutex inside itself:   null after 200 ms
```

The coroutine was waiting for itself, and without the timeout it would still be waiting. In practice this happens when one method that locks calls another method that locks. The usual cure is to split out a private function that does the work and assumes the lock is already held.

The advice from Chapter 3 carries over too. Decide which invariant the lock protects, and keep the section short. A `Mutex` makes it *possible* to hold a lock during a remote call. Everyone else who needs the lock then waits for that call as well, so it's rarely a good idea.

### A Limit for Suspending Calls

Chapter 9 left a question open. A dispatcher view limits threads, so what limits the number of *suspending* calls in progress? The answer is a semaphore, as in Chapter 7, in the version that suspends. It's `kotlinx.coroutines.sync.Semaphore`. Check the import, because Java's `Semaphore` has the same name and blocks the thread.

```kotlin
// SharedStateGates.kt
val cobalt = FakeSupplier.cobaltLimited(10, Duration.ofMillis(50))
val permits = Semaphore(10)
coroutineScope {
    repeat(200) {
        launch(Dispatchers.IO) { permits.withPermit { cobalt.quote("h-42") } }
    }
}
println("Semaphore(10):         ${cobalt.stats()}")
```

This is the version of cobalt that takes 50 ms per call and rejects anything beyond 10 at once. Two hundred coroutines want a quote. (The output is wrapped to fit the page.)

```text
Semaphore(10):         CallStats[started=200, completed=200,
    interrupted=0, rejected=0, maxConcurrent=10]
```

All 200 calls completed, none was rejected, and there were never more than 10 at a time. The fake is a blocking one, so these calls run on `Dispatchers.IO`. With a suspending client you'd drop the dispatcher and keep the semaphore, and the limit would hold just the same.

### Better Still, Don't Share

Before you choose between a `Mutex` and an atomic, see whether the state has to be shared at all. The stay page has been showing us the alternative since Chapter 9. Its five children never touch a common list. Each one returns its own result, and the parent combines the results after `await()`. There is no lock because there's nothing to protect.

When you see several coroutines adding to one list, try turning it around. Have each `async` return its part, then use `awaitAll()` and combine the parts in one place.

## Picking the Simplest Thing That Works

This table sums up the tools in this chapter, along with the misunderstanding that most often leads to the wrong choice.

| You need | Use | Don't assume |
|---|---|---|
| One answer | a suspending function | that async code needs a `Flow` |
| Several answers over time | `Flow` | that two collectors share one run |
| The current value, for anyone who looks | `StateFlow` | that readers see every change |
| Every value handed over once | `Channel` | that it survives a crash |
| One coroutine at a time in a section that suspends | `Mutex` | that it's reentrant, or that `limitedParallelism(1)` does the same |
| At most *n* calls in progress | coroutine `Semaphore` | that a dispatcher view limits suspending calls |

The first row is the one to try first. It's easy to come away from a chapter like this wanting to return a `Flow` from everything. If a function produces one value, a `Flow` only makes its callers collect it and wonder whether more is coming. Nightjar's page for a single booking has one hotel, one guest, and one price, and a plain suspending function serves it well.
