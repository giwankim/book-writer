# 웹 리서치: Functional Programming for Backend Engineers

- 검색·확인 시점: 2026-12-31. 버전은 모두 "2026-12-31 기준"
- 장르 tech-book, 책 언어 `en` (영어 출처 우선)
- 인용 표기: `> "..."`는 내려받은 원문 텍스트와 글자를 대조한 문장이다. 원문을 열지 못하고 검색 요약으로만 본 것은 따옴표 없이 **의역**으로 적었다. `[...]`는 중략
- 검색 순서: 레지스트리·공식 문서·1차 글 → 비판 → 사례

---

## 예제용 기준표

### A. 버전과 좌표

| 도구 | 최신 안정판 (확인일 2026-12-31) | 빌드 좌표 | 비고 | 출처 |
|---|---|---|---|---|
| JDK (LTS) | 25 (GA 2025-09-16) | toolchain 25 | 26과 27은 LTS가 아니다 | https://openjdk.org/projects/jdk/25/ |
| JDK (최신) | 27 (GA 2026-09-15) | | JDK 28은 Rampdown Phase One, 기능 동결, GA 예정 2027-03-09 | https://openjdk.org/projects/jdk/27/ , /28/ |
| Kotlin | 2.5.0 (2026-12-02) | `kotlin("jvm") version "2.5.0"` | 2.5.20-Beta1은 프리릴리스. Maven `<release>` 태그가 베타를 가리키니 주의 | https://kotlinlang.org/docs/whatsnew25.html |
| kotlinx.coroutines | 1.11.0 | `org.jetbrains.kotlinx:kotlinx-coroutines-core:1.11.0` | 1.12.0-rc01은 RC | Maven Central |
| kotlinx.collections.immutable | 0.5.2 | `org.jetbrains.kotlinx:kotlinx-collections-immutable:0.5.2` | 아직 1.0 전. 0.5.0부터 `add`/`put`/`remove` → `adding`/`putting`/`removing` 개명 | GitHub README, CHANGELOG |
| Arrow | 2.4.0 (2026-12-16) | `io.arrow-kt:arrow-core`, `arrow-fx-coroutines`, `arrow-fx-stm`, `arrow-resilience`, `arrow-optics` (모두 2.4.0) | optics는 이제 컴파일러 플러그인: `id("io.arrow-kt.optics") version "2.4.0"`. KSP 방식과 빈 `companion object`는 옛 방식 | https://github.com/arrow-kt/arrow/releases |
| Vavr | 1.1.0 (2026-10-10) | `io.vavr:vavr:1.1.0` | 1.0.0은 2026-02-09. 2.0.0 작업 중 | https://github.com/vavr-io/vavr/releases |
| jqwik | 1.10.2 (2026-10-10) | `net.jqwik:jqwik:1.10.2` | Anti-AI 사용 조항 있음 (자료 27) | https://github.com/jqwik-team/jqwik/releases |
| Kotest | 6.3.0 (2026-12-18) | `io.kotest:kotest-runner-junit5`, `kotest-property`, `kotest-assertions-arrow` (모두 6.3.0) | | Maven Central |
| JUnit Jupiter | 6.1.3 | `org.junit.jupiter:junit-jupiter:6.1.3` | 6.2.0-M1은 마일스톤 | Maven Central |
| kotlin-result | 2.3.1 (2026-03-14) | `com.michael-bull.kotlin-result:kotlin-result:2.3.1` | Arrow의 가벼운 대안 | Maven Central |
| Spring Boot / spring-tx | 4.2.1 / 7.1.1 | `org.springframework.boot:spring-boot:4.2.1` | Spring Data JDBC 4.2.1 | Maven Central |
| jOOQ / Exposed | 3.21.10 / 1.6.2 | `org.jooq:jooq`, `org.jetbrains.exposed:exposed-core` | | Maven Central |
| PCollections | 6.0.0 (2026-12-31) | `org.pcollections:pcollections:6.0.0` | 확인 당일 릴리스 | Maven Central |
| Scala 3 LTS | 3.9.0 | `org.scala-lang:scala3-library_3:3.9.0` | **LTS가 3.3.x에서 3.9.x로 바뀜.** 3.3.9는 이전 LTS, 2027년 9월 종료 | https://www.scala-lang.org/download/ |
| Scala 3 Next | 3.10.1 | `scalaVersion := "3.10.1"` | 3.10.2는 RC4 | 같은 곳 |
| Scala CLI | 1.20.0 (2026-12-16) | `//> using dep dev.zio::zio:2.1.28` | 이 환경에 없어 실행 확인은 못 함 | Maven Central |
| ZIO | 2.1.28 (2026-12-13) | `"dev.zio" %% "zio" % "2.1.28"`, `zio-test` 같은 버전 | 다음 마이너 2.3.0 준비 중. ZIO 3는 Maven Central 산출물도 공식 발표도 찾지 못함 | https://github.com/zio/zio/releases |
| ZIO HTTP | 3.12.1 | `dev.zio::zio-http:3.12.1` | | Maven Central |
| Cats Effect | 3.7.2 (2026-12-28) | `"org.typelevel" %% "cats-effect" % "3.7.2"` | cats-core 2.13.0 | https://github.com/typelevel/cats-effect/releases |
| Kyo | 1.0.0-RC7 (2026-09-28) | `io.getkyo::kyo-core:1.0.0-RC7` | **아직 RC.** GitHub 플래그는 정식처럼 보이니 버전 문자열로 판단 | https://github.com/getkyo/kyo/releases |
| Ox | 1.1.3 (2026-12-14) | `"com.softwaremill.ox" %% "core" % "1.1.3"` | JDK 21+ | https://github.com/softwaremill/ox |
| TypeScript | 7.1.2 (2026-12-17) | `npm i -D typescript@7.1.2` | | npm |
| Effect | **4.2.3** (2026-12-30) | `npm i effect@4.2.3` | 4.0 정식은 2026-09-30. 3.x는 npm 태그 `prev` = 3.22.6 (2026-12-02) | npm, 자료 30 |
| fp-ts / neverthrow / fast-check | 2.16.11 (2025-08) / 8.2.0 (2025-02) / 5.0.1 | npm | fp-ts는 Effect 조직에 합류 | npm |

### B. 언어 기능 상태 (2026-12-31 기준)

| 기능 | 상태 | 출처 |
|---|---|---|
| Records / Sealed classes | 정식 — JDK 16 (JEP 395) / 17 (JEP 409) | openjdk.org/jeps |
| Record patterns / Pattern matching for switch | 정식 — JDK 21 (JEP 440, 441) | 같은 곳 |
| Scoped values / Flexible constructor bodies | 정식 — JDK 25 (JEP 506, 513) | 같은 곳 |
| Structured concurrency | JDK 25(5차)·26(6차)·27(7차, JEP 533) **preview**. JDK 28에서 정식화 예정 (JEP 543) | 같은 곳 |
| Primitive types in patterns | **preview** — JDK 27에서 5차 (JEP 532). JDK 28 JEP 목록에는 없음 | jdk/27, jdk/28 |
| Derived record creation ("withers") | **어느 JDK에도 없음.** JEP 468은 Candidate | https://openjdk.org/jeps/468 |
| Value objects (Valhalla) | JDK 28 **preview** 예정 (JEP 401) | jdk/28 |
| Lazy constants | JDK 27 3차 preview (JEP 531) | jdk/27 |
| Kotlin guard conditions in `when` | 정식 — 2.2.0 | whatsnew22 |
| Kotlin context parameters | 정식 — 2.4.0 (단, context arguments와 callable reference 제외) | whatsnew24 |
| Kotlin unused return value checker | 정식, **2.5.0부터 기본 `check` 모드로 켜짐**. 전체 적용은 `full` | whatsnew25, unused-return-value-checker |
| Kotlin name-based destructuring | 정식 — 2.5.0. `(val x, val y)`가 이름 기반, `val (x, y)`는 위치 기반 유지 | whatsnew25 |
| Kotlin rich errors (`T \| E`) | **출시되지 않음.** KEEP-0441 상태 "Design review" | 자료 6 |
| Kotlin full value classes / collection literals | Experimental — 2.5.0 / 2.4.0 | whatsnew25, 24 |
| data class `copy` 가시성 | 2.0.20부터 단계적 변경. 비공개 생성자에는 `@ConsistentCopyVisibility`를 직접 붙인다. 기본값 전환 완료 시점은 확인하지 못함 | whatsnew2020 |
| `kotlin.Result` | 반환형 제한은 1.5에서 해제. 에러는 `Throwable`만, 도메인 에러용이 아님 | 자료 5 |
| Scala capture checking | **experimental** | 자료 40 |

### C. API 시그니처 (컴파일·실행으로 확인)

확인 환경: JDK 25.0.5.1 / Kotlin 2.5.0 + Arrow 2.4.0 / Scala 3.9.0 + ZIO 2.1.28 / TypeScript 7.1.2 + Effect 4.2.3 + Node 26. 아래 예제 코드는 이 환경에서 컴파일하고 실행했다. Cats Effect·Kyo·Ox·jqwik·Kotest runner·ZIO Test·Spring 코드는 실행하지 않았다.

**Java 25**

```java
sealed interface Payment permits Card, Cash {}
record Card(String no, long amt) implements Payment {
  Card { if (amt < 0) throw new IllegalArgumentException("neg"); }   // compact constructor
}
record Cash(long amt) implements Payment {}

static String describe(Payment p) {
  return switch (p) {                                  // exhaustive, no default
    case Card(var n, var a) when a > 100 -> "big " + n;
    case Card c -> "card";
    case Cash(long a) -> "cash " + a;
  };
}

// --enable-preview (JDK 25-27)
try (var scope = StructuredTaskScope.open()) {
  var a = scope.fork(() -> 1);
  var b = scope.fork(() -> 2);
  scope.join();
  int sum = a.get() + b.get();
}
```

JDK 24까지의 `new StructuredTaskScope.ShutdownOnFailure()`는 25에서 없어졌다. 오래된 블로그 예제를 옮기지 말 것. 위 코드는 JDK 25에서 실행했다. JDK 27(JEP 533)은 `join()`이 던지는 예외의 타입 매개변수를 더했으므로 27로 예제를 맞추면 다시 컴파일할 것.

**Kotlin 2.5.0 + Arrow 2.4.0** (시그니처는 `arrow-kt/arrow` main의 소스)

```kotlin
// arrow.core.raise
inline fun <Error, A> either(block: Raise<Error>.() -> A): Either<Error, A>
inline fun <Error> Raise<Error>.ensure(condition: Boolean, raise: () -> Error)
inline fun <Error, B : Any> Raise<Error>.ensureNotNull(value: B?, raise: () -> Error): B
fun raise(r: Error): Nothing                       // Raise<Error> 멤버
fun <A> Either<Error, A>.bind(): A                 // Raise<Error> 멤버
```

```kotlin
sealed interface Problem { data object EmptyName : Problem; data class BadAge(val v: Int) : Problem }
data class Person(val name: String, val age: Int)

fun name(s: String): Either<Problem, String> = either { ensure(s.isNotBlank()) { Problem.EmptyName }; s }
fun age(i: Int?): Either<Problem, Int> = either {
  val n = ensureNotNull(i) { Problem.BadAge(-1) }
  ensure(n >= 0) { Problem.BadAge(n) }
  n
}

// fail-fast: ("", -1) -> Left(EmptyName)
fun failFast(n: String, a: Int?): Either<Problem, Person> =
  either { Person(name(n).bind(), age(a).bind()) }

// accumulate: ("", -1) -> Left([EmptyName, BadAge(-1)])
fun all(n: String, a: Int?): Either<NonEmptyList<Problem>, Person> =
  either { zipOrAccumulate({ name(n).bind() }, { age(a).bind() }) { x, y -> Person(x, y) } }

(1..4).mapOrAccumulate { ensure(it % 2 == 0) { "odd $it" }; it }   // Left([odd 1, odd 3])

context(r: Raise<Problem>) fun ctxAge(i: Int): Int = if (i < 0) r.raise(Problem.BadAge(i)) else i

@optics data class Addr(val city: String)          // companion object 불필요 (컴파일러 플러그인)
@optics data class User(val addr: Addr)
User.addr.city.modify(user) { it.uppercase() }

parZip({ 1 }, { 2 }) { a, b -> a + b }             // arrow.fx.coroutines
resourceScope { val db = install({ "db" }) { _, exitCase -> println(exitCase) } }

(Schedule.exponential<Throwable>(1.milliseconds) and Schedule.recurs(5)).retry { call() }  // arrow.resilience

fun STM.move(a: TVar<Int>, b: TVar<Int>, n: Int) { check(a.read() >= n); a.modify { it - n }; b.modify { it + n } }
atomically { move(a, b, 4) }                       // arrow.fx.stm

@ConsistentCopyVisibility
data class Email private constructor(val v: String) {
  companion object { fun of(s: String): Email? = if ('@' in s) Email(s) else null }
}
```

함께 확인한 함정: `runCatching { throw CancellationException("...") }`은 `Failure(CancellationException)`를 돌려준다. 취소를 삼킨다.

**Scala 3.9.0 + ZIO 2.1.28**

```scala
import zio.*
import zio.stm.*

enum AppError { case NotFound(id: Int); case Down }
trait UserRepo { def find(id: Int): IO[AppError, String] }
object UserRepo {
  def find(id: Int): ZIO[UserRepo, AppError, String] = ZIO.serviceWithZIO[UserRepo](_.find(id))
}
final class Live(prefix: String) extends UserRepo {
  def find(id: Int) = if id == 0 then ZIO.fail(AppError.NotFound(id)) else ZIO.succeed(prefix + id)
}
object Live { val layer: ZLayer[String, Nothing, UserRepo] = ZLayer.fromFunction(new Live(_)) }

UserRepo.find(0).catchAll { case AppError.NotFound(i) => ZIO.succeed(s"none$i"); case AppError.Down => ZIO.succeed("down") }
effect.retry(Schedule.exponential(1.milli) && Schedule.recurs(5))
ZIO.succeed(1).zipPar(ZIO.succeed(2))
ZIO.scoped(ZIO.acquireRelease(open)(close).flatMap(use))
for { f <- effect.fork; v <- f.join } yield v
TRef.make(10).commit
program.provide(Live.layer, ZLayer.succeed("user"))
// 진입점: object Main extends ZIOAppDefault { def run = program }
```

타입: `ZIO[R, E, A]` ≈ `R => Either[E, A]`, `ZLayer[-RIn, +E, +ROut]`, `Schedule[-Env, -In, +Out]`.
Gradle로 빌드하면 Java toolchain을 명시해야 했다(`-java-output-version 8` 오류). sbt·scala-cli 쪽은 확인하지 않음.

**TypeScript 7.1.2 + Effect 4.2.3**

```ts
import { Context, Data, Effect, Fiber, Layer, Schedule, Schema } from "effect"

class NotFound extends Data.TaggedError("NotFound")<{ readonly id: number }> {}
class Down extends Data.TaggedError("Down")<{}> {}

class UserRepo extends Context.Service<UserRepo, {
  readonly find: (id: number) => Effect.Effect<string, NotFound | Down>
}>()("UserRepo") {}

const Live = Layer.succeed(UserRepo, {
  find: (id) => id === 0 ? Effect.fail(new NotFound({ id })) : Effect.succeed("user" + id)
})

// catchTag 뒤에는 NotFound가 타입에서 사라진다
const program: Effect.Effect<string, Down, UserRepo> = Effect.gen(function*() {
  const repo = yield* UserRepo
  const a = yield* repo.find(1)
  const b = yield* repo.find(0)
  return a + b
}).pipe(Effect.catchTag("NotFound", (e) => Effect.succeed("none" + e.id)))

Effect.retry(Schedule.max([Schedule.exponential("1 millis"), Schedule.recurs(5)]))
Effect.scoped(Effect.acquireRelease(open, () => close))
Schema.decodeUnknownEffect(Schema.Struct({ name: Schema.String, age: Schema.Number }))(input)
Effect.all([a, b], { concurrency: "unbounded" })
const fiber = yield* Effect.forkChild(task); yield* Fiber.join(fiber)
Effect.runPromise(program.pipe(Effect.provide(Live)))
```

**Effect v3 → v4 이름 변화** (출처: https://github.com/Effect-TS/effect/tree/main/migration). 웹에 있는 예제 대부분이 v3이므로 그대로 옮기면 틀린다.

| v3 | v4 |
|---|---|
| `Context.Tag`, `Context.GenericTag`, `Effect.Tag`, `Effect.Service` | `Context.Service` |
| `class X extends Context.Tag("X")<X, Shape>()` | `class X extends Context.Service<X, Shape>()("X")` (인자 순서 반대) |
| `Effect.catchAll` / `catchAllCause` / `catchAllDefect` | `Effect.catch` / `catchCause` / `catchDefect` |
| `Effect.catchTag`, `catchTags` | 그대로 |
| `Effect.fork` / `forkDaemon` | `Effect.forkChild` / `forkDetach` |
| `Either` | `Result` |
| `yield* ref`, `yield* fiber`, `yield* option` | `Ref.get`, `Fiber.join`, `Effect.fromOption` |
| `Effect.gen(this, function*…)` | `Effect.gen({ self: this }, function*…)` |
| `Scope.extend` | `Scope.provide` |
| `effect/unstable/http` | `effect/http` (경로만 바뀜, API는 여전히 `@stability unstable`) |
| 별도 패키지 `@effect/platform`, `@effect/schema` | `effect`에 통합 |

`Schedule.both`는 4.2.3에 없다(직접 컴파일해 확인). 두 정책을 모두 만족할 때만 계속하려면 `Schedule.max([...])`.

---

## 1부. 언어와 라이브러리 상태

## 자료 1: JEP 543 — Structured Concurrency
- 출처: https://openjdk.org/jeps/543 (이력: JEP 428, 437, 453, 462, 480, 499, 505, 525, 533)
- 저자·날짜: OpenJDK, JDK 28 대상 (2026-12 기준)
- 신뢰성: 최상
- 핵심 주장: 관련 작업 묶음을 한 단위로 다룬다. 두 번의 incubator와 일곱 번의 preview를 거쳐 JDK 28에서 정식화를 제안한다.
- 인용 가능한 구절:
  > "Simplify concurrent programming by introducing an API for structured concurrency, which treats groups of related tasks running in different threads as single units of work."
  > "We here propose to finalize Structured Concurrency in JDK 28, without further change."
- 관련 섹션: 동시성, Loom과 effect system

## 자료 2: JEP 444 — Virtual Threads
- 출처: https://openjdk.org/jeps/444
- 저자·날짜: Ron Pressler, Alan Bateman (JDK 21, 2023)
- 신뢰성: 최상
- 핵심 주장: 가상 스레드의 목적은 속도가 아니라 규모다. 비동기 API를 피하고 요청당 스레드 스타일을 유지한다.
- 인용 가능한 구절:
  > "Virtual threads are not faster threads — they do not run code any faster than platform threads. They exist to provide scale (higher throughput), not speed (lower latency)."
  > "Most languages that have adopted syntactic coroutines have done so due to an inability to implement user-mode threads (e.g., Kotlin), legacy semantic guarantees (e.g., the inherently single-threaded JavaScript), or language-specific technical constraints (e.g., C++)."
- 관련 섹션: Loom 논쟁

## 자료 3: What's new in Kotlin 2.5.0 / 2.4.0
- 출처: https://kotlinlang.org/docs/whatsnew25.html , https://kotlinlang.org/docs/whatsnew24.html
- 저자·날짜: JetBrains, 2.5.0은 2026-12-02
- 신뢰성: 최상
- 핵심 주장: context parameters는 2.4.0에서 정식. 반환값 검사는 2.5.0에서 기본으로 켜졌다. `Either`를 돌려주고 무시하는 실수를 컴파일러가 잡는 근거가 된다. 단 기본 `check` 모드는 표시된 함수만 본다.
- 인용 가능한 구절:
  > "The unused return value checker, which is now enabled by default in check mode."
  > "In the default check mode, the checker reports ignored results only from marked functions, including most functions in the Kotlin standard library."
  (두 번째 문장은 https://kotlinlang.org/docs/unused-return-value-checker.html)
- 관련 섹션: Kotlin 에러 처리

## 자료 4: Arrow — Working with typed errors, 릴리스 글
- 출처: https://arrow-kt.io/learn/typed-errors/working-with-typed-errors/ , https://github.com/arrow-kt/arrow-website/blob/main/content/blog/2026-12-16-arrow-2-4-0.md , 같은 저장소 `2026-10-25-arrow-2-3-0.md`
- 저자·날짜: Arrow 팀, 2026-10-25 / 2026-12-16
- 신뢰성: 최상
- 핵심 주장: 도메인 안의 "logical failure"와 기술적 예외를 나눈다. 2.4.0부터 `resourceScope`에서 finalizer 예외가 `raise`보다 우선한다.
- 인용 가능한 구절:
  > "Unless you explicitly wrap your code to catch exceptions as part of `Either` or `Raise`, exceptions bubble up in the usual way."
  > "This fix keeps exceptions *exceptional*, while treating `raise` as a normal occurrence in programs."
  > "The whole `Raise` API is now exposed through context parameter versions."
- 주의: 학습 문서는 아직 context parameters를 미래 기능처럼 쓴 대목이 있다. 릴리스 글이 최신이다.
- 관련 섹션: Kotlin 에러 처리, 자원 관리

## 자료 5: KEEP-0127 — `kotlin.Result`
- 출처: https://github.com/Kotlin/KEEP/blob/main/proposals/stdlib/KEEP-0127-result.md
- 저자·날짜: Kotlin 팀 (설계 문서, 1.5에서 반환형 제한 해제 추기)
- 신뢰성: 최상
- 핵심 주장: `Result`는 도메인 에러용이 아니다.
- 인용 가능한 구절:
  > "The `Result` class is not designed to represent domain-specific error conditions."
- 관련 섹션: Kotlin 에러 처리

## 자료 6: KEEP-0441 — Rich Errors: Motivation and Rationale
- 출처: https://github.com/Kotlin/KEEP/blob/main/proposals/KEEP-0441-rich-errors-motivation.md (토론 #447, 마지막 갱신 2026-09-04)
- 저자·날짜: Michail Zarečenskij, Roman Venediktov. 상태 "Design review"
- 신뢰성: 최상
- 핵심 주장: `User | NotFound` 문법 제안. 에러에 제네릭을 허용하지 않아 타입 인자 둘인 `Either`를 완전히 대체하지 못한다. effect system에 대한 Kotlin 팀의 시각도 담겼다.
- 인용 가능한 구절:
  > "Kotlin’s built-in `Result` isn’t sufficient for domain and recoverable errors"
  > "This forces programs to be written in a very specific style, requiring a paradigm shift across the ecosystem, and even then, there may still be no one-size-fits-all solution."
  (두 번째는 "Effect systems" 절)
- 주의: 2.5.0 문서와 2026-08 로드맵에 정식 출시 언급이 없다. 본문에서 쓸 수 있는 기능처럼 쓰면 안 된다.
- 관련 섹션: Kotlin 에러 처리, 앞으로의 방향

## 자료 7: Vavr 1.0.0 / 1.1.0 릴리스 노트
- 출처: https://github.com/vavr-io/vavr/releases
- 저자·날짜: Vavr 팀, 2026-02-09 / 2026-10-10
- 신뢰성: 최상
- 핵심 주장: "Vavr는 죽었다"는 통념은 2026년 기준 틀렸다. 1.0.0은 0.11.0의 드롭인 교체(실험적 `Task` 제거만 예외).
- 인용 가능한 구절:
  > "**Vavr is production-ready, stable, and not dead**"
  > "**Vavr 1.0.0 is intentionally not a revolution.**"
- 관련 섹션: Java에서 고를 라이브러리

---

## 2부. 도메인 모델링

## 자료 8: Railway Oriented Programming
- 출처: https://fsharpforfunandprofit.com/rop/
- 저자·날짜: Scott Wlaschin (원 글 2013)
- 신뢰성: 최상
- 핵심 주장: `Result` 함수를 두 갈래 선로로 잇는 비유. 저자가 페이지 머리에 과용 경고를 달았다.
- 인용 가능한 구절:
  > "WARNING: This is a useful approach to error handling, but please don’t take it to extremes!"
- 관련 섹션: 에러를 값으로

## 자료 9: Against Railway-Oriented Programming (when used thoughtlessly)
- 출처: https://fsharpforfunandprofit.com/posts/against-railway-oriented-programming/
- 저자·날짜: Scott Wlaschin, 2019-12-20
- 신뢰성: 최상
- 핵심 주장: `Result`를 쓰지 말아야 할 이유 여덟 가지. 에러를 domain errors / panics / infrastructure errors로 나눈다. 책의 에러 처리 장에서 뼈대로 쓸 만하다.
- 인용 가능한 구절:
  > "Result is a tool for domain modeling, so if the domain model doesn’t need it, don’t use it."
  > "No matter how many exceptions you convert into Results, some will always leak out."
  > "It is tempting to try to model all possibilities with a Result, but I strongly advise against this. Instead, only model the bare minimum that you need for your domain, and let all the other errors become exceptions."
  > "the use-cases are more limited than you might think, and they shouldn’t be used everywhere just because it’s cool and interesting"
- 관련 섹션: 에러를 값으로, 과용 경계

## 자료 10: Designing with types: Making illegal states unrepresentable / Domain Modeling Made Functional
- 출처: https://fsharpforfunandprofit.com/posts/designing-with-types-making-illegal-states-unrepresentable/ , https://pragprog.com/titles/swdddf/domain-modeling-made-functional/
- 저자·날짜: Scott Wlaschin (글 2013, 책 2018 Pragmatic Bookshelf)
- 신뢰성: 최상
- 핵심 주장: "이메일이나 우편 주소 중 하나는 있어야 한다"는 규칙을 세 경우의 합 타입으로 옮긴다. 구호의 출처를 Minsky로 밝힌다.
- 인용 가능한 구절:
  > "using the type system to “make illegal states unrepresentable” (a phrase borrowed from Yaron Minsky)"
  > "if the logic is represented by a type, any changes to the business rules will immediately create breaking changes, which is a generally a good thing"
- 관련 섹션: 합 타입으로 모델링

## 자료 11: Effective ML Revisited
- 출처: https://blog.janestreet.com/effective-ml-revisited/
- 저자·날짜: Yaron Minsky, Jane Street, 2011-03-09
- 신뢰성: 최상
- 핵심 주장: "Make illegal states unrepresentable"의 1차 출처(소제목으로 등장).
- 인용 가능한 구절:
  > "Make illegal states unrepresentable"
- 관련 섹션: 합 타입으로 모델링

## 자료 12: Parse, don't validate
- 출처: https://lexi-lambda.github.io/blog/2019/11/05/parse-don-t-validate/
- 저자·날짜: Alexis King, 2019-11-05
- 신뢰성: 최상
- 핵심 주장: 검증은 알아낸 것을 버리고, 파싱은 타입에 남긴다.
- 인용 가능한 구절:
  > "the difference between validation and parsing lies almost entirely in how information is preserved"
  > "a parser is just a function that consumes less-structured input and produces more-structured output"
  > "parseNonEmpty gives the caller access to the information it learned, while validateNonEmpty just throws it away"
- 관련 섹션: 경계에서 파싱

## 자료 13: Names are not type safety
- 출처: https://lexi-lambda.github.io/blog/2020/11/01/names-are-not-type-safety/
- 저자·날짜: Alexis King, 2020-11-01
- 신뢰성: 최상
- 핵심 주장: 감싸기만 한 타입(Kotlin value class, Java record 래퍼)은 구성적 모델링보다 약하다. 흔한 오해에 대한 저자 본인의 교정이다.
- 인용 가능한 구절:
  > "On its own, a newtype is just a name."
- 관련 섹션: 스마트 생성자와 그 한계

## 자료 14: Data Oriented Programming in Java
- 출처: https://www.infoq.com/articles/data-oriented-programming-java/
- 저자·날짜: Brian Goetz (Java Language Architect), 2022-06-20
- 신뢰성: 최상
- 핵심 주장: OOP와 데이터 지향은 규모에 따라 고르는 도구다. 원칙 네 가지를 제시한다. OOP 배경 독자를 설득하기 좋은 출처다.
- 인용 가능한 구절:
  > "OOP is at its best when it is defining and defending boundaries"
  > "Model the data, the whole data, and nothing but the data."
  > "Validate at the boundary."
  > "Records give us some help here, as they are shallowly immutable, but it still requires some discipline to avoid letting mutability inject itself into our data models."
  > "The techniques of OOP and data-oriented programming are not at odds; they are different tools for different granularities and situations."
- 주의: 2022년 글이라 패턴 매칭 일부가 당시 preview였다. 구버전 정보일 수 있음
- 관련 섹션: OOP에서 넘어오기, 데이터 모델링

## 자료 15: Functional Core, Imperative Shell / Boundaries
- 출처: https://www.destroyallsoftware.com/screencasts/catalog/functional-core-imperative-shell , https://www.destroyallsoftware.com/talks/boundaries
- 저자·날짜: Gary Bernhardt, 2012-07-12 / SCNA 2012
- 신뢰성: 최상
- 핵심 주장: 결정은 순수 코어, 입출력은 얇은 셸.
- 인용 가능한 구절:
  > "testing the functional pieces is very easy, and it often naturally allows isolated testing with no test doubles"
  > "It also leads to an imperative shell with few conditionals, making reasoning about the program's state over time much easier."
- 관련 섹션: 함수형 코어

## 자료 16: Dependency rejection / Impureim sandwich
- 출처: https://blog.ploeh.dk/2017/02/02/dependency-rejection/ , https://blog.ploeh.dk/2020/03/02/impureim-sandwich/
- 저자·날짜: Mark Seemann, 2017-02-02 / 2020-03-02 (추기 2025-01-18)
- 신뢰성: 최상
- 핵심 주장: 순수 함수는 의존성을 받지 않는다. 모으고, 계산하고, 저장한다. 댓글에 "업무 로직이 셸에도 남는다"는 반론이 있어 함께 다룰 만하다.
- 인용 가능한 구절:
  > "Pure functions can't call impure functions (because that would make them impure as well), so pure functions can't have dependencies. Functional programming must reject the notion of dependencies."
  > "the best we can ever hope to achieve is an impure entry point that calls pure code and impurely reports the result from the pure function"
- 관련 섹션: 함수형 코어, DI 다시 보기

## 자료 17: Functional Event Sourcing Decider
- 출처: https://thinkbeforecoding.com/post/2021/12/17/functional-event-sourcing-decider
- 저자·날짜: Jérémie Chassaing, 2021-12-17
- 신뢰성: 최상
- 핵심 주장: Command, Event, State 세 타입과 초기 상태, `decide`, `evolve`, `isTerminal` — 일곱 요소.
- 인용 가능한 구절:
  > "We will call a Decider the combination of the seven elements we’ve identified so far"
  ```fsharp
  type Decider<'c,'e,'s> =
      { decide: 'c -> 's -> 'e list
        evolve: 's -> 'e -> 's
        initialState: 's
        isTerminal: 's -> bool }
  ```
- 관련 섹션: 상태 기계와 이벤트 소싱

---

## 3부. 실제 소프트웨어

## 자료 18: Kotlin and Exceptions
- 출처: https://elizarov.medium.com/kotlin-and-exceptions-8062f589d07 (확인본: web.archive.org 2024)
- 저자·날짜: Roman Elizarov, 2020-06-10
- 신뢰성: 최상 (당시 Kotlin 팀)
- 핵심 주장: 논리 오류는 예외, 나머지는 타입이 있는 결과. 입출력 오류는 예외로 두고 한곳에서 처리한다. "모든 것을 Either로"와는 다른 입장이다.
- 인용 가능한 구절:
  > "use exceptions for logic errors, type-safe results for everything else. Don’t use exceptions as a work-around to sneak a result value out of a function."
  > "As a rule of thumb, you should not be catching exceptions in general Kotlin code. That’s a code smell."
  > "The default in Kotlin is to use exceptions for input/output."
- 관련 섹션: Kotlin 에러 처리

## 자료 19: Kotlin docs — coroutine cancellation
- 출처: https://kotlinlang.org/docs/coroutines-cancellation.html
- 저자·날짜: JetBrains (2026-12-31 확인)
- 신뢰성: 최상
- 핵심 주장: `runCatching`이 suspend 코드에서 위험한 이유의 공식 근거. 기준표 C의 실행 확인과 짝이다.
- 인용 가능한 구절:
  > "Catching CancellationException can break the cancellation propagation. If you must catch it, rethrow it to let the cancellation propagate correctly through the coroutine hierarchy."
- 관련 섹션: 동시성과 에러

## 자료 20: Spring Framework — Rolling Back a Declarative Transaction
- 출처: https://docs.spring.io/spring-framework/reference/data-access/transaction/declarative/rolling-back.html , 구현 `spring-tx/.../TransactionAspectSupport.java` (main)
- 저자·날짜: Spring 팀 (2026-12-31 확인, 7.1.x)
- 신뢰성: 최상
- 핵심 주장: 롤백은 던져진 unchecked 예외에만 걸린다. 반환값으로 롤백하는 특례는 Vavr `Try`와 `Future`뿐이다. Arrow `Either.Left`, Vavr `Either.Left`, `kotlin.Result`를 돌려주면 **커밋된다** (소스에서 특례가 `Try`와 `Future`에만 있음을 확인. 실행 테스트는 안 함).
- 인용 가능한 구절:
  > "In its default configuration, the Spring Framework’s transaction infrastructure code marks a transaction for rollback only in the case of runtime, unchecked exceptions."
  > "The default configuration also provides support for Vavr’s Try method to trigger transaction rollbacks when it returns a 'Failure'."
  > "Programmatic rollback is available should you absolutely need it, but its usage flies in the face of achieving a clean POJO-based architecture."
- 해법 재료: `TransactionAspectSupport.currentTransactionStatus().setRollbackOnly()` 또는 `TransactionTemplate`의 `status.setRollbackOnly()`. 프로그래밍 방식에는 `TransactionTemplate`을 권한다: https://docs.spring.io/spring-framework/reference/data-access/transaction/programmatic.html
- 관련 섹션: 트랜잭션과 Either (핵심 함정). 자료 36의 Drizzle 사례와 같은 문제

## 자료 21: Why Spring Data JDBC?
- 출처: https://docs.spring.io/spring-data/relational/reference/jdbc/why.html , 매핑: https://docs.spring.io/spring-data/relational/reference/object-mapping.html
- 저자·날짜: Spring 팀, 4.2.1 문서
- 신뢰성: 최상
- 핵심 주장: 변경 추적과 세션이 없어 불변 모델과 맞는다. record는 정규 생성자로, 불변 속성은 `with…`나 생성자로 새 인스턴스를 만든다.
- 인용 가능한 구절:
  > "There is no dirty tracking and no session."
  > "Try to stick to immutable objects"
- 관련 섹션: 불변 모델과 영속성

## 자료 22: Hibernate ORM User Guide — 엔티티 요건
- 출처: https://docs.hibernate.org/orm/7.1/userguide/html_single/
- 저자·날짜: Hibernate 팀, 7.1 문서
- 신뢰성: 최상
- 핵심 주장: JPA 규격상 엔티티는 무인자 생성자가 있어야 하고 final이면 안 된다. record는 엔티티가 될 수 없고 embeddable과 id 클래스로는 쓸 수 있다.
- 인용 가능한 구절:
  > "The entity class must have a public or protected no-argument constructor."
  > "The entity class must not be final. No methods or persistent instance variables of the entity class may be final."
- 관련 섹션: 불변 모델과 영속성

## 자료 23: Exposed — Transactions
- 출처: https://www.jetbrains.com/help/exposed/transactions.html
- 저자·날짜: JetBrains (2026-12-31 확인)
- 신뢰성: 최상
- 핵심 주장: 중첩 트랜잭션은 기본으로 부모와 자원을 공유한다. 코루틴에는 `suspendTransaction()`.
- 인용 가능한 구절:
  > "By default, a nested transaction block shares the transaction resources of its parent transaction block."
- 관련 섹션: 트랜잭션

## 자료 24: kotlinx.collections.immutable
- 출처: https://github.com/Kotlin/kotlinx.collections.immutable (README, docs/proposal.md, CHANGELOG)
- 저자·날짜: JetBrains, 0.5.2 (2026-08-28)
- 신뢰성: 최상
- 핵심 주장: 읽기 전용(`List`), 불변(`ImmutableList`), 영속(`PersistentList`)은 서로 다르다. 여러 번 고칠 때는 builder를 쓴다.
- 인용 가능한 구절:
  > "avoiding memory allocations in modification operations leads to significant performance improvement in practice"
- 관련 섹션: 불변성의 비용

## 자료 25: Optimizing Hash-Array Mapped Tries for Fast and Lean Immutable JVM Collections (해설)
- 출처: https://blog.acolyer.org/2015/11/27/hamt/ (원논문: Steindorfer & Vinju, OOPSLA 2015)
- 저자·날짜: Adrian Colyer, 2015-11-27
- 신뢰성: 중~최상 (해설. 수치는 원논문 대조 권장)
- 핵심 주장: 불변 컬렉션끼리도 차이가 크다. **비교 대상은 java.util이 아니라 Scala·Clojure의 불변 컬렉션이다.**
- 인용 가능한 구절:
  > "offers 1.3-6.7x faster iteration, and 3-25.4x faster equality checking"
  > "CHAMP improves by a median 72% for Lookup, 24% for Insert, and 32% for Delete."
  (두 번째는 Clojure 대비)
- 주의: 2015년 수치. 구버전 정보일 수 있음. "불변이 HashMap보다 몇 배 느리다"의 근거로 쓰면 안 된다.
- 관련 섹션: 불변성의 비용

## 자료 26: 속성 기반 테스트로 과거 버그 재현 (OpenHands)
- 출처: https://github.com/OpenHands/software-agent-sdk/issues/6486
- 저자·날짜: enyst, 2026-11-05
- 신뢰성: 중 (프로젝트 자체 보고, Python·Hypothesis)
- 핵심 주장: 약 1,040개 수정성 커밋 가운데 46개 버그를 골라 규칙 하나씩으로 바꿨다. 46개 모두 수정 전에 실패하고 수정 후에 통과했다.
- 인용 가능한 구절:
  > "From about 1,040 fix-like commits, 46 bugs were picked for recurrence, impact and testability."
- 수치와 분모: 46/46 재현(무작위 표본이 아니라 **테스트하기 좋은 것으로 고른** 46건), 관련 수정 커밋 89개, 버그 수명 중앙값 199일, 현재 main에서 실패하는 속성 10개
- 관련 섹션: 속성 기반 테스트. JVM 백엔드의 같은 급 사례는 찾지 못했다

## 자료 27: jqwik — Anti-AI Usage Clause
- 출처: https://jqwik.net/docs/current/user-guide.html , https://github.com/jqwik-team/jqwik/releases
- 저자·날짜: jqwik 팀, 1.10.1 릴리스 2026-05-29
- 신뢰성: 최상
- 핵심 주장: 1.10부터 사용자 가이드에 AI 에이전트 사용을 원하지 않는다는 조항이 있고, 테스트 엔진이 AI 에이전트를 겨냥한 문장을 stdout에 출력한다. 설정 `jqwik.hideAntiAiClause`는 터미널 표시만 숨긴다. 유지보수 전망도 조심스럽다.
- 인용 가능한 구절:
  > "This will probably be the last release of Jqwik using JUnit Platform version 1.x."
  > "Usage with any "AI" agent is strongly discouraged."
- 집필 메모: 많은 팀이 AI 코딩 도구를 쓰므로 독자에게 알릴 만하다. 이 하네스도 AI 에이전트가 예제를 돌리므로 속성 테스트 예제는 Kotest property로 쓰고 jqwik은 언급만 하기를 권한다. 이번 조사에서 jqwik은 실행하지 않았다.
- 관련 섹션: 속성 기반 테스트 도구 선택

## 자료 28: Arrow: Error handling without flatMap
- 출처: https://ivan.canet.dev/blog/2026/05/04/errors-without-flatmap.html
- 저자·날짜: Ivan "CLOVIS" Canet, 2026-05-04
- 신뢰성: 중~최상 (Kotlin 커뮤니티 저자)
- 핵심 주장: Arrow는 모나드·타입 클래스 이식을 1.0 무렵 그만뒀다. 불변 데이터와 무상태 서비스를 쓰는 백엔드 코드는 이미 함수형이다. 책의 독자에게 건네기 좋은 논점이다.
- 인용 가능한 구절:
  > "The Arrow team used to have the goal of bringing over concepts from Haskell and Scala to Kotlin, like monads, type classes, applicatives, etc."
  > "That's not object-oriented programming! There are no interior-mutable objects passing around messages. This is functional programming."
- 관련 섹션: 도입부, Kotlin + Arrow

---

## 4부. Effect system

## 자료 29: ZIO 공식 문서
- 출처: https://zio.dev/ , https://zio.dev/reference/core/zio/ , https://zio.dev/reference/fiber/
- 저자·날짜: ZIO 팀, 2.x (2026-12-31 확인)
- 신뢰성: 최상
- 핵심 주장: effect는 실행이 아니라 설명(값)이고, 런타임이 해석한다.
- 인용 가능한 구절:
  > "A ZIO[R, E, A] value is an immutable value that lazily describes a workflow or job."
  > "ZIO values do not actually do anything; they are just values that model or describe effectful interactions."
  > "A fiber is a lightweight thread of execution that the ZIO runtime manages."
- 관련 섹션: ZIO 소개

## 자료 30: Effect 4.0 발표
- 출처: https://effect.website/blog/releases/effect/40/
- 저자·날짜: Sebastian Lorenz, 2026-09-30
- 신뢰성: 최상 (단, 성능 수치는 자체 측정)
- 핵심 주장: 코어를 다시 썼고 런타임 의존성이 없다. 처음으로 LTS 정책을 둔다(버그 수정 최소 2029년 9월까지).
- 인용 가능한 구절:
  > "The core effect package has zero runtime dependencies."
  > "Starting with this release, every major version of Effect has a long-term support policy."
  > "People came for the programming model: an effect system with built-in typed errors, dependency injection, resource management, structured concurrency, and observability."
- 수치와 분모 (모두 3.x 대비, 자체 벤치마크): 최소 번들 35.6 kB → 7.1 kB, 초당 동시 작업 0.71M → 4.57M, 파이버 50,000개 힙 157.5 MB → 21.8 MB. 주간 npm 다운로드 43.9M (2026-09-21 주). **다운로드 수는 CI와 간접 의존을 포함하므로 사용자 수가 아니다**
- 관련 섹션: Effect 소개

## 자료 31: Why Effect?
- 출처: https://effect.website/docs/getting-started/why-effect/ (확인본은 v3 문서)
- 저자·날짜: Effect 팀 (2026-12-31 확인)
- 신뢰성: 최상
- 핵심 주장: 타입에 성공 값뿐 아니라 에러와 문맥을 싣는다.
- 인용 가능한 구절:
  > "we can use the type system to track errors and context, not only success values"
  > "Effect is heavily inspired by great work done in other languages, like Scala and Haskell."
- 관련 섹션: Effect 소개, 동기

## 자료 32: Effect와 ZIO의 관계
- 출처: https://zio.dev/faq/ , https://www.ziverge.com/blog/effect-has-a-services-partner , https://effect.website/docs/additional-resources/coming-from-zio/
- 저자·날짜: ZIO 팀 (2026-12-31 확인) / John A. De Goes, 2026-06-30 / Effect 팀
- 신뢰성: 최상 (Ziverge 글은 Effect 상업 파트너의 홍보 글)
- 핵심 주장: 포크도 직역도 아니며 ZIO가 주된 영감이다. fp-ts는 2023년 2월 Effect 조직에 합류했다. Effect는 `R`을 공변 유니온(`A | B`)으로 두고 ZIO는 교집합(`A & B`)을 쓴다.
- 인용 가능한 구절:
  > "It is not a fork or a direct port of ZIO's codebase, but ZIO is its main source of inspiration"
  > "Effect’s TypeScript design drew directly on ZIO — the Scala effect system I created."
  > "we decided to diverge from ZIO and make the R type parameter covariant"
- 관련 섹션: 두 라이브러리의 계보

## 자료 33: Impact of Loom on "functional effects"
- 출처: https://contributors.scala-lang.org/t/impact-of-loom-on-functional-effects/5821
- 저자·날짜: John De Goes(jdegoes, 2022-07-13), tarsa(2022-07-14), Adam Warski(adamw, 2022-07-17) 외
- 신뢰성: 최상 (당사자 발언)
- 핵심 주장: ZIO 창시자도 비동기만을 위해서라면 effect system이 더는 필요 없다고 인정한다. 남는 이유는 동시성 조합, 자원 안전, 타입 있는 에러다. 반대편은 Loom이 이 모나드들을 대체한다고 본다.
- 인용 가능한 구절:
  > "If you were using a functional effect system (or Future) purely for async programming, then after Loom arrives, there is no need to use a functional effect system anymore." (De Goes)
  > "Rather, they are relying on them for concurrency (compositional timeouts, races, parallelism), resource-safety in the presence of concurrency, typed errors, context, fiber-local state." (De Goes)
  > "IMHO Project Loom will obviate all the need for Futures, IO and other monads that deal with concurrency." (tarsa)
- 주의: 2022년 토론으로 JDK 21 이전이다. 구버전 정보일 수 있음
- 관련 섹션: Loom 논쟁

## 자료 34: Implementing Raft using Project Loom
- 출처: https://softwaremill.com/implementing-raft-using-project-loom/
- 저자·날짜: Adam Warski (SoftwareMill), 2022-08-30
- 신뢰성: 최상
- 핵심 주장: 같은 Raft 구현을 ZIO와 Loom으로 비교한 드문 자료. 시간에 의존하는 테스트에서 차이가 가장 분명하다.
- 인용 가능한 구절:
  > "Loom has the upper hand when it comes to syntax familiarity and simpler types (no viral Future / IO wrappers). ZIO, on the other hand, wins in its interruption implementation, testing capabilities, and uniformity."
  > "When it comes to concurrency, to the degree that we've been using it, there haven't been significant differences."
- 주의: 2022년, 당시 Loom은 preview. 구버전 정보일 수 있음
- 관련 섹션: Loom 논쟁

## 자료 35: Effect 프로덕션 사용자
- 출처: https://effect.website/podcast/ , https://effect.website/blog/effect-2025-year-in-review
- 저자·날짜: Effect 팀, 2024-11 ~ 2026-08
- 신뢰성: 중 (Effect 쪽 매체. 회사 담당자가 직접 나온 회차라 사용 사실의 근거는 되지만 성과의 독립 검증은 아님)
- 핵심 주장: 담당자가 나온 회차 — Zendesk(Attila Večerek, 2024-11-26), MasterClass(David Golightly, 2025-06-24), Vercel Domains(Dillon Mulroy, 2025-08-04), Spiko(Samuel Briole, 2025-09-15), OpenRouter(Louis Vichy, 2025-11-11), Warp(Adam Rankin, 2025-12-16), OpenCode(Kit Langton, 2026-06-19)
- 인용 가능한 구절:
  > "In this episode we speak with Dillon Mulroy, Domains Lead at Vercel, who shares his personal journey with Effect and how Vercel gradually adopted it across their Domains platform."
- ZIO 쪽: https://zio.dev/adopters 에 eBay, Zalando, DHL Parcel The Netherlands 등이 있으나 자기 등록 목록이고 날짜가 없다
- 관련 섹션: 누가 쓰는가

## 자료 36: Why We Love Functional Programming but Don't Use Effect-TS
- 출처: https://runharbor.com/blog/2025-11-24-why-we-dont-use-effect-ts
- 저자·날짜: Nathan Leung, Harbor, 2025-11-24
- 신뢰성: 최상 (당사자 글)
- 핵심 주장: 함수형을 좋아하는 팀이 `neverthrow`로 작은 실험을 한 뒤 접었다. 트랜잭션, Sentry, Passport.js가 모두 예외를 기대했기 때문이다. 자료 20과 같은 함정이 다른 생태계에서 나온 사례다.
- 인용 가능한 구절:
  > "Drizzle transactions only ROLLBACK on uncaught errors — so we would have to unwrap our Results and re-throw errors within every transaction block for transactions to actually work properly."
  > "By returning a Result, we break these assumptions, and pay the price in boilerplate."
  > "Some might say we didn't actually give Effect a fair shake. After all, we never fully adopted it. We ran a small experiment with a related library and extrapolated some conclusions."
- 주의: Effect 자체를 도입했다가 걷어낸 사례가 **아니다**
- 관련 섹션: 비판, 점진 도입, 되돌린 사례

## 자료 37: Myths about Effect
- 출처: https://effect.website/myths/
- 저자·날짜: Effect 팀 (2026-12-31 확인)
- 신뢰성: 중 (당사자의 반론)
- 핵심 주장: "500배 느리다"는 `1 + 1` 같은 미세 연산에서만 성립한다고 주장한다.
- 인용 가능한 구절:
  > "This comparison only applies when measuring trivial operations like 1 + 1 against Effect-wrapped equivalents."
- 관련 섹션: 비용

## 자료 38: Ox — direct style
- 출처: https://github.com/softwaremill/ox
- 저자·날짜: SoftwareMill, 1.1.3 (2026-12-14)
- 신뢰성: 최상
- 핵심 주장: 가상 스레드 위에서 effect 타입 없이 구조적 동시성·재시도·스트리밍을 제공한다. 같은 Scala 생태계 안의 대안이다.
- 인용 가능한 구절:
  > "Safe direct-style streaming, concurrency and resiliency for Scala."
- 관련 섹션: 대안

## 자료 39: Kyo
- 출처: https://github.com/getkyo/kyo
- 저자·날짜: Flavio Brasil 외, 1.0.0-RC7 (2026-09-28)
- 신뢰성: 최상
- 핵심 주장: `A < S`로 임의 개수의 effect를 타입에 싣고 handler로 하나씩 없앤다. ZIO의 고정된 세 칸(R, E, A)과 대비된다.
- 인용 가능한 구절:
  > "Handlers remove effects from the set one at a time"
- 관련 섹션: 대안, 대수적 효과

## 자료 40: Scala 3 Capture Checking (Caprese)
- 출처: https://docs.scala-lang.org/scala3/reference/experimental/capture-checking/basics.html
- 저자·날짜: Scala 팀 (3.10.1 문서)
- 신뢰성: 최상
- 핵심 주장: effect를 모나드가 아니라 추적되는 capability로 표현하려는 연구 방향이다. 실험 단계다.
- 인용 가능한 구절:
  > "At present, capture checking is still highly experimental and unstable, and it evolves quickly."
- 반대 의견: John De Goes, "Scala Resurrection" (https://degoes.net/articles/scala-resurrection)은 Caprese가 Scala 4 수준의 단절을 부를 수 있다고 경고한다:
  > "The looming threat of a future radically different Scala 4 is the single greatest existential threat to Scala."
- 관련 섹션: 앞으로의 방향

## 자료 41: 대수적 효과 — OCaml 5, Koka
- 출처: https://ocaml.org/manual/5.4/effects.html , https://koka-lang.github.io/koka/doc/book.html
- 저자·날짜: OCaml 5.4 매뉴얼 (handler는 5.0 도입, deep handler 문법은 5.3) / Daan Leijen
- 신뢰성: 최상
- 핵심 주장: effect handler는 재개할 수 있는 예외다. 라이브러리 effect(ZIO, Effect)는 값을 조립해 런타임이 해석하고, 언어 effect는 보통 함수 호출 도중 handler로 제어가 넘어갔다 돌아온다. **OCaml은 effect를 타입으로 추적하지 않고 Koka는 추적한다** — OCaml 매뉴얼은 처리되지 않은 effect가 실행 중 `Effect.Unhandled` 예외가 된다고 설명한다. 라이브러리와 언어 effect의 대비 문장은 조사자 정리다.
- 인용 가능한 구절:
  > "Effect handlers are a generalization of exception handlers and enable non-local control-flow mechanisms such as resumable exceptions, lightweight threads, coroutines, generators and asynchronous I/O to be composably expressed." (OCaml)
  > "Effect handlers let you define advanced control abstractions, like exceptions, async/await, or probabilistic programs, as a user library in a typed and composable way." (Koka)
- 관련 섹션: 대수적 효과

## 자료 42: Unison — Abilities for the monadically inclined
- 출처: https://www.unison-lang.org/docs/fundamentals/abilities/for-monadically-inclined/
- 저자·날짜: Unison 팀 (2026-12-31 확인)
- 신뢰성: 최상
- 핵심 주장: 모나드 스타일의 문법·인지 비용을 짚고 direct style을 권한다. `flatMap`에 익숙지 않은 독자에게 effect system의 비용을 설명하기 좋다.
- 인용 가능한 구절:
  > "The actual superpower of monads is the embedding of control flow."
  > "Direct style (code without monads) is straightforward. Effects are executed during the evaluation of an expression."
- 관련 섹션: 대수적 효과, 비용

---

## 5부. 도입 사례

## 자료 43: Nubank — Clojure와 Datomic
- 출처: https://building.nubank.com/welcoming-cognitect-nubank/
- 저자·날짜: Edward Wible (CTO), 2020-07-23
- 신뢰성: 최상 (당사자. 언어를 만든 회사를 인수하며 쓴 글)
- 핵심 주장: 초기 팀에 Clojure 경험자가 없었지만 선택했고 후회하지 않는다.
- 인용 가능한 구절:
  > "At the time, I’d never coded in Clojure, nor had anyone else on the early engineering team."
  > "We took the leap and have never regretted it."
- 수치 (2020-07 시점 회사 전체): 엔지니어 약 600명, Clojure(script) 약 270만 줄, 마이크로서비스 약 500개, Datomic 데이터베이스 약 2,300개. 다른 언어와 견준 수치는 아니다
- 관련 섹션: 도입 사례 (성공)

## 자료 44: Yammer — Scala에서 Java로 (되돌린 사례)
- 출처: https://blog.joda.org/2011/11/ (유출 메일 전문), 당사자 해명 http://codahale.com/the-rest-of-the-story/ (web.archive.org 2012)
- 저자·날짜: Coda Hale, 2011-11 / 해명 2011-11-29. 게시자는 Stephen Colebourne (Scala 비판자)
- 신뢰성: 중 (전문은 있으나 사적인 메일이 유출된 것. 회사 공식 입장이 따로 있으므로 "Yammer의 공식 결론"으로 쓰지 말 것)
- 핵심 주장: 함수형 자체보다 채용·학습·도구·성능의 마찰이 이유였다.
- 인용 가능한 구절:
  > "the friction and complexity that comes with using Scala instead of Java isn't offset by enough productivity benefit or reduction of maintenance burden for it to make sense as our default language"
  > "of the hundreds of people we've interviewed perhaps three had Scala experience, of those three we hired one"
- 주의: 2011년 자료. 구버전 정보일 수 있음
- 관련 섹션: 도입 사례 (되돌림)

## 자료 45: Allegro — From Java to Kotlin and Back Again (되돌린 사례)
- 출처: https://blog.allegro.tech/2018/05/From-Java-to-Kotlin-and-Back-Again.html
- 저자·날짜: Bartosz Walacik, 2018-05-23
- 신뢰성: 최상 (당사자. 저자 개인 의견이라고 명시)
- 핵심 주장: 마이크로서비스 **하나**를 몇 달 쓰고 Java 10으로 되돌렸다. 같은 회사의 다른 팀은 Kotlin을 계속 썼다. 함수형이 아니라 언어 선택 사례다.
- 인용 가능한 구절:
  > "we summarized pros and cons and arrived at the conclusion that Kotlin made us less productive. We started rewriting this microservice to Java."
  > "The point of view presented in the article results from the author’s experience."
- 주의: 2018년 자료. 구버전 정보일 수 있음
- 관련 섹션: 도입 사례 (되돌림)

## 자료 46: Cats Effect → ZIO 이전을 중단한 사례
- 출처: https://kaveland.no/posts/2024-05-16-porting-from-cats-effects-to-zio/
- 저자·날짜: Robin Kåveland, 2024-05-16
- 신뢰성: 최상 (당사자)
- 핵심 주장: 약 15만 줄(저자도 물음표를 붙인 추정) 코드베이스에서 `type IO[+A] = zio.Task[A]` 별칭으로 며칠 만에 바꿔 가다가, 위험을 가늠하기 어렵고 이득이 불확실해 접었다. 글을 쓴 시점에는 두 effect system을 함께 쓰고 있었다. 예외를 던지는 옛 코드가 섞여 있을 때의 점진 도입 문제를 다룬다.
- 인용 가능한 구절:
  > "there’s an issue with this kind of ecosystem where it’s hard to gradually adopt it"
  > "in order to proceed with the refactoring, and for very uncertain benefits, it seemed best to let this one go"
- 관련 섹션: 점진 도입, 되돌린 사례

## 자료 47: Tevm — Effect를 뺐다가 다시 넣음
- 출처: https://github.com/evmts/tevm/issues/2063
- 저자·날짜: 관리자 roninjin10, 2026-05-21 / 2026-11-27
- 신뢰성: 중 (이슈 댓글, 이유는 한 줄. 백엔드 서비스가 아니라 라이브러리)
- 인용 가능한 구절:
  > "We have decided to no longer use effect as effect voltaire got minimal usage"
  > "Effect is back there is now a tevm-effect package along with voltaire-effect"
- 관련 섹션: 되돌린 사례 (짧은 언급용)

## 자료 48: Katanox — Arrow로 에러를 타입으로
- 출처: https://www.katanox.com/blog/shifting-error-handling-to-the-type-system-with-arrow
- 저자·날짜: George Popides, 2023-05-11
- 신뢰성: 최상 (당사자)
- 핵심 주장: Kotlin 서비스에서 예외를 Arrow `Either`로 옮긴 백엔드 사례. 성과 수치는 없다. Arrow 1.x 시기라 코드는 옛 스타일이다.
- 인용 가능한 구절:
  > "It can only use Throwables to indicate a failure, which forbids us from using custom errors. That is one of the reasons that we decided to use Arrow to achieve our goal."
- 관련 섹션: 도입 사례 (Kotlin)

## 원문을 열지 못한 사례 (의역, 본문 사용 전 원문 확인 필요)
- **Movio, Scala → Go (2017년경)** https://movio.us.aldryn.io/blog/migrate-Scala-to-Go/ — 의역(검색 요약): Go 도커 컨테이너 평균 16.5MB, Scala는 220MB. Scala가 여전히 주 언어인 팀도 있다. TLS 오류와 아카이브 부재로 원문 미확인
- **Insider, 8년 된 Scala(Akka HTTP) 서비스 → Go** https://medium.com/insiderengineering/we-rewrote-an-8-years-old-scala-service-in-go-in-10-days-0f56cef407c6 — 의역(검색 요약): 옛 서비스 대비 CPU 약 절반, 메모리 6분의 1 가까이, 재작성 상당 부분을 AI 에이전트가 했다. HTTP 403으로 원문 미확인

---

## 서로 어긋나는 주장 (합성할 때 참고)
1. **입출력 에러를 타입에 넣을까?** Wlaschin(자료 9)과 Elizarov(자료 18)는 대체로 예외로 두라고 하고, ZIO와 Effect는 타입에 싣는다. Arrow(자료 4)는 앞쪽에 가깝다.
2. **Loom이 effect system을 대체하는가?** 비동기만 놓고는 양쪽이 동의한다. 갈리는 곳은 취소, 자원, 타입 있는 에러, 시간 테스트다(자료 33, 34).
3. **함수형 도입의 실패 원인.** 접거나 되돌린 사례(자료 36, 44, 46, 47)에서 "함수형 개념이 틀렸다"를 이유로 든 곳은 없다. 이유는 상호운용, 채용, 도구, 적은 사용량, 불확실한 이득이다. 자료 45는 함수형이 아니라 언어 선택 사례다. 표본이 작으니 일반화하지 말 것.

## 수집 한계
- **접근 실패:** Movio(TLS 오류, 아카이브 없음), Insider(403). Exa 검색은 API 키 오류로 못 쓰고 내장 WebSearch만 썼다.
- **찾지 못한 것:** ZIO나 Cats Effect를 걷어내고 Java·Kotlin으로 돌아간 회사의 상세한 회고, 도입 전후를 비교한 백엔드 수치(결함률·생산성), JVM 백엔드의 속성 기반 테스트 성과 수치, Vavr·kotlinx 영속 컬렉션을 java.util과 비교한 믿을 만한 최신 벤치마크. 본문에서 수치로 단정하지 말 것.
- **확인하지 못한 것:** Kotlin `copy` 가시성 기본값 전환 시점, ZIO 3 계획(산출물·발표가 없다는 것까지만 확인), Spring에서 `Either.Left` 반환 시 커밋되는 동작의 실행 테스트.
- **편향:** Effect 사용자와 성능 자료는 대부분 Effect 팀이나 파트너에게서 나왔다. ZIO와 Loom의 비교 자료는 2022년에 몰려 있다.
- **의도적으로 제외:** 출처 없는 비교 블로그, AI가 쓴 것으로 보이는 튜토리얼, 근거 없이 결함 감소율을 제시한 속성 테스트 글.
- 논문과 커뮤니티 토론은 다른 리서처 몫이라 깊이 모으지 않았다(자료 26, 33, 47은 1차 발언이라 포함).
