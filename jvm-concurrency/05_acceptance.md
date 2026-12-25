# 수락 검수: Modern JVM Concurrency

<!-- 검수: 2026-12-25 · 라운드 1 · manuscript-reviewer (fresh context) -->

## 기준 판정

| ID | 기준 | 판정 | 근거 |
|----|------|------|------|
| (a) | 챕터 완비·분량 균형 | PASS | 계획 14장 = 원고 14장. `length_report.py` 재실측 33,263 words, 중앙값 대비 80~123%, 계획 대비 -13~+9%, 플래그 0 |
| (b) | 미해소 마커 0건 | PASS | `manuscript_lint.py` 0건 |
| (c) | 사실 미결 해소 | BLOCK | 로그의 `미해소` 0건, 참고문헌 링크·식별자는 원장과 일치. 다만 동시성 시험 코드에 대한 설명 두 곳(3장·13장)이 그대로 따르면 멈추는 코드를 가르친다 |
| (d) | 용어·voice·변주 | PASS | 한글 혼입 0, 내부 이름 노출 0. 영어는 번역투 없이 자연스럽고, 오프닝·클로징은 장마다 다르다 |
| (e) | 상호 참조·예제 정합 | BLOCK | 7장의 조언과 12장의 설정이 어긋나고(연결 타임아웃), 12장 안에서 cobalt의 한도가 있다가 없다가 한다. 파일명이 붙은 코드와 출력은 `example/`·`captures/`와 기계 대조해 뜻이 달라진 차이가 없다 |
| (f) | 약속 이행 | PASS | `description`의 도구·네 질문·Spring Boot 적용과 계획의 독자 여정을 모두 다룬다 |
| (g) | 부속 자료·구조 | PASS | 콜로폰·서문·부록 A~C·참고문헌 완비, 장 뒤 부속은 `#`. 에필로그는 계획이 두지 않기로 했고 14장 "Where the Second Went"가 그 일을 한다 |
| (h) | 연속성 | N/A | tech-book |

## 평결

BLOCK

네 건 모두 한두 문장(1번은 설정 한 줄 포함)으로 고칠 수 있다. 구조나 장을 다시 쓸 일은 없다.

## 조치

| # | 기준 | 심각도 | 담당 | 조치 |
|---|------|--------|------|------|
| 1 | (e) | 높음 | editor | **연결 타임아웃.** 7장 "What About the Database?"는 이 책의 방식이 풀에 "a short timeout"을 주는 것이라 하고, 12장 "Sizing the Pool"도 짧은 값을 권한다. 그런데 12장 "What the Switch Changes"의 `application.yaml`에는 값이 없어 Nightjar는 기본 30초로 돈다. 설정을 베끼는 독자는 책이 말리는 상태를 얻는다. → `example/spring-app/src/main/resources/application.yaml`과 원고의 YAML 양쪽에서 `maximum-pool-size: 10` 아래에 `connection-timeout: 2000`을 넣고 `:spring-app:test`를 다시 돌려 확인한다(V39는 명령행 값 250으로 덮어쓴다). "Sizing the Pool"의 "A shorter timeout turns …" 뒤에 "Nightjar waits at most two seconds (`connection-timeout: 2000`, in milliseconds). That's a starting point, not a measured value." 정도를 붙인다 |
| 2 | (e) | 높음 | editor | **12장의 cobalt 한도.** "Limiting Calls to a Supplier"는 cobalt가 "accepts only ten at a time"이라고 하지만, 앞의 두 실험은 cobalt를 한꺼번에 50번(stay page)과 40번(풀 실험) 부르고 모두 성공한다. 코드는 한도 없는 `FakeSupplier.cobalt()`를 쓰는데 본문에 그 말이 없다. 7장을 읽은 독자는 407 ms가 왜 가능한지 알 수 없다. → stay page 실험과 "To see the cost, we shrink the pool …" 문단에 이 두 실험의 cobalt에는 10건 한도가 없다고 밝힌다. 예: "For this experiment and the page test above, we use a version of cobalt without its ten-call limit, so that the pool is the only scarce thing." 이어 "Limiting Calls"의 첫머리를 "Now we put cobalt's limit back: it accepts only ten calls at a time." 식으로 잇고, 실제 서비스라면 stay page의 cobalt 호출도 같은 gateway를 지나야 한다고 한 문장 덧붙인다(7장의 "they need to share one") |
| 3 | (c) | 중간 | editor | **3장 교착 예제의 pause.** "The pause plays the same role as the barrier in Chapter 2"라고만 하고, 같은 pause가 고친 `moveBookingOrdered`의 첫 락 안에도 있다. 2장의 barrier라면 둘째 스레드가 첫 락에 못 들어오므로 고친 코드도 영원히 멈춘다. 실제 코드는 `await(200, MILLISECONDS)`로 포기한다. → "Unlike the barrier, it gives up after 200 ms, which matters in the fixed version below, where the other thread can't get that far." 를 더한다 |
| 4 | (c) | 중간 | editor | **13장 "This is a test you can keep."** 이 시험의 `CyclicBarrier(2)`에는 시간 제한이 없다. 클래스를 제대로 고치면(검사와 변경을 한 락 안에 두면) 둘째 스레드가 barrier에 닿지 못해 시험이 실패도 통과도 못 하고 멈춘다. 회귀 시험으로 남기라는 조언이 성립하지 않는다. → "Before you keep it as a regression test, give `await` a time limit and let the thread continue when it runs out. In a correct class the second thread can't reach the barrier while the first is inside, so an unlimited wait would hang the test." 를 넣고 "This is a test you can keep"을 이에 맞게 고친다. 단언은 "정확히 한 명만 성공"이라고 밝힌다 |

## 비차단 권고

- (d) 9장 "`runBlocking` Belongs at the Edge" — `CountDownLatch`가 설명 없이 처음 나온다(설명은 13장). "A `CountDownLatch` lets threads wait until a counter reaches zero" 한 문장을 붙인다.
- (d) 6장 "A Stall on JDK 21" — Netflix 인용의 "a semaphore with 4 permits"가 7장의 정의보다 먼저 나온다. "(a semaphore is a counter of permits; Chapter 7 uses one)" 정도로 풀어 준다.
- (d) 12장 "Coroutines Meet Transactions"와 14장 — "reactive"·R2DBC·WebFlux를 풀이 없이 쓴다. 12장 첫 언급에 한 구절("libraries that never block a thread and deliver results through callbacks")을 붙인다.
- (d) 9장 — `services`가 소개 없이 코드에 등장한다. "`services` bundles the suspending fakes" 한 구절이면 된다.
- (g) 부록 C — 본문에서 정의하고 자주 쓰는 Semaphore, Interruption, Atomic, Visibility, `Mutex`가 빠져 있다. 앞의 네 개는 넣는 편이 낫다.
- (e) 12장 `@ConcurrencyLimit(10)` — 7장이 끝없는 대기를 말렸는데 gateway는 기본값(무한 대기)으로 남는다. 본문이 대안을 설명하므로 차단하지 않는다. "Nightjar's version still waits without a limit; in production, set one"이라고 밝히면 더 분명하다.
- (g) 본문에 다섯 부의 표제가 없고 차례에만 있다. 각 부의 첫 장 앞머리에 부 이름을 한 줄 넣을지 editor가 정한다.
- (c) 6장 "JDK 26 removed most of that last case" — 사실 검수가 확인한 문장이지만 참고문헌에 출처가 없다. JDK-8369238 링크를 확인할 수 있으면 넣는다.

## 직접 검수 표적 (운영자용)

- 12장 "Coroutines Meet Transactions": 관찰 조건(의존성, 트랜잭션 매니저)이 가장 많은 절이라 사람이 한 번 읽을 가치가 크다.

---

# 수락 검수: 라운드 2

<!-- 검수: 2026-12-25 · 라운드 2 · manuscript-reviewer · 영향받은 기준만 재판정 -->

## 라운드 1 조치의 해소 여부

| # | 기준 | 결과 | 확인 |
|---|------|------|------|
| 1 | (e) | 해소 | 원고 YAML과 `example/spring-app`의 `application.yaml` 모두 `connection-timeout: 2000`. "Sizing the Pool"에 값과 단위, 측정값이 아니라는 단서가 있다. 예제를 복사해 `:spring-app:test`를 다시 돌려 5건 모두 통과했다. 풀 실험의 250 ms는 `PoolProbe`가 덮어쓰는 값이라 본문과 맞는다 |
| 2 | (e) | 해소 | stay page 시험과 풀 실험이 한도 없는 cobalt를 쓴다고 밝힌다(코드도 `FakeSupplier.cobalt()`). "Limiting Calls to a Supplier"가 한도를 되돌리며 시작하고, stay page도 같은 gateway를 지나야 한다고 적는다 |
| 3 | (c) | 해소 | 3장에 200 ms 뒤 포기한다는 설명이 들어갔고 `DeadlockDemo.java`의 `await(200, MILLISECONDS)`와 맞는다 |
| 4 | (c) | 해소 | 13장의 시간 제한 hook을 원고에서 그대로 뽑아 `example/`의 `RacyInventory`에 붙여 JDK 25로 실행했다. 고장 난 클래스는 5회 모두 2명 성공·잔여 -1, 락으로 고친 클래스는 5회 모두 1명 성공·잔여 0·약 1,005 ms. 시간 제한이 없으면 고친 클래스에서 멈춘다. 본문의 서술과 모두 일치한다 |

## 비차단 변경의 확인

- 6장 JDK 26 서술: JDK-8369238 원문의 대상 경로(`invokestatic`, `new`, `getstatic`, `putstatic`)와 맞고, "some common situations"는 이슈 제목("some common class initialization paths")과 같은 세기다. JDK 26 릴리스 노트는 "in most cases"라고 더 세게 쓰므로 지금 표현은 보수적이며 틀리지 않다. 참고문헌의 링크와 제목도 일치한다.
- 6·9·11·12·14장의 용어 풀이, 부록 B의 두 행, 용어집의 새 항목 네 개는 해당 장의 정의와 맞고 알파벳 순서도 지킨다.
- 편집 전후 원고를 diff로 대조해 위 변경 말고 달라진 곳이 없음을 확인했다. 새 모순은 없다.

## 기준 판정 (재판정분)

| ID | 기준 | 판정 | 근거 |
|----|------|------|------|
| (a) | 분량 | PASS | 재실측 33,691 words, 중앙값 대비 81~129%, 계획 대비 -11~+9%, 플래그 0 |
| (b) | 미해소 마커 | PASS | 0건 |
| (c) | 사실 미결 해소 | PASS | 3·4번 해소, 새 코드 실행 확인 |
| (d) | 용어·voice | PASS | 추가된 문장이 앞뒤 어조와 맞는다 |
| (e) | 상호 참조·예제 정합 | PASS | 1·2번 해소, 새로 붙은 장 참조(7·10·12장)가 맞는 내용을 가리킨다 |
| (g) | 부속 자료·구조 | PASS | 부속 `#` 유지, 참고문헌 추가분 확인 |

(f)는 변경의 영향을 받지 않아 라운드 1의 PASS를, (h)는 N/A를 유지한다.

## 평결

ACCEPT

남은 조치는 없다. 부 표제를 본문에 넣을지는 라운드 1의 비차단 권고 그대로 editor의 선택이다.
