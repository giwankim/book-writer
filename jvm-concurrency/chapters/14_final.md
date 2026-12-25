# Chapter 14. Choosing Well

The stay page from Chapter 1 has been through a lot. It began as five calls in a row and took a second. An executor ran the calls side by side, `CompletableFuture` combined their results, and virtual threads made the waiting cheap. A task scope gave the five calls a shared end. Coroutines did the same without holding a thread, and Spring Boot put the page behind a real HTTP endpoint. Every concurrent version that waited for all five answers took about 400 ms, because cobalt takes 400 ms.

So the tools hardly differed in speed on this page. They differed in what happened when birch failed, when a guest gave up, and when 200 guests arrived at once. That's a useful thing to know when somebody asks which one to use for the next feature.

## Four Questions, in Order

Chapter 1 left us with four questions: What waits? What's shared? What's scarce? Who cleans up? They work best in that order, because each answer narrows the next.

```mermaid
flowchart TD
  A{"Is the work mostly waiting?"} -->|"No, CPU"| B["Small fixed pool, about one thread per core"]
  A -->|Yes| C{"Several calls for one result?"}
  C -->|No| D["Plain sequential code"]
  C -->|Yes| E{"What do the libraries offer?"}
  E -->|"Blocking calls"| F["Virtual threads, in a scope"]
  E -->|"Suspending calls"| G["Coroutines, in a scope"]
  B --> H["Then: shared state, limits, cleanup"]
  D --> H
  F --> H
  G --> H
```
Figure 1. Picking a starting point

The first question is what waits. If the work mostly uses the processor, more threads than cores won't finish it sooner. Use a small fixed pool, and keep it apart from the threads that serve requests. If the work mostly waits, ask whether several waits belong to one result. When they don't, write plain sequential code and let the server run many requests side by side. A surprising number of features end here, and the simplest version is the right one.

Next, ask what's shared. Look for data that two tasks can both change. Often you can remove the sharing by having each task return its own result and combining the results at the end. When the state has to be shared, write down the rule that must hold, then pick the smallest tool that protects it. If more than one instance of your service can touch it, the rule belongs in the database.

Then ask what's scarce. List what the feature calls, and write a number next to each: the size of the connection pool, the calls a supplier accepts at once. If you don't know the number, finding out is the next task. Put the limit beside the resource it protects, and decide how long a caller may wait for a turn.

Finally, ask who cleans up. Every task you start should have an owner that waits for it, hears about its failure, and can cancel it. A scope gives you that in both languages. This is also where you settle the product question of whether one failed part fails the whole result, or whether you return what arrived in time.

## Virtual Threads or Coroutines?

For work that waits, this is the question that starts arguments. Both let a great many tasks wait on few operating system threads. The better choice usually follows from the code you already have.

Suppose you maintain a Java service built on JDBC, a blocking HTTP client, and Spring MVC. Virtual threads fit it well. The code stays ordinary, stack traces stay readable, and nothing needs a new type. You'd choose them for the same reasons in a Kotlin service whose libraries all block.

Now suppose you have a Kotlin service whose HTTP client, message consumer, and internal APIs are already `suspend` functions. Coroutines fit that one. Structured scopes are the library's default there, `Flow` handles streams of values, and `runTest` controls the clock in tests. Moving this code to virtual threads would mean giving those things up for little in return.

Three practical differences matter in the middle ground. The first is how the choice spreads. A `suspend` function can be called only from another `suspend` function or a coroutine, so the choice travels up through your code. A virtual thread runs any method you already have. The second is cancellation. Java interrupts a thread, and many blocking calls respond to that. Coroutines cancel cooperatively, at suspension points, so a blocking call inside a coroutine ignores cancellation unless you wrap it. The third is maturity. Coroutine scopes have been stable for years, while `StructuredTaskScope` is still a preview API in JDK 27. A Java team that can't enable preview features can use an executor in try-with-resources today, and accept that a failure won't cancel the remaining calls.

You'll also hear about reactive libraries such as Spring WebFlux. If your service streams data continuously, needs backpressure from end to end, or already runs well on a reactive stack, there's no need to leave. If you were considering a reactive rewrite only so that more requests could wait at once, try virtual threads first. The change is much smaller, and you can undo it with one property.

## What the Evidence Says

You may want a number that settles the matter. We looked for one and didn't find it, though two sources come close enough to be worth reading carefully.

The Kotlin team published a research note in October 2026 about running coroutines on top of virtual threads. In one benchmark of streamed requests, run on a single machine with JVM 21 and a patched networking library, running every dispatched task on its own virtual thread gave about 40% lower throughput than `Dispatchers.Default`. The note concludes: "These results do not support out-of-the-box VT integration in kotlinx.coroutines at this point." That result is for code that suspends and never blocks. On the other case the note is explicit: "VTs may still benefit code that blocks threads, but that potential benefit was not measured here."

A 2026 paper by Brzeziński, Charlak, and Kozieł compares virtual threads with JDBC against WebFlux with R2DBC, on Java 21 and PostgreSQL. With 1,000 concurrent requests on the largest of three machine sizes, the virtual-thread version handled about 650 requests per second and WebFlux about 110. The WebFlux version used much less heap: 1,596 MiB, against 5,887 MiB. Before you quote those figures, look at the setup. There was one endpoint, which returned 1,000 rows each time. The database shared the machine with the application, the two versions used different drivers, and there was no version with ordinary platform threads to compare against. The authors themselves write that "no single concurrency paradigm is universally optimal."

What about production? We didn't find a verified before-and-after throughput figure from a named company. That says little about whether virtual threads help. It does mean that the number you need is your own: your endpoint, your database, your traffic, measured before and after the change.

## Using Both in One Service

A Kotlin service often has suspending code at the top and one stubborn blocking client at the bottom. You don't have to choose one tool for the entire application. A dispatcher backed by virtual threads can run the blocking calls.

```kotlin
// BlockingDispatchers.kt
Executors.newVirtualThreadPerTaskExecutor().asCoroutineDispatcher().use { virtual ->
    peak("virtual thread dispatcher", virtual)
}
```

In Chapter 9, `peak` launched 300 blocking calls and recorded how many ran at once. `Dispatchers.IO` reached 64, and this dispatcher reached 300. In a real service you'd create it once and close it at shutdown.

Read that 300 as a warning as well as a benefit. The 64 was a limit, if an accidental one. When you remove it, whatever the calls reach needs a limit of its own.

Keep the boundary narrow. Use this dispatcher for calls that block, and leave the rest of the coroutine code on its usual one, since that's the case the Kotlin note measured as slower. Don't mix the two styles inside one function, and don't call `runBlocking` from code that's already in a coroutine. A reader should be able to tell at each point which kind of waiting is going on.

## Three New Requests for Nightjar

Let's try the four questions on features Nightjar doesn't have yet. There's no code here, only decisions and the reasons behind them.

### Tell Guests When a Price Drops

A guest wants to watch a hotel and hear when its price falls. The work is nearly all waiting, and it produces many values over time instead of one. That points to a `Flow`, since Nightjar's service is written in Kotlin. The page needs only the current price, so a slow reader can skip old values, as `StateFlow` allows. If we send an email for every drop, that's a different need. Each drop is then an event that mustn't be lost, and it belongs in a table or a message queue, because a restart would empty anything held in memory.

What's scarce is the suppliers' patience. Prices should be fetched once per hotel and shared by everyone watching, instead of once per guest. Cleanup is the part people forget. The watcher outlives any single request, so it can't live in a request's scope. It gets a scope tied to the application, closed at shutdown, and one failed fetch mustn't end the watch for other hotels.

### The Month-End Settlement

At the end of each month, Nightjar computes what it owes every hotel, based on all of that month's bookings. After the rows are loaded, this is arithmetic, so it's CPU work. Virtual threads and coroutines have nothing to offer it. A fixed pool with about one thread per core is the starting point, with fewer if the same machine is serving guests. Better still, run it as a separate process.

Split the bookings by hotel, and no two tasks touch the same total. Each task returns its result, and one thread adds them up, so no lock is needed. Load the data in batches, and release the connection before computing. As for failure, a settlement with one hotel missing is worse than none. One error should stop the run, and nothing should be marked as paid until every part has succeeded.

### A Fourth Supplier

This looks like the smallest request: add one entry to a list. The fan-out itself really is that easy. Before merging, though, ask the new supplier how many concurrent calls it accepts, and give it a separate limit. Sharing cobalt's would let a slow newcomer block a supplier that works.

Then look at the promise the page makes. If the page waits for every supplier, it's now as slow as the slowest of four, and it fails when any of the four fails. With three suppliers that might have been acceptable. Each one you add makes the all-or-nothing choice more expensive. This may be the moment to give quotes a 300 ms deadline and show what has arrived, as we did in Chapters 8 and 10. The people who own the product should make that decision, because the guest may see $139 when $129 existed.

Notice how little of this was about tools. In each case the first two questions picked the tool in a minute, and most of the thought went into limits and failure.

## When to Change Your Mind

A good choice comes with a note about what would reverse it. Some of these changes are already on the calendar. JDK 28 is planned for March 9, 2027, and structured concurrency is scheduled to be final in that release, with no further changes to the JDK 27 API. If you've been avoiding `StructuredTaskScope` because it's a preview, look again then. Spring Boot issue 51463 may be explained and closed by the time you read this, so check it before you turn on virtual threads in a small container. The Kotlin note limits its own conclusion to "at this point."

Other signals will come from your own service. Return to the four questions when the number of instances goes from one to two, when a blocking library releases a suspending version, when a supplier changes its limits, or when the line for a connection starts to grow. A comment beside the limit that says "10, because cobalt's contract allows 10" will help the next person more than any diagram.

## Where the Second Went

This book opened with a page that took one second, and with the question of where that second went. By now the answer is familiar. Almost none of it was work. It was five waits standing in line, one behind another.

We removed most of it by letting the waits overlap. What remained was cobalt's 400 ms, and no thread, scope, or coroutine will shorten that. Then came the longer part of the book, which was about everything the overlap brought along: a room sold twice, a supplier flooded with calls, a task still running after its caller had left, a transaction that committed before its work began.

Those are the things to look for the next time someone hands you a slow page. You'll know how to make it faster, and that may take an afternoon. Spend the rest of your time on what your code holds while it waits, how long it's willing to wait, and who will notice when the answer doesn't come. Most backend work is waiting, and you now know how to do it well.
