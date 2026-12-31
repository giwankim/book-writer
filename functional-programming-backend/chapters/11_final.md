# Chapter 11. A Pure Core in a Spring Shell

At the end of Chapter 10 the rules had survived a thousand random sequences of moves without losing a cent. They had also never paid anybody. `decide` can say that Tomas Okafor's $480.00 is approved, and then the value it returns sits on the heap until the garbage collector comes for it. No row is written and no bank is called, because a function that did those things wouldn't be the function we tested.

Somebody has to carry the request the rest of the way. It has to look up the seller, add up the month, ask `decide`, store the answer, talk to the bank, and tell the client what happened. How do you write that part without letting it swallow the rules again?

## One Request, Read From Top to Bottom

Here is the part of `RequestPayout` that runs before the bank is involved, from `app-kotlin/src/main/kotlin/fairground/app/RequestPayout.kt`:

```kotlin
private fun open(
    request: PayoutRequest,
): Either<PayoutRefused, Receipt> = either {
    // Gather. The seller's row stays locked until the commit.
    val seller = ensureNotNull(store.lockSeller(request.sellerId)) {
        PayoutRefused.SellerNotFound(request.sellerId)
    }
    val existing = store.findPayout(request.payoutId)
    if (existing != null) {
        ensure(existing.matches(request)) {
            PayoutRefused.PayoutIdReused(request.payoutId)
        }
        return@either Receipt(existing, isNew = false)
    }
    val now = clock.instant()
    val used = usedThisMonth(seller.id, now)

    // Decide.
    val opened = decide(request, seller, used, now).bind()

    // Save.
    store.insert(opened)
    store.save(seller.reserve(request.amount))
    Receipt(opened, isNew = true)
}
```

The three comments are the whole design. Everything that touches the world to *learn* something comes first. One line in the middle decides. Everything that touches the world to *change* something comes last. By the time the first write happens, no rule can say no any more.

Two of the six rules are up in the gathering part, and they have to be. Whether the seller exists and whether this payout id has been used are questions only the store can answer. If the id is known and the request is the same, there's nothing to decide, so the existing payout goes straight back. `Receipt` pairs the payout with a flag that says whether this request created it, since the HTTP layer will want to answer 200 for a repeat and 201 or 202 for a new one.

The public function wraps this in a transaction, and calls the bank after it:

```kotlin
suspend operator fun invoke(
    request: PayoutRequest,
): Either<PayoutRefused, Receipt> = either {
    val receipt = withContext(Dispatchers.IO) {
        tx.either { open(request) }
    }.bind()

    val payout = receipt.payout
    if (receipt.isNew && payout is Payout.Approved)
        receipt.copy(payout = sendPayout(payout))
    else receipt
}
```

A `suspend` function is one that can wait without holding its thread; Chapter 13 explains what that buys us at the bank. `withContext(Dispatchers.IO)` moves the blocking JDBC work to threads meant for it. `tx.either` is ours, and Chapter 12 opens it up. For now, notice that `sendPayout` stands outside the transaction. The bank may take seconds, and a row lock shouldn't.

The shape has names. Gary Bernhardt called it [functional core, imperative shell](https://www.destroyallsoftware.com/screencasts/catalog/functional-core-imperative-shell) in a 2012 screencast, and noted that the design "also leads to an imperative shell with few conditionals, making reasoning about the program's state over time much easier." Mark Seemann calls the same thing an [impureim sandwich](https://blog.ploeh.dk/2020/03/02/impureim-sandwich/), impure, pure, impure, and describes the best achievable outcome as "an impure entry point that calls pure code and impurely reports the result from the pure function." You may know it as ports and adapters with a stricter rule about the middle.

```mermaid
flowchart TB
  H[PayoutController] --> W[RequestPayout]
  W --> S[PayoutStore]
  W --> D[decide, settle]
  W --> B[BankClient]
  S --> P[(Postgres)]
  B --> K[Bank]
```
Figure 1. The shell calls the core, the store and the bank; the core calls nobody

Our request takes two sandwiches, one before the bank and one after it. The second is in `SendPayout.kt`. When the bank has answered, this function runs in a transaction of its own:

```kotlin
private fun record(
    sent: Payout.Approved,
    outcome: BankOutcome,
): Payout {
    val seller = checkNotNull(
        store.lockSeller(sent.details.sellerId))
    val current = checkNotNull(store.findPayout(sent.details.id))
    if (current !is Payout.Approved) return current // already closed

    val settled = settle(current, outcome, clock.instant())
    store.update(settled)
    if (settled is Payout.Failed)
        store.save(seller.release(settled.details.amount))
    return settled
}
```

It gathers again, because the world has had time to move. While we were waiting for the bank, another process may have recorded an answer for the same payout, so the payout is read afresh under the lock and returned as it is if somebody got there first. Then comes one pure line, `settle`, and then the writes. The `checkNotNull` calls say something about the author's expectations: a payout we inserted a moment ago can't be missing, and if it is, that's a defect and an exception is the right response.

Not every workflow is so obliging. Sometimes a decision tells you which data to fetch next, and then you get more layers. Seemann says as much under his own article: "I never claimed that you can always do this." Two layers of filling are fine. When you count five, the "decision" in the middle may have been cut in the wrong places.

## Dependencies Stay Where They Were

Pure functions can't call impure ones without becoming impure, and Seemann draws the consequence bluntly: "[functional programming must reject the notion of dependencies](https://blog.ploeh.dk/2017/02/02/dependency-rejection/)." A Spring developer might read that and picture a rewrite without the container. Look at the class again:

```kotlin
@Service
class RequestPayout(
    private val tx: Tx,
    private val store: PayoutStore,
    private val sendPayout: SendPayout,
    private val clock: Clock,
) {
    // …
}
```

It's an ordinary Spring bean with constructor injection, and it has four dependencies because it does impure work. The rejection applies to the core. `decide` isn't a bean, has no interface, and isn't injected. It's called by name, like `Math.max`. Where an object-oriented version would inject a `FeePolicy` and a `Clock` into the thing that decides, ours takes a `Money` and an `Instant`, values that the shell obtained from its collaborators a line earlier.

That gives you a working test for what belongs where. If a rule seems to need a repository, ask what it wants *from* the repository, and pass that. The monthly limit wanted a sum. A fraud rule might want the last ten payouts, and a list of ten payouts is a perfectly good argument. When the answer is "it depends on what the first query returns," the rule is really two decisions with a lookup between them.

What about polymorphism, the other thing we inject for? If Fairground had different fee schedules per country, you could pass `feeFor` itself as a function, as in Chapter 4, or pass the schedule as data. An interface with one production implementation and one mock hardly counts as polymorphism. The app has exactly two interfaces that exist to be implemented twice, `PayoutStore` and `BankClient`, and both stand for something outside the process that we have good reason to fake.

The build enforces the direction. `app-kotlin` depends on `core-kotlin`, whose only library is `arrow-core`. If somebody tries to annotate `decide` with `@Transactional`, it won't compile, because the core has never heard of Spring. In a single-module project an ArchUnit rule or a sharp-eyed reviewer can do that job, but a module boundary doesn't take vacations.

## Five States, One Table

The store is where the savings of the last few chapters get taxed. `Payout` is a sealed hierarchy with five shapes. The database has one `payouts` table with a `status` column and four nullable columns, and the rest of the company reads that table. Something must translate.

Could JPA do it? Not for these classes. The specification asks things of an entity that our states don't offer: [Hibernate's user guide](https://docs.hibernate.org/orm/7.1/userguide/html_single/) says, "The entity class must have a public or protected no-argument constructor," and adds that it must not be final. Kotlin data classes and Java records are both final. Hibernate itself puts up with a final class, if you give up lazy-loading proxies for it, but it still wants the empty constructor, and a `Paid` without a bank reference is the very thing we've worked to rule out.

The deeper mismatch is in how the two think about change. JPA watches a managed object and writes out what's different at commit. Our core never changes an object; `settle` hands back a new value of a *different class*. There is nothing for dirty checking to notice, and no way for a managed `Approved` instance to become a `Paid`.

You have three reasonable ways out. You can keep JPA entities as a private detail of the store and copy between them and the domain types, which is a good choice when the entities already exist. You can use Spring Data JDBC, whose [documentation](https://docs.spring.io/spring-data/relational/reference/jdbc/why.html) promises "no dirty tracking and no session" and which is happy with immutable classes; you'd map a flat row class with it and convert that to the five states yourself. Or you can write the SQL. I chose the third for `app-kotlin`, with Spring's `JdbcClient`, because this book needs you to see every statement that runs inside the transaction.

First comes a flat class that looks like the table, in `PayoutRow.kt`. The columns that depend on the status are nullable there, because in the table they are. Then the translation:

```kotlin
fun PayoutRow.toPayout(): Payout {
    val details = PayoutDetails(/* … the columns every row has … */)
    fun <A : Any> needed(value: A?): A =
        checkNotNull(value) {
            "payout $id: $status, but a column is null"
        }

    return when (status) {
        "IN_REVIEW" -> Payout.InReview(details)
        "APPROVED" -> Payout.Approved(details, needed(approvedAt))
        "REJECTED" -> Payout.Rejected(
            details, needed(reason), needed(closedAt),
        )
        "PAID" -> Payout.Paid(
            details, needed(approvedAt),
            needed(bankReference), needed(closedAt),
        )
        // … FAILED …
        else -> error("payout $id: unknown status $status")
    }
}
```

This is the parsing of Chapter 8 again, at the other door. A string and some nullable columns go in, and a value that can't be inconsistent comes out. There's one difference in what happens on failure. A malformed request is the client's mistake, expected daily, and comes back as a typed error. A `PAID` row without a reference means our own data is broken, and no caller has a sensible way to handle it, so it's a defect and we throw.

Chapter 5 told you not to write a `default` branch, and here is an `else`. The reason is that this `when` is over a `String`, where the compiler can't know the possibilities. The other direction is a `when` over the sealed type, and it has no `else`:

```kotlin
fun Payout.toRow(): PayoutRow {
    val row = PayoutRow(/* … the columns every row has … */)
    return when (this) {
        is Payout.InReview -> row
        is Payout.Approved -> row.copy(approvedAt = approvedAt)
        is Payout.Rejected ->
            row.copy(reason = reason, closedAt = closedAt)
        // … Paid and Failed …
    }
}
```

A sixth state won't compile until somebody decides which columns it uses. Together, these two functions are what the round-trip property in Chapter 10 was testing. I'd write that property on the same day as the mapper, because two functions that must mirror each other, written by hand, will sooner or later stop doing so.

I wrote each state to Postgres and read it back, then dropped the table's check constraint and changed one row behind the application's back, to a status that a newer release might have introduced:

```text
== Each state, written and read back
InReview  same value: true
Approved  same value: true
Rejected  same value: true
Paid      same value: true
Failed    same value: true

== A status this version of the code has never heard of
java.lang.IllegalStateException: payout
  00000000-0000-4000-8000-000000001003: unknown status RETURNED
```

"Same value" is `==` on data classes, all fields included. The second half is worth a thought before your next rolling deployment. For a while, old instances will read rows that new instances wrote. Failing loudly is what I want for a payout, but it has to be planned for: teach every instance to read the new status first, and only then deploy the code that writes it.

`JdbcPayoutStore` around this mapper is plain work, a method per query. Here is the shortest one:

```kotlin
override fun lockSeller(id: SellerId): Seller? =
    jdbc.sql("select * from sellers where id = :id for update")
        .param("id", id.value)
        .query { row, _ -> row.toSeller() }
        .optional().orElse(null)
```

## Refusals Become HTTP in One Place

At the front door, the controller has very little to say:

```kotlin
@PostMapping("/sellers/{sellerId}/payouts")
suspend fun request(
    @PathVariable sellerId: String,
    @RequestBody body: RawPayoutRequest,
): ResponseEntity<*> =
    parseRequest(sellerId, body)
        .flatMap { request -> requestPayout(request) }
        .fold({ it.toResponse() }, { it.toResponse() })
```

Parse, run the workflow, and turn either outcome into a response. All the refusals, including the malformed input from `parseRequest`, are translated by one function in `Problems.kt`:

```kotlin
fun PayoutRefused.toResponse(): Problem = when (this) {
    is PayoutRefused.InvalidRequest ->
        problem(BAD_REQUEST, "Invalid request", "errors" to errors)
    is PayoutRefused.SellerNotFound ->
        problem(NOT_FOUND, "Seller not found",
            "sellerId" to "$sellerId")
    // … four more …
    is PayoutRefused.MonthlyLimitExceeded ->
        problem(CONFLICT, "Monthly limit exceeded",
            "limit" to "$limit", "used" to "$used",
            "requested" to "$requested")
}
```

You can do much the same in the exception version with a `@RestControllerAdvice`, and `app-oop` does, with a handler method for each exception. The handlers come out a little longer, which hardly matters. What you gain with the `when` is that it's exhaustive. Add a refusal to the sealed interface and this function stops compiling until you have chosen a status code. Forget a handler in the exception version, and the first seller to meet the new rule gets a 500.

I started the app and sent it the sample requests. Two of the answers deserve a side-by-side look:

```text
== Over the monthly limit
POST /sellers/S-1001/payouts  …0490  480.00
409 application/problem+json
{"type":"/problems/monthly-limit-exceeded",
 "title":"Monthly limit exceeded","status":409,
 "limit":"5000.00","used":"4700.00","requested":"480.00"}

== The bank declines
POST /sellers/S-1002/payouts  …0500  500.00
201 application/json
{"payoutId":"00000000-0000-4000-8000-000000000500",
 "sellerId":"S-1002","status":"FAILED",
 "amount":"500.00","fee":"5.00","net":"495.00"}
```

Neither seller got any money, and yet one response is a 409 and the other a 201. The first is a refusal: our rules said no, nothing was created, and asking for that id tomorrow is asking for the first time. The second is a failed payout: the rules said yes, a payout exists, the bank turned it down, and the row will be there when somebody calls support. If you've ever had to work out from a log line whether "payout failed" meant the one or the other, you know why the core gives them different types. `PayoutRefused` arrives as a `Left`, and `Payout.Failed` as a perfectly good `Right`.

## An Honest Comparison With `app-oop`

The two applications accept the same requests and return the same responses, so we can ask what the new arrangement costs.

Take tests first, since that's where the approach makes its boldest promise. Bernhardt says that testing the core "often naturally allows isolated testing with no test doubles." I tested the same three rules twice, once through `decide` and once through `RequestPayout` with hand-written fakes:

| Test file | Lines | Fakes needed |
|---|---|---|
| `DecideTest.kt` | 17 | none |
| `RequestPayoutTest.kt` | 38 | store, bank, transactions |
| `Fakes.kt` | 39 | (shared by workflow tests) |

The workflow tests aren't wasted. They check things that `decide` can't know, such as that a refused payout sends nothing to the bank. But they're the tests you write a few of. The rules, where the combinations multiply, can be tested by the hundred with nothing but values.

Now the bill. Counting code without blanks, comments, and imports, and leaving out `ReviewPayout.kt`, a feature that only one of them has, `app-oop` is 514 lines and `app-kotlin` is 699. Nearly all of the difference is the database: 21 lines of Spring Data interfaces on one side, 204 lines of SQL and mapping on the other. The rules take up about the same room in both.

It would be wrong to call that the price of functional programming, because most of it is the price of leaving JPA. Keep the entities behind the store and you'd write less SQL, though you'd still convert between two models, and that conversion has to be read, tested, and extended whenever a column is added. If your service mostly stores what it's given and returns it later, this chapter's layout gives you a mapper on each side of an empty middle. Write a controller, a repository, and an entity, and go home on time.

### Rules leak into the shell

There's a subtler cost, which I found by going through my own shell looking for business decisions. The core is supposed to hold the rules. Here is a rule, in `JdbcPayoutStore.kt`:

```sql
select coalesce(sum(amount_cents), 0) from payouts
where seller_id = :seller
  and requested_at >= :from and requested_at < :until
  and status not in ('REJECTED', 'FAILED')
```

The last line says that a failed payout doesn't count toward the monthly limit. No engineer made that up; somebody in the business did. It sits in a string that no unit test of the core will ever read, and if we add a `RETURNED` status, the compiler will point at `toRow` and at the `when` that gives each state its name, and say nothing about this. A few more are hiding in Kotlin: that a month begins at midnight UTC is decided in `RequestPayout`, and that a declined payout gives the seller the money back is an `if` in `SendPayout`.

Should they move? The UTC month could, easily: a function from an `Instant` to a pair of instants belongs in the core, and I'd accept that change tomorrow. The status filter is harder. The pure alternative loads every payout of the month and filters them in Kotlin, which is fine for a seller with three payouts and silly for one with thirty thousand. I left it in SQL, where the database can use its index, and the run that wrote the five states above also asked for the month's total: 3460.00, without the rejected and the failed payout. That's a compromise, and in a service of yours it deserves an automated test against a real database. I'd rather say so than pretend that the shell contains no rules, because then nobody would look there.

Expect this pressure to continue. The next feature will arrive on a Thursday, and the workflow will already have the seller, the clock, and the store in scope, so an extra `if` there costs one line, while the core wants a parameter, a refusal, and a test. Each time, the shell is the shortest path. What helps is a habit in review: when a diff to the shell contains a comparison, ask whose decision it is.

## The Balance

Gained: rules that can be read in one file, tested with plain values, and changed with the compiler listing the places that must follow.

Added: a second model of a payout, a mapper that keeps the two in step, and a shell that has to be watched.

For the payout service I think that's a good trade, and it gets better with each rule. But one line in `RequestPayout` has been carrying more weight than I let on. We return a refusal as a value from inside a transaction, just as the broken service in Chapter 1 did, and that service committed.
