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

You'd be right to ask whether any of this has been shown to work, and the honest answer is less exciting than the conference talks.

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

Don't try to parse the arrows yet. Read the type on the second line, left to right: this needs a payout store and a bank client, it can be refused, and otherwise it gives you a payout. That's the information we couldn't get from the signature of `open`. And there's a detail that'll take until Chapter 14 to appreciate fully: calling `requestPayout` doesn't request a payout. It returns a description of the work, which somebody else has to run.

The path there is gradual. Chapters 2 through 7 cover the ideas, one at a time, in Java for the most part. Chapters 8 through 10 use them on Fairground's rules. Chapters 11 through 13 put those rules back into a real service, with a database that rolls back and a bank that sometimes doesn't answer. Chapters 14 through 17 are about effect systems, the family that ZIO and Effect belong to, and Chapter 18 asks which parts deserve a place in your codebase, including the possibility that the answer is "not that one."

## Putting it back

For now, revert the improvement. The running application keeps its exceptions, Ines keeps her $1,240.00, and the version that returns `Either` stays in its corner of the test directory with a warning on top. We'll write a correct version of it in Chapter 12, once we have the parts.

One thing about that method still bothers me, though. Its new signature was meant to be more honest than the old one: here's a receipt, or here's a refusal. Every word of that was true, and the method also took $480.00, which the signature didn't mention. The old signature hadn't mentioned it either. So what does a signature have to look like before you can believe it, and what was it about this method that let it say one thing and do another?
