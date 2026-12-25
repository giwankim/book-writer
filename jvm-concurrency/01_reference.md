# JVM Concurrency 레퍼런스

- 기준일(검색·확인 시점): 2026-12-24. "최신"·"현재"는 모두 이 날짜 기준.
- 대상 독자: Java와 Kotlin을 아는 주니어 백엔드 개발자. 책 언어 en, 약 150쪽.
- 출처 유형: **[웹]** 공식 문서·블로그 / **[논문]** / **[커뮤니티]** 개인 의견, 검증 필요 / **[LOCAL]** 웹 리서처가 이 머신에서 직접 실행 / **[javap]** `research/primary/toolchain-javap.md`.
- [LOCAL] 환경: macOS aarch64, 10 CPUs, JDK 21·25.0.5.1·27.0.1.1, Kotlin 2.5.0, kotlinx.coroutines 1.11.0. **단일 실행으로 동작을 보여 줄 뿐 벤치마크가 아니다.**
- 큰따옴표 안의 영어 문장은 원문 그대로다(`[...]`는 생략). 따옴표가 없거나 "의역"이라고 적힌 문장은 인용으로 쓰지 말 것.
- 원자료: `research/web.md`(W), `research/papers.md`, `research/community.md`, `research/primary/toolchain-javap.md`.

---

## 0. 집필 전에 먼저 볼 것

### 0.1 버전별 차이표 (JDK 21 / 24 / 25 / 26 / 27 / 28)

| 항목 | 21 | 24 | 25 | 26 | 27 | 28 (미출시) |
|---|---|---|---|---|---|---|
| 위치 | 구 LTS 기준선, 많은 사례 글의 환경 | 비LTS | **현재 LTS** (local 25.0.5.1) | GA 2026-03-17 | **최신**, GA 2026-09-15 (local 27.0.1.1) | GA **예정** 2027-03-09, 2026-12-03부터 Rampdown Phase One |
| Virtual threads | 정식 (JEP 444) | 정식 | 정식 | 정식 | 정식 | 정식 |
| `synchronized`·`Object.wait()`에서 블로킹 | carrier를 붙잡음(pinning) | unmount됨 (JEP 491) | 24와 같음. **이 동작을 가진 첫 LTS** | 같음 | 같음 | 같음 |
| `jdk.tracePinnedThreads` | 동작 | 제거, 설정해도 효과 없음 | 효과 없음 [LOCAL] | 효과 없음 | 효과 없음 | 효과 없음 |
| Structured concurrency 단계 | Preview 1 (JEP 453) | Preview 4 (JEP 499) | Preview 5 (JEP 505) | Preview 6 (JEP 525) | Preview 7 (JEP 533) | **Final 예정** (JEP 543), 27에서 변경 없음 |
| Scope 여는 법 | 생성자, `ShutdownOnFailure`/`ShutdownOnSuccess` | 21과 같음 | `StructuredTaskScope.open(...)` + `Joiner` | 같음. 설정 인자가 `Function` → `UnaryOperator` | 같음 + `open(UnaryOperator)` 추가 | 27과 같음 |
| 타입 파라미터 | 미조사 | 미조사 | `<T, R>` [javap] | 미확인 | `<T, R, R_X>` [javap] | 27과 같음 |
| `allSuccessfulOrThrow()` 결과 | 없음 | 없음 | `Stream<Subtask<T>>` | `List<T>` | `List<T>` | 27과 같음 |
| 첫 성공 joiner | 없음 | 없음 | `anySuccessfulResultOrThrow()` | `anySuccessfulOrThrow()`로 개명 | 같음 | 27과 같음 |
| `awaitAll()` | 없음 | 없음 | 있음 | 있음(27에서 제거) | **제거** | 없음 |
| 타임아웃 훅(Joiner) | 없음 | 없음 | 없음 | `onTimeout()` 추가 | `timeout()`으로 대체 | 27과 같음 |
| 하위 작업 실패 시 `join()` | 이 표 범위 밖(옛 API) | 옛 API | `StructuredTaskScope$FailedException` (unchecked) [LOCAL] | 미확인 | `ExecutionException` (**checked**) [LOCAL] | 27과 같음 |
| 타임아웃 시 `join()` | 옛 API | 옛 API | `StructuredTaskScope$TimeoutException` [LOCAL] | 미확인 | `ExecutionException`, cause = `CancelledByTimeoutException` [LOCAL] | 27과 같음 |
| Scoped values | Preview (JEP 446) | Preview (JEP 487, `callWhere`/`runWhere` 제거) | **Final** (JEP 506) | Final | Final | Final |
| `CompletableFuture` async 기본 executor | common pool 병렬도 < 2이면 작업마다 새 스레드 | 21과 같은 계열(25 릴리스 노트의 "previous releases") | **항상 common pool** | 25와 같음(직접 실행은 안 함) | 항상 common pool [LOCAL] | 변경 정보 없음 |
| final 필드를 deep reflection으로 변경 | 해당 없음 | 해당 없음 | 해당 없음 | 경고 (JEP 500) | 미조사 | 미조사 |
| STS용 `javac` 플래그 | `--enable-preview --release 21` | `--release 24` | `--release 25` | `--release 26` | `--release 27` | 정식이 되면 불필요 |

- 표 근거: 각 JEP의 History, JDK 25 릴리스 노트, [LOCAL], [javap]. JDK 26은 실행·javap 확인이 없고 JEP 525 본문만 근거다. JDK 28은 JEP 543의 "without further change"만 근거다.
- "21·24의 `--release` 값"은 JEP 525의 명령 패턴을 옮긴 것이다. 예제는 25와 27로만 쓸 것.
- **표현 규칙:** 2027-03-09 전까지는 "scheduled to be final in JDK 28". "is final"로 쓰지 말 것.
- **권장 본문 기준:** JDK 27 형태를 주 예제로(최종 형태와 같음), LTS 독자용으로 JDK 25 상자.

- "We here propose to finalize Structured Concurrency in JDK 28, without further change." — JEP 543, 웹
- "JDK 28 is in Rampdown Phase One. The overall feature set is frozen. No further JEPs will be targeted to this release." — JDK 28 project page, 웹

#### Structured concurrency JEP 전체 이력 [웹]

| JDK (GA) | JEP | Stage | Change |
|---|---|---|---|
| 19 | 428 | Incubator | first delivery |
| 20 | 437 | 2nd incubator | inherits scoped values |
| 21 | 453 | Preview 1 | in `java.util.concurrent`; `fork` returns `Subtask`, not `Future` |
| 22 | 462 | Preview 2 | no change |
| 23 | 480 | Preview 3 | no change |
| 24 | 499 | Preview 4 | no change |
| 25 | 505 | Preview 5 | constructors replaced by `StructuredTaskScope.open(...)`; `Joiner` policies replace `ShutdownOnFailure`/`ShutdownOnSuccess` |
| 26 (2026-03-17) | 525 | Preview 6 | `Joiner.onTimeout()` added; `allSuccessfulOrThrow()` returns a list of results, not a stream of subtasks; `anySuccessfulResultOrThrow()` renamed `anySuccessfulOrThrow()`; config parameter is `UnaryOperator`, not `Function` |
| 27 (2026-09-15) | 533 | Preview 7 | third type parameter `R_X` (exception type of `join()`); new `open(UnaryOperator)`; joiners make `join()` throw `ExecutionException`, with overloads taking a `Function`; `awaitAll()` removed; `onTimeout()` replaced by `timeout()` |
| 28 (planned 2027-03-09) | 543 | **Final** | no change |

#### JDK 25와 27에서 호출자가 보는 차이 [LOCAL]

| Situation | JDK 25 | JDK 27 |
|---|---|---|
| subtask fails | `StructuredTaskScope$FailedException` (unchecked), cause = subtask exception | `java.util.concurrent.ExecutionException` (checked), cause = subtask exception |
| timeout, `awaitAllSuccessfulOrThrow` joiner | `StructuredTaskScope$TimeoutException` | `ExecutionException` caused by `StructuredTaskScope$CancelledByTimeoutException` |
| `allSuccessfulOrThrow()` result | `Stream<Subtask<T>>`, so `.map(Subtask::get).toList()` | `List<T>`; the JDK 25 code fails to compile ("cannot find symbol: method map") |

### 0.2 쓰지 말 것·경고 목록

**버전·API**
1. JEP 506(Scoped Values, JDK 25 final)의 본문 예제는 아직 `new StructuredTaskScope.ShutdownOnFailure()`와 `throwIfFailed()`를 쓴다. JDK 25가 제거한 API다. **복사하지 말 것.** `ShutdownOnFailure`를 쓰는 옛 블로그 코드도 25 이상에서 컴파일되지 않는다.
2. JEP 444의 pinning 절(`synchronized`가 pin함, `ReentrantLock`으로 바꿀 것, `jdk.tracePinnedThreads`, `Object.wait()`)은 JDK 21~23 이야기다. 새 스레드 덤프에 락 정보가 없다는 설명도 JDK 27 가이드로 대체됐다.
3. "JDK 24면 pinning 끝"도 쓰지 말 것. JEP 491은 "nearly all cases"라고 했고, 네이티브 코드·클래스 로딩·클래스 초기화는 여전히 pin한다. Spring Boot #51463이 open이다.
4. `kotlinx.coroutines` `master` 문서는 1.12.0-rc01 기준이라 `nonCancellable { }`을 쓴다. 1.11.0 예제는 `withContext(NonCancellable) { }`. **1.12.0-rc01을 예제에 쓰지 말 것.**
5. `jdk.virtualThreadScheduler.minRunnable`은 소스에만 있고 Javadoc 표에 없다. 가르치지 말 것.
6. JDK 25 Javadoc의 `defaultExecutor()` 설명("or else an Executor using one thread per async task")은 옛 동작이다. 릴리스 노트와 [LOCAL] 결과를 따를 것.
7. Kotlin에서 `StructuredTaskScope`가 `--enable-preview` 없이 도는 것은 **관찰된 동작**이다. 공식 Kotlin 문서에서 찾지 못했다. 플래그가 없다고 안정된 API인 것은 아니라고 함께 쓸 것.
8. Lincheck 튜토리얼 대부분은 2.x API(`ModelCheckingOptions().check(...)`)와 옛 group id `org.jetbrains.kotlinx`를 쓴다. 4.0은 `org.jetbrains.lincheck`.

**코루틴 조언**

9. `runCatching` 조언을 "항상 `CancellationException`을 rethrow" 한 줄로 줄이면 틀린다. 관리자는 일반 호출에는 `if (e is CancellationException) ensureActive()`, Flow의 `emit`에는 `if (e is CancellationException) throw e`로 나눈다. 5.3 참조.
10. SO 58680028의 87점 답("Use runCatching{}")은 틀린 진단이다. 경고는 예외가 아니라 스레드 블로킹 경고다. 반례로만 쓸 것.
11. SO 54351785의 "`joinAll()`이 예외를 즉시 다시 던진다"는 설명은 옮기지 말 것(`Job.join()`은 실패를 던지지 않는 것으로 알려져 있음, 확인 필요).
12. SO 46227463의 `ContinuationInterceptor` 코드는 옛 방식이다. `ThreadContextElement`·`MDCContext`를 쓸 것.
13. SO 9376421의 `volatile` 설명("synchronized 블록처럼 동작")은 부정확하다. 인용하지 말 것.
14. `@Transactional suspend fun` + JDBC가 첫 suspension에서 커밋될 수 있다는 말은 **소스 읽기에서 나온 추론**이다. 실행 확인 전에는 단정하지 말 것(확인 필요).

**InfoQ, "Virtual Threads after JDK 24" (Sandeep Bharadwaj, 2026-07-31)에서 쓰지 말 것**

15. 처리율 3,594 → 7,426 req/s, p99 147 → 53 ms: 300 ms 지연 엔드포인트라는 설명과 맞지 않는다. closed-loop 사용자 500명이 300 ms씩 기다리면 약 1,667 req/s를 넘을 수 없고 p99가 300 ms 아래일 수 없다. (ThreadLocal 횟수는 이 문제와 무관해 쓸 수 있다.)
16. JDBC 표(+147%): 풀 20과 풀 50을 비교했고 양쪽 오류율이 ~37%다. virtual threads 효과로 분리되지 않는다.
17. "`StructuredTaskScope.fork()` 자식에서 `InheritableThreadLocal`이 null": [LOCAL] JDK 25·27에서 **상속됐다**.
18. "2026년 중반 기준 HikariCP에 병합된 virtual thread 수정이 없다": PR #2402가 2026-06-11 병합, 7.1.0에 포함.
19. 로컬 파일 I/O를 pinning으로 분류: JEP 444는 carrier를 붙잡되 스케줄러가 **보상**한다고 설명한다. pinning과 다르다.

**수치·논문**

20. 논문 14(VT 대 WebFlux)를 "virtual threads가 WebFlux보다 6배 빠르다"로 쓰지 말 것. 단일 조회 엔드포인트, DB 동거, JDBC/R2DBC 드라이버 차이, 플랫폼 스레드 기준선 없음.
21. Amdahl 1967의 40%와 5~7배는 1960년대 통계다. 오늘날 쓰는 공식도 그 글에는 없다. 공식은 Gunther 2008 식 (2)를 근거로 쓸 것.
22. Lu 2008은 C/C++ 애플리케이션 버그다. "원자성 위반 65%"처럼 97%에서 32%를 빼서 쓰지 말 것(겹칠 수 있음).
23. Brockbernd 2024는 "코루틴 버그의 25%"가 아니라 "연구한 코루틴 특유 버그 55건 중 14건"으로 쓸 것.
24. Tu 2019는 Go 사례임을 밝힐 것.
25. MIPRO 2024(S3)의 지연 감소 수치는 재인용이다. 원문 확인 전에는 "논문 14에 따르면"으로만.
26. S6의 63%·19%는 특정 OpenTelemetry eBPF 도구의 GitHub 이슈가 출처다. 일반화 금지. 논문 자체도 심사 전 프리프린트.
27. S4·S5(MIPRO 2022·2021)는 제목에서 virtual threads를 "structured concurrency"라 부른다. JDK에서는 별개 기능이니 용어를 따라 쓰지 말 것.
28. USL의 p는 물리 프로세서 수다. 스레드 수에 적용하면 유추라고 밝힐 것. 그림 1의 매개변수는 저자가 과장했다고 밝힌 값.
29. De Wael 2014 결론부의 컷오프 비율 55%는 표 2(46%)와 다르다. 표 2를 쓸 것.
30. "Loom이 von Behren 2003을 계승했다", "Kotlin 채널이 Hoare 1978에서 직접 왔다"는 별도 출처 없이 쓰지 말 것.
31. 리서치에서 제외한 수치(되살리지 말 것): Google·Amazon 사례라는 DEV Community 글(출처 확인 불가), 2,400 대 8,700 req/s 벤더 블로그(방법 없음), Kakao Pay 코루틴/virtual thread 시간 비교(작은 합성 테스트).

### 0.3 통념과 어긋나는 사실

1. Structured concurrency is **scheduled to be final in JDK 28** (2027-03-09), with the JDK 27 API unchanged. "Still in preview, may change" will date quickly.
2. "Avoid `synchronized` with virtual threads" is outdated from JDK 24. JEP 491 recommends `synchronized` where practical.
3. "Virtual threads need only a flag" is wrong: a pool library that spins (HikariCP 7.0.2) saturated all carriers without pinning.
4. `Dispatchers.IO.limitedParallelism(100)` can exceed 64 threads.
5. `withTimeout` around a blocking call can return a normal result long after the deadline.
6. `CompletableFuture.cancel(true)` does not interrupt. The small-container fallback of thread per task is gone since JDK 25.
7. Kotlin's `Mutex` is not reentrant, and `limitedParallelism(1)` is not a mutex.
8. JetBrains' own measurements found coroutines on virtual threads **slower** than `Dispatchers.Default` for non-blocking workloads.
9. Kotlin code can call the `StructuredTaskScope` preview without `--enable-preview`.
10. Netflix's stuck threads were waiting for a `ReentrantLock`, not for a monitor.

(1번의 "JDK 27 API unchanged"는 JEP 543 기준. 28은 아직 출시 전이다.)

---

## 1. 개념과 정의

### 1.1 왜 동시성이 필요한가: 세 가지 산수

**Little의 법칙 (L = λW)** [논문, Little 2011]
- "Little's Law says that the average number of items in a queuing system, denoted L, equals the average arrival rate of items to the system, λ, multiplied by the average waiting time of an item in the system, W." (p.536) — Little 2011, p.536, 논문
- 처리 중인 평균 요청 수 = 초당 요청 수 × 평균 응답 시간. 설명용 예시(논문 수치 아님): 초당 1,000건 × 평균 200 ms = 평균 200건. 스레드가 50개면 줄이 선다.
- virtual thread는 W를 줄이지 않고 감당할 수 있는 L을 키운다(리서처 해석, JEP 444의 "scale, not speed"와 일치).
- 평균 간의 관계다. p99나 최대 동시성은 알려 주지 않는다.
- 검산 예: 논문 14의 동시 요청 1,000건 → 1,000 ÷ 1.540초 ≈ 649 req/s, 1,000 ÷ 9.067초 ≈ 110 req/s(리서처 계산).

**Amdahl의 법칙** [논문, 식은 Gunther 2008 식 (2)]: S(p) = p / (1 + σ(p − 1)), p → ∞이면 1/σ. 순차 비율 5%면 상한 20배(계산 예시). `synchronized` 블록이 순차 비율이다.
- "the effort expended on achieving high parallel processing rates is wasted unless it is accompanied by achievements in sequential processing rates of very nearly the same magnitude." (재수록본 p.19) — Amdahl 1967, 재수록본 p.19, 논문

**Universal Scalability Law** [논문, Gunther 2008 프리프린트]: C(p) = p / (1 + σ(p − 1) + κp(p − 1)), 최대점 p* = √((1 − σ)/κ). 경합 σ는 곡선을 눕히고 일관성 비용 κ는 꺾어 내린다. κ = 0이면 Amdahl. 비유: 계산대 줄 = 경합, 참석자가 늘수록 맞출 쌍이 느는 회의 = 일관성 비용.
- "The important implication is that beyond p∗ the throughput becomes retrograde." (§2.3) — Gunther 2008, §2.3, 논문

**스레드 풀 크기** [웹, 고전 2002]
- "If we call this ratio WT/ST, for an N-processor system, you'll want to have approximately N*(1+WT/ST) threads to keep the processors fully utilized." — Brian Goetz, IBM developerWorks, 2002-07-01
- WT = 대기 시간, ST = 서비스 시간. 플랫폼 스레드 풀에는 여전히 유효한 추론.

### 1.2 Java Memory Model

규범 문서는 JLS SE 25 17장. "CPU 캐시에서 메인 메모리로 flush된다"가 아니라 happens-before로 설명한다.
- "If one action happens-before another, then the first is visible to and ordered before the second." — JLS SE 25 §17, 웹
- "An unlock on a monitor happens-before every subsequent lock on that monitor." — JLS SE 25 §17, 웹
- "A write to a volatile field (§8.3.1.4) happens-before every subsequent read of that field." — JLS SE 25 §17, 웹
- "A call to start() on a thread happens-before any actions in the started thread." — JLS SE 25 §17, 웹
- "All actions in a thread happen-before any other thread successfully returns from a join() on that thread." — JLS SE 25 §17, 웹
- "If a program is correctly synchronized, then all executions of the program will appear to be sequentially consistent" — JLS SE 25 §17, 웹
- "It is important to note that neither Thread.sleep nor Thread.yield have any synchronization semantics." — JLS SE 25 §17, 웹
- "It should be noted that the presence of a happens-before relationship between two actions does not necessarily imply that they have to take place in that order in an implementation." — JLS SE 25 §17, 웹
- "it guarantees sequential consistency to data-race-free programs." (초록, p.378) — Manson·Pugh·Adve 2005, p.378, 논문
- 데이터 경합 = 서로 다른 스레드의 충돌하는 두 접근이 happens-before로 정렬되지 않은 것.
- 첫 가시성 예제(논문 그림 3): `x = 1; ready = true;` / `if (ready) r1 = x;`. `ready`가 volatile이면 1. 아니면 `ready`는 true인데 `x`가 0으로 보일 수 있다.
- §17.7: volatile이 아닌 `long`/`double` 쓰기는 둘로 쪼개질 수 있다.
- `final` 필드(§17.5): 생성자에서 `this`가 새지 않는 한 보장. 2005년 논문은 `final`을 다루지 않으므로 JLS를 근거로.
- "Set the final fields for an object in that object's constructor; and do not write a reference to the object being constructed in a place where another thread can see it before the object's constructor is finished." — JLS SE 25 §17.5, 웹
- JEP 500 "Prepare to Make Final Mean Final"(JDK 26): deep reflection으로 final 필드를 바꾸면 경고. [웹]

`java.util.concurrent`의 보장 [웹, JDK 25 Javadoc]
- "Writes and reads of volatile fields have similar memory consistency effects as entering and exiting monitors, but do not entail mutual exclusion locking." — java.util.concurrent package Javadoc
- "Actions in a thread prior to placing an object into any concurrent collection happen-before actions subsequent to the access or removal of that element from the collection in another thread." — java.util.concurrent package Javadoc
- "Actions in a thread prior to the submission of a Runnable to an Executor happen-before its execution begins." — java.util.concurrent package Javadoc
- "Actions taken by the asynchronous computation represented by a Future happen-before actions subsequent to the retrieval of the result via Future.get() in another thread." — java.util.concurrent package Javadoc

### 1.3 락, 원자 변수, 동시성 컬렉션

- `synchronized`와 `ReentrantLock`: JDK 24 이후 JEP 491의 권고는 `synchronized`를 실용적인 곳에 쓰고, 유연성이 필요할 때 `ReentrantLock`. 이미 옮긴 코드를 되돌릴 필요는 없다.
- "Once the synchronized keyword no longer pins virtual threads, such migration will no longer be necessary." — JEP 491, 웹
- "Use synchronized where practical, since it is more convenient and less error prone, and use ReentrantLock and the other APIs in java.util.concurrent.locks when more flexibility is required." — JEP 491, 웹
- "Programs using fair locks accessed by many threads may display lower overall throughput (i.e., are slower; often much slower) than those using the default setting, but have smaller variances in times to obtain locks and guarantee lack of starvation." — ReentrantLock Javadoc (JDK 25), 웹
- "This class is usually preferable to AtomicLong when multiple threads update a common sum that is used for purposes such as collecting statistics, not for fine-grained synchronization control." — LongAdder Javadoc (JDK 25), 웹
- "The returned value is NOT an atomic snapshot" — LongAdder Javadoc (`sum()` 설명; web.md에 메서드명은 없음, 확인 필요), 웹
- "Some attempted update operations on this map by other threads may be blocked while computation is in progress, so the computation should be short and simple." — ConcurrentHashMap Javadoc (JDK 25), 웹
- "The mapping function must not modify this map during computation." — ConcurrentHashMap Javadoc (JDK 25), 웹
- "Like Hashtable but unlike HashMap, this class does not allow null to be used as a key or value." — ConcurrentHashMap Javadoc (JDK 25), 웹
- 관용구(Javadoc 제공): `freqs.computeIfAbsent(key, k -> new LongAdder()).increment();`
- check-then-act: 각 메서드가 원자적이어도 조합은 아니다.
- "This attempt at a put-if-absent operation has a race condition, even though contains and add are atomic." — SO 36563050 gurubelli, 커뮤니티
- 원자 변수도 공짜가 아니다: fork/join에서 공유 `AtomicInteger`로 합산하면 안티패턴 없는 동등 프로그램 대비 **95배 느림**(크기 10⁸ 마이크로벤치마크, De Wael 2014). [논문]
- lost update의 실물: jcstress `API_01_Simple`(`++v`를 두 actor가 실행) 샘플 출력에서 결과 `1, 1`이 46,946,789 샘플 = 10.1%. [웹, 소스 주석의 예시 출력]

**동시성 버그의 모양** [논문, Lu 외 2008, MySQL·Apache·Mozilla·OpenOffice의 버그 105건. 분모가 서로 다르다]

| 결과 | 비율 | 분모 |
|---|---|---|
| 원자성 위반 또는 순서 위반 | 97% | 비교착 74건 |
| 순서 위반 | 32% | 비교착 74건 |
| 여러 변수가 관여 | 34% | 비교착 74건 |
| 락 추가·변경이 아닌 방법으로 수정 | 73% | 비교착 74건 |
| 두 스레드 사이의 특정 부분 순서만 강제하면 반드시 발현 | 96% | 전체 105건 |
| 메모리 접근 4개 이하의 순서만 강제하면 반드시 발현 | 92% | 전체 105건 |
| 두 스레드가 최대 두 자원을 순환 대기 | 97% | 교착 31건 |
| 한 스레드가 자기가 쥔 자원을 다시 요청 | 22% | 교착 31건 |

- "About 73% of the examined non-deadlock concurrency bugs were not fixed by simply adding or changing locks, and many of the fixes were not correct at the first try" (초록, p.329) — Lu 외 2008, p.329, 논문
- 저자들은 모든 동시성 프로그램으로 일반화하지 않는다. 실용 교훈: 스레드 1,000개를 상상하지 말고 두 스레드와 두세 줄을 종이에 놓고 순서를 바꿔 볼 것.

### 1.4 Executor, ForkJoinPool, CompletableFuture

**ExecutorService·ThreadPoolExecutor** [웹, JDK 25 Javadoc]
- "This method waits until all tasks have completed execution and the executor has terminated." — ExecutorService / ThreadPoolExecutor Javadoc
- "If interrupted while waiting, this method stops all executing tasks as if by invoking shutdownNow()." — ExecutorService / ThreadPoolExecutor Javadoc
- "If corePoolSize or more threads are running, the Executor always prefers queuing a request rather than adding a new thread." — ExecutorService / ThreadPoolExecutor Javadoc
- "Thus, no more than corePoolSize threads will ever be created. (And the value of the maximumPoolSize therefore doesn't have any effect.)" — ExecutorService / ThreadPoolExecutor Javadoc
- `close()`는 JDK 19부터. 기다리는 시간에 제한이 없다. 무제한 큐에서는 `maximumPoolSize`가 효과가 없다.

**ForkJoinPool과 work stealing** [논문, Lea 2000]
- "It reduces contention by having stealers operate on the opposite side of the deque as owners." (§2) — Lea 2000, §2, 논문
- Lea의 프레임워크: 자기 작업은 LIFO, 훔칠 때는 FIFO. 30 스레드에서 같은 프레임워크의 1 스레드 대비 속도 향상 최고 28.2배(적분), 최저 15.35배(LU 분해). 30-CPU Sun Enterprise 10000, JVM 1.2, 2000년 `FJTask` 측정이며 오늘날 `ForkJoinPool`의 측정이 아니다.
- virtual thread 스케줄러는 **FIFO 모드** `ForkJoinPool`이고 common pool과 별개다(JEP 444). Lea의 LIFO 설명을 그대로 옮기지 말 것.
- 실태(De Wael 외 2014, 오픈소스 Java 프로젝트 120개): 명시적 순차 컷오프 있음 55개(46%), 없음 54개(45%), 기저 조건만 11개(9%). 무거운 분할 24개(20%), 무거운 병합 15개(13%), 부적절한 공유 18개(15%). 배열을 복사하며 분할하면 동등 프로그램 대비 28배 느림, `ArrayList`는 최악 20% 느림.
- "a program with anti-pattern can be up to two orders of magnitude slower than the equivalent program without the anti-patterns." (§5) — De Wael 외 2014, §5, 논문
- 이론(Blumofe·Leiserson 1999, 초록만 확인): 기대 시간 T₁/P + O(T∞).

**CompletableFuture** [웹, JDK 25 Javadoc·릴리스 노트 JDK-8319447]
- "All async methods without an explicit Executor argument, as well as those involving delays are performed using the ForkJoinPool.commonPool()." — CompletableFuture Javadoc (JDK 25)
- "this value has no effect in this implementation because interrupts are not used to control processing." — CompletableFuture Javadoc (JDK 25)
- "Since (unlike FutureTask) this class has no direct control over the computation that causes it to be completed, cancellation is treated as just another form of exceptional completion." — CompletableFuture Javadoc (JDK 25)
- "This differs to previous releases where a new thread was created for each async task when the ForkJoinPool common pool was configured with parallelism less than 2." — JDK 25 release notes
- `join()`은 unchecked `CompletionException`, `get()`은 checked `ExecutionException`. `cancel(true)`는 실행 중인 작업을 interrupt하지 않는다. `orTimeout(50ms)`는 `TimeoutException`을 각각의 예외로 감싸 드러낸다. [LOCAL 25·27]
- `-Djava.util.concurrent.ForkJoinPool.common.parallelism=1`: JDK 21은 `Thread-0`(ThreadPerTaskExecutor), 25·27은 `ForkJoinPool.commonPool-worker-1`에서 실행. [LOCAL]
- 시그니처: `orTimeout(long, TimeUnit)`, `completeOnTimeout(T, long, TimeUnit)`.

### 1.5 Virtual threads

- `java.lang.Thread`의 한 종류로, 평생 OS 스레드를 붙잡지 않는다. carrier(스케줄러의 플랫폼 스레드) 위에 mount되고 블로킹 때 unmount된다. 기본 병렬도 = 사용 가능 프로세서 수, 최대 풀 256(소스는 `max(parallelism, 256)`).
- 항상 daemon, 우선순위는 NORM_PRIORITY 고정, 시분할 없음. 스택은 힙의 stack chunk 객체이며 GC root가 아니다.
- "Virtual threads are not faster threads — they do not run code any faster than platform threads. They exist to provide scale (higher throughput), not speed (lower latency)." — JEP 444, 웹
- "The number of concurrent tasks is high (more than a few thousand), and" — JEP 444, 웹
- "The workload is not CPU-bound, since having many more threads than processor cores cannot improve throughput in that case." — JEP 444, 웹
- "A thread pool, like any resource pool, is intended to share expensive resources, but virtual threads are not expensive so there is never a need to pool them." — JEP 444, 웹
- "The scheduler does not currently implement time sharing for virtual threads." — JEP 444, 웹
- "Virtual threads are always daemon threads." — JEP 444, 웹
- "The number of platform threads available for scheduling virtual threads. It defaults to the number of available processors." — Thread Javadoc (JDK 25), 웹
- "The maximum number of platform threads available to the scheduler. It defaults to 256." — Thread Javadoc (JDK 25), 웹
- "Virtual threads can significantly improve the throughput—not the latency—of servers written in the thread-per-request style." — Oracle Core Libraries guide (JDK 27), 웹
- "Converting n platform threads to n virtual threads would yield little benefit; rather, it's tasks that need to be converted." — Oracle Core Libraries guide (JDK 27), 웹
- "As a rule of thumb, if your application never has 10,000 virtual threads or more, it is unlikely to benefit from virtual threads." — Oracle Core Libraries guide (JDK 27), 웹
- "Pools are designed to share scarce resources, and virtual threads aren’t scarce and therefore should never be pooled!" — Oracle Core Libraries guide (JDK 27), 웹
- "However, virtual threads are never pooled and never reused by unrelated tasks." — Oracle Core Libraries guide (JDK 27), 웹
- JEP 444의 설명용 수치(벤치마크 아님): 1초 자는 작업 10,000개. `Executors.newFixedThreadPool(200)`은 200 tasks/s, virtual threads는 약 10,000 tasks/s ("after sufficient warmup").
- **기준이 두 개다:** JEP 444는 "more than a few thousand" 동시 작업, Oracle 가이드는 "10,000 virtual threads or more". 둘 다 원문 표현으로 쓸 것.

**Pinning (JDK 24 이후)** [웹, JEP 491]
- "This will eliminate nearly all cases of virtual threads being pinned to platform threads" — JEP 491
- "We will therefore remove this system property; setting it on the command line will have no effect." — JEP 491
- "These cases should rarely cause issues but we will revisit them if they prove to be problematic." — JEP 491
- 남은 pinning: Java로 되돌아와 블로킹하는 네이티브 코드(JNI/FFM), 심볼릭 참조 해석 중 클래스 로딩, 클래스 초기화 블록 안의 블로킹, 다른 스레드의 클래스 초기화 대기.
- 많은 파일시스템 연산은 unmount하지 않지만 스케줄러가 carrier를 임시로 늘려 보상한다(JEP 444). pinning과 구분.
- **같은 코드, 두 JDK 데모** [LOCAL]: 10 CPUs에서 virtual thread 40개가 각자 `synchronized(own lock){ Thread.sleep(500) }` → JDK 21 = 2,022 ms, JDK 25 = 512 ms, JDK 27 = 510 ms.

### 1.6 Structured concurrency

- "Structured concurrency derives from a simple principle: If a task splits into concurrent subtasks then they all return to the same place, namely the task's code block." — JEP 525/505 (web.md가 두 문서를 한 항목으로 묶음), 웹
- "The term "structured concurrency" was coined by Martin Sústrik and popularized by Nathaniel J. Smith." — JEP 525/505 (web.md가 두 문서를 한 항목으로 묶음), 웹
- "It is not a goal to replace any of the concurrency constructs in the java.util.concurrent package, such as ExecutorService or Future." — JEP 525/505 (web.md가 두 문서를 한 항목으로 묶음), 웹
- "All of the subtasks' threads are guaranteed to have terminated once the scope is closed, and no thread is left behind when the block exits." — JEP 543, 웹
- "To allow for cancellation, subtasks must be coded so that they finish as soon as possible when interrupted." — JEP 543, 웹
- "When using any kind of Joiner, it is critical to create a new Joiner for each StructuredTaskScope." — JEP 543, 웹
- 동기: `ExecutorService`를 쓴 `handle()`은 형제 작업이 실패하거나, 호출자가 interrupt되거나, 둘째 작업이 이미 실패했는데 첫 `get()`이 막혀 있으면 스레드를 흘린다.
- 뿌리: Dijkstra 1968(동시성을 논한 글은 아님) → Martin Sústrik, "Structured Concurrency" → Nathaniel J. Smith, 2018-04-25.
- "our intellectual powers are rather geared to master static relations and that our powers to visualize processes evolving in time are relatively poorly developed." (EWD215) — Dijkstra 1968, EWD215, 논문
- "go statements are a form of goto statement." — Nathaniel J. Smith 2018, 웹
- "the nursery block doesn't exit until all the tasks inside it have exited" — Nathaniel J. Smith 2018, 웹
- **용어의 기원:** JEP는 Sústrik이 만들고 Smith가 널리 알렸다고 적는다(위 인용). 논문 리서처는 최초 사용자를 독립 확인하지 못했다. "According to the JEP"로 귀속할 것. Sústrik 글의 원 게시일 2016-02-07은 2차 자료로만 확인(현재 페이지 메타데이터는 2024-06-29).
- 전달 비유: `submit()` 후 잊기 = 어디로 갔는지 모르는 goto, 스코프 = 들어간 만큼 나오는 블록.
- JDK 27의 세 번째 타입 파라미터:
- "The StructuredTaskScope and Joiner interfaces now have a third type parameter, R_X, for the type of the exception that the join() method of StructuredTaskScope can throw." — JEP 533, 웹
- "The Joiner factory method awaitAll() has been removed." — JEP 533, 웹
- 27의 `Joiner`는 `result()`와 `timeout()`이 모두 abstract다. 25는 `result()`만 abstract다. 커스텀 joiner를 만들면 27에서는 둘 다 구현해야 한다. [javap에서 읽음]
- 실행: `javac --release 27 --enable-preview Main.java` 후 `java --enable-preview Main`, 또는 `java --enable-preview Main.java`.

### 1.7 Scoped values (JDK 25 final)

호출자에서 피호출자로 가는 단방향·불변·범위 한정 공유.
- "Scoped values are easier to reason about than thread-local variables. They also have lower space and time costs, especially when used together with virtual threads (JEP 444) and structured concurrency (JEP 505)." — JEP 506, 웹
- "The ScopedValue.orElse method no longer accepts null as its argument." — JEP 506, 웹
- "Legacy thread management classes such as ForkJoinPool do not support inheritance of scoped values" — JEP 506, 웹
- "This use of thread-local variables is perfectly reasonable with virtual threads. However, consider using the safer and more efficient scoped values." — Oracle guide (JDK 27, thread-local 절), 웹

| 자식에서 보이는가 [LOCAL, 25·27] | `ScopedValue` | `InheritableThreadLocal` | `ThreadLocal` |
|---|---|---|---|
| `scope.fork` | 보임 | 보임 | null |
| `newVirtualThreadPerTaskExecutor().submit` | **unbound** | 보임 | 미기록 |

- unbound `get()`은 `NoSuchElementException`, `orElse(null)`은 `NullPointerException`. [LOCAL]
- 이력: 429(20, incubator), 446(21), 464(22, 변경 없음), 481(23, `getWhere` 제거), 487(24, `callWhere`/`runWhere` 제거), 506(25, final).

### 1.8 Kotlin coroutines (1.11.0 기준)

- `suspend`는 언어, `launch`·`async`·`Flow`는 라이브러리. 배경은 Elizarov 외 2021(**초록만 확인**; CPS·상태 기계 설명의 근거로는 쓰지 말고 공식 문서나 KEEP를 쓸 것).
- "Kotlin provides a compact built-in API for coroutine support, thus giving a lot of implementation freedom to the developer" (초록) — Elizarov 외 2021, 초록, 논문

**취소와 타임아웃** [웹]
- "This means that coroutines only react to cancellation when they cooperate by suspending or checking for cancellation explicitly." — Cancellation guide (1.11.0)
- "Catching CancellationException can break the cancellation propagation." — Cancellation guide (1.11.0)
- "If you must catch it, rethrow it to let the cancellation propagate correctly through the coroutine hierarchy." — Cancellation guide (1.11.0)
- "However, when you call them from a coroutine, cancellation doesn't interrupt the thread." — Cancellation guide (1.11.0)
- "A call to a suspend function is a suspension point, but it doesn't always suspend." — Cancellation guide (1.11.0)
- "It only cancels the running block, but it's up to the block to notice that it was cancelled, for example, by suspending or checking isActive." — withTimeout KDoc (1.11.0)
- "The reason is that when coroutines finish with a CancellationException, the error does not get propagated to the parent, just like it doesn't when a child actually gets cancelled." — withTimeout KDoc (1.11.0)
- `TimeoutCancellationException`은 `CancellationException`이다. 오류로 다루려면 `withTimeoutOrNull(...) ?: error(...)`.
- [LOCAL] 결과:
- `withTimeout(100.milliseconds) { Thread.sleep(500); "done" }` took about 510 ms and **returned "done" with no exception**, in `runBlocking` and on `Dispatchers.Default`.
- With `runInterruptible(Dispatchers.IO) { Thread.sleep(1000) }` inside, it timed out at 103 ms.
- `runCatching { withTimeout(...) { delay(...) } }` captured `TimeoutCancellationException` as a plain failure (the swallowing pitfall).
- `coroutineScope { launch { withTimeout(10.milliseconds) { delay(1.seconds) } } }`: the parent finished normally.
- API: `isActive`, `ensureActive()`, `yield()`, `cancelAndJoin()`, `awaitCancellation()`, `runInterruptible(context) { }`.

**스코프와 예외** [웹]
- "Failing with a CancellationException only cancels the coroutine itself and its children. It does not affect the parent or sibling coroutines and is not considered a failure." — coroutineScope 등 KDoc / exception guide (1.11.0)
- "If a child coroutine launched in the new scope fails, it will not affect the other children of the scope." — supervisorScope KDoc (1.11.0)
- "However, if the block finishes with an exception, it will cancel the scope and all its children." — supervisorScope KDoc (1.11.0)
- "supervisorScope is a good choice for launching multiple coroutines where some failures are acceptable and should not affect the others." — supervisorScope KDoc (1.11.0)
- "Coroutine builders come in two flavors: propagating exceptions automatically (launch) or exposing them to users (async and produce)." — Exception handling guide
- `CoroutineExceptionHandler`는 루트 코루틴(과 supervisor의 직속 자식)에서만 동작하고 `async`에는 효과가 없다. 첫 예외가 이기고 나중 것은 suppressed.
- 1.11.0부터 코루틴 빌더에 `Job`을 넘기면 deprecated 경고(#4435).

**Dispatcher** [웹]
- "It defaults to the limit of 64 threads or the number of cores (whichever is larger)." — Dispatchers / CoroutineDispatcher KDoc (1.11.0)
- "Dispatchers.IO has a unique property of elasticity: its views obtained with CoroutineDispatcher.limitedParallelism are not restricted by the Dispatchers.IO parallelism." — Dispatchers / CoroutineDispatcher KDoc (1.11.0)
- "limitedParallelism limits how many threads can execute some code in parallel, but does not limit how many coroutines execute concurrently!" — Dispatchers / CoroutineDispatcher KDoc (1.11.0)
- "This is an appropriate choice for compute-intensive coroutines that consume CPU resources." — Dispatchers / CoroutineDispatcher KDoc (1.11.0)
- `IO`는 `Default`와 스레드를 공유한다. `IO`의 view는 64에 묶이지 않아 64 + 100 + 60 스레드가 돌 수 있다. `limitedParallelism(1)`은 mutex가 아니다(하나가 suspend된 사이 다른 코루틴이 돈다). `limitedParallelism`은 1.9.0부터 stable.
- [LOCAL] `Thread.sleep(200)` 최대 동시 실행: `Dispatchers.IO` = 64, `Dispatchers.IO.limitedParallelism(100)` = **100**, `Dispatchers.Default` = 10(CPU 수).

**runBlocking** [웹]
- "It is designed to bridge regular blocking code to libraries that are written in suspending style, to be used in main functions, in tests, and in non-suspend callbacks when suspend functions need to be called." — runBlocking KDoc (1.11.0)
- "Calling runBlocking from a suspend function is redundant." — runBlocking KDoc (1.11.0)
- "Nested runBlocking calls may execute other coroutines' tasks from the same event loop instead of running their own tasks." — runBlocking KDoc (1.11.0)
- 두 증거: [LOCAL] 10 CPUs, `Dispatchers.Default`의 코루틴 10개가 각각 `runBlocking { withContext(Dispatchers.Default) { delay(10) } }` → **deadlock**, 25초 뒤 강제 종료. 바깥 `withTimeoutOrNull(3000.milliseconds)`도 구하지 못했다(끝나지 않는 자식을 스코프가 기다림). / [논문] Brockbernd 외 2024 Listing 4: `Dispatchers.Default`에 코루틴 1,000개, 일반 함수 안에서 `runBlocking { launch(Dispatchers.Default) { … } }`. 해결은 `suspend` + `coroutineScope`.
- "A common misconception is that the runBlocking builder can safely be used in non-suspending functions." (p.8:8) — Brockbernd 외 2024, p.8:8, 논문

**공유 상태** [웹]
- "It is non-reentrant, that is invoking lock even from the same thread/coroutine that currently holds the lock still suspends the invoker." — Mutex KDoc (1.11.0)
- "An unlock operation on a Mutex happens-before every subsequent successful lock on that Mutex." — Mutex KDoc (1.11.0)
- "There is a common misconception that making a variable volatile solves concurrency problem." — Shared mutable state guide
- `Mutex`·`Semaphore` 모두 공정(FIFO). `mutex.withLock { }`, `semaphore.withPermit { }`.

**실제 코루틴 버그** [논문, Brockbernd 외 2024. 분모 = 저장소 7개에서 확정한 코루틴 특유 버그 55건, 비율은 리서처가 표 2에서 계산]

| 패턴 | 건수 | 비율 |
|---|---|---|
| `CancellationException`을 삼킴 | 14 | 25% |
| 코루틴 안에서 `runBlocking` 중첩 | 11 | 20% |
| 비동기 객체 상태 조회 경쟁 | 5 | 9% |
| 스코프 넘기기 | 4 | 7% |
| 취소로 동기화 | 4 | 7% |
| 미분류 | 17 | 31% |

- 데이터 경합 같은 고전 버그는 제외한 표본이고, 55건 중 23건이 IntelliJ, 다수가 Android 앱. 저자들은 취소 삼키기가 엄밀히는 동시성 버그가 아니라고 밝힌다.

### 1.9 Channel과 Flow

- "By default, Channel() function creates a "Rendezvous" channel" — Channels guide, 웹
- "State flow never completes." — StateFlow KDoc / Flow 문서 (1.11.0), 웹
- "So a slow collector skips fast updates, but always collects the most recently emitted value." — StateFlow KDoc / Flow 문서 (1.11.0), 웹
- Flow는 cold. `StateFlow`는 현재 값과 `equals`인 값을 버리므로 상태 보관함이지 이벤트 큐가 아니다. `MutableStateFlow.update { }`는 원자적. `Channel<Int>(4)`는 버퍼가 차면 `send`가 suspend.
- 뿌리: CSP(Hoare 1978). 단 그 논문의 통신은 이름 붙은 채널이 아니라 프로세스를 직접 지목한다.
- "This paper suggests that input and output are basic primitives of programming and that parallel composition of communicating sequential processes is a fundamental program structuring method." (초록, p.666) — Hoare 1978, p.666, 논문
- 균형: 채널이 곧 안전은 아니다. Go 프로젝트 6개의 버그 171건 중 blocking 버그 85건의 약 58%가 메시지 전달, 42%가 공유 메모리 보호 오류(Tu 외 2019, **Go 사례**). [논문]

---

## 2. 핵심 관점들

### 2.1 처리율이지 속도가 아니다
JEP 444와 Oracle 가이드의 공통 메시지. CPU 작업에는 이득이 없다: MIPRO 2025(S2, 초록)에서 Java 21 virtual threads가 비가상 스레드보다 약간 느렸다(수치 없음).
- "Thousands of lightweight threads all competing for the same small number of CPU cores when processing their downloaded data." — unscaled, HN 2025-05-31, 커뮤니티

### 2.2 병목은 사라지지 않고 옮겨 간다
플랫폼 스레드 풀은 몰래 동시성 제한기 노릇을 했다. 그것을 없애면 DB 커넥션·외부 API가 다음 한계다.
- "In previous multi-threaded usages involving Hikari, there was likely a threadpool of platform threads which effectively throttled the number of requests to the connection pool. If applications simply switch from a fixed threadpool to virtual threads this throttling goes away." — XcrigX, HikariCP PR #2055, 2023-10-19, 커뮤니티
- "The main production risk has shifted from carrier-thread starvation to downstream-resource exhaustion." — Sandeep Bharadwaj, InfoQ 2026-07-31, 웹(신뢰성 중, 0.2의 경고 참조)
- "You want a small pool, saturated with threads waiting for connections." — HikariCP wiki, About Pool Sizing, 웹

### 2.3 스레드가 나쁜 것이 아니라 구현이 비쌌다
von Behren 외 2003은 Loom보다 앞서 같은 논지를 폈다(연결은 리서처 해석).
- "the weaknesses of threads are artifacts of specific threading implementations and not inherent to the threading paradigm." (초록, p.19) — von Behren 외 2003, p.19, 논문
- 수치: 스레드 패키지 100,000 스레드까지 확장. 최대 대역폭 Knot-C 약 700 Mbit/s 대 Haboob 500 Mbit/s(두 서버의 런타임이 달라 순수 비교 아님).

### 2.4 실패와 취소는 돌아갈 부모가 있어야 한다
버려진 `CompletableFuture`, `GlobalScope`, 삼켜진 `CancellationException`은 한 줄기다. structured concurrency(Java)와 `coroutineScope`(Kotlin)가 같은 답을 준다.
- "nothing happens, no exception is propagated." — SO 24183246, 2014-06, 커뮤니티
- "They will continue to execute (potentially indefinitely), and if they fail, you won't know about it." — marstran, SO 54351785, 커뮤니티

### 2.5 블로킹 API면 virtual threads, suspending API면 coroutines
- "These results do not support out-of-the-box VT integration in kotlinx.coroutines at this point." — KEEP note 0011, 웹(공식 저장소의 연구 노트, 제품 발표 아님)
- "VTs may still benefit code that blocks threads, but that potential benefit was not measured here." — KEEP note 0011, 웹(공식 저장소의 연구 노트, 제품 발표 아님)
- "If an application uses Kotlin-first libraries and APIs that appropriately use async calls and adapt them for Kotlin coroutines, then using Virtual Threads might provide no benefits at all." — KEEP note 0011, 웹(공식 저장소의 연구 노트, 제품 발표 아님)
- "Virtual Threads still can provide overall benefit depending on the codebase, but it should remain a mindful developer's choice." — KEEP note 0011, 웹(공식 저장소의 연구 노트, 제품 발표 아님)
- "Use Virtual Threads directly where they fit." — KEEP note 0011, 웹(공식 저장소의 연구 노트, 제품 발표 아님)
- 측정(분모 = `Dispatchers.Default`, rsocket-kotlin request-stream, patched Ktor, Apple M3 Max, worker/carrier 4개, JVM 21.0.10): VT-per-task −39.7%(6.155 대 3.714 ops/s), VT-per-coroutine −37.1%, 최선의 custom batching −12.5%(JVM 21)·−7.9%(JVM 26). ops는 요청이 아니라 벤치마크 호출 단위. **블로킹 코드는 측정하지 않았다.**
- 블로킹 호출용 디스패처: `Executors.newVirtualThreadPerTaskExecutor().asCoroutineDispatcher()`. [LOCAL] 블로킹 작업 300개가 동시에 실행(`Dispatchers.IO`는 64). 닫아야 하는 자원이다.

---

## 3. 대표 사례

### 3.1 Netflix, "Java 21 Virtual Threads - Dude, Where's My Lock?" (2024-07-29) [웹, **Java 21, 구버전**]
Vadim Filanovsky, Mike Huang, Danny Thomas, Martin Chalupa. Spring Boot 3 + Tomcat이 JVM은 살아 있는데 응답을 멈췄다. `closeWait` 소켓이 쌓이고 `jstack`은 한가한 JVM을 보였다. 4 vCPU에서 virtual thread 4개가 `synchronized`(Brave `RealSpan.finish`) 안에 pin된 채 `ReentrantLock`을 기다렸고, 다음 주인으로 지목된 다섯째(pin 안 됨)는 올라탈 carrier가 없었다.
- "The instances that experienced the issue simply stopped serving traffic even though the JVM on those instances remained up and running." — Netflix TechBlog
- "It’s a variation of the classic deadlock problem, but instead of 2 locks we have one lock and a semaphore with 4 permits as represented by the fork-join pool." — Netflix TechBlog
- "Despite some sharp edges as of Java 21, virtual threads largely deliver on their promise." — Netflix TechBlog
- 교정: 기다린 락은 `ReentrantLock`이었다. JEP 491이 이 pinning을 JDK 24에서 없앴다. 글에 처리율 수치는 없다.

### 3.2 HikariCP의 `Thread.yield()` 스핀 (2026) [웹 + 커뮤니티]
JDK 24 이후 교훈: pinning만이 함정이 아니다. 7.0.2가 커넥션 반환 때 스핀해 carrier를 모두 점유했다(#2398, krisiye, 2026-04-09, JDK 21에서 재현). PR #2402(2026-06-11 병합), 7.1.0(2026-06-14)에서 수정. Boot 4.2가 관리하는 버전이 7.1.0.
- "all 6 carrier threads simultaneously running virtual threads that are all stuck in the exact same requite() yield-spin" — HikariCP #2398
- PR #2402 수치(작성자 로컬 하네스, JDK 25.0.3, virtual worker 2,000개가 bag 항목 50개를 다툼, 20초): 7.0.2 = 6.66M borrows/s, 패치 = 11.63M borrows/s. 풀만의 마이크로벤치마크, DB 없음.

### 3.3 Spring Boot #51463 (2026-08-26 개설, **open**) [커뮤니티, 현행]
JDK 25 + Boot 4.x에서 멈춤. 공통점은 CPU가 적은 컨테이너(2 carrier), 실행 가능 단일 jar, 클래스 로딩. 일반 shadow jar에서도 재현. **근본 원인 미확정. "원인 조사 중"으로만 쓸 것.**
- "Coupled with the use of virtual threads, it suggests that the problem's at least related to the capacity of the fork-join pool." — 관리자 wilkinsona, 2026-09-16
- "As before, the thread that's holding the lock doesn't appear in the thread dump." — 관리자 wilkinsona, 2026-09-16
- "I will keep virtual threads disabled in production for now." — cdesmetz, 2026-12-13 (Boot 4.2.0 / Java 25.0.5.1, 운영에서 두 번 멈춤, CPU 약 0.13%)
- louis-belleville(2026-12-15, 2 vCPU)의 분석(의역): 멈춘 carrier 둘이 JVM이 시작한 클래스 로딩과 네이티브 프레임(`defineClass1`)에 묶여 있었다.

### 3.4 IBM Open Liberty (InfoQ, 2024-07-11) [웹, JDK 21] — 부정적 결과
Gary DeVal, Vijay Sundaresan, Rich Hagarty, Laura Cowen. Liberty 23.0.0.10, Temurin 21.0.1_12. **분모: Liberty의 자가 조정 플랫폼 스레드 풀**(대부분의 앱에는 없는 강한 기준선). 벤치마크 앱이며 실서비스 트래픽이 아니다.
- CPU 위주 앱: 처리율 10-40% 낮음. / `mp-ping`(응답 0.05-0.10 ms, 2 CPUs): Linux 4.18에서 풀의 50-55%, Linux 5.14/6.2에서 20-30% 낮음(ForkJoinPool과 Linux 스케줄러 상호작용). / 스레드 수천 개: 풀이 2-3% 빠르고 CPU 약 10% 덜 씀. / 갑작스러운 부하의 ramp-up: virtual threads가 빠름.
- "For some configurations, workloads had 10-40% lower throughput when using virtual threads than when using Liberty’s thread pool." — IBM, InfoQ 2024-07-11
- "The throughput on virtual threads was as low as 50-55% of the throughput on Liberty’s thread pool" — IBM, InfoQ 2024-07-11
- "we decided against replacing the Liberty thread pool with virtual threads for the time being" — IBM, InfoQ 2024-07-11

### 3.5 Cashfree Payments (2025-07-01) [웹, Java 21, 신뢰성 중상]
2-5초 걸리는 은행 API 호출에 적합. 스택이 네이티브 메모리에서 힙으로 옮겨 가 힙 사용이 늘었고(수치 없음) 세마포어로 제한했다.
- "there’s a significant increase in heap memory usage after moving to Virtual Threads" — Cashfree
- 주의: 이 글은 ThreadLocal 캐시용 고정 풀 유지를 권하고, Scoped Values가 Java 21에 나왔다고 쓴다(당시 preview, 25에서 final).

### 3.6 ThreadLocal 캐시가 캐시가 아니게 된다 [웹, InfoQ 2026-07-31]
c7i.2xlarge(8 vCPU), 사용자 500, 60초: `ThreadLocal.withInitial` 실행 횟수가 플랫폼 스레드 200회, virtual threads 443,267회.
- "ThreadLocal caching silently stops caching under virtual threads." — Sandeep Bharadwaj

### 3.7 virtual threads + JDBC 대 WebFlux + R2DBC (Brzeziński 외 2026) [논문]
Java 21, Spring Boot 3.5.3, PostgreSQL 15를 같은 VM에. `GET /api/users`가 매번 1,000행. 동시 요청 1,000, 30초씩 10회 평균, 튜닝 없음. **플랫폼 스레드 기준선 없음.**

| 구성 | 방식 | 응답 시간(ms) | 처리율(req/s) | 힙(MiB) |
|---|---|---|---|---|
| 4 vCPU / 4 GB | VT | 18,220 | 54.92 | 903 |
| 4 vCPU / 4 GB | WebFlux | 40,139 | 23.69 | 426 |
| 32 vCPU / 32 GB | VT | 1,540 | 649.56 | 5,887 |
| 32 vCPU / 32 GB | WebFlux | 9,067 | 110.30 | 1,596 |

- "The findings indicate that no single concurrency paradigm is universally optimal." (§7, p.159) — Brzeziński·Charlak·Kozieł 2026, §7, p.159
- CPU 사용률은 32 vCPU에서 VT가 더 높다(58.61% 대 37.97%). 힙 크기를 조정하지 않아 치우지 않은 쓰레기가 섞였을 수 있다(해석).

### 3.8 작은 이야기들 [커뮤니티]
- **2월 30일 과금 로그** (Dunedan, HN 2019-06-21): 스레드 안전하지 않은 날짜 포매터. 작성자는 `SimpleDateFormat`이었을 것이라 하면서 확실하지 않다고 했다.
- "Those log records contained future dates as well as invalid dates like 2019-02-30." — HN 20245036
- **DB에 저장된 0** (#1814): 스코프를 취소했는데 `runCatching { delay(1000); 4 }.getOrElse { 0 }` 다음 줄이 실행돼 0을 저장.
- **`synchronized`와 `@Transactional`** (SO 41767861): 락이 커밋보다 먼저 풀린다. 인스턴스가 둘이면 `synchronized`는 소용없다.
- "The transaction code that Spring adds is not part of the synchronized method, so the T2 thread can actually start its method before the "commit" code is finished running, right after the first method call is done." — JavaDevSweden, 2017-01
- **virtual threads인 줄 알았는데** (SO 78061049, 2024-02): virtual thread 안의 parallel stream은 common pool 플랫폼 스레드에서 돈다.
- "In short, you are not measuring the performance of virtual threads at all." — Holger, SO 78061885
- **c3p0와 TPC-C** (HN 39008026, 2024-01-16) **[구버전 주의]**.
- "things that were safe back when you had an unlimited number of real threads available (or at least, a larger number than your database connection pool) are no longer safe." — lmm, HN 39009955
- **Apache Camel PR #23178** (2026-05-14 병합): `Thread.sleep()`을 Awaitility로. 클래스마다 100회 반복 검증, 테스트가 아닌 진짜 버그 CAMEL-23513도 발견.
- "Fix ~30 flaky tests across `camel-core` and `camel-management` by replacing `Thread.sleep()` with Awaitility, increasing tight timeouts, fixing race conditions, and fixing bugs." — Camel PR #23178

### 3.9 챕터 오프닝 후보 (커뮤니티 리서처 순위)
1. CPU 0.13%, 응답만 없는 서비스 (Spring Boot #51463). **"DB 정상, TCP는 연결되는데"라는 세부는 community.md의 후보 목록에만 있고 본문 근거가 없다. 이슈 원문 확인 필요.**
2. 과금 로그의 2월 30일 (HN 20245036)
3. 취소한 요청이 DB에 0을 썼다 (#1814)
4. "Nothing seems quite right." (XcrigX, HikariCP PR #2055)
5. virtual thread가 한 개뿐이었다 (SO 78061049)

---

## 4. 논쟁점·상충 관점

### 4.1 DB 앞에 세마포어를 둘 것인가
- 관점 A(공식): 커넥션 풀이 이미 세마포어다. DB 풀 위에 또 얹을 필요가 없다.
- "Database connection pools themselves serve as a semaphore. A connection pool limited to ten connections would block the eleventh thread attempting to acquire a connection. There is no need to add an additional semaphore on top of the connection pool." — Oracle guide (JDK 27), 웹
- 관점 B(현장): 풀 크기 제한이 사라졌으니 세마포어나 큐로 막아라.
- "Old java you might have limited concurrency using thread pool size. With virtual threads something like a blocking queue or semaphore is likely a better choice." — cogman10, HN 2023-08-14, 커뮤니티
- B의 비용:
- "If your data access operations are spread out in many places it's pretty ugly to go wrap each in a try/finally block, deal with InterruptedExceptions acquiring the semaphore, etc." — XcrigX, 2023-10-20, 커뮤니티
- 정리(합성자 해석): 풀이 없는 자원(외부 API, 메모리)은 `Semaphore`로 제한한다. DB는 풀이 제한하지만 대기 요청은 `connectionTimeout`까지 쌓이므로 입구 제한은 별개의 결정이다.

### 4.2 virtual threads가 coroutines를 대체하는가
- 대체/새 프로젝트면 VT:
- "But I imagine for a new project you might want to opt to build on virtual threads instead of coroutines." — Matthias247, HN 2022-10-26, 커뮤니티
- "Loom breaks that wall completely." — ceronman, HN 2020-12-04 (함수 색깔 근거), 커뮤니티
- 대체하지 않는다:
- "It is alright, Java virtual threads won't replace Kotlin coroutines." — Kiryl Tkach, SO 77054564, 커뮤니티
- "There's actually very little point in using virtual threads in Kotlin. [...] The main benefit is dealing with legacy blocking Java libraries." — jillesvangurp, HN 2024-07-17, 커뮤니티
- 공식에 가장 가까운 자료는 2.5의 KEEP note. 최신 버전에서 둘을 비교한 심사 논문은 찾지 못했다.

### 4.3 virtual threads는 선점되는가 — 해결됨
HN에서는 의견이 갈렸지만(gavinray 2022 "pre-emptible" 대 unscaled 2025 "cannot be preempted by the scheduler") JEP 444가 JDK 스케줄러의 시분할을 부정한다(1.5 인용). CPU를 오래 쓰는 virtual thread는 carrier를 놓지 않는다.

### 4.4 리액티브는 끝났는가 [커뮤니티]
- "Never liked webflux, so complicated and hard to debug. Simple things become a project! Virtual threads to the rescue!" — Patrol8394, HN 2023-04-12 (끝났다)
- "Reactive programming (e.g., Webflux) would become a niche (unless your use case truly requires streaming with a high number of TPS)." — ajdoingnothing, HN 2023-08-09 (틈새로 남는다)
- "The benefit of that style is you do not need any locking (within the same eventloop). How does virtual threads make that of no use?" — munksbeer, HN 2025-03-20 (이벤트 루프의 이점)
- 데이터는 3.7. 저자 결론도 보편적 승자 없음.

### 4.5 virtual threads는 실제로 이득인가 [커뮤니티]
- "This isn't much different than sizing a traditional thread pool, and so I'm not sure what benefit virtual threads will really have in practice. You're swapping one config for another." — hashmash, HN 2024-07-17 (회의론)
- "The real win isn't spawning a massive number of threads, but automatically yielding on network I/O, like e.g. goroutines do." — kdps, HN 2025-09-13 (옹호)
- 이름 있는 회사의 실서비스 처리율 향상 수치는 **검증된 것이 없다**.

### 4.6 `CancellationException` 설계 [커뮤니티, #1814]
- "A newbie shouldn't catch all exceptions, that's the bad pattern to avoid, and easy to spot." — joffrey-bion, 2024-02-14 (다 잡는 쪽 잘못)
- "Or - at least for me - it feels unsafe, I have to think about each `try-catch` how to correctly handle `CancellationException`." — NorbertSandor, 2024-02-14 (API가 위험)
- "`runCatching` is expected to run catching. It would be very strange if some exceptions would not be caught by it." — erikhuizinga, 2021-01-19 (이름값은 해야)

### 4.7 Structured concurrency: 긴 preview와 유연성 [커뮤니티]
- "Structured Concurrency: Coming to Java sometime in the future, but it's been in preview for very long now." — unscaled, HN 2026-09-16
- "Our work uses modern Java (26 w/ preview features - mainly for StructuredConcurrency), and it's fantastic." — mands, HN 2026-06-19
- "SCS works great when tasks are independent, and known upfront; that is, when tasks aren't dynamically generated based on computations that are part of the scope." — Adam Warski, loom-dev 2025-09-26
- "I read many of these comments and I shudder to think of how complex their codebases must be" — Robert Engels, loom-dev 2025-09-29
- "It is however important to note that StructuredTaskScope is not the end state of Structured Concurrency." — Viktor Klang(설계자), loom-dev 2025-09-26

### 4.8 pinning은 문서화된 한계였나, 깨진 약속이었나 [커뮤니티, **구버전 주의**]
- "It's an explicitly documented shortcoming of the existing implementation that will be fixed soon." — samus, HN 2024-01-16
- "When a change to the runtime silently reduces the number of synchronized sections a program can enter concurrently, it's not at all surprising that this breaks working code." — lmm, HN 2024-01-16
- "But most people are not reading JEP pages; most people are getting their information from release notes and news articles" — cesarb, HN 2024-02-25

---

## 5. 실무 적용 팁 (현장 노하우)

### 5.1 virtual threads
- 작업당 하나, 풀링 금지, 동기식 thread-per-request 코드. 비동기 파이프라인 밑에 깔면 얻는 것이 적다.
- 커넥션 하나를 쥔 채 둘째를 요청하지 말 것. 풀 교착 최소 크기 `Tn x (Cm - 1) + 1`에서 virtual threads면 `Tn`이 무한하다. [웹, HikariCP wiki]
- 비싼 객체를 ThreadLocal에 캐시하지 말 것(3.6).
- CPU 1개짜리 Kubernetes pod이면 carrier도 1개(Mark Rotteveel, SO 78061756, 의역). [커뮤니티]
- 어디서 도는지 스레드 이름을 찍어 보는 실습: parallel stream, `supplyAsync` 기본 executor, virtual threads.

### 5.2 커넥션 풀 [웹, HikariCP]
- 기본값: `maximumPoolSize` 10, `connectionTimeout` 30000 ms, `minimumIdle` = `maximumPoolSize`, `maxLifetime` 1800000 ms, `leakDetectionThreshold` 0(끔).
- "connections = ((core_count * 2) + effective_spindle_count)" — HikariCP wiki / README
- "If you have 10,000 front-end users, having a connection pool of 10,000 would be shear insanity." — HikariCP wiki / README
- "calls to getConnection() will block for up to connectionTimeout milliseconds before timing out." — HikariCP wiki / README
- 공식은 PostgreSQL 프로젝트에서 왔고 SSD 보급 전 것이다(wiki 스스로 밝힘). 부하 테스트의 출발점으로만.
- wiki 수치: 풀을 2048 → 96 커넥션으로만 줄여 응답 시간 ~100 ms → ~2 ms(Oracle Real-World Performance 영상).
- 반면교사: 4코어 1 pod에 `maximum-pool-size=3000`, 톰캣 스레드 3000(HikariCP #2151). [커뮤니티]

### 5.3 coroutines
- suspend 함수 안의 블로킹 호출은 `withContext(Dispatchers.IO)`나 `runInterruptible(Dispatchers.IO)`로 옮긴다. `suspend`를 붙인다고 논블로킹이 되지 않는다. 타임아웃을 걸려면 `runInterruptible`이 필요하다(1.8 [LOCAL]).
- "This way, you lose all benefits of coroutines and downgrade to one job per thread again." — Evgeny Bovykin, SO 58684320 (블로킹을 옮긴 뒤의 한계), 커뮤니티
- **취소와 catch — 두 조언을 함께 실을 것:**
  - 공식 가이드: 잡아야 한다면 rethrow(1.8 인용).
  - 라이브러리 관리자: 일반 호출은 `if (e is CancellationException) ensureActive()`, Flow의 `emit`은 `if (e is CancellationException) throw e`. 초보자의 기본은 `runCatching`으로 suspend 호출을 감싸지 않는 것(합성자 해석).
- "Bad news: there's no version of `runCatching` that correctly supports what the coroutines library currently has." — dkhalanskyjb, #1814, 2024-02-14, 커뮤니티(관리자)
- "Throwing a CancellationException does not cancel a coroutine. Catching the CancellationException does not "un-cancel" the coroutine." — Sam, SO 76261124, 커뮤니티
- 진짜 앱 수명과 같은 작업에는 `GlobalScope` 같은 스코프도 괜찮다는 반대 의견도 있다(SO 56639479). [커뮤니티]
- 바깥 `launch`를 취소해도 안쪽 `runBlocking`에는 전달되지 않는다.
- "it creates its coroutines starting from a "root" - they are detached from other coroutines." — broot, SO 68542827, 커뮤니티
- MDC·ThreadLocal: `withContext(MDCContext()) { }`, `ThreadLocal<T>.asContextElement(...)`.
- "Note that you cannot update MDC context from inside the coroutine simply using MDC.put." — MDCContext KDoc (1.11.0), 웹
- "These updates are going to be lost on the next suspension and reinstalled to the MDC context that was captured or explicitly specified in contextMap when this object was created on the next resumption." — MDCContext KDoc (1.11.0), 웹
- "Avoids tacit bugs where the MDC is incorrect but you don't know it" — jlevy, SO 19329668 (재사용된 스레드에 남은 남의 값이 빈 값보다 위험), 커뮤니티
- `StructuredTaskScope`에서 MDC를 넘기는 확립된 답은 찾지 못했다(SO 77716273).

### 5.4 structured concurrency (Java)
- joiner는 스코프마다 새로 만든다. 하위 작업은 interrupt에 빨리 반응해야 취소가 된다.
- `Configuration`은 불변이다. `withTimeout()`의 반환값을 버리면 타임아웃이 걸리지 않는다.
- "But you throw away that new Configuration object and return the unconfigured Configuration object." — Thomas Kläger, SO 79748771 (Java 25), 커뮤니티

### 5.5 Spring (Boot 4.2.1, Framework 7.1.1) [웹]
- `spring.threads.virtual.enabled=true`(기본 false, Java 21+): Tomcat은 `VirtualThreadExecutor`, 작업 실행기는 `SimpleAsyncTaskExecutor`, 스케줄러는 `SimpleAsyncTaskScheduler`. Kafka·RabbitMQ/AMQP·Redis 자동 설정도 반응(소스에서 확인). Boot 4.2는 Java 17+ 필요, Java 27까지 지원.
- "For the best experience, Java 24 or later is strongly recommended." — Spring Boot 4.2 reference
- "If virtual threads are enabled, properties which configure thread pools don't have an effect anymore." — Spring Boot 4.2 reference
- "One side effect of virtual threads is that they are daemon threads." — Spring Boot 4.2 reference
- "To keep the JVM running in all cases, it is recommended to set the property spring.main.keep-alive to true." — Spring Boot 4.2 reference
- "When virtual threads are enabled (using Java 21+ and spring.threads.virtual.enabled set to true) this will be a SimpleAsyncTaskExecutor that uses virtual threads." — Spring Boot 4.2 reference
- `SimpleAsyncTaskExecutor`는 기본 무제한. `spring.task.execution.simple.concurrency-limit`(-1 = 제한 없음)로 묶는다. Tomcat 요청은 묶지 않는다(추론).
- `@ConcurrencyLimit(10)` + `@EnableResilientMethods`(Framework 7.0부터).
- "Such limiting is particularly useful with Virtual Threads where there is generally no thread pool limit in place." — Spring Framework 7.1 reference
- `suspend` 컨트롤러: `kotlinx-coroutines-core`와 `-reactor` 필요. `Dispatchers.Unconfined`에서 시작하므로(소스 v7.1.1) JDBC 호출은 `withContext(...)`로 감싼다.
- 코루틴 트랜잭션은 reactive 트랜잭션 관리자용(`TransactionalOperator.executeAndAwait`, `Flow.transactional`). JDBC/JPA의 `PlatformTransactionManager`면 일반 경로가 돈다. "첫 suspension에서 커밋될 수 있다"는 확인 필요(0.2의 14).
- "Transactions on Coroutines are supported via the programmatic variant of the Reactive transaction management." — Spring Framework reference, Kotlin coroutines
- "Without that, the current "traceId" will not be automatically prepended to logged statements from coroutines." — Spring Framework reference, Kotlin coroutines
- "JPA isn't supported with Coroutine Transactions as JPA is fully synchronous." — mp911de, SO 68590809, 2021, 커뮤니티
- "So Coroutines transactions should be used with WebFlux and R2DBC, not WebMVC and JDBC." — 관리자 sdeleuze, Spring Framework #26705, 2021, 커뮤니티
- 위 두 2021년 답변은 현행 문서와 방향이 같지만 표현은 그 시점 것이다.
- trace id에는 `PropagationContextElement` 또는 `Hooks.enableAutomaticContextPropagation()`.

### 5.6 테스트
- **Lincheck 4.0** (2026-11-27) [웹]: 인터리빙을 탐색해 실패 추적을 출력. 4.0부터 relaxed JMM 모드로 빠진 `@Volatile`과 unsafe publication도 찾는다. `Lincheck.runConcurrentTest`, `LincheckSettings`.
- "Lincheck's model checker can now explore relaxed shared-memory behaviors allowed by the Java Memory Model." — Lincheck 4.0 release
- 배경 논문(Koval 외, CAV 2023): 당시 모델 검사는 순차적 일관성을 가정해 빠진 `volatile`을 놓칠 수 있었다. **4.0이 바꾼 부분이니 논문의 한계를 현재형으로 쓰지 말 것.** 새 버그를 9개 자료구조 표로 정리했고 `ConcurrentLinkedDeque`, `AbstractQueuedSynchronizer`, Kotlin `Mutex`가 들어 있다(`LogicalOrderingAVL` 교착은 타인이 먼저 발견, 현재 JDK에서 수정됐는지 미확인).
- "instead of describing how to perform the test, users specify what to test by declaring all the operations to examine; the framework automatically handles the rest." (초록, p.156) — Koval 외 2023, p.156, 논문
- **jcstress 0.16**: 확률적. 가장 쉬운 설정은 Maven archetype.
- "Most of the tests are probabilistic, and require substantial time to catch all the cases." — jcstress README
- **kotlinx-coroutines-test**: `runTest`는 가상 시간으로 `delay`를 건너뛰고 실제 시간 60초가 기본 한도. 실제 `Dispatchers.IO`의 코드는 가상 시간을 쓰지 않으니 디스패처를 주입한다. API: `runTest(timeout = 30.seconds) { }`, `StandardTestDispatcher(testScheduler)`, `UnconfinedTestDispatcher(testScheduler)`, `testScheduler.advanceUntilIdle()`, `advanceTimeBy(2.seconds)`, `runCurrent()`, `backgroundScope`.
- `sleep` 대신 latch·barrier·Awaitility. JUnit 병렬 실행(`junit.jupiter.execution.parallel.enabled=true`)은 동시성 테스트가 아니다.
- "This will only make your tests flaky (sometimes pass, sometimes fail)." — SO 47669002, 커뮤니티

### 5.7 진단
- `jcmd <pid> Thread.print`(= `jstack`): 플랫폼 스레드와 **mount된** virtual thread만. 멈춘 VT 앱이 한가해 보이는 이유(3.1).
- `Thread.dump_to_file -format=json`: 전부, stop-the-world 아님, 일관된 스냅샷 아님, 교착 탐지 없음. JDK 27 가이드 기준 `java.util.concurrent` 락 정보 포함.
- "It also includes lock information, but it doesn't perform deadlock detection." — Oracle guide (JDK 27), 웹
- `Thread.vthread_scheduler`, `Thread.vthread_pollers`: JDK 25·27에 있음 [LOCAL]. `jdk.management.VirtualThreadSchedulerMXBean`은 실행 중 병렬도 변경.
- JFR: `jdk.VirtualThreadPinned`(켜짐, 20 ms 임계값), `jdk.VirtualThreadSubmitFailed`(켜짐), `jdk.VirtualThreadStart`/`End`(기본 꺼짐).
- async-profiler 4.6 wall 모드:
- "option tells async-profiler to sample all threads equally every given period of time regardless of thread status: Running, Sleeping or Blocked." — async-profiler ProfilingModes, 웹
- 코루틴: `-Dkotlinx.coroutines.debug`, `DebugProbes.install()`·`dumpCoroutines()`. JDK 21+에서는 `-javaagent`로 로드. suspend된 코루틴은 일반 스레드 덤프에 없다.
- "With creation stack-traces disabled, the typical overhead of enabled debug probes is a single-digit percentage of the total application throughput." — kotlinx-coroutines-debug README (1.11.0), 웹
- "To avoid this overhead, set DebugProbes.enableCreationStackTraces to false." — kotlinx-coroutines-debug README (1.11.0), 웹
- 관측 도구: OS 스레드 ID로 요청을 추적하면 virtual threads에서 조용히 틀린다(Ding, arXiv:2611.14999v1, 2026-11-11, 심사 전).

---

## 6. 예제용 기준표 (web.md에서 그대로 옮김)

Versions read from Maven Central metadata, GitHub releases and openjdk.org on **2026-12-24**.

| 도구 | 최신 안정 버전 (확인일 2026-12-24) | 핵심 설정·명령·시그니처 | 출처 |
|---|---|---|---|
| JDK (LTS) | 25 (local 25.0.5.1) | Final: virtual threads, scoped values. Preview: STS (JEP 505) | openjdk.org |
| JDK (latest) | 27, GA 2026-09-15 (local 27.0.1.1) | STS preview 7; `--enable-preview --release 27` | openjdk.org/projects/jdk/27 |
| JDK (next) | 28, planned GA 2027-03-09 | STS final (JEP 543) | openjdk.org/projects/jdk/28 |
| Kotlin / Gradle plugin | **2.5.0** (2026-12-02); 2.5.20-Beta1 exists | `kotlin("jvm") version "2.5.0"` | github.com/JetBrains/kotlin/releases |
| Gradle | 9.9.4 (2026-12-10) | `java { toolchain { languageVersion = JavaLanguageVersion.of(25) } }` (의역, not re-read today) | github.com/gradle/gradle/releases |
| kotlinx-coroutines | **1.11.0** (2026-05-08); 1.12.0-rc01 is pre-release | `org.jetbrains.kotlinx:kotlinx-coroutines-core:1.11.0`, also `-test`, `-slf4j`, `-reactor`, `-debug` | Maven Central |
| Spring Boot | **4.2.1** (2026-12-18); also 4.1.4, 4.0.11 | `spring.threads.virtual.enabled=true` (default false), `spring.main.keep-alive=true` (default false) | GitHub releases, properties appendix |
| Spring Framework | 7.1.1 | `@ConcurrencyLimit(10)` + `@EnableResilientMethods`; `PropagationContextElement()` | docs.spring.io |
| Boot 4.2 managed versions | Kotlin **2.4.21**, coroutines 1.11.0, JUnit 6.1.3, HikariCP 7.1.0, Micrometer 1.18.0, context-propagation 1.2.1, Awaitility 4.3.0 | To use Kotlin 2.5.0, override `kotlin.version` | Boot dependency-versions page (4.2.0), v4.2.1 `gradle.properties` |
| HikariCP | **7.1.0** (2026-06-14) | `spring.datasource.hikari.maximum-pool-size` (10), `connection-timeout` (30000), `leak-detection-threshold` (0) | Maven Central, README |
| JUnit | **6.1.3** (2026-08-07); 6.2.0-M1 pre-release; 5.x line at 5.14.5 | `org.junit:junit-bom:6.1.3` | GitHub releases |
| Lincheck | **4.0** (2026-11-27) | `testImplementation("org.jetbrains.lincheck:lincheck:4.0")` | GitHub releases, Maven Central |
| jcstress | **0.16** (2023-02-27) | `mvn archetype:generate -DinteractiveMode=false -DarchetypeGroupId=org.openjdk.jcstress -DarchetypeArtifactId=jcstress-java-test-archetype -DgroupId=org.sample -DartifactId=test -Dversion=1.0`; then `java -jar target/jcstress.jar` | README |
| Awaitility | 4.4.1 (Boot manages 4.3.0) | `org.awaitility:awaitility` | Maven Central |
| Turbine (Flow tests) | 1.2.1 (2025-06-11) | `app.cash.turbine:turbine` | Maven Central |
| JMH | 1.37 (2023-08-03) | `org.openjdk.jmh:jmh-core` | Maven Central |
| async-profiler | 4.6 (2026-10-19) | `asprof -e wall -t -i 50ms -f result.html <PID>` | GitHub |

### System properties and flags
| Key | Default | Note |
|---|---|---|
| `jdk.virtualThreadScheduler.parallelism` | available processors | set at startup; the MXBean can change it at run time |
| `jdk.virtualThreadScheduler.maxPoolSize` | 256 | source: `max(parallelism, 256)` |
| `jdk.tracePinnedThreads` | removed in JDK 24 | no effect on 25/27 |
| `java.util.concurrent.ForkJoinPool.common.parallelism` | see Javadoc | Javadoc discourages use; prefer `setParallelism` |
| `kotlinx.coroutines.io.parallelism` | max(64, cores) | `Dispatchers.IO` only; its views are elastic |
| `kotlinx.coroutines.debug` | off | adds coroutine id to thread names |

### API signatures (Kotlin, tag 1.11.0)
```kotlin
suspend fun <R> coroutineScope(block: suspend CoroutineScope.() -> R): R
suspend fun <T> withTimeout(timeout: Duration, block: suspend CoroutineScope.() -> T): T
suspend fun <T> withTimeoutOrNull(timeout: Duration, block: suspend CoroutineScope.() -> T): T?
suspend fun <T> runInterruptible(context: CoroutineContext = EmptyCoroutineContext, block: () -> T): T
fun <T> runBlocking(context: CoroutineContext = EmptyCoroutineContext, block: suspend CoroutineScope.() -> T): T
open fun limitedParallelism(parallelism: Int, name: String? = null): CoroutineDispatcher
fun ExecutorService.asCoroutineDispatcher(): ExecutorCoroutineDispatcher
fun <T> ThreadLocal<T>.asContextElement(value: T = get()): ThreadContextElement<T>
suspend inline fun <T> Mutex.withLock(owner: Any? = null, action: () -> T): T
suspend inline fun <T> Semaphore.withPermit(action: () -> T): T
```

### Diagnosis commands
```
jcmd <pid> Thread.print
jcmd <pid> Thread.dump_to_file -format=json <file>      # -overwrite to replace
jcmd <pid> Thread.vthread_scheduler
jcmd <pid> Thread.vthread_pollers
java -XX:StartFlightRecording:dumponexit=true,filename=recording.jfr Application
jfr print --events jdk.VirtualThreadPinned recording.jfr
```

### 핵심 시그니처 [javap에서 추출, 패키지 접두사만 제거]

JDK 27.0.1.1 (주 예제 기준)
```
public interface StructuredTaskScope<T, R, R_X extends Throwable> extends AutoCloseable {
  public static <T, R, R_X extends Throwable> StructuredTaskScope<T, R, R_X> open(Joiner<? super T, ? extends R, R_X>, UnaryOperator<Configuration>);
  public static <T, R, R_X extends Throwable> StructuredTaskScope<T, R, R_X> open(Joiner<? super T, ? extends R, R_X>);
  public static <T> StructuredTaskScope<T, Void, ExecutionException> open(UnaryOperator<Configuration>);
  public static <T> StructuredTaskScope<T, Void, ExecutionException> open();
  public abstract <U extends T> Subtask<U> fork(Callable<? extends U>);
  public abstract <U extends T> Subtask<U> fork(Runnable);
  public abstract R join() throws R_X, InterruptedException;
  public abstract boolean isCancelled();
  public abstract void close();
}

public interface Joiner<T, R, R_X extends Throwable> {
  public default boolean onFork(Subtask<T>);
  public default boolean onComplete(Subtask<T>);
  public abstract R result() throws R_X;
  public abstract R timeout() throws R_X;
  public static <T, R_X extends Throwable> Joiner<T, List<T>, R_X> allSuccessfulOrThrow(Function<Throwable, R_X>);
  public static <T> Joiner<T, List<T>, ExecutionException> allSuccessfulOrThrow();
  public static <T, R_X extends Throwable> Joiner<T, T, R_X> anySuccessfulOrThrow(Function<Throwable, R_X>);
  public static <T> Joiner<T, T, ExecutionException> anySuccessfulOrThrow();
  public static <T, R_X extends Throwable> Joiner<T, Void, R_X> awaitAllSuccessfulOrThrow(Function<Throwable, R_X>);
  public static <T> Joiner<T, Void, ExecutionException> awaitAllSuccessfulOrThrow();
  public static <T> Joiner<T, List<Subtask<T>>, RuntimeException> allUntil(Predicate<? super Subtask<T>>);
}
```
JDK 25.0.5.1 (LTS 상자 기준)
```
public interface StructuredTaskScope<T, R> extends AutoCloseable {
  public static <T, R> StructuredTaskScope<T, R> open(Joiner<? super T, ? extends R>, Function<Configuration, Configuration>);
  public static <T, R> StructuredTaskScope<T, R> open(Joiner<? super T, ? extends R>);
  public static <T> StructuredTaskScope<T, Void> open();
  public abstract <U extends T> Subtask<U> fork(Callable<? extends U>);
  public abstract <U extends T> Subtask<U> fork(Runnable);
  public abstract R join() throws InterruptedException;
  public abstract boolean isCancelled();
  public abstract void close();
}

public interface Joiner<T, R> {
  public default boolean onFork(Subtask<? extends T>);
  public default boolean onComplete(Subtask<? extends T>);
  public abstract R result() throws Throwable;
  public static <T> Joiner<T, Stream<Subtask<T>>> allSuccessfulOrThrow();
  public static <T> Joiner<T, T> anySuccessfulResultOrThrow();
  public static <T> Joiner<T, Void> awaitAllSuccessfulOrThrow();
  public static <T> Joiner<T, Void> awaitAll();
  public static <T> Joiner<T, Stream<Subtask<T>>> allUntil(Predicate<Subtask<? extends T>>);
}
```
공통 `Configuration` (25와 27 동일)
```
public interface Configuration {
  public abstract Configuration withThreadFactory(ThreadFactory);
  public abstract Configuration withName(String);
  public abstract Configuration withTimeout(Duration);
}
```
`ScopedValue` 공개 API (25와 27 동일)
```
  public static <T> Carrier where(ScopedValue<T>, T);
  public static <T> ScopedValue<T> newInstance();
  public T get();
  public boolean isBound();
  public T orElse(T);
  public <X extends Throwable> T orElseThrow(Supplier<? extends X>) throws X;
  public <T> Carrier where(ScopedValue<T>, T);
  public <T> T get(ScopedValue<T>);
  public <R, X extends Throwable> R call(CallableOp<? extends R, X>) throws X;
  public void run(Runnable);
```
`Thread.Builder`·`ExecutorService`·`Executors`의 전체 목록은 `research/primary/toolchain-javap.md`.

버전 조합 메모: Boot 4.2가 관리하는 Kotlin은 2.4.21이라 2.5.0을 쓰려면 `kotlin.version`을 덮어쓴다. 1.11.0 + Kotlin 2.5.0 + JDK 27 조합은 [LOCAL]로 컴파일·실행 확인. Spring 애플리케이션은 실행해 보지 않았다.

---

## 7. 참고문헌

**웹**
- Ron Pressler, Alan Bateman. JEP 444: Virtual Threads. https://openjdk.org/jeps/444 (updated 2025-10-30)
- Patricio Chilano Mateo, Alan Bateman. JEP 491: Synchronize Virtual Threads without Pinning. https://openjdk.org/jeps/491 (updated 2025-11-27)
- Alan Bateman, Viktor Klang, Ron Pressler. JEP 543: Structured Concurrency. https://openjdk.org/jeps/543 (updated 2026-10-17)
- Bateman, Klang, Pressler. JEP 533: Structured Concurrency (Seventh Preview). https://openjdk.org/jeps/533 (updated 2026-08-19)
- JEP 525 (Sixth Preview). https://openjdk.org/jeps/525 ; JEP 505 (Fifth Preview). https://openjdk.org/jeps/505
- JEP 506: Scoped Values. https://openjdk.org/jeps/506 ; JEP 500: Prepare to Make Final Mean Final. https://openjdk.org/jeps/500
- JDK 28 project page. https://openjdk.org/projects/jdk/28/ (updated 2026-12-03)
- Oracle. Java SE 27 Core Libraries: Virtual Threads. https://docs.oracle.com/en/java/javase/27/core/virtual-threads.html
- Oracle. JLS SE 25, Chapter 17. https://docs.oracle.com/javase/specs/jls/se25/html/jls-17.html
- Oracle. JDK 25 API: java.util.concurrent. https://docs.oracle.com/en/java/javase/25/docs/api/java.base/java/util/concurrent/package-summary.html (`ReentrantLock`, `LongAdder`, `ConcurrentHashMap`, `CompletableFuture`, `ExecutorService`, `ThreadPoolExecutor`는 같은 경로 아래) ; java.lang.Thread. https://docs.oracle.com/en/java/javase/25/docs/api/java.base/java/lang/Thread.html
- Oracle. JDK 25 release notes. https://www.oracle.com/java/technologies/javase/25-relnote-issues.html (JDK-8319447)
- OpenJDK. VirtualThread.java (jdk-27-ga). https://github.com/openjdk/jdk/blob/jdk-27-ga/src/java.base/share/classes/java/lang/VirtualThread.java
- Brian Goetz. Java theory and practice: Thread pools and work queues. IBM developerWorks, 2002-07-01. http://www.ibm.com/developerworks/java/library/j-jtp0730/index.html (web.archive.org)
- Nathaniel J. Smith. Notes on structured concurrency, or: Go statement considered harmful. 2018-04-25. https://vorpus.org/blog/notes-on-structured-concurrency-or-go-statement-considered-harmful/
- Martin Sústrik. Structured Concurrency. 250bpm. https://www.250bpm.com/p/structured-concurrency
- Kotlin. kotlinx.coroutines 1.11.0 source, KDoc, docs. https://github.com/Kotlin/kotlinx.coroutines/tree/1.11.0 ; releases. https://github.com/Kotlin/kotlinx.coroutines/releases
- Kotlin docs. Cancellation and timeouts https://kotlinlang.org/docs/cancellation-and-timeouts.html ; Exception handling https://kotlinlang.org/docs/exception-handling.html ; Shared mutable state https://kotlinlang.org/docs/shared-mutable-state-and-concurrency.html ; Flow https://kotlinlang.org/docs/flow.html ; Channels https://kotlinlang.org/docs/channels.html ; Debugging https://kotlinlang.org/docs/coroutines-debugging.html (2026-09-07)
- Kotlin/KEEP note 0011: kotlinx.coroutines on top of Project Loom Virtual Threads. https://github.com/Kotlin/KEEP/blob/main/notes/0011-virtual-threads-coroutines.md (2026-10-20/21)
- Spring Boot 4.2.1 reference. https://github.com/spring-projects/spring-boot/blob/v4.2.1/documentation/spring-boot-docs/src/docs/antora/modules/reference/pages/features/spring-application.adoc ; https://docs.spring.io/spring-boot/reference/features/task-execution-and-scheduling.html
- Spring Framework 7.1. Resilience https://docs.spring.io/spring-framework/reference/core/resilience.html ; Kotlin coroutines https://docs.spring.io/spring-framework/reference/languages/kotlin/coroutines.html
- HikariCP. https://github.com/brettwooldridge/HikariCP ; About Pool Sizing https://github.com/brettwooldridge/HikariCP/wiki/About-Pool-Sizing (2021-12-07) ; #2398 https://github.com/brettwooldridge/HikariCP/issues/2398 ; PR #2402 https://github.com/brettwooldridge/HikariCP/pull/2402
- Vadim Filanovsky, Mike Huang, Danny Thomas, Martin Chalupa. Java 21 Virtual Threads - Dude, Where's My Lock? Netflix TechBlog, 2024-07-29. https://netflixtechblog.com/java-21-virtual-threads-dude-wheres-my-lock-3052540e231d
- Gary DeVal, Vijay Sundaresan, Rich Hagarty, Laura Cowen. Java Virtual Threads: a Case Study. InfoQ, 2024-07-11. https://www.infoq.com/articles/java-virtual-threads-a-case-study/
- Cashfree Payments. 7 Key Lessons from Using Java 21 Virtual Threads in Production. 2025-07-01. https://www.cashfree.com/blog/java-21-virtual-threads-lessons-production/
- Sandeep Bharadwaj. Virtual Threads after JDK 24: What Changed for Production Java. InfoQ, 2026-07-31. https://www.infoq.com/articles/virtual-threads-after-jdk24
- Lincheck 4.0. https://github.com/JetBrains/lincheck/releases/tag/lincheck-4.0 ; guide https://kotlinlang.org/docs/lincheck-guide.html (2026-08-15)
- jcstress. https://github.com/openjdk/jcstress ; async-profiler. https://github.com/async-profiler/async-profiler ; JUnit 6.1.3 parallel execution. https://docs.junit.org/6.1.3/writing-tests/parallel-execution.html

**논문**
- John D. C. Little. Little's Law as Viewed on Its 50th Anniversary. Operations Research 59(3), 536–549, 2011. DOI 10.1287/opre.1110.0940
- Gene M. Amdahl. Validity of the Single Processor Approach to Achieving Large Scale Computing Capabilities. AFIPS '67, 483–485. DOI 10.1145/1465482.1465560 (읽은 판본: 재수록 DOI 10.1109/N-SSC.2007.4785615)
- Neil J. Gunther. A General Theory of Computational Scalability Based on Rational Functions. arXiv:0808.1431v2, 2008-08-25
- Jeremy Manson, William Pugh, Sarita V. Adve. The Java Memory Model. POPL '05, 378–391. DOI 10.1145/1040305.1040336
- Shan Lu, Soyeon Park, Eunsoo Seo, Yuanyuan Zhou. Learning from Mistakes — A Comprehensive Study on Real World Concurrency Bug Characteristics. ASPLOS '08, 329–339. DOI 10.1145/1346281.1346323
- C. A. R. Hoare. Communicating Sequential Processes. CACM 21(8), 666–677, 1978. DOI 10.1145/359576.359585
- Edsger W. Dijkstra. Go To Statement Considered Harmful. CACM 11(3), 147–148, 1968. DOI 10.1145/362929.362947 (EWD215)
- Rob von Behren, Jeremy Condit, Eric Brewer. Why Events Are a Bad Idea (for High-Concurrency Servers). HotOS IX, 19–24, 2003. https://www.usenix.org/legacy/events/hotos03/tech/full_papers/vonbehren/vonbehren.pdf
- Doug Lea. A Java Fork/Join Framework. Java Grande 2000, 36–43. DOI 10.1145/337449.337465
- Robert D. Blumofe, Charles E. Leiserson. Scheduling Multithreaded Computations by Work Stealing. JACM 46(5), 720–748, 1999. DOI 10.1145/324133.324234 (초록)
- Mattias De Wael, Stefan Marr, Tom Van Cutsem. Fork/Join Parallelism in the Wild. PPPJ '14, 39–50. DOI 10.1145/2647508.2647511
- Roman Elizarov, Mikhail Belyaev, Marat Akhin, Ilmir Usmanov. Kotlin Coroutines: Design and Implementation. Onward! 2021, 68–84. DOI 10.1145/3486607.3486751 (초록)
- Bob Brockbernd, Nikita Koval, Arie van Deursen, Burcu Kulahcioglu Ozkan. Understanding Concurrency Bugs in Real-World Programs with Kotlin Coroutines. ECOOP 2024, 8:1–8:20. DOI 10.4230/LIPIcs.ECOOP.2024.8
- Nikita Koval, Alexander Fedorov, Maria Sokolova, Dmitry Tsitelov, Dan Alistarh. Lincheck: A Practical Framework for Testing Concurrent Data Structures on JVM. CAV 2023, 156–169. DOI 10.1007/978-3-031-37706-8_8
- Jakub Brzeziński, Daniel Charlak, Grzegorz Kozieł. Comparative Analysis of Reactive Programming and Java Virtual Threads. Journal of Computer Sciences Institute 39, 154–160, 2026-06-30. DOI 10.35784/jcsi.9409
- 보조(등급·주의 포함)는 원자료에서 그대로:

- **S1. Understanding Real-World Concurrency Bugs in Go** — Tengfei Tu, Xiaoyu Liu, Linhai Song, Yiying Zhang, ASPLOS '19, pp. 865–878, DOI 10.1145/3297858.3304069 (전문 일부, 피인용 135). Docker·Kubernetes·gRPC 등 6개 Go 프로젝트의 버그 171건. **blocking 버그 85건 중 약 58%가 메시지 전달**, 42%가 공유 메모리 보호 오류. 전체로는 공유 메모리 105건, 메시지 전달 66건. 채널을 쓰면 안전하다는 통념의 반증이지만 Go 사례임을 밝힐 것.
- **S2. Comparison of Java Virtual and Non-Virtual Threads in Parallel Programming** — Zlatko Sirotić, Siniša Sovilj, Matija Oršulić, Krešimir Pripužić(Crossref 표기는 "Krešmir"), MIPRO 2025, pp. 1956–1961, DOI 10.1109/MIPRO65660.2025.11131818 (초록, 피인용 0). CPU 작업(소수 세기)에서 Java 21 virtual threads가 비가상 스레드보다 **약간 느렸다**(초록에 수치 없음). "CPU 작업에는 이득이 없다"의 학술 근거.
- **S3. Assessing the Efficiency of Java Virtual Threads in Database-Driven Server Applications** — Luka Lasić, Dora Beronić, Branko Mihaljević, Aleksander Radovan, MIPRO 2024, pp. 2045–2050, DOI 10.1109/MIPRO60963.2024.10569754 (초록, 피인용 7). 기존 스레드와 비교. 논문 14가 재인용한 값: PostgreSQL CRUD 지연 14.83%(GET)~20.76%(DELETE) 감소, Oracle 4.49~12.55%. **재인용이므로 원문 확인 전에는 "논문 14에 따르면"으로만 쓸 것.**
- **S4. Comparison of Structured Concurrency Constructs in Java and Kotlin – Virtual Threads and Coroutines** — D. Beronić, L. Modrić, B. Mihaljević, A. Radovan, MIPRO 2022, pp. 1466–1471, DOI 10.23919/MIPRO55190.2022.9803765 (초록, 피인용 18). 스레드·코루틴·virtual threads 벤치마크 비교. 초록에 수치 없음. JDK 21 정식 출시 전 실험 버전 기준이라 결과가 낡았을 수 있다.
- **S5. On Analyzing Virtual Threads – a Structured Concurrency Model for Scalable Applications on the JVM** — D. Beronić, P. Pufek, B. Mihaljević, A. Radovan, MIPRO 2021, pp. 1684–1689, DOI 10.23919/MIPRO52101.2021.9596855 (초록, 피인용 24). 블로킹 작업에서 virtual thread 스케줄러와 OS 스레드 비교. S4와 같은 한계. 두 제목은 virtual threads를 "structured concurrency"라 부르지만 JDK에서는 별개 기능이다. 용어를 따라 쓰지 말 것.
- **S6. Towards Runtime-Aware Observability for Java Virtual Threads** — Wenjie Ding, arXiv:2611.14999v1, 2026-11-11 (전문 일부, **심사 전 프리프린트**). OS 스레드 ID로 요청을 추적하는 도구는 virtual threads에서 조용히 틀린다. 여러 virtual thread가 한 carrier의 ID를 나눠 쓰기 때문이다. 본문이 재인용한 "하위 span 63%가 부모 요청을 잃음, 로그 19%가 다른 요청의 trace ID를 가짐"은 특정 OpenTelemetry eBPF 도구의 GitHub 이슈(#2242·#2284)가 출처이니 일반화하지 말 것.

**커뮤니티** (전체 링크와 득표는 `research/community.md`)
- Spring Boot #51463 https://github.com/spring-projects/spring-boot/issues/51463 ; Spring Framework #26705 https://github.com/spring-projects/spring-framework/issues/26705
- HikariCP PR #2055 https://github.com/brettwooldridge/HikariCP/pull/2055 ; #2151 https://github.com/brettwooldridge/HikariCP/issues/2151
- kotlinx.coroutines #1814 https://github.com/Kotlin/kotlinx.coroutines/issues/1814 ; #3982 https://github.com/Kotlin/kotlinx.coroutines/issues/3982 ; #3983 https://github.com/Kotlin/kotlinx.coroutines/issues/3983 ; #3606 https://github.com/Kotlin/kotlinx.coroutines/issues/3606
- Apache Camel PR #23178 https://github.com/apache/camel/pull/23178 ; Quarkus #40917 https://github.com/quarkusio/quarkus/issues/40917 [구버전 주의]
- Stack Overflow 답변·질문 ID는 `https://stackoverflow.com/a/{id}` 또는 `/questions/{id}`, Hacker News는 `https://news.ycombinator.com/item?id={id}`. 이 문서에서 HN ID 없이 이름·날짜만 적은 인용의 링크는 community.md에 있다.
- loom-dev 2025-09: Warski https://mail.openjdk.org/pipermail/loom-dev/2025-September/007859.html ; Klang https://mail.openjdk.org/pipermail/loom-dev/2025-September/007865.html ; Engels https://mail.openjdk.org/pipermail/loom-dev/2025-September/007885.html

---

## 8. 리서치 한계

- 리서처 셋 모두 완료. 실패한 리서처 없음.
- **실행으로 확인할 것(집필·fact-check 전 우선순위):** ① `@Transactional suspend fun` + JDBC의 커밋 시점 ② JDK 26의 STS 예외 동작 ③ `Job.join()`/`joinAll()`의 예외 동작 ④ #51463의 세부(3.9)와 진행 상태.
- 신뢰할 전후 수치가 있는 실서비스 사례가 드물다. 이름 있는 회사의 측정은 IBM Liberty(벤치마크 앱, JDK 21)뿐이다.
- JDBC 드라이버(pgjdbc, MySQL Connector/J)의 virtual thread 동작은 조사하지 않았고 Spring 앱도 실행하지 않았다.
- JDK 24 이후 pinning과 `StructuredTaskScope`를 다룬 심사 논문은 찾지 못했다. JEP와 공식 문서가 근거다.
- 전문을 읽지 못한 논문: Elizarov 2021, Blumofe·Leiserson 1999, Little 1961, Capriccio 2003, S2~S5. 초록 밖 내용은 근거로 쓸 수 없다.
- 커뮤니티: Reddit 원문 접근 실패, Lobsters·Kotlin Slack·X·Mastodon·한국/일본 커뮤니티 미검색. SO 자료는 2011~2021년에 몰려 있다. loom-dev는 2025년 9월 글만.
- Netflix 글은 원 사이트가 403이라 web.archive.org 사본으로 읽었다. *Java Concurrency in Practice*는 직접 확인하지 않았으니 인용하지 말 것.

---

## 신선도 원장

검색 시점은 모두 2026-12-24.

| 소스 | 발행·갱신일 | 버전 시점 | 신선도 |
|---|---|---|---|
| JEP 444 | 2025-10-30 갱신 | JDK 21 | pinning 절은 21~23만 |
| JEP 491 | 2025-11-27 갱신 | JDK 24 | 현행 |
| JEP 505 | 미기록 | JDK 25 | LTS 상자용 |
| JEP 506 | 미기록 | JDK 25 | 현행, 예제 코드는 낡음 |
| JEP 525 | 미기록 | JDK 26 | 이력용 |
| JEP 533 | 2026-08-19 갱신 | JDK 27 | 현행 |
| JEP 543, JDK 28 페이지 | 2026-10-17, 2026-12-03 갱신 | JDK 28 | 2027-03-09 GA 때 재확인 |
| JEP 500 | 미기록 | JDK 26 | 현행 |
| Oracle Virtual Threads 가이드 | 2026 | JDK 27 | 현행 |
| Thread Javadoc / VirtualThread.java | 미기록 | JDK 25 / 27 | 현행 |
| JLS 17장, j.u.c. Javadoc | 미기록 | Java SE 25 | 현행, `defaultExecutor()` 문구만 낡음 |
| JDK 25 릴리스 노트 | 미기록 | JDK 25 | 현행 |
| Goetz, thread pools | 2002-07-01 | 플랫폼 스레드 | 고전 |
| kotlinx.coroutines 문서·KDoc | 2026-05-08 | 1.11.0 | 현행, 1.12.0-rc01(2026-12-18) 임박 |
| Coroutines debugging 문서 | 2026-09-07 | 미기록 | 현행 |
| KEEP note 0011 | 2026-10-20/21 | JVM 21.0.10, 26 | 현행 |
| Spring Boot 문서 | 2026-12-18 | 4.2.1 | 현행 |
| Spring Framework 문서 | 미기록 | 7.1 / 7.1.1 | 현행 |
| HikariCP / pool sizing wiki | 7.1.0 2026-06-14 / 2021-12-07 | 7.1.0 | wiki 공식은 오래됨 |
| Netflix | 2024-07-29 | Java 21 | 구버전 |
| IBM Liberty | 2024-07-11 | Temurin 21.0.1_12 | 구버전 |
| Cashfree | 2025-07-01 | Java 21 | 구버전 |
| InfoQ, Bharadwaj | 2026-07-31 | Temurin 25.0.3 | 현행이나 일부 사용 금지 |
| Lincheck | 2026-11-27 (가이드 2026-08-15) | 4.0 | 현행 |
| jcstress | 2023-02-27 | 0.16 | 최신 릴리스 |
| async-profiler | 2026-10-19 | 4.6 | 현행 |
| JUnit | 2026-08-07 | 6.1.3 | 현행 |
| 고전 논문(Amdahl, Dijkstra, Hoare, Lea, von Behren, Manson, Gunther, Lu, Little) | 1967~2011 | 해당 없음 | 개념은 유효, 수치는 그 시대 것 |
| De Wael 외 | 2014 | fork/join 초기 | 비율은 당시 표본 |
| Elizarov 외 | 2021 | 미기록 | 초록만 |
| Koval 외 (Lincheck) | 2023 | Lincheck 4.0 이전 | API·한계는 4.0으로 대체 |
| Brockbernd 외 | 2024 | 미기록 | 유효 |
| Brzeziński 외 | 2026-06-30 | Java 21, Boot 3.5.3 | JDK 21 결과 |
| S1~S6 | 2019, 2025, 2024, 2022, 2021, 2026-11-11 | S2 Java 21, S4·S5 정식 출시 전 | S4·S5 낡음, S6 프리프린트 |
| Spring Boot #51463 | 2026-08-26~2026-12-15 | JDK 25, Boot 4.x | open, 재확인 필요 |
| kotlinx #1814·#3982·#3983·#3606 | 2020~2024 의견 | 여러 버전 | 모두 open |
| Stack Overflow | 2009~2025 | 질문별 | 코드는 낡았을 수 있음 |
| Hacker News | 2019~2026-10 | 글별 | 2024년 pinning 글은 구버전 |
| loom-dev | 2025-09 | JDK 25 API | 27의 변경 전 의견 |
| toolchain-javap | 2026-12-24 캡처 | JDK 25.0.5.1, 27.0.1.1 | 현행, 시그니처 정본 |
