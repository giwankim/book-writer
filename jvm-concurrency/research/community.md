# 커뮤니티 리서치: JVM Concurrency (virtual threads, structured concurrency, Kotlin coroutines)

> 검색 시점: 2026-12-24. 모든 주장은 **커뮤니티 의견, 검증 필요**다. 예외는 [1차]로 표시한 OpenJDK 공식 페이지뿐이다.
> 따옴표 안 문장은 HN Algolia API·Stack Exchange API·GitHub API·OpenJDK 메일 아카이브의 원문에서 가져왔다. `[...]`는 생략 표시이고, HTML 태그와 마크다운 강조는 벗겼다. 투표·조회수는 검색 시점 값이다.
> **[구버전 주의]** = JDK 24(JEP 491) 이전의 pinning 이야기. 지금 JDK에는 그대로 맞지 않을 수 있다.

## 먼저 볼 것: 최신 상태가 통념과 다른 세 가지

1. **Structured Concurrency는 JDK 28에서 정식 기능이 된다.** [1차] JEP 543 "We here propose to finalize Structured Concurrency in JDK 28, without further change." (https://openjdk.org/jeps/543, 상태 Integrated). JDK 28 GA 예정일은 2027-03-09 (https://openjdk.org/projects/jdk/28/). 2026-12-24 현재 출시된 JDK(25 LTS, 26, 27)에서는 아직 preview이고 버전마다 API가 다르다.
2. **JDK 24 이후에도 가상 스레드 앱이 멈췄다는 보고가 있다.** Spring Boot #51463은 JDK 25 + Boot 4.x에서 클래스 로딩 중 캐리어가 고갈됐다고 보는 2026년 이슈로, 아직 open이다(패턴 2). "JDK 24면 pinning 끝"이라고 쓰면 안 된다.
3. **HikariCP는 `synchronized`와 무관한 가상 스레드 문제를 2026년에도 고쳤다.** `Thread.yield()` 스핀, 7.0.2 보고 후 7.1.0 출시(패턴 1).

---

## 반복되는 고통·질문 (챕터 오프닝 소재)

### 패턴 1: 가상 스레드를 켰더니 DB 커넥션 풀이 병목이 됐다
- **HikariCP PR #2055** (XcrigX, 2023-10-19) https://github.com/brettwooldridge/HikariCP/pull/2055#issuecomment-1771405969
  > "In previous multi-threaded usages involving Hikari, there was likely a threadpool of platform threads which effectively throttled the number of requests to the connection pool. If applications simply switch from a fixed threadpool to virtual threads this throttling goes away."

  > "Nothing seems quite right."
- **HikariCP #2151** (2023-12-01) https://github.com/brettwooldridge/HikariCP/issues/2151 — 운영 부하 테스트에서 성능이 크게 흔들렸다는 보고. 4코어 1 pod에 `maximum-pool-size=3000`, 톰캣 스레드 3000을 설정했다. 풀 크기만 키우는 전형적 첫 대응이다. (설정값은 원문, 해석은 의역)
- **HikariCP #2398** (krisiye, 2026-04-09, JDK 21에서 재현, closed) https://github.com/brettwooldridge/HikariCP/issues/2398
  > "We captured thread dumps showing all 6 carrier threads simultaneously running virtual threads that are all stuck in the exact same `requite()` yield-spin"

  관리자가 2026-06-14에 "HikariCP v7.1.0 has been released."라고 답했다.
- **HN** (p2detar, 2026-05-06) https://news.ycombinator.com/item?id=48034196
  > "I still haven't switched to VTs, because I don't know what load-implications that may have on the database pool."
- 추정 원인(커뮤니티 진단): 스레드 풀이 하던 **암묵적 동시성 제한**이 사라졌다. 커넥션 수는 그대로인데 기다리는 요청만 늘어 타임아웃이 난다.
- 활용: "켜는 건 설정 한 줄, 그날 밤 connection timeout" 오프닝. 세마포어·bulkhead 절로 연결.

### 패턴 2: 데드락인데 스레드 덤프에 락 주인이 없다
- **HN: "We switched to Java 21 virtual threads and got a deadlock in TPC-C for Postgres"** (2024-01-16, 280점, 댓글 243개) https://news.ycombinator.com/item?id=39008026 **[구버전 주의]**
  - lmm https://news.ycombinator.com/item?id=39009955
    > "things that were safe back when you had an unlimited number of real threads available (or at least, a larger number than your database connection pool) are no longer safe."
  - xmcqdpt2 https://news.ycombinator.com/item?id=39013116
    > "The issue is that Object.wait doesn't suspend virtual threads, so you get deadlocks."
  - koolba https://news.ycombinator.com/item?id=39008649 — Postgres가 아니라 커넥션 풀(c3p0) 일반의 문제라는 지적.
- **HN: pinning 경고가 독자에게 닿지 않았다** (cesarb, 2024-02-25) https://news.ycombinator.com/item?id=39502477 **[구버전 주의]**
  > "But most people are not reading JEP pages; most people are getting their information from release notes and news articles"
- **HN: JDK 24 발표 반응** (2025-03-18)
  - samus https://news.ycombinator.com/item?id=43400242
    > "That could easily lead to reduced throughput or even deadlocks when all carrier threads got pinned."
  - rockyj https://news.ycombinator.com/item?id=43400530
    > "Isn't this a "huge" deal? Why is the community not shouting from the rooftops about this?"
- **Spring Boot #51463** (2026-08-26 개설, 2026-12-24 현재 open) https://github.com/spring-projects/spring-boot/issues/51463 — **JDK 25 이후의 사례, 현행**
  - 관리자 wilkinsona (2026-09-16): 처음엔 Boot 로더를 의심했으나 일반 shadow jar에서도 재현됐다.
    > "Coupled with the use of virtual threads, it suggests that the problem's at least related to the capacity of the fork-join pool."

    > "As before, the thread that's holding the lock doesn't appear in the thread dump."
  - cdesmetz (2026-12-13, Boot 4.2.0 / Java 25.0.5.1, 운영에서 두 번 멈춤, CPU 약 0.13%):
    > "I will keep virtual threads disabled in production for now."
  - louis-belleville (2026-12-15, 2 vCPU): 멈춘 캐리어 둘이 JVM이 시작한 클래스 로딩과 네이티브 프레임(`defineClass1`)에 묶여 있었다고 분석(의역). `jcmd <pid> Thread.dump_to_file`은 언마운트된 가상 스레드까지 보여 주지만 jstack·SIGQUIT 덤프는 그렇지 않은 것 같다고 적었다(본인도 "I believe").
- **Quarkus #40917** (2024-05-31) https://github.com/quarkusio/quarkus/issues/40917 **[구버전 주의]** — 버전만 올렸는데 클래스 로딩에서 pinning이 생김.
  > "After upgrading my app to 3.11.0 from 3.10.2 and changing nothing else, suddenly I get deadlocks."
- 주의: #51463의 근본 원인은 확정되지 않았다. 보고자들의 공통점은 CPU가 적은 컨테이너(2 캐리어), 실행 가능 단일 jar, 클래스 로딩이다. "원인 조사 중"으로만 쓸 것.

### 패턴 3: 가상 스레드로 바꿨는데 더 느리다 / 전혀 안 쓰이고 있었다
- **SO 78061049** "Java 21 virtual thread executor performing worse than executor with pooled OS threads?" (2024-02, 8점, 조회 12.6k) https://stackoverflow.com/questions/78061049
  - 채택 답변 Holger (16점) https://stackoverflow.com/a/78061885 — 가상 스레드 안에서 돌린 parallel stream은 여전히 **common pool의 플랫폼 스레드**에서 돈다.
    > "In short, you are not measuring the performance of virtual threads at all."
  - Mark Rotteveel https://stackoverflow.com/a/78061756 — CPU 1개짜리 쿠버네티스 pod면 캐리어도 1개라는 점(의역). 본인이 이 사례의 주원인은 Holger 쪽이라고 정정했다.
- **HN: common pool 놀람** (imtringued, 2024-07-17) https://news.ycombinator.com/item?id=40984479
  > "This is a common problem with people using Java parallel streams, because they by default share a single global thread pool"
- 활용: 병렬 스트림·`CompletableFuture.supplyAsync` 기본 executor·가상 스레드가 "어디서 도는가"를 스레드 이름으로 찍어 보는 실습.

### 패턴 4: `runBlocking` 중첩이 테스트에선 되고 운영에선 멈춘다
- **kotlinx.coroutines #3982** (2023-12, open) https://github.com/Kotlin/kotlinx.coroutines/issues/3982 — ninja- (2024-05-12) https://github.com/Kotlin/kotlinx.coroutines/issues/3982#issuecomment-2106191262
  > "Run this with a dispatcher using 4 threads and you have a deadlock. On a larger scale, deadlock gets random which makes it hard to debug."

  > "Some coroutines were just stuck in CREATED state forever."
- **#3983** (open) https://github.com/Kotlin/kotlinx.coroutines/issues/3983 — `runBlocking`이 `Dispatchers.Default` 스레드를 쥔 채 잠든다는 문제.
  > "The current solution is just "don't use `runBlocking`" followed by "at least don't use `runBlocking` inside `Dispatchers.Default`", which is not a solution. This does not work in real-life scenarios, especially with large mixed codebases like IJ."
- 같은 계열: #1679, #1397 (둘 다 open)
- **SO 68542554** "Explain reason for deadlock in kotlin coroutines" (2021-07, 조회 3.7k) https://stackoverflow.com/questions/68542554 — 채택 답변 broot https://stackoverflow.com/a/68542827
  > "it creates its coroutines starting from a "root" - they are detached from other coroutines."

  바깥 `launch`를 취소해도 안쪽 `runBlocking`에는 전달되지 않는다.
- 추정 원인: 라이브러리 콜백·클래스 초기화처럼 suspend가 될 수 없는 자리를 `runBlocking`으로 메운다.

### 패턴 5: 취소한 코루틴이 계속 일한다 (삼켜진 `CancellationException`)
- **kotlinx.coroutines #1814** (2020-02 개설, 댓글 73개, open) https://github.com/Kotlin/kotlinx.coroutines/issues/1814
  - 개설자 https://github.com/Kotlin/kotlinx.coroutines/issues/1814#issuecomment-588271777 (+22)
    > "If not the suspendable caller of `runCatching` may not get cancelled and the Structured Concurrency of Coroutines breaks down."
  - 재현 예: 화면을 떠나 스코프를 취소했는데 `runCatching { delay(1000); 4 }.getOrElse { 0 }` 다음 줄이 실행돼 **0이 DB에 저장된다**. 백엔드로 옮기기 좋은 예제다.
- **SO 76259793** "Is it necceary to rethrow the CancellationException in kotlin" (17점, 조회 10.4k) https://stackoverflow.com/questions/76259793 — 채택 답변 Sam (39점) https://stackoverflow.com/a/76261124
  > "Throwing a CancellationException does not cancel a coroutine. Catching the CancellationException does not "un-cancel" the coroutine."
- **SO 58680028: 표가 많은 나쁜 답의 실례** https://stackoverflow.com/a/65793719 (87점)
  > "Exceptions can occur that's why it shows this warning. Use runCatching{}."

  "Inappropriate blocking method call" 경고는 예외가 아니라 **스레드 블로킹** 경고다. 이 답은 원인을 잘못 짚었고 패턴 5의 함정까지 더한다. 통념 교정 상자 소재.
- 자바 쪽 거울상 (mike_hearn, 2024-09-07) https://news.ycombinator.com/item?id=41473340
  > "The big problem with InterruptedException is that it's checked, and developers often don't know what to do with it so tend to swallow it or retry."

### 패턴 6: suspend 함수 안의 블로킹 호출
- **SO 58680028** "How to make "inappropriate blocking method call" appropriate?" (2019-11, 262점, 조회 105.6k) https://stackoverflow.com/questions/58680028
  > "I really do not want to be inappropriate ;-)"
  - 채택 답변 Evgeny Bovykin (113점) https://stackoverflow.com/a/58684320
    > "This way, you lose all benefits of coroutines and downgrade to one job per thread again."
- 오해: `suspend`를 붙이면 논블로킹이 된다. 실제로는 `withContext(Dispatchers.IO)` 등으로 블로킹 작업을 옮겨야 한다.

### 패턴 7: `GlobalScope`로 던져 놓고 잊은 작업
- **SO 54335365** "Why not use GlobalScope.launch?" (2019-01, 56점, 조회 47.4k) https://stackoverflow.com/questions/54335365 — 질문자는 안드로이드가 아니라 **서버의 Kafka 컨슈머**다. 이 책 독자와 같은 처지.
  > "Can I just get away with using Globalscope ?"
  - 채택 답변 marstran (37점) https://stackoverflow.com/a/54351785
    > "They will continue to execute (potentially indefinitely), and if they fail, you won't know about it."

    **검증 필요:** 같은 답변은 `joinAll()`이 예외를 즉시 다시 던진다고 하는데, `Job.join()`은 실패를 던지지 않는 것으로 알려져 있다. 이 설명은 옮기지 말고 코드로 확인할 것.
- 반대편 — **SO 56632849** Streets Of Boston (18점) https://stackoverflow.com/a/56639479
  > "If you have an asynchronous worker whose lifecycles is truly global (they only die/end when your process dies), using GlobalScope or a similar life-long scope, is fine."

### 패턴 8: `CompletableFuture`가 예외를 먹었다
- **SO 24183246** "CompletableFuture swallows exceptions?" (2014-06, 47점, 조회 39.8k) https://stackoverflow.com/questions/24183246
  > "nothing happens, no exception is propagated."
  - Gregor Koukkoullis (26점) https://stackoverflow.com/a/24185146
    > "The problem is you never request to receive the results of your call to linksCF.thenAccept(..)."
- 진단: 예외는 `thenAccept`가 돌려준 **새 future**에 담겨 있는데, 그걸 버리고 앞 단계 future만 `get()`했다.
- 활용: 패턴 5·7과 한 줄기다. "실패가 돌아갈 부모가 없다" → structured concurrency의 동기.

### 패턴 9: 싱글턴 빈의 필드와 check-then-act
- **SO 9376291** "Spring MVC Singleton thread safety?" (2012-02, 6점, 조회 7.7k) https://stackoverflow.com/questions/9376291
  > "apparently all Spring beans are thread safe if they are stateless, but my bean is not stateless"
  - Ralph https://stackoverflow.com/a/9376421 — "volatile does not help."로 시작한다. 단, 이 답의 `volatile` 설명("synchronized 블록처럼 동작")은 부정확하니 인용하지 말 것.
- **SO 13051266** 'Race conditions "check-then-act" and "read-modify-write"' (2012-10, 7점, 조회 11.2k) https://stackoverflow.com/questions/13051266 — 답변 gurubelli https://stackoverflow.com/a/36563050
  > "This attempt at a put-if-absent operation has a race condition, even though contains and add are atomic."
- **HN: 운영에서 터진 공유 상태** (Dunedan, 2019-06-21) https://news.ycombinator.com/item?id=20245036
  > "Those log records contained future dates as well as invalid dates like 2019-02-30."

  과금 로그의 날짜 포매터를 스레드 안전하지 않게 쓴 탓으로 결론냈다. 작성자는 `SimpleDateFormat`이었을 것이라 하면서 확실하지 않다고 했다. **오프닝 후보.**

### 패턴 10: `@Transactional` + `synchronized`, `@Transactional` + coroutine
- **SO 41767860** "Spring @Transactional with synchronized keyword doesn't work" (2017-01, 27점, 조회 22.5k) https://stackoverflow.com/questions/41767860 — 채택 답변 JavaDevSweden (44점) https://stackoverflow.com/a/41767861
  > "The transaction code that Spring adds is not part of the synchronized method, so the T2 thread can actually start its method before the "commit" code is finished running, right after the first method call is done."

  락이 **커밋보다 먼저** 풀린다. 인스턴스가 둘이면 `synchronized`가 아예 소용없다는 점도 이어서 다룰 것.
- **SO 68590209** "Spring @Transactional on suspend function" (2021-07, 8점, 조회 8.3k) https://stackoverflow.com/questions/68590209
  > "I am kind of frustrated right now as I thought this will be much easier and the issue would be documented way better"
  - 채택 답변 mp911de https://stackoverflow.com/a/68590809
    > "JPA isn't supported with Coroutine Transactions as JPA is fully synchronous."
- **Spring Framework #26705** (2021, closed) https://github.com/spring-projects/spring-framework/issues/26705#issuecomment-816653989 — 관리자 sdeleuze
  > "So Coroutines transactions should be used with WebFlux and R2DBC, not WebMVC and JDBC."
- 버전 주의: 2021년 답변들이다. Spring Framework 7 / Boot 4 기준으로 공식 문서에서 다시 확인할 것.

### 패턴 11: 로그의 traceId가 사라졌다 (ThreadLocal·MDC)
- **SO 6073019** "How to use MDC with thread pools?" (2011-05, 206점, 조회 139k) https://stackoverflow.com/questions/6073019 — 답변 jlevy (110점) https://stackoverflow.com/a/19329668
  > "Avoids tacit bugs where the MDC is incorrect but you don't know it"

  빈 값보다 **재사용된 스레드에 남은 남의 값**이 더 위험하다는 논점. Spring `TaskDecorator` 해법은 https://stackoverflow.com/a/49800427
- **SO 46227462** "How to use code that relies on ThreadLocal with Kotlin coroutines" (2017-09, 49점, 조회 25.3k) https://stackoverflow.com/questions/46227462 — 답변 Roman Elizarov (60점) https://stackoverflow.com/a/46227463
  > "Coroutine's analog to ThreadLocal is CoroutineContext."

  이 답변의 `ContinuationInterceptor` 코드는 옛 방식이다. 현재는 `ThreadContextElement`·`MDCContext`를 확인할 것.
- **SO 77716273** (2023-12, 4점) https://stackoverflow.com/questions/77716273 — `StructuredTaskScope`에서 MDC는 어떻게 넘기느냐는 질문. 확립된 커뮤니티 답은 찾지 못했다.

### 패턴 12: `sleep`으로 버티는 동시성 테스트
- **SO 631598** "How to use JUnit to test asynchronous processes" (2009-03, 282점, 조회 264k) https://stackoverflow.com/questions/631598 — 답변 https://stackoverflow.com/a/47669002 (2점)
  > "This will only make your tests flaky (sometimes pass, sometimes fail)."

  높은 득표 답변은 `CountDownLatch`(232점)와 Awaitility(103점)다.
- **Apache Camel PR #23178** (2026-05-14 병합) https://github.com/apache/camel/pull/23178 — `Thread.sleep()`을 Awaitility로 바꾼 대규모 정리.
  > "Fix ~30 flaky tests across `camel-core` and `camel-management` by replacing `Thread.sleep()` with Awaitility, increasing tight timeouts, fixing race conditions, and fixing bugs."

  수정한 클래스를 100회 반복 실행해 검증했고, 그 과정에서 테스트가 아닌 **진짜 버그**(CAMEL-23513)도 하나 드러났다. "flaky는 버그 신호"라는 절에 맞다.

---

## 실무 휴리스틱 (모두 커뮤니티 의견, 검증 필요)

### 휴리스틱 1: 가상 스레드를 풀링하지 말고, 희소 자원에 세마포어를 걸어라
- cogman10 (2023-08-14) https://news.ycombinator.com/item?id=37127241
  > "Old java you might have limited concurrency using thread pool size. With virtual threads something like a blocking queue or semaphore is likely a better choice."
- 같은 권고가 HikariCP PR #2055와 "Ate My Memory" 스레드(https://news.ycombinator.com/item?id=44125734)에도 나온다.
- 반론 (XcrigX, 2023-10-20) https://github.com/brettwooldridge/HikariCP/pull/2055#issuecomment-1772907432
  > "If your data access operations are spread out in many places it's pretty ugly to go wrap each in a try/finally block, deal with InterruptedExceptions acquiring the semaphore, etc."

### 휴리스틱 2: 다 잡아야만 한다면 `ensureActive()`, 하지만 만능은 아니다
- 라이브러리 관리자 dkhalanskyjb (2024-02-14, +14) https://github.com/Kotlin/kotlinx.coroutines/issues/1814#issuecomment-1943224856
  > "Bad news: there's no version of `runCatching` that correctly supports what the coroutines library currently has."

  상황에 따라 권장이 둘로 갈린다: 일반 호출은 `if (e is CancellationException) ensureActive()`, Flow의 `emit`은 `if (e is CancellationException) throw e`. "항상 rethrow" 한 줄로 요약하면 틀린다.

### 휴리스틱 3: CPU 작업은 가상 스레드에 맡기지 말 것
- unscaled (2025-05-31) https://news.ycombinator.com/item?id=44141943
  > "Thousands of lightweight threads all competing for the same small number of CPU cores when processing their downloaded data."

---

## 논쟁점

### 논쟁 A: 가상 스레드가 Kotlin coroutines를 대체하는가
- 대체한다 / 새 프로젝트면 가상 스레드
  - Matthias247 (2022-10-26) https://news.ycombinator.com/item?id=33347478
    > "But I imagine for a new project you might want to opt to build on virtual threads instead of coroutines."
  - ceronman (2020-12-04) https://news.ycombinator.com/item?id=25301851 — 함수 색깔이 없고 스택 트레이스·디버거가 그대로라는 근거.
    > "Loom breaks that wall completely."
  - fallingbananna (2026-10-18) https://news.ycombinator.com/item?id=50144544
    > ""forever experimental" API that is full of footguns and lacks any observability."
- 대체하지 않는다
  - SO 77053797 "Java virtual threads vs Kotlin coroutines" (39점, 조회 25.9k) https://stackoverflow.com/questions/77053797 — Kiryl Tkach (15점) https://stackoverflow.com/a/77054564
    > "It is alright, Java virtual threads won't replace Kotlin coroutines."
  - jillesvangurp (2024-07-17) https://news.ycombinator.com/item?id=40983190
    > "There's actually very little point in using virtual threads in Kotlin. [...] The main benefit is dealing with legacy blocking Java libraries."
- 함께 쓴다: 가상 스레드를 디스패처로. SO https://stackoverflow.com/a/77570218 가 권한다. 반면 kotlinx.coroutines #3606 https://github.com/Kotlin/kotlinx.coroutines/issues/3606 (open)에서는 단순 연결의 실익을 의심한다. ninja- (2023-04-04):
  > "I am afraid there's a major flaw in the logic."
- **사실 충돌, 검증 필요:** "Loom's threads are pre-emptible"(gavinray, 2022 https://news.ycombinator.com/item?id=32914053) 대 "Java virtual threads, unlike goroutines in Go, cannot be preempted by the scheduler"(unscaled, 2025 https://news.ycombinator.com/item?id=44141943). JEP 444로 확인할 것.

### 논쟁 B: 리액티브(WebFlux·Reactor)는 끝났는가
- 끝났다
  - Patrol8394 (2023-04-12) https://news.ycombinator.com/item?id=35540692
    > "Never liked webflux, so complicated and hard to debug. Simple things become a project! Virtual threads to the rescue!"
- 틈새로 남는다 / 이유가 있다
  - ajdoingnothing (2023-08-09) https://news.ycombinator.com/item?id=37068675
    > "Reactive programming (e.g., Webflux) would become a niche (unless your use case truly requires streaming with a high number of TPS)."
  - munksbeer (2025-03-20) https://news.ycombinator.com/item?id=43421421
    > "The benefit of that style is you do not need any locking (within the same eventloop). How does virtual threads make that of no use?"

### 논쟁 C: 가상 스레드는 실제로 이득인가
- 회의론: hashmash (2024-07-17) https://news.ycombinator.com/item?id=40982639
  > "This isn't much different than sizing a traditional thread pool, and so I'm not sure what benefit virtual threads will really have in practice. You're swapping one config for another."
- 옹호: kdps (2025-09-13) https://news.ycombinator.com/item?id=45235923
  > "The real win isn't spawning a massive number of threads, but automatically yielding on network I/O, like e.g. goroutines do."

### 논쟁 D: pinning은 문서화된 한계인가, 깨진 약속인가 **[구버전 주의]**
- 문서화된 한계: samus (2024-01-16) https://news.ycombinator.com/item?id=39010795
  > "It's an explicitly documented shortcoming of the existing implementation that will be fixed soon."
- 깨진 약속: lmm (2024-01-16) https://news.ycombinator.com/item?id=39011410
  > "When a change to the runtime silently reduces the number of synchronized sections a program can enter concurrently, it's not at all surprising that this breaks working code."

### 논쟁 E: `CancellationException`은 API 결함인가, 다 잡는 사람 잘못인가 (#1814)
- 쓰는 쪽 잘못: joffrey-bion (2024-02-14, +15) https://github.com/Kotlin/kotlinx.coroutines/issues/1814#issuecomment-1943357072
  > "A newbie shouldn't catch all exceptions, that's the bad pattern to avoid, and easy to spot."
- API가 위험하다: NorbertSandor (2024-02-14) https://github.com/Kotlin/kotlinx.coroutines/issues/1814#issuecomment-1943306951
  > "Or - at least for me - it feels unsafe, I have to think about each `try-catch` how to correctly handle `CancellationException`."
- 이름값은 해야 한다: erikhuizinga (2021-01-19, +46) https://github.com/Kotlin/kotlinx.coroutines/issues/1814#issuecomment-762701839
  > "`runCatching` is expected to run catching. It would be very strange if some exceptions would not be caught by it."

### 논쟁 F: Structured Concurrency — 긴 preview는 신중함인가 지연인가, API는 충분한가
- [1차] API 변천: JDK 19·20 incubator → 21~24 preview → **25 생성자 대신 `open()` 팩터리와 `Joiner`** (JEP 505) → 26 `onTimeout()` 추가, `anySuccessfulResultOrThrow()`가 `anySuccessfulOrThrow()`로 (JEP 525) → 27 예외 타입 파라미터 `R_X`, `awaitAll()` 제거, `onTimeout()`이 `timeout()`으로 (JEP 533) → 28 변경 없이 정식화 (JEP 543). **`ShutdownOnFailure`를 쓰는 옛 블로그 코드는 25 이상에서 컴파일되지 않는다.**
- 너무 오래 걸린다: unscaled (2026-09-16) https://news.ycombinator.com/item?id=49722094
  > "Structured Concurrency: Coming to Java sometime in the future, but it's been in preview for very long now."
- 이미 쓰고 있고 만족한다: mands (2026-06-19) https://news.ycombinator.com/item?id=48604613
  > "Our work uses modern Java (26 w/ preview features - mainly for StructuredConcurrency), and it's fantastic."
- 더 유연해야 한다: Adam Warski, loom-dev (2025-09-26) https://mail.openjdk.org/pipermail/loom-dev/2025-September/007859.html
  > "SCS works great when tasks are independent, and known upfront; that is, when tasks aren't dynamically generated based on computations that are part of the scope."
- 단순해서 좋다: Robert Engels, loom-dev (2025-09-29) https://mail.openjdk.org/pipermail/loom-dev/2025-September/007885.html
  > "I read many of these comments and I shudder to think of how complex their codebases must be"
- 설계자 측: Viktor Klang (2025-09-26) https://mail.openjdk.org/pipermail/loom-dev/2025-September/007865.html
  > "It is however important to note that StructuredTaskScope is not the end state of Structured Concurrency."
- 실사용 함정: **SO 79748675** (2025-08, Java 25) https://stackoverflow.com/questions/79748675 — 불변 `Configuration`의 `withTimeout()` 반환값을 버려 타임아웃이 걸리지 않았다. Thomas Kläger https://stackoverflow.com/a/79748771
  > "But you throw away that new Configuration object and return the unconfigured Configuration object."

---

## 챕터 오프닝 후보 (강한 순)

1. CPU 0.13%, DB 정상, TCP는 연결되는데 HTTP 응답만 없다 (Spring Boot #51463, 2026-12)
2. 과금 로그에 찍힌 2월 30일 (HN 20245036)
3. 취소한 요청이 DB에 0을 썼다 (#1814)
4. "Nothing seems quite right." — 스레드 풀이 몰래 해 주던 일 (HikariCP #2055)
5. 가상 스레드로 바꿨는데 가상 스레드는 한 개뿐이었다 (SO 78061049)

## 수집 한계

- **Reddit(r/java, r/Kotlin) 미수집:** 비로그인 JSON API가 HTML을 돌려줘 원문을 확인할 수 없었다. loom-dev 글이 언급한 JEP 505 비판 스레드(https://www.reddit.com/r/java/comments/1nq25yr/critique_of_jep_505_structured_concurrency_fifth/)도 읽지 못했다.
- **Lobsters, Kotlin Slack, X·Mastodon 미검색.** 한국·일본 커뮤니티도 찾지 않았다(영어 우선 지시).
- loom-dev는 2025년 9월 글만 읽었다. 옛 아카이브는 2026년 2월에서 끝나고, 그 뒤 토론은 찾지 못했다.
- SO 자료는 2011~2021년에 몰려 있다. 문제는 여전해도 답의 코드는 낡았을 수 있다.
- HN 의견은 대부분 신원 미확인이고, 성능·메커니즘 주장은 측정 근거가 없다.
- check-then-act를 Spring 싱글턴에서 겪은 최근 운영 사례는 찾지 못했다. SO 질문과 HN 일화로 대신했다.
