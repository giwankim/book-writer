## 03장 (라운드 1)

### ❌ 정정
- "It'll stay in there until the set itself goes away" → 비우거나 iterator로 빼면 나온다 — JDK 25에서 `clear`·`Iterator.remove`·`removeIf` 모두 size 0 확인
- "it had no way to tell the other holder" → "nothing in its answer told the other holder" — Spring에는 `setRollbackOnly`가 있으므로 방법이 없었던 것은 아니다
- "What moves is the balance"(만) → 진행 중인 지급의 status도 바뀐다 — `db/schema.sql`, `PayoutService.close`
- 영속 목록의 추가: "새 마지막 블록 하나와 작은 객체" → 보통은 그렇고, 32번에 한 번은 트리의 짧은 경로도 복사 — kotlinx-collections-immutable 0.5.2 `PersistentVector.add`/`pushFilledTail` 바이트코드
- 읽기가 느린 까닭: "elements are spread over many small arrays" → iterator가 작은 배열의 트리를 걷는다
- Helland 인용 링크: ACM Queue DOI → CIDR 2015 PDF. 인용문은 CIDR판 문장이고 Queue판 초록은 쉼표가 다르다. [원장 오류 아님, 두 판이 다름]
- "the `equals` and `hashCode` that your IDE writes" → "like the ones your IDE writes" — 실제 코드는 `status.name()`을 해시한다
### 🕒 신선도
- "Java has no built-in syntax for copying a record" → "As of JDK 27, …" — JEP 468은 2026-12-31 현재 Candidate
### ✅ 확인 (요약)
- 코드·출력 E03a·E03b·E03c 일치. `Seller` 예제는 따로 컴파일·실행해 출력 확인
- 인용: zeroc8(HN API, 2025-10-06), Goetz(InfoQ 원문), Helland 두 문장(CIDR PDF, Salesforce). Glacier는 초록 전문과 일치. arXiv 2206.08849는 본문 RQ3와 일치
### 미해소
- (없음)

## 04장 (라운드 1)

### ❌ 정정
- 정책 교체가 "one line in a Spring configuration class" → `@Bean` 메서드와 함께 `StandardFeePolicy`의 `@Component`도 떼어야 한다. 두 빈이 함께 있으면 `FeePolicy` 주입이 모호하다
- "the library is free to skip a call only when nobody would miss it" → 라이브러리는 누가 아쉬워하든 건너뛴다 — 바로 위 `count` 예제가 반례
- JEDI: "They're talking about analytical queries" → 인용문은 서론에서 선행 연구 [2, 23]을 인용한 일반 서술이고, TPC-H 1GB는 저자들의 측정 조건
- 람다가 bean 목록에도 `lambda$percent$0`로 나온다는 서술 삭제 — bean 이름은 `@Bean` 메서드에서 온다. 스택 트레이스만 남김
- 지연 stream 코드에 출력 첫 줄을 찍는 `println` 복원 — `LazyStream.java`
### ⚠️ 약화·삭제
- Lucas et al. "the clearest gain came from replacing anonymous inner classes" → 도움이 되는 변경의 예로 든다 — 초록은 "e.g."로만 말한다. [원장 오류] (P34의 "가장 분명한 이득")
- "Compilers for functional languages" → "Many compilers for functional languages"
- Mehlhorn "encouraging, and small" → "though the sample is small" — 초록은 효과를 "large"라고 한다
### ✅ 확인 (요약)
- 코드·출력 E04a·E04b·E04c 일치. `percent`·`waivedBelow`·`total`은 컴파일·실행: 0~$4,000.00의 모든 cent에서 표준 정책과 같고 합계 25.30/24.80
- `map(...).count()`는 JDK 25.0.5.1에서 3을 돌려주고 출력 없음, `filter`를 앞에 두면 출력됨. 끝의 `Optional<Optional<Payout>>`도 컴파일됨
- Mehlhorn·Hnatkowska·Lucas는 초록 전문과 대조, JEDI 인용은 본문과 일치
### 미해소
- (없음)
## 07장 (라운드 1)

### ❌ 정정
- "select the last two calls of a chain and press Extract Method" / "Extract Method is safe" → 마지막 두 단계를 메서드 하나로 옮겨 거기에 잇는다 — `.flatMap(g).flatMap(h)`는 식이 아니라서 그대로 선택해 추출할 수 없다. 결합 법칙이 보장하는 것은 `x -> g(x).flatMap(h)`로의 묶기다
- "There are no semicolons" → "You don't need semicolons" — Kotlin에서 세미콜론은 선택
- applicative 정의에 "put a value in" 추가. "Everything you can chain you can also combine"만으로는 `either`의 fail-fast `flatMap`에서 오류 모으기가 나온다고 읽힌다 → 오류를 다 모으는 합치기는 `flatMap`과 맞을 수 없다는 한 구절로 보정 — McBride & Paterson 2008과 일치
- "`bind`, `ensure`, `raise` throw a special exception" → 블록을 떠날 때만 던진다 — Arrow `raise/Fold.kt`
### ⚠️ 약화·삭제
- Haxl 51%에 "whose authors call the results preliminary" 추가 — 논문 초록·서론의 표현
### ✅ 확인 (요약)
- monad 정의, 결합 법칙의 두 식(`SameShape.java`), 작은 두 법칙(항등), `thenCompose`
- 코드와 출력: `ch07` 소스, `Rules.kt`, E07a~E07c와 일치. 책에만 있는 `activeSeller`는 Kotlin 2.5.0 + Arrow 2.4.0에서 컴파일·실행했고 `either` 안에서 `bind()`가 필요 없다. `catch (e: Exception)`이 거절을 삼켜 `Right`가 되는 것도 재현. `Result.failure(PayoutRefused…)`는 컴파일 안 됨
- 인용: Wadler 1995, McBride & Paterson 2008(원문 PDF), Arrow 문서(원문 페이지). context parameters 2.4.0 안정, KEEP-0441 "Design review"
### 미해소
- (없음)

## 08장 (라운드 1)

### ❌ 정정
- "only the regular expression … stands between that number and a balance" → 정규식을 비켜 가도 최소 금액 규칙이 음수를 (우연히) 막는다 — `PayoutService.open`의 `amount < MINIMUM_CENTS`
- "Whatever you put in a record's compact constructor holds for every instance" → `sun.misc.Unsafe` 예외를 명시 — JDK 25에서 `allocateInstance`가 생성자를 건너뛰는 것을 재현
- "has to be as visible as the record" → "at least as visible" — JLS 8.10.4
- `UUID.fromString`을 되비교하는 이유: "한 id의 두 표기" → "다른 두 문자열이 같은 id가 되는 것" — `parse`는 대소문자만 다른 표기를 받아들인다. JDK 25에서 `1-2-3-4-5`와 `fff00000001-2-3-4-5`가 같은 UUID가 됨을 확인
- Hanenberg: "helped with unfamiliar classes" → "saved time on four of five tasks with unfamiliar classes and on both … type errors" — research/papers.md 27
- Java `Money` 발췌에서 표시 없이 빠진 `ofCents`를 실제 줄로 복원
### ✅ 확인 (요약)
- 코드와 출력: `core-java`, `core-kotlin`, `ch08`, E08a~E08c와 일치(줄바꿈·표시한 생략만). 인자를 바꾼 `new PayoutRequest`의 오류 문구와 public record의 private 생성자 거부를 javac 25로 재현
- `NonEmptyList`의 공개 생성자는 `(head, tail)` 하나, 목록만 받는 생성자는 internal — Arrow 2.4.0 소스와 컴파일로 확인
- 인용: King 2019·2020, Minsky 소제목(2011), Wlaschin — 원문 페이지. -47,520과 `check` 제약 — `db/schema.sql`
### 미해소
- (없음)
## 07장 (라운드 1, 추가)
- ❌ Haxl "over more than 10,000 requests" → "a sample of 10,000 requests" — 논문 9.2절 "random sample of 10,000 actual requests". `[원장 오류]` research/papers.md 9의 "Over 10,000"은 "초과"가 아니라 "10,000건에 걸쳐"
- Kerbobotat 인용은 research/community.md의 PullPush 사본과 일치. reddit 원문은 자동 접근이 막혀 다시 열지 못함

## 11장 (라운드 1)

### ❌ 정정
- 새 `RETURNED` 상태에 "the compiler will point at `toRow` and `toResponse`" → `toRow`와 상태 이름을 주는 `when`(`statusName`) — `toResponse`는 `PayoutRefused`를 갈라 보고, `Receipt.toResponse`에는 `else`가 있어 컴파일된다 (`PayoutRow.kt`, `PayoutController.kt`)
- JPA: 사양의 요구만 인용 → Hibernate 자신은 final class를 받아들이고(lazy proxy를 잃음) 빈 생성자는 여전히 요구한다고 덧붙임 — 같은 user guide 3.4.1의 "Hibernate, however, is not as strict"
- "That's a compromise with a test attached" → E11b는 합계 3460.00을 출력할 뿐이고 그 SQL 필터를 단언하는 자동 시험은 없다. 자동 시험이 필요하다고 고쳐 씀
- 예외 처리기가 "about as long" → "a little longer" — 빈 줄·주석 빼고 `PayoutExceptionHandler` 60줄, `Problems.kt` 40줄(검토용 `when` 포함)
- 699줄은 "review feature"가 아니라 `ReviewPayout.kt`만 뺀 값(controller와 `Problems.kt`의 검토 코드는 들어 있다) — `runs/E18a.sh`
- "It's imported, like `Math.max`" → "called by name" — `Math`는 import하지 않는다
### ✅ 확인 (요약)
- 코드 블록 전부 실제 파일과 일치(표시한 생략·줄바꿈만). 출력 E11a·E11b·E11c, 줄 수 514/699·21/204·172/156
- 인용: Bernhardt 둘(2012-07-12), Seemann 셋(본문 둘, 2020-03-02 댓글 하나), Hibernate 7.1, Spring Data JDBC — 원문 페이지
### 미해소
- (없음)

## 12장 (라운드 1)

### ❌ 정정
- "JPA had noticed the changed entity" → 커밋 때 dirty checking이 비교하고 쓴다 — 1장의 설명과 같고, JPQL 합계 조회는 `payouts`만 본다
- `E12b`의 기다림에 "up to half a second" 추가, 잠금 없는 판이 첫 실행만이 아님을 밝힘 — `MeetingStore`
- "couldn't easily have this order" → "didn't have this order" — 한도 조회를 `reserve` 앞으로 옮길 수는 있다
- 표시 없이 빠진 출력 줄 복원(E12b 같은 id 두 판의 used·balance), E12c는 `…` 표시
- suspend: "the suspended call" → "the call" — reactor가 있으면 아직 시작하지 않은 `Mono`가 돌아온다 (`AopUtils`)
- Harbor "went back to exceptions" → "ended the experiment" — 원문은 "we ended the experiment"
### ✅ 확인 (요약)
- Spring 7.1.1 소스: 목록의 `completeTransactionAfterThrowing(txInfo, invocation, ex)` 시그니처, 끝난 `Future`와 Vavr `Try`만 들여다보고 안의 예외에 `rollbackOn`을 적용, `Error`·unchecked만 기본 롤백, `RollbackOn.ALL_EXCEPTIONS`(6.2), `TransactionTemplate`은 모든 `Throwable`에 롤백, `commit`의 local/global rollback-only 갈래
- 새로 돌림: 두 판매자의 같은 새 `payoutId`(하나 `Paid`, 하나 `DuplicateKeyException`, 잔액 그대로, 다시 보내면 `PayoutIdReused`), 중첩 `tx.either`(`UnexpectedRollbackException`), 템플릿 안의 checked 예외(롤백, 다만 `UndeclaredThrowableException`으로 감싸 나온다)
- 표는 E01a, 출력은 E12a~E12d와 일치. Spring 이슈 셋의 상태·날짜·인용(GitHub API), Stack Overflow 답 둘(API), Harbor 인용 둘, Spring 문서 인용, PostgreSQL 18 Read Committed
### 미해소
- (없음)

## 01장 (라운드 1)

### ❌ 정정
- [mechanism] "A method that returns normally is … a method that worked" → "A method that returns an `Either`, even a `Left`, is …" — Spring은 돌려받은 Vavr `Try.failure`(unchecked)와 이미 실패한 `CompletableFuture`에는 롤백한다. 근거: captures/E01a.txt, 12장의 표
- [mechanism] "the transaction commits, Hibernate finds … writes" → Spring이 커밋하는 길에 Hibernate가 flush한다(쓰기가 DB 커밋보다 먼저). 이름도 열 이름이 아니라 필드 `availableCents`
- [code claim] "it has to say what happens to a `Left`" → "it has to go through the `Either` to get one" — Vavr `Either.get()`은 `Left`를 처리하지 않아도 컴파일된다(우리 테스트도 `.get()`을 쓴다)
- [code claim] "script a conversation among four stand-ins" → 넷을 만들고 셋만 답을 정한다 — `PayoutServiceTest.refusesToGoOverTheMonthlyLimit`은 `FeePolicy`를 stub하지 않는다
- [code claim] ZIO 조각이 "the whole of a payout request" → "the top level …; `open` and `finish` are defined below it" — PayoutWorkflow.scala
- [attribution] #27323 "Kotlin's own `Result`" → 실패한 `Result`를 돌려주면 롤백해 달라는 요청 — 이슈 원문은 표준 `Result`와 michaelbull/kotlin-result 둘 다를 말하고, 작성자 팀은 뒤의 것을 쓴다
- [attribution] Harbor의 "an engineer" → "a founder of a company called Harbor" — 원문 "long before starting Harbor"
### ⚠️ 약화·보충
- "A failure in the signature gets noticed by the compiler" → `default` 없는 `switch`일 때라는 조건 추가 (5장 E05a와 일치)
- Berger의 36%: "a sample of the commits"임을 명시 (400건 표본 중 버그 수정 라벨 200건, arXiv 1901.10220 4.1.4)
- 원저자 반박: "stood by their findings"를 보탬 — arXiv 1911.07393 "the findings of our CACM 2017 paper still stand"
### ✅ 확인 (요약)
- **두 번째·세 번째 시도는 실제로 돌렸다**(`EitherPayoutsApplication`, DB `fairground_fc1`, 포트 8181): 1240.00 → 760.00 → 280.00(둘 다 409 monthly-limit-exceeded) → 셋째는 409 insufficient-balance(available 280.00), 잔액 280.00 그대로. 네 번째도 같다. 지급 행은 끝까지 셋. 초고의 추론이 맞다
- 코드 조각 전부 실제 파일과 일치, 응답·테이블은 E01b·E01c, 13개 요청의 바이트 일치는 E00
- 인용 원문 대조: Hughes 둘(저자 배포본), Ray "significant, but modest"와 1% 미만, Berger "even for those the effect size is exceedingly small"·11개 중 4개, 반박문 "it is possible that an absence of effect is the correct interpretation", Furia(언어 구간이 0을 포함, 자료가 의심스러운 TypeScript 제외), #36128 코드 주석(GitHub API), Stack Overflow 68391764(API, Arrow), Harbor(Drizzle + neverthrow)
### 미해소
- (없음)

## 02장 (라운드 1)

### ❌ 정정
- [code claim] 시계를 "near the top, once per request" 읽는다 → "in the outer layer, once for each decision" — 네 앱 모두 은행 답 뒤 두 번째 트랜잭션에서 시계를 다시 읽고(`closedAt`), app-oop·app-kotlin은 `open` 안에서 읽는다
- [code claim] 월 합계가 낡는 조건 "approved in between" → "opened in between" — 검토 중인 지급도 사용액에 든다(`status not in (REJECTED, FAILED)`)
- "Here is most of `Money.java`" → "the part we need from" — `parse`, `compareTo`, `toString`이 빠져 있다
### ⚠️ 약화·보충
- $0.30 예제 출력: 스택 줄을 줄인 자리에 `…` 표시
### ✅ 확인 (요약)
- 동반 코드에 없는 조각(테스트 둘, $0.30 예제)을 스크래치에서 컴파일·실행: `fee: 0.50`, `negative money: -20`
- 7:20 p.m. EST = 00:20 UTC, 8:05 p.m.에는 통과. E02a·E02b 출력, `feeFor`·`decide` 시그니처 일치. 100 대신 10이면 480.00의 수수료가 상한 20.00
- Strachey, Peyton Jones 인용 원문 대조(PDF)
### 미해소
- (없음)
## 09장 (라운드 1)
### ❌ 정정
- (중요) "`availableCents` … On this invariant the mutable object … is better defended" → 근거를 `Payout`의 생성자와 `markPaid`로 옮기고, 잔액은 "closer to a draw" — `app-oop`의 `Seller.release(long)`은 아무 수나 받으므로 잔액 불변식이 더 잘 지켜진다고 할 수 없다
- (중요) "In the object version, those moves are methods" → "the bank's two answers are methods" — `app-oop/Payout.java`에는 approve·reject가 없고 `markPaid`·`markFailed`뿐
- valenterry의 예 "a cap on orders per month" → "the items ordered in a month" — HN 원문 "until 10000 items have been ordered in a month"
- `Money` "private state" → "a private constructor, one checked way in" — `cents`는 공개 `val`
- Key Points "a private field would close" → "private constructors would narrow"; 본문에 `copy`도 닫아야 함을 덧붙임(8장)
- 리치 객체 `open`의 "a constructor and a number" → "a few plain objects and a number"(`FeePolicy`도 필요). 동반 코드에 없는 메서드임을 밝힘
- Decider 코드의 생략 표시 자리를 `Command.Reject`가 실제로 있는 곳으로 옮김
### 🕒 신선도
- "156 lines" → "156 lines, leaving out imports and comments"(빈 줄·import·주석을 뺀 수, 통째로는 219줄)
### ✅ 확인 (요약)
- 코드 블록 전부 실제 파일과 대조. `looksPaid`·`richer`는 Kotlin 2.5.0으로, 리치 객체 `open`은 `app-oop` 사본에 넣어 javac로 컴파일. 출력 E09a·E09b 일치
- 인용 원문 확인: Fowler(2003-11-25) 셋, Goetz(InfoQ 2022) 둘과 경계 여섯, Chassaing(2021-12-17)과 일곱 요소, valenterry(HN API), Short_Hamster_Too(2021-03-13, PullPush 사본; reddit.com은 직접 열지 못함)
- 동시 요청 둘의 $5,300.00: 잠금이 없으면 두 판정이 모두 옳은 입력으로 통과함
### 미해소
- (없음)
## 10장 (라운드 1)
### ❌ 정정
- (중요) 확률 문단: 1,000번이 모두 빗나갈 확률은 균등 추출이면 0.99865^1000 = 25.9%. 그러나 Kotest 6.3.0의 `Arb.long`은 표본만 균등하고(`Random.nextLong(range)`) 2%를 edge case(여기서는 1 cent와 $5,000.00, 둘 다 맞는 금액)에 쓴다 → 26.6%. 실제 `anyAmount`를 씨앗 40,000개로 돌려 26.8%, edge 2.0%. "about 27 percent"와 이유를 적음
- (중요) 변이 연구: "when the first runs its assertion on many inputs"는 50배의 이유처럼 읽힌다. 논문은 반대로 55%가 첫 입력에서 잡혔고 많은 입력이 이유가 아닐 수 있다고 한다 → "over half … on the first input"
- (중요) 반례 해설 "another $10.00 at the bank" → "the same payout, less its $0.50 fee" — 은행에는 net을 보낸다
- "within a handful of attempts" → "in seven or eight attempts on average" (5,000/675 = 7.4)
- 동점이 가려지는 구간에 "below $50.00 the minimum hides"를 더함(전수 확인: 틀리는 금액은 모두 $58.50~$2,000.00 사이, 모두 .50)
- "works with either JVM language" → "can test code written in either JVM language" — Kotest 속성은 Kotlin으로 쓴다
- 출력 두 곳과 round-trip 코드 한 곳에 빠진 줄의 생략 표시
### ⚠️ 약화·삭제
- ShardStore "one percent": 테스트 하네스까지 합치면 코드베이스의 13%임을 함께 적음(8.2절). 유리한 수만 적지 않기 위함
### ✅ 확인 (요약)
- 675/500,000, 가장 작은 다섯, 틀리는 끝자리(.50뿐), $1,355.50의 축소 후보 9개가 모두 통과함, `feeForV0`의 단조성: Python과 Kotlin으로 다시 계산
- Kotest 6.3.0 소스: 기본 1,000회, `LongShrinker`, `ListShrinker`, 씨앗 출력. E10a·E10b·E10c 출력, 24→18→3, 일곱 예제, 83줄·60줄
- Goldstein(10·11·16·17/30, P4 인용), Ravi & Coblenz(40개, 약 50배, weak association, 노력 미측정), ShardStore(1%, 16건, model checking), QuickCheck 약 300줄: 원문 PDF로 확인. jqwik 1.10.2 안내서의 Anti-AI 조항 확인
### 미해소
- (없음)

## 05장 (라운드 1)

### ❌ 정정
- "the seventy-five impossible rows are turned away at the door" → 상태가 요구하는 값이 빠진 행만 거절된다. 있으면 안 되는 값이 든 행(예: 닫힌 시각이 있는 `IN_REVIEW`)은 받아들이고 그 값을 조용히 버린다 — `app-kotlin/.../PayoutRow.kt`의 `toPayout`, `db/schema.sql`에는 status 목록 check뿐
- "$4,000.00 … most of a month's limit" → "$5,000.00 tier"의 판매자로 한정 — 다른 tier의 한도는 $50,000.00
- "In Kotlin, the hole is closed" → 양쪽이 Kotlin인 코드로 한정(Java에서 온 platform type은 검사되지 않는다)
- 컴파일 오류 두 건에서 표시 없이 빠진 `reason:` 줄 복원 — E05b
- kaashif 인용이 문장 중간에서 마침표로 끝남 → 말줄임표 — HN API
### ✅ 확인 (요약)
- 코드·출력 E05a·E05b 일치(줄바꿈만). `describe`는 JDK 25.0.5.1에서 컴파일·실행, 낡은 `switch`의 `MatchException` 재현, Kotlin 2.5.0의 null·완전성 오류 문구 재현
- 80 = 5 × 16, 허용 5. Goetz(InfoQ)·`Optional` API note·JEP 456(JDK 22) 원문 확인
### 미해소
- (없음)

## 06장 (라운드 1)

### ❌ 정정
- Yuan: 처리기가 "empty, or only logged, or caught too much"를 48건 전부의 설명처럼 씀 → 그것은 48건의 35%(사소한 실수, `TODO` 포함). 나머지 57%는 시스템 고유 지식이 필요 — OSDI 2014 Finding 11, Figure 5
- "The failure can't travel through any code that takes behavior as an argument" → 평범한 `Function`으로 받는 코드로 한정(`throws`를 선언한 함수형 인터페이스는 통과시킨다)
- bowbahdoe: "a team took Vavr as far as it would go" → 원문은 팀을 말하지 않고 "예외를 던지지 않는 순수 함수, null은 절대 금지"라는 규칙의 결과를 말한다 — PullPush 사본
- ROP 페이지의 경고가 "the first thing you meet" → 소개 글 뒤, 영상·슬라이드 앞에 있다 — 원문 페이지
- "The two methods differ by `new Ok<>(…)`" → 본문만 그렇다(시그니처도 다르다) — `Result.java`
- `decide`가 "nearly what we had" → 잔액은 비교만 하고 예약은 호출자에게 남는다고 덧붙임 — `Payouts.java` 대 `PayoutService.open`의 `seller.reserve`
- Ines의 요청이 "every time" 한도를 넘음 → 이번 12월로 한정(한도는 달마다)
### ✅ 확인 (요약)
- 코드·출력 E06a~E06c 일치, `Result.java` 40줄, 한도 검사는 `Payouts.java` 45행, 34줄 대 15줄. 책에만 있는 `flatMap` 사슬과 무시된 `Result`는 컴파일, `-Xlint:all` 경고 없음
- 인용: Wlaschin 두 글(이유 여덟, 세 분류, 2019-12-20), jammycakes(HN API), KEEP-0127, Yuan(본문). 92%·198·48·58%, Mazinanian 656·14.48%·62.91%는 논문 본문과 일치. Vavr 1.0.0 2026-02-09, 1.1.0 2026-10-10(GitHub API)
### 미해소
- (없음)
## 13장 (라운드 1)

### ❌ 정정
- "a bug or a row it can't read" → 판매자 행으로 한정하고, 읽을 수 없는 **지급** 행은 `stuckApproved` 조회 자체를 깨뜨린다는 문장 추가. 건별 catch로는 못 막는다 — 근거: `JdbcPayoutStore.stuckApproved`, `PayoutRow.toPayout`
- session이 새는 경우 보충: 2초를 넘겨 온 여는 답, 실패한 닫기(`closeSession`은 상태와 상관없이 `Unit.right()`이고 재시도 없음), 닫기 전에 죽은 프로세스 — 근거: `BankApi.kt`, `HttpBankClient.kt`
- "runs every thirty seconds" → 앞 실행이 끝난 뒤 30초 — `@Scheduled(fixedDelay = 30)`
- 새 키 클라이언트가 "identical" → "the same retry loop" — `E13a.kt`의 `FreshKeyBankClient`에는 전체 10초와 열기·닫기 제한이 없다
- 키 만료로 두 번 지급: 은행뿐 아니라 우리 쪽이 오래 멈춰도 생긴다
### ✅ 확인 (요약)
- 끼어들기 추적: 안쪽 2초와 바깥 10초, 여는 중·송금 중·쉬는 중·닫는 중·JDBC 중 취소, sweep 둘의 경합. Arrow 2.4.0 소스(`install`과 finalizer는 `NonCancellable`, `and`는 긴 쪽 지연, `retry`는 매번 `ensureActive`, `parMap`은 `coroutineScope`)와 coroutines 1.11.0의 `await()` → `cancel(false)`
- 8.7초·10.7초·약 12초, 캡처 E13a~E13e, 코드 블록 전부
- 원문 확인: Kotlin 취소 문서 인용, Stripe v1 24시간, AWS 2015-03-04, Weimer & Necula(27개, 500만 줄 이상, 1,300건 이상, 모두 자원 해제·정리). ECOOP 2024는 원장과 일치, DOI 열림
### 미해소
- (없음)

## 14장 (라운드 1)

### ❌ 정정
- 확장 함수인 이유: "`E`를 받는 멤버" → `flatMap`이 `E`가 든 plan을 돌려주는 함수를 받아야 해서 — 멤버로 컴파일해 오류 확인(`map`·`retry`는 멤버로도 된다)
- 1판의 스택: "끝날 때까지 돌려주지 않는다" → 가장 깊은 지점에서 모두 쓰인다. 100단계 실측 깊이: 끝에 붙이기 205→7, 다음을 부르기 5→206
- "a Kotlin signature has no way to say both" → 타입은 없고 `where`의 두 경계는 있다 — `where S : HasStore, S : HasBank`로 컴파일·실행함
- `retry`의 "no counter" → "no variable that changes"(`times`가 횟수를 센다)
- `resume` 목록에 빠진 `while (true)`를 되살림 — 없으면 "walks back through the list"와 코드가 다르다
- `Deferred`에 lazy 시작이 있음을 한 문장 추가. 그래도 한 번만 돈다(실행함)
### ✅ 확인 (요약)
- v0·v1·v2·해석기·workflow 코드, 43줄/35줄, E14a~E14d 출력과 표, 해석기 따라가기(1 → 2, 목록 비움), `.retry(3)`을 안쪽 송금으로 옮기는 말(컴파일됨)
- 원문 확인: ZIO 문서 인용, Peyton Jones 인용
### 미해소
- (없음)

## 17장 (라운드 1)

### ❌ 정정
- [mechanism] "one payout that dies takes the other five with it … with no transfer made" → 가장 오래된 한 건이 곧바로 죽을 때로 한정. 스크래치에서 실제 `resendStuck`을 돌리면 첫째가 죽을 때 송금 0, 넷째가 죽을 때는 두 번 모두 한 건이 정산됐다
- "I start with the files that contain `tryPromise`" → `Effect.promise` 추가 — 바로 앞에서 말한 `pg` 어댑터(`store.ts`)에는 `tryPromise`가 없다
- "no threads to block" → 보통은 막아서는 안 되는 스레드 하나 — Node의 동기 호출은 그 스레드를 막는다
- "by convention `_tag`" → Effect의 관례(TypeScript 전체의 관례가 아니다)
- v3 연습 "if anything goes wrong" → "if the send fails" — `catchAll`은 defect를 잡지 않는다(같은 장의 설명)
- Key Points "An effect without `yield*` is … never run" → 줄에 홀로 남긴 effect로 한정 — `pipe`·`forEach`에 넘긴 effect는 `yield*` 없이도 돈다
### ✅ 확인 (요약)
- Effect 4.2.3 소스·타입: `Effect<out A, out E = never, out R = never>`, 장에 나오는 함수 이름 전부, `errors` 기본값 `"first"`, `http` 모듈의 `@stability unstable`, v3 → v4 이름 표(공식 migration 문서). `"100 milis"`는 컴파일되지 않고, 버려진 effect는 `tsc`가 말이 없다. v3 연습은 3.22.6, v4 연습은 4.2.3에서 컴파일
- 코드 블록과 출력 E17a~E17e, Kotlin 파서가 더 길지 않음(`request.ts` 67줄)
- 원문 확인: HN 셋(API, 2026-10-01·02), AffectionateMath1251(2026-03-15, PullPush 사본), ZIO FAQ, coming-from-zio, Effect 4.0 발표(43.9M, 7.1/35.6 kB, 2029년 9월). 공식 문서 services 쪽은 아직 `Context.Tag`를 쓴다
### 미해소
- (없음)

## 18장 (라운드 1)

### ❌ 정정
- (중요) [case study] Kåveland: "They stopped partway … the type to be replaced is in every signature" → 타입 교체는 하루쯤 걸렸고 거의 모든 테스트가 통과했다. 멈춘 이유는 순수하다고 한 함수가 던지는 예외를 ZIO가 defect로 다루는 차이를 어디서 놓쳤는지 확인할 수 없었던 것 — 원문. 두 effect system 병용도 본인은 "working out fine"이라고 했으므로 그 말을 적음
- (중요) [mechanism] 예외 비용 "mostly for recording the stack" → 가까이서 잡을 때만 맞다. `-XX:-StackTraceInThrowable`로 같은 벤치마크를 돌리면 584 → 61 ns, 100단계 깊은 쪽은 6,608 → 4,438 ns(3분의 2가 되돌아 나오는 비용)
- "about 1,100 … as the arithmetic says it must" → 산술은 1,000 ms(5 × 200)
- "without the review feature" → `ReviewPayout.kt` 파일만 뺀 수 — `runs/E18a.sh`
- "those extra 180 lines of mapping" → SQL과 매핑 150~190줄(183, 148, 186)
- 비교표 Kotlin 칸에 virtual time 추가 — 16장이 `kotlinx-coroutines-test`를 말한다. ZIO·Effect에만 시험용 시계가 있는 것처럼 보였다
- ZIO 90 ns는 runtime 기동을 포함한 값임을 적음 — `ZioDecision.runNow`
- 스택 추적: Effect는 함수에 이름을 붙였을 때만 돌아온다(14장의 표)
- kylethe0: "moved away from Scala" → Scala는 주로 유지보수, 새 일은 점점 Python이나 Go — PullPush 사본
- "lives in SQL" → "in a query" — `app-oop`은 JPQL. "They all start from the question" → "Most of them" — Ox는 effect를 시그니처에 적지 않는다
- epolanski 둘째 인용이 문장 중간에서 마침표로 끝남 → 말줄임표
### 🕒 신선도
- JDK 28에 "due in March 2027" 추가 — openjdk.org/projects/jdk/28 (GA 2027-03-09, JEP 543)
### ✅ 확인 (요약)
- **고친 1장 메서드를 스크래치에서 돌림**(DB `fairground_fc18`, 포트 8188): 컴파일, `PayoutServiceTest` 넷 통과, Ines 409 본문이 E01c와 같고 잔액 1240.00 그대로, 다른 요청 여덟(지급·재전송·거절 다섯·검토)도 상태와 본문이 맞고 거절은 잔액을 바꾸지 않음. `PayoutRules.check`의 네 거절을 mock 없이 확인. 옛 코드 블록은 `PayoutService.java`와 일치
- E18a·E18b·E18c 수치와 뺄셈, structured concurrency(JEP 505·525·533 preview, 543 정식)
- 원문 확인: De Goes(2022-07-13), Warski(2022-08-30), epolanski 둘, indxxxd, Scala capture checking, OCaml 5.4, Koka, Ox 1.1.3, Kyo 1.0.0-RC7, Ziverge(Effect의 "Global Premier Partner", 2026-06)
### 미해소
- (없음)
## 15장 (라운드 1)

### ❌ 정정
- defect는 이름에 `Defect`·`Cause`가 든 연산자"만" 본다 → `exit`·`sandbox`·`absorb`·`onExit` 등도 본다. "mostly"로 — ZIO 2.1.28 `ZIO.scala`
- "`open` has no `R` … you know … it doesn't call the bank" → 타입을 우회한 호출(`ZIO.attempt` 안의 HTTP)은 드러나지 않는다고 한정
- `orDie`를 찾으면 "every place" → "most of the places"(`ZIO.die`·`dieMessage`도 있다: `PayoutWorkflow.scala`의 `gone`)
- "Kotlin's signatures have no such notation" → 타입은 없고 `where`의 두 경계는 있다 — 14장 판정과 일치
- `Task`: "모든 자바 메서드가 이미 말하는 것" → `throws` 없는 자바 메서드는 checked 예외를 뺀다. "읽기 전에 아는 것과 거의 같다"로
- "Kotlin에서 `SQLException`이 지나간다" → Spring이 바꾼 예외이므로 "database exceptions"
- `IOException` = "the bank didn't answer" → "we have no answer from the bank"
- 인용이 문장 중간에서 마침표로 끝남 → 끝까지 옮김 — E15b
- Scala 입문 보충: 뒤 목록이 쓰는데 설명이 없던 `A => B`, `trait`, `Some`/`None`, 패턴 분해·조건, `{ case … }` 함수, 괄호 두 벌, `s"…"`. "ten" → "fifteen"
- 화살표를 빼먹은 단계: 컴파일되는 것은 맞고, `-Wnonunit-statement`(기본 꺼짐)가 경고한다고 덧붙임 — 두 설정으로 컴파일함
- `R`에 시계가 없다 → Kotlin 생성자에는 `Clock`이 있다고 덧붙임(우리 쪽에 불리한 사실)
### ✅ 확인 (요약)
- 코드·출력 E15a~E15c 일치(줄바꿈·표시한 생략만). 손으로 옮긴 `flatMap` 판은 컴파일됨. 별칭 넷, by-name 매개변수, `catchAll`(defect를 지나침), 기본 서비스는 2.1.28 소스와 일치. 누락된 layer는 컴파일 오류
### 미해소
- (없음)

## 16장 (라운드 1)

### ❌ 정정
- "If the password is wrong, both applications find out at the same moment" → **거짓.** 틀린 비밀번호로 돌림: `app-oop`(JPA)은 시작하지 못하고 끝난다(Hibernate가 시작 때 연결). `app-kotlin`과 `app-zio`는 뜬 뒤 첫 DB 작업에서 실패한다
- layer의 이점 "click through from the use of a service to the line that made it" → 근거 없음. "모두 한 목록에 있다"로
- 쿼리는 "whatever we call it" 끝까지 간다 → 보통 스레드에 한정. virtual thread로 막는 호출을 돌리게 설정하면 `attemptBlockingInterrupt`가 2.03초에 돌아왔다(실행함)
- DB에는 statement timeout이 "the working tool" → lock timeout, `Statement.cancel()`, `attemptBlockingCancelable`도 있다(실행함)
- "marked the fiber as interrupted" → 멈추라는 신호를 보내고 fiber가 스스로 처리한다 — `FiberRuntime.drainQueueWhileRunning`. 기다리기만 하는 fiber는 곧바로 끝난다는 문장 추가 — `processNewInterruptSignal`
- Spring "a decade of corner cases" → "two decades"(Spring 1.0은 2004년)
- "two minutes later the sweep" → 시계를 2분 뒤로 고정한 sweep — `E16b.scala`
- 늦은 닫기로 잃는 것 "a minute" → "a minute or two"(1분 지난 것만, 1분 간격으로)
- "Over a real network" → 같은 기계의 HTTP이므로 "Over real HTTP"
- 읽을 수 없는 지급 행은 건별 `catchAllDefect`로 못 막는다고 덧붙임 — 13장과 맞춤, `JdbcPayoutTx.stuckApproved`
- 표시 없이 빠진 `connect`와 응답 줄에 `…` 표시
### ✅ 확인 (요약)
- ZIO 2.1.28 소스: `timeout`(진 쪽을 `interruptAs`로 기다림)과 주석 인용, `disconnect`(daemon + `interruptAsFork`), `acquireRelease`(양쪽 uninterruptible), `catchAll`·`retry`가 interruption을 못 봄, `catchAllDefect`가 바깥 interruption을 지나침, `foreachPar`가 형제를 멈추고 기다린 뒤 죽음, `Schedule` `&&`
- 다시 돌림: 독이 든 지급 여섯(sweep 두 번 모두 defect, 송금 0, 연 session 2개 모두 닫힘, 고친 판은 로그 1줄·지급 5건), 커밋 실패는 defect로 나온다, platform thread 3.1초 대 virtual thread 1.0초(연결 닫힘)
- 컴파일 확인: `ZIO.scoped`를 빼면 오류, 순환 layer 오류, 안 쓰는 layer 경고, 책에만 있는 `foreachPar` 고친 판. 캡처 E16a~E16e 일치. kotlinx-coroutines-test 링크 열림
### 미해소
- (없음)
- (16장 보충) `app-zio`는 비밀번호가 코드에 있어, 없는 DB 이름으로 돌려 확인했다: 서비스는 뜨고 첫 트랜잭션(시작 직후의 sweep)에서 실패를 로그에 남긴다

## 통합본 점검

대상: `editor_notes.md`의 "새로 쓴 기술 문장" 44개, 부록 A·B, 참고문헌. 수정은 `04_manuscript.md`에 직접 했다.

### ❌ 정정
- 부록 B 시작 명령: 명령 뒤의 `# port 8081`은 macOS 기본 셸(zsh)의 대화 모드에서 주석이 아니라 인자가 된다(재현함) → 포트와 명령을 표로 옮기고 블록에서 주석을 뺌
- 부록 A "Time"의 Java 반복: "a loop" → "Spring's `RetryTemplate`, or a loop" — `app-oop/HttpBankClient.java`. sleeper를 넘기는 것은 손으로 쓴 loop에만 해당한다(`RetryTemplate` 7.1.1은 `Thread.sleep`을 직접 부른다)
- 부록 A 머리말: "the four implementations" → Java 행의 거절·규칙은 Java 코어의 것이고 Spring 서비스는 여전히 예외를 던진다고 밝힘 — `app-oop`에는 `Result`가 없다
- 부록 B 폴더 표: `labs-*`에 14장, `app-oop`에 4·8·9·11장, `core-kotlin`에 3·11장 추가
- 부록 B `run check`: `npm ci`가 먼저 필요하다고 덧붙임. `E00`은 손으로 띄운 서비스와 같은 포트를 쓴다고 덧붙임(`runs/lib.sh`의 `background`는 포트가 열려 있으면 옛 서비스를 그대로 쓴다)
- 11장: 종이에 적은 숨은 출력을 모두 "save or send" → "exceptions aside"(2장의 목록에는 예외가 들어 있다)
- 1장: "The signature of `open`" → "The original signature" — 고장 난 판의 시그니처는 거절될 수 있음을 말한다
- 서문: 출력이 모두 "that code"의 실행 → "real runs" — 2·3장 예제 일부는 지면에만 있는 코드의 출력
- 참고문헌: Effect 글의 제목은 "Effect 4.0", ZIO FAQ는 "Frequently Answered Questions", KEEP-0441은 원제로. "Coming from ZIO"는 3판 문서로 넘어가므로 그렇게 적음
### ✅ 확인 (요약)
- 나머지 문장은 가리키는 장·코드와 일치. 지운 코드 블록(5·9·11·13장)을 가리키는 "above/below"는 없고, 6·11·12장으로 보내는 말은 모두 실제 목록에 닿는다. 13장에 남은 `SendPayout.invoke`는 실제 파일과 같음
- 부록 A 모든 칸: 네 앱의 소스와 Effect 4.2.3 타입 선언, Arrow 2.4.0, ZIO 2.1.28
- 부록 B 실행(코드 사본): `npm ci`, `run check`, `./gradlew test`, `./run.sh E01a`, `E07a` 비교, `E00`(캡처와 같음), DB·은행·네 서비스 시작, 첫 요청(모두 409), `_script`의 네 단어, `_stats`, `_log`, `_reset`. 실험 목록은 `runs/`와 일치. `docker compose down`은 돌리지 않고 `compose.yaml`로 확인
- 참고문헌: DOI는 Crossref·DataCite로 저자·제목·연도 대조, 나머지 링크는 모두 200. Stack Overflow는 403이라 API로, HN 아홉은 API로 확인. JEP 468은 Candidate, 543은 JDK 28에 Integrated
### 미해소
- (없음)
- 한계: Reddit은 200이지만 본문이 자동 접근에 열리지 않아, 댓글 내용은 앞 라운드의 PullPush 사본 판정을 따른다

## 수락 게이트 1차 조치 점검

대상: `gate_fix.diff`의 바뀐 문장만. 수정은 `04_manuscript.md`에 직접 했다.

### ❌ 정정
- 17장: 동시에 온 같은 요청 둘이 "may both be told 201" → "may both get the status code of a new payout" — 은행 응답 전이면 두 번째는 보통 `Approved`를 읽어 202다. `app-effect/src/server.ts`의 `show`, 15장의 표현과 맞춤
- 18장: 세 열의 공통 한계로 "a JDBC query usually doesn't [listen]" → 일반 스레드에 한정. virtual thread에서는 멈추지만 연결을 잃는다 — 16장의 실측과 맞춤(첫 열이 virtual thread다)
- 18장 ICSE 2012: "wrote three parallel programs" → "worked on three projects for multicore machines" — 초록은 "three projects, including an industrial application"
- 18장 ICSE 2012: "doesn't favor the functional side" → "on effort"로 한정 — 초록은 코드 길이는 Scala가 낫고 함수형이 성능을 해치지 않는다고도 적는다
### ✅ 확인 (요약)
- ICSE 2012 초록(OpenAlex): 13명, "clearly refute", 평균 실행 시간 비슷, 병렬 확장은 Java, 저자·제목
- Tevm #2063(GitHub API): 2026-05-21 "got minimal usage", 2026-11-27 `tevm-effect` 패키지로 되돌림. epolanski의 두 댓글은 2026-05-30과 06-30(HN API)
- Warski 원문: "to the degree that we've been using it, there haven't been significant differences"
- `app-effect`: 거래 전에 id를 따로 조회하고(`wasKnown`), 시계는 `store.transaction` 전에 읽는다(`workflow.ts`)
- kylethe0의 effect system은 `research/community.md`의 인용과 일치(Reddit 원문은 다시 열지 않음). 취소 칸은 13·16장과, 새 순서도는 본문과 일치. 1·8·10장, 서문, 부록 B의 바뀐 문장 이상 없음
### 미해소
- (없음)
