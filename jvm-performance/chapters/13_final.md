# Chapter 13. Class Loader and Native Memory Leaks

The two leaks of Chapter 12 are gone. The heap after GC settles where you predicted, the alert on it has been quiet since. Then the process dies anyway. The last heap figure in the log is unremarkable, and either the JVM reports `OutOfMemoryError: Metaspace` or the operating system kills it and your own logs say nothing at all.

The heap was fine, and something else in the process grew. In Chapter 12 a memory leak was memory that is reachable, no longer needed, and growing. That definition relies on a collector that walks the heap and frees whatever nobody reaches. Outside the heap no collector walks anything. A **native memory leak** is memory that nobody is going to free: its owner forgot, or its owner is a small dead object that no collection has come around to find.

## Four Places to Look

When the resident set size climbs, there are four places the growth can be. Visit them in a fixed order, cheapest check first.

```mermaid
flowchart TB
  A["RSS keeps growing"] --> B["Heap after GC<br/>rising?"]
  B -->|"yes"| B1["Heap leak<br/>(Chapter 12)"]
  B -->|"no"| C["Metaspace and<br/>class count rising?"]
  C -->|"yes"| C1["Class loader leak"]
  C -->|"no"| D["Another NMT<br/>category rising?"]
  D -->|"yes"| D1["Threads, code,<br/>direct buffers"]
  D -->|"no"| E["Native memory<br/>NMT can't see"]
```
Figure 1. Four places to look when resident memory grows.

The first check is the GC log or the metric you set up in Chapter 12. The second is `jcmd <pid> VM.metaspace`. The third is the native memory tracking comparison from Chapter 7: take a baseline, wait, and ask for `summary.diff`. Only when all three stay flat while RSS goes on growing do you need an allocation profiler for native code. In the diagnostic loop this is all step 2, *place it*.

A team at GOV.UK Verify published a walk down this path in 2015. "Java memory growth is outside the heap and can go as large as 3.5G before it causes an Out-Of-Memory and gets killed by the Linux kernel," they wrote. They worked inward from the heap and ended by profiling the allocator itself, using jemalloc. That profile put 43.4 percent of the process, 1.02 GB, under one method: `java.util.zip.Inflater.inflateBytes`. The service was serving static files out of a compressed jar.

Waybill 1.3 has one leak in the second box and one in the fourth.

## A Leak of Class Loaders

Each courier supplies an adapter, a small jar that knows how to build and sign that courier's tracking links. Waybill can replace an adapter without a restart: `POST /couriers` loads the new jar in its own class loader and drops the old one. The adapter for the courier Roadrunner looks harmless.

```java
// waybill/plugin/RoadrunnerAdapter.java
public final class RoadrunnerAdapter implements CourierAdapter {
    private static final ThreadLocal<LinkSigner> SIGNER =
            ThreadLocal.withInitial(LinkSigner::new);
    // ...
    @Override
    public String trackingUrl(String trackingId) {
        return "https://roadrunner.example/t/" + trackingId
                + "?sig=" + SIGNER.get().sign(trackingId);
    }
}
```

`LinkSigner` holds a SHA-256 digest, which isn't thread-safe, so the author gave each thread its own. That's the textbook use of `ThreadLocal`, and in an application that's loaded once it costs one small object per thread.

To see what it costs when the adapter is replaced, we use a program that does nothing but reload it. Four platform threads serve one request after each reload. Metaspace is capped at 64 MB so that the end comes quickly.

```
reloads  classes  unloaded  metaspace MB
   1000     4279         0           9.0
   2000     7371         0          15.6
   3000    10374         0          22.1
   4000    13376         0          28.5
   5000    16376         0          35.0
   6000    19377         0          41.4
java.lang.OutOfMemoryError: Metaspace
Dumping heap to out/P40/dumps/java_pid27082.hprof ...
Heap dump file created [78533695 bytes in 0.088 secs]
Terminating due to java.lang.OutOfMemoryError: Metaspace
```

Read the `unloaded` column first. Every reload adds three classes, which is expected, and not one class is ever given back, which isn't. As Chapter 7 explained, Metaspace belongs to class loaders. Thomas Stüfe, who wrote the current Metaspace allocator, put the rule in one sentence in 2019: "It is only released when that class loader itself is unloaded, not before." So a column of zeros means that no loader has died.

The last row deserves a second look too. The program failed with a little over 41 MB in use, under a limit of 64. The limit applies to *committed* memory, and every loader owns chunks that it doesn't fill. Here each loader held 10,240 bytes of chunks for 6,776 bytes of metadata.

Without the flag there's no such error. Apart from the 1 GB class space, Metaspace is unlimited by default, so the same leak would most likely have gone on taking native memory until something outside the JVM objected. A cap gives the failure a name, which is why we set one in Chapter 15.

### Counting Loaders and Finding the Path

In production a handful of reloads is enough, if you count the right thing. After 1,000 reloads and a full GC, `jcmd <pid> VM.classloaders` prints the tree of loaders:

```
+-- <bootstrap>
      |     
      +-- "platform", jdk.internal.loader.ClassLoaders$PlatformClassLoader
            |     
            +-- "app", jdk.internal.loader.ClassLoaders$AppClassLoader
                  |     
                  +-- java.net.URLClassLoader (+ 999 more)
```

One adapter is in use and, says the last line, 1,000 loaders are alive. In a healthy process that number matches the plug-ins or web applications you actually have.

To learn what holds them, take a heap dump. The classes live in Metaspace, but the loader is an ordinary heap object, so the tools of Chapter 12 apply. MAT's "Duplicate Classes" query shows `LinkSigner` loaded 1,000 times, and the path from one of those loaders to a GC root reads like this (object addresses removed):

```
java.net.URLClassLoader
|- <classloader> class waybill.plugin.LinkSigner
|  |- <class> waybill.plugin.LinkSigner
|  |  |- value java.lang.ThreadLocal$ThreadLocalMap$Entry
|  |  |  |- [276] java.lang.ThreadLocal$ThreadLocalMap$Entry[512]
|  |  |  |  |- table java.lang.ThreadLocal$ThreadLocalMap
|  |  |  |  |  |- threadLocals java.lang.Thread  pool-1-thread-2 Thread
```

Each line is held by the one below it, so read from the bottom. A pool thread that never ends has a map of its thread-locals. One entry's value is a `LinkSigner`. An object keeps its class alive, a class keeps its loader alive, and a loader keeps every class it ever defined. One small forgotten object holds on to the entire previous version of the adapter.

The other usual holders have the same shape: a JDBC driver that registered itself, a thread the plug-in started and never stopped, a static cache in the parent that has the plug-in's classes as keys.

### Which Line Fixes It

Release 1.4 changes two things. The new adapter removes its value after every use, and the courier loader closes the `URLClassLoader` it retires.

```java
// waybill/plugin/TidyRoadrunnerAdapter.java
        try {
            return "https://roadrunner.example/t/" + trackingId
                    + "?sig=" + SIGNER.get().sign(trackingId);
        } finally {
            SIGNER.remove();
        }
```

With both in place the program finishes all 20,000 reloads. Metaspace swings between about 9 and 30 MB, and by the end 50,799 classes have been unloaded. That's bounded rather than flat: dead loaders pile up until a collection unloads them, so a count taken at a random moment can look alarming. Over the first 3,000 reloads the two versions print the same numbers, near enough. Always count after a GC.

Two changes went in together, which breaks our own rule about changing one thing. So we also ran each alone, once:

| Loaders closed | Value removed | Outcome |
|---|---|---|
| no | no | dies after 6,000-odd reloads |
| yes | no | dies after 6,000-odd reloads |
| no | yes | alive at 12,000, 27,150 classes unloaded |
| yes | yes | finishes 20,000 |

Closing the loader does nothing for the leak. With only `close()`, not a single class was unloaded, and Metaspace followed the original's numbers to within half a megabyte. The name of the method invites the mistake. What `close()` releases is the jar file the loader has open, which is worth doing for its own sake. Memory comes back when the last reference goes, and that reference was in the thread. Write "fixed by closing the class loader" in the ticket, and the next plug-in author will copy the wrong line.

## The Same Leak on Tomcat's Threads

In the Spring Boot edition the adapter is the same and the thread belongs to Tomcat. Request threads return to the pool with their thread-locals. We ran 1.3 under the usual load, replacing the adapter once a second, and counted courier loaders after a forced full GC.

| Uptime | 1.3 | 1.3, virtual threads | 1.4 |
|---|---|---|---|
| 28 s | 26 loaders | 1 | 2 |
| 33 s | 32 | 1 | 1 |
| 38–39 s | 37 | 1 | 1 |

There is no error in this run. Three classes per loader come nowhere near the 160 MB of Metaspace we allowed, so the count is the evidence. In the dump, the path ends at `http-nio-8080-exec-16`, one of Tomcat's request threads.

Note what `remove()` can't do. As Chris Vest pointed out in a 2014 discussion of the same kind of leak around the HikariCP connection pool, "`ThreadLocal#remove()` only removes the value for the calling thread, not all threads." The reload endpoint can't clean up for the others, so in 1.4 each thread clears its own value, on every call.

Virtual threads bring the count down to one as well. Each request then has its own thread, and the value dies with it. The adapter is no better than it was; it has only lost the long-lived thread that made the mistake expensive. The prices differ too. Creating a signer for each use, as 1.4 does, adds about 270 B to a tracking page. Virtual threads add about 1,000 B to a page and some 750 B even to a scan, which never touches the adapter. Choose virtual threads for concurrency reasons, and fix the adapter regardless.

The number of classes can also grow while the loaders stay put. Anything that generates classes at run time, such as proxies and script engines, can add to a loader that never dies. A report against Spring Boot 4.2.0 in December 2026 (issue 53194) described new `$$SpringCGLIB$$N` classes for every new application context, usually defined in the application class loader, "so they are never unloaded." Watch the class count as well as the loader count.

## Memory That NMT Can't See

The second leak of 1.3 sits in the code that compresses manifests for the archive.

```java
// waybill/manifest/ManifestArchiver.java
    public byte[] compress(byte[] csv) {
        var deflater = new Deflater();
        deflater.setInput(csv);
        deflater.finish();
        // ...
        return out.toByteArray();
    }
```

`Deflater` is a thin Java object in front of zlib, a C library that keeps its working state in memory it gets from `malloc`. Nobody calls `end()` or `close()` here. The JDK has a safety net for that, the cleaner from Chapter 4: once a collection finds the `Deflater` dead, its cleaner frees the native part. But the net is only as prompt as the garbage collector, and the collector runs when the *heap* needs it.

So we wrote a program with a quiet heap. It compresses 3,000 manifests of 3.4 KB each on Linux, with 512 MB of heap and almost nothing else to do.

```
manifests  heap MB  RSS MB
        0        5      86
      500       10     219
     1000       16     353
     1500       20     485
     2000       25     617
     2500       30     749
     3000       34     881
```

The heap holds 34 MB, and the process holds 881. In all that time there wasn't a single garbage collection: 30 MB of new objects in a 512 MB heap is no reason to start one.

Now ask native memory tracking what changed between manifest 500 and manifest 3,000:

```
Total: reserved=1960MB -1MB, committed=600MB -1MB
malloc=22MB -1MB #13971 +164
```

RSS rose by 662 MB in that window and NMT reports a change of minus one. Compare the *changes*, by the way, and don't subtract one total from the other: NMT's 600 MB contains the whole 512 MB heap, most of which was committed and never touched. Oracle's guide explains the flat line: "NMT tracks only the memory that the JVM or HotSpot VM uses, not the user's native memory." zlib's memory is requested by the JDK's own `libzip`, which is outside HotSpot and so isn't counted.

We're in the fourth box, then, and a profiler that hooks `malloc` and `free` can name the owner. async-profiler does this with its `nativemem` event. Record to a JFR file, then ask the converter for what was allocated and never freed:

```
asprof -e nativemem --nativemem 512k -f native.jfr <pid>
jfrconv --total --nativemem --leak native.jfr leak.html
```

Without `-d` and a number of seconds, the recording lasts one minute, and it knows only allocations made while it runs, so give a slow leak more time. We attached the profiler at startup and recorded every allocation. For the 3,000 manifests, the report comes down to one stack, with the innermost frame at the top:

```
never freed: 768.9 MB, through our code: 768.0 MB

767.1 MB
  malloc_hook
  deflateInit2_
  Java_java_util_zip_Deflater_init
  ...
  java/util/zip/Deflater.<init>_[i]
  waybill/manifest/ManifestArchiver.compress_[1]
  ...
```

Go down the frames until you reach a name of your own. Here it's `ManifestArchiver.compress`, and the arithmetic agrees: 767 MB over 3,000 calls is about 268,000 bytes per `Deflater`, held by a Java object too small to notice. If the report had come out small while RSS kept climbing, the memory would most likely have been freed already, and the allocator would be the next suspect.

The fix in 1.4 is one line, `try (var deflater = new Deflater())`, which JDK 25 accepts because `Deflater` is `AutoCloseable` from that version on. (Before it, call `end()` in a `finally` block.) The same 3,000 manifests now end at 115 MB, and the profiler finds 1.5 MB never freed.

### When This Leak Hides

Whether you'd ever see this leak depends on how busy your heap is. When we compress blocks of 64 KB, close to what the real archive job handles, the same leaking code allocates enough heap to trigger a young collection after about 1,900 manifests. The collection finds the dead `Deflater` objects, the cleaners run, and RSS stays at 615 MB from there on. A service that collects every few seconds may hide the bug indefinitely. The programs that suffer are quiet batch jobs that compress and do little else.

## Leak, or Memory the Allocator Kept?

RSS can also grow without any leak. When native code calls `free`, glibc, the C library in most Linux images, often keeps the memory for later instead of returning it to the system. Pieces of it end up scattered between blocks still in use. That's **fragmentation**, and from the outside it looks the same as a leak.

`jcmd <pid> System.trim_native_heap` asks glibc to return what it can, and a careful sequence of trims and collections tells the cases apart. We ran it right after the 3,000th manifest of release 1.3:

```
at 3,000            881 MB
after a trim        880 MB
after a full GC     850 MB
after another trim  149 MB
```

The first trim returns 1 MB. Free memory hoarded by the allocator would have come back here, so this memory still had an owner. The full GC comes next. It finds the dead `Deflater` objects, their cleaners call `free`, and RSS barely moves, because glibc keeps what it receives. (This third figure varied between runs, from 786 to 850 MB.) The second trim then returns 701 MB. The memory was owned by garbage the whole time. Either command alone would have told you that it doesn't help. The sequence separates three cases:

| What brings RSS down | What you have |
|---|---|
| the first trim | free memory the allocator kept |
| a full GC, then a trim | native memory owned by dead Java objects |
| neither | most likely a live owner: profile with `nativemem` |

`GC.run` stops the application, so do this on an instance that's out of rotation. And the trim command works only on Linux with glibc.

The first row is a real and common case. LinkedIn's Venice team described in 2021 how nodes ran out of memory when they were left running for a few weeks, while neither NMT nor a jemalloc profile showed a leak. The cause was how glibc handled the allocation pattern of RocksDB. "When we used jemalloc, the problem went away," Zac Policzer wrote. "Resident Memory was no longer perpetually increasing and remained stable." Others keep glibc and limit the number of its malloc arenas, which we met in Chapter 7, with the environment variable `MALLOC_ARENA_MAX`. A 2017 issue in the Presto project reports that this ended a cluster's out-of-memory failures.

Hold off on that variable until you've been through the steps above. In 2016 Lari Hotari, who had earlier recommended an arena limit on Stack Overflow, added a warning: "It's also possible that there is a native memory leak. A common problem is native memory leaks caused by not closing a ZipInputStream/GZIPInputStream." A limit on arenas slows a leak down and makes it harder to recognize. First rule the leak out, then decide about the allocator, which we do with numbers in Chapter 15.

## Who Lets Go of These Bytes?

Both bugs of this chapter would have been caught by a question in code review. The signer in the thread-local and the state inside zlib were each created by a line that looked complete, and nobody had written down when either should go away. On the heap you can often afford that, because the collector works it out.

So for every allocation outside the heap, and for everything you put into a thread you don't own, ask who will let go of it, and when. "The `finally` block, at the end of this call" is a good answer. "The cleaner, whenever the heap next fills up" is a poor one, and it cost this chapter 767 MB. If the honest answer is that nobody knows, you've found the place where your process will grow.
