# Chapter 6. Failure as a Return Value

If you have ever heard errors compared to a railway, with a green track for success and a red one for failure, you've heard Scott Wlaschin. His talk and [page on "railway oriented programming"](https://fsharpforfunandprofit.com/rop/) taught a great many people to return failures instead of throwing them. Open that page today and, before you get to the videos and slides, you meet a notice from the author: "WARNING: This is a useful approach to error handling, but please don't take it to extremes!" It links to a second article, from December 2019, in which he lists [eight reasons not to do it](https://fsharpforfunandprofit.com/posts/against-railway-oriented-programming/).

I find that more persuasive than any amount of enthusiasm. The idea is good enough that people hurt themselves with it. So we'll build the thing, use it on the payout rules, push it too far on purpose, and come back with a rule for where to stop.

## Six Ways Out, None on the Label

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

## A Type with Two Cases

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

## A Decision You Can Read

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

## Wrapping Everything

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

People do arrive here honestly. A Java developer who goes by bowbahdoe [described on Reddit in 2022](https://www.reddit.com/r/java/comments/ya6kck/favorite_hidden_gem_library/itark09/) where they'd ended up by insisting that pure functions never throw and that null is never okay: "What this led to was a lot of `Try<Option<T>>` - look something up, maybe it wasn't there. So code gets tortured in a few ways." The same person says they like Vavr in general. The library was fine, and the rule "wrap everything" was the trouble.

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

## Where to Draw the Line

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

## What Exceptions Still Do Better

The argument for exceptions deserves its strongest form, and jammycakes gave it on [Hacker News in 2023](https://news.ycombinator.com/item?id=37173435): "The thing about exceptions is that in most cases, they make the safe option the default." If you do nothing about an exception, the work stops. If you do nothing about a `Result`, the work carries on:

```java
static void open(PayoutRequest request, Seller seller,
                 Money used, Instant now) {
  Payouts.decide(request, seller, used, now);
}
```

This compiles, and `javac -Xlint:all` has nothing to say about it. The refusal is created, returned, and dropped on the floor. Had `decide` thrown, dropping it would have taken effort.

We've already paid for that once. In Chapter 1 the refusal was returned correctly, all the way to the controller, and the response was right. The transaction around it was waiting for an exception, never got one, and committed the reduced balance. A value only means something to code that looks at it, and the framework wasn't looking. Chapter 12 fixes that properly. For now, take it as the price on the tag. When you switch a method from throwing to returning, everything around it that reacted to the throw has to be found and told.

Then there's the study I promised to come back to. Ding Yuan and colleagues at the University of Toronto took 198 randomly sampled, user-reported failures from Cassandra, HBase, HDFS, Hadoop MapReduce, and Redis. Forty-eight of those were catastrophic, meaning that all or most users were affected. Of the 48, 92 percent came from [incorrect handling of non-fatal errors that the software had explicitly signaled](https://www.usenix.org/conference/osdi14/technical-sessions/presentation/yuan).

You'll see that number used to sell typed errors. Look at what it says, though. The errors *were* signaled. In all but one case the developers had checked for them, and the handling was still wrong. In 35 percent of the 48 the mistake was trivial: a handler that was empty or only logged, one that caught too much and shut the system down, or one with a `TODO` in it. Most of the rest took knowledge of the particular system to spot. A sealed `PayoutRefused` would make such an error harder to overlook. It wouldn't write the handler. The authors' own recommendations were checking tools, reviews of handling code, and tests aimed at it, and they reckoned that simple tests of the error-handling code would have exposed 58 percent of the 48.

What we can fairly claim is smaller, and I think still worth having. A refusal you can see in the signature is one you can review, and a refusal that's a plain value is one you can test in three lines. The testing remains our job.

## Do You Need a Library?

For the rules themselves, forty lines of `Result` are enough, and there's something to be said for a type your team can read in one sitting. If you'd rather not own it, Vavr has offered an `Either<L, R>` for years, with the error on the left, and the project is maintained: 1.0.0 came out in February 2026 and [1.1.0 in October](https://github.com/vavr-io/vavr/releases). Its `Try` captures exceptions, which makes it the easier one to overuse.

Kotlin's standard library also has a type named `Result`, and it's something else. The failure side of `kotlin.Result` is always a `Throwable`, and its [design document](https://github.com/Kotlin/KEEP/blob/main/proposals/stdlib/KEEP-0127-result.md) says it "is not designed to represent domain-specific error conditions." When this book says `Result` without a package name, it means the forty lines above.

What none of these gives you in Java is pleasant syntax once three or four steps depend on each other. We'll run into that in the next chapter, and it's the reason we change languages there.

Until then the rule fits in a code review comment. If the caller would do something different because of this failure, put it in the return type. If all the caller can do is pass it up, throw.
