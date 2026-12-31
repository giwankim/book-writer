# Functional Programming for Backend Engineers 저술 계획

## 제목 후보
1. **Functional Programming for Backend Engineers: Domain Models, Typed Errors, and Effect Systems for Java and Kotlin Developers** — 톤: 평이하다. 포지셔닝: 독자와 세 갈래(모델링·오류·effect)가 제목에 그대로 보인다. 약점은 길이.
2. **From Objects to Effects: Functional Programming for Java and Kotlin Backends** — 톤: 여정을 말한다. 포지셔닝: OOP에서 출발해 ZIO·Effect에 닿는 순서가 보인다. "effects"를 모르는 독자에게는 뜻이 늦게 온다.
3. **Practical Functional Programming on the Backend: One Payout Service in Java, Kotlin, ZIO, and Effect** — 톤: 예제 중심. 포지셔닝: 같은 서비스를 네 번 만든다는 특징을 앞세운다. 개념서라는 점이 약하게 보인다.

**추천:** 후보 1 (찾는 말이 그대로 들어 있고 과장이 없다. 표지에는 콜론 앞만 크게)
**확정 제목:** Functional Programming for Backend Engineers — Domain Models, Typed Errors, and Effect Systems for Java and Kotlin Developers

## 책 특성
- 장르: tech-book
- 언어: en
- 분량: 본문 산문 48,000 words (18장 합계. 코드·표·인용·제목 제외) + 코드 약 75,000자(공백 제외) + 부록 2개. 화면에 보이는 글자 약 300,000자(공백 제외) = 약 200쪽. 셈은 아래 "분량 셈"
- 난이도: 중급~고급. Java나 Kotlin과 Spring은 능숙하고 FP는 처음이다. Scala·TypeScript는 몰라도 된다
- 기준 버전(2026-12-31): JDK 25 LTS 정식 기능만 / Kotlin 2.5.0 안정 기능만 / Arrow 2.4.0 / kotlinx.coroutines 1.11.0 / kotlinx.collections.immutable 0.5.2 / Vavr 1.1.0(1·6·12장에서만) / Kotest 6.3.0 / Spring Boot 4.2.1(Framework 7.1.1) / Scala 3.9.0 LTS + ZIO 2.1.28 / TypeScript 7.1.2 + Effect 4.2.3 + Node 26 / PostgreSQL 18(컨테이너)
- 독자 여정: "stream은 쓰지만 monad에서 멈췄고, ZIO와 Effect가 왜 시끄러운지 모른다" → "규칙을 순수 함수와 타입으로 옮기고, 트랜잭션·재시도·취소와 맞물리게 하고, ZIO·Effect 코드를 읽고, 우리 팀에 들일지 근거로 정할 수 있다"

### 분량 셈 (가정을 바꾸면 여기만 고친다)

- 지난 두 책의 원고를 다시 재었다. JVM Concurrency: 33,691 words, 코드 약 32,000자, 137쪽. JVM Performance: 41,410 words, 코드 약 25,000자, 152쪽. 코드를 뺀 나머지(표·인용·제목·참고문헌·앞뒤 부속까지)는 산문 한 단어당 4.9~5.1자였다.
- 그래서 **보이는 글자 ≈ 5.0 × 산문 단어 + 코드 글자**로 잡는다. 300,000 − 75,000 = 225,000 → 납품 약 45,000 words. 저술가가 7% 짧게 쓰므로 목표는 48,000.
- 코드 비중은 25%. 75,000자는 약 2,600줄, 장당 약 145줄이다(한 줄 공백 제외 약 29자). 코드를 목표보다 덜 실으면 쪽수가 바로 준다. 초안 뒤 장마다 공백 제외 글자 수를 재고, 모자라면 산문을 늘이기 전에 빠진 코드·출력을 먼저 본다.
- 장별 "보이는 글자 목표" = 4.5 × 단어 + 코드 글자(5.0과의 차이 0.5는 앞뒤 부속과 참고문헌 몫). 장마다 단어 수 옆에 적었다. mermaid는 그림이 되므로 세지 않는다.
- "270 words/쪽"으로 셈하면 54,000 words가 나오지만, 그 비율은 코드가 10~15%인 책의 것이다.

## 내러티브 아크

책은 한 지급(payout) 서비스를 네 번 만난다. 1장에서 독자는 자기 코드처럼 생긴 Spring 서비스를 보고, 오류를 값으로 바꾼 "더 깔끔한" 버전이 판매자의 돈 480달러를 묶어 놓고도 커밋하는 장면을 본다. FP의 매력과 비용이 한 메서드 안에 함께 있다.

**Part I, The Ideas(1~7장)**는 그 메서드를 이해하는 데 필요한 것만 가르친다. 믿을 수 있는 함수, 움직이지 않는 데이터, 넘겨줄 수 있는 동작, 대안이 있는 값, 값으로서의 오류. 7장에서야 monad라는 말이 나오는데, 그때 독자는 이미 같은 모양을 세 번(Optional, Stream, Result) 써 봤다.

**Part II, The Domain(8~10장)**은 그 도구로 규칙을 옮긴다. 원시값을 도메인 값으로 파싱하고(8장), 상태 전이와 "규칙은 어디 사는가"를 정하고(9장), 규칙이 정말 그런지 속성으로 두드려 본다(10장).

**Part III, The Software(11~13장)**에서 순수 코어가 Spring·Postgres·은행 API를 만난다. 11장은 의존성, 12장은 트랜잭션(1장의 사건을 여기서 고친다), 13장은 시간 제한·재시도·취소·자원이다. 13장이 끝나면 독자는 Kotlin에서 여섯 가지 조심할 일을 손으로 맞추고 있다. 이 목록이 4부의 질문이다.

**Part IV, Effects(14~18장)**는 "이 여섯을 값 하나에 담을 수 없을까?"로 시작한다. 14장에서 작은 effect 타입 `Plan`을 직접 만들고, 15~16장에서 ZIO, 17장에서 Effect로 같은 서비스를 다시 만난다. 18장은 virtual threads·코루틴+Arrow로도 충분한 때를 따지고, 들이지 않을 이유까지 적은 뒤 월요일에 할 일로 닫는다.

각성은 1장과 12장(왜 커밋됐나)과 14장(실행과 설명은 다르다), 배움은 2~7장, 적용은 8~13장, 종합은 14~18장이다. 부 구분은 서문의 한 문단으로 소개하고 원고에 부 표지는 두지 않는다.

## 설계 근거
- **채택한 구조:** 개념 → 도메인 → 실제 소프트웨어 → effect, 한 서비스의 네 구현. (1) effect system이 푸는 문제를 먼저 Kotlin에서 겪어야 "왜 이런 게 필요한가"가 남는다. 커뮤니티에서 가장 잦은 좌절은 "따라는 가겠는데 왜 좋은지 모르겠다"와 "hello world 다음이 없다"였다. (2) 같은 업무 흐름을 네 번 보면 문법과 생각을 떼어 볼 수 있다. (3) ZIO 앞에 직접 만든 타입을 두면 "값은 아무것도 하지 않는다"가 구호가 아니라 40줄짜리 코드가 된다.
- **effect에 다섯 장(14~18)을 준 이유:** 사용자가 따로 물은 주제다. ZIO가 두 장, Effect가 한 장인 것은 비중 차이가 아니라 순서 때문이다. 15장이 `R`·`E`·`A`와 실행 모델을 가르치므로 17장은 같은 개념을 다시 설명하지 않고 Effect다운 점(제너레이터, 유니온 타입, Schema, 기존 Node 핸들러에 끼우기)에 분량을 쓴다.
- **오래된 비유를 쓰지 않은 이유:** monad를 상자나 부리토로 설명하지 않는다. "다음 단계가 앞 결과를 봐야 할 때 이어 붙이는 모양"으로 말하고, 독립한 단계(applicative)와의 차이를 검증 오류 누적으로 보여 준다.
- **예제로 판매자 지급을 고른 이유:** 규칙(최소액·잔액·월 한도), 상태 전이, 외부 은행, 돈이 자연스럽게 있다. 월 한도는 지급 하나나 판매자 객체 하나에 들어가지 않아 "규칙은 어디 사는가"가 바로 나온다. 재시도는 이중 지급과 닿아 있어 13장이 진짜 문제가 된다. 자매서의 도메인(택배 추적, 호텔·예매, 우버형 설계)과 겹치지 않고 pizza·coffee·은행 계좌 이체 예제도 피한다.
- **기각한 대안 1:** Java 개념편, Kotlin 실무편, Scala·TypeScript편처럼 언어별로 나누기 — 기각 사유: 오류·상태·의존성을 언어마다 다시 설명하게 되고, 독자가 자기 언어 부분만 읽고 닫는다. 비교라는 이 책의 가장 큰 쓸모가 사라진다.
- **기각한 대안 2:** ZIO·Effect에서 시작해 필요한 개념을 거슬러 배우기 — 기각 사유: 관심은 빨리 채우지만 OOP만 아는 독자가 `ZIO[R, E, A]`를 볼 때 풀어야 할 매듭이 다섯 개(지연, 합 타입, 값 오류, flatMap, 환경)다. 대신 1장 끝에 같은 흐름의 ZIO 몇 줄을 "14장부터 읽게 될 코드"로 미리 보여 준다.
- **기각한 대안 3:** 모든 예제를 Java와 Kotlin으로 나란히 싣기 — 기각 사유: 코드가 약 1.6배가 되고 설명이 갈라진다. Java에는 Arrow의 `bind()`에 맞먹는 문법이 없어 뒤로 갈수록 억지가 된다. 아래 "언어 배분"으로 나눈다.
- **기각한 대안 4:** 범주론과 타입 클래스 장 — 기각 사유: Arrow도 이식을 그만둔 방향이다([W28]). 독자의 일에 닿지 않는다. 7장의 한 절로 말의 출처만 밝힌다.
- **기각한 대안 5:** 이벤트 소싱을 끝까지 구현 — 기각 사유: FP와 이벤트 소싱이 한 묶음이라는 오해를 준다. 9장에서 Decider를 작은 프로그램으로 보이고 이 서비스가 왜 그 길을 고르지 않았는지 말한다.

### 언어 배분 (서문에서도 한 문단으로 밝힌다)

| 부분 | 이끄는 언어 | 이유와 규칙 |
|---|---|---|
| 1~5장 | Java 25 | JDK만으로 되고 Kotlin 독자도 읽는다. Kotlin이 **다르게 행동하는** 곳만 짧은 "In Kotlin" 토막(장마다 최대 2개, 각 10줄 이하) |
| 6장 | Java | `Result<E, A>`를 직접 만든다. 끝에서 Vavr와 `kotlin.Result`의 자리를 말한다 |
| 7장 | Java → Kotlin | Java `flatMap` 사슬의 한계를 본 뒤 Arrow의 `either`/`bind`로 건너간다. 여기서 주 언어가 바뀐다고 본문이 말한다 |
| 8~14장 | Kotlin + Arrow | 앱과 `Plan`은 Kotlin. Java 독자를 위해 8장의 값 타입과 9장의 `decide`만 Java 판도 싣는다. 코어 전체의 Java 판은 `core-java`에 있고 두 코어는 같은 표본표를 통과한다 |
| 15~16장 | Scala | 읽는 데 필요한 문법만 15장 첫 절에서 |
| 17장 | TypeScript | 읽는 데 필요한 문법만 17장 첫 절에서 |
| 18장 | 표와 짧은 비교 | 새 언어 기능 없음 |

Java 쪽 규칙: preview 기능을 쓰지 않는다. structured concurrency는 25에서 preview이므로 18장에서 말로만 다룬다. 패턴의 primitive 타입, "withers"도 쓰지 않는다. record 복사는 `withX` 메서드를 손으로 쓴다. Kotlin 쪽: rich errors(`T | E`), full value classes, collection literals를 쓰지 않는다. context parameters는 안정 기능이지만 context argument와 callable reference는 제외되었으므로 7장에서 한 번 소개하고 앱은 `Either`를 돌려준다.

## 용어 표기

**문체:** American English, plain active voice, "you"/"we", 현재형, contractions OK. 처음부터 영어로 쓴 글. "In this chapter, we will…"로 열지 않는다. "Let's"와 수사적 질문은 전환점에서만.

- `functional programming`은 처음에 풀어 쓰고 뒤에는 `FP`. `object-oriented`/`OOP`
- `pure function`, `side effect`(순수성 이야기), **`effect`**(4부에서 "실행을 기다리는 일의 설명". 14장이 정의), `effect system`(ZIO·Effect 같은 라이브러리를 통칭). 라이브러리 **Effect**는 언제나 대문자. 헷갈릴 자리에서는 `the Effect library`. "Effect-TS"는 인용에서만
- `typed error`(값으로 돌아오는 예상한 실패), `defect`(예상 못 한 실패. 버그와 깨진 가정), **`refusal`**(규칙이 거절한 지급. 행이 생기지 않는다), **`failed payout`**(은행이 거절한 지급. 행이 있다), `unavailable`(은행의 답을 모른다). 이 넷을 섞지 않는다
- `Result`는 6장의 자작 Java 타입. `kotlin.Result`는 항상 패키지까지. Effect v4의 `Result`는 `Effect's Result`. `Either`는 Arrow, Vavr 것은 `Vavr's Either`
- `sum type`/`sealed hierarchy`, `product type`/`record`. "ADT"는 5장에서 한 번 풀고 되도록 쓰지 않는다
- `chain`(flatMap·bind로 잇기), `combine`(독립한 것을 합치기). `monad`는 7장 이전에 쓰지 않는다(1장의 예고 한 번은 예외)
- `functional core` / `imperative shell`, `workflow`(한 요청을 끝까지 나르는 함수), `boundary`(값과 예외를 번역하는 곳)
- `cancellation`(코루틴·Java), `interruption`(ZIO·Effect). 13장이 같은 생각의 두 이름이라고 밝힌다
- `read-only`, `immutable`, `persistent` collection은 서로 다른 말(3장이 정의)
- `payout`(지급), `seller`, `available balance`, `monthly limit`, `fee`, `net`. "transfer"는 은행이 실제로 옮긴 돈에만
- 돈은 본문에서 `$480.00`, 코드에서 `Money.ofCents(48_000)`, JSON에서 `"480.00"`
- 버전은 `JDK 25`(플랫폼)·`Java 25`(언어), `Kotlin 2.5.0`, `ZIO 2.1.28`, `Effect 4.2.3`. 시점 표현은 `as of December 2026`
- 핵심 요약은 2·5·7·9·12·13·16·17장에만, 헤딩은 정확히 `### Key Points`, 불릿 3~5개
- 그림 캡션 `Figure N. …`, 장마다 1부터. mermaid는 `flowchart TB`, 한 줄에 노드 3개 이하, 라벨 4단어 이하. 숫자 비교는 표로. 다른 장은 `in Chapter 3`

## 공유 정전

**캡처가 이긴다.** 동반 코드를 저술 전에 짜고 돌린다. 아래 "기대"는 추측이며, 실행 뒤 오케스트레이터가 이 계획의 값과 시그니처를 실제 것으로 고친다. 저술가는 고친 뒤의 계획과 `captures/`만 쓴다. 캡처에 없는 출력을 지어내지 않는다.

### 러닝 예제: Fairground payouts

- **서비스:** Fairground는 가상의 온라인 장터다. 독립 제작자가 물건을 팔고, 번 돈은 Fairground의 잔액에 쌓인다. 판매자가 지급을 요청하면 `payouts` 서비스가 규칙을 보고 은행에 송금을 맡긴다.
- **통화:** USD 하나. 다른 통화는 없다고 8장이 한 문장으로 말한다. `Money`는 0 이상의 cent(`Long`/`long`/`bigint`)다.
- **규칙(이 순서로 본다. fail-fast)**

| # | 규칙 | 거절 | HTTP |
|---|---|---|---|
| 1 | 판매자가 있다 | `SellerNotFound(sellerId)` | 404 |
| 2 | 같은 `payoutId`가 이미 있으면 내용이 같을 때 그 지급을 그대로 돌려준다. 다르면 거절 | `PayoutIdReused(payoutId)` | 409 |
| 3 | 판매자가 `ACTIVE` | `SellerSuspended(sellerId)` | 409 |
| 4 | 금액 ≥ $10.00 | `BelowMinimum(minimum, requested)` | 422 |
| 5 | 금액 ≤ available balance | `InsufficientBalance(available, requested)` | 409 |
| 6 | 이달 사용액 + 금액 ≤ tier의 monthly limit | `MonthlyLimitExceeded(limit, used, requested)` | 409 |

  1·2번은 저장소를 봐야 하므로 workflow가, 3~6번은 순수 함수 `decide`가 본다. 입력 형식 오류는 그 앞의 `InvalidRequest(errors: NonEmptyList<FieldError>)`(400)이고 **모아서** 알린다.
- **월 한도:** `STARTER` $5,000.00, `ESTABLISHED` $50,000.00. 이달은 UTC 달력 기준. 사용액은 그 달에 요청된 지급 가운데 `REJECTED`·`FAILED`가 아닌 것의 금액 합.
- **검토:** 금액 ≥ $2,000.00이면 `InReview`로 열리고 은행을 부르지 않는다. 그 아래는 바로 `Approved`.
- **수수료:** 금액의 1%(half-up으로 cent까지), 최소 $0.50, 최대 $20.00. 잔액에서는 `amount`가 빠지고 은행은 `net = amount − fee`를 보낸다.
- **상태:** `InReview` → `Approved` 또는 `Rejected`. `Approved` → `Paid` 또는 `Failed`. 뒤의 셋은 끝 상태. `Rejected`·`Failed`가 되면 묶어 둔 `amount`를 잔액에 돌려준다.
- **은행이 답을 주지 않으면** 지급은 `Approved`로 남는다. **실패로 바꾸지 않는다**(돈이 갔을 수도 있다). `resendStuck`이 승인 뒤 1분이 지난 것을 같은 키로 다시 보낸다.
- 표본 시계: `2026-12-15T10:00:00Z` 고정. 코드의 `now`는 언제나 인자나 주입된 clock에서 온다.

**표본 판매자와 요청** (`db/seed.sql`. 모든 장이 이것만 쓴다)

| 판매자 | 상태·tier | available | 이달 사용액 | $480.00을 요청하면 |
|---|---|---|---|---|
| `S-1001` Ines Moreau Ceramics | ACTIVE, STARTER | $1,240.00 | $4,700.00(PAID 세 건 $1,900 + $1,900 + $900, 12월 3·8·12일) | `MonthlyLimitExceeded(5000.00, 4700.00, 480.00)` |
| `S-1002` Tomas Okafor Prints | ACTIVE, ESTABLISHED | $8,500.00 | $0 | `Approved` → `Paid`, fee $4.80, net $475.20, 잔액 $8,020.00 |
| `S-1003` Juniper Leatherworks | SUSPENDED, STARTER | $300.00 | $0 | `SellerSuspended` |
| `S-1004` Small Hours Candles | ACTIVE, STARTER | $60.00 | $0 | `InsufficientBalance(60.00, 480.00)` |

- `S-1002`가 $2,500.00을 요청하면 `InReview`, fee $20.00, net $2,480.00. $5.00이면 `BelowMinimum(10.00, 5.00)`.
- 1장의 사고: `S-1001`이 $480.00을 요청하고 거절되었는데 잔액은 $760.00이 되고 지급 행은 없다.
- 표본 id: 첫 지급은 `00000000-0000-4000-8000-000000000480`, 검토 건은 끝이 `2500`. memo는 `"December kiln fund"`.

### HTTP

- `POST /sellers/{sellerId}/payouts`
  ```json
  { "payoutId": "00000000-0000-4000-8000-000000000480", "amount": "480.00", "memo": "December kiln fund" }
  ```
  `payoutId`는 클라이언트가 만든다. 그래서 요청을 다시 보내도 지급이 하나다. `amount`는 소수 둘째 자리까지의 문자열, `memo`는 1~35자.
- 성공: `201`(`PAID`·`FAILED`), `202`(`IN_REVIEW`·`APPROVED`), 이미 있던 지급이면 `200`. `FAILED`도 201인 까닭은 지급 기록이 생겼기 때문이다(거절과 다르다).
  ```json
  { "payoutId": "…0480", "sellerId": "S-1002", "status": "PAID", "amount": "480.00", "fee": "4.80", "net": "475.20", "bankReference": "BNK-000001" }
  ```
- 거절: `application/problem+json`
  ```json
  { "type": "/problems/monthly-limit-exceeded", "title": "Monthly limit exceeded", "status": 409, "limit": "5000.00", "used": "4700.00", "requested": "480.00" }
  ```
  `type`의 끝은 거절 이름의 kebab-case. 입력 오류는 `/problems/invalid-request`에 `errors: [{"field": "amount", "code": "not-a-decimal"}, …]`. 필드 코드: `payoutId`/`not-a-uuid`, `amount`/`not-a-decimal`, `memo`/`blank`·`too-long`.
- `POST /payouts/{payoutId}/review` `{"approve": true}` 또는 `{"approve": false, "reason": "…"}` — `app-kotlin`에만.

### 스키마 (`code/db/schema.sql`, 네 앱이 함께 쓴다)

```sql
create table sellers (
  id              text primary key,
  name            text   not null,
  status          text   not null check (status in ('ACTIVE','SUSPENDED')),
  tier            text   not null check (tier in ('STARTER','ESTABLISHED')),
  available_cents bigint not null check (available_cents >= 0)
);
create table payouts (
  id             uuid primary key,
  seller_id      text        not null references sellers(id),
  status         text        not null
    check (status in ('IN_REVIEW','APPROVED','REJECTED','PAID','FAILED')),
  amount_cents   bigint      not null check (amount_cents > 0),
  fee_cents      bigint      not null check (fee_cents >= 0),
  memo           text        not null,
  requested_at   timestamptz not null,
  approved_at    timestamptz,
  closed_at      timestamptz,
  bank_reference text,
  reason         text
);
create index payouts_seller_month on payouts (seller_id, requested_at);
```

### 은행 시뮬레이터 (`code/bank-sim`, 포트 9090)

- `POST /sessions` → `{"sessionId": "…"}`, `DELETE /sessions/{id}`. 동시에 열 수 있는 session은 **4개**, 넘으면 `429`(앱은 `BankUnavailable`로 읽는다).
- `POST /sessions/{id}/transfers`, 헤더 `Idempotency-Key: {payoutId}`, 본문 `{"netCents": 47520, "memo": "…"}` → `200 {"reference": "BNK-000001"}` 또는 `422 {"code": "ACCOUNT_CLOSED"}`. 같은 키는 처음 결과를 돌려주고 돈을 다시 보내지 않는다.
- 각본: `POST /_script ["down","slow","ok"]`가 다음 **transfers** 응답을 차례로 정한다(session 열기에는 적용되지 않는다). `ok`(50 ms), `down`(503), `decline`(422), **`slow`(송금은 하고 3초 뒤 답한다)**. 기본은 `ok`. `GET /_stats` → `{"attempts":…, "transfers":…, "openSessions":…}`.
- 실제 은행 API를 흉내 낸 것이 아니라고 13장이 말한다.

### 코드 배치와 빌드 (`functional-programming-backend/code/`)

| 모듈 | 내용 | 빌드 | 나오는 장 |
|---|---|---|---|
| `app-oop` | 평범한 Spring Boot + JPA. Java, `fairground.oop` | Gradle | 1, 3, 11, 18 |
| `core-java` | 순수 코어의 Java 판, `Result<E, A>`. `fairground.core` | Gradle | 2, 4~6, 8, 9 |
| `core-kotlin` | 순수 코어의 Kotlin 판. `fairground.domain` | Gradle | 7~10 |
| `app-kotlin` | Spring Boot + `JdbcClient` + Arrow. `fairground.app` | Gradle | 11~13, 18 |
| `labs-java`, `labs-kotlin` | 장별 작은 프로그램. `fairground.labs.chNN` | Gradle | 전부 |
| `plan` | 직접 만든 effect 타입. `fairground.plan` | Gradle | 14 |
| `app-zio` | Scala. `fairground.zio` | Gradle `scala` 플러그인(toolchain 25 명시) | 15, 16, 18 |
| `app-effect` | TypeScript. `src/domain.ts`, `src/store.ts`, `src/bank.ts`, `src/workflow.ts`, `src/server.ts` | npm | 17, 18 |
| `bank-sim`, `db` | 은행 시뮬레이터, `schema.sql`·`seed.sql`·`compose.yaml` | Gradle | 전부 |

- Gradle Kotlin DSL, 버전은 `gradle/libs.versions.toml` 하나에. Scala 팀은 보통 sbt를 쓴다고 15장이 한 문장으로 밝힌다(여기서는 빌드를 하나로 하려고 Gradle).
- 앱 포트: oop 8081, kotlin 8082, zio 8083, effect 8084. DB는 `localhost:5433/fairground`.
- 실행 하나 = `code/run.sh E13c` 형태. 출력은 `captures/E13c-….txt`, 버전은 `captures/ENVIRONMENT.txt`.
- 책의 코드는 모듈의 실제 파일에서 옮긴다. `// …`로 줄일 수 있지만 이름과 시그니처를 바꾸지 않는다. import는 처음 나오는 타입일 때만.

### 코어의 타입과 함수 (Kotlin이 정본. Java·Scala·TypeScript는 이름을 따른다)

```kotlin
package fairground.domain

@JvmInline value class SellerId(val value: String)
@JvmInline value class PayoutId(val value: UUID)

class Memo private constructor(val text: String) {      // equals·hashCode 있음
  companion object { fun parse(raw: String): Either<FieldError, Memo> }
}

@JvmInline value class Money private constructor(val cents: Long) : Comparable<Money> {
  operator fun plus(other: Money): Money
  operator fun minus(other: Money): Money               // 음수가 되면 IllegalArgumentException = defect
  companion object {
    fun ofCents(cents: Long): Money
    fun parse(raw: String): Either<FieldError, Money>
  }
}

enum class SellerStatus { ACTIVE, SUSPENDED }
enum class Tier(val monthlyLimit: Money) { STARTER(/* 5,000.00 */), ESTABLISHED(/* 50,000.00 */) }

data class Seller(val id: SellerId, val name: String, val status: SellerStatus,
                  val tier: Tier, val available: Money) {
  fun reserve(amount: Money): Seller
  fun release(amount: Money): Seller
}

data class PayoutRequest(val payoutId: PayoutId, val sellerId: SellerId,
                         val amount: Money, val memo: Memo)

data class PayoutDetails(val id: PayoutId, val sellerId: SellerId, val amount: Money,
                         val fee: Money, val memo: Memo, val requestedAt: Instant) {
  val net: Money get() = amount - fee
}

sealed interface Payout {
  val details: PayoutDetails
  sealed interface Opened : Payout                       // decide의 결과
  sealed interface Settled : Payout                      // settle의 결과
  data class InReview(override val details: PayoutDetails) : Opened
  data class Approved(override val details: PayoutDetails, val approvedAt: Instant) : Opened
  data class Rejected(override val details: PayoutDetails, val reason: String, val closedAt: Instant) : Payout
  data class Paid(override val details: PayoutDetails, val approvedAt: Instant,
                  val bankReference: String, val closedAt: Instant) : Settled
  data class Failed(override val details: PayoutDetails, val approvedAt: Instant,
                    val code: String, val closedAt: Instant) : Settled
}

sealed interface PayoutRefused { /* 표의 여섯 + InvalidRequest */ }
sealed interface BankOutcome {
  data class Accepted(val reference: String) : BankOutcome
  data class Declined(val code: String) : BankOutcome
}
data class BankUnavailable(val reason: String)
data class FieldError(val field: String, val code: String)

fun feeFor(amount: Money): Money
fun parseRequest(sellerId: String, raw: RawPayoutRequest): Either<PayoutRefused.InvalidRequest, PayoutRequest>
fun decide(request: PayoutRequest, seller: Seller, usedThisMonth: Money, now: Instant): Either<PayoutRefused, Payout.Opened>
fun approve(payout: Payout.InReview, now: Instant): Payout.Approved
fun reject(payout: Payout.InReview, reason: String, now: Instant): Payout.Rejected
fun settle(payout: Payout.Approved, outcome: BankOutcome, now: Instant): Payout.Settled
```

- Java 판: `Result<E, A>`는 `sealed interface`에 `record Ok<E, A>(A value)`·`record Err<E, A>(E error)`. 메서드는 `map`, `flatMap`, `mapError`, `fold`. 타입 인자 순서는 Arrow와 같이 **오류가 먼저**. `Payouts.decide(...)`처럼 정적 메서드.
- Scala: `enum PayoutRefused`, `enum Payout`(중간 타입 `Opened`·`Settled`가 enum으로 어색하면 `sealed trait`), `Either[PayoutRefused, Payout.Opened]`.
- TypeScript: `_tag`를 가진 판별 유니온. 금액은 cent 단위 `number`(안전한 정수 범위 안이라고 한 문장).

### 껍데기의 계약 (Kotlin)

```kotlin
package fairground.app

interface PayoutStore {                                  // 전부 트랜잭션 안에서 부른다
  fun lockSeller(id: SellerId): Seller?                  // select … for update
  fun findPayout(id: PayoutId): Payout?
  fun usedSince(id: SellerId, from: Instant, until: Instant): Money
  fun insert(payout: Payout.Opened)
  fun update(payout: Payout)
  fun save(seller: Seller)
  fun stuckApproved(before: Instant): List<Payout.Approved>
}

class Tx(private val template: TransactionTemplate) {
  fun <E, A> either(block: () -> Either<E, A>): Either<E, A>   // Left이면 setRollbackOnly
}

fun interface BankClient { suspend fun send(payout: Payout.Approved): Either<BankUnavailable, BankOutcome> }

class SendPayout(tx, store, bank: BankClient, clock) { suspend operator fun invoke(payout: Payout.Approved): Payout }  // 은행 + 트랜잭션 2
class RequestPayout(tx: Tx, store: PayoutStore, sendPayout: SendPayout, clock: Clock) {
  suspend operator fun invoke(request: PayoutRequest): Either<PayoutRefused, Receipt>   // Receipt(payout, isNew)
}
class ResendStuck(/* 같은 의존성 */) { suspend operator fun invoke(): Int }
```

ZIO: `trait PayoutStore`, `trait BankClient { def send(p: Payout.Approved): IO[BankUnavailable, BankOutcome] }`, `def requestPayout(r: PayoutRequest): ZIO[PayoutStore & BankClient, PayoutRefused, Payout]`. Effect: `class PayoutStore extends Context.Service<…>()("PayoutStore")`, `requestPayout: (r) => Effect.Effect<Payout, PayoutRefused, PayoutStore | BankClient>`. 시계는 두 라이브러리의 Clock을 쓴다.

`suspend`는 11장에서 "a function that can wait without holding its thread"로 한 줄 소개하고 13장이 설명한다. 11~13장은 **같은 최종 코드**의 다른 부분을 보여 준다. 장마다 다른 판을 만들지 않는다.

### 불변식 (네 구현이 모두 지킨다. 어기는 코드를 정상 예로 싣지 않는다)

1. **요청 순서:** 입력 파싱 → 트랜잭션 1(판매자 행 잠금 → 같은 id 확인 → 이달 사용액 → `decide` → 지급 insert, 잔액 저장) → 커밋 → 은행 → 트랜잭션 2(판매자 행 잠금 → 지급을 다시 읽음 → 아직 `Approved`면 `settle`, `Failed`면 잔액 복원) → 커밋.
2. **은행을 부르는 동안 DB 트랜잭션을 열어 두지 않는다.** `app-oop`도 그렇게 짠다. 허수아비를 세우지 않는다.
3. 한 판매자의 요청은 행 잠금으로 줄 선다. 그래서 동시에 온 두 요청이 월 한도를 함께 넘지 못하고, 같은 `payoutId` 둘은 뒤의 것이 앞의 지급을 본다. 순수 함수는 이 경합을 막지 못한다(9장이 말하고 12장이 잠근다).
4. 트랜잭션 2에서 지급이 이미 끝 상태면 그대로 돌려준다. 잔액을 두 번 돌려주지 않는다.
5. 재시도는 `BankUnavailable`에만, 언제나 같은 `Idempotency-Key`로. `Declined`는 답이므로 재시도하지 않는다.
6. `Left`면 롤백된다(12장의 `Tx.either`). ZIO·Effect의 `transaction`도 실패와 interruption에서 롤백한다.
7. 순수 코어(`core-*`)는 Spring·JDBC·코루틴·clock·난수에 의존하지 않는다. Kotlin 코어가 쓰는 라이브러리는 `arrow-core`뿐.
8. DB가 죽는 등의 기술 실패는 Kotlin 앱에서 예외로 둔다. ZIO·Effect에서는 defect로 둔다(`orDie`에 해당). 은행만 예상한 실패로 타입에 올린다. 이유는 6장의 기준 하나다: **호출자가 할 일이 다르면 타입에 올린다.**

### 시간과 재시도 (13·16·17장이 같은 값을 쓴다)

| 항목 | 값 |
|---|---|
| 시도 하나의 시간 제한 | 2초 |
| 재시도 | 최대 3번(시도 4번), 100 ms에서 시작해 두 배(100·200·400) |
| 최악의 합 | 4 × 2 s + 0.7 s = 8.7 s. session 열기까지 포함한 전체 제한 10초 |
| session | `send` 한 번에 하나를 열고, 성공·실패·취소 어디서든 닫는다 |
| `resendStuck` | 승인 뒤 1분 지난 것, 한 번에 최대 3개씩 병렬 |

운영에서는 jitter를 더하라고 13장이 말하고, 예제에는 출력이 흔들리지 않게 넣지 않았다고 밝힌다. 1분은 10초보다 길어 첫 시도와 겹치지 않는다. 겹쳐도 같은 키와 불변식 4가 지킨다. 병렬 3은 은행의 session 4개보다 작다.

### 조언과 설정의 대조 (앞 장의 권고와 뒤 장의 예제가 맞는지)

| 앞의 조언 | 뒤의 코드 |
|---|---|
| 2장 "시계와 난수를 인자로" | `decide(…, now)`, 클라이언트가 만든 `payoutId` |
| 3장 "record와 `List.copyOf`로 시작, persistent collection은 필요할 때만" | 앱 어디에도 persistent collection 의존성이 없다 |
| 4장 "map·filter·fold 한두 단계는 stream, 갈래가 많으면 이름 붙인 함수나 루프" | 11장 저장소와 13장 sweep에 긴 사슬이 없다 |
| 5장 "`switch`/`when`에 `default`를 두지 않는다" | HTTP 번역과 row 매핑. 단 DB의 문자열에서 읽을 때는 모르는 값이 defect |
| 6장 "모든 것을 감싸지 않는다" | 불변식 8. DB 예외를 `Either`로 바꾸지 않는다 |
| 7장 "규칙은 fail-fast, 입력은 모아서" | `decide`와 `parseRequest` |
| 12장 "트랜잭션 안에서 외부 호출 금지, `suspend`에 `@Transactional` 금지" | `Tx.either`는 블로킹 블록만 받고 `withContext(Dispatchers.IO)`에서 부른다 |
| 13장 "`runCatching`을 suspend 호출에 쓰지 않는다" | `app-kotlin`에서 `runCatching` 0회(grep으로 확인) |
| 16장 "막는 호출에는 interruptible 판을" | `app-zio`의 은행 클라이언트 |

### 망가뜨린 예제는 그 장에서 되돌린다

- 1장의 `EitherPayoutService`는 `labs-java`에 따로 있다. `app-oop`은 처음부터 끝까지 예외 버전이고 올바르다. 장 끝에서 예외 버전으로 되돌리고, 값 버전을 바르게 만드는 법은 12장이라고 가리킨다.
- 3장의 새는 목록, 6장의 뭐든 감싼 코드, 10장의 `feeForV0`·`settleV0`, 13장의 `runCatching` 재시도, 14장의 스택 넘침, 16장의 막힌 timeout도 모두 `labs-*`에 있고, 장마다 고친 판의 출력까지 보인 뒤 끝낸다.
- DB를 바꾸는 실행은 시작할 때 `seed.sql`로 되돌린다.

### 여러 장이 다루는 사실 — 주 담당

| 사실 | 주 담당 | 다른 장이 하는 일 |
|---|---|---|
| `Left`를 돌려준 `@Transactional`이 커밋된다: 현상 | 1장 | 12장이 "the payout from Chapter 1"로 다시 부른다 |
| 같은 것: 규칙, 타입별 표, Spring 이슈 상태, 고치는 법 | 12장 | 1장은 "Chapter 12가 고친다"까지. 6장은 한 문장 |
| Ray + Berger(+원저자 반박, Furia) | 1장 | 18장은 결론 한 문장 |
| 람다·스트림 가독성 연구 | 4장 | 18장은 가리키기만 |
| 불변성에 직접 근거가 없음, Glacier | 3장 | — |
| Yuan et al.(두 분모) | 6장 | 13·18장은 "the handler still has to be right"만 |
| 예외 대 값의 기준 | 6장 | 12·13·15·17장이 그대로 적용 |
| `kotlin.Result`, rich errors 상태 | 7장 | 13장은 `runCatching`만 |
| chain과 combine의 차이, Haxl | 7장 | 13·16·17장은 병렬에서 한 문장 |
| parse/validate, "illegal states" 출처, King의 교정 | 8장 | 5장은 타입만 보이고 구호를 쓰지 않는다 |
| anemic domain model 논쟁, 월 한도 | 9장 | 11장은 결론만 |
| property-based testing 근거, ShardStore, jqwik 언급 | 10장 | — |
| functional core/imperative shell, dependency rejection | 11장 | 2장은 이름 없이 모양만 |
| 재시도와 멱등성, 자원 해제(Weimer & Necula), 취소 | 13장 | 16·17장은 같은 시나리오의 출력만 |
| "설명과 실행은 다르다", 스택 안전 | 14장 | 15·17장은 한 문장 |
| `R`·`E`·`A`, defect 대 typed error in ZIO | 15장 | 17장은 Effect의 순서(`A, E, R`)와 유니온만 |
| Loom 논쟁, structured concurrency 상태, 이해관계자, 도입·철수 사례 | 18장 | 1·13장은 "Chapter 18" |
| effect system에 대한 실증 연구를 찾지 못했다 | 18장 | 14장이 한 문장으로 먼저 밝힌다 |
| 스택 트레이스: 순수 함수 대 런타임 | 14장(실측) | 18장이 비용으로 인용 |

### 근거를 쓰는 규칙

- 레퍼런스 0절의 "저술 문구 규칙" 여섯 개를 그대로 따른다. 특히 Ray는 Berger와 **같은 단락**에, 92%는 "of the 48 catastrophic failures"이고 표본 전체는 198건임을 함께 적는다.
- ZIO·Effect·Cats Effect·Ox·Scala 팀의 말에는 소속을 적는다. Effect 4.0의 수치는 "the Effect team's own benchmarks, compared with 3.x".
- Movio·Insider 사례는 쓰지 않는다(원문을 열지 못했다). Yammer는 유출된 사적 메일이라 쓰지 않는다. Allegro는 함수형이 아니라 언어 선택 사례이므로 쓰지 않는다.
- 인쇄하지 않을 것: Mehlhorn의 η²와 178%, Uesbeck 참가자 수, Bagwell의 연도, "What Color Is Your Function?"의 연도·URL(이름은 불러도 된다), Minsky를 CACM 글로 인용하기, "50 times more effective".
- Reddit·HN 인용은 의견으로 적고 닉네임과 연도를 단다. 장마다 최대 2개.
- 마이크로벤치마크는 "이 노트북에서" 잰 것이고 방향만 말한다. 수치 옆에 JDK와 기계를 적는다.
- 책의 정직한 논지는 "FP는 추론하기 쉬운 조각과 드러나는 실패를 준다"이지 "버그가 준다"가 아니다.

### 커뮤니티의 걸림돌 → 다루는 곳

| 걸림돌 | 장 | 방법 |
|---|---|---|
| `Left`인데 커밋된다 | 1, 12 | 재현, 타입별 표, 경계에서 한 번 번역 |
| "monad"에서 멈춘다 | 7 | 세 번 쓴 뒤 이름 붙이기, 부품 두 개와 법칙 하나만 |
| hello world 다음이 없다 | 11~17 | 같은 서비스를 DB·은행과 함께 |
| 변이 없이 어떻게? | 3, 4 | "여전히 바뀌는 것"(지역 변수, builder, DB)을 분명히 |
| 스택 트레이스 | 14, 18 | 순수 함수와 effect 런타임을 나눠 실제 출력으로 |
| 도입한 사람이 떠난다 | 18 | 6개월 뒤 누가 읽는가를 결정 질문으로 |
| Kotlin 오류 처리에 합의가 없다 | 6, 7 | 한 가지 기준과 선택표 |
| `Try<Option<T>>` | 6 | 감싸지 않을 것의 목록 |
| `runCatching`이 취소를 삼킨다 | 13 | 재현하고 고친다 |
| anemic domain model인가 | 9 | 양쪽을 들은 뒤 불변식으로 가르기 |
| effect가 앱을 삼킨다, 어댑터가 약점이 된다 | 17, 18 | 한 핸들러에만 끼우기, 경계의 값 |
| Loom이면 필요 없나 | 18 | 여섯 문제로 나눠 표로 |

### 실행 목록

저술 전에 모두 짜고 돌린다. 하나는 작게(대부분 80줄 이하, 앱 실행은 테스트 하나). 언어 칸: J=Java, K=Kotlin, S=Scala, T=TypeScript. **DB**는 Postgres 컨테이너, **Bank**는 시뮬레이터가 필요하다. 기대가 틀리면 계획을 고친다.

| ID | 장 | 언어 | 무엇을 보이나 | 기대 |
|---|---|---|---|---|
| E00 | — | 전부 | 버전 표, 네 앱이 `S-1002`의 $480.00에 같은 JSON을 돌려주는지, 거절 표 전부가 같은지(공통 시나리오 스크립트) | 네 앱의 상태 코드와 본문이 같다 |
| E01a | 1, 12 | J, K · DB | `@Transactional` 메서드가 JPA 엔티티의 잔액을 줄인 뒤 돌려주는/던지는 것별 결과: 정상, unchecked 예외, checked 예외, Vavr `Either.left`, Vavr `Try.failure`, Arrow `Either.Left`, `kotlin.Result.failure` | 커밋: 정상, checked 예외, 두 `Left`, `kotlin.Result`. 롤백: unchecked, Vavr `Try` |
| E01b | 1 | J · DB | `EitherPayoutService`로 `S-1001`이 $480.00 요청. 응답과 두 테이블을 앞뒤로 | 거절인데 잔액 1240.00 → 760.00, 새 지급 행 0. 모의 저장소를 쓴 단위 테스트는 통과 |
| E01c | 1 | J · DB | `app-oop`의 예외 버전으로 같은 요청 | 409, 잔액 1240.00 |
| E02a | 2 | J | 시계를 안에서 읽는 `feeLegacy`/월 경계 함수를 12월 31일 23:59:59와 1월 1일에 돌린 뒤, `now`를 받는 판과 비교 | 앞은 같은 인자에 다른 답, 뒤는 언제나 같다 |
| E02b | 2 | J | 호출을 값으로 바꿔 보기: `feeFor(x) + feeFor(x)` 대 변수로 뺀 것. 로그를 남기는 판은 줄 수가 달라진다 | 순수 판만 출력이 같다 |
| E03a | 3 | J, K | 얕은 불변: record 안의 `ArrayList`를 밖에서 고치기, `List.copyOf`로 막기, Kotlin `List`를 `MutableList`로 되돌려 고치기 | 첫째와 셋째는 바뀌고 `copyOf`는 안 바뀐다 |
| E03b | 3 | J | 가변 `Payout`을 `HashSet`에 넣고 상태를 바꾼 뒤 찾기 | `contains`가 false |
| E03c | 3 | K | JMH: 10,000개를 하나씩 더하기(`ArrayList`, 매번 전체 복사, `PersistentList.adding`, builder)와 합계 순회. `-prof gc` | 전체 복사는 자릿수가 다르게 느리다. persistent는 그 사이, builder는 `ArrayList`에 가깝다. 순회는 `ArrayList`가 빠르다. 배수는 재기 전에 적지 않는다 |
| E04a | 4 | J | 판매자별 이달 합계를 루프, stream, 이름 붙인 함수로. 같은 결과 | 셋이 같다 |
| E04b | 4 | J, K | 게으름: `Stream`에 끝 연산이 없으면 아무 일도 없다, 두 번 쓰면 예외, 원소별로 흐르는 순서. Kotlin `List.map`은 즉시, `Sequence`는 게으르다 | 로그 순서로 보인다 |
| E04c | 4 | J | 재귀로 쓴 합계가 큰 목록에서 `StackOverflowError`, `reduce`는 정상 | JVM은 꼬리 호출을 없애지 않는다. Kotlin `tailrec`은 된다 |
| E05a | 5 | J | `Payout`에 새 상태 `Returned`를 더하고 `default` 없는 `switch`와 있는 `switch`를 컴파일 | 앞은 컴파일 오류(메시지를 싣는다), 뒤는 조용히 통과 |
| E05b | 5 | J | 컴포넌트 11개짜리(그중 넷이 상태에 따라 비는) `PayoutRow`로 만들 수 있는 모순 상태 세 개가 컴파일되고 실행됨. sealed 판에서는 쓸 수 없음 | — |
| E06a | 6 | J | `Result` 전체(약 50줄)와 `decide`의 규칙 네 개. 표본 판매자 네 명의 결과표 | 표본표와 같다 |
| E06b | 6 | J | checked exception을 던지는 메서드를 `map`에 넣어 컴파일 오류 | "unreported exception" |
| E06c | 6 | J | `Result<Optional<…>, Exception>`을 끝까지 민 코드와 기준대로 줄인 코드 | 같은 동작, 줄 수 비교 |
| E07a | 7 | K | `either`/`bind`/`ensure`로 쓴 `decide`. 표본표와 같음. 디컴파일하지 않고 `raise`가 뒤 코드를 건너뛰는 것을 로그로 | `Left` 뒤의 줄이 실행되지 않는다 |
| E07b | 7 | K | 나쁜 필드 셋을 가진 요청: `bind` 사슬 대 `zipOrAccumulate` | 1개 대 3개의 오류 |
| E07c | 7 | J, K | `Optional`·`Stream`·`Result`의 `flatMap` 나란히. 결합 법칙 한 번 확인 | 묶는 순서를 바꿔도 같다 |
| E08a | 8 | J, K | `Money.parse`·`Memo.parse` 입력표(`"480.00"`, `"480"`, `"4.8.0"`, `"-1.00"`, `"1e3"`, `""`, 36자 memo) | 표로. `"480"`을 받을지는 여기서 정한다(기본: 받는다) |
| E08b | 8 | K | 비공개 생성자를 `copy`로 뚫는 data class(경고·동작)와 `@ConsistentCopyVisibility`. 이 책이 일반 class를 고른 이유 | Kotlin 2.5.0에서 기본값이 어떤지 확인 |
| E08c | 8 | J | record 생성자의 검증은 언제나 도나(`withX` 포함) | 돈다 |
| E09a | 9 | K, J | `decide`·`approve`·`reject`·`settle`의 전이표. 컴파일되지 않는 호출(`settle(inReview, …)`)의 오류 문구 | 타입 불일치 |
| E09b | 9 | K | Decider: `Command`·`Event`, `decide`·`evolve`·초기 상태. 이벤트 네 개를 접어 `Paid` | `fold`로 같은 상태 |
| E10a | 10 | K | Kotest property: `fee`의 성질(최소·최대·`net + fee == amount`), `BigDecimal` 오라클과 비교. 씨앗 결함 `feeForV0`(`double` 곱) | 오라클 비교가 반례를 찾고 줄인다. 어떤 금액인지는 실행이 정한다 |
| E10b | 10 | K | 무작위 명령열로 잔액 보존: `available + 살아 있는 지급의 합 = 처음 잔액`. 씨앗 결함 `settleV0`(끝난 지급을 다시 정산하면 또 돌려준다) | 짧은 반례로 줄어든다. 고친 판은 1,000회 통과 |
| E10c | 10 | K | JSON round-trip, 상태 → row → 상태 round-trip | 통과. row는 E11b와 같은 매퍼 |
| E11a | 11 | K | 같은 workflow 테스트를 모의 객체(MockK 없이 손으로 쓴 fake)와 순수 `decide` 테스트로. 각 줄 수와 준비물 | 순수 쪽은 fake가 없다 |
| E11b | 11 | K · DB | `JdbcClient` 저장소가 다섯 상태를 저장하고 되읽는다. 모르는 status 문자열은 예외 | — |
| E11c | 11 | K · DB · Bank | `app-kotlin`의 끝에서 끝: $480.00 PAID, $2,500.00 IN_REVIEW, 거절, 재전송(200) | 정전의 JSON |
| E12a | 12 | K · DB | `Tx.either`로 `Left` → 롤백. 일부러 **쓰기 뒤에** `Left`를 내는 블록으로 확인. `decide`가 쓰기 앞이면 커밋돼도 해가 없음도 확인 | 롤백, 잔액 그대로 |
| E12b | 12 | K · DB | `S-1001`(한도까지 $300.00 남음)에 $300.00 두 건을 동시에. 잠금 있는 판과 없는 판 | 없는 판은 둘 다 승인되어 한도를 넘는다. 있는 판은 하나만 |
| E12c | 12 | K · DB | 트랜잭션 안에서 DB 예외를 잡아 `Either`로 바꾸고 계속하기 | Postgres의 "current transaction is aborted" 류 오류. 정확한 문구는 캡처 |
| E12d | 12 | J, K · DB | `@Transactional`을 단 `suspend fun`이 무엇을 하나(`kotlinx-coroutines-reactor` 유무) | 조합에 따라 다르다. 책은 피하라고만 하고 관찰을 한 문장으로 |
| E13a | 13 | K · Bank | `slow, ok`: 첫 송금이 시간 제한에 걸리고 같은 키로 재시도 | attempts 2, transfers 1. 키를 새로 만드는 판은 transfers 2 |
| E13b | 13 | K · Bank | `down` 네 번 뒤 앱이 202 `APPROVED`. `resendStuck`이 `PAID`로 | 시도 4번, 간격 약 100·200·400 ms |
| E13c | 13 | K | `runCatching`과 재시도 루프 안에서 취소: 작업이 취소되지 않고 계속 시도한다. `Either.catch` 판과 비교. `withTimeout`의 `TimeoutCancellationException`이 어떻게 다뤄지는지도 | `runCatching`은 삼킨다. `Either.catch`가 다시 던지는지 확인(리서치에서 미확인). `withTimeoutOrNull`을 쓴 최종 코드의 근거 |
| E13d | 13 | K · Bank | 송금 중 취소해도 session이 닫힌다(`resourceScope`). 닫지 않는 판은 다섯 번째 요청이 429 | openSessions 0 대 4 |
| E13e | 13 | K · Bank | `resendStuck`: 멈춘 지급 6개를 3개씩 병렬로 | 동시에 열린 session 최대 3 |
| E14a | 14 | K | `Future`/`Deferred`는 만들자마자 시작하고 `Plan`은 만들어도 아무 일이 없다. 같은 값을 두 번 실행 | 로그 1줄 대 0줄 대 2줄 |
| E14b | 14 | K | 1판 `Plan`(함수 감싸기)으로 workflow, `retry`, `bracket`. 표본 네 건 | E07a와 같은 결과 |
| E14c | 14 | K | `flatMap` 100,000번: 1판은 `StackOverflowError`, 2판(데이터 + 해석기)은 통과 | 1판의 깊이는 기계마다 다르다 |
| E14d | 14, 18 | J, K, S, T | 가장 안쪽의 defect 하나가 남기는 스택 트레이스: 순수 함수, `Plan` 2판, ZIO, Effect | 줄 수와 우리 코드가 보이는 줄. 18장은 이 결과만 인용 |
| E15a | 15 | S | ZIO 값을 만들기만 하면 조용하다, 실행하면 한 번. `Future`와 비교 | — |
| E15b | 15 | S | `decide`(Either) → `ZIO.fromEither`, 오류 채널, `catchSome`/`catchAll`, 남은 오류 타입. `die`한 defect는 `catchAll`에 안 잡힌다 | 컴파일 오류 하나(처리하지 않은 요구 환경)도 캡처 |
| E15c | 15 | S · DB · Bank | `app-zio`로 `S-1002` $480.00과 거절들 | E00과 같음 |
| E16a | 16 | S · Bank | `Schedule`·`timeoutFail`로 E13a·E13b와 같은 각본 | 같은 숫자 |
| E16b | 16 | S · Bank | 송금 중 interruption: finalizer가 돌고 session 0 | E13d와 같은 결과를 별도 코드 없이 |
| E16c | 16 | S | `attemptBlocking`에 건 timeout은 막는 호출이 끝날 때까지 돌아오지 않고, `attemptBlockingInterrupt`는 돌아온다 | 3초 대 약 2초 |
| E16d | 16 | S | `TestClock`으로 재시도 간격을 실제로 기다리지 않고 시험 | 0.7초치 대기가 즉시 |
| E16e | 16 | S · DB | `transaction` 도우미: 실패·interruption 모두 롤백 | 잔액 그대로 |
| E17a | 17 | T | Effect 값의 게으름을 `Promise`와 비교. `Effect.gen`으로 쓴 workflow, `catchTag` 뒤 타입에서 오류가 사라짐, 빠뜨린 서비스의 컴파일 오류 | 문구 캡처 |
| E17b | 17 | T · Bank | E13a·E13b·E13d와 같은 각본: `retry`·`timeout`·`acquireRelease`·`forEach` concurrency 3. `fetch`에 `AbortSignal` 연결 | 같은 숫자, session 0 |
| E17c | 17 | T | `Schema`로 요청 파싱, 오류를 모두 모으는 설정 | 오류 3개. 정전의 필드 코드로 번역 |
| E17d | 17 | T · DB · Bank | 평범한 `node:http` 핸들러 하나 안에서만 Effect 실행. 층(layer)은 시작할 때 한 번 | E00과 같음 |
| E17e | 17 | T | 테스트 시계로 재시도 시험 | 즉시 |
| E18a | 18 | 전부 | 네 앱의 줄 수(도메인, workflow, 저장소, 은행, 조립)와 직접 의존성 수. `cloc` | 표. 품질의 척도가 아니라고 적는다 |
| E18b | 18 | J, K, S | JMH: `decide` 하나를 예외, `Either`, ZIO로 감싼 비용(거절되는 경우와 되는 경우) + DB 왕복 하나의 시간 | 나노초~마이크로초 대 밀리초 근처. 예외가 언제 비싼지(스택 깊이)는 실측만 |
| E18c | 18 | J | 같은 workflow를 virtual thread 위의 평범한 Java로: 은행 호출 1,000개 동시. platform 200개 풀과 비교 | virtual 쪽 전체 시간이 짧다. "비동기만 필요했다면 여기서 끝"의 근거 |

실행 요령: 시간 측정(E03c, E13b, E16c, E18b, E18c)은 다른 일과 겹치지 않게 하나씩. 프로젝트와 스크래치 밖에 쓰지 않고, 띄우지 않은 프로세스를 끝내지 않는다. 새로 클론해 처음부터 한 번 돌려 본다.

### 저술 묶음 제안 (5명)

| 묶음 | 장 | 합계 | 성격 |
|---|---|---|---|
| A | 1~4 | 9,600 words | Java, 문제 제기와 기초 |
| B | 5~8 | 10,000 words | 타입과 오류, Java에서 Kotlin으로 건너가기 |
| C | 9~11 | 8,100 words | 규칙과 껍데기 |
| D | 12~14 | 8,400 words | 트랜잭션, 바깥 세계, 직접 만든 effect |
| E | 15~18 | 11,800 words | ZIO, Effect, 판단 |

동시에 넷까지만 돌리면 E를 마지막에 두고 D의 초안을 읽힌다(같은 시나리오를 다시 부르는 문장이 많다). 사실 검수는 묶음마다 앞 두 장과 나머지로 나눈다. 14장과 15~17장의 코드는 이름 하나까지 맞아야 하므로 검수자가 캡처와 함께 대조한다.

## 실행 결과와 정정 (2026-12-31, 저술가는 이 절을 먼저 읽는다)

**우선순위: `code/`의 실제 파일과 `code/captures/` > 이 절 > 위의 계획.** 위의 "기대"와 어긋나면 캡처를 따른다. 책에 싣는 코드는 아래 파일에서 옮기고, 출력은 캡처에서 옮긴다(줄이면 줄였다고 `…`로 표시). 캡처에 없는 출력이나 수치를 쓰지 않는다. 모든 실행은 Apple M2 Pro, macOS, JDK 25.0.5.1에서 했다.

### 전체
- **E00:** 네 앱이 요청 13개(성공, 재전송, 거절 전부, 은행 거절, `slow`→`ok`, `down`×4)에 바이트까지 같은 응답과 같은 테이블을 남겼다. 은행은 앱마다 시도 8번, 송금 2번, 열린 session 0. 1·15·17·18장이 한 문장씩 쓸 수 있다.
- `bankReference`는 `PAID`일 때만 JSON에 있다. `FAILED` 응답에는 이유가 없다(행의 `reason`에는 `ACCOUNT_CLOSED`).
- 남는 틈(네 앱 공통, 정직하게 적을 곳 12·13장): 서로 **다른** 두 판매자가 같은 새 `payoutId`를 같은 순간에 보내면 잠그는 행이 달라 기본 키 충돌로 500이 난다고 추론한다(돌려 보지 않음, 돈은 움직이지 않음). session을 여는 답을 잃으면 그 session은 은행이 만료시킬 때까지 샌다. 재전송에 나이 제한이 없어 은행이 멱등 키를 잊으면 두 번 보낼 수 있다. 검토 승인은 판매자 상태와 한도를 다시 보지 않는다(금액은 이미 묶이고 세어졌다).
- 이중 지급을 막는 것은 같은 `Idempotency-Key`와 트랜잭션 2의 재확인이다. 자바 앱의 `resendStuck`은 `StuckPayoutJob`.

### 1장
- 파일: `app-oop/src/main/java/fairground/oop/PayoutService.java`(예외 판 `open`), `app-oop/src/test/java/fairground/either/EitherPayoutService.java`(`BROKEN ON PURPOSE`), `PayoutProcessor`가 트랜잭션 1 → 은행 → 트랜잭션 2. 캡처 E01b, E01c.
- mock 넷은 `SellerRepository`, `PayoutRepository`, `FeePolicy`, `Clock`. 은행이 아니다.
- **"잔액을 단언했으면 잡았을 것"이라고 쓰지 않는다.** mock 테스트에서는 두 판 모두 메모리 속 판매자가 760.00이 된다. mock에는 롤백이 없다.
- 409 응답 자체는 옳다. 커밋이 끝난 뒤 controller가 `Left`를 옮긴 것이다. 두 `open`은 `reserve`에서도 다르다: 예외 판은 `seller.reserve(amount)`가 던지고, Either 판은 먼저 비교해 `Left`를 돌려준다.
- 규칙 순서는 계획의 1~6 그대로다. `reserve`(규칙 5) 뒤에 한도(규칙 6)를 본다.
- ZIO 미리 보기는 `PayoutWorkflow.scala`의 `requestPayout` 첫 여덟 줄(`def`부터 `payout <- finish(step)`까지, 닫는 `} yield payout`을 더하면 아홉 줄). 본문은 "a few lines"로.

### 2~6장
- E02a: 옛 판은 4700.00이었다가 1초 뒤 0.00. 시계는 시스템 시계를 대신하는 static 필드다. E02b: 로그 판은 2줄 대 1줄.
- E03b: `contains`도 `remove`도 false인데 size는 1. E03c는 아래 표.
- E04a: `S-1001`=4700.00, `S-1002`=2980.00(지어낸 항목 둘을 더한 자료). E04c: 자바는 꼬리 위치 재귀도 1,000,000에서 넘친다. Kotlin `tailrec`과 `reduce`는 끝난다.
- E05a 문구: "the switch expression does not cover all possible input values". `default` 판은 컴파일되고 돌려받은 지급을 한도에 넣어 센다. E05b: sealed로도 `new Paid(…, null, …)`은 **컴파일된다**. 자바의 null 이야기를 정직하게.
- E06a: `Result.java`는 40줄. E06b 문구: "unreported exception NotADecimal; must be caught or declared to be thrown". E06c: `Result<Exception, Optional<…>>`(오류가 먼저) 34줄 대 15줄.
- 메서드 코드는 `core-java`, `labs-java/src/main/java/fairground/labs/chNN`, 컴파일 실패용은 `runs/broken/`.

### 7~10장
- E07a·b·c는 기대대로. 파일은 `core-kotlin/…/Rules.kt`, `labs-kotlin/…/ch07`.
- E08a: `"480"`, `"480.5"`, `"0480.00"`, `"0"`은 받는다. E08b: Kotlin 2.5.0에서 비공개 생성자를 가진 data class의 `copy`는 선언과 호출 모두 **경고**이고 동작한다(뒤에 오류가 된다고 말한다). `@ConsistentCopyVisibility`를 붙이면 지금 오류. 책의 `Memo`는 일반 class라 `copy`가 없다.
- E09a: 전이표와 언어마다 거절되는 호출 셋. E09b: 이벤트는 `Requested`, `Approved`, `BankSilent`, `Paid`. `BankSilent`는 상태를 바꾸지 않아 이력만 기억한다.
- **E10a(10장 오프닝):** `feeForV0`은 500,000개 금액 중 675개에서 1 cent 틀린다. 가장 작은 것은 $58.50(0.58, 옳은 값 0.59). 씨앗 480으로 1,000번은 **아무것도 못 찾고**, 10,000번은 1,571번째에 $1,355.50을 찾았다. Kotest의 기본 축소는 이를 줄이지 못했고, 직접 쓴 shrinker가 58.50으로 줄였다. "속성 테스트가 알아서 찾고 줄여 준다"고 쓰지 않는 근거로 그대로 싣는다.
- **E10b:** 최소 반례는 `[Request(10.00), BankDeclines(0), BankAccepts(0)]`: 환불한 돈을 또 **지급**한 것이다(이중 환불이 아니다). 처음 잔액 8500.00이 8510.00이 된다. Kotest의 목록 축소는 18개에서 멈췄고 `simplerMoves`가 셋으로 줄였다. `settle`은 1,000 sequence(효과 있는 이동 3,600) 통과.
- E10c: 상태→row→상태는 `app-kotlin`의 실제 매퍼(`PayoutRow.kt`의 `toRow`/`toPayout`), 요청은 문자열 셋의 왕복이다. "JSON round-trip"이라고 쓰지 않는다. 캡처의 "SUCCESS"는 결함판 시험에서는 "의도대로 결함을 찾았다"는 뜻.

### 11~13장 (`app-kotlin/src/main/kotlin/fairground/app/`)
- `RequestPayout`은 `Receipt(payout, isNew)`를 돌려준다. `Payout`만으로는 200과 201/202를 가를 수 없다. `SendPayout`은 은행 + 트랜잭션 2이고 요청·검토·재전송이 함께 쓴다. `Tx`에는 거절할 수 없는 일을 위한 `execute`도 있다.
- E11a: `DecideTest` 17줄에 fake 없음, `RequestPayoutTest` 38줄 + `Fakes.kt` 39줄.
- JDBC는 막는 호출이라 `Dispatchers.IO`로 옮긴다(Spring은 suspend handler를 `Dispatchers.Unconfined`에서 돌린다). JDBC 중에 취소하면 그 블록은 끝나고 커밋된 다음 취소된다.
- **E01a 표(12장이 정본):** 커밋 = 정상, checked 예외, Vavr `Left`, Vavr `Try.failure`(**checked** 예외를 담은 것), Arrow `Left`, `kotlin.Result.failure`. 롤백 = unchecked 예외, `Try.failure`(unchecked), 이미 실패한 `CompletableFuture`. "Vavr `Try`는 롤백"이라고만 쓰면 틀린다.
- E12b: 잠금이 없으면 한도를 넘고(5300.00/5000.00) 잔액도 한 번만 준다(940.00, 두 건이면 640.00이어야 한다): 갱신 손실. 같은 `payoutId` 둘은 잠금 없이는 `DuplicateKeyException`, 있으면 "found".
- E12c: 쓰고 나서 DB 예외를 잡고 그냥 돌려주면 "finished"라고 하지만 쓴 것이 사라진다(조용한 롤백). 이어서 SQL을 더 보내면 "current transaction is aborted, commands ignored until end of transaction block".
- E12d: `kotlinx-coroutines-reactor`가 있으면 본문에 트랜잭션이 아예 없고, 없으면 첫 중단에서 커밋된다. 어느 쪽도 뒤의 예외가 되돌리지 못한다. `tx.either` 안에서 은행을 부르면 suspend가 아니라 컴파일되지 않는다(문구 캡처).
- E13a: 같은 키는 시도 2·송금 1, 새 키는 송금 2. `slow` 네 번은 8.7초, 시도 4·송금 1. E13b: 시도 +0, 165, 422, 885 ms(간격마다 답 시간 약 60 ms 포함), 202, 뒤에 `resendStuck`이 `PAID`로.
- E13c: `runCatching`은 취소와 `withTimeout`의 시간 초과를 값으로 바꾼다. `Either.catch`는 둘 다 다시 던진다. 그래서 `Either.catch { withTimeout(…) }`은 `Left`를 주지 않고 coroutine이 취소된 것처럼 조용히 끝난다. `withTimeoutOrNull`을 쓰는 이유다.
- E13d: 새는 판은 session 4개가 남고 다섯째가 429, `resourceScope`는 0. **`await()`는 전화를 끊지 않는다:** `cancel(false)`를 부르고 JDK client는 `cancel(true)`에만 끊는다. `BankApi.kt`의 `sendCancellable`이 고친다.
- `install`은 여는 동안 취소를 막으므로 여는 데 2초 제한이 따로 있다. 10초 제한은 여는 것과 시도 전부를 덮고 **닫는 것은 덮지 않는다**(늦은 닫기가 받은 답을 버리지 않게). 최악은 약 12초. 여는 중의 429는 재시도하지 않는다.
- E13e: 6건 정산, 동시에 최대 3 session. 재전송은 `@Scheduled`로 30초마다.
- 클라이언트가 끊어도 처리가 취소되는지는 시험하지 않았다. 쓰지 않는다.

### 14장 (`plan/src/main/kotlin/fairground/plan/`)
- `v0`(`R` 없음) → `v1` → `v2`(`Plan.kt` 69줄 + `Interpreter.kt` 73줄). **`v1/Plan.kt`는 43줄, 빈 줄을 빼면 35줄**(package·import 포함). 제목은 그대로 두고 본문이 이 수를 밝힌다.
- 연산자는 확장 함수다(`R`·`E`의 변성 때문에 멤버가 될 수 없다). 환경이 필요한 단계는 `Plan { env -> … }`. 혼자 돌릴 때는 `run(Unit)`.
- `retry`에는 기다림이 없고 `Plan`에는 시간 제한·취소·병렬이 없다. `retry(3)`이 포기하면 지급은 `Approved`로 남는다.
- E14c: 1판은 1,000번은 되고 100,000번에서 넘친다. 2판은 왼쪽·오른쪽 중첩 모두 100,000번 통과. 2판의 안전은 `flatMap` 사슬에 한한다.
- **E14d(같은 버그: 잔액 60.00에서 480.00을 묶기, 함수 `requestPayout` → `openPayout` → `reserveBalance`):**

| 판 | 전체 줄 | 우리 코드 줄 | 세 함수 이름 |
|---|---|---|---|
| 순수 함수, Java / Kotlin | 8 / 9 | 7 / 8 | 모두 |
| `Plan` v2 | 11 | 10(그중 4는 `Plan` 자신) | `reserveBalance`만 |
| ZIO, 예외 자신의 스택 | 11 | 4 | `reserveBalance`만 |
| ZIO, `Cause.prettyPrint` | 10 | 9 | 모두(할 일이 남은 단계만. 넘기기만 하는 단계는 빠진다) |
| Effect, 오류 자신의 스택 | 16 | 4 | 없음 |
| `Effect.gen`, `Cause.pretty` | 4 | 3 | 없음 |
| `Effect.fn("name")`, `Cause.pretty` | 10 | 9 | 모두 |

  "effect system은 스택 트레이스를 잃는다"고 쓰지 않는다. 라이브러리의 추적을 찍으면 나온다. Node는 `--stack-trace-limit=100`으로 돌렸다.

### 15~16장 (`app-zio/src/main/scala/fairground/zio/`, 코어는 `domain/`)
- 중괄호와 `if (x) a else b`로 통일. 다른 Scala 코드는 들여쓰기 문법을 쓰기도 한다고 한 문장.
- `PayoutStore`의 메서드는 `transaction(work: PayoutTx => IO[E, A])` 하나이고 조회·저장은 `PayoutTx`에 있다. 그래서 트랜잭션 밖의 호출은 컴파일되지 않는다. Effect 판도 같다. Kotlin 판은 주석의 약속일 뿐이다. 좋은 비교거리.
- `requestPayout`이 `Payout`만 돌려주므로 handler가 id를 먼저 조회해 200을 가른다. 동시에 온 첫 요청들은 상태 코드가 어긋날 수 있다(지급은 하나). Kotlin의 `Receipt`가 이 점은 낫다. 나란히 놓을 때 밝힌다.
- ZIO·Effect는 `now`를 트랜잭션 앞에서, Kotlin은 잠금을 얻은 뒤에 읽는다.
- E15b: 없는 환경의 `ZLAYER ERROR` 캡처가 싣기 좋다. defect는 `catchAll`을 지나친다.
- E16a: `slow,ok`는 시도 2·송금 1·2.25초. `down`×4는 1.0초 뒤 202, 시도 0/163/428/890 ms. E16b: 1~6 ms에 멈추고 session 0.
- **E16c(3초 걸리는 호출, 2초 제한):** `attemptBlocking` 3.02초, `+disconnect` 2.01초(호출은 뒤에서 계속된다), `attemptBlockingInterrupt` 2.01초. JDBC `pg_sleep(3)`은 interrupt 판도 3.02초: pgjdbc는 interruption을 듣지 않는다. 늦게 와도 답은 `None`.
- E16d: 가상 시각 0, 100, 300, 700 ms. 말 없는 은행은 0, 2100, 4300, 6700 ms. 실제 0.165초. E16e: 실패·defect·interruption 모두 롤백.
- DB 호출은 일부러 보통 `attemptBlocking`이다. 행 잠금을 기다리는 fiber는 잠금이 풀릴 때까지 멈추지 않는다. `transaction` 안에 `timeout`을 두지 않는다. 10초 제한은 ZIO·Effect에서는 닫기까지 감싸고, 닫기가 조금 넘길 수 있다.
- HTTP는 zio-http 3.12.1. `R`이 두 서비스의 교집합 `&`인 것과 Effect의 유니온 `|`는 같은 뜻의 반대 표기다(17장).

### 17장 (`app-effect/src/`, 연습은 `app-effect/labs/`)
- 코어 `domain.ts`는 아무것도 import하지 않고 자체 `Result`를 쓴다. `Schema`는 가장자리 `request.ts`에. `BankUnavailable`만 `Data.TaggedError`이고 거절은 평범한 `_tag` 객체다. `catchTag`는 둘 다 된다. 드라이버는 `pg` 8.23.1. Node 26이 `.ts`를 바로 돌린다.
- E17b: `down`×4는 +0/158/416/875 ms. 중단한 송금 다섯은 1~2 ms에 멈추고 session 0, **그래도 `transfers`는 1**(돈은 되돌아오지 않는다). `signal`을 넘기지 않으면 서버 쪽 요청이 열려 있다.
- E17c: 기본(`errors: "first"`)은 1개, `"all"`은 3개. E17e: 가상 0/100/300/700, 실제 5 ms.
- `Effect.retry({ schedule, times: 3 })`이 시도 4번. 재시도가 `BankUnavailable`에만 걸리는 것은 그 오류뿐이기 때문이다. `Declined`는 성공 값.
- handler 밖에도 `resendStuck`을 돌리는 60초 타이머가 하나 있다. 클라이언트가 끊어도 지급은 중단되지 않는다(`runPromise`에 signal을 주지 않았다). SQL은 끝날 때까지 기다린다.
- 닫는 연습은 `labs/exercise-v3.txt` → `labs/exercise-v4.ts`(각 7줄, `Context.Tag`→`Context.Service`, `fork`→`forkChild`, `yield* fiber`→`Fiber.join`, `catchAll`→`catch`). 둘 다 컴파일했다.

### 18장
- E18a(줄 수: 빈 줄·주석·import 제외, 검토 기능 제외): app-oop 514, app-kotlin 699, app-zio 640, app-effect 782. 함수형 판이 **더 길다**. 가장 큰 몫은 저장소: 21줄(JPA) 대 169~207줄(손으로 쓴 SQL과 매핑). 규칙은 156~188로 비슷하다. effect가 아니라 JPA를 버린 값이라고 갈라 말한다.
- E18c(200 ms 걸리는 막는 호출 1,000개): platform 200개 풀 1,077~1,127 ms, virtual thread 278~296 ms.
- **E18b**(결정 하나, 평균 시간 ns, 할당 B; JDK 25, Apple M2 Pro): 승인 — 예외 판 9.0/88, `Result` 10.2/104, ZIO로 감싸 실행 89.6/816. 거절 — `Result` 2.4/40, ZIO 112.6/860, 예외 626.7/728, 100 프레임 더 깊은 곳의 예외 6,883/2,792. 같은 연결로 Postgres 한 행 읽기 약 159,700 ns. 결론: 어느 것도 요청 하나에서는 보이지 않는다. 마이크로벤치마크이고 방향만 말한다.
- **E03c**(3장. µs/op, bytes/op):

| 하는 일 | 100개 | 10,000개 |
|---|---|---|
| `ArrayList`에 더하기 | 0.603 / 3,800 | 29.7 / 408,968 |
| persistent builder에 더하기 | 0.318 / 3,264 | 43.3 / 289,353 |
| `PersistentList`에 하나씩 | 0.895 / 18,000 | 102.4 / 2,082,961 |
| 매번 전체 복사 | 2.543 / 48,384 | 16,582 / 400,840,212 |
| `ArrayList` 합계 | 0.045 | 5.02 |
| `PersistentList` 합계 | 0.347 | 24.2 |

  원소는 미리 만든 `Long`이다. 100개에서는 매번 복사해도 2.5 µs다(대부분의 요청이 여기 있다).

## 챕터 목록

### 1장. The Payout That Committed
- **핵심 질문:** 이미 잘 도는 Spring 서비스에 FP가 줄 것이 있나, 그리고 무엇을 치르나?
- **주요 내용:**
  - Fairground와 `app-oop`의 지급 요청: controller, service, JPA 엔티티, 예외. 괜찮은 코드라고 인정한다. 그 안에서 읽기 어려운 것 셋(언제 잔액이 바뀌나, 무엇이 실패하나, 왜 테스트에 mock이 넷인가)
  - 오류를 Vavr `Either`로 바꾼 리팩토링. 테스트는 통과하고 `S-1001`의 잔액 $480.00이 사라진다(E01b). 서로 모르는 네 사람이 같은 벽에 부딪혔다(#36128 인용)
  - FP가 무엇인가를 한 문단으로: 금지가 아니라 접착제(Hughes). 값을 계산하는 부분과 세상을 바꾸는 부분을 가르는 습관. 이미 쓰고 있는 것(stateless service, stream)
  - 근거를 솔직하게: Ray와 Berger를 같은 단락에서. 효과는 아주 작고 없을 수도 있다. 이 책이 약속하는 것과 아닌 것
  - 책의 길: 같은 서비스를 네 번. ZIO 판 여덟 줄 미리 보기
- **독자가 얻는 것:** 책 전체의 질문 하나와 과장 없는 기대치
- **전제·인계:** (Spring, JPA 실무) → 예제의 규칙·표본 판매자, "거절인데 커밋됐다", 근거에 대한 태도
- **실행:** E01b, E01c (E01a의 표는 12장)
- **그림:** Figure 1. 지급 요청의 두 트랜잭션과 은행 호출
- **주의:** `app-oop`은 `seller.reserve(amount)`로 잔액을 먼저 줄이고(엔티티가 규칙 5를 지킨다) 그다음 월 한도를 본다. 예외 판에서는 이 순서가 안전했다는 점이 이 장의 핵심이다. 장 끝에서 예외 버전으로 되돌린다. "JPA가 문제"로 읽히지 않게 한다. 값이 바뀐 것은 dirty checking이고 커밋된 것은 롤백 신호가 없어서다
- **오프닝 기법:** 실패 장면(in medias res) — 거절 응답과 줄어든 잔액
- **클로징 기법:** 풀리지 않은 질문 — "무엇이 이 메서드에 거짓말을 시켰나?"
- **스캐폴드 유형:** 사례 분석형
- **예상 분량:** 2,500 words
- **글자 목표(공백 제외, 코드 포함):** 약 14,200자, 그중 코드 3,000자

### 2장. Functions You Can Take at Their Word
- **핵심 질문:** 시그니처만 보고 믿을 수 있는 함수는 무엇이 다른가?
- **주요 내용:**
  - 판별법 하나: 이 호출을 그 결과로 바꿔도 되는가(Strachey). E02b
  - 숨은 입력(시계, 난수, 필드, DB)과 숨은 출력(로그, 변이, 예외). 월말 23:59의 한도 계산(E02a)
  - 숨은 입력을 인자로 꺼내기: `now`, `payoutId`. 어디까지 밀어낼까: 호출자는 여전히 시계를 읽는다
  - 효과 없는 프로그램은 쓸모없다(Peyton Jones). 없애는 것이 아니라 모으는 것. 로그는 어떻게 하나에 대한 실용적 답
  - 전역 함수(모든 입력에 답하는 함수)와 부분 함수. `Money.minus`를 보기로 6장 예고
- **독자가 얻는 것:** 기존 서비스에서 순수한 부분을 가려내는 눈. mock 없는 테스트 첫 개
- **전제·인계:** 1장의 규칙 → pure function, side effect, "숨은 입력을 인자로", `feeFor`
- **실행:** E02a, E02b
- **그림:** 없음(숨은 입력·출력은 표)
- **주의:** 순수 함수라도 틀릴 수 있다. functional core라는 이름은 11장 몫
- **오프닝 기법:** 상황 가정 — 12월 31일 밤에만 깨지는 테스트
- **클로징 기법:** 적용 과제 — 자기 서비스에서 메서드 하나를 골라 숨은 입력을 세어 보기
- **스캐폴드 유형:** 개념 도입형
- **예상 분량:** 2,300 words
- **글자 목표(공백 제외, 코드 포함):** 약 13,800자, 그중 코드 3,500자

### 3장. Data That Stays Put
- **핵심 질문:** 아무것도 바꾸지 않고 어떻게 상태를 다루나?
- **주요 내용:**
  - "이 객체를 누가 바꿨지?"의 비용. JPA 엔티티와 1장의 되돌아보기, `HashSet`에서 사라진 지급(E03b)
  - `final`·record·Kotlin `val`은 얕다(E03a, Glacier 초록 수준으로). `List.copyOf`, read-only 대 immutable 대 persistent
  - 새 값 만들기: `withX`, `copy`. 여전히 바뀌어도 되는 것: 지역 변수, builder, 그리고 DB
  - 비용: 구조 공유가 하는 일과 실측(E03c). 대부분의 요청에서는 `List`로 충분하다. 불변성이 결함을 줄인다는 직접 증거를 찾지 못했다는 고백
  - 독자가 이미 기대는 불변성: 원장과 로그(Helland)
- **독자가 얻는 것:** 어디까지 불변으로 하고 어디서 멈출지의 기준
- **전제·인계:** pure function → 얕은 불변, 새 값 만들기, 컬렉션 세 종류의 구분
- **실행:** E03a~E03c
- **그림:** Figure 1. 구조 공유: 옛 목록과 새 목록이 나누는 마디
- **주의:** Bagwell에게 불변 컬렉션을 귀속하지 않는다. CHAMP 수치를 `HashMap` 비교로 쓰지 않는다. JPA는 불변 엔티티와 잘 맞지 않는다는 말은 11장에서 갚는다
- **오프닝 기법:** 찜찜한 코드 — getter가 돌려준 목록을 호출자가 고친 열두 줄
- **클로징 기법:** 한 문장의 여운 — 데이터베이스만이 우리 대신 기억을 바꾼다
- **스캐폴드 유형:** 문제-해결형
- **예상 분량:** 2,400 words
- **글자 목표(공백 제외, 코드 포함):** 약 14,300자, 그중 코드 3,500자

### 4장. Behavior You Can Hand Over
- **핵심 질문:** 함수를 값으로 주고받으면 클래스로 하던 일 가운데 무엇이 쉬워지나?
- **주요 내용:**
  - Strategy 인터페이스가 람다 하나가 되는 수수료 예. 함수를 받는 함수, 돌려주는 함수, 부분 적용과 생성자 주입은 같은 모양
  - `map`·`filter`·`reduce`를 판매자 합계로(E04a). 게으름(E04b)과 stream 안의 부수 효과가 왜 놀라움을 낳나
  - 재귀와 스택: JVM은 꼬리 호출을 없애지 않는다(E04c). 14장의 씨앗
  - 언제 루프가 나은가: 람다·스트림 연구를 나란히(filter-map-reduce에는 좋고, 복잡한 일에는 아니다. "읽기 쉬워 보임"과 "맞게 읽음"은 다르다)
  - 이름 붙이기: 사슬이 세 단계를 넘으면 함수로
- **독자가 얻는 것:** 추상화의 최소 단위로서의 함수, 멈출 곳
- **전제·인계:** 불변 데이터 → 고차 함수, 게으름(만들기와 실행하기), `map`의 모양
- **실행:** E04a~E04c
- **그림:** 없음
- **주의:** Mehlhorn & Hanenberg는 초록에 있는 것만. "streams are slower"는 JEDI의 문맥(TPC-H)과 함께
- **오프닝 기법:** 정의 뒤집기 — "람다는 짧은 익명 클래스"가 아니라 넘길 수 있는 결정
- **클로징 기법:** 코드 한 줄 남기기 — `flatMap`이 필요한데 `map`밖에 없는 순간
- **스캐폴드 유형:** 비교 대조형
- **예상 분량:** 2,400 words
- **글자 목표(공백 제외, 코드 포함):** 약 14,800자, 그중 코드 4,000자

### 5장. One of These, and Nothing Else
- **핵심 질문:** 타입이 "이 가운데 정확히 하나"를 말할 수 있으면 무엇이 달라지나?
- **주요 내용:**
  - `status` enum과 상태에 따라 비는 nullable 필드 네 개(전체 11개): 만들 수 있는 모순 상태들(E05b)
  - record(모두)와 sealed interface(하나): `Payout`의 다섯 상태를 Java로. 패턴 매칭 switch, 중첩 패턴
  - 완전성 검사: 상태를 하나 더했을 때 컴파일러가 가리키는 자리(E05a). `default`가 그 도움을 끈다
  - 없음도 대안이다: `Optional`과 Kotlin `?`. 필드에 쓰지 않기
  - 다형성과의 거래: 새 종류를 자주 더하면 메서드, 새 연산을 자주 더하면 sealed. OOP가 이기는 자리(플러그인, 외부 확장)
- **독자가 얻는 것:** enum + null 테이블을 sealed로 옮기는 기술과 쓰지 않을 때의 기준
- **전제·인계:** record의 얕은 불변 → sealed hierarchy, exhaustive switch, `Payout`의 다섯 상태
- **실행:** E05a, E05b
- **그림:** Figure 1. Payout의 타입 나무(한 줄에 3개 이하)
- **주의:** "make illegal states unrepresentable"의 출처와 논의는 8장. 전이는 9장. Java에 null이 여전히 있다는 반론을 싣는다
- **오프닝 기법:** 수사적 질문 — `PAID`인데 `bankReference`가 null인 행은 무슨 뜻인가?
- **클로징 기법:** 반론으로 닫기 — 같은 저울의 다른 쪽(확장에 열린 타입)이 필요한 날
- **스캐폴드 유형:** 비교 대조형
- **예상 분량:** 2,200 words
- **글자 목표(공백 제외, 코드 포함):** 약 13,900자, 그중 코드 4,000자

### 6장. Failure as a Return Value
- **핵심 질문:** 어떤 실패를 값으로 돌려주고 어떤 실패를 던져야 하나?
- **주요 내용:**
  - `decide`가 던지는 네 예외: 시그니처가 숨기는 것. checked exception은 왜 답이 못 되었나(람다와 합성되지 않는다 E06b, 의례적 처리)
  - `Result<E, A>`를 직접 만들기: `Ok`·`Err`, `map`, `flatMap`, `fold`(E06a). `decide`가 돌려주는 `PayoutRefused`
  - 기준: 호출자가 다르게 행동할 실패만 타입에. domain error / panic / infrastructure error(Wlaschin의 경고, 본인 말로). `Result<Optional<…>>`의 늪(E06c)
  - 반대편의 말: 예외는 안전한 쪽이 기본값이다. `Result`는 무시할 수 있다. 1장의 커밋이 그 증거
  - Yuan et al.: 48건의 92%, 전체 198건이라는 두 분모. 오류를 보이게 하는 것과 옳게 처리하는 것은 다르다
- **독자가 얻는 것:** 팀에서 쓸 한 줄짜리 기준과 그것을 설명할 근거
- **전제·인계:** sealed, 순수 함수 → `Result`, typed error 대 defect, `flatMap`으로 잇기, 기준 한 줄
- **실행:** E06a~E06c
- **그림:** Figure 1. 두 갈래 길: Ok와 Err (3단)
- **주의:** Vavr가 "죽었다"고 쓰지 않는다(1.1.0, 2026-10). 예외가 싸다/비싸다는 18장의 실측으로 미룬다
- **오프닝 기법:** 인용·일화 — ROP를 퍼뜨린 사람이 자기 글 머리에 붙인 경고
- **클로징 기법:** 결정 규칙 한 줄 — 호출자가 할 일이 다르면 타입에
- **스캐폴드 유형:** 문제-해결형
- **예상 분량:** 2,700 words
- **글자 목표(공백 제외, 코드 포함):** 약 16,600자, 그중 코드 4,500자

### 7장. The Shape Behind flatMap
- **핵심 질문:** monad가 무엇이며, 그 이름을 알아서 얻는 것은 무엇인가?
- **주요 내용:**
  - `Optional`·`Stream`·`Result`의 `flatMap`을 나란히(E07c). 같은 모양에 이름 붙이기: 값을 넣는 법과 잇는 법, 그리고 묶는 순서가 상관없다는 약속. 한 쪽을 넘기지 않는다
  - Java의 한계: 앞 결과 둘이 필요하면 `flatMap`이 안으로 들어간다. Kotlin과 Arrow로: `either { … bind() … }`, `ensure`(E07a). 주 언어가 바뀐다는 안내
  - 잇기와 합치기: 규칙은 앞 결과를 보고 멈추고, 입력 검사는 서로 독립이라 모을 수 있다(E07b). applicative라는 이름. 독립이면 병렬도 된다: Haxl
  - Kotlin의 지형: `Either`, `Raise`와 context parameters, `kotlin.Result`(도메인 오류용이 아니다), null, 예외. rich errors는 나오지 않았다(as of December 2026)
  - 배우지 않아도 되는 것: 범주론, transformer 쌓기
- **독자가 얻는 것:** 용어 앞에서 멈추지 않는 힘, Arrow 코드 읽기
- **전제·인계:** `Result.flatMap` → `either`/`bind`/`ensure`/`zipOrAccumulate`, chain 대 combine
- **실행:** E07a~E07c
- **그림:** Figure 1. chain과 combine
- **주의:** Haxl의 51%는 캐시를 켠 채 자동 동시성을 껐을 때의 중앙값. `runCatching`과 취소는 13장
- **오프닝 기법:** 앞 장 콜백 — 직접 쓴 `flatMap`과 이미 알던 두 `flatMap`의 시그니처
- **클로징 기법:** 용어 되돌려 읽기 — 처음에 막혔을 문장 하나를 다시 읽는다
- **스캐폴드 유형:** 개념 도입형
- **예상 분량:** 2,400 words
- **글자 목표(공백 제외, 코드 포함):** 약 14,800자, 그중 코드 4,000자

### 8장. Values That Can't Be Wrong
- **핵심 질문:** 검사를 한 번만 하고, 했다는 사실을 타입에 남길 수 있나?
- **주요 내용:**
  - `long amount, String sellerId, String memo`가 흘러 다니는 코드: 여섯 군데의 같은 검사, 뒤바뀐 인자
  - `Money`·`PayoutId`·`Memo` 만들기: 비공개 생성자와 `parse`. Java record와 Kotlin 판을 나란히. 돈은 cent, half-up은 한곳에
  - 파싱과 검증의 차이(King). 경계에서 `RawPayoutRequest` → `PayoutRequest`, 오류는 모아서(E08a)
  - 감싸기의 한계: 이름만 붙인 타입은 이름일 뿐이다(King의 교정). `copy`로 뚫리는 구멍(E08b). 어떤 규칙은 타입에 안 들어간다(잔액, 한도)
  - "Make illegal states unrepresentable"의 출처(Minsky, 2011)와 어디서 멈출까: 타입 하나의 값과 값
- **독자가 얻는 것:** 원시값을 도메인 값으로 바꾸는 절차와 멈출 기준
- **전제·인계:** `Either`, `zipOrAccumulate`, sealed → `Money`·`Memo`·`parseRequest`, "경계에서 한 번"
- **실행:** E08a~E08c
- **그림:** Figure 1. 바깥 JSON에서 도메인 값까지
- **주의:** 정적 타입 연구(Hanenberg)는 도메인 규칙을 타입으로 옮기는 이득을 보이지 않았다. 한 문장으로 밝힌다
- **오프닝 기법:** 충격적 사실 — 두 `String` 인자가 뒤바뀐 채 컴파일되고 리뷰까지 통과하는 두 줄
- **클로징 기법:** 체크리스트 — 타입으로 만들지 묻는 질문 네 개
- **스캐폴드 유형:** 문제-해결형
- **예상 분량:** 2,700 words
- **글자 목표(공백 제외, 코드 포함):** 약 16,600자, 그중 코드 4,500자

### 9장. Where the Rule Lives
- **핵심 질문:** 객체 하나에 들어가지 않는 규칙은 어디에 두나?
- **주요 내용:**
  - 월 한도는 `Payout`에도 `Seller`에도 살지 않는다. `payout.approve()`와 service와 순수 함수, 세 자리를 비교한다
  - `decide(request, seller, usedThisMonth, now)`: 필요한 사실을 모두 받아 결정만 돌려준다. Kotlin과 Java 판
  - 전이도 함수다: `approve`·`reject`·`settle`이 받는 타입이 허락된 전이표가 된다(E09a)
  - anemic domain model 논쟁을 양쪽 말로. 가르는 것은 메서드의 위치가 아니라 불변식을 누가 지키나. 고르지 않은 것이 문제다. 풍부한 객체가 이기는 자리
  - 한 걸음 더: 결정을 이벤트로(Decider, E09b). 이 서비스가 그 길을 고르지 않은 이유
  - 순수 함수가 못 하는 일: 동시에 온 두 요청. `usedThisMonth`가 낡았을 수 있다 → 12장
- **독자가 얻는 것:** 규칙·전이·workflow를 나누는 구체적 배치
- **전제·인계:** 도메인 값 → `decide`·`settle`의 최종 모양, 전이표, "결정은 사실을 받아야 옳다"
- **실행:** E09a, E09b
- **그림:** Figure 1. 지급의 상태 전이(`flowchart TB`)
- **주의:** Goetz의 DOP와 같은 이름의 다른 글을 섞지 않는다. 경계를 지키는 데는 OOP가 좋다는 Goetz의 말을 싣는다
- **오프닝 기법:** 상황 가정 — 리뷰에서 "이 `if`를 어느 클래스에 넣죠?"로 갈라진 두 사람
- **클로징 기법:** 다음 위험 예고 — 두 요청이 같은 순간에 같은 숫자를 본다
- **스캐폴드 유형:** 비교 대조형
- **예상 분량:** 2,900 words
- **글자 목표(공백 제외, 코드 포함):** 약 17,600자, 그중 코드 4,500자

### 10장. Testing What Should Always Be True
- **핵심 질문:** 예제 몇 개 대신 규칙 자체를 시험할 수 있나?
- **주요 내용:**
  - 표본표 테스트 먼저: 순수 함수에서는 이것만으로도 싸고 많다
  - 첫 속성: 수수료. 오라클 비교가 `double` 판의 반례를 찾아 줄여 준다(E10a)
  - 속성 찾는 법 네 가지: 되돌리기, 다른 구현과 비교, 보존되는 양, 두 번 해도 같음. 가장 어려운 것이 바로 이것이다(Goldstein)
  - 명령열로 상태를 두드리기: 잔액 보존과 이중 환불(E10b). ShardStore가 같은 생각을 저장소에 쓴 방식
  - 근거와 비용: 인터뷰·변이 연구가 지지하고 무작위 대조 실험은 찾지 못했다. 생성기를 유지하는 값. 쓰지 않을 자리
- **독자가 얻는 것:** Kotest로 쓴 속성 셋과 속성을 고르는 법
- **전제·인계:** 순수 `feeFor`·`decide`·`settle` → 보존 속성, row round-trip(11장이 쓴다)
- **실행:** E10a~E10c
- **그림:** 없음
- **주의:** ShardStore의 16건을 모두 속성 기반 테스트의 공으로 돌리지 않는다. jqwik은 이름과 Anti-AI 조항을 한 문장으로. 결함판은 고친 판의 통과 출력으로 끝낸다
- **오프닝 기법:** 충격적 수치 — 아무도 적지 않았을 입력 하나가 1 cent를 틀리게 한다(E10a의 실제 반례)
- **클로징 기법:** 실패한 시험 하나를 남기기 — 반례를 표본표에 회귀 테스트로 붙인다
- **스캐폴드 유형:** 문제-해결형
- **예상 분량:** 2,500 words
- **글자 목표(공백 제외, 코드 포함):** 약 15,200자, 그중 코드 4,000자

### 11장. A Pure Core in a Spring Shell
- **핵심 질문:** 순수 함수는 의존성을 가질 수 없는데, DB와 은행이 필요한 요청은 누가 나르나?
- **주요 내용:**
  - 모으고, 결정하고, 저장한다: `RequestPayout` 읽기. functional core/imperative shell(Bernhardt), "impure entry point"(Seemann)
  - 의존성 넘기기: 생성자 주입은 그대로 둔다. 코어에는 의존성 대신 값을. Spring의 autowiring과 함수형 코드는 함께 산다
  - 저장소: `JdbcClient`로 다섯 상태를 한 테이블에(E11b). JPA가 이 모양과 맞지 않는 까닭(기본 생성자, dirty checking), Spring Data JDBC라는 중간 길
  - HTTP: `PayoutRefused` → problem+json을 `when` 하나로. 거절과 실패한 지급의 구분(E11c)
  - `app-oop`과 나란히 놓고 정직하게 비교: 매핑 코드가 늘었다. 테스트 준비물은 줄었다(E11a). 규칙이 셸로 새는 유혹
- **독자가 얻는 것:** 기존 Spring 앱에 순수 코어를 심는 배치도
- **전제·인계:** `decide`, `parseRequest`, row round-trip → `PayoutStore`, `RequestPayout`, HTTP 번역
- **실행:** E11a~E11c
- **그림:** Figure 1. 코어와 셸(3단)
- **주의:** 코드는 최종 판의 발췌다. `tx.either`는 "Chapter 12가 연다"로 넘기고, `suspend`는 한 줄로. 단순 CRUD에는 이 배치가 과하다고 말한다
- **오프닝 기법:** 앞 장 콜백 — 시험을 다 통과한 규칙이 아직 아무에게도 돈을 보내지 못한다
- **클로징 기법:** 대차 대조 — 얻은 것과 늘어난 것을 두 줄로
- **스캐폴드 유형:** 사례 분석형
- **예상 분량:** 2,700 words
- **글자 목표(공백 제외, 코드 포함):** 약 16,600자, 그중 코드 4,500자

### 12장. The Transaction Doesn't Read Your Return Value
- **핵심 질문:** 값으로 돌아온 실패와 롤백을 어떻게 맞추나?
- **주요 내용:**
  - 1장의 사건을 푼다: 프록시는 예외를 본다. 돌려주는 것별 커밋·롤백 표(E01a). checked exception도 커밋된다는 오래된 놀라움. Vavr `Try`만의 특례
  - 고치는 두 길: `TransactionTemplate` + `setRollbackOnly`인 `Tx.either`(E12a), `Left`를 전용 예외로 던졌다 되돌리기. 이 책의 선택과 단서("모든 `Left`가 롤백이어야 하나?")
  - 더 나은 길: 쓰기 전에 결정하면 번역이 틀려도 덜 다친다. 그래도 번역은 남긴다
  - 순수 함수 밖의 경합: `S-1001`의 남은 한도 $300.00에 두 요청(E12b). 행 잠금
  - 트랜잭션 안에서 DB 예외를 값으로 바꾸지 않기(E12c), `suspend`와 `@Transactional`(E12d 한 문장), 은행을 안에서 부르지 않기
  - 예외를 기대하는 이웃들: 오류 수집기, 메트릭, 인증. Harbor가 접은 이유와 그 글의 단서
- **독자가 얻는 것:** 경계에서 한 번 번역하는 코드와 놓치기 쉬운 네 자리
- **전제·인계:** 1장의 사고, `RequestPayout` → `Tx.either`, 잠금 순서, "경계에서 한 번"
- **실행:** E01a, E12a~E12d
- **그림:** Figure 1. 프록시가 보는 것
- **주의:** Spring 이슈 상태는 2026-12-31 기준(#36128 닫힘, #35441 열림). 특례에는 `Future`도 있다. Harbor는 Effect를 도입했다가 걷어낸 사례가 아니다
- **오프닝 기법:** 실패 장면 — 1장의 두 줄(거절 응답, $760.00)을 다시 띄우고 이번엔 프록시 안으로
- **클로징 기법:** 사건 종결 — 1장의 요청을 고친 코드로 다시 보내고 잔액 $1,240.00을 본다
- **스캐폴드 유형:** 문제-해결형
- **예상 분량:** 2,700 words
- **글자 목표(공백 제외, 코드 포함):** 약 16,600자, 그중 코드 4,500자

### 13장. Six Promises to a Slow Bank
- **핵심 질문:** 시간 제한, 재시도, 취소, 자원 해제를 한 함수 안에서 모두 지킬 수 있나?
- **주요 내용:**
  - 모르는 것과 실패한 것: `slow`에 걸린 송금은 이미 갔다. 같은 키로 재시도하면 한 번, 새 키면 두 번(E13a)
  - `Schedule`로 재시도 정책을 값으로(E13b). 재시도할 오류와 아닌 오류. 전체 시간 셈 8.7초
  - 취소: 코루틴이 무엇을 하는지 한 절. `runCatching`이 취소를 삼키는 재시도 루프(E13c). `withTimeout`의 예외도 취소의 한 종류라는 덫
  - 자원: 취소되어도 닫히는 session(`resourceScope`, E13d). Weimer & Necula의 1,300건 이상과 그 뒤의 `try-with-resources`
  - 병렬과 한도: `resendStuck`(E13e). 답을 못 받은 지급을 끝까지 데려가는 길
  - **여섯 약속의 목록:** 순서, typed error, 의존성, 시간·재시도, 취소, 자원. Kotlin에서는 규칙을 지키면 된다. 다만 컴파일러가 지켜 주지 않는다
- **독자가 얻는 것:** 운영에 쓸 수 있는 외부 호출 함수와 점검표. 4부의 질문
- **전제·인계:** `BankClient`, 트랜잭션 경계 → 여섯 약속의 이름과 순서, 재시도 값, 세 각본(E13a·b·d)
- **실행:** E13a~E13e
- **그림:** Figure 1. 송금 한 번의 갈래(accepted, declined, unknown)
- **주의:** 여섯 약속의 이름과 순서는 14·16·17·18장이 그대로 쓴다: **sequencing, typed errors, dependencies, time and retries, cancellation, resources**. Brockbernd의 55건은 비율이 아니다
- **오프닝 기법:** 상황 가정 — 은행이 2초 동안 아무 말이 없다. 돈은 갔을까?
- **클로징 기법:** 목록을 과제로 넘기기 — 여섯 줄의 표와 비어 있는 오른쪽 칸
- **스캐폴드 유형:** 문제-해결형
- **예상 분량:** 2,900 words
- **글자 목표(공백 제외, 코드 포함):** 약 18,000자, 그중 코드 5,000자

### 14장. An Effect Type in Forty Lines
- **핵심 질문:** "할 일"을 값으로 만들면 무엇을 할 수 있게 되나?
- **주요 내용:**
  - 이미 달리고 있는 `Deferred`와 아직 아무것도 하지 않은 람다(E14a). 재시도에는 두 번째가 필요하다
  - `Plan<E, A>` 1판: `() -> Either<E, A>`를 감싸고 `map`·`flatMap`·`catchAll`·`retry`·`bracket`(E14b). 이제 재시도와 자원이 보통 함수다
  - 의존성을 타입에: `Plan<R, E, A>`. 13장의 여섯 가운데 sequencing·typed errors·dependencies·resources가 채워지고, 재시도는 되지만 시간 제한이 없어 반 칸이다
  - 1판은 100,000번에서 스택이 넘친다(E14c). 2판: 단계를 데이터로 적고 해석기 루프가 돌린다. "프로그램이 값이고 런타임이 실행한다"의 실물
  - 못 하는 것: 취소, 병렬, 비동기. 여기서부터가 라이브러리의 일이다
  - 값: 디버거와 스택 트레이스에서 잃는 것(E14d). effect system에 대한 실증 연구는 찾지 못했다는 한 문장
- **독자가 얻는 것:** effect의 정의를 코드로 갖는다
- **전제·인계:** 여섯 약속, 게으름, `flatMap` → effect = 실행을 기다리는 일의 설명, 런타임, `R`·`E`·`A`
- **실행:** E14a~E14d
- **그림:** Figure 1. 설명과 해석기
- **주의:** 시그니처 정본: `Plan<in R, out E, out A>`, `Plan.succeed`, `Plan.fail`, `Plan.sync`, `run(env): Either<E, A>`. 처음에는 `R` 없이 시작해 같은 이름으로 자란다. 제목의 "Forty Lines"는 1판의 실제 줄 수로 확정한다. 운영에 쓰지 말라고 적는다. 이름을 `Task`로 하지 않은 까닭(ZIO의 별칭과 겹친다)은 주석 한 줄
- **오프닝 기법:** 정의 뒤집기 — effect는 부수 효과가 아니라 아직 일어나지 않은 일이다
- **클로징 기법:** 빈칸 세어 보기 — 남은 한 칸 반(시간 제한과 취소)
- **스캐폴드 유형:** 개념 도입형
- **예상 분량:** 2,900 words
- **글자 목표(공백 제외, 코드 포함):** 약 18,600자, 그중 코드 5,500자

### 15장. ZIO: The Same Service as a Value
- **핵심 질문:** `ZIO[R, E, A]` 하나가 세 글자로 무엇을 말하나?
- **주요 내용:**
  - 읽을 만큼의 Scala: `val`·`def`, 타입은 대괄호와 뒤쪽에, `enum`/`case class`, `match`, `for … yield`는 `flatMap` 사슬(Kotlin의 `bind`와 나란히), `given`은 필요 없다
  - 값은 아무것도 하지 않는다(E15a). `Plan`과 칸을 맞춰 보기. `ZIOAppDefault`의 `run`이 세상의 끝
  - 오류 채널과 defect: 코어의 `Either`를 그대로 들여온다. 코어는 ZIO를 모른다(E15b). 6장의 기준이 여기서는 `orDie`로 보인다
  - `R`: `PayoutStore & BankClient`가 시그니처에 나타나고, 빠뜨리면 컴파일이 멈춘다
  - `requestPayout` 전체를 Kotlin 판과 나란히(E15c). 달라진 줄과 그대로인 줄
- **독자가 얻는 것:** ZIO 코드를 읽고 어느 부분이 규칙이고 어느 부분이 배선인지 가리는 힘
- **전제·인계:** `Plan`, 여섯 약속 → `R`·`E`·`A`, defect, `for` 읽기
- **실행:** E15a~E15c
- **그림:** 없음(대응은 표)
- **주의:** ZIO 3는 말하지 않는다(확인되지 않음). Gradle을 쓴 까닭 한 문장. Scala를 가르치지 않는다
- **오프닝 기법:** 코드 읽기 — 1장에서 미리 본 여덟 줄이 이제 읽히는지 본다
- **클로징 기법:** 두 판의 차이를 한 줄로 — 시그니처가 말하게 된 것 두 가지
- **스캐폴드 유형:** 개념 도입형
- **예상 분량:** 2,600 words
- **글자 목표(공백 제외, 코드 포함):** 약 16,200자, 그중 코드 4,500자

### 16장. ZIO: What the Runtime Takes Over
- **핵심 질문:** 13장에서 우리가 조심하던 것 가운데 무엇을 런타임이 맡나?
- **주요 내용:**
  - 같은 각본, 다른 코드: `retry(Schedule…)`, `timeoutFail`(E16a). 정책을 `&&`로 합치기
  - fiber와 interruption: 누가 멈추라 했고 언제 멈추나. finalizer와 session 0(E16b). 막는 JDBC·HTTP 호출은 저절로 멈추지 않는다(E16c). `uninterruptible`이 필요한 자리
  - `Scope`와 `transaction` 도우미: 실패도 interruption도 롤백(E16e). 12장의 `Tx.either`와 비교
  - `ZLayer`로 조립: Spring 컨테이너와 비교. 컴파일 때 알게 되는 것과 읽기 힘든 오류 메시지
  - `foreachPar`와 `resendStuck`을 되풀이하는 배경 fiber. `TestClock`(E16d)
  - 여섯 약속의 표를 채운다. 남는 조심: defect, 막는 호출, 처리기의 내용
- **독자가 얻는 것:** effect 런타임이 실제로 해 주는 일과 해 주지 않는 일의 목록
- **전제·인계:** `R`·`E`·`A` → interruption, layer, 테스트 시계, 채워진 표
- **실행:** E16a~E16e
- **그림:** Figure 1. 부모 fiber와 자식, interruption이 내려가는 길
- **주의:** STM은 이름만. "안전하다"를 "버그가 없다"로 쓰지 않는다. Kotlin 코루틴도 많은 부분을 한다고 같은 문단에서 밝힌다
- **오프닝 기법:** 실패 장면 — timeout이 2초라고 했는데 3초 뒤에 돌아온다(E16c)
- **클로징 기법:** 채워진 표 — 여섯 칸과 각 칸의 단서
- **스캐폴드 유형:** 비교 대조형
- **예상 분량:** 2,800 words
- **글자 목표(공백 제외, 코드 포함):** 약 17,600자, 그중 코드 5,000자

### 17장. Effect: The Same Idea in TypeScript
- **핵심 질문:** 같은 생각이 TypeScript와 Node에서는 어떤 모습이고, 왜 그쪽에서 인기를 얻나?
- **주요 내용:**
  - 읽을 만큼의 TypeScript: 구조적 타입, 판별 유니온과 `_tag`, `function*`와 `yield*`(`for`·`bind`의 자리). `Promise`는 만들자마자 달리고 거부 이유의 타입이 없다(E17a)
  - `Effect<A, E, R>`: 순서가 다르고, 오류와 환경이 유니온으로 쌓인다. ZIO와의 관계(포크도 직역도 아니다). `catchTag` 뒤 타입에서 사라지는 오류
  - 같은 각본 셋(E17b): `AbortSignal`이 interruption을 `fetch`까지 나른다. 서비스와 `Layer`
  - `Schema`: 8장의 파싱을 타입 하나에서(E17c)
  - 핸들러 하나에만 들이기(E17d): 앱 전체를 삼키나에 대한 답과 어댑터의 값. Spring과 견준 농담 하나
  - v3 예제를 옮길 때의 이름 변화 짧은 표. Effect 4.0의 자체 수치는 소속을 밝히고, 주간 다운로드는 사용자 수가 아니다
- **독자가 얻는 것:** Effect 코드를 읽고 v3 글과 구별하는 힘, ZIO와 같은 점·다른 점
- **전제·인계:** ZIO의 개념 전부 → Effect의 대응, 한 핸들러 도입 방식
- **실행:** E17a~E17e
- **그림:** Figure 1. 평범한 핸들러 안의 Effect(3단)
- **주의:** 4.2.3에 `Schedule.both`가 없다. `Schedule.max([...])`. `effect/http`는 unstable이라 `node:http`를 쓴다. 문서 인용 가운데 "Why Effect?"는 v3 문서
- **오프닝 기법:** 인용·일화 — "It's like Scala and Spring Boot had a baby and the baby was in typescript." (HN, 2026, 의견)
- **클로징 기법:** 번역 연습 — v3 코드 다섯 줄을 v4로 고쳐 읽기
- **스캐폴드 유형:** 비교 대조형
- **예상 분량:** 3,200 words
- **글자 목표(공백 제외, 코드 포함):** 약 19,900자, 그중 코드 5,500자

### 18장. What to Keep, What to Leave
- **핵심 질문:** 우리 팀은 이 가운데 무엇을 들여야 하고, 무엇은 들이지 말아야 하나?
- **주요 내용:**
  - Loom이면 되나: 비동기만 필요했다면 그렇다. ZIO 창시자의 말(De Goes)과 E18c. 여섯 약속별로 virtual threads, 코루틴+Arrow, ZIO/Effect를 놓은 표. structured concurrency는 JDK 25~27에서 preview, 28에서 정식화 예정(as of December 2026). Warski의 Raft 비교(2022, SoftwareMill)
  - 비용: 네 앱의 줄 수(E18a), 감싸는 비용과 DB 왕복(E18b), 스택 트레이스(E14d), 배우는 시간, 채용, 예외를 기대하는 도구, 버전 이동
  - 들인 팀과 물러난 팀: Cats Effect → ZIO 이전 중단, 대형 데이터 플랫폼(기술만이 이유는 아니었다), Harbor, 그리고 만족한 사용자도 건 조건(champion과 복잡도). 말한 사람의 이해관계 표. 실증 연구는 찾지 못했다
  - 들이지 않을 때: CRUD, 옹호자 한 명, 프레임워크 깊숙한 곳의 기존 코드. 들일 만한 때
  - 라이브러리 없이 남는 것 다섯: 순수한 결정, 파싱된 값, sealed 상태, 경계의 한 번 번역, 멱등한 재시도
  - 앞으로의 길 반 쪽: direct style(Ox, Kyo RC), capture checking(experimental), Koka·OCaml. 예측하지 않는다
  - 월요일의 첫 걸음: 규칙 하나를 순수 함수로, 표본표 하나, 커밋 확인 테스트 하나
- **독자가 얻는 것:** 팀에 가져갈 결정 질문과 첫 주의 작은 계획
- **전제·인계:** 책 전체 → 닫는 매듭
- **실행:** E18a~E18c, E14d 재인용
- **그림:** Figure 1. 결정 질문의 흐름(`flowchart TB`)
- **주의:** 표의 각 칸은 앞 장의 실행이나 문서로 뒷받침한다. 2022년 발언은 JDK 21 이전이라고 적는다. "Nobody adopting it has ever gone back"은 개인 주장으로만. kylethe0는 "ZIO를 버렸다"가 아니다
- **오프닝 기법:** 수사적 질문 — 지금까지 만든 네 서비스 가운데 월요일에 무엇을 배포하겠는가?
- **클로징 기법:** 닫는 매듭 — 1장의 메서드로 돌아가 세 줄만 고친다. 책의 여정을 회수한다
- **스캐폴드 유형:** 종합 정리형
- **예상 분량:** 3,200 words
- **글자 목표(공백 제외, 코드 포함):** 약 15,400자, 그중 코드 1,000자

## 부속 (editor)
- **Preface**(약 450 words): 누구를 위한 책인가, 네 부, 언어 배분, 코드 받는 법, 버전 기준일
- **Appendix A. One Idea, Four Spellings:** 개념별 대응표(Java, Kotlin+Arrow, ZIO, Effect, 그리고 "먼저 나온 장"). 산문은 최소, 표는 두세 개로 나눠 폰 폭을 지킨다
- **Appendix B. Running the Code:** 저장소 구조, 필요한 것, `run.sh`, 실행 ID와 장의 대응
- **References:** 본문에 쓴 것만. 읽은 수준이 초록뿐인 논문도 서지는 그대로 적고, 본문은 초록 밖을 말하지 않는다

## 장별 분량 표

| 장 | 제목 | 산문(words) | 코드(공백 제외) | 보이는 글자 목표 |
|---|---|---|---|---|
| 1 | The Payout That Committed | 2,500 | 3,000 | 14,200 |
| 2 | Functions You Can Take at Their Word | 2,300 | 3,500 | 13,800 |
| 3 | Data That Stays Put | 2,400 | 3,500 | 14,300 |
| 4 | Behavior You Can Hand Over | 2,400 | 4,000 | 14,800 |
| 5 | One of These, and Nothing Else | 2,200 | 4,000 | 13,900 |
| 6 | Failure as a Return Value | 2,700 | 4,500 | 16,600 |
| 7 | The Shape Behind flatMap | 2,400 | 4,000 | 14,800 |
| 8 | Values That Can't Be Wrong | 2,700 | 4,500 | 16,600 |
| 9 | Where the Rule Lives | 2,900 | 4,500 | 17,600 |
| 10 | Testing What Should Always Be True | 2,500 | 4,000 | 15,200 |
| 11 | A Pure Core in a Spring Shell | 2,700 | 4,500 | 16,600 |
| 12 | The Transaction Doesn't Read Your Return Value | 2,700 | 4,500 | 16,600 |
| 13 | Six Promises to a Slow Bank | 2,900 | 5,000 | 18,000 |
| 14 | An Effect Type in Forty Lines | 2,900 | 5,500 | 18,600 |
| 15 | ZIO: The Same Service as a Value | 2,600 | 4,500 | 16,200 |
| 16 | ZIO: What the Runtime Takes Over | 2,800 | 5,000 | 17,600 |
| 17 | Effect: The Same Idea in TypeScript | 3,200 | 5,500 | 19,900 |
| 18 | What to Keep, What to Leave | 3,200 | 1,000 | 15,400 |
| | **합계** | **48,000** | **75,000** | **290,700** |

목표를 모두 채우면 본문 290,700자 + 앞뒤 부속 약 22,000자 = 약 208쪽, 산문이 7% 짧으면 약 198쪽이다.

## 개정 이력
- 2026-12-31: 첫 계획. 실행 목록의 "기대"는 아직 추측이다.
- 2026-12-31: 사용자 승인. 제목 후보 1 확정, 언어 배분(Java → Kotlin)·effect 비중(ZIO 2장, Effect 1장) 그대로. 동반 코드는 이 저장소의 `functional-programming-backend/code/`에 두고 공개 링크는 싣지 않는다(서문과 부록 B는 배치와 실행법만 설명).
- 2026-12-31: 동반 코드 실행 뒤 '실행 결과와 정정' 추가. 11~13장의 시그니처(`Receipt`, `SendPayout`), 10장의 반례, 5장의 필드 수를 실측으로 고침.
