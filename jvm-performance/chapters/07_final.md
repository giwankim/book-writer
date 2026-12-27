# Chapter 7. Memory Outside the Heap

`-Xmx` is usually described as the memory limit of the JVM. It's the limit of the heap. The process around that heap has no limit of its own, and it's the process that the operating system measures, the container runtime kills, and the invoice charges for. Waybill 1.0 makes the point: it runs with `-Xmx512m`, and the scoreboard from Chapter 1 shows a resident set size of 615 MB.

The difference isn't necessarily a leak. A JVM keeps class metadata, compiled code, thread stacks, and its collector's own records outside the heap, and your code or a library may put buffers there as well. Most of this has an owner you can name and a size you can look up. Some of it doesn't show up in the JVM's own accounts at all.

## Reserved, Committed, Resident

There are three ways of saying how much memory a process has, and they answer different questions.

**Reserved** memory is a range of addresses that the process has set aside. Nothing stands behind it yet, so it costs almost nothing. **Committed** memory is the part of the reservation that the JVM has asked the operating system to back, and that it may use at any time. **Resident** memory is what actually occupies RAM. The operating system hands out a page of RAM only when somebody touches it for the first time, so committed memory that was never touched isn't resident. The total over the whole process is the resident set size, RSS.

You can see the first two with **Native Memory Tracking** (NMT), the JVM's own bookkeeping of the memory it takes from the operating system. Start the JVM with `-XX:NativeMemoryTracking=summary`, which is part of our standard settings, and ask it while it's running:

```
jcmd <pid> VM.native_memory summary
```

We ran release 1.0 in a Linux container with 1 GB of memory and 2 CPUs, and took this summary 35 seconds after the load began. We've kept the largest lines:

```
Total: reserved=2072846KB, committed=615930KB
...
-            Java Heap (reserved=524288KB, committed=524288KB)
-                Class (reserved=1048767KB, committed=703KB)
                       (  Class space:)
                       (    reserved=1048576KB, committed=512KB)
-               Thread (reserved=110355KB, committed=5307KB)
                       (threads #54)
                       (stack: reserved=110160KB, committed=5112KB, ...
-                 Code (reserved=253956KB, committed=13256KB)
-                   GC (reserved=48277KB, committed=48277KB)
-               Symbol (reserved=1735KB, committed=1735KB)
-   Shared class space (reserved=16384KB, committed=14016KB, ...
-            Metaspace (reserved=65564KB, committed=4828KB)
```

Read the `Total` line first, and in it `committed`, because `reserved` is the number that frightens people without cause. Here 2,024 MB are reserved, in a container that has 1 GB. More than half of that is a single entry, the class space, which reserves 1 GB of addresses by default and has committed half a megabyte. Thread stacks are similar on a smaller scale: 54 threads reserve about 2 MB each and use about 5 MB together. When somebody reports that Java "takes 2 GB", ask which of the three numbers they saw.

Committed is 601.5 MB: the heap's 512 plus about 90 MB for everything else. So you'd expect a resident size somewhat below 600 MB, since not every committed page has been touched. The operating system says 721 MB.

It's tempting to think that reserved is always more than committed, and committed more than resident. That holds for any one range of memory. It doesn't hold when the second number comes from the JVM and the third from the operating system, because NMT sees only what the JVM itself has allocated, and the operating system sees the whole process. We'll find the missing 120 MB later in this chapter. Don't take that number as the normal overhead of a JVM, either. On macOS, the scoreboard run of the same release had 617 MB committed and 615 MB resident.

## Who Owns What

A summary is useful when you can say for each line what makes it grow.

**Metaspace** holds what the JVM knows about your classes: methods, bytecode, constant pools. `Class`, with its class space, is the part of it that object headers point to. Classes don't leave one at a time. Thomas Stüfe, who works on this part of HotSpot, describes the rule like this: "The allocated Metaspace for a class is owned by its class loader. It is only released when that class loader itself is unloaded, not before" (2019). In a plain service all classes belong to loaders that live as long as the process, so Metaspace grows during startup and then stays level. If it keeps growing, something creates classes or class loaders over and over. Only the class space has a default limit, 1 GB. The rest can grow until the machine is full. Chapter 13 follows such a case.

`Code` is the code cache from Chapter 6 together with some data that the JVM keeps about the compiled methods. It fills while the service warms up and levels off. The JVM reserves 240 MB for it by default and typically uses a fraction.

`Thread` is mostly stacks. A stack reserves its full size, 1 MB or 2 MB depending on the platform, but only the pages that calls have reached are committed. In our summary that's about 95 KB per thread. You need a lot of platform threads, or very deep call chains, before this line matters.

`GC` is the collector's own data: card tables, remembered sets, marking information. It follows the size of the heap and the number of CPUs, and it's there from the first second. 47 MB for a heap of 512 MB isn't small, and other collectors need less or more.

`Symbol` holds the names of classes, methods, and fields. `Shared class space` is the JDK's archive of preprocessed core classes, a fixed 14 MB in both editions of Waybill. You may also see `Arena Chunk`. These are blocks of working memory, mostly from the JIT compilers, that have been handed back and wait to be used again. The line comes and goes, so a high value in one snapshot means little.

One thing is missing from this list that you may have expected in it: the stacks of virtual threads. JEP 444 says where they are: "The stacks of virtual threads are stored in Java's garbage-collected heap as stack chunk objects." They grow and shrink with the depth of the calls. A million blocked virtual threads therefore cost you heap, and whatever their frames refer to stays reachable as long as something can still wake the thread. The `Thread` line won't move. `-Xss` limits how deep such a stack can get, but it doesn't set aside any memory for it.

A single summary tells you what is large. To see what is growing, take two:

```
jcmd <pid> VM.native_memory baseline
# ... an hour of normal traffic ...
jcmd <pid> VM.native_memory summary.diff scale=MB
```

The second command prints every category with its change since the baseline. After warm-up, a healthy service shows changes near zero nearly everywhere, and a category that grew by 200 MB hands you the next question. NMT itself costs a little memory and possibly a little time. Chapter 9 measures it.

## Direct Buffers

A **direct buffer** is a `ByteBuffer` whose bytes are outside the heap. Network and file code likes them, because the operating system can use them without another copy. You may never have called `ByteBuffer.allocateDirect` yourself and still have hundreds of megabytes of them, allocated by an HTTP client or a server framework.

On the heap there is only a small object, a few dozen bytes, that knows the address of the memory. When the garbage collector finds that object unreachable, a cleaner (Chapter 4) releases the memory behind it. So the release of memory outside the heap waits for a collection of the heap, and the heap has no idea how much is at stake. To the collector, a buffer of 100 MB looks like a tiny object.

The JDK has a safeguard for this. It counts the bytes of all direct buffers against a limit, `-XX:MaxDirectMemorySize`, which defaults to the maximum heap size. When an allocation would exceed the limit, the JDK calls `System.gc()` and waits a little, in the hope that the collection releases some buffers. Only if that doesn't help does it throw an `OutOfMemoryError`.

We tested that with a program that paints shipping labels of 40,000 bytes, up to 20,000 of them, each into its own direct buffer. The limit is 64 MB and the heap 256 MB.

```java
// waybill/ch07/DirectLimit.java
while (painted < LABELS) {
    var label = ByteBuffer.allocateDirect(LABEL_BYTES);
    painted++;
    if (cached) {
        cache.add(new SoftReference<>(label));
    }
}
```

In the first run nothing is cached, so every buffer is garbage as soon as the next one is painted. The log shows the safeguard at work:

```
[0.032s] GC(0) Pause Full (System.gc()) 2M->1M(14M) 1.729ms
[0.038s] GC(1) Pause Full (System.gc()) 1M->1M(8M) 1.753ms
...
[0.078s] GC(10) Pause Full (System.gc()) 1M->1M(8M) 1.441ms
20,000 labels painted, 0 still cached
```

There were eleven full collections, and look at the heap in all but the first: 1 MB before, 1 MB after. If you find a `Pause Full (System.gc())` in the log of a service whose heap is nearly empty, and nobody calls `System.gc()`, direct memory is the first suspect. The pauses are short here because there's almost nothing on this heap. In a service with a few hundred megabytes of live objects, each of them is a full collection of all that.

For the second run we changed one flag and added `-XX:+DisableExplicitGC`. It's in many old collections of tuning advice, as a protection against libraries that call `System.gc()` for no good reason.

```
[0.004s] Using G1
java.lang.OutOfMemoryError: Cannot reserve 40000 bytes of direct
  buffer memory (allocated: 67080000, limit: 67108864)
1,677 labels painted, 0 still cached
still running
```

The flag has disabled the safeguard. 1,677 buffers of 40,000 bytes are 67,080,000 bytes, and another one doesn't fit under 64 MB. All 1,677 are garbage, but the heap is nearly empty, so no collection ever runs and nobody finds out. In a service that uses direct buffers, leave that flag off.

In the third run the flag is gone again and the program keeps its buffers in a cache of soft references:

```
[0.033s] GC(0) Pause Full (System.gc()) 2M->1M(14M) 2.150ms
java.lang.OutOfMemoryError: Cannot reserve 40000 bytes of direct
  buffer memory (allocated: 67080000, limit: 67108864)
1,677 labels painted, 1,677 still cached
still running
```

The message is the same down to the last digit, and the cause is the opposite. This time the collection did run, but it couldn't release anything. Soft references are kept longer the more heap is free (Chapter 4), and this heap has 255 MB to spare. From the collector's point of view there's no emergency. The error message alone can't tell you which of the two situations you're in. The GC log can: a full collection just before the error means that the buffers are still being held.

The last line, `still running`, may surprise you too. We had started all three runs with `-XX:+ExitOnOutOfMemoryError`, and the JVM didn't exit. That flag covers errors raised by the JVM itself, whereas this one is thrown by Java code in the JDK. Our program catches the error. In a server, the request or the thread that hit it would fail, and the process would carry on, failing again with the next label. If you rely on the flag to get a fresh instance after running out of memory, you have a gap here.

When your own code needs memory outside the heap, you can avoid the dependency on the collector. Since JDK 22 the foreign memory API gives such memory an explicit lifetime:

```java
try (Arena arena = Arena.ofConfined()) {
    ByteBuffer label = arena.allocate(40_000).asByteBuffer();
    // ... fill it and write it out ...
}   // the 40,000 bytes are freed here
```

The memory is released at the closing brace, whatever the heap is doing. For a buffer that lives as long as a request, that's a better fit than waiting for a collection. But the safeguard is gone with the dependency: memory from a confined or shared arena isn't counted against `MaxDirectMemorySize`, so that flag won't stop you from allocating too much.

## What a Framework Adds

If you run Spring Boot, your summary looks different. This is the Spring Boot edition of release 1.0 next to the plain edition, with the same heap, the same load, and the same container (and without the plain edition's archive job, which the other doesn't have). Sizes are committed megabytes from NMT, except for the last two rows, which come from the operating system:

| MB | Plain | Spring Boot |
|---|---|---|
| Java heap | 512 | 512 |
| Metaspace and class | 5.3 | 48.7 |
| Code | 14.5 | 39.8 |
| GC | 47 | 48 |
| Threads | 5.1 | 11.6 |
| Symbols | 1.7 | 9.8 |
| Arena chunks | 3.3 | 10.0 |
| NMT itself | 0.8 | 4.3 |
| Shared class space | 13.7 | 13.7 |
| **NMT total** | **606** | **702** |
| **RSS** | **716** | **870** |
| of it, malloc arenas | 109 | 162 |

The Spring edition has loaded 11,284 classes, the plain one 2,001, and it has 104 threads where the plain one has 53. The rest follows from these two numbers. Five to six times the classes mean more metadata, more names, and more methods to compile. (Take the `Code` line as a rough value. Between two runs of the Spring edition it differed by 9 MB, probably because the compilers were still busy.) The heap and the collector's data are practically the same.

In total the framework adds about 95 MB by the JVM's accounts and about 150 MB in RSS, and all of it lies outside the heap. That has a practical side. A heap graph won't show the difference, but the container's memory graph will. If you estimate a container size from the heap alone, the estimate will be too small, and for a Spring service it will be further off than for a small one.

Most of this is paid once per process, whatever the size of the heap, so it weighs most when the container is small. In Chapter 15 we'll have to find room for it.

## What NMT Cannot See

Back to the missing 120 MB. "NMT tracks only the memory that the JVM or HotSpot VM uses, not the user's native memory", says Oracle's guide to JDK 25. A compression library or a database driver that calls `malloc` in its native code won't appear in any category. Neither do most of the files and libraries mapped into the process; in our run they were about 20 MB of the resident size.

There's one more thing NMT can't see, the behavior of the allocator. When native code asks for memory, the C library's `malloc` doesn't go to the operating system each time. On most Linux distributions that library is glibc, and to keep threads from waiting for each other it manages several separate pools, called **glibc malloc arenas**. Each takes memory in larger pieces and keeps what has been freed for later. NMT counts the bytes the JVM requested. It has no category for what the allocator holds on top of that.

On Linux you can list a process's memory regions in `/proc/<pid>/smaps` and pick out the arenas. In our container there were 55 of them, with 111 MB resident, while NMT knew of about 15 MB that the JVM had requested through `malloc`. That accounts for most of the gap. The size is tied to our environment, in particular to a memory setting of the virtual machine that Docker runs in. On your hosts it may be far smaller. Chapter 15 looks at the cause, how to check your own hosts, and what to do about it.

The word "arena" has now appeared in three senses. The `Arena Chunk` line in NMT is spare working memory inside the JVM, mostly from the JIT compilers. `java.lang.foreign.Arena` is the Java class with the closing brace. A malloc arena belongs to the C library, and NMT doesn't know it exists. When a blog post recommends limiting arenas, it means the third.

```mermaid
flowchart TB
  P["Process: resident set size"] --> H["Java heap<br/>limited by -Xmx"]
  P --> N["JVM native memory<br/>visible in NMT"]
  P --> U["Not in NMT"]
  N --> N1["Metaspace, code,<br/>thread stacks, GC data"]
  N --> N2["Direct buffers"]
  U --> U1["malloc arenas,<br/>native libraries,<br/>mapped files"]
```
Figure 1. A map of process memory. The right-hand branch explains why RSS can exceed NMT's committed total.

With the map, the size of a process becomes a sum you can write down:

```
process = heap
        + Metaspace + code cache + thread stacks + GC data
        + direct buffers
        + what malloc holds, native libraries, mapped files
```

Some of these terms have a flag that limits them, and some you can only measure. Turning this sum into a budget that fits a container is the job of Chapter 15.

## Explaining Your Own Gap

Take a service you run, note its `-Xmx` and its RSS, and try to account for the difference in this order:

1. Turn on NMT in a test environment and take a summary under load, after warm-up. Is the heap fully committed? If `-Xms` is lower than `-Xmx`, start from the committed heap.
2. Add up the JVM's lines: Metaspace and class, code, threads, GC. Is any of them larger than in our table for no reason you can think of?
3. Look for direct buffers. The JVM publishes their count and total as the `java.nio` buffer pool MXBeans, and Micrometer as `jvm.buffer.memory.used`. Compare the total with the limit. NMT lists them under `Other`, together with memory that doesn't go through this count, such as that of a confined `Arena`. If `Other` is much larger than the pool, look for a library that allocates that way.
4. Subtract NMT's committed total from RSS. If what's left is more than some tens of megabytes, it belongs to the allocator, to native libraries, or to mapped files. The true share of these can be larger than the difference, because committed memory that was never touched isn't in RSS.
5. Repeat it an hour later, with a baseline. A large value that stays the same is a cost. One that grows is a question for Chapter 13.

### Key Points

- `-Xmx` limits the heap. RSS is what the process costs, and it can be larger than everything the JVM has committed.
- Reserved memory costs next to nothing. Read NMT's `committed` column, and compare it with RSS.
- Direct buffers are freed when their small heap objects are collected. `Pause Full (System.gc())` with a nearly empty heap is their signature.
- `DisableExplicitGC` turns off the safeguard that direct buffers rely on, and `ExitOnOutOfMemoryError` doesn't react when their limit is reached.
- Framework overhead is mostly classes and threads. It lies outside the heap, where a heap graph won't show it.
