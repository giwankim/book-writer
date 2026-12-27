# Chapter 8. Measuring Performance

Say your dashboard shows a p99 of 40 ms, and it has been green all week. Then a customer writes that the tracking page took several seconds, more than once, and sends screenshots. You look at the graph again. It hasn't changed. One of you must be wrong, and it's easy to suspect the customer's network.

Both can be right. A percentile is computed from the requests that were measured, and it's possible to measure tens of thousands of requests while leaving out exactly the ones that suffered. The same thing happens on a smaller scale with benchmarks, where a number can be precise to the third decimal and describe work that the compiler removed. The rest of this book changes code and settings and claims that things got better. Before we do that, we need to know which numbers deserve belief.

## What an Average Leaves Out

Imagine a service that answers in 0.4 ms, except that 4% of its requests get caught behind a pause and wait 100 ms on average. The mean is about 4.4 ms. No request took 4.4 ms. The typical one was ten times faster and the unlucky ones more than twenty times slower, and from the mean you can't tell that there were two groups.

A **percentile** keeps them apart. A p99 of 100 ms says that 99% of requests took at most that long, and it leaves open how bad the last 1% was. That's why we print several: p50 for the usual case, p99 and p99.9 for the tail, and the maximum. A percentile also needs enough requests behind it. The p99.9 of 1,000 requests is a statement about one request.

A tail of one percent sounds negligible until you count how often a user meets it. If a page is assembled from 100 calls to servers, and each call has a 1% chance of taking longer than a second, then 1 − 0.99^100, or 63%, of the pages take longer than a second. That's arithmetic, with the assumption that the calls are independent. Jeffrey Dean and Luiz André Barroso also reported a measurement from a Google service in "The Tail at Scale" (2013): the p99 of a single server was 10 ms, and the p99 for all of the servers of one request to finish was 140 ms. The slowest calls set the pace of the page, so for a service at the bottom of such a tree the p99 is nearly the everyday case.

## The Requests Nobody Sent

Now to the dashboard and the customer. We can reproduce the disagreement. We start Waybill 1.0 and freeze the whole process for 200 ms every five seconds, using a signal from outside, for 30 seconds. That gives six pauses of known length, which a good measurement should find. (The server runs with `-Xmx512m` and otherwise default flags; the pauses that matter here are the ones we add.)

We measure with two load generators that send the same mix of requests at nearly the same rate. The first is a **closed loop**. It has ten clients, and each one sends a request, waits for the answer, thinks for 10 ms, and sends the next. Many load tools work this way by default. The second is an **open loop**. It has a timetable with a request due every 1.25 ms, 800 per second, and it measures each request from the time it was *due*. If the server or all connections are busy, the request waits in line and the clock is already running. All times are in milliseconds:

| | p50 | p99 | p99.9 | max |
|---|---|---|---|---|
| Closed loop, no pauses | 0.52 | 4.05 | 8.00 | 12.81 |
| Closed loop, pauses | 0.47 | **4.23** | 213.63 | 220.93 |
| Open loop, no pauses | 0.32 | 2.52 | 5.37 | 9.11 |
| Open loop, pauses | 0.31 | **165.12** | 208.13 | 218.75 |

By the closed loop's p99 the pauses might as well not exist. The open loop says that one request in a hundred waited more than 165 ms. It was the same server with the same pauses.

You can check with pencil and paper who is right. The server stands still for 200 ms out of every 5 seconds, which is 4% of the time. Requests arrive evenly, so 4% of them arrive during a pause: 160 in each, 960 of 24,000 in all. They wait anything between 200 ms, if they arrived at the beginning of the pause, and nothing, if they arrived at its end. The slowest quarter of these 960 waited more than about 150 ms, and a quarter of 4% is 1% of all requests. A p99 of 150 ms or a bit more is what this server really delivers.

```mermaid
flowchart TB
  S["Server stops for 200 ms"] --> C["Closed loop:<br/>10 clients, each waiting<br/>for its one answer"]
  S --> O["Open loop:<br/>160 requests come due<br/>and are timed from then"]
  C --> C2["10 slow samples<br/>per pause"]
  O --> O2["160 slow samples<br/>per pause"]
```
Figure 1. The same pause seen by two load generators. The closed loop stops asking while the server can't answer.

What happened to the 160 requests in the closed loop? All but ten were never sent. When the server froze, each of the ten clients had at most one request on its way, waited for the answer, and asked nothing in the meantime. Each pause therefore left ten slow samples, 60 of 23,270 in total, or 0.26%. That's too few for a p99 to notice. It isn't invisible everywhere, since the p99.9 and the maximum in the table do show the pauses. But p99 is what many dashboards and service agreements look at.

Gil Tene named this effect **coordinated omission**. Leaving out samples is harmless if they're left out at random. Here the load generator leaves them out exactly when the server is slow, because it has coordinated itself with the server by waiting.

Your production monitoring can have the same blind spot. A timer inside the service starts when a thread picks up the request. While the process is stopped, no thread picks up anything. The requests wait in the operating system's socket queue, and when the timer finally starts, the wait is already over and has gone unrecorded. Kirk Pepperdine describes this in "Is your reported p99 wrong?" (2023). So 40 ms on the dashboard and seconds for the customer can both be honest numbers, taken at different doors.

What can you do? In load tests, use a tool that sends at a constant rate and measures from the intended start, such as wrk2. In production, also measure from outside, at the load balancer or in the client, and look at how long the JVM was stopped, which the GC and safepoint logs record without any such bias. (They record the JVM's own pauses. A freeze from outside, like the one in our experiment, isn't in them.) There's one exception. If your real clients form a closed loop, like a fixed set of batch workers that each wait for a result, then a closed-loop test describes them correctly.

From here on, **latency** in this book means the time from the moment a request was due. That was already so on the scoreboard in Chapter 1.

## Wrong in the Same Way Every Time

It helps to have separate words for the ways in which a measurement can fail.

**Resolution** is the smallest difference that the instrument can show. `System.nanoTime()` returns nanoseconds but doesn't tick once per nanosecond. In 2014 Shipilëv found, on the Linux machine he used, that "you are unable to get a direct measurement of anything shorter than 30 ns". To measure something faster you have to time many repetitions and divide.

**Precision** is how closely repeated measurements agree. **Accuracy** is how close they are to the truth. When we ran the closed loop above a second time, its p99 was 7 ms instead of 4. The two runs agree well enough, and both are more than twenty times below the 150 ms that we worked out by hand.

That kind of error is called **bias**, and repeating the measurement does nothing against it. Noise averages out, while bias stays and even gains credibility as the results agree. Its sources can be absurdly remote. Mytkowicz and others showed in 2009 that the size of an unused environment variable changed the speed of a program, sometimes by a third. (They worked with C programs, so don't apply their numbers to Java.) Their remedy carries over: vary the things that shouldn't matter, such as the order of the runs, the machine, or the process, and see whether your conclusion survives.

A plainer source of bias is the measuring program itself. In a performance puzzle that Pepperdine published in 2025, most of the time went into reading the input through an unbuffered stream, and hardly any into the algorithm that people were trying to improve. Before you compare two versions of anything, profile the test once and make sure the time is spent in the thing you want to compare.

## Benchmarks That Look Fine

A **microbenchmark** measures a small piece of code on its own, and on the JVM that's surprisingly hard. The compiler from Chapter 6 doesn't know that you want to time a calculation. It knows only that the result isn't used, and that the fastest way to compute an unused result is not to.

JMH, the benchmark harness of the OpenJDK project, exists to deal with this. It starts a separate JVM for the measurement, runs warm-up iterations before it counts anything, times many calls at once, and consumes whatever your method returns, so that the compiler has to produce it. The last point depends on you. Here is the check digit of a tracking number, measured in three ways:

```java
// waybill/bench/BenchmarkTraps.java
static int checkDigit(long id) {
    int sum = 0;
    for (int i = 0; i < 12; i++) {
        int digit = (int) (id % 10);
        sum += i % 2 == 0 ? 3 * digit : digit;
        id /= 10;
    }
    return (10 - sum % 10) % 10;
}

@Benchmark public void digitDropped()  { checkDigit(id); }
@Benchmark public int digitReturned()  { return checkDigit(id); }
@Benchmark public int digitConstant()  { return checkDigit(SAME_ID); }
```

For comparison we did the same with a second calculation, the distance between two hubs, which has no loop, and with an empty method:

| Benchmark | ns/op |
|---|---|
| `empty` | 0.31 |
| `distanceDropped` | 0.34 |
| `distanceReturned` | 3.91 |
| `digitDropped` | 2.88 |
| `digitReturned` | 15.05 |
| `digitConstant` | 13.62 |

Start with the distance. With its result dropped, it costs as much as an empty method. The calculation is gone, and the number is so small that you'd notice. That's why `empty` belongs in the table: it shows what nothing costs on this machine.

`digitDropped` is the dangerous one. It says 2.88 ns, for a loop over twelve digits with divisions. A little fast, perhaps, but nothing about it looks broken. The true cost is five times as much. C2 evidently removed part of the work here and not all of it, so the trap left no trace in the result. If a benchmark returns a zero, you go looking for the mistake. A plausible number goes into the slides.

`digitConstant` warns about the opposite end. Its argument is a `static final`, so the compiler knows the input and could calculate the answer once, at compile time. By default it didn't, as 13.62 ns shows. When we raised a single compiler limit (`-XX:LoopUnrollLimit=1000`), it did, and the benchmark dropped to 0.31 ns. So you can't rely on seeing this trap, and you can't rely on being spared by it. Read inputs from fields of the benchmark's state object, and return or consume every result.

### The Same Code, Another JVM

JMH's other habit that people like to switch off, because it takes time, is running several **forks**, meaning several fresh JVMs one after the other. Here are five forks of a benchmark that renders one small tracking page:

| Fork | ns/op | B/op |
|---|---|---|
| 1 | 161.2 | 1,600 |
| 2 | 162.8 | 1,600 |
| 3 | 166.0 | 1,600 |
| 4 | **177.6** | **1,648** |
| 5 | 164.3 | 1,600 |

Fork 4 wasn't just disturbed by another process. It allocated 48 bytes more for each page, in every one of its iterations, and even its fastest iteration was slower than the average of any other fork. The class file, the machine, and the flags were the same, and the JIT compiler still arrived at different code. (Why the 48 bytes, we haven't found out.) Had we run only this fork, more iterations would have made us more certain of the wrong number. In a second round, all five forks agreed on 1,600 bytes.

Forks *can* differ, then, though often they don't: the five forks of `digitReturned` were within a few tenths of a nanosecond. You find out only by running them. Georges, Buytaert, and Eeckhout made this case in 2007 for whole Java programs, and their advice is still good. Report the mean over several JVM runs with a confidence interval, and if two intervals overlap, don't announce a winner. Look at the single iterations before you average them, too. Barrett and others (2017) found that across seven virtual machines, HotSpot among them, only 30.0–43.5% of the combinations of VM and benchmark reliably warmed up to a steady peak.

The bytes column has another use. `-prof gc` adds B/op to any JMH benchmark, and it's far steadier than time. The averages of the ten forks in the two rounds range from 161 to 178 ns, while nine of the ten agree on the byte. When this book compares two ways of writing the same code, it looks at B/op first and mentions time with caution. The tenth fork is a reminder that even B/op is a result of compilation and isn't fixed by the source.

Even a careful microbenchmark answers a small question. It tells you what a method costs when nothing else is going on. Whether that method matters to your service is a question for the profiler, in the next chapter.

## Rules for the Rest of the Book

When we compare two versions of Waybill from now on, we follow five rules, and we suggest them for your own comparisons too.

1. Write down what was held constant: the request rate and mix, the heap size, the JDK build, the machine. A latency without its load, or a GC cost without its heap size, can't be compared with anything.
2. Send at a constant rate and measure from the due time. Print p50, p99, p99.9, and the maximum.
3. Report CPU time beside elapsed time. A collector or a pool of threads can hide a lot of work on idle cores. Blackburn and others give an example from the DaCapo suite (2025, JDK 21): for the `cassandra` workload with G1, the overhead in elapsed time was below about 10% at twice the minimum heap, and the overhead in CPU time was still 60% at three times the minimum. On a laptop those cores are free. In a container they're your limit.
4. Repeat in new processes, in a different order, and believe a difference only if it points the same way every time.
5. Check the harness first. Make sure that the load generator keeps up, that nothing else is running, and that the benchmark does the work it claims to do.

The scoreboard follows them. We ran all its releases in three rounds, each in another order, and we print one round rather than the best values of all three. In those rounds the allocation rate, the heap after GC, and the number of pauses hardly moved. You can take them at face value. Total pause time and CPU time varied, but always in the same direction between the first release and the last, so we'll describe the direction and leave the exact ratio alone. The p99.9 of the tracking page changed so much from run to run that it supports a claim for a single step, from release 1.1 to 1.2, and for no other. Where we can't tell a result from noise in the chapters ahead, we'll say so.
