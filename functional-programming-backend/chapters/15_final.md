# Chapter 15. ZIO: The Same Service as a Value

```scala
def requestPayout(request: PayoutRequest)
    : ZIO[PayoutStore & BankClient, PayoutRefused, Payout] =
  for {
    now    <- Clock.instant
    store  <- ZIO.service[PayoutStore]
    step   <- store.transaction(tx => open(tx, request, now))
    payout <- finish(step)
  } yield payout
```

You have seen these lines before. In Chapter 1 I asked you to read the type and leave the arrows alone. Since then you have written `flatMap` by hand, watched an interpreter loop work through a list of steps, and seen a workflow declare what it needs in a type parameter called `R`. So try again now, before I say anything about Scala. What does this function need? How can it say no? And when somebody calls it, has a payout been requested?

If your answers were "a store and a bank", "with a `PayoutRefused`", and "no", you can already read the most important line of a ZIO program. The rest is notation, and there is less of it than you may fear.

## Enough Scala to read a payout

This book won't teach you Scala. To follow the next two chapters you need to recognize about fifteen pieces of syntax, and nearly all of them have a Kotlin spelling that you know.

| Scala | Kotlin |
|---|---|
| `def f(x: Int): String = …` | `fun f(x: Int): String = …` |
| `List[Payout]` | `List<Payout>` |
| `case class Seller(…)` | `data class Seller(…)` |
| `enum`, `sealed trait` | `sealed interface` |
| `p match { case x: Paid => … }` | `when (p) { is Paid -> … }` |
| `x => x + 1`, or `_ + 1` | `{ x -> x + 1 }`, or `{ it + 1 }` |
| `Option[Seller]` | `Seller?` |
| `Left(e)`, `Right(a)` | `e.left()`, `a.right()` |
| `A & B` | both an `A` and a `B` |

Type arguments go in square brackets, and `A => B` is the type of a function from `A` to `B`. The last expression of a block is its value, so `return` hardly ever appears. `object` holds what Java would make static, and a `trait` is an interface. An `Option` is either `Some(x)` or `None`. A pattern can take a value apart, as `Some(x)` does, or a pair, `(a, b)`; it may carry a condition after `if`, and `_` in it means "anything". Braces that begin with `case` are a function that matches on its argument. A method may take its arguments in two sets of parentheses, usually so that the last one can be a block. A string needs an `s` in front before `$name` works in it. I have written the code with braces, because that looks most like Java and Kotlin; you will also meet Scala 3 code that uses indentation instead, and it means the same.

That leaves the `for`. It isn't a loop here. A Scala `for` with arrows is a way to write a chain of `flatMap` calls without the nesting, and the compiler translates it into one. Here is `requestPayout` with the translation done by hand.

```scala
Clock.instant.flatMap { now =>
  ZIO.service[PayoutStore].flatMap { store =>
    store.transaction(tx => open(tx, request, now)).flatMap { step =>
      finish(step).map(payout => payout)
    }
  }
}
```

It type-checks to the same thing. Each `x <- work` says: when `work` is done, call its result `x` and go on with the lines below. The `yield` at the end is a `map` over the last step. If you think of `val x = work.bind()` in an Arrow `either` block, you have the right picture, and you will also find the two other forms you need: `_ <- work` runs a step and ignores its result, as you'd write `work.bind()` on a line by itself, and `x = expression` inside a `for` names an ordinary value with nothing to run.

`for` works for any type with `flatMap` and `map`, so it isn't tied to effects. The Scala version of `decide` uses it on plain `Either`s. This is from `app-zio/src/main/scala/fairground/zio/domain/Rules.scala`.

```scala
for {
  _ <- ensure(
    seller.status == SellerStatus.ACTIVE,
    SellerSuspended(seller.id)
  )
  _ <- ensure(amount >= Minimum, BelowMinimum(Minimum, amount))
  _ <- ensure(
    amount <= seller.available,
    InsufficientBalance(seller.available, amount)
  )
  // … the monthly limit …
} yield {
  // … build the payout …
}
```

The four rules, in the same order, and the first `Left` ends the chain. Nothing in the `domain` package imports ZIO. We have now written this function in Java, Kotlin and Scala, and it has been the same function each time. If you only wanted to know what Fairground's rules are, you could stop reading the Scala service at the edge of that package, and that is how I'd suggest you approach any ZIO codebase you inherit: find the part that has no `ZIO` in its types and read it first.

(Scala teams usually build with sbt. This module uses Gradle, so that one build covers everything on the JVM in the companion code.)

## Building it does nothing

`ZIO[R, E, A]` has the same three letters as our `Plan`, in the same order. It needs an `R`, may fail with an `E`, and otherwise produces an `A`. Scala's own `Future` is a useful contrast, since it plays the part that `CompletableFuture` played in Chapter 14.

```scala
val greeting = Future(println("  hello from the Future"))
// … later, in the other half of the program …
val greeting = ZIO.succeed(println("  hello from ZIO"))
```

I built each value, looked at whether anything had happened, and then asked for it twice.

```text
Future
  hello from the Future
  built it, and it has already run
  waited for it again
ZIO
  built it, and nothing has happened
  hello from ZIO
  ran it
  hello from ZIO
  ran the same value again
```

The `Future` said hello once, when it was made. The `ZIO` value was silent until it was run and said hello each time. That is the behavior of our forty-line type, and most of what you learned about `Plan` carries over under another name.

| `Plan` | ZIO |
|---|---|
| `Plan<R, E, A>` | `ZIO[R, E, A]` |
| `Plan.succeed(a)`, `Plan.fail(e)` | `ZIO.succeed(a)`, `ZIO.fail(e)` |
| `Plan.sync { … }` | `ZIO.succeed(…)`, `ZIO.attempt(…)` |
| `Plan { env -> … }` | `ZIO.service[…]` |
| `catchAll` | `catchAll` |
| `retry(3)` | `retry(schedule)` |
| `bracket` | `ZIO.acquireRelease` |
| `run(env)` | `provide(…)`, then a runtime |

One row deserves a warning. `ZIO.succeed(println("…"))` looks as if `println` ran first and its result were handed over, as it would in Java. It doesn't. The parameter of `ZIO.succeed` is declared *by name*, which in Scala means that the argument is wrapped in a lambda automatically. Nothing at the call site tells you so. ZIO has two such constructors because of what may go wrong inside: `succeed` is for code that shouldn't throw, and `attempt` is for code that might, so it puts the exception in the error channel.

So where does it finally run? A ZIO program has an edge, as ours had. In `app-zio/src/main/scala/fairground/zio/Main.scala` it is a single object.

```scala
object Main extends ZIOAppDefault {
  // …
  val run: Task[Nothing] =
    ZIO.scoped(sweep.forkScoped *> serve).provide(
      Server.defaultWithPort(env("PORT", "8083").toInt),
      HttpBankClient.layer(env("BANK_URL", "http://localhost:9090")),
      JdbcPayoutStore.layer,
      JdbcPayoutStore.dataSource(env("FAIRGROUND_DB", "fairground"))
    )
}
```

`run` is a value, a description of the entire application: serve HTTP, sweep in the background, and here is what those two need. (`*>` means "and then", keeping the second result.) `ZIOAppDefault` supplies the `main` method that hands the description to the runtime. Everything else in the module builds values, and if you are looking for the place where side effects start, this is it.

### Reading the shorter names

You won't often see all three parameters in a signature, because ZIO has aliases for the common cases.

| Alias | Long form | In words |
|---|---|---|
| `UIO[A]` | `ZIO[Any, Nothing, A]` | needs nothing, can't fail |
| `URIO[R, A]` | `ZIO[R, Nothing, A]` | needs an `R`, can't fail |
| `IO[E, A]` | `ZIO[Any, E, A]` | needs nothing, may fail with `E` |
| `Task[A]` | `ZIO[Any, Throwable, A]` | may fail with any exception |

`Any` as a requirement reads oddly at first. A step that is satisfied with any environment whatsoever needs nothing from it, which is what `Any?` meant in `Plan`. And `Nothing` in the middle is a type with no values, so an error of that type can never be produced.

`Task` is the one to be suspicious of. "May fail with any `Throwable`" is hardly more than you know about a Java method before you have read it. If a whole codebase is written in `Task`, its authors use ZIO for concurrency and have left typed errors alone. That is a legitimate choice, but it tells you how much to expect from the signatures.

## Two kinds of failure, and only one in the type

Our core returns `Either`. ZIO has an error channel. The bridge between them is one call.

```scala
def opened(
    seller: Seller, amount: String
): IO[PayoutRefused, Payout.Opened] =
  ZIO.fromEither(decide(request(seller, amount), seller, usd("0"), Now))
```

A `Left` becomes a failure, a `Right` becomes a success, and `decide` doesn't notice. That's the whole integration. From there, `catchSome` handles the failures it names and `catchAll` handles whatever there is. I ran both, along with a deliberate bug, a subtraction that takes $480.00 from $60.00. The program is `app-zio/src/test/scala/fairground/zio/labs/E15b.scala`.

```text
== decide, lifted with ZIO.fromEither
Tomas,   $480.00      Success 475.20
Candles, $480.00      Fail    InsufficientBalance(60.00,480.00)
== catchSome handles one refusal
Candles, $480.00      Success only 60.00 available
Tomas,   $5.00        Fail    BelowMinimum(10.00,5.00)
== catchAll handles all of them
Tomas,   $5.00        Success refused: BelowMinimum(10.00,5.00)
== a defect goes past catchAll
$60 - $480            Die     java.lang.IllegalArgumentException:
                              negative money: -42000
same, catchAllDefect  Success negative money: -42000
```

After `catchAll`, the type becomes `UIO[String]`. The `E` is gone, because there is nothing left to handle, and the compiler holds you to that. Put another `catchAll` on a value that can't fail and it won't compile: "This error handling operation assumes your effect can fail. However, your effect has Nothing for the error type, which means it cannot fail, so there is no need to handle the failure." I like that message. A handler for a case that can't occur is dead code. (Java has the same rule for checked exceptions, and only for those.)

The last two lines of the output are the ones to remember when you review ZIO code. The bug threw an `IllegalArgumentException`. The type of that effect was `IO[PayoutRefused, Money]`, which doesn't mention the exception, and `catchAll` let it through. ZIO calls this a *defect* and says that the effect *died*, as opposed to *failed*. It is the same line we drew in Chapter 6, now drawn by the library: typed errors are in `E`, and a bug travels separately, past every handler for typed errors. The operators that do see it mostly have `Defect` or `Cause` in their names.

This also means that `UIO` promises less than it seems to. "Can't fail" is short for "has no expected failure". It can still die of a bug or of a lost database connection, and it can still be told to stop, which is a third way to end that Chapter 16 takes up.

### Deciding which is which

Somebody has to sort real exceptions into the two channels, and the place to do it is where the exception enters. In Kotlin we let database exceptions fly past us. In ZIO the same decision takes a word. Every statement in `JdbcPayoutStore.scala` goes through one method.

```scala
/** Every SQL error is a defect: no caller has anything better
    to do with it. */
private def statement[A](sql: String, args: Seq[Any])(
    run: PreparedStatement => A
): UIO[A] =
  ZIO.attemptBlocking {
    val prepared = connection.prepareStatement(sql)
    // … set the arguments, run it, close it …
  }.orDie
```

`attemptBlocking` gives a `Task`, because JDBC may throw. `.orDie` moves all of its errors to the defect channel, and a `UIO` comes out. The question we settled in Chapter 6, whether the caller would do something different, now has a visible answer in the code, and you can search a codebase for `orDie` to find most of the places where somebody answered no.

The bank client answers yes for one kind of exception.

```scala
ZIO.attemptBlockingInterrupt {
  val response = http.send(request.build(), BodyHandlers.ofString())
  Answer(response.statusCode(), response.body())
}.refineOrDie {
  case e: IOException => BankUnavailable(e.toString)
}
```

An `IOException` means that we have no answer from the bank, and it becomes a typed `BankUnavailable`. Any other exception is our own mistake, and it dies. Compare this with the two `catch` clauses in Chapter 13. The judgment is the same one, made in the same place.

## What R is for

Look again at the first type parameter of `requestPayout`: `PayoutStore & BankClient`. The `&` makes an intersection type, a value that is both. In Chapter 14 I had to invent a `Shop` interface by hand, since Kotlin has no such type and offers only a `where` clause with two bounds. Here nobody wrote the combination down first. `open` works inside a transaction and asks for nothing. `ZIO.service[PayoutStore]` needs a store. `finish` needs both, because it may call the bank and record the answer. The compiler adds these up along the `for`, and if I had claimed less in the signature than the body needs, it would have objected.

To run such a value, something has to take the requirement away. That is what `provide` did in `Main`. It accepts *layers*, recipes for building services, and Chapter 16 looks at those. For now I want to show you what happens when one is missing. This is `app-zio/src/broken/ForgotTheBank.scala`.

```scala
// requestPayout needs a store and a bank. Only the store is provided.
def start(request: PayoutRequest): IO[PayoutRefused, Payout] =
  requestPayout(request).provide(
    JdbcPayoutStore.layer,
    JdbcPayoutStore.dataSource("fairground")
  )
```

The compiler's answer, shortened:

```text
──── ZLAYER ERROR ────────────────────────────────────────

 Please provide a layer for the following type:

   1. fairground.zio.BankClient

──────────────────────────────────────────────────────────
```

A Spring application with a missing bean compiles and then refuses to start, with a message much like this one. Both mechanisms work. The ZIO one speaks up earlier, before there is anything to start.

They also tell a *reader* different things. In the Kotlin service, `RequestPayout` lists its collaborators in the constructor, and you know that the class as a whole uses a store and a `SendPayout`. The type of a ZIO value speaks for one function. `finish` needs both services. `open` has no `R` at all, so unless somebody has gone around the types, with an HTTP call hidden inside a `ZIO.attempt`, you know without reading its body that it doesn't call the bank. When you review a change and an extra `& BankClient` turns up in a signature that used to be free of it, you have learned something before reading the implementation.

The type isn't a complete inventory, though. The first line of `requestPayout` reads the clock, and no clock appears in `R`, although the constructor in Kotlin does list one. ZIO 2 treats the clock, the console, random numbers and system properties as services that every program has, and leaves them out of the signature to keep it short. You can still replace them, and the tests in the next chapter will replace the clock. But remember it when you read "needs nothing" in a type: a `UIO[Money]` can depend on what time it is. The database, too, is only visible for as long as nobody hides it. The layer that builds the store swallows the `DataSource`, and from then on the type says "a store" and no more. That is what an interface is for, and it means that `R` shows you the collaborators one level down, as a constructor does.

Not every message is as friendly as the box above. If you leave out `provide` altogether and pass a value with requirements where none are expected, you get a type mismatch five lines long, and in our project the compiler then suggested an import that has nothing to do with the problem. You learn to look for the lines "Found" and "Required" and compare the first bracket. For a newcomer that is a real cost, and it comes in the first week, when there are plenty of others.

## The whole request

Now the function that does the work, from `app-zio/src/main/scala/fairground/zio/PayoutWorkflow.scala`. You know the Kotlin version from Chapter 11: gather, decide, save.

```scala
private def open(
    tx: PayoutTx,
    request: PayoutRequest,
    now: Instant
): IO[PayoutRefused, NextStep] =
  for {
    seller <- tx.lockSeller(request.sellerId)
                .someOrFail(SellerNotFound(request.sellerId))
    known  <- tx.findPayout(request.payoutId)
    step   <- known match {
                case None => openNew(tx, request, seller, now)
                case Some(payout) if matches(payout, request) =>
                  ZIO.succeed(Reply(payout))
                case Some(_) =>
                  ZIO.fail(PayoutIdReused(request.payoutId))
              }
  } yield step
```

`someOrFail` turns an absent seller into a refusal, which `ensureNotNull` did for us in Arrow. The seller is locked first, then the payout is looked up, then there are three cases. For a new payout, `openNew` carries on.

```scala
  // … the start of this month and of the next …
  for {
    used   <- tx.usedSince(seller.id, startOf(month), startOf(next))
    opened <- ZIO.fromEither(decide(request, seller, used, now))
    _      <- tx.insert(opened)
    _      <- tx.save(seller.reserve(opened.details.amount))
  } yield opened match {
    case approved: Payout.Approved => CallBank(approved)
    case inReview: Payout.InReview => Reply(inReview)
  }
```

Put it beside the Kotlin.

```kotlin
val used = usedThisMonth(seller.id, now)

// Decide.
val opened = decide(request, seller, used, now).bind()

// Save.
store.insert(opened)
store.save(seller.reserve(request.amount))
```

The lines match one to one. The pure call in the middle is identical, and `ZIO.fromEither(…)` stands where `.bind()` stood. What has changed is how each line is joined to the next. In Kotlin, a semicolon you can't see joins them, and `store.insert(opened)` does its work when control reaches it. In Scala, `tx.insert(opened)` returns a description, and the arrow puts it in the chain. Leave out the arrow, write `tx.insert(opened)` on a line by itself in an ordinary block, and the program compiles and never inserts anything. (The compiler flag `-Wnonunit-statement` warns about it. It is off by default.) Kotlin has no such trap in this place. In effect code it's the first thing I look for when a step seems to have been skipped.

There is one improvement I'd copy back to Kotlin if I could do it cheaply. Look at where `tx` comes from. `PayoutStore` has a single method, and the queries belong to a different interface.

```scala
trait PayoutStore {

  /** Commits a success. Rolls back a failure, a defect or an
      interruption. */
  def transaction[E, A](work: PayoutTx => IO[E, A]): IO[E, A]
}

/** What can be asked of the database, and only inside a transaction. */
trait PayoutTx {
  def lockSeller(id: SellerId): UIO[Option[Seller]]
  def findPayout(id: PayoutId): UIO[Option[Payout]]
  // … usedSince, insert, update, save, stuckApproved …
}
```

To call `lockSeller` you need a `PayoutTx`, and the way to get one is to be inside `transaction`. The Kotlin interface has a comment that says "Call these in a transaction." Nothing about this design requires ZIO. It's a function that takes a function, and you could write it in Kotlin this afternoon. It happens to be in the effect version, and it would be unfair to credit the library for it.

### When the bank says nothing

The second half of the workflow talks to the bank and records the outcome.

```scala
private def sendAndSettle(
    approved: Payout.Approved
): URIO[PayoutStore & BankClient, Payout] = {
  val settled = for {
    bank    <- ZIO.service[BankClient]
    store   <- ZIO.service[PayoutStore]
    outcome <- bank.send(approved)
    now     <- Clock.instant
    payout  <- store.transaction(tx =>
                 record(tx, approved, outcome, now))
  } yield payout

  settled.catchAll { case BankUnavailable(reason) =>
    ZIO.logWarning(s"${approved.details.id} stays approved: $reason")
      .as(approved)
  }
}
```

`settled` may fail with `BankUnavailable`. The `catchAll` logs a line and answers with the payout as it was, so the function as a whole is a `URIO`: it needs two services and has no expected failure. That's why `requestPayout` can promise that `PayoutRefused` is the only bad news. Delete the `catchAll`, and the signature stops compiling.

I sent this service the same requests as the others, and the first answer will look familiar.

```text
== S-1002 asks for $480.00
201  application/json
{"payoutId":"00000000-0000-4000-8000-000000000480",
 "sellerId":"S-1002","status":"PAID","amount":"480.00",
 "fee":"4.80","net":"475.20","bankReference":"BNK-000001"}
```

All thirteen responses match those of the Spring application byte for byte, and so do the rows in the two tables.

Two small differences between the versions are worth admitting, since I've put them next to each other. The Kotlin workflow returns a `Receipt`, which says whether this request created the payout. The Scala one returns only the `Payout`, so its HTTP handler has to look the id up beforehand to choose between 200 and 201. If two identical requests arrive at the same moment, both may get the status code of a new payout. There will still be only one, but the Kotlin signature is the better one. And the Scala version reads the clock before it opens the transaction, while the Kotlin one reads it after it has the lock, which could matter to a request that waits for a lock across midnight on the last day of a month. Neither has anything to do with effect systems. When you compare two versions of anything, some of what you see is just two afternoons.

## What the signature now says

Here are the two public functions, without their bodies.

```kotlin
suspend operator fun invoke(
    request: PayoutRequest,
): Either<PayoutRefused, Receipt>
```

```scala
def requestPayout(request: PayoutRequest)
    : ZIO[PayoutStore & BankClient, PayoutRefused, Payout]
```

Both tell you how a request can be refused, and `Either` was enough for that. The second adds two things: what the work will touch, and that it hasn't been done yet. If that were all ZIO gave us, I would call it a tidy notation and go back to Kotlin. But a value that hasn't run can be handed to something that will run it with care, and so far we have only used that something to call our functions in order.
