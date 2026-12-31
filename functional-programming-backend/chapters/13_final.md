# Chapter 13. Six Promises to a Slow Bank

Suppose you have just asked the bank to send Tomas Okafor $475.20. The payout is stored, the balance is reduced, the transaction has committed. Two seconds have gone by and the bank hasn't said anything. The connection is open. Somewhere a thread, or something cheaper than a thread, is waiting.

Has the money moved?

You can't tell, and no amount of care on your side will tell you. The request may still be in a queue at the bank. The transfer may have gone through 1.9 seconds ago, with the answer stuck behind a bad router. Yet the code has to do *something* at the two-second mark, and everything it could do has a way of going wrong.

## Unknown is not a kind of failed

The core already has the right types for this. A bank can accept or decline, and those are the two cases of `BankOutcome`. `BankUnavailable` stands apart, outside that hierarchy, with a one-line comment: "We do not know what the bank did."

```kotlin
/** Left means that nobody knows whether the money moved. */
fun interface BankClient {
    suspend fun send(
        payout: Payout.Approved,
    ): Either<BankUnavailable, BankOutcome>
}
```

Read the signature with money in mind. A decline is on the *right*. It is an answer, we can act on it, and asking again would be rude. On the left there is only ignorance: a timeout, a dropped connection, a 503, a body we couldn't parse. The temptation is to treat that as failure, mark the payout `FAILED`, and give Tomas his $480.00 back. If the transfer did go through, he now has it twice.

```mermaid
flowchart TB
  A[Send with key] --> B{Answer in time?}
  B -->|accepted| C[Paid]
  B -->|declined| D[Failed, refund]
  B -->|nothing readable| E[Stay Approved]
  E -->|same key| A
```
Figure 1. One transfer and its three ways to end

To see the bad case on demand, the companion code has a small bank simulator, `bank-sim`. It isn't modeled on any real bank's API. It takes a script, and one of the words it knows is `slow`: make the transfer at once, then answer after three seconds. Our limit for one attempt is two seconds, so `slow` is precisely the bank that has moved the money and hasn't told us.

I scripted `slow, ok` and sent the same payout with two clients. The first is the app's. The second runs the same retry loop, but makes up a new idempotency key for each attempt. (I've shortened the simulator's statistics here and below.)

```text
== The bank says slow, ok. Same key on every attempt
result   Either.Right(Accepted(reference=BNK-000001))
elapsed  2.2 s
  +0 ms  slow  key …0480
  +2116 ms  ok  key …0480  (already answered)
bank     attempts 2, transfers 1

== The bank says slow, ok. A new key on every attempt
result   Either.Right(Accepted(reference=BNK-000002))
elapsed  2.2 s
  +0 ms  slow  key …f238
  +2122 ms  ok  key …d37c
bank     attempts 2, transfers 2
```

From the caller's side the two runs look alike: one success, 2.2 seconds. Only the bank can see that the second client paid Tomas twice. An idempotency key is an identifier the client sends so that the bank can recognize a repeat and return the first result without acting again. Ours is the `payoutId`, which the seller's own client chose before anything was stored, and it never changes for the life of the payout. We never generate a key near the retry, and that is the whole trick. If the bank you work with offers nothing like this, don't retry transfers automatically. Look for a way to ask what became of one.

### Reading the reply

The sorting into "answer" and "no answer" happens in one place, the class that speaks HTTP. This is from `app-kotlin/src/main/kotlin/fairground/app/BankApi.kt`.

```kotlin
/** The payout's id is the idempotency key, on every attempt. */
suspend fun transfer(
    session: String,
    payout: Payout.Approved,
): Either<BankUnavailable, BankOutcome> {
    val details = payout.details
    val order = json.writeValueAsString(mapOf(
        "netCents" to details.net.cents,
        "memo" to details.memo.text,
    ))
    val request = post("/sessions/$session/transfers", order)
        .header("Idempotency-Key", details.id.toString())
    return call(request) { reply ->
        when (reply.statusCode()) {
            200 -> Accepted(reply.text("reference")).right()
            422 -> Declined(reply.text("code")).right()
            else -> unavailable(reply)
        }
    }
}

private suspend fun <A> call(
    request: HttpRequest.Builder,
    read: (HttpResponse<String>) -> Either<BankUnavailable, A>,
): Either<BankUnavailable, A> =
    try {
        read(http.sendCancellable(request.build()))
    } catch (e: IOException) {
        unavailable(e)
    } catch (e: JacksonException) {   // unreadable is unknown
        unavailable(e)
    }
```

Two status codes count as answers, because the bank's documentation gives them a meaning. Everything else is unknown, including replies that sound final. A `200` whose body is an HTML error page from some proxy is a `Left`: the status says yes, but we have no reference to store. `call` names the two exceptions it expects and lets others pass, so a bug in our own code stays an exception and doesn't dress up as a quiet bank.

The careful `else` has a cost. If we ever send a request the bank considers malformed, every attempt comes back `400`, and we will go on calling that "unknown" for as long as the payout lives. I accept that, because the opposite mistake refunds money that has moved. It does mean that a payout which stays `Approved` for an hour should wake somebody up.

## Four attempts, written down as a value

Here is the client that ran above, from `app-kotlin/src/main/kotlin/fairground/app/HttpBankClient.kt`. Nearly every decision in this chapter is in it.

```kotlin
/** One session, up to four attempts, ten seconds to get an answer. */
@Component
class HttpBankClient(private val api: BankApi) : BankClient {

    private val retries =
        Schedule.exponential<BankUnavailable>(100.milliseconds) and
            Schedule.recurs(3)

    override suspend fun send(
        payout: Payout.Approved,
    ): Either<BankUnavailable, BankOutcome> = resourceScope {
        within(10.seconds) {
            either {
                val session = install({
                    within(2.seconds) { api.openSession() }.bind()
                }) { id, _ ->
                    within(2.seconds) { api.closeSession(id) }
                }
                retries.retryEither {
                    within(2.seconds) { api.transfer(session, payout) }
                }.bind()
            }
        }
    }
}
```

Start with `retries`. A `Schedule` from Arrow describes a retry policy and doesn't run anything. One schedule waits 100 milliseconds and doubles from there. The other allows three repeats. `and` joins them into a policy that continues only while both agree, so the bank gets a first attempt and up to three more, after pauses of 100, 200 and 400 milliseconds. Because the policy is a value with a name, you can put it in a companion object, pass it to a test, or compare two of them in a review. The usual alternative, a loop with a counter and a `delay`, spreads the same three numbers across ten lines.

`retryEither` runs the block, and on a `Left` consults the schedule. A decline comes back as a `Right`, so it ends the retrying without any `if`. This is where the types pay for themselves. We sorted "answer" from "no answer" when we wrote the signature, and the retry policy can't get the distinction wrong.

Then add up the time, because somebody at the other end of the HTTP request is waiting for it.

| Part | Longest time |
|---|---|
| Four attempts, 2 s each | 8.0 s |
| Three pauses | 0.7 s |
| Opening the session | 2.0 s |
| Limit on all of the above | 10.0 s |
| Closing the session | 2.0 s |

I ran the longest ordinary case, a bank that is slow four times in a row.

```text
== The bank says slow four times. Same key
result   Either.Left(BankUnavailable(reason=no answer within 2s))
elapsed  8.7 s
  +0 ms  slow  key …0480
  +2117 ms  slow  key …0480  (already answered)
  +4318 ms  slow  key …0480  (already answered)
  +6733 ms  slow  key …0480  (already answered)
bank     attempts 4, transfers 1
```

The money moved with the first attempt, and after 8.7 seconds we still don't know it. If opening the session is slow as well, the parts come to 10.7, so the outer limit cuts the last attempt short. Closing is deliberately outside the outer limit: once we hold an answer, a sluggish close mustn't throw it away. The worst case is therefore about twelve seconds, not ten, and I would rather have that in a table than discover it on a dashboard.

The example leaves out one thing you should add, which is jitter. If the bank goes down for a moment, every one of your instances will retry after exactly 100 milliseconds, then 200, all in step. A random variation spreads them out, and [Amazon's write-up from 2015](https://aws.amazon.com/blogs/architecture/exponential-backoff-and-jitter/) is still the standard explanation. Arrow's schedules have a `jittered` operation. I left it off so that the printed timings would repeat.

## Cancellation, and how to swallow it by accident

`suspend` has appeared on several functions since Chapter 11 with a one-line explanation: such a function can wait without holding its thread. Now we need the other half. Every coroutine belongs to a job, and a job can be cancelled. Cancelling marks the job, and the call where the coroutine is waiting, or the next one that would wait, throws a `CancellationException`. Code that is busy computing or sitting in a blocking JDBC call notices nothing until it gets that far. The exception travels up through the `finally` blocks like any other, and at the top the coroutine ends quietly, since nothing went wrong.

Who cancels? Most often we do, through a timeout. A timeout in coroutines *is* a cancellation, started by a clock. The other common source is a sibling: when one of several parallel tasks throws, the scope they share cancels the rest.

So cancellation is a polite request, delivered as an exception, and any code that catches everything will catch it too. Kotlin's `runCatching` catches everything. Here is a retry loop that most of us have written in some form.

```kotlin
/** BROKEN ON PURPOSE: runCatching also catches cancellation. */
suspend fun retryWithRunCatching(): String? {
    repeat(4) { n ->
        runCatching { callBank(n + 1) }.onSuccess { return it }
    }
    return null
}
```

I started it against a bank that never answers and cancelled it after 100 milliseconds.

```text
  attempt 1 starts, active = true
  -- cancel --
  attempt 2 starts, active = false
  attempt 3 starts, active = false
  attempt 4 starts, active = false
  carries on with answer = null
  job finished, cancelled = true
```

The loop treated "please stop" as "the call failed" and tried again, three times, and then the code after it carried on as though it had an ordinary result. In this service, "carries on" could mean starting another transfer for a request that has been abandoned. The Kotlin documentation [warns about this directly](https://kotlinlang.org/docs/coroutines-cancellation.html): "Catching `CancellationException` can break the cancellation propagation."

Arrow's `Either.catch` is built differently. It turns ordinary exceptions into a `Left` and throws cancellation on. The same loop with `Either.catch { callBank(n + 1) }.onRight { return it }` stops at the first attempt.

```text
  attempt 1 starts, active = true
  -- cancel --
  job finished, cancelled = true
```

### The timeout that ends your coroutine

There is a trap one step further in. `withTimeout` reports that time is up by throwing `TimeoutCancellationException`, which is a subclass of `CancellationException`. Put that together with the previous section.

| When the limit runs out inside… | you get |
|---|---|
| `runCatching { withTimeout(…) }` | a failure value, but cancellation is swallowed too |
| `Either.catch { withTimeout(…) }` | an exception: no `Left` at all |
| `withTimeoutOrNull(…)` | `null` |

The middle row is the nasty one. You write what looks like careful code, expecting a `Left` when the bank is slow. The timeout goes straight through `Either.catch`, reaches the top of the coroutine, and is taken for a cancellation. In my run the launched job ended without printing a line, and its parent never heard that anything had gone wrong. If that coroutine was supposed to settle a payout, it simply didn't.

`withTimeoutOrNull` avoids the confusion. When its own limit runs out it returns `null`, and when somebody cancels it from outside it still lets the cancellation through. The app wraps it once and uses it for every limit.

```kotlin
/** No answer in time is an ordinary Left, not an exception. */
internal suspend fun <A> within(
    limit: Duration,
    call: suspend () -> Either<BankUnavailable, A>,
): Either<BankUnavailable, A> =
    withTimeoutOrNull(limit) { call() }
        ?: BankUnavailable("no answer within $limit").left()
```

You may wonder whether real teams get this wrong. A [study of seven open source Kotlin repositories](https://doi.org/10.4230/LIPIcs.ECOOP.2024.8), presented at ECOOP in 2024, reviewed 1,353 commits and collected 55 coroutine-related bugs, with faulty exception handling among the causes. That is a collection, not a rate, and one of the authors works at JetBrains. It does show that people who write coroutines for a living trip here.

## A session that closes on every path

The bank makes us open a session before a transfer and allows four at once. An unclosed session is a small loss each time and a large one after the fourth. The naive client closes it on the last line, after the transfer.

```kotlin
/** BROKEN ON PURPOSE: the last line runs only if nothing
    goes wrong before it. */
class LeakyBankClient(private val api: BankApi) : BankClient {
    override suspend fun send(
        payout: Payout.Approved,
    ): Either<BankUnavailable, BankOutcome> = either {
        val session = api.openSession().bind()
        val outcome = api.transfer(session, payout).bind()
        api.closeSession(session).bind()
        outcome
    }
}
```

There are two early exits here that a reviewer can miss. `bind()` on the transfer leaves the block on a `Left`, and a cancellation leaves it from inside the transfer. I started four transfers, cancelled all four while the bank was being slow, and asked for a fifth.

```text
== close() is the last line
cancelled      attempts 4, transfers 4, openSessions 4
fifth payout   Either.Left(BankUnavailable(reason=HTTP 429))

== resourceScope
cancelled      attempts 4, transfers 4, openSessions 0
fifth payout   Either.Right(Accepted(reference=BNK-000005))
```

With the leaky client, four abandoned payouts shut out everybody else until the bank expires the sessions. In the app's version, `install` takes two functions, one to open and one to close, and `resourceScope` runs the second however the block ends: a value, a `Left`, an exception, a cancellation. Notice also that `transfers` is 4 in both runs. The bank had already sent the money when we gave up, and no cleanup on our side brings it back. That is one more reason to leave those payouts `Approved`.

Java programmers will recognize the idea from `try-with-resources`, and there is history behind that statement. [Westley Weimer and George Necula](https://doi.org/10.1145/1330017.1330019) searched 27 Java programs, more than five million lines, and reported over 1,300 exception-handling defects in 2008, all of them failures to release or clean up a resource. Java 7 added the statement three years later. It ties the close to the block instead of to the programmer's memory, and `resourceScope` does the same for code that suspends.

One detail of `install` matters for the time budget. It can't be cancelled while it is opening, because a cancellation at the wrong instant would leave a session with nobody to close it. The outer ten-second limit has no power there, so opening has its own limit of two seconds.

### Hanging up

Stopping our own code is only half of a cancellation. The bank should find out too. The usual bridge from `HttpClient.sendAsync` to coroutines is `await()`, and on cancellation it calls `cancel(false)` on the future. The JDK's client aborts the exchange only for `cancel(true)`. So with `await()` we stop listening and never hang up. `BankApi.kt` has its own few lines for that.

```kotlin
private suspend fun HttpClient.sendCancellable(
    request: HttpRequest,
): HttpResponse<String> = suspendCancellableCoroutine { caller ->
    val exchange = sendAsync(request, BodyHandlers.ofString())
    caller.invokeOnCancellation { exchange.cancel(true) }
    // … resume the caller with the response or the failure
}
```

To check, I put a server on the other end that reads the request and never replies, cancelled each kind of call, and watched the socket for a second.

```text
BankApi          connection closed
sendAsync.await  connection still open
```

Nothing in the types shows this difference, and neither does a test on our side of the wire. Both callers stopped immediately.

## The payout nobody answered

One level up, `SendPayout` calls the client and records what it learned.

```kotlin
suspend operator fun invoke(payout: Payout.Approved): Payout {
    val outcome = bank.send(payout).getOrElse { unavailable ->
        val id = payout.details.id
        log.warn("{} stays approved: {}", id, unavailable.reason)
        return payout
    }
    return withContext(Dispatchers.IO) {
        tx.execute { record(payout, outcome) }
    }
}

private fun record(
    sent: Payout.Approved,
    outcome: BankOutcome,
): Payout {
    val seller = checkNotNull(store.lockSeller(sent.details.sellerId))
    val current = checkNotNull(store.findPayout(sent.details.id))
    if (current !is Payout.Approved) return current   // already closed

    val settled = settle(current, outcome, clock.instant())
    store.update(settled)
    if (settled is Payout.Failed)
        store.save(seller.release(settled.details.amount))
    return settled
}
```

When there is no answer, it logs a line and returns the payout unchanged. I scripted `down` four times to see it from outside.

```text
202 application/json
{"payoutId":"00000000-0000-4000-8000-000000000480",
 "sellerId":"S-1002","status":"APPROVED","amount":"480.00",
 "fee":"4.80","net":"475.20"}

What the bank saw
+0 ms  down  key …0480
+165 ms  down  key …0480
+422 ms  down  key …0480
+885 ms  down  key …0480

What the app logged
00000000-0000-4000-8000-000000000480 stays approved: HTTP 503
```

The gaps are the pauses of 100, 200 and 400 milliseconds plus the bank's own reply time. The seller gets a truthful record: approved, money reserved, outcome unknown. Something has to finish the story later, and that is the job of `ResendStuck`, which starts again thirty seconds after its last run ended.

```kotlin
suspend operator fun invoke(): Int {
    val before = clock.instant() - STUCK_AFTER
    val stuck = withContext(Dispatchers.IO) {
        tx.execute { store.stuckApproved(before) }
    }
    return stuck
        .parMap(concurrency = 3) { payout -> sendPayout(payout) }
        .count { it !is Payout.Approved }
}
```

It looks for payouts approved more than a minute ago and sends them again through the same `SendPayout`, therefore with the same key. Three at a time leaves one of the bank's four sessions for live traffic. I gave it six old payouts and one that was thirty seconds old.

```text
settled  6
PAID     6
APPROVED 1
bank     attempts 6, transfers 6, most sessions open at once 3
```

The young one is left alone on purpose. Its first attempt may still be running, and at twelve seconds in the worst case that attempt is long over by the time a minute has passed.

The sweep does more than retry. It is the recovery path for every crash between our two transactions. Follow the workflow and stop the process at each point.

| If we stop after… | the row says | and the sweep |
|---|---|---|
| transaction 1 commits | `APPROVED` | sends it for the first time |
| the bank accepts | `APPROVED` | repeats the key, gets the first reference, stores `PAID` |
| the bank declines | `APPROVED` | repeats the key, gets the refusal, refunds |
| transaction 2 commits | `PAID` or `FAILED` | does nothing |

Before the first commit there is no row, and the seller's client asks again with the same `payoutId`. After it, the row by itself holds enough to finish the job. That is why the payout is stored *before* the bank is called.

A sweep brings its own race, since two senders may now hold the same payout: a sweep on each of two instances, or a sweep and a first attempt that has been paused for a minute. The key keeps the bank from paying twice. On our side, `record` locks the seller and reads the payout again before it changes anything. Whoever comes second finds a payout that is no longer `Approved` and returns it untouched, so a declined payout is refunded once.

### What can still go wrong

I went through the finished code looking for holes, and there are some. They are still in the companion code.

The first is the age of the key. Our safety rests on the bank's memory, and banks forget. Stripe, for example, documents for its v1 API that it [removes keys once they are at least 24 hours old](https://docs.stripe.com/api/idempotent_requests) and treats a reused key as a new request from then on. If the bank took a transfer, never managed to tell us, and either side then stayed down for longer than the bank keeps keys, our sweep would pay a second time. A production version should stop resending well before that age and hand the payout to a person.

The second I found by running it. If `sendPayout` *throws* for one payout, because of a bug or a seller's row it can't read, `parMap` cancels the others and the whole sweep ends. I put a payout that always threw at the front of the queue, followed by five healthy ones. Two sweeps settled none of them. Bank trouble doesn't do this, since that is a `Left`, but one poisonous row can hold up everyone behind it. Catch exceptions per payout, let cancellation through, and raise an alert. A *payout* row we can't read is worse still: it breaks the query that builds the list, before there is anything to catch per payout.

The rest are smaller. If the answer to "open a session" gets lost or arrives after our two seconds, there is a session whose id we never learned, and it leaks until the bank expires it. So does one whose close fails, since we ask once and ignore the reply, or whose owner is killed before it can ask. The limit of three applies to one sweep in one instance, so two instances and live traffic can still exceed four. The extra ones get a 429 and wait for the next sweep. And if a cancellation arrives during a JDBC call, that block runs to its end and commits before the coroutine stops, which is fine here but worth knowing. Finally, a payout approved by a reviewer goes to the bank without a second look at the seller's status, so a seller suspended in the meantime is still paid.

## Six promises

Look back at what one call to a slow bank asked of us. It comes to six things, and I'll number them, because the next five chapters keep returning to this list.

| | Promise | How the Kotlin app keeps it | Could a value carry it? |
|---|---|---|---|
| 1 | sequencing | commit, then call, then record; `bind()` stops at a `Left` | |
| 2 | typed errors | `Either`, with "unknown" kept apart from "declined" | |
| 3 | dependencies | constructor parameters | |
| 4 | time and retries | `within` on each step, a `Schedule`, one fixed key | |
| 5 | cancellation | no `runCatching` around `suspend`; hang up for real | |
| 6 | resources | `install` inside `resourceScope` | |

The code keeps all six, and I'd run it, once the gaps above are closed. Kotlin gave us good tools for every line. But look at how the middle column is kept. The compiler checks some of it, such as the type of a `Left`. Most of it depends on somebody remembering: that `runCatching` is wrong here and fine three files away, that this timeout and not that one, that the session goes through `install`. A new colleague who writes the obvious code will break a promise without a single warning.

The right-hand column is empty for now. Suppose that instead of *performing* the call to the bank, a function could return a description of it, with its possible errors, its needs and its cleanup attached, and we could hand that description to something that knows the rules. How many of the six rows could we fill in?

### Key Points

- No answer means unknown. Keep the payout `Approved`, and never refund on a timeout.
- Retry only what is unknown, always with the same key, chosen before the first attempt.
- `runCatching` swallows cancellation, and `Either.catch { withTimeout(…) }` never gives you a `Left`. Use `withTimeoutOrNull`.
- Tie closing to opening, and check from the server's side that cancelling really hangs up.
- A stored `Approved` row plus a sweep finishes whatever a crash or a silent bank left undone, for as long as the bank remembers the key.
