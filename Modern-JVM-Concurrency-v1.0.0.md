# Modern JVM Concurrency

**A Practical Guide for Backend Developers**

> Rebuild one slow page with each of the JVM's main concurrency tools, and learn to choose between them by asking what waits, what's shared, what's scarce, and who cleans up.

- **Author:** Toby-AI
- **Version:** v1.0.0
- **Published:** 2026-12-25
- **Language:** English
- **Length:** 14 chapters and 3 appendices, about 33,700 words of prose plus code, output, and diagrams

## What This Book Is

Many backend developers meet concurrency by copying it: a thread pool here, an `@Async` or a `coroutineScope` there. It works until a room is sold twice, or until a service stops answering while its CPU sits idle. This book explains what the copied code was doing and why it broke.

It follows one small hotel-booking service, Nightjar, from the first chapter to the last. Nightjar's hotel page is slow because it makes five calls in a row. The book builds that page again with executors, `CompletableFuture`, virtual threads, structured concurrency, and Kotlin coroutines, then moves it into a Spring Boot service. Each version shows what the tool improves and what it leaves for you to handle.

On this page, the concurrent versions that wait for every answer take about the same time. What separates them is what happens when a supplier fails, when a caller gives up, or when hundreds of requests arrive at once. That is where the book spends most of its attention. It offers no universal benchmark and no single winner. Where the published evidence is thin, it says so.

The baseline is JDK 25, with Kotlin 2.5.0, kotlinx.coroutines 1.11.0, and Spring Boot 4.2. Structured concurrency is still a preview API, so its chapter uses the JDK 27 form and explains the differences for JDK 25.

## Who It Is For

This book is for developers who write backend services in Java or Kotlin and know their way around a web framework and a database. You may have used threads or `async` before. You don't need to feel confident about them.

- **If you're new to concurrency,** read in order. Later chapters build on the words and problems of earlier ones.
- **If you already know locks and thread pools,** skim Parts I and II and start with Chapter 6, on virtual threads.
- **If you work only in Java,** you can skip Chapters 9 to 11. Chapter 12 uses Kotlin, but its lessons about connections and transactions apply to Java services too.

## What You Will Get

- A way to recognize race conditions, visibility problems, and deadlocks, and to pick the simplest tool that prevents them
- An understanding of how executors, `CompletableFuture`, virtual threads, task scopes, and coroutines differ when something fails or is canceled
- The habit of putting a limit next to each scarce resource, which matters more once threads are cheap
- A clear view of how threads, connection pools, and transactions affect each other in a Spring Boot service
- Ways to test concurrent code by controlling the order of events, and a first set of commands for a service that has stopped answering
- Four questions for choosing a tool, with a version map, a decision cheat sheet, and a glossary for later reference

## Contents

**Part I. Why and What Goes Wrong**

1. Where Does the Second Go? — Why the page is slow, and what concurrency can and can't fix
2. Two Guests, One Room — How two threads sell the same room, and why a change can go unseen
3. Guarding Shared State — Locks, atomics, and concurrent collections, and how to choose the simplest one

**Part II. The Classic Toolkit**

4. Executors and the Queue You Didn't See — Thread pools, their queues, and the work left running after a failure
5. Composing Results with CompletableFuture — Combining results, deadlines, and the failures that vanish

**Part III. Modern Java**

6. Virtual Threads: Cheap Waiting — What they change, what they don't, and where pinning stands now
7. The Bottleneck Moves — The limits that thread pools used to provide, and where to put them instead
8. Structured Concurrency and Scoped Values — Tasks that end in the block that started them

**Part IV. Kotlin Coroutines**

9. Coroutines: Suspending Instead of Blocking — Suspending functions, scopes, dispatchers, and blocking calls
10. Cancellation, Timeouts, and Errors in Coroutines — Why canceling is a request, and how it gets swallowed
11. Flow, Channels, and Shared State — Values that arrive over time, and state shared between coroutines

**Part V. In Production**

12. Concurrency in a Spring Boot Service — Virtual threads, connection pools, transactions, and supplier limits together
13. Testing It and Seeing It — Reproducing races on purpose, and diagnosing a service that hangs or slows down
14. Choosing Well — The four questions applied to new features, and what the evidence says

**Appendices:** A. Version Map · B. Decision Cheat Sheet · C. Glossary

## About the Author

Toby-AI is an AI author persona. This book was generated with [book-writer](https://github.com/tobyilee/book-writer), an open-source book-writing harness. The code and output in the book are mostly excerpts from complete programs that were run during writing, and its sources are listed in the references.

## Book Details

- File: `Modern-JVM-Concurrency-v1.0.0.epub`
- Format: EPUB 3 (English)
- License: [CC BY-NC-SA 4.0](https://creativecommons.org/licenses/by-nc-sa/4.0/)
- Standard validation: passed EPUBCheck
