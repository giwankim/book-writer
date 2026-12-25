# Chapter 9. Coroutines: Suspending Instead of Blocking

While a request waits 400 ms for cobalt to answer, does a thread have to stand there waiting with it?

Virtual threads gave one answer in Chapter 6. Your code still blocks, but the thread it blocks is a cheap one, and the JDK takes it off its carrier in the meantime. Kotlin arrived at another answer earlier, and it works at a different level. The function itself can pause. It remembers where it was, hands its thread back, and carries on later when the answer comes in.

A piece of work that can pause this way runs inside a **coroutine**. The rest of Part IV is about coroutines, so the examples switch from Java to Kotlin here and stay in Kotlin through Chapter 12. The hotel is the same, and so are the suppliers and prices. `Hotel`, `Quote`, and `StayPage` are still the Java records you have been reading since Chapter 1, called from Kotlin. The main change is in how the fake services wait. The Java fakes call `Thread.sleep`, which holds a thread. The Kotlin fakes call `delay`, which doesn't.

## A Function That Can Pause

Here is the reviews call as a Kotlin function.

```kotlin
// SuspendingFakes.kt
suspend fun reviewTenths(hotelId: String): Int {
    delay(120.milliseconds)
    return 46
}
```

The new word is `suspend`. A **suspending function** is a function that is allowed to pause partway through and continue later. When `reviewTenths` reaches `delay`, the coroutine running it steps aside. No thread sleeps for those 120 ms. A timer is set, and when it fires, the rest of the function is scheduled to run.

You can think of a cook with several pots. While one pot simmers, the cook doesn't stand and stare at it. The cook sets a timer, moves on to chop something, and returns when the timer rings. The pots are coroutines and the cook is a thread. With a blocking call, every pot needs its own cook.

The compiler does the work that makes this possible. Where a function still has work to do after a pause, it generates code that can save the local variables, return early, and pick up again at the right line. That is also why a suspending function can only be called from another suspending function or from a coroutine: the caller has to be able to pause as well.

A place where a coroutine might pause is a **suspension point**. Every call to a suspending function is one, although the coroutine only pauses if there is really something to wait for.

### Pausing in Order

Suspending functions run one after another, exactly as they read. Nothing happens in the background unless you ask for it. This version of the stay page makes its five calls in sequence.

```kotlin
// SuspendingStayPage.kt
suspend fun loadInOrder(hotelId: String): StayPage {
    val hotel = services.hotel(hotelId)
    val score = services.reviewTenths(hotelId)
    val quotes = services.suppliers.map { it.quote(hotelId) }
    return StayPage(hotel, score, quotes)
}
```

If you ignore the word `suspend`, this could be the sequential page from Chapter 1. It has the same shape and takes the same second. What has changed is the cost of that second. The thread is free during every wait, so the server can handle other requests with it. The guest looking at this page still waits for all five calls.

So `suspend` helps throughput, and it does nothing for latency until you say which calls may overlap. That's a comfortable default. You can read a suspending function from top to bottom and trust the order of its lines.

### Pausing Is Up to the Code Inside

Adding `suspend` to a function doesn't make the code inside it pause. This is the most common misunderstanding about coroutines, and it compiles without complaint.

```kotlin
// Still holds a thread for 120 ms
suspend fun scoreStillBlocking(hotelId: String): Int =
    reviews.scoreTenths(hotelId)
```

Here `reviews` is the blocking Java `ReviewService`. Its `scoreTenths` calls `Thread.sleep`, and no keyword on the outside can change that. When two coroutines on one thread call this function, the second has to wait until the first is done, just as if you had written the calls one below the other.

The keyword gives permission to pause. The pausing itself has to come from something underneath that knows how: `delay`, a database driver or HTTP client written for coroutines, or a library function that moves the work elsewhere. JDBC doesn't know how. Neither do `Thread.sleep`, `Future.get()`, or the blocking methods of `java.io`. We'll come back to what to do with those.

## The Stay Page with `coroutineScope` and `async`

Now let the five calls overlap. The next version should look familiar if you have Chapter 8 fresh in your mind.

```kotlin
// SuspendingStayPage.kt
suspend fun load(hotelId: String): StayPage = coroutineScope {
    val hotel = async { services.hotel(hotelId) }
    val score = async { services.reviewTenths(hotelId) }
    val quotes = services.suppliers.map { supplier ->
        async {
            supplier.quote(hotelId).also {
                threadsSeen += Thread.currentThread().name
            }
        }
    }
    StayPage(hotel.await(), score.await(), quotes.awaitAll())
}
```

`coroutineScope` opens a scope. Each `async` starts a child coroutine in that scope and immediately returns a `Deferred`, which is a promise of the child's result. Calling `await()` pauses the current coroutine until that result is there. The `also` block is only there for our curiosity. It records which thread each supplier call finished on.

When we run both versions, with `main` wrapped in `runBlocking`, we get this.

```text
in order: 1023 ms
coroutineScope + async: 405 ms
best: Quote[supplier=cobalt, hotelId=h-42, cents=12900]
threads used: [main]
```

The timings are one run on one laptop, and their shape is the one we've seen before. In sequence the page takes about a second. Overlapped, it takes about as long as cobalt, the slowest call. The last line is the interesting one. All three supplier calls were in progress at the same moment, and they shared a single thread, `main`.

Figure 1 shows how that works for two of the calls.

```mermaid
sequenceDiagram
    participant T as Thread main
    participant A as aurora coroutine
    participant C as cobalt coroutine
    T->>A: run
    A-->>T: delay(150) and free the thread
    T->>C: run
    C-->>T: delay(400) and free the thread
    Note over T: nothing to run
    T->>A: resume at 150 ms
    A-->>T: quote 14900
    T->>C: resume at 400 ms
    C-->>T: quote 12900
```

Figure 1. Two coroutines taking turns on one thread

The thread only works in the short stretches where a coroutine has something to do. In between it is free. This is concurrency without parallelism, the distinction from Chapter 1. Five things are in progress, and at most one is executing.

### The Rule from Chapter 8, Now a Default

Chapter 8 had one rule: work ends in the block where it started. In Java you get that by choosing a preview API. In Kotlin you get it from the library's basic building blocks. `coroutineScope` doesn't return until every child has finished, and if one child fails, it cancels the others before throwing.

The two APIs line up well enough to read one through the other.

| Java task scope (Chapter 8) | Kotlin coroutines |
|---|---|
| `StructuredTaskScope.open()` in try-with-resources | `coroutineScope { ... }` |
| `scope.fork(...)`, returns a `Subtask` | `async { ... }`, returns a `Deferred` |
| `scope.join()`, then `subtask.get()` | `deferred.await()` |
| each subtask is a virtual thread | each child is a coroutine |
| canceling means interrupting the thread | canceling means asking the coroutine to stop |

The last row hides a real difference, and Chapter 10 is mostly about it. For the page itself the policy is the same one we chose in Chapter 8. This page is all-or-nothing: if birch fails, there is no page.

The orphaned task from Chapter 4 has no place to live here. You can't call `async` in a plain suspending function, because `async` is an extension on `CoroutineScope` and needs a scope to belong to. The compiler asks you who the parent is before the work can start.

### Jobs, `launch`, and `async`

Every coroutine has a **`Job`**, an object that represents its life. You can ask a job whether it's still active, wait for it with `join()`, or cancel it with `cancel()`. Jobs know their parent and children, and that tree is how failure and cancellation find their way around.

There are two common ways to start a coroutine, and the choice is about results. `async` returns a `Deferred`, a job that also carries a value. Use it when you want an answer back. `launch` returns a plain `Job`. Use it when the work matters but there's no value to collect, such as writing an audit record. The difference also affects how failures travel, which is another topic for the next chapter.

Starting a coroutine and awaiting it at once gains nothing. `async { quote() }.await()` followed by another one is a slower way to write a sequential program. If you see `await()` attached directly to `async { ... }` in a review, ask what was supposed to overlap.

### Avoid `GlobalScope`

There is a scope that never ends, called `GlobalScope`, and it turns up in many older examples because it makes `launch` compile anywhere. It also throws away everything the last section described. A coroutine started there has no parent to wait for it or cancel it. In a 2019 Stack Overflow answer about using it on a server, marstran wrote:

> They will continue to execute (potentially indefinitely), and if they fail, you won't know about it.

On the JVM, a failed `launch` there does print a stack trace by default, but no code of yours hears about it. That is Chapter 4's orphaned task again, in Kotlin. If some work truly has to outlive the request, start it in a scope owned by a component that lives as long as the work does and cancels the scope when it shuts down. For everything else, `coroutineScope` is the one to reach for.

## Which Thread Does a Coroutine Run On?

So far everything ran on `main`, because `runBlocking` runs its coroutines on the thread that called it. A server needs more than one thread, and it needs some control over which work goes where.

That's the job of a **dispatcher**. It decides which thread a coroutine uses each time it starts or resumes. You pass one when starting a coroutine, as in `launch(Dispatchers.IO) { ... }`, or switch to one for part of a function using `withContext`. Children inherit their parent's dispatcher unless told otherwise.

Two dispatchers cover most backend work. `Dispatchers.Default` has about as many threads as the machine has cores. The documentation (kotlinx.coroutines 1.11.0) describes it this way:

> This is an appropriate choice for compute-intensive coroutines that consume CPU resources.

`Dispatchers.IO` exists for calls that block. It has more threads, since blocked threads use hardly any CPU. Its documentation gives the number:

> It defaults to the limit of 64 threads or the number of cores (whichever is larger).

The name `IO` misleads people. If your HTTP client is a suspending one, its calls don't occupy a thread while they wait, and they don't need `Dispatchers.IO`. The useful question is whether the call *blocks*. Whether it does I/O doesn't matter here.

### Counting Blocked Threads

Limits are easier to remember once you've watched them. This function throws 300 blocking calls at a dispatcher and records the largest number that were running at the same moment.

```kotlin
// BlockingDispatchers.kt
suspend fun peak(label: String, dispatcher: CoroutineDispatcher) {
    val running = AtomicInteger()
    val peak = AtomicInteger()
    coroutineScope {
        repeat(300) {
            launch(dispatcher) {
                peak.accumulateAndGet(running.incrementAndGet(), ::maxOf)
                Thread.sleep(200) // blocks the thread, like JDBC does
                running.decrementAndGet()
            }
        }
    }
    println("%-28s %3d at a time".format(label, peak.get()))
}
```

We call it with four dispatchers, on a machine with 10 processors.

```text
10 processors
Dispatchers.Default           10 at a time
Dispatchers.IO                64 at a time
IO.limitedParallelism(100)   100 at a time
virtual thread dispatcher    300 at a time
```

`Default` ran 10 blocking calls at a time. Think about what that means in a service. Put ten slow JDBC queries on `Default` on this machine, and every coroutine that relies on it stops making progress, including ones that have nothing to do with the database. A single blocking call in the wrong place is hard to notice in development and painful under load.

`IO` stopped at 64, as documented. The third line is less obvious. `limitedParallelism(n)` creates a *view* of a dispatcher that uses at most `n` threads at a time, so how can a view of a 64-thread dispatcher reach 100? `Dispatchers.IO` is a special case. Views taken from it aren't counted against its own limit of 64. The documentation calls this elasticity. The number you give a view is the number you get, and you can use it to raise a limit as well as to lower one.

The last line runs each blocking call on its own virtual thread. The dispatcher itself sets no limit, so all 300 ran together. Remember Chapter 7 before you find that attractive: whatever these calls talk to now has to cope with 300 of them.

## Bringing in Blocking Calls

Most real services have some blocking code, usually JDBC and an SDK or two. Mixing them with coroutines is fine, as long as each blocking call is moved to a thread that can afford to wait.

### Wrap the Call Where It Blocks

`withContext` runs a block on another dispatcher, pauses the calling coroutine until the block is done, and returns its result.

```kotlin
suspend fun score(hotelId: String): Int =
    withContext(Dispatchers.IO) { reviews.scoreTenths(hotelId) }
```

A thread still sleeps for 120 ms, but it's an `IO` thread, and there are plenty of those. The thread that called `score` is released.

Put the `withContext` inside the function that blocks. A suspending function should be safe to call from any dispatcher, and its callers shouldn't have to know that there is JDBC three layers down. When every function keeps that promise, you can stop worrying about dispatchers in the rest of the code.

Be honest about what you gain. The blocking call takes as long as before and costs one thread for all of that time. Moving it protects the rest of your coroutines from it.

### Give Each Scarce Resource Its Own View

If every blocking call in the service uses plain `Dispatchers.IO`, they all compete for the same 64 slots. One slow supplier can take all of them, and then the database code has nowhere to run. A named view for each resource keeps them apart.

```kotlin
private val cobaltCalls =
    Dispatchers.IO.limitedParallelism(10, "cobalt")

suspend fun cobaltQuote(hotelId: String): Quote =
    withContext(cobaltCalls) { cobalt.quote(hotelId) }
```

This is Chapter 7's advice in Kotlin form: limit the resource, not the threads in general. cobalt accepts 10 calls at once, so its view allows 10. When we sent 200 requests through this function to the version of cobalt that rejects an eleventh call, it rejected none of them.

There is a catch, though. A view limits *threads*, and that equals the number of calls only while each call holds a thread from start to finish. A suspending client gives its thread back while it waits, so 10 threads could carry hundreds of calls. For suspending code you need the coroutine version of a semaphore, and Chapter 11 has it.

Create the view once and keep it in a property, as above. Calling `limitedParallelism(10, "cobalt")` inside the function would make a new, separate limit on every request.

### Or Use Virtual Threads Underneath

The fourth line of our experiment came from this dispatcher.

```kotlin
// BlockingDispatchers.kt
Executors.newVirtualThreadPerTaskExecutor()
    .asCoroutineDispatcher().use { virtual ->
        peak("virtual thread dispatcher", virtual)
    }
```

`asCoroutineDispatcher()` turns any executor into a dispatcher, so an executor that starts a virtual thread per task works too. Blocking calls then hold virtual threads, and the carriers stay free.

The result has to be closed, which `use` does here. In a service you would create it once at startup and close it at shutdown. It also has no limit of its own, so pair it with a semaphore for anything scarce.

Which is better for blocking calls, `IO` or virtual threads? For a few dozen calls at a time you're unlikely to care, and `Dispatchers.IO` needs no setup. Beyond that, limits and measurements matter more than the choice of dispatcher. Chapter 14 compares the two models and looks at what has and hasn't been measured.

## `runBlocking` Belongs at the Edge

Suspending functions can only be called from coroutines, so there has to be a first coroutine somewhere. `runBlocking` provides it. It starts a coroutine and blocks the current thread until that coroutine and all its children are done.

That's what you want in a `main` function, where the program would otherwise exit. It also fits in a callback from a blocking library that must return a value. In those places the thread has nothing better to do.

The trouble starts when `runBlocking` ends up *inside* a coroutine. Nobody writes that on purpose. It usually hides in an ordinary function, because someone needed one suspending call and couldn't make the function `suspend`.

```kotlin
// RunBlockingStarvation.kt
/** Wrong on purpose: an ordinary function that hides runBlocking. */
fun scoreBlocking(everyoneIsHere: CountDownLatch): Int = runBlocking {
    everyoneIsHere.countDown()
    everyoneIsHere.await() // every Default thread is now in here
    withContext(Dispatchers.Default) { 46 }
}
```

The latch is part of the experiment. It makes sure that 10 callers are inside `runBlocking` at the same moment, one for each `Default` thread, which a busy service would manage without help. Each of them then asks for a `Default` thread to compute the score.

We start 10 coroutines on `Dispatchers.Default` that call this function. For comparison, we also run 10 that call a properly suspending one.

```kotlin
// RunBlockingStarvation.kt
suspend fun score(): Int = coroutineScope {
    async(Dispatchers.Default) { delay(10); 46 }.await()
}
```

A watchdog ends the program after five seconds.

```text
suspending version: 10 of 10 finished
nested runBlocking: 0 of 10 finished after 5 seconds, giving up
```

None of the 10 got through. Every `Default` thread is blocked in `runBlocking`, waiting for a result that only another `Default` thread can produce, and there are none left. There is no lock in this code, yet it's stuck in the same way as the two threads in Chapter 3, each holding what another one needs. This kind of standstill is called **thread starvation**.

The suspending version uses the same dispatcher and has no such problem. While `score` waits, it pauses and gives its thread back, so there is always one available for the inner work.

This isn't a rare accident. In 2024, Bob Brockbernd and his coauthors examined 55 confirmed coroutine-specific bugs from seven open-source Kotlin projects. Eleven of the 55 came from nesting `runBlocking` inside a coroutine. The paper names the assumption behind it:

> A common misconception is that the runBlocking builder can safely be used in non-suspending functions.

It feels safe because the function itself isn't suspending. What counts is who calls it, and that can change long after you wrote it. So keep `runBlocking` where you can see that no coroutine is above you, in `main` or at the border with a blocking framework. Everywhere else, make the function `suspend` and let its caller decide. The keyword will spread up through a few layers. That's a small nuisance, and it leaves an accurate record of which functions may wait.

## Try It on Your Own Code

Pick one suspending function in a project you work on, ideally one that touches a database or an external API. Log `Thread.currentThread().name` right before the slow call and again right after it.

If the names are different, the coroutine probably paused and resumed on another thread. If they're the same, it proves little, since a coroutine may well resume where it left off. In that case follow the call down until you find what does the waiting. If it's a blocking driver, check the thread name you logged. Is it a thread that can afford to wait, or one that all your other coroutines are counting on?
