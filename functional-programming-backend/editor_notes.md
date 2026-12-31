# 편집 노트

정본은 이제 `04_manuscript.md`다. `chapters/*_final.md`와 `code/`는 고치지 않았다. 미해소 항목은 없다.

## 통권 변주 표

말버릇 횟수는 편집 뒤 원고의 산문에서 grep으로 셌다.

| 장 | 오프닝 기법 | 클로징 형태 | 최다 반복 말버릇 |
|----|------------|------------|-----------------|
| 1 | 실패 장면 | 열린 질문 | plain (5) |
| 2 | 실패 장면(깜빡이는 테스트) | Key Points | nobody (4) |
| 3 | 코드 상황 | 짧은 성찰 | plain (4) |
| 4 | 정의 뒤집기 | 열린 코드 문제 + 5장으로 가는 다리 | I'd (5) |
| 5 | 수사적 질문 | Key Points | I'd (4) |
| 6 | 일화(Wlaschin의 경고) | 코드 리뷰 규칙 한 줄 | plain (5) |
| 7 | 코드 비교, 6장 콜백 | Key Points | plain (6) |
| 8 | "두 줄 중 하나는 버그" 퀴즈 | 점검표 | That's a/the… (4) |
| 9 | 풀 리퀘스트 논쟁 | Key Points | plain, nobody (각 3) |
| 10 | 눈에 띄는 숫자($58.50) | 조언 | plain (3) |
| 11 | 10장 콜백 | 12장으로 넘기는 긴장 | plain, I'd (각 3) |
| 12 | 1장 콜백 | Key Points | plain (6) |
| 13 | 상황 + 질문 | Key Points | ordinary (3) |
| 14 | 용어 재정의 | ZIO 예고 | It's a/an… (6) |
| 15 | 1장 코드 콜백 | 16장으로 넘기는 긴장 | That's a/the… (3) |
| 16 | 뜻밖의 측정값 | Key Points | plain (6) |
| 17 | 인용 | Key Points | plain (8) |
| 18 | 직접 질문 | 1장으로 돌아가는 마무리 | I'd (13) |

- 1·2장이 모두 실패 장면으로 열리지만 종류가 다르다(돈이 사라진 운영 사고 / 월말에만 깨지는 테스트). 계획의 배정이라 두었다.
- 12·13장, 16·17장은 Key Points가 이어진다. 역시 계획의 배정이다.
- 줄인 말버릇: honest, worth, on purpose, a perfectly…, quietly, "That is the/why…"로 끝나는 문단. 18장의 I'd는 의견을 내는 장이라 두었다.

## 구조 변경

문장 단위 손질 말고 단락이나 코드 블록이 움직인 것만 적는다.

- **4→5장:** 4장 끝 `Optional<Optional<Payout>>` 코드 뒤에 마무리 문단을 새로 썼다.
- **8→9장, 11→12장:** 뒤 장의 첫 문단이 앞 장을 받도록 고쳤다. 14→15장은 이미 이어져 두었다.
- **9장:** Java `decide` 코드 블록 삭제. 6장에 같은 메서드가 있어 가리키는 문장으로 바꿨다.
- **5장:** `FeePolicy` 인터페이스 블록 삭제. 4장에 있다.
- **11장:** `lockSeller` 블록 삭제. 12장이 같은 코드를 설명하므로 거기에만 둔다.
- **13장:** `SendPayout` 블록에서 `record` 함수 삭제. 11장에 전문이 있어 핵심 한 줄만 인용한다. 남은 부분은 `code/`와 같다.
- **12장:** `suspend` 재설명 삭제. $300 경합은 9장을 다시 부르는 방식으로 줄였다.
- **제목:** 5~11장의 `##`·`###`를 다른 장처럼 문장식 대소문자로 맞췄다. 11장 "An Honest Comparison With `app-oop`" → "Measured against `app-oop`", 12장 "What a pure function can't see" → "Two requests, one set of facts"(9장 제목과 거의 같았다).
- **표기:** "code base" → "codebase", 인용부호와 쉼표 순서를 미국식으로 통일, 9·12~16장에 축약형을 늘려 다른 장과 어조를 맞췄다.
- **부속:** 저자, 판권, 서문(444단어), 차례, 부록 A·B, 참고문헌. 18장이 책을 닫으므로 에필로그는 없다.

## 장 간 정합

- **충돌 1건, 해결.** Ines의 $300 동시 요청이 9장에서는 노트북과 휴대폰, 12장에서는 브라우저 탭 두 개였다. 먼저 나온 9장에 맞췄다.
- **숫자 충돌은 없다.** 18장의 514/699/640/782와 DB 제외 493/495/471/575, 두 차이 126~268, 4장의 25.30/24.80을 대조했다.
- **지키지 않은 예고 1건, 해결.** 2장이 독자에게 숨은 입출력을 종이에 적게 하고 나중에 쓰겠다고 했으나 받는 장이 없었다. 11장에 받는 문단을 넣었다.
- `integration_notes.md`의 항목은 모두 원고와 대조했다. 대부분 final에 이미 반영돼 있었다(Spring 커밋 규칙, 커밋 시점의 JPA, 결정 시각의 시계, Harbor, Yuan 비율, `toPayout`, 156/699의 정의, `where` 제약, 27%, 셸 규칙, 비밀번호 실패, 가상 시간).

## 수락 게이트가 알아 둘 것

- 본문에 `E12a.kt`, `E12b.kt`(12장), `E17a.ts`(17장) 같은 이름이 남아 있다. 실행 번호가 아니라 그 코드가 든 파일의 경로라서 두었다. 코드 블록 안의 `labs/…` 경로도 같다. 실행 번호와 장의 대응은 부록 B에만 있다.
- 린트의 `internal` 항목이 "ledger"와 "reference documentation"에 걸리지만 회계 원장과 문서 이름이라 문제없다.
- 참고문헌의 JEP 505·525·533과 JDK 28 페이지는 본문 링크가 없다. 18장의 "JDK 25, 26, 27에서 미리보기, 28에서 확정 예정"을 받치는 출처라 실었다. 나머지 참고문헌은 모두 본문에 링크가 있고, 본문 링크도 모두 참고문헌에 있다.
- 매니페스트의 `license`는 지시대로 비웠다. 빌드 스크립트가 `CC BY-NC-SA 4.0`으로 채우며, 판권 면에 같은 문자열이 있다.
- 부록 B의 명령 중 직접 돌린 것: 서비스 넷과 은행의 시작 명령과 첫 요청(모두 예상한 409), `bash runs/E07a.sh`와 캡처 비교, `./gradlew test`, `npm --prefix app-effect run check`. **돌리지 않은 것:** `npm ci`, `docker compose … down`, `/_script`·`/_stats`·`/_log`·`/_reset` 요청. 이 넷의 형식은 `BankSim.java`를 읽고 확인했다.

## 분량

합계 48,320단어, 계획(48,000)의 101%. 장별로 중앙값의 89~115%, 계획 대비 -7~+13%로 플래그가 없다.

## 새로 쓴 기술 문장

수락 게이트 전에 사실 확인이 필요한 문장이다. 뜻이 그대로인 단순 어순 변경은 뺐다.

### 본문

1. 1장: "The signature of `open` told us almost none of that."
2. 4장 끝: 중첩 `Optional`은 "two envelopes around a single question"이고, 이를 벗기는 `map`의 사촌은 6·7장에 나온다. `Optional`은 "a value that must be exactly one of a short list of alternatives"다.
3. 5장: Goetz가 3장에서 레코드의 얕은 불변성을 말한 바로 그 사람이라는 콜백.
4. 5장: 컴파일러의 알림에는 한계가 둘 있고, 첫째는 검사가 `switch`를 컴파일할 때 이루어진다는 것.
5. 5장: "The `FeePolicy` interface from Chapter 4 has one operation, `feeFor`."
6. 7장: `map`만 쓰면 `Optional` 속 `Optional`, 스트림의 스트림, `Result` 속 `Result`가 된다. 첫째는 4장이 끝난 자리다.
7. 8장: Java `Money`는 2장에서 본 레코드에 `parse`를 더한 것이다.
8. 9장: 월 한도는 8장에서 타입에 넣지 못한 규칙 중 하나다.
9. 9장: Java의 같은 함수는 6장의 정적 메서드 `Payouts.decide`이고, 같은 검사를 같은 순서로 가드 절로 한다.
10. 10장: "The number 675 comes from this run."(전수 실행)
11. 11장: 종이에 적은 숨은 입력은 셸이 함수 호출 전에 모을 것이고, 숨은 출력은 뒤에 저장하거나 보낼 것이다.
12. 11장·12장: `lockSeller`는 `JdbcPayoutStore`에서 가장 짧은 축에 드는 메서드이고, 12장의 코드는 `JdbcPayoutStore.kt`에서 왔다.
13. 12장: 9장 끝의 $300 요청 둘이 노트북과 휴대폰에서 동시에 오고, `decide`는 두 번 다 같은 숫자를 받는다.
14. 12장: Harbor는 "1장 끝의 네 곳 목록"에 있던, 임상시험 소프트웨어 회사다.
15. 13장: `record`는 판매자를 잠그고 지급을 다시 읽으며, `if (current !is Payout.Approved) return current` 덕분에 그사이 닫힌 지급을 그대로 돌려준다.
16. 13장: 답이 없으면 `invoke`는 로그 한 줄을 남기고 지급을 그대로 돌려준다.
17. 13장: `ResendStuck`은 지난 실행이 끝난 지 30초 뒤에 다시 시작한다(문장만 나눔).
18. 13장: JDBC 호출 중 취소가 오면 블록은 끝까지 가서 커밋하는데, "which does no harm here."
19. 14장: 4장의 스트림은 한 번만 쓸 수 있고, `Plan`은 몇 번이고 돌릴 수 있다.
20. 14장: 스택이 차면 4장의 재귀 합처럼 죽는다.
21. 16장: `disconnect`의 뒤에 남는 호출은 "Once, that does little harm. In a loop it's dangerous."
22. 16장: "This combination is what makes people speak of an effect *system*."
23. 17장: "Some things need hardly any adapting."

### 새로 단 링크

24. 3장: "no built-in syntax"에 JEP 468.
25. 16장: `timeout`의 문서 주석에 ZIO v2.1.28의 `ZIO.scala`.
26. 18장: "scheduled to become final in JDK 28"에 JEP 543.
27. 18장: Ziverge가 Effect의 상용 파트너라는 말에 Ziverge 블로그 글.

### 부속

28. 서문: 장별 언어 안내(1~7장은 주로 Java, 7장에서 Kotlin으로 전환, 15~17장은 Scala와 TypeScript), 건너뛰어 읽는 순서, 출력이 실제 실행 결과라는 문장.
29. 부록 A "States and values", "Refusals" 표와 설명(`Result`는 40줄 타입, 글자 순서는 Effect만 다름).
30. 부록 A "Steps that depend on each other" 표, 그리고 `Effect.fromResult`가 Effect 자신의 `Result`를 받으므로 17장은 네 줄짜리 함수를 쓴다는 설명.
31. 부록 A "Handling failures" 표와 `CancellationException` 주의.
32. 부록 A "Dependencies" 표와 `Store & Bank`/`Store | Bank` 설명.
33. 부록 A "Time" 표.
34. 부록 A "Stopping and cleaning up" 표 둘.
35. 부록 A "Several at once" 표와 "In all three, a defect in one task stops the others."
36. 부록 A "Ending a transaction" 표.
37. 부록 B 폴더 표와 코어·고장 난 서비스의 위치.
38. 부록 B 준비물: JDK 25, Docker Compose와 PostgreSQL 18(포트 5433), Node 26, `bash`·`curl`·`nc`·Python 3, Gradle 래퍼가 나머지를 내려받음, macOS에서 실행.
39. 부록 B 실행 방법: `run.sh`는 DB와 은행을 띄우고 표본을 다시 넣으며 `captures`를 덮어쓴다. `runs/`를 직접 부르면 덮어쓰지 않는다.
40. 부록 B 실험과 장의 대응표, `E00`이 네 서비스에 요청 13개를 보낸다는 문장.
41. 부록 B: 18장 끝의 고쳐 쓴 메서드 등 일부 코드는 지면에만 있다.
42. 부록 B 시작 명령과 포트(8081~8084, 9090), `FAIRGROUND_NOW`가 필요한 이유.
43. 부록 B 은행 대본: 단어 넷(`ok`, `slow`, `down`, `decline`)과 JSON 배열 형식, `/_stats`, `/_log`, `/_reset`, 은행이 지급 id를 기억한다는 문장.
44. 부록 B: 네 서비스가 기본으로 같은 DB를 쓴다. `./gradlew test`는 심어 둔 실수를 찾는 테스트까지 포함해 초록이어야 하고, `check`는 타입 검사다.
