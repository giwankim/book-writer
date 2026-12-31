# Chapter 17. Effect: The Same Idea in TypeScript

"It's like Scala and Spring Boot had a baby and the baby was in typescript." That was [theflyinghorse on Hacker News](https://news.ycombinator.com/item?id=49928384), the day after Effect 4.0 came out in the fall of 2026. It's one person's joke, and I can't think of a better introduction for a reader of this book. You know what Spring Boot is, and you have just spent two chapters with the Scala side of the family.

The family resemblance is no accident. The [ZIO project's FAQ](https://zio.dev/faq/) says of Effect: "It is not a fork or a direct port of ZIO's codebase, but ZIO is its main source of inspiration." So you already know the ideas in this chapter. An effect is a value that describes work, a runtime carries it out, and the type says what may go wrong and what is needed. What is new is the language underneath, and it changes more than you'd expect. TypeScript has no checked exceptions, usually a single thread that you mustn't block, and a type system that was laid over JavaScript after the fact. I think that explains much of the enthusiasm.

## Enough TypeScript to follow along

If you write Kotlin, you can read most TypeScript without help. Four things will trip you up.

The first is that types are compared by shape. Two types with the same fields are interchangeable, whatever they are called, so a plain `type SellerId = string` protects nobody. Our `app-effect/src/domain.ts` gets around that with an intersection that adds an imaginary field.

```typescript
type Brand<T, Name> = T & { readonly __brand: Name }

export type SellerId = Brand<string, "SellerId">
export type Money = Brand<number, "Money">
```

The field exists for the compiler alone. At run time a `Money` is an ordinary number of cents, and JavaScript numbers are exact for whole numbers up to about nine quadrillion, which covers Fairground.

The second is the union, written with `|`. It is how TypeScript spells a sealed hierarchy. Each case is an object with a fixed string in a field, which we call `_tag` because Effect does, and a `switch` on that field narrows the type.

```typescript
export type BankOutcome =
  | { readonly _tag: "Accepted"; readonly reference: string }
  | { readonly _tag: "Declined"; readonly code: string }
```

The third is a function marked with a star. `function*` is a *generator*, one that can pause in the middle, hand something out, and be resumed later with an answer. JavaScript has had these since long before Effect. Effect uses `yield*` in such a function for what Scala writes as `<-` and Arrow as `.bind()`.

And `never` is Kotlin's `Nothing`, the type without values.

`domain.ts` imports nothing at all, by the way. It holds `decide`, `settle` and `feeFor` for the fourth time, returning a small `Result` type of its own. Everything from Chapters 5 to 9 works in TypeScript without a library.

## What a Promise doesn't tell you

The built-in type for work that takes time is `Promise`. It behaves like the futures we have met: creating one starts it. I ran the usual experiment.

```text
== a Promise is already running
  sending
  made the promise
  awaited twice: BNK-1 BNK-1

== an Effect is a description
  made the effect
  now run it twice
  sending
  sending
```

You could shrug at that, since Kotlin has `Deferred` and we got along. But look at what the type says. `Promise<Payout>` promises a payout. It has no place for a reason why there may not be one, and in a `catch` block the error has type `unknown`, because JavaScript can throw anything, including the number 7. A Java developer who misses checked exceptions, or a Kotlin developer with a sealed class of refusals, has nothing here to hold on to. A promise can't be cancelled either. Some functions accept an `AbortSignal`, an object that says "stop" to whoever listens, and you pass it along by hand, through every call, or you don't.

So the six promises of Chapter 13 start from a lower base in Node than on the JVM. Kotlin gave us structured concurrency, `suspend` functions the compiler understands, Arrow for errors, and Spring for wiring. The TypeScript developer picks a library for each of those, and the libraries haven't met. "[People came for the programming model](https://effect.website/blog/releases/effect/40/)," the Effect team writes, "an effect system with built-in typed errors, dependency injection, resource management, structured concurrency, and observability." They would say so, of course. But read it as a list of what JavaScript leaves out, and the attraction is easy to see.

How popular is it? The same announcement mentions 43.9 million downloads in one week of September 2026. Downloads on npm include every build server and every package that depends on it indirectly, so that number doesn't count users. The team's podcast has had engineers from Zendesk, Vercel and MasterClass, among others, talking about their use of it. It's in production in real companies, and I haven't found any measurement of what it did for them.

## The same three letters, in another order

Here is the workflow, from `app-effect/src/workflow.ts`.

```typescript
export const requestPayout = (
  request: PayoutRequest
): Effect.Effect<Payout, PayoutRefused, PayoutStore | BankClient> =>
  Effect.gen(function*() {
    const store = yield* PayoutStore
    const now = yield* currentTime
    const next = yield* store.transaction((tx) =>
      open(tx, request, now))
    return next._tag === "CallBank"
      ? yield* sendAndSettle(next.payout)
      : next.payout
  })
```

`Effect.Effect<A, E, R>` puts the success first, then the error, then the requirement. It's ZIO's type read backward. The order has a practical side: the last two default to `never`, so an effect that can't fail and needs nothing is simply `Effect.Effect<Payout>`, which looks as harmless as `Promise<Payout>`.

`Effect.gen` takes a generator and turns it into an effect. Each `yield*` hands an effect to the runtime, which carries it out and resumes the function with the result, or doesn't resume it if there was a failure. Between the `yield*` lines you write ordinary JavaScript, with `if` and `return` and `const`. To my eye this is the easiest of the notations in this book to read, and it's closest to Kotlin's `either` block. In `open`, a refusal looks almost like a `throw`.

```typescript
const seller = yield* tx.lockSeller(sellerId)
if (!seller)
  return yield* refuse({ _tag: "SellerNotFound", sellerId })
// … the same id again, or a reused one …

const { from, until } = monthOf(now)
const used = yield* tx.usedSince(sellerId, from, until)
const payout = yield* fromResult(decide(request, seller, used, now))

yield* tx.insert(payout)
yield* tx.save(reserve(seller, amount))
```

Lock, look, sum up, decide, write. It's the same order as in the other three services. The danger is the same as in Scala as well: write `tx.insert(payout)` and leave out the `yield*`, and you have made a description that nobody runs. TypeScript accepts a line that computes a value and drops it, so be glad of a linter here.

### A bar where ZIO has an ampersand

The requirement is `PayoutStore | BankClient`, where Scala had `PayoutStore & BankClient`. Do they disagree about whether you need both? They don't. ZIO's `R` is the type of the environment you must supply, and that must be a store *and* a bank. Effect's `R` is a list of the names of services still missing, and TypeScript writes a set of alternatives with a bar: anything still on the list is a store or a bank. You always need all of them. The [Effect documentation](https://effect.website/docs/additional-resources/coming-from-zio/) says that they "decided to diverge from ZIO" here, and the gain is that both type parameters now work the same way. Errors pile up in a union and requirements pile up in a union, and handling one takes it off the list.

That shows best with errors. This check, from `app-effect/labs/E17a.ts`, can refuse in two ways, and I deal with them one at a time.

```typescript
const oneLeft: Effect.Effect<
  string, Extract<PayoutRefused, { _tag: "SellerSuspended" }>
> = check(500).pipe(
  Effect.catchTag("BelowMinimum", (e) =>
    Effect.succeed(
      `asked for ${e.requested} cents, needs ${e.minimum}`))
)
```

`catchTag` handles the case with that `_tag`, and the type that comes out no longer contains it. Another `catchTag` for `SellerSuspended`, and the error type is `never`. In our Scala version the refusals are one `enum`, and `catchSome` left the type `PayoutRefused` as it was even though one case had been dealt with. TypeScript's unions are finer-grained, and here that's a real advantage.

It pays off when you forget something. `labs/broken/ForgottenRefusal.ts` claims to handle every refusal and handles six of the seven. The compiler's answer, wrapped and shortened:

```text
error TS2322: Type 'Effect<string | Payout,
  { readonly _tag: "MonthlyLimitExceeded"; … },
  BankClient | PayoutStore>'
is not assignable to type 'Effect<string | Payout, never, …>'.
```

It names the refusal that slipped through. A missing service is reported in the same style, with "Type 'BankClient' is not assignable to type 'never'." These messages are long, and they get longer as programs grow, but the useful word is in there.

Defects work as they do in ZIO. A bug that throws isn't in the type, `Effect.catch` lets it pass, and `Effect.catchDefect` is there for the rare place that must see it. The database adapter turns every SQL error into a defect, and the bank client turns "no answer" into a typed `BankUnavailable`. The reasoning is Chapter 6's, and you can probably recite it by now.

## The bank, for the last time

Three scripts, a fourth language. This is the policy in `app-effect/src/bank.ts`.

```typescript
/** Up to four attempts: at once, then after 100, 200 and 400 ms. */
export const patiently = <A, R>(
  attempt: Effect.Effect<A, BankUnavailable, R>
): Effect.Effect<A, BankUnavailable, R> =>
  attempt.pipe(
    within("2 seconds"),
    Effect.retry({
      schedule: Schedule.exponential("100 millis"),
      times: 3
    })
  )
```

`x.pipe(f, g)` means `g(f(x))`, written in the order things happen. TypeScript has no extension functions, so where Kotlin and Scala chain with a dot, Effect passes a value through a list of functions. The durations are strings, and they are typed: `"100 milis"` doesn't compile.

The session around it should need no explanation.

```typescript
send: (payout) =>
  Effect.acquireRelease(openSession, closeSession).pipe(
    Effect.flatMap((session) =>
      patiently(transfer(session, payout))),
    Effect.scoped,
    within("10 seconds")
  )
```

And these are the results, with the statistics shortened.

```text
== slow, ok: the first attempt runs out of time
Paid
+0 ms  slow  key …0480
+2106 ms  ok  key …0480  (already answered)
{"attempts":2,"transfers":1,"openSessions":0,…}

== down four times: no answer, so it stays Approved
Approved
+0 ms  down  key …0200
+158 ms  down  key …0200
+416 ms  down  key …0200
+875 ms  down  key …0200
two minutes later, resendStuck closes 1

== five sends, each interrupted after 300 ms
1: stopped, session closed, in 2 ms
…
5: stopped, session closed, in 2 ms
{"attempts":5,"transfers":1,"openSessions":0,…}
```

The five interrupted sends were all for the same payout, so the bank made one transfer and recognized the other four. As before, interrupting them brought no money back.

### Who tells the network?

In Chapter 13 we found that `await()` stops listening without hanging up. JavaScript has the same trap, and Effect has a place to deal with it. When you wrap a promise, your function receives an `AbortSignal`.

```typescript
Effect.tryPromise({
  try: async (signal): Promise<Answer> => {
    const url = baseUrl + path
    const response = await fetch(url, { ...init, signal })
    // … read and parse the body …
  },
  catch: (cause) => new BankUnavailable({ reason: String(cause) })
})
```

When the fiber is interrupted, the runtime fires the signal, and `fetch` closes the connection. If you ignore the parameter, everything compiles and all the tests on your side pass. I pointed both versions at a server that never answers and interrupted them after 100 milliseconds.

```text
== fetch(url)
  the fiber has stopped
  200 ms later the request is still open
== fetch(url, { signal })
  the fiber has stopped
  the server saw the caller hang up
```

This is the counterpart of `attemptBlockingInterrupt`. The runtime can pass on the message, and somebody at the bottom has to be listening. The Postgres driver isn't, so the store marks each statement uninterruptible and waits for it to end.

I also tried the poisoned sweep from the last chapter. `resendStuck` uses `Effect.forEach` with `concurrency: 3`, and when the oldest of six payouts dies at once, the other five go down with it, twice in a row, with no transfer made. That makes three implementations out of four with the same hole, in three languages, and the repair is the same: catch the defect for each payout, inside the `forEach`. A library can't know that six payouts have nothing to do with each other. And the retry policy can be tested without waiting here too. With Effect's `TestClock`, the attempts come at 0, 100, 300 and 700 virtual milliseconds, and both rehearsals together took 5 real ones.

If you know one library, a short list of names gets you a long way in the other.

| ZIO | Effect |
|---|---|
| `for { x <- work }` | `const x = yield* work` |
| `ZIO.fromEither` | `Effect.fromResult` |
| `catchAll`, `catchSome` | `catch`, `catchTag` |
| `attempt(…).orDie` | `Effect.promise(…)` |
| `timeoutFail` | `timeoutOrElse` |
| `foreachPar(…).withParallelism(3)` | `forEach(…, { concurrency: 3 })` |
| `fork` | `forkChild` |

## Services and layers

A service in Effect is a class that serves as a name, a type and a key at once.

```typescript
export class BankClient extends Context.Service<BankClient, {
  readonly send: (
    payout: Approved
  ) => Effect.Effect<BankOutcome, BankUnavailable>
}>()("BankClient") {}
```

The declaration is odd to look at, and I would learn it as an idiom. TypeScript's interfaces are gone at run time, so there must be something real for the runtime to look up, and that is what the class and the string are for. Spring solves the same problem with `Class` objects and bean names. After that, `yield* BankClient` asks for the service and adds `BankClient` to the requirements, and a `Layer` supplies it.

```typescript
export const appLayer = Layer.mergeAll(
  payoutStoreLayer(FAIRGROUND_DB),
  bankClientLayer(BANK_URL),
  clock
)
```

The store's layer opens a connection pool and closes it when the application shuts down. If you followed `ZLayer`, there is nothing more to say.

## Parsing at the door

Chapter 8 parsed requests with functions we wrote ourselves. TypeScript programs need this more than Java programs do, since there is no Jackson binding JSON to classes: `JSON.parse` gives you a value of type `any`, and believing in its shape is up to you. Effect comes with a module called `Schema`, in which one value describes a type, its checks, and its translation from and to JSON. The request is in `app-effect/src/request.ts`.

```typescript
const MemoText = text(NOT_BLANK, "blank").pipe(
  Schema.refine(
    (s): s is Memo => s.length <= MAX_MEMO,
    { message: "too-long" }
  )
)

export const PayoutBody = Schema.Struct({
  payoutId: PayoutIdText,
  amount: MoneyText,
  memo: MemoText
})
```

`text` is a small helper of ours for "a string that must match this pattern, or else this code". What you get by decoding a `PayoutBody` has a `PayoutId`, a `Money` and a `Memo` in it, so this is parsing in the sense of Chapter 8, and the unchecked strings stop at this file. By default, decoding stops at the first problem. An option collects them all, and I asked for both.

```text
== errors: "first" (the default)
[{"path":["payoutId"],"message":"not-a-uuid"}]

== errors: "all"
[{"path":["payoutId"],"message":"not-a-uuid"},
 {"path":["amount"],"message":"not-a-decimal"},
 {"path":["memo"],"message":"blank"}]
```

You will recognize the difference between chaining and combining. The same schema runs backward and turns 48000 cents into `"480.00"` again. I did have to work to get our short field codes out of it, and if you count lines, the hand-written parser in the Kotlin core isn't longer. A schema earns more when you have forty request types and want documentation generated from them. For one, I'd have been happy with a function.

## Does it take over the whole application?

This is the objection you'll hear most, and it was raised in the same Hacker News discussion that gave us the opening joke. "[Is there a way to implement Effect without it becoming a leaky abstraction that takes over your whole app?](https://news.ycombinator.com/item?id=49928383)" asked a reader called chrysoprace. One answer, [from ruby14](https://news.ycombinator.com/item?id=49928787), was that "the call-site where you run it is the boundary of your Effect program so you can make your app as much or as little Effect as you want."

We can test that, because I built our service that way. `app-effect/src/server.ts` is a plain `node:http` server without any framework. Effect appears inside one handler.

```typescript
// Built once. Every request shares its pool and its bank client.
const runtime = ManagedRuntime.make(appLayer)

async function handlePayouts(
  sellerId: string,
  req: IncomingMessage,
  res: ServerResponse
) {
  const body = readBody(await text(req))
  const reply = await runtime.runPromise(postPayout(sellerId, body))
  send(res, reply)
}
```

The line with `runPromise` is the border. Above it is ordinary async JavaScript, and below it are effects. `postPayout` has already turned every refusal into a reply, so what can still come out of `runPromise` as a rejected promise is a defect, and the server answers that with a 500 and logs it.

```mermaid
flowchart TB
  A[Plain Node handler] -->|runPromise| B[requestPayout effect]
  B --> C[Plain domain functions]
  B --> D[Adapters]
  D --> E[Postgres driver]
  D --> F[fetch]
```
Figure 1. Effect in the middle: plain JavaScript above it, plain functions and plain libraries below

So ruby14 is right. You can put it in one handler, and the service gives the same thirteen answers as the other three. The people who say it spreads have a point as well. `store.ts` returns effects and `bank.ts` returns effects, so an older handler that wants to use the same store must call `runPromise` or get a second store. Within an application, whatever is used by effect code tends to become effect code.

And there is a price at the bottom edge, where it meets libraries that don't know it. "[The moment you hit a library that doesn't speak Effect, you're writing adapters, and those adapters become the most fragile part of your codebase](https://www.reddit.com/r/typescript/comments/1rp2b5b/rustlike_error_handling_in_typescript/oak9ycq/)," wrote AffectionateMath1251 on Reddit in March 2026. I wrote two, for `pg` and for `fetch`, and I'd sign that. The adapter for `pg` has to know that the driver runs one statement at a time, that a failed `rollback` means the connection must be destroyed, and that a lost idle connection crashes the Node process unless somebody listens for the event. The compiler had no view on any of it. When I review an Effect codebase, I start with the files that contain `tryPromise` and `Effect.promise`.

One more habit belongs at this border. Chapter 14 showed that Effect's error reports named our functions only when they had been wrapped in `Effect.fn` with a name. This service uses plain `Effect.gen`, so a defect in it comes back without them. If you adopt Effect, use `Effect.fn` from the first day for every function that deserves a line in a stack trace.

Not everything is worth adapting. The core returns its own `Result`, and the bridge is a function of four lines.

```typescript
/** The core's Result, on Effect's two channels. */
const fromResult = <E, A>(result: Result<E, A>): Effect.Effect<A, E> =>
  result._tag === "Ok"
    ? Effect.succeed(result.value)
    : Effect.fail(result.error)
```

I could have used the library's `Result` type in the core and saved the four lines. Then every change of the library's major version would have reached into the rules, and there has just been a large one.

### How far would plain TypeScript get you?

Quite far, for some services. `domain.ts` shows that sealed refusals and a pure `decide` need no library. A handler that makes one call can pass `AbortSignal.timeout(2_000)` to `fetch`, put the cleanup in `finally`, and return a `Result` that its caller has to inspect. If the call is safe to repeat, a retry loop is ten lines. I would write that before I'd introduce Effect for it.

It stops being comfortable when the pieces have to work together. Our `send` needs a limit for each attempt, another for all of them, a session that is closed when either limit fires, and a caller who may give up at any moment. With promises, each of those is a signal or a `finally` that you connect by hand to the others, and forgetting a connection produces no error. That is where I'd begin to consider the library. Kotlin developers get to that point later, since their coroutines already tie these things together.

## Two dialects

Effect 4.0 was released on September 30, 2026. It rewrote the core, and the Effect team's own benchmarks report large improvements over 3.x, such as a minimal bundle of 7.1 kB where it used to be 35.6. For a backend, the more important news may be a support policy, with bug fixes for this major version until at least September 2029. It also renamed a good many things. As of December 2026, much of what you'll find when you search is written for version 3, including some pages of the library's own documentation. An AI assistant that learned from them will write version 3 at you with great confidence.

| Version 3 | Version 4 |
|---|---|
| `Context.Tag`, `Effect.Service` | `Context.Service` |
| `Effect.catchAll` | `Effect.catch` |
| `Effect.fork` | `Effect.forkChild` |
| `Either` | `Result` |
| `yield* fiber` | `yield* Fiber.join(fiber)` |

There are more in the [migration guide](https://github.com/Effect-TS/effect/tree/main/migration), and names marked unstable, the HTTP modules among them, can still change. That's why this service uses `node:http`.

Here is a version 3 program. It asks a bank to send $475.20 in a separate fiber, waits for the answer, and settles for "no answer" if the send fails. Before you read on, translate it with the table.

```typescript
export class Bank extends Context.Tag("Bank")<Bank, {
  send: (cents: number) => Effect.Effect<string, Error>
}>() {}

export const program = Effect.gen(function*() {
  const fiber = yield* Effect.fork((yield* Bank).send(47_520))
  return yield* fiber
}).pipe(Effect.catchAll(() => Effect.succeed("no answer")))
```

You should end up with this.

```typescript
export class Bank extends Context.Service<Bank, {
  send: (cents: number) => Effect.Effect<string, Error>
}>()("Bank") {}

export const program = Effect.gen(function*() {
  const fiber = yield* Effect.forkChild((yield* Bank).send(47_520))
  return yield* Fiber.join(fiber)
}).pipe(Effect.catch(() => Effect.succeed("no answer")))
```

The string moved to the second pair of parentheses, `fork` says whose child the fiber is, and joining is spelled out. If you got that, consider what else you just did. You read a program in a language you may never have used, in two versions of a library, and you know what it needs, that it can't fail with a typed error, and that nothing has been sent yet.

### Key Points

- `Effect<A, E, R>` is ZIO's type in another order. Both errors and requirements accumulate in unions, and you need every service in the list.
- `yield*` in `Effect.gen` plays the part of `<-` and `bind()`. An effect left standing on a line without it is described and never run.
- `catchTag` removes one case from the error type, so the compiler can tell you which refusal you forgot.
- Pass the `AbortSignal` on. Without it, an interruption stops your code and leaves the request open.
- You can keep Effect inside one handler. The cost sits in the adapters at the edges, so keep the rules free of it and review the adapters first.
