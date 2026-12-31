# Chapter 10. Testing What Should Always Be True

A payout of $58.50 costs the seller one cent less than it should. A payout of $58.49 is charged correctly, and so is one of $58.51. From one cent to $5,000.00 there are half a million possible amounts, and this fee function gets 675 of them wrong:

```kotlin
fun feeForV0(amount: Money): Money {
    val dollars = amount.cents / 100.0
    val fee = BigDecimal(dollars * 0.01).setScale(2, HALF_UP)
        .max(BigDecimal("0.50"))
        .min(BigDecimal("20.00"))
    return usd(fee.toPlainString())
}
```

I wrote it wrong on purpose, and it lives with the tests, in `core-kotlin/src/test/kotlin/fairground/domain/SeededDefects.kt`. You may have reviewed something like it, though. It multiplies by one percent, rounds half up with `BigDecimal` like a grown-up, and clamps to the minimum and maximum. And it passes its tests. Would you have thought to add a case for $58.50?

## The Table Comes First

Before anything clever, look at how far plain examples get you. Every rule from the last two chapters is a function from values to a value, so a test is a call and a comparison:

```kotlin
test("over the monthly limit") {
    decide(request(INES, "480.00"), INES, usd("4700.00"), NOW) shouldBe
        PayoutRefused.MonthlyLimitExceeded(
            usd("5000.00"), usd("4700.00"), usd("480.00")).left()
}
```

`SampleSellersTest.kt` has seven of these, covering each refusal that `decide` can give, both ways a payout can open, and a malformed request. They need no Spring context, no database, and no mocks. If you stop reading here and only do this much, you have most of what pure functions give to testing.

Example tests also do something no other kind does: they show a colleague what the rule *is*. "Ines asks for $480.00 with $4,700.00 used" is documentation. I'd write the table first for any rule, and I'd keep it.

Its weakness is that it contains what you thought of. The first test for `feeForV0` has three rows: $5.00 costs $0.50, $480.00 costs $4.80, $2,500.00 costs $20.00. One row for the minimum, one for the ordinary case, one for the cap. That's a perfectly respectable table, and all three pass.

## A Property, and a Thousand Cases That Found Nothing

A property is a statement that should hold for every input, along with a generator to supply inputs. The idea reached working programmers through [QuickCheck](https://doi.org/10.1145/351240.351266), which Koen Claessen and John Hughes published in 2000 as a Haskell module of about 300 lines. We'll use Kotest 6.3.0, whose property module can test code written in either JVM language. The Java library people usually name is jqwik; I left it out because, since version 1.10, its [user guide](https://jqwik.net/docs/current/user-guide.html) carries an "Anti-AI" usage clause that your team should read before adopting it.

What should always be true of the fee? The strongest statement available is that it matches the contract. The contract's wording translates into code that is slow and obvious:

```kotlin
/** The rule as the contract words it, slow and obvious. */
fun feeByTheBook(amount: Money): Money {
    val onePercent =
        BigDecimal(amount.toString()) * BigDecimal("0.01")
    val fee = onePercent.setScale(2, HALF_UP)
        .max(BigDecimal("0.50"))
        .min(BigDecimal("20.00"))
    return usd(fee.toPlainString())
}
```

A second implementation that you trust because it's plain is called an oracle. The property compares the two on random amounts:

```kotlin
/**
 * The same seed every time, so that a failure
 * can be printed in a book.
 */
val FIXED = PropTestConfig(seed = 480, iterations = 1_000)

/** From one cent to $5,000.00. */
val anyAmount: Arb<Money> =
    Arb.long(1L..500_000L).map(Money::ofCents)

checkAll(FIXED.copy(iterations = iterations), amounts) { amount ->
    feeForV0(amount) shouldBe feeByTheBook(amount)
}
```

An `Arb` is Kotest's name for a generator of arbitrary values, and a thousand iterations is its default. So here is the moment the technique is famous for. I ran it against the broken function with a thousand random amounts, and it found nothing. The build was green.

I could have picked another seed for this page. But this is what property-based testing often looks like on the day you try it, and you should know why. The function is wrong for 675 amounts in 500,000, about one in 740. The chance that a thousand independent, uniform draws all miss is 0.99865 to the thousandth power, close to 26 percent. Kotest's draws are almost that: it spends 2 percent of them on the ends of the range, here one cent and $5,000.00, where the fee is right, and that brings the chance to about 27 percent. More than one run in four would have told me that this code is fine. With a fixed seed it's worse, because every later run would try the same thousand amounts and miss again.

With ten thousand iterations it turned up on attempt 1,571:

```text
Property failed after 1571 attempts

	Arg 0: 1355.50

Repeat this test by using seed 480

Caused by AssertionFailedError: expected:<13.56> but was:<13.55>
```

### Why that amount

One percent of $1,355.50 is $13.555, exactly halfway between two cents, and the contract says that halves go up. The `double` nearest to 13.555 is a hair below it, 13.5549999…, and `BigDecimal(double)` faithfully keeps every one of those digits. From there the correct rounding is down. The bug needs a tie, and a tie needs an amount that ends in 50 cents. Some of those ties land on a `double` at or just above the half and come out right by luck; below $50.00 the minimum hides the mistake, and above $2,000.00 the cap does.

That explanation suggests a better test than ten thousand random draws. Only amounts ending in .50 can go wrong here, so they are what the generator should produce. There are 5,000 of them up to $5,000.00, and all 675 failures are among them: better than one in eight. A generator aimed at the ties would find this bug in seven or eight attempts on average. Uniformly random input is a poor way of finding trouble that sits on boundaries, and in business rules that's where trouble usually sits: at the limit, one cent over it, at midnight UTC on the first of the month.

For this function we can go further still. Half a million amounts isn't many for a computer, and the function is pure, so we can try them all:

```text
675 of 500,000 are wrong; the smallest:
  [58.50, 59.50, 60.50, 61.50, 70.50]
58.50: feeForV0 0.58, contract 0.59
```

That is how I know the number 675. When the input space is small enough to enumerate, enumerate it and skip the dice.

### Shrinking has to be told what small means

The other famous feature is shrinking. Having found a failure, the library looks for a simpler input that also fails. You may have noticed that it didn't happen: the report says $1,355.50, and $58.50 is much easier to check on paper.

Kotest did try. Its shrinker for a `Long` proposes one, a third, a half, and two thirds of the value, and the five numbers just below it. For 135,550 cents, not one of those is an amount this function gets wrong. The failing amounts are scattered, so there is no path of small steps from one to the next, and the search gave up at the first step.

What we want is "the same cents with fewer dollars," which is a fact about money that no library could guess. We can say it, in `Generators.kt`:

```kotlin
/** Simpler: the same cents with fewer dollars, the fewest first. */
private val fewerDollars = Shrinker<Money> { amount ->
    (amount.cents % 100 until amount.cents step 100)
        .map(Money::ofCents)
}

val anyAmountShrunkByDollars: Arb<Money> =
    arbitrary(fewerDollars) { anyAmount.bind() }
```

```text
Property failed after 1571 attempts

	Arg 0: 58.50 (shrunk from 1355.50)
…
Caused by AssertionFailedError: expected:<0.59> but was:<0.58>
```

Now the report reads like a bug you can fix over coffee. The real `feeFor` never leaves integers: `(amount.cents + 50) / 100`, then the clamp. It agrees with the oracle on all thousand random amounts, and on $58.50, which has a test of its own.

## Where Properties Come From

You won't usually have an oracle lying around. Harrison Goldstein and four colleagues [interviewed 30 experienced users of property-based testing at Jane Street](https://doi.org/10.1145/3597503.3639581), and one of them named the hard part: "I think the most common failure mode is actually not knowing what properties to test." The generator syntax takes an afternoon. This takes longer. Four questions have worked for me.

**Can I get back to where I started?** Print a `Money` and parse it, and you should have the same `Money`. Turn a payout into a database row and back, and you should have an equal payout. This one is cheap and catches the forgotten column, the swapped field, the state someone added to one direction only. Our app's row mapper gets this treatment, for all five states:

```kotlin
checkAll(FIXED, anyPayout) { payout ->
    payout.toRow().toPayout() shouldBe payout
    // … count the states …
}
```

```text
1,000 payouts came back from their rows unchanged
{APPROVED=203, FAILED=199, IN_REVIEW=193, PAID=201, REJECTED=204}
```

The second line matters as much as the first. It shows that the generator really produced every state. A property that holds for a thousand copies of the same easy case has told you very little, and it won't mention that unless you count.

**Do I have another way to compute this?** That is the oracle again, and it has a common everyday form: the old implementation. When you replace a legacy pricing routine, run both on the same generated inputs until they agree or you understand why they don't. Of the 30 people in the Jane Street study, 17 described properties of this comparing kind, and 11 described round trips.

**What must stay the same, or stay in range?** The fee is never under $0.50 or over $20.00. A bigger payout never has a smaller fee. Fee and net add up to the amount. The last is true by construction today, since `net` is a subtraction, and it guards against the day someone stores it instead. None of these pins down the answer, but each is a sentence a product manager would sign:

```kotlin
test("a bigger payout never has a smaller fee") {
    checkAll(FIXED, anyAmount, anyAmount) { a, b ->
        feeFor(minOf(a, b)) shouldBeLessThanOrEqualTo
            feeFor(maxOf(a, b))
    }
}
```

Weak properties are weak, however. `feeForV0` satisfies the first of those for every amount; its clamp is fine. It's also monotonic across the ties, off by a cent in a way that never reverses the order. Only the comparison with the contract catches it.

**Does doing it twice change anything?** A client that sends the same request twice should end up with one payout. A record normalized twice should equal the record normalized once. In a service that retries, this may be the most valuable question of the four, and Chapter 13 leans on it hard.

## Money Is Neither Made nor Lost

So far each property has tested one call. The bugs that cost real money tend to need a sequence: this was approved, then that was declined, then an answer arrived late. Can a property cover those?

It can, if you generate the sequence. The test has a small in-memory world, a `Ledger` with one seller and a list of payouts, and five kinds of move:

```kotlin
/**
 * One seller and their payouts, in memory:
 * the state the moves act on.
 */
data class Ledger(
    val seller: Seller, val payouts: List<Payout> = emptyList(),
)

/**
 * `n` picks a payout by position;
 * a move that does not fit changes nothing.
 */
sealed interface Move {
    data class Request(val amount: Money) : Move
    data class Approve(val n: Int) : Move
    data class Reject(val n: Int) : Move
    data class BankAccepts(val n: Int) : Move
    data class BankDeclines(val n: Int) : Move
}
```

A function `after` applies one move by calling the real `decide`, `approve`, `reject`, and `settle`, plus the reserving and releasing that go with them. The property then says what accountants have said for centuries. Take whatever is left in the balance, add every payout that hasn't been rejected or failed, and you must get the opening balance back:

```kotlin
test("no sequence of moves makes or loses money") {
    var changes = 0
    checkAll(FIXED, anyMoves) { moves ->
        val end = moves.fold(Ledger(TOMAS)) { ledger, move ->
            ledger.after(move).also { if (it != ledger) changes++ }
        }
        end.seller.available + end.committed() shouldBe
            TOMAS.available
    }
    println("1,000 sequences, $changes moves that changed something")
}
```

To see whether it has teeth, I gave it a second broken function. `settleV0` takes any `Payout` at all and never asks whether it's already closed:

```kotlin
/**
 * Takes any payout, and never asks whether
 * it has been settled before.
 */
fun Ledger.settleV0(
    payout: Payout, outcome: BankOutcome,
): Ledger = when (outcome) {
    is BankOutcome.Accepted -> replace(payout, Payout.Paid(
        payout.details, NOW, outcome.reference, NOW))
    is BankOutcome.Declined -> replace(payout, Payout.Failed(
        payout.details, NOW, outcome.code, NOW))
        .release(payout)
}
```

It gets around the types from Chapter 9 by calling the public constructors of `Paid` and `Failed` directly, the gap we admitted to there. This time the failure came on the fifth attempt, with a list of 24 moves. Kotest's own list shrinker cut it to 18 and stopped, because it only drops moves from the ends or keeps the front of the list, and the useless ones were in the middle. So I wrote a shrinker that knows what a simpler story is. It leaves out each move in turn, and it replaces each request with the smallest one allowed:

```kotlin
/** Simpler: one move fewer, or one move made plainer. */
private val simplerMoves = Shrinker<List<Move>> { moves ->
    val small = Move.Request(MINIMUM)
    val shorter = moves.indices
        .map { i -> moves.take(i) + moves.drop(i + 1) }
    val plainer = moves.indices
        .filter { i ->
            moves[i] is Move.Request && moves[i] != small
        }
        .map { i -> moves.take(i) + small + moves.drop(i + 1) }
    shorter + plainer
}
```

That got the 24 moves down to something you can read aloud:

```text
	Arg 0: [Request(amount=10.00), BankDeclines(n=0),
	        BankAccepts(n=0)] (shrunk from …)
…
Caused by AssertionFailedError: expected:<8500.00> but was:<8510.00>
```

Tomas asks for $10.00. The bank declines, so the $10.00 goes back into his balance. Then an acceptance arrives for the same payout, and it's marked paid. He has his $10.00 back in his Fairground balance, and the same payout, less its $0.50 fee, at the bank. When I planted this defect I was thinking of a payout refunded twice. The search came back with a refund followed by a payment, an order of events I hadn't pictured and wouldn't have written a test for.

The correct version starts with the question from Chapter 9, and then the types do their part:

```kotlin
/** What the workflow does: only an approved payout can be settled. */
fun Ledger.settled(payout: Payout, outcome: BankOutcome): Ledger {
    if (payout !is Payout.Approved) return this
    val closed = settle(payout, outcome, NOW)
    val next = replace(payout, closed)
    return if (closed is Payout.Failed) next.release(payout)
    else next
}
```

With `settled` in place of `settleV0`, the same generator and the same seed give:

```text
1,000 sequences, 3600 moves that changed something
SUCCESS  no sequence of moves makes or loses money
```

Again there's a count. Most random moves hit a payout that isn't there or isn't in the right state, and do nothing. If `changes` had been twelve, the green result would have been worthless.

Be careful about what this proves, too. `Ledger` is a model. Its rule for when to release money imitates the workflow you'll meet in Chapter 11, and the real one could still have a bug that the imitation lacks. The property covers the rules and the arrangement of the moves. It says nothing about SQL, transactions, or two requests at once.

Amazon has taken this idea much further. The team behind ShardStore, a storage node in S3, [wrote small reference models](https://doi.org/10.1145/3477132.3483540) of its components (a hash map stands in for a log-structured merge tree) and checked the real Rust code against them with generated sequences of operations. The models amount to one percent of the size of the implementation; with the test harnesses, the validation code is 13 percent of the code base. The team reports that its lightweight formal methods as a whole, which also included model checking, kept 16 issues from reaching production. The version you can try next week is a repository interface tested against an in-memory `Map`.

## What It Costs and What We Know

The evidence for property-based testing is encouraging and thinner than its fans suggest. In the Jane Street interviews, 10 of the 30 said it had found bugs that other methods missed. Those are experienced users at one company who like the technique, and the count is of people who brought it up. A [2025 study of Python projects](https://doi.org/10.1145/3764068) planted artificial faults in 40 code bases and found that the average property-based test caught about 50 times as many as the average unit test. That compares one test with one test. The many inputs explain less of it than you'd guess, since over half of the faults found were found on the first input. The authors themselves call the association weak, and they didn't measure the effort involved. I looked for a randomized experiment and didn't find one.

The costs are easier to see. In the same interviews, 16 of 30 said that writing specifications slowed them down. Generators are code: ours is 83 lines, more than the 60 lines of rules it helps to test. It has to change when the domain does, and it has blind spots of its own. `anyInstant` produces microseconds because that's as fine as a Postgres `timestamptz` gets. That's sensible, and it also means that none of these tests will ever tell you what happens to a finer timestamp. Whatever your generator can't produce, you haven't tested, and nothing in the output will say so.

I reach for a property when the input space is large and the rule is short to state: money, parsing, encoding, date arithmetic, anything with a conservation law. I don't bother for code that mostly passes data along, or when the only property I can think of repeats the implementation line for line. An `if` with four cases needs four examples.

In CI, let the seed vary. A fixed one keeps the output of this book stable, but a changing one means that each build is a fresh thousand cases, and when one fails, Kotest prints the seed so that you can replay it.

## The Failure You Keep

We found one real input in this chapter, $58.50. It took a random search, a better shrinker, and some arithmetic to get it. It would be a pity to leave the next discovery of it to luck.

```kotlin
test("the amount that caught feeForV0") {
    feeFor(usd("58.50")) shouldBe usd("0.59")
}
```

That is an ordinary example test, one line long, and it now sits above the properties in `FeeProperties.kt`. It runs every time, whatever the seed. The search found the case, and the table remembers it. Do the same with the next counterexample you get. After a year, that part of the table will be a list of everything your team didn't think of.
