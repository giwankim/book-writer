# Chapter 16. ZIO: What the Runtime Takes Over

A call takes three seconds. We allow it two. The program prints how long the caller was kept waiting.

```scala
ZIO.attemptBlocking(threeSeconds()).timeout(2.seconds)
```

```text
no limit                    back after 3.01 s with Some(finished)
attemptBlocking             back after 3.02 s with None
```

The limit was reached and the answer was thrown away: `None` means that time ran out. And yet the caller waited the full three seconds to be told so, a little longer than with no limit at all. If this were the payout service, a client would have sat through a slow bank and then received nothing for its patience.

Chapter 15 ended with a promise that a runtime can run our description "with care". This isn't an encouraging start. It isn't a bug either, and once you can explain that second line, you'll understand most of what the ZIO runtime does for you, and where it leaves off.

## The same script, once more

Let's first see it work. The bank client in `app-zio/src/main/scala/fairground/zio/BankClient.scala` puts the policy from Chapter 13 around a single attempt.

```scala
/** Waits 100, 200 and 400 ms, then gives up. */
val backoff = Schedule.exponential(100.millis) && Schedule.recurs(3)

/** Up to four attempts, each with two seconds to answer. */
def patiently[A](
    attempt: IO[BankUnavailable, A]
): IO[BankUnavailable, A] =
  attempt
    .timeoutFail(BankUnavailable("no answer in 2 s"))(2.seconds)
    .retry(backoff)
```

You have met `Schedule` in Arrow under the same name, and the idea is the same. `&&` continues only while both schedules agree, as `and` did. `timeoutFail` turns a missed deadline into a typed failure, and `retry` starts the description over when it fails. A decline is a success as far as the types are concerned, so it is never retried.

I gave this client the two scripts from Chapter 13, through HTTP.

```text
== the bank is slow, then ok
{…,"status":"PAID",…}
HTTP 201 after 2.254123 s
+0 ms  slow  key …0480
+2132 ms  ok  key …0480  (already answered)
{"attempts":2,"transfers":1,"openSessions":0,…}

== the bank is down four times
{…,"status":"APPROVED",…}
HTTP 202 after 0.995410 s
+0 ms  down  key …0481
+163 ms  down  key …0481
+428 ms  down  key …0481
+890 ms  down  key …0481
{"attempts":4,"transfers":0,"openSessions":0,…}
```

Two attempts and one transfer, then four attempts with the right gaps and a payout left `APPROVED`. The numbers are those of the Kotlin service, give or take a few milliseconds. If you hoped that ZIO would do something about money that Kotlin couldn't, there it is: nothing. The idempotency key prevented the second transfer in both, and the key was our idea.

What differs is one line you don't see. In Kotlin we had to choose `withTimeoutOrNull` over `withTimeout`, because the latter's exception is a cancellation in disguise and could end the coroutine without a word. `timeoutFail` has no such twin to avoid. A timeout is a value of type `BankUnavailable`, like any other failure of the attempt.

## Being told to stop

ZIO runs a program on a *fiber*. A fiber is to ZIO what a coroutine job is to Kotlin: a thread of execution that costs little and can wait without holding a platform thread. The runtime is the loop from Chapter 14, grown up. It takes a step, carries it out, and looks at what comes next, and there are many such loops sharing a few threads.

Between two steps, that loop can do something that ours couldn't. It can check whether anybody has asked this fiber to stop. Asking is called *interruption*, and it is the same idea that Kotlin calls cancellation. When a fiber finds that it has been interrupted, it doesn't start the next step. It runs the finalizers it has collected on the way, and ends.

To see that at the bank, I started a payout, waited until the transfer had reached the bank, and interrupted the fiber from outside. Then I did the same to five more transfers in a row, against a bank that allows four sessions.

```text
== interrupt requestPayout while the bank is thinking
in flight   {"attempts":1,"transfers":1,"openSessions":1,…}
interrupted: true, in 6 ms
afterwards  {"attempts":1,"transfers":1,"openSessions":0,…}
payout      APPROVED -
== five more sends, each interrupted; the bank allows four sessions
interrupted: true, in 1 ms
interrupted: true, in 1 ms
interrupted: true, in 1 ms
interrupted: true, in 1 ms
interrupted: true, in 1 ms
afterwards  {"attempts":6,"transfers":6,"openSessions":0,…}
```

No session is left open. Look at what the client does to earn that.

```scala
def send(payout: Payout.Approved): IO[BankUnavailable, BankOutcome] =
  ZIO.scoped {
    session.flatMap(id => BankClient.patiently(transfer(id, payout)))
  }.timeoutFail(BankUnavailable("no answer in 10 s"))(10.seconds)

/** A session that is closed when the scope ends, however it ends. */
private def session: ZIO[Scope, BankUnavailable, String] =
  ZIO.acquireRelease(openSession)(id => closeSession(id))
```

`acquireRelease` ties a close to an open, and `ZIO.scoped` marks the region at whose end the close must run. If this reminds you of `install` inside `resourceScope`, it should. The structure is the same, and Kotlin got the same zero in Chapter 13. The type of `session` is `ZIO[Scope, …]`, so "needs a place where it will be cleaned up" is part of `R`. If you forget `ZIO.scoped`, the requirement stays, `send` claims to need nothing, and the code doesn't compile. Kotlin checks this too, since `install` can only be called where there is a `ResourceScope`. In both languages you can still call the bare `openSession` and forget the rest, so make it private, as it is here.

The other line to look at is `transfers`. All six transfers had reached the bank and were carried out, and interrupting ours didn't undo them. The payout stays `APPROVED` with its money reserved, and a sweep with its clock set two minutes ahead sent it again with the same key and recorded the reference. No runtime can take back a message that has been delivered.

### Nobody swallows it

In Chapter 13 a retry loop with `runCatching` treated "please stop" as one more failed attempt. The ZIO counterpart would be `catchAll`, and it can't make that mistake, because an interruption isn't in `E`. ZIO keeps the reasons for an ending apart: a failure from the error channel, a defect, or an interruption. `catchAll` and `retry` see the first kind only.

Kotlin's designers chose to deliver cancellation as an exception, so it passes through ordinary `try` and `finally`. That makes `suspend` functions pleasant to write and lets existing code clean up without knowing about coroutines. The price is that a generic `catch` stands in its way. ZIO made cancellation a matter for the runtime, which needs everything to be written as ZIO steps. Each of these choices is consistent, and each has a bill.

## Why the timeout came back late

Now to the three seconds. The runtime looks for an interruption *between* steps. (A fiber that is only waiting, in a `ZIO.sleep` for instance, can be ended on the spot.) `ZIO.attemptBlocking(threeSeconds())` is a single step. Once it has begun, a thread is inside `Thread.sleep`, or inside JDBC, or in somebody's driver, and the loop won't get control back until that code returns. When the limit ran out after two seconds, the runtime told the fiber to stop, and then it waited for the fiber to be finished, because `timeout` doesn't return while the thing it stopped is still running.

You can disagree with that waiting, but there is a reason for it. The documentation comment on `timeout` warns that it "will not itself return until the underlying effect is actually interrupted" and says that this "leads to more predictable resource utilization." If the caller were let go at once, it might retry, and there would be two copies of the call at work. After a bad minute there could be hundreds, all abandoned and all still holding a connection.

There are two ways to change what happens. This is the complete table.

```text
a three-second call, a two-second limit
  no limit                    back after 3.01 s with Some(finished)
  attemptBlocking             back after 3.02 s with None
  attemptBlocking.disconnect  back after 2.01 s with None
  attemptBlockingInterrupt    back after 2.01 s with None
the same limit around a three-second JDBC query
  attemptBlocking             back after 3.18 s with None
  attemptBlockingInterrupt    back after 3.02 s with None
```

`disconnect` lets the caller go on time and leaves the call running in the background until it finishes. That's honest in a log and dangerous in a loop. `attemptBlockingInterrupt` does more: when the fiber is interrupted, it interrupts the *thread*, with the plain old `Thread.interrupt()` that Java has always had. `Thread.sleep` listens to that, and so does the JDK's `HttpClient.send`, which is why the bank client in this service uses it and stopped within a few milliseconds above.

The last line shows the limit of the method. PostgreSQL's JDBC driver sits in a socket read and doesn't react when an ordinary thread is interrupted, so the query runs to its end with either constructor. No library can stop code that doesn't listen. For a database, use the means the database offers: a statement timeout or a lock timeout, set where the query runs, or JDBC's `Statement.cancel()` from another thread, which `attemptBlockingCancelable` can call for you.

So the database calls in this service use the ordinary `attemptBlocking`, and that is deliberate. A fiber waiting for a row lock can't be interrupted until the lock is free. I'd rather have that be plain in the code than pretend otherwise, and for the same reason there is no `timeout` *inside* any transaction.

None of this is peculiar to ZIO. A Kotlin `withTimeout` around a blocking call is late in the same way, and `runInterruptible` is Kotlin's name for the version that interrupts the thread. Java has an interesting twist. I sent the same three-second query from two plain Java threads and interrupted each after one second. The platform thread stayed for the whole three. The *virtual* thread came back at once, because the JDK closes a socket when a virtual thread that is blocked on it gets interrupted. The connection was gone with it, which is a stiff price, but it is a way out. (ZIO can be told to run its blocking calls on virtual threads, and then `attemptBlockingInterrupt` got out of the query on time as well.) When somebody tells you that their runtime handles cancellation, ask what is at the bottom of the call.

### Where interruption is switched off

There are also places where stopping would be wrong. Suppose the interruption arrives after the bank has opened a session and before we have noted its id. The session exists, and nobody will close it. `acquireRelease` therefore runs the opening and the closing *uninterruptibly*. The runtime sees the request to stop and postpones it.

You pay for that with a gap in your time limits. A timeout works by interrupting, so it has no power over a region that can't be interrupted. In our client, opening and closing carry a limit of their own, two seconds set on the HTTP request, and the comment beside it says why. We met the same rule with `install` in Kotlin. The ten-second limit here also covers the closing, which the Kotlin version avoided: if closing is slow enough, we throw away an answer we already had. The payout then stays `APPROVED` and the sweep asks again, so nothing is lost but a minute or two. I left it so that you can compare the two, and Kotlin has the better arrangement.

## A transaction that notices

Chapter 12 needed a helper because Spring's transaction doesn't look at a returned `Left`. Here is the ZIO version of the same helper, `app-zio/src/main/scala/fairground/zio/Transaction.scala`.

```scala
/** Runs the work on one connection. Anything but success rolls back. */
def inTransaction[E, A](db: DataSource)(
    work: Connection => IO[E, A]
): IO[E, A] =
  ZIO.scoped {
    ZIO.acquireReleaseExit(connect(db))(commitOrRollback).flatMap(work)
  }

// … connect: a new connection, with auto-commit off …

private def commitOrRollback(
    connection: Connection,
    exit: Exit[Any, Any]
): UIO[Unit] =
  ZIO.attemptBlocking {
    try {
      if (exit.isSuccess) connection.commit() else connection.rollback()
    } finally connection.close()
  }.orDie
```

A transaction is a resource whose closing depends on how things went. `acquireReleaseExit` hands the release function an `Exit`, which says how the work ended, and one question covers everything: was it a success? To check, I took $480.00 from Tomas in four transactions and ended each in its own way.

```text
before                   Success      balance 850000
the work fails           Fail         balance 850000
the work dies            Die          balance 850000
the work is interrupted  Interrupted  balance 850000
the work succeeds        Success      balance 802000
```

The bug from Chapter 1 can't happen inside this helper. A refusal is a failure of the effect, and a failure rolls back. We didn't have to teach the transaction about our error type, since there's only one way for a ZIO to say no. (You could still defeat it by returning an `Either` as a *success*, so don't.) `Tx.either` in Kotlin gives the same protection for the refusals it knows about. The difference is that here nobody can choose the wrong transaction helper for the kind of value they return.

And yet I had to write this function, with its companion that opens the connection. Together they are some twenty lines, and Spring gave us nested transactions, read-only hints, isolation levels and two decades of corner cases for one annotation. If you use a ZIO database library instead of raw JDBC, it will bring its own version. Check what it does with an interruption before you trust it.

## Wiring without a container

In `Main`, `provide` received four values. Each is a `ZLayer`, a description of how to build a service, what it needs, and how to take it down.

```scala
val layer: URLayer[DataSource, PayoutStore] =
  ZLayer.fromFunction(JdbcPayoutStore(_))

def dataSource(database: String): ULayer[DataSource] =
  ZLayer.succeed { /* … */ }
```

Read the first type as a constructor signature: give me a `DataSource` and you get a `PayoutStore`, and nothing can go wrong. `provide` looks at what the program needs, matches it with what the layers offer, and works out the order. The store needs a data source, there is a layer that makes one, and that's settled.

You know this machine. It's the Spring container, moved to compile time. The comparison cuts both ways. A missing layer is a compile error, as we saw, and so is a cycle. A layer nobody uses earns a warning. There is no scanning and no annotation, and everything the program is built from stands in one list that you can read. Against that, Spring Boot reads your configuration files, gives you a connection pool, health checks, metrics and a page of documentation for each. Our `dataSource` opens a new connection for each transaction, with a comment that a service with real traffic would put a pool there. Someone has to. And the compiler's certainty covers types only. If the password is wrong, everything compiles, and here the JPA application from Chapter 1 does better than ours. Hibernate connects while the application is starting, so it refuses to start. Our service starts, and fails at its first transaction.

## Six payouts at once, one of them poisonous

Chapter 13 left a hole open. When one stuck payout made `sendPayout` throw, `parMap` cancelled the others, and the sweep never got past it. This is the ZIO sweep.

```scala
/** Sends stuck payouts again, three at a time. Counts the closed. */
val resendStuck: URIO[PayoutStore & BankClient, Int] =
  for {
    now     <- Clock.instant
    store   <- ZIO.service[PayoutStore]
    stuck   <- store.transaction(_.stuckApproved(now.minusSeconds(60)))
    results <- ZIO.foreachPar(stuck)(sendAndSettle).withParallelism(3)
  } yield results.count {
    case _: Payout.Settled => true
    case _                 => false
  }
```

The type is confident: `URIO`, no expected failure. Does it do any better? I put six stuck payouts in the table and used a bank client that always throws for the first one. Both of the sweeps I ran died with that exception, no payout was closed, and the bank hadn't seen a single transfer.

So it has the same hole. A defect in one fiber makes `foreachPar` interrupt its siblings and die itself. That's what structured concurrency is supposed to do. When several fibers work on one answer and one of them breaks, the rest of the work is pointless, and nobody is left behind running unattended.

```mermaid
flowchart TB
  A[Sweep] --> B[Payout 0601]
  A --> C[Payout 0602]
  A --> D[Payout 0603]
  B -->|dies| E[Siblings interrupted]
  C --> F[Close session]
  D --> F
  E --> F
  F --> G[Sweep dies too]
```
Figure 1. One defect among three children: the siblings are interrupted, their finalizers run, and then the parent ends

For a sweep it is the wrong policy, because the six payouts have nothing to do with each other. Our background fiber in `Main` doesn't help either.

```scala
/** One bad sweep is logged; the next one still runs. */
private val sweep: URIO[PayoutStore & BankClient, Long] =
  resendStuck
    .catchAllCause(cause => ZIO.logErrorCause("resendStuck", cause))
    .repeat(Schedule.spaced(1.minute))
```

The next one does still run, as the comment says, and then it dies on the same row. The type did tell the truth: `URIO` says "no expected failure" and is silent about defects. I had read more into it than it says, and the code is still like this in the companion project. The repair is to decide what a defect means for one payout. (As in Chapter 13, a payout row that can't be read breaks the query before any of this, and needs a repair of its own.)

```scala
ZIO.foreachPar(stuck) { payout =>
  sendAndSettle(payout).catchAllDefect { bug =>
    ZIO.logErrorCause(s"cannot send ${payout.details.id}",
        Cause.die(bug))
      .as(payout)
  }
}.withParallelism(3)
```

With this version, the same six rows gave one error in the log and five payouts paid. `catchAllDefect` leaves interruption alone, so shutting down still works. In Kotlin the same repair is a `try` with a `catch` that lets `CancellationException` through first. Neither compiler reminded me to write it. The Java application had it from the start, in a plain `catch (RuntimeException e)` around each job.

## Testing the clock

There is one more thing you can do with a description of waiting, which is not to wait. `patiently` takes up to 8.7 seconds when the bank is silent. A unit test that sleeps for 8.7 seconds will be deleted by somebody in the second month. ZIO's test kit replaces the clock.

```scala
test("a bank that is down gets four attempts, …") {
  for {
    (result, times) <- attempts(ZIO.fail(BankUnavailable("HTTP 503")))
  } yield assertTrue(
    result == Left(BankUnavailable("HTTP 503")),
    times == Chunk(0L, 100L, 300L, 700L)
  )
}
```

The helper `attempts`, in `app-zio/src/test/scala/fairground/zio/PatienceSpec.scala`, forks the policy, calls `TestClock.adjust(10.seconds)`, and notes the time of each attempt. The clock jumps, everything that was due within ten seconds happens in the right order, and the numbers are exact. Over real HTTP we measured 163, 428 and 890. Here it's 100, 300 and 700, every time. A bank that never answers is tried at 0, 2,100, 4,300 and 6,700 milliseconds. The three tests cover more than nine seconds of waiting and ran in 165 milliseconds.

`patiently` itself has no parameter for a clock or a sleeper. It didn't need one, because it never slept. It returned an instruction to sleep, and whoever runs the instruction decides what time is. This is my favorite argument for effect types, since the plain alternative really is worse. In blocking Java I'd have to pass a sleeper through every layer that retries. Kotlin sits in between: `kotlinx-coroutines-test` runs coroutines on [virtual time](https://kotlinlang.org/api/kotlinx.coroutines/kotlinx-coroutines-test/) and skips a `delay` in the same way.

ZIO has other tools that this service never needed. The best known is software transactional memory, for changing several values in memory together. Our shared state is in Postgres, so I'll leave it at the name.

## The table, filled in

Six promises, and what became of them.

| | Promise | What ZIO does | What it leaves to you |
|---|---|---|---|
| 1 | sequencing | `for`; the first failure stops it | commit before you call the bank |
| 2 | typed errors | `E`, checked by the compiler | defects are outside the type |
| 3 | dependencies | `R`, wired at compile time | settings, pools, real connections |
| 4 | time and retries | `timeout`, `retry`, test clock | a fixed key; a sane total |
| 5 | cancellation | between steps, never swallowed | blocking calls that don't listen |
| 6 | resources | `Scope`, on every kind of exit | a limit for opening and closing |

The box and a half we had left after Chapter 14, time limits and cancellation, are filled, and all six promises now travel in one value. That is what people mean when they call this an effect system. Each of the pieces exists elsewhere. What you get here is that they were designed together: you can put a timeout around a retry around a resource, and the cleanup still runs when the timeout fires.

The right-hand column deserves the same attention. It contains the bank's idempotency key, the order of commit and call, the meaning of a crash in one payout, and the driver that doesn't hear. Those are the decisions that cost Fairground money when they go wrong, and none of them moved into the library. The code that handles a failure still has to be the right code.

### Key Points

- A timeout works by interrupting, and interruption takes effect between steps. A blocking call must listen to thread interrupts, or your time limit will be late.
- Interruption, defects and typed failures are separate. `catchAll` and `retry` see only the last, so they can't swallow a request to stop, and they won't rescue you from a bug.
- `Scope` and `acquireReleaseExit` run the cleanup for every ending, which turns a transaction into "commit on success, otherwise roll back".
- A defect in one parallel task stops its siblings. When the tasks are independent, handle defects per task.
- Layers move wiring errors to compile time. They say nothing about configuration, pools, or whether the bank keeps its keys.
