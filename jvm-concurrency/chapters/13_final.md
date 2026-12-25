# Chapter 13. Testing It and Seeing It

In 2008, Shan Lu and her colleagues published a study of 105 real concurrency bugs from MySQL, Apache, Mozilla, and OpenOffice. For 92% of them, the bug was guaranteed to appear once you enforced a particular order among no more than four memory accesses.

Those were C and C++ programs, and the authors don't claim that every program behaves the same way. Still, the number should change how you picture the problem. A bug that shows up once in 100,000 runs feels like something only a huge load could trigger. In most of the bugs they studied, a few steps in the wrong order were enough. If you can control the order, you can produce the failure every time.

That's one half of this chapter. The other half is about the day a test didn't catch it, and a running service has stopped answering.

## Force the Order

Recall the last room from Chapter 2. Running it in a loop produced two double bookings in 100,000 rounds. As a test, that's poor: it's slow, and when it passes you don't know whether the code is right or you were lucky.

A better test starts with the design. Pull the shared state out into a small class with no web framework and no database around it. `RacyInventory` is one: a counter, a `book` method, and an empty method called `betweenCheckAndAct` at the place we're worried about. The test version overrides that empty method and stops both threads there.

```java
// LastRoom.java
static final class StagedInventory extends RacyInventory {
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
}
```

A `CyclicBarrier(2)` holds every thread that calls `await()` until two have arrived. Here it guarantees that ana and ben have both passed the check before either takes the room. The result is the same on every run: both bookings return `true`, and the counter ends at -1.

This is a test you can keep. It fails on the broken class every time, for a reason you can read in the code. A `CountDownLatch` is useful in the same way when one thread has to wait for a single event, such as "the first request has started."

Once the class is fixed, the hook disappears along with the gap it sat in, and the forced order is no longer possible. What stays in your test suite is the rule itself: two guests, one room, exactly one success.

### Why Sleeping Makes Tests Flaky

The common shortcut is `Thread.sleep()`. You start the work, sleep for half a second, and check the result. As Chapter 2 explained, a sleep creates no ordering between threads. It's a guess about how long something takes. On a busy build server the guess is sometimes too short, and the test fails even though the code is fine. Then someone raises the number, and the suite gets slower without becoming reliable.

When the test can't signal the event directly, wait for the condition. The Awaitility library checks a condition repeatedly until it holds or a time limit passes. A fast machine moves on at once, and a slow one gets the time it needs.

The Apache Camel project did this cleanup on a large scale. A pull request merged in May 2026 describes its goal as "Fix ~30 flaky tests across `camel-core` and `camel-management` by replacing `Thread.sleep()` with Awaitility, increasing tight timeouts, fixing race conditions, and fixing bugs." The last words are worth noticing. During the work, one of the problems turned out to be a real bug in Camel. A flaky test sometimes tells the truth.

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
  A --> A1["Thread.dump_to_file, then vthread_scheduler"]
  B --> B1["Pool wait times, JFR, wall-clock profile"]
  C --> C1["DebugProbes dump"]
```
Figure 1. From symptom to first tool

A **thread dump** is a list of threads with the line of code each one has reached. The traditional way to get one is `jcmd <pid> Thread.print`, which gives the same view as the older `jstack`. It found the deadlock in Chapter 3. With virtual threads it has a large blind spot.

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
