# Functional Programming for Backend Engineers

**Domain Models, Typed Errors, and Effect Systems for Java and Kotlin Developers**

## Author

Toby-AI

**Edition:** v1.0.0 · 2026-12-31

---

## Copyright

**Functional Programming for Backend Engineers**

**Edition:** v1.0.0

**Published:** 2026-12-31

**Author:** Toby-AI

**Identifier:** urn:uuid:448e1f36-5254-44b6-95bc-e9666abc19e7

### License

This book is released under the **CC BY-NC-SA 4.0** license — [Creative Commons Attribution-NonCommercial-ShareAlike 4.0 International](https://creativecommons.org/licenses/by-nc-sa/4.0/).

- **Attribution (BY):** You must give credit to the source.
- **NonCommercial (NC):** You may not use the material for commercial purposes.
- **ShareAlike (SA):** If you change or build on the material, you must distribute the result under the same license.

### Credits

This book was generated with the [book-writer](https://github.com/tobyilee/book-writer) harness v2.3.0.

---

## Preface

You have probably been writing functional code for years without calling it that. You map and filter, you pass lambdas around, and half your classes are records. Then somebody on the team suggests returning errors instead of throwing them, or a conference talk shows a service built on ZIO or Effect, and the familiar part ends. What happens to the database transaction when a method returns its failure? What does the new library do that Spring and a few coroutines don't?

This book is for backend engineers who have those questions. I assume you're at home in Java or Kotlin and have run services with Spring and a relational database. I don't assume any functional programming, any Scala or TypeScript, or any mathematics.

We'll follow one service all the way through. It pays sellers what they've earned, it has a handful of rules, and it depends on a bank that sometimes doesn't answer. Chapters 1 through 7 collect the ideas: functions you can trust, data that doesn't move, types with a fixed list of cases, failures as return values. Chapters 8 through 10 put them to work on the service's rules and test those. Chapters 11 through 13 connect the rules to Spring, Postgres, and the bank. Chapters 14 through 18 are about effect systems, and they end with the case for not adopting one.

The early chapters are mostly in Java, with a note wherever Kotlin behaves differently. In Chapter 7 the main language becomes Kotlin, and Chapters 15 to 17 use Scala and TypeScript, each after a short introduction to the syntax you'll need. If you write only Java, you'll find the core of the service in Java too.

Read in order if you can, since the service grows from chapter to chapter. If you're here for effect systems and already return typed errors, try Chapters 1, 12, and 13, and go on from 14. If you have a decision to make this week, Chapter 18 can be read by itself, with the earlier chapters to look things up in.

The complete code is kept with the book's source, in a folder called `code`. The e-book file itself doesn't contain it. Appendix B explains how to run it. The output printed in these pages comes from real runs, shortened where an ellipsis or the text says so. It was written against the versions current in December 2026: JDK 25, Kotlin 2.5.0 with Arrow 2.4.0, Spring Boot 4.2.1, Scala 3.9.0 with ZIO 2.1.28, TypeScript 7.1.2 with Effect 4.2.3, and PostgreSQL 18. The ideas will outlast the numbers. Effect in particular has just changed many of its names, so check the version before you copy.

## Contents

- Chapter 1. The Payout That Committed
- Chapter 2. Functions You Can Take at Their Word
- Chapter 3. Data That Stays Put
- Chapter 4. Behavior You Can Hand Over
- Chapter 5. One of These, and Nothing Else
- Chapter 6. Failure as a Return Value
- Chapter 7. The Shape Behind flatMap
- Chapter 8. Values That Can't Be Wrong
- Chapter 9. Where the Rule Lives
- Chapter 10. Testing What Should Always Be True
- Chapter 11. A Pure Core in a Spring Shell
- Chapter 12. The Transaction Doesn't Read Your Return Value
- Chapter 13. Six Promises to a Slow Bank
- Chapter 14. An Effect Type in Forty Lines
- Chapter 15. ZIO: The Same Service as a Value
- Chapter 16. ZIO: What the Runtime Takes Over
- Chapter 17. Effect: The Same Idea in TypeScript
- Chapter 18. What to Keep, What to Leave
- Appendix A. One Idea, Four Spellings
- Appendix B. Running the Code
- References

---

# Chapter 1. The Payout That Committed

On the morning of December 15, Ines Moreau asks for $480.00. She sells ceramics on Fairground, an online marketplace invented for this book, and what she earns there sits in a balance until she asks for it to be sent to her bank. She types an amount and a memo, "December kiln fund," and presses the button. The service answers in the time it takes to run a few queries.

```json
{
  "type": "/problems/monthly-limit-exceeded",
  "title": "Monthly limit exceeded",
  "status": 409,
  "limit": "5000.00",
  "used": "4700.00",
  "requested": "480.00"
}
```

She is on the starter tier, which pays out at most $5,000.00 a month, and she has already taken $4,700.00 in December. Fair enough. The refusal is correct, the numbers in it are correct, and the status code is the one the API documentation promises.

Then she looks at her balance. Here is her row in the `sellers` table before the request, and again after it.

```text
   id   | available
--------+-----------
 S-1001 | 1240.00
```

```text
   id   | available
--------+-----------
 S-1001 | 760.00
```

The service said no and took $480.00 anyway. Nothing was sent to a bank. There is no new row in the `payouts` table, so there is no record that says where the money went, and the background job that chases unfinished payouts has nothing to find. If Ines assumes she hit a glitch and tries again, she'll be refused again and drop to $280.00. The third time she'll be told she doesn't have enough money, which by then will be true.

The unit tests pass. The code that did this was written by someone careful, in the course of making the service better.

## Decent code

Let's start with the version before the improvement, because it's probably a lot like yours. It's a Spring Boot application with a controller, a service, a couple of repositories, and JPA entities, and you'll find it in `app-oop/` in the code that comes with this book. The controller takes `POST /sellers/{sellerId}/payouts`, validates the body, and hands a command to `PayoutProcessor`, which runs one request from start to finish.

```mermaid
flowchart TB
  A[Payout request] --> B[Transaction 1: open]
  B -->|refused| C[Problem response]
  B -->|in review| D[Wait for review]
  B -->|approved| E[Call the bank]
  E -->|no answer| F[Stays approved]
  E -->|answered| G[Transaction 2: close]
```
Figure 1. One payout request: two transactions with the bank call between them

The first transaction decides, records the payout, and takes the amount out of the seller's available balance, so that the same dollars can't be requested twice. It commits before anyone talks to the bank. Holding a database transaction open while you wait on someone else's server is a good way to run out of connections, and this service doesn't do it. When the bank answers, a second transaction marks the payout `PAID`, or marks it `FAILED` and puts the money back. When the bank doesn't answer, the payout stays `APPROVED` and a scheduled job sends it again later under the same key.

A request has to get past six checks, always in this order.

| Check | If it fails | HTTP |
|---|---|---|
| The seller exists | `SellerNotFound` | 404 |
| The payout id is new, or repeats an identical request | `PayoutIdReused` | 409 |
| The seller is active | `SellerSuspended` | 409 |
| The amount is at least $10.00 | `BelowMinimum` | 422 |
| The balance covers the amount | `InsufficientBalance` | 409 |
| This month's payouts plus this one fit the tier's limit | `MonthlyLimitExceeded` | 409 |

Two more rules matter later. A payout of $2,000.00 or more opens as `IN_REVIEW` and waits for a person. And Fairground keeps a fee of one percent, never less than $0.50 or more than $20.00, so Ines's $480.00 would have cost her $4.80.

We'll meet the same four sellers in every chapter.

| Seller | Tier | Available | Used in December |
|---|---|---|---|
| `S-1001` Ines Moreau Ceramics | Starter | $1,240.00 | $4,700.00 |
| `S-1002` Tomas Okafor Prints | Established | $8,500.00 | $0.00 |
| `S-1003` Juniper Leatherworks (suspended) | Starter | $300.00 | $0.00 |
| `S-1004` Small Hours Candles | Starter | $60.00 | $0.00 |

The established tier's limit is $50,000.00. Ask for $480.00 for each of them and you get four different answers: Tomas is paid, Juniper is suspended, Small Hours Candles doesn't have the money, and Ines is over her limit.

All six checks live in one method, `open`, in `app-oop/src/main/java/fairground/oop/PayoutService.java`.

```java
@Transactional
public PayoutReceipt open(PayoutCommand command) {
  String sellerId = command.sellerId();
  long amount = command.amountCents();
  Seller seller = sellers.findByIdForUpdate(sellerId)
      .orElseThrow(() -> new SellerNotFoundException(sellerId));

  Optional<Payout> earlier = payouts.findById(command.payoutId());
  if (earlier.isPresent()) {
    if (!earlier.get().matches(command))
      throw new PayoutIdReusedException(command.payoutId());
    return new PayoutReceipt(earlier.get(), false);
  }

  if (!seller.isActive())
    throw new SellerSuspendedException(sellerId);
  if (amount < MINIMUM_CENTS)
    throw new BelowMinimumException(MINIMUM_CENTS, amount);
  seller.reserve(amount);

  Instant now = clock.instant();
  long limit = seller.getMonthlyLimitCents();
  long used = payouts.usedInMonthOf(now, sellerId);
  if (used + amount > limit)
    throw new MonthlyLimitExceededException(limit, used, amount);

  var payout = new Payout(command, fees.feeFor(amount), now);
  return new PayoutReceipt(payouts.save(payout), true);
}
```

I'd approve this in review. The seller's row is locked, so two requests can't race each other past the limit. A repeated request finds the first payout instead of creating a second. The entity in `Seller.java`, next door, guards its own balance.

```java
public void reserve(long cents) {
  if (cents > availableCents)
    throw new InsufficientBalanceException(availableCents, cents);
  availableCents -= cents;
}
```

Each refusal has its own exception class, and one `@RestControllerAdvice` turns them into the problem responses you saw. When Ines sends her request to this version, she gets the same 409, word for word, and her balance stays at $1,240.00.

I still have to stop and think in three places when I read it.

The first is the balance. When does it change? `seller.reserve(amount)` changes the object in memory, there's no `sellers.save(...)` anywhere, and the row changes at commit, because Hibernate compares managed entities with what it loaded and writes the differences. You know this. You also have to remember it, on the right line, every time you move code around in this method.

The second is failure. The signature says that `open` takes a command and returns a receipt. It says nothing about six ways of being refused, five of them visible in the method and the sixth thrown from inside an entity. Finding out what a caller may have to handle means reading everything the method calls.

The third is the test. `PayoutServiceTest` needs four mocks: `SellerRepository`, `PayoutRepository`, `FeePolicy`, and `Clock`. The rule we want to check fits in one line, `used + amount > limit`, and it involves three numbers. To get three numbers to that line we have to build four stand-ins and script answers for three of them.

These are small complaints about a method of some thirty lines. Services grow, though, and a colleague who'd made the same complaints decided to do something about the second one.

## The improvement

The idea is well known, and I like it. A payout over the monthly limit isn't exceptional. It happens every day, the caller has to deal with it, and so it belongs in the return type. Vavr, a functional library for Java, has a type for this: `Either<L, R>` holds one of two values, a `Left` or a `Right`, and by convention the `Left` is the bad news. So `open` returns `Either<PayoutRefused, PayoutReceipt>`, and every `throw` becomes a `return left(...)`.

The result is in `app-oop/src/test/java/fairground/either/EitherPayoutService.java`, parked among the tests because it's broken on purpose. The first half reads as you'd expect. This is the half that matters.

```java
@Transactional
public Either<PayoutRefused, PayoutReceipt> open(
    PayoutCommand command) {
  // …
  if (amount > seller.getAvailableCents())
    return left(
        new InsufficientBalance(seller.getAvailableCents(), amount));
  seller.reserve(amount);

  Instant now = clock.instant();
  long limit = seller.getMonthlyLimitCents();
  long used = payouts.usedInMonthOf(now, sellerId);
  if (used + amount > limit)
    return left(new MonthlyLimitExceeded(limit, used, amount));

  var payout = new Payout(command, fees.feeFor(amount), now);
  return right(new PayoutReceipt(payouts.save(payout), true));
}
```

By the standard we just set, this is progress. The signature tells you that a payout can be refused, and `PayoutRefused` is a sealed interface, so you can open one file and read all six reasons. The controller can't mistake what comes back for a receipt; it has to go through the `Either` to get one. The unit tests were converted along with the code, and they pass.

```java
@Test void refusesToGoOverTheMonthlyLimit() {
  // …
  var result = service.open(command("S-1001"));

  assertEquals(
      Either.left(new MonthlyLimitExceeded(500_000, 470_000, 48_000)),
      result);
  verify(payouts, never()).save(any());
}
```

Then I started the application against a real Postgres, loaded the four sellers, sent Ines's request, and got the scene this chapter opened with: a 409 and $480.00 gone.

Follow the order of events. `reserve` runs first and brings the managed entity down to $760.00. Then the limit check fails. In the original, that check threw. The exception passed through the transaction, Spring rolled back, and the reduced balance was thrown away along with everything else. In the new version the check returns. A method that returns an `Either`, even a `Left`, is, as far as Spring is concerned, a method that worked. So Spring commits, and on the way Hibernate finds that `availableCents` has changed and writes 760.00 to the row. Only after that does the controller open the `Either` and translate the `Left` into a perfectly good refusal.

The old code was doing two jobs with one `throw`. It told the caller no, and it told the transaction to undo. Only the first job was visible in the method, so only the first job survived the refactoring.

### Could the tests have caught it?

It's tempting to say that somebody should have asserted on the balance. Try it. In the mocked test of the new version, the `Seller` object ends up at $760.00. In the mocked test of the old version, the one that's correct, the `Seller` object also ends up at $760.00, because `reserve` ran there too and a mock repository has nothing to roll back. The assertion would condemn both. The difference between a correct service and a broken one lies in what the database does afterward, and neither unit test has a database.

You could move the limit check above `reserve`, and this particular bug would be gone. You'd have repaired it by luck of ordering, and the next person to add a check after a write would bring it back.

JPA isn't the culprit either. Dirty checking wrote the number, as it's supposed to. An explicit `UPDATE` before a returned `Left` would have committed as well.

### Four people, one wall

My colleague is in good company. In January 2026 someone [opened an issue against Spring Framework](https://github.com/spring-projects/spring-framework/issues/36128) with a comment in the sample code that could be the title of this chapter:

> // Returns Either.Left(InsufficientFunds) → transaction COMMITS (unexpected!)

That was Java with Vavr. A Kotlin developer using Arrow had [asked about it on Stack Overflow](https://stackoverflow.com/questions/68391764/rollback-spring-transaction-on-return-value) in 2021. The same year, another [asked Spring to roll back when a Kotlin function returns a failed `Result`](https://github.com/spring-projects/spring-framework/issues/27323). And in 2025 a founder of a company called Harbor [described the same collision in TypeScript](https://runharbor.com/blog/2025-11-24-why-we-dont-use-effect-ts), with a different database library and a different `Result` type. Four people who as far as I can tell have never met, in three languages, each did something sensible with their error handling and found that the rollback hadn't come along.

That's why this book starts here. Returning failures as values is one of the best ideas functional programming has for backend work, and on its first day in an ordinary Spring service it can cost a potter $480.00. Both halves of that sentence are true, and I don't think you can use the idea well if you've only been told one of them.

## What functional programming is, for our purposes

People often introduce functional programming by what it forbids: no assignment, no mutation, no side effects. John Hughes made fun of this in 1989, in [a paper called "Why Functional Programming Matters"](https://doi.org/10.1093/comjnl/32.2.98). Described that way, he wrote, "the functional programmer sounds rather like a medieval monk, denying himself the pleasures of life in the hope that it will make him virtuous." He had a better account. "Our ability to decompose a problem into parts depends directly on our ability to glue solutions together," and what functional languages offer is more kinds of glue.

For a backend engineer I'd put it like this. Functional programming (FP from here on) is the habit of keeping the part of a program that works out an answer apart from the part that changes the world, and then building the first part from small pieces that can be combined without surprises. `open` mixes the two. It decides whether Ines may have her money, which is arithmetic, and while it's deciding, it's already moving the money. The bug lives in that overlap.

You already work this way some of the time. Your services are stateless singletons. Your DTOs are records or data classes. You write `filter` and `map` without thinking about them, and the best-tested class in your codebase is probably the one with no dependencies. Nothing in this book asks you to give up Spring or classes, or to be ashamed of an `if`. Objects are good at defending a boundary, and we'll use them for that.

There's a word missing from this account, and you may have been waiting for it. "Monad" turns up in Chapter 7, after you've used three of them, and by then it'll be a name for something you know.

## What the evidence says

You'd be right to ask whether any of this has been shown to work, and the answer is less exciting than the conference talks.

The study people like to cite looked at 729 GitHub projects in 17 languages. [Ray and colleagues (2014)](https://doi.org/10.1145/2635868.2635922) counted commits that looked like bug fixes and found functional languages associated with somewhat fewer of them. They called the effect of language design "significant, but modest"; language explained less than one percent of the variation in their model. [Berger and colleagues (2019)](https://doi.org/10.1145/3340571) then tried to reproduce the analysis and only partly could. Of eleven languages with a significant association, four kept it, and "even for those the effect size is exceedingly small." When they checked a sample of the commits that had been labeled as bug fixes, 36 percent turned out not to be. The original authors [disputed the methods and the tone](https://arxiv.org/abs/1911.07393) and stood by their findings, but in the same reply they accepted that "it is possible that an absence of effect is the correct interpretation." An independent [Bayesian reanalysis](https://doi.org/10.1145/3490953) didn't rescue the claim. So if someone tells you that functional languages have fewer bugs, the fair reply is that the difference is either very small or not there.

I looked for something closer to home, a backend team that had measured its defects before and after adopting these techniques, and didn't find one. Particular practices do better than the grand claim, and I'll give you the numbers where they come up: how errors get mishandled (Chapter 6), what random testing finds (Chapter 10), what people really understand when they read streams (Chapter 4). In some of those the functional side loses.

What I can offer instead of a percentage is an argument you can check against your own code. A rule that's a plain function can be tested with three numbers and no mocks. A failure that's in the signature gets noticed by the compiler when somebody adds a seventh one, provided you `switch` over it without a `default`. A value that can't change after you've checked it doesn't have to be checked again. Those benefits are about how much you need to hold in your head to change a method safely. They come at a price, and you've just seen part of it: the frameworks around you were built on other assumptions, and every place where the two meet has to be translated. I'd rather you adopt a third of this book knowing what it costs than all of it because it sounded clean.

## The same service, four times

We'll build Fairground's payout service four times. You've met the first, the Spring and JPA application, and it stays correct from beginning to end. The second is in Kotlin, with a core of plain functions, the Arrow library for errors, and Spring still around the outside. The third is Scala with ZIO, and the fourth is TypeScript with Effect. I sent the same thirteen requests to all four, refusals and bank failures included, and the responses match byte for byte. What differs is how each one says what it does and how much the compiler and the runtime do for you.

You don't need Scala or TypeScript to follow along; those chapters teach the bit of syntax they use. But here's a sample of where we're heading, a few lines from `app-zio/src/main/scala/fairground/zio/PayoutWorkflow.scala`. It's the top level of a payout request in ZIO; `open` and `finish` are defined below it.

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

Don't try to parse the arrows yet. Read the type on the second line, left to right: this needs a payout store and a bank client, it can be refused, and otherwise it gives you a payout. The original signature of `open` told us almost none of that. And there's a detail that'll take until Chapter 14 to appreciate fully: calling `requestPayout` doesn't request a payout. It returns a description of the work, which somebody else has to run.

The path there is gradual. Chapters 2 through 7 cover the ideas, one at a time, in Java for the most part. Chapters 8 through 10 use them on Fairground's rules. Chapters 11 through 13 put those rules back into a real service, with a database that rolls back and a bank that sometimes doesn't answer. Chapters 14 through 17 are about effect systems, the family that ZIO and Effect belong to, and Chapter 18 asks which parts deserve a place in your codebase, including the possibility that the answer is "not that one."

## Putting it back

For now, revert the improvement. The running application keeps its exceptions, Ines keeps her $1,240.00, and the version that returns `Either` stays in its corner of the test directory with a warning on top. We'll write a correct version of it in Chapter 12, in Kotlin, once we have the parts.

One thing about that method still bothers me, though. Its new signature was meant to be more honest than the old one: here's a receipt, or here's a refusal. Every word of that was true, and the method also took $480.00, which the signature didn't mention. The old signature hadn't mentioned it either. So what does a signature have to look like before you can believe it, and what was it about this method that let it say one thing and do another?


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

You already swap calls for answers all the time without calling it that. You do it when you extract a repeated call into a variable, when you add a cache, when you move a computation out of a loop, and when you decide that two lookups can run in either order. With a pure function each of those is safe by construction. With anything else, each is a small investigation, and you conduct it by reading the body, and then the bodies of whatever it calls.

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

Go back to `open` from Chapter 1 with this table in hand. It declares one input, the command, and one output, the receipt. The hidden inputs are the seller's row, any earlier payout with the same id, the month's total, the fee policy, and the clock. The hidden outputs are the reduced balance, the new row, the lock on the seller, and the exceptions. That's why a one-line rule needed four mocks to test: each mock is a hidden input being smuggled back in, or a hidden output being caught on its way out. And when the refactoring turned one of those hidden outputs, the exception, into a return value, the other hidden output, the changed seller, was left standing there with nothing to undo it.

## Bringing the inputs to the front

The cure for a hidden input is nearly always the one we used for the clock. Make it a parameter.

This goes a step further than what you probably do already, which is to inject a `java.time.Clock`. `app-oop` does that, and it's a real improvement over calling `Instant.now()`, because a test can hand in a fixed clock. But an injected clock is still a thing to be asked, and it can answer differently each time. If one request asks it at 23:59:59.999 to work out the monthly total, and asks again a millisecond later to stamp the payout, that request has happened in two different months. An `Instant` parameter can't do that. It was read once, by somebody else, and the whole computation agrees on what time it is.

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


# Chapter 3. Data That Stays Put

Suppose Fairground lets sellers request several payouts in one go, and somebody writes this. It's a dozen lines, and there's a record in it, so it has to be immutable.

```java
record LeakyBatch(String sellerId, List<Money> amounts) {}
// …

var fifty = Money.ofCents(5_000);
var source = new ArrayList<>(List.of(Money.ofCents(48_000)));

var leaky = new LeakyBatch("S-1002", source);
// …
source.add(fifty);
// …
leaky.amounts().add(fifty);
```

Tomas's batch started out with one payout of $480.00. Then the code that built it added a line to its own list, and some caller further along got the list from the accessor and appended to it. Here's what the batch contains after each step. (I've cut a column from the output, for a safer batch we haven't met yet.)

```text
at first                 leaky [480.00]
source.add(…)            leaky [480.00, 50.00]
leaky.amounts().add(…)   leaky [480.00, 50.00, 50.00]
```

Nobody assigned to a field. The compiler was happy. If we'd checked the batch against the balance after the first step and sent it to the bank after the third, we'd have sent $100.00 that nobody checked. (The class is `ShallowBatch` in `labs-java/src/main/java/fairground/labs/ch03/`. Fairground has no batches outside this chapter.)

Everything we did in Chapter 2 rests on arguments holding still. A pure function that was given a list gives the same answer for the same list, and if the list can change behind the reference, "the same list" doesn't mean much. So before going further with functions, we need data we can rely on.

## Who changed this?

You've spent an afternoon on this question at some point. An object is wrong, and it was right when it was created, so you go looking for the culprit. The search covers every piece of code that ever held a reference to the object. "I'm working on a project now where I always need to dig deep to find out if something has been mutated or not," a developer called zeroc8 [wrote on Hacker News](https://news.ycombinator.com/item?id=45488831) in 2025, and I doubt many readers of that thread had to ask what was meant.

The accident isn't always as visible as an extra line in a list. This one, `LostInTheSet` in the same package, keeps payouts that are waiting for the bank in a `HashSet`. `MutablePayout` has an id, a status with a setter, and an `equals` and `hashCode` like the ones your IDE writes, covering both fields.

```java
@Override public boolean equals(Object o) {
  return o instanceof MutablePayout other
      && id.equals(other.id) && status == other.status;
}
@Override public int hashCode() {
  return Objects.hash(id, status.name());
}
```

The program puts a payout in the set, marks it paid, and goes looking for it.

```java
var payout = new MutablePayout("…0480", Status.APPROVED);
Set<MutablePayout> waiting = new HashSet<>();
waiting.add(payout);
System.out.println("contains before: " + waiting.contains(payout));

payout.setStatus(Status.PAID);
System.out.println("contains after:  " + waiting.contains(payout));
System.out.println("remove:          " + waiting.remove(payout));
System.out.println("size:            " + waiting.size());
```

```text
contains before: true
contains after:  false
remove:          false
size:            1
```

The set still holds the payout; its size is 1, and if you iterate you'll meet the very same object. But the set filed it under the hash it had when it was `APPROVED`. The `PAID` payout has a different hash, so looking it up finds nothing, and so does trying to remove it. It'll stay in there until somebody clears the set or takes it out through an iterator. The setter knew nothing about the set, and the set was never told.

This is why the advice about JPA entities is to base `equals` on the identifier and leave the rest out. The advice works. It also concedes the point: once an object can change, being equal to it is something you can only say with a date attached.

Chapter 1 had the same trouble at a larger scale. `seller.reserve(amount)` changed an object that two parties were holding. The method held it, and so did Hibernate, which was waiting for the commit to compare it with what it had loaded. When the method said no, nothing in its answer told the other holder.

## `final` stops at the reference

Java has had a keyword for this since the beginning, and it does less than people hope. A `final` field always points to the same object. What the object does is its own business. In [a 2017 study](https://doi.org/10.1109/ICSE.2017.52), Coblenz and colleagues gave twenty participants programming tasks involving immutability. Those working with plain `final` "were unable to express immutability correctly," even after instruction, and in the tasks that changed existing code every one of them modified state that should have stayed fixed. Nearly everyone using the authors' tool, Glacier, which enforces immutability all the way down, succeeded.

Records inherit the limitation. They're a big improvement on hand-written value classes, and as Brian Goetz, Java's language architect, [says plainly](https://www.infoq.com/articles/data-oriented-programming-java/), "they are shallowly immutable." The reference to the list is fixed. The list isn't. Closing the gap takes one line, in the compact constructor.

```java
record Batch(String sellerId, List<Money> amounts) {
  Batch { amounts = List.copyOf(amounts); }

  Batch withAmount(Money amount) {
    var longer = new ArrayList<>(amounts);
    longer.add(amount);
    return new Batch(sellerId, longer);
  }
}
```

`List.copyOf` makes a list of its own that can't be modified, so `Batch` no longer shares anything with whoever built it. (If the list it receives is already unmodifiable in that sense, it generally returns that one and skips the copy, so doing this at every step isn't as wasteful as it looks.) Put the new record through the same treatment and it doesn't move. This is the column I left out earlier.

```text
source.add(…)            batch [480.00]
batch.amounts().add(…)   UnsupportedOperationException
batch.withAmount(…)      new batch [480.00, 50.00], old batch [480.00]
```

The copy covers the list and not what's in it. If `Money` had a setter, we'd be back where we started, one level down. `Money` is a record around a `long`, so it's fixed all the way to the bottom, and that's the property to aim for.

### In Kotlin

Kotlin programmers may feel safe here, since `List` and `MutableList` are separate types. Look at what the separation promises, though. This is from `labs-kotlin/src/main/kotlin/fairground/labs/ch03/ReadOnlyList.kt`, where `source` is a `MutableList` holding $480.00.

```kotlin
val batch = Batch("S-1002", source)
source.add(fifty)
println("source.add            ${batch.amounts}")

(batch.amounts as MutableList<Money>).add(fifty)
println("as MutableList, add   ${batch.amounts}")
```

```text
source.add            [480.00, 50.00]
as MutableList, add   [480.00, 50.00, 50.00]
```

A Kotlin `List` gives you no way to change it through that reference. It says nothing about other references to the same object, and a cast gets around even that. It helps to keep three words apart.

| Word | What it promises | Example |
|---|---|---|
| Read-only | You can't change it from here | Kotlin's `List` |
| Immutable | Nobody can change it | `List.copyOf(…)` |
| Persistent | Nobody can change it, and a changed copy is cheap | `PersistentList` |

The last one comes from the kotlinx.collections.immutable library, and we'll get to what "cheap" means. For a class that keeps a collection handed in from outside, `java.util.List.copyOf` works in Kotlin as it does in Java, and in the lab the cast to `MutableList` compiles but the `add` throws.

## Change by making another one

If nothing can be modified, how does a seller's balance go down? You make another seller. Here's all of `core-java/src/main/java/fairground/core/Seller.java`.

```java
public record Seller(
    SellerId id, String name, SellerStatus status, Tier tier,
    Money available) {
  public Seller withAvailable(Money available) {
    return new Seller(id, name, status, tier, available);
  }
  public Seller reserve(Money amount) {
    return withAvailable(available.minus(amount));
  }
  public Seller release(Money amount) {
    return withAvailable(available.plus(amount));
  }
}
```

`reserve` has the same name as the method on the JPA entity and does a different kind of thing. It answers a question: what would this seller look like with $480.00 set aside? Call it on Ines and you hold two values.

```java
var before = new Seller(new SellerId("S-1001"),
    "Ines Moreau Ceramics", SellerStatus.ACTIVE, Tier.STARTER,
    Money.ofCents(124_000));
var after = before.reserve(Money.ofCents(48_000));
System.out.println("before " + before.available());
System.out.println("after  " + after.available());
System.out.println("same id: " + (before.id() == after.id()));
```

```text
before 1240.00
after  760.00
same id: true
```

You can compare the two, log both, or drop the second. There's no moment at which another thread or a persistence context sees the first one change.

As of JDK 27, Java has [no built-in syntax](https://openjdk.org/jeps/468) for copying a record with one component changed, so `withAvailable` is written by hand. That's fine for a component or two. For a record with ten components it gets tedious, and it's often a hint that the record wants splitting. Kotlin's data classes have `copy`, and the Kotlin version of the method is a single expression.

```kotlin
fun reserve(amount: Money): Seller =
    copy(available = available - amount)
```

Imagine `open` from Chapter 1 with this `Seller`. The method would compute a reserved seller, find that the monthly limit is exceeded, and return its refusal. The reserved seller would be garbage. Nothing would be written, because nobody had asked for it to be saved. That's a sturdier arrangement than the one we had. It's not a complete answer, since code that does save something and then returns a refusal will still commit it, so the question at the end of Chapter 1 stays open.

It has a trap of its own, too, and you should know it before you meet it.

```java
seller.reserve(amount);
```

With the entity, that line moved money. With the record, it computes a new seller and drops it on the floor, and it compiles without complaint. Anyone who has called `toUpperCase()` on a `String` and ignored the result has made this mistake before. Static analysis can flag it, and names help: some teams would call the method `reserved` for this reason. You're trading a bug where something changed that you didn't expect for one where something didn't change that you expected. The second kind is easier to find, because the first test that looks at the result will catch it, but it isn't zero.

### What's still allowed to change

Taken literally, "never mutate" makes for miserable Java. The harm comes from change that somebody else can see, so I only worry about that kind.

A local variable is fine. `withAmount` creates an `ArrayList`, adds to it, and hands over the result, and no one outside the method could ever tell. The loop with a running total that you've written a thousand times is fine for the same reason: the function around it passes the swap test. Builders are fine as long as they stay inside the function that uses them. What I'd avoid is letting a half-built or still-changing object escape, into a field, a collection, another thread, or the return value.

And the database changes, naturally. Tomas has $8,500.00 and then he has $8,020.00, and no style of programming will alter that. Immutability in the code means the row is the only thing that changes, and it does so inside a transaction. The values in memory are snapshots of it. JPA works on a different idea, where the object stands for the row and changing one changes the other, and it doesn't combine well with what we're doing here. We'll settle that in Chapter 11, when we write the repository.

A snapshot can be out of date, and that's the price of the arrangement. While the bank is thinking about Tomas's payout, our copy of it says `APPROVED`, and it'll go on saying so even if the retry job has closed the payout in the meantime. No immutable object can warn you about that. The service handles it by treating the copy as old news: the second transaction locks the seller, reads the payout again, and changes it only if it's still approved. You'd need that check with mutable entities too. It's easier to remember when your data doesn't pretend to be live.

## What it costs

Copying sounds expensive, and how expensive depends on what you copy. Making a new `Seller` allocates a small object for the seller and another for the new amount, and shares the rest; that's what the last line of the output above was checking. In a service that's about to make a network round trip to Postgres, you won't find it.

Collections deserve a closer look. Adding one element to an immutable list of ten thousand by copying it means copying ten thousand references. Persistent collections avoid most of that. The persistent list in kotlinx.collections.immutable keeps its elements in blocks of 32, arranged in a shallow tree, with the last block kept separately. To add an element it usually makes a new last block and a new small object on top, and points to everything else as it was. (When the last block is full, one addition in 32, it also copies a short path through the tree.) This is called structural sharing. It's only safe because none of the shared blocks will ever change.

```mermaid
flowchart TB
  O[Old list, 100 items] --> R[Shared tree]
  N[New list, 101 items] --> R
  O --> T1[Old tail: 4]
  N --> T2[New tail: 5]
  R --> B1[Items 1-32]
  R --> B2[Items 33-64]
  R --> B3[Items 65-96]
```
Figure 1. Adding one item: the two lists share 96 of their items and differ in the last block

I measured four ways of building a list one element at a time, using JMH on my laptop, an Apple M2 Pro with JDK 25. These are three of them, from `ListBenchmark.kt` in `labs-kotlin`; the fourth is an ordinary `ArrayList`.

```kotlin
fun copyEveryTime(): List<Long> {
    var list = emptyList<Long>()
    for (cents in source) list = list + cents
    return list
}

fun addToPersistentList(): List<Long> {
    var list = persistentListOf<Long>()
    for (cents in source) list = list.adding(cents)
    return list
}

fun addToPersistentBuilder(): List<Long> {
    val builder = persistentListOf<Long>().builder()
    for (cents in source) builder.add(cents)
    return builder.build()
}
```

The numbers are microseconds for the whole list.

| Building a list | 100 items | 10,000 items |
|---|---|---|
| `ArrayList` | 0.6 | 29.7 |
| Persistent, through a builder | 0.3 | 43.3 |
| Persistent, one by one | 0.9 | 102.4 |
| Full copy every time | 2.5 | 16,582 |

This is a microbenchmark, so take the direction from it and leave the decimals. The bottom right corner is the one everybody warns you about: copying the whole list on each of ten thousand additions takes more than sixteen milliseconds and allocates 400 megabytes along the way. The persistent list does the same job in a tenth of a millisecond, and its builder, which mutates in private and freezes the result, does better still.

Then look at the left column. At a hundred elements the naive approach, copying everything every time, costs two and a half microseconds in total. Most lists in a request handler are shorter than that. A page of payouts, the lines of an order, the errors in a form: copy them and think about something else.

Reading has a price as well. Adding up ten thousand elements took 5 microseconds from an `ArrayList` and 24 from the persistent one, whose iterator has to walk that tree of small arrays. If a list is built once and read all day, a plain unmodifiable one is the better choice.

So here's where I'd stop. Use records, and `List.copyOf` at the point where a collection enters an object. Reach for a persistent collection when you have a large one that lives for a long time and is modified in small steps while others read the older versions, an in-memory index, say, and measure when you do. Fairground's Java and Kotlin services get by without one.

## Something you rely on already

I'd like to report that immutable data has been shown to reduce defects. I looked, and I found no study that demonstrates it directly. There is [a 2022 preprint](https://arxiv.org/abs/2206.08849) on 91 JavaScript repositories that treats code surviving bug-fix commits as a sign of health, and it reports a favorable effect for several functional constructs. Immutability was the exception. The proxy is a weak one, so I wouldn't lean on the result in either direction. The case for immutability is the one this chapter has made by example: there are fewer places to search when a value is wrong, and a function's arguments hold still while it works.

It isn't an exotic taste, either. You trust immutable data with everything important. Your deployment is an image with a digest, and you'd never edit one in place. Your write-ahead log is appended to. Your Git history is a chain of snapshots, and you get nervous when someone rewrites it. Pat Helland, then at Salesforce, [made this argument](https://www.cidrdb.org/cidr2015/Papers/CIDR15_Paper16.pdf) about storage and distributed systems in 2015: "We need immutability to coordinate at a distance and we can afford immutability, as storage gets cheaper." He also had the shorter version, from an older profession than ours. "Accountants don't use erasers or they go to jail."

The payouts table is close to that ledger. Ines's three December payouts are facts, and no later event will make them not have happened. What moves is the balance, one number in one row, and the status of a payout that's still under way, and we keep a transaction around them for that reason. Everything else in the program can be a value that was true when we read it and stays exactly as we read it, and the only memory that changes on our behalf is the database's.


# Chapter 4. Behavior You Can Hand Over

A lambda is often introduced as a short way to write an anonymous class. That's true, in the way that a letter is a short way to visit someone. It describes how the thing is made and misses what it's for. A lambda is a decision you can hand to somebody else: here's how to compute the fee, here's which payouts count, you do the rest and ask me when you need to know.

You've been handing over decisions for years. Fairground's Spring service does it with an interface and a class, in `app-oop/src/main/java/fairground/oop/`.

```java
public interface FeePolicy {
  long feeFor(long amountCents);
}
```

```java
/** One percent, rounded half up to the cent, … */
@Component
public class StandardFeePolicy implements FeePolicy {
  @Override
  public long feeFor(long amountCents) {
    return Math.clamp((amountCents + 50) / 100, 50L, 2_000L);
  }
}
```

It's the Strategy pattern, and there's nothing wrong with it. `PayoutService` receives a `FeePolicy` in its constructor and doesn't care which one. But count what's here. There's one decision, a formula, and around it a class, a file, a name, and an annotation. When the second policy arrives there will be another set. `FeePolicy` has a single abstract method, so Java will accept any function of the right shape in its place, and we can deal in the formulas directly.

## Functions that make functions

Say the established sellers negotiate a different rate, and marketing wants small payouts to be free in December. (Neither rule exists in Fairground. They're here for one section.) We could write `EstablishedFeePolicy` and `DecemberFeePolicy`. Or we could write down what fee policies have in common.

```java
static FeePolicy percent(long basisPoints, long least, long most) {
  return amountCents -> Math.clamp(
      (amountCents * basisPoints + 5_000) / 10_000, least, most);
}
```

`percent` takes three numbers and gives back a function. The standard policy is `percent(100, 50, 2_000)`, since a hundred basis points is one percent, and it agrees with `StandardFeePolicy` on every amount I tried, from zero up to $4,000.00. The negotiated one is the same call with other numbers. The three numbers travel inside the function that comes back, so whoever calls `feeFor` later doesn't have to know them.

If that seems exotic, compare it with a class that takes `basisPoints`, `least`, and `most` in its constructor and has one method that uses them. It's the same thing. Some arguments are supplied early, when the application is wired up, and the rest come later, with each call. Functional programmers call this partial application. Spring programmers call it constructor injection and do it all day.

The December promotion isn't a new formula. It changes an existing one, so it can take that one as an argument.

```java
static FeePolicy waivedBelow(long cents, FeePolicy policy) {
  return amount -> amount < cents ? 0 : policy.feeFor(amount);
}

// …
FeePolicy standard = percent(100, 50, 2_000);
FeePolicy december = waivedBelow(10_000, standard);
```

`december` charges nothing on $50.00 and the usual $4.80 on $480.00. You'd have called this a decorator. The part I like is that `waivedBelow` works with any policy, including ones nobody has written yet, and that both functions are pure if the policy they're given is. You can test `waivedBelow` with a policy that always answers 7.

Marketing's next question will be what the promotion costs. Since a policy is a value, you can hand two of them to the same function and compare.

```java
static long total(List<Long> amounts, FeePolicy fees) {
  long total = 0;
  for (long amount : amounts) total += fees.feeFor(amount);
  return total;
}
```

For payouts of $50.00, $480.00, and $2,500.00, the standard policy brings in $25.30 and the December one $24.80. The old design could have told us that too, with a little wiring. Here the comparison is two calls in a test or a scratch file, and nobody has to start the application or touch its configuration to get the answer. Switching the policy for real means a short `@Bean` method that returns `waivedBelow(10_000, percent(100, 50, 2_000))`, and taking the `@Component` off `StandardFeePolicy` so that Spring finds only one policy. `PayoutService` doesn't change, because it asked for a `FeePolicy` and it's getting one.

A function that takes a function or returns one is called a higher-order function. Each of these is a few lines long, and they fit together because the pieces all have the same type: whatever takes a `FeePolicy` and returns a `FeePolicy` can be stacked. That's the glue Hughes was talking about in Chapter 1.

None of this makes the class obsolete. A class has a name that shows up in a stack trace, while a lambda shows up there as something like `lambda$percent$0`. A class can hold a few related methods, and has an obvious place for documentation. If the behavior has a proper name in the business, and people will search for it, I'd write the class. If it's one of several small variations, or it exists to be passed to a single call, I'd write the function. The interface stays in both cases. `FeePolicy` says more than `LongUnaryOperator` would, and it costs three lines.

## The loop, with a hole in it

The place you hand over decisions most often is the Stream API. Here's a job every payout service has: for each seller, add up what counts against the limit this month. Rejected and failed payouts don't count, and neither does anything requested in another month. These are the first two of three versions in `labs-java/src/main/java/fairground/labs/ch04/SellerTotals.java`.

```java
static Map<String, Money> withALoop(
    List<Entry> entries, YearMonth month) {
  var totals = new TreeMap<String, Money>();
  for (Entry entry : entries) {
    if (entry.status() == Status.REJECTED
        || entry.status() == Status.FAILED)
      continue;
    var requested = entry.requestedAt().atOffset(ZoneOffset.UTC);
    if (!YearMonth.from(requested).equals(month))
      continue;
    totals.merge(entry.sellerId(), entry.amount(), Money::plus);
  }
  return totals;
}
```

```java
static Map<String, Money> withAStream(
    List<Entry> entries, YearMonth month) {
  return entries.stream()
      .filter(entry -> entry.status() != Status.REJECTED
          && entry.status() != Status.FAILED)
      .filter(entry -> YearMonth.from(
          entry.requestedAt().atOffset(ZoneOffset.UTC)).equals(month))
      .collect(groupingBy(Entry::sellerId, TreeMap::new,
          reducing(ZERO, Entry::amount, Money::plus)));
}
```

Both are pure from the outside; the `TreeMap` in the loop never escapes until it's finished. What differs is who's in charge. In the loop you run the iteration and the decisions are mixed into it. In the stream the library runs the iteration, and you supply the parts that vary: which entries to keep, what to group by, what to add up. `filter` takes a decision, `map` takes a conversion, and `reduce` takes a way to combine two things into one, along with a starting value for when there's nothing to combine.

Is the stream version easier to read? I don't think it is, at least not like this. The two conditions are as cluttered as they were in the loop, and the `collect` call takes a moment even if you've used it before. The third version keeps the stream and does something about the clutter.

```java
static Map<String, Money> withNames(
    List<Entry> entries, YearMonth month) {
  return entries.stream()
      .filter(entry -> countsTowardLimit(entry, month))
      .collect(groupingBy(
          Entry::sellerId, TreeMap::new, totalAmount()));
}

static boolean countsTowardLimit(Entry entry, YearMonth month) {
  var requested = YearMonth.from(
      entry.requestedAt().atOffset(ZoneOffset.UTC));
  return requested.equals(month) && switch (entry.status()) {
    case IN_REVIEW, APPROVED, PAID -> true;
    case REJECTED, FAILED -> false;
  };
}
```

All three give the same totals for the same seven entries.

```text
loop    {S-1001=4700.00, S-1002=2980.00}
stream  {S-1001=4700.00, S-1002=2980.00}
named   {S-1001=4700.00, S-1002=2980.00}
```

What improved the third version is the name. `countsTowardLimit` is a rule of the business with a signature of its own, you can test it without a list, and you could put it in the loop with the same benefit. I'd go so far as to say that the choice between loop and stream mattered less here than the choice to give the rule a name.

## Nothing happens until you ask

A stream isn't a collection, and the difference shows up as soon as you try to watch it work. `LazyStream`, in the same package, has a `large` and a `fee` that each print a line when they're called. The pipeline keeps amounts of $400.00 or more and computes their fees.

```java
System.out.println("no terminal operation");
var fees = amounts.stream()
    .filter(LazyStream::large).map(LazyStream::fee);
System.out.println("  (nothing yet)");

System.out.println("toList()");
System.out.println("  " + fees.toList());
```

```text
no terminal operation
  (nothing yet)
toList()
  large? 100.00
  large? 480.00
  fee of 480.00
  large? 2500.00
  fee of 2500.00
  [4.80, 20.00]
```

Two things to notice. Building the pipeline ran nothing: `filter` and `map` recorded what to do, and `toList` did it. And when it ran, it didn't filter the whole list and then map the whole list. Each amount went all the way through before the next one started. So if you end with `findFirst` in place of `toList`, the $2,500.00 is never looked at.

```text
findFirst() on a new stream
  large? 100.00
  large? 480.00
  fee of 480.00
  4.80
```

The heading says "a new stream" because the old one was used up. Calling `toList` a second time throws an `IllegalStateException`: "stream has already been operated upon or closed." A stream is a description of some work that can be carried out once. Remember the distinction between describing work and carrying it out. In Chapter 14 we'll build a type around it, one whose descriptions can be run as often as you like.

Laziness is also why side effects inside a pipeline are a bad idea. You've handed a function to someone who decides when to call it, in what order, and whether to call it at all. Suppose you wanted to log each fee and count them, and you wrote this.

```java
var count = amounts.stream().map(LazyStream::fee).count();
```

On JDK 25 it returns 3 and prints nothing. The library can see that a `map` doesn't change how many elements there are, so it takes the count from the list and never runs the pipeline. That's documented behavior for `count`. Put a `filter` in front and the lines come back. With a pure function you'd never have known the difference, and that's the point of the swap test from Chapter 2: the library skips the call whether or not anybody would miss it, and with a pure function nobody does. If the reason for the traversal is the side effect, use a `for` loop. It does what it says, when it says it.

The same goes for a lambda that adds to a list declared outside the pipeline, which is a habit that `forEach` encourages. It works until someone makes the stream parallel, and then several threads are calling `add` on an `ArrayList` that was never meant for it. `toList` and `collect` exist so that you don't have to share anything. The library makes the containers, fills them, and merges them if it has to, and hands you the finished one.

### In Kotlin

This one catches people who move between the two languages. The same chain on a Kotlin `List` isn't lazy.

```kotlin
println("  " + amounts.filter(::large).map(::fee).first())
```

```text
  large? 100.00
  large? 480.00
  large? 2500.00
  fee of 480.00
  fee of 2500.00
  4.80
```

`filter` builds a complete list, `map` builds another, and `first` takes one element and leaves the rest. For lists the size of a request that's harmless, and there's less to be surprised by. When you want Java's behavior, `asSequence()` gives it to you, and unlike a stream, the sequence made from a list can be run again.

## Loops, recursion, and the end of the stack

If you've read any functional code from outside the JVM, you'll have seen loops replaced by recursion. The sum of a list is its first element plus the sum of the rest. In Java that looks like this.

```java
static long sum(List<Long> cents, int from) {
  if (from == cents.size()) return 0;
  return cents.get(from) + sum(cents, from + 1);
}

/** The recursive call comes last. The JVM keeps the frame anyway. */
static long sumInTailPosition(
    List<Long> cents, int from, long soFar) {
  if (from == cents.size()) return soFar;
  return sumInTailPosition(cents, from + 1, soFar + cents.get(from));
}
```

The second version is written so that nothing is left to do after the recursive call. Many compilers for functional languages turn such a call into a jump, and the recursion runs in constant space. I tried both on a thousand amounts of a dollar each and then on a million, next to `reduce`.

```text
sum                    1,000 amounts  100000
sumInTailPosition      1,000 amounts  100000
reduce                 1,000 amounts  100000
sum                1,000,000 amounts  StackOverflowError
sumInTailPosition  1,000,000 amounts  StackOverflowError
reduce             1,000,000 amounts  100000000
```

The JVM doesn't eliminate tail calls, and `javac` doesn't do it for you. Each call keeps its stack frame, whatever position it's in, and somewhere on the way to a million you run out. Kotlin has a keyword, `tailrec`, that asks its compiler to rewrite such a function into a loop.

```kotlin
tailrec fun sum(
    cents: List<Long>, from: Int = 0, soFar: Long = 0,
): Long =
    if (from == cents.size) soFar
    else sum(cents, from + 1, soFar + cents[from])
```

That one adds up the million without trouble. The keyword covers a function that calls itself in last position. It doesn't help with two functions that call each other, or with a chain of lambdas.

So in Java, recurse over things that are shallow by nature, like a category tree or a nested JSON document, and use a loop or `reduce` for things that are long. I'd leave it at that if it weren't for one consequence. When you start building programs by handing functions to functions, you can create a deep chain of calls without writing any recursion at all. In Chapter 14 our own effect type will fall over for this reason, and we'll have to do something about it.

## When the loop reads better

There's a fair amount of research on whether lambdas and streams are easier to read, and it doesn't all point the same way.

In [an experiment by Mehlhorn and Hanenberg (2022)](https://doi.org/10.1145/3510003.3519016), twenty people worked out the results of collection operations written as loops or as streams. With streams they were significantly faster and made fewer errors. That's encouraging, though the sample is small. [Hnatkowska and Krych (2023)](https://doi.org/10.2478/fcds-2023-0002) had ninety-nine participants and a more uncomfortable finding. People *felt* that the functional code was the easiest to understand, but their answers bore this out in only one case. In the two examples rated easiest of all, the stream versions had the worst share of correct answers. The authors recommend streams for the filter-map-reduce sort of job, and write that they "should not be used in more complex tasks." [Lucas and colleagues (2019)](https://doi.org/10.1145/3350768.3350791) compared 66 pairs of code before and after lambdas were introduced; the readability metrics showed no improvement, though practitioners said they saw one, and the authors give replacing anonymous inner classes as an example of a change that helps.

I've read these from their abstracts, and they're modest studies, so I'd hold on to one idea from them. Looking readable and being read correctly are different things. A pipeline with a tidy shape gives you a feeling of understanding, and in review that feeling is what gets approved. If you want to know whether a colleague can read your stream, ask what it returns for an empty list.

Speed is seldom the reason to choose in a request handler, but since it comes up: Schiavio and Binder, who built [a benchmark suite](https://doi.org/10.1145/3744916.3773165) by turning the TPC-H database queries into Java, note, citing earlier work, that "the Stream API is often slower than equivalent imperative code." Their own measurements are of analytical queries over a gigabyte in memory. If you're doing that, measure. If you're summing Ines's payouts, the query that fetched them took longer than anything you do with them afterward.

Put together, this is the rule of thumb I use. One or two steps of `filter`, `map`, and a total: a stream, and it'll be clearer than the loop. When a step's lambda needs a second line, or the chain grows past three steps, pull something out and give it a name. When there are several branches, or two results come out of one pass, or you need to stop early for more than one reason, write the loop. Keep it inside a function that's pure from the outside, and nobody calling it needs to care.

## A shape to remember

One of these functions deserves another look before we go on, because it'll be with us for the rest of the book. `map` takes a thing with values in it and a function from one value to another, and gives you the same kind of thing with the new values in it. `Stream` has it. `Optional` has it, where there's at most one value. In both cases you say what to do with a value, and the container takes care of whether there are any. You don't write the `if`, and you can't forget it.

It works as long as the function you hand over returns a plain value. Now look at an ordinary bit of work. Find a seller by id; there may be no such seller. Then find that seller's latest payout; there may not be one of those, either. Both lookups return an `Optional`, and the second needs the result of the first, so we hand it to `map`.

```java
Optional<Optional<Payout>> latest =
    findSeller("S-1001").map(seller -> latestPayout(seller));
```

That's an `Optional` inside an `Optional`, two envelopes around a single question. The cousin of `map` that gets rid of the extra one turns up in Chapters 6 and 7. It'll be easier to see once we've looked at what kind of thing an `Optional` is: a value that must be exactly one of a short list of alternatives. Payouts have such a list too, and Fairground has been getting it wrong.


# Chapter 5. One of These, and Nothing Else

What does it mean when a payout's status is `PAID` and its bank reference is null?

Maybe the bank answered and we dropped the answer. Maybe somebody closed the payout by hand after a phone call. Maybe a migration script from three years ago didn't know the column existed. You can't tell from the row, and neither can the support engineer reading it on a Friday afternoon with Tomas Okafor on the line asking where his $475.20 went.

The type allowed the row, so sooner or later we have to have an opinion about it. This chapter is about types that don't allow it.

## Eleven fields and a hope

Here is a payout modeled the way most of us learned to, one class with a status and a handful of fields that apply only sometimes. The file is `labs-java/src/main/java/fairground/labs/ch05/PayoutRow.java`.

```java
/** One type for all five states.
    Null means "not in this state", we hope. */
public record PayoutRow(
    UUID id, String sellerId, Status status,
    Long amountCents, Long feeCents, String memo, Instant requestedAt,
    Instant approvedAt, Instant closedAt,
    String bankReference, String reason) {
  public enum Status { IN_REVIEW, APPROVED, REJECTED, PAID, FAILED }
}
```

The first seven fields belong to every payout. The last four depend on the status, and the class has no way to say how. The rules exist, but they live in the heads of the people who wrote the code:

| Status | Must be set | Must be null |
|---|---|---|
| `IN_REVIEW` | none | all four |
| `APPROVED` | approvedAt | the other three |
| `REJECTED` | reason, closedAt | approvedAt, bankReference |
| `PAID` | approvedAt, bankReference, closedAt | reason |
| `FAILED` | approvedAt, reason, closedAt | bankReference |

Four fields that may or may not be null give sixteen combinations. Five statuses times sixteen is eighty shapes a `PayoutRow` can take, and the table permits five of them. The other seventy-five compile. `Contradictions.java`, in the same folder, makes three of them:

```java
show("paid, but the bank has no record",
    row(Status.PAID, NOW, NOW, null, null));
show("still in review, and already closed",
    row(Status.IN_REVIEW, null, NOW, null, null));
show("rejected without a reason, and sent",
    row(Status.REJECTED, null, NOW, "BNK-000001", null));
```

Java builds and prints all three without complaint:

```text
paid, but the bank has no record
  PAID, closedAt=2026-12-15T10:00:00Z,
    bankReference=null, reason=null
still in review, and already closed
  IN_REVIEW, closedAt=2026-12-15T10:00:00Z,
    bankReference=null, reason=null
rejected without a reason, and sent
  REJECTED, closedAt=2026-12-15T10:00:00Z,
    bankReference=BNK-000001, reason=null
```

The last one is the row you least want to meet: a payout we turned down, with a reference proving the money went out.

One objection comes up right away. Nobody at Fairground builds payouts by passing eleven arguments. The JPA entity in `app-oop` has private fields, no setters, and methods such as `markPaid(bankReference, now)` that check the current status and then change several fields together. That is encapsulation doing its job, and it does stop most of the seventy-five. What it can't do is help the reader. `getBankReference()` returns a `String` for all five states, and for four of them the string is null. Every caller has to know that, and the method signature is no help. Whoever creates a payout must remember which fields go together, and whoever reads one must remember which fields to trust. A better type would carry that table for us.

## All of these, one of those

We already use one half of the answer. A record says *all of these together*: a `PayoutDetails` has an id and a seller and an amount and a fee and a memo and a time, always, every one of them. The other half says *exactly one of these*, and in Java it's a sealed interface.

This is `Payout` from the core, `core-java/src/main/java/fairground/core/Payout.java`:

```java
public sealed interface Payout {
  PayoutDetails details();

  /** What a decision can produce. */
  sealed interface Opened extends Payout {}
  /** What a bank's answer can produce. */
  sealed interface Settled extends Payout {}

  record InReview(PayoutDetails details) implements Opened {}
  record Approved(PayoutDetails details, Instant approvedAt)
      implements Opened {}
  record Rejected(PayoutDetails details, String reason,
                  Instant closedAt)
      implements Payout {}
  record Paid(PayoutDetails details, Instant approvedAt,
              String bankReference, Instant closedAt)
      implements Settled {}
  record Failed(PayoutDetails details, Instant approvedAt,
                String code, Instant closedAt)
      implements Settled {}
}
```

Read it next to the table. Each row of the table has turned into a record, and the "must be set" column has turned into that record's components. The "must be null" column is gone, because there is nowhere to put those values. An `InReview` has no `closedAt` to be wrong about. The seven fields that every payout shares moved into `PayoutDetails`, minus the status, which is now the type itself.

The word `sealed` makes this a closed set. When the permitted types sit in the same file, as they do here, the compiler collects them for you; otherwise you list them in a `permits` clause. Either way nobody can add a sixth kind of `Payout` from outside, and the compiler knows the full list.

```mermaid
flowchart TB
  P["Payout"] --> O["Opened"]
  P --> R["Rejected"]
  P --> S["Settled"]
  O --> IR["InReview"]
  O --> AP["Approved"]
  S --> PD["Paid"]
  S --> FL["Failed"]
```

Figure 1. The five states of a payout, with two groups in between

The two sealed interfaces in the middle earn their place by letting a method be exact about what it returns. A decision about a new request can produce something waiting for a person or something ready for the bank, so it returns `Payout.Opened`. The bank's answer can only settle a payout, so that function returns `Payout.Settled`. Nobody who calls them has to handle a state that can't occur there.

Try to build two of the contradictory rows with the new type and you get an ordinary compile error. Here is a paid payout without a reference:

```text
PaidWithoutReference.java:7: error: constructor Paid in record Paid
    cannot be applied to given types;
    return new Payout.Paid(details, now, now);
           ^
  required: PayoutDetails,Instant,String,Instant
  found:    PayoutDetails,Instant,Instant
  reason: actual and formal argument lists differ in length
```

An in-review payout with a closing time fails the same way:

```text
ReviewAlreadyClosed.java:7: error: constructor InReview in record
    InReview cannot be applied to given types;
    return new Payout.InReview(details, now);
           ^
  required: PayoutDetails
  found:    PayoutDetails,Instant
  reason: actual and formal argument lists differ in length
```

You'll run into names for these two shapes. A record is a *product type*, because the number of possible values multiplies with each component you add. A sealed hierarchy is a *sum type*, because the number of possible values adds up over the alternatives. Together they're called *algebraic data types*, or ADTs. I'll mostly say "record" and "sealed," which are the words on your screen, but keep the arithmetic in mind. A status plus four nullable fields multiplied its way to eighty shapes. Five records added up to five.

## Reading one back

Suppose the seller's dashboard needs a line of text for each payout. (I wrote this one for illustration; it isn't in the companion code.)

```java
static String describe(Payout payout) {
  return switch (payout) {
    case Payout.InReview _ -> "waiting for a reviewer";
    case Payout.Approved _ -> "on its way to your bank";
    case Payout.Paid(var details, _, var reference, _) ->
        "$" + details.net() + " sent, reference " + reference;
    case Payout.Rejected(_, var reason, _) -> "declined: " + reason;
    case Payout.Failed(PayoutDetails(_, _, var amount, _, _, _),
                       _, _, _) ->
        "your bank refused it; $" + amount
            + " is back in your balance";
  };
}
```

Three things are happening in those cases. `Payout.InReview _` is a type pattern: it matches any `InReview`, and the underscore says we don't need the value. `Payout.Paid(var details, _, var reference, _)` is a record pattern. It matches a `Paid` and pulls its components out by position, naming the two we want. The `Failed` case nests one record pattern inside another to reach the amount in a single step. Record patterns and pattern switches are final since JDK 21, and the underscore [since JDK 22](https://openjdk.org/jeps/456).

What I like most here is what's missing. `reference` exists only in the `Paid` branch. You can't read the bank reference of a failed payout, since the name isn't in scope and the `Failed` record has no such component. The check and the access are now the same act.

Nesting deserves some restraint. The `Failed` case shows that it works, and in a review I'd ask for `var details` and `details.amount()` instead. Six positions with five underscores is a puzzle, and one level of unpacking is usually where it stays readable.

**In Kotlin**, the same shape is a `sealed interface` with data classes, and `when` does the job of `switch`. This is `settle` from the Kotlin core:

```kotlin
when (outcome) {
    is BankOutcome.Accepted -> Payout.Paid(
        payout.details, payout.approvedAt, outcome.reference, now)
    is BankOutcome.Declined -> Payout.Failed(
        payout.details, payout.approvedAt, outcome.code, now)
}
```

After `is BankOutcome.Accepted ->` the compiler treats `outcome` as an `Accepted`, so its `reference` is there without any unpacking. Leave out a case and you get an error that names the missing one.

## The day somebody adds a state

Six months from now, banks start sending money back. A transfer goes through, and four days later it bounces because the seller's account was closed in the meantime. The payout isn't `Failed`, since the money left us and came back, and you decide it needs a state of its own. You add one line:

```java
record Returned(PayoutDetails details, Instant returnedAt)
    implements Payout {}
```

Where else does the code have to change? If the rules were `if` statements comparing a status, you'd search for usages and hope. With the sealed type you compile. The monthly limit counts every payout that hasn't been rejected or failed, and that rule is written as a `switch` in `MonthlyLimit.java`:

```java
static boolean countsTowardLimit(Payout payout) {
  return switch (payout) {
    case Payout.InReview _, Payout.Approved _, Payout.Paid _ -> true;
    case Payout.Rejected _, Payout.Failed _ -> false;
  };
}
```

The compiler stops right there:

```text
MonthlyLimit.java:7: error: the switch expression does not cover
    all possible input values
    return switch (payout) {
           ^
```

It can't know the answer. Whether returned money should count against Tomas's limit is a question for the person who owns the rule. What the compiler can do is find the place where the question must be asked and hold the build until somebody answers.

It's easy to throw that away. This version in `MonthlyLimitWithDefault.java` is shorter, and on the day it was written it was just as correct:

```java
static boolean countsTowardLimit(Payout payout) {
  return switch (payout) {
    case Payout.Rejected _, Payout.Failed _ -> false;
    default -> true;
  };
}
```

With `Returned` added, it compiles without a murmur. When I ran it, this came out:

```text
a returned payout counts toward the limit: true
```

Perhaps that's right. Nobody decided it, though. A seller on the $5,000.00 tier whose $4,000.00 bounced would find most of a month's limit used up by money that came back, and we'd learn about it from the seller.

So the habit I'd suggest is to leave `default` out when switching over a sealed type of your own, even when that means listing three cases that share an answer. Brian Goetz, who told us in Chapter 3 that records are shallowly immutable, [makes the same observation](https://www.infoq.com/articles/data-oriented-programming-java/): switch over sealed classes "without a default, the compiler will remind you if you've forgotten a case." An enum gives you the same check in a `switch` expression, so the habit pays off today in code you never convert.

The reminder has two limits. The first is that the check happens when the `switch` is compiled. If `Payout` ships in one jar and the `switch` in another, and only the first is rebuilt, nobody complains at build time. I tried it, and the stale `switch` threw a `MatchException` when it met the new state.

The other limit is the edge of the program. The database column holds a string, and strings aren't sealed. Somewhere there has to be a mapping from `"PAID"` to `Payout.Paid`, and that mapping needs an answer for `"PIAD"`. There a catch-all branch is correct, and it should throw, because a status we've never heard of means the data and the code disagree. Chapter 11 writes that mapping, once. A row that lacks something its status requires is turned away at the door, and everything inside deals with five shapes. (A stray extra value, such as a closing time on a payout in review, has nowhere to go in the new type and is silently dropped. A check constraint on the table is the place to stop those.)

## Nothing is also one of these

A value that might be missing is the same problem in miniature: this seller or no seller, and nothing else. Java's name for that is `Optional<Seller>`. The return type of `Optional<Seller> findSeller(SellerId id)` tells the caller about both cases, while `Seller findSeller(SellerId id)` leaves the second one for the caller to discover.

The JDK documentation is specific about where it belongs. `Optional` is ["primarily intended for use as a method return type"](https://docs.oracle.com/en/java/javase/25/docs/api/java.base/java/util/Optional.html) where there's a clear need to represent "no result." I'd follow that and keep it out of fields. An `Optional<String> bankReference` in `PayoutRow` would document that the reference can be absent, which we knew, and it would still not say *when*. Eighty shapes stay eighty shapes. Whenever I catch myself reaching for an optional field, I try to finish the sentence "it's absent when the payout is…." If I can finish it, I have found two types pretending to be one.

Java developers have an objection ready at this point, and they're right to raise it. As one commenter, kaashif, [put it on Hacker News](https://news.ycombinator.com/item?id=37538922) in 2023: "I don't know if sum types alone are enough to get me to like Java, pervasive nullability is still around …" The contradiction we opened with is still possible, spelled a little differently:

```java
new Payout.Paid(details, now, null, now)
```

That compiles. The type says a paid payout has a `String` reference, and in Java every reference type quietly includes null. You could add `Objects.requireNonNull` to the record's constructor, and for a value that proves money moved I probably would; Chapter 8 has more to say about constructors that check. Still, look at how the mistake has changed. Null was the normal value of `bankReference` for most `PayoutRow`s. In a `Payout.Paid` it sits in a position that is never legitimately null, so a reviewer can object to it without knowing the business rules, and so can a static analyzer.

**In Kotlin**, the hole is closed for code that is Kotlin on both sides. `String` and `String?` are different types, and handing null to the first is refused with `null cannot be a value of a non-null type 'String'`. Kotlin code therefore uses `Seller?` where Java would use `Optional<Seller>`, with the same meaning and no wrapper object.

## When you'd rather have a method

You already know another way to handle five kinds of payout without a `switch`. Put `countsTowardLimit()` on the interface and let each class implement it. Add a sixth class and the compiler insists that it implement the method, so nothing is forgotten there either. That's polymorphism, and it has a good case.

The two designs are good at different changes. With methods on the interface, a new *kind* is one new class, and none of the existing code is touched. A new *operation* means opening every class to add a method. With a sealed type and a `switch`, a new operation is one new function in one file, and a new kind means visiting every `switch`. Programming language people call this the expression problem. You can make one of the two changes cheap, and you choose by guessing which one is coming.

For payouts the guess is easy. The states have been these five since the service was designed, and a sixth would be a project with meetings. New questions about payouts turn up every sprint: does it count toward the limit, what HTTP status does it get, what does the dashboard say, how is it written to a row. If each answer were a method, `Payout` would end up importing the web layer's status codes and the dashboard's wording.

Fees go the other way. The `FeePolicy` interface from Chapter 4 has one operation, `feeFor`. What varies is the kind of policy: a standard one today, a holiday promotion next month, a negotiated rate for a big seller after that. Sealing `FeePolicy` would be a mistake. Every new promotion would mean editing the interface and every `switch` over it, when what you want is to write one class and register it.

The case for an open type is even stronger when you don't know who will implement it. JDBC drivers, servlet filters, and payment-provider plug-ins all depend on strangers being able to add a kind that you've never heard of. A sealed interface says that this list is complete and mine. Say it only when it's true. If you publish a library and add a case to a type your users switch over, you break their build. The reminder we wanted inside our own code becomes a breaking change across a team boundary.

So the question I'd ask of a type is about its future. Will the next change add another thing of this kind, or another thing to do with the kinds we have? A payout's states are a closed list that everyone wants to ask questions about, so we seal it. A fee policy is one question with an open list of answers, and there the interface you've been writing for years is still the right tool.

### Key Points

- A record holds all of its components, and a sealed interface is exactly one of its cases. Modeling states as cases removes the combinations of status and null that were never meant to exist.
- Give each case only the fields that are real in that state, and move what every state shares into one record.
- A `switch` over a sealed type without `default` turns a new state into a list of compile errors. Adding `default` turns the list off.
- Return `Optional` (or a nullable type in Kotlin) for a lookup that may find nothing. An optional field usually means two types are sharing one class.
- Seal a type when its list of cases is stable and the questions about it keep growing. Keep an ordinary interface when others will add new kinds.


# Chapter 6. Failure as a Return Value

If you have ever heard errors compared to a railway, with a green track for success and a red one for failure, you've heard Scott Wlaschin. His talk and [page on "railway oriented programming"](https://fsharpforfunandprofit.com/rop/) taught a great many people to return failures instead of throwing them. Open that page today and, before you get to the videos and slides, you meet a notice from the author: "WARNING: This is a useful approach to error handling, but please don't take it to extremes!" It links to a second article, from December 2019, in which he lists [eight reasons not to do it](https://fsharpforfunandprofit.com/posts/against-railway-oriented-programming/).

I find that more persuasive than any amount of enthusiasm. The idea is good enough that people hurt themselves with it. So we'll build the thing, use it on the payout rules, push it too far on purpose, and come back with a rule for where to stop.

## Six ways out, none on the label

Here again is the method that opens a payout in `app-oop`, cut down to the lines that can end it early:

```java
@Transactional
public PayoutReceipt open(PayoutCommand command) {
  // …
  Seller seller = sellers.findByIdForUpdate(sellerId)
      .orElseThrow(() -> new SellerNotFoundException(sellerId));
  // …
    if (!earlier.get().matches(command))
      throw new PayoutIdReusedException(command.payoutId());
  // …
  if (!seller.isActive())
    throw new SellerSuspendedException(sellerId);
  if (amount < MINIMUM_CENTS)
    throw new BelowMinimumException(MINIMUM_CENTS, amount);
  seller.reserve(amount);
  // …
  if (used + amount > limit)
    throw new MonthlyLimitExceededException(limit, used, amount);
  // …
}
```

Count the ways a request can be refused. Five are visible as a `new …Exception`. The sixth, `InsufficientBalanceException`, is thrown inside `seller.reserve`, and you'd learn about it by opening another file, or in production. The signature mentions none of them. It says that a command goes in and a receipt comes out, which is false for Ines Moreau, whose $480.00 request goes over her monthly limit every time she tries it this December.

These aren't malfunctions. A seller asking for more than she may withdraw is an ordinary Tuesday, the business wrote a rule for it, and the HTTP layer has a specific response for each case. That response lives in `PayoutExceptionHandler`, one method per exception, linked to `open` by nothing the compiler can see. Add a seventh exception and forget the handler, and the seller gets a 500.

Java did have an answer to this. A checked exception is part of the signature, and the compiler makes the caller deal with it. On paper that's what we want. Two things went wrong.

The first you've met if you've ever put a method that throws one inside a stream:

```java
static List<Money> all(List<String> raws) {
  return raws.stream().map(raw -> parse(raw)).toList();
}
```

```text
CheckedInMap.java:14: error: unreported exception NotADecimal;
    must be caught or declared to be thrown
```

`map` takes a `Function`, and `Function.apply` declares no exceptions. The failure can't travel through any code that takes its behavior as a plain `Function`, and since Chapter 4 that's a good share of our code. The usual escape is to wrap it:

```java
return raws.stream().map(raw -> {
  try {
    return parse(raw);
  } catch (NotADecimal e) {
    throw new RuntimeException(e);
  }
}).toList();
```

That compiles, and the signature has gone quiet again. A checked exception is a second return channel, and the generic code we rely on carries only the first. This isn't a rare annoyance. When [Mazinanian and colleagues](https://doi.org/10.1145/3133909) checked 656 custom functional interfaces from Java projects by hand, 14.48 percent had a method that needed to throw a checked exception, and of those, 62.91 percent would have matched an interface already in the JDK if it weren't for the `throws` clause. People were rewriting `Function` to get two words into it.

The second problem is what people do when they're made to acknowledge something. In a study of real failures in five distributed systems, which I'll come back to, Yuan and colleagues looked at Java code where checked exceptions had been caught, as required, and found developers ["were often simply sloppy in handling these errors."](https://www.usenix.org/conference/osdi14/technical-sessions/presentation/yuan) Keep that sentence in mind for the rest of the chapter. It applies to any scheme for making errors visible, including the one we're about to build.

## A type with two cases

A function that may refuse returns one of two things: the value we wanted, or the reason there isn't one. After Chapter 5 you know how to write "one of two things." This is the start of `core-java/src/main/java/fairground/core/Result.java`:

```java
/** Either the value we wanted or the reason we could not produce it. */
public sealed interface Result<E, A> {
  record Ok<E, A>(A value) implements Result<E, A> {}
  record Err<E, A>(E error) implements Result<E, A> {}

  static <E, A> Result<E, A> ok(A value) { return new Ok<>(value); }
  static <E, A> Result<E, A> err(E error) { return new Err<>(error); }
```

`E` is the type of the error and `A` the type of the answer, in that order. `E` can be anything. It doesn't have to extend `Throwable`, carry a stack trace, or be thrown by anyone. An `Err` is a plain object you return, so it goes through a `Function`, a `List`, or a unit test like any other value.

Most of the time you hold a `Result` and want to do something with the value *if* there is one. `map` does that, and it leaves an error alone:

```java
  default <B> Result<E, B> map(Function<? super A, ? extends B> f) {
    return switch (this) {
      case Ok<E, A>(A value) -> new Ok<>(f.apply(value));
      case Err<E, A>(E error) -> new Err<>(error);
    };
  }
```

Now suppose the next step can also refuse. We parse a request, which might fail, and then decide on it, which might fail too. With `map` you'd get a result inside a result, `Result<PayoutRefused, Result<PayoutRefused, Payout.Opened>>`, and you'd have to open two envelopes to learn one thing. `flatMap` is `map` for a step that already returns a `Result`. It hands back what the step gives it without wrapping it again:

```java
  default <B> Result<E, B> flatMap(
      Function<? super A, Result<E, B>> f) {
    return switch (this) {
      case Ok<E, A>(A value) -> f.apply(value);
      case Err<E, A>(E error) -> new Err<>(error);
    };
  }
```

The two bodies differ only by the characters `new Ok<>(…)`. With `flatMap` we can chain:

```java
return Payouts.parseRequest(sellerId, raw)
    .flatMap(request -> Payouts.decide(request, seller, used, now));
```

If parsing fails, `decide` never runs, and the caller sees the parsing error. If parsing succeeds, the caller sees whatever `decide` says. The early exit that a thrown exception gave us for free is still here, and it's now an ordinary property of the value being returned.

```mermaid
flowchart TB
  A["first step"] -->|Ok| B["second step"]
  A -->|Err| X["Err: first reason"]
  B -->|Err| X
  B -->|Ok| C["third step"]
  C -->|Err| X
  C -->|Ok| Y["Ok: the value"]
```

Figure 1. Each step runs only if the one before it said Ok

At the end somebody has to look, and `fold` is how: give it a function for each case and it returns whichever result applies. The remaining method, `mapError`, translates an error from one vocabulary to another. The whole file is forty lines, and there is no trick anywhere in it.

## A decision you can read

With that in hand, here are the four rules that depend only on the request, the seller, and this month's total. They're in `Payouts.java`, next to `feeFor`.

```java
public static Result<PayoutRefused, Payout.Opened> decide(
    PayoutRequest request, Seller seller,
    Money usedThisMonth, Instant now) {
  Money amount = request.amount();
  Money limit = seller.tier().monthlyLimit();

  if (seller.status() != SellerStatus.ACTIVE)
    return Result.err(new PayoutRefused.SellerSuspended(seller.id()));
  if (amount.compareTo(MINIMUM) < 0)
    return Result.err(new PayoutRefused.BelowMinimum(MINIMUM, amount));
  if (amount.compareTo(seller.available()) > 0)
    return Result.err(new PayoutRefused.InsufficientBalance(
        seller.available(), amount));
  if (usedThisMonth.plus(amount).compareTo(limit) > 0)
    return Result.err(new PayoutRefused.MonthlyLimitExceeded(
        limit, usedThisMonth, amount));

  var details = new PayoutDetails(request.payoutId(), seller.id(),
      amount, feeFor(amount), request.memo(), now);
  return Result.ok(amount.compareTo(REVIEW_FROM) >= 0
      ? new Payout.InReview(details)
      : new Payout.Approved(details, now));
}
```

The body is nearly what we had. The `if` statements are the same ones, and each `throw new` has become `return Result.err(new …)`. The balance is only compared here, though; reserving the money is left to the caller. What changed most is the first line, which now says everything the method can do: return an opened payout or a `PayoutRefused`. You could write the caller from the signature alone.

`PayoutRefused` is a sealed interface with one record per refusal, each carrying the facts a person would need: `MonthlyLimitExceeded(limit, used, requested)`. Because it's sealed, the caller that turns refusals into responses can `switch` over it without a `default`, and a new refusal breaks the build in the place that needs a new message. That was the link we were missing between `open` and `PayoutExceptionHandler`.

I ran it for the four sample sellers, plus two other amounts for Tomas (`SampleTable.java` in `labs/ch06`):

```text
S-1001   480.00  Err MonthlyLimitExceeded(5000.00, 4700.00, 480.00)
S-1002   480.00  Ok  Approved fee=4.80 net=475.20
S-1003   480.00  Err SellerSuspended(S-1003)
S-1004   480.00  Err InsufficientBalance(60.00, 480.00)
S-1002  2500.00  Ok  InReview fee=20.00 net=2480.00
S-1002     5.00  Err BelowMinimum(10.00, 5.00)
```

A refusal is a value, so a test compares it with `equals` like any other.

The caller's side looks like this, shortened from the program that printed the table:

```java
return result.fold(
    refused -> "Err " + switch (refused) {
      case SellerSuspended(var id) ->
          "SellerSuspended(" + id.value() + ")";
      case BelowMinimum(var minimum, var requested) ->
          "BelowMinimum(%s, %s)".formatted(minimum, requested);
      // … one case for each of the others
    },
    payout -> "Ok  " + payout.getClass().getSimpleName()
        + " fee=" + payout.details().fee()
        + " net=" + payout.details().net());
```

There's one thing an exception had that these records don't: a stack trace. An `Err` can't tell you which line created it. For a refusal I don't miss it. Support doesn't need to know that the limit check is on line 45; they need the limit, the amount used, and the amount requested, and those are right there in the record. If you find yourself wanting a stack trace inside an `Err`, that's a strong hint that the failure was a bug and should have been thrown. Wlaschin makes it the first of his eight reasons.

## Wrapping everything

It's tempting to go on from here. The seller lookup can come up empty, the database can be down, and `Result` handled the refusals so nicely. Why not put all of it in the type?

`WrapEverything.java` does that. Each store call is caught and turned into a `Result`, and then the steps are chained:

```java
Result<Exception, Optional<Seller>> findSeller(SellerId id) {
  try {
    return Result.ok(store.findSeller(id));
  } catch (Exception e) {
    return Result.err(e);
  }
}

// usedThisMonth is wrapped the same way

Result<Exception, Optional<Result<PayoutRefused, Payout.Opened>>> open(
    PayoutRequest request, Instant now) {
  return findSeller(request.sellerId()).flatMap(found -> {
    if (found.isEmpty()) return Result.ok(Optional.empty());
    return usedThisMonth(request.sellerId(), now).map(used ->
        Optional.of(Payouts.decide(request, found.get(), used, now)));
  });
}
```

Read that return type aloud. The question is whether we opened a payout, and the answer comes in three envelopes: maybe an exception, maybe no seller, maybe a refusal. The caller has to open all three:

```java
return switch (open(request, now)) {
  case Err(var e) -> "error " + e.getClass().getSimpleName();
  case Ok(var found) when found.isEmpty() ->
      "refused SellerNotFound";
  case Ok(var found) -> switch (found.get()) {
    case Err(var refused) ->
        "refused " + refused.getClass().getSimpleName();
    case Ok(var payout) ->
        "opened " + payout.getClass().getSimpleName();
  };
};
```

Look at the first line of that `switch`, too. We caught `Exception`, so what the compiler now tells the caller about failure is that something might go wrong. It could have told them that for free.

People arrive here with good intentions. A Java developer who goes by bowbahdoe [described on Reddit in 2022](https://www.reddit.com/r/java/comments/ya6kck/favorite_hidden_gem_library/itark09/) where they'd ended up by insisting that pure functions never throw and that null is never okay: "What this led to was a lot of `Try<Option<T>>` - look something up, maybe it wasn't there. So code gets tortured in a few ways." The same person says they like Vavr in general. The library was fine, and the rule "wrap everything" was the trouble.

Now the other version, `WrapRefusals.java`:

```java
Result<PayoutRefused, Payout.Opened> open(
    PayoutRequest request, Instant now) {
  var seller = store.findSeller(request.sellerId());
  if (seller.isEmpty())
    return Result.err(
        new PayoutRefused.SellerNotFound(request.sellerId()));
  var used = store.usedThisMonth(request.sellerId(), now);
  return Payouts.decide(request, seller.get(), used, now);
}
```

A missing seller becomes one more refusal, because to the caller that's what it is. A dead database is left alone. The store throws, nobody in this method pretends to have a plan, and the exception travels up to the one handler every web framework gives you. I ran both against the same four situations:

```text
                WrapEverything                 WrapRefusals
S-1002          opened Approved                opened Approved
S-1001          refused MonthlyLimitExceeded   refused Monthly…
no such seller  refused SellerNotFound         refused SellerNotFound
database down   error DatabaseDown             error DatabaseDown
```

The two columns are identical (I've cut one name to fit the page). One class has 34 lines of code and the other 15, and the shorter one is also the one I could explain to a new colleague.

## Where to draw the line

What told us to put `SellerNotFound` in the type and leave `DatabaseDown` out? Wlaschin sorts failures into three groups, and his groups fit our service well.

*Domain errors* are expected as part of the business. Refusals are these. Someone in the company can tell you what should happen, and it's different for each.

*Panics* leave the system in an unknown state, or come from a programmer's mistake. `Money.ofCents(-1)` throws, because a negative amount inside the core means a bug. A `Result` there would ask every caller to handle a situation whose only treatment is to fix the code. This book uses the word **defect** for failures like that, the ones we didn't plan for, and **typed error** for the ones we put in a signature.

*Infrastructure errors* are the network and the disk. They're expected in the sense that they will happen, and here he won't give a flat rule. Sometimes they belong to the domain, and sometimes they can be treated like panics.

To settle that middle group I ask one question: would the caller do something different? When Postgres is down, `open` can't do anything useful, and neither can the controller. They'd both pass the error up until it turned into a 500 and a log line, which is what an exception does without being asked. When the *bank* doesn't answer, we do have something to do. We keep the payout `Approved`, tell the seller it's on its way, and send it again later with the same key. So in this service the bank being unavailable is a typed error, and the database being unavailable is a defect. Same kind of failure, different answers, because the callers differ.

| Failure | What the caller does | Where it goes |
|---|---|---|
| Over the monthly limit | shows the limit | `PayoutRefused` |
| No such seller | answers 404 | `PayoutRefused` |
| Bank didn't answer | keeps it, resends later | `BankUnavailable` |
| Database is down | nothing useful | exception |
| Negative `Money` | nothing; it's a bug | exception |

This is a judgment about one service. In a word processor, a missing file is an everyday event with a dialog box; for a server reading its own configuration, it's a reason to stop. Both examples are Wlaschin's, and so is the summary I'd pin above the desk: "only model the bare minimum that you need for your domain, and let all the other errors become exceptions."

Others draw the line further out. ZIO and Effect, which arrive in Chapters 15 and 17, give input and output failures a typed channel as a matter of course, and they supply the machinery to keep that bearable. In plain Java or Kotlin you'd be building that machinery by hand, one `try` at a time.

The question has a third answer besides "typed error" and "throw." Sometimes the caller acts on the failure and doesn't care about the reason. If nobody will ever read the `E`, return an `Optional` and save everyone a type.

## What exceptions still do better

The argument for exceptions deserves its strongest form, and jammycakes gave it on [Hacker News in 2023](https://news.ycombinator.com/item?id=37173435): "The thing about exceptions is that in most cases, they make the safe option the default." If you do nothing about an exception, the work stops. If you do nothing about a `Result`, the work carries on:

```java
static void open(PayoutRequest request, Seller seller,
                 Money used, Instant now) {
  Payouts.decide(request, seller, used, now);
}
```

This compiles, and `javac -Xlint:all` has nothing to say about it. The refusal is created and returned, and nobody ever looks at it. Had `decide` thrown, dropping it would have taken effort.

We've already paid for that once. In Chapter 1 the refusal was returned correctly, all the way to the controller, and the response was right. The transaction around it was waiting for an exception, never got one, and committed the reduced balance. A value only means something to code that looks at it, and the framework wasn't looking. Chapter 12 fixes that properly. For now, take it as the price on the tag. When you switch a method from throwing to returning, everything around it that reacted to the throw has to be found and told.

Then there's the study I promised to come back to. Ding Yuan and colleagues at the University of Toronto took 198 randomly sampled, user-reported failures from Cassandra, HBase, HDFS, Hadoop MapReduce, and Redis. Forty-eight of those were catastrophic, meaning that all or most users were affected. Of the 48, 92 percent came from [incorrect handling of non-fatal errors that the software had explicitly signaled](https://www.usenix.org/conference/osdi14/technical-sessions/presentation/yuan).

You'll see that number used to sell typed errors. Look at what it says, though. The errors *were* signaled. In all but one case the developers had checked for them, and the handling was still wrong. In 35 percent of the 48 the mistake was trivial: a handler that was empty or only logged, one that caught too much and shut the system down, or one with a `TODO` in it. Most of the rest took knowledge of the particular system to spot. A sealed `PayoutRefused` would make such an error harder to overlook. It wouldn't write the handler. The authors' own recommendations were checking tools, reviews of handling code, and tests aimed at it, and they reckoned that simple tests of the error-handling code would have exposed 58 percent of the 48.

What we can fairly claim is smaller, and I'd still take it. A refusal you can see in the signature is one you can review, and a refusal that's a plain value is one you can test in three lines. The testing remains our job.

## Do you need a library?

For the rules themselves, forty lines of `Result` are enough, and there's something to be said for a type your team can read in one sitting. If you'd rather not own it, Vavr has offered an `Either<L, R>` for years, with the error on the left, and the project is maintained: 1.0.0 came out in February 2026 and [1.1.0 in October](https://github.com/vavr-io/vavr/releases). Its `Try` captures exceptions, which makes it the easier one to overuse.

Kotlin's standard library also has a type named `Result`, and it's something else. The failure side of `kotlin.Result` is always a `Throwable`, and its [design document](https://github.com/Kotlin/KEEP/blob/main/proposals/stdlib/KEEP-0127-result.md) says it "is not designed to represent domain-specific error conditions." When this book says `Result` without a package name, it means the forty lines above.

What none of these gives you in Java is pleasant syntax once three or four steps depend on each other. We'll run into that in the next chapter, and it's the reason we change languages there.

Until then the rule fits in a code review comment. If the caller would do something different because of this failure, put it in the return type. If all the caller can do is pass it up, throw.


# Chapter 7. The Shape Behind flatMap

We wrote a `flatMap` in the last chapter, and it was a small thing: a few lines around one `switch`. Put its signature under two you've been calling for years. I've dropped the wildcards so the shapes line up.

```java
// java.util.Optional<T>
<U> Optional<U>  flatMap(Function<T, Optional<U>> f)
// java.util.stream.Stream<T>
<R> Stream<R>    flatMap(Function<T, Stream<R>> f)
// fairground.core.Result<E, A>
<B> Result<E, B> flatMap(Function<A, Result<E, B>> f)
```

One came from the JDK's answer to null, one from its collection pipeline, and one from us, a chapter ago, because we were tired of opening nested envelopes. They're the same signature. That coincidence has a name, and the name has scared off a lot of good engineers. In a page or two you'll have it, and it should feel like being told what your neighbor's dog is called.

## Three methods you already use

The file `labs-java/src/main/java/fairground/labs/ch07/SameShape.java` puts the three next to each other. For each type there are two little steps: halve a number, and subtract one. In `Optional` a step can come up empty:

```java
static Optional<Integer> halfOptional(int n) {
  return n % 2 == 0 ? Optional.of(n / 2) : Optional.empty();
}
```

In `Stream` a step can produce several answers:

```java
static Stream<Integer> andHalf(int n) { return Stream.of(n, n / 2); }
```

In our `Result` a step can refuse and say why:

```java
static Result<String, Integer> half(int n) {
  return n % 2 == 0 ? Result.ok(n / 2) : Result.err(n + " is odd");
}
```

Chaining two steps looks the same every time:

```java
Optional.of(48).flatMap(SameShape::halfOptional)
    .flatMap(SameShape::minusOneOptional);
Stream.of(48).flatMap(SameShape::andHalf)
    .flatMap(SameShape::andMinusOne).toList();
Result.<String, Integer>ok(48).flatMap(SameShape::half)
    .flatMap(SameShape::minusOne);
```

```text
Optional  Optional[23]
Stream    [48, 47, 24, 23]
Result    Ok[value=23]
```

With plain `map` each of these would have come out nested: an `Optional` in an `Optional`, which is where Chapter 4 left us, or a stream of streams, or a `Result` holding a `Result`. In all three cases `flatMap` exists because the step itself returns the wrapped type, and one layer is enough.

What differs is what happens *between* the steps. `Optional` goes on only if there's something to go on with. `Stream` runs the next step once for every element so far and gathers the answers. `Result` goes on if the last step said Ok, and otherwise keeps the reason. None of that appears in the calling code. Each type has its own policy for getting from one step to the next, and `flatMap` is where the policy is written down.

You may know a fourth. `CompletableFuture.thenCompose` takes a function that returns another `CompletableFuture`, and its policy is to wait for the first before starting the second. It's `flatMap` under a different name.

## The name

A type is a **monad** if it has two operations and keeps a promise about them.

The first operation puts a plain value in: `Optional.of`, `Stream.of`, `Result.ok`. The second chains a step that needs the value and returns the same kind of type: `flatMap`.

The promise is that grouping doesn't matter. You can take three steps and call the first two a unit, or the last two, and the answer comes out the same. In code, these two lines must always agree:

```java
var left = half(n).flatMap(SameShape::minusOne)
    .flatMap(SameShape::half);
var right = half(n).flatMap(a -> minusOne(a).flatMap(SameShape::half));
```

```text
50: Ok[value=12] / Ok[value=12] -> same
48: Err[error=23 is odd] / Err[error=23 is odd] -> same
7: Err[error=7 is odd] / Err[error=7 is odd] -> same
0: Err[error=0 is not positive] / Err[error=0 is not positive] -> same
```

(There are two smaller promises, which say that putting a value in adds nothing of its own.)

You rely on this whenever you move the last two steps of a chain into a method of their own and chain to that instead. If grouping mattered, that refactoring would change what the program does.

That's the whole definition, as far as a backend engineer needs it. The idea came into programming from mathematics by way of Eugenio Moggi, Philip Wadler, and others, and Wadler's [1995 lecture notes](https://doi.org/10.1007/3-540-59451-5_2) open the door themselves: "No knowledge of category theory is required to read these notes." None is required for this book either. Nor do you need monad transformers, a technique for stacking one of these types on another. We already saw in Chapter 6 where stacking leads, and we declined.

What does the name buy you? On a [2019 thread about functional programming in Kotlin](https://www.reddit.com/r/Kotlin/comments/ap5hnq/from_imperative_to_functional_programming_using/eg6ou91/), Kerbobotat wrote: "I can follow along with the process, but I genuinely cannot understand why it's more beneficial for software development." I think that's fair if the word is all you're given. Nobody ships faster because they can say it. It pays off when you meet a type you've never seen. If the documentation says it's a monad, you already know there's a way to put a value in, a way to chain steps that depend on each other, and that you can move a few steps into a method without changing the result. The question left is the interesting one: what does *this* one do between steps? When we get to ZIO in Chapter 15, you'll arrive knowing most of how to read it.

## Where Java runs out

Opening a payout takes three steps that can fail. We parse the request, find the seller, and decide. The last step needs what both earlier ones found, and that's where the chain stops being a chain. This is from `OpenNested.java`:

```java
static Result<PayoutRefused, Payout.Opened> open(String sellerId,
    RawPayoutRequest raw, Money used, Instant now) {
  return parseRequest(sellerId, raw).flatMap(request ->
      findSeller(request.sellerId()).flatMap(seller ->
          decide(request, seller, used, now)));
}
```

The second `flatMap` has to sit *inside* the first, because `request` is only in scope there. With a fourth step that needed all three results, we'd go one level deeper. The logic is a list of steps, and the layout is a staircase.

Two levels are fine, and if you stay in Java this is a good place to be. You can also write the steps as the early returns we used in `WrapRefusals`. What Java doesn't have is a way to say "take the value out, or leave this method with the error" in a few characters. Kotlin, with a library called Arrow, does.

So this is where the book changes its main language. Chapters 8 through 14 are in Kotlin, with the Java version alongside where the difference teaches something, and a Java edition of the whole core stays in `core-java`. If you've never read Kotlin, here is most of what you need.

| Kotlin | In Java you'd write |
|---|---|
| `fun feeFor(amount: Money): Money` | `Money feeFor(Money amount)` |
| `val x = feeFor(a)` | `final var x = feeFor(a);` |
| `seller.id` | `seller.id()` |
| `fun f(x: Int) = x + 1` | a method with one `return` |
| `x.map { it.id }` | `x.map(it -> it.id())` |
| `x.map { s -> s.id }` | `x.map(s -> s.id())` |

Types come after names. You don't need semicolons, and there's no `new`. A lambda is written in braces, `it` is the name of its parameter if you don't pick one, and the value of its last line is what it returns. When a lambda is the last argument of a call, it moves outside the parentheses. That one rule accounts for most of the Kotlin that looks like new syntax: `list.map { … }` is an ordinary method call with one argument.

You'll also see methods on types that don't declare them. An *extension function* is a static method that Kotlin lets you call with a dot, so `48_000.toDollars()` might be somebody's utility method, with the number as its first parameter. Arrow uses these a lot. `payout.right()` is a `Right` with the payout in it, and `error.left()` is a `Left`.

Arrow itself is a library, a jar you add to the build like any other. Its `Either<E, A>` is our `Result<E, A>` with different names for the cases: `Left` holds the error, `Right` the value. Read this function from `labs-kotlin/src/main/kotlin/fairground/labs/ch07/OpenPayout.kt` against the Java one above, and you'll find it's a transliteration:

```kotlin
fun openNested(
    sellerId: String, raw: RawPayoutRequest, now: Instant,
): Either<PayoutRefused, Payout.Opened> =
    parseRequest(sellerId, raw).flatMap { request ->
        findSeller(request.sellerId).flatMap { seller ->
            decide(request, seller, usedThisMonth(seller.id), now)
        }
    }
```

(`usedThisMonth` stands in for the database here.) If you can read that, you can already read Kotlin well enough for the next page.

## The same steps, laid flat

Here is what we came for:

```kotlin
fun open(
    sellerId: String, raw: RawPayoutRequest, now: Instant,
): Either<PayoutRefused, Payout.Opened> = either {
    val request = parseRequest(sellerId, raw).bind()
    val seller = findSeller(request.sellerId).bind()
    decide(request, seller, usedThisMonth(seller.id), now).bind()
}
```

`either { … }` is an ordinary function that takes a lambda and returns an `Either`. Inside the braces, `bind()` takes the value out of a `Right`. On a `Left` it abandons the rest of the block, and that `Left` becomes the result of the whole `either`. The last expression in the block, if we get that far, is wrapped in a `Right`.

Follow a request for seller `S-9999` through it. `parseRequest` returns a `Right`, so `bind()` hands over the plain `PayoutRequest`, and `request` holds it. `findSeller` returns `Left(SellerNotFound(S-9999))`. Its `bind()` has no value to hand over, so nothing is assigned to `seller`, the line with `decide` never runs, and the caller of `open` receives that same `Left`. Notice the types as you read. `request` is a `PayoutRequest`, with no `Either` around it, so the code after a `bind()` is written as if failure had already been dealt with. It has.

It's still `flatMap`. Each line depends on the ones before it, the first failure ends the matter, and the return type says so. Only the staircase is gone, because `request` is now a local variable that every later line can see. I ran both versions on all four sample sellers and one who doesn't exist, and the program checks that they agree:

```text
S-1001  MonthlyLimitExceeded(limit=5000.00, used=4700.00,
        requested=480.00)
S-1002  Approved, fee 4.80, net 475.20
S-1003  SellerSuspended(sellerId=S-1003)
S-1004  InsufficientBalance(available=60.00, requested=480.00)
S-9999  SellerNotFound(sellerId=S-9999)
(openNested gave the same five answers)
```

Our rules read well in this style too. `ensure` checks a condition, and if it's false, leaves the block with the error you give it. This is the heart of `decide` in the Kotlin core, `core-kotlin/src/main/kotlin/fairground/domain/Rules.kt`:

```kotlin
): Either<PayoutRefused, Payout.Opened> = either {
    // …
    ensure(seller.status == SellerStatus.ACTIVE) {
        PayoutRefused.SellerSuspended(seller.id)
    }
    ensure(amount >= MINIMUM) {
        PayoutRefused.BelowMinimum(MINIMUM, amount)
    }
    ensure(amount <= seller.available) {
        PayoutRefused.InsufficientBalance(seller.available, amount)
    }
    ensure(usedThisMonth + amount <= limit) {
        PayoutRefused.MonthlyLimitExceeded(limit, usedThisMonth, amount)
    }
    // …
}
```

Think of `ensure` as the `if (!…) return Result.err(…)` from Chapter 6, with the condition stated the way the business states it. To see the exit happen, I wrote a version of the first three rules that prints a line after each one that passes:

```text
S-1004 asks for 480.00
  active
  at least 10.00
  = Either.Left(InsufficientBalance(available=60.00,
        requested=480.00))
S-1003 asks for 480.00
  = Either.Left(SellerSuspended(sellerId=S-1003))
```

For Juniper Leatherworks, who are suspended, nothing after the first `ensure` ran at all.

How does a plain function call leave the middle of a block? Under the hood, when `bind`, `ensure`, or their sibling `raise` has to leave, it throws a special exception of Arrow's own, which the surrounding `either` catches. You'll rarely have to think about it, but there's one trap. If you put `try { … } catch (e: Exception)` around a `bind()` *inside* the block, your `catch` will intercept Arrow's signal and swallow the refusal. I tried it, and the block returned a `Right`. Catch specific exceptions, or catch outside. Chapter 13 meets a close relative of this problem.

## Chain, or combine

All of these steps had to happen in order. We can't look up a seller before we have an id, and there's no point in checking the limit for a suspended seller. Now look at the form Ines fills in. It has a payout id, an amount, and a memo, and suppose she gets all three wrong. Here's `parseChained`, which reads them one at a time:

```kotlin
either {
    val id = PayoutId.parse(raw.payoutId.orEmpty()).bind()
    val amount = Money.parse(raw.amount.orEmpty()).bind()
    val memo = Memo.parse(raw.memo.orEmpty()).bind()
    PayoutRequest(id, SellerId(sellerId), amount, memo)
}
```

```text
FieldError(field=payoutId, code=not-a-uuid)
```

She fixes the id, submits, and hears about the amount. She fixes the amount, submits, and hears about the memo. We've all used that website.

The chain can't do better. `flatMap` hands each step the previous step's *value*, so when there's no value there's no next step. But look at the three lines again. The amount doesn't use the id, and the memo uses neither. We chained them out of habit, and the code claims a dependency that isn't there. The version in the core says what we mean:

```kotlin
either {
    zipOrAccumulate(
        { PayoutId.parse(raw.payoutId.orEmpty()).bind() },
        { Money.parse(raw.amount.orEmpty()).bind() },
        { Memo.parse(raw.memo.orEmpty()).bind() },
    ) { id, amount, memo ->
        PayoutRequest(id, SellerId(sellerId), amount, memo)
    }
}.mapLeft { errors -> PayoutRefused.InvalidRequest(errors) }
```

`zipOrAccumulate` takes the three checks separately and runs all of them. If every one succeeds, it passes the values to the last lambda. Otherwise it returns every error:

```text
FieldError(field=payoutId, code=not-a-uuid)
FieldError(field=amount, code=not-a-decimal)
FieldError(field=memo, code=blank)
```

```mermaid
flowchart TB
  A["payoutId"] --> R["PayoutRequest"]
  B["amount"] --> R
  C["memo"] --> R
  R --> S["find seller"]
  S --> D["decide"]
```

Figure 1. Three fields are combined, and the steps after them are chained

This second shape also has a name. A type that lets you put a value in and combine independent results is an *applicative*, or applicative functor. Every monad gives you a way to combine, but the reverse isn't always true: collecting every error is a way of combining that no `flatMap` can match, for the reason we just saw. I use the plain words "chain" and "combine," and the choice between them comes down to one question: does this step need the previous answer?

For our service that gives a simple split. Rules stop at the first refusal. They run in a deliberate order, and once a seller is suspended, whether she could have afforded the payout is no longer her problem or ours. Input checks report everything, because the person at the other end would like to fix the form once.

Independence pays off elsewhere too. Steps that don't need each other can run at the same time. Facebook built a Haskell library called [Haxl](https://doi.org/10.1145/2628136.2628144) on this observation. When engineers wrote data fetches in the combining style, the library could see which ones were independent, then batch them and run them concurrently without being asked. In the paper from 2014, whose authors call the results preliminary, a sample of 10,000 requests was run on production data, and switching off that automatic concurrency while leaving the cache on made the median request take 51 percent longer. A chain can't be sped up that way, because it hides from the library what it's going to ask for next. If you've ever turned three sequential calls into three parallel ones, you made the same move by hand, after checking for yourself that none of them needed the others.

## Kotlin's other ways to fail

You'll see more than `Either` in Kotlin code, so here's a short map.

*Null* is enough when there's one obvious reason for nothing to be there. `findSeller` could return `Seller?`, and the store in Chapter 11 does.

*Exceptions* are for defects, on the rule from Chapter 6. Arrow agrees. Its documentation says that unless you wrap your code to catch them, ["exceptions bubble up in the usual way."](https://arrow-kt.io/learn/typed-errors/working-with-typed-errors/)

*`kotlin.Result`* holds only a `Throwable` on its failure side. Handing it a `PayoutRefused` doesn't compile.

*`Raise`* is what makes the inside of an `either` block special. The braces give your code a `Raise<PayoutRefused>`, and that's where `bind` and `ensure` come from. A function can ask for one directly, using context parameters, which are stable since Kotlin 2.4.0:

```kotlin
context(refuse: Raise<PayoutRefused>)
fun activeSeller(id: SellerId): Seller {
    val seller = SELLERS[id]
        ?: refuse.raise(PayoutRefused.SellerNotFound(id))
    if (seller.status != SellerStatus.ACTIVE)
        refuse.raise(PayoutRefused.SellerSuspended(id))
    return seller
}
```

(`?:` means "or, if that's null.") The return type is a plain `Seller`, and the first line says this function may refuse. Called inside `either { … }`, it needs no `bind()`. I like this style for small helpers. The app in this book returns `Either` throughout, because a value can be stored, compared in a test, and called from Java without ceremony.

*Rich errors* would let you write a return type like `Payout | PayoutRefused` in the language itself. You may have seen the talks. As of December 2026 they haven't shipped. The [proposal](https://github.com/Kotlin/KEEP/blob/main/proposals/KEEP-0441-rich-errors-motivation.md) is in design review, so don't plan a codebase around it yet.

## Reading it back

In 2008 Conor McBride and Ross Paterson published the [paper that introduced applicative functors](https://doi.org/10.1017/S0956796807006326). It contains a sentence that would have stopped most of us cold twenty pages ago: "if you want a Monad, that's good; if you only want an Applicative functor, that's even better!"

Try it now. If your steps depend on each other, chain them, and that's fine. If they don't, combine them, and you'll get more in return: all three errors, or three calls at once. It's advice about payout forms.

### Key Points

- `Optional`, `Stream`, and `Result` share one `flatMap` signature. They differ in what they do between steps.
- A monad is a type with a way to put a value in and a way to chain dependent steps, where grouping doesn't change the answer.
- `either { … bind() … }` is nested `flatMap` written as a list of steps. The first `Left` ends the block. Don't wrap a `bind()` in a broad `catch`.
- Chain steps that need earlier answers. Combine steps that don't, and you can report every error or run them in parallel.


# Chapter 8. Values That Can't Be Wrong

One of these two lines is a bug.

```java
new PayoutCommand(payoutId, sellerId, amountCents, memo);
new PayoutCommand(payoutId, memo, amountCents, sellerId);
```

Both compile. `PayoutCommand` is a record in `app-oop` with a `UUID`, a `String`, a `long`, and another `String`, and a `String` is a `String`. The second line asks for a payout to a seller whose id is `December kiln fund`. We'd get off lightly with that one, since the seller lookup would answer 404 the first time anyone ran it.

The version that keeps me up is the one with two `Long`s. The `PayoutRow` from Chapter 5 takes `amountCents` and then `feeCents`. Swap them for Tomas's payout, and you have a payout of $4.80 with a fee of $480.00. I built that row and subtracted: the net came to -47,520 cents. Nothing threw. The table's check constraints wouldn't have minded either, because they ask only that the amount be positive and the fee not be negative.

The compiler had all the information it needed to stop us, except for what we meant.

## Who checked this memo?

A memo goes on the seller's bank statement. It has to have some text in it, and it can't be longer than 35 characters. In `app-oop` that rule is written down once, in the request record that Spring validates:

```java
@NotBlank(message = "blank")
@Size(max = 35, message = "too-long")
String memo
```

That's a sensible place for it. Follow the memo from there, though. `toCommand` copies it into `PayoutCommand`, where it's a `String`. The service passes the command to the `Payout` constructor, where it's a `String`. `HttpBankClient` puts it into the body for the bank, still a `String`. In every one of those classes you could reasonably ask whether this text is at most 35 characters. The answer is "yes, if it came through the controller," and the type can't tell you whether it did.

So you check again, just in case. Or you don't, and one day someone adds a nightly job that builds a `PayoutCommand` from a spreadsheet. The amount has the same weakness. `Dollars.toCents("-1.00")` returns -100 without hesitation. The regular expression up in the request record is what's meant to stop it. If that's bypassed, a negative amount is turned away only because it happens to be below the minimum payout, a rule written for something else.

The check was done, the result was thrown away, and everybody downstream holds the same unproven string they'd have held if nobody had looked. What we want is for the check to leave a mark.

## Money

Here's a type that remembers. First in Java, the record you saw in Chapter 2, this time with its `parse` (`core-java/src/main/java/fairground/core/Money.java`):

```java
/** US dollars, counted in cents. Never negative. */
public record Money(long cents) implements Comparable<Money> {
  private static final Pattern DECIMAL =
      Pattern.compile("\\d{1,13}(\\.\\d{1,2})?");

  public Money {
    if (cents < 0)
      throw new IllegalArgumentException("negative money: " + cents);
  }

  public static Money ofCents(long cents) { return new Money(cents); }

  public static Result<FieldError, Money> parse(String raw) {
    if (raw == null || !DECIMAL.matcher(raw).matches())
      return Result.err(new FieldError("amount", "not-a-decimal"));
    return Result.ok(new Money(
        new BigDecimal(raw).movePointRight(2).longValueExact()));
  }

  public Money plus(Money other) {
    return new Money(Math.addExact(cents, other.cents));
  }
  public Money minus(Money other) {
    return new Money(cents - other.cents);
  }
  // …
}
```

And the same thing in Kotlin, where `Values.kt` in the core's `domain` package keeps all the small types together:

```kotlin
/** US dollars, counted in cents. Never negative. */
@JvmInline value class Money private constructor(val cents: Long)
    : Comparable<Money> {
    operator fun plus(other: Money): Money =
        ofCents(Math.addExact(cents, other.cents))
    operator fun minus(other: Money): Money =
        ofCents(cents - other.cents)
    // …

    companion object {
        private val DECIMAL = Regex("""\d{1,13}(\.\d{1,2})?""")

        fun ofCents(cents: Long): Money {
            require(cents >= 0) { "negative money: $cents" }
            return Money(cents)
        }

        fun parse(raw: String): Either<FieldError, Money> =
            if (DECIMAL.matches(raw))
                ofCents(BigDecimal(raw).movePointRight(2)
                    .longValueExact()).right()
            else FieldError("amount", "not-a-decimal").left()
    }
}
```

A few words of Kotlin for Java readers. The parentheses after the class name are the constructor, and `private` in front of it means what it says. A `companion object` holds what Java would make static, so you call `Money.parse("480.00")` as you'd expect. `operator fun plus` lets you write `used + amount`. And a `value class` is a wrapper around a single value that the compiler represents as the bare `Long` where it can, so the safety usually costs no object.

There are two doors into this type, and each has its own way of treating a bad value. `parse` is for text from outside. A seller typing `4.8.0` is expected, so the answer is a typed error. `ofCents` is for our own arithmetic. A negative number there means that somebody subtracted without checking the balance, and that's a defect, so it throws. It's Chapter 6's question again, asked about a constructor: would the caller do something different?

The two languages guard the doors in different ways. Kotlin makes the constructor private, so `ofCents` and `parse` are the only ways in. A Java record can't do that. Its main constructor has to be at least as visible as the record itself, and the compiler rejects a `private` one on a public record. So in Java the check goes into the constructor, and it turns out to be a solid place for it. I tried to get a negative amount into a small `Transfer` record by every route I could think of (`RecordConstructor.java` in `labs/ch08`):

```text
new                IllegalArgumentException: negative amount: -1
withCents          IllegalArgumentException: negative amount: -1
reflection         IllegalArgumentException: negative amount: -1
field reflection   IllegalAccessException: Can not set final long
                   field …Transfer.cents to (long)-1
deserialization    InvalidObjectException: negative amount: -1
```

That last one edited the bytes of a serialized record, and the constructor still caught it. Unless someone reaches for JDK internals like `sun.misc.Unsafe`, every instance of a record has been through that constructor.

The accepted inputs are a decision too, and I'd rather make it in one place than discover it in five:

```text
"480.00"     48000 cents
"480"        48000 cents
"480.5"      48050 cents
"0480.00"    48000 cents
"0"          0 cents
"480.005"    not-a-decimal
"-1.00"      not-a-decimal
"1e3"        not-a-decimal
"1,000.00"   not-a-decimal
" 480.00"    not-a-decimal
""           not-a-decimal
```

`new BigDecimal("1e3")` would have been happy to give us a thousand dollars. We don't take scientific notation from a payout form, and we don't guess what `480.005` was meant to be. The Java and Kotlin versions print the same table, line for line. (I've left out two rows, `4.8.0` and `$480`, which are refused as well.)

The type also gives arithmetic a home. Fairground pays in US dollars only, so a `Money` is a count of cents and nothing else; the day there's a second currency, it will need a second field, and `plus` will need an opinion. Rounding happens in one function, `feeFor`, which adds 50 before dividing by 100 to round half up. Nobody else in the program divides money.

One gate per type also gives odd knowledge somewhere to live. Here's the one for payout ids, from the same file:

```kotlin
fun parse(raw: String): Either<FieldError, PayoutId> {
    val id = try { UUID.fromString(raw) }
        catch (_: IllegalArgumentException) { null }
    return if (id != null &&
        id.toString().equals(raw, ignoreCase = true)
    ) PayoutId(id).right()
    else FieldError("payoutId", "not-a-uuid").left()
}
```

Why compare the id with the string it came from? Because `UUID.fromString` is more forgiving than its name suggests. Give it `1-2-3-4-5` and it returns `00000001-0002-0003-0004-000000000005`. Give it `fff00000001-2-3-4-5` and it drops the extra digits and returns the same id again. The payout id is what tells a repeated request from a new one, so two different texts turning into the same id is the last thing we want. Whoever learns that about the JDK writes it down here once, and nobody else has to learn it.

## Parse, don't validate

There's a well-known name for the move we just made. In 2019 Alexis King wrote an article called ["Parse, don't validate"](https://lexi-lambda.github.io/blog/2019/11/05/parse-don-t-validate/), and its argument fits in a line: "the difference between validation and parsing lies almost entirely in how information is preserved." A validator looks at a value and says yes or no. A parser looks at a value and gives you back a better one. Both do the same work, and only the second leaves you holding evidence.

Compare the shapes:

```java
boolean isValidMemo(String raw)              // and then?
static Result<FieldError, Memo> parse(String raw)
```

After the first, you have a boolean and the same old `String`, and the boolean is gone by the next line. After the second, you have a `Memo`, and you can't have got one without passing the check. Any function that asks for a `Memo` is asking for proof, and it doesn't need to check anything itself.

We don't need parsers for text only. King's definition is broad: "a parser is just a function that consumes less-structured input and produces more-structured output." So a whole request can be parsed. `RawPayoutRequest` is what arrived, three strings that anyone could have typed. `PayoutRequest` is what the rest of the program accepts:

```kotlin
data class RawPayoutRequest(
    val payoutId: String?, val amount: String?, val memo: String?)

data class PayoutRequest(
    val payoutId: PayoutId,
    val sellerId: SellerId,
    val amount: Money,
    val memo: Memo,
)
```

The function between them is `parseRequest`, which we met in Chapter 7. It combines three independent checks, so Ines hears about all her mistakes at once.

```mermaid
flowchart TB
  J["JSON body"] --> R["RawPayoutRequest"]
  R --> P{"parseRequest"}
  P -->|Left| E["InvalidRequest"]
  P -->|Right| Q["PayoutRequest"]
  Q --> D["decide"]
```

Figure 1. From the outside world to a domain value, through one gate

The Java edition does the same without Arrow. It parses all three fields first, and record patterns pull the values out if every one succeeded:

```java
var id = PayoutId.parse(raw.payoutId());
var amount = Money.parse(raw.amount());
var memo = Memo.parse(raw.memo());
if (id instanceof Result.Ok<FieldError, PayoutId>(var i)
    && amount instanceof Result.Ok<FieldError, Money>(var a)
    && memo instanceof Result.Ok<FieldError, Memo>(var m))
  return Result.ok(
      new PayoutRequest(i, new SellerId(sellerId), a, m));
return Result.err(new PayoutRefused.InvalidRequest(
    Stream.of(id, amount, memo)
        .flatMap(r -> r.fold(Stream::of,
            ok -> Stream.<FieldError>empty()))
        .toList()));
```

It's clunkier than `zipOrAccumulate`. You write it once per kind of request, though, and everything behind it gets simpler. `decide` takes a `PayoutRequest`, and you won't find a null check or a length check anywhere in its body, or a comment promising that the caller has done them.

HTTP isn't the only edge. When a payout is read back from the database, its memo is a string again, and it goes through `Memo.parse` like any other. A failure there means something different, though. No user is waiting to correct it, and the row was written by our own code, so the app treats a bad memo in the database as a defect and throws. The gate is the same in both places, and each caller decides what a refusal at the gate means.

Now go back to the bug at the top. With domain types, the swapped line reads `new PayoutRequest(id, memo, amount, sellerId)`, and the compiler finally knows what we meant:

```text
error: incompatible types: Memo cannot be converted to SellerId
```

The swapped fee doesn't get caught this way, I should say. Amount and fee are both `Money`. A type tells apart things of different kinds, and two amounts in the same currency are the same kind. What helps there is the rest of the design. The core constructs `PayoutDetails` in one place, right where `feeFor` is called, and `net` is computed from the other two instead of being stored. A swapped pair would also make `amount - fee` negative, and `Money` would throw the first time someone asked for the net. In Kotlin you can name the arguments, as in `fee = feeFor(amount)`, a good habit whenever two neighbors share a type.

## The copy that walks past the door

If you write a lot of Kotlin, you'd probably reach for a data class for `Memo`, with a private constructor and a `parse`. I did, and it has a hole:

```kotlin
data class Memo private constructor(val text: String) {
    companion object {
        fun parse(raw: String): Memo? =
            if (raw.isNotBlank() && raw.length <= 35) Memo(raw)
            else null
    }
}

fun main() {
    val memo = Memo.parse("December kiln fund")!!
    println(memo.copy(text = ""))
}
```

```text
Memo(text=)
```

That's an empty memo, made from outside the class. A data class gets a generated `copy`, and here `copy` is public even though the constructor isn't. Kotlin 2.5.0 does warn about it, both where the class is declared and where `copy` is called, and says it will become an error in a future release. Until then the program compiles and runs.

You can close the hole today by annotating the class with `@ConsistentCopyVisibility`, which gives `copy` the constructor's visibility. The call then fails to compile: `it is private in 'Memo'`. The core goes a different way and doesn't use a data class at all:

```kotlin
/** One to 35 characters of text that will appear on the bank
    statement. */
class Memo private constructor(val text: String) {
    override fun equals(other: Any?) =
        other is Memo && other.text == text
    override fun hashCode() = text.hashCode()
    override fun toString() = text

    companion object {
        const val MAX_LENGTH = 35

        fun parse(raw: String): Either<FieldError, Memo> = when {
            raw.isBlank() -> FieldError("memo", "blank").left()
            raw.length > MAX_LENGTH ->
                FieldError("memo", "too-long").left()
            else -> Memo(raw).right()
        }
    }
}
```

Three one-line methods buy us a class with no `copy`, which suits a value that makes no sense to change by one field. Data classes remain the right choice for `PayoutRequest` and `Seller`, whose parts have been checked already and where any combination of parts is allowed.

Java's version is a record with the check in its constructor, and a `parse` in front of it for text from outside:

```java
public record Memo(String text) {
  public static final int MAX_LENGTH = 35;

  public Memo {
    if (text.isBlank() || text.length() > MAX_LENGTH)
      throw new IllegalArgumentException("bad memo");
  }

  public static Result<FieldError, Memo> parse(String raw) {
    if (raw == null || raw.isBlank())
      return Result.err(new FieldError("memo", "blank"));
    if (raw.length() > MAX_LENGTH)
      return Result.err(new FieldError("memo", "too-long"));
    return Result.ok(new Memo(raw));
  }
}
```

The rule appears twice, which is the price of Java's always-public constructor. In exchange there's no `copy` to worry about, and as we saw above, a `withX` method you write yourself goes through the constructor like everything else.

## On its own, just a name

It's easy to leave King's first article wanting to wrap everything in sight. She noticed, and a year later she wrote a second one, ["Names are not type safety"](https://lexi-lambda.github.io/blog/2020/11/01/names-are-not-type-safety/). It says, about Haskell's version of a value class: "On its own, a newtype is just a name."

Look at `SellerId` with that in mind:

```kotlin
@JvmInline value class SellerId(val value: String) {
    override fun toString() = value
}
```

There's no private constructor and no check. `SellerId("December kiln fund")` is accepted. The type keeps a seller id from being used as a memo, which is useful, and it proves nothing about the text inside. That's a fair trade here, because the only test that matters for a seller id is whether the seller exists, and only the database knows. Just don't read more into the wrapper than was put there.

`Money` and `Memo` are stronger, though their strength lives in a few lines of code that we have to get right. Outside the class, the compiler sees a `Money` whose `cents` is a `Long`, and it has no idea that the `Long` can't be negative. If I got `ofCents` wrong, every user of `Money` would be wrong with me. That's why these classes are small, and why code like this deserves the kind of test Chapter 10 is about.

The strongest kind of type is one whose *structure* rules the bad value out. You've already used some. A `Payout.InReview` has no closing time because there's no field for it. The core has another, in the refusal for bad input. In Kotlin and in Java:

```kotlin
data class InvalidRequest(
    val errors: NonEmptyList<FieldError>) : PayoutRefused
```

```java
record InvalidRequest(List<FieldError> errors)
    implements PayoutRefused { /* … */ }
```

What does it mean to be refused for an empty list of reasons? In Java, `new InvalidRequest(List.of())` compiles and runs, and somebody will have to wonder about it. The public constructor of Arrow's `NonEmptyList` takes a first element and then a list of the rest, so there's no argument you could pass that means "empty." No check runs and none could be forgotten. When a structure like that is available at a reasonable price, I'd take it over a guarded constructor.

## What stays out of the types

The slogan for all this is "Make illegal states unrepresentable." It's from Yaron Minsky of Jane Street, who used it as a [heading in a 2011 post](https://blog.janestreet.com/effective-ml-revisited/), and [Scott Wlaschin](https://fsharpforfunandprofit.com/posts/designing-with-types-making-illegal-states-unrepresentable/) carried it to a wider audience. It's a fine direction to walk in, and people have walked off the edge of it. How far should we go?

Try the minimum payout, $10.00. We could build a `PayoutAmount` that can't hold less. But the type would then have to reject `$5.00` while parsing, together with `4.8.0`, and those are different answers to the seller. One is unreadable (400). The other we understood perfectly well and declined (422), and we'd like to tell her what the minimum is. Business rules like this one also change by email on a Thursday. So `Money` allows five dollars, and zero as well, since zero is what Tomas has used of his limit this month. The minimum stays a rule in `decide`.

The balance can't be in a type at all. Whether $480.00 is too much depends on what's in the seller's account *now*, and no `Money` can carry that. The monthly limit depends on every other payout this month. When the truth of a statement depends on something outside the value, it isn't a property of the value, and trying to encode it gets you a type that was right when it was made and is wrong by the time you use it. Those rules need a function that's handed the facts, and Chapter 9 is about where to put it.

There's a gray area in between, and I'd be wary of anyone who claims it has a formula. Each type you add is one more thing to name, to convert at the edge, and to explain. I also can't offer you a study showing that moving domain rules into types reduces bugs. The controlled experiment I know best in this area, [Hanenberg and colleagues' comparison of Java and Groovy](https://doi.org/10.1007/s10664-013-9289-1), found that static types saved time on four of five tasks with unfamiliar classes and on both that involved fixing type errors, and made no difference on the two tasks about logical errors. That turning a logical error into a type error helps is an argument. I find it a good one, and it's still an argument.

What I can offer is the list I go through before I wrap a primitive.

1. Does this value have a rule that's true of it alone, wherever it goes? Thirty-five characters, yes. Less than the balance, no.
2. Does it travel? A string that's read and used in the same function needs no type. One that passes through five classes will be doubted in all five.
3. Could it be confused with a neighbor of the same primitive type, and would the mistake be quiet?
4. Can I put the check at one gate, with no way around it, and say what happens to a value that fails? If I can't answer the second half, I'm not ready to write `parse`.

A yes to the first and the fourth is enough for me to build a `Money` or a `Memo`. A yes to the third alone gets a plain wrapper, like `SellerId`, and no illusions about it. If it's no all the way down, it's a `String`, and that's fine.


# Chapter 9. Where the Rule Lives

The monthly limit is one of the rules that wouldn't fit into a type in Chapter 8, so it has to live somewhere else. Here comes the pull request that adds it to the payout service. The diff is small: a sum, a comparison, a refusal. Two people review it. The first writes, "This `if` belongs on `Payout`. We keep putting business rules in services and our entities are turning into structs." The second writes, "A payout can't know what the seller's other payouts add up to. Leave it in the service." Both of them have been building systems for years, and both comments get three thumbs-ups.

The author has to put the `if` somewhere before Friday. Let's work out where, because the answer settles more than one line of code. It decides what your tests need and which mistakes the compiler can see.

## Three homes for one rule

Start with the rule itself. Ines, seller `S-1001`, is on the `STARTER` tier, so her payouts may add up to $5,000.00 in a calendar month. She has used $4,700.00 of it in December. When she asks for $480.00, the service must refuse.

Which object knows enough to do that? Her `Payout` knows its own amount, and nothing about its siblings. Her `Seller` knows the tier, and through it the limit, but the $4,700.00 is a sum over rows in another table. The rule needs three facts, and no single object in the system holds all of them.

A commenter on Hacker News, valenterry, [made this point in 2025](https://news.ycombinator.com/item?id=43169327) with a cap on the items ordered in a month: "The reason is simple: the business constraints don't always live inside the order." If the order must check the cap itself, he argues, it has to hold a reference to the order repository. So the first home, a `payout.approve()` that enforces the monthly limit, drags a database query into an entity. You can do it. You will then need a repository, real or fake, every time a test creates a payout.

The second home is the one most Spring code picks. This is the exception version from Chapter 1, in `app-oop/src/main/java/fairground/oop/PayoutService.java`:

```java
seller.reserve(amount);

Instant now = clock.instant();
long limit = seller.getMonthlyLimitCents();
long used = payouts.usedInMonthOf(now, sellerId);
if (used + amount > limit)
  throw new MonthlyLimitExceededException(limit, used, amount);
```

This code is correct. Look at how it's correct, though. The balance goes down first, then the query runs, then the rule decides, and if the answer is no, an exception takes the reservation back by rolling the transaction back. The decision is threaded between a mutation and a query. To test the comparison you have to supply the query, and to trust the result you have to know about the rollback, which is exactly what bit us in Chapter 1.

The third home is a function that is handed everything it needs. We've been working toward it since Chapter 2, and you have seen its four checks. Here it is in one piece, from `core-kotlin/src/main/kotlin/fairground/domain/Rules.kt`:

```kotlin
fun decide(
    request: PayoutRequest,
    seller: Seller,
    usedThisMonth: Money,
    now: Instant,
): Either<PayoutRefused, Payout.Opened> = either {
    val amount = request.amount
    val limit = seller.tier.monthlyLimit

    ensure(seller.status == SellerStatus.ACTIVE) {
        PayoutRefused.SellerSuspended(seller.id)
    }
    ensure(amount >= MINIMUM) {
        PayoutRefused.BelowMinimum(MINIMUM, amount)
    }
    ensure(amount <= seller.available) {
        PayoutRefused.InsufficientBalance(seller.available, amount)
    }
    ensure(usedThisMonth + amount <= limit) {
        PayoutRefused.MonthlyLimitExceeded(limit, usedThisMonth, amount)
    }

    val details = PayoutDetails(request.payoutId, seller.id, amount,
        feeFor(amount), request.memo, now)
    if (amount >= REVIEW_FROM) Payout.InReview(details)
    else Payout.Approved(details, now)
}
```

The signature is the design. `usedThisMonth` is a plain `Money`, so the function can't tell whether it came from Postgres, a test, or a spreadsheet someone in finance is checking. The return type says what a decision may produce: a refusal, or one of the two states a new payout can start in. Nothing is reserved, saved, or sent. The caller does those things afterward, if there is anything to do.

In Java the same function is `Payouts.decide`, the static method you read in Chapter 6. It makes the same checks in the same order, written as guard clauses, which many Java teams will find easier on the eye than `ensure`.

## Transitions are functions too

Opening a payout is one decision. After that it moves: a reviewer approves or rejects it, the bank accepts or declines it. In the object version, the bank's two answers are methods on a mutable `Payout`, and each begins by checking the status it is allowed to start from:

```java
public void markPaid(String bankReference, Instant now) {
  requireApproved();
  this.status = PayoutStatus.PAID;
  this.bankReference = bankReference;
  this.closedAt = now;
}
```

That's a decent method. The entity protects itself: nobody can mark a payout as paid while it's still in review, because `requireApproved()` throws `IllegalStateException`. The check runs when the code runs, so a wrong call is found by a test or by a customer.

Since Chapter 5 our states have been separate types, which lets the check move into the parameter list:

```kotlin
fun approve(payout: Payout.InReview, now: Instant): Payout.Approved =
    Payout.Approved(payout.details, now)

fun reject(
    payout: Payout.InReview, reason: String, now: Instant,
): Payout.Rejected =
    Payout.Rejected(payout.details, reason, now)

fun settle(
    payout: Payout.Approved, outcome: BankOutcome, now: Instant,
): Payout.Settled = when (outcome) {
    is BankOutcome.Accepted -> Payout.Paid(
        payout.details, payout.approvedAt, outcome.reference, now)
    is BankOutcome.Declined -> Payout.Failed(
        payout.details, payout.approvedAt, outcome.code, now)
}
```

Read the parameter and return types as a table and you have the state machine. `settle` starts from `Approved` and ends in one of the `Settled` states. There's no guard clause to forget, because there is no wrong state to guard against.

```mermaid
flowchart TB
  D([decide]) --> R[InReview]
  D --> A[Approved]
  R -->|approve| A
  R -->|reject| X[Rejected]
  A -->|bank accepts| P[Paid]
  A -->|bank declines| F[Failed]
```
Figure 1. The states of a payout and the functions that move it

I ran every legal move and printed the result, then wrote three illegal ones to see what the compiler would say about them:

```text
from      function                  to
-         decide(480.00)            Approved
-         decide(2500.00)           InReview
InReview  approve                   Approved
InReview  reject                    Rejected
Approved  settle(Accepted)          Paid
Approved  settle(Declined)          Failed
```

```text
WrongMoves.kt:5:12: error: argument type mismatch: actual type is
'Payout.InReview', but 'Payout.Approved' was expected.
    settle(payout, outcome, now)
           ^^^^^^
```

The other two, approving an approved payout and settling a paid one, fail the same way, and `javac` rejects all three as well ("Paid cannot be converted to Approved"). Settling twice is the one to care about, since a payout that is declined after being paid would return money the seller has already received.

You still need a runtime check somewhere. When a payout comes out of the database, its static type is `Payout`, and someone has to ask which one it is. The difference is that the question gets asked once, where the row is read, with a `when` or an `is`. From there on the compiler carries the answer. When our service records the bank's answer, the question is a single line, `if (current !is Payout.Approved) return current`, and Chapter 13 will lean on it.

## The case against this design

Now for the objection, which any experienced reviewer will raise. We have records full of data in one place and functions full of rules in another. Isn't that the anemic domain model, a known anti-pattern?

Martin Fowler named it in [a short article in November 2003](https://martinfowler.com/bliki/AnemicDomainModel.html), and it deserves better than the one-line summary it usually gets. He describes objects with the right nouns and the right relationships and "hardly any behavior on these objects, making them little more than bags of getters and setters," with service objects on top that hold all the logic. He is blunt about what this violates: "The fundamental horror of this anti-pattern is that it's so contrary to the basic idea of object-oriented design; which is to combine data and process together."

Then he sets purism aside and gives an argument that has nothing to do with taste. An anemic model, he says, will "incur all of the costs of a domain model, without yielding any of the benefits." You pay for mapping objects to tables, and then you write transaction scripts anyway. When the behavior isn't next to the data, it goes wherever the next developer happens to be standing. Anyone who has found the same status check in four services, each slightly different, knows what he means.

There's a practical side to this that functional programmers tend to wave away. With a rich object, you type `seller.` and the IDE lists what a seller can do. The operations are discoverable from the noun, and the class is the one file you read to learn the rules. A top-level function called `settle` in a file called `Rules.kt` has to be known about. Our core is 156 lines, leaving out imports and comments, so everybody knows about it. At fifty times that size, somebody writes a second one.

The best object-oriented answer to the monthly limit is also better than the one in our service, and it's only fair to write it down. Nobody says the seller has to fetch the sum. Pass it in, with a method that `app-oop` doesn't have:

```java
// On Seller
public Payout open(PayoutCommand command, long usedThisMonth,
                   FeePolicy fees, Instant now) {
  long amount = command.amountCents();
  // … status, minimum and balance …
  long limit = getMonthlyLimitCents();
  if (usedThisMonth + amount > limit)
    throw new MonthlyLimitExceededException(
        limit, usedThisMonth, amount);
  reserve(amount);
  return new Payout(command, fees.feeFor(amount), now);
}
```

This version has no repository in the entity. All the checks run before the balance changes. It can be tested with a few plain objects and a number. If your codebase is object-oriented and staying that way, this method is a real improvement on the service version, and I'd approve the pull request.

## What actually separates them

Put that method beside `decide`. The same facts go in, apart from the fee policy that the object version carries along. The same checks run in the same order. One takes the seller before the dot, the other takes it as a parameter, and in Kotlin even that is negotiable, since an extension function `Seller.open(…)` compiles to a static method that takes the seller first. If the anemic model were about where the method is written, a formatting choice could cure it.

Two real differences remain. The object version changes the seller in place and throws; the function returns values and leaves both the reservation and the refusal to the caller. Those are the trade-offs of Chapters 3 and 6, and you already have an opinion on them. The other difference is the one the argument is really about: who makes sure that the rule can't be bypassed?

Seen that way, Fowler's bag of getters and setters has a precise defect. Its fields can be set by anyone, to anything, in any order, so an invariant written in a service holds only for callers who go through that service. Compare the values in our core. A `Money` can't be negative, because its constructor is private and `ofCents` checks. A `Memo` can't be blank or too long. A Kotlin `Paid` can't lack a bank reference. None of them has a setter. An immutable value whose constructor has done its checking and a mutable bean with twelve setters look alike in a class diagram, and that is about all they share.

So here is where each invariant of the payout service is defended:

| Invariant | Defended by | How |
|---|---|---|
| Money is never negative | `Money` | private constructor |
| A paid payout has a bank reference | `Payout.Paid` | required field |
| Only an approved payout is settled | `settle` | parameter type |
| The month stays under the limit | `decide` | comparison on the facts given |
| Two requests don't use the same facts | the database | row lock |

The first two rows are objects defending themselves, in good object-oriented style. `Money` may be the richest object in the codebase: a private constructor, one checked way in, arithmetic that keeps the invariant. Functional domain modeling uses encapsulation all the time. It uses it at the level of small values, and it writes rules that span several of them as functions.

A Reddit commenter with the improbable name Short_Hamster_Too [put the general point well in 2021](https://www.reddit.com/r/java/comments/m3nxkh/anemic_domain_model_vs_rich_domain_model_in_java/gqqevkm/): "The problem is when you mix up the two, or more likely, you haven't actually made a choice and are winging it." Rich objects are a design. Immutable data with functions is a design. JPA entities with a public setter for every column and rules in whichever service needed them first is what you get when nobody designed anything, and it's the thing Fowler described.

## Where the rich object wins

I promised to play fair, and the table above flatters us in its third row. Here are two functions that compile today, from any module that depends on the core:

```kotlin
fun looksPaid(details: PayoutDetails, now: Instant) =
    Payout.Paid(
        details, approvedAt = now, "BNK-made-up", closedAt = now)

fun richer(seller: Seller) =
    seller.copy(available = Money.ofCents(99_999_900))
```

The first makes a paid payout without ever calling `settle`. The second gives a seller just under a million dollars. The transition functions check every move that goes through them, and nothing forces a move to go through them. In `app-oop`, by contrast, the public constructor of `Payout` can only open one, and `markPaid` is the only method that makes it paid. On this invariant the mutable object from Chapter 1 is better defended than our immutable one. The balance is closer to a draw: it's a private field that only `reserve` and `release` can change once a seller has been loaded, but `release` accepts any number you hand it.

You can narrow the hole. Give the class a private or `internal` constructor and expose only the functions, as `Memo` does, and close the generated `copy` too, as in Chapter 8. The catch is that somebody has to rebuild a `Paid` from a database row, and in our code that is the mapper in `app-kotlin`, another module, which would need a door of its own. I decided that a service owned by one team, with one place that saves payouts, could live with public constructors and code review. With four teams calling into the same model, I'd decide differently.

That points to the general rule for when objects win. Brian Goetz, in [the 2022 article on data-oriented programming](https://www.infoq.com/articles/data-oriented-programming-java/) that we met in Chapter 5, writes that "OOP is at its best when it is defining and defending boundaries." He goes on to name maintenance, versioning, encapsulation, compilation, compatibility, and security boundaries. A connection pool is a good example. It owns mutable state that must never be seen half-changed, dozens of callers use it, and its implementation will be replaced under them. You want an object there, with private fields and few methods. The same goes for a library that you publish, and for the plug-ins of Chapter 5, where strangers add new variants and you would rather they implement an interface than edit your `when`.

It also holds in a domain, when all the facts are inside. If a rule says that a batch file for the bank may contain at most a hundred payouts and the total in its header must match, then the batch holds everything the rule needs. Make it a class that takes payouts one at a time and refuses the hundred-and-first. In functional style you'd write the same class with an `add` that returns a new batch. Either way the rule lives with the data, because that's where its facts are.

So when the two reviewers disagree, ask two questions. Where do the facts for this rule live? If they are all in one value, put the rule on that value. If they come from several places, write a function that takes them all. Then ask who could break the invariant without calling your code, and how much you mind. The first answer places the rule, and the second tells you how high to build the wall.

Goetz's own conclusion is calm about it: "The techniques of OOP and data-oriented programming are not at odds; they are different tools for different granularities and situations." The payout service uses both, sometimes in the same file.

## One step further: decisions as events

There's a version of this design that goes on from here, and you'll run into it as soon as you read about functional domain modeling. Our `settle` returns the new state. What if it returned what *happened*, and a second function worked out the new state from that?

Jérémie Chassaing calls the arrangement [a Decider](https://thinkbeforecoding.com/post/2021/12/17/functional-event-sourcing-decider). It has seven parts: types for commands, events, and states, an initial state, a `decide` function from a command and a state to a list of events, an `evolve` function from a state and an event to the next state, and an `isTerminal` test. I wrote a small one around our payout in `labs-kotlin/src/main/kotlin/fairground/labs/ch09/Decider.kt`, leaving out `isTerminal`. Its `decide` takes a command and the current state, with `null` for a payout that doesn't exist yet:

```kotlin
fun decide(
    command: Command, state: Payout?, now: Instant,
): Either<Refusal, List<Event>> =
    when (command) {
        // … Command.Request calls the decide you know …
        is Command.Approve if state is Payout.InReview ->
            listOf(Event.Approved(now)).right()
        // … Command.Reject in the same way …
        is Command.NoteSilence if state is Payout.Approved ->
            listOf(Event.BankSilent(now)).right()
        is Command.Settle if state is Payout.Approved ->
            listOf(eventFor(command.outcome, now)).right()
        else -> Refusal.NotNow(command, state).left()
    }
```

The `if` after each pattern is a guard condition, which Kotlin's `when` allows. Notice what has happened to the transition table: commands arrive as data, so an ill-timed one is refused at run time, and the compiler no longer rules it out. The other half is `evolve`:

```kotlin
/**
 * Where we are after one more event.
 * It never refuses: the event has happened.
 */
fun evolve(state: Payout?, event: Event): Payout = when (event) {
    is Event.Requested -> Payout.InReview(event.details)
    is Event.Approved -> approve(state as Payout.InReview, event.at)
    is Event.Rejected ->
        reject(state as Payout.InReview, event.reason, event.at)
    is Event.BankSilent -> state as Payout.Approved
    // … Paid and Failed call settle …
}
```

All the refusals are in `decide`; `evolve` just does the bookkeeping. The current state is then a fold over history, which is Chapter 4's `reduce` with a starting value: `history.fold(null, ::evolve)`. Running a $2,500.00 payout through review, a silent bank, and a second attempt gives this:

```text
--- fold the 4 events
Requested   2026-12-15T10:00:00Z  InReview
Approved    2026-12-15T10:10:00Z  Approved
BankSilent  2026-12-15T10:10:10Z  Approved
Paid        2026-12-15T10:11:10Z  Paid
```

The result equals, field for field, the payout you get by calling `approve` and `settle` directly. The history knows something the state doesn't: the bank went quiet for a while. If an auditor, a support tool, or a fraud model needs that, events are the natural place to keep it.

Our service doesn't take this road, and I want to be plain that functional programming doesn't require it. Chassaing makes a related point himself: you can write domain code as Deciders "and choose afterward which kind of persistence you want to use, if any." In our case nobody has asked for the history. The five states and their timestamps answer every question the business has put to us so far. Storing events would mean keeping old event formats readable for years, and it would make the monthly limit harder, since a sum over a seller's payouts would need a second, derived table or a replay. When a rule needs last month's *sequence* of events, I'd reopen the question.

## What a pure function can't know

We have found the rule a home. `decide` is easy to read, takes every fact it uses, and gives the same answer for the same arguments every time. That last property has an edge to it. The function answers the question it was asked, and it has no means of noticing that the question is out of date.

Go back to Ines, with $300.00 left under her limit. She clicks "Pay out $300.00" on her laptop and on her phone, two requests with two different ids. Each request handler reads her payouts for December and finds $4,700.00. Each calls `decide` with that number, and each gets `Approved`, because $4,700.00 plus $300.00 is $5,000.00, which is allowed. Both calls were right about the facts they were given. Together they have paid out $5,300.00 in a month with a $5,000.00 limit.

No amount of purity fixes this, and moving the rule onto `Seller` wouldn't either, because each request would load its own copy of the seller. The facts have to stay true from the moment they're read until the moment the result is saved, and only the thing that owns the facts can promise that. In our system it's Postgres. Chapter 12 makes the two requests stand in line.

### Key Points

- Put a rule where its facts are. If one value holds them all, the rule belongs on that value; if they come from several places, write a function that takes every fact as an argument.
- Separate types for states turn the transition table into parameter types, so an illegal move doesn't compile. The runtime check happens once, where the state is read.
- The anemic domain model is a problem of undefended invariants. Mutable beans have it; immutable values with checked construction mostly don't.
- Rich objects win at boundaries: private mutable state, many callers, published libraries. Public constructors on our payout states are a real gap that private constructors would narrow.
- A pure decision is only as good as its facts. Keeping them true until the save is the database's job.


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

I planted the mistake, and the function lives with the tests, in `core-kotlin/src/test/kotlin/fairground/domain/SeededDefects.kt`. You may have reviewed something like it, though. It multiplies by one percent, rounds half up with `BigDecimal` like a grown-up, and clamps to the minimum and maximum. And it passes its tests. Would you have thought to add a case for $58.50?

## The table comes first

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

Its weakness is that it contains what you thought of. The first test for `feeForV0` has three rows: $5.00 costs $0.50, $480.00 costs $4.80, $2,500.00 costs $20.00. One row for the minimum, one for the ordinary case, one for the cap. That's a respectable table, and all three pass.

## A property, and a thousand cases that found nothing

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

For this function we can go further still. Half a million amounts isn't many for a computer, and the function is pure, so we can try them all, which is where the 675 comes from:

```text
675 of 500,000 are wrong; the smallest:
  [58.50, 59.50, 60.50, 61.50, 70.50]
58.50: feeForV0 0.58, contract 0.59
```

When the input space is small enough to enumerate, enumerate it and skip the dice.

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

## Where properties come from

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

## Money is neither made nor lost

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

Amazon has taken this idea much further. The team behind ShardStore, a storage node in S3, [wrote small reference models](https://doi.org/10.1145/3477132.3483540) of its components (a hash map stands in for a log-structured merge tree) and checked the real Rust code against them with generated sequences of operations. The models amount to one percent of the size of the implementation; with the test harnesses, the validation code is 13 percent of the codebase. The team reports that its lightweight formal methods as a whole, which also included model checking, kept 16 issues from reaching production. The version you can try next week is a repository interface tested against an in-memory `Map`.

## What it costs and what we know

The evidence for property-based testing is encouraging and thinner than its fans suggest. In the Jane Street interviews, 10 of the 30 said it had found bugs that other methods missed. Those are experienced users at one company who like the technique, and the count is of people who brought it up. A [2025 study of Python projects](https://doi.org/10.1145/3764068) planted artificial faults in 40 codebases and found that the average property-based test caught about 50 times as many as the average unit test. That compares one test with one test. The many inputs explain less of it than you'd guess, since over half of the faults found were found on the first input. The authors themselves call the association weak, and they didn't measure the effort involved. I looked for a randomized experiment and didn't find one.

The costs are easier to see. In the same interviews, 16 of 30 said that writing specifications slowed them down. Generators are code: ours is 83 lines, more than the 60 lines of rules it helps to test. It has to change when the domain does, and it has blind spots of its own. `anyInstant` produces microseconds because that's as fine as a Postgres `timestamptz` gets. That's sensible, and it also means that none of these tests will ever tell you what happens to a finer timestamp. Whatever your generator can't produce, you haven't tested, and nothing in the output will say so.

I reach for a property when the input space is large and the rule is short to state: money, parsing, encoding, date arithmetic, anything with a conservation law. I don't bother for code that mostly passes data along, or when the only property I can think of repeats the implementation line for line. An `if` with four cases needs four examples.

In CI, let the seed vary. A fixed one keeps the output of this book stable, but a changing one means that each build is a fresh thousand cases, and when one fails, Kotest prints the seed so that you can replay it.

## The failure you keep

We found one real input in this chapter, $58.50. It took a random search, a better shrinker, and some arithmetic to get it. It would be a pity to leave the next discovery of it to luck.

```kotlin
test("the amount that caught feeForV0") {
    feeFor(usd("58.50")) shouldBe usd("0.59")
}
```

That is an ordinary example test, one line long, and it now sits above the properties in `FeeProperties.kt`. It runs every time, whatever the seed. The search found the case, and the table remembers it. Do the same with the next counterexample you get. After a year, that part of the table will be a list of everything your team didn't think of.


# Chapter 11. A Pure Core in a Spring Shell

At the end of Chapter 10 the rules had survived a thousand random sequences of moves without losing a cent. They had also never paid anybody. `decide` can say that Tomas Okafor's $480.00 is approved, and then the value it returns sits on the heap until the garbage collector comes for it. No row is written and no bank is called, because a function that did those things wouldn't be the function we tested.

Somebody has to carry the request the rest of the way. It has to look up the seller, add up the month, ask `decide`, store the answer, talk to the bank, and tell the client what happened. How do you write that part without letting it swallow the rules again?

## One request, read from top to bottom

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

## Dependencies stay where they were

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

If you kept the piece of paper from Chapter 2, get it out now. The hidden inputs on your list are what your shell has to gather before it calls the function you drew the line around, and the hidden outputs, exceptions aside, are what it has to save or send afterward.

The same split gives you a working test for what belongs where. If a rule seems to need a repository, ask what it wants *from* the repository, and pass that. The monthly limit wanted a sum. A fraud rule might want the last ten payouts, and a list of ten payouts is a fine argument. When the answer is "it depends on what the first query returns," the rule is really two decisions with a lookup between them.

What about polymorphism, the other thing we inject for? If Fairground had different fee schedules per country, you could pass `feeFor` itself as a function, as in Chapter 4, or pass the schedule as data. An interface with one production implementation and one mock hardly counts as polymorphism. The app has exactly two interfaces that exist to be implemented twice, `PayoutStore` and `BankClient`, and both stand for something outside the process that we have good reason to fake.

The build enforces the direction. `app-kotlin` depends on `core-kotlin`, whose only library is `arrow-core`. If somebody tries to annotate `decide` with `@Transactional`, it won't compile, because the core has never heard of Spring. In a single-module project an ArchUnit rule or a sharp-eyed reviewer can do that job, but a module boundary doesn't take vacations.

## Five states, one table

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

"Same value" is `==` on data classes, all fields included. Think about the second half before your next rolling deployment. For a while, old instances will read rows that new instances wrote. Failing loudly is what I want for a payout, but it has to be planned for: teach every instance to read the new status first, and only then deploy the code that writes it.

`JdbcPayoutStore` around this mapper is plain work, a method per query. One of the shortest, `lockSeller`, does more than its size suggests, and we'll read it in Chapter 12.

## Refusals become HTTP in one place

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

## Measured against `app-oop`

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

Expect this pressure to continue. The next feature will arrive with a deadline, and the workflow will already have the seller, the clock, and the store in scope, so an extra `if` there costs one line, while the core wants a parameter, a refusal, and a test. Each time, the shell is the shortest path. What helps is a habit in review: when a diff to the shell contains a comparison, ask whose decision it is.

## The balance

Gained: rules that can be read in one file, tested with plain values, and changed with the compiler listing the places that must follow.

Added: a second model of a payout, a mapper that keeps the two in step, and a shell that has to be watched.

For the payout service I think that's a good trade, and it gets better with each rule. But one line in `RequestPayout` has been carrying more weight than I let on. We return a refusal as a value from inside a transaction, just as the broken service in Chapter 1 did, and that service committed.


# Chapter 12. The Transaction Doesn't Read Your Return Value

Here is the opening scene of this book, boiled down to two lines.

```text
HTTP 409  monthly-limit-exceeded, used 4700.00, requested 480.00
S-1001 available: 1240.00 before, 760.00 after
```

Ines Moreau Ceramics was refused a payout and lost $480.00 of balance anyway. Chapter 1 left that service broken and put the exceptions back. Since then we have rebuilt the rules as pure functions and given them a Spring shell, and the shell now returns a `Left` for every refusal. So before this design goes anywhere near production, we need to know exactly what happened to that money, and why it won't happen again.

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

Your method can end in two ways, and the proxy has one branch for each. If an exception comes out, the proxy consults its rollback rules. If a value comes out, it commits. By default no code on that second path asks whether the value means "refused," because nothing in Spring knows that an `Either.Left` is a refusal. To the proxy, a `Left` holding `MonthlyLimitExceeded` is an object, like a `List` or a `String`.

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

The app avoids the question by being strict about what goes on which side. A `Left` means the request was refused and there is nothing to record. A payout that the bank declines is a different matter: it happened, it has a row, and the seller can see it. So `settle` returns a `Payout.Failed`, an ordinary value, and the transaction that stores it uses `tx.execute` and commits. If you do need a record of refusals, write it in a transaction of its own after the first one has ended, or change your mind about the type and return a `Right` that says "recorded as refused." Don't teach the helper to guess.

One more thing will bite you if you nest these. By default a second `template.execute` inside the first joins the transaction that is already running. If the inner block returns a `Left` and the outer code shrugs and carries on to a `Right`, the shared transaction has already been marked rollback-only, and Spring reports that at the outer commit with an `UnexpectedRollbackException`. The app sidesteps it by opening transactions only in workflows, never in the store.

## Decide first, write second

There's a better protection than the helper, and we have been building it since Chapter 2. Look again at the order inside `RequestPayout.open`.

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

## Two requests, one set of facts

So far one request has been alone in the database. Chapter 9 ended with Ines asking for her last $300.00 twice at the same moment, from her laptop and from her phone. `decide` is correct and well tested, and it will be handed the same numbers both times.

I forced the collision. `E12b.kt` wraps the store so that each request waits after its reads, for up to half a second, until the other one has read too. In the runs marked "no lock" it also removes the row lock.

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

No change to `decide` can fix this. It answers a question about the values it receives, and the values were out of date. The repair belongs to the shell, in the read that comes first. This is `lockSeller` from `JdbcPayoutStore.kt`.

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

The same lock settles a more common collision, one payout sent twice. That's a double click, or a client that timed out and tried again while the first attempt was still running.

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

The bank is slow, so it stays outside. `RequestPayout` commits the approved payout, lets the lock go, and only then calls `sendPayout`. If the call were inside, one silent bank would hold a database connection and a row lock for as long as the bank took, and a rollback after it couldn't fetch the money back anyway. In this code the mistake doesn't even compile. The bank's `send` is a `suspend` function, and the block that `tx.either` accepts is an ordinary function.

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

Harbor, the company from the end of Chapter 1's list of four, makes software for clinical trials and wrote an [unusually candid post](https://runharbor.com/blog/2025-11-24-why-we-dont-use-effect-ts) about this in November 2025. They write TypeScript in a functional style and tried a small `Result` library called neverthrow. Their database library rolled back only on uncaught errors, their error collector captured only uncaught errors, and their authentication library wanted errors passed to a callback. "By returning a `Result`, we break these assumptions, and pay the price in boilerplate," Nathan Leung wrote, and the team ended the experiment. He also says plainly how far that evidence reaches: "We ran a small experiment with a related library and extrapolated some conclusions." They never adopted Effect, so this isn't an account of leaving it.

I read it as a fair bill for something we are doing too. Our own bill is small because the values live in a small area. Refusals travel from `decide` to the controller, which turns them into problem responses, and in between there is one transaction helper. A refusal is a normal day at work, so an error collector *should* ignore it. The failures an operator wants to hear about are still exceptions. When a codebase puts everything in an `Either`, including the lost database connection, each of those neighbors needs its own translation, and one of them will be missed.

So before you introduce typed errors in an existing service, walk around it once. For each annotation and each filter, ask what it does when the method returns normally with a refusal inside. Most answers will be "nothing, and that's right."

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


# Chapter 13. Six Promises to a Slow Bank

You have just asked the bank to send Tomas Okafor $475.20. The payout is stored, the balance is reduced, the transaction has committed. Two seconds have gone by and the bank hasn't said anything. The connection is open. Somewhere a thread, or something cheaper than a thread, is waiting.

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

Read the signature with money in mind. A decline is on the *right*. It's an answer, we can act on it, and asking again would be rude. On the left there is only ignorance: a timeout, a dropped connection, a 503, a body we couldn't parse. The temptation is to treat that as failure, mark the payout `FAILED`, and give Tomas his $480.00 back. If the transfer did go through, he now has it twice.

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

There's a trap one step further in. `withTimeout` reports that time is up by throwing `TimeoutCancellationException`, which is a subclass of `CancellationException`. Put that together with the previous section.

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

You may wonder whether real teams get this wrong. A [study of seven open source Kotlin repositories](https://doi.org/10.4230/LIPIcs.ECOOP.2024.8), presented at ECOOP in 2024, reviewed 1,353 commits and collected 55 coroutine-related bugs, with faulty exception handling among the causes. That's a collection, not a rate, and one of the authors works at JetBrains. It does show that people who write coroutines for a living trip here.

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

With the leaky client, four abandoned payouts shut out everybody else until the bank expires the sessions. In the app's version, `install` takes two functions, one to open and one to close, and `resourceScope` runs the second however the block ends: a value, a `Left`, an exception, a cancellation. Notice also that `transfers` is 4 in both runs. The bank had already sent the money when we gave up, and no cleanup on our side brings it back. That's one more reason to leave those payouts `Approved`.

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
```

`record` is the function you read in Chapter 11. It locks the seller, reads the payout again, and hands back a payout that somebody else has closed in the meantime, thanks to one line: `if (current !is Payout.Approved) return current`.

When there is no answer, `invoke` logs a line and returns the payout unchanged. I scripted `down` four times to see it from outside.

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

The gaps are the pauses of 100, 200 and 400 milliseconds plus the bank's own reply time. The seller gets a truthful record: approved, money reserved, outcome unknown. Something has to finish the story later, and `ResendStuck` does. It starts again thirty seconds after its last run ended.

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

The sweep leaves the young one alone for a reason. Its first attempt may still be running, and at twelve seconds in the worst case that attempt is long over by the time a minute has passed.

The sweep does more than retry. It's the recovery path for every crash between our two transactions. Follow the workflow and stop the process at each point.

| If we stop after… | the row says | and the sweep |
|---|---|---|
| transaction 1 commits | `APPROVED` | sends it for the first time |
| the bank accepts | `APPROVED` | repeats the key, gets the first reference, stores `PAID` |
| the bank declines | `APPROVED` | repeats the key, gets the refusal, refunds |
| transaction 2 commits | `PAID` or `FAILED` | does nothing |

Before the first commit there is no row, and the seller's client asks again with the same `payoutId`. After it, the row by itself holds enough to finish the job. That's why the payout is stored *before* the bank is called.

A sweep brings its own race, since two senders may now hold the same payout: a sweep on each of two instances, or a sweep and a first attempt that has been paused for a minute. The key keeps the bank from paying twice. On our side, `record` locks the seller and reads the payout again before it changes anything. Whoever comes second finds a payout that is no longer `Approved` and returns it untouched, so a declined payout is refunded once.

### What can still go wrong

I went through the finished code looking for holes, and there are some. They are still in the companion code.

The first is the age of the key. Our safety rests on the bank's memory, and banks forget. Stripe, for example, documents for its v1 API that it [removes keys once they are at least 24 hours old](https://docs.stripe.com/api/idempotent_requests) and treats a reused key as a new request from then on. If the bank took a transfer, never managed to tell us, and either side then stayed down for longer than the bank keeps keys, our sweep would pay a second time. A production version should stop resending well before that age and hand the payout to a person.

The second I found by running it. If `sendPayout` *throws* for one payout, because of a bug or a seller's row it can't read, `parMap` cancels the others and the whole sweep ends. I put a payout that always threw at the front of the queue, followed by five healthy ones. Two sweeps settled none of them. Bank trouble doesn't do this, since that is a `Left`, but one poisonous row can hold up everyone behind it. Catch exceptions per payout, let cancellation through, and raise an alert. A *payout* row we can't read is worse still: it breaks the query that builds the list, before there is anything to catch per payout.

The rest are smaller. If the answer to "open a session" gets lost or arrives after our two seconds, there is a session whose id we never learned, and it leaks until the bank expires it. So does one whose close fails, since we ask once and ignore the reply, or whose owner is killed before it can ask. The limit of three applies to one sweep in one instance, so two instances and live traffic can still exceed four. The extra ones get a 429 and wait for the next sweep. And if a cancellation arrives during a JDBC call, that block runs to its end and commits before the coroutine stops, which does no harm here. Finally, a payout approved by a reviewer goes to the bank without a second look at the seller's status, so a seller suspended in the meantime is still paid.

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


# Chapter 14. An Effect Type in Forty Lines

When a backend engineer hears "effect," the word that comes to mind is "side effect": the row that got written, the email that got sent, the thing a function did besides returning. It's a word about the past. Then you open the documentation of ZIO, or of the TypeScript library that is simply called Effect, and the word is on every page with nearly the opposite meaning. There an effect is something that has not happened. It's a value that describes some work, and you can hold it, pass it around and combine it with others for as long as you like, and nothing will happen until somebody runs it.

ZIO's documentation puts it bluntly: "[ZIO values do not actually do anything](https://zio.dev/reference/core/zio/); they are just values that model or describe effectful interactions." It's fair to ask what use a value is that does nothing. The quickest answer I know is to build one. We'll need about forty lines of Kotlin, and by the end the payout workflow will run on them.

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

A future is a receipt for work already under way. By the time you hold it, the request has gone to the bank. (A coroutine can be told to start lazily, but even then it runs once, and a second `await` gets the same result.) You can wait for the answer, but if the answer is bad there is nothing in your hand to try *again*. A retry needs the instructions, and a future doesn't carry them. The streams of Chapter 4 did, but each of those could be used only once, and a `Plan` can be run as often as you like.

For the same reason, `retryEither { … }` in Chapter 13 took a lambda instead of a result. A lambda is work that hasn't happened, so in a small way we have been using effects all along. What a bare lambda lacks is everything else: it doesn't say how it can fail or what it needs, and it has no operations of its own. Let's give it some.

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

That's enough for the definition we need for the rest of the book. An **effect** is a value that describes work waiting to be run. Whatever runs it is called a **runtime**, and a library that supplies such a type along with a good runtime is usually called an **effect system**.

## Version 1: what the work needs

Our first version tells callers what can go wrong and what comes out. It's silent about what goes in. A plan that saves a payout would have to capture a store in its lambda, and you couldn't tell from the type.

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

The file has 43 lines, 35 if you don't count the blank ones. Three letters now describe any piece of work: `Plan<R, E, A>` needs an `R`, may fail with an `E`, and otherwise produces an `A`. Hold on to that sentence. With other punctuation, and once in another order, it will get you through the signatures of the next three chapters.

The `in` and `out` are what makes the letters pleasant to use. A plan that fails with `Nothing` can't fail and fits wherever a failing one is expected. A plan that needs `Any?` needs nothing in particular and fits everywhere too. Those same markers are the reason operators like `flatMap` are extension functions: a member `flatMap` would have to accept a function that hands back a plan with our `E` in it, and Kotlin won't let a class take in a type it has promised only to give out.

Now look at `retry`, because it answers the question of what such a value is good for. It's two lines long and contains no loop, no variable that changes and no special support from anywhere. It says: this plan, and if it fails, this plan again with one fewer try left. It can say "this plan again" because `this` is the instructions. `bracket` is the same kind of thing. It's an ordinary function that takes three plans, to open, to close and to use, and returns one plan that always closes. Retrying and cleaning up used to be things we did *around* a call. Here they are functions from plans to plans, and they fit together because they all speak the same type.

This is an old idea in functional programming. Simon Peyton Jones, writing about how Haskell talks to the outside world, described an approach "[in which actions are first class values](https://simon.peytonjones.org/assets/pdfs/tackling-awkward-squad.pdf)." First-class values are things you can store, pass and return, and the operators above do exactly that with actions.

### The payout workflow, described

`plan/src/main/kotlin/fairground/plan/v1/PayoutWorkflow.kt` puts the workflow of Chapters 11 to 13 on top of this. It's a study model: the store is a map in memory, with no transactions and no locks. The rules are the real ones. `decide` and `settle` come from the same core as before and have never heard of `Plan`.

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

`Shop` is the environment for the whole thing, and `HasStore` and `HasBank` are the two interfaces it implements. A step that needs only `HasBank` fits into a workflow that is given a `Shop`. A step that needs something `Shop` doesn't have will not compile there. I had to declare `Shop` by hand, because Kotlin has no type that says "both of these." The nearest thing is a type parameter with two bounds in a `where` clause, repeated on every function that needs it. Remember that when you see what ZIO does with an `&`.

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

The results were the same for both styles. In version 1, `run` on the last plan calls `run` on the one before it, and so on back to the beginning, or forward to the end. Each step costs a few stack frames, and at the deepest point all of them are in use at once: before the first addition in one style, at the last addition in the other. A payout has five steps, so who cares? You would, once somebody writes a consumer that processes messages by calling itself at the end of each one. It would run well until the stack was full and then die, as the recursive sums in Chapter 4 did.

What went wrong is that a version 1 plan is opaque. It's one function that contains other functions, and all you can do with a function is call it. Version 2 (`v2/Plan.kt`) keeps the same operators and writes each step down as data.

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

It's a loop with a list. If the current step is waiting for another, put it on the list and go to the one it waits for. If the current step is real work, do it, and take the result to `resume`, which walks back through the list to find who wanted it.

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

Follow a tiny plan, `Plan.succeed(1).flatMap { Plan.succeed(it + 1) }`. The loop meets a `FlatMap`, puts it on the list, and turns to its `first`. That is `Work`, which gives 1. `resume` takes the `FlatMap` off the list and calls its function, which returns a second `Work`. That gives 2, the list is empty, and 2 is returned. The pending work was in a list on the heap the whole time, and the stack stayed flat. That's why a hundred thousand steps are no trouble, for chains of `flatMap` at least, which is what I tested.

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

All of those belong in the loop, and *that* is where a library earns its place. Since every step passes through the interpreter, the interpreter is a natural place to check between steps whether somebody has asked us to stop, to park work that is waiting, and to run the finalizers when a plan is abandoned halfway. Doing this correctly on many threads is hard. Please don't ship ours. It's a model for understanding the next chapters, and in a Kotlin service I would stay with the style of Chapters 11 to 13.

I should also say what I couldn't find. I looked for studies that measure whether effect systems make teams faster or their software more reliable, and found none for ZIO, Effect or Cats Effect. The arguments in the rest of this book are about design, and you can judge them by reading the code.

## Where did my stack trace go?

There's a price, and we can already measure it with our own loop. Take a bug: nobody checked the balance, and $480.00 is reserved from an account with $60.00. `Money` refuses to go negative and throws. The code has three functions, `requestPayout`, which calls `openPayout`, which calls `reserveBalance`. First as plain Kotlin functions, with packages shortened:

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

Pure functions have no such trouble at any version. That's one more argument for keeping rules like `decide` out of any effect type, as we did here without changing a line of the core.

## One and a half boxes left

Count the table above: four promises carried, one half carried, one not at all. The first four came almost free with the decision to describe work before doing it. The remaining box and a half, time limits and cancellation, need a runtime that can wait, interrupt and clean up across threads.

ZIO is such a runtime, for Scala. Its central type has three parameters, in the order `R`, `E`, `A`, and you can now say what each one is for.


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

If your answers were "a store and a bank," "with a `PayoutRefused`," and "no," you can already read the most important line of a ZIO program. The rest is notation, and there is less of it than you may fear.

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

Type arguments go in square brackets, and `A => B` is the type of a function from `A` to `B`. The last expression of a block is its value, so `return` hardly ever appears. `object` holds what Java would make static, and a `trait` is an interface. An `Option` is either `Some(x)` or `None`. A pattern can take a value apart, as `Some(x)` does, or a pair, `(a, b)`; it may carry a condition after `if`, and `_` in it means "anything." Braces that begin with `case` are a function that matches on its argument. A method may take its arguments in two sets of parentheses, usually so that the last one can be a block. A string needs an `s` in front before `$name` works in it. I have written the code with braces, because that looks most like Java and Kotlin; you will also meet Scala 3 code that uses indentation instead, and it means the same.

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

The four rules, in the same order, and the first `Left` ends the chain. Nothing in the `domain` package imports ZIO. We have now written this function in Java, Kotlin and Scala, and it has been the same function each time. If you only wanted to know what Fairground's rules are, you could stop reading the Scala service at the edge of that package. I'd approach any inherited ZIO codebase the same way: find the part that has no `ZIO` in its types and read it first.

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

The `Future` said hello once, when it was made. The `ZIO` value was silent until it was run and said hello each time. Our forty-line type behaves the same way, and most of what you learned about `Plan` carries over under another name.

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

`run` is a value, a description of the entire application: serve HTTP, sweep in the background, and here is what those two need. (`*>` means "and then," keeping the second result.) `ZIOAppDefault` supplies the `main` method that hands the description to the runtime. Everything else in the module builds values, and if you are looking for the place where side effects start, this is it.

### Reading the shorter names

You won't often see all three parameters in a signature, because ZIO has aliases for the common cases.

| Alias | Long form | In words |
|---|---|---|
| `UIO[A]` | `ZIO[Any, Nothing, A]` | needs nothing, can't fail |
| `URIO[R, A]` | `ZIO[R, Nothing, A]` | needs an `R`, can't fail |
| `IO[E, A]` | `ZIO[Any, E, A]` | needs nothing, may fail with `E` |
| `Task[A]` | `ZIO[Any, Throwable, A]` | may fail with any exception |

`Any` as a requirement reads oddly at first. A step that is satisfied with any environment whatsoever needs nothing from it, which is what `Any?` meant in `Plan`. And `Nothing` in the middle is a type with no values, so an error of that type can never be produced.

`Task` is the one to be suspicious of. "May fail with any `Throwable`" is hardly more than you know about a Java method before you have read it. If a whole codebase is written in `Task`, its authors use ZIO for concurrency and have left typed errors alone. That's a legitimate choice, but it tells you how much to expect from the signatures.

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

The last two lines of the output are the ones to remember when you review ZIO code. The bug threw an `IllegalArgumentException`. The type of that effect was `IO[PayoutRefused, Money]`, which doesn't mention the exception, and `catchAll` let it through. ZIO calls this a *defect* and says that the effect *died*, as opposed to *failed*. It's the same line we drew in Chapter 6, now drawn by the library: typed errors are in `E`, and a bug travels separately, past every handler for typed errors. The operators that do see it mostly have `Defect` or `Cause` in their names.

This also means that `UIO` promises less than it seems to. "Can't fail" is short for "has no expected failure." It can still die of a bug or of a lost database connection, and it can still be told to stop, which is a third way to end that Chapter 16 takes up.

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

To run such a value, something has to take the requirement away. In `Main`, `provide` did that. It accepts *layers*, recipes for building services, and Chapter 16 looks at those. For now I want to show you what happens when one is missing. This is `app-zio/src/broken/ForgotTheBank.scala`.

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

The lines match one to one. The pure call in the middle is identical, and `ZIO.fromEither(…)` stands where `.bind()` stood. What has changed is how each line is joined to the next. In Kotlin, a semicolon you can't see joins them, and `store.insert(opened)` does its work when control reaches it. In Scala, `tx.insert(opened)` returns a description, and the arrow puts it in the chain. Leave out the arrow, write `tx.insert(opened)` on a line by itself in an ordinary block, and the program compiles and never inserts anything. (The compiler flag `-Wnonunit-statement` warns about it. It's off by default.) Kotlin has no such trap in this place. In effect code it's the first thing I look for when a step seems to have been skipped.

There's one improvement I'd copy back to Kotlin if I could do it cheaply. Look at where `tx` comes from. `PayoutStore` has a single method, and the queries belong to a different interface.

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

I should admit two small differences between the versions, since I've put them next to each other. The Kotlin workflow returns a `Receipt`, which says whether this request created the payout. The Scala one returns only the `Payout`, so its HTTP handler has to look the id up beforehand to choose between 200 and 201. If two identical requests arrive at the same moment, both may get the status code of a new payout. There will still be only one, but the Kotlin signature is the better one. And the Scala version reads the clock before it opens the transaction, while the Kotlin one reads it after it has the lock, which could matter to a request that waits for a lock across midnight on the last day of a month. Neither has anything to do with effect systems. When you compare two versions of anything, some of what you see is just two afternoons.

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

Chapter 15 ended with a promise that a runtime can run our description "with care." This isn't an encouraging start. It isn't a bug either, and once you can explain that second line, you'll understand most of what the ZIO runtime does for you, and where it leaves off.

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

You can disagree with that waiting, but there is a reason for it. The [documentation comment on `timeout`](https://github.com/zio/zio/blob/v2.1.28/core/shared/src/main/scala/zio/ZIO.scala) warns that it "will not itself return until the underlying effect is actually interrupted" and says that this "leads to more predictable resource utilization." If the caller were let go at once, it might retry, and there would be two copies of the call at work. After a bad minute there could be hundreds, all abandoned and all still holding a connection.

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

`disconnect` lets the caller go on time and leaves the call running in the background until it finishes. Once, that does little harm. In a loop it's dangerous. `attemptBlockingInterrupt` does more: when the fiber is interrupted, it interrupts the *thread*, with the plain old `Thread.interrupt()` that Java has always had. `Thread.sleep` listens to that, and so does the JDK's `HttpClient.send`, which is why the bank client in this service uses it and stopped within a few milliseconds above.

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

You know this machine. It's the Spring container, moved to compile time. The comparison cuts both ways. A missing layer is a compile error, as we saw, and so is a cycle. A layer nobody uses earns a warning. There's no scanning and no annotation, and everything the program is built from stands in one list that you can read. Against that, Spring Boot reads your configuration files, gives you a connection pool, health checks, metrics and a page of documentation for each. Our `dataSource` opens a new connection for each transaction, with a comment that a service with real traffic would put a pool there. Someone has to. And the compiler's certainty covers types only. If the password is wrong, everything compiles, and here the JPA application from Chapter 1 does better than ours. Hibernate connects while the application is starting, so it refuses to start. Our service starts, and fails at its first transaction.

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

There's one more thing you can do with a description of waiting, which is not to wait. `patiently` takes up to 8.7 seconds when the bank is silent. A unit test that sleeps for 8.7 seconds will be deleted by somebody in the second month. ZIO's test kit replaces the clock.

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

The box and a half we had left after Chapter 14, time limits and cancellation, are filled, and all six promises now travel in one value. This combination is what makes people speak of an effect *system*. Each of the pieces exists elsewhere. What you get here is that they were designed together: you can put a timeout around a retry around a resource, and the cleanup still runs when the timeout fires.

The right-hand column deserves the same attention. It contains the bank's idempotency key, the order of commit and call, the meaning of a crash in one payout, and the driver that doesn't hear. Those are the decisions that cost Fairground money when they go wrong, and none of them moved into the library. The code that handles a failure still has to be the right code.

### Key Points

- A timeout works by interrupting, and interruption takes effect between steps. A blocking call must listen to thread interrupts, or your time limit will be late.
- Interruption, defects and typed failures are separate. `catchAll` and `retry` see only the last, so they can't swallow a request to stop, and they won't rescue you from a bug.
- `Scope` and `acquireReleaseExit` run the cleanup for every ending, which turns a transaction into "commit on success, otherwise roll back."
- A defect in one parallel task stops its siblings. When the tasks are independent, handle defects per task.
- Layers move wiring errors to compile time. They say nothing about configuration, pools, or whether the bank keeps its keys.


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

The declaration is odd to look at, and I would learn it as an idiom. TypeScript's interfaces are gone at run time, so there must be something real for the runtime to look up, and the class and the string are there for that. Spring solves the same problem with `Class` objects and bean names. After that, `yield* BankClient` asks for the service and adds `BankClient` to the requirements, and a `Layer` supplies it.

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

`text` is a small helper of ours for "a string that must match this pattern, or else this code." What you get by decoding a `PayoutBody` has a `PayoutId`, a `Money` and a `Memo` in it, so this is parsing in the sense of Chapter 8, and the unchecked strings stop at this file. By default, decoding stops at the first problem. An option collects them all, and I asked for both.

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

So ruby14 is right. You can put it in one handler, and the service gives the same thirteen answers as the other three. (It also shares the two small differences I admitted for the Scala version in Chapter 15: two identical requests arriving together may both get the status code of a new payout, and the clock is read before the transaction starts.) The people who say it spreads have a point as well. `store.ts` returns effects and `bank.ts` returns effects, so an older handler that wants to use the same store must call `runPromise` or get a second store. Within an application, whatever is used by effect code tends to become effect code.

And there is a price at the bottom edge, where it meets libraries that don't know it. "[The moment you hit a library that doesn't speak Effect, you're writing adapters, and those adapters become the most fragile part of your codebase](https://www.reddit.com/r/typescript/comments/1rp2b5b/rustlike_error_handling_in_typescript/oak9ycq/)," wrote AffectionateMath1251 on Reddit in March 2026. I wrote two, for `pg` and for `fetch`, and I'd sign that. The adapter for `pg` has to know that the driver runs one statement at a time, that a failed `rollback` means the connection must be destroyed, and that a lost idle connection crashes the Node process unless somebody listens for the event. The compiler had no view on any of it. When I review an Effect codebase, I start with the files that contain `tryPromise` and `Effect.promise`.

One more habit belongs at this border. Chapter 14 showed that Effect's error reports named our functions only when they had been wrapped in `Effect.fn` with a name. This service uses plain `Effect.gen`, so a defect in it comes back without them. If you adopt Effect, use `Effect.fn` from the first day for every function that deserves a line in a stack trace.

Some things need hardly any adapting. The core returns its own `Result`, and the bridge is a function of four lines.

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

It stops being comfortable when the pieces have to work together. Our `send` needs a limit for each attempt, another for all of them, a session that is closed when either limit fires, and a caller who may give up at any moment. With promises, each of those is a signal or a `finally` that you connect by hand to the others, and forgetting a connection produces no error. At that point I'd begin to consider the library. Kotlin developers get there later, since their coroutines already tie these things together.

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


# Chapter 18. What to Keep, What to Leave

You have four payout services in front of you, and they give the same thirteen answers. Which one would you deploy on Monday?

I would deploy the first, the Spring and JPA one. It's correct, it's the shortest, and any Java developer you hire can read it on the day they arrive. Then, over the following weeks, I'd move a few things from the second one into it. If the team wrote Kotlin and expected the rules to keep growing, I'd start from the second. The third and fourth I'd deploy only for a team that had asked itself some questions first, and most of this chapter is about those questions.

That may sound like a poor return on four chapters about effect systems. I don't think it is. When a colleague says "we should use ZIO" or "we should use Effect," you can now ask what for, and understand the answer.

## Don't virtual threads settle it?

You will hear that they do. For years the usual reason to accept a wrapper type like `Future` or `ZIO` in a JVM service was that threads were expensive, so blocking one was a waste. Since JDK 21 there are virtual threads, which are cheap to block. I made 1,000 blocking calls of 200 milliseconds each, first with a pool of 200 threads and then with a virtual thread for each call. The pool took about 1,100 milliseconds, just over the full second that the arithmetic demands. The virtual threads took under 300. The code in both cases was ordinary blocking Java, and only the executor was different.

John De Goes, who created ZIO, saw it coming. In [a discussion among Scala developers](https://contributors.scala-lang.org/t/impact-of-loom-on-functional-effects/5821) in July 2022, before virtual threads were final, he wrote: "If you were using a functional effect system (or Future) purely for async programming, then after Loom arrives, there is no need to use a functional effect system anymore." Coming from him, I'd take that at its word. If waiting cheaply was all you wanted, you're done: turn on virtual threads and keep your code. Just remember that the pool of 200 was also a limit. Without it, nothing stops a thousand requests from reaching for your database connections or the bank's sessions at once, so set those limits yourself.

He went on to say what he thought his users were there for: "compositional timeouts, races, parallelism," resource safety when things run concurrently, typed errors, and context. That list should look familiar. It's most of our six promises.

A few weeks later Adam Warski of SoftwareMill published [a comparison](https://softwaremill.com/implementing-raft-using-project-loom/) in which he had built the same consensus algorithm, Raft, once with ZIO and once with the preview of virtual threads. "Loom has the upper hand when it comes to syntax familiarity and simpler types (no viral Future / IO wrappers)," he concluded. "ZIO, on the other hand, wins in its interruption implementation, testing capabilities, and uniformity." His company later released a library for the direct style, so he has a stake too, though in 2022 he gave points to both sides. On concurrency itself, as far as his project had used it, he found no significant differences.

Here is the comparison for our service. Each cell is something we've done or run into in the earlier chapters.

| Promise | Java 25, virtual threads | Kotlin coroutines, Arrow | ZIO, Effect |
|---|---|---|---|
| Sequencing | statements | statements, `bind()` | `for`, `yield*` |
| Typed errors | sealed results, by hand | `Either` | in the type |
| Dependencies | constructor | constructor | in the type |
| Time and retries | client timeouts, a loop | `withTimeoutOrNull`, `Schedule`, virtual time | `timeout`, `retry`, test clock |
| Cancellation | thread interrupts | built in, can be swallowed | built in, kept apart from errors |
| Resources | `try`-with-resources | `resourceScope` | `Scope` |

Every row has an entry in every column. Any of the three could run Fairground. One limit is common to all three: none of them can stop a call that doesn't listen. A JDBC query on an ordinary thread is one. On a virtual thread it does stop, as we saw in Chapter 16, but it takes the connection with it. What changes from left to right is how much is checked for you and how well the pieces fit together, and also how much of your code has to be written in the library's terms.

The Java column has a gap in the cancellation row, which is due to be filled. *Structured concurrency*, the API that ties child tasks to their parent the way coroutine scopes do, is a preview feature in JDK 25, 26 and 27, and as of December 2026 it's [scheduled to become final in JDK 28](https://openjdk.org/jeps/543), due in March 2027. If your service fans out to five suppliers and must stop the other four when one fails, that release matters more to you than any library in this book.

And the middle column is where I'd expect many Kotlin readers to stop. Coroutines already give you time limits, cancellation and scopes. Arrow adds errors and retries. You lose requirements in the type, and you must remember not to swallow a `CancellationException`. For a payout service with one slow neighbor, I find that a fair deal.

## The bill

The functional versions are longer. Here are all four, without blank lines, comments and imports, and without the file `ReviewPayout.kt`, for a feature that only the Kotlin one has.

| Part | Spring, JPA | Kotlin, Arrow | ZIO | Effect |
|---|---|---|---|---|
| Rules | 172 | 156 | 181 | 188 |
| Workflow | 117 | 105 | 118 | 96 |
| Database | 21 | 204 | 169 | 207 |
| Bank | 77 | 105 | 68 | 88 |
| HTTP | 110 | 110 | 82 | 176 |
| Wiring | 17 | 19 | 22 | 27 |
| Total | 514 | 699 | 640 | 782 |

If somebody sold you functional programming with the promise of less code, this table is the answer. We wrote between 126 and 268 more lines to get the same responses.

The database row holds the explanation, and Chapter 11 already gave it for Kotlin: we left JPA, so the SQL and the mapping are ours. Take that row away and the four stand at 493, 495, 471 and 575, with the Effect version carrying an HTTP server that the others get from a framework or a library. So neither the pure core nor the effect types changed the size of the rules or the workflow by much, in either direction. Line counts say nothing about quality, but somebody will maintain those 150 to 190 extra lines of SQL and mapping, so take them on knowingly. You can also keep JPA and do most of what follows.

You may have expected speed to be on the bill. I timed one decision in several wrappings, in nanoseconds.

| | Accepted | Refused |
|---|---|---|
| Exceptions | 9 | 627 |
| Exceptions, 100 calls deeper | — | 6,883 |
| `Result` | 10 | 2 |
| ZIO | 90 | 113 |

These are microbenchmarks on one laptop, so trust the order of magnitude and nothing finer. An accepted decision run through ZIO, with the runtime started for it, costs about ten times as much as a plain call. A thrown exception costs more than either. When it's caught nearby, that's mostly for recording the stack, and from 100 calls deeper it's mostly for finding the way back out. Then look at what surrounds the decision. Reading one row from Postgres on the same machine took about 160,000 nanoseconds. In a service that talks to a database, you can ignore this whole table when you choose.

The costs I'd worry about can't be read off a benchmark.

Stack traces need a new habit. We saw in Chapter 14 that the raw exception shows the interpreter instead of your callers, and that the library's own trace brings them back if your logging asks for it and, with Effect, if you've given your functions names.

The neighbors expect exceptions. Transactions, error collectors, metrics and authentication libraries all watch for something thrown. Chapter 1 was one case of that, and every such tool in your service needs the same translation once.

Then there are the people. Everybody who touches the code has to learn it, including whoever is on call at three in the morning. For Scala and ZIO you also hire from a smaller pool. I can't give you a number of weeks, and I'd distrust anyone who did.

And you take on another project's release schedule. If an effect type appears in most of your signatures, a new major version of the library is a change to most of your files. You translated a small program from Effect 3 to Effect 4 in the last chapter. Imagine doing that for a few hundred of them.

## What teams report

I looked for a controlled study, or even a careful before-and-after comparison, of teams using ZIO, Effect or Cats Effect. I didn't find one. The nearest thing I know is [an experiment from 2012](https://doi.org/10.1109/ICSE.2012.6227200) that compared Scala with Java, with no effect system involved. Thirteen programmers worked on three projects for multicore machines, each in both languages. The Scala versions were shorter and ran about as fast on average, the Java versions scaled better on parallel hardware, and the authors say their results "clearly refute" claims that Scala takes less effort to write and debug. It was a small group with the tools of 2012, and I've read only the abstract. Still, on effort it doesn't favor the functional side, and you should know that it exists. For effect systems, what we have are stories, and the people who tell them have interests.

| Who | Where they stand |
|---|---|
| John De Goes | Created ZIO; his company, Ziverge, is [a commercial partner for Effect](https://www.ziverge.com/blog/effect-has-a-services-partner) |
| The Effect team | Make the library and ran the benchmarks they publish |
| Adam Warski | His company makes Ox, a direct-style library |
| epolanski | A user of Effect for years, and a public advocate |

An interest doesn't make a statement false. It does tell you which questions to ask next.

Robin Kåveland has written about [a migration his team gave up](https://kaveland.no/posts/2024-05-16-porting-from-cats-effects-to-zio/). They had a Scala codebase of roughly 150,000 lines, by his own uncertain estimate, much of it on Cats Effect, and tried moving it to ZIO. Replacing the types took him about a day. Then a failing test showed that some functions which claimed to be pure threw exceptions. Cats Effect had treated those as ordinary failures, ZIO treats them as defects, and nobody could say where else the code relied on the difference. To take that risk "for very uncertain benefits," he wrote in 2024, didn't seem worth it. He was happy with Cats Effect, and still found that with this kind of ecosystem "it's hard to gradually adopt it." The compiler had found every type that changed. It couldn't find the behavior that did.

An engineering director who writes as kylethe0 [described on Reddit](https://www.reddit.com/r/scala/comments/1url3kk/why_people_are_leaving_scala/owio5i4/) how an organization that had built a large data platform in Scala, effect systems included, now mostly maintains it, and does more and more of its new work in Python or Go. The technical reasons included a fragmented ecosystem, hiring and the cost of migrations, and conflicts in the community weighed heavily as well. I read that as a story about a language, more than about effects, but if you choose ZIO you choose Scala with it.

On the other side there are contented users, and they can be more careful than you'd think. epolanski, who has used Effect for more than five years, has [claimed](https://news.ycombinator.com/item?id=48333656) that "nobody adopting it has ever gone back," which is one person's impression. I know of one small counterexample. The maintainer of Tevm, a TypeScript library, decided in May 2026 [to stop using Effect](https://github.com/evmts/tevm/issues/2063) because the Effect version of a package "got minimal usage," and in November brought it back as a separate package. A month after his claim, in June 2026, epolanski [also wrote](https://news.ycombinator.com/item?id=48733115): "I wouldn't personally recommend effect without a solid champion in the team and without having the complexity needs for it …"

That's an advocate naming two conditions, and I'd adopt them both. I haven't found a detailed account by a backend team that removed an effect system after living with it. That may mean it seldom happens, or that nobody enjoys writing that post.

## When I would leave it alone

If the service mostly stores what it's given and reads it back, there are no rules to protect and no failures to compose. A controller and a repository are enough, and a pure core would have nothing in it.

If one person on the team wants it and the others are being polite, wait. The champion will take another job someday, and the code will still be there. A fair test is whether two other people can fix a bug in a trial service while the champion is on vacation.

If the code sits deep inside a framework that wants exceptions, annotations and thread-bound transactions, every method you convert needs an adapter on both sides. A user and self-described fan of Effect [put it this way](https://www.reddit.com/r/typescript/comments/1gejqf1/can_anyone_share_any_productionlevel_experience/ludpdez/): "it definitely has questionable value if you try to put it deep in an existing codebase."

So when is it worth it? When the hard part of the service is the coordination: several slow systems called at once, limits inside limits, work that must be cancelled and cleaned up, and policies you want to test without waiting. When it's a new service, or one with a clear edge. And when a few people on the team want to learn it and have the time to. TypeScript teams will get there sooner than Kotlin teams, because their language gives them less to begin with.

```mermaid
flowchart TB
  A{Rules hard to change?} -->|yes| B[Pure core, sealed types]
  A -->|no| C{Coordination hard?}
  B --> C
  C -->|no| D[Stop there]
  C -->|yes| E{Kotlin team?}
  E -->|yes| F[Coroutines and Arrow]
  E -->|no| G{Two people keen?}
  G -->|yes| H[Trial, one service]
  G -->|no| I[Tools you already have]
```
Figure 1. Questions to ask before you add a library

The two questions at the top are independent. A service can have three lines of rules and a dreadful set of neighbors, and then it's the second question that counts. Most services I'd put through this chart leave it at "Stop there," before the word "effect" has come up. "Tools you already have" means virtual threads and client timeouts in Java, and promises with an `AbortSignal` in TypeScript.

### If you try one

Choose a service with a difficult neighbor, like our bank, because a trial on an easy service teaches you only the syntax. Keep the rules out of the library, as we did in both versions; then the trial can be undone by rewriting a workflow and a few adapters, and the part with the business knowledge in it survives either way. Set up the library's own error reports before the first deployment, since the first incident is a bad time to learn about them.

Agree beforehand on what would make you stop, and write it down. I'd ask three things after a couple of months. Has somebody other than the champion fixed a production problem in it? Did the tests with a virtual clock find anything, or save anyone some waiting? And when we look at the retries, timeouts and cleanup in the comparable service next door, would we want them written this way? If the answers are lukewarm, you have a working service and a core to reuse, and the team knows more about cancellation than it did. Kåveland's team ran two effect systems side by side at the time he wrote. He said it was working out fine so far, and I'd still take care to avoid that position. One service that is different is an experiment. A half-converted codebase is a cost you pay every day.

## Five things to keep without a library

This is the part I'd like you to take away even if you never write another `flatMap`. All of it works in the Java and the frameworks you already have.

1. **Make decisions in plain functions.** Give the rule its facts as arguments and let it return an answer. `decide` was the same few lines in four languages, and its tests never needed a mock.
2. **Parse once, at the edge.** Turn the raw request into a `Money`, a `Memo`, a `PayoutId`, and let the rest of the code rely on them.
3. **Give each state its own type.** A sealed interface and records cost you a file. In return, a failed payout can't carry a bank reference, and the compiler lists what to fix when you add a state.
4. **Translate failure once, at each boundary.** One place decides that a refusal rolls back, one turns it into a 409, one turns a network error into "no answer." Everywhere else it's a value or an exception, and nobody guesses.
5. **Make retries safe before you make them clever.** Commit your intention, use the same key every time, and let a slow job finish what a crash interrupted. No library did this for us in any version.

I should repeat a caution from Chapter 11: some rules won't fit in the pure part. In all our versions, the line that leaves failed payouts out of the monthly total lives in a query. Know where such rules are, and give them a test against a real database.

## Where this is heading

I won't predict, but you may meet these names, so here is what they are as of December 2026.

One group of people wants the guarantees without the wrapper type. [Ox](https://github.com/softwaremill/ox), from SoftwareMill, brings scopes, timeouts and retries to Scala code written in plain statements on virtual threads. It's at version 1.1.3. [Kyo](https://github.com/getkyo/kyo) keeps a wrapper but lets it list any number of effects, and it's still a release candidate. Scala itself is experimenting with *capture checking*, in which the compiler tracks which abilities a value has got hold of. Its [documentation](https://docs.scala-lang.org/scala3/reference/experimental/capture-checking/basics.html) warns that it's "still highly experimental and unstable, and it evolves quickly."

Another group builds effects into the language. In [Koka](https://koka-lang.github.io/koka/doc/book.html), a research language, the compiler infers from the body of a function whether it prints or throws and puts that in its type. [OCaml 5](https://ocaml.org/manual/5.4/effects.html) has handlers for effects in the language but doesn't track them in types, so one you forgot to handle shows up at run time.

Most of them start from the question that ended our first chapter, how a signature can say what a function does. I'd watch, and wait until one of them is boring.

## What to do on Monday

Pick one rule. It should be one that somebody got wrong in the last year, or that nobody dares to touch. You don't need to announce an architecture.

On the first day, move that rule into a static method that takes numbers and records and returns or throws. Leave everything around it as it is. On the second, write the table of examples that the business would recognize, one row for each way it can go, and run it as a test. Include the boundary: exactly $5,000.00 and one cent more. On the third, write a single test against a real database that sends a request you expect to be refused, and then reads the row. If the row has changed, you've found your own version of this book's first chapter.

Then stop for a while and see whether the next change to that rule is easier. If it is, your colleagues will ask you about it, and that works better than a presentation.

## Three lines

Let me do it to the method we started with. Here again is the second half of `open` in the Spring service. The seller has been locked, and we know the payout id is new.

```java
if (!seller.isActive())
  throw new SellerSuspendedException(sellerId);
if (amount < MINIMUM_CENTS)
  throw new BelowMinimumException(MINIMUM_CENTS, amount);
seller.reserve(amount);

Instant now = clock.instant();
long limit = seller.getMonthlyLimitCents();
long used = payouts.usedInMonthOf(now, sellerId);
if (used + amount > limit)
  throw new MonthlyLimitExceededException(limit, used, amount);
```

It asks two questions, takes the money, looks something up, and asks one more. After the change it reads like this:

```java
Instant now = clock.instant();
long used = payouts.usedInMonthOf(now, sellerId);
PayoutRules.check(seller, amount, used);
seller.reserve(amount);
```

Below the line that reads the clock there are three: learn, decide, change. The payout is created and saved after them, as before. The rules have moved to a class with no fields and no dependencies.

```java
/** The rules that need no database. Throws the first refusal. */
final class PayoutRules {
  static final long MINIMUM_CENTS = 1_000;

  static void check(Seller seller, long amount, long used) {
    long available = seller.getAvailableCents();
    long limit = seller.getMonthlyLimitCents();
    if (!seller.isActive())
      throw new SellerSuspendedException(seller.getId());
    if (amount < MINIMUM_CENTS)
      throw new BelowMinimumException(MINIMUM_CENTS, amount);
    if (amount > available)
      throw new InsufficientBalanceException(available, amount);
    if (used + amount > limit)
      throw new MonthlyLimitExceededException(limit, used, amount);
  }
}
```

I've added no library, no `Either` and no new type. It's still JPA, still a mutable entity, still exceptions. `reserve` keeps its own guard, because an entity should defend itself. But you can test all four rules with a `Seller` and two numbers, where Chapter 1 needed four mocks to reach one of them.

I started the service with this change and sent Ines's request once more. She got the same 409, with the same three amounts in it, and her row said $1,240.00 before and after.

In Chapter 1 I warned that moving the check above `reserve` would fix the bug by luck of ordering. What's different is that the order now has a reason you can see. A new rule has an obvious place to go, and it's a place from which nothing has been written. If my colleague came along tomorrow and made `check` return its refusals instead of throwing them, and forgot about the transaction, Spring would commit, as it did before. There would be nothing to commit. Ines would keep her money.

And the question we left open there, what a signature has to look like before you can believe it? `check(seller, amount, used)` gives a fair answer for Java. Everything it depends on is in the parentheses, nothing it does will outlive the call, and the one thing it doesn't admit to is that it can throw. You know several ways to fix that last part now, and what each of them costs. The studies in Chapter 1 couldn't show that languages make much difference to the number of bugs. Where you put a decision, in the language you have, is up to you, and you can change it this week.


# Appendix A. One Idea, Four Spellings

These tables put the four spellings next to each other, one topic at a time. The Java rows take refusals and rules from the Java core, and everything around them from the Spring service, which itself still throws its refusals. The Kotlin rows mean Kotlin with Arrow. The chapters in parentheses are where the idea is explained; the Scala spellings are in Chapters 15 and 16, and the TypeScript ones in Chapter 17.

## States and values

A type that holds all of its parts, a type that is one of several cases, and a way to handle each case (Chapters 3 and 5).

| | All of these | One of these | Each case |
|---|---|---|---|
| Java | `record` | `sealed interface` | `switch` |
| Kotlin | `data class` | `sealed interface` | `when` |
| Scala | `case class` | `enum`, `sealed trait` | `match` |
| TypeScript | object type | union, `_tag` | `switch` |

## Refusals

A return type that says how a call can fail (Chapter 6).

| | Type | Success | Failure |
|---|---|---|---|
| Java | `Result<E, A>` | `Ok` | `Err` |
| Kotlin | `Either<E, A>` | `Right` | `Left` |
| ZIO | `ZIO[R, E, A]` | `ZIO.succeed` | `ZIO.fail` |
| Effect | `Effect<A, E, R>` | `Effect.succeed` | `Effect.fail` |

`Result` is the forty-line type from Chapter 6. The order of the letters changes only in Effect.

## Steps that depend on each other

Take the value and go on, or stop at the first failure (Chapter 7).

| | Next step | Result to effect |
|---|---|---|
| Java | `flatMap` | — |
| Kotlin | `bind()` in `either { }` | — |
| ZIO | `x <- work` in `for` | `ZIO.fromEither` |
| Effect | `yield*` in `Effect.gen` | `Effect.fromResult` |

`Effect.fromResult` takes Effect's own `Result`. Our core has a `Result` of its own, so the service in Chapter 17 uses a four-line function instead.

## Handling failures

Expected failures are in the type. Defects aren't, and most code should let them pass (Chapters 6 and 15).

| | All typed errors | One of them | Defects |
|---|---|---|---|
| Java | `fold` | `switch` | `catch` |
| Kotlin | `fold`, `getOrElse` | `when` | `catch` |
| ZIO | `catchAll` | `catchSome` | `catchAllDefect` |
| Effect | `catch` | `catchTag` | `catchDefect` |

In Kotlin, a broad `catch` inside a coroutine also catches cancellation, so let `CancellationException` through (Chapter 13).

## Dependencies

What a piece of work needs, and who supplies it (Chapters 11, 14, and 15).

| | Ask | Supply |
|---|---|---|
| Java | constructor | Spring |
| Kotlin | constructor | Spring |
| ZIO | `ZIO.service[Store]` | `provide`, `ZLayer` |
| Effect | `yield* Store` | `Layer` |

Two requirements are written `Store & Bank` in ZIO and `Store | Bank` in Effect. Both mean that you need the two of them.

## Time

A limit on one call, a policy for repeating it, and a test that doesn't wait (Chapters 13 and 16).

| | Limit | Repeat | Test |
|---|---|---|---|
| Java | client timeout | Spring's `RetryTemplate`, or a loop | give the loop a sleeper |
| Kotlin | `withTimeoutOrNull` | `Schedule`, `retryEither` | virtual time |
| ZIO | `timeoutFail` | `Schedule`, `retry` | `TestClock` |
| Effect | `timeoutOrElse` | `Schedule`, `retry` | `TestClock` |

## Stopping and cleaning up

How work is told to stop, and how a close is tied to an open (Chapters 13 and 16).

| | Stop signal | Open and close |
|---|---|---|
| Java | thread interrupt | `try`-with-resources |
| Kotlin | cancellation | `install` in `resourceScope` |
| ZIO | interruption | `acquireRelease` in `ZIO.scoped` |
| Effect | interruption | `acquireRelease`, `Effect.scoped` |

The signal has to reach the call at the bottom as well.

| | Passing the signal on |
|---|---|
| Kotlin | `runInterruptible`, or cancel the future yourself |
| ZIO | `attemptBlockingInterrupt` |
| Effect | the `AbortSignal` that `tryPromise` hands you |

## Several at once

Three at a time, as in the job that resends stuck payouts (Chapters 13, 16, and 17).

| | Call |
|---|---|
| Kotlin | `parMap(concurrency = 3) { … }` |
| ZIO | `foreachPar(…).withParallelism(3)` |
| Effect | `forEach(…, { concurrency: 3 })` |

In all three, a defect in one task stops the others. Handle it per task when the tasks are independent.

## Ending a transaction

What makes the transaction in each of our four services roll back (Chapters 12 and 16).

| | Rolls back on |
|---|---|
| Java | an unchecked exception or an `Error` |
| Kotlin | a `Left` in `tx.either`, or any exception |
| ZIO | a failure, a defect, or an interruption |
| Effect | a failure, a defect, or an interruption |

# Appendix B. Running the Code

The code comes with the book's source, in the folder `code` beside the manuscript; it isn't inside the e-book file. All commands below are typed in that folder.

## What is where

| Folder | What it holds | Chapters |
|---|---|---|
| `app-oop` | Spring and JPA service | 1, 4, 8, 9, 11, 18 |
| `app-kotlin` | Kotlin and Arrow service | 11–13 |
| `app-zio` | Scala and ZIO service | 15, 16 |
| `app-effect` | TypeScript and Effect service | 17 |
| `core-java` | rules in Java | 2–9 |
| `core-kotlin` | rules in Kotlin | 3, 7–11 |
| `labs-java`, `labs-kotlin` | small experiments | 2–9, 14, 18 |
| `labs-tx` | ways to end a transaction | 12 |
| `plan` | our own effect type | 14 |
| `bank-sim` | the bank simulator | 13, 16, 17 |
| `bench` | timing of one decision | 18 |

Three more folders belong to the experiments. `runs` has a script for each one, `captures` has the output that this book prints, and `db` has the tables and the sample sellers.

The Scala and TypeScript cores live inside their services, in `app-zio/src/main/scala/fairground/zio/domain` and `app-effect/src/domain.ts`. The broken service from Chapter 1 is among the tests of `app-oop`, in the package `fairground.either`.

## What you need

- JDK 25, first on your `PATH`. The scripts call `java` directly.
- Docker with Compose, for PostgreSQL 18. It listens on port 5433.
- Node 26, for `app-effect` only.
- `bash`, `curl`, `nc`, and Python 3, which some of the scripts use.

You don't have to install Gradle, Kotlin, or Scala. The Gradle wrapper downloads what the build needs the first time, so the first command takes a while. I ran everything on macOS.

## Repeating an experiment

Each experiment has a short name made of the chapter it was written for and a letter. This one prints the balances from the transaction table in Chapter 12.

```bash
./run.sh E01a
```

A script that needs the database or the bank starts them itself and reloads the sample data first. `run.sh` also writes what it printed to `captures`, over the file that is there. To keep the original for comparison, run the script directly.

```bash
bash runs/E07a.sh | diff - captures/E07a.txt
```

Results should be the same as mine. Timings, thread names, and random session ids won't be.

| Chapter | Experiments |
|---|---|
| 1 | `E01b` broken service, `E01c` correct service |
| 2 | `E02a` hidden clock, `E02b` swap test |
| 3 | `E03a` leaking list, `E03b` lost in a set, `E03c` list timings |
| 4 | `E04a` totals, `E04b` laziness, `E04c` recursion |
| 5 | `E05a` a sixth state, `E05b` impossible payouts |
| 6 | `E06a` decisions, `E06b` checked exceptions, `E06c` wrapping everything |
| 7 | `E07a` `either`, `E07b` chain or combine, `E07c` three `flatMap`s |
| 8 | `E08a` accepted amounts, `E08b` `copy`, `E08c` record constructors |
| 9 | `E09a` transitions, `E09b` Decider |
| 10 | `E10a` fees, `E10b` sequences of moves, `E10c` round trips |
| 11 | `E11a` test sizes, `E11b` states and rows, `E11c` HTTP answers |
| 12 | `E01a` commit or roll back, `E12a` `tx.either`, `E12b` two at once, `E12c` caught errors, `E12d` `suspend` |
| 13 | `E13a` keys, `E13b` silent bank, `E13c` cancellation, `E13d` sessions, `E13e` resending |
| 14 | `E14a` futures and plans, `E14b` workflow, `E14c` deep chains, `E14d-jvm`, `E14d-zio`, `E14d-effect` stack traces |
| 15 | `E15a` `Future` and `ZIO`, `E15b` errors, `E15c` HTTP answers |
| 16 | `E16a` retries, `E16b` interruption, `E16c` late timeouts, `E16d` test clock, `E16e` transactions |
| 17 | `E17a` errors in the type, `E17b` the bank, `E17c` `Schema`, `E17d` HTTP answers, `E17e` test clock |
| 18 | `E18a` line counts, `E18b` one decision, `E18c` virtual threads |

`E00` sends the same thirteen requests to all four services and compares the answers and the tables. It's the one to run if you change anything. Stop any service you started by hand first, because the script uses the same ports.

A few snippets exist only on the page, the rewritten method at the end of Chapter 18 among them.

## Starting a service by hand

Start the database and load the sellers.

```bash
docker compose -f db/compose.yaml up -d --wait
db/reset.sh
```

Start the bank in a second terminal. It listens on port 9090.

```bash
./gradlew :bank-sim:run
```

Then start one of the four services in a third. The sample payouts are from December 2026, so fix the clock there first, or Ines will be within her limit.

```bash
export FAIRGROUND_NOW=2026-12-15T10:00:00Z
./gradlew :app-oop:bootRun
```

| Port | Command |
|---|---|
| 8081 | `./gradlew :app-oop:bootRun` |
| 8082 | `./gradlew :app-kotlin:bootRun` |
| 8083 | `./gradlew :app-zio:run` |
| 8084 | `npm --prefix app-effect start` |

The Effect service needs its packages first. Install them once with `npm --prefix app-effect ci`.

This is the request that opened the book.

```bash
curl localhost:8081/sellers/S-1001/payouts \
  -H 'Content-Type: application/json' -d '{
    "payoutId": "00000000-0000-4000-8000-000000000480",
    "amount": "480.00", "memo": "December kiln fund" }'
```

To see a difficult bank, give it a script before you ask for a payout. Its words are `ok`, `slow`, `down`, and `decline`, one for each attempt. Ask for the payout as Tomas, `S-1002`, who has room under his limit. Afterward the bank will tell you what it saw.

```bash
curl -d '["slow","ok"]' localhost:9090/_script
curl localhost:9090/_stats
curl localhost:9090/_log
```

All four services use the same database by default, so run `db/reset.sh` when you move from one to the next. The bank remembers payout ids too, until you restart it or send a `POST` to `/_reset`.

## Running the tests

```bash
./gradlew test
npm --prefix app-effect run check
```

The first runs every test on the JVM side. That includes the tests that expect a planted mistake to be found, so a green build is what you should see. The second type-checks the Effect service, once its packages are installed. When you're done, stop the database.

```bash
docker compose -f db/compose.yaml down
```

# References

Links to papers go to the publisher where a DOI exists. Web pages were read in December 2026.

## Papers and studies

- Fernando Alves, Delano Oliveira, Fernanda Madeiral, and Fernando Castor. [On the Bug-proneness of Structures Inspired by Functional Programming in JavaScript Projects](https://arxiv.org/abs/2206.08849). Preprint, arXiv 2206.08849, 2022.
- Emery D. Berger, Celeste Hollenbeck, Petr Maj, Olga Vitek, and Jan Vitek. [On the Impact of Programming Languages on Code Quality: A Reproduction Study](https://doi.org/10.1145/3340571). ACM TOPLAS 41(4), 2019.
- James Bornholt et al. [Using Lightweight Formal Methods to Validate a Key-Value Storage Node in Amazon S3](https://doi.org/10.1145/3477132.3483540). SOSP 2021.
- Bob Brockbernd, Nikita Koval, Arie van Deursen, and Burcu Kulahcioglu Ozkan. [Understanding Concurrency Bugs in Real-World Programs with Kotlin Coroutines](https://doi.org/10.4230/LIPIcs.ECOOP.2024.8). ECOOP 2024.
- Koen Claessen and John Hughes. [QuickCheck: A Lightweight Tool for Random Testing of Haskell Programs](https://doi.org/10.1145/351240.351266). ICFP 2000.
- Michael Coblenz, Whitney Nelson, Jonathan Aldrich, Brad Myers, and Joshua Sunshine. [Glacier: Transitive Class Immutability for Java](https://doi.org/10.1109/ICSE.2017.52). ICSE 2017.
- Carlo A. Furia, Richard Torkar, and Robert Feldt. [Applying Bayesian Analysis Guidelines to Empirical Software Engineering Data: The Case of Programming Languages and Code Quality](https://doi.org/10.1145/3490953). ACM TOSEM 31(3), 2022.
- Harrison Goldstein, Joseph W. Cutler, Daniel Dickstein, Benjamin C. Pierce, and Andrew Head. [Property-Based Testing in Practice](https://doi.org/10.1145/3597503.3639581). ICSE 2024.
- Stefan Hanenberg, Sebastian Kleinschmager, Romain Robbes, Éric Tanter, and Andreas Stefik. [An Empirical Study on the Impact of Static Typing on Software Maintainability](https://doi.org/10.1007/s10664-013-9289-1). Empirical Software Engineering 19(5), 2014.
- Pat Helland. [Immutability Changes Everything](https://www.cidrdb.org/cidr2015/Papers/CIDR15_Paper16.pdf). CIDR 2015.
- Bogumiła Hnatkowska and Bartosz Krych. [Comparing the Understandability of Iteration Mechanisms over Collections in Java](https://doi.org/10.2478/fcds-2023-0002). Foundations of Computing and Decision Sciences 48(1), 2023.
- John Hughes. [Why Functional Programming Matters](https://doi.org/10.1093/comjnl/32.2.98). The Computer Journal 32(2), 1989.
- Walter Lucas, Rodrigo Bonifácio, Edna Dias Canedo, Diego Marcílio, and Fernanda Lima. [Does the Introduction of Lambda Expressions Improve the Comprehension of Java Programs?](https://doi.org/10.1145/3350768.3350791) SBES 2019.
- Simon Marlow, Louis Brandy, Jonathan Coens, and Jon Purdy. [There Is No Fork: An Abstraction for Efficient, Concurrent, and Concise Data Access](https://doi.org/10.1145/2628136.2628144). ICFP 2014.
- Davood Mazinanian, Ameya Ketkar, Nikolaos Tsantalis, and Danny Dig. [Understanding the Use of Lambda Expressions in Java](https://doi.org/10.1145/3133909). PACMPL 1(OOPSLA), 2017.
- Conor McBride and Ross Paterson. [Applicative Programming with Effects](https://doi.org/10.1017/S0956796807006326). Journal of Functional Programming 18(1), 2008.
- Nils Mehlhorn and Stefan Hanenberg. [Imperative versus Declarative Collection Processing: An RCT on the Understandability of Traditional Loops versus the Stream API in Java](https://doi.org/10.1145/3510003.3519016). ICSE 2022.
- Victor Pankratius, Felix Schmidt, and Gilda Garretón. [Combining Functional and Imperative Programming for Multicore Software: An Empirical Study Evaluating Scala and Java](https://doi.org/10.1109/ICSE.2012.6227200). ICSE 2012. Read in abstract.
- Simon Peyton Jones. [Tackling the Awkward Squad: Monadic Input/Output, Concurrency, Exceptions, and Foreign-Language Calls in Haskell](https://simon.peytonjones.org/assets/pdfs/tackling-awkward-squad.pdf). In Engineering Theories of Software Construction, IOS Press, 2001.
- Savitha Ravi and Michael Coblenz. [An Empirical Evaluation of Property-Based Testing in Python](https://doi.org/10.1145/3764068). PACMPL 9(OOPSLA2), 2025.
- Baishakhi Ray, Prem Devanbu, and Vladimir Filkov. [Rebuttal to Berger et al., TOPLAS 2019](https://arxiv.org/abs/1911.07393). arXiv 1911.07393, 2019. Not peer reviewed.
- Baishakhi Ray, Daryl Posnett, Vladimir Filkov, and Premkumar Devanbu. [A Large Scale Study of Programming Languages and Code Quality in GitHub](https://doi.org/10.1145/2635868.2635922). FSE 2014.
- Filippo Schiavio and Walter Binder. [JEDI: Java Evaluation of Declarative and Imperative Queries](https://doi.org/10.1145/3744916.3773165). ICSE 2026.
- Christopher Strachey. [Fundamental Concepts in Programming Languages](https://doi.org/10.1023/A:1010000313106). Lecture notes of 1967, published in Higher-Order and Symbolic Computation 13, 2000.
- Philip Wadler. [Monads for Functional Programming](https://doi.org/10.1007/3-540-59451-5_2). In Advanced Functional Programming, LNCS 925, 1995.
- Westley Weimer and George C. Necula. [Exceptional Situations and Program Reliability](https://doi.org/10.1145/1330017.1330019). ACM TOPLAS 30(2), 2008.
- Ding Yuan et al. [Simple Testing Can Prevent Most Critical Failures: An Analysis of Production Failures in Distributed Data-Intensive Systems](https://www.usenix.org/conference/osdi14/technical-sessions/presentation/yuan). OSDI 2014.

## Articles, talks, and posts

- Gary Bernhardt. [Functional Core, Imperative Shell](https://www.destroyallsoftware.com/screencasts/catalog/functional-core-imperative-shell). Destroy All Software, July 12, 2012.
- Marc Brooker. [Exponential Backoff and Jitter](https://aws.amazon.com/blogs/architecture/exponential-backoff-and-jitter/). AWS Architecture Blog, March 4, 2015.
- Jérémie Chassaing. [Functional Event Sourcing Decider](https://thinkbeforecoding.com/post/2021/12/17/functional-event-sourcing-decider). December 17, 2021.
- John A. De Goes. [Effect Has a Services Partner. It's Us.](https://www.ziverge.com/blog/effect-has-a-services-partner) Ziverge, June 30, 2026.
- Martin Fowler. [Anemic Domain Model](https://martinfowler.com/bliki/AnemicDomainModel.html). November 25, 2003.
- Brian Goetz. [Data Oriented Programming in Java](https://www.infoq.com/articles/data-oriented-programming-java/). InfoQ, June 20, 2022.
- Robin Kåveland. [Porting an application from cats effects to ZIO](https://kaveland.no/posts/2024-05-16-porting-from-cats-effects-to-zio/). May 16, 2024.
- Alexis King. [Parse, don't validate](https://lexi-lambda.github.io/blog/2019/11/05/parse-don-t-validate/). November 5, 2019.
- Alexis King. [Names are not type safety](https://lexi-lambda.github.io/blog/2020/11/01/names-are-not-type-safety/). November 1, 2020.
- Nathan Leung. [Why We Love Functional Programming but Don't Use Effect-TS](https://runharbor.com/blog/2025-11-24-why-we-dont-use-effect-ts). Harbor, November 24, 2025.
- Sebastian Lorenz. [Effect 4.0](https://effect.website/blog/releases/effect/40/). Effect Blog, September 30, 2026.
- Yaron Minsky. [Effective ML Revisited](https://blog.janestreet.com/effective-ml-revisited/). Jane Street, March 9, 2011.
- Mark Seemann. [Dependency rejection](https://blog.ploeh.dk/2017/02/02/dependency-rejection/). February 2, 2017.
- Mark Seemann. [Impureim sandwich](https://blog.ploeh.dk/2020/03/02/impureim-sandwich/). March 2, 2020.
- Adam Warski. [Implementing Raft using Project Loom](https://softwaremill.com/implementing-raft-using-project-loom/). SoftwareMill, August 30, 2022.
- Scott Wlaschin. [Railway Oriented Programming](https://fsharpforfunandprofit.com/rop/). F# for Fun and Profit.
- Scott Wlaschin. [Against Railway-Oriented Programming (when used thoughtlessly)](https://fsharpforfunandprofit.com/posts/against-railway-oriented-programming/). December 20, 2019.
- Scott Wlaschin. [Designing with types: Making illegal states unrepresentable](https://fsharpforfunandprofit.com/posts/designing-with-types-making-illegal-states-unrepresentable/). 2013.

## Documentation and specifications

- Arrow. [Working with typed errors](https://arrow-kt.io/learn/typed-errors/working-with-typed-errors/).
- Effect. [Coming from ZIO](https://effect.website/docs/additional-resources/coming-from-zio/), version 3 documentation.
- Effect. [Migration guides](https://github.com/Effect-TS/effect/tree/main/migration), version 3 to version 4.
- Hibernate. [Hibernate ORM 7.1 User Guide](https://docs.hibernate.org/orm/7.1/userguide/html_single/).
- jqwik. [User Guide](https://jqwik.net/docs/current/user-guide.html).
- Koka. [The Koka Programming Language](https://koka-lang.github.io/koka/doc/book.html).
- Kotlin. [KEEP-0127: `kotlin.Result`](https://github.com/Kotlin/KEEP/blob/main/proposals/stdlib/KEEP-0127-result.md).
- Kotlin. [KEEP-0441: Rich Errors, aka Error Union Types: Motivation and Rationale](https://github.com/Kotlin/KEEP/blob/main/proposals/KEEP-0441-rich-errors-motivation.md).
- Kotlin. [Cancellation and timeouts](https://kotlinlang.org/docs/coroutines-cancellation.html).
- Kotlin. [kotlinx-coroutines-test](https://kotlinlang.org/api/kotlinx.coroutines/kotlinx-coroutines-test/).
- Kyo. [Project page](https://github.com/getkyo/kyo).
- OCaml. [Effect handlers](https://ocaml.org/manual/5.4/effects.html), OCaml 5.4 manual.
- OpenJDK. [JEP 456: Unnamed Variables & Patterns](https://openjdk.org/jeps/456).
- OpenJDK. [JEP 468: Derived Record Creation (Preview)](https://openjdk.org/jeps/468).
- OpenJDK. Structured Concurrency, previews in JDK 25 to 27: [JEP 505](https://openjdk.org/jeps/505), [JEP 525](https://openjdk.org/jeps/525), [JEP 533](https://openjdk.org/jeps/533).
- OpenJDK. [JEP 543: Structured Concurrency](https://openjdk.org/jeps/543), and the [JDK 28 schedule](https://openjdk.org/projects/jdk/28/).
- Oracle. [`java.util.Optional`](https://docs.oracle.com/en/java/javase/25/docs/api/java.base/java/util/Optional.html), Java SE 25 API.
- Ox. [Project page](https://github.com/softwaremill/ox).
- PostgreSQL. [Transaction Isolation](https://www.postgresql.org/docs/18/transaction-iso.html), PostgreSQL 18 documentation.
- Scala. [Capture Checking](https://docs.scala-lang.org/scala3/reference/experimental/capture-checking/basics.html), Scala 3 reference.
- Spring. [Rolling Back a Declarative Transaction](https://docs.spring.io/spring-framework/reference/data-access/transaction/declarative/rolling-back.html).
- Spring. [`TransactionAspectSupport`](https://github.com/spring-projects/spring-framework/blob/v7.1.1/spring-tx/src/main/java/org/springframework/transaction/interceptor/TransactionAspectSupport.java), source of version 7.1.1.
- Spring. [Why Spring Data JDBC?](https://docs.spring.io/spring-data/relational/reference/jdbc/why.html)
- Stripe. [Idempotent requests](https://docs.stripe.com/api/idempotent_requests).
- Vavr. [Releases](https://github.com/vavr-io/vavr/releases).
- ZIO. [ZIO](https://zio.dev/reference/core/zio/), reference documentation.
- ZIO. [Frequently Answered Questions](https://zio.dev/faq/).
- ZIO. [`ZIO.scala`](https://github.com/zio/zio/blob/v2.1.28/core/shared/src/main/scala/zio/ZIO.scala), source of version 2.1.28, for the comment on `timeout`.

## Issues, questions, and discussions

- Spring Framework. [Issue #27323](https://github.com/spring-projects/spring-framework/issues/27323), on Kotlin's `Result`, with the [team's reply](https://github.com/spring-projects/spring-framework/issues/27323#issuecomment-996565999). 2021.
- Spring Framework. [Issue #36128](https://github.com/spring-projects/spring-framework/issues/36128), on Vavr's `Either`. 2026.
- Spring Framework. [Issue #35441: Pluggable Functional Transaction Management](https://github.com/spring-projects/spring-framework/issues/35441). Open as of December 2026.
- Stack Overflow. [Rollback Spring transaction on return value](https://stackoverflow.com/questions/68391764/rollback-spring-transaction-on-return-value). 2021.
- Stack Overflow. Two ways to roll back on a `Left`: [Simon Vergauwen's answer](https://stackoverflow.com/a/67299541) and [Bastian Stein's answer](https://stackoverflow.com/a/67332745).
- Scala Contributors. [Impact of Loom on "functional effects"](https://contributors.scala-lang.org/t/impact-of-loom-on-functional-effects/5821). July 2022.
- Hacker News. Comments by [jammycakes](https://news.ycombinator.com/item?id=37173435) and [kaashif](https://news.ycombinator.com/item?id=37538922), 2023, and by [valenterry](https://news.ycombinator.com/item?id=43169327) and [zeroc8](https://news.ycombinator.com/item?id=45488831), 2025.
- Hacker News. Comments on Effect by epolanski, 2026: [May 30](https://news.ycombinator.com/item?id=48333656) and [June 30](https://news.ycombinator.com/item?id=48733115).
- Hacker News. Comments on Effect 4.0 by [theflyinghorse](https://news.ycombinator.com/item?id=49928384), [chrysoprace](https://news.ycombinator.com/item?id=49928383), and [ruby14](https://news.ycombinator.com/item?id=49928787), October 2026.
- Tevm. [Issue #2063](https://github.com/evmts/tevm/issues/2063), on dropping Effect and bringing it back. 2026.
- Reddit, r/java. Comments by [Short_Hamster_Too](https://www.reddit.com/r/java/comments/m3nxkh/anemic_domain_model_vs_rich_domain_model_in_java/gqqevkm/), 2021, and [bowbahdoe](https://www.reddit.com/r/java/comments/ya6kck/favorite_hidden_gem_library/itark09/), 2022.
- Reddit, r/Kotlin. Comment by [Kerbobotat](https://www.reddit.com/r/Kotlin/comments/ap5hnq/from_imperative_to_functional_programming_using/eg6ou91/), 2019.
- Reddit, r/scala. Comment by [kylethe0](https://www.reddit.com/r/scala/comments/1url3kk/why_people_are_leaving_scala/owio5i4/), 2026.
- Reddit, r/typescript. Comments by [indxxxd](https://www.reddit.com/r/typescript/comments/1gejqf1/can_anyone_share_any_productionlevel_experience/ludpdez/), 2024, and [AffectionateMath1251](https://www.reddit.com/r/typescript/comments/1rp2b5b/rustlike_error_handling_in_typescript/oak9ycq/), 2026.
