# Chapter 5. One of These, and Nothing Else

What does it mean when a payout's status is `PAID` and its bank reference is null?

Maybe the bank answered and we dropped the answer. Maybe somebody closed the payout by hand after a phone call. Maybe a migration script from three years ago didn't know the column existed. You can't tell from the row, and neither can the support engineer reading it on a Friday afternoon with Tomas Okafor on the line asking where his $475.20 went.

The type allowed the row, so sooner or later we have to have an opinion about it. This chapter is about types that don't allow it.

## Eleven Fields and a Hope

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

An honest objection comes up right away. Nobody at Fairground builds payouts by passing eleven arguments. The JPA entity in `app-oop` has private fields, no setters, and methods such as `markPaid(bankReference, now)` that check the current status and then change several fields together. That is encapsulation doing its job, and it does stop most of the seventy-five. What it can't do is help the reader. `getBankReference()` returns a `String` for all five states, and for four of them the string is null. Every caller has to know that, and the method signature is no help. Whoever creates a payout must remember which fields go together, and whoever reads one must remember which fields to trust. A better type would carry that table for us.

## All of These, One of Those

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

You'll run into names for these two shapes. A record is a *product type*, because the number of possible values multiplies with each component you add. A sealed hierarchy is a *sum type*, because the number of possible values adds up over the alternatives. Together they're called *algebraic data types*, or ADTs. I'll mostly say "record" and "sealed", which are the words on your screen, but the arithmetic is worth keeping. A status plus four nullable fields multiplied its way to eighty shapes. Five records added up to five.

## Reading One Back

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

## The Day Somebody Adds a State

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

So the habit I'd suggest is to leave `default` out when switching over a sealed type of your own, even when that means listing three cases that share an answer. Brian Goetz, Oracle's Java language architect, [makes the same observation](https://www.infoq.com/articles/data-oriented-programming-java/): switch over sealed classes "without a default, the compiler will remind you if you've forgotten a case." An enum gives you the same check in a `switch` expression, so the habit pays off today in code you never convert.

Two limits are worth knowing. The check happens when the `switch` is compiled. If `Payout` ships in one jar and the `switch` in another, and only the first is rebuilt, nobody complains at build time. I tried it, and the stale `switch` threw a `MatchException` when it met the new state.

The other limit is the edge of the program. The database column holds a string, and strings aren't sealed. Somewhere there has to be a mapping from `"PAID"` to `Payout.Paid`, and that mapping needs an answer for `"PIAD"`. There a catch-all branch is correct, and it should throw, because a status we've never heard of means the data and the code disagree. Chapter 11 writes that mapping, once. A row that lacks something its status requires is turned away at the door, and everything inside deals with five shapes. (A stray extra value, such as a closing time on a payout in review, has nowhere to go in the new type and is silently dropped. A check constraint on the table is the place to stop those.)

## Nothing Is Also One of These

A value that might be missing is the same problem in miniature: this seller or no seller, and nothing else. Java's name for that is `Optional<Seller>`. The return type of `Optional<Seller> findSeller(SellerId id)` tells the caller about both cases, while `Seller findSeller(SellerId id)` leaves the second one for the caller to discover.

The JDK documentation is specific about where it belongs. `Optional` is ["primarily intended for use as a method return type"](https://docs.oracle.com/en/java/javase/25/docs/api/java.base/java/util/Optional.html) where there's a clear need to represent "no result." I'd follow that and keep it out of fields. An `Optional<String> bankReference` in `PayoutRow` would document that the reference can be absent, which we knew, and it would still not say *when*. Eighty shapes stay eighty shapes. Whenever I catch myself reaching for an optional field, I try to finish the sentence "it's absent when the payout is…". If I can finish it, I have found two types pretending to be one.

Java developers have an objection ready at this point, and they're right to raise it. As one commenter, kaashif, [put it on Hacker News](https://news.ycombinator.com/item?id=37538922) in 2023: "I don't know if sum types alone are enough to get me to like Java, pervasive nullability is still around …" The contradiction we opened with is still possible, spelled a little differently:

```java
new Payout.Paid(details, now, null, now)
```

That compiles. The type says a paid payout has a `String` reference, and in Java every reference type quietly includes null. You could add `Objects.requireNonNull` to the record's constructor, and for a value that proves money moved I probably would; Chapter 8 has more to say about constructors that check. Still, look at how the mistake has changed. Null was the normal value of `bankReference` for most `PayoutRow`s. In a `Payout.Paid` it sits in a position that is never legitimately null, so a reviewer can object to it without knowing the business rules, and so can a static analyzer.

**In Kotlin**, the hole is closed for code that is Kotlin on both sides. `String` and `String?` are different types, and handing null to the first is refused with `null cannot be a value of a non-null type 'String'`. Kotlin code therefore uses `Seller?` where Java would use `Optional<Seller>`, with the same meaning and no wrapper object.

## When You'd Rather Have a Method

You already know another way to handle five kinds of payout without a `switch`. Put `countsTowardLimit()` on the interface and let each class implement it. Add a sixth class and the compiler insists that it implement the method, so nothing is forgotten there either. That's polymorphism, and it has a good case.

The two designs are good at different changes. With methods on the interface, a new *kind* is one new class, and none of the existing code is touched. A new *operation* means opening every class to add a method. With a sealed type and a `switch`, a new operation is one new function in one file, and a new kind means visiting every `switch`. Programming language people call this the expression problem. You can make one of the two changes cheap, and you choose by guessing which one is coming.

For payouts the guess is easy. The states have been these five since the service was designed, and a sixth would be a project with meetings. New questions about payouts turn up every sprint: does it count toward the limit, what HTTP status does it get, what does the dashboard say, how is it written to a row. If each answer were a method, `Payout` would end up importing the web layer's status codes and the dashboard's wording.

Fees go the other way. `app-oop` has this interface:

```java
public interface FeePolicy {
  long feeFor(long amountCents);
}
```

There is one operation. What varies is the kind of policy: a standard one today, a holiday promotion next month, a negotiated rate for a big seller after that. Sealing `FeePolicy` would be a mistake. Every new promotion would mean editing the interface and every `switch` over it, when what you want is to write one class and register it.

The case for an open type is even stronger when you don't know who will implement it. JDBC drivers, servlet filters, and payment-provider plug-ins all depend on strangers being able to add a kind that you've never heard of. A sealed interface says that this list is complete and mine. Say it only when it's true. If you publish a library and add a case to a type your users switch over, you break their build. The reminder we wanted inside our own code becomes a breaking change across a team boundary.

So the question I'd ask of a type is about its future. Will the next change add another thing of this kind, or another thing to do with the kinds we have? A payout's states are a closed list that everyone wants to ask questions about, so we seal it. A fee policy is one question with an open list of answers, and there the interface you've been writing for years is still the right tool.

### Key Points

- A record holds all of its components, and a sealed interface is exactly one of its cases. Modeling states as cases removes the combinations of status and null that were never meant to exist.
- Give each case only the fields that are real in that state, and move what every state shares into one record.
- A `switch` over a sealed type without `default` turns a new state into a list of compile errors. Adding `default` turns the list off.
- Return `Optional` (or a nullable type in Kotlin) for a lookup that may find nothing. An optional field usually means two types are sharing one class.
- Seal a type when its list of cases is stable and the questions about it keep growing. Keep an ordinary interface when others will add new kinds.
