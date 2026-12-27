# Chapter 6. The JIT Compiler and Warm-Up

The deployment goes out at eleven. For a short while the new instances time out on requests that the old ones answered without effort, the error rate climbs, and somebody is asked to look. By the time they've attached a profiler, everything is fine, and it stays fine until the next deployment. The same jar on the same machine with the same traffic has behaved like two different programs.

In a sense it was two programs. The JVM starts by interpreting your bytecode, compiles the busy parts to machine code while they run, and replaces that code when it learns more. What it knows at any moment depends on what the service has done so far. This matters for memory too, because the best thing the compiler can do with an allocation is to remove it, and whether it does depends on the same history.

## From Interpreter to Machine Code

HotSpot has an interpreter and two compilers. C1 compiles quickly and does modest optimizations. C2 takes far longer and produces the fastest code. The JVM combines them as **tiered compilation**. A method starts in the interpreter, tier 0. When it gets busy, C1 compiles it at tier 3, with extra instructions that record a profile: how often each branch is taken, and which classes turn up at each call. If the method stays busy, C2 uses that profile to compile it again at tier 4. (Tiers 1 and 2 are C1 code with less profiling, used in special cases.)

How busy is busy? You may have learned that a method is compiled after 10,000 calls. That was a rule for the time before tiered compilation. By default a method goes to tier 3 after 200 calls and to tier 4 after 5,000 more, and trips around a loop count as well as calls, so a method called once with a long loop also gets there. These thresholds are scaled up while the compilers have a long queue. A service that has just started gives them hundreds of methods at once, and that queue is one of the reasons why the first requests are slow.

The compiled machine code is stored in the **code cache**, outside the heap. We'll count it in Chapter 7.

```mermaid
flowchart TB
  A["Interpreter<br/>tier 0"] -->|"busy"| B["C1 with profiling<br/>tier 3"]
  B -->|"still busy"| C["C2<br/>tier 4"]
  C -->|"a bet is lost"| D["Back to the interpreter<br/>for this call"]
  D -->|"compile again,<br/>with a better profile"| C
```
Figure 1. The life of a busy method. After a lost bet the method isn't thrown back to the beginning; it already has a profile.

### Watching One Method

The flag `-XX:+PrintCompilation` prints a line for each of these steps. We watched a method with a single line of real work:

```java
// waybill/ch06/TierWatch.java
static int pageLength(PageRenderer renderer) {
    return renderer.render(PARCEL, ETA).length();
}
```

The program calls it 300,000 times with Waybill's old page renderer, 300,000 times again, then with the new renderer from release 1.2, and at last with the old one again. These are the lines about `pageLength`, with the package names cut:

```
 64  327  3  TierWatch::pageLength (16 bytes)
 74  387  4  TierWatch::pageLength (16 bytes)
135  327  3  TierWatch::pageLength (16 bytes)   made not entrant: not used
--- concat: 54600000 characters, 186 ms
--- concat: 54600000 characters, 56 ms
284  387  4  TierWatch::pageLength (16 bytes)   made not entrant: uncommon trap
284  441  4  TierWatch::pageLength (16 bytes)
--- lean: 54600000 characters, 52 ms
--- concat: 54600000 characters, 60 ms
```

The columns are the milliseconds since the JVM started, an ID for this compilation, the tier, the method, and the size of its bytecode. You can now read the first two lines without help: C1 delivered its version at 64 ms, and C2 its own only 10 ms later. The first pass took 186 ms and the second 56 ms, and that difference is warm-up on a very small scale.

`made not entrant` means that a piece of compiled code won't be entered any more. The reason follows it on JDK 25, and it matters which one you see. At 135 ms, version 327 is `not used`: the tier 3 code has been replaced by the tier 4 code. That's the normal end of a tier 3 version once C2 has delivered, and the full log of this small program contains 88 such lines. At 284 ms, version 387 is retired because of an `uncommon trap`, and that needs a longer explanation.

### Bets

C2 optimizes for what it has seen. When it compiled `pageLength` for the first time, the renderer had always been the same class. So it produced code as if no other class existed, with a cheap check in front in case that turned out wrong. The same goes for branches: if the profile says that a branch was never taken, C2 doesn't compile it at all and leaves a marker there. Such a marker is an **uncommon trap**, a bet that this won't happen.

At 284 ms the new renderer arrived and the check failed. The JVM then did a **deoptimization**: it turned the running call back into an interpreter state, in the middle of the method, and continued there. After a few such calls (four, when we logged them in a second run) it discarded the code that was built on the wrong assumption. In the next line version 441 appears, at tier 4 straight away. It knows about both classes, and when the old renderer came back for the last pass, nothing was thrown away again.

Losing a bet is part of the design. In this run you can't see the cost in the pass times at all, and a healthy service loses quite a few bets while it warms up. It deserves attention when the same method keeps losing after hours of steady traffic. `jfr view deoptimizations-by-site` on a Flight Recorder file shows you where.

The practical consequence is about what you warm up with. If a deployment script warms a new instance with health checks and a single test parcel, C2 bets on health checks and that one parcel. Aleksey Shipilëv puts it this way: "to avoid sudden recompilation, you need to warm up with the similar profile as you would run later" (*JVM Anatomy Quark #29*).

## Inlining Opens the Door

If you could keep only one of C2's optimizations, you'd keep **inlining**: copying the body of a called method into the caller. Saving the call itself is the small part. The large part is that the compiler sees both bodies at once. A value that the caller passes and the callee checks for `null` needs no check. An object that the callee creates and the caller only reads from is, after inlining, an object created and used in one place, and that's what the next section depends on.

Two things decide whether a call is inlined. The first is size. Any method up to 35 bytecodes qualifies, and one that's called often qualifies up to 325. The nesting is limited too, to 15 levels. (A method of more than 8,000 bytecodes isn't even compiled.) Small methods are therefore cheap in Java and Kotlin, and the accessor or the three-line helper you extracted for readability usually costs nothing. The second is the number of receiver classes at the call. With one or two, C2 can inline each behind a check. When a call regularly meets three or more, it normally becomes a real virtual call through a table, and everything on the other side of it is invisible to the optimizer.

That happens in ordinary code, for instance in an interceptor chain where every element is another class. It's rarely worth restructuring your code for. But it helps to know when you wonder why a benchmark with one implementation is so much better than the service with five.

## When the Compiler Removes an Allocation

In Chapter 3 the cost of an allocation was a few nanoseconds plus a share of the next collection. Sometimes it's zero. After inlining, C2 asks of each `new` whether the object can be seen by anything outside the compiled code: is it returned, stored in a field, passed to a call that wasn't inlined? This is **escape analysis**. If the answer is no, C2 can take the object apart and keep its fields in registers, as if they were local variables. That step is **scalar replacement**, and afterwards there is no object. You'll often hear that the JVM allocates such objects on the stack. HotSpot doesn't; it leaves the allocation out.

We measured four small cases with JMH, the benchmark harness we'll look at properly in Chapter 8. The one to read is `mergedObject`:

```java
// waybill/bench/EscapeEdges.java
record Trip(int minutes, int stops) {}

@Benchmark
public int mergedObject() {
    express = !express;
    Trip trip;
    if (express) {
        trip = new Trip(minutes, 0);
    } else {
        trip = new Trip(minutes, stops);
    }
    return trip.minutes() + trip.stops();
}
```

| Case | JDK 25, B/op | JDK 27, B/op |
|---|---|---|
| `localObject`: one local record | ≈ 0 | ≈ 0 |
| `mergedObject`: created in either branch | ≈ 0 | ≈ 0 |
| `array64`: a local `new int[64]` | ≈ 0 | ≈ 0 |
| `array65`: a local `new int[65]` | 280 | 272 |

B/op is bytes allocated per call. JMH prints the zeros as something like `≈ 10⁻⁵ B/op`. That's a little noise from the harness divided by many millions of calls, and there is no tiny object behind it.

The first row is what you'd hope for: a record used as a named pair of local values is free. The second used to be the standard example of what C2 couldn't do, since the variable `trip` can refer to either of two objects. Two improvements in JDK 22 and 23 changed that, and when we switch the optimization off with a diagnostic flag, 24 bytes per call come back. If you've read that a conditional `new` defeats escape analysis, the article is probably older than that. The last two rows show a plain limit. Local arrays of a constant length are replaced up to 64 elements, and the 65th brings the whole array back, 16 bytes of header plus 65 × 4, rounded up to 280.

### One Rare Path Is Enough

These zeros came from benchmarks that did the same thing every time. Here is a method closer to production. It weighs a parcel, and in the rare case that the parcel is too heavy, it keeps the record for somebody to look at:

```java
// waybill/ch06/RareEscape.java
record Weighing(int grams, int limit) {
    boolean tooHeavy() {
        return grams > limit;
    }
}

static Weighing lastRejected;

static int check(int grams) {
    var weighing = new Weighing(grams, 30_000);
    if (weighing.tooHeavy()) {
        lastRejected = weighing;
        return 0;
    }
    return weighing.grams();
}
```

`lastRejected` is a static field, so a rejected `Weighing` does escape. An accepted one never does. We ran 100 million calls per pass, four passes in one JVM after a warm-up pass without heavy parcels, and changed only how many of the parcels were too heavy:

```
1 in 0         too heavy:  0.00 B/call
1 in 1048576   too heavy: 23.39 B/call
1 in 0         too heavy: 24.00 B/call
1 in 0         too heavy: 24.00 B/call
```

In the first pass no parcel is too heavy, and the method allocates nothing. In the second, one parcel in a million is. About 95 of the 100 million objects really escape, and yet the average is over 23 bytes, almost a full 24-byte `Weighing` for every call. Then come two passes with exactly the same work as the first, no heavy parcel at all, and every call allocates.

Bets explain it. Up to the end of the first pass C2 had never seen the branch taken, so it left an uncommon trap there. In the code it compiled, no path let the object out, and the allocation could go. The first heavy parcel sprang the trap. The new version had to contain the branch, and now there was a path on which the object escapes. HotSpot's escape analysis looks at the method as a whole. If the object escapes on any compiled path, it is allocated on all of them, at the `new`. (Other compilers can be finer. Graal's *partial* escape analysis, described by Stadler and others in 2014, allocates only on the branch where the object escapes.)

Nothing in the last two passes told the JVM to reconsider. We can't say how long that lasts, since compiled code gets replaced for other reasons too, but we saw no recovery in 200 million calls. The numbers on JDK 27 follow the same pattern with 16 bytes, the size of a `Weighing` with the smaller header.

Think of the paths in your own code that look like this: an error object that is logged, a slow request that is recorded, a validation result that is stored when it fails. A microbenchmark that never takes them reports 0 B/op. In production the first failure of the day takes them, and from then on every request may pay. Escape analysis is still the reason why small records, iterators, and lambdas are as cheap as they are. But a zero that you've measured once describes one method with one history.

## Stopping at a Safepoint

There's one more duty that compiled code has, and its name is all over the logs. A garbage collector can only move objects when it knows where every thread keeps its references, and that is recorded only for certain places in the code. Such a place is a **safepoint**. Compiled code checks at these places, at the end of methods and in loops for example, whether the JVM wants it to stop.

A pause thus has two parts: the time until the last thread has arrived at a safepoint, called **time to safepoint**, and the time the JVM then spends on its work. The log from Chapter 5 records both, if you include `safepoint` in the `-Xlog` selection. This is one line from the 512 MB G1 run, with fields removed and wrapped:

```
Safepoint "G1CollectForAllocation", Reaching safepoint: 13042 ns,
At safepoint: 12073916 ns, Total: 12092792 ns
```

The threads needed 13 microseconds to stop, and the collection took 12 milliseconds. That is a healthy proportion. If `Reaching safepoint` ever makes up a large part of the total, no collector setting will help, because the JVM was waiting for one of your threads. Long loops used to be the classic cause. Since JDK 10 the JVM breaks them up for G1 and ZGC by default, so it's much rarer now. Safepoints will come back in Chapter 9, since some profilers can only look at a thread when it stands on one.

## Warm-Up, and What a Cache Can Carry Over

Now we have all the pieces of the deployment from the beginning of the chapter. A new instance loads its classes, interprets nearly everything, waits for the compile queue, and loses its first bets, all while it's already serving traffic. How long does that take? We started Waybill 1.0 and sent it 2,000 requests one after the other. The median time fell from about 700 µs in the first 200 requests to about 190 µs in the last 200. In this service the curve has nearly flattened after 2,000 requests, a couple of seconds of traffic at its usual load. A larger application with more code paths needs more, and code that's only used at midnight is cold at midnight.

There are two things to do about it. You can keep users away from cold instances: send realistic warm-up traffic before the instance reports that it's ready, and add new instances to the load balancer gradually. Or you can let the JVM start with what an earlier run has learned.

The second is the **AOT cache** (ahead of time). You run the application once as a training run, and at the end the JVM writes a file with its classes in loaded and linked form and, since JDK 25, the method profiles it has collected. A later start reads the file instead of doing the work again:

```
java -XX:AOTCacheOutput=app.aot -jar app.jar    # training run
java -XX:AOTCache=app.aot -jar app.jar          # production
```

In JDK 25 the file contains no compiled machine code, so C1 and C2 still have to do their work. They just begin with a profile. The conditions are strict: production must use the same JDK build, processor architecture, and operating system as the training run, and the same class path, made of jars only. (You may append to it.) In practice you make the cache part of building the container image.

What do you gain? We tried it on both editions of release 1.0, with two starts for each case. The Spring Boot edition does the same job with about 11,300 loaded classes, against about 2,000 in the plain edition.

| | Start to first answer, ms | Requests 201–400, p50 µs | Requests 1,801–2,000, p50 µs |
|---|---|---|---|
| Plain | 1,229 / 1,143 | 449 / 421 | 188 / 194 |
| Plain, AOT cache | 1,209 / 1,211 | 255 / 303 | 177 / 188 |
| Spring Boot | 2,613 / 2,601 | 588 / 583 | 253 / 266 |
| Spring Boot, AOT cache | 1,846 / 1,903 | 398 / 426 | 222 / 228 |

Take the first column. The plain edition doesn't start any faster with the cache. That surprised us, and the reason lies in what its start consists of. It reads a million scans and builds the parcel index. When we cut the data to 1,000 parcels, it was ready in about 140 ms without the cache and in 102 to 124 ms with it, so there is a gain, but it disappears in a start that takes over a second for other reasons. The Spring edition loads the same parcels and also has to load, link, and wire up more than five times as many classes. The cache takes about 0.7 seconds off its start.

The second column improves for both. Early requests run on code that was compiled sooner and with a ready profile, and their median is roughly a third lower. In the last column most of the difference is gone. The cache gives the warm-up curve a lower beginning and nearly the same end.

The rule we take from this is that the cache pays in proportion to how much class loading and profiling it can move into the training run. A framework application has plenty of that. A start that spends its time reading data, opening connections, or filling caches won't change much, so find out what your startup consists of before you add a build step for it. The files aren't small, either: 19.8 MB for the plain edition and 76 MB for the Spring one.

Two details if you try this with Spring Boot. Boot's single executable jar loads the jars nested inside it with a class loader of its own, and the cache is made for the JVM's built-in loaders. When we tried it with the nested jar, JDK 25 took some of the Spring classes from the cache and JDK 27 hardly any. So unpack it first with `java -Djarmode=tools -jar app.jar extract`, as Spring's documentation says, and use the unpacked layout for both runs. And make the training run do real work. We sent it the same mix of requests that it gets later, because a profile from an idle application is a profile of idling. To find out whether your production command line can really use the cache, try it once in a test with `-XX:AOTMode=on`, which makes the JVM refuse to start when it can't. Leave that flag out in production, where a start without the cache is better than none.

> **On JDK 27:** The cache can also hold ready-made heap objects under any collector (JEP 516, since JDK 26). In JDK 25 that part doesn't work with ZGC, so ZGC users gain less from the cache there.

One caution to take along into the measuring chapters. When a tool reports 0 B/op for a piece of your code, it has made an observation about one JVM, with one profile, on that day. The compiler has promised you nothing, and the next rejected parcel can change the answer.
