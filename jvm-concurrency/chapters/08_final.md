# Chapter 8. Structured Concurrency and Scoped Values

We tend to think of structured concurrency as something new to learn. But you rely on its main idea every time you call a method. You call it, it does its work, and control comes back to the line where you called. If it throws, the exception comes to you. When it returns, it's finished.

Starting a thread breaks that agreement. You call `submit` and control comes back at once, while the work goes on somewhere else. It may finish later, or fail with nobody watching, or outlive the method that started it. In 2018, Nathaniel J. Smith compared this to the oldest villain in programming. Writing about Go, whose `go` statement starts a concurrent task, he said that "go statements are a form of goto statement": control goes off in a direction the surrounding code can't see.

His remedy was a block that doesn't end until everything started inside it has ended. The name for the idea is older. According to the JEP, the term was coined by Martin Sústrik and popularized by Smith. Java has been working on its own version for several years, and it solves a problem we've been carrying since Chapter 4.

## Work Ends in the Block That Started It

Remember what happened when birch failed on the executor version of the page. The caller saw the exception after 158 ms and left. Cobalt's call was still running.

```
stay page: 158 ms
cobalt when the caller left: CallStats[started=1, completed=0, ...]
cobalt after close():        CallStats[started=1, completed=1, ...]
```

We named that an orphaned task. In Chapter 5, `CompletableFuture` left us with the same thing. The futures knew about results, and nothing knew that the five calls belonged together.

**Structured concurrency** makes that relationship part of the code. When a task splits into subtasks, they all return to the block that started them. The block can't end while one of them is running. If one fails, the others can be told to stop. Failure and cancellation have a parent.

In Java, the block is a **task scope**, represented by the interface `StructuredTaskScope`. The tasks you start in it are its **subtasks**.

Before the code, a word about versions. Structured concurrency is a preview API, which means you compile and run with `--enable-preview` and the API may change between releases. It did change several times. The code in this chapter runs on JDK 27. JEP 543 proposes to finalize it in the same form, so it's scheduled to be final in JDK 28, which is planned for March 2027. If you're on JDK 25, the long-term support release, the ideas are the same and a few names differ. A section below has the translation.

## The Stay Page in a Scope

Here is the whole page, with all five calls.

```java
// ScopedStayPage.java
StayPage load(String hotelId)
        throws InterruptedException, ExecutionException {
    try (var scope = StructuredTaskScope.<Object>open()) {
        Subtask<Hotel> hotel =
                scope.fork(() -> catalog.find(hotelId));
        Subtask<Integer> score =
                scope.fork(() -> reviews.scoreTenths(hotelId));
        List<Subtask<Quote>> quotes = new ArrayList<>();
        for (QuoteSupplier supplier : suppliers) {
            quotes.add(scope.fork(() -> supplier.quote(hotelId)));
        }

        scope.join(); // waits for all, or throws on the first failure

        return new StayPage(hotel.get(), score.get(),
                quotes.stream().map(Subtask::get).toList());
    }
}
```

There are three steps, and every scope you write will have them. `open` creates the scope in a try-with-resources block. `fork` starts a subtask, each on its own virtual thread, and returns a `Subtask` right away. `join` waits for the outcome of the group.

The explicit `<Object>` is there because our subtasks return different types: a `Hotel`, an `Integer`, and three `Quote`s. The scope needs one type that covers them all. Each `Subtask` remembers its own, so `hotel.get()` still gives you a `Hotel` without a cast.

After `join()` returns normally, every subtask has succeeded, and `get()` hands over its result without waiting. Calling `get()` before `join()` is a mistake, and the API treats it as one. It throws an `IllegalStateException`, even if that particular subtask happens to be done. You don't read parts of the answer until the group has an outcome.

With everything healthy, the page behaves as you'd expect.

```
stay page: 417 ms
best: Quote[supplier=cobalt, hotelId=h-42, cents=12900]
```

As before, these numbers are one run on one laptop, and the page takes about as long as its slowest call. Compare the code with Chapter 5, though. There's no executor to pass around, no `unchecked` wrapper, and no `allOf`. It reads from top to bottom, like the sequential version in Chapter 1.

## When Birch Fails

Now we take birch down again. It fails after 100 ms, while three other calls are still in progress.

```
stay page: 115 ms
caller got: java.util.concurrent.ExecutionException:
    nightjar.common.SupplierException: birch is down
aurora when the caller left:
    CallStats[started=1, completed=0, interrupted=1, ...]
cobalt when the caller left:
    CallStats[started=1, completed=0, interrupted=1, ...]
cobalt 500 ms later:
    CallStats[started=1, completed=0, interrupted=1, ...]
```

Two things improved over Chapter 4. The caller heard about the failure when it happened, instead of after waiting for aurora first. And aurora and cobalt were interrupted. By the time the caller had its exception, both calls had stopped, and half a second later nothing had changed.

```mermaid
flowchart TB
  P["load(): owns the scope"] --> S["task scope"]
  S --> H["catalog: done"]
  S --> R["reviews: interrupted"]
  S --> A["aurora: interrupted"]
  S --> B["birch: fails"]
  S --> C["cobalt: interrupted"]
  B -->|"1. failure"| S
  S -->|"2. join() throws"| P
```
Figure 1. One subtask fails, the scope cancels the rest, and the failure goes to the parent

Follow the arrows in Figure 1. Birch's failure goes up to the scope. The scope cancels what's still running, and `join()` throws an `ExecutionException` with birch's exception as its cause.

Then comes the part that's easy to miss: the closing brace. As the try block ends, `close()` waits until every subtask's thread has really finished. That's the guarantee. When `load` has returned or thrown, nothing it started is still running.

It also means that a subtask which ignores cancellation can hold you up. Canceling a scope interrupts its threads, and in Chapter 4 we saw that an interrupt is a request. `Thread.sleep` and most blocking calls respond to it. A loop that catches `InterruptedException` and carries on does not. We tried one that kept going for a full second in a scope with a 300 ms timeout, and the caller got away only after a second. As JEP 543 puts it, "subtasks must be coded so that they finish as soon as possible when interrupted."

So a scope doesn't make bad code cancelable. If cobalt's client library ignores interrupts, give that call its own timeout, as you would have done anyway.

Nor does an interrupt undo anything. When we stop waiting for a quote, nothing is lost, because a quote only reads data. Suppose the subtask had been a request to reserve a room at the supplier. The request may already have arrived, and the supplier may already have acted on it. Before you put a call that changes something into a scope, decide what you'll do if it's interrupted halfway. For reads, which is what most fan-outs are, the question doesn't come up.

### Scopes Inside Scopes

A subtask is ordinary code, so it can open a scope of its own. Suppose the quote part of the page grows until we move it into a separate method, with its own scope and three forks. The page forks that method as one of its subtasks. We now have a small tree: the page at the top, the quote method below it, and the suppliers at the bottom.

Cancellation travels down that tree without extra code. If the catalog fails, the page's scope interrupts the thread that runs the quote method. That thread is waiting in its own `join()`, which responds to the interrupt by throwing. The inner scope then cancels its forks and waits for them to end, and only after that can the outer scope close. We tried a two-level version with cobalt at the bottom and a failing call at the top. After about 110 ms, cobalt had been interrupted and the caller had its exception.

This is what makes scopes pleasant to work with as code grows. The author of the page doesn't need to know that the quote method uses concurrency. From outside, it's a method that returns or throws, and either way it's finished.

## Choose the Policy

The scope we opened has a policy built in: all subtasks must succeed, and the first failure ends the group. It's all-or-nothing, and it's what `open()` without arguments gives you. Other situations need other policies, and an object called a **joiner** expresses them. You pass it to `open`, and it decides when the scope is finished and what `join()` returns.

Suppose we only want the quotes. The subtasks now all have the same type, so the joiner can collect the results for us.

```java
// ScopePolicies.java
static List<Quote> allQuotes(List<FakeSupplier> suppliers)
        throws InterruptedException, ExecutionException {
    try (var scope = StructuredTaskScope.open(
            Joiner.<Quote>allSuccessfulOrThrow())) {
        suppliers.forEach(s -> scope.fork(() -> s.quote("h-42")));
        return scope.join();
    }
}
```

`allSuccessfulOrThrow` has the same policy as the default, and its `join()` returns a `List<Quote>` in the order the subtasks were forked. There are no subtask variables to keep.

Sometimes one answer is enough. Perhaps three mirrors serve the same data, and you'll take whichever is first. The joiner for that is `anySuccessfulOrThrow`, and it's the only line that changes. Run against our three suppliers, it returns a single `Quote`.

```
first quote: 166 ms
Quote[supplier=aurora, hotelId=h-42, cents=14900]
  aurora  completed=1 interrupted=0
  birch   completed=0 interrupted=1
  cobalt  completed=0 interrupted=1
```

Aurora answered first, and the scope canceled the other two. If aurora had failed, the scope would have gone on waiting for birch, because this joiner looks for a success. It throws only when nobody succeeds. (For real prices it's a poor policy, of course. The fastest supplier is our most expensive.)

These factories also have versions that take a function from the original exception to one of your own. It's a good way to keep `ExecutionException` out of the rest of your code. The method that owns the scope can then throw something your application already knows how to handle, and its callers don't need to know that threads were involved.

Create a new joiner for every scope. A joiner may collect results inside itself, and one that you keep in a static field and use again would mix one request's results with another's. JEP 543 calls this "critical."

## Add a Deadline

A scope can carry a timeout. You set it with the second argument to `open`, a function that receives the default configuration and returns the one you want.

```java
// ScopePolicies.java
try (var scope = StructuredTaskScope.open(
        Joiner.<Quote>allSuccessfulOrThrow(),
        cf -> cf.withTimeout(DEADLINE))) {
    // ...
```

The configuration object is immutable, and that leads to a common mistake. `withTimeout` returns a new configuration. If you write a longer lambda that calls `cf.withTimeout(...)` on one line and `return cf` on the next, it compiles, it runs, and there's no timeout. Return the value that `withTimeout` gives you.

With `DEADLINE` at 300 ms, cobalt can't make it.

```
all quotes within 300 ms: 310 ms
caller got: java.util.concurrent.ExecutionException:
    java.util.concurrent.StructuredTaskScope$CancelledByTimeoutException
```

A timeout arrives as an `ExecutionException`, just like a failed subtask. Look at its cause to tell the two apart. The policy is still all-or-nothing, so aurora's and birch's quotes are lost, although both had arrived.

For a price comparison page we'd rather keep them. That's the best-effort policy from Chapter 5, and no built-in joiner does quite that, so we write one.

```java
// QuotesSoFar.java
final class QuotesSoFar
        implements Joiner<Quote, List<Quote>, RuntimeException> {
    private final Queue<Quote> arrived = new ConcurrentLinkedQueue<>();

    @Override
    public boolean onComplete(Subtask<Quote> subtask) {
        if (subtask.state() == Subtask.State.SUCCESS) {
            arrived.add(subtask.get());
        }
        return false; // false = don't cancel the scope
    }

    @Override
    public List<Quote> result() {
        return List.copyOf(arrived);
    }

    @Override
    public List<Quote> timeout() {
        return List.copyOf(arrived);
    }
}
```

The interface has three type parameters: what the subtasks return, what `join()` returns, and which exception `join()` may throw. We use `RuntimeException` for the last one because this joiner has no failure to report.

`onComplete` is called each time a subtask finishes. The subtasks' own threads call it, possibly at the same moment, so the quotes go into a `ConcurrentLinkedQueue`. This is Chapter 3's shared state in a small corner of our own code. A failed quote is simply skipped.

When every subtask has finished, `join()` returns `result()`. When time runs out, it calls `timeout()` instead. A joiner with an all-or-nothing policy would throw there. Ours returns what it has.

We open the scope with `new QuotesSoFar()` and the same 300 ms.

```
quotes so far at 300 ms: 302 ms
[Quote[supplier=aurora, ...], Quote[supplier=birch, ...]]
  aurora  completed=1 interrupted=0
  birch   completed=1 interrupted=0
  cobalt  completed=0 interrupted=1
```

The traveler sees $139 after about 300 ms, exactly as in Chapter 5. Only the last line is different. There, cobalt went on working after the page had been sent. Here it was interrupted. We gave up the same quote and got the thread back.

One duty remains with the caller. If all three suppliers are down, `QuotesSoFar` returns an empty list without complaint. The code that builds the page has to decide what an empty list means.

### If You're on JDK 25

JDK 25 has the same scopes under a slightly older API, also as a preview. `open`, `fork`, `join`, and `withTimeout` look the same. These parts differ:

| What you want | JDK 27 | JDK 25 |
|---|---|---|
| Result of `allSuccessfulOrThrow()` | `List<T>` | `Stream<Subtask<T>>` |
| First success | `anySuccessfulOrThrow()` | `anySuccessfulResultOrThrow()` |
| A subtask failed | `ExecutionException`, checked | `FailedException`, unchecked |
| Time ran out | `ExecutionException` with cause `CancelledByTimeoutException` | `TimeoutException` |
| Timeout in a custom joiner | implement `timeout()` | no such method |
| Type parameters of `Joiner` | three, the last one for the exception | two |
| Parameter of `onComplete` in a `Joiner<T, ...>` | `Subtask<T>` | `Subtask<? extends T>` |

The two JDK 25 exceptions are nested in `StructuredTaskScope`. Don't confuse its `TimeoutException` with the one in `java.util.concurrent`. For the stay page itself, the only change is the `throws` clause, since the failure is unchecked. Collecting the quotes takes one more step.

```java
// ScopedStayPage25.java
return scope.join().map(Subtask::get).toList();
```

The behavior matches. Here is the failure and then the timeout on JDK 25.

```
birch down: 108 ms
caller got: java.util.concurrent.StructuredTaskScope$FailedException:
    nightjar.common.SupplierException: birch is down
cobalt: CallStats[started=1, completed=0, interrupted=1, ...]
timeout: 306 ms
caller got: java.util.concurrent.StructuredTaskScope$TimeoutException
```

A best-effort joiner like `QuotesSoFar` needs the changes in the last three rows of the table. Then keep the joiner in a variable, catch the scope's `TimeoutException`, and ask the joiner for what it has collected.

Older articles use `ShutdownOnFailure` and `ShutdownOnSuccess`. Those classes were removed in JDK 25, and code that uses them no longer compiles there. Even the text of JEP 506, the scoped values proposal delivered in the same release, still shows them. Appendix A has the full version map.

### Should You Use a Preview API?

That's a decision for your team, and it's a fair question to ask about something that has changed as often as this. Class files built with preview features run only on the JDK release they were built for, so every upgrade means a recompile and possibly some edits. In exchange you get code with an owner for every task.

A middle course is to keep scopes in one or two classes with ordinary method signatures, like our `load`. If the API changes, the edit stays small. If your team would rather wait for the final version, keep fan-out in equally few places now. You'll have less to replace later. The habits from this chapter apply in the meantime: start the work and wait for it in the same method, cancel what you no longer need, and decide the failure policy on purpose.

## Carry Context with Scoped Values

Nightjar gives each request an id so that log lines from the same request can be found together. The id is needed deep in the code, in methods that otherwise have no interest in it. Passing it as a parameter through every method would clutter all of them.

The traditional answer is a `ThreadLocal`. It has worked for decades, and it has some rough edges. Any code can change the value at any time. It stays until somebody remembers to remove it. And a plain `ThreadLocal` isn't visible in the subtasks we fork, because they run on other threads.

A **scoped value** covers the same need with stricter rules. You bind it to a value for the duration of one call. Everything called from there can read it. When the call ends, so does the binding. Scoped values have been final since JDK 25, so this part needs no preview flag when you use it without a task scope.

```java
// TraceContext.java
static final ScopedValue<String> REQUEST_ID = ScopedValue.newInstance();

static void handle() throws Exception {
    System.out.println("handler:            " + REQUEST_ID.get());
    try (var scope = StructuredTaskScope.open()) {
        scope.fork(() -> System.out.println(
                "forked subtask:     " + REQUEST_ID.get()));
        scope.join();
    }
    try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
        executor.submit(() -> System.out.println(
                "submitted to an executor: bound = "
                        + REQUEST_ID.isBound())).get();
    }
}
// ...
ScopedValue.where(REQUEST_ID, "req-7f3a").call(() -> {
    handle();
    return null;
});
```

`where` pairs the scoped value with a request id, and `call` runs the code for which that pairing holds. If you don't need a result, use `run` instead. The program reads the id in four places.

```
handler:            req-7f3a
forked subtask:     req-7f3a
submitted to an executor: bound = false
after the call:     bound = false
```

The handler sees the id, and so does the forked subtask. The scope passes the binding down, and that's safe because it knows the subtask will end before the binding does. The task we submitted to an executor gets nothing. An executor's task can outlive the request, so there's no block to tie the value to. If you call `get()` there, you'll get a `NoSuchElementException`. This is the rule to remember when an id goes missing from your logs: bindings follow `fork`, and they don't follow `submit`.

There's no `set` method. Code further down can bind a new value for a call of its own, and when that call ends the previous value is visible again, but nobody can change what the caller sees. When you read a scoped value, you know that it came from somewhere above you on the call path.

That covers data that flows one way, from caller to callee: a request id, the current user, a deadline. It doesn't replace a `ThreadLocal` that holds a cache, a use we already gave up in Chapter 7. And existing `ThreadLocal`s for context keep working on virtual threads, so there's no hurry to convert them. Many frameworks and logging libraries still depend on them.

## When a Scope Is the Wrong Shape

The rule that work ends in the block that started it is also the way to tell when you shouldn't use a scope.

Some work is supposed to outlive the request. After a booking, Nightjar sends a confirmation email, and the guest shouldn't have to wait for the mail server. A scope would make them wait, because it can't close until the subtask ends. That kind of work needs an owner that lives longer, such as an executor that belongs to the application or, if the email must not be lost in a restart, a durable queue.

A single call doesn't need a scope either. If you have nothing to run alongside it, call the method. And for splitting a large calculation into pieces, virtual threads bring no benefit, as Chapter 6 showed. The `ForkJoinPool` and parallel streams are made for that.

Finally, a scope doesn't limit anything. A hundred requests that fork a call to cobalt still add up to a hundred calls. The semaphore from Chapter 7 stays where it was, inside the supplier client.

### Key Points

- A scope doesn't close until all its subtasks have ended, so no work is orphaned.
- When one subtask fails, the default policy interrupts the others and `join()` throws. Subtasks have to respond to interrupts for this to work.
- The joiner states the policy: all, first success, or your own. Use a new one for each scope.
- `withTimeout` returns a new configuration. If you drop it, there's no deadline.
- Scoped values reach forked subtasks. They don't reach tasks submitted to an executor.

We now have an answer to the last of Chapter 1's four questions, "Who cleans up?" The block does. Take the word "thread" out of this chapter's rules, and what's left is how Kotlin's coroutines work by default.
