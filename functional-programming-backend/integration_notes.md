# 통합 메모 (오케스트레이터)

## 묶음 A (1~4장)
- 2장의 "the swap test"는 참조 투명성의 별명. 3·4장도 쓴다. 뒤 장이 써도 된다.
- 약속: 2장→6장(거절을 출력으로), 2장→8장(잘못된 금액·빈 memo), 2장→9·12장(낡은 월 합계), 2장→11장(독자가 적은 숨은 입력 목록을 11장이 받아 준다), 3장→11장(JPA와 불변), 1장→12장(커밋 규칙·표·해결), 4장→7장(`Optional<Optional<Payout>>`), 4장→14장(두 번 돌릴 수 있는 설명, 재귀 없는 깊은 호출).
- 1장 "두 번째 시도는 $280.00, 세 번째는 잔액 부족"은 코드로 추론한 것(돌리지 않음).
- 참고문헌: Hughes 인용은 저자 배포본, 링크는 학술지 DOI. 91개 저장소 연구(3장)는 preprint.

## 묶음 B (5~8장)
- 자바 `decide` 전문은 6장, Kotlin의 `ensure` 넷은 7장, Kotlin `settle`은 5장에 있다. 9장이 다시 싣지 않는지 확인.
- `defect`·`typed error` 정의는 6장, `chain`·`combine`은 7장, Kotlin 문법 입문은 7장, `value class`·`companion object`는 8장.
- 5장이 row 매핑(모르는 status는 예외)을 11장에 약속. 7장이 `runCatching`을 13장에 약속.
- 5장은 Goetz의 2022 글을 인용한다. 9장이 "that we met in Chapter 5"라고 한다.
- 추가 출처: JEP 456, JDK `Optional` API note, Wlaschin의 세 오류 정의.

## 묶음 C (9~11장)
- 추가 출처: Fowler "AnemicDomainModel"(2003-11-25), Seemann의 댓글, Chassaing의 문장.
- 11장이 셸에 사는 규칙 셋(SQL의 REJECTED/FAILED 제외, UTC 월 경계, 거절 시 환불)을 밝힌다. 18장이 "모든 규칙이 코어에"라고 하면 모순.
- 11장이 이미 514 대 699, 21 대 204를 말한다. 18장은 되짚기만.
- 9장 끝 = `S-1001`의 $300.00 두 건 → 12장. 11장 끝 = 트랜잭션 안에서 거절 돌려주기 → 12장 오프닝.

## 묶음 D (12~14장)
- 새 `payoutId`를 두 판매자가 동시에: 실제로 돌렸다. 하나는 지급, 다른 하나는 `DuplicateKeyException`, 잔액 그대로.
- 중첩 `tx.either`(안쪽 Left, 바깥 Right): `UnexpectedRollbackException`.
- `ResendStuck`: 한 건이 예외를 던지면 `parMap`이 나머지를 취소한다. 늘 실패하는 한 건이 sweep 전체를 막을 수 있다(두 번 돌려 0건 정산). 책은 건별로 잡으라고 권하고 앱은 그대로라고 밝힌다. `app-oop`의 `StuckPayoutJob`은 건별로 잡는다.
- 13장 끝 표의 마지막 칸 이름 "Could a value carry it?". 14장이 `Plan`으로 채운 답: yes, yes, yes, half, no, yes → "one and a half boxes left".
- 추가 출처: Stripe 멱등 키 문서, AWS 2015 backoff와 jitter, PostgreSQL 18 isolation 문서, Spring 7.1.1 소스와 `RollbackOn.ALL_EXCEPTIONS`.

## 묶음 E (15~18장)
- 재전송 중 한 건이 defect로 죽으면 ZIO(실행 확인)·Effect(실행 확인)도 sweep 전체가 멈춘다. 16장이 전말, 17장은 짧게, 13장은 Kotlin. `app-oop`만 건별로 잡는다. 앱 코드는 그대로.
- 17장은 커뮤니티 인용이 넷. 줄인다면 chrysoprace의 질문.
- 15·18장에 Key Points 없음(계획대로), 15장 그림 없음.
- 18장이 1장의 메서드를 고친 세 줄은 `code/`에 없고 스크래치에서 돌렸다.

## 사실 검수가 남긴 "장 간에 맞출 것"
- Spring 커밋 규칙: 값으로 돌아온 실패 중 이미 끝난 실패 `Future`와 unchecked 예외를 담은 Vavr `Try`만 롤백. "정상 반환 = 커밋"이라고 통으로 쓰지 않는다(1·12·18장).
- JPA는 커밋 때 비교하고 쓴다(1·3·12장).
- 시계는 "요청마다 한 번"이 아니라 결정마다 읽는다.
- Harbor 글의 저자는 founder. "ended the experiment"가 본인 표현.
- Yuan: 92·35·57~58%는 모두 48건의 몫, 표본 198건.
- `toPayout`은 필요한 값이 빠진 행만 거절한다. 남는 값은 조용히 버린다(5·11장).
- Kotlin 코어 156줄은 빈 줄·import·주석 제외. 699줄은 `ReviewPayout.kt`만 뺀 것(controller와 `Problems.kt`의 검토 코드는 들어 있다).
- 은행에는 `net`을 보낸다. `app-oop`에는 검토 기능이 없다.
- Kotlin 재전송은 앞 실행이 끝난 뒤 30초. ZIO·Effect는 각자의 주기.
- Kotlin에 `&` 타입은 없지만 `where` 절의 두 경계로 같은 뜻을 쓸 수 있다(14·15장).
- Kotest 생성기: 고른 추출이면 26%, Kotest는 끝값에 2%를 써서 약 27%.
- 규칙이 모두 코어에 있다고 쓰지 않는다(셸에 셋).
- 참고문헌 추가: Helland CIDR 2015(인용 출처), JEP 456, JEP 468, `Optional` API note, Fowler 2003, Chassaing, Spring 7.1.1 `TransactionAspectSupport`·`RollbackOn`, Spring rollback 문서, Hibernate 7.1 user guide(Boot 4.2.1은 Hibernate 7.4.18을 싣는다), "Why Spring Data JDBC?", PostgreSQL 18 isolation, Stripe 멱등 키, Marc Brooker/AWS 2015-03-04.
- 틀린 비밀번호: `app-oop`만 시작할 때 실패한다. `app-kotlin`·`app-zio`는 첫 DB 작업에서. (16장)
- 예외가 느린 이유는 스택 기록과 되감기로 나눠 말한다(18장).
- 16장은 `kotlinx-coroutines-test`의 가상 시간 문장을 지킨다(18장 표가 기댄다).
- 참고문헌 추가: ZIO 2.1.28 API 문서(timeout, disconnect, attemptBlockingInterrupt), `kotlinx-coroutines-test`, JEP 543·505·525·533, JDK 28 project page, Ziverge "Effect has a services partner"(De Goes, 2026-06), Effect v3→v4 migration guide.
