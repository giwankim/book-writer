## 01장 (라운드 1)

### ❌ 정정
- "Gunther's own model adds a term for that cost" → 락 대기는 이미 순차 비율(σ)에 들어 있고, 추가 항(κ)은 데이터를 맞추는 두 번째 비용이라고 구분 — 근거: research/papers.md 논문 3 식 (2)·(5)
### ⚠️ 약화·삭제
- (없음)
### 🕒 신선도
- (없음)
### ✅ 확인 (요약)
- 코드 2건(SequentialStayPage, WaitingRoom)과 출력 V01·V02가 example/과 일치. 다섯 호출의 지연·가격·평점은 common 소스와 일치
- Little 2011 인용·1961 증명 — research/papers.md 논문 1과 일치. 200건·250 req/s·750건 계산 맞음
- Amdahl 식(Gunther 2008)과 약 7배·약 17배·상한 20배 재계산 맞음(6.9, 16.8)
### 미해소
- (없음)

## 02장 (라운드 1)

### ❌ 정정
- HN 일화: "billing system"·"sharing one date formatter"·"weren't certain" → 요청마다 과금 정보를 쓰던 Java 애플리케이션, 스레드 안전하지 않은 날짜 포매팅으로 날짜 조각이 섞임, `SimpleDateFormat`이었을 수 있으나 기억나지 않음 — 근거: HN 20245036 원문(Algolia API)
- data race가 race condition보다 "narrower" → 다른(더 엄밀한) 개념. 부분집합 관계가 아니다 — 근거: JLS SE 25 §17.4.5
- 규칙 5 "returns from `join()`" → "successfully returns", 시간 초과로 끝난 `join`은 제외 — 근거: JLS SE 25 §17.4.5
- volatile `ready` 예제: "thread 2 is guaranteed to see 1" → `ready`를 `true`로 본 경우라는 조건 추가 — 근거: JLS §17.4.5, papers.md 논문 4 그림 3
- "A `val` property gives you a `final` field" → 값을 저장하는 `val`로 한정(getter만 있는 `val`에는 필드가 없다) — 일반 Kotlin 지식, 별도 실행 없음
### ⚠️ 약화·삭제
- `x`/`ready` 예제에서 논문의 "its point is" → "It shows that" — 해석을 논문의 주장으로 귀속할 근거 없음
- "two threads ... trample each other" → "can trample" — 항상 일어나는 일은 아님
### 🕒 신선도
- (없음)
### ✅ 확인 (요약)
- 코드 4건(RacyInventory, LastRoom, StaleFlag, StayPage)과 출력 V03·V04·V05a·V05b가 example/과 일치. 3장의 3건은 V06과 일치
- JLS 인용 2건은 SE 25 17장 원문과 일치. 나머지 happens-before 규칙, `final` 필드 보장도 원문과 일치
- executor 제출·`Future.get()`·동시성 컬렉션의 보장 — JDK 25 java.util.concurrent Javadoc과 일치
- Lu 외 2008: 105건, 96%, 네 애플리케이션 — research/papers.md 논문 5와 일치
- `SimpleDateFormat`은 포매팅 중 `calendar` 필드를 바꾸고 동기화되지 않음, `DateTimeFormatter`는 불변·스레드 안전 — JDK 25 src.zip
### 미해소
- (없음)
## 03장 (라운드 1)

### ❌ 정정
- "it waits two seconds and then asks the JDK's `jcmd`" → "it gives each thread two seconds to finish and then asks …" — `DeadlockDemo.java`는 `ana.join(2_000)`과 `ben.join(2_000)`을 차례로 부른다. V08a 덤프의 elapsed=4.24s(합계 약 4초)와 일치
- "`computeIfAbsent` … makes other threads that ask for that key wait" → "… that call it for the same key wait" — 같은 키의 `get()`은 기다리지 않고 null을 돌려준다(ConcurrentHashMap은 조회를 막지 않음, JDK 25 소스)
### ⚠️ 약화·삭제
- (없음)
### 🕒 신선도
- (없음)
### ✅ 확인 (요약)
- 코드 발췌(SynchronizedInventory, LockInventory, AtomicInventory, CommissionCache, DeadlockDemo)와 출력 V06·V07·V08a·V08b — example/·captures/와 일치
- 파일명 없는 코드: 50 ms `tryLock`(잠긴 락에서 51 ms 뒤 false), `merge`/`LongAdder`(8스레드 10,000회 → 둘 다 10,000) — JDK 25에서 실행
- 인용: JEP 491(원장), ReentrantLock·LongAdder·ConcurrentHashMap Javadoc(JDK 25 src.zip), Lu 외 2008의 97%(교착 31건)·73%(비교착)·"were not correct at the first try"(research/papers.md)
### 미해소
- (없음)

## 04장 (라운드 1)

### ❌ 정정
- (없음)
### ⚠️ 약화·삭제
- "The most common mistake is splitting too far" → "A common mistake is …" — De Wael 외 2014는 명시적 컷오프 유무(55/54/120)를 셌을 뿐 "가장 흔하다"는 근거가 아님
### 🕒 신선도
- (없음)
### ✅ 확인 (요약)
- 코드 발췌(ExecutorStayPage, PoolGrowth)와 출력 V09·V10·V11 — example/·captures/와 일치
- 일반 지식으로 표시된 4건: `newFixedThreadPool`의 무제한 `LinkedBlockingQueue`, 기본 `AbortPolicy`(JDK 25 소스), `InterruptedException`을 던질 때 플래그 해제, parallel stream의 common pool 사용(JDK 25에서 실행)
- 파일명 없는 코드: 이름 붙은 `ThreadPoolExecutor`(125건 제출 → 거절 5, 이름 supplier-0…19), `shutdown`/`awaitTermination`/`shutdownNow`(실행 중 20건 interrupt, 대기 100건 반환, 대기 시간만 1초로 줄여 실행) — JDK 25
- `ExecutorService.close()` since 19, "always prefers queuing" 인용(JDK 25 소스), Goetz 2002 식과 계산(80스레드, 800건/초), Lea 2000 인용, De Wael 2014 수치 — 원장과 일치
### 미해소
- (없음)
## 7장 (라운드 1)

### ❌ 정정
- (없음)
### ⚠️ 약화·삭제
- (없음)
### 🕒 신선도
- (없음, HikariCP·Spring Boot·InfoQ 모두 버전이나 시점이 적혀 있음)
### ✅ 확인 (요약)
- 코드 4개와 출력(V19, V20)이 example/·captures/와 일치. 계산(200건/초, 6회×10건) 일치
- 직접 인용: XcrigX(2023-10-19), cogman10(2023-08-14), Oracle 가이드, InfoQ Bharadwaj(200회 대 443,267회)는 원장과 일치. HikariCP #2398은 GitHub API로 원문 확인
- HikariCP 7.0.2·7.1.0의 `ConcurrentBag.requite()` 소스 비교: 7.0.2는 `Thread.yield()` 스핀, 7.1.0은 virtual thread면 매번 `parkNanos`
### 미해소
- (없음)

## 8장 (라운드 1)

### ❌ 정정
- JDK 25 표가 `QuotesSoFar`를 옮기는 데 필요한 차이를 빠뜨림 → `Joiner` 타입 파라미터 수(3 대 2)와 `onComplete` 매개변수(`Subtask<T>` 대 `Subtask<? extends T>`) 두 행 추가, 이어지는 문장에서 그 행을 가리킴. 근거: toolchain-javap.md, JDK 25 컴파일(27 형태의 매개변수는 "name clash" 오류)
### ⚠️ 약화·삭제
- (없음)
### 🕒 신선도
- (없음, "scheduled to be final in JDK 28" 표현 규칙 준수)
### ✅ 확인 (요약)
- 코드와 출력이 example/·captures/(V11, V21~V26)와 일치
- JDK 27 재실행: 끝난(SUCCESS) subtask라도 `join()` 전 `get()`은 `IllegalStateException`; `withTimeout` 반환값을 버리면 타임아웃 없음(405 ms에 정상 완료, 바르게 쓰면 108 ms); interrupt를 무시하는 subtask는 300 ms 타임아웃 스코프를 1015 ms까지 붙잡음; 중첩 스코프 취소 102 ms, cobalt interrupted=1; `...OrThrow` 팩토리 3종의 예외 함수 동작; executor에서 `ScopedValue.get()`은 `NoSuchElementException`; 안쪽 재바인딩 뒤 이전 값 복원
- JDK 25 재실행: `TimeoutException`을 잡고 joiner의 `result()`를 읽는 best effort는 322 ms에 aurora·birch 반환, cobalt interrupted=1
- JEP 543 원문: Sústrik·Smith 귀속, "subtasks must be coded…", "critical". JEP 506 본문에 `ShutdownOnFailure`가 남아 있음
### 미해소
- (없음)

## 부록 A (라운드 1)

### ❌ 정정
- "JDK 25 ... for everything except structured concurrency" → "for almost everything", 13장의 JDK 27 비교를 함께 적음. 근거: V45b, 같은 부록의 도구 표
- JDK 25/27 대응표에 `onComplete` 매개변수 행 추가. 근거: toolchain-javap.md, JDK 25 컴파일
### ⚠️ 약화·삭제
- `CompletableFuture` 행의 JDK 28 칸 "as in 25" → "no change announced". 원장은 "변경 정보 없음"
### 🕒 신선도
- structured concurrency의 JDK 28 칸 "final" → "scheduled to be final", 설명 문장도 맞춤. 근거: 레퍼런스 0.1 표현 규칙
### ✅ 확인 (요약)
- 나머지 버전 표는 레퍼런스 0.1과 일치. API 대응표는 toolchain-javap.md, 도구 버전은 ENVIRONMENT.txt와 원장에 일치
- JDK 28 프로젝트 페이지: Rampdown Phase One 2026-12-03, GA 2027-03-09. JEP 543 "without further change" 원문 확인
### 미해소
- (없음)

## 05장 (라운드 1)

### ❌ 정정
- 코발트가 30초 걸려도 "Every page view still returns in 300 ms ... The response time looks healthy the whole way down" → 처음에만 300 ms이고, 풀이 차면 기한 없는 hotel·review 호출도 같은 풀의 큐에 갇혀 페이지 전체가 멈춘다 — 근거: `FutureStayPage`는 다섯 호출이 한 풀을 공유하고 견적에만 기한이 있다. 같은 구조의 축소 실행(코발트 5초, 풀 10, JDK 25)에서 9번째 페이지부터 300 ms를 넘어 최대 587 ms
- 공용 풀이 막히면 "a parallel stream ... has to wait behind them" → "an async task" — parallel stream은 호출 스레드도 일을 하므로 줄을 서서 기다리는 예로 맞지 않다
### ✅ 확인 (요약)
- 코드 블록·출력: example/의 `FutureStayPage`·`FutureSurprises`, V12a·V12b·V13·V14와 일치
- 직접 실행(JDK 25): `join()`은 `CompletionException`, `get()`은 `ExecutionException`, 원인은 둘 다 원래 예외. `supplyAsync`가 실패한 future의 `exceptionally`는 `CompletionException`을 받는다(직접 `completeExceptionally`한 future는 원래 예외 — 본문의 "may"와 맞음). 100 ms에 실패해도 `allOf` 402 ms, `thenCombine` 404 ms. 전용 풀 단계 뒤의 `thenApplyAsync`는 commonPool
- cancel Javadoc 인용, JDK 25 공용 풀 변경 — research/web.md 자료 12와 일치 (Oracle 릴리스 노트 페이지는 이번에 403)
### 미해소
- (없음)

## 06장 (라운드 1)

### ❌ 정정
- [원장 오류] 다른 스레드의 클래스 초기화를 기다리면 pin된다 → JDK 25까지의 동작. JDK 26(JDK-8369238)부터 대부분 unmount — 근거: JDK 26 릴리스 노트(검색 결과로 확인), 직접 실행: 프로세서 수만큼의 가상 스레드가 초기화를 기다릴 때 다른 가상 스레드의 지연이 JDK 25 698 ms, JDK 27 1 ms. 01_reference.md의 "남은 pinning" 목록은 JDK 25 기준이다
- "Until recently, every Java thread was a wrapper around a thread of the operating system" → "For most of Java's history, a thread was ..." — 초기 JDK의 green threads는 OS 스레드와 1:1이 아니었다
- 가상 스레드는 "has a name" → "a name if you give it one" — 기본 이름은 빈 문자열
### ⚠️ 약화·삭제
- Liberty "For a CPU-heavy application, throughput was 10-40% lower" → "in some configurations" — 원문 "For some configurations"
### ✅ 확인 (요약)
- 코드·출력: `ManyWaits`·`CarrierWatch`·`PinningDemo`, V13·V15~V18과 일치. Little의 법칙 계산 4건 맞음
- 인용: JEP 444 4건, JEP 491 2건, Oracle 가이드 2건, von Behren 1건, Netflix 1건 — research/*.md와 일치
- Netflix(4 vCPU, 4개 pinned, ReentrantLock, 다섯 번째 스레드) — research/web.md 자료 31과 일치. 원 글은 이번에 열리지 않아 원장으로만 판정
- Liberty 2-3%, 부하 급증 시 빠름, 교체하지 않은 결정 — InfoQ 원문 확인
### 미해소
- (없음)
## 부록 A (라운드 1, 앞 섹션의 첫 정정을 대체)

### ❌ 정정
- 위 "for almost everything" 정정은 취소하고 원문을 유지함. 13장 초고에는 JDK 27 비교가 실려 있지 않다(V45b는 캡처만 있음)
- 도구 표의 "27 for Chapter 8 and one comparison in Chapter 13" → "27 for the scopes in Chapter 8". 13장에 V45b 비교가 들어가면 두 곳을 다시 맞출 것

## 09장 (라운드 1)

### ❌ 정정
- "For each suspending function it generates code that can save the local variables, return early, and pick up again" → "Where a function still has work to do after a pause, it generates code that can save ..." — 근거: Kotlin 2.5.0으로 컴파일해 javap 확인. `scoreStillBlocking`처럼 멈출 곳이 없는 함수와 꼬리 호출만 하는 함수(`score`)에는 상태 기계가 생기지 않고, `quoteOrFail`에는 생긴다
- `GlobalScope` 인용 뒤에 "On the JVM, a failed `launch` there does print a stack trace by default, but no code of yours hears about it." 추가 — 인용의 "you won't know about it"만으로는 `launch` 실패가 완전히 조용하다고 읽힌다. 직접 실행해 stderr 스택 트레이스 확인
### ⚠️ 약화·삭제
- (없음)
### 🕒 신선도
- (없음)
### ✅ 확인 (요약)
- 코드 7블록·출력 3건: example/ 및 V27~V29와 일치(줄바꿈·주석 문구 축약만 다름)
- 캡처 없는 코드 실행: `scoreStillBlocking` 2개 겹쳐 258 ms, `withContext(IO)`판 128 ms, `cobaltQuote` 200회 거절 0·동시 최대 10
- 인용 4건: Dispatchers KDoc 1.11.0 2건과 marstran(2019-01-25, 서버 질문)은 원문 대조, Brockbernd 2024는 research/papers.md 대조. 55건 중 11건 일치
### 미해소
- (없음)

## 10장 (라운드 1)

### ❌ 정정
- (없음)
### ⚠️ 약화·삭제
- (없음)
### 🕒 신선도
- (없음, `NonCancellable`에 1.11.0·1.12.0 RC 시점 이미 명기)
### ✅ 확인 (요약)
- 코드·출력: example/ 및 V30~V34와 일치
- 캡처 없는 코드 실행: `cheapestNight`(취소 반응), `quoteOrFail`(형제 스코프까지 실패), `refresh`(자신의 취소는 통과, 남의 취소는 null), `withHold`(NonCancellable 없으면 release 미완료), `withTimeout`+`withContext(IO){sleep 500}` 512 ms 뒤 예외, `coroutineScope` 안 `await()`의 `try`는 스코프를 구하지 못함, `CoroutineExceptionHandler`는 일반 자식에서 무시·루트와 supervisor 직속에서 동작, supervisor 안 `async` 실패는 조용함
- "The timeout did fire at 100 ms": `Thread.sleep` 중에도 102~107 ms에 Job이 취소됨(runBlocking·Default 둘 다). 결과는 `done`
- #1814: open, 2020-02-18 개설, 0을 DB에 쓰는 예는 2020-02-19 댓글. dkhalanskyjb의 `ensureActive()`·Flow `emit` 권고를 원문으로 확인
- 취소 가이드 1.11.0 인용 2건 원문 일치, Brockbernd 55건 중 14건(이름 붙은 패턴 중 최다) 일치
### 미해소
- (없음)

## 12장 (라운드 1)

### ❌ 정정
- #51463 관리자 인용의 주어 "this"(일반 jar 재현을 가리키는 것처럼 읽힘) → "A restricted processor count combined with virtual threads, he wrote, "suggests …"" — research/primary/spring-boot-51463.md, 2026-09-16 댓글
- "the wiki itself says it predates widespread SSDs" → "the text quoted in the wiki admits that nobody had analyzed how well it works with SSDs" — HikariCP wiki 원문 "There hasn't been any analysis so far regarding how well the formula works with SSDs."
- "Spring Framework 7.1" → "7.1.1", 그리고 커밋 시점의 조건 추가 — 스크래치 실행. `kotlinx-coroutines-reactor`가 있으면 `AopUtils`가 `Mono`를 돌려받아 본문 전에 커밋(V41), 없으면 본문이 트랜잭션 안에서 시작하고 첫 suspension(`delay`)에서 커밋. 두 경우 모두 행이 남는다
### ⚠️ 약화·삭제
- 풀 교착: "all ten wait for a connection that none … will return" → 연결 타임아웃까지 기다린다고 한정. "A limited thread pool used to make it unlikely" → 경쟁 요청 수의 상한만 두었다 (기본 Tomcat 200 스레드 대 풀 10에서도 일어날 수 있음)
### 🕒 신선도
- (없음. #51463은 2026-12-25에 GitHub API로 재확인: open, 최종 갱신 2026-12-16)
### ✅ 확인 (요약)
- 코드 발췌와 V38~V42 출력 — example/·captures/와 일치. V41·V42는 사본에서 다시 실행해 같은 결과
- V41 설명: `TransactionAspectSupport.invokeWithinTransaction`(7.1.1)은 reactive 매니저일 때만 suspend를 따로 다루고, 그 밖에는 `proceedWithInvocation()`이 정상 반환하면 커밋한다. `CglibAopProxy`가 그 뒤 `Mono`를 기다린다. 본문 스택에 트랜잭션 프레임 0개
- `SuspendingBookings`: 컴파일·실행 확인(예약, 매진 시 롤백, 실패 본문 롤백, 취소해도 커밋되고 호출자는 취소를 봄)
- `@ConcurrencyLimit`(7.1.1 소스): 기본 `policy = BLOCK`·무한 대기, `REJECT`는 7.0.3부터, `accessTimeout`은 7.1.1부터
- 인용: cdesmetz·wilkinsona 댓글, Spring Boot 4.2.1 레퍼런스 2건, HikariCP wiki, Spring Framework traceId 문장 — 원문 확인
### 미해소
- (없음)

## 14장 (라운드 1)

### ❌ 정정
- Brzeziński 외 2026 "on the larger of two machines" → "on the largest of three machine sizes" — 논문 §4.3 (e2-highcpu-4/16/32)
### ⚠️ 약화·삭제
- KEEP note 0011의 약 40%에 측정 조건 추가(한 기계, 패치한 Ktor) — 노트의 Benchmarks·Transport Patches 절
### 🕒 신선도
- (없음)
### ✅ 확인 (요약)
- KEEP note 0011: −39.7%(6.155 대 3.714 ops/s, request-stream, JVM 21.0.10), 직접 인용 2건, 블로킹 코드는 측정하지 않음, 2026-10 커밋 — 원문 확인
- Brzeziński 외: 649.56/110.30 req/s, 힙 5,887/1,596 MiB, 1,000행 엔드포인트, DB 동거, 드라이버 차이, 플랫폼 스레드 기준선 없음, 결론 인용 — 논문 PDF 확인
- `BlockingDispatchers.kt` 발췌와 64/300(V28), "about 400 ms"(V10·V12a·V21·V27), $129/$139, JDK 28 일정(2027-03-09), JEP 543 — 일치
### 미해소
- (없음)

## 부록 B (라운드 1)

### ❌ 정정
- (없음)
### ⚠️ 약화·삭제
- `Channel` "handed over exactly once" → "handed to one receiver" — 취소·종료 때 버퍼의 값이 전달되지 않을 수 있다. 11장 서술("delivered to one receiver")과 맞춤
### 🕒 신선도
- (없음)
### ✅ 확인 (요약)
- 표 4개를 해당 장, 캡처(V14, V19, V28, V31, V36, V37, V41, V45~V47), 원장과 대조 — 일치
### 미해소
- (없음)

## 11장 (라운드 1)

### ❌ 정정
- (없음)
### ⚠️ 약화·삭제
- (없음)
### 🕒 신선도
- (없음)
### ✅ 확인 (요약)
- 코드(QuoteStream, PriceWatch, SharedStateGates)와 출력 V35·V36·V37 — example/·captures/와 일치
- 캡처가 없던 주장을 JDK 25·coroutines 1.11.0에서 실행: birch 실패 시 `collect`가 `SupplierException`을 던지고 나머지 취소, `launch` 안에서 잡으면 aurora·cobalt 도착, `collect` 밖 300 ms `withTimeoutOrNull`은 aurora·birch를 전달한 뒤 cobalt 취소, `asStateFlow()`는 `MutableStateFlow`로 캐스팅되지 않음, `Channel.UNLIMITED`는 100만 건 `send`가 기다리지 않음, 기본 `Channel()`은 랑데부, 같은 값은 `StateFlow`가 건너뜀
- StateFlow 인용(research/web.md), Tu 외 2019의 6개 프로젝트·171건·85건·58%(research/papers.md S1)
### 미해소
- (없음)

## 13장 (라운드 1)

### ❌ 정정
- "Lincheck 4.0 also covers visibility bugs" → `.memoryModel(MemoryModel.RelaxedJava)`를 지정해야 하며 본문 시험은 해당 없음을 명시 — Lincheck 4.0 릴리스 노트, 실행 확인(store buffering: 기본값 통과, RelaxedJava 실패)
- `-XX:StartFlightRecording`이 파일을 쓴다 → `:filename=pinned.jfr`를 붙이고 JVM 종료 때 쓴다고 정정 — filename 없이 실행하면 파일이 생기지 않음(JDK 25 실행, `DCmdStart.java`의 dumponexit 기본값). `jfr print` 명령에 파일 인자 추가
- async-profiler wall 모드에 "the waiting shows up as well" → OS 스레드 기준이며 4.6 기준 unmount된 virtual thread는 나오지 않는다고 한정 — 4.6 실행(대기 중 virtual 200개 샘플 0, platform 5개 샘플 1,000), 관리자 답변(issue #802, #1275)
- 코루틴 이름은 `-Dkotlinx.coroutines.debug`일 때만 → 디버그 모드일 때(`-ea`로도 켜짐) — coroutines 1.11.0 debugging.md, 실행 확인
- 교착 덤프 설명: `synchronized`는 `parkBlocker`가 아니라 `blockedOn`·`monitorsOwned` 필드로 나온다고 명시 — JDK 25·27 실행
- JSON 발췌에서 표시 없이 빠진 `time` 줄 복원(뒤 문단이 이 필드를 언급) — V45a
- 마지막 카드의 `jfr print`에 녹화 파일을 얻는 `jcmd <pid> JFR.dump filename=…` 추가 — JDK 25·27 실행
### ⚠️ 약화·삭제
- (없음)
### 🕒 신선도
- async-profiler 한계에 "As of version 4.6" 명시
### ✅ 확인 (요약)
- 코드(LastRoom, InventoryLincheckTest, BestEffortQuotesTest, StuckCoroutines)와 출력 V04·V42·V43·V44·V45a·V46·V47 — 일치
- 교착된 virtual thread 둘: JDK 25·27 모두 `Thread.print`는 교착도 이름도 보고하지 않고 JSON 덤프는 둘 다 `BLOCKED`(직접 실행)
- 명령·플래그: `Thread.print`, `jstack`, `Thread.dump_to_file -format=json`(같은 파일명은 `-overwrite` 없이 거부), `Thread.vthread_scheduler`, `jfr print --events`, `jdk.VirtualThreadPinned` 20 ms(default.jfc) — 실행·JDK 25 파일로 확인
- 인용: Oracle JDK 27 가이드, Lincheck 4.0 릴리스, jcstress README, async-profiler ProfilingModes, coroutines-debug README, Camel PR #23178(2026-05-14 병합, CAMEL-23513) — 원문 확인
- Lu 외 2008의 105건·92%(전체 분모) — research/papers.md 논문 5. Spring Boot #51463의 `jcmd` 없는 이미지 — research/primary
### 미해소
- (없음)
