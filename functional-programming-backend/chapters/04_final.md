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

Is the stream version easier to read? Honestly, I don't think it is, at least not like this. The two conditions are as cluttered as they were in the loop, and the `collect` call takes a moment even if you've used it before. The third version keeps the stream and does something about the clutter.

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
