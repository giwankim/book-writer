# Chapter 4. How Garbage Collection Works

Why does a garbage collector never look at the garbage?

It sounds like a riddle, but it's a fair description of what happens. A full eden may contain a million dead objects, and the collector doesn't visit them, count them, or free them one by one. It asks the opposite question. Which objects are still in use? Once those are known and safe, everything else can be overwritten. This turns out to be the most useful thing to know about garbage collection, because it tells you what you're paying for.

## Finding What Is Alive

The JVM can't know which objects your program will use again. It settles for something it can check, which is whether the program could still get to them. The search starts from places that are in use by definition: local variables of methods that are running, static fields, and a few others. These are the **GC roots**. The collector follows every reference it finds there, then every reference in the objects it reaches, and so on. An object it arrives at is **reachable** and counts as alive. All the reachable objects together are the **live set**, and we measure it in bytes.

In eden, the collector copies each live object to another place as soon as it finds it. When no reference is left to follow, eden holds only things that have been moved and things nobody needs. The pointer from Chapter 3 goes back to the start, and the dead objects are simply forgotten. Their number made no difference.

We can see this in a log. For this chapter we use the Serial collector, which is the simplest one in the JDK: one thread, and everything happens in a pause. The program first loads the 200,000 parcels of Waybill 1.0 into a heap of 256 MB and then renders 200,000 tracking pages. Here is one collection from each phase, shortened:

```
GC(5) DefNew: 75096K(78656K)->4603K(78656K)
GC(5) Tenured: 18709K(174784K)->23851K(174784K)
GC(5) Pause Young (Allocation Failure) 91M->27M(247M) 9.663ms

GC(38) DefNew: 70889K(78656K)->931K(78656K)
GC(38) Tenured: 154760K(174784K)->154760K(174784K)
GC(38) Pause Young (Allocation Failure) 220M->152M(247M) 0.252ms
```

Start with the last line of each group. `GC(5)` is a running number, and all lines with that number belong to the same collection. `Pause Young` is the kind, and the reason comes in parentheses. `Allocation Failure` sounds alarming but isn't an error. It means that eden was full, which is the normal reason for a collection here. Then you find the heap before, the heap after, the total, and how long the program stood still. The total says 247M although we asked for 256, because one part of the heap is always kept empty and isn't counted. We'll get to that part shortly.

Now compare the two. Both collections emptied the same eden of 68 MB. The first took 9.7 ms and the second 0.25 ms, about forty times less, and this in a heap that was holding far *more*: 152 MB were left after the second one, 27 MB after the first.

The other lines explain it. `DefNew` is the part of the heap for young objects, `Tenured` the part for old ones. In GC(5) the program was loading parcels, and those stay. About 4.5 MB of survivors were kept in the young part, and 5 MB more moved to the old one. In GC(38) it was rendering pages. A page is garbage as soon as it's sent, and less than 1 MB survived. In both cases 68 MB of eden were cleared. **The pause was set by what lived.**

So the answer to the question at the end of Chapter 3 is the uncomfortable one. For the collector, a second of tracking pages is cheap, and a second of scans that will be kept is the expensive part.

## Two Generations

If collecting is cheap when nearly everything is dead, it pays to collect where nearly everything is dead. In 1984 David Ungar measured the objects of Smalltalk programs and wrote: "Young objects die young. Therefore a reclamation algorithm should not waste time on old objects." Most of the JVM's collectors are built on that observation to this day.

The heap is divided into a **young generation** and an **old generation**. The young one consists of eden and two smaller **survivor** spaces, of which one is always empty. That is the missing part of the 247M. A **young collection** copies whatever is alive in eden and in the occupied survivor space into the empty one, and the two survivor spaces swap roles. Every object carries an age in its header, the number of collections it has been through. When it's old enough, or when the survivor space can't hold it, it is copied into the old generation instead. This is called **promotion**.

```mermaid
flowchart TB
    N["new"] --> E["Eden"]
    E -->|"alive"| S["Survivor space<br/>age 1, 2, 3 ..."]
    E -->|"dead"| X["Overwritten"]
    S -->|"alive: copied,<br/>one collection older"| S
    S -->|"old enough,<br/>or no room"| O["Old generation"]
    S -->|"dead"| X
```
Figure 1. The life of an object in a generational heap.

Do Waybill's objects die young? We ran release 1.0 under its usual load of a thousand requests a second, once more with the Serial collector, and added `-Xlog:gc+age=trace`. It prints what is in the survivor space after each collection, sorted by age. These are two collections in a row, shortened:

```
GC(48) - age   1:     267160 bytes,     267160 total
GC(48) - age   2:     155544 bytes,     422704 total
GC(48) - age   3:     149512 bytes,     572216 total
GC(48) - age   4:     155952 bytes,     728168 total
...
GC(48) - age  15:     162120 bytes,    2877224 total

GC(49) - age   1:     546152 bytes,     546152 total
GC(49) - age   2:     155928 bytes,     702080 total
GC(49) - age   3:     155544 bytes,     857624 total
GC(49) - age   4:     149512 bytes,    1007136 total
GC(49) - age   5:     155952 bytes,    1163088 total
...
```

Eden held about 137 MB before each of these collections. Of that, between a quarter and half a megabyte was still alive, which is the line for age 1. More than 99% was dead on the first visit. Ungar would have been pleased.

Now read diagonally. The objects of age 2 in collection 48 are the ones of age 3 in collection 49, and there are 155,544 bytes of them both times. Age 3 becomes age 4 with 149,512 bytes, and age 4 becomes age 5 with 155,952. Not a single byte has died. A few objects still go between the first and the second collection, probably those of requests that were being answered at that moment, and after that the numbers don't change up to age 15, when the group moves into the old generation.

This isn't the gentle curve you see in textbooks, with fewer objects at each age. There are two populations. One is made for a single request and is gone at once. The other is kept for good, and most collections bring about 155 KB more of it. When you read an age table of your own service, look for this. Numbers that fall quickly from age to age belong to temporary objects, whatever the program does. Numbers that stay the same down the table are something the program is holding on to. That can be right, as in an index of parcels. But if it never stops coming, it's worth asking who will ever let go of it, and we'll come back to this in Chapter 12.

Sooner or later the old generation needs collecting as well. The simplest way is a **full GC**, which processes the entire heap. In our small program it looks like this:

```
GC(46) Pause Full (System.gc()) 183M->152M(247M) 116.999ms
```

The program stood still for 117 ms where a young collection took a quarter of one. All of the 152 MB of live objects had to be marked and every reference to them checked. This is the pause that generations exist to avoid, and the first thing to search a log for is the word `Full`.

## Old Objects That Point to Young Ones

There is a gap in what we've said. To collect only the young generation, the collector must find every reference into it. Most come from the roots or from other young objects. But an old object can point to a young one too. When a scan arrives, a `Scan` that was just created goes into a list that has been in the old generation for hours. Searching the whole old generation for such references would cost what we wanted to save.

So the JVM takes notes as they are made. It divides the heap into small areas of 512 bytes, called *cards*, and keeps one byte for each. When your code stores a reference in a field, a few extra instructions run and mark the card of the object that was changed. These instructions are a **write barrier**. A young collection looks at the marked cards and ignores the rest of the old generation.

The JIT compiler adds the barrier, and you won't see it in your code. It means that assigning a reference costs a little more than assigning an `int`, and that changing references in old objects gives work to the next collection. That is one reason for the advice against pools in the last chapter. A pooled object is old, and storing references in it marks cards that a fresh object would never have touched. How much a barrier costs differs from one collector to the next, and it will be one of the three questions in Chapter 5.

## The Price of a Small Heap

What you pay for a collection depends on the live set. How often you pay depends on how much room there is above it. If 144 MB are alive in a heap of 288, the program can allocate up to 144 MB before the space must be reclaimed. In a heap of 192 MB, it gets a third of that. The room above the live set is the **heap headroom**.

This gives a rough rule. Each collection of the whole heap costs about the same, so twice the headroom means half as many of them, and half the CPU. JEP 546, which will let ZGC adjust its own heap size and is targeted to JDK 28 (due March 2027), says it in one sentence: "GC CPU usage, over time, varies inversely with heap size."

To see the shape, we took the index of release 1.0, with a live set of 144 MB, and replaced 500,000 parcels in it as fast as one thread could. Six heaps, the same work each time, with the Parallel collector:

| `-Xmx` | × live set | Collections | GC CPU, s | Elapsed, s |
|---|---|---|---|---|
| 192 MB | 1.3 | 148 | 38.9 | 12.1 |
| 216 MB | 1.5 | 99 | 24.3 | 7.7 |
| 288 MB | 2 | 127 | 4.1 | 2.8 |
| 432 MB | 3 | 43 | 2.2 | 2.3 |
| 576 MB | 4 | 34 | 2.0 | 2.2 |
| 864 MB | 6 | 24 | 1.7 | 2.3 |

GC CPU is all the processor time that wasn't spent in the working thread, so a little JIT compilation is included. A second round, in reverse order, gave nearly the same numbers.

The curve falls off a cliff and then goes flat. From one and a half times the live set to twice, the CPU for collecting drops to a sixth. From four times to six, it barely moves. The number of collections isn't as orderly, and the reason is their kind. In the two smallest heaps nearly all of them were full collections over the whole live set. From twice the live set on, most were young. When you count collections, always ask which ones.

The drop is steeper than our rule predicts. We think that's because Parallel reserves two thirds of the heap for the old generation, and in 216 MB that leaves exactly 144. Your cliff will be somewhere else. The shape is much older than this measurement, though. In 2005 Matthew Hertz and Emery Berger compared collectors with the same programs freeing their memory explicitly, on a research JVM and a simulated processor. With five times the memory, a generational collector was as fast. With three times, it was 17% slower, and with twice, nearly 70%. Don't use those figures for a JVM of today. Use the lesson, which is that memory buys CPU at a rate that gets worse the more you already have.

So if a service spends a lot of CPU on collection, ask first how large its live set is and how that compares with the heap. A heap at one and a half times the live set is asking for trouble. The flat part of the curve, at three to four times, is a reasonable place to start measuring.

You may have noticed that we usually set `-Xms` and `-Xmx` to the same value. In an experiment that keeps the heap at the size we claim. In production it's a judgment. A service that has its memory to itself gains little from a heap that grows and shrinks, and with a fixed size you know from the start what you'll get. The other side is that the JVM can't correct a number you got wrong, and that memory your code no longer needs stays with the process. Our advice is to set them equal once you've measured the live set, and we'll come back to it in Chapter 15, where memory has a hard limit.

## References That Let Go

So far a reference has meant one thing: whatever it points to stays. Java has three more kinds, in `java.lang.ref`, and they tell the collector something different.

A **weak reference** doesn't keep its object alive at all. Once no ordinary reference leads there, the next collection that looks at the object clears the weak one. A **phantom reference** never gives you the object, and only tells you that it's gone. `java.lang.ref.Cleaner` is built on it. You register an action, and it runs after the object has become unreachable. The JDK uses this to release memory outside the heap, and one property will matter in Chapters 7 and 13: the action runs after a *collection* has noticed. If no collection happens, nothing is cleaned.

The third kind, the **soft reference**, is the one people build caches with. It promises to hold on to its object as long as there is enough memory. That sounds ideal, so let's try it. This program caches 40,000 labels of 40,000 bytes in a 512 MB heap, each behind a `SoftReference`, and nobody ever asks for one again:

```java
// SoftCache.java
for (int n = 1; n <= LABELS; n++) {
    labels.put(n, new SoftReference<>(new byte[LABEL_BYTES]));
    if (n % 10 == 0) {
        Thread.sleep(1);
    }
    // ...
}
```

```
 added   cached   used heap
  4000     4000      155 MB
  8000     8000      310 MB
 12000    12000      465 MB
 16000     2898      114 MB
 20000     6898      268 MB
 24000    10898      422 MB
 28000     1705       69 MB
...
```

The cache grows until the heap is full, and then nearly all of it disappears at once. The log shows how:

```
GC(13) Pause Full (G1 Compaction Pause) 511M->2M(512M) 5.488ms
GC(25) Pause Full (G1 Compaction Pause) 507M->505M(512M) 8.421ms
GC(28) Pause Full (G1 Compaction Pause) 511M->3M(512M) 5.233ms
```

The one in the middle is the worst line a GC log can contain. A full collection ran and freed 2 MB, because everything was still softly held.

What is the rule? HotSpot clears a soft reference when it hasn't been used for a while, and "a while" is one second for every free megabyte in the heap (`-XX:SoftRefLRUPolicyMSPerMB`, 1,000 by default). With 100 MB free that is 100 seconds. Our program is over in less than six, so nothing became old enough while there was room. Then the heap was full. With less than one free megabyte the rule allows zero seconds, and nearly every label was too old at the same moment. If even that isn't enough, there's a last resort: before the JVM throws an `OutOfMemoryError`, it must clear all soft references. If we lower the setting to 10 milliseconds per megabyte, labels start to go while about 100 MB are still free, and there's no full GC. The rule is time and free heap together, with a clean sweep before the JVM gives up.

As a cache, this is a poor bargain. It takes all the headroom you gave the collector. When the heap is full, the label that is needed every second is thrown out along with those nobody wants, and that is the moment when you can least afford to paint them again. Limit a cache by the number or the size of its entries. We'll see in Chapter 16 what happens to a service that doesn't.

One more habit belongs here. Setting a local variable to `null` to help the collector does nothing in compiled code, because the JIT compiler knows where a variable is used for the last time and stops treating it as a root after that. A field in an object that lives for days is another matter. There, taking out the reference is precisely how you let go.

After all this machinery, the list of things you can do about the cost of garbage collection is short: keep less alive, give it more headroom, or create less.

### Key Points

- A collector finds what is alive and copies or keeps it. Dead objects cost nothing to collect, but they fill eden sooner.
- In a log line, read the kind and the reason first, then `before->after(total)`, then the duration. Look for `Full`.
- Collection gets expensive steeply when the heap is less than about twice the live set, and hardly cheaper above four times.
- An age table whose numbers stay the same from age to age shows memory the program is holding on to.
- Don't build caches on soft references. Bound them by count or by size.
