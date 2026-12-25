# Chapter 2. Two Guests, One Room

In June 2019, a developer on Hacker News told a story about a large Java application that wrote a line of billing information for every request. Some of the dates in that log didn't make sense:

> "Those log records contained future dates as well as invalid dates like 2019-02-30." — Dunedan, Hacker News, 2019

There is no February 30. The team concluded that the dates weren't being formatted in a thread-safe way, so pieces of dates from several threads got mixed together. The author thought the culprit might have been Java's `SimpleDateFormat`, but no longer remembered the details.

What makes the story uncomfortable is how ordinary such code looks. A formatter in a field, reused to avoid creating a new one, would pass many code reviews. It gives the right answer in every test that uses one thread. To see how such code goes wrong, let's return to Nightjar, where Ana and Ben both want the last room at Harbor Lane.

## Two lines that look fine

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

## Making it happen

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

## Even `rooms--` is three steps

Suppose we could somehow close the gap between the check and the decrement. There's still a smaller gap inside the decrement. `rooms--` looks like one action, but the machine reads the field, subtracts one, and writes the result back.

If Ana and Ben both read 5, both compute 4, and both write 4, then two rooms were sold and the count went down by one. This is a **lost update**, and it's the same kind of mistake at a smaller scale: a value was read, and by the time the thread wrote, the value was old.

An operation is **atomic** if no other thread can see or interfere with it halfway. Neither `book()` nor `rooms--` is atomic. Keep the word in mind, because in Chapter 3 we'll choose tools largely by asking how big a step they can make atomic.

## A change nobody sees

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

This is a problem of **visibility**: one thread wrote a value, and another thread was not guaranteed to see it. It's a different problem from atomicity. No step was cut in half here. The news simply never arrived.

Order can go wrong in the same way. Say one thread prepares a value and then announces it, and another thread waits for the announcement:

```java
// Thread 1                 // Thread 2
x = 1;                      if (ready) {
ready = true;                   seen = x;
                            }
```

With plain fields, thread 2 may see `ready` as `true` and still read 0 from `x`. The two writes were made in one order and seen in another. This example comes from a 2005 paper on the Java memory model by Jeremy Manson, William Pugh, and Sarita Adve. It shows that your intuition about "earlier lines" holds only within a single thread.

## Thinking in happens-before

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

The library classes you'll use most give the same kind of promise. Whatever you did before submitting a task to an executor is visible inside the task. Whatever the task did is visible to the thread that gets its result from `Future.get()`. Whatever you did before putting an object into a concurrent collection is visible to the thread that takes it out. This is why most application code never mentions happens-before. The tools have already set it up.

One popular trick is missing from the list. Adding `Thread.sleep(100)` "to give the other thread time" guarantees nothing. The specification says so directly: "neither Thread.sleep nor Thread.yield have any synchronization semantics." A sleep may hide the symptom on your laptop, and that makes the bug harder to find.

## What `volatile` fixes and what it doesn't

After the flag example, it's tempting to sprinkle `volatile` over everything shared. Would it save the last room?

It wouldn't. If `rooms` were volatile, Ana's thread would see the current value, and so would Ben's. Both would correctly see 1, and both would go on to sell the room. Visibility was never the problem there. The gap between the check and the act was, and `volatile` doesn't close gaps. For the same reason, `rooms--` on a volatile field can still lose updates.

A volatile field fits when one thread writes a value that doesn't depend on the old value, and others only read it. A stop flag is the classic case. So is a reference to a configuration object that gets replaced as a whole. As soon as the new value depends on the old one, or two fields must change together, you need one of the tools in the next chapter.

## Designs with nothing to protect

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

## Try it on your own code

Pick one method from a service you work on, preferably one that reads something, decides, and then writes. Draw a line down the middle of a page. On each side, write the method's steps, one per row, with every read and write of shared data on its own row. Then slide the right side up and down against the left, and ask at each position what the second thread believes and whether it's still true.

You may find that the shared data is in a database and not in a field. The exercise works just as well there, and we'll come back to that case in Chapter 12. If you do find a bad order, don't fix it yet. Write down the sentence that the bad order breaks, such as "we never sell more rooms than we have." You'll need that sentence for what comes next.
