# 통합 메모 (오케스트레이터 전용)

## 묶음 A (1~4장)
- 1장: latency = 시작된 일 하나가 걸리는 시간, response time = 줄 선 시간까지. 네 질문은 "What waits? What's shared? What's scarce? Who cleans up?"
- 2장: `x=1; ready=true` 조각은 example/에 없음(스크래치에서 volatile로 실행). 평범한 필드의 실패는 Manson·Pugh·Adve 2005로 인용
- 3장: invariant, critical section, compound action, lock ordering 정의. thread dump·jcmd 한 문장 소개 뒤 13장으로. 6장이 synchronized 변화, 12장이 DB의 마지막 방을 맡는다고 약속
- 4장: fan-out, orphaned task, interruption, rejection 정의. 자기 풀을 기다리는 고갈(9장 runBlocking이 받을 수 있음). 5장이 common pool을 다룬다고 약속
- 공급자 이름: 4장은 code font, 5~9장은 plain → plain으로 통일

## 묶음 B (5~8장, 부록 A)
- all-or-nothing/best effort는 5장, concurrency limit/rate limit/load shedding은 7장 정의
- 8장 코드·출력 125줄. 줄이려면 V25 출력부터
- 7장은 12장이 커넥션 풀 숫자를, 6장은 13장이 pinning 보고 방법을 다룬다고 약속

## 묶음 C (9~11장)
- 9장: thread starvation 정의, `limitedParallelism` view는 스레드 수를 제한할 뿐 suspending 호출은 제한하지 않음(11장 Semaphore가 답). 14장이 `Dispatchers.IO` 대 virtual thread 비교를 한다고 약속
- 10장: 드라이버 자체 타임아웃도 설정하라고 권함 → 12장과 맞출 것
- 새 이야기 세부: 야간 가격 갱신 작업($0 표시), 프런트 데스크 가격 화면, 가격 변경 감사 로그, 카드 입력 중 방 hold

## 묶음 D (12~14장, 부록 B)
- 12장: `SuspendingBookings`(본문 전용, 스크래치 실행)
- 13장: 2장의 `StagedInventory` 발췌를 다시 싣는다. 2장에도 있으면 한쪽을 줄일 것
- 14장은 네 질문의 문구가 1장과 정확히 같아야 함

## 사실 검수가 남긴 통합 과제
- 부록 B: (a) async-profiler wall 모드는 4.6 기준 기다리는 virtual thread를 보여 주지 않는다 (b) `parkBlocker.owner`는 `java.util.concurrent` 락용이고 `synchronized`는 `blockedOn`·`monitorsOwned` (c) `jfr print`에는 녹화 파일이 필요하다(`JFR.dump` 또는 `-XX:StartFlightRecording:filename=`). appendix_b_final.md에 아직 반영되지 않았으면 editor가 13장 final의 표현에 맞춰 고친다
- "다른 스레드의 클래스 초기화를 기다리면 pinning"은 JDK 25까지만 맞다(26에서 대부분 해소). 6장 표현을 정본으로 부록 A·B·13장·용어집을 맞춘다
- `@Transactional suspend fun`: "본문 전에 커밋"은 `kotlinx-coroutines-reactor`가 있을 때. 없으면 첫 suspension에서 커밋. 12장 표현이 정본. 14장·부록 B·용어집·서문이 이 조건 없이 단정하면 맞춘다
- data race 정의는 2장 final 표현을 따른다("더 좁은 race condition"이라고 하지 않는다)
- 부록 A는 JDK 27이 8장에만 쓰인다고 적는다. 13장이 27 출력을 싣지 않는지 확인
