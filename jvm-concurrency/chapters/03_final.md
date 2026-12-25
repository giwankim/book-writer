# Chapter 3. Guarding Shared State

At the end of Chapter 2, Harbor Lane's last room was still being sold twice. We know why: `book()` checks the count and then changes it, and another thread can slip in between. We also know what `volatile` can't do about it.

What we want is a way to say "these steps belong together." Java has several, and they differ in how much they can hold together and in what they ask of you. We'll fix the same class three times, so that you can compare the tools on a problem you already understand.

## One lock, one sentence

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

The code between the braces is the **critical section**. If Ana's thread is inside, Ben's thread waits at the `synchronized` line until she leaves. By then `rooms` is 0, his check fails, and he gets an honest `false`. In Kotlin, you'd write the same thing as `synchronized(lock) { ... }`.

`synchronized` gives us two things at once. It provides **mutual exclusion**, so the check and the decrement run as one step as far as other lock holders can tell. It also provides visibility, through the second rule from Chapter 2: unlocking happens-before the next locking, so Ben sees everything Ana wrote.

That's why `roomsLeft()` takes the lock too, even though it only reads. Without it, the read would be a data race and could return an old count. A lock works only if everyone who touches the data uses it. Nothing in Java checks this for you, and a single forgetful method is enough to break the class.

So the comment `// guarded by lock` is doing real work. It tells the next developer which lock goes with which field. Behind it stands a sentence that must always be true, called an **invariant**: "we never sell more rooms than we have." Decide on the sentence first, then use one lock for all the data the sentence mentions. Two fields that must agree with each other need the same lock.

The lock object is private for a related reason. If we had synchronized on `this`, any code holding a reference to the inventory could lock it too, and hold it for as long as it liked.

### Keep it short

While one thread is inside, everyone else who needs that lock stands in line. The critical section is the part of the work that can't be split, like the stubborn 5 percent in Chapter 1.

Suppose somebody adds a call to `cobalt` inside `synchronized`, to confirm the price while booking. It takes 400 ms. Now this inventory can handle at most two and a half bookings per second, however many threads or cores you have. If the supplier hangs, all bookings hang with it. Do remote calls before you take the lock or after you release it, and keep the section to the few lines that need protecting.

## When you need more than `synchronized`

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

## One variable, no lock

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

### Where atomics stop

An atomic variable protects one variable. Suppose Nightjar also kept a list of guest names, with the rule that the number of names plus the number of free rooms always equals the size of the hotel. Two atomic objects can't keep that promise, because another thread can look after the first has changed and before the second has. That's a job for a lock, or for one immutable object that holds both values and is replaced as a whole through an `AtomicReference`.

For plain counting there's a better fit. If many threads only add to a total, such as page views, `LongAdder` spreads the additions across several internal cells and sums them when asked. Its documentation recommends it over `AtomicLong` for "collecting statistics, not for fine-grained synchronization control." The sum may miss an update that is happening at that moment. That's fine for a dashboard and wrong for selling rooms.

## Safe methods, unsafe combinations

Most shared data in a backend isn't a single number. It's a map, usually a cache. A plain `HashMap` must not be modified by several threads at once, and `ConcurrentHashMap` exists for that purpose. Each of its methods is safe to call from any thread. It's easy to conclude that code built from those methods is safe too.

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

`rates` is a `ConcurrentHashMap` in both methods. The first asks "is it there?", and then acts on the answer. You've seen that shape before. We let 50 threads ask for `cobalt`'s rate at the same moment and count how often it gets loaded:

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

## When two locks meet

One lock can make threads wait. Two locks can make them wait forever.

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

The pause plays the same role as the barrier in Chapter 2. It makes the bad order happen every time. Ana's thread locks `h-42` and wants `h-77`. Ben's thread holds `h-77` and wants `h-42`. Neither will let go of what it has. This is a **deadlock**: a circle of threads, each waiting for something the next one holds.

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

A *monitor* is the JVM's name for the lock behind `synchronized`. The dump goes on to give the line of code where each thread is stuck. The threads have readable names because we gave them names, and Chapter 13 will show how much that helps with a real service.

### Always in the same order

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

## Choosing the simplest tool

Here are the tools side by side.

| Tool | What it protects | What it can't do |
|---|---|---|
| `volatile` | visibility of one field | make read-then-write atomic |
| `AtomicInteger`, `AtomicReference` | one variable, updated from its old value | keep two variables in agreement |
| `LongAdder` | a running total with many writers | give an exact value at a decision point |
| `ConcurrentHashMap` | each single call, such as `merge` | make two separate calls one step |
| `synchronized` | any number of fields, any steps | give up waiting |
| `ReentrantLock` | the same as `synchronized` | release itself if you forget |

When you design something new, go through the options from least to most demanding. Can you avoid sharing the data? If not, can you make it immutable? If it has to change, does one atomic variable or one call to a concurrent collection cover the whole rule? If the rule spans several fields or steps, use a lock, and start with `synchronized`.

Lu's study has a warning for anyone who hopes to skip the thinking and just add locks. About 73 percent of the non-deadlock bugs it examined were not fixed by simply adding or changing a lock, and the authors note that many fixes "were not correct at the first try." The cure was often a different design.

There's one more limit that no row in the table shows. Everything in this chapter protects memory inside a single running program. As soon as Nightjar runs two copies of itself, each copy has its own lock and its own count, and Harbor Lane's room can be sold twice again. The final word on that room belongs to the database, and we'll give it that job in Chapter 12.

### Key Points

- A lock protects data only if every read and write of that data uses it. Write down which lock guards which fields.
- Prefer `synchronized`. Reach for `ReentrantLock` when you need a time limit or a wait that can be interrupted.
- Never make a remote call while holding a lock.
- Thread-safe methods don't add up to a thread-safe sequence. Look for one call that does the whole job, such as `computeIfAbsent`.
- If a thread must hold two locks, always take them in the same order.

## Write the sentence first

It's natural to begin with the tool: this needs a lock, that should be atomic. Try starting with the sentence instead. "We never sell more rooms than we have" tells you that a check and a change belong together, that one number is involved, and that a CAS loop or a short `synchronized` block will do. "Every booked guest has a room number" tells you that two pieces of data must agree, and atomics drop out at once.

Our three inventories look different, yet they all keep the same sentence true. If you can't write the sentence for a piece of shared state, wait before you pick a lock for it.
