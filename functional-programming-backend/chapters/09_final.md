# Chapter 9. Where the Rule Lives

Suppose a pull request adds the monthly limit to the payout service. The diff is small: a sum, a comparison, a refusal. Two people review it. The first writes, "This `if` belongs on `Payout`. We keep putting business rules in services and our entities are turning into structs." The second writes, "A payout can't know what the seller's other payouts add up to. Leave it in the service." Both of them have been building systems for years, and both comments get three thumbs-ups.

The author has to put the `if` somewhere before Friday. Let's work out where, because the answer settles more than one line of code. It decides what your tests need and which mistakes the compiler can see.

## Three Homes for One Rule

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

The third home is a function that is handed everything it needs. We have been using it since Chapter 2, and here is its final Kotlin form, from `core-kotlin/src/main/kotlin/fairground/domain/Rules.kt`:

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

In Java the same function is a static method, in `core-java/src/main/java/fairground/core/Payouts.java`. The checks read as guard clauses, which many Java teams will find easier on the eye than `ensure`:

```java
public static Result<PayoutRefused, Payout.Opened> decide(
    PayoutRequest request, Seller seller,
    Money usedThisMonth, Instant now) {
  Money amount = request.amount();
  Money limit = seller.tier().monthlyLimit();

  if (seller.status() != SellerStatus.ACTIVE)
    return Result.err(new PayoutRefused.SellerSuspended(seller.id()));
  // … the minimum and the balance …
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

## Transitions Are Functions Too

Opening a payout is one decision. After that it moves: a reviewer approves or rejects it, the bank accepts or declines it. In the object version, the bank's two answers are methods on a mutable `Payout`, and each begins by checking the status it is allowed to start from:

```java
public void markPaid(String bankReference, Instant now) {
  requireApproved();
  this.status = PayoutStatus.PAID;
  this.bankReference = bankReference;
  this.closedAt = now;
}
```

That is a decent method. The entity protects itself: nobody can mark a payout as paid while it's still in review, because `requireApproved()` throws `IllegalStateException`. The check runs when the code runs, so a wrong call is found by a test or by a customer.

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

Read the parameter and return types as a table and you have the state machine. `settle` starts from `Approved` and ends in one of the `Settled` states. There is no guard clause to forget, because there is no wrong state to guard against.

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

## The Case Against This Design

Now for the objection, which any experienced reviewer will raise. We have records full of data in one place and functions full of rules in another. Isn't that the anemic domain model, a known anti-pattern?

Martin Fowler named it in [a short article in November 2003](https://martinfowler.com/bliki/AnemicDomainModel.html), and it deserves better than the one-line summary it usually gets. He describes objects with the right nouns and the right relationships and "hardly any behavior on these objects, making them little more than bags of getters and setters," with service objects on top that hold all the logic. He is blunt about what this violates: "The fundamental horror of this anti-pattern is that it's so contrary to the basic idea of object-oriented design; which is to combine data and process together."

Then he sets purism aside and gives an argument that has nothing to do with taste. An anemic model, he says, will "incur all of the costs of a domain model, without yielding any of the benefits." You pay for mapping objects to tables, and then you write transaction scripts anyway. When the behavior isn't next to the data, it goes wherever the next developer happens to be standing. Anyone who has found the same status check in four services, each slightly different, knows what he means.

There is a practical side to this that functional programmers tend to wave away. With a rich object, you type `seller.` and the IDE lists what a seller can do. The operations are discoverable from the noun, and the class is the one file you read to learn the rules. A top-level function called `settle` in a file called `Rules.kt` has to be known about. Our core is 156 lines, leaving out imports and comments, so everybody knows about it. At fifty times that size, somebody writes a second one.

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

This version has no repository in the entity. All the checks run before the balance changes. It can be tested with a few plain objects and a number. If your code base is object-oriented and staying that way, this method is a real improvement on the service version, and I'd approve the pull request.

## What Actually Separates Them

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

The first two rows are objects defending themselves, in good object-oriented style. `Money` may be the richest object in the code base: a private constructor, one checked way in, arithmetic that keeps the invariant. Functional domain modeling uses encapsulation all the time. It uses it at the level of small values, and it writes rules that span several of them as functions.

A Reddit commenter with the improbable name Short_Hamster_Too [put the general point well in 2021](https://www.reddit.com/r/java/comments/m3nxkh/anemic_domain_model_vs_rich_domain_model_in_java/gqqevkm/): "The problem is when you mix up the two, or more likely, you haven't actually made a choice and are winging it." Rich objects are a design. Immutable data with functions is a design. JPA entities with a public setter for every column and rules in whichever service needed them first is what you get when nobody designed anything, and it's the thing Fowler described.

## Where the Rich Object Wins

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

## One Step Further: Decisions as Events

There is a version of this design that goes on from here, and you'll run into it as soon as you read about functional domain modeling. Our `settle` returns the new state. What if it returned what *happened*, and a second function worked out the new state from that?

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

## What a Pure Function Can't Know

We have found the rule a home. `decide` is easy to read, takes every fact it uses, and gives the same answer for the same arguments every time. That last property has an edge to it. The function answers the question it was asked, and it has no means of noticing that the question is out of date.

Go back to Ines, with $300.00 left under her limit. She clicks "Pay out $300.00" on her laptop and on her phone, two requests with two different ids. Each request handler reads her payouts for December and finds $4,700.00. Each calls `decide` with that number, and each gets `Approved`, because $4,700.00 plus $300.00 is $5,000.00, which is allowed. Both calls were right about the facts they were given. Together they have paid out $5,300.00 in a month with a $5,000.00 limit.

No amount of purity fixes this, and moving the rule onto `Seller` wouldn't either, because each request would load its own copy of the seller. The facts have to stay true from the moment they're read until the moment the result is saved, and only the thing that owns the facts can promise that. In our system it's Postgres. Chapter 12 makes the two requests stand in line.

### Key Points

- Put a rule where its facts are. If one value holds them all, the rule belongs on that value; if they come from several places, write a function that takes every fact as an argument.
- Separate types for states turn the transition table into parameter types, so an illegal move doesn't compile. The runtime check happens once, where the state is read.
- The anemic domain model is a problem of undefended invariants. Mutable beans have it; immutable values with checked construction mostly don't.
- Rich objects win at boundaries: private mutable state, many callers, published libraries. Public constructors on our payout states are a real gap that private constructors would narrow.
- A pure decision is only as good as its facts. Keeping them true until the save is the database's job.
