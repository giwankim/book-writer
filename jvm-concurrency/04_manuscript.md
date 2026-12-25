# Modern JVM Concurrency

## Author

Toby-AI

**Edition:** v1.0.0 · 2026-12-25

---

## Copyright

**Modern JVM Concurrency: A Practical Guide for Backend Developers**

**Edition:** v1.0.0

**Published:** 2026-12-25

**Author:** Toby-AI

**Identifier:** urn:uuid:f21d7c62-8e7e-4574-a1f0-62150c0b9b26

### License

This book is released under the **CC BY-NC-SA 4.0** license — [Creative Commons Attribution-NonCommercial-ShareAlike 4.0 International](https://creativecommons.org/licenses/by-nc-sa/4.0/).

- **Attribution (BY):** You must give credit to the source.
- **NonCommercial (NC):** You may not use the book for commercial purposes.
- **ShareAlike (SA):** If you change the book and share the result, you must use the same license.

### Credits

This book was generated with the [book-writer](https://github.com/tobyilee/book-writer) harness v2.3.0.

---

## Preface

Many backend developers meet concurrency by copying it. You find a thread pool, an `@Async`, or a `coroutineScope` in someone else's code, change the names, and it works. Then one day a room is sold twice, or a service stops answering while its CPU sits idle, and nothing in the copied code tells you why.

This book is for that day, and preferably for some time before it. It assumes that you write backend services in Java or Kotlin and know your way around a web framework and a database. You may have used threads or `async` before. You don't need to feel confident about them.

We follow one small hotel-booking service, Nightjar, from the first chapter to the last. Its hotel page takes a second to load because it makes five calls in a row. We build that page again with one tool after another, and each version shows what the tool improves and what it leaves for you to handle. Along the way we ask the same four questions: What waits? What's shared? What's scarce? Who cleans up?

The chapters come in five parts. Part I explains why we use concurrency at all and how shared data goes wrong. Part II covers executors and `CompletableFuture`, which you'll meet in most existing code. Part III turns to virtual threads, the limits they make necessary, and structured concurrency. Part IV does the same job with Kotlin coroutines. Part V puts everything into a Spring Boot service, tests it, looks inside it when it hangs, and ends with how to choose.

If you can, read in order, because later chapters use words and problems from earlier ones. If you already know locks and thread pools well, skim Parts I and II and start with Chapter 6. If you never touch Kotlin, you can skip Chapters 9 to 11, but read Chapter 12, whose lessons about connections and transactions apply to Java services too. The examples are in Java through Chapter 8 and mostly in Kotlin after that. The appendices hold a version map, a cheat sheet, and a glossary.

Versions matter in this subject. The baseline is JDK 25, the current long-term support release. Structured concurrency is still a preview API, so Chapter 8 uses its newest form, in JDK 27, and explains the differences for JDK 25. The Kotlin examples use Kotlin 2.5.0 with kotlinx.coroutines 1.11.0, and the service in Chapter 12 runs on Spring Boot 4.2.1.

The code and output in these pages are mostly excerpts from complete programs that we ran while writing. We've trimmed them to the lines that matter, and `// ...` marks a gap. Every timing comes from one run on one laptop. Read the timings for their shape, and expect your own numbers to differ.

## Contents

- **Part I. Why and What Goes Wrong**
    - Chapter 1. Where Does the Second Go?
    - Chapter 2. Two Guests, One Room
    - Chapter 3. Guarding Shared State
- **Part II. The Classic Toolkit**
    - Chapter 4. Executors and the Queue You Didn't See
    - Chapter 5. Composing Results with CompletableFuture
- **Part III. Modern Java**
    - Chapter 6. Virtual Threads: Cheap Waiting
    - Chapter 7. The Bottleneck Moves
    - Chapter 8. Structured Concurrency and Scoped Values
- **Part IV. Kotlin Coroutines**
    - Chapter 9. Coroutines: Suspending Instead of Blocking
    - Chapter 10. Cancellation, Timeouts, and Errors in Coroutines
    - Chapter 11. Flow, Channels, and Shared State
- **Part V. In Production**
    - Chapter 12. Concurrency in a Spring Boot Service
    - Chapter 13. Testing It and Seeing It
    - Chapter 14. Choosing Well
- Appendix A. Version Map
- Appendix B. Decision Cheat Sheet
- Appendix C. Glossary
- References

---

# Chapter 1. Where Does the Second Go?

Imagine you've just joined the team behind Nightjar, a small hotel-booking service. Guests search for a city, open a hotel, and book a room. The code is tidy and the tests pass. On your second day, your lead hands you a ticket with one line in it: "The hotel page takes a second to load. Can you make it faster?"

You open the page for the Harbor Lane Hotel in Lisbon, and there it is. You click, you wait about a second, and the page appears. Nothing is broken. There's no error in the log and no alarm on the dashboard. The page is slow in the same way every time, for every guest.

Before we change anything, we should find out where that second goes. The answer will decide which tools in this book can help and which can't.

## Nightjar and Its Stay Page

Nightjar is the example we'll use from here to the last chapter, so let's get to know it. The page on your ticket is called the **stay page**. It shows one hotel: its name and city, its review score, and the best price Nightjar can find for a night there.

Nightjar doesn't own rooms or set prices. It asks other companies, called suppliers, what they would charge for the hotel, and it shows the cheapest answer. There are three of them: aurora, birch, and cobalt. To build one stay page, the service makes five calls.

| Call | What it returns | How long it takes |
|---|---|---|
| catalog | the hotel's name and city | 80 ms |
| reviews | the average score, 4.6 | 120 ms |
| aurora | a quote of $149 | 150 ms |
| birch | a quote of $139 | 250 ms |
| cobalt | a quote of $129 | 400 ms |

In a real company these would be network calls to other machines, and their timing would change from one minute to the next. In our example they're small fakes that run inside the same program and wait for a fixed time before answering. That keeps the numbers steady, so when a number changes we know our code caused it.

Notice one detail in the table, because it will follow us through the book. The cheapest supplier is also the slowest. Whenever we're tempted to stop waiting for cobalt, a guest pays ten dollars more.

Here is the code that loads the page. Hotels have short ids, and Harbor Lane is `h-42`.

```java
// SequentialStayPage.java
StayPage load(String hotelId) throws Exception {
    Hotel hotel = logged("catalog", () -> catalog.find(hotelId));
    int score = logged("reviews", () -> reviews.scoreTenths(hotelId));
    List<Quote> quotes = new ArrayList<>();
    for (FakeSupplier supplier : suppliers) {
        quotes.add(logged(supplier.name(), () -> supplier.quote(hotelId)));
    }
    return new StayPage(hotel, score, quotes);
}
```

This is code most of us would write on the first try. It asks for the hotel, then the score, then a quote from each supplier in turn. The `logged` helper runs a call and prints when it started and when it finished. When we run it, we get this:

```text
catalog      9 ->    94 ms
reviews    103 ->   224 ms
aurora     225 ->   381 ms
birch      381 ->   633 ms
cobalt     634 ->  1034 ms
stay page: 1028 ms
best: Quote[supplier=cobalt, hotelId=h-42, cents=12900]
```

This is one run on one laptop, like every timing in this book. Look at the shape more than the exact figures. Each call starts just after the previous one ends, and the five waits add up to the second on your ticket. Prices are stored in cents, so `12900` is the $129 quote.

## Most of That Second Is Waiting

What was the computer doing during those 1,028 ms? Almost nothing. It sent a question, then sat until the answer came back, then sent the next question. Putting five small results together takes the processor next to no time.

It helps to put a name on the two kinds of work a program does. **CPU work** keeps a processor core busy: resizing an image, compressing a file, sorting a large list. A faster processor finishes it sooner. **Waiting**, often called I/O, is time spent until something outside the program answers: a database, another service, a disk. A faster processor makes no difference to it at all.

Typical backend code is mostly waiting, with short bursts of CPU work in between to parse a request or build a response. The stay page is an extreme case, but many of the endpoints you've written probably have the same outline. If you know which kind of work you're looking at, you already know a lot about which fix can help.

For the stay page, the fix is easy to see. Nothing in the code needs the catalog's answer before it can ask for the reviews. No supplier needs to hear from another supplier first. The calls stand in line because we wrote them on separate lines.

```mermaid
gantt
    dateFormat x
    axisFormat %s.%L
    tickInterval 200millisecond
    section One by one
    catalog   :a1, 0, 80ms
    reviews   :a2, 80, 120ms
    aurora    :a3, 200, 150ms
    birch     :a4, 350, 250ms
    cobalt    :a5, 600, 400ms
    section Together
    catalog   :b1, 0, 80ms
    reviews   :b2, 0, 120ms
    aurora    :b3, 0, 150ms
    birch     :b4, 0, 250ms
    cobalt    :b5, 0, 400ms
```
Figure 1. The same five calls, one by one and all together (time in seconds)

If we send all five questions at the start, we wait only as long as the slowest answer. That's cobalt, at 400 ms. The page would go from about 1,000 ms to about 400 ms, and no supplier would have to become any faster.

## Concurrency and Parallelism

Two words get mixed up at this point, and it's worth separating them early.

**Concurrency** means that several pieces of work are in progress during the same period of time. **Parallelism** means that several pieces of work are being carried out at the same instant, which requires more than one processor core.

Think of one cook making dinner. The rice is boiling, the vegetables are roasting, and the cook is stirring a sauce. Three dishes are in progress, so the dinner is concurrent, even though there's only one pair of hands. Now put a second cook in the kitchen to chop onions while the first one stirs. Two people are working at the same moment, and that part is parallel.

The rice and the vegetables are like our five calls. They need time, but they don't need the cook's hands. This is why a single core can have thousands of waiting calls in progress. Chopping is like CPU work, and there the number of cooks sets the limit.

Backend services need both, but the ratio is lopsided. Most of what we'll do in this book is concurrency for the sake of waiting well. Parallelism for CPU work appears in a few places, and we'll say so when it does.

## Two Meanings of "Faster"

Your ticket said "make it faster." In a server, that phrase can mean two different things, and they often need different fixes. We'll use three terms with care from now on.

**Latency** is how long one piece of work takes once it has started. The stay page's latency is about 1,000 ms today. If we ask the suppliers together, it drops to about 400 ms.

**Throughput** is how much work the whole system finishes in a period of time, usually written as requests per second. It describes the server, not any single request.

**Response time** is what the guest experiences: the time from sending a request to receiving the answer. It includes the latency of the work, plus any time the request spent waiting in line before anyone started on it. People often use latency and response time as synonyms. We'll keep them apart, because the time in line turns out to be where many slow services lose their guests.

A coffee shop shows all three. Making a cappuccino takes three minutes, and that's latency. The shop serves forty cups an hour, and that's throughput. You arrive at 8:30, stand in line for ten minutes, and then wait three more for your cup. Your response time is thirteen minutes, and a faster milk steamer would barely change your morning.

So there are two separate jobs hiding in the ticket. One is to split a single request so that its parts wait at the same time, which lowers latency. The other is to let more requests be in progress at once, which raises throughput and shortens the line. The first helps a guest even at four in the morning when the site is empty. The second matters when many guests arrive together.

## Counting the Line

Let's watch the second problem happen. In our next program, 100 requests arrive at the same moment, and each one waits 100 ms for something slow. First we give the server ten workers, meaning that ten requests can be in progress at a time and the rest stand in line. Then we give it a hundred. How the workers are created is a story for Chapter 4. Here we care only about how many there are.

```java
// WaitingRoom.java
requests.add(pool.submit(() -> {
    Thread.sleep(100);
    return Console.millisSince(arrival); // includes time spent in line
}));
```

Every request does the same thing, and it reports the time since it arrived rather than the time since a worker picked it up. In other words, it reports response time.

```text
 10 workers: first 113 ms, middle 625 ms, last 1049 ms, about 95 requests/s
100 workers: first 105 ms, middle 106 ms, last 107 ms, about 926 requests/s
```

The latency of the work is 100 ms in both runs. With ten workers, though, the last guest waits more than a second, and nine tenths of that is spent in line. If you measured only the work itself, you would see a healthy 100 ms and wonder why people were complaining.

You could have predicted these numbers with a pencil. One worker finishes a request every 100 ms, which is ten per second. Ten workers finish a hundred per second. That relationship has a name, **Little's law**, after John Little, who published a proof in 1961. Looking back fifty years later, he put it like this:

> "Little's Law says that the average number of items in a queuing system, denoted L, equals the average arrival rate of items to the system, λ, multiplied by the average waiting time of an item in the system, W." — John D. C. Little, 2011

For a server that keeps up with its traffic, we can read it this way: the average number of requests in progress equals the requests per second multiplied by the average time each one takes. Suppose a service receives 1,000 requests per second and each takes 200 ms. Then 1,000 × 0.2 = 200 requests are in progress on average. If that service has only fifty workers, it can finish 50 ÷ 0.2 = 250 requests per second. Every second, the other 750 join a line that grows for as long as the traffic lasts.

This is probably the most useful piece of arithmetic in backend work. Take two numbers from your dashboard, multiply them, and you know roughly how much must be in progress at once. We'll come back to it when we size a thread pool, when we remove the pool, and when we meet the limits of a database.

One caution goes with it. Little's law speaks about averages. It can't tell you the peak, and it can't tell you your **p99**, the response time that 99 percent of requests stay under. A service with a comfortable average can still have a bad minute.

## What More Workers Can't Fix

If a hundred workers are better than ten, why not a thousand, or a million? There are two reasons, and the first is that some work can't be split.

Look at the stay page again. With all five calls running together, it takes 400 ms, because cobalt takes 400 ms. A hundred more workers won't move that number, since no part of the page is left standing in line. And if the suppliers needed something from the catalog before they could answer, we would have to wait 80 ms for the catalog first and 400 ms after it. The longest chain of steps that depend on each other is the floor.

CPU work has a similar floor, usually called Amdahl's law. Suppose 5 percent of a job has to be done one step at a time and the other 95 percent can be spread across processors. In the form Neil Gunther gives (2008), the speedup on *p* processors is p ÷ (1 + 0.05 × (p − 1)). Ten processors make the job about 7 times faster. A hundred make it about 17 times faster. However many you add, you never pass 20, because that stubborn 5 percent is still there.

The second reason is that helpers get in each other's way. They wait for the same lock, or they spend time keeping each other's data up to date. Waiting for a lock is already covered by the stubborn 5 percent. Gunther's own model adds a term for the second cost, and past some point the curve bends downward: adding more makes the total output fall.

So when somebody hands you a slow request, sort it before you reach for a tool. If its time goes into waits that don't depend on each other, split it. If each request is fine but they pile up in line, let more of them be in progress. If the time is one long wait or one long calculation, concurrency won't help. You'll have to make that step itself cheaper, cache its answer, or stop doing it.

## What Concurrency Costs

The stay page looks like an easy win, and it is. We'll get it down to about 400 ms in Chapter 4. The rest of the book exists because the win comes with new obligations. When the five calls ran one after another, a lot of things were simple without our noticing.

The first is state. Code that runs one step at a time can read a value, think about it, and write it back. When two requests do that to the same value at once, one of them may be working from old news.

The second is limits. Ten workers can never send more than ten calls to a supplier at a time. Nobody designed that as protection for the supplier, but it worked as one. Once waiting becomes cheap and we allow thousands of requests in progress, something else has to say "enough."

The third is failure. In the sequential version, if birch throws an exception, `load` stops there and cobalt is never called. In the concurrent version, cobalt is already running when birch fails. Does anyone tell it to stop?

Cancellation is the same question asked by the guest. Someone closes the browser tab, or we decide that 300 ms is all the time we have. The work that is still going needs an owner who can end it.

We'll turn these into four questions and ask them of every tool we meet:

1. **What waits?** Is this work waiting for something or using the CPU, and which parts can wait at the same time?
2. **What's shared?** Which data can two threads touch at once, and what protects it?
3. **What's scarce?** Which resource runs out first, and where is the limit enforced?
4. **Who cleans up?** When something fails or takes too long, who stops the rest?

You don't need to know any library to use this list. Try it on the stay page. Five calls wait, and they don't depend on each other. They share nothing, because each returns its own result. What's scarce is probably the suppliers' patience, though we haven't measured it. And nobody cleans up, because so far there has been nothing to clean.

The second question deserves the first look, since getting it wrong produces bad data instead of slow pages. Nightjar also takes bookings, and it already serves more than one guest at a time. Harbor Lane has a single room left. Ana and Ben press "Book" at almost the same moment, each on a perfectly fast page. How many rooms do we sell?

# Chapter 2. Two Guests, One Room

In June 2019, a developer on Hacker News told a story about a large Java application that wrote a line of billing information for every request. Some of the dates in that log didn't make sense:

> "Those log records contained future dates as well as invalid dates like 2019-02-30." — Dunedan, Hacker News, 2019

There is no February 30. The team concluded that the dates weren't being formatted in a thread-safe way, so pieces of dates from several threads got mixed together. The author thought the culprit might have been Java's `SimpleDateFormat`, but no longer remembered the details.

What makes the story uncomfortable is how ordinary such code looks. A formatter in a field, reused to avoid creating a new one, would pass many code reviews. It gives the right answer in every test that uses one thread. To see how such code goes wrong, let's return to Nightjar, where Ana and Ben both want the last room at Harbor Lane.

## Two Lines That Look Fine

Nightjar keeps a count of free rooms behind a small interface. `book()` returns `true` if the guest got a room, and `roomsLeft()` returns the current count. For now the count lives in memory. Here's the first implementation:

```java
// RacyInventory.java
@Override
public boolean book() {
    if (rooms > 0) {
        betweenCheckAndAct();
        rooms--;
        return true;
    }
    return false;
}

/** Does nothing here. Tests override it to stop a thread at the worst moment. */
protected void betweenCheckAndAct() {}
```

Ignore `betweenCheckAndAct()` for a moment, since it does nothing here. What remains reads like a sentence: if there's a room, take it and say yes. With one thread, this code is correct.

A web server doesn't use one thread, though. Ana's request and Ben's request are handled by two threads, and both run `book()` on the same object. Each thread moves through the lines in order, but nothing says how the two sequences fit together. One thread may finish before the other starts, or they may alternate line by line.

The way to find the bug is to write the steps on paper and shuffle them. Put Ana's steps on the left, Ben's on the right, and look for the worst order you can make.

```mermaid
sequenceDiagram
    participant A as ana's thread
    participant R as rooms
    participant B as ben's thread
    Note over R: 1
    A->>R: read rooms
    R-->>A: 1, go ahead
    B->>R: read rooms
    R-->>B: 1, go ahead
    A->>R: rooms--
    Note over R: 0
    B->>R: rooms--
    Note over R: -1
```
Figure 1. Both guests pass the check before either one takes the room

Ana checks and sees one room. Before she takes it, Ben checks and sees the same room. Both checks were true when they were made. By the time Ben acts on his, it's out of date.

This is called a **race condition**: the result depends on the timing of threads we don't control. The particular shape here is **check-then-act**, where code looks at some state and then does something that is only right if the state hasn't changed. Once you know the shape, you'll see it often. "If the file doesn't exist, create it" is one. So is "if the user has no cart, make one."

## Making It Happen

Bugs that depend on timing are hard to believe until you've seen them. So we'll use that empty method. In a test subclass, `betweenCheckAndAct()` makes each thread wait until both have passed the check:

```java
// LastRoom.java
private final CyclicBarrier bothChecked = new CyclicBarrier(2);
// ...
@Override
protected void betweenCheckAndAct() {
    try {
        bothChecked.await();
    } catch (Exception e) {
        throw new IllegalStateException(e);
    }
}
```

A `CyclicBarrier` is a meeting point. The first thread to call `await()` stops there until the second one arrives, and then both continue. We haven't changed the logic of `book()`. We have only chosen the order, and it's an order the plain version is allowed to take as well. When we run it three times, we get:

```text
ana=true ben=true roomsLeft=-1
ana=true ben=true roomsLeft=-1
ana=true ben=true roomsLeft=-1
```

Two guests have a confirmation for one room, and the hotel has minus one rooms left.

You may object that we rigged it, and that's fair. So here is the same class with nothing rigged. Two threads try to book the last room, we record whether both succeeded, and we repeat this 100,000 times. We ran the whole thing three times.

```text
100,000 rounds, 2 double bookings
100,000 rounds, 2 double bookings
100,000 rounds, 2 double bookings
```

Two rounds in a hundred thousand is a bad number in a special way. It's too rare for a test suite to catch and too frequent for a busy service to escape. If you hit this in production, you might see one angry email a month and never manage to reproduce it on your machine. (The matching 2s are luck. Another run in Chapter 3 gives 3.)

There is an encouraging side to this. In 2008, Shan Lu and her colleagues studied 105 real concurrency bugs from MySQL, Apache, Mozilla, and OpenOffice. For 96 percent of them, forcing a certain order between just two threads was enough to make the bug appear every time. You rarely need to picture a thousand threads. Two threads, a few lines, and a sheet of paper will take you a long way.

## Even `rooms--` Is Three Steps

Suppose we could somehow close the gap between the check and the decrement. There's still a smaller gap inside the decrement. `rooms--` looks like one action, but the machine reads the field, subtracts one, and writes the result back.

If Ana and Ben both read 5, both compute 4, and both write 4, then two rooms were sold and the count went down by one. This is a **lost update**, and it's the same kind of mistake at a smaller scale: a value was read, and by the time the thread wrote, the value was old.

An operation is **atomic** if no other thread can see or interfere with it halfway. Neither `book()` nor `rooms--` is atomic. Keep the word in mind, because in Chapter 3 we'll choose tools largely by asking how big a step they can make atomic.

## A Change Nobody Sees

So far the threads have at least agreed on what `rooms` contained at each moment. The next surprise is that they don't have to.

This program starts a worker that loops until a flag becomes `true`. The main thread waits one second, sets the flag, and gives the worker two more seconds to notice.

```java
// StaleFlag.java
static boolean plainStop;
static volatile boolean volatileStop;

static long spinOnPlain() {
    long spins = 0;
    while (!plainStop) {
        spins++;
    }
    return spins;
}
```

There's no check-then-act here, and only one thread ever writes the flag. It seems impossible to get wrong. When we run it, we get:

```text
plain field: worker is still spinning 2 seconds after stop = true
```

The worker never noticed. A second version, `spinOnVolatile`, runs the same loop on the field marked `volatile`:

```text
volatile field: worker stopped
```

What went wrong with the plain field? The JVM compiles hot loops into fast machine code, and it's allowed to optimize as if no other thread were involved. Nothing inside this loop changes `plainStop`. So the compiler may read the field once, keep the answer, and loop forever on it. That's a good optimization for code with one thread, and Java permits it unless we say that another thread cares.

This is a problem of **visibility**: one thread wrote a value, and another thread was not guaranteed to see it. It's a different problem from atomicity. Every step here was whole, and the worker still had no guarantee of seeing the write.

Order can go wrong in the same way. Say one thread prepares a value and then announces it, and another thread waits for the announcement:

```java
// Thread 1                 // Thread 2
x = 1;                      if (ready) {
ready = true;                   seen = x;
                            }
```

With plain fields, thread 2 may see `ready` as `true` and still read 0 from `x`. The two writes were made in one order and seen in another. This example comes from a 2005 paper on the Java memory model by Jeremy Manson, William Pugh, and Sarita Adve. It shows that your intuition about "earlier lines" holds only within a single thread.

## Thinking in Happens-Before

You may have heard this explained with processor caches: each core has its own copy of memory, and `volatile` flushes it. That picture is tempting, but it isn't what Java promises, and it will mislead you when the cause is the compiler instead of the hardware. The Java Language Specification uses a simpler idea:

> "If one action happens-before another, then the first is visible to and ordered before the second." — Java Language Specification, SE 25, Chapter 17

**Happens-before** is a relationship between two actions, usually in different threads. If you can show that a write happens-before a read, the reader is guaranteed to see that write (or a later one). If you can't show it, you have no guarantee, whatever your test printed today.

Two accesses to the same variable from different threads, at least one of them a write, with no happens-before between them, form a **data race**. This is a different idea from a race condition, and a more precise one. The stale flag is a data race. A check-then-act bug can survive with no data race at all, as we'll see in the next chapter when each step is safe and the pair is not.

You need only a handful of rules to use this. Five cover most code.

1. Within one thread, each action happens-before the actions that come after it in the program.
2. Unlocking a lock happens-before every later locking of that same lock.
3. A write to a `volatile` field happens-before every later read of that field.
4. Calling `start()` on a thread happens-before anything that thread does.
5. Everything a thread does happens-before another thread successfully returns from `join()` on it. (A `join` that gives up after a timeout doesn't count.)

These rules chain together, and the chaining is where they become useful. Make `ready` volatile in the example above and follow the links. `x = 1` happens-before `ready = true` by rule 1. That write happens-before the read that sees it, by rule 3. The read happens-before `seen = x`, by rule 1 again. So if thread 2 sees `ready` as `true`, it's guaranteed to see 1, even though `x` itself is a plain field.

The library classes you'll use most give the same kind of promise. Whatever you did before submitting a task to an executor is visible inside the task. Whatever the task did is visible to the thread that gets its result from `Future.get()`. Whatever you did before putting an object into a concurrent collection is visible to the thread that takes it out. Most application code never mentions happens-before, because these classes have already set it up.

One popular trick is missing from the list. Adding `Thread.sleep(100)` "to give the other thread time" guarantees nothing. The specification says so directly: "neither Thread.sleep nor Thread.yield have any synchronization semantics." A sleep may hide the symptom on your laptop, and that makes the bug harder to find.

## What `volatile` Fixes and What It Doesn't

After the flag example, it's tempting to sprinkle `volatile` over everything shared. Would it save the last room?

It wouldn't. If `rooms` were volatile, Ana's thread would see the current value, and so would Ben's. Both would correctly see 1, and both would go on to sell the room. Visibility was never the problem there. The gap between the check and the act was, and `volatile` doesn't close gaps. For the same reason, `rooms--` on a volatile field can still lose updates.

A volatile field fits when one thread writes a value that doesn't depend on the old value, and others only read it. A stop flag is the classic case. So is a reference to a configuration object that gets replaced as a whole. As soon as the new value depends on the old one, or two fields must change together, you need one of the tools in the next chapter.

## Designs with Nothing to Protect

We've spent this chapter on ways to get it wrong, so let's end with the ways to avoid the question. All of these bugs need two ingredients: data that is shared, and data that changes. Remove either one and there's nothing left to race on.

The first choice is not to share. A variable declared inside a method belongs to the thread running the method, and no other thread can reach it unless you hand out a reference. In a Spring application this is the most valuable habit to have. Your controllers and services are normally single objects used by every request at once, so a field in one of them is shared by all your users. Request data belongs in parameters and local variables.

The second choice is not to change. An **immutable** object can't be modified after it's built, so any number of threads can read it. Nightjar's `Quote`, `Hotel`, and `StayPage` are all records, and a record's fields are `final`. Java gives `final` fields an extra promise: once the constructor has finished, any thread that gets hold of the object sees those fields correctly, without a lock or `volatile`. The condition is that the constructor must not leak `this` to another thread before it's done.

`final` protects the field, though, and not what the field points to. A record with an ordinary `ArrayList` inside is still open to change through the list. That's why `StayPage` makes a copy:

```java
// StayPage.java
public record StayPage(Hotel hotel, int reviewTenths, List<Quote> quotes) {
    public StayPage {
        quotes = List.copyOf(quotes);
    }
    // ...
}
```

`List.copyOf` returns a list that can't be modified, so a finished page can go to any thread. The same care applies in Kotlin. A `val` property that stores its value gives you a `final` field, but a `List` in Kotlin is only a read-only view, and somebody may still hold the mutable list behind it.

If an object isn't immutable, how you hand it over matters. Storing it in a plain field where another thread will find it is a data race, and the other thread may see it half-built. **Safe publication** means passing the reference through something that creates a happens-before: a volatile field, a lock, a concurrent collection, or an executor.

The billing story fits here too. `SimpleDateFormat` keeps working data in its own fields while it formats, so two threads using one instance can trample each other. Its modern replacement, `DateTimeFormatter`, is immutable and can sit in a shared field all day.

### Key Points

- A race condition means the result depends on timing. Check-then-act is its most common shape: the check was true, and then it wasn't.
- Atomicity and visibility are separate problems. `volatile` solves visibility and order, and it doesn't make a sequence of steps atomic.
- Reason with happens-before. If you can't trace a chain from the write to the read, the read may miss the write.
- `sleep` creates no happens-before.
- Data that isn't shared, or doesn't change, needs no protection.

## Try It on Your Own Code

Pick one method from a service you work on, preferably one that reads something, decides, and then writes. Draw a line down the middle of a page. On each side, write the method's steps, one per row, with every read and write of shared data on its own row. Then slide the right side up and down against the left, and ask at each position what the second thread believes and whether it's still true.

You may find that the shared data is in a database and not in a field. The exercise works just as well there, and we'll come back to that case in Chapter 12. If you do find a bad order, don't fix it yet. Write down the sentence that the bad order breaks, such as "we never sell more rooms than we have." You'll need that sentence for what comes next.

# Chapter 3. Guarding Shared State

At the end of Chapter 2, Harbor Lane's last room was still being sold twice. We know why: `book()` checks the count and then changes it, and another thread can slip in between. We also know what `volatile` can't do about it.

What we want is a way to say "these steps belong together." Java has several, and they differ in how much they can hold together and in what they ask of you. We'll fix the same class three times, so that you can compare the tools on a problem you already understand.

## One Lock, One Sentence

The oldest tool is still the one to try first. A **lock** is an object that only one thread can hold at a time. A thread that wants it while someone else has it waits.

```java
// SynchronizedInventory.java
private final Object lock = new Object();
private int rooms; // guarded by lock
// ...
@Override
public boolean book() {
    synchronized (lock) {
        if (rooms > 0) {
            rooms--;
            return true;
        }
        return false;
    }
}

@Override
public int roomsLeft() {
    synchronized (lock) {
        return rooms;
    }
}
```

The code between the braces is the **critical section**. If Ana's thread is inside, Ben's thread waits at the `synchronized` line until she leaves. By then `rooms` is 0, his check fails, and he gets a correct `false`. In Kotlin, you'd write the same thing as `synchronized(lock) { ... }`.

`synchronized` gives us two things at once. It provides **mutual exclusion**, so the check and the decrement run as one step as far as other lock holders can tell. It also provides visibility, through the second rule from Chapter 2: unlocking happens-before the next locking, so Ben sees everything Ana wrote.

That's why `roomsLeft()` takes the lock too, even though it only reads. Without it, the read would be a data race and could return an old count. A lock works only if everyone who touches the data uses it. Nothing in Java checks this for you, and a single forgetful method is enough to break the class.

So the comment `// guarded by lock` is doing real work. It tells the next developer which lock goes with which field. Behind it stands a sentence that must always be true, called an **invariant**: "we never sell more rooms than we have." Decide on the sentence first, then use one lock for all the data the sentence mentions. Two fields that must agree with each other need the same lock.

The lock object is private for a related reason. If we had synchronized on `this`, any code holding a reference to the inventory could lock it too, and hold it for as long as it liked.

### Keep It Short

While one thread is inside, everyone else who needs that lock stands in line. The critical section is the part of the work that can't be split, like the stubborn 5 percent in Chapter 1.

Suppose somebody adds a call to cobalt inside `synchronized`, to confirm the price while booking. It takes 400 ms. Now this inventory can handle at most two and a half bookings per second, however many threads or cores you have. If the supplier hangs, all bookings hang with it. Do remote calls before you take the lock or after you release it, and keep the section to the few lines that need protecting.

## When You Need More Than `synchronized`

`synchronized` has one mode: wait until the lock is free, however long that takes. Sometimes you'd rather give up. `ReentrantLock` is a class that does the same job with more options.

```java
// LockInventory.java
@Override
public boolean book() {
    lock.lock();
    try {
        if (rooms > 0) {
            rooms--;
            return true;
        }
        return false;
    } finally {
        lock.unlock();
    }
}
```

This version behaves like the previous one, with the same exclusion and the same visibility. The difference is that you must release the lock yourself, and `finally` makes sure it happens even when the code throws. Forget it, and one exception blocks every later booking.

What do you get for that extra care? You can ask for the lock with a time limit:

```java
if (!lock.tryLock(50, TimeUnit.MILLISECONDS)) {
    return false; // too busy, let the caller decide
}
try {
    // ... the critical section
} finally {
    lock.unlock();
}
```

If another thread holds the lock for more than 50 ms, this one stops waiting and does something else. (In real code you'd want to tell "busy" apart from "sold out." A plain `false` can't.) There is also `lockInterruptibly()`, which lets a waiting thread be told to stop. We'll look at interruption in Chapter 4.

You can also create a **fair** lock, which serves waiting threads roughly in order of arrival. It sounds like good manners, but the `ReentrantLock` documentation warns that programs using fair locks from many threads may show lower overall throughput, "often much slower" than the default. Most services don't need it.

Which one should you use by default? The authors of JEP 491, the change that improved `synchronized` in JDK 24, give this advice:

> "Use synchronized where practical, since it is more convenient and less error prone, and use ReentrantLock and the other APIs in java.util.concurrent.locks when more flexibility is required." — JEP 491

You may have read the opposite: that `synchronized` should be avoided in code that uses virtual threads. That was reasonable advice for JDK 21 through 23. Chapter 6 explains what changed. If your code has already moved to `ReentrantLock`, there's no need to move it back.

## One Variable, No Lock

For a single number, there's a lighter approach. `AtomicInteger` holds an `int` and offers operations on it that are atomic. The central one is `compareAndSet(expected, next)`. It means "if the value is still `expected`, replace it with `next` and return `true`. Otherwise change nothing and return `false`." This is known as **compare-and-set**, or CAS, and the processor does it as one step.

```java
// AtomicInventory.java
@Override
public boolean book() {
    while (true) {
        int current = rooms.get();
        if (current == 0) {
            return false;
        }
        if (rooms.compareAndSet(current, current - 1)) {
            return true;
        }
        // Someone else changed the count first. Look again.
    }
}
```

Compare this with the broken version. It still checks and then acts, and another thread can still get in between. What changed is that the act now verifies the check. If Ben took the room after Ana looked, her `compareAndSet` finds 0 where she expected 1, returns `false`, and she goes around again. On the second look there's no room, and she gets the right answer.

Nobody waits for anybody here. A thread that loses simply tries again. That's efficient when collisions are rare. When many threads hammer the same variable, they spend their time retrying, so atomics aren't free either.

Now let's run all of them through the loop from Chapter 2: 100,000 rounds, two guests, one room.

```text
racy:         3 double bookings
synchronized: 0 double bookings
lock:         0 double bookings
atomic:       0 double bookings
```

The zeros are what we want, but be careful about what they prove. The racy version failed only 3 times in 100,000 rounds, so a zero could also be good luck. We trust the three fixed versions because we can explain why no bad order exists. The run is a check on that reasoning. Chapter 13 shows a tool that searches through the orders for us.

### Where Atomics Stop

An atomic variable protects one variable. Suppose Nightjar also kept a list of guest names, with the rule that the number of names plus the number of free rooms always equals the size of the hotel. Two atomic objects can't keep that promise, because another thread can look after the first has changed and before the second has. That's a job for a lock, or for one immutable object that holds both values and is replaced as a whole through an `AtomicReference`.

For plain counting there's a better fit. If many threads only add to a total, such as page views, `LongAdder` spreads the additions across several internal cells and sums them when asked. Its documentation recommends it over `AtomicLong` for "collecting statistics, not for fine-grained synchronization control." The sum may miss an update that is happening at that moment. That's fine for a dashboard and wrong for selling rooms.

## Safe Methods, Unsafe Combinations

Most shared data in a backend is bigger than a single number. Often it's a map, used as a cache. A plain `HashMap` must not be modified by several threads at once, and `ConcurrentHashMap` exists for that purpose. Each of its methods is safe to call from any thread. It's easy to conclude that code built from those methods is safe too.

Nightjar caches each supplier's commission rate, because loading one takes a while. Here is the obvious way to write it:

```java
// CommissionCache.java
/** Wrong on purpose: each call is atomic, the pair is not. */
int getThenPut(String supplier) {
    Integer rate = rates.get(supplier);
    if (rate == null) {
        rate = loadRate(supplier);
        rates.put(supplier, rate);
    }
    return rate;
}

int computeIfAbsent(String supplier) {
    return rates.computeIfAbsent(supplier, this::loadRate);
}
```

`rates` is a `ConcurrentHashMap` in both methods. The first asks "is it there?", and then acts on the answer. You've seen that shape before. We let 50 threads ask for cobalt's rate at the same moment and count how often it gets loaded:

```text
get then put:    50 loads
computeIfAbsent: 1 load
```

All fifty threads found the cache empty, so all fifty loaded the same value. There's no data race in `getThenPut`, because the map takes care of visibility. It's still a race condition, because the **compound action**, the check and the put together, isn't atomic.

How bad this is depends on the case. Loading a rate twice is harmless. Fifty identical queries hitting a slow database just after a restart may not be. And if the value were a new shopping cart, half the guests' items could land in a cart that gets thrown away.

The fix is to tell the map the whole intention in one call. `computeIfAbsent` runs the loader for a missing key and makes other threads that call it for the same key wait for the result. The related `merge` combines a new value with the old one. Here is a counter of bookings, next to a set of page-view counters that uses both tools we've just met:

```java
bookings.merge("h-42", 1, Integer::sum);
pageViews.computeIfAbsent("h-42", id -> new LongAdder()).increment();
```

The convenience has a price, and it's the one we met with locks. While the function runs, other updates to the map may be blocked, even some for other keys. The documentation asks that "the computation should be short and simple" and says that the function must not modify the map itself. Our loader sleeps for 20 ms, which is acceptable in a demonstration and more than you'd want in a busy cache. For slow loads, a dedicated caching library is usually the better choice.

## When Two Locks Meet

With a single lock, threads take turns. With two locks, two threads can end up waiting for each other forever.

Nightjar lets guests move a booking from one hotel to another. Ana is moving hers from Harbor Lane (`h-42`) to the Hillside Inn in Porto (`h-77`). At the same time, Ben is moving his the other way. Each hotel's count has its own lock, and a move has to change both.

```java
// DeadlockDemo.java
/** Wrong on purpose: the lock order depends on the arguments. */
static void moveBooking(HotelRooms from, HotelRooms to) {
    synchronized (from) {
        pauseUntilTheOtherThreadIsHere();
        synchronized (to) {
            from.rooms++;
            to.rooms--;
        }
    }
}
```

The pause plays the same role as the barrier in Chapter 2. It makes the bad order happen every time. Unlike the barrier, it gives up after 200 ms. That matters in the fixed version below, where the second thread can't get that far while the first is inside. Ana's thread locks `h-42` and wants `h-77`. Ben's thread holds `h-77` and wants `h-42`. Neither will let go of what it has. This is a **deadlock**: a circle of threads, each waiting for something the next one holds.

A deadlock throws no exception and uses no CPU. The requests just never finish. Fortunately, the JVM can recognize the circle. When we run the program, it gives each thread two seconds to finish and then asks the JDK's `jcmd` tool for a **thread dump**, which lists what every thread is doing. Near the end of the dump we find this (long lines are cut at the dots):

```text
Found one Java-level deadlock:
=============================
"ana":
  waiting to lock monitor 0x00000079228d2920 ...
  which is held by "ben"

"ben":
  waiting to lock monitor 0x00000079228d2840 ...
  which is held by "ana"
```

A *monitor* is the JVM's name for the lock behind `synchronized`. The dump goes on to give the line of code where each thread is stuck. The threads have readable names because we gave them names, and names will help us again in Chapter 13, when we look into a service that has stopped answering.

### Always in the Same Order

To break the circle, make it impossible for two threads to take the same locks in opposite orders. Pick a rule that doesn't depend on who is calling, such as "the smaller id first":

```java
// DeadlockDemo.java
static void moveBookingOrdered(HotelRooms from, HotelRooms to) {
    HotelRooms first = from.id.compareTo(to.id) < 0 ? from : to;
    HotelRooms second = first == from ? to : from;
    synchronized (first) {
        pauseUntilTheOtherThreadIsHere();
        synchronized (second) {
            from.rooms++;
            to.rooms--;
        }
    }
}
```

Now both threads try to lock `h-42` first. One gets it, takes the second lock as well, and finishes while the other waits its turn.

```text
done: h-42=5 h-77=5
```

This technique is called **lock ordering**. Each hotel started with five rooms, one booking moved in each direction, and the counts are back at five.

Real deadlocks are seldom more exotic than this one. Of the 31 deadlock bugs in the 2008 study by Lu and her colleagues, 97 percent involved two threads waiting in a circle for at most two resources. The hard part is that the two `synchronized` blocks are rarely on the same screen. More often a method holds a lock and calls another object, which quietly takes a lock of its own. If you never call unfamiliar code while holding a lock, you avoid most of the trouble.

Better still is needing only one lock. And if you must have several and can't order them, `tryLock` with a time limit at least lets a thread back off, release what it holds, and try again.

## Choosing the Simplest Tool

Here are the tools side by side.

| Tool | What it protects | What it can't do |
|---|---|---|
| `volatile` | visibility of one field | make read-then-write atomic |
| `AtomicInteger`, `AtomicReference` | one variable, updated from its old value | keep two variables in agreement |
| `LongAdder` | a running total with many writers | give an exact value at a decision point |
| `ConcurrentHashMap` | each single call, such as `merge` | make two separate calls one step |
| `synchronized` | any number of fields, any steps | give up waiting |
| `ReentrantLock` | the same as `synchronized` | release itself if you forget |

When you design something new, go through the options from least to most demanding. First see whether you can avoid sharing the data, or make it immutable. If it has to change, check whether one atomic variable or one call to a concurrent collection covers the whole rule. If the rule spans several fields or steps, use a lock, and start with `synchronized`.

Lu's study has a warning for anyone who hopes to skip the thinking and just add locks. About 73 percent of the non-deadlock bugs it examined were not fixed by simply adding or changing a lock, and the authors note that many fixes "were not correct at the first try." The cure was often a different design.

There's one more limit that no row in the table shows. Everything in this chapter protects memory inside a single running program. As soon as Nightjar runs two copies of itself, each copy has its own lock and its own count, and Harbor Lane's room can be sold twice again. The final word on that room belongs to the database, and we'll give it that job in Chapter 12.

### Key Points

- A lock protects data only if every read and write of that data uses it. Write down which lock guards which fields.
- Prefer `synchronized`. Reach for `ReentrantLock` when you need a time limit or a wait that can be interrupted.
- Never make a remote call while holding a lock.
- Thread-safe methods don't add up to a thread-safe sequence. Look for one call that does the whole job, such as `computeIfAbsent`.
- If a thread must hold two locks, always take them in the same order.

## Write the Sentence First

It's natural to begin with the tool: this needs a lock, that should be atomic. Try starting with the sentence instead. "We never sell more rooms than we have" tells you that a check and a change belong together, that one number is involved, and that a CAS loop or a short `synchronized` block will do. "Every booked guest has a room number" tells you that two pieces of data must agree, and atomics drop out at once.

Our three inventories look different, yet they all keep the same sentence true. If you can't write the sentence for a piece of shared state, wait before you pick a lock for it.

# Chapter 4. Executors and the Queue You Didn't See

Most of us picture a thread pool as a bag of threads. You ask for one, use it, and put it back. It's more useful to picture a line of people with a few clerks at the front. You never touch the clerks. You join the line, and what happens next depends on how long it is, how many clerks are working, and what the shop does when the line reaches the door.

If you hold on to the picture of the line, the settings of a thread pool start to make sense, and so do the ways it fails. In Chapter 1 we saw a hundred requests share ten workers. Now we can open that up, and then use it to get the stay page down to 400 ms.

## Handing Work to Someone Else

You could start a new thread for each supplier call. Creating a thread costs time and memory, though, and nothing would stop a busy server from creating thousands. An **executor** separates the two concerns. Your code describes *what* to do, as a task, and the executor decides *which thread* does it and when. An executor that keeps a set of threads and reuses them is a **thread pool**.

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

The page now takes as long as cobalt, just as the timeline in Chapter 1 promised. It needs no locks, either. Each task returns its own result, and only the calling thread touches the `quotes` list. Submitting a task happens-before the task runs, and the task happens-before `get()` returns, so the data is visible where it needs to be.

You could close the ticket here. But we chose that ten without thinking about it, so let's look inside the pool.

## A Pool Is a Queue with Workers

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

### The Long Line Hides the Problem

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

## How Many Threads?

Now back to that ten. A good number depends on what the tasks do, so we ask the first of our four questions: what waits?

For CPU work, use about as many threads as there are processor cores. A core can run one thread at a time. Extra threads only take turns, and switching between them costs a little each time.

For work that waits, a thread spends most of its life idle, so you can afford many more. Brian Goetz gave a rule of thumb in 2002 that still holds for pools like this one. If a task spends WT waiting and ST computing, a machine with N cores needs about N × (1 + WT/ST) threads to stay busy.

Let's try it. On an 8-core machine, a task waits 90 ms for a database and computes for 10 ms. The formula gives 8 × (1 + 90/10) = 80 threads. Little's law from Chapter 1 lets us check. Eighty threads finishing a 100 ms task each make 800 tasks per second. Every task needs 10 ms of CPU, so that's 8 seconds of CPU time per second, which is what eight cores provide.

For supplier calls that compute almost nothing, the formula gives a huge number, and this is where it stops being helpful. It tells you what would keep *your* processors busy. It knows nothing about the other side. If a supplier accepts only a few calls at a time, or your database has twenty connections, eighty threads will just move the line from your queue to theirs.

So treat the formula as a starting point. Count how many calls each request makes, too. A stay page uses five threads at once, so our pool of ten can serve two pages at full speed, and the third waits. Then compare with the limits downstream, measure under realistic load, and adjust.

### Don't Wait for Your Own Pool

One sizing mistake can't be fixed by tuning. Suppose the requests themselves run in a pool, and each one submits its supplier calls to that same pool and waits for them. Under load, every thread holds a request that is waiting for a supplier call, and every supplier call is in the queue waiting for a thread. Nothing moves again.

It's a deadlock like the one in Chapter 3, except that the scarce thing is a thread and not a lock. The rule is simple: a task shouldn't wait for another task in the same limited pool. Give the two layers separate pools.

## Stopping Politely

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

### An Interrupt Is a Request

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

## When a Supplier Fails

So far, all five calls have succeeded. Let's take birch down. In this variant it throws a `SupplierException` after 100 ms. For now, Nightjar's product decision is strict: if one supplier fails, the whole page fails. At the moment of failure, only the catalog has answered. The reviews, aurora, and cobalt are still running.

Our fake suppliers keep count of what happened to their calls, so we can look at cobalt twice: when the caller gets its exception, and again after the pool has closed. (We've cut two counters that don't matter here.)

```text
stay page: 158 ms
caller got: nightjar.common.SupplierException: birch is down
cobalt when the caller left: CallStats[started=1, completed=0, interrupted=0, ...]
cobalt after close():        CallStats[started=1, completed=1, interrupted=0, ...]
```

Two things here should bother us.

The first is the time. Birch failed at 100 ms, but the caller found out at 158 ms. The loop calls `get()` on the futures in order, and aurora comes first. Until aurora had answered at about 150 ms, nobody looked at birch. If the order were different and cobalt came first, the page would wait 400 ms to report a failure that had happened long before.

The second is cobalt. When the caller left, its call was started and not completed. After `close()`, it's completed, and `interrupted` is 0. So the call ran to the end, used a thread and a connection for 400 ms, and delivered a quote to a future that nobody would ever read.

We'll call this an **orphaned task**: work that keeps going after the code that wanted it has gone. One orphan is harmless. But think of a bad afternoon when birch fails on every request. Each guest gets an error quickly, presses reload, and leaves another cobalt call behind. The pool fills with work for people who aren't there, and new guests wait behind it.

You can patch this by hand. Catch the exception, call `cancel(true)` on every other future, and the pool interrupts those tasks. But you have to remember it in each fan-out you write, and it doesn't cure the late discovery, because the loop still looks at one future at a time.

## A Pool for Work That Splits

There's one more executor you should recognize. `ForkJoinPool` is made for CPU work that divides into pieces, such as summing a huge array. A task splits itself in two, the halves split again, and small pieces are computed directly. Parallel streams run on it by default.

Instead of one shared queue, each worker has its own. A worker takes tasks from one end of its own queue, and when it runs out, it takes one from the opposite end of another worker's. This is called **work stealing**. Doug Lea, who designed the framework, explained in 2000 why the ends differ: it "reduces contention by having stealers operate on the opposite side of the deque as owners." (A *deque* is a queue you can use from both ends.)

A common mistake is splitting too far, until managing the tasks costs more than the work in them. Mattias De Wael and his colleagues looked at 120 open-source Java projects that used the framework in 2014. In 55 of them they found an explicit threshold for when to stop splitting, and in 54 they found none.

For a backend developer, the practical advice is short. Use it for heavy calculations on data you already have in memory, and keep blocking calls out of it. By default, that code shares one JVM-wide pool with about one worker per core, and Chapter 5 will show how easily your own code ends up there without your asking.

## Who Told Cobalt to Stop?

Look back at the four questions. We know what waits, and we've stopped it from waiting in line. The tasks share nothing. We've found the scarce thing, threads, and put a visible limit on the queue in front of them. The fourth question is still open.

The caller of `load` has its answer after 158 ms and has moved on. Somewhere in the pool, cobalt is still working on a quote for a page that no longer exists. The pool knows about five tasks. It doesn't know that they belonged together, that one of them failed, or that the reason for the others is gone. Nothing in our code says so either.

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

```text
stay page: 413 ms
quotes: [aurora, birch, cobalt]
best: Quote[supplier=cobalt, hotelId=h-42, cents=12900]
```

It has the same shape as the executor version in Chapter 4: the page takes about as long as cobalt, the slowest supplier.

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

```text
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

```text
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

Here is what the guest gets.

```text
stay page: 308 ms
quotes: [aurora, birch]
best: Quote[supplier=birch, hotelId=h-42, cents=13900]
cobalt when the page was ready: CallStats[started=1, completed=0, ...]
cobalt after close():           CallStats[started=1, completed=1, ...]
```

The page is about 100 ms faster, and the best price has gone from $129 to $139. The cheapest supplier is also the slowest, as we noticed in Chapter 1, so the deadline cut off the best answer. Whether that's a good trade depends on how many guests leave during those 100 ms and how many would have booked at $129, and you won't find that in the code.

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

```text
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

As for our page, it's fast, it can keep a deadline, and its results flow neatly from one step to the next. The pipeline still makes nobody responsible for the calls behind those results. Virtual threads, which come next, make a late call much cheaper to leave running. Stopping it properly has to wait until Chapter 8.

# Chapter 6. Virtual Threads: Cheap Waiting

Take 10,000 tasks that each sleep for one second. Run them on a pool of 200 threads and you finish 200 tasks per second. Give each task its own virtual thread instead and, after warming up, you finish about 10,000 per second.

Those figures come from JEP 444, the document that introduced virtual threads. They're an illustration rather than a benchmark, and you can check the first one with Little's law from Chapter 1: 200 workers, one second each, 200 tasks per second. The second figure follows from the same arithmetic. With 10,000 workers, the law gives you 10,000 per second.

So the tasks themselves are no faster. Each still takes one second. What changed is that we could afford 10,000 workers. Why couldn't we before, and what can we do with that now?

## Why Threads Were Expensive

For most of Java's history, a thread was a wrapper around a thread of the operating system. The JDK now calls this kind a **platform thread**. Each one reserves memory for its stack, and the operating system has to schedule it. A few hundred are fine. Tens of thousands usually aren't.

That's why we have thread pools, and why Chapter 4 spent so long on their size. It's also why a different style of server programming grew up, one that never blocks a thread and handles waiting through callbacks and events. The usual argument was that threads don't scale.

In 2003, Rob von Behren, Jeremy Condit, and Eric Brewer argued that this blamed the wrong thing: "the weaknesses of threads are artifacts of specific threading implementations and not inherent to the threading paradigm." In their view, threads were a good way to write servers, and only the implementations were too expensive.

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

Notice that the task is the plainest blocking code there is, and that `run` can't tell which kind of thread it's using. Both arguments are an `ExecutorService`. Here are the results.

```text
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

```text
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

```text
10 platform threads: 2550 ms
one virtual thread per task: 2598 ms
```

There's no gain, and we shouldn't expect one. Ten processors can do ten things at once. A thousand threads that all want to compute just stand in line for them. The small gap between the two numbers doesn't mean anything either, coming from one run on one laptop.

JEP 444 puts it this way: "Virtual threads are not faster threads — they do not run code any faster than platform threads. They exist to provide scale (higher throughput), not speed (lower latency)."

So a single request isn't faster because it runs on a virtual thread. A supplier that takes 400 ms still takes 400 ms. Fanning out the five calls made the stay page faster in Chapter 4, and that works with either kind of thread. What virtual threads improve is how many of those requests a server can keep waiting at the same time.

Two conditions tell you whether your service stands to gain. The work must be mostly waiting, and there must be a lot of it at once. How much is a lot? The official sources give different thresholds. JEP 444 says the number of concurrent tasks should be "more than a few thousand." Oracle's guide for JDK 27 offers a rule of thumb: "if your application never has 10,000 virtual threads or more, it is unlikely to benefit from virtual threads."

Neither is a measurement of your service. You can estimate that yourself with Little's law. A service that receives 500 requests per second and spends 200 ms on each has about 100 requests in progress. A pool of 200 threads already covers that, and virtual threads would have little to add. If a slow partner API stretches each request to 5 seconds, the same traffic means 2,500 requests in progress, and the pool of 200 becomes the bottleneck.

Large numbers aren't the only reason to like virtual threads. They also let you stop calculating pool sizes for work that only waits. That's a gain in simplicity, though, and a throughput chart won't show it.

## One Thread per Task

Using virtual threads well mostly means writing simple code. Start one per task, block when you need to wait, and let the thread end with the task.

For the stay page, the change is one line. The page from Chapter 4 receives its `ExecutorService` from outside, so we pass `Executors.newVirtualThreadPerTaskExecutor()` instead of a fixed pool. There's no pool size to choose and no queue to overflow, and the code that calls the suppliers stays as it is.

Don't put virtual threads in a pool. Pools exist to share something expensive, and as JEP 444 says, "virtual threads are not expensive so there is never a need to pool them." A fixed pool with a virtual thread factory gives you the old limit back and hides it well. If you want the limit, there's a better way to express it, and Chapter 7 is about that.

It also helps to remember what moves to virtual threads and what doesn't. The Oracle guide says that "it's tasks that need to be converted." Replacing 200 pooled platform threads with 200 virtual ones changes little. Giving every request and every outgoing call its own thread changes how much can wait at once.

And the thread at the top doesn't decide where everything below it runs. In the last line of a Chapter 5 program, a virtual thread starts a parallel stream, and we print the platform threads that helped with it.

```text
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

```text
JDK 21, 10 processors: 40 tasks of 500 ms took 2022 ms
JDK 25, 10 processors: 40 tasks of 500 ms took 515 ms
```

On JDK 21, each sleeping task held its carrier. Ten carriers could take ten tasks at a time, so 40 tasks needed four rounds of 500 ms. On JDK 25, every task unmounted, and all 40 slept together.

The fix is JEP 491, which arrived in JDK 24. JDK 25 is the first long-term support release that has it. From there on, a virtual thread can block in `synchronized` or in `Object.wait()` and still leave its carrier. If you run JDK 25, choose between `synchronized` and `ReentrantLock` for the reasons in Chapter 3, and leave working `synchronized` code alone.

### A Stall on JDK 21

The best-known story about pinning comes from Netflix, whose engineers described it in July 2024. It concerns Java 21. Some of their Spring Boot instances stopped answering while the JVM stayed up. On a machine with four virtual CPUs, four virtual threads were pinned: each was inside a `synchronized` section of a tracing library, waiting for a `ReentrantLock`. A fifth virtual thread was next in line for that lock. It wasn't pinned, but it needed a carrier to run on, and all four were taken. Nobody could move.

The authors called it "a variation of the classic deadlock problem, but instead of 2 locks we have one lock and a semaphore with 4 permits as represented by the fork-join pool." (A semaphore is a counter of permits. Here the permits are the four carriers, and Chapter 7 puts a real one to work.) Notice which lock they were waiting for. It was a `ReentrantLock`, the one people were told to switch to. The pinning came from the `synchronized` section around it, and JEP 491 removed that cause.

### What Still Pins

JEP 491 promised to eliminate "nearly all cases" of pinning, and "nearly" is there for a reason. A thread is still pinned if it blocks while a native method is on its stack, for instance when native code calls back into Java. It's pinned if it blocks while a class is being loaded, or inside a static initializer. On JDK 25 it's also pinned while it waits for another thread to finish a static initializer. JDK 26 improved that last case. The waiting thread can now leave its carrier in some common situations, such as calling a static method of the class or creating an instance of it (JDK-8369238).

The JEP expects these cases to "rarely cause issues." They can still matter in a container with one or two processors, because then there are only one or two carriers to lose. Chapter 13 shows how to have the JVM report pinning, so you don't need to guess.

Reading files is a separate matter. Many file operations don't unmount the thread either, but the scheduler makes up for them by adding carriers temporarily.

## When It Didn't Pay Off

Success stories are easy to find, so here is a careful report that went the other way. In July 2024, engineers from IBM's Open Liberty team published a comparison on InfoQ. They set virtual threads on JDK 21 against Liberty's own thread pool, which adjusts its size automatically. For CPU-heavy work, throughput was 10 to 40 percent lower with virtual threads in some configurations. With thousands of threads waiting, the two were close, and the pool was 2 to 3 percent ahead. Virtual threads did win one round: they reacted faster when load arrived suddenly.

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

```text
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

```text
semaphore:             ok=200 rejected=0 gaveUp=0 maxConcurrent=10, 1088 ms
```

All 200 calls succeed. It takes about a second, and Little's law says it must: ten calls at a time, 50 ms each, comes to 200 calls per second. No setting on our side can improve on that, because it's cobalt's capacity. The virtual threads that wait for a permit are cheap, so waiting for it is no longer a problem in itself.

Use one semaphore per resource. Aurora and birch have their own rules, so they get their own permits, and a slow day at cobalt won't hold up calls to the others. Keep the semaphore inside the class that talks to the supplier, so that no caller can forget it. If two different classes call cobalt, they need to share one.

The limit covers one process only. If four instances of Nightjar run side by side, each with ten permits, cobalt can see 40 calls. You then have to divide the ten among the instances or enforce the limit somewhere they all pass through.

One more distinction, because suppliers' documentation often blurs it. A **rate limit** is a rule about how many calls may start per second. A semaphore doesn't enforce that. With our ten permits and 50 ms per call we start 200 calls each second, and if cobalt became twice as fast, we'd start 400. If your supplier's contract says "100 requests per second," you need a rate limiter, usually from a library.

## Don't Wait Forever

We've replaced rejections with waiting. Look at the last of those 200 calls, though. It spent about a second in line for an answer that takes 50 ms. If a new batch of 200 arrives every half second, the line grows without end.

This is Chapter 4's unbounded queue in a new place. The queue is now made of virtual threads parked in `acquire()`. They're cheap, but each holds its stack and everything its request has loaded so far, and behind each one a person is watching a page load. A line that keeps growing is still a failure, even if it takes longer to show.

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

```text
semaphore, 300 ms max: ok=60 rejected=0 gaveUp=140 maxConcurrent=10, 324 ms
```

In 300 ms there's room for six rounds of ten calls, so 60 succeed. The other 140 give up. Refusing some work early so that the rest can finish in reasonable time is called **load shedding**.

It can feel wrong to turn away 140 calls that the previous version served. But compare what the callers got. With unlimited waiting, some of them received an answer after a full second, and under steady load the next batch would wait longer still. With a time limit, every caller knows where they stand within about 300 ms. The page can leave out cobalt's price, as we did in Chapter 5, or it can ask the guest to try again.

How long should the patience be? Start from the deadline of the whole operation. The time spent waiting for a permit and the time spent on the call have to fit inside it together. A page that promises an answer in 300 ms can't spend all 300 waiting for permission to ask.

Compare the three runs side by side and you can see that cobalt never worked on more than ten calls at once. In each of them the extra demand had to go somewhere. It was rejected by the supplier, or it waited in our memory, or we turned it away. While demand is higher than what cobalt accepts, one of the three has to happen, and we only get to pick which.

## What About the Database?

The other scarce resource in most backends is the database connection. Should we put a semaphore in front of that too?

Oracle's guide to virtual threads says there's no need: "Database connection pools themselves serve as a semaphore. A connection pool limited to ten connections would block the eleventh thread attempting to acquire a connection." The pool already does what our `cobaltPermits` does.

People who run services sometimes see it differently. With the old thread pool gone, thousands of requests can pile up at the connection pool, wait until its timeout, and fail together. A commenter on Hacker News, cogman10, suggested in 2023 that with virtual threads "something like a blocking queue or semaphore is likely a better choice" for limiting concurrency. XcrigX, whose comment opened this chapter, pointed out the cost. If data access is spread over many places, wrapping each one in a `try`/`finally` gets ugly.

The two sides are answering different questions. One asks how many queries may run at once, and there the connection pool is the answer. Adding a semaphore with the same number gives you two limits to keep in step and nothing in return. The other asks how many requests we should let in when the database can't keep up. That's a decision about the entrance to the service, and it's best made once, near the entrance, for the whole request.

Our approach in this book is to let the connection pool limit the queries, give it a short timeout so that waiting requests fail early, and treat admission as a separate decision. Chapter 12 returns to the pool's size and its timeout in the Spring Boot version of Nightjar.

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

```text
pool of 10 threads:          10 buffers
one virtual thread per task: 1000 buffers
```

With ten pooled threads, ten buffers serve all 1,000 tasks. A virtual thread runs one task and ends, so every task finds an empty slot and fills it. The code is still correct, but it no longer caches anything.

Sandeep Bharadwaj measured the same effect under load for an InfoQ article in July 2026. In a 60-second test with 500 simulated users, the initializer ran 200 times on platform threads and 443,267 times on virtual threads. His summary was that "ThreadLocal caching silently stops caching under virtual threads." No error appears. You see more allocation and more garbage collection, and you wonder why.

What should replace such a cache depends on the object. If an immutable equivalent exists, share a single instance, as you can with `DateTimeFormatter` instead of the `SimpleDateFormat` we met in Chapter 2. If the object is cheap to create, create it each time and delete the `ThreadLocal`. If it's truly expensive and can't be shared, keep a small pool of them, which is again a limit that belongs to the resource.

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

The line itself was there all along. Cobalt never took more than ten callers at a time, whichever kind of thread we used to call it.

# Chapter 8. Structured Concurrency and Scoped Values

We tend to think of structured concurrency as something new to learn. But you rely on its main idea every time you call a method. You call it, it does its work, and control comes back to the line where you called. If it throws, the exception comes to you. When it returns, it's finished.

Starting a thread breaks that agreement. You call `submit` and control comes back at once, while the work goes on somewhere else. It may finish later, or fail with nobody watching, or outlive the method that started it. In 2018, Nathaniel J. Smith compared this to the oldest villain in programming. Writing about Go, whose `go` statement starts a concurrent task, he said that "go statements are a form of goto statement": control goes off in a direction the surrounding code can't see.

His remedy was a block that doesn't end until everything started inside it has ended. The name for the idea is older. According to the JEP, the term was coined by Martin Sústrik and popularized by Smith. Java has been working on its own version for several years, and it solves a problem we've been carrying since Chapter 4.

## Work Ends in the Block That Started It

Remember what happened when birch failed on the executor version of the page. The caller saw the exception after 158 ms and left. Cobalt's call was still running.

```text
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

```text
stay page: 417 ms
best: Quote[supplier=cobalt, hotelId=h-42, cents=12900]
```

As before, the page takes about as long as its slowest call. Compare the code with Chapter 5, though. There's no executor to pass around, no `unchecked` wrapper, and no `allOf`. It reads from top to bottom, like the sequential version in Chapter 1.

## When Birch Fails

Now we take birch down again. It fails after 100 ms, while three other calls are still in progress.

```text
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

```text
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

```text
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

```text
quotes so far at 300 ms: 302 ms
[Quote[supplier=aurora, ...], Quote[supplier=birch, ...]]
  aurora  completed=1 interrupted=0
  birch   completed=1 interrupted=0
  cobalt  completed=0 interrupted=1
```

The guest sees $139 after about 300 ms, exactly as in Chapter 5. Only the last line is different. There, cobalt went on working after the page had been sent. Here it was interrupted. We gave up the same quote and got the thread back.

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

```text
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

```text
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

The cook from Chapter 1 works this way. While one pot simmers, the cook sets a timer, moves on to something else, and returns when the timer rings. The pots are coroutines and the cook is a thread. With a blocking call, every pot needs a cook of its own.

The compiler does the work that makes this possible. Where a function still has work to do after a pause, it generates code that can save the local variables, return early, and pick up again at the right line. That is also why a suspending function can only be called from another suspending function or from a coroutine: the caller has to be able to pause as well.

A place where a coroutine might pause is a **suspension point**. Every call to a suspending function is one, although the coroutine only pauses if there is really something to wait for.

### Pausing in Order

Suspending functions run one after another, exactly as they read. Nothing happens in the background unless you ask for it. This version of the stay page makes its five calls in sequence. `services` is one object that bundles the suspending fakes.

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

The timings have the shape we've seen before. In sequence the page takes about a second. Overlapped, it takes about as long as cobalt, the slowest call. The last line is the interesting one. All three supplier calls were in progress at the same moment, and they shared a single thread, `main`.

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

Don't expect the call itself to get cheaper. It takes as long as before and costs one thread for all of that time. Moving it protects the rest of your coroutines from it.

### Give Each Scarce Resource Its Own View

If every blocking call in the service uses plain `Dispatchers.IO`, they all compete for the same 64 slots. One slow supplier can take all of them, and then the database code has nowhere to run. A named view for each resource keeps them apart.

```kotlin
private val cobaltCalls =
    Dispatchers.IO.limitedParallelism(10, "cobalt")

suspend fun cobaltQuote(hotelId: String): Quote =
    withContext(cobaltCalls) { cobalt.quote(hotelId) }
```

This is Chapter 7's advice in Kotlin form: limit the resource, not the threads in general. Cobalt accepts 10 calls at once, so its view allows 10. When we sent 200 requests through this function to the version of cobalt that rejects an eleventh call, it rejected none of them.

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

The latch is part of the experiment. A `CountDownLatch` lets threads wait until a counter reaches zero. This one starts at 10, and it makes sure that 10 callers are inside `runBlocking` at the same moment, one for each `Default` thread, which a busy service would manage without help. Each of them then asks for a `Default` thread to compute the score.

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

## Watch One of Your Own Functions

Pick one suspending function in a project you work on, ideally one that touches a database or an external API. Log `Thread.currentThread().name` right before the slow call and again right after it.

If the names are different, the coroutine probably paused and resumed on another thread. If they're the same, it proves little, since a coroutine may well resume where it left off. In that case follow the call down until you find what does the waiting. If it's a blocking driver, check the thread name you logged, and make sure that it's a thread that can afford to wait and that your other coroutines aren't counting on it.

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

If cobalt fails, use 0. That default is a poor choice, but it isn't what caused the damage that night. Cobalt was fine. To see why the zero was saved, we need to know what canceling a coroutine does.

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

Birch's coroutine fails and tells its parent, the scope. The scope cancels the children that are still running and waits until they have ended. Only then does it throw birch's exception to whoever called the function. The exception arrives as it was thrown, a plain `SupplierException`. You don't have to unwrap it the way you unwrap an `ExecutionException` in Java.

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

Cobalt's counters tell us more. After the flow was created, cobalt had been called zero times. A flow like this is **cold**: it does nothing until someone collects it. After two collections, cobalt had been called twice, since each collection runs the whole thing again. That surprises people who pass a flow to two consumers and find twice the traffic at the supplier.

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

For the screen, this is ideal. Nobody wants to look at outdated prices in order to reach the current one. For the audit log it means lost records. A `StateFlow` holds a state. It's easy to mistake it for a queue of events, because the two look alike when you test them slowly. It also skips a new value that equals the current one, so two identical events in a row would count as one.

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

Message passing isn't a guarantee of safety either. In 2019, Tu and coauthors studied 171 concurrency bugs in six Go projects. Go is a language built around channels, and yet of the 85 bugs in which code got stuck waiting, about 58 percent came from message passing. The numbers are about Go. The mistakes, such as waiting for a message that nobody will send, are just as possible in Kotlin.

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

All 200 calls completed, none was rejected, and there were never more than 10 at a time. The fake is a blocking one, so these calls run on `Dispatchers.IO`. With a suspending client you'd drop the dispatcher and keep the semaphore, and the limit would hold just the same. Like the first semaphore in Chapter 7, this one lets callers wait for as long as it takes. In a service, put a timeout from Chapter 10 around it.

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
| Every value, each delivered to one receiver | `Channel` | that it survives a crash |
| One coroutine at a time in a section that suspends | `Mutex` | that it's reentrant, or that `limitedParallelism(1)` does the same |
| At most *n* calls in progress | coroutine `Semaphore` | that a dispatcher view limits suspending calls |

The first row is the one to try first. It's easy to come away from a chapter like this wanting to return a `Flow` from everything. If a function produces one value, a `Flow` only makes its callers collect it and wonder whether more is coming. Nightjar's page for a single booking has one hotel, one guest, and one price, and a plain suspending function serves it well.

# Chapter 12. Concurrency in a Spring Boot Service

On December 13, 2026, a Spring Boot service in production stopped answering. The JVM was still running, and CPU usage was about 0.13 percent. PostgreSQL was healthy. Clients could open TCP connections to the HTTP port, but no response ever came back, and the application log showed nothing unusual.

The report was added to an open Spring Boot issue, number 51463, by a user named cdesmetz. The service ran Spring Boot 4.2.0 on JDK 25, with virtual threads turned on. This was its second freeze. The author switched virtual threads off, restarted the container, and was careful about what that proved: "I cannot confirm the exact root cause or whether it originates in Spring Boot or the JVM."

We'll come back to that issue, because it affects how you should roll out virtual threads. It also sets the subject of this chapter. In a real service, the threads sit inside a web server, next to a connection pool, underneath a transaction manager. Each of those has its own rules about waiting. So far Nightjar has lived in small programs with one `main` method. Now it becomes a Spring Boot 4.2 application in Kotlin, with an H2 database, and we'll see which of our habits survive.

## What the Switch Changes

Spring Boot turns on virtual threads with one property. Here is Nightjar's configuration, trimmed to the lines that matter for this chapter.

```yaml
# application.yaml
spring:
  main:
    keep-alive: true
  threads:
    virtual:
      enabled: true
  datasource:
    hikari:
      maximum-pool-size: 10
      connection-timeout: 2000
```

With the property set, Tomcat handles each request on its own virtual thread, and Spring's default task executor starts a virtual thread for each task. Your controllers and services stay as they were.

The stay page is a good test, because it spends its time waiting. To make the effect visible, we limit Tomcat to 10 threads and send 50 requests at the same moment, first with the switch off and then with it on.

```text
spring.threads.virtual.enabled=false
  handler thread: virtual=false name=http-nio-auto-5-exec-2
  50 requests at once: 2072 ms
  suspending endpoint: 200
spring.threads.virtual.enabled=true
  handler thread: virtual=true name=tomcat-handler-1
  50 requests at once: 423 ms
  suspending endpoint: 200
```

The first number is the arithmetic from Chapter 1. Ten threads serve ten pages at a time, each page takes about 400 ms, and 50 pages make five rounds. With virtual threads there are no rounds, so all 50 finish in about the time of one page. A single page is no faster than before. Cobalt had to take all 50 calls at once, so this test uses a version of it without the ten-call limit from Chapter 7. We'll put the limit back later in the chapter. (The `200` is a status code from a second endpoint that we'll use later in the chapter.)

Notice that `server.tomcat.threads.max=10` was set in both runs. In the second run it did nothing. The Spring Boot reference says so: "If virtual threads are enabled, properties which configure thread pools don't have an effect anymore." If that setting was protecting something in your service, the protection is gone, which is the problem we met in Chapter 7.

Two smaller settings go along with the switch. As Chapter 6 mentioned, virtual threads are always daemon threads, and a JVM exits when only daemon threads are left. An application whose work all happens in scheduled tasks could therefore start up and then quit. Setting `spring.main.keep-alive` to `true` prevents that. The other setting concerns Spring's own task executor, used by `@Async` methods among others. In virtual-thread mode it has no limit by default, and `spring.task.execution.simple.concurrency-limit` gives it one. That limit covers the executor's tasks. It doesn't cover web requests.

## Before You Turn It On

Three checks are worth doing before the property goes to production.

Look at the JDK first. Spring Boot allows virtual threads from Java 21, but its reference adds: "For the best experience, Java 24 or later is strongly recommended." As we saw in Chapter 6, JDK 24 removed most of the pinning that made `synchronized` dangerous, and JDK 25 is the first LTS release with that change.

Next, count the processors your container really has. The number of carrier threads follows the number of available processors, so a container limited to two CPUs has two carriers. If something holds both of them, no other virtual thread can run.

That brings us back to issue 51463. Several people have reported freezes there, on JDK 25 with Spring Boot 4.x. The reports have some things in common: few carriers, an application packaged as a single executable jar, and threads that were loading classes or resources when everything stopped. In September a Spring Boot maintainer reproduced the hang, and then reproduced it again with an ordinary single jar that didn't use Boot's own jar loader. A restricted processor count combined with virtual threads, he wrote, "suggests that the problem's at least related to the capacity of the fork-join pool," meaning the pool that supplies the carriers.

Participants have proposed explanations and patches. As of December 25, 2026, however, the issue is open and no root cause has been confirmed. Treat it as an unsolved problem. Most of the known reports share those conditions, and moving past JDK 21 hasn't ruled it out.

What do we do with a risk like that? The practical answer is the third check: make sure you can go back. Roll the property out to one instance before the rest, keep it easy to flip, and know in advance what you'd collect if the instance froze. Chapter 13 covers the last part.

## A Connection Is the Scarce Thing

Once threads are cheap, the database connection is usually the scarcest thing a request touches. Nightjar has ten of them. How long should one booking keep one?

Here is a version that keeps it far too long. It opens a transaction, checks for a room, and then calls the supplier cobalt for a price.

```kotlin
// NaiveBookingService.kt
@Transactional
fun bookHoldingConnection(hotelId: String, guest: String): Long {
    if (roomsLeft(hotelId) == 0) throw SoldOutException(hotelId)
    val quote = cobalt.quote(hotelId)
    takeRoom(hotelId)
    return jdbc.insertBooking(hotelId, guest, quote.cents())
}
```

The code reads naturally, and it works for a single user. But the transaction takes a connection from the pool at the start and gives it back at the end. During the 400 ms that cobalt needs, that connection does nothing.

To see the cost, we shrink the pool to five connections and set the connection timeout to 250 ms. The hotel gets 100 rooms, so nobody can fail for lack of a room. Then 40 guests book at once. As in the page test, cobalt has no ten-call limit here, so the pool is the only scarce thing. The second line shows the same load with the supplier call moved in front of the transaction.

```text
remote call inside the transaction: booked=5 busy=35 other=0, 527 ms
remote call before the transaction: booked=40 busy=0 other=0, 407 ms
```

In the first run, five guests take the five connections and hold them for 400 ms. The other 35 give up after 250 ms. In the second run all 40 guests wait for cobalt without holding anything, and then take turns on five connections for two quick SQL statements each. The pool, the supplier, and the number of guests were the same. Only the order of the work changed.

Nightjar's controller uses the second order.

```kotlin
// StayController.kt
// ...
// slow, so it finishes before the transaction starts
val quote = suppliers.cobaltQuote(hotelId)
return mapOf("bookingId" to bookings.book(hotelId, guest, quote.cents()))
```

When you review a service, look for `@Transactional` methods that call another system, publish a message, or upload a file. Anything slow that doesn't need the transaction belongs outside it.

### Sizing the Pool

When the pool runs dry, the tempting fix is a bigger pool. The HikariCP project argues against that: "You want a small pool, saturated with threads waiting for connections." A database server has a limited number of cores and disks, and extra connections mostly compete for them. The project's wiki offers a formula, `connections = ((core_count * 2) + effective_spindle_count)`, where the core count is the database server's. It came from the PostgreSQL project, and the text quoted in the wiki admits that nobody had analyzed how well it works with SSDs. Use it to pick the first value for a load test, then trust the test.

The connection timeout deserves equal attention. HikariCP's default is 30 seconds. With virtual threads, thousands of requests can stand in that line, and a user who has been waiting for 30 seconds has probably left. A shorter timeout turns a long silent queue into a quick, clear answer. Nightjar waits at most two seconds (`connection-timeout: 2000`, in milliseconds). That's a starting point, not a measured value. Nightjar's controller turns that failure into a 503 response with the body `{"error":"BUSY"}`. This setting covers only the wait for a connection. A query that hangs after that needs the driver's own timeout, as Chapter 10 advised.

One more rule keeps the pool from locking up. Don't ask for a second connection while holding the first. With a pool of ten, if ten requests each hold one connection and each want another, all ten wait, until the connection timeout ends it, for a connection that none of them will return. This is the deadlock from Chapter 3 with connections in place of locks. A limited thread pool at least put a ceiling on how many requests could compete. Virtual threads take that ceiling away.

## The Last Room, for Real

In Chapter 3 we fixed the last-room bug with a lock around an in-memory counter. In the real service the count lives in the `hotel` table. An obvious port of that fix is to put the lock on the booking method and let Spring manage the transaction.

```kotlin
// NaiveBookingService.kt
@Transactional
@Synchronized
fun bookSynchronized(
    hotelId: String, guest: String, priceCents: Int,
): Long {
    if (roomsLeft(hotelId) == 0) throw SoldOutException(hotelId)
    takeRoom(hotelId)
    return jdbc.insertBooking(hotelId, guest, priceCents)
}
```

Only one thread at a time can be inside this method, so the check and the update can't interleave. Yet when eight guests compete for one room, over 2,000 rounds, some rounds sell it more than once.

```text
2000 rounds, 8 guests, 1 room
  @Synchronized + @Transactional: 4 rounds oversold
  conditional update:             0 rounds oversold
```

To see why, we need to know where the transaction is. Spring implements `@Transactional` with a **proxy**, an object that stands in front of your bean and receives the call first. The proxy begins the transaction, calls your method, and commits after your method returns. The lock belongs to the method, so it is released before the commit.

```mermaid
sequenceDiagram
  participant A as ana
  participant DB as Database
  participant B as ben
  A->>DB: begin
  B->>DB: begin
  Note over A: takes the lock
  A->>DB: read 1, write 0, insert
  Note over A: releases the lock
  Note over B: takes the lock
  B->>DB: read
  DB-->>B: still 1 room
  A->>DB: commit
  Note over B: sells the room again
```
Figure 1. The gap between releasing the lock and committing

Between those two moments, ana's change is written but not committed. Ben takes the lock, reads the table, and still sees one room. The gap is short, which is why it showed up in only four rounds out of 2,000. A bug this rare will pass your tests and reach your customers.

You could widen the lock so that it surrounds the proxy call, and that would close this gap. It would still fail as soon as you run a second copy of the service, because each JVM has its own lock. The rule about rooms has to live in the one place every copy shares, and that is the database.

```kotlin
// BookingService.kt
@Transactional
fun book(hotelId: String, guest: String, priceCents: Int): Long {
    val updated = jdbc
        .sql("update hotel set rooms_left = rooms_left - 1 where id = ? and rooms_left > 0")
        .param(hotelId)
        .update()
    if (updated == 0) throw SoldOutException(hotelId)
    return jdbc.insertBooking(hotelId, guest, priceCents)
}
```

The check and the change are now one SQL statement. The database lets one transaction at a time change the row. The second guest's update waits for the first to commit, checks the condition again, and finds no room. It reports zero updated rows, and we translate that into a sold-out error. This is the compare-and-set idea from Chapter 3, carried out by the database. The method needs no lock in our code, and it stays correct with any number of service instances.

We ran this on H2. Databases differ in locking details and isolation levels, and we haven't tested others or their drivers here, so repeat an experiment like this one on the database you use.

## Limiting Calls to a Supplier

The connection pool limits database work, but it does nothing for calls to a supplier. Now we put cobalt's limit back: it accepts only ten calls at a time. In Chapter 7 we guarded it with a `Semaphore`. Spring Framework 7 has an annotation for the same job.

```kotlin
// SupplierGateway.kt
@Component
class SupplierGateway {
    private val cobalt =
        FakeSupplier.cobaltLimited(10, Duration.ofMillis(50))

    @ConcurrencyLimit(10)
    fun cobaltQuote(hotelId: String): Quote = cobalt.quote(hotelId)
    // ...
}
```

The annotation takes effect once `@EnableResilientMethods` is present on a configuration class. We shorten cobalt's latency to 50 ms, as in Chapter 7, and call the gateway from 200 virtual threads.

```text
200 calls: 1135 ms, CallStats[started=200, completed=200,
    interrupted=0, rejected=0, maxConcurrent=10]
```

No call was rejected, and cobalt never saw more than ten at once. Twenty groups of ten at 50 ms each explain the total of roughly a second. By default, callers beyond the tenth wait for as long as it takes, which Chapter 7 warned about. Nightjar's version still waits that way, so set a limit on the wait before you use it in production. Setting the annotation's `policy` to `REJECT` turns them away at once, and Spring Framework 7.1.1 added an `accessTimeout` attribute that gives the wait a time limit. In a real service, the stay page's calls to cobalt would have to go through this gateway too. Two paths to cobalt need to share one limit. Remember also that the limit applies to one JVM. Three instances with a limit of ten can send cobalt thirty calls.

## Coroutines Meet Transactions

Spring MVC also accepts controller methods marked `suspend`. Nightjar has one, `GET /stays/{hotelId}/suspending`, and it returns the same page. Underneath, though, the clients still block, and a `suspend` keyword doesn't change that. The service moves each blocking call to a suitable dispatcher with `runInterruptible(Dispatchers.IO)`, as in Chapters 9 and 10.

Transactions need more care. What happens if you put `@Transactional` on a suspending function that talks to JDBC? It compiles, and it starts without a warning. To find out what it does, we wrote the same body twice. This is the suspending version.

```kotlin
// SuspendTransactionProbe.kt
@Transactional
suspend fun suspending() {
    note("before insert")
    jdbc.insertBooking("h-42", "ana", 12900)
    delay(200)
    note("after delay")
    error("something failed after the insert")
}
```

`note` prints whether a transaction is active on the current thread. The other version is an ordinary function that uses `Thread.sleep(200)` where this one uses `delay`. In both, the exception at the end should undo the insert. We also turned on the transaction manager's log and, during the wait, counted the rows from another connection. The ordinary function behaves as you'd hope.

```text
@Transactional fun
  [log] Creating new transaction
  before insert: transaction active=true on caller
  another connection sees 0 row(s) during the wait
  after sleep: transaction active=true on caller
  [log] Initiating transaction rollback
  caller got: something failed after the insert
  rows left afterwards: 0
```

The transaction opens, the body runs inside it, and the exception causes a rollback. Nobody else ever sees the row. Now read the suspending version, and watch where the commit appears.

```text
@Transactional suspend fun
  [log] Creating new transaction
  [log] Initiating transaction commit
  before insert: transaction active=false on caller @coroutine#2
  another connection sees 1 row(s) during the wait
  after delay: transaction active=false on caller @coroutine#2
  caller got: something failed after the insert
  rows left afterwards: 1
```

The commit comes before the first line of the body. The transaction opened, found nothing to do, and closed. Then the body ran with no transaction at all. Its insert was saved on its own, visible to everyone during the delay. When the function failed, the caller got the exception, but there was nothing left to roll back. The booking stayed in the table.

The order in the log explains it. The proxy treats a method call as finished when it returns. For a suspending function, Spring's call returns at once with an object that represents work still to be done, and the body starts later, when the calling coroutine picks that work up. By then the JDBC transaction manager has seen a normal return and committed. A stack trace printed from inside such a body agrees: the transaction code isn't on it.

This is the most dangerous result in the chapter, because nothing looks wrong. The happy path saves the right rows. The annotation is right there in the code review. You find out when something fails halfway through, and a room has been taken without a booking.

We observed this with Spring Boot 4.2.1, Spring Framework 7.1.1, H2, and the JDBC transaction manager. The exact moment of the commit depends on your dependencies. Nightjar includes `kotlinx-coroutines-reactor`, the module Spring needs for `suspend` controllers. When we removed it, the body did start inside the transaction, and the commit came at the first suspension, the `delay`. The result was the same: the exception came too late, and the row stayed. Spring documents coroutine transactions for its reactive transaction managers. Reactive libraries never block a thread while they wait, and deliver their results through callbacks. R2DBC is the reactive counterpart of JDBC. We didn't test those.

### The Safe Shape

Keep the transaction in an ordinary blocking function, and move that whole function to a dispatcher. `BookingService.book` is already such a function, so the suspending side needs only a thin wrapper.

```kotlin
@Service
class SuspendingBookings(private val bookings: BookingService) {
    suspend fun book(
        hotelId: String, guest: String, priceCents: Int,
    ): Long = withContext(Dispatchers.IO) {
        bookings.book(hotelId, guest, priceCents)
    }
}
```

The `suspend` function has no `@Transactional`, and the `@Transactional` function has no `suspend`. The transaction begins, runs, and ends on one thread, inside one blocking call. When we send the failing blocking body from the experiment through the same kind of wrapper, the order is right again. The log shows the transaction being created, the body reports an active transaction before and after the wait, and then comes the rollback. No row is left behind.

The two functions are also in two separate classes, and that matters: the call has to pass through the proxy in front of `BookingService` for the annotation to do anything.

One detail follows from Chapter 10. `withContext` doesn't interrupt a blocking call. When we cancel the calling coroutine in the middle of such a transaction, the transaction still commits, and the caller sees a cancellation. So a canceled booking request may have booked the room. If that matters to your users, let the client check the booking afterward instead of assuming that canceled means undone.

### Keeping the Request ID in the Logs

Many services put a request ID in the logging library's MDC, a per-thread map whose values appear on each log line. A coroutine can continue on a different thread, where that map is empty or belongs to someone else. The `kotlinx-coroutines-slf4j` module provides `MDCContext()`, a context element that you add when starting or switching a coroutine, and which restores the captured map each time the coroutine resumes. If you use Spring's tracing, `PropagationContextElement` does the corresponding job for the trace ID. The Spring Framework reference warns that without it "the current 'traceId' will not be automatically prepended to logged statements from coroutines."

## Three Failures, One Question

We broke Nightjar three ways in this chapter. Each failure gets clearer if you ask what the code was holding while it waited.

The first booking method held a database connection while it waited for a supplier, so 35 guests were turned away from a hotel with rooms to spare. The second had already let go of its lock while the commit was still pending, so two guests got one room. The third held no transaction at all while it waited, though the annotation above it said otherwise, so a failed booking stayed in the database.

For any slow line in a service method, you can write the same kind of sentence: "While this waits, we are holding ..." If the list has a connection or a lock in it, move the line. If you expected a transaction in the list and can't say why it's there, test it the way we did, by making the method fail after its first write.

### Key Points

- `spring.threads.virtual.enabled` lets more requests wait at once. It also disables thread pool settings that may have been protecting something.
- Turn it on gradually, on JDK 24 or later, with a way back. Spring Boot issue 51463 is open, with no confirmed root cause as of December 25, 2026.
- Finish remote calls before a transaction starts.
- Guard the last room with a conditional update in the database. A JVM lock is released before the commit and doesn't reach other instances.
- With JDBC, don't put `@Transactional` on a `suspend` function. Call an ordinary `@Transactional` function from `withContext`.

# Chapter 13. Testing It and Seeing It

The 2008 study by Shan Lu and her colleagues, which we met in Chapter 2, has one more number that's useful to anyone who writes tests. For 92 percent of their 105 bugs, the bug was guaranteed to appear once you enforced a particular order among no more than four memory accesses.

Those were C and C++ programs, and the authors don't claim that every program behaves the same way. Still, the number should change how you picture the problem. A bug that shows up once in 100,000 runs feels like something only a huge load could trigger. In most of the bugs they studied, a few steps in the wrong order were enough. If you can control the order, you can produce the failure every time.

That's one half of this chapter. The other half is about the day a test didn't catch it, and a running service has stopped answering.

## Force the Order

Recall the last room from Chapter 2. Running it in a loop produced two double bookings in 100,000 rounds. As a test, that's poor: it's slow, and when it passes you don't know whether the code is right or you were lucky.

A better test starts with the design. Pull the shared state out into a small class with no web framework and no database around it. `RacyInventory` is one: a counter, a `book` method, and an empty method called `betweenCheckAndAct` at the place we're worried about. The test version overrides that empty method and stops both threads there.

We wrote that version in Chapter 2. Its `CyclicBarrier(2)` holds each thread until both have arrived, which guarantees that Ana and Ben have passed the check before either takes the room. The result is the same on every run: both bookings return `true`, and the counter ends at -1.

To turn this into a test, assert the rule: two guests, one room, exactly one success. On the broken class that fails every time, for a reason you can read in the code.

Before you keep it as a regression test, change one thing. Suppose you fix the class by putting the check and the update inside one lock, with the hook still between them. The first thread now waits at the barrier while holding the lock, and the second can't reach the barrier until the first leaves. With an unlimited `await()`, the test of a correct class would hang. So give the wait a time limit, and let the thread carry on when it runs out.

```java
@Override
protected void betweenCheckAndAct() {
    try {
        bothChecked.await(1, TimeUnit.SECONDS);
    } catch (TimeoutException | BrokenBarrierException e) {
        // the other thread was kept out, so carry on
    } catch (InterruptedException e) {
        throw new IllegalStateException(e);
    }
}
```

We tried this hook on both kinds of class. The broken one still sells the room twice. In the locked one, the first thread waits a second, gives up, and takes the room, and the second finds none left. The test passes, at the price of that second.

Some fixes leave no place for the hook. `AtomicInventory` checks and changes the count in one `compareAndSet`, for example. The assertion about two guests and one room is still worth keeping, though it no longer forces an order.

A `CountDownLatch` helps when one thread has to wait for a single event, such as "the first request has started." Give that wait a time limit too.

### Why Sleeping Makes Tests Flaky

The common shortcut is `Thread.sleep()`. You start the work, sleep for half a second, and check the result. As Chapter 2 explained, a sleep creates no ordering between threads. It's a guess about how long something takes. On a busy build server the guess is sometimes too short, and the test fails even though the code is fine. Then someone raises the number, and the suite gets slower without becoming reliable.

When the test can't signal the event directly, wait for the condition. The Awaitility library checks a condition repeatedly until it holds or a time limit passes. A fast machine moves on at once, and a slow one gets the time it needs.

The Apache Camel project did this cleanup on a large scale. A pull request merged in May 2026 describes its goal as "Fix ~30 flaky tests across `camel-core` and `camel-management` by replacing `Thread.sleep()` with Awaitility, increasing tight timeouts, fixing race conditions, and fixing bugs." The last words are worth noticing. During the work, one of the problems turned out to be a real bug in Camel, so find out what a flaky test is telling you before you quiet it.

Turning on JUnit's parallel execution doesn't help here. It runs different tests at the same time to finish sooner. It doesn't make two threads meet inside the method you're worried about.

### Count What Happened

Some of the rules in this book aren't about order at all. They're about counts and leftovers, and those are easier to test than people expect. The probe for cobalt's limit in Chapter 12 sends 200 calls at once and then asserts one number: the supplier never saw more than ten at a time. The fake supplier does the counting. A fake that records how many calls started, completed, and were interrupted will catch a missing limit and an orphaned task with ordinary assertions.

Transactions can be tested the same way. Make the method fail after its first write, and count the rows left behind. That small test is how we caught the early commit in Chapter 12, and it would have caught it just as well in a build pipeline.

## Let a Tool Search the Orders

Forcing an order works when you already suspect one. For a class with more steps, you'd like something to try the orders for you. **Lincheck**, from JetBrains, does this for JVM code. You declare the operations, and it generates small concurrent scenarios. In its **model checking** mode it controls when threads switch, so it can explore different orders one after another instead of hoping for them.

This is the whole test for our inventory, written against Lincheck 4.0.

```kotlin
// InventoryLincheckTest.kt
class RacyInventoryModel {
    private val inventory = RacyInventory(1)

    @Operation
    fun book() = inventory.book()
}
// ...
private fun options() = ModelCheckingOptions()
    .threads(2).actorsPerThread(1).actorsBefore(0).actorsAfter(0)

@Test
fun `racy inventory does not`() {
    val failure = assertThrows<LincheckAssertionError> {
        options().check(RacyInventoryModel::class)
    }
    println(failure.message)
}
```

`@Operation` marks what threads may call. The options keep the scenario as small as possible: two threads with one call each. We never said what the right answer is. Lincheck compares each concurrent result with what the same calls could return when run one after another. With one room and two sequential calls, one of them has to return `false`.

The test expects a failure, because the class is broken on purpose. This is the important part of the message.

```text
| --------------------------------------- |
|   Thread 1   |         Thread 2         |
| --------------------------------------- |
|              | book(): true             |
|              |   inventory.book(): true |
|              |     rooms ➜ 1            |
|              |     betweenCheckAndAct() |
|              |     switch               |
| book(): true |                          |
|              |     rooms ➜ 0            |
|              |     rooms = -1           |
|              |   result: true           |
| --------------------------------------- |
```

Read it from top to bottom, as time. Thread 2 reads `rooms` and sees 1. It passes the check, and there Lincheck switches threads. Thread 1 runs a complete booking and gets the room. Then Thread 2 continues, reads 0, writes -1, and reports success. This is the interleaving we drew by hand in Chapter 2, found without a hint about where to look.

The same test on `AtomicInventory` passes after 100 generated scenarios. That's strong evidence, though it isn't a proof for every possible use. Lincheck works on small scenarios, which is a good match for what the 2008 study found.

Lincheck 4.0 can also find visibility bugs, such as a missing `volatile`. Its release notes say: "Lincheck's model checker can now explore relaxed shared-memory behaviors allowed by the Java Memory Model." Older articles may say it can't. You have to ask for it, by adding `.memoryModel(MemoryModel.RelaxedJava)` to the options. Without that, as in our test, Lincheck explores only the orders in which threads can switch. For very low-level work there's also jcstress, the OpenJDK project's harness, which runs tiny tests on real hardware a huge number of times and counts the outcomes. Its README warns that "Most of the tests are probabilistic, and require substantial time to catch all the cases." You'd want it if you were writing your own lock-free data structure. For a booking service you probably never will.

## Put Time Under the Test's Control

Timeouts have a different problem. The logic may be simple, but the test has to wait. In Chapter 10 we wrote `bestEffortQuotes`, which gives the suppliers 300 ms and returns whatever arrived. A normal test would take 300 ms every time and could still fail on a slow machine.

The `kotlinx-coroutines-test` module replaces the clock. Inside `runTest`, a coroutine that calls `delay(400)` is only marked as due 400 ms later. When every coroutine is waiting, the test's scheduler jumps straight to the next due time. This is called **virtual time**. It has nothing to do with virtual threads.

```kotlin
// BestEffortQuotesTest.kt
@Test
fun `cobalt misses a 300 ms deadline`() = runTest {
    val services = SuspendingServices()

    val (quotes, realTime) = measureTimedValue {
        bestEffortQuotes(services.suppliers, "h-42", 300.milliseconds)
    }

    assertEquals(listOf("aurora", "birch"), quotes.map { it.supplier })
    assertEquals(300, currentTime) // virtual milliseconds, always exact
    assertEquals(1, services.cobalt.canceled.get())
    // ...
}
```

The test checks who answered, how much virtual time passed, and that cobalt was really canceled instead of being left to run. It can compare the time with `assertEquals`, because virtual time has no jitter.

```text
virtual time 300 ms, real time 13 ms
```

The jump works only for code that waits through the test's scheduler. If the function switches to the real `Dispatchers.IO`, that part runs in ordinary time on ordinary threads, and a `Thread.sleep` or a JDBC call takes as long as it takes. So pass dispatchers in as parameters. Production code passes `Dispatchers.IO`, and the test passes `StandardTestDispatcher(testScheduler)`.

## When the Service Stops Answering

Now the other half. The service is up, but nothing comes back. Before you restart it, spend a few minutes collecting evidence, because a restart destroys it. Which command to run first depends on what you see.

```mermaid
flowchart TD
  S["What do you see?"] --> A["No answers, CPU idle"]
  S --> B["Slow, still moving"]
  S --> C["Coroutines never finish"]
  A --> A1["Thread dump to a file, then scheduler state"]
  B --> B1["Pool wait times, JFR, wall-clock profile"]
  C --> C1["DebugProbes dump"]
```
Figure 1. From symptom to first tool

A thread dump, as we saw in Chapter 3, lists every thread with the line of code it has reached. At least, that's the idea. The traditional way to get one is `jcmd <pid> Thread.print`, which gives the same view as the older `jstack`. It found the deadlock between Ana and Ben. With virtual threads it has a large blind spot.

To show this, we built a service that's stuck on purpose. Its main thread holds a lock called `priceTable`, and 1,000 virtual threads named `request-0` to `request-999` wait for it. We took two dumps and counted the request threads in each.

```text
Thread.print mentions request-*:            0
Thread.dump_to_file -format=json, request-*: 1000
```

`Thread.print` shows platform threads and the virtual threads that are mounted at that moment. A waiting virtual thread is unmounted, so it's left out. A completely stuck service looks like an idle one. If you remember one thing from this section, remember that an empty-looking dump from a virtual-thread service proves nothing.

The second command writes every thread to a file. Here is one of the thousand entries, with most of the stack removed.

```text
{
  "tid": "536",
  "time": "2026-12-25T00:29:16.902297Z",
  "virtual": true,
  "name": "request-500",
  "state": "WAITING",
  "parkBlocker": {
    "object": "java.util.concurrent.locks.ReentrantLock$NonfairSync@6571844b",
    "owner": "3"
  },
  "stack": [
    ...
    "java.base\/java.util.concurrent.locks.ReentrantLock.lock(ReentrantLock.java:323)",
    "nightjar.ch13.StuckService.lambda$lock$0(StuckService.java:16)",
    ...
```

Start with the stack, and find the first line that belongs to your own code. It says where the thread is waiting. If hundreds of threads share that line, you've found the crowd. Then look at `parkBlocker`: the `object` is what it's waiting for, and `owner` is the ID of the thread that holds it. Thread 3 here is the main thread. When hundreds of entries name the same object, follow the owner, and see what that thread is waiting for in turn.

You have to do that following yourself. Oracle's guide says of this dump: "It also includes lock information, but it doesn't perform deadlock detection." The older command can't fill the gap. When we made two virtual threads deadlock on a pair of `synchronized` locks, `Thread.print` on JDK 25 reported no deadlock and didn't mention either thread. Both were in the JSON file, each in the state `BLOCKED`. For `synchronized` the fields have other names: `blockedOn` is the lock a thread wants, `monitorsOwned` lists the ones it holds, and each thread wanted what the other held.

The file also isn't a photograph of a single instant. The JVM keeps running while it's written, so two threads may have been recorded at slightly different times. Each entry in our dump has its own `time` field for that reason. If two entries seem to contradict each other, take a second dump before you build a theory on the first.

### Are the Carriers Free?

The remaining question is whether virtual threads can run at all. Another `jcmd` command, `Thread.vthread_scheduler`, prints the state of the scheduler.

```text
java.util.concurrent.ForkJoinPool@26a34d54[Running, parallelism = 10,
    size = 10, active = 0, running = 0, steals = 1000, tasks = 0,
    submissions = 0]
```

The machine has ten processors, so there are ten carriers. None is active and no tasks are queued, which means the scheduler is healthy and has nothing to run. Our problem is the lock. A picture with every carrier occupied, tasks piling up, and an idle CPU would point elsewhere: something is holding the carriers. That's the suspicion in Spring Boot issue 51463, the open freeze from Chapter 12.

That issue also has a practical lesson. One reporter couldn't take the more useful dump, because the production container image didn't include `jcmd`. Check yours today, while everything is working.

## When It's Slow but Still Moving

If requests finish, only late, a single dump rarely explains it. Begin with the waits you already know about. How long do requests wait for a database connection? How many are waiting for a supplier's limit? Chapter 7 showed that the line often forms in front of one of those, and a metric will show it sooner than any profiler.

If the resources look fine, use **JDK Flight Recorder**, or JFR, an event recorder built into the JVM. Among many other things, it records when a virtual thread waits while pinned to its carrier. That event is on by default for waits longer than 20 ms. Chapter 6 listed the cases that still pin, and one was a class's static initializer. We wrote a class that sleeps for 100 ms in that spot and started the JVM with `-XX:StartFlightRecording:filename=pinned.jfr`, which writes the events to that file when the JVM exits. Then we asked for the event with `jfr print --events jdk.VirtualThreadPinned pinned.jfr`.

```text
jdk.VirtualThreadPinned {
  startTime = 09:28:36.839 (2026-12-25)
  duration = 110 ms
  blockingOperation = "LockSupport.park"
  pinnedReason = "VM call to nightjar.ch13.StuckService$SlowToLoad.<clinit> on stack"
  carrierThread = "ForkJoinPool-1-worker-1" (javaThreadId = 31)
  eventThread = "request-1" (javaThreadId = 30, virtual)
  ...
```

The `pinnedReason` names the culprit. `<clinit>` is the JVM's name for a static initializer. One such event at startup is harmless. The same event on every request is worth fixing. If you find an old article recommending `-Djdk.tracePinnedThreads`, skip it, since that property was removed in JDK 24.

When you don't know where the time goes, try a profiler in wall-clock mode. An ordinary CPU profile shows only threads that are using a processor, and a backend request mostly isn't. In wall mode, async-profiler samples "all threads equally every given period of time regardless of thread status: Running, Sleeping or Blocked," so the waiting shows up as well. That means operating system threads, though. As of version 4.6, a virtual thread that has unmounted to wait doesn't appear in the profile, just as it doesn't appear in `Thread.print`. For those, compare a few JSON dumps instead.

## Finding a Suspended Coroutine

A suspended coroutine is on no thread at all. It's an object on the heap, waiting for someone to resume it. No thread dump will show it, in either format.

We can check that with a coroutine that waits for a price that never comes.

```kotlin
// StuckCoroutines.kt
DebugProbes.install()
runBlocking {
    val neverCompleted = CompletableDeferred<Int>()
    val stuck = launch(
        Dispatchers.Default + CoroutineName("refresh-h-42")
    ) { waitForPrice(neverCompleted) }
    delay(200)
    // ...
```

`DebugProbes` comes from the `kotlinx-coroutines-debug` module. Once installed, it keeps track of the coroutines that are created, and `DebugProbes.dumpCoroutines()` prints them. The program first searches every thread's stack for `waitForPrice`, then prints the coroutine dump.

```text
frames mentioning waitForPrice in a thread dump: 0
...
Coroutine "refresh-h-42#2":StandaloneCoroutine{Active}@740cae06, state: SUSPENDED
	at nightjar.ch13.StuckCoroutinesKt.waitForPrice(StuckCoroutines.kt:16)
	at nightjar.ch13.StuckCoroutinesKt$main$1$stuck$1.invokeSuspend(StuckCoroutines.kt:22)
```

The thread dump has nothing. The coroutine dump has the name, the state, and the line where it's suspended. The name comes from `CoroutineName`, and it's printed only in the library's debug mode, which you turn on with `-Dkotlinx.coroutines.debug` (or with `-ea`, as test runs usually do). Without it you'd see `StandaloneCoroutine{Active}`, which is little help when there are 500 of them. Name your long-lived coroutines.

The probes have a cost. The module's README puts the typical overhead at "a single-digit percentage of the total application throughput," provided that creation stack traces are disabled. Measure it on your own service before you leave them on in production, and use them freely in development.

## A Card for the Wall

Under pressure, nobody wants to search a book. These four commands cover the first five minutes. Replace `<pid>` with the process ID, which `jcmd` prints when you run it without arguments.

```text
jcmd <pid> Thread.dump_to_file -format=json threads.json
jcmd <pid> Thread.vthread_scheduler
jcmd <pid> Thread.print
jfr print --events jdk.VirtualThreadPinned recording.jfr
```

Take the first one twice, some seconds apart, under two file names. A thread that sits on the same line in both dumps is a better suspect than one you saw only once. The last one needs a recording to read. If the service was started with `-XX:StartFlightRecording`, `jcmd <pid> JFR.dump filename=recording.jfr` writes one while it's still running.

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

You'll also hear about reactive libraries, the callback-based kind we mentioned in Chapter 12. Spring WebFlux is the reactive alternative to Spring MVC. If your service streams data continuously, needs backpressure from end to end, or already runs well on a reactive stack, there's no need to leave. If you were considering a reactive rewrite only so that more requests could wait at once, try virtual threads first. The change is much smaller, and you can undo it with one property.

## What the Evidence Says

You may want a number that settles the matter. We looked for one and didn't find it, though two sources come close enough to be worth reading carefully.

The Kotlin team published a research note in October 2026 about running coroutines on top of virtual threads. In one benchmark of streamed requests, run on a single machine with JVM 21 and a patched networking library, running every dispatched task on its own virtual thread gave about 40 percent lower throughput than `Dispatchers.Default`. The note concludes: "These results do not support out-of-the-box VT integration in kotlinx.coroutines at this point." That result is for code that suspends and never blocks. On the other case the note is explicit: "VTs may still benefit code that blocks threads, but that potential benefit was not measured here."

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

We removed most of it by letting the waits overlap. What remained was cobalt's 400 ms, and no thread, scope, or coroutine will shorten that. Then came the longer part of the book, which was about everything the overlap brought along: a room sold twice, a supplier flooded with calls, a task still running after its caller had left, a transaction that committed before its work was done.

Those are the things to look for the next time someone hands you a slow page. You'll know how to make it faster, and that may take an afternoon. Spend the rest of your time on what your code holds while it waits, how long it's willing to wait, and who will notice when the answer doesn't come. Most backend work is waiting, and you now know how to do it well.

# Appendix A. Version Map

Concurrency on the JVM changed a lot between JDK 21 and JDK 27, and much of the advice you'll find online doesn't say which release it was written for. Use these tables to date what you read. They reflect the state of things on December 24, 2026.

This book uses JDK 25, the current long-term support release, for everything except structured concurrency. The scopes in Chapter 8 use JDK 27.

## What Changed in Which JDK

The table lists only the features this book relies on. JDK 28 hasn't been released yet. Its general availability is planned for March 9, 2027, and its column shows the plan.

| Feature | 21 | 24 | 25 (LTS) | 26 | 27 | 28 (planned) |
|---|---|---|---|---|---|---|
| Virtual threads | final | final | final | final | final | final |
| Blocking in `synchronized` | pins the carrier | unmounts | unmounts | unmounts | unmounts | unmounts |
| `jdk.tracePinnedThreads` | works | removed | no effect | no effect | no effect | no effect |
| Structured concurrency | preview 1 | preview 4 | preview 5 | preview 6 | preview 7 | scheduled to be final |
| Scoped values | preview | preview | final | final | final | final |
| Default executor of `CompletableFuture` | new thread per task if common pool parallelism is below 2 | as in 21 | always the common pool | as in 25 | as in 25 | no change announced |

Three rows deserve a comment.

The `synchronized` row is the one that dates the most articles. If a text tells you to replace `synchronized` for the sake of virtual threads, or to look for pinning with `jdk.tracePinnedThreads`, it describes JDK 21 to 23. The remaining causes of pinning are in Chapter 6.

JDK 21 is also a long-term support release, and many companies still run it. Virtual threads work there, with the old pinning behavior. Test carefully before you use them with libraries that block inside `synchronized`.

The structured concurrency row says "scheduled to be final" for JDK 28 because JEP 543 proposes to finalize the API "without further change" from JDK 27. The feature set of JDK 28 was frozen in December 2026. Still, check the release notes once it's out.

## Structured Concurrency: JDK 25 and JDK 27

If you see a constructor such as `new StructuredTaskScope.ShutdownOnFailure()`, the code was written for JDK 24 or earlier. JDK 25 replaced those classes with `open` and joiners. The next table maps the JDK 25 form to the JDK 27 form.

| JDK 25 (preview 5) | JDK 27 (preview 7) |
|---|---|
| `StructuredTaskScope<T, R>` | `StructuredTaskScope<T, R, R_X>`, where `R_X` is the exception type of `join()` |
| `open()`, `open(joiner)`, `open(joiner, config)` | the same, plus `open(config)` |
| `config` is a `Function` | `config` is a `UnaryOperator` |
| `allSuccessfulOrThrow()` gives `Stream<Subtask<T>>` | gives `List<T>` |
| `anySuccessfulResultOrThrow()` | `anySuccessfulOrThrow()` |
| `allUntil(predicate)` gives `Stream<Subtask<T>>` | gives `List<Subtask<T>>` |
| `awaitAll()` | removed |
| `Joiner<T, R>`: implement `result()` | `Joiner<T, R, R_X>`: implement `result()` and `timeout()` |
| `onComplete(Subtask<? extends T>)` in a joiner | `onComplete(Subtask<T>)` |
| Failure: `StructuredTaskScope.FailedException` (unchecked) | `ExecutionException` (checked) |
| Timeout: `StructuredTaskScope.TimeoutException` | `ExecutionException` caused by `CancelledByTimeoutException` |

In JDK 27, the three `...OrThrow` joiner factories also have a version that takes a function, so you can make `join()` throw an exception type of your own.

On either release, you compile with `--enable-preview` and the matching `--release` number, and you run with `--enable-preview`. Class files compiled with preview features work only on the release they were compiled for, so plan to recompile when you upgrade.

## Library Versions

These are the versions behind the examples.

| Tool or library | Version | Note |
|---|---|---|
| JDK | 25.0.5.1 and 27.0.1.1 | 27 for the scopes in Chapter 8 |
| Kotlin | 2.5.0 | Spring Boot 4.2 manages 2.4.21. Set `kotlin.version` to use a newer one |
| kotlinx.coroutines | 1.11.0 | The online documentation may already describe 1.12 |
| Spring Boot | 4.2.1 | Recommends JDK 24 or later for virtual threads |
| Spring Framework | 7.1.1 | `@ConcurrencyLimit` has been available since 7.0 |
| HikariCP | 7.1.0 | 7.0.2 could occupy every carrier by spinning (Chapter 7) |
| Lincheck | 4.0 | Many tutorials still show the 2.x API and the old group id |
| Gradle | 9.9.4 | |

# Appendix B. Decision Cheat Sheet

These four tables condense the book for quick reference. They leave out the reasons, so follow the chapter number when a row surprises you. Each table answers a different question: what to start with, what to limit, what to run, and what to stop believing.

## From Situation to Tool

Start with the row that matches the work, and check the last column before you commit. Where a row names two tools, let the libraries you already use decide.

| Situation | Start with | Watch out for | Chapter |
|---|---|---|---|
| One request, calls that depend on each other | Plain sequential code | Adding concurrency that saves nothing | 1 |
| Many requests, each mostly waiting on blocking calls | Virtual threads, one per task | The limit your old thread pool imposed is gone | 6, 7 |
| One request that needs several independent answers (Java) | `StructuredTaskScope` | A preview API through JDK 27 | 8 |
| One request that needs several independent answers (Kotlin) | `coroutineScope` with `async` | Blocking calls on the wrong dispatcher | 9 |
| "Whatever arrives in time" | A timeout per call, or a joiner that keeps partial results | Losing the best answer: $129 becomes $139 | 8, 10 |
| Heavy computation | Fixed pool, about one thread per core | Sharing that pool with waiting work | 4 |
| Values that arrive over time | `Flow` | A cold flow runs again for each collector | 11 |
| Only the latest value matters | `StateFlow` | Skipped values are normal | 11 |
| Each item handed to one receiver, in one process | `Channel` | A full buffer makes the sender wait | 11 |
| Asynchronous Java library or callback API | `CompletableFuture` at the boundary | The default executor, and `cancel` that doesn't interrupt | 5 |
| Simple counter or flag | Atomic variable | Rules that span two variables | 3 |
| Several fields under one rule | `synchronized` or `ReentrantLock` | Slow calls inside the lock | 3 |
| Shared state between coroutines | `Mutex` | It isn't reentrant | 11 |
| State shared by several service instances | Conditional update in the database | JVM locks don't reach other instances | 12 |

## From Resource to Limit

A limit belongs next to the resource it protects. Pick the size from the resource's capacity, and give every wait an end. All of these limits work inside one service instance, so if you run several, divide the number among them or lower it.

| Resource | Limit it with | Chapter |
|---|---|---|
| CPU | Size of a fixed thread pool | 4 |
| Database connections | Size of the connection pool, plus a connection timeout | 7, 12 |
| Supplier with a concurrency limit, called from Java threads | `Semaphore`, with a timed `tryAcquire` | 7 |
| The same supplier, in Spring | `@ConcurrencyLimit`, with an `accessTimeout` | 12 |
| The same supplier, called from coroutines | Coroutine `Semaphore`, inside a timeout | 10, 11 |
| Blocking calls made from coroutines | `Dispatchers.IO.limitedParallelism(n)`, one view per resource | 9 |
| Tasks started by Spring's executor in virtual-thread mode | `spring.task.execution.simple.concurrency-limit` | 12 |
| Response time | A deadline for the page and a timeout for each call | 5, 8, 10 |

## From Symptom to First Step

Collect the evidence before you restart anything. Chapter 13 shows how to read each result. The commands need the tools from the JDK, so check that your container image includes them.

| Symptom | First step | What to look for |
|---|---|---|
| No answers, CPU idle, virtual threads on | `jcmd <pid> Thread.dump_to_file -format=json <file>` | Many threads on one line; then who holds the lock: `owner` in `parkBlocker` for `java.util.concurrent` locks, `blockedOn` and `monitorsOwned` for `synchronized` |
| The same, and the locks look innocent | `jcmd <pid> Thread.vthread_scheduler` | All carriers busy while tasks queue up |
| Platform threads frozen | `jcmd <pid> Thread.print` | "Found one Java-level deadlock" |
| Slow under load, CPU idle | Wait times for connections and limits | A line in front of one resource |
| Slow, and nothing obvious is waiting | async-profiler in wall mode | Where platform threads spend elapsed time. As of version 4.6, waiting virtual threads don't appear |
| Pinning suspected | `jcmd <pid> JFR.dump filename=<file>` on a service started with `-XX:StartFlightRecording`, then `jfr print --events jdk.VirtualThreadPinned <file>` | `pinnedReason` |
| A coroutine never finishes | `DebugProbes.dumpCoroutines()` | State `SUSPENDED`, and the line below it |
| Coroutines stuck, `runBlocking` in use | Search for nested `runBlocking` | All dispatcher threads blocked inside it |
| Data wrong now and then | A test that forces the suspected order | Check-then-act on shared state |

## Common Beliefs, Corrected

Each of these sounds reasonable, which is why they last. When one comes up in a code review, the chapter listed beside it has the program or the source that shows otherwise. The rows about virtual threads describe JDK 25 and later, and the transaction row describes Spring Boot 4.2.1 with the JDBC transaction manager.

| You may hear | What this book found | Chapter |
|---|---|---|
| Virtual threads make code faster | They let more tasks wait at once. One request takes as long as before | 6 |
| Avoid `synchronized` with virtual threads | Outdated from JDK 24. A few rare pinning cases remain | 6 |
| Pool your virtual threads | Create one per task, and limit the resource | 6, 7 |
| `volatile` makes `count++` safe | It makes writes visible. It doesn't make three steps one | 2 |
| A timeout stops the work | It may only stop the waiting. Check what happens to the call | 5, 10 |
| `CompletableFuture.cancel(true)` interrupts the task | It doesn't | 5 |
| `suspend` makes a function non-blocking | A blocking call inside still blocks its thread | 9 |
| `runCatching` is a safe wrapper for suspending calls | It also catches cancellation | 10 |
| `limitedParallelism(1)` works like a mutex | Another coroutine can run at every suspension point | 11 |
| `@Transactional` protects any method | With JDBC, a `suspend` function's transaction committed before the function had finished | 12 |
| An empty `Thread.print` means an idle service | It leaves out waiting virtual threads | 13 |
| Structured concurrency is final | It's scheduled to be final in JDK 28 | 8, 14 |

# Appendix C. Glossary

Each entry gives the meaning used in this book and the chapter that introduces the term.

- **All-or-nothing** (Chapter 5): a policy in which one failed part fails the whole result. Its counterpart is *best effort*.
- **Atomic** (Chapter 2): describes an operation that no other thread can see or interfere with halfway.
- **Backpressure** (Chapter 11): a slow consumer making the producer slow down instead of burying itself in work.
- **Best effort** (Chapter 5): a policy that returns whatever arrived in time and leaves out the rest.
- **Carrier thread** (Chapter 6): a platform thread that runs virtual threads. By default there are as many as the machine has processors.
- **Check-then-act** (Chapter 2): code that looks at some state and then does something that is right only if the state hasn't changed.
- **Concurrency** (Chapter 1): several pieces of work in progress during the same period. *Parallelism* means carrying them out at the same instant.
- **Concurrency limit** (Chapter 7): a rule about how many operations may be in progress at once.
- **Cooperative cancellation** (Chapter 10): cancellation that takes effect only when the running code suspends or checks for it.
- **Coroutine** (Chapter 9): a piece of work that can pause, give its thread back, and continue later.
- **Data race** (Chapter 2): two accesses to the same variable from different threads, at least one a write, with no happens-before between them.
- **Deadlock** (Chapter 3): a circle of threads, each waiting for something the next one holds.
- **Dispatcher** (Chapter 9): the object that decides which thread a coroutine uses when it starts or resumes.
- **Fan-out** (Chapter 4): splitting one request into several concurrent calls.
- **Happens-before** (Chapter 2): a relationship between two actions that guarantees the first is visible to the second.
- **Interruption** (Chapter 4): a request to a thread to stop. It ends many blocking calls early, and other code has to check for it.
- **Invariant** (Chapter 3): a sentence about shared data that must always be true.
- **Joiner** (Chapter 8): the object that tells a task scope when it's finished and what `join()` returns.
- **Latency** (Chapter 1): how long one piece of work takes once it has started.
- **Little's law** (Chapter 1): on average, requests in progress equal the arrival rate multiplied by the time each request spends in the system.
- **Load shedding** (Chapter 7): refusing some work early so that the rest can finish in reasonable time.
- **Orphaned task** (Chapter 4): work that keeps going after the code that wanted it has gone.
- **Pinning** (Chapter 6): a virtual thread blocking without being able to leave its carrier.
- **Race condition** (Chapter 2): a result that depends on timing you don't control.
- **Rate limit** (Chapter 7): a rule about how many calls may start per second.
- **Response time** (Chapter 1): the time from sending a request to receiving the answer, including any time spent in line.
- **Scoped value** (Chapter 8): a value bound for the duration of one call and readable by everything called from there, including forked subtasks.
- **Semaphore** (Chapter 7): a counter of permits. A caller takes one before using a resource, waits if none is free, and gives it back afterward.
- **Structured concurrency** (Chapter 8): a rule that concurrent subtasks end inside the block that started them.
- **Suspension point** (Chapter 9): a place where a coroutine might pause.
- **Thread starvation** (Chapter 9): work that can't proceed because every thread that could run it is blocked.
- **Throughput** (Chapter 1): how much work the whole system finishes in a period of time.
- **Virtual thread** (Chapter 6): a `java.lang.Thread` that the JDK schedules itself and that leaves its carrier while it waits.
- **Visibility** (Chapter 2): whether a value written by one thread is guaranteed to be seen by another.

# References

Entries are in alphabetical order, and each one names the chapters that use it. Links to projects under active development point to the version we used where one exists.

## Papers

- Brockbernd, Bob, Nikita Koval, Arie van Deursen, and Burcu Kulahcioglu Ozkan. [Understanding Concurrency Bugs in Real-World Programs with Kotlin Coroutines](https://doi.org/10.4230/LIPIcs.ECOOP.2024.8). ECOOP 2024. Chapters 9, 10.
- Brzeziński, Jakub, Daniel Charlak, and Grzegorz Kozieł. [Comparative Analysis of Reactive Programming and Java Virtual Threads](https://doi.org/10.35784/jcsi.9409). Journal of Computer Sciences Institute 39, 2026. Chapter 14.
- De Wael, Mattias, Stefan Marr, and Tom Van Cutsem. [Fork/Join Parallelism in the Wild](https://doi.org/10.1145/2647508.2647511). PPPJ 2014. Chapter 4.
- Gunther, Neil J. [A General Theory of Computational Scalability Based on Rational Functions](https://arxiv.org/abs/0808.1431v2). arXiv:0808.1431v2, 2008. Chapter 1.
- Lea, Doug. [A Java Fork/Join Framework](https://doi.org/10.1145/337449.337465). Java Grande 2000. Chapter 4.
- Little, John D. C. [Little's Law as Viewed on Its 50th Anniversary](https://doi.org/10.1287/opre.1110.0940). Operations Research 59(3), 2011. Chapter 1.
- Lu, Shan, Soyeon Park, Eunsoo Seo, and Yuanyuan Zhou. [Learning from Mistakes: A Comprehensive Study on Real World Concurrency Bug Characteristics](https://doi.org/10.1145/1346281.1346323). ASPLOS 2008. Chapters 2, 3, 13.
- Manson, Jeremy, William Pugh, and Sarita V. Adve. [The Java Memory Model](https://doi.org/10.1145/1040305.1040336). POPL 2005. Chapter 2.
- Tu, Tengfei, Xiaoyu Liu, Linhai Song, and Yiying Zhang. [Understanding Real-World Concurrency Bugs in Go](https://doi.org/10.1145/3297858.3304069). ASPLOS 2019. Chapter 11.
- von Behren, Rob, Jeremy Condit, and Eric Brewer. [Why Events Are a Bad Idea (for High-Concurrency Servers)](https://www.usenix.org/legacy/events/hotos03/tech/full_papers/vonbehren/vonbehren.pdf). HotOS IX, 2003. Chapter 6.

## Specifications and Documentation

- async-profiler. [Project documentation](https://github.com/async-profiler/async-profiler). Chapter 13.
- HikariCP. [About Pool Sizing](https://github.com/brettwooldridge/HikariCP/wiki/About-Pool-Sizing). 2021. Chapter 12.
- HikariCP. [Project page and configuration](https://github.com/brettwooldridge/HikariCP). Chapters 7, 12.
- JetBrains. [Lincheck 4.0 release notes](https://github.com/JetBrains/lincheck/releases/tag/lincheck-4.0). Chapter 13.
- Kotlin. [Cancellation and timeouts](https://kotlinlang.org/docs/cancellation-and-timeouts.html). Chapter 10.
- Kotlin. [KEEP note 0011: kotlinx.coroutines on top of Project Loom Virtual Threads](https://github.com/Kotlin/KEEP/blob/main/notes/0011-virtual-threads-coroutines.md). October 2026. Chapter 14.
- Kotlin. [kotlinx.coroutines 1.11.0, source and API documentation](https://github.com/Kotlin/kotlinx.coroutines/tree/1.11.0). Chapters 9–11.
- Kotlin. [kotlinx-coroutines-debug README](https://github.com/Kotlin/kotlinx.coroutines/blob/1.11.0/kotlinx-coroutines-debug/README.md). Version 1.11.0. Chapter 13.
- OpenJDK. [JDK 28 project page](https://openjdk.org/projects/jdk/28/). Updated December 3, 2026. Chapter 14, Appendix A.
- OpenJDK. [jcstress](https://github.com/openjdk/jcstress). Chapter 13.
- OpenJDK. [JEP 444: Virtual Threads](https://openjdk.org/jeps/444). Chapter 6.
- OpenJDK. [JEP 491: Synchronize Virtual Threads without Pinning](https://openjdk.org/jeps/491). Chapters 3, 6.
- OpenJDK. [JEP 506: Scoped Values](https://openjdk.org/jeps/506). Chapter 8.
- OpenJDK. [JEP 543: Structured Concurrency](https://openjdk.org/jeps/543). Chapters 8, 14, Appendix A.
- Oracle. [Java SE 27 Core Libraries: Virtual Threads](https://docs.oracle.com/en/java/javase/27/core/virtual-threads.html). Chapters 6, 7, 13.
- Oracle. [JDK 25 API: java.util.concurrent](https://docs.oracle.com/en/java/javase/25/docs/api/java.base/java/util/concurrent/package-summary.html). Chapters 3–5.
- Oracle. [JDK 25 release notes](https://www.oracle.com/java/technologies/javase/25-relnote-issues.html). Chapter 5.
- Oracle. [The Java Language Specification, SE 25, Chapter 17: Threads and Locks](https://docs.oracle.com/javase/specs/jls/se25/html/jls-17.html). Chapter 2.
- Spring. [Spring Boot 4.2.1 reference: SpringApplication, "Virtual threads"](https://github.com/spring-projects/spring-boot/blob/v4.2.1/documentation/spring-boot-docs/src/docs/antora/modules/reference/pages/features/spring-application.adoc). Chapter 12.
- Spring. [Spring Boot reference: Task Execution and Scheduling](https://docs.spring.io/spring-boot/reference/features/task-execution-and-scheduling.html). Chapter 12.
- Spring. [Spring Framework reference: Coroutines](https://docs.spring.io/spring-framework/reference/languages/kotlin/coroutines.html). Chapter 12.
- Spring. [Spring Framework reference: Resilience Features](https://docs.spring.io/spring-framework/reference/core/resilience.html). Chapter 12.

## Articles, Issues, and Discussions

- Apache Camel. [Pull request #23178](https://github.com/apache/camel/pull/23178). Merged May 2026. Chapter 13.
- Bharadwaj, Sandeep. [Virtual Threads after JDK 24: What Changed for Production Java](https://www.infoq.com/articles/virtual-threads-after-jdk24). InfoQ, July 31, 2026. Chapter 7.
- cogman10. [Comment on Hacker News](https://news.ycombinator.com/item?id=37127241). August 14, 2023. Chapter 7.
- DeVal, Gary, Vijay Sundaresan, Rich Hagarty, and Laura Cowen. [Java Virtual Threads: a Case Study](https://www.infoq.com/articles/java-virtual-threads-a-case-study/). InfoQ, July 11, 2024. Chapter 6.
- Dunedan. [Comment on Hacker News](https://news.ycombinator.com/item?id=20245036). June 21, 2019. Chapter 2.
- Filanovsky, Vadim, Mike Huang, Danny Thomas, and Martin Chalupa. [Java 21 Virtual Threads - Dude, Where's My Lock?](https://netflixtechblog.com/java-21-virtual-threads-dude-wheres-my-lock-3052540e231d) Netflix TechBlog, July 29, 2024. Chapter 6.
- Goetz, Brian. [Java theory and practice: Thread pools and work queues](http://www.ibm.com/developerworks/java/library/j-jtp0730/index.html). IBM developerWorks, July 1, 2002. The page is available through the Internet Archive. Chapter 4.
- HikariCP. [Issue #2398](https://github.com/brettwooldridge/HikariCP/issues/2398). April 2026. Chapter 7.
- kotlinx.coroutines. [Issue #1814](https://github.com/Kotlin/kotlinx.coroutines/issues/1814). Opened February 2020. Chapter 10.
- marstran. [Answer on Stack Overflow](https://stackoverflow.com/a/54351785). January 25, 2019. Chapter 9.
- OpenJDK. [JDK-8369238: Allow virtual thread preemption on some common class initialization paths](https://bugs.openjdk.org/browse/JDK-8369238). Fixed in JDK 26. Chapter 6.
- Smith, Nathaniel J. [Notes on structured concurrency, or: Go statement considered harmful](https://vorpus.org/blog/notes-on-structured-concurrency-or-go-statement-considered-harmful/). April 25, 2018. Chapter 8.
- Spring Boot. [Issue #51463](https://github.com/spring-projects/spring-boot/issues/51463). Open as of December 25, 2026. Chapters 12–14.
- XcrigX. Comments on HikariCP pull request #2055: [October 19, 2023](https://github.com/brettwooldridge/HikariCP/pull/2055#issuecomment-1771405969) and [October 20, 2023](https://github.com/brettwooldridge/HikariCP/pull/2055#issuecomment-1772907432). Chapter 7.
