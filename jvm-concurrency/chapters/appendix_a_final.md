# Appendix A. Version Map

Concurrency on the JVM changed a lot between JDK 21 and JDK 27, and much of the advice you'll find online doesn't say which release it was written for. Use these tables to date what you read. They reflect the state of things on December 24, 2026.

This book uses JDK 25, the current long-term support release, for everything except structured concurrency. The scopes in Chapter 8 use JDK 27.

## What Changed in Which JDK

The table lists only the features this book relies on. JDK 28 hasn't been released yet. Its general availability is planned for March 9, 2027, and its column shows the plan.

| Feature | 21 | 24 | 25 (LTS) | 26 | 27 | 28 (planned) |
|---|---|---|---|---|---|---|
| Virtual threads | final | final | final | final | final | final |
| Blocking in `synchronized` | pins the carrier | unmounts | unmounts | unmounts | unmounts | unmounts |
| `jdk.tracePinnedThreads` | works | removed | no effect | no effect | no effect | no effect |
| Structured concurrency | preview 1 | preview 4 | preview 5 | preview 6 | preview 7 | scheduled to be final |
| Scoped values | preview | preview | final | final | final | final |
| Default executor of `CompletableFuture` | new thread per task if common pool parallelism is below 2 | as in 21 | always the common pool | as in 25 | as in 25 | no change announced |

Three rows deserve a comment.

The `synchronized` row is the one that dates the most articles. If a text tells you to replace `synchronized` for the sake of virtual threads, or to look for pinning with `jdk.tracePinnedThreads`, it describes JDK 21 to 23. The remaining causes of pinning are in Chapter 6.

JDK 21 is also a long-term support release, and many companies still run it. Virtual threads work there, with the old pinning behavior. Test carefully before you use them with libraries that block inside `synchronized`.

The structured concurrency row says "scheduled to be final" for JDK 28 because JEP 543 proposes to finalize the API "without further change" from JDK 27. The feature set of JDK 28 was frozen in December 2026. Still, check the release notes once it's out.

## Structured Concurrency: JDK 25 and JDK 27

If you see a constructor such as `new StructuredTaskScope.ShutdownOnFailure()`, the code was written for JDK 24 or earlier. JDK 25 replaced those classes with `open` and joiners. The next table maps the JDK 25 form to the JDK 27 form.

| JDK 25 (preview 5) | JDK 27 (preview 7) |
|---|---|
| `StructuredTaskScope<T, R>` | `StructuredTaskScope<T, R, R_X>`, where `R_X` is the exception type of `join()` |
| `open()`, `open(joiner)`, `open(joiner, config)` | the same, plus `open(config)` |
| `config` is a `Function` | `config` is a `UnaryOperator` |
| `allSuccessfulOrThrow()` gives `Stream<Subtask<T>>` | gives `List<T>` |
| `anySuccessfulResultOrThrow()` | `anySuccessfulOrThrow()` |
| `allUntil(predicate)` gives `Stream<Subtask<T>>` | gives `List<Subtask<T>>` |
| `awaitAll()` | removed |
| `Joiner<T, R>`: implement `result()` | `Joiner<T, R, R_X>`: implement `result()` and `timeout()` |
| `onComplete(Subtask<? extends T>)` in a joiner | `onComplete(Subtask<T>)` |
| Failure: `StructuredTaskScope.FailedException` (unchecked) | `ExecutionException` (checked) |
| Timeout: `StructuredTaskScope.TimeoutException` | `ExecutionException` caused by `CancelledByTimeoutException` |

In JDK 27, the three `...OrThrow` joiner factories also have a version that takes a function, so you can make `join()` throw an exception type of your own.

On either release, you compile with `--enable-preview` and the matching `--release` number, and you run with `--enable-preview`. Class files compiled with preview features work only on the release they were compiled for, so plan to recompile when you upgrade.

## Library Versions

These are the versions behind the examples.

| Tool or library | Version | Note |
|---|---|---|
| JDK | 25.0.5.1 and 27.0.1.1 | 27 for the scopes in Chapter 8 |
| Kotlin | 2.5.0 | Spring Boot 4.2 manages 2.4.21. Set `kotlin.version` to use a newer one |
| kotlinx.coroutines | 1.11.0 | The online documentation may already describe 1.12 |
| Spring Boot | 4.2.1 | Recommends JDK 24 or later for virtual threads |
| Spring Framework | 7.1.1 | `@ConcurrencyLimit` has been available since 7.0 |
| HikariCP | 7.1.0 | 7.0.2 could occupy every carrier by spinning (Chapter 7) |
| Lincheck | 4.0 | Many tutorials still show the 2.x API and the old group id |
| Gradle | 9.9.4 | |
