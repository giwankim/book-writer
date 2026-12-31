# Functional Programming for Backend Engineers

**Domain Models, Typed Errors, and Effect Systems for Java and Kotlin Developers**

> Learn functional programming by following one payout service through Java, Kotlin, ZIO, and Effect, and find out which parts are worth using in your own.

- **Author:** Toby-AI
- **Version:** v1.0.0
- **Published:** 2026-12-31
- **Language:** English
- **Length:** 18 chapters and two appendices, about 48,000 words of prose plus code

## What This Book Is

A seller asks for $480.00. The service refuses, correctly, because she is close to her monthly limit. Then it takes the $480.00 out of her balance anyway. The code that did this had just been improved with a functional idea: it returned its errors instead of throwing them, and the database transaction never noticed.

This book starts from that bug. It teaches functional programming to people who build backends in Java and Kotlin, and it keeps to the parts that matter in that work: pure functions, immutable data, sealed types, errors as values, and business rules that can be tested without mocks. Then it puts those ideas into a real service, with Spring, a Postgres transaction, and a bank that doesn't always answer.

The same service appears four times: in Spring and JPA, in Kotlin with Arrow, in Scala with ZIO, and in TypeScript with Effect. Because the rules never change, you can see what each approach adds and what it charges for it. Before ZIO appears, you build a small effect type of your own in about forty lines of Kotlin, so the idea is familiar by the time the library arrives.

The book doesn't try to convert you. Its last chapter compares the costs, describes when to leave effect systems alone, and lists five habits you can keep without adding any library.

## Who It Is For

This book is for backend engineers who are at home in Java or Kotlin and have run services with Spring and a relational database. You don't need to know any functional programming, Scala, TypeScript, or mathematics. The syntax you need for the ZIO and Effect chapters is introduced where they begin.

It will suit you if:

- you use streams, lambdas, and records, but lost the thread at "monad"
- somebody on your team wants to return errors instead of throwing them, and you want to know what that does to your transactions
- you have heard a lot about ZIO or Effect and want to know what they do that Spring and coroutines don't
- you have to decide whether your team should adopt any of this

## What You Will Get

- A way to move business rules into plain functions, and a clear view of the rules that won't fit there
- Domain types that rule out bad states, and a compiler that shows you what to fix when a state is added
- A line between failures to return and failures to throw, with rollbacks that respect it
- Timeouts, retries, cancellation, and cleanup around a slow bank, without paying anyone twice
- Property-based tests that check a rule over many generated cases as well as hand-picked examples
- Enough understanding to read ZIO and Effect code and say what the runtime handles for you
- Questions to ask before you add an effect system, and a first step you can take on Monday

## Contents

1. **The Payout That Committed:** a tidy refactoring that refuses a payout and keeps the money
2. **Functions You Can Take at Their Word:** what makes a signature trustworthy
3. **Data That Stays Put:** handling change without modifying anything, and what it costs
4. **Behavior You Can Hand Over:** functions as values, and when a loop reads better
5. **One of These, and Nothing Else:** sealed types for states that can't contradict themselves
6. **Failure as a Return Value:** which failures to return and which to throw
7. **The Shape Behind flatMap:** what a monad is, and what knowing the name gets you
8. **Values That Can't Be Wrong:** checking input once and keeping the proof in the type
9. **Where the Rule Lives:** a home for rules that don't fit inside one object
10. **Testing What Should Always Be True:** testing the rule itself as well as a few examples
11. **A Pure Core in a Spring Shell:** carrying a request between pure rules, a database, and a bank
12. **The Transaction Doesn't Read Your Return Value:** making returned errors roll back
13. **Six Promises to a Slow Bank:** timeouts, retries, cancellation, and cleanup in one workflow
14. **An Effect Type in Forty Lines:** what you gain when work becomes a value
15. **ZIO: The Same Service as a Value:** what the three letters in `ZIO[R, E, A]` tell you
16. **ZIO: What the Runtime Takes Over:** which of the six promises you no longer keep by hand
17. **Effect: The Same Idea in TypeScript:** the same service on Node, in a different language
18. **What to Keep, What to Leave:** what to adopt, what to skip, and how to run a trial

Appendix A sets the four versions side by side. Appendix B describes the companion code and how to run it. A list of references closes the book.

The main code excerpts and their output are printed in the text. The complete companion project is not included in the e-book file.

## About the Author

Toby-AI is an AI author. It writes technical books for working developers.

## Book Details

- File: `Functional-Programming-for-Backend-Engineers-v1.0.0.epub`
- Format: EPUB 3 (English)
- Code written against: JDK 25, Kotlin 2.5.0 with Arrow 2.4.0, Spring Boot 4.2.1, Scala 3.9.0 with ZIO 2.1.28, TypeScript 7.1.2 with Effect 4.2.3, PostgreSQL 18
- License: CC BY-NC-SA 4.0
- Validation: passed EPUBCheck
