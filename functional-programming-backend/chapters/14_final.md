# Chapter 14. An Effect Type in Forty Lines

When a backend engineer hears "effect", the word that comes to mind is "side effect": the row that got written, the email that got sent, the thing a function did besides returning. It is a word about the past. Then you open the documentation of ZIO, or of the TypeScript library that is simply called Effect, and the word is on every page with nearly the opposite meaning. There an effect is something that has not happened. It is a value that describes some work, and you can hold it, pass it around and combine it with others for as long as you like, and nothing will happen until somebody runs it.

ZIO's documentation puts it bluntly: "[ZIO values do not actually do anything](https://zio.dev/reference/core/zio/); they are just values that model or describe effectful interactions." It is fair to ask what use a value is that does nothing. The quickest answer I know is to build one. We'll need about forty lines of Kotlin, and by the end the payout workflow will run on them.

## A future has already left

You have met types that seem to do this job. A `CompletableFuture<Money>` stands for a fee that isn't there yet, and so does a coroutine's `Deferred<Money>`. To see how they differ from a description, take a function that computes a fee and prints a line whenever it really does so. The program is `plan/src/main/kotlin/fairground/plan/v1/NotYet.kt`.

```kotlin
scene("CompletableFuture: created, never asked") {
    CompletableFuture.supplyAsync { feeAloud(amount) }
    Thread.sleep(100)
}
// … the same for Deferred, then awaited twice
scene("Plan: created, never run") {
    Plan.sync { feeAloud(amount) }
    Thread.sleep(100)
}
scene("Plan: run twice") {
    val fee = Plan.sync { feeAloud(amount) }
    println("  = ${fee.run(Unit)} and ${fee.run(Unit)}")
}
```

`Plan` is the type we are about to write. Here is how often the fee was worked out.

| What we did | Times the work ran |
|---|---|
| created a `CompletableFuture`, never asked for it | 1 |
| created a `Deferred`, never awaited it | 1 |
| awaited one `Deferred` twice | 1 |
| created a `Plan`, never ran it | 0 |
| ran one `Plan` twice | 2 |

A future is a receipt for work already under way. By the time you hold it, the request has gone to the bank. (A coroutine can be told to start lazily, but even then it runs once, and a second `await` gets the same result.) You can wait for the answer, but if the answer is bad there is nothing in your hand to try *again*. A retry needs the instructions, and a future doesn't carry them.

That is why `retryEither { … }` in Chapter 13 took a lambda instead of a result. A lambda is work that hasn't happened, so in a small way we have been using effects all along. What a bare lambda lacks is everything else: it doesn't say how it can fail or what it needs, and it has no operations of its own. Let's give it some.

## Version 0: a lambda with a name

Here is the smallest useful version, in `plan/src/main/kotlin/fairground/plan/v0/Plan.kt`. The name is ours. `Task` would have been the obvious choice, but ZIO already uses it for something similar.

```kotlin
/** Work that has been described and not done. Only run does it. */
class Plan<out E, out A>(private val work: () -> Either<E, A>) {
    fun run(): Either<E, A> = work()

    companion object {
        fun <A> succeed(value: A): Plan<Nothing, A> =
            Plan { value.right() }
        fun <E> fail(error: E): Plan<E, Nothing> =
            Plan { error.left() }
        fun <A> sync(action: () -> A): Plan<Nothing, A> =
            Plan { action().right() }
    }
}

fun <E, A, B> Plan<E, A>.map(f: (A) -> B): Plan<E, B> =
    flatMap { Plan.succeed(f(it)) }

fun <E, A, B> Plan<E, A>.flatMap(f: (A) -> Plan<E, B>): Plan<E, B> =
    Plan { run().flatMap { f(it).run() } }
```

A `Plan<E, A>` wraps a function that takes nothing and returns an `Either`. When it is run, it will fail with an `E` or succeed with an `A`. The three functions in the companion make the simplest plans: one that succeeds with a value you have, one that fails, and one that will carry out some action when the time comes.

The interesting line is the last. You know the shape of `flatMap` from Chapter 7: do this, then use its result to choose the next thing. Read what it does here, slowly. It returns a new `Plan`. Inside the braces is what *will* happen on `run`: run the first plan, and if it succeeded, give its value to `f` and run whatever plan comes back. If it failed, the `flatMap` of `Either` skips the rest. No work is done while `flatMap` itself executes. It wraps two descriptions in a bigger one.

So a whole workflow can be assembled with `flatMap`, step after step, and at the end we hold one value and have still done nothing. Then a single call to `run`, somewhere at the edge of the program, carries it all out.

This gives us back something from Chapter 2. There we asked whether a call can be replaced by its result without changing the program, and code that talks to a bank failed the test. A function that returns a `Plan` passes it. Calling `requestPayout(request)` twice, or once and reusing the value, comes to the same thing, because the call has no side effect. It only says what should be done. The doing has been pushed out to `run`, and `run` is one line that you can point at.

That is enough for the definition we need for the rest of the book. An **effect** is a value that describes work waiting to be run. Whatever runs it is called a **runtime**, and a library that supplies such a type along with a good runtime is usually called an **effect system**.

## Version 1: what the work needs

Our first version tells callers what can go wrong and what comes out. It is silent about what goes in. A plan that saves a payout would have to capture a store in its lambda, and you couldn't tell from the type.

The fix is to let `work` take a parameter, the environment, and to put its type in front. This is `v1/Plan.kt` without its package and import lines.

```kotlin
/** Work that has been described and not done. Only run does it. */
class Plan<in R, out E, out A>(private val work: (R) -> Either<E, A>) {
    fun run(env: R): Either<E, A> = work(env)

    companion object {
        fun <A> succeed(value: A): Plan<Any?, Nothing, A> =
            Plan { value.right() }
        fun <E> fail(error: E): Plan<Any?, E, Nothing> =
            Plan { error.left() }
        fun <A> sync(action: () -> A): Plan<Any?, Nothing, A> =
            Plan { action().right() }
    }
}

fun <R, E, A, B> Plan<R, E, A>.map(f: (A) -> B): Plan<R, E, B> =
    flatMap { Plan.succeed(f(it)) }

fun <R, E, A, B> Plan<R, E, A>.flatMap(
    f: (A) -> Plan<R, E, B>,
): Plan<R, E, B> = Plan { env -> run(env).flatMap { f(it).run(env) } }

fun <R, E, F, A> Plan<R, E, A>.catchAll(
    f: (E) -> Plan<R, F, A>,
): Plan<R, F, A> =
    Plan { env -> run(env).fold({ f(it).run(env) }, { it.right() }) }

fun <R, E, A> Plan<R, E, A>.retry(times: Int): Plan<R, E, A> =
    if (times == 0) this else catchAll { retry(times - 1) }

fun <R, E, A, B> bracket(
    acquire: Plan<R, E, A>,
    release: (A) -> Plan<R, Nothing, Unit>,
    use: (A) -> Plan<R, E, B>,
): Plan<R, E, B> = Plan { env ->
    acquire.run(env).flatMap { resource ->
        try { use(resource).run(env) }
        finally { release(resource).run(env) }
    }
}
```

The file has 43 lines, 35 if you don't count the blank ones. That is the whole type, and three letters now describe any piece of work: `Plan<R, E, A>` needs an `R`, may fail with an `E`, and otherwise produces an `A`. Hold on to that sentence. With other punctuation, and once in another order, it will get you through the signatures of the next three chapters.

The `in` and `out` are what makes the letters pleasant to use. A plan that fails with `Nothing` can't fail and fits wherever a failing one is expected. A plan that needs `Any?` needs nothing in particular and fits everywhere too. Those same markers are the reason operators like `flatMap` are extension functions: a member `flatMap` would have to accept a function that hands back a plan with our `E` in it, and Kotlin won't let a class take in a type it has promised only to give out.

Now look at `retry`, because it answers the question of what such a value is good for. It is two lines long and contains no loop, no variable that changes and no special support from anywhere. It says: this plan, and if it fails, this plan again with one fewer try left. It can say "this plan again" because `this` is the instructions. `bracket` is the same kind of thing. It is an ordinary function that takes three plans, to open, to close and to use, and returns one plan that always closes. Retrying and cleaning up used to be things we did *around* a call. Here they are functions from plans to plans, and they fit together because they all speak the same type.

This is an old idea in functional programming. Simon Peyton Jones, writing about how Haskell talks to the outside world, described an approach "[in which actions are first class values](https://simon.peytonjones.org/assets/pdfs/tackling-awkward-squad.pdf)." First-class values are things you can store, pass and return, and the operators above do exactly that with actions.

### The payout workflow, described

`plan/src/main/kotlin/fairground/plan/v1/PayoutWorkflow.kt` puts the workflow of Chapters 11 to 13 on top of this. It is a study model: the store is a map in memory, with no transactions and no locks. The rules are the real ones. `decide` and `settle` come from the same core as before and have never heard of `Plan`.

```kotlin
fun requestPayout(
    request: PayoutRequest,
): Plan<Shop, PayoutRefused, Payout> =
    findSeller(request.sellerId).flatMap { seller ->
        findSame(request).flatMap { existing ->
            if (existing != null) Plan.succeed(existing)
            else open(request, seller).flatMap(::sendIfApproved)
        }
    }

fun open(
    request: PayoutRequest, seller: Seller,
): Plan<HasStore, PayoutRefused, Payout.Opened> = Plan { env ->
    val now = env.clock.instant()
    val month = YearMonth.from(now.atZone(UTC))
    val used = env.store.usedIn(month, seller.id)
    decide(request, seller, used, now).onRight { payout ->
        env.store.save(payout)
        env.store.save(seller.reserve(payout.details.amount))
    }
}

fun sendIfApproved(
    payout: Payout.Opened,
): Plan<Shop, Nothing, Payout> = when (payout) {
    is Payout.InReview -> Plan.succeed(payout)
    is Payout.Approved -> send(payout)
        .retry(3)
        .flatMap { outcome -> close(payout, outcome) }
        .catchAll { Plan.succeed(payout) }
}

/** One session for each attempt, closed whatever happens. */
fun send(
    payout: Payout.Approved,
): Plan<HasBank, BankUnavailable, BankOutcome> = bracket(
    acquire = Plan { env: HasBank -> env.bank.openSession() },
    release = { session ->
        Plan { env -> env.bank.closeSession(session).right() }
    },
    use = { session ->
        Plan { env -> env.bank.transfer(session, payout) }
    },
)
```

Read the signatures alone, as you would in a review. `send` needs a bank and can come back without an answer. `open` needs the store and can refuse. `sendIfApproved` has `Nothing` in the error position, so after it nobody has to think about `BankUnavailable`. The `catchAll` on its last line dealt with it by leaving the payout approved, and the compiler has checked that nothing else gets out.

`Shop` is the environment for the whole thing, and `HasStore` and `HasBank` are the two interfaces it implements. A step that needs only `HasBank` fits into a workflow that is given a `Shop`. A step that needs something `Shop` doesn't have will not compile there. I had to declare `Shop` by hand, because Kotlin has no type that says "both of these". The nearest thing is a type parameter with two bounds in a `where` clause, repeated on every function that needs it. Remember that when you see what ZIO does with an `&`.

To run it, call `requestPayout(request).run(shop)`. That call is where dependencies come in, so a test needs no container and no mocking library. It builds a `Shop` with the store and the bank it wants and passes it to the same plan. The bank here answers from a script and prints what it is asked, so we can watch the operators at work.

```text
--- retry: down twice, then ok
  bank: open session-1
  bank: transfer 475.20 -> down
  bank: close session-1
  bank: open session-2
  bank: transfer 475.20 -> down
  bank: close session-2
  bank: open session-3
  bank: transfer 475.20 -> ok
  bank: close session-3
  = Paid BNK-000001, fee 4.80, net 475.20
  balance 8020.00, open sessions 0

--- bracket: the transfer throws
  bank: open session-1
  bank: transfer 475.20 -> gibberish
  bank: close session-1
  threw: the client does not understand 'gibberish'
  balance 8020.00, open sessions 0
```

In the first scene, `retry(3)` repeats the entire bracket, so each attempt has a session of its own, opened and closed. (The Spring version kept one session for all four attempts. To get that here, move `.retry(3)` from the bracket to the transfer inside it.) In the second scene the fake bank throws, which is a defect and not a refusal. `E` doesn't mention it, `retry` and `catchAll` don't see it, and it flies straight out of `run`. The session is closed on its way past, and the payout is still approved, with its $480.00 reserved.

## A hundred thousand steps

Version 1 has a flaw that no example so far would reveal. I chained steps that each add one to a number, in two styles: adding every step to the end of a finished plan, and letting each step name the next, as a loop written with `flatMap` does.

| Steps | Version 1 | Version 2 |
|---|---|---|
| 100 | fine | fine |
| 1,000 | fine | fine |
| 100,000 | `StackOverflowError` | fine |

The results were the same for both styles. In version 1, `run` on the last plan calls `run` on the one before it, and so on back to the beginning, or forward to the end. Each step costs a few stack frames, and at the deepest point all of them are in use at once: before the first addition in one style, at the last addition in the other. A payout has five steps, so who cares? You would, once somebody writes a consumer that processes messages by calling itself at the end of each one. It would run well until the stack was full and then die.

What went wrong is that a version 1 plan is opaque. It is one function that contains other functions, and all you can do with a function is call it. Version 2 (`v2/Plan.kt`) keeps the same operators and writes each step down as data.

```kotlin
internal class Work<in R, out E, out A>(
    val work: (R) -> Either<E, A>,
) : Plan<R, E, A>

/** A step that needs another one to finish first. */
internal sealed interface Pending<in R, out E, out A> : Plan<R, E, A> {
    val first: Plan<*, *, *>
}

internal class FlatMap<R, E, A, B>(
    override val first: Plan<R, E, A>,
    val next: (A) -> Plan<R, E, B>,
) : Pending<R, E, B>
```

There are two more pending steps, `CatchAll` and `Finally`. `flatMap` is now a constructor call, `FlatMap(this, f)`, and visibly does nothing. `Plan` has become a sealed hierarchy like `Payout`, and just as `settle` looks at a payout and says what comes next, a function can look at a plan. That function is the interpreter, in `v2/Interpreter.kt`.

```kotlin
val waiting = ArrayDeque<AnyPending>()
var current = plan as AnyPlan
try {
    while (true) {
        when (val step = current) {
            is Work -> {
                val result = step.work(env)
                current = resume(result, waiting, env)
                    ?: return result as Either<E, A>
            }
            is Pending -> {
                waiting.addLast(step)
                current = step.first as AnyPlan
            }
        }
    }
} catch (defect: Throwable) {
    abandon(waiting, env, defect)
    throw defect
}
```

It is a loop with a list. If the current step is waiting for another, put it on the list and go to the one it waits for. If the current step is real work, do it, and take the result to `resume`, which walks back through the list to find who wanted it.

```kotlin
while (true) {
    when (val step = waiting.removeLastOrNull() ?: return null) {
        is FlatMap<*, *, *, *> -> if (result is Either.Right)
            return (step.next as (Any?) -> AnyPlan)(result.value)
        is CatchAll<*, *, *, *> -> if (result is Either.Left)
            return (step.handle as (Any?) -> AnyPlan)(result.value)
        is Finally<*, *, *> -> (step.finalizer as AnyPlan).run(env)
    }
}
```

A success goes to the nearest `FlatMap` and passes over the `CatchAll`s. A failure does the reverse. A `Finally` runs for both. If work throws, `abandon` goes through the same list and runs only the finalizers. When the list is empty, the result is the answer. (The casts are ugly because neighboring steps have different types and a list can hold only one. They stay inside this file.)

Follow a tiny plan, `Plan.succeed(1).flatMap { Plan.succeed(it + 1) }`. The loop meets a `FlatMap`, puts it on the list, and turns to its `first`. That is `Work`, which gives 1. `resume` takes the `FlatMap` off the list and calls its function, which returns a second `Work`. That gives 2, the list is empty, and 2 is returned. The pending work was in a list on the heap the whole time, and the stack stayed flat. That is why a hundred thousand steps are no trouble, for chains of `flatMap` at least, which is what I tested.

```mermaid
flowchart TB
  A[Your functions] -->|build| B[Plan: steps as data]
  B --> C[Interpreter loop]
  D[Environment] --> C
  C --> E[Either: refusal or payout]
```
Figure 1. The description on one side, the interpreter on the other

The workflow file didn't change between the versions except for its package name, and it printed the same output line for line. That tells you something about the split. The program says what should happen, in terms of a few operators, and how it gets carried out can be replaced underneath it. "The program is a value and the runtime executes it" sounds like philosophy until you have seen the `while` loop.

## What our loop doesn't know

So how much of Chapter 13 does this cover? The six promises again, with the last column filled in for `Plan`.

| | Promise | Does `Plan` carry it? |
|---|---|---|
| 1 | sequencing | yes: `flatMap`, and the first failure stops the chain |
| 2 | typed errors | yes: `E`, and `Nothing` once they are handled |
| 3 | dependencies | yes: `R`, supplied at `run` |
| 4 | time and retries | half: `retry`, with no pauses and no timeouts |
| 5 | cancellation | no |
| 6 | resources | yes: `bracket`, for a value, a failure or an exception |

The gaps have a common cause. Our interpreter runs on the caller's thread and does one step after another. While it is inside `step.work(env)` it can't look at a clock, so it can't cut a slow step short. No other thread has a handle on it, so nobody can ask it to stop. It has no way to put a plan aside while a reply is on its way, and no way to run two plans side by side and drop the loser of a race. Yes, you could add a `Thread.sleep` to `retry`, and the next time a bank was slow you would be back to a blocked thread.

All of those belong in the loop, and *that* is where a library earns its place. Since every step passes through the interpreter, the interpreter is a natural place to check between steps whether somebody has asked us to stop, to park work that is waiting, and to run the finalizers when a plan is abandoned halfway. Doing this correctly on many threads is hard. Please don't ship ours. It is a model for understanding the next chapters, and in a Kotlin service I would stay with the style of Chapters 11 to 13.

I should also say what I couldn't find. I looked for studies that measure whether effect systems make teams faster or their software more reliable, and found none for ZIO, Effect or Cats Effect. The arguments in the rest of this book are about design, and you can judge them by reading the code.

## Where did my stack trace go?

There is a price, and we can already measure it with our own loop. Take a bug: nobody checked the balance, and $480.00 is reserved from an account with $60.00. `Money` refuses to go negative and throws. The code has three functions, `requestPayout`, which calls `openPayout`, which calls `reserveBalance`. First as plain Kotlin functions, with packages shortened:

```text
IllegalArgumentException: negative money: -42000
  at …Money$Companion.ofCents-ywGtlCM(Values.kt:38)
  at …Money.minus-e78SDjs(Values.kt:30)
  at …Seller.reserve-g_434Ag(Seller.kt:17)
  at …PureTraceKt.reserveBalance-Z-DpOtw(PureTrace.kt:11)
  at …PureTraceKt.openPayout-Z-DpOtw(PureTrace.kt:8)
  at …PureTraceKt.requestPayout-Z-DpOtw(PureTrace.kt:6)
  at …PureTraceKt.main(PureTrace.kt:14)
  at …PureTraceKt.main(PureTrace.kt)
```

You can read the story from bottom to top. Now the same three functions returning a version 2 `Plan`:

```text
IllegalArgumentException: negative money: -42000
  at …Money$Companion.ofCents-ywGtlCM(Values.kt:38)
  at …Money.minus-e78SDjs(Values.kt:30)
  at …Seller.reserve-g_434Ag(Seller.kt:17)
  at …PlanTraceKt.reserveBalance_Z_DpOtw$lambda$0(PlanTrace.kt:19)
  at …Plan$Companion.sync$lambda$0(Plan.kt:20)
  at …InterpreterKt.interpret(Interpreter.kt:22)
  at …Plan.run(Plan.kt:9)
  at …FlatMap.run(Plan.kt:33)
  at …PlanTraceKt.main(PlanTrace.kt:23)
  at …PlanTraceKt.main(PlanTrace.kt)
```

`requestPayout` and `openPayout` are gone. They had nothing to hide. They had simply finished: each returned its description, and by the time the work ran, there was nothing beneath it on the stack but the loop. A debugger shows you the same view at a breakpoint. The stack tells you where the interpreter is, and not how your program got there.

This is the root of the common complaint that effect systems ruin stack traces, and it is fair as far as it goes. But a runtime that sees every step can also keep its own record of them, and the mature libraries do. I put the same bug through ZIO and Effect.

| Version | Lines | Ours | Functions named |
|---|---|---|---|
| plain functions, Kotlin | 9 | 8 | all three |
| `Plan`, version 2 | 11 | 10, of which 4 are `Plan` | the last |
| ZIO, the exception's own stack | 11 | 4 | the last |
| ZIO, `Cause.prettyPrint` | 10 | 9 | all three |
| Effect, the error's own stack | 16 | 4 | none |
| Effect, `Effect.fn` and `Cause.pretty` | 10 | 9 | all three |

If you print the raw exception, you lose the story. If you let the library print its own trace, you get it back, with conditions. ZIO names a function only if it still had something left to do when the failure happened. A function whose last act is to hand over to the next leaves no mark. Effect named the functions only when I had wrapped them in `Effect.fn` with a name, and the same code in its plain generator style showed none of the three. (I raised Node's stack trace limit to 100 for the Effect runs.) So the information isn't lost, but somebody on the team has to know where to ask for it, and your logging setup has to ask too.

Pure functions have no such trouble at any version. That is one more argument for keeping rules like `decide` out of any effect type, as we did here without changing a line of the core.

## One and a half boxes left

Count the table above: four promises carried, one half carried, one not at all. The first four came almost free with the decision to describe work before doing it. The remaining box and a half, time limits and cancellation, need a runtime that can wait, interrupt and clean up across threads.

ZIO is such a runtime, for Scala. Its central type has three parameters, in the order `R`, `E`, `A`, and you can now say what each one is for.
