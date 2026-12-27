# 수락 검수: Practical JVM Performance

<!-- 검수: 2026-12-27 · 라운드 1 · manuscript-reviewer (fresh context) · 대상 04_manuscript.md 전체 통독 -->

## 기준 판정

| ID | 기준 | 판정 | 근거 |
|----|------|------|------|
| (a) | 챕터 완비·분량 균형 | PASS | 계획 16장 = 원고 16장. 중앙값 대비 77~133%, 계획 대비 최대 +16%(5·7장). 합계 40,838단어 = 계획의 105% |
| (b) | 미해소 마커 0건 | PASS | `manuscript_lint --only markers` 0건 |
| (c) | 사실 미결 해소 | **BLOCK** | 로그의 미해소는 0건이고, 참고문헌의 DOI 표본 14건은 `research/papers.md`와 일치, 링크 표본 8건은 응답 200이다. 다만 증거의 한쪽만 말한 대목이 둘 있다: 14장의 region 크기 플래그와 RSS(조치 1), 15·16장 파드 비교의 latency(조치 2) |
| (d) | 용어·voice·변주 | PASS | 전 장 통독. 번역투·메타 선언 오프닝·강압 어조 없음, 한국어 잔존 0건, 내부 역할명 노출 0건. 굵은 글씨는 정의에만. 인접 장의 오프닝이 모두 다르고 Key Points는 계획대로 8개 장 |
| (e) | 상호 참조·예제 정합 | **BLOCK** | 장 번호 참조와 점수판 1.0·1.1·1.2·1.7 열은 정합(P49 run3와 대조). 장끼리 부딪치는 진술 셋(조치 3·4·5)과 가리키는 장에 없는 플래그 하나(조치 6) |
| (f) | 약속 이행 | PASS | description의 항목과 사용자 요청(기초부터, 메모리 효율 코드, 누수, GC 튜닝, 프로파일링·메모리 분석, 두 판의 예제)을 모두 다룬다. 공백 뺀 249,825자로 1,500자 기준 약 170쪽(요청 약 150쪽) |
| (g) | 부속 자료·구조 | PASS | 콜로폰·서문·부록 A/B·참고문헌이 있고 뒷부속은 `#`. 모든 장에 `##` 절. 에필로그 없음은 계획의 결정(16장이 닫는다). lint의 2·4장 "References…" 경고는 본문 절이라 정당 |
| (h) | 연속성 | N/A | tech-book |

## 평결

BLOCK

구조·문체·개별 사실은 출간할 수준이다. 막는 것은 여섯 군데의 문장이고, 새 실행이나 장 재저술은 필요 없다.

## 조치

모두 `04_manuscript.md`를 직접 고친다. 예문은 뜻의 기준이고 표현은 editor가 정한다.

| # | 기준 | 심각도 | 담당 | 조치 |
|---|------|--------|------|------|
| 1 | (c) | 중간 | editor | **14장 "Humongous Manifests"(2834·2838행), "Writing Down the Decision"(2908행).** 표는 8 MB region이 RSS를 591 → 479 MB로 112 MB 줄였다고 보여 주는데, 본문은 "the code removed 41% … along with about 120 MB of resident memory", "So 1.5 bought us memory and allocation"이라며 메모리를 코드만의 공으로 돌린다. 둘째 실행은 플래그 440, 스트리밍 470 MB로 오히려 플래그가 낮다(`P43-region-8m-run2`, `P43-streaming-run2`). 플래그도 RSS를 거의 같은 만큼 줄였다고 밝히고, 코드만의 이득은 할당 41%라고 고친다. "would have made matters slightly worse"는 정지에 한정한다. 결정 기록의 Rejected 줄에도 RSS 이득을 적는다. 예: "The flag brought resident memory down by about as much as the code did. What only the code removed is the allocation." |
| 2 | (c) | 중간 | editor (수치 확인은 fact-checker) | **16장 "The First and the Last Release"의 파드 문단(3314행), 15장 "Can every release live in 256 MB?" 문단(3041행).** 정지 횟수와 힙만 말해 1.7이 파드에서 더 빨랐다고 읽힌다. 측정은 그렇지 않다: page p99는 1.0이 1.1 / 1.7 ms, 1.7이 0.8 / 1,326 / 3.7 ms다. 1,326 ms는 CPU 스로틀링 19구간이 겹친 실행이고 무엇이 할당량을 썼는지 모른다(`P49-pod-*`, `runs-F.md` P49: "The latency does not show the difference"). 독자에게 권하는 바로 그 설정에서 나온 결과라 숨기면 안 된다. 한두 문장을 더한다: 파드의 latency는 두 릴리스를 가르지 못했고, 1.7의 세 실행 중 하나는 스로틀링으로 p99가 1초를 넘었으며 원인을 찾지 못했다. 차이가 난 것은 횟수·힙·CPU(0.63 / 0.34 대 0.21 / 0.29 / 0.21 코어). 15장은 "it was hard work" 뒤에 요청은 그래도 제때 답했다는 한 구절이면 된다 |
| 3 | (e) | 중간 | editor | **15장 "Settings for a 512 MB Pod"(3037행): "RSS stayed around 600. The bill gets smaller only when you make the heap smaller."** 14장 표(591 → 466 MB)와 16장 점수판(1.2 607 → 1.7 490 MB)은 같은 `-Xms512m`에서 코드 변경만으로 RSS가 100 MB 넘게 준 것을 보여 준다. "only"를 빼고, 1.0~1.3에서는 그대로였고 1.5에서 G1이 건드리는 힙이 줄어 내려갔지만, 확실하게 줄이려면 힙을 줄여야 한다고 고친다. 10장(1955·1975행) "With a fixed heap size, saved heap doesn't show up in the size of the process"와 "because `-Xms512m` holds on to the heap whether we fill it or not"도 이미 건드린 페이지에 한정해 맞춘다(7장: 건드리지 않은 committed 페이지는 resident가 아니다) |
| 4 | (e) | 중간 | editor | **ZGC의 CPU: 5장 본문·Key Points(903·954행)의 "a little more CPU" 대 14장(2880행)의 "three to five times what G1 does".** 둘 다 측정과 맞지만 독자에게는 모순이다. 5장은 바쁜 프로그램에서 작업 스레드 밖 CPU 전체(JIT 포함, 4.05 → 5.30 s), 14장은 거의 노는 서비스에서 GC 스레드만 잰 것이다. 14장 "averaged over the two runs…" 뒤에 두 값을 잇는 문장을 넣고(잰 대상과 부하가 다르다. 비율은 크지만 양은 코어의 2% 미만), 5장 Key Points는 "a little more CPU in our run"처럼 한정하고 14장을 가리킨다 |
| 5 | (e) | 중간 | editor | **16장 티켓 답장(3330행)의 "After a garbage collection it uses 52 of its 256 MB"와 파드 문단(3314행)의 "Four fifths of its heap are free".** 라벨 요청이 없는 실행(`P49-pod-1.7`)의 값이다. 배포된 1.7은 라벨을 내주고, 같은 장의 표는 그 부하에서 90 MB라고 한다. 책의 마지막 약속이므로 답장을 "about 90 of its 256 MB with labels in use"(또는 "between 52 and 90, depending on labels")로 고치고, 파드 문단에는 라벨 없는 부하임을 밝힌다. "there's room for more parcels"는 그대로 성립한다 |
| 6 | (e) | 낮음 | editor | **부록 A "Heap and Collector" 표(3354행)의 `AlwaysPreTouch` → "7, 15".** 7장에는 이 플래그가 나오지 않는다. 표 머리글은 가리키는 장이 플래그의 쓸모와 값을 설명한다고 약속하므로 "15"로 고친다. (15장 설정표의 "7"은 resident의 뜻을 가리키므로 두어도 된다) |

## 비차단 권고

- (c) 5장 "When the Program Outruns the Collector" — "40 to 60 times rarer over two runs"는 실제로 41배와 63배다. "roughly 40 to 60 times"나 "40 to more than 60 times"로.
- (e) 15장 "Check Yours" 2단계 — `VmRSS`가 NMT committed보다 크지 않아도 arena가 클 수 있다. 힙을 미리 건드리지 않은 프로세스에서는 건드리지 않은 committed 페이지가 차이를 가린다(7장 "Explaining Your Own Gap" 4번이 이미 말한다). `AlwaysPreTouch`를 켜고 비교하거나 `smaps`를 보라는 구절을 더하면 거짓 음성을 막는다.
- (d) 정의 전 사용 — 5장 `jdk.ZAllocationStall`과 6장 `jfr view`에서 Flight Recorder가 9장의 소개보다 먼저 나온다. 5장 첫 언급에 "the JDK's built-in recorder, Chapter 9" 정도의 풀이를. 7장의 Micrometer, 15장의 cgroup도 첫 언급에 짧은 풀이가 있으면 Spring이나 컨테이너에 익숙하지 않은 독자가 걸리지 않는다.
- (f) 서문 — 파일 이름이 붙은 코드를 끝까지 싣는데 예제를 어디서 구하는지, 또는 배포하지 않는지를 말하지 않는다. 배포 여부는 사용자가 정할 일이다. 정해지면 서문에 한 문장.
- (e) 부록 A — `UseCompactObjectHeaders`는 10장, `-Xlog`는 2장(`gc+init`)과 10장(`stringdedup`)에서도 다룬다. 장 번호를 더하면 좋다.
- (f) 분량 — 약 170쪽으로 요청(약 150쪽)보다 길다. 넘친 몫은 표·로그·부록이고 산문은 계획의 105%라 줄일 이유로 보지 않는다. 빌드 뒤 실제 쪽 수를 사용자에게 알린다.

## 아슬하게 통과한 기준

- (a) 5장(3,141단어)과 7장(2,662단어)이 계획의 +16%로 ±15% 목표를 조금 넘었다. 판정선 ±20% 안이다. 5장은 책에서 정보가 가장 빽빽한 장이라 독자가 지칠 가능성도 가장 크다.
- (d) 문두 "So" 31회, "look at" 27회, "tell(s) you" 24회(코드 제외, 직접 셈). 장당 두 번 안팎이라 통과.
- (f) 예제의 입수 경로를 밝히지 않은 점(위 권고).

---

# 라운드 2

<!-- 검수: 2026-12-27 · 라운드 2 · manuscript-reviewer (fresh context) · 범위: (c)(e)와 라운드 1 뒤에 고친 곳 -->

## 라운드 1 조치의 해소

줄 번호는 지금 원고 기준이다. 값은 `example/captures/`와 `example/out/*/gc.log`에서 직접 읽었다.

| # | 해소 | 확인 |
|---|------|------|
| 1 | 예 | 14장 2836~2840행. RSS 591·583 / 479·440 / 466·470 MB → 차이 112·143, 125·113 MB. 수집 전 최대 510 / 332 / 338·339 MB. 할당 75 → 44 = 41%. 결정 기록(2910행)에도 RSS 이득이 적혔고, region 크기 권고가 15장의 `AlwaysPreTouch`와 맞는다 |
| 2 | 예 | 16장 3317~3321행. page p99 1.1·1.7 대 0.8·1,326·3.7 ms, 전체 p99.9 5.1·7.3 대 8.0·1,519·27 ms, 스로틀링 19 / 나머지 넷 0구간, 최장 정지 11.0 ms, CPU 값 모두 `P49-pod-*`와 일치. 15장 3044행의 6 ms는 `P46b-two-arenas` 6.05 ms |
| 3 | 예 | 15장 3040행, 10장 1955·1975행. "only"가 빠졌고 1.5의 약 480 MB(486·475·484)와 맞는다 |
| 4 | 예 | 5장 954행, 14장 2882행. 잰 대상과 부하가 다르다는 설명이 양쪽에서 맞물린다 |
| 5 | 예 | 16장 3337행 "about 90 of its 256 MB … labels included"(`P48c` 90·93 MB), 3317행은 라벨 없는 부하임을 밝힘 |
| 6 | 예 | 부록 A 3361행 → 15 |

권고였던 5장의 "63 / 41 times", 첫 언급의 풀이(Flight Recorder·Micrometer·cgroup, 셋 다 실제 첫 등장 자리), 15장 2단계, 부록 A의 장 번호도 반영됐다. 서문의 "The example code isn't distributed…"와 부딪치는 문장(저장소·내려받기·실행 지시)은 본문과 매니페스트에 없다.

## 기준 재판정

| ID | 기준 | 판정 | 근거 |
|----|------|------|------|
| (c) | 사실 미결 해소 | PASS | 조치 1·2 해소, 로그 미해소 0건, 새 문장의 수치가 캡처와 일치 |
| (e) | 상호 참조·예제 정합 | PASS | 조치 3~6 해소. 고치면서 11장과 한 군데 어긋났으나(권고 1) 거짓 진술은 아니라 막지 않는다 |
| (a)(b) | 분량·마커 (고친 뒤 다시 잼) | PASS | 마커 0건. 합계 41,346단어(계획의 106%), 최대 5장 +17%로 ±20% 안 |

나머지 기준은 라운드 1의 PASS를 유지한다.

16장의 끝은 잘 읽힌다. 점수판, 파드의 일량, 나아지지 않은 latency, 원인을 못 찾은 스로틀링, 점수판이 못 보는 것, 답장의 순서가 자연스럽고, 불리한 결과를 그대로 적은 것이 책의 태도와 맞는다. 답장은 앞의 파드 문단과 모순되지 않는다.

## 평결

ACCEPT

## 비차단 권고

모두 editor가 한 문장씩 고치면 되고 재검수는 필요 없다. 1번은 빌드 전에 반영하기를 권한다.

1. **(e) 11장 "Release 1.2 on the Scoreboard"(2158행)** — "RSS went the wrong way, by 37 MB, and in all five pairs. We don't know why." 이제 14·15장이 같은 현상을 설명한다(힙이 찬 높이만큼 페이지가 resident가 된다). 로그도 그 설명과 맞는다: 다섯 쌍 모두 1.1은 최대 447~448 MB, 1.2는 509~510 MB까지 찼고 RSS는 27~45 MB 늘었다. 예: "RSS went the wrong way, by 37 MB, and in all five pairs. The likely reason is that release 1.2 let the heap fill to 510 MB at one point, where 1.1 never went beyond 448, and G1 keeps the pages it has touched."
2. **(c) 15장 "CPU Limits"(3050행)** — "One of our runs in the 512 MB pod was throttled even with two CPUs". 측정 전 구간까지 치면 `P49-pod` 다섯 실행이 모두 걸렸다(`before that: 9~69 periods`). "throttled during the measurement"로 한정한다. 독자가 `nr_throttled`를 한 번만 읽으면 언제나 0보다 크다는 점도 이것으로 드러난다.
3. **(c) 15장 "Check Yours" 2단계(3007행)** — `AlwaysPreTouch`를 켜고 비교하라는데, 같은 장에서 이 플래그가 빠듯한 파드를 죽였다. "in a test pod with memory to spare" 정도를 더한다.
4. **(d) 16장(3321·3323행)** — "The 1.3 seconds"는 앞 문단의 "1,326"을 가리키는데 그 사이에 다른 수치가 여럿 있다. "The run with the p99 of 1.3 seconds used the settings we recommend."처럼 주어를 밝힌다. "can't be seen in this table"의 표는 이제 다섯 문단 위라 "in the scoreboard"가 분명하다.
5. `length_report.md`가 마지막 수정 전 값(41,256단어)이다. 위를 고친 뒤 한 번 다시 만든다.
