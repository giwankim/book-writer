# Chapter 18. What to Keep, What to Leave

You have four payout services in front of you, and they give the same thirteen answers. Which one would you deploy on Monday?

I would deploy the first, the Spring and JPA one. It's correct, it's the shortest, and any Java developer you hire can read it on the day they arrive. Then, over the following weeks, I'd move a few things from the second one into it. If the team wrote Kotlin and expected the rules to keep growing, I'd start from the second. The third and fourth I'd deploy only for a team that had asked itself some questions first, and most of this chapter is about those questions.

That may sound like a poor return on four chapters about effect systems. I don't think it is. When a colleague says "we should use ZIO" or "we should use Effect", you can now ask what for, and understand the answer.

## Don't virtual threads settle it?

You will hear that they do. For years the usual reason to accept a wrapper type like `Future` or `ZIO` in a JVM service was that threads were expensive, so blocking one was a waste. Since JDK 21 there are virtual threads, which are cheap to block. I made 1,000 blocking calls of 200 milliseconds each, first with a pool of 200 threads and then with a virtual thread for each call. The pool took about 1,100 milliseconds, just over the full second that the arithmetic demands. The virtual threads took under 300. The code in both cases was ordinary blocking Java, and only the executor was different.

John De Goes, who created ZIO, saw it coming. In [a discussion among Scala developers](https://contributors.scala-lang.org/t/impact-of-loom-on-functional-effects/5821) in July 2022, before virtual threads were final, he wrote: "If you were using a functional effect system (or Future) purely for async programming, then after Loom arrives, there is no need to use a functional effect system anymore." Coming from him, that's worth taking at its word. If waiting cheaply was all you wanted, you're done: turn on virtual threads and keep your code.

He went on to say what he thought his users were there for: "compositional timeouts, races, parallelism", resource safety when things run concurrently, typed errors, and context. That list should look familiar. It's most of our six promises.

A few weeks later Adam Warski of SoftwareMill published [a comparison](https://softwaremill.com/implementing-raft-using-project-loom/) in which he had built the same consensus algorithm, Raft, once with ZIO and once with the preview of virtual threads. "Loom has the upper hand when it comes to syntax familiarity and simpler types (no viral Future / IO wrappers)," he concluded. "ZIO, on the other hand, wins in its interruption implementation, testing capabilities, and uniformity." His company later released a library for the direct style, so he has a stake too, though in 2022 he gave points to both sides.

Here is the comparison for our service. Each cell is something we've done or run into in the earlier chapters.

| Promise | Java 25, virtual threads | Kotlin coroutines, Arrow | ZIO, Effect |
|---|---|---|---|
| Sequencing | statements | statements, `bind()` | `for`, `yield*` |
| Typed errors | sealed results, by hand | `Either` | in the type |
| Dependencies | constructor | constructor | in the type |
| Time and retries | client timeouts, a loop | `withTimeoutOrNull`, `Schedule`, virtual time | `timeout`, `retry`, test clock |
| Cancellation | thread interrupts | built in, can be swallowed | built in, never swallowed |
| Resources | `try`-with-resources | `resourceScope` | `Scope` |

Every row has an entry in every column. Any of the three could run Fairground. What changes from left to right is how much is checked for you and how well the pieces fit together, and also how much of your code has to be written in the library's terms.

The Java column has a gap in the cancellation row, which is due to be filled. *Structured concurrency*, the API that ties child tasks to their parent the way coroutine scopes do, is a preview feature in JDK 25, 26 and 27, and as of December 2026 it's scheduled to become final in JDK 28, due in March 2027. If your service fans out to five suppliers and must stop the other four when one fails, that release matters more to you than any library in this book.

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

The database row holds the explanation, and Chapter 11 already gave it for Kotlin: we left JPA, so the SQL and the mapping are ours. Take that row away and the four stand at 493, 495, 471 and 575, with the Effect version carrying an HTTP server that the others get from a framework or a library. So neither the pure core nor the effect types changed the size of the rules or the workflow by much, in either direction. Line counts say nothing about quality, but somebody will maintain those 150 to 190 extra lines of SQL and mapping, and you should decide on purpose that you want them. You can also keep JPA and do most of what follows.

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

I looked for a controlled study, or even a careful before-and-after comparison, of teams using ZIO, Effect or Cats Effect. I didn't find one. What we have are stories, and the people who tell them have interests.

| Who | Where they stand |
|---|---|
| John De Goes | Created ZIO; his company, Ziverge, is a commercial partner for Effect |
| The Effect team | Make the library and ran the benchmarks they publish |
| Adam Warski | His company makes Ox, a direct-style library |
| epolanski | A user of Effect for years, and a public advocate |

An interest doesn't make a statement false. It does tell you which questions to ask next.

Robin Kåveland has written about [a migration his team gave up](https://kaveland.no/posts/2024-05-16-porting-from-cats-effects-to-zio/). They had a Scala code base of roughly 150,000 lines, by his own uncertain estimate, much of it on Cats Effect, and tried moving it to ZIO. Replacing the types took him about a day. Then a failing test showed that some functions which claimed to be pure threw exceptions. Cats Effect had treated those as ordinary failures, ZIO treats them as defects, and nobody could say where else the code relied on the difference. To take that risk "for very uncertain benefits", he wrote in 2024, didn't seem worth it. He was happy with Cats Effect, and still found that with this kind of ecosystem "it's hard to gradually adopt it." The compiler had found every type that changed. It couldn't find the behavior that did.

An engineering director who writes as kylethe0 [described on Reddit](https://www.reddit.com/r/scala/comments/1url3kk/why_people_are_leaving_scala/owio5i4/) how an organization that had built a large data platform in Scala now mostly maintains it, and does more and more of its new work in Python or Go. The technical reasons included a fragmented ecosystem, hiring and the cost of migrations, and conflicts in the community weighed heavily as well. That is a story about a language, more than about effects, but if you choose ZIO you choose Scala with it.

On the other side there are contented users, and they can be more careful than you'd think. epolanski, who has used Effect for more than five years, has [claimed](https://news.ycombinator.com/item?id=48333656) that "nobody adopting it has ever gone back", which is one person's impression. A month later, in June 2026, he [also wrote](https://news.ycombinator.com/item?id=48733115): "I wouldn't personally recommend effect without a solid champion in the team and without having the complexity needs for it …"

That's an advocate naming two conditions, and I'd adopt them both. I haven't found a detailed account by a backend team that removed an effect system after living with it. That may mean it seldom happens, or that nobody enjoys writing that post.

## When I would leave it alone

If the service mostly stores what it's given and reads it back, there are no rules to protect and no failures to compose. A controller and a repository are enough, and a pure core would have nothing in it.

If one person on the team wants it and the others are being polite, wait. The champion will take another job someday, and the code will still be there. A fair test is whether two other people can fix a bug in a trial service while the champion is on vacation.

If the code sits deep inside a framework that wants exceptions, annotations and thread-bound transactions, every method you convert needs an adapter on both sides. A user and self-described fan of Effect [put it this way](https://www.reddit.com/r/typescript/comments/1gejqf1/can_anyone_share_any_productionlevel_experience/ludpdez/): "it definitely has questionable value if you try to put it deep in an existing codebase."

So when is it worth it? When the hard part of the service is the coordination: several slow systems called at once, limits inside limits, work that must be cancelled and cleaned up, and policies you want to test without waiting. When it's a new service, or one with a clear edge. And when a few people on the team want to learn it and have the time to. TypeScript teams will get there sooner than Kotlin teams, because their language gives them less to begin with.

```mermaid
flowchart TB
  A{Rules hard to change?} -->|no| B[Leave it alone]
  A -->|yes| C[Pure core, sealed types]
  C --> D{Coordination hard too?}
  D -->|no| E[Stop there]
  D -->|yes| F{Kotlin team?}
  F -->|yes| G[Coroutines and Arrow]
  F -->|no| H{Two people keen?}
  H -->|yes| I[Trial, one service]
  H -->|no| J[Virtual threads]
```
Figure 1. Questions to ask before you add a library

Most services I'd put through this chart leave it in the upper half, before the word "effect" has come up.

### If you try one

Choose a service with a difficult neighbor, like our bank, because a trial on an easy service teaches you only the syntax. Keep the rules out of the library, as we did in both versions; then the trial can be undone by rewriting a workflow and a few adapters, and the part with the business knowledge in it survives either way. Set up the library's own error reports before the first deployment, since the first incident is a bad time to learn about them.

Agree beforehand on what would make you stop, and write it down. I'd ask three things after a couple of months. Has somebody other than the champion fixed a production problem in it? Did the tests with a virtual clock find anything, or save anyone some waiting? And when we look at the retries, timeouts and cleanup in the comparable service next door, would we want them written this way? If the answers are lukewarm, you have a working service and a core to reuse, and the team knows more about cancellation than it did. Kåveland's team ran two effect systems side by side at the time he wrote. He said it was working out fine so far, and I'd still take care to avoid that position. One service that is different is an experiment. A half-converted code base is a cost you pay every day.

## Five things to keep without a library

This is the part I'd like you to take away even if you never write another `flatMap`. All of it works in the Java and the frameworks you already have.

1. **Make decisions in plain functions.** Give the rule its facts as arguments and let it return an answer. `decide` was the same few lines in four languages, and its tests never needed a mock.
2. **Parse once, at the edge.** Turn the raw request into a `Money`, a `Memo`, a `PayoutId`, and let the rest of the code rely on them.
3. **Give each state its own type.** A sealed interface and records cost you a file. In return, a failed payout can't carry a bank reference, and the compiler lists what to fix when you add a state.
4. **Translate failure once, at each boundary.** One place decides that a refusal rolls back, one turns it into a 409, one turns a network error into "no answer". Everywhere else it's a value or an exception, and nobody guesses.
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
