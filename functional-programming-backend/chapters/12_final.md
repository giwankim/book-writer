# Chapter 12. The Transaction Doesn't Read Your Return Value

Here are the two lines that opened this book, side by side again.

```text
HTTP 409  monthly-limit-exceeded, used 4700.00, requested 480.00
S-1001 available: 1240.00 before, 760.00 after
```

Ines Moreau Ceramics was refused a payout and lost $480.00 of balance anyway. Chapter 1 left that service broken and put the exceptions back. Since then we have rebuilt the rules as pure functions and given them a Spring shell, and the shell now returns `Left` for every refusal, just as the broken service did. So before this design goes anywhere near production, we need to know exactly what happened to that money, and why it won't happen again.

## Inside the proxy

When you call a `@Transactional` method on a Spring bean, you call a proxy. The proxy begins a transaction, calls your method, and then has to decide how the transaction ends. The decision is made in [`TransactionAspectSupport`](https://github.com/spring-projects/spring-framework/blob/v7.1.1/spring-tx/src/main/java/org/springframework/transaction/interceptor/TransactionAspectSupport.java). Here is the heart of it in Spring Framework 7.1.1, shortened:

```java
Object retVal;
try {
  retVal = invocation.proceedWithInvocation();
}
catch (Throwable ex) {
  completeTransactionAfterThrowing(txInfo, invocation, ex);
  throw ex;
}
// … a look inside retVal, for two types only
commitTransactionAfterReturning(txInfo);
return retVal;
```

Your method can end in two ways, and the proxy has one branch for each. If an exception comes out, the proxy consults its rollback rules. If a value comes out, it commits. By default no code on that second path asks whether the value means "refused", because nothing in Spring knows that an `Either.Left` is a refusal. To the proxy, a `Left` holding `MonthlyLimitExceeded` is an object, like a `List` or a `String`.

That explains Chapter 1 completely. `EitherPayoutService.open` called `seller.reserve(amount)`, then looked at the monthly limit, then returned a `Left`. The proxy saw a method that returned normally, and committed. At the commit, JPA compared the managed entity with what it had loaded, and wrote the changed balance to the database. Every component did what its documentation says.

### Two old surprises and one exception to the exception

The comment in the listing hides a special case, and the `catch` branch hides an older one. Rather than reason about them, I wrote one method per kind of ending. Each one takes $480.00 from `S-1001` and then reports a refusal in its own way. They are in `labs-tx/src/main/kotlin/fairground/labs/tx/Reservations.kt`, and they all have this shape:

```kotlin
@Transactional
fun arrowLeft(): Either<PayoutRefused, String> {
    reserve(); return refusal.left()
}

@Transactional
@Throws(RefusedChecked::class)
fun throwsChecked(): String { reserve(); throw RefusedChecked() }
```

This is the balance afterward. It started at $1,240.00 each time.

| The method… | Balance | Transaction |
|---|---|---|
| returns a value | 760.00 | committed |
| throws an unchecked exception | 1240.00 | rolled back |
| throws a checked exception | 760.00 | committed |
| returns Vavr `Either.left` | 760.00 | committed |
| returns Vavr `Try.failure`, unchecked inside | 1240.00 | rolled back |
| returns Vavr `Try.failure`, checked inside | 760.00 | committed |
| returns Arrow `Either.Left` | 760.00 | committed |
| returns `kotlin.Result.failure` | 760.00 | committed |
| returns a failed `CompletableFuture` | 1240.00 | rolled back |

Look at the third row first, because it has nothing to do with functional programming. A checked exception commits. The [Spring reference](https://docs.spring.io/spring-framework/reference/data-access/transaction/declarative/rolling-back.html) says so in plain words: the framework "marks a transaction for rollback only in the case of runtime, unchecked exceptions." `Error` counts too. Many Java teams have learned this in production and carry `rollbackFor = Exception.class` on their annotations ever since. Spring 6.2 added a global switch for it, `rollbackOn = RollbackOn.ALL_EXCEPTIONS` on `@EnableTransactionManagement`. Kotlin developers should be more careful here than Java developers, since Kotlin has no checked exceptions in the language. A Kotlin function that throws an `IOException` warns nobody, and the proxy still classifies it by its Java type.

The two types that Spring does look inside are Vavr's `Try` and `java.util.concurrent.Future`, provided the future is already done when it is returned. Even then, the proxy takes out the exception and applies the same rules to it, which is why a `Try` that holds a checked exception commits. "Spring supports Vavr" is true for `Try` and false for `Either`.

```mermaid
flowchart TB
  A[Method ends] --> B{Throws or returns?}
  B -->|unchecked exception| C[Roll back]
  B -->|checked exception| D[Commit]
  B -->|a value| E{Failed Try or Future?}
  E -->|unchecked inside| C
  E -->|anything else| D
```
Figure 1. What the proxy looks at before it ends the transaction

People have asked for more. A request in 2021 to support Kotlin's `Result` was closed with a remark from the Spring team: "[I think `Result` is not popular enough to integrate such support in Spring Framework](https://github.com/spring-projects/spring-framework/issues/27323#issuecomment-996565999)." The request for `Either`, [issue #36128](https://github.com/spring-projects/spring-framework/issues/36128), was closed as not planned in October 2026, in favor of a broader proposal for [pluggable functional transaction management](https://github.com/spring-projects/spring-framework/issues/35441), which was still open as of December 2026. In the meantime the translation is ours to write, and it is short.

## One place that translates

The workflow in Chapter 11 called `tx.either { … }` without explanation. Here is the whole class, from `app-kotlin/src/main/kotlin/fairground/app/Tx.kt`.

```kotlin
/** One blocking transaction. Call it from Dispatchers.IO. */
@Component
class Tx(private val template: TransactionTemplate) {

    /** Commits a Right. Rolls back a Left, and any exception. */
    fun <E, A> either(block: () -> Either<E, A>): Either<E, A> =
        template.execute { status ->
            block().onLeft { status.setRollbackOnly() }
        }

    /** For work that cannot refuse. Rolls back on an exception. */
    fun <A> execute(block: () -> A): A = template.execute { block() }
}
```

`TransactionTemplate` is Spring's programmatic transaction. It hands the block a status object, and `setRollbackOnly()` tells the template that when it reaches its commit it should roll back instead. `onLeft` runs that line only for a refusal and passes the `Either` through unchanged, so the caller still receives the reason. The template is also stricter than the annotation about exceptions: it rolls back for all of them, checked ones included.

To see it work we need code that behaves as badly as Chapter 1's. This function, from the runs next to the app's tests (`app-kotlin/src/test/kotlin/fairground/app/runs/E12a.kt`), takes the money first and refuses afterward.

```kotlin
// Takes the money first and refuses afterwards.
// The app never does it this way round.
fun writeThenRefuse(): Either<PayoutRefused, Unit> {
    val seller = store.lockSeller(INES.id)!!
    store.save(seller.reserve(usd("480.00")))
    return SellerSuspended(INES.id).left()
}
```

I ran it twice, once in a transaction that knows nothing about `Either` and once in `tx.either`.

```text
== Write, then Left, in a plain transaction
returned Either.Left(SellerSuspended(sellerId=S-1001))
balance  760.00

== Write, then Left, in tx.either
returned Either.Left(SellerSuspended(sellerId=S-1001))
balance  1240.00
```

The returned value is identical in both runs. A test that only checks what the function returns will pass for both, which is how the bug got past review in Chapter 1. If you take one test from this chapter to work, make it one that runs against a real database, gets a refusal, and then reads the row.

### The other way to translate

You may prefer to keep `@Transactional` where it is. Then the translation goes through the channel the proxy already watches: inside the transaction, wrap the `Left` in a private unchecked exception and throw it, and outside the proxy, catch exactly that exception and unwrap the `Left` again. Simon Vergauwen, one of Arrow's maintainers, [sketched this on Stack Overflow](https://stackoverflow.com/a/67299541). It works with annotations, propagation settings and whatever else your team has built around the proxy. The price is an exception whose only job is to travel a few stack frames, and a rule that no `catch (e: Exception)` may stand between the two ends.

I chose the template because the decision to roll back is visible at the call site and there is no second mechanism to explain. Either is fine. What hurts is having the translation in some services and not in others, so pick one, put it in one class, and let code review ask a single question of any function that returns `Either`: which transaction is it in?

### Should every Left roll back?

`Tx.either` treats every `Left` as a reason to undo. Bastian Stein, who posted a similar helper, called his own version [naive for that reason](https://stackoverflow.com/a/67332745), and he has a point. Suppose you want to store each refused attempt so that support can look it up. With this helper, the insert disappears together with everything else.

The app avoids the question by being strict about what goes on which side. A `Left` means the request was refused and there is nothing to record. A payout that the bank declines is a different matter: it happened, it has a row, and the seller can see it. So `settle` returns a `Payout.Failed`, an ordinary value, and the transaction that stores it uses `tx.execute` and commits. If you do need a record of refusals, write it in a transaction of its own after the first one has ended, or change your mind about the type and return a `Right` that says "recorded as refused". Don't teach the helper to guess.

One more thing will bite you if you nest these. By default a second `template.execute` inside the first joins the transaction that is already running. If the inner block returns a `Left` and the outer code shrugs and carries on to a `Right`, the shared transaction has already been marked rollback-only, and Spring reports that at the outer commit with an `UnexpectedRollbackException`. The app sidesteps it by opening transactions only in workflows, never in the store.

## Decide first, write second

There is a better protection than the helper, and we have been building it since Chapter 2. Look again at the order inside `RequestPayout.open`.

```kotlin
val now = clock.instant()
val used = usedThisMonth(seller.id, now)

// Decide.
val opened = decide(request, seller, used, now).bind()

// Save.
store.insert(opened)
store.save(seller.reserve(request.amount))
Receipt(opened, isNew = true)
```

All the refusals come before the first write. `decide` can't write anything, because it has nothing to write with, and `bind()` leaves the function on a `Left`. When a refusal comes out of this block, the transaction contains a few `select` statements and it makes no difference whether it commits or rolls back. I ran that order in a plain transaction, without the helper, to check.

```text
== Decide before writing, in a plain transaction
returned Either.Left(MonthlyLimitExceeded(
  limit=5000.00, used=4700.00, requested=480.00))
balance  1240.00
```

The OOP service in Chapter 1 didn't have this order, because `seller.reserve(amount)` was both the check and the change. That design is safe as long as failure is an exception. It stops being safe the moment failure becomes a value, and nothing in the refactoring points at the line that has to move.

If the order protects us, why keep the helper? Because the order is a habit, and habits are kept by people who know about them. Somebody will add a seventh rule next year that needs the id of the inserted row, put it after the insert, and return a `Left`. `tx.either` makes that change harmless.

## What a pure function can't see

So far one request has been alone in the database. Ines has $300.00 left under her monthly limit. Now two requests for $300.00 arrive together, from two browser tabs. `decide` is correct and well tested, and it will be handed the same numbers twice.

I made the collision happen on purpose. `E12b.kt` wraps the store so that each request waits after its reads, for up to half a second, until the other one has read too. In the runs marked "no lock" it also removes the row lock.

```text
S-1001 before: used 4700.00 of 5000.00, balance 1240.00

== Two payouts of 300.00 at once, no lock
created   Paid
created   Paid
used 5300.00 of 5000.00, balance 940.00
```

Two things went wrong, and it helps to follow each request step by step to see that they are separate.

| Step | Request A | Request B |
|---|---|---|
| 1 | reads balance 1240, used 4700 | |
| 2 | | reads balance 1240, used 4700 |
| 3 | decides: 5000 is within 5000 | decides: 5000 is within 5000 |
| 4 | inserts 300, saves balance 940 | |
| 5 | | inserts 300, saves balance 940 |

The limit is broken by $300.00, because each decision was made with a "used" figure that the other request was about to change. And the balance is wrong as well: two payouts of $300.00 should leave $640.00, but both requests computed 1240 − 300 and the second write covered the first. Database people call that one a lost update. Fairground has now paid out $300.00 that no balance accounts for.

No change to `decide` can fix this. It answers a question about the values it receives, and the values were out of date. The repair belongs to the shell, in the read that comes first.

```kotlin
override fun lockSeller(id: SellerId): Seller? =
    jdbc.sql("select * from sellers where id = :id for update")
        .param("id", id.value)
        .query { row, _ -> row.toSeller() }
        .optional().orElse(null)
```

With `for update`, the second request stops at this line until the first transaction ends.

```text
== Two payouts of 300.00 at once, select ... for update
created   Paid
refused   MonthlyLimitExceeded(
  limit=5000.00, used=5000.00, requested=300.00)
used 5000.00 of 5000.00, balance 940.00
```

The position of the lock matters as much as the lock. PostgreSQL runs at Read Committed unless you say otherwise, and there [each statement sees the data committed before that statement began](https://www.postgresql.org/docs/18/transaction-iso.html). Request B waits on the seller's row, gets it after A's commit, and only then runs the query that sums the month, so the sum includes A's payout. If you added up the month first and locked afterward, B would hold a lock and an old number, and the race would be back with a lock in the code to reassure everybody.

The same lock settles a more common collision, one payout sent twice. That is a double click, or a client that timed out and tried again while the first attempt was still running.

```text
== The same payoutId twice at once, no lock
created   Paid
exception DuplicateKeyException
used 5000.00 of 5000.00, balance 940.00

== The same payoutId twice at once, select ... for update
created   Paid
found     Approved
used 5000.00 of 5000.00, balance 940.00
```

Without the lock, neither request finds the payout, both try to insert it, and the primary key stops the second. No money is lost, but the client gets a 500 for a request that was fine. With the lock, the second request waits, looks, and finds the payout. It reads `Approved` rather than `Paid` because it got in between the first request's two transactions, before the bank's answer was recorded.

### What the lock doesn't cover

This protection has edges, and they are easier to live with once written down.

It works only if everyone who changes a seller's balance cooperates. In our app, `RequestPayout`, `ReviewPayout` and `SendPayout` all call `lockSeller` before they change anything. Now picture a nightly job that credits the day's sales. If it adds to `available_cents` in SQL, its `update` waits for our lock and then adds to the new figure. If it read the balance a minute ago without the lock and writes back its own total, it erases our change, and our lock can't prevent that.

It also locks one seller. If two different sellers sent the same new `payoutId` at the same moment, they would lock different rows, both would find nothing, and the primary key would refuse the second. I forced that collision too. One seller was paid, the other got a `DuplicateKeyException`, which means a 500, and kept its balance. Sent again, the losing request is answered with an orderly `PayoutIdReused`. Since the ids are random UUIDs made by the client, I left it at that.

And it makes one seller's requests queue. That is what we want, provided nothing slow happens while the lock is held.

## Three things to keep out of the block

The bank is slow, so it stays outside. `RequestPayout` commits the approved payout, lets the lock go, and only then calls `sendPayout`. If the call were inside, one silent bank would hold a database connection and a row lock for as long as the bank took, and a rollback after it couldn't fetch the money back anyway. In this code the mistake doesn't even compile. The bank's `send` is a `suspend` function, one that can wait without holding its thread, and the block that `tx.either` accepts is an ordinary function.

```text
BankInTransaction.kt:6:22: error: suspension functions can only be
called within coroutine body.
    tx.either { bank.send(payout) }
                     ^^^^
```

That happy accident has a mirror image, which is putting `@Transactional` on a `suspend` function. With a JDBC transaction manager it compiles, starts, and does not do what it says. I ran one that updates a balance, suspends for ten milliseconds, and throws. With `kotlinx-coroutines-reactor` on the classpath, as in this app, the body ran with no transaction at all. Without that library, the transaction was gone after the first suspension. In both cases the update survived the exception. The cause is the same proxy: the call hands something back before the work is finished, and the proxy takes that as the method returning. Keep transactions blocking, and move the thread instead, with `withContext(Dispatchers.IO) { tx.either { … } }`.

The third thing to keep out is the most tempting for someone who has just learned to like `Either`: turning a database exception into a value *inside* the transaction.

```kotlin
// BROKEN ON PURPOSE: turns a database error into a value
// inside the transaction.
fun insertAsEither(
    payout: Payout.Opened,
): Either<AlreadyThere, Unit> =
    try {
        store.insert(payout).right()
    } catch (e: DuplicateKeyException) {
        AlreadyThere("${payout.details.id}").left()
    }
```

It looks like a tidy way to handle a payout that already exists. But PostgreSQL doesn't treat a failed statement as a value. After an error, the transaction is aborted, and every later statement in it is rejected.

```text
== Catch the duplicate key, then use the same transaction
caught    AlreadyThere(id=00000000-0000-4000-8000-000000000480)
exception UncategorizedSQLException
cause     ERROR: current transaction is aborted, commands ignored
          until end of transaction block
…
```

That version is at least loud. The quiet one is worse. Here the code takes $480.00 from the balance, hits the duplicate key, handles it, and returns normally in a plain transaction.

```text
== Write, catch the duplicate key, then just return
caught    AlreadyThere(id=00000000-0000-4000-8000-000000000480)
result    finished
balance   8500.00 (started at 8500.00)
```

The caller was told "finished" and the write is gone. PostgreSQL answers a `commit` in an aborted transaction by rolling back, and nothing on the way up turned that into an error. This is Chapter 1 turned inside out: there, a failure was committed, and here a success was rolled back. The app never needs the trick, because the lock lets it look for the payout before inserting. For everything else, a database exception is a technical failure that no caller of ours can act on, so by the rule from Chapter 6 it stays an exception and leaves the block as one.

## The neighbors who expect exceptions

Transactions are the most expensive place to forget the translation, but they aren't the only code that waits for a `throw`. Think about what surrounds a service method: a retry annotation, a timing aspect that tags calls with the exception, an error collector hooked into the framework's last-resort handler, an authentication library with its own idea of how failure is reported. All of them are watching the same channel as the proxy, and a returned `Left` goes past every one of them as a success.

Harbor, a clinical trials software company, wrote an [unusually candid post](https://runharbor.com/blog/2025-11-24-why-we-dont-use-effect-ts) about this in November 2025. They write TypeScript in a functional style and tried a small `Result` library called neverthrow. Their database library rolled back only on uncaught errors, their error collector captured only uncaught errors, and their authentication library wanted errors passed to a callback. "By returning a `Result`, we break these assumptions, and pay the price in boilerplate," Nathan Leung wrote, and the team ended the experiment. He also says plainly how far that evidence reaches: "We ran a small experiment with a related library and extrapolated some conclusions." They never adopted Effect, so this isn't an account of leaving it.

I read it as a fair bill for something we are doing too. Our own bill is small because the values live in a small area. Refusals travel from `decide` to the controller, which turns them into problem responses, and in between there is one transaction helper. A refusal is a normal day at work, so an error collector *should* ignore it. The failures an operator wants to hear about are still exceptions. When a codebase puts everything in an `Either`, including the lost database connection, each of those neighbors needs its own translation, and one of them will be missed.

So before you introduce typed errors in an existing service, walk around it once. For each annotation and each filter, ask what it does when the method returns normally with a refusal inside. Most answers will be "nothing, and that's right".

## The request from Chapter 1

Time to send it again. Same seller, same amount, same four rows of sample data. This time it goes through `RequestPayout`: lock the seller, look for the payout, add up the month, decide, and let the helper end the transaction.

```text
== The request from Chapter 1, through RequestPayout
returned Either.Left(MonthlyLimitExceeded(
  limit=5000.00, used=4700.00, requested=480.00))
balance  1240.00
payouts  3 (the three samples)
```

Ines gets the same refusal as before, for the same reason, and she still has $1,240.00.

### Key Points

- A transaction proxy commits when a method returns and consults its rollback rules when it throws. An Arrow or Vavr `Left` and a failed `kotlin.Result` are returned values, so they commit. So does a checked exception, by default.
- Translate once, at the transaction boundary: `Tx.either` rolls back on a `Left` and passes it on. Test it by reading the row after a refusal.
- Decide before you write, and a missing translation has nothing to damage.
- Pure functions decide on the values they are given. Lock the seller's row before reading anything the decision depends on.
- Keep bank calls, suspending code and caught database errors out of the transaction block.
