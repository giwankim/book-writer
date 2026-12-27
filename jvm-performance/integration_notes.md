# 통합 메모 (오케스트레이터)

## 묶음 A (1~4장, 부록)
- 1장: 점수표를 "our scoreboard"라 부른다. 표준 설정은 산문으로만, 부록 A가 인자 파일(`java @waybill.opts`)로 싣는다.
- 1장이 Pepperdine(구조화 진단)과 HN kasperni(2026-08) 인용을 이미 쓴다.
- Ron Pressler를 3·11·14장이 매번 "of Oracle's Java team"으로 소개한다. 11·14장에서 줄인다.
- Ben Manes의 soft reference 인용은 12장에만 둔다.
- 4장: P07c eden은 약 137 MB(계획·runs-A의 139는 오류). 나이 1→2에서도 줄고 2부터 평평하다.
- 1.0의 RSS는 세 번에 572~618 MB로 흔들린다. 릴리스 간 작은 RSS 차이에 뜻을 두지 않는다.
- 4장·부록이 16장을 가리킨다: soft reference 캐시, `System.gc()` 경보, 컨테이너 설정.

## 묶음 B (5~8장)
- 넘치면 5장 "Inside One Pause"와 Shenandoah 절, 7장을 먼저 줄인다.
- 6장은 deoptimization을 escape analysis 앞에 둔다.
- 약속: 6→9(safepoint와 프로파일러), 7→9(NMT 비용), 7→13(Metaspace 증가 사례), 5→14(1.0의 humongous 배열, evacuation failure 처방), 5·7→15(기본 수집기 규칙, malloc arena, 예산), 7→16(1,677 버퍼, ExitOnOutOfMemoryError).
- 8장 벤치마크 표는 P20c-…-run2 캡처의 값이다.

## 묶음 C (9~12장)
- 12장이 memory leak, dominator, retained size, OutOfMemoryError 표를 정의한다(7·13·15·16 가리킴).
- 12장은 "these two leaks are gone"만 말한다. 1.3에 증가가 없다고 말하지 않는다(HubLedger).
- 12장이 16장의 SoftDirectLabelCache를 예고한다. 11장이 14장의 manifest·humongous를 가리킨다.

## 묶음 D (13~16장)
- 14장: ZGC의 GC 스레드 CPU는 "several times"(계획의 3~10배는 부정확).
- 16장: "실패마다 full GC 한 번"은 plain edition에만 해당(Spring은 414 대 423).
- 16장의 표는 1.0·1.1·1.2·1.7만. 1.5는 한 문장.

## 사실 확인 뒤 통권에 맞출 것
- **16장 마무리(HubLedger).** 12장의 "하루"는 소포 50,000개·scan 약 250,000개이고, 이 규모에서 ledger는 하루 약 2 MB 자란다(8 B × 250,000). 16장 정정본의 "125 MB a day / under two days"는 부하 시험 속도로 하루를 채운 값이라 12장의 이야기(17일 생존)와 어긋난다. 16장 답장은 12장의 하루를 쓴다: 두 누수는 없어졌고, manifest 뒤의 허브별 ledger는 아직 하루 약 2 MB씩 자라니 다음 릴리스에서 한도를 두고, 그때까지는 재시작 일정을 없애지 않고 늘리기만 한다. "진단은 끝나지 않는다"를 보여 주는 마무리로 쓰되 과장하지 않는다.
- 5장의 `Evacuation Failure`: `Allocation`일 때만 자리 부족, `Pinned`는 다르다. 부록 B 2번도 같게.
- 5장 "We didn't trace why"(old region이 줄어든 까닭): factcheck_log 05장의 유력한 설명을 "likely"로 한 문장 덧붙여도 된다.
- 9장: `asprof -e alloc`은 기본이 표본 수다. 바이트로 보려면 `--total`. 9장 본문과 명령을 부록 B와 맞춘다.
- 9장·부록 B: `default` JFR 설정의 `OldObjectSample`에는 할당 스택이 없다(`profile`에만).
- 12장: MAT `-redact=BASIC`은 문자열만 지운다. 숫자 필드까지는 `FULL`. 한 문장.
- 13장: "Metaspace is unlimited by default"에 class space 1 GB를 예외로(7장과 같게).
- 14장: ZGC의 GC CPU 비율은 14_final의 값이 정본(G1의 3~5배, Serial·Parallel의 8~12배, 거친 값). 정지 목표의 "factor of seven"은 세 번 중 한 번, 나머지는 약 3배.
- 15장: Serial이 아끼는 메모리는 약 25 MB(22 아님).
- 4장: soft reference 캐시가 비워진 것은 시간 규칙(남은 힙이 1 MB 미만이면 허용 시간 0초)이지 OOM 직전 규칙이 아니다. 12·16장·부록 A가 이와 어긋나지 않게.
- 2장: compressed oops 확인은 `-Xlog:gc+init`.
- 부록 A `AOTMode`: "for tests, not production".
- "compact headers만이 데이터를 줄이는 플래그"라고 쓰지 않는다(10장의 string deduplication도 줄인다).
- 9장: ETA 개선 뒤의 CPU 감소가 "프로파일을 확인해 줬다"고 쓰지 않는다.
