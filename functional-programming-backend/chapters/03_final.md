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

As of JDK 27, Java has no built-in syntax for copying a record with one component changed, so `withAvailable` is written by hand. That's fine for a component or two. For a record with ten components it gets tedious, and it's often a hint that the record wants splitting. Kotlin's data classes have `copy`, and the Kotlin version of the method is a single expression.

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

And the database changes, naturally. Tomas has $8,500.00 and then he has $8,020.00, and no style of programming will alter that. Immutability in the code means the row is the only thing that changes, in a transaction, on purpose. The values in memory are snapshots of it. JPA works on a different idea, where the object stands for the row and changing one changes the other, and it doesn't combine well with what we're doing here. We'll settle that in Chapter 11, when we write the repository.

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
