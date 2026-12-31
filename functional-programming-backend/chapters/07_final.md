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

## Three Methods You Already Use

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

With plain `map` each of these would have come out nested: an `Optional<Optional<Integer>>`, a stream of streams, a `Result` holding a `Result`. In all three cases `flatMap` exists because the step itself returns the wrapped type, and one layer is enough.

What differs is what happens *between* the steps. `Optional` goes on only if there's something to go on with. `Stream` runs the next step once for every element so far and gathers the answers. `Result` goes on if the last step said Ok, and otherwise keeps the reason. None of that appears in the calling code. Each type has its own policy for getting from one step to the next, and `flatMap` is where the policy is written down.

You may know a fourth. `CompletableFuture.thenCompose` takes a function that returns another `CompletableFuture`, and its policy is to wait for the first before starting the second. It's `flatMap` under a different name.

## The Name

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

## Where Java Runs Out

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

Two levels are fine, and if you stay in Java this is a perfectly good place to be. You can also write the steps as the early returns we used in `WrapRefusals`. What Java doesn't have is a way to say "take the value out, or leave this method with the error" in a few characters. Kotlin, with a library called Arrow, does.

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

## The Same Steps, Laid Flat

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

## Chain, or Combine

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

Independence is worth money elsewhere too. Steps that don't need each other can run at the same time. Facebook built a Haskell library called [Haxl](https://doi.org/10.1145/2628136.2628144) on this observation. When engineers wrote data fetches in the combining style, the library could see which ones were independent, then batch them and run them concurrently without being asked. In the paper from 2014, whose authors call the results preliminary, a sample of 10,000 requests was run on production data, and switching off that automatic concurrency while leaving the cache on made the median request take 51 percent longer. A chain can't be sped up that way, because it hides from the library what it's going to ask for next. If you've ever turned three sequential calls into three parallel ones, you made the same move by hand, after checking for yourself that none of them needed the others.

## Kotlin's Other Ways to Fail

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

## Reading It Back

In 2008 Conor McBride and Ross Paterson published the [paper that introduced applicative functors](https://doi.org/10.1017/S0956796807006326). It contains a sentence that would have stopped most of us cold twenty pages ago: "if you want a Monad, that's good; if you only want an Applicative functor, that's even better!"

Try it now. If your steps depend on each other, chain them, and that's fine. If they don't, combine them, and you'll get more in return: all three errors, or three calls at once. It's advice about payout forms.

### Key Points

- `Optional`, `Stream`, and `Result` share one `flatMap` signature. They differ in what they do between steps.
- A monad is a type with a way to put a value in and a way to chain dependent steps, where grouping doesn't change the answer.
- `either { … bind() … }` is nested `flatMap` written as a list of steps. The first `Left` ends the block. Don't wrap a `bind()` in a broad `catch`.
- Chain steps that need earlier answers. Combine steps that don't, and you can report every error or run them in parallel.
