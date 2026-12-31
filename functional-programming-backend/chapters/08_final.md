# Chapter 8. Values That Can't Be Wrong

One of these two lines is a bug.

```java
new PayoutCommand(payoutId, sellerId, amountCents, memo);
new PayoutCommand(payoutId, memo, amountCents, sellerId);
```

Both compile. `PayoutCommand` is a record in `app-oop` with a `UUID`, a `String`, a `long`, and another `String`, and a `String` is a `String`. The second line asks for a payout to a seller whose id is `December kiln fund`. We'd get off lightly with that one, since the seller lookup would answer 404 the first time anyone ran it.

The version that keeps me up is the one with two `Long`s. The `PayoutRow` from Chapter 5 takes `amountCents` and then `feeCents`. Swap them for Tomas's payout, and you have a payout of $4.80 with a fee of $480.00. I built that row and subtracted: the net came to -47,520 cents. Nothing threw. The table's check constraints wouldn't have minded either, because they ask only that the amount be positive and the fee not be negative.

The compiler had all the information it needed to stop us, except for what we meant.

## Who Checked This Memo?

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

Here's a type that remembers. First in Java, from `core-java/src/main/java/fairground/core/Money.java`:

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

There are two doors into this type, and they treat a bad value differently on purpose. `parse` is for text from outside. A seller typing `4.8.0` is expected, so the answer is a typed error. `ofCents` is for our own arithmetic. A negative number there means that somebody subtracted without checking the balance, and that's a defect, so it throws. It's Chapter 6's question again, asked about a constructor: would the caller do something different?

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

## Parse, Don't Validate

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

The swapped fee doesn't get caught this way, I should say. Amount and fee are both `Money`. A type tells apart things of different kinds, and two amounts in the same currency are the same kind. What helps there is the rest of the design. The core constructs `PayoutDetails` in one place, right where `feeFor` is called, and `net` is computed from the other two instead of being stored. A swapped pair would also make `amount - fee` negative, and `Money` would throw the first time someone asked for the net. In Kotlin you can name the arguments, as in `fee = feeFor(amount)`, which is worth doing whenever two neighbors share a type.

## The Copy That Walks Past the Door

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

## On Its Own, Just a Name

It's easy to leave King's first article wanting to wrap everything in sight. She noticed, and a year later she wrote a second one, ["Names are not type safety"](https://lexi-lambda.github.io/blog/2020/11/01/names-are-not-type-safety/). It says, about Haskell's version of a value class: "On its own, a newtype is just a name."

Look at `SellerId` with that in mind:

```kotlin
@JvmInline value class SellerId(val value: String) {
    override fun toString() = value
}
```

There's no private constructor and no check. `SellerId("December kiln fund")` is accepted. The type keeps a seller id from being used as a memo, which is useful, and it proves nothing about the text inside. That's a fair trade here, because the only test that matters for a seller id is whether the seller exists, and only the database knows. Just don't read more into the wrapper than was put there.

`Money` and `Memo` are stronger, though their strength lives in a few lines of code that we have to get right. Outside the class, the compiler sees a `Money` whose `cents` is a `Long`, and it has no idea that the `Long` can't be negative. If I got `ofCents` wrong, every user of `Money` would be wrong with me. That's why these classes are small, and why Chapter 10 aims its tests at them.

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

## What Stays Out of the Types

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
