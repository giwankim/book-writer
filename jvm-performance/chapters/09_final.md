# Chapter 9. Profiling CPU, Time, and Allocation

In 2010 Todd Mytkowicz and three colleagues gave seven Java benchmarks to four well-known profilers and asked each one for the hottest method. The four agreed on three of the seven programs. On the other four, the method you'd have spent the week on depended on which tool you happened to own.

The study is old (HotSpot 1.6), and the tools have improved. In 2023 Humphrey Burchell and others repeated the exercise with six profilers on HotSpot 17. All six named the same hottest method in 3 of 14 benchmarks, but async-profiler, JDK Flight Recorder, and Honest Profiler agreed with each other in 12 of 14. That is better, though still not good enough to act on a percentage without asking where it came from.

We'll use two of those tools, JDK Flight Recorder (JFR) and async-profiler, on Waybill 1.0. Two questions run through the chapter: which kind of profile answers what you're asking, and what does its 100 percent stand for?

## Choosing a profile for the symptom

A sampling profiler interrupts the program at intervals, writes down the stack it finds, and counts. Everything depends on when it interrupts. A CPU profile takes a sample after a thread has used a certain amount of processor time, so a method that computes shows up and a method that waits does not. A wall-clock profile samples threads at fixed intervals whether they are running or not, so it shows where time passes. An allocation profile samples after a certain number of allocated bytes. (There is a fourth kind, for lock contention, which you'll want when threads queue for a monitor or a `ReentrantLock`.)

The difference is easiest to see in a program that does two things. Ours has eight handler threads. Each request computes 200 arrival estimates and then waits 80 ms for a courier's API, played here by `Thread.sleep`. We profile it twice with async-profiler and give each sample to the first `waybill` method we meet when we walk down from the top of the stack.

| First `waybill` frame | CPU profile | Wall clock, handler threads |
|---|---|---|
| `ListEtaEstimator.estimate` | 98.9% | 15.7% |
| `askCourier` (waiting) | 0.2% | 84.3% |

Both columns are right. If the bill for CPU is too high, the estimator is the place to work, and nothing you do to `askCourier` will help. If the user is waiting too long, the estimator hardly matters. Open a CPU profile to explain slow requests, and you may well optimize the estimator and wonder why nobody noticed.

The wall-clock column needed one more step. A wall-clock profile samples every thread in the process, and most threads in a JVM are idle most of the time. Before we filtered, 75.0% of the samples had no `waybill` frame at all: they were compiler threads, collector threads, and others with nothing to do. The option `-t` splits the profile by thread, and we counted only the eight that handle requests.

```mermaid
flowchart TB
  S["What is the symptom?"]
  A["CPU is busy"]
  B["Slow, but the<br/>CPU is idle"]
  C["GC runs often"]
  A1["CPU profile"]
  B1["Wall-clock profile,<br/>request threads only"]
  C1["Allocation profile,<br/>counted in bytes"]
  D["Ask: 100 percent<br/>of what?"]
  S --> A --> A1 --> D
  S --> B --> B1 --> D
  S --> C --> C1 --> D
```
Figure 1. From the symptom to the profile. This is step 2 and step 3 of the diagnostic loop.

## Starting with a flight recording

JFR is part of the JDK, so it is the tool you can count on finding on a production machine. It records events into a ring of buffers inside the JVM: collections, sampled stacks, sampled allocations, compilations, and many others. You can start it on a running process and look at the file without a graphical tool.

```
jcmd <pid> JFR.start name=page settings=profile duration=60s \
    filename=page.jfr
jfr view --width 78 gc-pauses page.jfr
jfr view --width 78 allocation-by-class page.jfr
jfr view --width 78 hot-methods page.jfr
```

The recording is written when the 60 seconds are over, into the working directory of the process you're recording.

Two sets of settings come with the JDK. In JDK 25, `default` samples running Java threads every 20 ms and takes up to 150 allocation samples a second. `profile` halves the interval and doubles the allocation samples. Use `profile` for a minute when you're investigating, and `default` for a recording that stays on.

The three views below come from Waybill 1.0 under the usual 1,000 requests per second, recorded with `default`. The first is the summary of the pauses.

```
GC Pauses
Total Pause Time: 174 ms
Number of Pauses: 58
Median Pause Time: 1.69 ms
P99 Pause Time: 9.54 ms
Maximum Pause Time: 9.54 ms
```

Read the total first, against the length of the recording. This one covers about 42 seconds, so the application stood still for 0.4 percent of it. Then compare the maximum with the latency you promised. A bad version of this screen has a total of several percent, or a maximum in the hundreds of milliseconds far away from the median, which usually means that a different kind of pause is hiding among the ordinary ones. One caution about this file: we started the recording together with the JVM, so it includes loading 200,000 parcels and warming up. Don't compare it with the 26 pauses on Chapter 1's scoreboard, which counts only the 30 measured seconds.

```
                             Allocation by Class

Object Type                                               Allocation Pressure
--------------------------------------------------------- -------------------
java.lang.Object[]                                                     25.61%
byte[]                                                                 25.16%
java.lang.Integer                                                      15.58%
...
```

`byte[]` and `Object[]` are near the top of almost every such list, because they are what strings and collections are made of. The row worth stopping at is the third. Waybill keeps no lists of numbers in its domain model, yet a sixth of the sampled allocation is boxed integers. Somebody is turning an `int[]` into objects. Leave the lower rows alone: in two identical runs `HashMap$Node[]` was 10.2% once and 0.8% the other time.

```
                      Java Methods that Execute the Most

Method                                                        Samples Percent
------------------------------------------------------------- ------- -------
java.util.ComparableTimSort.binarySort(...)                        53  15.77%
java.lang.Integer.compare(int, int)                                28   8.33%
java.util.ComparableTimSort.mergeLo(int, int, int, int)            25   7.44%
java.util.ComparableTimSort.mergeHi(int, int, int, int)            24   7.14%
kotlin.collections.ArraysKt___ArraysKt.toList(int[])               24   7.14%
...
```

Here the second column matters more than the third. The whole view rests on 336 samples, so a row with five would be noise. What the rows say together is clear enough: the service spends its Java time sorting, and it sorts `Integer` objects. The view shows the method at the top of each stack and leaves out who called it, which is why no `waybill` name appears. To find the caller we need the stacks.

## Reading a flame graph

async-profiler is a separate download that attaches to a running JVM on Linux and macOS. It draws the stacks as a flame graph.

```
asprof -e cpu -d 30 -f cpu.html <pid>
asprof -e wall -t -i 50ms -d 30 -f wall.html <pid>
asprof -e alloc -d 30 -f alloc.html <pid>
asprof -e cpu -d 30 -o collapsed -f cpu.collapsed <pid>
```

The first three write HTML pages. The last writes text, one line per distinct stack with its count, which is easy to filter with the tools you already have.

![Figure 2. CPU profile of Waybill 1.0 under load, 719 samples. Redrawn for the page: thread-pool and HTTP plumbing frames and anything under 0.4 percent are left out. The widths are the real sample counts.](images/ch09-flame-graph.png){alt="Flame graph of Waybill 1.0. The widest tower, 44 percent of the samples, is ListEtaEstimator.estimate, and nearly all of it is sorting."}

Each box is a method. The box below it is its caller, the boxes above it are what it called, and its width is the share of samples in which it was on the stack. Start at the bottom and look for the widest tower. In Figure 2 that is `Routes.trackingPage` on the right, with 46 percent of the samples. Climb it, and at each level ask where the width goes. Almost all of it passes through `ListEtaEstimator.estimate`, which has 44 percent, and from there into `CollectionsKt.sorted` with 39 percent. So nearly nine tenths of the estimate is sorting.

Then look at the top edges. A box with nothing above it was running its own code when the sample was taken. A wide flat top is a method that is expensive in itself. A tower that splits into many thin columns has its cost spread over many callees, and the place to act is lower down, at the method that asked for all of it. Here that is `estimate`: nobody is going to make the JDK's sort much faster, but we can stop sorting a thousand objects to answer with two numbers.

The gray and pale towers on the left deserve a look too. About a fifth of the samples are JVM threads, most of them the collector's. The two towers that end in `kevent` belong to the thread in the HTTP server that waits for sockets. They are probably wider than they should be. On macOS async-profiler's CPU mode uses a timer whose signals, according to its own documentation, "are often biased towards system calls."

### The horizontal axis is not time

It is natural to read a graph from left to right as a sequence. A flame graph has none. To check this on a case where we know the answer, we ran a program that sorts for four seconds, parses scans for four seconds, and sorts again for four, and profiled ten seconds of it.

The graph has one box for sorting, at 56.0 percent, and one for parsing, at 35.9 percent, and parsing stands on the left. The two separate stretches of sorting were merged because their stacks are the same, and `parseScan` comes before `sortTrips` because p comes before s. Position tells you nothing, and neither does the distance between two boxes. If your question is about when something happened, you need a tool that keeps timestamps, and JFR events do.

## 100 percent of what?

Now we put the two tools side by side. For 22 seconds both watched the same run of Waybill 1.0, and we counted the first `waybill` frame in each sample.

| First `waybill` frame | JFR | async-profiler |
|---|---|---|
| `ListEtaEstimator.estimate` | 69.6% | 44.2% |
| `BufferedManifestExporter`, both frames | 14.1% | 0.3% |
| `Routes.lambda$guard$0` (writes the response) | 0.0% | 5.1% |
| no `waybill` frame | 4.5% | 46.9% |
| samples | 313 | 719 |

They agree on the largest item and disagree wildly on how large it is. The row without a `waybill` frame explains most of it. The `hot-methods` view is built on `jdk.ExecutionSample`, and the text of JEP 509 says what that event covers: "It only samples threads that are currently executing Java code and not native code called from Java code." Collector threads, compiler threads, and system calls aren't in its 100 percent. async-profiler samples CPU use of the whole process, so they are in its. Leave out the samples without a `waybill` frame on both sides, and the two figures for the estimator become 73 and 83 percent, which no longer looks like a contradiction. The exporter's row stays far apart even then, and we don't know why.

So the correct reading of the JFR figure is "70 percent of the samples taken in Java code." It is not 70 percent of the service's CPU, and nobody should promise a manager that much back. For that question async-profiler's denominator is the useful one, with a margin. In a second run on the same laptop it gave 29 percent instead of 44, and we don't know why the two runs differ so much. "Between about 30 and 45 percent" is what we can say.

A profile makes a prediction, and predictions can be checked. If the estimator uses between 30 and 45 percent of the CPU, a version that needs far less should lower the bill by nearly that much. Mytkowicz and his coauthors call a profile *actionable* when changing the hot method changes the run time as the profile predicted, and it is the best test there is, because it needs no knowledge of how the profiler works. Chapter 11 replaces the estimator, together with the page renderer, and the CPU for 30 seconds of load falls from 7.4 to 5.1 seconds, a little under a third. In most of our other pairs of runs the drop was nearer a quarter. The renderer has a part in the saving, and the new estimator still has to sort, so this doesn't measure the old one's share exactly. But it agrees with the low end of async-profiler's range, and it is far from what 70 percent would have promised.

JDK 25 also has an experimental sampler that counts CPU time, `jdk.CPUTimeSample`. It is for Linux only and off by default, and it attributes the time spent in native code to the Java method that called it.

## Allocation profiles rank bytes

Allocation profilers have a denominator too, and it is bytes. We wrote a program whose allocations we know exactly. In each round it makes 1,000 small records of 24 bytes, 20 arrays of 4,016 bytes, and one array of 200,016 bytes.

| | Share of objects | Share of bytes | JFR | async-profiler |
|---|---|---|---|---|
| `Tick` (24 B) | 97.9% | 7.9% | 9.4% | 8.9% |
| `int[]` (4,016 B) | 2.0% | 26.4% | 35.5% | 29.7% |
| `byte[]` (200,016 B) | 0.1% | 65.7% | 55.1% | 61.5% |

The rankings by count and by bytes are exact opposites, and both tools follow the bytes, with an error of up to about ten points. The method that creates 98 percent of the objects comes last.

Usually bytes are what you want. The young generation fills by bytes, so the number of collections depends on them. But some costs go with the number of objects: each one has a header to write and a constructor to run. If you suspect a crowd of small objects, divide: async-profiler attributed 29.5 billion bytes to `Tick`, and at 24 bytes each that is 1.23 billion objects in 12 seconds. The program really made about 1.25 billion in that time. The division works because we know the size of a `Tick`, which is what Chapter 2 was for. Don't take the count from the profiler's `samples` column. It is the bytes divided by the sampling interval.

## Finding your own code in a deep stack

Waybill's stacks are short because there is little below our code. In a framework the picture is different, so here is the same question asked of the Spring Boot edition, release 1.0. The stack responsible for the most allocated bytes is 61 frames deep:

```
asprof -e alloc: the stack with the most bytes, by layer
   4 waybill
   4 Kotlin reflection
  20 Spring
  24 Tomcat
  10 JDK
waybill frames, counted from the bottom:
  57: waybill/spring/ParcelController.page
  58: waybill/spring/ParcelService.trackingPage
  59: waybill/spring/ParcelService.eta
  60: waybill/eta/ListEtaEstimator.estimate
```

(The layers add up to 62 because async-profiler puts the allocated class on top as one more frame.)

If you open the flame graph of such a service, you see Tomcat for most of the height of the screen and may conclude that Tomcat is the problem. JFR's `allocation-by-site` view goes wrong in the other direction. Its top eight rows are all JDK methods, led by `Integer.valueOf` with 32 percent, which is correct and still doesn't tell you where to go.

Counting by the first frame in our own package settles it:

| First `waybill` frame | Share of bytes |
|---|---|
| `ListEtaEstimator.estimate` | 45% |
| manifest export (three methods) | 38% |
| no `waybill` frame | 11% |
| everything else | 6% |

The framework fills the picture, but our own code asks for the bytes. Only about a ninth of them come from stacks we don't appear in.

async-profiler can apply the filter while it records: `-I 'waybill/*'` keeps only the stacks that contain a matching frame. It makes a readable graph, and it changes the denominator again. The estimator goes from 45 to 51 percent without allocating one byte more. A package filter also keeps the framework's work that your code caused, such as the cache interceptor wrapped around one of your methods, and it drops what the framework does around your code. Look at the unfiltered total once before you start to filter.

## Where profiles mislead

### Samples taken at convenient places

Mytkowicz and his coauthors found one cause behind the disagreements of 2010. A fair profiler, they write, "should sample all points in a program run with equal probability." The four they tested could look at a thread only when it reached a safepoint, one of the places from Chapter 6 where compiled code checks whether it should stop. Compilers move and remove those checks as they optimize, so samples piled up where a check was left instead of where the time went. This is called *safepoint bias*.

async-profiler doesn't wait for safepoints. JFR's sampler was redesigned in JDK 25, and the author of that redesign is careful about what it achieves: "Our new approach does not entirely avoid safepoint bias" (JEP 518).

### Inlined code and the wrong name

After inlining, one piece of machine code contains several methods, and the profiler needs a map from addresses back to source. By default the compiler records that map mainly at safepoints, and a sample that falls in between goes to a nearby place that is on record. The program below has one hot method that gets inlined into a loop.

```java
// InlinedHotSpot.java
static long invoice(long[] ids, int[] grams) {
    long total = 0;
    for (int i = 0; i < ids.length; i++) {
        total += postage(grams[i]);
        total += checkDigit(ids[i]);
    }
    return total;
}
```

We recorded it with JFR twice, without and with `-XX:+DebugNonSafepoints`, the option that makes the compiler write a denser map.

| `hot-methods` | Without the option | With the option |
|---|---|---|
| `invoice` | 99.85% | 9.86% |
| `checkDigit` | not listed | 89.52% |
| `postage` | not listed | 0.39% |

Without it the profile accuses the caller. You'd study the loop in `invoice` and never open `checkDigit`. We built this program to show the effect, and most code won't be hit so hard. But Burchell and Stefan Marr reported something similar in 2025 for real benchmarks, on JDK 21 with the Graal compiler: without the option, JFR found 7 of 12 methods they had slowed down on purpose. The option is off by default in both JDK 25 and JDK 27, so all our settings since Chapter 1 include it:

```
-XX:+UnlockDiagnosticVMOptions -XX:+DebugNonSafepoints
```

Set it when the JVM starts. async-profiler requests the same information when it attaches, but that can't help the methods that were compiled earlier.

When the decision is expensive, ask a second tool. Running the same one twice is no substitute: JProfiler was among the most consistent with itself in the 2023 study and the least accurate in the 2025 one.

## What it costs to keep watching

The most useful recording is the one that was already running when the incident began. A bounded one takes a single option:

```
-XX:StartFlightRecording=filename=app.jfr,settings=default,\
maxsize=250m,maxage=1h
```

(Write it on one line.) The file stays empty until the JVM exits. To look at the recording during an incident, copy it out with `jcmd <pid> JFR.dump filename=incident.jfr`.

Oracle's troubleshooting guide says the overhead is "very low, less than 1%," without saying under what conditions. We wanted to check that on Waybill's page code, and our first attempt is worth describing because it failed.

We started one JVM without JFR and one with it, and counted pages rendered per second. The JVM with JFR was faster. We repeated it in a different order, and it was faster again. Both times we had also started a third JVM with JFR on and every event switched off, so that it recorded nothing, and that JVM was the fastest of all: more than 49,000 pages per second against fewer than 39,000 without JFR. A recorder that records nothing can't be what we were measuring. Starting the JVM with JFR changes something else about the run, and we don't know what. It is the bias of Chapter 8 in our own data.

So we changed the design. One JVM, already warm, with recordings switched on and off every four seconds, each stretch compared with its neighbors:

```
off           38,654 pages/s
JFR default   38,680 pages/s
off           38,692 pages/s
JFR profile   38,130 pages/s
off           38,700 pages/s
JFR default   38,515 pages/s
off           38,633 pages/s
JFR profile   38,511 pages/s
...
```

This is the quietest of five runs. Over all five, the median change was minus 0.5 percent for `default` and the same for `profile`, about the size of the difference between two stretches with JFR off. That is consistent with Oracle's sentence without proving it, and it covers one CPU-bound loop. Our advice is to keep a bounded `default` recording on and to measure it once under your own load. In a small container, also give it room in the memory budget. Chapter 15 has a run where it had none.

For native memory tracking (NMT) we can say less. It can't be switched on in a running JVM, so the better design isn't available, and two identical fresh JVMs already differed by up to 7 percent. Oracle's guide states a "5% -10% performance overhead." Andrei Pangin, the author of async-profiler, called that "definitely a large overestimation" in 2022. We couldn't show a cost, and we couldn't show there is none. The `summary` level stays on in our settings because Chapter 7 showed what it is worth.

### Key Points

- Pick the profile by the symptom: CPU for a busy processor, wall clock on the request threads for slow requests, allocation for frequent collections.
- Before you quote a percentage, find out what the 100 percent contains. JFR's `hot-methods` counts samples in Java code; async-profiler's CPU mode counts the whole process.
- Allocation profiles rank by bytes. Divide by the object size when the number of objects is what matters.
- In a framework, count by the first frame from your own package.
- Turn on `DebugNonSafepoints`, use a second tool for expensive decisions, and check that the fix returned what the profile predicted.

Waybill 1.0 has now given us two leads. One is this chapter's tower of sorting, which turns a list of travel times into two numbers. The other was on the first scoreboard: 200 MB still in the heap after every collection, for 10 MB of data. The heap comes first, because Chapter 4's curve says every later collection gets cheaper when there is less to keep.
