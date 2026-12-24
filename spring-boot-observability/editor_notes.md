# 편집 노트

## 통권 변주 (편집 뒤)

| 장 | 오프닝 | 클로징 | 눈에 띄는 말버릇 |
|---|---|---|---|
| 1 | 실패 장면 (고객 메시지) | 독자 과제 (결제를 고장 내고 두 목록 쓰기) | "That is" (3) |
| 2 | 정의 뒤집기 ("UP") | 열린 질문 | 의문문으로 여는 절 |
| 3 | 카운터 한 줄과 질문 | 독자 과제 (지표 다섯 개 고르기). 원래 4장과 같은 "한계를 말하는" 끝맺음이라 바꿈 | - |
| 4 | 수치 (평균 3.095초) | 한계 한 문장 | "deserve(s)" (3) |
| 5 | 일화 (44 GB) | 열린 질문 | - |
| 6 | 앞 장 콜백 | 점검 목록 | "Break N" (의도한 구조) |
| 7 | 일화 (200과 빈 본문) | 세 질문의 판단 규칙 | - |
| 8 | 실제 알림 이름을 인용문으로. 원래 "It is 3 a.m."이라 9장의 "It is 12:46:07"과 겹쳐서 바꿈 | 빈칸 채우기 | - |
| 9 | 알림이 울린 장면 | 사건 기록 | - |
| 10 | 앞 장 콜백 | 1장의 질문에 답함 | - |

"Let's"는 책 전체 10회, "Suppose" 7회로 과포화가 아니다.

## integration_notes.md 항목별 처리

| 묶음 | 항목 | 처리 |
|---|---|---|
| 6-7 | 6장 실행자 빈 | 최종 원고가 V21 캡처의 코드와 일치. 수정 없음 |
| 6-7 | 6장 도입의 `PROPAGATE_CONTEXT=false` | 5장 끝은 세 줄 모두 ID가 있고, 6장은 "스위치를 바꿔 새 주문을 넣는" 새 상황으로 시작. 맞음 |
| 6-7 | 7장의 "as Chapter 3 explained" | 3장 "Names and labels"에 있음 |
| 6-7 | `patch` 명령 | 6·7장과 부록 A에 같은 명령 |
| 4-5 | 6장은 5장 검색 결과가 아님 | 위와 같음 |
| 4-5 | 실패 주문 1건으로는 오류율이 움직이지 않음 | 7·8장에 어긋나는 문장 없음 |
| 4-5 | 4장 실패 연습은 실행했다고 쓰지 않음 | 그대로 둠 |
| 4-5 | 실패 주문의 라벨 | 4장이 V06-error-labels와 일치 |
| 4-5 | OWASP Docker 참고문헌 | 추가 |
| 1-3 | 네 질문의 순서 | 1장과 10장 모두 how many, since when, where, why |
| 1-3 | "Send one, see one" 문구 | 3장에서 정의, 이후 장은 이름으로만 부름 |
| 1-3 | 1.7건/초는 부하 속도가 아님 | 3장에만 나오고 설명이 붙어 있음 |
| 1-3 | `up`이 0으로 떨어짐 | 3장과 8장의 서술이 맞음 |
| 사실 검수 | "same setup in every language" | 6장과 10장 모두 에이전트는 JVM 전용 |
| 사실 검수 | 3장 1.7건/초 문단의 순서 | 유지 |
| 사실 검수 | 우아한형제들 2019년 글 | "described in 2019" 유지 |
| 사실 검수, 8-10 | 1장 "yesterday's deployment" | "this morning's deployment"로 고침. 10장은 배포를 말하지 않아 맞음 |
| 8-10 | 번레이트 32초와 약 1분 30초 | 8·9·10장이 일치. 번레이트 알림이 어느 쪽이든 먼저라는 설명은 8장에 있음 |
| 8-10 | 수정의 대가 `PENDING` | 9장에 있음 |
| 8-10 | "three bags, or for none?" | 1장에 유지, 10장이 답함 |
| 8-10 | 10장의 부록 B 안내, Alertmanager 문서, HN 39531882 | 부록 B와 참고문헌에 있음 |
| 8-10 | 대시보드 이미지 두 장 | 최종본 사용 |
| 8-10 | 4장 중앙값 12 ms와 평균 13 ms | 두 한정어 유지 |
| 8-10 | `CannotGetJdbcConnectionException` 미실행 고지 | 유지 |

## 본문에서 바꾼 것

- 1장: 8081이 두 번째 포트라는 한마디 추가. 2장: `/faults` 경고 반복 삭제.
- 4장: 대시보드 JSON을 싣지 않으므로, 파일을 직접 만든 독자에게 부록 A의 질의로 먼저 만들라는 안내 추가. 문장 두 곳 줄임.
- 6장: 5장과 똑같은 예외 처리기 코드를 빼고 말로 가리킴. 첫 트레이스가 1장의 그 주문임을 밝힘. "Boot's own executor"를 풀어 씀.
- 7·8장: Woowahan Bros 소개가 세 번 나와 2장에만 둠. 8장: on-call 정의는 1장에 있으므로 줄임.
- 10장: tail sampling과 Java 에이전트에서 6장과 겹치는 설명을 줄임. OpenTelemetry Sampling 인용은 6장에만 남음.
- 그림: 책 전체에서 1~7번으로 다시 매기고, 캡션과 대체 텍스트를 나눔.

## 부속의 근거

- 부록 A는 스크립트로 `example/`에서 복사했다. 실린 파일 36개가 원본과 같고, 본문에 전문이 있는 6개 파일도 원본과 대조했다. 대시보드의 질의는 JSON에서 뽑았다. 손으로 만든 대시보드를 JSON으로 저장하는 길은 실행하지 않았고, 부록에 그렇게 적었다.
- 부록 B는 01_reference.md 5.3이다. 3.4의 구조화 로그 한 줄은 같은 문서 A6에서 왔다.
- 참고문헌은 본문·부록 B에서 인용한 URL과 1:1로 맞다. 01_reference.md 6장에 없던 문서 페이지(Alertmanager 설정, OWASP Docker, Boot 클라우드 배포, Framework Error Responses, Prometheus Storage 등)는 factcheck_log.md에서 확인된 것이다.
- Jongho Jeon의 글은 사이트가 자동 접속을 막아 원제목을 확인하지 못했다. 설명형 제목으로 적었다.

## 제안 (고치지 않음)

- 예제를 공개 저장소에 올리면 부록 A를 링크와 파일 목록으로 줄일 수 있다. 지금은 독자가 42개 파일을 직접 만들고 대시보드도 손으로 만들어야 한다.

## 수락 검수 라운드 1 반영 (2026-12-24)

**차단 항목**
1. 9장 표의 풀 크기 20: 접수 414 → 524 (V19-fixes: 성공 414 + 실패 110). 50(518, 실패 0)과 본문의 519·526은 캡처와 맞아 그대로 둠.
2. 6장 "Break 3": "the order's ID" → "the order's trace ID".
3. 1~9장의 명령을 순서대로 따라가며 상태를 맞춤.
   - 2장: 실습 뒤 `docker compose start order-service`와 `faults.sh 0 0 0`.
   - 6장: 실행자 빈을 넣어 봤다면 지우고 다시 빌드.
   - 8장: 서비스를 멈추기 전에 결제를 되돌리고 약 5분 기다림(5분 창에 오류가 남으면 `OrdersHighErrorRatio`가 조용하지 않음). 실습 뒤 부하 중단과 order-service 재시작.
   - 9장: `docker compose down` 뒤 `up -d`로 시작. 손으로 만든 대시보드도 지워지므로 먼저 내보내라고 적음. 풀 크기 실험에 전체 명령, 끝에 `faults.sh 0 0 0`.
   - 1·4·5·6·7장의 나머지(결함, 스위치, 로그 레벨, 패치 두 개)는 원래 되돌리는 안내가 있음. 따라가기는 글과 설정 파일로 확인했고 스택을 새로 실행하지는 않음.

**비차단 항목:** 권고 1~10 반영 (JVM 웜업, 트래픽 선, "or the logs" 삭제, instrumentation 정의, 1.7과 4.6 문단 축약, Redis·trace backend·rolling back 풀이와 incident → outage, Gradle 래퍼, 패치 명령과 `application.yaml` 위치, "Label best practices", 그림 2가 다른 실행이라는 말). 권고 11(매니페스트 `license`)은 비워 두라는 지시가 있어 그대로 둠. 권고 12는 사용자 판단.

이제 정본은 `04_manuscript.md`이다. `chapters/09_final.md`에는 414가 남아 있다.

## 예제 저장소 공개 반영 (2026-12-24)

- 부록 A: 파일 사본을 빼고 저장소 링크, `git clone`과 시작 명령, 폴더 표(설명하는 장 번호)로 바꿈. 본문이 기대는데 본문에 없는 파일은 없어서 따로 싣는 파일도 없다. 위의 "부속의 근거"에서 부록 A 항목과 "제안"은 이로써 끝남.
- 서문·1장: 클론한 뒤 명령 하나로 시작. 래퍼 만들기와 파일 직접 만들기 안내 삭제. 클론 폴더는 `spring-boot-observability-example`, `beanshop`은 Gradle·Compose 프로젝트 이름이라고 1장과 부록 A에 적음.
- 4장의 "대시보드를 먼저 만들라"와 9장의 "대시보드를 내보내라" 삭제. 대시보드는 파일에서 올라오므로 `docker compose down` 뒤에도 돌아온다.
- 5장: `config.alloy`를 새 파일로 교체하고 `refresh_interval` 이유를 한 문단 추가 (captures/V07-alloy-discovery.txt).
- 전문을 싣는 6개 파일을 스크립트로 `example/`과 대조해 모두 같음. 공개 저장소를 새로 클론해 `example/`과 비교했고, `gradlew.bat`의 줄바꿈 문자만 다르다.
- 예제 코드의 라이선스는 정해지지 않아 책에 적지 않음. 콜로폰의 라이선스는 책에만 해당한다.

## After round 2
- Five non-blocking wording fixes from 05_acceptance.md round 2 applied (Ch 1, 5, 8, 9). Rebuild keeps the payment fault (checked by running); a readiness wait was added before the pool test.
