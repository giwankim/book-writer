# Chapter 2. Functions You Can Take at Their Word

It's 7:20 p.m. in New York on December 31, and you want to merge one last pull request before the holiday. The build goes red. The failing test has nothing to do with your change, and nobody can remember it failing.

```java
@Test void countsARecentPayout() {
  var anHourAgo = Instant.now().minus(Duration.ofHours(1));
  var entries = List.of(new Entry(Money.ofCents(48_000), anHourAgo));

  assertEquals(Money.ofCents(48_000), usedThisMonthLegacy(entries));
}
```

A payout requested an hour ago should count toward this month's limit. You run the test again and it fails again. You go to dinner, somebody presses retry at 8:05, and it passes. By the time anyone looks into it, the ticket says "flaky" and will go on saying so.

The test isn't flaky. In New York it's 7:20 p.m. In UTC, the calendar Fairground uses for its monthly limits, it's twenty past midnight on January 1, and an hour ago was December. The test fails during the first hour of every month and at no other time. Here's the method it calls, from `labs-java/src/main/java/fairground/labs/ch02/MonthlyUse.java`, along with the helper that does the adding.

```java
static Money usedThisMonthLegacy(List<Entry> entries) {
  return usedIn(YearMonth.now(clock), entries);
}

private static Money usedIn(YearMonth month, List<Entry> entries) {
  return entries.stream()
      .filter(entry -> monthOf(entry.requestedAt()).equals(month))
      .map(Entry::amount)
      .reduce(Money.ofCents(0), Money::plus);
}
```

(`clock` is a static field that stands in for the computer's clock, so that I can move it.) The signature says that you hand over a list of entries and get an amount of money. That leaves something out. The answer also depends on when you ask, and nothing at the call site tells you so. I gave it Ines's three December payouts at one second before midnight on December 31, UTC, and it said 4700.00. A second later I gave it the same list and it said 0.00.

Same argument, two answers. The month did change, and the limit is supposed to reset, so the business behavior is right. What's wrong is that a caller can't see the thing the answer turns on, and a test can't choose it.

The repair is almost embarrassingly small.

```java
static Money usedThisMonth(List<Entry> entries, Instant now) {
  return usedIn(monthOf(now), entries);
}
```

Now the moment is an argument like any other. Here are both versions, called on either side of midnight. The left column shows what the wall clock said during the call; `e` is Ines's list.

```text
                       legacy(e)  pure(e, dec)   pure(e, jan)
2026-12-31T23:59:59Z   4700.00    4700.00        0.00
2027-01-01T00:00:00Z   0.00       4700.00        0.00
```

Ask the new one about December and it says 4700.00, whether you ask in December or in January. Its columns don't change on the way down. And the test that could only wait for midnight can go and stand on either side of it.

```java
@Test void theMonthEndsAtMidnightUtc() {
  var entries = List.of(new Entry(
      Money.ofCents(48_000), Instant.parse("2026-12-31T23:20:00Z")));

  assertEquals(Money.ofCents(48_000),
      usedThisMonth(entries, Instant.parse("2026-12-31T23:59:59Z")));
  assertEquals(Money.ofCents(0),
      usedThisMonth(entries, Instant.parse("2027-01-01T00:00:00Z")));
}
```

There's no mock in it, no fixed-clock bean, no Spring context. It checks the most awkward second of the year, and it'll give the same verdict on any day you run it.

## Can you swap the call for its answer?

A function like `usedThisMonth` is called a pure function. The usual definition has two halves: the result depends only on the arguments, and computing it does nothing else that anybody could notice. That's accurate, but I find a different question more useful when I'm looking at real code. Could I replace this call with the value it returned, and would the program still do the same thing?

The question goes back to Christopher Strachey, who wrote in [lecture notes from 1967](https://doi.org/10.1023/A:1010000313106) that "if we wish to find the value of an expression which contains a sub-expression, the only thing we need to know about the sub-expression is its value." Everything else about it can be ignored, including, he added, "the colour of the ink." The formal name is referential transparency. I'll call it the swap test.

Try it on Fairground's fee, one percent with a floor and a ceiling. This is `feeFor` in `core-java/src/main/java/fairground/core/Payouts.java`.

```java
/**
 * One percent, rounded half up to the cent,
 * between $0.50 and $20.00.
 */
public static Money feeFor(Money amount) {
  return Money.ofCents(
      Math.clamp((amount.cents() + 50) / 100, MIN_FEE, MAX_FEE));
}
```

And here's a version that looks just as harmless.

```java
static Money loggedFeeFor(Money amount) {
  Money fee = feeFor(amount);
  System.out.println("  log: the fee for " + amount + " is " + fee);
  return fee;
}
```

Take the fee for $480.00 and add it to itself, once by calling the function twice, and once by keeping the first answer and using it twice.

```java
System.out.println("loggedFeeFor(x) + loggedFeeFor(x)");
System.out.println("  = " + loggedFeeFor(x).plus(loggedFeeFor(x)));
System.out.println("fee + fee, where fee = loggedFeeFor(x)");
Money logged = loggedFeeFor(x);
System.out.println("  = " + logged.plus(logged));
```

I did the same for `feeFor`, and this is what the four sums print.

```text
feeFor(x) + feeFor(x)
  = 9.60
fee + fee, where fee = feeFor(x)
  = 9.60
loggedFeeFor(x) + loggedFeeFor(x)
  log: the fee for 480.00 is 4.80
  log: the fee for 480.00 is 4.80
  = 9.60
fee + fee, where fee = loggedFeeFor(x)
  log: the fee for 480.00 is 4.80
  = 9.60
```

All four sums agree. But for `loggedFeeFor`, swapping the call for its answer changed what the program printed, so it isn't pure. You may feel that a missing log line is nothing to get upset about, and I mostly agree; we'll come back to logs. Suppose the line had charged a card, though. The code would have the same shape, and the test would give the same verdict.

The swap test is worth having because you swap calls for answers all the time without calling it that. You do it when you extract a repeated call into a variable, when you add a cache, when you move a computation out of a loop, and when you decide that two lookups can run in either order. With a pure function each of those is safe by construction. With anything else, each is a small investigation, and you conduct it by reading the body, and then the bodies of whatever it calls.

## What signatures leave out

Purity fails in a limited number of ways, and you can learn to spot them. Either the function takes in something that isn't in its parameter list, or it puts out something that isn't in its return type. We'll call them hidden inputs and hidden outputs.

| What's hidden | In Fairground | How it bites |
|---|---|---|
| Input: the clock | `YearMonth.now()` | Wrong for an hour a month |
| Input: randomness | an id made on the spot | A retry is a new payout |
| Input: a field or a row | `available_cents` | Depends on who ran before |
| Output: a changed object | `seller.reserve(amount)` | Ines's $480.00 |
| Output: a write or a message | insert, bank call, log | Happens twice, or not at all |
| Output: an exception | six refusals | The caller finds out late |

Exceptions tend to surprise people in this list. A method that returns `PayoutReceipt` and throws `SellerSuspendedException` has two ways to answer, and its return type mentions one. (I'm being strict here so that the idea is clear. Chapter 6 is about when throwing is still the right thing to do.)

Go back to `open` from Chapter 1 with this table in hand. It declares one input, the command, and one output, the receipt. The hidden inputs are the seller's row, any earlier payout with the same id, the month's total, the fee policy, and the clock. The hidden outputs are the reduced balance, the new row, the lock on the seller, and the exceptions. That's why a one-line rule needed four mocks to test: each mock is a hidden input being smuggled back in, or a hidden output being caught on its way out. And when the refactoring turned one of those hidden outputs, the exception, into an honest return value, the other hidden output, the changed seller, was left standing there with nothing to undo it.

## Bringing the inputs to the front

The cure for a hidden input is nearly always the one we used for the clock. Make it a parameter.

It's worth separating this from what you probably do already, which is to inject a `java.time.Clock`. `app-oop` does that, and it's a real improvement over calling `Instant.now()`, because a test can hand in a fixed clock. But an injected clock is still a thing to be asked, and it can answer differently each time. If one request asks it at 23:59:59.999 to work out the monthly total, and asks again a millisecond later to stamp the payout, that request has happened in two different months. An `Instant` parameter can't do that. It was read once, by somebody else, and the whole computation agrees on what time it is.

Randomness goes the same way. A Fairground payout has an id, and the obvious place to create one is inside the service, with `UUID.randomUUID()`. In our API the client makes the id and sends it with the request. If the connection drops and the client sends the same request again, the service sees the same id and recognizes the payout it already has. Had the service been rolling the dice itself, a repeated request would have looked like a second payout. The API design and the purity argument turn out to want the same thing, for the same reason: the id is an input, so say so.

How far do you push this? Somebody has to read the real clock in the end. In this book's services that happens in the outer layer, once for each decision, and the value is passed down. The function that decides about a payout will look like this in Java, once we've built the types it mentions.

```java
public static Result<PayoutRefused, Payout.Opened> decide(
    PayoutRequest request, Seller seller, Money usedThisMonth,
    Instant now) {
  // …
}
```

Compare that with `open`. Every fact the decision rests on is in the parentheses. A test supplies them by writing them down. What's missing is where they come from, and that's deliberate: `decide` doesn't know that sellers live in Postgres, and it can't find out.

You can also see the limits of the trick. The month's total has become a number that somebody looked up earlier. If another payout was opened in between, the number is stale, and `decide` will reason impeccably from a wrong fact. Purity doesn't solve that problem. It moves the problem to a place where you can see it, and we'll have to deal with it there, in Chapters 9 and 12.

It also matters which functions you do this to. `PayoutRepository` in `app-oop` has a method `usedInMonthOf(now, sellerId)`, and it takes `now` as an argument, which is good. It still runs a query, so its answer depends on what's in the table, and it isn't pure. That's fine. Reading the table is its job. I don't want to purify the repository; I want the arithmetic of the monthly limit to be somewhere else.

## A program that does nothing

Taken as a rule for whole programs, purity is absurd. Simon Peyton Jones, one of the people behind Haskell, [put it mildly](https://simon.peytonjones.org/assets/pdfs/tackling-awkward-squad.pdf): "a program that had no observable effect whatsoever (no input, no output) would not be very useful." Fairground exists to change rows and move money. If nothing it does can be noticed from outside, nobody gets paid.

So the aim is to collect the side effects in few places and keep them out of the rules. A payout request then looks like a sandwich: read the facts, work out the answer with pure functions, write the result. The top and bottom layers will always need a database to be tested properly. The middle needs nothing, and the middle is where the business rules are, with their boundaries and special cases, so that's where you want tests to be cheap.

Logs are where people get stuck when they try this, so let me say what I do. By the letter of the definition a log line is a side effect, and `loggedFeeFor` failed the swap test because of one. In practice I ask who would mind if the line appeared twice or went missing. If it's a debug message, nobody would, and I'd rather have it than win an argument about purity. If it's an audit entry that a regulator might ask for, it isn't really a log line. It's part of the result, and it should be returned, or stored in the same transaction as the thing it describes. Between those two, I log in the outer layer, where the code is already talking to the world, and I log the value that the pure function returned. A decision that comes back as a value with its reasons attached, such as `MonthlyLimitExceeded` with a limit, a used amount, and a requested amount, makes a better log entry than anything I'd have written by hand in the middle.

## An answer for every argument

There's one more way for a signature to promise too much, and it can happen in a function that has no hidden inputs at all. `Money` in our core is a count of cents that can't be negative. Here is the part we need from `core-java/src/main/java/fairground/core/Money.java`.

```java
/** US dollars, counted in cents. Never negative. */
public record Money(long cents) implements Comparable<Money> {
  public Money {
    if (cents < 0)
      throw new IllegalArgumentException("negative money: " + cents);
  }

  public static Money ofCents(long cents) { return new Money(cents); }

  public Money plus(Money other) {
    return new Money(Math.addExact(cents, other.cents));
  }
  public Money minus(Money other) {
    return new Money(cents - other.cents);
  }
  // …
}
```

Read the signature of `minus`: give me money, I'll give you money. Then ask it for $60.00 minus $480.00. A function that has an answer for every argument its types allow is called total, and one that doesn't is called partial. `feeFor` is total, since any amount has a fee. `minus` is partial, and the signature doesn't warn you.

The gap can sit closer than you'd think. A payout knows its net amount, which is the amount minus the fee. Since the fee is never less than $0.50, the net of a $0.30 payout is an exception.

```java
Money amount = Money.ofCents(30);
System.out.println("fee: " + feeFor(amount));
System.out.println("net: " + amount.minus(feeFor(amount)));
```

```text
fee: 0.50
Exception in thread "main" java.lang.IllegalArgumentException:
  negative money: -20
  …
```

Does that matter? In Fairground it can't happen, because `decide` refuses anything under $10.00 before it computes a fee. The exception marks a broken assumption, and I want it to be loud. That makes `minus` a reasonable partial function: whoever calls it is supposed to have compared the amounts already, and if they haven't, there's a bug to find.

A seller who asks for more than she has is a different matter. That happens every day, it's nobody's bug, and the caller needs to do something about it. There, a function that blows up on ordinary input is making a promise it can't keep. One remedy is to widen the output so that a refusal is one of the answers, which is what Chapter 6 does. The other is to narrow the input so that a bad argument can't be written down. That one suits things like a malformed amount or an empty memo, and Chapter 8 uses it there. Both are attempts to make the signature true.

And a true signature is all we've been after. A pure, total function can still be wrong. If I'd typed 10 in `feeFor` where there's a 100, it would pass the swap test, answer every argument, and charge Tomas $20.00 on his $480.00 on any day of the year. What purity gives you is a mistake that holds still. The same input shows it to you every time, on your laptop, in the middle of the afternoon.

## Counting in your own code

Before you go on, pick a method from a service you work on. Choose one with a rule in it, something with an `if` that a product manager would recognize, and preferably one whose test you dislike. Write its signature on a piece of paper. Under it, list what it reads that isn't a parameter: fields, the clock, configuration, rows, the security context, a thread-local you'd forgotten about. Then list what it changes or sends that isn't in the return type, and don't leave out the exceptions.

Now draw a line around the `if` and write down only what that decision needs. It'll usually be two or three plain values. Those are the parameters of a function you could write this afternoon, and the first test for it will take less time than setting up the mocks for the old one did. Keep the piece of paper, because you'll want it again when we get to Chapter 11.

### Key Points

- A pure function depends only on its arguments and does nothing else you can notice. The practical check is whether you could replace the call with its result.
- Hidden inputs (clock, randomness, fields, rows) and hidden outputs (changed objects, writes, exceptions) are what a signature leaves out, and each one costs you test setup.
- Pass `now` and ids in as values. An injected clock is better than the system clock, but a value that was read once is better still.
- Side effects don't disappear. Gather them at the edges and keep the rules in the middle free of them.
- Pure doesn't mean correct, and a pure function can still fail to answer some arguments, as `Money.minus` does.
