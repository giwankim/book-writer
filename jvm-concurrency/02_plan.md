# JVM Concurrency 저술 계획

## 제목 후보
1. **Waiting Well: Practical JVM Concurrency with Virtual Threads, Structured Concurrency, and Kotlin Coroutines** — 톤: 짧고 기억에 남으며 동반자적. 포지셔닝: "백엔드 동시성은 대부분 잘 기다리는 기술"이라는 책 전체의 관점을 제목으로 세운다.
2. **Modern JVM Concurrency: A Practical Guide for Backend Developers** — 톤: 검색·카탈로그 친화. 포지셔닝: 현행 JDK·코루틴 기준의 실무 입문서.
3. **Threads, Scopes, and Coroutines: Choosing the Right Concurrency Tool on the JVM** — 톤: 비교·선택 중심. 포지셔닝: 결정 가이드 색채가 강하다.

**추천:** 후보 1이었으나 사용자가 후보 2를 골랐다. 매니페스트에는 `title` = `Modern JVM Concurrency`, `subtitle` = `A Practical Guide for Backend Developers`
**확정 제목:** Modern JVM Concurrency — A Practical Guide for Backend Developers

## 책 특성
- 장르: tech-book
- 언어: en
- 분량: 본문 산문 35,200 words(14장 합계, 코드·표·인용 제외) + 코드·출력 발췌 + 부록 약 1,700 words → 1,500자/쪽 기준 약 150쪽. 어림: 산문 약 120쪽, 코드·출력·표·그림 20~25쪽, 앞뒤 부속과 부록 10쪽 안팎
- 난이도: 초급~중급 (Java·Kotlin 문법과 웹 백엔드 기본은 안다. 스레드는 써 봤지만 자신은 없다)
- 기준 버전: JDK 25 LTS. Structured concurrency만 JDK 27 API(`--enable-preview`)를 주로 쓰고 JDK 25 번역 상자를 붙인다. Kotlin 2.5.0, kotlinx.coroutines 1.11.0, Spring Boot 4.2.1. 기준일 2026-12-24
- 독자 여정: "`async`나 스레드 풀을 복사해 써 봤지만 왜 되는지, 언제 깨지는지 모른다" → "작업의 성격(대기/CPU, 공유 상태, 희소 자원, 실패 정책)을 보고 도구를 고르고, 한도·타임아웃·취소를 함께 설계하고, 멈췄을 때 어디를 볼지 안다"

## 내러티브 아크

책은 하나의 질문을 따라간다. **"기다리는 동안 무엇이 일어나야 하는가?"** Nightjar라는 작은 호텔 예약 서비스의 상세 페이지가 다섯 곳에 차례로 묻느라 약 1초가 걸린다. 이 한 페이지를 여러 도구로 다시 만들면서 도구마다 무엇이 나아지고 무엇이 남는지 본다.

1부(1~3장, **Why and What Goes Wrong**)는 동시성을 쓰는 이유와 값을 치르는 곳을 본다. 페이지를 빠르게 하려고 일을 나누면 마지막 방 하나가 두 번 팔린다. 2부(4~5장, **The Classic Toolkit**)는 executor와 `CompletableFuture`로 페이지를 약 400 ms로 줄이지만, 한쪽이 실패해도 나머지가 계속 도는 "주인 없는 작업"을 남긴다. 3부(6~8장, **Modern Java**)는 virtual thread가 기다림의 비용을 없애고, 그러자 한도가 사라진 문제가 드러나고, structured concurrency가 2부의 새는 작업을 거둬들인다. 4부(9~11장, **Kotlin Coroutines**)는 같은 구조를 suspend 세계에서 다시 만나되, 취소가 협조적이라는 차이에서 생기는 함정에 무게를 둔다. 5부(12~14장, **In Production**)는 이것들을 Spring Boot의 요청·커넥션 풀·트랜잭션에 놓고, 시험하고 진단하고, 고르는 법으로 묶는다.

각성은 2장(내 코드에도 있는 경합)과 7장(더 많은 스레드가 병목을 옮길 뿐), 적용은 8·10·12장, 종합은 14장이다. 부 구분은 아크 설명용이다. 원고에는 별도 부 표지를 넣지 않고 서문에서 한 문단으로 소개한다.

## 설계 근거
- **채택한 구조:** 한 화면(호텔 상세 페이지)과 한 상태(마지막 방)를 도구마다 다시 만드는 순차 누적 구조. (1) 독자가 도메인을 다시 배우지 않고 차이만 본다. (2) 앞 도구가 남긴 문제가 다음 도구의 동기가 되어 "왜 이것이 생겼나"가 저절로 설명된다. (3) virtual threads와 coroutines를 각각 제대로 배운 뒤 14장에서 같은 과제로 비교할 수 있다.
- **한도(7장)를 virtual threads(6장)와 분리한 이유:** 레퍼런스에서 현장 문제의 무게가 pinning에서 하류 자원 고갈로 옮겨 갔다. 6장 끝의 주의사항으로 두면 묻힌다.
- **취소(10장)를 독립 장으로 둔 이유:** Brockbernd 2024의 코루틴 특유 버그 55건 중 가장 큰 묶음이 삼켜진 취소(14건)다. 주니어가 가장 많이 틀리는 곳에 지면을 준다.
- **기각한 대안 1:** Java 장과 Kotlin 장을 나란히 두고 기능마다 두 언어로 설명 — 기각 사유: 같은 내용을 두 번 읽게 되고 150쪽에 들어가지 않는다. 개념이 처음 나온 언어로 한 번만 설명한다.
- **기각한 대안 2:** virtual threads와 coroutines부터 시작하고 락·메모리 모델은 뒤나 부록으로 — 기각 사유: 새 도구도 경합을 없애지 않는다. 공유 상태를 모른 채 스레드를 싸게 만들면 버그를 더 많이 만든다. 7~8장의 동기도 사라진다.
- **기각한 대안 3:** 장애 사례 모음집(느린 페이지, 이중 예약, 멈춘 서비스) — 기각 사유: 읽는 맛은 좋지만 메모리 모델이나 structured concurrency처럼 쌓아 올려야 하는 개념의 순서가 흩어진다. 사례는 장 오프닝과 본문 상자로 살린다.
- **기각한 대안 4:** 결정 가이드와 마무리 장을 분리(15장) — 기각 사유: 마무리 장이 짧은 요약 반복이 된다. 14장이 결정 가이드를 Nightjar에 적용하며 여정을 닫는다.

## 용어 표기

**문체:** American English, plain active voice, "you"/"we", contractions OK, must not read as translated. Technical statements in the present tense. No "In this chapter, we will…" openings.

- `virtual thread` / `platform thread` / `carrier thread`(첫 언급 뒤 `carrier`): 소문자. "green thread", "OS thread"로 바꿔 부르지 않는다 (OS thread는 운영체제 스레드 자체를 말할 때만)
- `mount` / `unmount`, `pinning` / `pinned`
- `structured concurrency`: 소문자. API는 `StructuredTaskScope`, 산문에서는 `task scope` 또는 `scope`. 작업은 `subtask`, 정책 객체는 `joiner`
- `scoped value`: 소문자. API는 `ScopedValue`
- `coroutine`, `suspending function`("suspend function" 아님. 코드에서는 `suspend fun`), `dispatcher`, `coroutine scope`
- `race condition`(타이밍에 따라 결과가 틀어지는 일)과 `data race`(happens-before로 정렬되지 않은 충돌 접근)를 구분한다
- `happens-before`: 하이픈
- `throughput` / `latency` / `response time`(= 줄 선 시간까지 포함한 전체)
- `concurrency limit`(동시에 몇 개), `rate limit`(초당 몇 개): 섞어 쓰지 않는다
- `cancellation`, `canceled`, `canceling` (미국식 철자. API 이름 `cancelled`는 그대로)
- `deadline`(전체 페이지의 약속 시각) / `timeout`(한 호출에 거는 시간)
- `thread pool`, `connection pool`(첫 언급 뒤에도 그냥 "pool"은 문맥이 분명할 때만)
- `fan-out`(명사), `fan out`(동사)
- `Preview`: "a preview API". Structured concurrency는 "scheduled to be final in JDK 28"로만 쓴다. "is final" 금지
- 버전 표기: `JDK 25`(Java 25 아님), `Kotlin 2.5.0`, `kotlinx.coroutines 1.11.0`, `Spring Boot 4.2`
- 시간: `400 ms`, `1 second`. 금액: 코드 `12900`, 산문 `$129`
- 핵심 요약 상자를 두는 장(2·3·6·8·10·12)은 헤딩을 정확히 `### Key Points`로 하고 3~5개 불릿. 다른 장에는 두지 않는다
- JDK 25 번역 상자의 헤딩은 정확히 `### If You're on JDK 25` (8장에만)
- 그림 캡션 `Figure N. …`, 장마다 1부터. 앞 장 가리키기 `in Chapter 3`

## 공유 정전

### 러닝 예제: Nightjar

- **서비스:** Nightjar, 가상의 작은 호텔 예약 백엔드. "a small hotel-booking service".
- **주 호텔:** id `h-42`, `Harbor Lane Hotel`, 도시 `Lisbon`. 두 번째 호텔은 교착 예제에만: `h-77`, `Hillside Inn`, `Porto`.
- **손님:** `ana`, `ben`. 인원이 더 필요하면 `guest-1`, `guest-2` ….
- **stay page**(호텔 상세 페이지)는 다섯 호출을 모은다. 모두 가짜(in-process)이고 지연은 고정이다.

| 호출 | 이름 | 지연 | 결과 |
|---|---|---|---|
| catalog | `HotelCatalog.find` | 80 ms | `Hotel` |
| reviews | `ReviewService.scoreTenths` | 120 ms | `46` (4.6점) |
| quote | supplier `aurora` | 150 ms | 14900 ($149) |
| quote | supplier `birch` | 250 ms | 13900 ($139) |
| quote | supplier `cobalt` | 400 ms | 12900 ($129) |

- **따라 나오는 수:** 차례로 = 80+120+150+250+400 = **1,000 ms**. 모두 동시에 = 가장 느린 것 **약 400 ms**. 가장 싼 공급자가 가장 느리다. 그래서 deadline **300 ms**를 걸면 cobalt가 빠지고 최저가가 $129 → **$139**가 된다. "빠른 응답과 좋은 답의 교환"이 이 수 하나로 설명된다.
- **실패 변형:** `birch`가 **100 ms** 뒤 `SupplierException("birch is down")`을 던진다. 이때 catalog만 끝났고 reviews·aurora·cobalt는 진행 중이다.
- **한도:** cobalt는 동시 **10**건까지만 받고, 넘으면 `SupplierBusyException("cobalt: too many concurrent calls")`를 바로 던진다. 7·11·12장이 공유한다. 한도 예제에서는 cobalt 지연을 **50 ms**로 줄여 쓴다(본문에 밝힌다).
- **마지막 방:** 방 수 1에서 `ana`와 `ben`이 동시에 예약한다. 맞는 결과는 정확히 한 명 성공.

### 코드 계약

위치: `jvm-concurrency/example/`. Gradle 9.9.4 multi-project, Kotlin DSL, 루트 이름 `nightjar`. 루트 패키지 `nightjar`. 외부 서비스 없음.

| 모듈 | 언어·JDK | 내용 |
|---|---|---|
| `common` | Java, 25 | 도메인, 가짜 서비스, 재고 구현 (`nightjar.common`, `nightjar.inventory`) |
| `core-java` | Java, 25 | `nightjar.ch01` ~ `ch07`, `ch13` |
| `structured` | Java, 27 + `--enable-preview` | `nightjar.ch08` |
| `structured-25` | Java, 25 + `--enable-preview` | `nightjar.ch08lts` |
| `coroutines` | Kotlin 2.5.0, JDK 25 | `nightjar.ch09` ~ `ch11`, 테스트 `nightjar.ch13` |
| `spring-app` | Kotlin, Spring Boot 4.2.1, JDK 25, H2 | `nightjar.app`. `kotlin.version`을 2.5.0으로 덮어쓴다 |

- 실행: `./gradlew :core-java:run -Pmain=nightjar.ch01.SequentialStayPage` (Kotlin은 `nightjar.ch09.SuspendingStayPageKt`). 인자는 `--args`.
- 프로그램 하나 = 파일 하나 = `main` 하나. 기대 60~100줄 이하. 장끼리 서로의 `chNN` 패키지를 import하지 않는다. 공유할 것은 `common`에만 둔다.
- 모든 프로그램은 스스로 끝난다. 일부러 멈추는 것(StaleFlag, DeadlockDemo, RunBlockingStarvation, StuckService)은 감시 스레드나 인자로 끝내고 종료 이유를 출력한다. 어떤 장도 예제를 고장 난 채로 남기지 않는다. 틀린 버전과 고친 버전은 별도 메서드나 클래스로 함께 존재하며, 기존 파일을 독자가 고치게 하지 않는다.

`common`의 시그니처(정본. 저술가는 이 이름만 쓴다):

```java
package nightjar.common;
public record Hotel(String id, String name, String city) {}
public record Quote(String supplier, String hotelId, int cents) {}
public record StayPage(Hotel hotel, int reviewTenths, List<Quote> quotes) {
    public Quote bestQuote();                         // lowest cents; NoSuchElementException if empty
}
public class SupplierException extends RuntimeException { public SupplierException(String message); }
public class SupplierBusyException extends SupplierException { ... }

public final class HotelCatalog  { public Hotel find(String hotelId) throws InterruptedException; }      // 80 ms
public final class ReviewService { public int scoreTenths(String hotelId) throws InterruptedException; } // 120 ms

public interface QuoteSupplier {
    String name();
    Quote quote(String hotelId) throws InterruptedException;
}
public final class FakeSupplier implements QuoteSupplier {
    public static FakeSupplier aurora();              // 150 ms, 14900
    public static FakeSupplier birch();               // 250 ms, 13900
    public static FakeSupplier cobalt();              // 400 ms, 12900
    public static FakeSupplier birchDown();           // throws SupplierException after 100 ms
    public static FakeSupplier cobaltLimited(int maxConcurrent, Duration latency);
    public CallStats stats();
}
public record CallStats(int started, int completed, int interrupted, int rejected, int maxConcurrent) {}

public final class Console {                          // printing helper, never explained in the book
    public static <T> T timed(String label, Callable<T> body) throws Exception;  // prints "label: 1003 ms"
}
```

```java
package nightjar.inventory;
public interface RoomInventory { boolean book(); int roomsLeft(); }
public class RacyInventory implements RoomInventory {          // if (rooms > 0) { betweenCheckAndAct(); rooms--; return true; }
    public RacyInventory(int rooms);
    protected void betweenCheckAndAct() {}                      // test hook
}
public final class SynchronizedInventory implements RoomInventory {}
public final class LockInventory implements RoomInventory {}    // ReentrantLock
public final class AtomicInventory implements RoomInventory {}  // AtomicInteger + compareAndSet loop
```

`coroutines`의 공유 파일 `nightjar/SuspendingFakes.kt` (패키지 `nightjar`):

```kotlin
interface SuspendingSupplier { val name: String; suspend fun quote(hotelId: String): Quote }
class SuspendingServices {                 // same latencies and values as common, using delay()
    suspend fun hotel(hotelId: String): Hotel
    suspend fun reviewTenths(hotelId: String): Int
    val suppliers: List<SuspendingSupplier>   // aurora, birch, cobalt
    val birchDown: SuspendingSupplier
}
```

`spring-app` (`nightjar.app`): 기본 설정은 언제나 고친 상태다. 나쁜 변형은 `Naive…` 클래스로만 존재한다.

- 스키마 `schema.sql`: `hotel(id varchar(20) primary key, name varchar(100), city varchar(100), rooms_left int)`, `booking(id bigint generated always as identity primary key, hotel_id varchar(20), guest varchar(50), price_cents int)`. DB 접근은 `JdbcClient`.
- `StayController`: `GET /stays/{hotelId}`(블로킹), `GET /stays/{hotelId}/suspending`(`suspend fun`), `POST /stays/{hotelId}/bookings?guest=ana` → 201 `{"bookingId":1}`, 방 없음 409 `{"error":"SOLD_OUT"}`, 커넥션을 못 얻으면 503 `{"error":"BUSY"}`.
- `StayPageService.load(hotelId: String): StayPage` — `Executors.newVirtualThreadPerTaskExecutor()`와 `use`로 fan-out (정식 API만).
- `BookingService.book(hotelId: String, guest: String, priceCents: Int): Long` — `@Transactional`, 조건부 갱신 `update hotel set rooms_left = rooms_left - 1 where id = ? and rooms_left > 0` 뒤 insert. 원격 호출은 이 메서드 밖에서 끝낸다.
- `NaiveBookingService.bookSynchronized(...)` — `@Transactional` + `@Synchronized`, 읽고 나서 갱신. `NaiveBookingService.bookHoldingConnection(...)` — 트랜잭션 안에서 supplier 호출.
- `SupplierGateway.cobaltQuote(hotelId: String): Quote` — `@ConcurrencyLimit(10)`, 설정 클래스에 `@EnableResilientMethods`.
- 설정: `spring.threads.virtual.enabled=true`, `spring.main.keep-alive=true`, `spring.datasource.hikari.maximum-pool-size=10`. 실험용 값은 테스트의 properties로만 덮어쓴다.
- 캡처는 `src/test`의 JUnit 테스트가 `java.net.http.HttpClient`로 부하를 만들어 출력한다.

### 프로그램 목록 (34개 + Boot 앱)

| 장 | 프로그램 (패키지 `nightjar.chNN`) |
|---|---|
| 1 | `SequentialStayPage`, `WaitingRoom` |
| 2 | `LastRoom`, `StaleFlag` |
| 3 | `LastRoomFixed`, `CommissionCache`, `DeadlockDemo` |
| 4 | `PoolGrowth`, `ExecutorStayPage` |
| 5 | `FutureStayPage`, `FutureSurprises` |
| 6 | `ManyWaits`, `CarrierWatch`, `PinningDemo` |
| 7 | `SupplierOverload`, `ThreadLocalCache` |
| 8 | `ScopedStayPage`, `ScopePolicies`(+ 커스텀 joiner `QuotesSoFar`), `TraceContext`; LTS 모듈 `ScopedStayPage25` |
| 9 | `SuspendingStayPage`, `BlockingDispatchers`, `RunBlockingStarvation` |
| 10 | `Timeouts`, `SwallowedCancellation`, `FailurePropagation`, `BestEffortQuotes` |
| 11 | `QuoteStream`, `PriceWatch`, `SharedStateGates` |
| 12 | `spring-app`과 프로브 테스트 `VirtualThreadProbe`, `PoolProbe`, `LastRoomProbe`, `SuspendTransactionProbe`, `ConcurrencyLimitProbe` |
| 13 | `StuckService`(core-java), `StuckCoroutines`(coroutines), 테스트 `BestEffortQuotesTest`, `InventoryLincheckTest`(coroutines `src/test`) |
| 14 | 없음 (앞 장 캡처를 다시 쓴다) |

13장의 `BestEffortQuotesTest`는 10장의 `bestEffortQuotes` 함수를 시험한다. 이것이 `chNN` 사이 참조 금지의 유일한 예외다.

10장·13장 공유 시그니처: `suspend fun bestEffortQuotes(suppliers: List<SuspendingSupplier>, hotelId: String, deadline: Duration): List<Quote>` — 공급자마다 `withTimeoutOrNull(deadline)`, `SupplierException`은 잡아서 건너뛰고 취소는 통과시킨다.

8장 커스텀 joiner 계약:

```java
final class QuotesSoFar implements Joiner<Quote, List<Quote>, RuntimeException> {
    @Override public boolean onComplete(Subtask<Quote> subtask);  // collect successes in a thread-safe queue; return false
    @Override public List<Quote> result();
    @Override public List<Quote> timeout();                       // the same list: whatever arrived in time
}
```

### 캡처 목록

규칙: `example/captures/Vnn-{kebab-name}.txt`. 첫 줄 `# Vnn | JDK {버전} | {실행 명령}`, 그 아래는 손대지 않은 출력. 환경(기계, 코어 수)은 `captures/ENVIRONMENT.txt` 한 곳. 본문은 캡처의 실제 값을 옮기고 이 표의 기대값을 옮기지 않는다. 캡처가 기대와 다르면 오케스트레이터가 이 계획을 먼저 고친다.

| # | 프로그램 | 보여야 하는 것 (기대값) | 쓰는 장 |
|---|---|---|---|
| V1 | `SequentialStayPage` | 다섯 호출의 시작·끝 시각, 합계 약 1,000 ms, 최저가 cobalt 12900 | 1 |
| V2 | `WaitingRoom` | 동시에 도착한 요청 100개(각 100 ms 대기): 일꾼 10이면 마지막 응답 약 1,000 ms·약 100 req/s, 일꾼 100이면 약 100 ms. 첫·중간·마지막 응답 시간 출력 | 1 |
| V3 | `LastRoom forced` | barrier로 두 스레드를 확인과 갱신 사이에 세워 매번 `ana=true ben=true roomsLeft=-1` | 2 |
| V4 | `LastRoom loop` | 강제 없이 100,000라운드 반복, 이중 예약 라운드 수 > 0 (값은 매번 다르다고 표시. 0이면 라운드·스레드를 조정) | 2 |
| V5 | `StaleFlag` | 일반 필드: 2초가 지나도 작업 스레드가 멈추지 않음(감시자가 종료). `volatile`: 곧 멈춤 | 2 |
| V6 | `LastRoomFixed` | V4와 같은 라운드에서 synchronized·lock·atomic 세 구현 모두 이중 예약 0 | 3 |
| V7 | `CommissionCache` | 같은 키를 스레드 50개가 요청: `get` 뒤 `put`은 적재 횟수 > 1, `computeIfAbsent`는 정확히 1 | 3 |
| V8 | `DeadlockDemo` | h-42↔h-77 락을 반대 순서로: `jcmd <pid> Thread.print`의 "Found one Java-level deadlock" 부분. `ordered` 인자로 정상 종료 | 3, 13(언급만) |
| V9 | `PoolGrowth` | core 2·max 8에 막힌 작업 16개: 무제한 큐면 최대 스레드 2·대기 14, 큐 4면 스레드 8·대기 4·거절 4 | 4 |
| V10 | `ExecutorStayPage ok` | 약 400 ms, 최저가 12900 | 4 |
| V11 | `ExecutorStayPage birch-down` | 호출자는 birch 실패를 받고 떠났는데 그 뒤 cobalt `completed=1, interrupted=0`: 새는 작업. 실패를 본 시각이 100 ms가 아니라 앞선 `get()` 때문에 약 150 ms | 4, 8 |
| V12 | `FutureStayPage` | (a) 조합 약 400 ms (b) `completeOnTimeout` 300 ms로 aurora·birch만, 최저가 13900, 그 뒤 cobalt `completed=1` | 5 |
| V13 | `FutureSurprises threads` | 각 줄에 스레드 이름: 기본 `supplyAsync` = common pool worker, 넘긴 executor의 스레드, `thenApply`가 이미 끝난 future에서는 호출자 스레드, virtual thread 안 parallel stream의 common pool worker | 5, 6 |
| V14 | `FutureSurprises cancel` | `CompletableFuture.cancel(true)`: `interrupted=0, completed=1`. `ExecutorService.submit`의 `Future.cancel(true)`: `interrupted=1` | 5 |
| V15 | `ManyWaits sleep` | 100 ms 기다리는 작업 10,000개: 고정 풀 200은 약 5초, virtual thread는 그보다 한 자릿수 이상 짧음 | 6 |
| V16 | `ManyWaits cpu` | 같은 총량의 CPU 작업: 코어 수 고정 풀과 virtual thread가 비슷함 (승패가 아니라 "이득 없음") | 6 |
| V17 | `CarrierWatch` | virtual thread 하나가 sleep 전후로 찍은 `Thread.currentThread()`(다른 carrier일 수 있음), 1,000개가 쓴 서로 다른 carrier 수 ≤ 프로세서 수 | 6 |
| V18 | `PinningDemo` | 단일 파일 실행(`java PinningDemo.java`)으로 JDK 21·25: `synchronized` 안에서 500 ms 자는 virtual thread 40개. 21은 코어 수만큼씩 묶여 길고 25는 약 500 ms. `common`에 의존하지 않고 21 문법만 쓴다 | 6 |
| V19 | `SupplierOverload` | 요청 200, cobaltLimited(10, 50 ms): 제한 없음 = 거절 다수·최대 동시 10, `Semaphore(10)` = 거절 0·약 1,000 ms, `tryAcquire(300 ms)` = 일부 성공·나머지 빠른 포기. 모드별 성공/거절/포기 수 | 7 |
| V20 | `ThreadLocalCache` | 작업 1,000개, `ThreadLocal.withInitial` 실행 횟수: 고정 풀 10은 최대 10회, virtual thread는 1,000회 | 7 |
| V21 | `ScopedStayPage ok` (JDK 27) | 약 400 ms, 최저가 12900. 결과 타입이 서로 다른 subtask 다섯 개를 기본 `open()`으로 연다 | 8 |
| V22 | `ScopedStayPage birch-down` (27) | 약 100 ms에 `ExecutionException`(cause `SupplierException`). aurora·cobalt는 `interrupted=1, completed=0`. 스코프가 끝난 뒤 계속 도는 작업 없음 | 8 |
| V23 | `ScopePolicies first` (27) | `anySuccessfulOrThrow()`: 약 150 ms에 aurora, 나머지 둘 interrupted | 8 |
| V24 | `ScopePolicies deadline` (27) | 기본 정책 + 300 ms 타임아웃: `ExecutionException`, cause `CancelledByTimeoutException`. `QuotesSoFar` + 300 ms: aurora·birch, 최저가 13900 | 8 |
| V25 | `ScopedStayPage25` (JDK 25) | 같은 성공·실패: 실패는 `StructuredTaskScope.FailedException`, 타임아웃은 `TimeoutException` | 8 |
| V26 | `TraceContext` (27) | `ScopedValue`가 `scope.fork` 자식에서 보이고, `newVirtualThreadPerTaskExecutor().submit`에서는 `isBound()=false` | 8 |
| V27 | `SuspendingStayPage` | (a) 그냥 차례로 부르면 약 1,000 ms (b) `coroutineScope`+`async` 약 400 ms (c) 스레드 이름: `runBlocking`의 main 하나에서 전부 돎 | 9 |
| V28 | `BlockingDispatchers` | `Thread.sleep(200)` 작업 300개의 최대 동시 실행: `Default` = 코어 수, `IO` = 64(코어가 더 많으면 코어 수), `IO.limitedParallelism(100)` = 100, virtual thread executor의 디스패처 = 300 | 9, 14 |
| V29 | `RunBlockingStarvation` | `Dispatchers.Default`에서 코어 수만큼 중첩 `runBlocking` → 진전 없음, 감시자가 5초 뒤 종료. `suspend` + `coroutineScope` 버전은 곧 끝남 | 9 |
| V30 | `Timeouts` | `withTimeout(100 ms)` 안의 `Thread.sleep(500)`: 약 500 ms 뒤 예외 없이 `done`. `runInterruptible(Dispatchers.IO)`: 약 100 ms에 `TimeoutCancellationException`. `delay`: 약 100 ms | 10 |
| V31 | `SwallowedCancellation` | 취소된 코루틴에서 `runCatching { … }.getOrElse { 0 }` 뒤 `saved price 0` 출력. 고친 버전은 저장하지 않음. `while(true)`+`catch (e: Exception)` 반복 변형은 넣지 않는다 | 10 |
| V32 | `FailurePropagation` | (a) `coroutineScope`: birch 실패가 형제를 취소하고 호출자에게 던져짐 (b) `supervisorScope`: 형제가 끝까지 감, `await()`가 던짐 (c) `launch { withTimeout(10 ms) { delay(1 s) } }`: 부모는 정상 종료 | 10 |
| V33 | `FailurePropagation join` | **[§8 ③]** `SupervisorJob` 스코프에서 실패한 `Job`에 `join()`·`joinAll()`: 던지는지, 뒤의 `isCancelled`·`isCompleted` 값. 비교로 실패한 `Deferred.await()` | 10 |
| V34 | `BestEffortQuotes` | 300 ms: aurora·birch, 최저가 13900, cobalt 취소됨. birchDown이면 aurora만 | 10 |
| V35 | `QuoteStream` | `channelFlow`로 도착 순서대로 aurora→birch→cobalt(시각 포함), 수집자를 두 번 붙이면 작업도 두 번 실행(cold), `first()`면 약 150 ms에 끝나고 나머지 취소 | 11 |
| V36 | `PriceWatch` | `StateFlow`: 빠른 갱신 10개 중 느린 수집자가 일부만 보고 마지막 값은 봄. `Channel(4)`: 버퍼가 차면 `send`가 멈추는 시각, 모든 값 전달 | 11 |
| V37 | `SharedStateGates` | 증가 연산 사이에 suspend: `limitedParallelism(1)`은 갱신 유실, `Mutex`는 정확. `Mutex` 재진입은 `withTimeoutOrNull`로 null. 코루틴 `Semaphore(10)`로 cobalt 최대 동시 10 | 11 |
| V38 | `VirtualThreadProbe` | `server.tomcat.threads.max=10`, 동시 `GET /stays/h-42` 50개: 끔 = 약 2,000 ms, 켬 = 약 400 ms대. 처리 스레드의 `isVirtual`과 이름 | 12 |
| V39 | `PoolProbe` | 풀 5·`connection-timeout=250`, 방 100개, 동시 예약 40: `bookHoldingConnection`(400 ms 호출을 쥔 채)은 `BUSY` 다수, 호출을 밖으로 뺀 `book`은 40 모두 성공 | 12 |
| V40 | `LastRoomProbe` | 방 1개, 여러 라운드 동시 예약: `bookSynchronized`의 초과 판매 라운드 수 > 0(안 나오면 커밋을 늦추는 `TransactionSynchronization.beforeCommit` 대기로 드러냄, 그 사실을 표시), `book`은 0 | 12 |
| V41 | `SuspendTransactionProbe` | **[§8 ①]** `@Transactional suspend fun`이 insert → `delay(200)` → 예외. 기록할 것: 함수 안 두 지점의 `TransactionSynchronizationManager.isActualTransactionActive()`와 스레드 이름, delay 중 다른 커넥션에서 행이 보이는지, 예외 뒤 행이 남았는지, `org.springframework.transaction` TRACE 로그의 begin/commit/rollback 순서. "본문 전에 커밋", "첫 suspension에서 커밋", "정상 롤백"을 서로 구별할 수 있어야 한다. 대조군: 블로킹 `@Transactional fun` | 12 |
| V42 | `ConcurrencyLimitProbe` | virtual thread 200개가 `cobaltQuote` 호출(게이트웨이의 가짜는 `cobaltLimited(10, 50 ms)`): `maxConcurrent=10`, 거절 0 | 12 |
| V43 | `BestEffortQuotesTest` | `runTest`에서 가상 시간 300 ms, 실제 경과는 훨씬 짧음, 통과 | 13 |
| V44 | `InventoryLincheckTest` | `RacyInventory`에서 Lincheck 4.0이 출력한 인터리빙, `AtomicInventory`는 통과. 4.0이 JDK 25에서 돌지 않으면 지원되는 툴체인으로 돌리고 그 버전을 적는다 | 13 |
| V45 | `StuckService lock` | virtual thread 1,000개가 `ReentrantLock` 하나를 기다림: `Thread.print`에는 기다리는 virtual thread가 없고, `Thread.dump_to_file -format=json`에는 있음(개수 + 항목 하나 발췌). JDK 25와 27에서 각각 떠서 락 정보 차이를 확인. `Thread.vthread_scheduler` 출력 | 13 |
| V46 | `StuckService pinned` | virtual thread가 클래스 초기화 블록 안에서 100 ms 잠: JFR `jdk.VirtualThreadPinned` 이벤트의 `jfr print` 발췌 | 13 |
| V47 | `StuckCoroutines` | 끝나지 않는 `await`에 멈춘 코루틴: 스레드 덤프에는 없고 `DebugProbes.dumpCoroutines()`에는 이름(`CoroutineName`)·상태와 함께 나옴 | 13 |

8장 정책 메모: 결과 타입이 서로 다른 fan-out은 27의 `StructuredTaskScope.<Object>open()`이고 모두 성공하거나 첫 실패에 던진다(V22). 견적만 모을 때 `allSuccessfulOrThrow()`의 `List<Quote>`를 쓴다는 점은 V24 옆 산문·짧은 발췌로 보여 준다.

**시간 수치 규칙:** 캡처의 시간은 "one run on one laptop"으로 이름 붙이고 자릿수와 모양만 말한다. 배수("50x faster") 주장, 도구 간 순위 주장은 하지 않는다. 문헌 수치는 출처·버전·분모와 함께만 쓴다.

### 실행 결과 (2026-12-25, 정본)

동반 코드를 모두 만들고 돌렸다. **`example/`의 파일과 `example/captures/`가 이 계획의 다른 어떤 서술보다 우선한다.** 발췌는 파일에서 복사하고, 출력과 수치는 캡처에서 복사한다. 캡처 첫 줄의 실행 명령은 책에 싣지 않는다(독자에게 다운로드를 약속하지 않으므로 "run it" 류의 지시도 하지 않는다. "When we run it, …"처럼 결과를 보여 준다). 기대와 달랐거나 새로 정해진 것:

- 캡처가 둘로 나뉜 것: V05a/b(plain/volatile), V08a/b(opposite/ordered), V12a/b(all/deadline), V24a/b(`ScopePolicies all`/`deadline`), V45a/b(JDK 25/27).
- V4: 100,000라운드에 이중 예약 2건, 세 번 모두. "드물다"는 점이 본문의 요점이다. V6의 racy 대조는 3건.
- V11: 호출자가 158 ms에 떠난다(birch는 100 ms에 실패했지만 aurora의 `get()`이 먼저라 늦게 본다).
- V13: 마지막 줄은 virtual thread에서 시작한 parallel stream이 common pool worker를 쓴다는 뜻이다.
- V19: 제한 없음 ok=10·rejected=190, 세마포어 ok=200·1088 ms, 300 ms 인내 ok=60·gaveUp=140·324 ms.
- V24b: 기본 정책의 타임아웃은 `ExecutionException`이며 cause가 `StructuredTaskScope$CancelledByTimeoutException`.
- V33 (§8 ③ 해소): `join()`·`joinAll()`은 실패한 `Job`에도 던지지 않고 정상 반환한다. `isCompleted=true isCancelled=true`. `Deferred.join()`도 던지지 않고 `await()`만 던진다.
- V36: `StateFlow` 독자는 값 11개 중 4개만 보고 마지막 값은 본다. `Channel(4)`는 여섯 번째 `send`부터 기다린다.
- V37: `limitedParallelism(1)`은 1000 중 9. `Mutex`는 1000.
- V38: 끔 2072 ms, 켬 423 ms. 스레드 이름은 `http-nio-…-exec-2`와 `tomcat-handler-1`.
- V39: 트랜잭션 안 원격 호출은 booked=5·busy=35, 밖이면 booked=40·busy=0.
- V40: 손님 8명·2,000라운드에서 `@Synchronized`+`@Transactional` 4라운드 초과 판매, 조건부 갱신 0. 커밋을 인위로 늦추지 않았다.
- **V41 (§8 ① 해소): `@Transactional suspend fun` + JDBC(`JdbcTransactionManager`)는 본문이 시작되기도 전에 커밋한다.** 본문 안에서 transaction active=false, 예외 뒤에도 행이 남는다. Spring Boot 4.2.1·Spring Framework 7.1·H2에서의 관찰이라고 밝힌다. reactive 트랜잭션 매니저(R2DBC)는 시험하지 않았다.
- V44: Lincheck 4.0은 JDK 25에서 돈다. 패키지는 `org.jetbrains.lincheck.datastructures`(`ModelCheckingOptions`, `@Operation`), 실패는 `org.jetbrains.lincheck.LincheckAssertionError`.
- V45: 두 JDK의 JSON 덤프 모두 `parkBlocker`에 락과 소유 스레드 id를 담는다(25는 문자열, 27은 숫자). `Thread.print`에는 virtual thread가 0개.
- V46: `pinnedReason`이 `<clinit> on stack`으로 나온다.
- V47: 코루틴 이름은 `-Dkotlinx.coroutines.debug`를 켜야 덤프에 나온다(없으면 `StandaloneCoroutine{Active}`만 보인다).
- `coroutines` 공유 파일: 가짜 공급자 클래스는 `FakeSuspendingSupplier`(필드 `started`, `completed`, `canceled`), `SuspendingServices`에 `aurora`·`birch`·`cobalt`·`birchDown`·`suppliers`. 출력 도우미 `timed(label) { … }`.
- `spring-app`: `StayPageService.load`(블로킹)와 `loadSuspending`(`coroutineScope` + `runInterruptible(Dispatchers.IO)`). `SupplierGateway`가 `@ConcurrencyLimit(10)`. Kotlin 2.5.0은 Gradle 플러그인이 요구해 Boot의 2.4.21보다 높은 쪽으로 정해진다.
- 테스트 도우미 `withApp`, `atOnce`, `probe`는 `spring-app/src/test`에 있고 책에서는 설명하지 않는다.
- 기계는 10코어(M2 Pro)다. `Default`의 10과 cobalt 한도 10이 우연히 같으니 헷갈리지 않게 쓴다.

### 불변식

- 도구를 바꿔도 stay page의 뜻은 같다: 세 견적 모두 성공 → 전체 페이지. "하나 실패하면 전체 실패"(all-or-nothing)와 "제때 온 것만"(best effort)은 **제품 결정**이며 장마다 어느 쪽인지 밝힌다. 4·5(a)·8장 앞부분·9장은 all-or-nothing, 5(b)·8장 `QuotesSoFar`·10장 `bestEffortQuotes`는 best effort. 예약은 언제나 all-or-nothing.
- 원격 호출 중에는 락도 DB 커넥션도 쥐지 않는다.
- 마지막 방의 최종 권위는 DB의 조건부 갱신이다(12장). 2~3장의 메모리 재고는 한 프로세스 안의 교육용이며 3장 끝에서 그 한계를 한 문장으로 밝힌다.
- 책에 싣는 코드는 관련 발췌만. 한 블록 30줄 이하, 장마다 코드와 출력 합쳐 60~90줄. 발췌 첫 줄 주석에 파일명(`// ScopedStayPage.java`), 생략은 `// ...`.
- 같은 예제를 Java와 Kotlin 둘 다로 싣지 않는다. 1~8장 Java, 9~12장 Kotlin, 13장은 대상의 언어, 14장은 짧은 조각만.

### 여러 장이 다루는 사실

주 담당 장만 설명하고 근거를 댄다. 다른 장은 한 문장으로 결론만 쓰고 담당 장을 가리킨다.

| 사실 | 주 담당 | 언급하는 장 |
|---|---|---|
| Little's law, throughput 대 latency | 1장 | 6, 7, 12, 14 |
| race condition / data race, happens-before, `volatile` | 2장 | 3, 4, 11, 13 |
| `synchronized` 대 `ReentrantLock` 선택(JEP 491 권고) | 3장 | 6 |
| 교착의 구조와 락 순서 | 3장 | 9, 13 |
| 풀 크기 식, 큐와 거절, `close()` | 4장 | 6, 7 |
| "주인 없는 작업"(새는 fan-out) | 4장이 문제 제시, 8장이 해결 | 5, 9 |
| common pool과 기본 executor(JDK 25 변경), `cancel(true)` 비대칭 | 5장 | 6, 8 |
| virtual thread 정의·적합 조건·"never pool" | 6장 | 7, 9, 12, 14 |
| pinning의 역사와 남은 경우, Netflix 사례 | 6장 | 12, 13 |
| HikariCP 스핀 문제(7.0.2 → 7.1.0) | 7장 | 12 |
| `Semaphore`, DB 풀 앞의 세마포어 논쟁, ThreadLocal 캐시 | 7장 | 11, 12 |
| STS 버전 차이와 final 일정 | 8장 (+ 부록 A) | 14 |
| `ScopedValue` 상속 규칙 | 8장 | 12 |
| 디스패처 한도(64, 탄력성), `runBlocking` 고갈 | 9장 | 10, 12, 14 |
| 코루틴 취소·타임아웃·`runCatching` | 10장 | 11, 12, 13 |
| 커넥션 풀 크기, 락과 커밋 순서, `@Transactional suspend` | 12장 | 14 |
| Spring Boot #51463 (open, 원인 미확정) | 12장 | 13(진단 관점 한 문장), 14 |
| 스레드 덤프 명령, JFR, DebugProbes | 13장 | 3(교착 출력만), 6, 12 |
| KEEP note 0011 측정, VT 대 coroutines | 14장 | 9(블로킹용 디스패처로만) |
| Brzeziński 2026(VT 대 WebFlux) | 14장 | 없음 |

레퍼런스 §0.2의 "쓰지 말 것" 31개는 모든 장에 적용된다. 특히 JDK 26의 STS 예외 동작은 확인하지 않았으므로 25와 27만 말한다(§8 ②).

### 저술 묶음 제안 (병렬 4명)

| 묶음 | 장 | 합계 |
|---|---|---|
| A | 1~4장 | 9,800 words |
| B | 5~8장 + 부록 A | 10,200 words + 부록 |
| C | 9~11장 | 7,500 words |
| D | 12~14장 + 부록 B | 7,700 words + 부록 |

부록 C(용어집)와 서문·에필로그는 editor가 통합 원고를 보고 쓴다.

## 챕터 목록

### 1장. Where Does the Second Go?
- **핵심 질문:** 우리 서비스는 왜 느리고, 동시성은 그중 무엇을 고칠 수 있는가?
- **주요 내용:**
  - Nightjar의 stay page와 V1: 1초 대부분이 CPU가 아니라 기다림이다. concurrency와 parallelism의 구분
  - 고칠 수 있는 두 가지: 한 요청의 latency(나눠서 동시에 묻기)와 서버의 throughput(더 많은 요청이 동시에 기다리게 하기). 서로 다른 목표다
  - Little's law를 V2로 직접 세기: 일꾼 10명, 100 ms면 초당 100건. 평균끼리의 관계라 p99는 말해 주지 않는다. Little 2011 인용 1개
  - Amdahl의 직감: 순차 비율 5%면 상한 20배(Gunther 2008 식). USL은 한 문장으로만
  - 기다림(I/O)과 CPU 작업의 구분, 그리고 동시성의 값: 공유 상태, 한도, 실패, 취소. 이 책이 답할 네 가지 질문 — What waits? What's shared? What's scarce? Who cleans up?
- **독자가 얻는 것:** 느린 요청을 보고 "나눌 일인가, 더 받을 일인가, 고칠 수 없는 일인가"를 가른다.
- **전제·인계:** (없음) → Nightjar 도메인과 다섯 호출의 수, latency·throughput·Little's law, 대기 대 CPU 작업, 네 가지 질문. V2의 `ExecutorService`는 "ten workers"로만 부르고 4장에 맡긴다
- **그림:** 순차 대 동시 타임라인(mermaid gantt, Figure 1)
- **오프닝 기법:** 상황 가정 (독자가 느린 호텔 페이지를 넘겨받는다)
- **클로징 기법:** 열린 질문 — 페이지를 나눴더니 방 하나가 두 번 팔렸다면?
- **스캐폴드 유형:** 개념 도입형
- **예상 분량:** 2,200 words

### 2장. Two Guests, One Room
- **핵심 질문:** 한 줄씩 보면 멀쩡한 코드가 왜 두 스레드에서 틀리는가?
- **주요 내용:**
  - check-then-act: `RacyInventory.book()`의 두 줄을 종이에 놓고 순서를 바꿔 보기, V3로 확정하고 V4로 "가끔"을 체험
  - `rooms--`도 읽기·계산·쓰기 셋이다. 원자성 문제와 가시성 문제의 구분
  - 가시성과 순서: V5, `x = 1; ready = true` 예제. "메모리로 flush"가 아니라 happens-before로 생각하기
  - 외울 happens-before는 다섯 개면 된다: 같은 스레드의 순서, unlock→lock, volatile write→read, `start()`, `join()`. 그리고 executor에 제출·`Future.get()`과 동시성 컬렉션이 같은 보장을 준다. `sleep`은 아무것도 보장하지 않는다
  - 안전한 기본값: 공유하지 않기, 불변 객체와 `final` 필드(record), 안전한 공개
- **독자가 얻는 것:** 코드 리뷰에서 공유 가변 상태와 check-then-act를 찾아내고, `volatile`이 고치는 것과 못 고치는 것을 구분한다.
- **전제·인계:** 1장의 Nightjar·네 가지 질문 → race condition, data race, atomicity, visibility, happens-before, `volatile`, immutability. `RoomInventory`와 `RacyInventory`
- **그림:** 두 스레드 인터리빙(mermaid sequence, Figure 1)
- **오프닝 기법:** 인용·일화 — HN의 2월 30일 과금 로그(작성자가 원인을 확신하지 않았음을 유지)
- **클로징 기법:** 연습 과제 — 자기 서비스의 메서드 하나를 종이 두 줄로 펼쳐 보기
- **스캐폴드 유형:** 문제-해결형
- **예상 분량:** 2,500 words

### 3장. Guarding Shared State
- **핵심 질문:** 락, 원자 변수, 동시성 컬렉션 중 무엇으로 지키고, 지키는 일의 값은 무엇인가?
- **주요 내용:**
  - `synchronized`: 상호 배제와 가시성을 함께 준다. 무엇을 지키는 락인지가 먼저다(락 하나, 불변식 하나). 임계 구역 짧게, 안에서 원격 호출 금지
  - `ReentrantLock`이 필요한 때: `tryLock`, 시간 제한, 중단 가능 대기. JEP 491 권고(실용적인 곳엔 `synchronized`). 공정 락의 처리율 비용은 한 문장
  - 원자 변수와 CAS: `AtomicInventory`, V6. 여러 변수를 함께 지킬 수는 없다. 통계 합계엔 `LongAdder`
  - `ConcurrentHashMap`: 메서드는 원자적이어도 조합은 아니다. V7, `computeIfAbsent`·`merge`, 계산은 짧게
  - 교착: V8, 락 순서 고정. Lu 2008의 교착 31건 중 97%가 자원 둘 이하
  - 고르는 순서: 공유하지 않기 → 불변 → 동시성 컬렉션·원자 변수 → 락. 한 프로세스 밖은 12장
- **독자가 얻는 것:** 지켜야 할 불변식을 말로 쓰고 거기 맞는 가장 단순한 도구를 고른다.
- **전제·인계:** 2장의 race·happens-before·`RacyInventory` → lock, critical section, CAS, compound action, deadlock, lock ordering. `synchronized` 대 `ReentrantLock` 판단
- **그림:** 없음 (비교표 1개: 도구 / 지키는 것 / 못 하는 것)
- **오프닝 기법:** 앞 장 콜백 (아직 두 번 팔리는 그 방)
- **클로징 기법:** 한 문장 규칙으로 여운 (락을 고르기 전에 지킬 문장을 쓴다)
- **스캐폴드 유형:** 비교 대조형
- **예상 분량:** 2,700 words

### 4장. Executors and the Queue You Didn't See
- **핵심 질문:** 스레드 풀은 실제로 무엇을 하고, 크기는 어떻게 정하는가?
- **주요 내용:**
  - 일과 일꾼의 분리: `ExecutorService`, `submit`, `Future.get()`. `ExecutorStayPage`와 V10
  - 풀은 큐다: core·max·queue의 관계, V9. 무제한 큐에서는 max가 효과 없고 문제는 거절 대신 긴 줄로 나타난다. 거절은 신호다
  - 크기: CPU 작업은 코어 수 근처, 기다리는 작업은 `N*(1+WT/ST)`(Goetz 2002)에서 출발해 하류 한도와 함께 측정. 1장의 Little's law와 연결
  - 종료: try-with-resources의 `close()`(JDK 19+)는 끝없이 기다릴 수 있다. interrupt는 부탁이고 `InterruptedException`을 삼키지 않는 법
  - V11: birch가 죽은 뒤에도 cobalt는 계속 돈다. `get()` 순서가 실패를 늦게 보게 한다
  - `ForkJoinPool`은 한 소절: 쪼개지는 CPU 작업과 work stealing. common pool 주의는 5장에
- **독자가 얻는 것:** 이름 있고 한도 있는 풀을 만들고, 줄이 어디에 서는지 말할 수 있다.
- **전제·인계:** 1장 Little's law, 2장 제출의 happens-before → executor, queue, rejection, pool sizing, interruption, "orphaned task"(주인 없는 작업, 이 말로 통일)
- **그림:** 작업이 core→queue→max→reject로 가는 흐름(mermaid flowchart, Figure 1)
- **오프닝 기법:** 정의 뒤집기 (풀은 스레드 묶음이 아니라 일꾼이 몇 붙은 줄이다)
- **클로징 기법:** 풀지 못한 문제를 남기기 — 떠난 호출자, 계속 도는 cobalt
- **스캐폴드 유형:** 문제-해결형
- **예상 분량:** 2,400 words

### 5장. Composing Results with CompletableFuture
- **핵심 질문:** 기다리지 않고 결과를 엮으려면, 그리고 그 코드는 어느 스레드에서 도는가?
- **주요 내용:**
  - `supplyAsync`, `thenCombine`, `thenCompose`, `allOf`: `FutureStayPage`, V12(a). 체크 예외 때문에 생기는 감싸기의 번거로움을 솔직히
  - 어디서 도는가: V13. 기본은 common pool이고 JDK 25부터는 작은 컨테이너에서도 항상 그렇다. 블로킹 호출엔 executor를 넘긴다
  - 실패: `exceptionally`·`handle`, `join()`의 `CompletionException` 대 `get()`의 `ExecutionException`, 아무도 보지 않는 실패
  - 시간: `orTimeout`, `completeOnTimeout`, V12(b). $129가 $139가 되는 교환. 답은 제때 오지만 일은 계속된다
  - `cancel(true)`는 interrupt하지 않는다: V14
  - 지금도 어울리는 곳: 비동기 라이브러리와의 경계, 콜백 API 감싸기. 새 fan-out 코드의 기본은 아니다
- **독자가 얻는 것:** 기존 `CompletableFuture` 코드를 읽고, executor·타임아웃·실패 처리 누락을 찾아낸다.
- **전제·인계:** 4장의 executor·interrupt·orphaned task → future composition, common pool, default executor, completion exception. best effort 대 all-or-nothing의 첫 정의
- **그림:** 없음
- **오프닝 기법:** 수사적 질문 (이 줄은 어느 스레드에서 도는가? 짧은 코드 하나와 함께)
- **클로징 기법:** 도구의 한계를 인정하는 매듭 — 파이프라인은 결과는 이어 주지만 책임은 이어 주지 않는다
- **스캐폴드 유형:** 문제-해결형
- **예상 분량:** 2,200 words

### 6장. Virtual Threads: Cheap Waiting
- **핵심 질문:** virtual thread는 무엇을 싸게 하고 무엇은 그대로 두는가?
- **주요 내용:**
  - 왜 스레드가 비쌌나. 비싼 것은 스레드라는 생각이 아니라 구현이었다(von Behren 2003 인용 1개). `Thread.ofVirtual()`, `Executors.newVirtualThreadPerTaskExecutor()`
  - carrier와 mount/unmount: V17. 기본 병렬도는 프로세서 수, 항상 daemon, 시분할 없음
  - scale, not speed: V15와 V16을 나란히. 맞는 일의 조건 두 개. JEP 444와 Oracle 가이드의 서로 다른 어림값을 둘 다 원문대로
  - 쓰는 법: 작업당 하나, 풀링 금지, 평범한 블로킹 코드. 아래에 비동기 파이프라인이나 parallel stream을 깔면 virtual thread에서 돌지 않는다(V13 되짚기)
  - pinning의 지금: V18의 JDK 21 대 25, 남은 경우(네이티브 프레임, 클래스 로딩·초기화). "nearly all"이지 "all"이 아니다. Netflix 사례는 상자로, Java 21임을 밝힌다
  - 이득이 없던 사례도 한 문단: IBM Liberty(JDK 21, 자가 조정 풀이 분모)
- **독자가 얻는 것:** 자기 서비스가 virtual thread로 이득을 볼지 판단하고, 낡은 조언("`synchronized`를 전부 바꿔라")을 거른다.
- **전제·인계:** 1장 대기 대 CPU, 3장 락 선택, 4장 executor·풀 크기, 5장 common pool → virtual/platform/carrier thread, mount/unmount, pinning
- **그림:** 많은 virtual thread, 적은 carrier, mount/unmount(mermaid, Figure 1)
- **오프닝 기법:** 충격적 수치·사실 — JEP 444의 설명용 비교(200 tasks/s 대 약 10,000 tasks/s, "illustration, not a benchmark" 표시)
- **클로징 기법:** 예측 남기기 — 200개 스레드가 몰래 막아 주던 것이 사라지면 가장 먼저 무엇이 넘치는가? 독자가 한 줄로 적어 보게
- **스캐폴드 유형:** 개념 도입형
- **예상 분량:** 2,700 words

### 7장. The Bottleneck Moves
- **핵심 질문:** 스레드가 더는 한도가 아닐 때, 한도는 어디에 두어야 하는가?
- **주요 내용:**
  - 스레드 풀은 몰래 concurrency limiter였다. V19 첫 모드: cobalt가 거절을 쏟아낸다
  - `Semaphore`로 자원마다 한도: `try/finally`, 자원 하나에 세마포어 하나, 자원 옆에 두기. V19 둘째 모드. rate limit과의 차이
  - 끝없이 기다리지 않기: `tryAcquire(timeout)`과 빠른 포기. V19 셋째 모드. 줄은 1장 법칙대로 메모리와 응답 시간으로 돌아온다
  - DB 풀 앞에 세마포어를 둘 것인가: 두 관점(Oracle 가이드 대 현장), 이 책의 답 — 풀이 이미 한도, 입구 제한은 별개 결정. 실제 풀 설정은 12장
  - 스레드에 매달린 캐시: V20, `ThreadLocal` 캐시가 캐시가 아니게 된다. 공유 불변 객체나 작은 객체 풀로
  - 라이브러리도 살핀다: HikariCP 7.0.2의 yield 스핀과 7.1.0 수정
- **독자가 얻는 것:** virtual thread를 켜기 전에 하류 자원 목록과 각각의 한도를 적는다.
- **전제·인계:** 1장 Little's law, 4장 큐·거절, 6장 전부 → concurrency limit, semaphore, load shedding, "limit the resource, not the threads"
- **그림:** 한도가 스레드 풀에서 자원 앞으로 옮겨 가는 전후(mermaid, Figure 1)
- **오프닝 기법:** 인용·일화 — XcrigX의 HikariCP PR #2055 관찰("this throttling goes away" 원문)
- **클로징 기법:** 전후 그림으로 닫기 — 같은 줄, 다른 자리
- **스캐폴드 유형:** 사례 분석형
- **예상 분량:** 2,200 words

### 8장. Structured Concurrency and Scoped Values
- **핵심 질문:** 나눈 작업의 실패·취소·시간을 누가 책임지는가?
- **주요 내용:**
  - 규칙 하나: 작업이 시작된 블록에서 끝난다. 4장의 orphaned task를 되짚고 V11과 V22를 나란히
  - `StructuredTaskScope` 첫 코드(JDK 27): `open()`, `fork`, `join`, `Subtask.get()`. `join()` 전에 `get()` 금지. V21
  - 정책 고르기: 기본(모두 성공 또는 첫 실패), `allSuccessfulOrThrow()`의 `List`, `anySuccessfulOrThrow()`(V23), 스코프마다 새 joiner
  - 시간: `open(cf -> cf.withTimeout(…))`(반환값을 버리는 실수), V24, `QuotesSoFar`로 best effort. 취소는 interrupt이므로 subtask가 반응해야 한다
  - `### If You're on JDK 25`: 바뀐 것만 짧은 표와 V25. 버전 상태는 "scheduled to be final in JDK 28" 한 단락, 자세한 표는 부록 A
  - Scoped values(JDK 25 final): 요청 id를 인자 없이 넘기기, V26. `ThreadLocal`과의 차이, executor로 넘긴 작업에는 이어지지 않음
  - 언제 쓰지 않나: 요청보다 오래 사는 일, 하나의 호출, CPU 분할
- **독자가 얻는 것:** fan-out을 스코프로 쓰고, 실패 정책을 joiner로 고르고, 자기 JDK에 맞는 형태로 옮긴다.
- **전제·인계:** 4장 interrupt·orphaned task, 5장 best effort 대 all-or-nothing, 6장 virtual thread → structured concurrency, scope, subtask, joiner, scoped value, "failure and cancellation have a parent"
- **그림:** 스코프 트리와 취소 전파(mermaid, Figure 1)
- **오프닝 기법:** 정의 뒤집기 — 우리가 매일 쓰는 메서드 호출은 이미 구조적이다. Smith 2018의 "go statements are a form of goto statement" 원문으로 이어 간다. 용어의 기원은 "According to the JEP"
- **클로징 기법:** 다른 언어로 넘기는 한 문장 — 이 장의 규칙에서 "thread"를 지우면 Kotlin의 기본값이 된다
- **스캐폴드 유형:** 개념 도입형
- **예상 분량:** 3,100 words

### 9장. Coroutines: Suspending Instead of Blocking
- **핵심 질문:** 코루틴은 어떻게 스레드를 붙잡지 않고 기다리며, 블로킹 코드를 만나면 어떻게 되는가?
- **주요 내용:**
  - `suspend`는 멈출 수 있다는 표시다. 스레드를 놓는 것이고, 붙인다고 논블로킹이 되지 않는다. 기본은 순차: V27(a)
  - `coroutineScope` + `async`로 같은 페이지: V27(b)(c). 8장의 규칙이 라이브러리의 기본값. `launch` 대 `async`, `GlobalScope`를 피하는 이유, `runBlocking`은 경계에서만
  - 디스패처: `Default`(CPU), `IO`(블로킹), `limitedParallelism`. V28의 64·100·300. `IO`의 탄력성
  - 블로킹 호출 넣기: `withContext(Dispatchers.IO)`, 자원마다 이름 붙인 `limitedParallelism` view, 또는 virtual thread 디스패처(닫아야 한다). 어느 쪽이 빠른지는 14장
  - `runBlocking` 고갈: V29. Brockbernd 2024의 55건 중 11건이 이 계열
- **독자가 얻는 것:** 블로킹 API와 suspending API를 구별하고, 블로킹 호출을 알맞은 디스패처로 옮긴다.
- **전제·인계:** 6장 virtual thread, 7장 자원 한도, 8장 구조 규칙 → suspension, coroutine scope, `Job`, `async`/`launch`, dispatcher, `runBlocking` 경계
- **그림:** 한 스레드 위에서 번갈아 도는 두 코루틴(mermaid sequence, Figure 1)
- **오프닝 기법:** 수사적 질문 (기다리는 동안 스레드가 꼭 거기 서 있어야 하나?)
- **클로징 기법:** 실험 제안 — 자기 프로젝트의 suspending function 하나에서 스레드 이름을 찍어 보기
- **스캐폴드 유형:** 개념 도입형
- **예상 분량:** 2,800 words

### 10장. Cancellation, Timeouts, and Errors in Coroutines
- **핵심 질문:** 왜 취소한 작업이 계속 돌고, 실패가 조용히 사라지는가?
- **주요 내용:**
  - 취소는 협조다: suspension point, `ensureActive()`, `isActive`. CPU 루프의 `yield()` 한 문장
  - `withTimeout`이 제때 끝내지 못하는 경우: V30. 블로킹이면 `runInterruptible`. 타임아웃을 오류로 다루려면 `withTimeoutOrNull(…) ?: throw …`
  - 삼켜진 취소: V31. 공식 가이드의 "rethrow"와 관리자의 구분(`ensureActive()` 대 `emit`에서의 rethrow)을 함께. 초보자의 기본값: suspend 호출을 `runCatching`이나 넓은 `catch`로 감싸지 말고 예상한 예외만 잡기
  - 실패의 방향: V32. `coroutineScope` 대 `supervisorScope`, `launch` 대 `async`, `CoroutineExceptionHandler`는 루트의 마지막 기록 수단
  - `join()`과 `await()`의 차이: V33이 보인 대로만 쓴다
  - 정리 코드: `finally`와 `withContext(NonCancellable)`(1.11.0). `bestEffortQuotes`로 묶기: V34
- **독자가 얻는 것:** 코루틴 코드 리뷰에서 취소·타임아웃·예외 함정을 찾고, 실패 정책을 코드로 드러낸다.
- **전제·인계:** 5장 best effort, 8장 취소와 부모, 9장 전부 → cooperative cancellation, `CancellationException`, supervisor, `bestEffortQuotes`
- **그림:** 실패가 위로, 취소가 아래로 가는 `Job` 트리(mermaid, Figure 1)
- **오프닝 기법:** 실패 장면 — 취소한 요청이 DB에 0을 썼다(kotlinx.coroutines #1814에서 가져온 상황임을 밝히고 Nightjar의 가격으로 옮긴다)
- **클로징 기법:** 리뷰 질문 하나로 닫기 — "Who finds out if this is canceled?"
- **스캐폴드 유형:** 문제-해결형
- **예상 분량:** 2,600 words

### 11장. Flow, Channels, and Shared State
- **핵심 질문:** 답이 하나가 아니라 여러 번 올 때, 그리고 코루틴끼리 상태를 나눌 때 무엇을 쓰는가?
- **주요 내용:**
  - `Flow`는 요청받을 때 도는 값의 흐름: cold, 수집할 때마다 다시 실행. `channelFlow`로 견적을 도착하는 대로 보여 주기: V35. 수집을 그만두면 위쪽도 취소
  - 상태와 이벤트: `StateFlow`는 최신 값 보관함이지 이벤트 큐가 아니다. V36
  - `Channel`: 한 번 받고 사라지는 전달, 버퍼와 backpressure. 언제 `Flow`로 충분한가. 채널도 안전 보증은 아니다(Tu 2019, Go 사례 한 문장)
  - 코루틴의 공유 상태: `Mutex`(재진입 안 됨), `limitedParallelism(1)`은 mutex가 아님, 코루틴 `Semaphore`로 cobalt 한도: V37. 먼저 나누지 않기(각자 결과를 반환해 합치기)
- **독자가 얻는 것:** `suspend` 함수, `Flow`, `StateFlow`, `Channel`, `Mutex` 중 필요한 가장 단순한 것을 고른다.
- **전제·인계:** 2장 race, 7장 concurrency limit, 9·10장 → cold flow, state flow, channel, backpressure, `Mutex`
- **그림:** 없음 (선택표 1개: 필요 / 쓸 것 / 피할 오해)
- **오프닝 기법:** 상황 가정 (cobalt를 기다리지 말고 aurora 가격부터 보여 달라는 요청)
- **클로징 기법:** 쓰지 않을 때 말하기 — 값 하나면 그냥 suspending function
- **스캐폴드 유형:** 비교 대조형
- **예상 분량:** 2,100 words

### 12장. Concurrency in a Spring Boot Service
- **핵심 질문:** 진짜 요청, 커넥션 풀, 트랜잭션을 만나면 무엇이 달라지는가?
- **주요 내용:**
  - `spring.threads.virtual.enabled`가 바꾸는 것과 바꾸지 않는 것: V38. 스레드 풀 설정이 무효가 됨, daemon과 `keep-alive`, `SimpleAsyncTaskExecutor`의 `concurrency-limit`
  - 켜기 전에 볼 것: JDK 24+ 권고, CPU가 적은 컨테이너, #51463은 "open, root cause not confirmed as of December 2026"으로. 켠 뒤 되돌리는 스위치로 다루기
  - 커넥션은 희소 자원: V39. 트랜잭션 안에서 원격 호출 금지. 작은 풀에서 시작(`(core_count * 2) + effective_spindle_count`는 출발점), `connectionTimeout`, 커넥션 하나를 쥔 채 둘째를 요청하지 않기
  - 마지막 방, 최종판: `synchronized` + `@Transactional`은 락이 커밋보다 먼저 풀린다. V40. 조건부 갱신이 여러 인스턴스에서도 맞다
  - `@ConcurrencyLimit`: V42
  - 코루틴 컨트롤러와 JDBC: 블로킹 호출은 `withContext`로. `@Transactional suspend fun`은 V41이 보인 것만 쓴다. 안전한 모양은 블로킹 `@Transactional` 함수를 통째로 디스패처에 보내기. 로그의 요청 id는 `MDCContext` 또는 `PropagationContextElement` 한 문단
- **독자가 얻는 것:** virtual thread를 켜는 변경의 점검 목록과, 커넥션·트랜잭션 경계를 지키는 서비스 코드를 갖는다.
- **전제·인계:** 3장 락의 한계, 6·7장, 9장 디스패처, 10장 취소 → 요청·커넥션·트랜잭션 경계, 앱의 고친 상태. `Naive…` 클래스는 비교용으로만 남는다
- **그림:** 락 해제와 커밋 사이의 틈(mermaid sequence, Figure 1)
- **오프닝 기법:** 실패 장면 — #51463: CPU 약 0.13%인데 멈춘 서비스. "DB 정상, TCP 연결됨" 세부는 원문 확인 전에는 쓰지 않는다. 원인을 단정하지 않는다
- **클로징 기법:** 한 줄 사후 분석 — 이 장의 실패 셋을 "무엇을 쥔 채 기다렸나"로 한 줄씩 다시 쓰기
- **스캐폴드 유형:** 사례 분석형
- **예상 분량:** 2,900 words

### 13장. Testing It and Seeing It
- **핵심 질문:** 가끔만 틀리는 코드를 어떻게 시험하고, 멈춘 서비스에서 무엇을 보는가?
- **주요 내용:**
  - 시험 순서: 공유 상태를 작은 클래스로 떼어 내기 → 순서를 latch·barrier로 강제(2장 V3) → 도구로 탐색. `Thread.sleep()` 시험이 흔들리는 이유, Awaitility, Camel PR 사례 한 단락. JUnit 병렬 실행은 동시성 시험이 아니다
  - Lincheck 4.0: V44 읽는 법. jcstress는 언제 필요한지 한 문단
  - `runTest`와 가상 시간: V43. 디스패처 주입, 실제 `Dispatchers.IO`는 가상 시간을 쓰지 않음
  - 멈췄을 때: 증상별 첫 명령. `Thread.print`에 없는 virtual thread, `Thread.dump_to_file -format=json`: V45. 교착 탐지의 한계
  - 느리지만 멈추지 않을 때: JFR `jdk.VirtualThreadPinned`(V46), async-profiler wall 모드, 그리고 하류 풀 대기 시간 보기
  - 멈춘 코루틴: V47, 코루틴에 이름 붙이기, debug probe 비용
- **독자가 얻는 것:** 결정적인 동시성 테스트를 쓰고, 멈춘 JVM에서 첫 5분에 실행할 명령을 안다.
- **전제·인계:** 2장 `RacyInventory`, 3장 교착 덤프, 6장 carrier·pinning, 10장 `bestEffortQuotes`, 12장 앱 → virtual time, model checking, thread dump 종류별 차이
- **그림:** 증상에서 명령으로 가는 진단 흐름(mermaid flowchart, Figure 1)
- **오프닝 기법:** 충격적 수치·사실 — Lu 2008: 조사한 105건 중 92%가 메모리 접근 4개 이하의 순서만 강제하면 반드시 나타났다(C/C++ 애플리케이션 버그임을 밝힘)
- **클로징 기법:** 벽에 붙일 카드 — 명령 네 줄
- **스캐폴드 유형:** 문제-해결형
- **예상 분량:** 2,600 words

### 14장. Choosing Well
- **핵심 질문:** 다음 기능을 맡았을 때 무엇을 고르고, 언제 마음을 바꾸는가?
- **주요 내용:**
  - 1장의 네 가지 질문을 결정 절차로: 기다림인가 CPU인가 → 공유 상태가 있나 → 희소 자원의 한도는 → 실패·취소의 부모는
  - virtual threads와 coroutines 비교: 블로킹 API가 많은 Java 서비스, suspending 라이브러리와 스트림이 많은 Kotlin 서비스, 둘이 섞인 서비스. 취소 방식(interrupt 대 협조), API 색깔, 도구 성숙도. 승자가 아니라 조건으로
  - 증거의 자리: KEEP note 0011(블로킹 코드는 측정하지 않음, 연구 노트), Brzeziński 2026(플랫폼 스레드 기준선 없음, 단일 엔드포인트), 이름 있는 회사의 검증된 실서비스 처리율 수치는 찾지 못함. WebFlux가 맞는 곳도 한 문단
  - 함께 쓰기: 코루틴 안의 블로킹 호출용 virtual thread 디스패처(V28), 섞지 말아야 할 곳
  - 적용: Nightjar의 새 요구 세 개(가격 알림, 월말 정산 CPU 작업, 넷째 공급자)를 절차로 풀기. 코드 없이 결정과 이유만
  - 바뀔 것들: JDK 28(2027-03-09 예정)의 structured concurrency, 다시 볼 신호. 책 전체의 닫는 매듭: 잘 기다리기
- **독자가 얻는 것:** 이유를 말할 수 있는 선택과, 그 선택을 다시 볼 조건.
- **전제·인계:** 전 장 → (없음. 부록 B가 표로 압축)
- **그림:** 결정 흐름(mermaid flowchart, Figure 1). 부록 B의 표와 같은 내용을 되풀이하지 않는다
- **오프닝 기법:** 앞 장 콜백 — 1장의 stay page로 돌아가 그동안의 버전을 한 줄로 세우기
- **클로징 기법:** 닫는 매듭 — "그 1초는 어디로 갔나"에 답하며 여정 회수
- **스캐폴드 유형:** 종합 정리형
- **예상 분량:** 2,200 words

## 부속 (장 분량 밖)

- **Preface** (editor, 약 500 words): 누구를 위한 책인지, 다섯 부의 흐름, 기준 버전, 발췌는 실제로 실행한 프로그램에서 가져왔다는 한 문장(공개 링크·다운로드 약속 없음), 시간 수치는 한 노트북의 한 번 실행이라는 고지.
- **Appendix A. Version Map** (묶음 B, 산문 약 350 words + 표): JDK 21·24·25·26·27·28 차이표(레퍼런스 §0.1에서 이 책이 쓰는 행만), STS API 25↔27 대응표, 라이브러리 버전표와 주의 플래그. 28 열은 "planned" 표시.
- **Appendix B. Decision Cheat Sheet** (묶음 D, 산문 약 250 words + 표): 상황→도구, 자원→한도 수단, 증상→명령, 흔한 오해→사실 네 표. 새 주장은 넣지 않는다.
- **Appendix C. Glossary** (editor, 약 600 words): 25개 안팎. 각 장의 "인계" 용어에서 뽑고 한 문장 정의 + 정의한 장. 분량이 넘치면 가장 먼저 줄인다.
- **Epilogue:** 두지 않는다. 14장이 닫는 매듭을 맡는다.
- **References:** 레퍼런스 §7에서 본문이 실제로 인용한 것만, 원장의 확인 등급 그대로.

## 레퍼런스의 한계와 처리

- §8의 네 항목 가운데 ①은 V41, ③은 V33이 확인한다. ②(JDK 26)는 쓰지 않는다. ④(#51463)는 12장 저술 직전에 이슈 상태를 다시 보고 날짜와 함께 쓴다.
- JDBC 드라이버의 virtual thread 동작은 조사하지 않았다. H2 결과를 PostgreSQL·MySQL로 일반화하지 않는다고 12장에 한 문장 둔다.
- Lincheck 4.0의 정확한 API 형태는 원장에 이름만 있다. 동반 코드가 컴파일된 형태를 정본으로 삼는다.
- 실서비스 전후 수치가 빈약하다. 숫자로 설득하지 않고 구조와 재현으로 설득한다. 추가 리서치는 필요하지 않다고 본다.

## 개정 이력
- 2026-12-24: 초안
- 2026-12-25: 사용자 승인. 제목은 후보 2로 확정. 동반 코드는 공개 링크 없이 발췌만 싣는다(서문은 '발췌는 실제로 실행한 프로그램에서 가져왔다'고만 적고 다운로드를 약속하지 않는다).
- 2026-12-25: 동반 코드 실행 결과를 "실행 결과" 절에 반영. §8 ①·③ 해소.
