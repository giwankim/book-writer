# JVM Performance Optimization 저술 계획

## 제목 후보
1. **Practical JVM Performance: Memory, Garbage Collection, and Profiling for Java and Kotlin Developers** — 톤: 평이하고 정직하다. 포지셔닝: 세 주제와 두 언어가 부제에 그대로 보이는 실무서. 자매서 *Modern JVM Concurrency: A Practical Guide for Backend Developers*와 나란히 놓인다.
2. **JVM Performance from the Ground Up: Objects, Allocation, Garbage Collection, and Profiling** — 톤: 원리부터 쌓는 책. 포지셔닝: "직관을 바닥부터"라는 요청을 제목에 세운다. Kotlin이 드러나지 않는다.
3. **Memory and Performance on the JVM: Writing, Measuring, and Tuning Java and Kotlin Services** — 톤: 메모리 중심. 포지셔닝: 읽는 순서(쓰기·재기·튜닝)를 말해 주지만 앞부분의 원리가 빠진다.

**추천:** 후보 1 (사용자가 요청한 세 갈래와 Java·Kotlin이 검색어 그대로 들어가고, 과장이 없다)
**확정 제목:** Practical JVM Performance — Memory, Garbage Collection, and Profiling for Java and Kotlin Developers

## 책 특성
- 장르: tech-book
- 언어: en
- 분량: 본문 산문 39,000 words(16장 합계, 코드·표·출력·인용 제외) + 부록 약 1,200 words. 1,500자/쪽 기준 약 150쪽, 상한 155쪽. 어림: 지난 책은 산문 33.7k에 137쪽이었다. 저술가가 7% 짧게 쓰면 36.3k로 약 147쪽, 목표대로면 약 155쪽. 넘칠 것 같으면 Spring 절이 아니라 표와 출력 발췌를 먼저 줄인다
- 난이도: 중급~고급 (Java나 Kotlin 서비스를 몇 년 운영했다. GC 로그와 힙 덤프를 열어 본 적은 있지만 읽는 법에 자신이 없다)
- 기준 버전: JDK 25 LTS(실행은 25.0.5.1), 차이 상자는 JDK 27(27.0.1.1). Kotlin 2.5.0, async-profiler 4.6, JOL 0.17, JMH 1.37, Eclipse MAT 1.17, Spring Boot 4.2.1(Spring Framework 7.1.1, Tomcat 11.0.30, Micrometer 1.18.1, Caffeine 3.3.1). 기준일 2026-12-26, 측정 2026-12-27
- 독자 여정: "느려지면 `-Xmx`를 올리고, 검색에서 찾은 GC 플래그를 붙이고, 힙 덤프를 열었다가 닫는다" → "바이트가 어디서 생겨 어디에 머무는지 그릴 수 있고, 증상에 맞는 증거를 고르고, 예측을 세운 뒤 하나만 바꾸고, 같은 방법으로 다시 잰다"

## 내러티브 아크

책은 바이트 하나를 따라간다. 객체가 되어(2장), 할당되고(3장), 수집되거나 살아남고(4~5장), JIT가 아예 없애기도 하고(6장), 힙 밖에도 쌓인다(7장). 여기까지가 **1부 How the JVM Uses Memory**다. 1장은 이 길에 들어가기 전에 Waybill이라는 택배 추적 서비스의 현재 상태를 한 번 재서, 책 끝에서 다시 볼 점수판을 만든다. 각 장은 원리를 말하고 곧바로 그것이 보이는 증거(JOL 출력, GC 로그, NMT 표)를 읽힌다. 그래서 1부가 끝나면 독자는 개념과 함께 로그 읽는 눈도 갖는다.

**2부 Measuring It**(8~9장)은 증거를 믿을 수 있는지 묻는다. 부하기가 정지를 감추고, 벤치마크가 없는 일을 재고, 프로파일러가 큰 할당 쪽으로 기운다. 고치기 전에 재는 법을 먼저 배운다.

**3부 Making It Better**(10~16장)는 Waybill을 한 릴리스씩 고친다. 순서가 곧 주장이다. 코드가 들고 있는 양을 줄이고(10장), 만들었다 버리는 양을 줄이고(11장), 놓지 못하는 것을 찾고(12~13장), **그런 다음에야** 수집기와 플래그를 만지고(14장), 컨테이너 예산에 넣는다(15장). 16장은 새 릴리스가 낸 장애를 처음부터 끝까지 진단한다. 겉모습은 GC 문제인데 원인은 힙 밖에 있어 앞의 거의 모든 장을 다시 쓰게 된다. 재 보니 순서의 주장은 더 분명해졌다. 코드가 할당률과 GC 뒤의 힙을 3분의 1 안팎으로 줄인 뒤에는 수집기를 바꿔도 사용자가 느낄 차이가 없었다(14장). 반대로 이 서비스는 이 부하에서 느린 적이 없었으니, 책은 "빨라졌다"가 아니라 "덜 일하고, 오래 두면 자라던 것을 고쳤고, 같은 상자에 여유가 생겼다"로 닫는다.

본류는 끝까지 프레임워크 없는 Waybill이다. 그 옆에 같은 도메인 코드를 쓰는 **the Spring Boot edition**이 있고, 프레임워크가 증거나 결정을 바꾸는 곳에서만 나온다(6·7·9·11·12·13·15·16장). 독자는 작은 쪽에서 원리를 배우고, 큰 쪽에서 "내 서비스의 화면에서는 어떻게 찾지?"에 답을 얻는다.

각성은 2장("내 데이터는 7%뿐이다")과 8장("내 p99는 재지 않은 것을 뺀 값이다"), 배움은 3~7장, 적용은 10~15장, 종합은 16장이다. 부 구분은 서문에서 한 문단으로 소개하고 원고에 부 표지는 두지 않는다.

## 설계 근거
- **채택한 구조:** 원리 → 측정 → 개선의 세 부, 한 서비스를 1.0에서 1.7까지 고치는 누적 예제. (1) 사용자가 "ground up의 직관"을 요구했고, 누수·튜닝 장이 모두 객체 크기·할당·live set·힙 밖 메모리를 전제로 한다. (2) 튜닝을 14장에 두면 "플래그 전에 힙을 본다"(Allegro 사례, [C 휴리스틱 1])가 말이 아니라 책의 순서가 된다. (3) 릴리스마다 같은 측정을 반복하므로 개선이 주장이 아니라 표로 쌓인다.
- **JIT(6장)를 GC 뒤에 둔 이유:** 성능 엔지니어링 책은 흔히 JIT를 앞에 둔다. 이 책의 관심은 할당이고, escape analysis의 이득은 할당과 수집의 비용을 안 뒤에야 뜻이 있다.
- **진단 장마다 "증거 읽기"를 넣은 이유:** 레퍼런스의 현장 사례 대부분은 도구가 없어서가 아니라 화면을 잘못 읽어서 길어졌다([C 패턴 7, 12]).
- **기각한 대안 1:** Kodewerk 워크숍 네 개를 네 부로 옮기는 구조(메모리 효율 → 누수 → GC 튜닝 → 성능 튜닝) — 기각 사유: 각 워크숍은 따로 듣는 강의라 할당과 GC 개요가 세 번 나온다. 150쪽에서 중복을 감당할 수 없고, 측정이 맨 뒤라 앞의 모든 수치를 검증 없이 읽게 된다. 주제 목록은 빠짐없는지 확인하는 데만 썼다(아래 대조표).
- **기각한 대안 2:** 증상별 구성(느린 p99, OOMKilled, 늘어나는 힙, 높은 CPU) — 기각 사유: 찾아보기에는 좋지만 증상마다 같은 원리를 조금씩 설명하게 되고, "ground up"이 사라진다. 증상으로 찾는 길은 부록 B의 "symptom → first evidence" 표가 맡는다.
- **기각한 대안 3:** 원리 장과 적용 장을 하나씩 짝짓기(객체 → 메모리 효율 코드, 할당 → churn, GC → 튜닝) — 기각 사유: 효율적인 코드 장이 escape analysis와 측정법 없이 나와 "이 추상화는 비싸다"를 믿으라고 말하게 된다. 다만 원리 장이 지루해지는 약점은 실제이므로, 1~7장도 Waybill의 코드와 로그로 설명하고 장마다 실무 판단 하나를 남긴다.
- **예제가 둘인 이유(사용자 결정, 2026-12-27):** 처음 계획은 Spring Boot를 기각했다. 프레임워크의 클래스·스레드·할당이 히스토그램과 NMT를 덮어 원리가 안 보인다는 이유였고, 그 이유는 **순서**에 대해서는 여전히 옳다. 그래서 평범한 Waybill로 먼저 가르친다. 200,000개 소포가 히스토그램의 맨 위에 오고, 요청당 바이트가 우리 코드의 바이트다. 그러나 독자가 월요일에 여는 화면은 Spring의 화면이다. 클래스 만 개 이상, `$$SpringCGLIB$$` 이름, 아무도 직접 만들지 않은 컬렉션이 맨 위에 오는 dominator 트리, `@Cacheable`과 Micrometer가 만드는 누수가 거기 있다. 덮여 있는 화면에서 찾는 법도 가르쳐야 할 기술이므로, 원리를 배운 바로 다음 자리에 Spring판을 나란히 둔다.
- **기각한 대안 4:** 모든 실행을 두 판으로 나란히 — 기각 사유: P01~P49가 두 배가 되고, 대부분의 장(객체 크기, GC 주기, escape analysis, 측정법)에서는 프레임워크가 답을 바꾸지 않아 같은 이야기를 두 번 읽는다. S 실행은 9개로 묶고, 답이 바뀌지 않는 장에는 넣지 않는다.
- **기각한 대안 5:** Spring을 별도 장 하나로 모으기 — 기각 사유: 증거를 배운 자리와 쓰는 자리가 멀어지고, 그 장은 앞 장들의 요약이 된다.

## 용어 표기

**문체:** American English, plain active voice, "you"/"we", contractions OK. 처음부터 영어로 쓴 글이어야 하고 번역투가 없어야 한다. 기술 서술은 현재형. "In this chapter, we will…"로 열지 않는다. "Let's"와 수사적 질문은 전환점에서만.

- `heap`, `live set`(도달 가능한 객체의 바이트. "working set"으로 바꿔 부르지 않는다), `heap after GC`(로그의 화살표 오른쪽 값. young 수집 뒤에는 live set보다 클 수 있다. 점수판의 행 이름), `heap headroom`
- `allocation rate`(MB/s), `bytes per request`, `B/op`(JMH). `churn`은 "allocating objects that die soon"으로 3장에서 한 번 정의하고 쓴다
- `young generation` / `old generation`, `eden`, `survivor`, `promotion`(“tenuring”은 JVM 출력에 나올 때만)
- `pause`(애플리케이션 전체가 멈춘 시간), `stop-the-world`는 첫 언급에만 풀어 쓴다. `young collection`, `mixed collection`, `full GC`, `concurrent marking`
- `region`(G1), `page`(ZGC), `humongous object`
- `GC root`, `reachable`, `shallow size`, `retained size`, `dominator`
- `compact object headers`(산문 소문자, JEP 제목만 대문자), `compressed oops`, `TLAB`(첫 언급에 thread-local allocation buffer)
- `scalar replacement`: "stack allocation"이라고 부르지 않는다
- `resident set size (RSS)`, `reserved` / `committed` / `resident`는 7장의 정의대로 구분한다
- `malloc arena`(glibc 할당기의 것. 첫 언급은 "glibc malloc arena"). `java.lang.foreign.Arena`, NMT의 `Arena Chunk`와 구별한다
- `Metaspace` 대문자, `class loader` 두 단어(도구 출력 제외), `direct buffer`, `native memory`
- `memory leak`: "memory that is reachable but no longer needed, and grows"(12장). 힙 밖의 "no one will free it"은 13장에서 따로 정의한다
- `latency`(사용자가 기다린 시간, 의도한 시작 시각부터), `throughput`, `p99`. `response time`은 쓰지 않는다
- `virtual thread` / `platform thread`(자매서와 같은 표기)
- **두 판의 이름:** 본류는 그냥 `Waybill`. Spring판은 언제나 `the Spring Boot edition`(다시 부를 때 `the Spring edition`). 둘을 비교하는 문단에서만 본류를 `the plain edition`이라고 부른다. 판을 말하지 않으면 본류다. Spring 절은 첫 문장에서 판을 밝힌다
- `Actuator`, `Micrometer`, `Tomcat` 대문자. `meter`(Micrometer의 단위), `tag`. 요청 스레드는 `request thread`
- `courier`(택배사. "carrier"는 virtual thread 용어와 겹치므로 쓰지 않는다), `hub`, `scan`, `parcel`, `manifest`
- 버전: `JDK 25`(Java 25 아님), `JDK 25.0.4`처럼 업데이트가 뜻을 바꿀 때는 끝까지 적는다. `Kotlin 2.5.0`
- 단위: `KB`·`MB`·`GB`는 1024 기준(JVM 플래그와 로그의 방식, 1 MB = 1,048,576 bytes)이라고 2장에서 한 번 밝힌다. `ms`, `B`는 띄어 쓴다(`24 B`, `200 ms`)
- JDK 27 차이 상자는 인용 블록 한 개, 2~4문장, 첫 머리 `> **On JDK 27:** …`. 장당 2개 이하
- 핵심 요약을 두는 장(2·4·5·7·9·12·14·15)은 헤딩을 정확히 `### Key Points`로 하고 3~5개 불릿. 다른 장에는 두지 않는다
- 그림 캡션 `Figure N. …`, 장마다 1부터. 다른 장은 `in Chapter 3`
- 그림은 `flowchart TB`, 한 줄에 노드 3개 이하, 라벨은 짧게. 숫자 비교는 그림 대신 표로. 예외는 9장의 flame graph 그림 파일 하나

## 공유 정전

**모든 실행이 끝났고 아래 숫자는 측정값이다** (2026-12-27, 책의 예상이 아니다). 계획과 캡처가 다르면 캡처가 이긴다. 더 자세한 값, 출력할 줄, 틀리기 쉬운 점은 `research/runs-A.md`~`runs-F.md`, `runs-S.md`에 있고, 저술가는 맡은 장의 실행 항목을 먼저 읽는다. 단 `runs-*.md`와 이 계획이 다르면 **이 계획이 이긴다**(단위 환산, 점수판, 정본 실행을 여기서 하나로 정했다).

### 러닝 예제: Waybill

- **서비스:** Waybill, 가상의 택배 추적 백엔드. "a parcel-tracking service". 허브의 스캐너가 보낸 scan을 받아 메모리 색인에 쌓고, 추적 페이지에 답하고, 허브마다 하루치 manifest를 내보낸다.
- **데이터:** 배송 중인 소포 **200,000개**, 소포당 scan 평균 **5개**(3~7개, 총 1,000,000). 추적 번호는 `WB` + 숫자 12자리(`WB000000123456`), 무게는 g 단위 정수, 허브 코드는 120개(`BER-02` 형태), scan 종류는 5개.
- **데이터의 순수 크기:** 소포당 id 8 B + 무게 4 B + scan 5 × 8 B(시각·허브·종류를 `long` 하나에) = **52 B**, 전체 약 10 MB. 2장과 10장의 "몇 %가 네 데이터인가"의 분자다. 이 정의를 두 장이 똑같이 쓴다.
- **ETA:** 구간(hub → hub)마다 최근 소요 시간 1,000개(분)를 두고 p50과 p90을 답한다. 구간은 960개.
- **HTTP:** `GET /parcels/{trackingId}`(추적 페이지, JSON. 택배사 링크는 `Link` 헤더), `POST /scans`, `GET /manifests/{hub}`(CSV, 약 20,000행), 1.6부터 `GET /labels/{trackingId}`(40,000 bytes), `POST /couriers`(어댑터 교체). 부하는 **초당 1,000 요청** = 추적 페이지 800, scan 190, manifest 10.
- **서버:** JDK의 `com.sun.net.httpserver.HttpServer`, 플랫폼 스레드 32개 고정 풀. 프레임워크·DB·외부 호출 없음(택배사 API는 가짜). 5초마다 허브 하나의 manifest를 압축해 두는 보관 작업(`ArchiveJob`)이 돈다. Spring판에는 없다.
- **`HubLedger`:** manifest의 원본. 받은 scan을 허브별로 8 B씩 적는다. **어느 릴리스도 비우지 않는다.** 그래서 1.3 뒤에도 서비스 전체에 "no growth"라고 쓰지 않는다. "these two leaks are gone"이라고 쓴다.

### 릴리스: 서비스가 나아지는 길

`-Dwaybill.release=1.0` 하나로 고른다. 앞 릴리스의 변경은 뒤 릴리스에 모두 들어 있다.

| 릴리스 | 바뀌는 것 | 다루는 장 | 잰 결과 (한 줄) |
|---|---|---|---|
| 1.0 | 물려받은 상태. `NaiveIndex`, `ListEtaEstimator`, `ConcatPageRenderer`, `BufferedManifestExporter`, 배달된 소포를 지우지 않음, 소포별 카운터, 정리하지 않는 택배사 어댑터와 `Deflater` | 1, 3~5, 7, 9 | 점수판의 출발점 |
| 1.1 | `CompactIndex` | 10 | 색인 143.9 → 24.9 MB. 할당률은 거의 그대로인데 정지 26 → 9번 |
| 1.2 | `LeanEtaEstimator`, `LeanPageRenderer` | 11 | 할당률 122 → 75 MB/s. 페이지는 빨라지고 전체 p99.9는 그대로 |
| 1.3 | 배달된 소포는 최근 10,000개만(`DeliveredWindow`), 카운터는 허브별로 | 12 | 열흘 재생에서 하루 14 MB씩 늘던 선이 5.9 MB에서 평평. 40초 점수판에는 안 보인다 |
| 1.4 | 어댑터가 `ThreadLocal`을 지우고(`TidyRoadrunnerAdapter`) 로더를 닫는다(`ClosingCourierLoader`). `Deflater`를 닫는다(`ClosingManifestArchiver`) | 13 | 별도 프로그램에서 확인. 점수판에 열을 두지 않는다 |
| 1.5 | `StreamingManifestExporter` | 14, 15 | 할당률 75 → 44 MB/s, RSS 약 120 MB 감소. 정지는 짧아지지 않았다 |
| 1.6 | 새 기능: 배송 라벨 이미지. `SoftDirectLabelCache`(결함) | 16 | 라벨 1,677개 뒤 요청 하나마다 full GC 하나와 오류 하나 |
| 1.7 | `WeighedLabelCache`(힙 버퍼, 16 MB까지) | 16 | 오류 0, `Pause Full` 0 |

1.0에는 결함이 많지만 1장에서 목록을 공개하지 않는다. 1장은 점수판만 보여 주고, 각 결함은 담당 장이 증거로 찾아낸다. 앞 장이 뒤 장의 결함을 우연히 보여 주는 로그를 실을 때는 "we'll come back to this in Chapter 12"로만 넘긴다.

### 점수판 (정본. 모든 장이 이 숫자만 쓴다)

`./run-service.sh -r <release> -q 1000 -w 10 -d 30`, S 설정, macOS. 세 바퀴를 다른 순서로 돌렸고 **책은 셋째 바퀴만 싣는다**: `captures/P49-scoreboard-{1.0,1.1,1.2,1.3,1.5,1.7}-run3.txt`. 1장은 1.0 열을, 16장은 표 전체를, 10장은 1.0·1.1 열을, 11장은 1.1·1.2 열을 쓴다. 따로 찍은 `P01-scoreboard-1.0.txt`(빌드가 도는 중이라 p99.9 28 ms)와 `P35-*`의 숫자는 본문에 싣지 않는다. `runs-F.md`의 점수판은 세 바퀴의 중앙값이라 끝자리가 다르다. 쓰지 않는다.

| | 1.0 | 1.1 | 1.2 | 1.3 | 1.5 | 1.7 |
|---|---|---|---|---|---|---|
| all p50, ms | 0.33 | 0.35 | 0.27 | 0.27 | 0.28 | 0.28 |
| all p99, ms | 2.97 | 3.05 | 2.72 | 2.78 | 2.72 | 2.91 |
| all p99.9, ms | 5.33 | 5.26 | 5.47 | 5.58 | 5.56 | 5.39 |
| **page p50, ms** | **0.35** | 0.37 | 0.28 | 0.28 | 0.29 | **0.30** |
| **page p99, ms** | **0.71** | 0.76 | 0.48 | 0.66 | 0.54 | **0.55** |
| page p99.9, ms | 2.90 | 2.85 | 1.02 | 1.63 | 2.21 | 1.80 |
| **allocation rate, MB/s** | **126** | 122 | 75 | 75 | 44 | **44** |
| **heap after GC, MB** | **200** | 57 | 60 | 55 | 52 | **53** |
| **pauses in 30 s** | **26** | 9 | 5 | 5 | 5 | **5** |
| **pause time, ms in total** | **68.4** | 39.8 | 12.9 | 10.1 | 18.0 | **20.5** |
| longest pause, ms | 3.7 | 6.0 | 3.2 | 2.4 | 4.9 | 5.8 |
| **CPU, cores** (s in 30 s) | **0.25** (7.5) | 0.25 (7.4) | 0.17 (5.1) | 0.18 (5.3) | 0.18 (5.5) | **0.19** (5.7) |
| CPU in pauses, s | 0.41 | 0.23 | 0.07 | 0.04 | 0.13 | 0.15 |
| **RSS, MB** | **615** | 570 | 607 | 606 | 484 | **490** |

1.0의 `manifest` 행: p50 4.61, p99 8.20 ms. 1.0의 NMT committed 617 MB.

- **인쇄:** 1장은 굵은 행(1.0 열)과 all p99를, 16장은 굵은 행 전부와 all p99.9를 싣는다.
- **두 latency 행을 함께 싣는 이유(1장이 한 번 설명):** manifest는 요청의 정확히 1%이고 4~5 ms가 걸린다. 그래서 전체 p99는 추적 페이지와 manifest 사이의 벼랑에 걸려 있어, 어느 쪽으로 조금만 밀려도 값이 뛴다. 릴리스의 효과는 page 행으로 말한다.
- **세 바퀴에서 흔들리지 않은 것:** 할당률·heap after GC·정지 횟수는 1~3 안에서 같다. 정지 합(1.0 61~72, 1.7 17~21 ms), CPU(1.0 6.8~7.5, 1.7 4.9~5.7 s), page p50은 방향이 언제나 같다. page p99.9는 1.1 → 1.2에서만 다섯 쌍 모두(2.1~2.9 → 1.0~1.1 ms) 줄었고, 1.2 이후 릴리스끼리의 순서는 잡음이다(0.5~2.7 ms).
- **요약 문장에 쓰는 비율(1.0 → 1.7):** 할당률 65% 감소, heap after GC 약 4분의 3 감소, 정지 합 약 70% 감소, CPU는 "a quarter to a third". 전체 p99.9는 움직이지 않았다. 이 서비스는 초당 1,000 요청에서 느린 적이 없다.
- 캡처의 1.0 정지 26번은 전부 `Pause Young (Concurrent Start) (G1 Humongous Allocation)`이다. 1·3장은 원인 문자열을 싣지 않고 5장이 읽는 법을, 14장이 원인을 맡는다.
- **heap after GC는 live set이 아니다.** young 수집 뒤의 값이라 old에 남은 쓰레기와 색인 아닌 것이 섞인다. 색인은 119 MB 줄었는데 이 행은 143 MB 줄었다. 나머지를 나눠 보지 않았으므로 설명하지 않는다.
- 다른 실행의 1.0 숫자(리눅스 컨테이너의 P18·S01: 정지 15번, heap after GC 173 MB)는 상자가 다르다. 그 장들은 latency·정지 행을 싣지 않는다.

### 표준 설정 (조언과 설정이 어긋나지 않게)

**S 설정** — 1~14장에서 서비스를 띄우는 모든 실행의 바탕. 장이 다르게 하면 무엇을 왜 바꿨는지 한 문장으로 밝힌다.

```
-Xms512m -Xmx512m -XX:+UseG1GC
'-Xlog:gc*,safepoint:file=gc.log:time,uptime,level,tags:filecount=5,filesize=20m'
-XX:NativeMemoryTracking=summary
-XX:+UnlockDiagnosticVMOptions -XX:+DebugNonSafepoints
-XX:+HeapDumpOnOutOfMemoryError -XX:HeapDumpPath=dumps -XX:+ExitOnOutOfMemoryError
```

**C 설정** — 15장이 만들고 16장이 그대로 쓴다. 컨테이너 `--memory=512m --cpus=2`.

```
MALLOC_ARENA_MAX=2                  (환경 변수. Dockerfile의 ENV나 파드 스펙에. JVM 플래그가 아니다)
-Xms256m -Xmx256m -XX:+UseG1GC -XX:+AlwaysPreTouch
-XX:MaxDirectMemorySize=64m -XX:MaxMetaspaceSize=96m -XX:ReservedCodeCacheSize=64m
+ S 설정의 로그·NMT·DebugNonSafepoints·덤프 옵션
```

**CS 설정** — Spring판의 컨테이너 설정. **C에서 `--memory=640m` 하나만 다르다.** Metaspace·code cache 한도는 C와 같다(Spring판도 Metaspace 49 of 96 MB, code cache 13~21 of 64 MB만 쓴다).

**`MALLOC_ARENA_MAX=2`의 근거** (15장이 말하고, 다른 장은 결과만)
- 1.5를 C의 JVM 플래그만으로 512 MB 상자에 넣으면 NMT committed 339 MB인데 RSS 459, `memory.current` 449 MB다. 차이의 대부분인 **111 MB가 glibc의 malloc arena 55개**다. 남은 63 MB는 direct buffer 한도 64 MB를 담지 못한다.
- 변수를 넣으면 arena 2개 5 MB, RSS **347 MB**, `memory.current` 피크 **337 MB**. **NMT 합은 0.1 MB까지 같다.** NMT는 이 문제를 보여 줄 수 없다. 337 + 64 = 401 MB라는 계산은 16장 사건의 피크 406 / 418 MB(JFR 켬)와 맞는다.
- **정직하게 밝힐 것:** arena가 이렇게 큰 것은 이 Docker VM의 transparent huge pages가 `[always]`이기 때문이다. 스레드가 많고 huge page가 늘 켜진 곱이다. 이 프로세스만 huge page를 끄면 arena 80개가 162 MB에서 15 MB로 줄었다(Spring판, 캡처 없는 확인). `madvise`인 호스트에서는 이 차이의 대부분이 없을 수 있고, musl 이미지에는 이 변수가 뜻이 없다. 그래서 책의 말은 "set it because we said so"가 아니라 **"check yours"**: `/sys/kernel/mm/transparent_hugepage/enabled`를 보고, RSS와 NMT의 차이를 재고, 변수를 넣고 다시 잰다.
- 이 변수의 값(할당기 경합)은 재지 않았다. Presto의 보고(CPU 약 0.7%)만 귀속한다.
- **순서:** 네이티브 누수를 먼저 배제하고(13장) 그다음에 arena를 묶는다. 거꾸로 하면 누수를 가린다.

Spring판도 1~14장의 실행은 S 설정을 쓴다. 저술가는 C와 CS를 섞어 부르지 않는다. P47과 `P46b-pod-budget`, S08 a·b는 변수 **없이** 돌았다. 그 실행의 메모리 숫자를 C 설정의 숫자라고 쓰지 않는다.

| 조언 | 처음 말하는 장 | 책의 입장 | 설정과 맞는 곳 |
|---|---|---|---|
| `-Xms = -Xmx` | 4 (이유), 15 (판단) | 메모리를 혼자 쓰는 서비스는 같게 둔다. 크기를 모르면 먼저 잰다. 찬반 병기(레퍼런스 4-G). 대가: 코드가 돌려준 힙이 RSS로 돌아오지 않는다(점수판 1.0~1.3의 RSS). 힙을 줄여야 돈이 된다(15) | S, C |
| `AlwaysPreTouch` | 7 (resident의 뜻), 15 | 컨테이너에서는 켠다. **힙 몫**이 시작할 때부터 보인다. 예산 전체를 보증하지는 않는다: 켜고도 부하가 온 첫 1초에 죽은 실행이 있다(P46a). 로컬 실행에는 켜지 않는다 | C만 |
| 수집기를 이름으로 지정 | 5, 15 | 기본값이 버전과 컨테이너 크기에 따라 바뀌므로 명시한다 | S, C |
| 512 MB 상자의 수집기 | 15 | G1을 둔다. latency 차이를 못 봤고, 27의 기본값과 같다. 대가는 약 22 MB. CPU 1개짜리 파드에서는 Serial도 좋은 선택 | C |
| 힙 크기는 `-Xmx`로 | 15 | 예산을 계산한 뒤 절댓값으로. `MaxRAMPercentage`는 같은 이미지를 여러 크기로 돌릴 때 | C |
| malloc arena를 묶는다 | 7 (보이기만), 13 (순서), 15 (결정) | 재 보고 크면 `MALLOC_ARENA_MAX=2`. 위 근거와 "check yours" | C, CS |
| young 크기·IHOP·region 크기를 고정하지 않는다 | 14 | G1에는 정지 목표와 힙 크기만. region 크기는 코드로 못 고칠 때만 | S, C에 없음 |
| 정지 목표를 낮추기 | 14 | 힙에 여유부터 준다. 목표는 그다음 | S, C에 없음(기본 200 ms) |
| JFR 상시 녹화 | 9 | `default` 설정으로 켜 두고(크기·기간 제한) 자기 부하에서 비용을 잰다. 예산에도 자리를 준다: 빠듯한 512 MB 상자에서 녹화를 쓰다 OOMKilled로 죽고 파일을 잃었다(P48a-30rps) | 9(P26), 16의 실행 |
| NMT `summary` 상시 | 7, 9 | 켜 둔다. 비용은 "we couldn't show a cost, and we couldn't show there is none" | S, C |
| `DisableExplicitGC` | 7, 16 | direct buffer를 쓰는 서비스에서는 켜지 않는다 | S, C에 없음 |
| `@Cacheable`에는 크기 제한이 있는 저장소를 고른다 | 12 | Caffeine이 클래스패스에 없으면 Boot는 제한 없는 `ConcurrentHashMap`을 준다 | Spring판 1.2까지 어기고 1.3이 고친다 |
| 미터 태그에 id를 넣지 않는다 | 12 | 종류가 정해진 값만(허브, 상태) | 두 판 모두 1.3부터 |
| `heapdump` 엔드포인트 | 12 | 기본값(접근 `none`)을 그대로 둔다. 덤프는 `jcmd`로 | Spring판의 properties |
| soft reference 캐시 | 4, 12, 16 | 쓰지 않는다. 크기나 무게로 제한한다 | 1.6이 어기고 1.7이 고친다 |
| 단명 객체 풀링 | 3, 11 | 하지 않는다. 예외는 큰 버퍼 | 1.2에 풀 없음 |
| Kotlin의 합계는 `sumOf { }` | 11 | 손으로 쓴 루프 대신. 인라인이라 배열 루프로 컴파일된다 | `Pipelines.kt` |
| `ExitOnOutOfMemoryError` | 12 | 켠다. 단 `Bits.reserveMemory`가 던지는 direct buffer OOM에는 듣지 않는다(P19, P48, S09에서 관찰) | 7에서 관찰, 16에서 다시 |

### 진단 절차 (책 고유. 이 문구로 고정)

이름은 **the diagnostic loop**. 1장이 소개하고 9·11~16장이 번호를 부르며 쓴다. jPDM의 단계라고 말하지 않는다. 구조화된 진단을 오래 가르쳐 온 사람으로 Kirk Pepperdine을 1장이나 8장에서 한 번 언급하고 application-tuning 페이지의 한 문장만 귀속한다.

1. **State the symptom** in terms a user or an invoice would recognize.
2. **Place it**: CPU, waiting, or pauses? Heap, or outside the heap?
3. **Pick the evidence** that could prove you wrong.
4. **Predict, then change one thing.**
5. **Measure again the same way.**

### 코드 계약

위치 `jvm-performance/example/`(빌드와 스크립트는 `example/README.md`). Gradle multi-project(Kotlin DSL), 루트 이름 `waybill`, 루트 패키지 `waybill`. 툴체인 JDK 25, 바이트코드도 25. JDK 27 실행은 같은 class를 27의 `java`로 돌린다. **코드는 다 만들어졌다. 발췌는 파일에서 그대로 옮기고 새로 짓지 않는다.**

| 모듈 | 언어 | 패키지·내용 |
|---|---|---|
| `domain` | Java | `waybill.domain`(기본 타입, `ScanMessage`), `waybill.index`, `waybill.page`, `waybill.manifest`, `waybill.label`, `waybill.courier`, `waybill.metrics`, `waybill.sample`(데이터 만들기) |
| `eta` | Kotlin | `waybill.eta`: ETA 계산. 서비스가 실제로 호출하는 Kotlin 코드 |
| `courier-plugin` | Java | `waybill.plugin.RoadrunnerAdapter`(1.3까지), `TidyRoadrunnerAdapter`(1.4), `LinkSigner`. 별도 jar. 서비스의 클래스패스에 넣지 않는다 |
| `service` | Java | `waybill.service.WaybillServer`, `Releases`(릴리스 → 부품), `Release`(부품을 담은 record), `WaybillService`, `ArchiveJob` |
| `load` | Java | `waybill.load.OpenLoopLoad`, `ClosedLoopLoad`(HdrHistogram 2.2.2), `GcLogSummary`, `ActuatorPoll` |
| `labs` | Java | `waybill.ch01`~`ch13`: 프로그램 하나 = 파일 하나 = `main` 하나 |
| `labs-kotlin` | Kotlin | `waybill.kt`: `Numbers`, `IdFields`, `Pipelines`, `Conveniences`, `OtherCallers` |
| `bench` | Java | `waybill.bench`: JMH. Kotlin 함수는 Java `@Benchmark`가 부른다. 실행은 `org.openjdk.jmh.Main` |

정본 시그니처(저술가는 이 이름만 쓴다). **2026-12-27에 실제 코드로 갱신**:

```java
package waybill.domain;
public enum ScanType { ACCEPTED, DEPARTED, ARRIVED, OUT_FOR_DELIVERY, DELIVERED }
public record Scan(String hub, Instant at, ScanType type) {}
public record ParcelView(String trackingId, int weightGrams, List<Scan> scans) { public Scan lastScan(); }
public record ScanMessage(String trackingId, String hub, Instant at, ScanType type, int weightGrams) {}  // parse, toLine
public final class TrackingIds { public static long parse(String id); public static String format(long id); }

package waybill.index;
public interface TrackingIndex {
    void register(String trackingId, int weightGrams);
    void addScan(String trackingId, String hub, Instant at, ScanType type);
    ParcelView find(String trackingId);            // null when unknown
    void remove(String trackingId);
    int size();
}
public final class NaiveIndex implements TrackingIndex {}      // ConcurrentHashMap<String, NaiveParcel>
final class NaiveParcel { String trackingId; Integer weightGrams;
    List<Scan> scans = new ArrayList<>(); Map<String, String> notes = new HashMap<>(); }
public final class CompactIndex implements TrackingIndex {}    // fastutil Long2ObjectOpenHashMap<CompactParcel>, every method synchronized
final class CompactParcel { long id; int weightGrams; int scanCount; long[] scans = new long[4]; }
final class PackedScan { static long pack(long epochSecond, int hubId, ScanType type); static Scan unpack(long packed, HubCodes hubs); /* 40 + 16 + 8 bits */ }
public final class HubCodes { public int idOf(String hub); public String codeOf(int id); }
public final class DeliveredWindow { public DeliveredWindow(TrackingIndex index, int keep); public void delivered(String trackingId); }

package waybill.page;      public interface PageRenderer { String render(ParcelView parcel, EtaRange eta); }     // ConcatPageRenderer, LeanPageRenderer
package waybill.manifest;  public interface ManifestExporter { void export(String hub, OutputStream out) throws IOException; } // BufferedManifestExporter, StreamingManifestExporter
                           public final class HubLedger {}               // every scan, 8 B each, never cleared
                           public final class ManifestArchiver { public byte[] compress(byte[] csv); }          // until 1.3: Deflater never closed
                           public final class ClosingManifestArchiver { public byte[] compress(byte[] csv); }   // 1.4: try-with-resources
package waybill.label;     public interface LabelCache { ByteBuffer label(String trackingId); }                  // SoftDirectLabelCache, WeighedLabelCache (Caffeine 3.3.1, maximumWeight 16 MB)
                           public final class LabelPainter { public static final int LABEL_BYTES = 40_000; }
package waybill.courier;   public interface CourierAdapter { String name(); String trackingUrl(String trackingId); }
                           public class CourierLoader { public CourierAdapter load(Path jar); public void unload(CourierAdapter adapter); }
                           public final class ClosingCourierLoader extends CourierLoader {}                     // 1.4: unload also closes the URLClassLoader
package waybill.metrics;   public final class Counters { public void increment(String name); public long count(String name); public int size(); } // ConcurrentHashMap<String, LongAdder>
                           // until 1.2: "page.views{parcel=WB…}", 1.3: "page.views{hub=BER-02}" (Releases.viewsByParcel / viewsByHub)
```

```kotlin
package waybill.eta
class LegHistory(val from: String, val to: String, val minutes: IntArray)     // last 1,000 trips
data class EtaRange(val p50Minutes: Int, val p90Minutes: Int)
fun interface EtaEstimator { fun estimate(history: LegHistory): EtaRange }
class ListEtaEstimator : EtaEstimator      // minutes.toList().filter { … }.map { … }.sorted()
class LeanEtaEstimator : EtaEstimator      // one IntArray, sorted in place
@JvmInline value class ParcelId(val raw: Long)
```

**첫 계획과 달라진 이름** (옛 이름은 원고에 쓰지 않는다)

| 첫 계획 | 실제 |
|---|---|
| `ch05.G1Cycle`, `ch05.ZgcCycle` | `ch05.BusyIndex [parcels per 10 ms] [seconds]` 하나. P10·P12·P42가 함께 쓴다 |
| `ch12.OldObjects` | 없다. `ch12.DayReplay 1.2 1.2`를 JFR로 본다(`old-objects.sh`) |
| P17의 `WaybillServer` 시작 | `ch06.FirstRequests`가 서버를 띄우고 첫 2,000 요청을 보낸다. S02도 같은 프로그램 |
| `ManifestArchiver` 하나를 1.4가 고침 | 새 클래스 `ClosingManifestArchiver` |
| `CourierLoader` 하나를 1.4가 고침 | `ClosingCourierLoader` + `TidyRoadrunnerAdapter` |
| 없음 | `bench.SharedFunctions`(P33b), `ch11.RequestBytes`(S04), `HubLedger`, `LabelPainter` |

- 모든 프로그램은 스스로 끝난다. 어느 장도 예제를 고장 난 채로 남기지 않는다. 틀린 버전과 고친 버전은 별도 클래스로 함께 있다.
- 발췌는 한 블록 25줄 이하, 장마다 코드와 출력 합쳐 60~100줄. 첫 줄 주석에 파일명, 생략은 `// ...`. GC 로그·NMT·히스토그램은 필요한 줄만 싣고 지운 줄은 `...`로 표시한다. JOL의 `# WARNING: Unable to attach Serviceability Agent` 줄은 언제나 `...`로 지운다. 화면 폭을 넘는 로그 줄은 날짜·level 칸을 지우고, 지웠다고 한 번 밝힌다.
- 캡처 머리의 `platform` 줄은 `run-container.sh`·`run-spring.sh container` 실행에서는 **호스트**를 가리킨다. 실제 상자는 본문 첫 줄에 있다. 저술가는 그 실행을 "in a Linux container"로 쓴다.
- 책은 다운로드를 약속하지 않는다. "When we run it, …"으로 결과를 보여 주고, 독자가 자기 서비스에 쓸 명령(`jcmd`, `jfr`, `asprof`)만 따라 치게 한다. 우리 스크립트 이름(`run-service.sh`, `mat-leak.sh` 등)은 본문에 나오지 않는다.
- `-Xlog`는 항상 작은따옴표로 묶는다(zsh).

#### Spring Boot edition의 계약

모듈 `spring-app`, Kotlin, 패키지 `waybill.spring`, JDK 25. `domain`과 `eta`를 그대로 의존하고 `service`에는 의존하지 않는다. DB 없음, **보관 작업(`ArchiveJob`) 없음**. 두 판을 나란히 잴 때는 본류의 보관 작업도 끈다(S01, S04). 두 판의 응답은 여덟 릴리스 모두에서 같다(시험으로 확인).

| 클래스 | 하는 일 |
|---|---|
| `WaybillApplication` | `main` |
| `WaybillConfiguration`, `WaybillProperties` | `waybill.release`를 읽어 부품 빈을 고른다. 기준은 본류의 릴리스 표와 같다 |
| `ParcelController`, `ParcelService` | `GET /parcels/{trackingId}`와 라벨. 본류와 같은 `PageRenderer`가 만든 문자열을 돌려준다(Jackson을 거치지 않는다) |
| `ScanController`, `ManifestController` | `POST /scans`, `GET /manifests/{hub}`. 요청과 응답 형식은 본류와 같다 |
| `CourierLinks` | `@Cacheable("courier-links") fun urlFor(trackingId: String): String`. 택배사 링크는 바뀌지 않으니 캐시가 자연스러워 보인다. 키는 추적 번호 |
| `CacheConfiguration` | 1.2까지 `ConcurrentMapCacheManager`, 1.3부터 `CaffeineCacheManager`(`maximumSize(10_000)`). Caffeine이 클래스패스에 있으면 Boot가 자동으로 고르므로 1.2까지는 빈으로 명시한다. 이 사정을 본문에 한 문장으로 밝힌다 |
| `PageViews` | `MeterRegistry`의 카운터 `page.views`. 1.2까지 태그 `parcel=WB…`, 1.3부터 `hub=BER-02`. 본류 `Counters`의 자리를 대신한다 |
| `CourierReloader` | `waybill.courier.reload-every`마다 어댑터를 교체한다(기본 꺼짐) |
| `DayReplayRunner` | 프로필 `replay`에서만. P36과 같은 하루(50,000개 접수·조회·배달)를 빈을 통해 되풀이하고 끝낸다 |

| 설정 | 값 |
|---|---|
| `server.port` / `management.server.port` | 8080 / 8081 |
| `management.endpoints.web.exposure.include` | `health,metrics` (S06만 `heapdump`를 더하고 `management.endpoint.heapdump.access=unrestricted`) |
| `server.tomcat.threads.max` | 기본값 200을 그대로 둔다 |
| `spring.threads.virtual.enabled` | `false`(기본값). S07 b에서만 `true` |
| `waybill.release` | 시스템 속성, 본류와 같은 이름과 값 |
| `waybill.courier.api-key` | `demo-key-not-a-secret`. S06에서 덤프 속에 보이는 값 |

- 실행은 bootJar를 `java -Djarmode=tools -jar … extract`로 푼 배치로 한다. 중첩 jar 로더를 증거에 섞지 않기 위해서이고, S02의 AOT 캐시에도 필요하다.
- 책에 싣는 것은 `CourierLinks`, `CacheConfiguration`, `PageViews`의 짧은 발췌뿐이다.

**2026-12-27에 1차 문서로 확인한 Spring 사실** (레퍼런스에 없던 것. fact-checker가 쓰는 근거)
- `heapdump`는 `shutdown`과 함께 기본 접근이 막혀 있다: "By default, access to all endpoints except for shutdown and heapdump is unrestricted." HTTP에는 기본으로 `health`만 노출된다. https://docs.spring.io/spring-boot/reference/actuator/endpoints.html
- "The simple provider is not really recommended for production usage, but it is great for getting started and making sure that you understand the features." 다른 제공자가 없으면 `ConcurrentHashMap` 저장소를 쓴다. https://docs.spring.io/spring-boot/reference/io/caching.html
- 기본값: `server.tomcat.threads.max` 200, `min-spare` 10. 둘 다 virtual thread를 켜면 효과가 없다. https://docs.spring.io/spring-boot/appendix/application-properties/index.html
- Micrometer 1.18.1의 미터: `jvm.buffer.count`, `jvm.buffer.memory.used`, `jvm.buffer.total.capacity`, `jvm.gc.pause`, `jvm.gc.live.data.size`, `jvm.gc.memory.allocated` (태그 v1.18.1의 소스). **`jvm.gc.pause`의 태그는 `cause`·`action`·`gc`이고, 원인은 로그와 같은 문자열이다(`System.gc()`, `G1 Evacuation Pause`). S09 캡처로 확인.** 조회는 `…/jvm.gc.pause?tag=cause:System.gc()`.
- Boot 4.2.1이 관리하는 Kotlin은 2.4.21이다. 2.5.0 플러그인이 요구하는 쪽으로 맞춘다.

### 불변식

- 릴리스가 바뀌어도 HTTP 응답의 내용은 같다(릴리스마다 같은 5,000 요청으로 시험했다). 성능 변경이 기능을 바꾸지 않는다(1.3의 배달 완료 보관 범위는 제품 결정이라고 밝힌다).
- 색인의 기준 데이터(200,000개 × 5)와 부하의 비율은 모든 장에서 같다. 규모를 줄인 실험은 규모를 밝힌다.
- latency는 의도한 시작 시각부터 잰다. 8장 이전(1장)도 `OpenLoopLoad`를 쓰되 이유는 8장에 맡긴다.
- 점수판은 본류만 잰다. 두 판을 나란히 놓을 때는 릴리스·부하·JVM 설정이 같고, 차이를 "Spring is slow"로 읽지 않는다. 묻는 것은 무엇이 더 있고 우리 코드가 그 안 어디에 있는가다.
- 한 번에 하나만 바꾼다. 릴리스와 플래그를 같은 실행에서 함께 바꾸지 않는다(15장의 예산 적용은 예외이며 밝힌다).

### 숫자와 단정의 규칙 (모든 장)

- **MB는 1,048,576 bytes다.** 도구마다 다르다. MAT은 bytes로 찍는다. `P28`은 1024² 단위로 고쳐 다시 캡처했고 10장 절의 표와 같다. `runs-*.md`에 10의 6제곱으로 적힌 것(P17의 캐시 21 MB, P38의 덤프 177 MB)도 이 계획의 환산값(19.8 MB, 169 MB)을 쓴다.
- 크기, B/op, 선택된 GC, 이벤트 유무, GC 원인 문자열, 횟수는 값으로 쓴다. **ms·ns·처리량은 노트북 한 대의 실행이다.** 방향과 자릿수만 말하고 배수를 내세우지 않는다.
- **원인을 모르는 것은 "we don't know why"로 쓰거나 뺀다.** 해당: JFR을 켜고 시작한 JVM이 더 빨랐던 일(P27), macOS에서 두 프로파일의 비율이 29%와 44%로 갈린 일(P21), `BusyIndex`의 slowest batch 140.7 ms(P10c), 1.7 파드 실행 하나의 p99 1.3 s(CPU 스로틀링 19구간이 겹친 것까지만 확인), 초당 100 라벨에서 포화한 실행(S09-100rps, 책에 쓰지 않는다). `runs-*.md`에 "guess", "our reading"으로 표시된 설명은 원고에서도 추측으로 쓴다.
- 책이 만들지 않은 것을 만들었다고 하지 않는다. "a scratch run", "not captured"로 적힌 값은 싣지 않는다(예외 둘: 15장 arena 절의 huge page 확인과 13장의 `close()`·`remove()` 따로 해 보기. 각각 "we also tried"로 한 문장, 캡처처럼 출력을 싣지 않는다).

### 실행 목록 (측정 결과)

- 플랫폼 **M** = macOS arm64(Apple M2 Pro, 10코어, 32 GB), JDK 25.0.5.1(27은 27.0.1.1). **L** = 같은 노트북의 Docker 리눅스 arm64, `eclipse-temurin:25-jdk` / `27-jdk`. 환경은 `captures/ENVIRONMENT.txt`.
- 판정: **확인** = 주장이 그대로 섰다. **변경** = 주장을 고쳤다. 고친 주장이 오른쪽 칸이다.

| # | 프로그램 · 플랫폼 · 조건 | 잰 것 | 판정과 말할 수 있는 것 | 장 |
|---|---|---|---|---|
| P01 | 점수판의 1.0 열로 대신한다 · M | 위 점수판. GC 로그는 `out/P49-scoreboard-1.0-run3/gc.log` | 확인. RSS 615 MB > `-Xmx` 512 MB | 1, 3, 5 |
| P02 | `ch01.CacheWalk` · M | 순서대로 약 0.4 ns, 섞으면 약 4 ns(원소당) | 확인. 같은 일이 열 배 | 1 |
| P03 | `ch02.LayoutTour` · M · 25 / 25+COH / 27 / 25 no coops | `Scan`·`Instant` 24 / 24 / 24. `Long` 24→16, 빈 `HashMap` 48→40, node 32→24 | 확인. COH가 우리 데이터의 주역 넷(`Scan`·`Instant`·`String`·`ArrayList`)을 줄이지 못한다 | 2 |
| P04 | `ch02.OneParcel` · M | 25: **143.9 MB, 754 B, 데이터 6.9%**, 객체 28개/소포. 27: 139.3 MB, 730 B, 7.1% | 확인 | 2, 10 |
| P05 | `ch03.AllocationPath` · M · Parallel | TLAB 1.6~5.1 ns, 없으면 약 65 ns. eden 하나에 refill 51번, waste 0.0% | 확인 | 3 |
| P06 | `ch03.BytesPerRequest` · M | 페이지 67,410 → 6,633 B. ETA 62,280 → 4,040 B. manifest 4,856,008 B(두 릴리스 같음) | **변경.** ETA는 페이지의 92%지만, 서비스 할당률의 거의 절반은 요청의 1%인 manifest다 | 3, 11 |
| P07 | `ch04.SerialCycle`, 서비스 1.0을 Serial로 · M | 적재 중 9.663 ms 대 렌더링 중 0.252 ms(같은 68 MB를 비움). full GC 117 ms. 서비스: eden 139 MB 중 0.15~0.55 MB 생존 | 확인 + **변경**: 나이 표는 완만히 줄지 않는다. 첫 수집에서 거의 다 죽고 그 뒤로는 평평하다 | 4, 12 |
| P08 | `ch04.HeapSizeSweep` · M · Parallel | live set의 1.3·1.5·2·3·4·6배에서 GC CPU 38.9 / 24.3 / 4.1 / 2.2 / 2.0 / 1.7 s | 확인. 급히 줄고 평평해진다. 횟수는 단조롭지 않다 | 4, 14, 15 |
| P09 | `ch04.SoftCache` · M · 정책 1000 / 0 / 10 | 기본값: 천장까지 찼다가 full GC로 한꺼번에. 0: 비지 않지만 full GC 없음. 10: 시간과 여유 힙의 규칙대로 | **변경.** "0이면 비워진다"는 틀렸다 | 4, 16 |
| P10 | `ch05.BusyIndex` · M · a 512 MB, **c 768 MB** | c에 깨끗한 한 주기(GC 31~35). 512 MB에서는 mixed 넷 모두 `Evacuation Failure: Allocation` | 확인. 싣는 로그는 c, "768 MB heap"이라고 밝힌다 | 5 |
| P11 | `ch05.HumongousEdge` · M | `byte[524272]`: humongous 0. `byte[524273]`: 20. 27은 경계가 4 B 뒤 | 확인. 절반 **초과** | 5, 14 |
| P12 | `ch05.BusyIndex 50 45` · M · ZGC 512 MB (P10a의 짝) | 멈춘 시간 합 558 → 12 ms, 가장 긴 정지 21.4 → 0.27 ms, 작업 스레드 밖 CPU 4.05 → 5.30 s | 확인. CPU는 "a little more" | 5 |
| P13 | `ch05.ZgcHeadroom` · M | 1.3·1.5·2·4배 힙에서 stall 11,346 / 4,386 / 1,500 / 181 | **변경.** 초당 수 GB의 급한 할당에서는 어느 힙에서나 나고, 4배면 60배 드물다. P12의 부하에서는 0 | 5, 14 |
| P14 | `bench.EscapeEdges` · M · 25·27 | 지역 객체·합류·`int[64]` 약 0, `int[65]` 280 / 272 B. 합류 최적화를 끄면 24 B | 확인 | 6 |
| P15 | `ch06.RareEscape` · M · 25·27 | 0 / 약 24 / 24 / 24 B(25), 0 / 약 16 / 16 / 16 B(27). 한 JVM에서 0 → 23.39 → 24 → 24 | 확인 + 더 강함: 거절이 끝난 뒤에도 계속 할당했다 | 6, 11 |
| P16 | `ch06.TierWatch` · M | tier 3 → 4 → 새 타입에 `made not entrant: uncommon trap` → 곧장 tier 4 | 확인 | 6 |
| P17 | `ch06.FirstRequests` · 본류 1.0 · M | 시작 1,229/1,143 대 1,209/1,211 ms. 201~400번째 요청 p50 449/421 대 255/303 µs | **변경.** 시작은 빨라지지 않았다. 첫 수백 요청이 빨라졌다 | 6 |
| P18 | 본류 1.0의 NMT · L · 1 GB 상자 | reserved 2,024.3 / committed 601.5 / RSS **721** MB. class space 1 GB 예약, 0.5 MB committed. arena 55개 111 MB | 확인 + RSS가 committed보다 크다 | 7, 15 |
| P19 | `ch07.DirectLimit` · M · 한도 64 MB | a: full GC 11번, 산다. b(+`DisableExplicitGC`): 1,677개 뒤 OOM. c(soft): full GC 1번 뒤 OOM, 1,677개 모두 캐시에. 프로세스는 산다 | 확인 | 7, 16 |
| P20 | `ch08.PausedServer`, `bench.BenchmarkTraps` · M | p99: closed 4.23 ms, open **165.12 ms**(정지 없을 때 4.05 / 2.52). 버린 결과: 0.34 ns(빈 메서드와 같음) 또는 **2.88 ns**(참값 15). fork 하나만 1,648 B·177.6 ns | 확인 + **변경**: 버린 결과가 늘 0은 아니다 | 8 |
| P21 | `ch09.CpuTwice` = 서비스 1.0 · M(L은 참고) | 첫 `waybill` 프레임이 ETA인 비율: JFR 69.6%, asprof 44.2% | **변경.** 순서는 맞고 비율은 크게 다르다. 분모가 다르기 때문이다 | 9 |
| P22 | `ch09.InlinedHotSpot` · M | 끔: 호출자 99.85%. 켬: 인라인된 `checkDigit` 89.52% | 확인 | 9 |
| P23 | `ch09.AllocRanking` · M | 개수 97.9 / 2.0 / 0.1%, 바이트 7.9 / 26.4 / 65.7%. JFR 9.4 / 35.5 / 55.1, asprof 8.9 / 29.7 / 61.5 | 확인 | 9, 11 |
| P24 | `ch09.WallVersusCpu` · M | cpu: ETA 98.9%, 기다림 0.2%. wall(핸들러 스레드만): 15.7 대 **84.3%** | 확인. 거르지 않은 wall은 75%가 노는 JVM 스레드 | 9 |
| P25 | `ch09.TimelineFlame` · M | 정렬(두 번) 56.0%, 파싱 35.9%. 파싱이 왼쪽 | 확인 | 9 |
| P26 | `jfr view` 세 화면 · M | `Object[]` 25.6%, `byte[]` 25.2%, `Integer` 15.6%. 정지 58번 174 ms(시작 포함) | 확인 | 9 |
| P27 | `ch09.ObserverCost` · L | 돌고 있는 JVM에서 JFR을 켜고 끔: 중앙값 -0.5%. NMT: 같은 JVM끼리도 7%까지 다르다 | **변경.** JFR 약 0.5%, 잡음만큼. NMT는 가리지 못했다 | 9, 15 |
| P28 | `ch10.IndexFootprint` · M · 25·27 | 754 → 515 → 467 → 451 → 355 → 198 → **131 B**. 여섯 단계 | 확인. 끝은 24.9 MB | 10 |
| P29 | `ch10.PrimitiveCollections` · M | `IntArray` 4 B, `List<Int>` 20 B, 작은 값만 담으면 4 B. `HashMap<Long, Integer>` 80.4 대 25.2 B | 확인 | 10 |
| P30 | `bench.ValueClassBoxing` · M | 그대로 0, nullable·`List`·인터페이스 24 B(27은 16), 제네릭 호출 0(EA 끄면 24), `String`을 감싼 nullable 0 | 확인 + 두 예외 | 10 |
| P31 | `ch10.StringDedup` · M · 2 GB | 754 → 635 B(플래그), 515 B(코드) | 확인. 플래그는 코드가 돌려주는 것의 절반 | 10 |
| P32 | `bench.KotlinPipelines` · M | `sorted`를 넣으면 Sequence가 List보다 12~17% **더** 할당. `IntArray`에서 시작하면 원소마다 16 B | **변경** (두 군데) | 11 |
| P33 | `bench.KotlinLambdas`, `SharedFunctions` · M | `inline` 0, 저장한 캡처 람다 16 B, `vararg`는 이름으로 넘겨도 416 B 복사. Sequence의 0은 다른 호출자가 있으면 **1,696 B** | 확인 + 새 결과 | 11 |
| P34 | `bench.PresizedMap` · M | 48,496 / 44,368 / 40,256 B | 확인. 17%까지만 준다 | 11 |
| P35 | 서비스 1.1 대 1.2 · M | 점수판의 1.1·1.2 열로 싣는다. P35의 두 쌍도 같은 방향 | **변경.** 할당률 약 38% 감소. 아낀 CPU의 대부분은 GC가 아니다 | 11 |
| P36 | `ch12.DayReplay` · M · 256 MB, 10일 | 10일째 146.3 / 80.5 / 5.9 MB(1.2 / 창만 / 1.3) | 확인 | 12 |
| P37 | 히스토그램 두 장 · M | 여섯 클래스가 정확히 +300,000 | 확인 | 12 |
| P38 | 힙 덤프, MAT · M | `Counters` 65.8 MB, `CompactIndex` 60.1 MB. 날짜마다 50,000개 | 확인. 카운터가 더 크다 | 12 |
| P39 | JFR `OldObjectSample` · M | G1: 235개 중 옵션 없이 root 0, 있으면 235. ZGC: 0건 | 확인 | 12 |
| P40 | `ch13.CourierReload` · M · Metaspace 64 MB | 1.3: 6,000여 번에 `OutOfMemoryError: Metaspace`. 1.4: 20,000번 완주, 9~30 MB 사이 | 확인. 1.4는 "bounded", "flat"이 아니다 | 13 |
| P41 | `ch13.DeflaterGrowth` · L | 1.3: 힙 34 MB, RSS 86 → **881 MB**, NMT -1 MB. `nativemem` 767.1 MB가 한 스택. 1.4: 115 MB | 확인 + trim → GC → trim의 네 줄 | 13 |
| P42 | 정지 목표 · M · 서비스 1.4, `BusyIndex` 2 GB | 서비스에서는 200·20 모두 약 2 ms. `BusyIndex` 2 GB: 11 / 30 / 90번, 가장 긴 78 / 25 / 11 ms, 정지 CPU 2.1 / 2.5 / 3.1 s | **변경.** 서비스로는 보일 수 없다. 힙이 빠듯하면 결과가 뒤집힌다 | 14 |
| P43 | manifest 내보내기 · M | 1.4: `G1 Humongous Allocation`, 정지 합 8.3 ms. 8 MB region: 원인 사라짐, 68 MB/s. 1.5: 44 MB/s, 정지 합 16.3 ms | **변경.** humongous 정지는 비싸지 않았다. 1.5가 준 것은 바이트와 RSS다 | 14 |
| P44 | 수집기 넷 × 힙 둘 · M · 1.5 | latency는 잡음. RSS 263~586 MB, GC 스레드 CPU 1.2~19 ms/s | **변경.** latency로는 고를 수 없다. 메모리와 CPU로 고른다 | 14 |
| P45 | 에르고노믹스 · L · 25·27 | 2 CPU·512 MB: 25는 Serial, 27은 G1. 둘 다 최대 128 MB | 확인 | 15 |
| P46 | 파드 예산 · L · 512 MB | 80%: 1.5는 475 MB로 **살았다**. 1.0과 1.5+pretouch는 exit 137. arena를 묶으면 그 둘도 산다(피크 494, 503). C 설정: 피크 337 MB | **변경** | 15 |
| P47 | Serial 대 G1 · L · 512 MB(arena 기본값) | 2 CPU: latency 구별 불가, 정지 9 대 19번, `memory.current` 441/446 대 416/418 MB | 변경 없음: G1 유지 | 15 |
| P48 | 사건 1.6 · L · C 설정, 초당 라벨 30개 | 423 오류 = 423 full GC. b: 로그는 깨끗, 오류 423 그대로. c: 0 | 확인. **이 부하가 정본** | 16 |
| P49 | 점수판 · M, 같은 릴리스를 C 설정에서 · L | 위 점수판. 파드: 1.0은 정지 217/120번·evacuation failure 20/28번, 1.7은 9번·0번 | 확인: 한 일은 줄었고 latency는 조금 | 16, 15 |

#### Spring Boot edition의 실행

| # | 실행 · 플랫폼 | 잰 것 | 판정과 말할 수 있는 것 | 장 |
|---|---|---|---|---|
| S01 | 두 판의 1.0을 나란히 · L · S 설정, 1 GB 상자 | NMT 606 대 702 MB, RSS 716 대 870 MB. 클래스 2,001 대 11,284, 스레드 53 대 104 | **변경.** 클래스는 다섯에서 여섯 배(한 자릿수가 아니다) | 7, 15 |
| S02 | 1.0의 시작 · M | 2,613/2,601 → 1,846/1,903 ms. 캐시 파일 76 MB | 확인. 약 0.7 s | 6 |
| S03 | 1.0의 할당 프로파일 · M | 가장 큰 스택이 61프레임, 우리 것은 57~60번째. ETA 45%, manifest 38%, 우리 프레임 없음 11% | 확인 | 9 |
| S04 | 요청당 바이트, 두 판 · M | 1.2 페이지 23,855 B 중 약 17,200 B가 프레임워크(72%). 본류도 18,838 B | **변경.** 할당률 나누기로는 안 보여 요청 종류마다 따로 쟀다. 본류에도 바닥이 있다 | 11 |
| S05 | `DayReplayRunner` · M · **512 MB** | 1.2: 64 → 364 MB. 1.3: 32 MB. 미터 149 MB, 캐시 86 MB, 색인 60 MB | **변경.** 주인 셋은 bean factory 아래가 아니라 dominator 트리 맨 위에 나란히 있다 | 12 |
| S06 | `heapdump` · M | 기본값 404. 노출만 해도 404. 접근까지 열면 키가 그대로 1번. `-redact` 뒤 0번 | 확인 + 노출만으로는 열리지 않는다 | 12 |
| S07 | 어댑터 교체 · M | 로더 26 → 32 → 37 / virtual thread 1 / 1.4는 1. 붙든 스레드 `http-nio-8080-exec-16` | 확인. 오류가 아니라 개수가 증거 | 13 |
| S08 | 1.5를 C·CS에 · L | 변수 없는 512 MB: exit 137. 변수 있으면 512 MB에서 피크 457, CS 640 MB에서 452 | 확인. 넘친 줄은 NMT에 없는 줄이다 | 15 |
| S09 | 사건을 Spring의 지표로 · L · CS | `direct`가 64.0 MB에 붙고 5xx 423. 힙은 오히려 평온. 피크 531/530 MB | 확인 | 16 |

### 장별 캡처

파일은 `example/captures/`(확장자 `.txt` 생략). 코드 경로는 `example/` 아래이고 `labs`의 프로그램은 `labs/src/main/java/waybill/chNN/`에 있다. 원 로그가 필요하면 `example/out/`(git에 없음, 이 worktree에는 있음). **굵은 파일이 지면에 싣는 것**, 나머지는 근거다.

| 장 | 캡처 | 발췌할 코드 | 핵심 수치 |
|---|---|---|---|
| 1 | **`P49-scoreboard-1.0-run3`**, **`P02-cache-walk-run2`** | `CacheWalk` | 점수판 1.0 열. 0.36~0.37 대 3.88~4.09 ns |
| 2 | **`P03a-layout-25`**, `P03b-…-compact-headers`, **`P03c-layout-27`**, `P03d-…-no-coops`, **`P04a-one-parcel-25`**, `P04b-one-parcel-27` | `domain/…/index/NaiveParcel`, `domain/…/domain/Scan` | 754 B, 143.9 MB, 6.9%. 소포 하나(scan 5개) 744 B |
| 3 | **`P05a-tlab-run2`**, **`P05b-no-tlab`**, **`P05c-tlab-log`**, **`P06a-bytes-1.0`**, `P06b-bytes-1.2`, 점수판 1.0의 `gc.log` GC(23)·GC(25) | `AllocationPath`, `BytesPerRequest`(측정 부분) | 약 2 대 65 ns. refill 51. 161 MB / 1.300 s = 124 MB/s, 30초 전체는 126 |
| 4 | **`P07a-serial-cycle`**(GC 5·38·끝), **`P07c-service-ages-log`**, `P07b-serial-ages`, **`P08-heap-size-sweep`**(+`run2`), **`P09a-soft-1000`**, **`P09b-soft-0`**, `P09c-soft-10` | `SoftCache` | 9.663 대 0.252 ms. 38.9 → 1.7 s. 465 → 114 MB |
| 5 | **`P10c-g1-cycle-768m-log`**, `P10a-g1-cycle`, **`P11a-half-region`**, **`P11b-half-region-plus-one`**, `P11c/d`(27), `P12a-zgc-cycle`, **`P12a-zgc-cycle-log`**, **`P13-zgc-headroom`**(+`run2`), 점수판 1.0의 `gc.log` 앞줄 | `HumongousEdge` | 아래 5장 절의 표 |
| 6 | **`P14-escape-edges-25`**, `…-27`, `…-no-merge-reduction`, **`P15-rare-escape-25`**, `…-27`, **`P15-rare-escape-no-way-back`**, **`P16-tier-watch`**, `P16b-deoptimization`, `P17a-first-requests`·`P17b-first-requests-aot`(각 +`run2`), `P17c-ready-by-parcels`, `S02-start` | `RareEscape`(`check`), `EscapeEdges` | B/op는 실행 목록. AOT 표는 6장 절 |
| 7 | **`P18-nmt-excerpt`**, `P18-process-memory`, **`P19a-direct-dropped`**, **`P19b-…-disable-explicit-gc`**, **`P19c-direct-soft-cache`**, `S01-plain-1.0`·`S01-spring-1.0`(각 +`run2`) | `DirectLimit` | 2,024.3 / 601.5 / 721 MB. 1,677개 × 40,000 = 67,080,000 B |
| 8 | **`P20a-closed-loop`**·**`P20b-open-loop`**(`…-no-pause`, `run2`), **`P20c-benchmark-traps`**, `…-unrolled`, **`P20d-five-forks`**(+`run2`) | `PausedServer`(정지 부분), `BenchmarkTraps`(두 메서드) | 4.23 대 165.12 ms. 0.34 / 2.88 / 15.05 ns |
| 9 | **`P21-cpu-twice-mac`**(`-linux` 참고), **`P22-debug-off`**·**`P22-debug-on`**, `P23-alloc-jfr`, **`P23-alloc-asprof`**, `P24-cpu`·`P24-wall`, `P25-timeline`, **`P26-jfr-views-excerpt`**, **`P27-jfr-toggle-run3`**(`run1`~`run5`), `P27-jfr-fresh-jvm-run1/2`, `P27-nmt-pairs`, **`S03-alloc-report`**, 그림 `images/ch09-flame-graph.png` | `InlinedHotSpot` | 69.6 대 44.2%. 99.85 → 9.86%. 98.9 대 84.3% |
| 10 | `P04a`, **`P28-index-footprint-25`**·`-27`(단위 환산), **`P29-primitive-collections-25`**·`-27`, **`P30-value-class-boxing-25`**·`-27`·`-25-no-ea`, `P31a-no-dedup`, `P31b-dedup`, 점수판 1.0·1.1 | `domain/…/index/PackedScan`, `CompactParcel`; `labs-kotlin/…/Numbers.kt`, `IdFields.kt` | 754 → 131 B, 143.9 → 24.9 MB |
| 11 | **`P06a`**·**`P06b`**, **`P15-rare-escape-no-way-back`**, **`P32a/b/c-pipelines-*`**(+`run2`), **`P33a-lambdas`**(+`-no-ea`), **`P33b-shared-functions`**(+`run2`), **`P34-presized-map`**, 점수판 1.1·1.2(`P35-*`는 두 번째 증인), `S04-request-bytes-1.0`·`-1.2`(+`run2`) | `eta/…/ListEtaEstimator.kt`, `LeanEtaEstimator.kt`; `labs-kotlin/…/Pipelines.kt`, `Conveniences.kt`; `domain/…/page/ConcatPageRenderer`(일부) | 67,410 → 6,633 B. 122 → 75 MB/s. 17,200 of 23,855 B |
| 12 | **`P36a-day-replay-1.2`**, `P36b-…-window-only`, `P36c-…-1.3`, `P36d-no-explicit-gc`, **`P37-histograms`**(마지막 블록), **`P38-mat`**, **`P39a-old-objects-g1`**, `P39b-…-zgc`, `P39c-live-zgc`, `P07c`(나이), **`S05-day-replay-1.2`**·`-1.3`·`-1.2-256m`, **`S05-mat`**, `S06-heapdump` | `domain/…/index/DeliveredWindow`; `service/…/Releases.viewsByParcel/viewsByHub`; `spring-app/…/CourierLinks.kt`, `PageViews.kt`, `CacheConfiguration.kt` | 146.3 / 80.5 / 5.9 MB. 65.8, 60.1 MB. 149, 86, 60 MB |
| 13 | **`P40a-reload-1.3`**, **`P40b-reload-1.4`**, **`P40c-loaders-1.3`**·`-1.4`, **`P40d-mat-loader`**, **`P41a-deflater-1.3`**, `P41b-deflater-1.4`, **`P41c-nativemem-1.3`**, `P41d`, `P41e-…-64k-blocks`, **`S07a-reload-1.3`**·`S07b-…-virtual`·`S07c-reload-1.4`, `S07a-mat-loader`, `S07-bytes-1.3`·`-virtual`·`-1.4` | `courier-plugin/…/RoadrunnerAdapter`, `TidyRoadrunnerAdapter`; `domain/…/manifest/ManifestArchiver`(+`Closing…`의 첫 줄) | 1,000 대 0 로더. 881 / 880 / 850 / 149 MB. 37 / 1 / 1 |
| 14 | `P42-goal-{200,20,5}ms`(+`run2`), **`P42-busy-index-2g-run3`**(+나머지 둘), `P42-busy-index`(512 MB, +`run2`), `P43-region-8m`, `P43-streaming`(각 +`run2`), `P44-*` 16개, `P08`, `P13` | `domain/…/manifest/BufferedManifestExporter`, `StreamingManifestExporter` | 아래 14장 절의 표 셋 |
| 15 | **`P45-ergonomics`**, `P46a-percentage-80`, **`P46a-killed-1.0`**, `P46a-killed-1.5-pretouch`, `P46a-two-arenas-1.0/1.5`, `P46b-pod-budget`, **`P46b-two-arenas`**, `P47-*` 16개, `P49-pod-1.0`(+`run2`), `S01-*`, **`S08a-timeline`**, `S08a-spring-1.5-in-C`, `S08c-…-in-C-two-arenas`, **`S08d-…-in-640m-two-arenas`**, `P48a-30rps-1.6`(녹화를 잃은 실행) | 없음(설정이 코드다) | 459 → 347 MB. 475 of 512. 441/446 대 416/418 |
| 16 | **`P48a-incident-1.6`**(+`run2`), **`P48b-incident-1.6`**(+`run2`), **`P48c-incident-1.7`**(+`run2`), **`P48d-histogram-1.6`**, `out/P48a-incident-1.6/recording.jfr`·`gc.log`, **`S09-incident-1.6`**(+`run2`), `S09-incident-1.7`, 점수판 전체, `P49-pod-1.0`·`-1.7`(+`run2`, `run3`), `P19c`, `P09a` | `domain/…/label/SoftDirectLabelCache`, `WeighedLabelCache` | 423 = 423. 1,677개. 583/585 → 514/515 → 35/44 ms |

싣지 않는 캡처: `P01-scoreboard-1.0`, `P35-*`의 숫자, `P48a-30rps-*`(15장의 한 문장 말고는), `S09-100rps-*`, `S04-plain-*`·`S04-spring-*`(할당률 나누기. 방법의 실패를 말하는 한 문장만), `S08b-spring-1.5-in-CS`(이름과 달리 옛 CS인 768 MB, 변수 없음).

### 여러 장이 다루는 사실

같은 숫자가 두 장에 나오면 아래 값을 글자 그대로 쓴다.

| 사실 (공통 값) | 주 담당 | 다른 장 |
|---|---|---|
| 점수판 | 1(1.0 열과 읽는 법), 16(전체) | 3은 126 MB/s, 7은 RSS 615 MB, 10·11은 자기 열 |
| 객체 크기·헤더·COH | 2 | 10은 결과만, 11은 B/op 차이만 |
| 색인 143.9 MB, 754 B, 6.9%, 객체 28개 | 2 | 1은 예측만, 5는 "144 MB live set", 10은 출발점으로 |
| 32 GB와 compressed oops, ZGC는 항상 끔 | 2 | 5(live set 144 → 192 MB)·14는 한 문장 |
| TLAB, 할당률 계산 | 3 | 9·11은 전제로 |
| 요청당 바이트(P06): 67,410 / 6,633 B, manifest 4,856,008 B(약 4.6 MB) | 3(1.0), 11(1.2) | 14는 manifest가 할당률의 거의 절반이라는 결과를 부른다 |
| live set, 힙 여유와 GC CPU의 곡선 | 4 | 14·15는 P08을 가리킴 |
| soft/weak/phantom reference, cleaner | 4 | 7·13·16은 결과만 |
| G1 주기, humongous 경계, evacuation failure | 5 | 14는 진단과 처방만, 15·16은 이름만 |
| ZGC의 기제와 allocation stall | 5 | 14는 선택 기준만 |
| escape analysis | 6 | 3은 "나중에 본다" 한 문장, 11은 P15 결과 |
| safepoint | 6 | 9는 bias, 14는 로그 |
| reserved/committed/resident, NMT 읽기 | 7 | 13은 NMT의 사각, 15는 예산 |
| malloc arena(55개, 109~111 MB)와 huge page | 7이 "NMT가 못 보는 것"으로 보인다. 원인과 처방은 15 | 13은 순서와 단편화 구별. 7·13은 `MALLOC_ARENA_MAX`의 결정을 15로 넘긴다 |
| direct buffer 한도에서 1,677개, 오류 문장 | 7 | 16은 같은 수를 다시 만난다 |
| virtual thread의 힙 비용 | 7 | 12·16은 언급만. 13은 S07 결과. 동시성 설명은 하지 않는다 |
| coordinated omission | 8 | 14·16은 전제로 |
| Spring판의 소개 | 1 | 다른 장은 다시 소개하지 않고 판 이름만 말한다 |
| 프레임워크의 힙 밖 비용(S01) | 7 | 15는 예산으로 쓴다 |
| 카디널리티 누수(Micrometer #4629) | 12 | 다른 장은 언급하지 않음 |
| `heapdump`와 덤프의 비밀 | 12 | 15는 볼륨 권한 한 문장 |
| 바이트 순위 대 횟수 순위 | 9 | 11 |
| Allegro 사례(플래그 먼저) | 14 | 1·12는 언급하지 않음 |
| "What fraction is your data?" | 2 | 10은 P04의 수를 다시 부를 뿐 |
| NMT·JFR 비용 | 9 | 7은 "Chapter 9에서 잰다", 15는 결정과 예산 자리만 |
| `OldObjectSample`과 ZGC(25.0.4+) | 12 | 14는 ZGC의 값으로 한 문장 |
| 기본 GC 1792 MB 규칙, 27의 변화 | 15 | 5는 "기본값은 상황에 따른다" 한 문장 |
| JDK 27로 올릴 때 안 뜨는 플래그 | 14 | 부록 A에 표 |
| Netflix·Morling 사례 | 14 | 5는 언급하지 않음 |
| 1.0을 C 설정에 넣은 결과(정지 217/120번, evacuation failure 20/28번, heap after GC 173/194 of 256 MB) | 15 | 16은 1.7과 견줄 때 같은 값 |

### Kodewerk 주제 대조 (범위 확인용)

| 주제 | 장 |
|---|---|
| Memory to CPU / 힙 할당 / 높은 churn / 프로파일러의 문제 / live set 줄이기 | 1 / 3 / 9·11 / 9 / 2·10 |
| Managed·unmanaged memory / 모니터링 / generational counts / dominators / class loader·Metaspace | 4·7 / 12 / 12(이름은 쓰지 않고 "나이 분포"로) / 12 / 13 |
| 수집기와 단계 / 참조 처리 / 수집기 고르기·목표 / 컨테이너 / GC 로그 / OutOfMemoryError | 4·5 / 4 / 14 / 15 / 4·5·14 / 7·12·13·15 |
| 구조화된 진단 / latency·throughput / 정확도·정밀도·해상도·편향 / 벤치마크 / HotSpot 최적화 / 프로파일링 / JMX | 1·16 / 1·8 / 8 / 8 / 6 / 9 / 3(`ThreadMXBean`)·12(`MemoryPoolMXBean`) |

CMS는 5장에서 "removed in JDK 14" 한 문장, RMI distributed GC는 14장 각주 한 줄. IPC는 자료가 없어 1장에서 "a stalled core still looks busy"까지만 말한다.

### 저술 묶음 제안 (병렬 4명)

| 묶음 | 장 | 합계 | 먼저 읽을 실행 기록 |
|---|---|---|---|
| A | 1~4 | 8,700 words | `runs-A.md`(P02~P09), 점수판 |
| B | 5~8 | 9,950 words | `runs-A.md`(P10~P13), `runs-B.md`, `runs-S.md`(S01, S02) |
| C | 9~12 | 11,150 words | `runs-C.md`, `runs-D.md`, `runs-E.md`(P36~P39), `runs-S.md`(S03~S06) |
| D | 13~16 | 9,200 words | `runs-E.md`(P40, P41), `runs-F.md`, `runs-S.md`(S01, S07~S09), `runs-A.md`(P08, P13) |

fact-checker는 두 장씩 끊는다. 저술가들은 평균 7% 짧게 쓰는 경향이 있으니 목표는 아래쪽이 아니라 위쪽 끝에 맞춘다.

## 챕터 목록

각 장의 **문장 함정**은 실행 기록이 "틀리기 쉽다"고 적은 것 가운데 이 장의 문장에 바로 걸리는 것이다. 저술가와 fact-checker가 함께 본다.

### 1장. How Memory Shapes Performance
- **핵심 질문:** 서비스가 느리거나 비싸다고 할 때, 그 시간과 돈은 어디에 쓰이고 있는가?
- **주요 내용:**
  - Waybill 1.0을 물려받는다. 점수판의 1.0 열을 표 하나에 놓고 네 가지 질문으로 묶는다: 사용자가 얼마나 기다렸나(all p99와 page p50·p99), 일을 얼마나 시켰나(allocation rate, CPU), 힙에 무엇이 남고 얼마나 멈췄나(heap after GC, pauses), 청구서는 얼마인가(RSS 615 MB, `-Xmx`는 512 MB). 이 표가 16장에서 다시 나온다
  - 왜 latency가 두 줄인가: manifest가 요청의 1%라 전체 p99는 벼랑 끝에 있다. 두세 문장
  - 숫자는 나쁘지 않다. page p99 0.71 ms인 서비스가 왜 메모리 두 배를 달라는 티켓을 받았는가. 이 어긋남이 책을 끌고 간다: 이 서비스의 문제는 느린 것이 아니라 비싼 것과 오래 두면 자라는 것이다(원인은 말하지 않는다)
  - Waybill에는 두 판이 있다: 짧은 문단 하나. 평범한 판에서 원리를 보고, Spring Boot edition은 프레임워크가 화면이나 결정을 바꿀 때만 나온다. 같은 도메인 코드, 같은 릴리스 번호
  - latency, throughput, footprint: 셋을 한꺼번에 좋게 할 수 없는 때가 많고, 어느 것을 원하는지가 먼저다
  - 메모리에서 CPU까지: P02. 평균 접근 시간의 식 하나([P 1])와 캐시 라인. 멈춰 기다리는 코어도 바빠 보인다
  - the diagnostic loop 다섯 단계. 플래그부터 만지는 습관이 왜 비싼지는 한 문장으로만 말한다(Allegro 사례는 14장 몫)
- **독자가 얻는 것:** "느리다"를 네 가지 질문으로 바꾸고, 플래그보다 먼저 볼 것을 안다.
- **전제·인계:** (없음) → Waybill 도메인과 두 판의 이름, 점수판과 두 latency 행, latency/throughput/footprint, 캐시 라인, the diagnostic loop. live set과 정지는 이름만 쓰고 4장에 맡긴다
- **캡처:** 점수판 1.0(`P49-scoreboard-1.0-run3`), P02
- **문장 함정:**
  - "느린 서비스"라고 소개하지 않는다. 16장의 결론(전체 p99.9는 움직이지 않았다)과 부딪친다
  - 4 ns는 DRAM 접근 시간이 아니다. 읽기끼리 의존하지 않아 여러 개가 함께 진행된다. TLB 실패도 섞여 있고 나눠 보지 않았다
  - 이 맥의 캐시 라인은 128바이트라 한 줄에 `long` 16개다. 64바이트로 단정하지 않는다
- **주요 근거:** [P 1], [C 논쟁 I], [K](구조화된 진단 한 문장)
- **그림:** Figure 1. the diagnostic loop (TB)
- **오프닝 기법:** 상황 가정 (다른 팀이 만든 서비스와 "메모리를 두 배로 달라"는 티켓을 함께 넘겨받는다)
- **클로징 기법:** 예측 남기기 — 200,000개 소포가 힙에서 차지할 크기를 독자가 먼저 적어 보게 한다
- **스캐폴드 유형:** 개념 도입형
- **예상 분량:** 1,900 words

### 2장. Object Layout and the Size of Data
- **핵심 질문:** 52바이트짜리 데이터가 왜 힙에서 754바이트가 되는가?
- **주요 내용:**
  - 객체의 해부: mark word, class pointer, 필드, 정렬. P03 a의 `Scan` 한 개를 줄마다 읽는다
  - 참조의 크기: compressed oops가 32 GB까지인 이유. 힙을 32 GB 조금 위로 올리는 것이 손해일 수 있다. ZGC는 쓰지 않는다. P03 d: 꺼지면 `Scan` 24 → 40 B, `Object[10]` 56 → 96 B
  - compact object headers: 줄어드는 객체(`Long` 24 → 16, 빈 `HashMap` 48 → 40, node 32 → 24)와 그대로인 객체(`Scan`, `Instant`, `Integer`, `String`, `ArrayList`). 그래서 소포 색인 전체로는 143.9 → 139.3 MB, 3.2%뿐이다. 25는 opt-in. JEP 519의 수치는 "in one setting"으로
  - `String`과 배열, 컬렉션의 뼈대: `ArrayList`의 여유 칸, `HashMap`의 node와 table, 빈 컬렉션
  - P04: 소포 하나를 끝까지 더한다. 754 B의 명세(B): `String` 여섯 개 144 + 그 `byte[]` 152, `Instant` 120, `Scan` 120, `Object[10]` 56, 빈 `HashMap` 48, map node 32, `NaiveParcel` 32, `ArrayList` 24, `Integer` 16, 표의 몫 10.5. Mitchell & Sevitsky의 질문 "what fraction is your data?"와 그들의 6% 사례(2007년, 32비트)
- **독자가 얻는 것:** 클래스 정의를 보고 크기를 어림하고, JOL로 확인하고, 데이터의 비율을 계산한다.
- **전제·인계:** 1장의 Waybill, 캐시 라인 → 헤더·정렬·shallow size, compressed oops, compact object headers, "data fraction" 52 B / 754 B(6.9%), MB = 1024² 선언, JOL(ZGC에서는 쓰지 않는다)
- **캡처:** P03, P04
- **문장 함정:**
  - `Scan`은 COH로 줄지 않는다: 12 + 12 = 24, 8 + 12 = 20을 24로 채운다. "모든 객체가 4바이트씩 준다"고 쓰지 않는다
  - scan은 3~7개, 평균 5개다. 소포 하나(scan 5개)의 그래프는 744 B, 754 B는 전체 평균이다. 캡처의 1,120 B에는 빈 색인과 `ScanType` 상수가 들어 있다
  - map의 키와 `trackingId`는 같은 `String`이다. 두 번 세지 않는다. 허브 코드는 scan마다 자기 `String`을 갖는다(텍스트 줄을 해석해 만들기 때문)
  - `String` 24 B는 `byte[]`를 뺀 크기다
  - 27의 JOL 출력에 나오는 "(Lilliput)"은 compact headers의 프로젝트 이름이다. 지우거나 한 번 밝힌다
- **주요 근거:** [W 4], [W 5], [P 3], 레퍼런스 1.2 표 [L], JEP 450·519·534
- **JDK 27 상자:** 헤더가 기본 8바이트. 이 색인에서는 754 → 730 B, 데이터 7.1%
- **그림:** Figure 1. 소포 하나의 객체 그래프 (TB, 줄마다 3개 이하)
- **오프닝 기법:** 충격적 수치 (1장에서 적어 둔 예측과 143.9 MB, 그중 데이터는 6.9%)
- **클로징 기법:** 연습 과제 — 자기 서비스에서 가장 많은 엔티티 하나를 JOL로 재 보기
- **스캐폴드 유형:** 개념 도입형
- **예상 분량:** 2,500 words

### 3장. How the JVM Allocates Objects
- **핵심 질문:** `new`는 싸다고 하는데, 그러면 할당을 왜 신경 쓰는가?
- **주요 내용:**
  - eden과 TLAB: 스레드마다 자기 조각에서 포인터를 민다. P05(몇 ns 대 약 65 ns)와 `gc+tlab` 로그: 조각 3,470 KB, eden 하나에 refill 51번, waste 0.0%. `Scan` 약 148,000개에 한 번만 빠른 길을 벗어난다
  - 숨은 비용 세 가지: 0으로 채우기, 캐시를 밀어내기, 수집을 앞당기기. Shipilëv와 Pepperdine이 서로 다른 것을 센다는 점을 의견으로 병기
  - allocation rate를 로그 두 줄에서 계산하기. 점수판 1.0의 로그에서: `12.395s … 356M->196M`, `13.695s … 357M->196M` → (357 − 196) MB / 1.300 s = **124 MB/s**. 30초 전체로는 126
  - 요청당 바이트로 바꾸기(P06, `ThreadMXBean`): 페이지 67,410 B, 그중 ETA 62,280 B(92%). 초당 800 페이지 + 190 scan + 10 manifest로 다시 곱하면 98 MB/s. 로그의 126과의 차이는 프로그램이 빼놓은 것(HTTP 서버, 보관 작업)이다
  - 놀라운 줄: 요청의 1%인 manifest가 이 계산의 47%를 만든다. 한 요청이 약 4.6 MB. **드문 요청이 할당률을 정할 수 있다**
  - 수명이 크기보다 중요하다: churn의 정의. 풀링하지 말라는 조언과 이유는 여기서 짧게
- **독자가 얻는 것:** GC 로그에서 할당률을 구하고 "요청 하나가 몇 KB를 만드는가"를 말한다.
- **전제·인계:** 2장의 크기 → eden, TLAB, allocation rate, bytes per request, churn, 할당률 계산법, "ETA는 페이지의 92%, manifest는 서비스의 거의 절반". JIT가 할당을 없앨 수 있다는 것은 6장으로 넘긴다
- **캡처:** P05, P06, 점수판 1.0의 `gc.log`
- **문장 함정:**
  - "1.0의 할당은 대부분 ETA"는 **페이지**에만 맞다. 서비스 전체에는 틀리다
  - TLAB 있는 쪽은 1.6~5.1 ns로 흔들린다. "a few nanoseconds against about 65". 배수를 내지 않는다
  - `-XX:-UseTLAB`은 스레드끼리의 경합이 아니라 객체마다 VM을 부르는 느린 길 전체를 잰다. 스레드는 하나다. 65 ns의 대부분이 그 호출이라는 것은 추측이다
  - `P05c`의 시간은 쓰지 않는다(trace 켜짐)
  - 부분의 합이 "page, all of it"과 똑같지 않다. 부분은 고정된 소포 하나로 재고, 전체에는 카운터 이름이 더 있다
  - 로그 줄의 `(Concurrent Start) (G1 Humongous Allocation)`은 이 장에서 지우거나 "Chapter 5 reads the rest of this line"으로 넘긴다
- **주요 근거:** [W 3], [K] 2023-11-11, [C 논쟁 D], 레퍼런스 0.5의 미해결 4(prefetch)
- **그림:** Figure 1. 할당 경로: TLAB → 새 TLAB → eden 직접 → 수집 (TB)
- **오프닝 기법:** 정의 뒤집기 (흔히 `new`는 메모리를 "찾는" 일이라고 한다. 대개는 포인터를 미는 일이다)
- **클로징 기법:** 열린 질문 — eden이 가득 찼을 때, 무엇이 살아 있는지 누가 아는가?
- **스캐폴드 유형:** 개념 도입형
- **예상 분량:** 1,800 words

### 4장. How Garbage Collection Works
- **핵심 질문:** 수집기는 무엇을 하고, 그 값은 무엇이 정하는가?
- **주요 내용:**
  - 쓰레기를 찾는 것이 아니라 산 것을 찾는다: GC root, 도달 가능성, 복사. 비용은 죽은 양이 아니라 산 양에 붙는다. **이 절의 증거는 P07 a의 두 줄이다**: 같은 eden 68 MB를 비우는데, 색인을 싣는 중(GC 5, 91M->27M)은 9.663 ms, 페이지를 그리는 중(GC 38, 220M->152M)은 0.252 ms. 힙에는 뒤쪽이 훨씬 많이 들어 있다
  - 세대: "Young objects die young"(Ungar 1984)과 두 survivor. **증거는 실제 서비스(P07 c)다**: eden 약 139 MB에서 첫 수집을 넘기는 것은 0.15~0.55 MB. 그 뒤로는 아무것도 죽지 않는다(GC 48의 age 3 = GC 49의 age 4 = 149,512 B). 곡선이 아니라 두 무리다: 요청 하나를 위한 것과 영원히 두는 것. 수집마다 약 155 KB가 old로 넘어간다. "we'll come back to this in Chapter 12"
  - 끝의 full GC: 183M->152M, 117 ms. live set 전부를 만지기 때문이다
  - old → young 참조와 카드 테이블, 쓰기 장벽: 필드에 저장하는 일에도 값이 있다
  - live set과 여유: P08의 표 여섯 줄. "GC CPU usage, over time, varies inversely with heap size"(JEP 546). Hertz & Berger의 숫자는 조건과 함께 모양에만. `-Xms = -Xmx`로 재는 이유
  - 약한 참조 네 가지와 cleaner. soft reference(P09): 기본값에서는 여유 힙 1 MB마다 1초를 버티므로 짧은 실행에서는 아무것도 지워지지 않다가, 천장에 닿자 full GC(`511M->2M`) 한 번에 전부 사라진다. 톱니 모양 캐시. 권하지 않는 이유가 이것이다. 정책을 10으로 낮추면(P09 c) 여유 힙이 100 MB일 때 약 1초로, 규칙이 눈에 보인다. 지역 변수에 `null`을 넣지 않아도 되는 이유
- **독자가 얻는 것:** 간단한 GC 로그를 읽고, 힙을 키우면 무엇이 좋아지는지 예측한다.
- **전제·인계:** 3장의 eden·할당률 → GC root, reachable, live set, young/old, promotion, write barrier, headroom과 GC CPU, soft/weak/phantom reference와 cleaner, GC 로그 한 줄 읽기
- **캡처:** P07, P08, P09
- **문장 함정:**
  - "나이가 들수록 완만히 준다"는 우리 로그와 다르다. P07 b의 age 2 감소는 우리가 넣은 느린 클라이언트 2,000개가 만든 것이라 **표 읽는 법에만** 쓰고 세대 가설의 증거로 쓰지 않는다
  - soft reference가 "압박이 아니라 시간으로 지워진다"고만 쓰지 않는다. P09 a에서는 압박(가득 찬 힙)으로 지워졌다. 규칙은 "시간과 여유 힙, 그리고 `OutOfMemoryError` 전에는 전부"
  - 정책 0이 "바로 비운다"는 뜻이 아니다. 3,400~8,500개가 남았다. 수집이 그 참조를 볼 때까지 산다
  - P08에서 수집 **횟수**는 단조롭지 않다(1.5배에서 99, 2배에서 127). 2배 아래는 거의 전부 full GC라서다. 횟수와 종류를 함께 말한다. 그 표의 "GC CPU"에는 JIT가 섞여 있다
  - P08의 급한 절벽은 1/여유 곡선보다 가파르다. Parallel의 old가 힙의 3분의 2라 2배 아래에서는 빠듯하다는 것은 우리의 읽기다
  - `-Xmx256m`인데 로그가 247M이라 하는 것은 survivor 하나를 세지 않기 때문이다. `Allocation Failure`는 오류가 아니라 young 수집의 보통 이유다
- **주요 근거:** [P 7], [P 8], [P 12](0.2 B 조건), [W 1], [W 6], [W 9], JEP 546 [V], [C 휴리스틱 11]
- **그림:** Figure 1. 객체의 일생: eden → survivor → old (TB)
- **오프닝 기법:** 수사적 질문 (쓰레기 수집기는 왜 쓰레기를 한 번도 보지 않는가?)
- **클로징 기법:** 한 문장 원칙 — live set을 줄이거나, 여유를 주거나, 덜 만들거나. 손잡이는 셋뿐이다
- **스캐폴드 유형:** 개념 도입형
- **예상 분량:** 2,500 words

### 5장. G1, ZGC, and the Other Collectors
- **핵심 질문:** 같은 일을 수집기마다 어떻게 나누고, 그 값을 어디서 치르는가?
- **주요 내용:**
  - 세 가지 질문으로 비교한다: 언제 멈추나, 무엇을 동시에 하나, 장벽에 얼마를 내나. Serial과 Parallel은 4장의 그림 그대로
  - 로그의 시작 줄에서 확인할 것(점수판 1.0): `Using G1`, `Heap Region Size: 1M`, `Parallel Workers: 9`, `Concurrent Workers: 2`. 기본값은 버전과 기계에 따라 다르다
  - G1: region, young-only와 mixed, remembered set, SATB. **P10 c의 여덟 줄(GC 31~35)**을 단계마다. 색인을 계속 갈아 끼우는 프로그램을 **768 MB 힙**에서 돌린 것이라고 본문에 밝힌다(서비스의 512 MB가 아니다). old region이 417 → 260 → 187 → 168로 줄다가 보통의 young 수집에서 176으로 다시 는다. 정지 목표는 비용 모델에 넣는 목표다
  - evacuation failure: 같은 프로그램을 512 MB에서 돌리면 mixed 수집 넷이 모두 `(Evacuation Failure: Allocation)`을 달고 나온다. young이 힙의 약 95%까지 차서 살아남은 것을 옮길 자리가 모자란 것이다(우리의 읽기). full GC로 이어지지는 않았다
  - humongous object: 절반 초과, 연속 region, P11. 1바이트 더 크면 배열 20개가 region 20개를 통째로 차지한다. 그리고 1.0의 정지 26번이 전부 `G1 Humongous Allocation`이었다는 사실. 원인은 14장
  - ZGC: 색 있는 포인터와 읽기 장벽, 항상 세대형(24+). P12의 표로 정지와 CPU를 나란히. compressed oops가 없어 같은 데이터의 live set이 144 → 192 MB(2장의 `Scan` 40 B). P13으로 allocation stall. Shenandoah는 두세 문장, SATB는 이름과 한 문장
- **측정값 표 (P10 a / P12 a, 같은 일, 512 MB, 45초):** 멈춘 시간 합 558 / 12 ms · 가장 긴 정지 21.4 / 0.27 ms · 작업 스레드 밖 CPU 4.05 / 5.30 s · allocation stall – / 0
- **측정값 표 (P13, 스레드 열 개가 초당 수 GB를 할당):** 힙이 ZGC live set(192 MB)의 1.3 / 1.5 / 2 / 4배일 때 stall 11,346 / 4,386 / 1,500 / 181번, 걸린 시간 7.0 / 5.5 / 5.0 / 4.5 s
- **독자가 얻는 것:** G1과 ZGC 로그에서 단계를 알아보고, 무엇을 얻고 무엇을 냈는지 말한다.
- **전제·인계:** 4장의 live set·장벽·young/old → region, mixed collection, remembered set, concurrent marking, humongous object, evacuation failure, load barrier, allocation stall. 고르는 법과 튜닝은 14장
- **캡처:** P10, P11, P12, P13, 점수판 1.0의 로그 앞줄
- **문장 함정:**
  - 힙이 셋이다. 로그 발췌는 768 MB(P10 c), G1 대 ZGC 표는 512 MB(P10 a·P12 a), stall은 배수. 섞지 않는다
  - "ZGC는 힙이 빠듯할 때만 stall한다"고 쓰지 않는다. 우리 급한 할당에서는 4배에서도 났고, 드물어졌을 뿐이다. stall에는 빠듯한 힙과 높은 할당률이 함께 필요하다. Waybill의 할당률(126 MB/s)과는 자릿수가 다르다고 밝힌다
  - ZGC가 CPU를 "더 쓴다"는 "a little more"까지. 두 쌍에서 31%와 3%로 갈렸다. 이 수치에는 JIT가 들어 있다
  - ZGC 로그의 `0.409s`는 정지가 아니라 동시 수집의 길이다. 정지 합 12 ms는 safepoint 로그에서 온다. ZGC의 `Pause` 줄만 더하면 2.2 ms. 두 수집기를 같은 출처로 비교한다
  - "mixed 수집만 old를 되찾는다"고 쓰지 않는다. GC(31)과 GC(33)에서도 줄었고 이유를 쫓지 않았다
  - `slowest batch 140.7 ms`는 정지가 아니며 설명하지 못했다. 싣지 않는다
- **주요 근거:** [W 1], [W 6], [W 7], [W 8], [P 9], JEP 439·475·490·521, 레퍼런스 1.5. 직접 인용 2개 이하
- **JDK 27 상자:** G1의 새 쓰기 장벽(JDK 26의 JEP 522, 수치는 JEP에 귀속)
- **그림:** Figure 1. G1 주기 (TB) / Figure 2. ZGC가 멈추는 때와 함께 도는 때 (TB)
- **오프닝 기법:** 앞 장 콜백 (세 손잡이를 다 돌렸는데도 정지가 길다면, 정지 안에서 하던 일을 밖으로 옮길 수 있을까)
- **클로징 기법:** 비교표로 매듭 — 수집기 다섯, 열 셋(멈춤 / 동시 / 장벽)
- **스캐폴드 유형:** 비교 대조형
- **예상 분량:** 2,700 words

### 6장. The JIT Compiler and Warm-Up
- **핵심 질문:** 방금 띄운 서비스와 한 시간 돈 서비스는 왜 다른 프로그램처럼 구는가?
- **주요 내용:**
  - 계층 컴파일: 인터프리터 → C1 → C2, 호출과 루프 횟수, 큐. P16의 `PrintCompilation` 아홉 줄을 읽는다. "10,000번"은 옛이야기
  - 인라이닝이 다른 최적화의 문을 연다. 크기 한계와 구현 타입 수
  - escape analysis와 scalar replacement: P14. 분기 합류는 이제 문제가 아니다(그 최적화를 끄면 24 B가 돌아온다). `int[64]`는 0, `int[65]`는 280 B
  - 드물게 새는 경로: P15. **가장 강한 증거는 한 JVM의 네 바퀴다**: 무거운 소포 0개 → 0.00, 백만에 하나 → 23.39, 다시 0개 → 24.00, 24.00 B/call. 1·3·4번째 바퀴는 똑같은 일을 했다. 벤치마크에서는 0이던 메서드가 운영에서 할당하는 이유
  - 프로파일에 건 내기와 deoptimization(P16의 `uncommon trap`), safepoint와 time to safepoint(정의까지만)
  - 워밍업과 AOT 캐시: **두 판의 대비가 논점이다.** 본류(클래스 약 2,000개)는 시작이 빨라지지 않았다. 시작의 거의 전부가 scan 1,000,000개를 해석해 색인에 넣는 일이라서다(소포를 1,000개로 줄이면 약 140 → 102~124 ms로 차이가 보인다). 대신 처음 수백 요청이 빨라졌다. Spring Boot edition(S02, 클래스 약 11,300개)은 시작이 약 0.7 s 짧아졌다. 캐시는 클래스 로딩·링킹·프로파일을 훈련 실행으로 옮기므로, 옮길 것이 많은 만큼 값을 한다. 푼 배치와 훈련 실행이 필요하다는 조건까지. JEP 483의 PetClinic 수치는 한 문장이거나 뺀다
- **측정값 표 (캐시 없음 / 있음, 두 실행씩):**

  | | 시작 → 첫 응답, ms | 201~400번째 요청 p50, µs | 1,801~2,000번째, µs | 캐시 파일 |
  |---|---|---|---|---|
  | 본류 | 1,229·1,143 / 1,209·1,211 | 449·421 / 255·303 | 188·194 / 177·188 | 19.8 MB |
  | Spring판 | 2,613·2,601 / 1,846·1,903 | 588·583 / 398·426 | 253·266 / 222·228 | 76 MB |
- **독자가 얻는 것:** 첫 요청들이 느린 이유를 설명하고, "JIT가 없애 주겠지"를 언제 믿을지 판단한다.
- **전제·인계:** 3장의 할당, 5장의 장벽 → tiered compilation, inlining, escape analysis, scalar replacement, deoptimization, safepoint, warm-up, AOT cache, 컴파일된 코드가 쌓이는 code cache(이름만)
- **캡처:** P14, P15, P16, P17, S02
- **문장 함정:**
  - JMH의 `≈ 10⁻⁵ B/op`는 작은 객체가 아니라 하네스의 잡음이다
  - P15에서 실제로 샌 객체는 1억 번에 약 95개다. 바이트는 나머지 호출이 만든다. "for ever"라고 쓰지 않는다. 두 바퀴를 봤을 뿐이다. 백만에 하나인 행은 "about 24"
  - `made not entrant`는 두 뜻으로 나온다. `not used`(tier 4로 바뀌어 물러난 tier 3)는 정상이고 `uncommon trap`이 진 내기다. 마지막 두 단어는 25가 찍는다
  - 다시 컴파일할 때 `pageLength`는 곧장 tier 4로 갔다. 그림을 "deoptimize → 해석 → C1 → C2"의 고리로 그리지 않는다
  - deoptimization의 비용은 이 실행에서 보이지 않는다(52·60 대 56 ms). 주장하지 않는다
  - "캐시가 없는" 쪽도 JDK의 기본 CDS 아카이브는 쓴다. "nothing"과의 비교가 아니다
  - Spring판의 줄어든 비율(28%)을 "what AOT does for Spring Boot"로 쓰지 않는다. 시작에 소포 적재가 들어 있다. 두 판은 ms로 견준다
- **주요 근거:** [W 14], [W 15], [W 16], [W 18], [P 5], [P 6], [P 21], 레퍼런스 1.3 [L]
- **JDK 27 상자:** AOT 캐시의 객체 캐싱이 모든 GC에서(26의 JEP 516). ZGC 사용자에게 의미가 있다
- **그림:** Figure 1. 메서드 하나의 여정: 해석 → C1 → C2, 내기에 지면 인터프리터로 물러났다가 다시 컴파일 (TB)
- **오프닝 기법:** 실패 장면 (배포할 때마다 처음 잠깐 동안만 타임아웃이 쏟아지고, 조사하려고 붙으면 이미 멀쩡하다. 우리 실행에서 곡선이 내려오는 데는 요청 2,000개면 됐으니 "몇 분"이라고 못 박지 않는다)
- **클로징 기법:** 주의 하나 — B/op 0은 약속이 아니라 관찰이다
- **스캐폴드 유형:** 개념 도입형
- **예상 분량:** 2,650 words

### 7장. Memory Outside the Heap
- **핵심 질문:** `-Xmx512m`인 프로세스가 왜 그보다 훨씬 많은 메모리를 쓰는가?
- **주요 내용:**
  - reserved, committed, resident: 세 숫자가 답하는 질문이 다르다. P18: 예약 2,024.3 MB, committed 601.5 MB, RSS 721 MB. 예약의 절반은 class space 1 GB이고 그중 0.5 MB만 committed다. NMT 발췌를 항목마다 읽는다
  - **reserved > committed > resident가 아니다**: RSS가 committed보다 120 MB 크다. 도구가 다르면 순서도 규칙이 아니다. NMT는 프로세스 전체를 보지 못한다
  - 항목별 주인: Metaspace(class loader 단위로 산다), code cache, 스레드 스택(54개, 예약 107.8 MB에 committed 5.2 MB), GC 구조(47.1 MB), direct buffer
  - direct buffer의 수명: P19 a·b·c. 힙의 작은 객체가 죽어야 풀리고, 한도에 닿으면 JDK가 `System.gc()`를 부른다. b는 아무도 죽은 버퍼를 거두지 않아서, c는 살아 있는 버퍼를 거둘 수 없어서 같은 오류로 끝난다. 40,000바이트짜리 1,677개에서. `Arena`(java.lang.foreign)는 수명을 코드로 정한다
  - Spring Boot edition 옆에 놓기(S01): 같은 힙, 같은 부하, 다른 표. 클래스 다섯에서 여섯 배, 스레드 두 배. NMT 약 95 MB와 RSS 약 150 MB가 더 들고 전부 힙 밖이라 힙 그래프에는 안 보인다. 두 판을 한 표로 싣는다
  - virtual thread의 스택은 힙에 있다. 한 문단, 숫자는 레퍼런스의 원리까지
  - NMT가 못 보는 것: 라이브러리의 `malloc`과 할당기. P18의 `smaps`에서 glibc malloc arena 55개가 111 MB. 이 크기는 우리 Docker VM에 묶인 것이라고 밝히고 원인과 결정은 15장으로 넘긴다. 예산식의 첫 모양
- **측정값 표 (S01, MB committed, 본류 / Spring판):** 힙 512 / 512 · Metaspace와 class 5.3 / 48.7 · Code 14.5 / 39.8 · GC 47 / 48 · Thread 5.1 / 11.6 · Symbol 1.7 / 9.8 · Arena chunk 3.3 / 10.0 · NMT 자신 0.8 / 4.3 · Shared class space 13.7 / 13.7 · **합 606 / 702** · 클래스 2,001 / 11,284 · 스레드 53 / 104 · **RSS 716 / 870** · 그중 malloc arena 109 / 162
- **독자가 얻는 것:** 프로세스 메모리를 항목으로 나누고, 어느 항목이 자랐는지 두 시점을 비교한다.
- **전제·인계:** 4장의 cleaner, 6장의 code cache가 필요한 이유 → reserved/committed/resident, NMT 읽는 법과 baseline 비교, Metaspace와 class loader의 관계, direct buffer 한도와 `System.gc()`, malloc arena(이름과 111 MB), 예산식, 프레임워크의 힙 밖 비용. 진단 사례는 13장, 컨테이너 한도와 `MALLOC_ARENA_MAX`는 15장
- **캡처:** P18, P19, S01
- **문장 함정:**
  - 120 MB의 차이를 "보통의 JVM 오버헤드"로 쓰지 않는다. macOS의 같은 실행(점수판)에서는 RSS 615, committed 617 MB였다
  - P18과 S01의 본류는 다른 실행이다(721 대 716 MB. S01은 보관 작업을 껐다). reserved 대 committed는 P18로, 두 판의 비교는 S01로만 하고 섞지 않는다. 비슷한 표를 둘 싣지 않는다
  - 클래스가 "열 배"라고 쓰지 않는다. Code 줄은 두 실행에서 9 MB 다르니 MB 단위로 단정하지 않는다
  - Spring판의 heap after GC가 30~40 MB 큰 것은 프레임워크가 아니라 우리의 캐시와 미터다. 12장으로 넘긴다
  - `ExitOnOutOfMemoryError`는 켜져 있었고 아무 일도 하지 않았다. 다만 이 프로그램은 오류를 잡았다. 서버라면 그 요청이나 스레드만 끝난다. 요점은 플래그가 JVM을 끝내지 않았다는 것
  - P19의 full GC 1.4~1.8 ms는 빈 힙이라서다. Waybill에 옮겨 쓰지 않는다
  - malloc arena, NMT의 `Arena Chunk`, `java.lang.foreign.Arena`는 셋 다 다른 것이다. 한 번 구별한다
- **주요 근거:** [W 10], [W 11], [W 12], [W 17], [C 패턴 1], JEP 444·454, 부록 A
- **그림:** Figure 1. 프로세스 메모리의 지도 (TB: 힙 / JVM이 쓰는 네이티브 / NMT가 못 보는 것)
- **오프닝 기법:** 정의 뒤집기 (흔히 `-Xmx`를 JVM의 메모리 한도라고 한다. 힙의 한도일 뿐이다)
- **클로징 기법:** 체크리스트 — 자기 서비스의 `-Xmx`와 RSS의 차이를 설명하는 다섯 줄
- **스캐폴드 유형:** 문제-해결형
- **예상 분량:** 2,300 words

### 8장. Measuring Performance
- **핵심 질문:** 내가 보고 있는 숫자는 사용자가 겪은 일인가?
- **주요 내용:**
  - 평균이 감추는 것: 분포와 백분위(독자가 아는 정의는 짧게). fan-out의 산술(1 − 0.99^100 = 63%)과 Dean & Barroso의 실측
  - coordinated omission: P20 a·b. 5초마다 200 ms씩 서버를 세웠다. 독자가 따라 할 산술: 시간의 4%가 멈춤이니 예정된 요청의 4%가 최대 200 ms를 기다리고, 가장 느린 1%는 약 150 ms 넘게 기다린다. closed loop는 멈춤마다 연결 10개 몫의 표본만 남겨 60 / 23,270 = 0.26%, 그래서 p99에 안 잡힌다. 서버 안 타이머의 같은 맹점. Pepperdine의 글은 논지만 귀속하고 숫자는 쓰지 않는다
  - 정확도·정밀도·해상도·편향: 30 ns보다 짧은 것은 직접 잴 수 없다(Shipilëv 2014, 한 문장). 편향은 반복으로 없어지지 않는다
  - JMH: P20 c·d. **0으로 보이는 벤치마크보다 그럴듯한 숫자가 더 위험하다**: 거리 계산을 버리면 0.34 ns로 빈 메서드와 같아 티가 나지만, 검사 숫자 계산을 버리면 2.88 ns(참값 15.05)로 멀쩡해 보인다. fork 다섯 중 하나가 다른 프로그램이었다(177.6 ns·1,648 B, 나머지 161~166 ns·1,600 B). 그 fork 안에서 반복을 늘려 봐야 틀린 숫자가 굳을 뿐이다. B/op는 ns보다 훨씬 안정적이지만 소스 코드의 상수는 아니다
  - 비교 규칙: 부하·힙·버전을 적는다, 벽시계와 CPU를 함께 적는다, 하네스가 병목인지 먼저 본다
- **측정값 표 (P20, 모든 요청, ms):** closed, 정지 있음: p50 0.47 / p99 **4.23** / p99.9 213.63 / max 220.93 · open, 정지 있음: 0.31 / **165.12** / 208.13 / 218.75 · 정지 없음(대조): closed p99 4.05, open p99 2.52
- **독자가 얻는 것:** 부하 시험과 벤치마크에서 믿을 수 없는 숫자를 골라낸다.
- **전제·인계:** 1장의 latency, 6장의 워밍업 → percentile, open loop / closed loop, coordinated omission, bias, JMH fork와 `-prof gc`, 비교 규칙
- **캡처:** P20
- **문장 함정:**
  - "closed loop hides the pause"라고 쓰지 않는다. p99가 못 본다. p99.9와 max에는 보인다
  - `distanceDropped`는 0이 아니라 `empty`와 견준다
  - JMH가 상수를 "언제나" 접는다고 쓰지 않는다. 기본값에서는 접히지 않았고(13.62), 루프 펼치기 한도를 올리자 0.313이 됐다. 이유는 플래그에서 미룬 것이다
  - "forks can differ"이지 "forks differ"가 아니다. 다른 벤치마크의 다섯 fork는 고르게 나왔다. 48 B의 이유는 확인하지 않았다
  - `page`의 1,600 B는 scan 하나짜리 페이지다. 3장의 `render` 5,029 B와 견주지 않는다
- **주요 근거:** [P 19], [P 20](C 프로그램임을 밝힘), [P 21], [P 24], [P 25], [W 33], [W 37], [C 논쟁 E], [K] 2025-10-13
- **그림:** Figure 1. closed loop와 open loop가 같은 정지를 보는 법 (TB)
- **오프닝 기법:** 상황 가정 (대시보드의 p99는 40 ms인데 고객은 몇 초씩 기다렸다고 한다)
- **클로징 기법:** 규칙 목록 — 책의 나머지가 지킬 측정 규칙 다섯 줄. 우리 점수판이 이 규칙을 어떻게 지키는지(세 바퀴, 다른 순서, 방향만)로 닫는다
- **스캐폴드 유형:** 문제-해결형
- **예상 분량:** 2,300 words

### 9장. Profiling CPU, Time, and Allocation
- **핵심 질문:** 어떤 프로파일이 내 질문에 답하고, 그 답을 얼마나 믿을 수 있는가?
- **주요 내용:**
  - 질문 넷에 프로파일 넷: CPU, wall, allocation, (lock은 한 문장). P24: cpu에서 기다림은 0.2%, wall을 핸들러 스레드로 좁히면 84.3%. 완전히 뒤집힌다
  - JFR로 시작하기: `JFR.start`, `jfr view` 세 화면(P26). `default`와 `profile`, 상시 녹화
  - async-profiler와 flame graph 읽기: 1.0의 실제 flame graph(Figure 2)에서 가장 넓은 탑이 ETA(44%)이고 그 위는 거의 다 정렬이다. x축은 시간이 아니다: P25에서 정렬 → 파싱 → 정렬 순서로 돌렸는데 정렬은 상자 하나이고 파싱이 왼쪽에 선다(알파벳 순)
  - 두 도구가 같은 메서드를 다른 크기로 말한다(P21): JFR 69.6%, asprof 44.2%. `jfr view hot-methods`의 100%는 **Java 코드를 돌리던 표본**이고, async-profiler의 100%는 GC·JIT·커널까지 든 프로세스 전체다. 순서는 믿고 비율은 분모를 물은 뒤에 읽는다. 고쳐서 돌려받을 CPU를 70%로 기대하지 않는다
  - 할당 프로파일은 바이트에 답한다: P23. 개수 순위와 바이트 순위가 정확히 반대다. 횟수가 문제일 때 놓치는 것. 바이트를 객체 크기로 나누면 개수가 나온다(2장)
  - 깊은 스택에서 내 코드 찾기: Spring Boot edition의 할당 프로파일(S03). 바이트가 가장 많은 스택이 61프레임(Tomcat 24, Spring 20)이고 우리 것은 57~60번째 네 줄이다. 첫 `waybill` 프레임으로 세면 ETA 45%, manifest 38%, 우리 프레임 없음 11%. **화면은 프레임워크가 채우지만 바이트는 우리가 만든다.** `-I`로 거르기와 거르기가 숨기는 것(내 코드가 시킨 프레임워크의 할당은 남고, 요청 바깥의 것은 사라진다)
  - 프로파일러의 문제: safepoint bias(JEP 518도 없앴다고 하지 않는다), 인라인된 코드의 귀속과 `DebugNonSafepoints`(P22: 끄면 호출자 99.85%, 켜면 인라인된 메서드 89.52%), 서로 다른 답(Mytkowicz 2010, Burchell 2023·2025)
  - 상시 관측의 값: P27. **실패한 설계가 이야기다.** JFR을 켜고 시작한 JVM과 끄고 시작한 JVM을 견주면 켠 쪽이 매번 빨랐다. 이벤트를 하나도 켜지 않아도 그랬다. 이유는 모른다. 8장의 bias를 우리가 직접 만난 셈이다. 그래서 돌고 있는 JVM 하나에서 켰다 껐다: 중앙값 약 0.5%, 끈 구간끼리의 차이와 같은 크기. Oracle의 "less than 1%"와 어긋나지 않는다(증명은 아니다). NMT는 켜고 시작해야만 하니 이 방법을 쓸 수 없고, 우리는 비용을 보이지도 없다고 하지도 못했다. Oracle의 "5% -10%"와 apangin의 반론은 귀속
- **독자가 얻는 것:** 증상에 맞는 프로파일을 뜨고, 비싼 결정은 두 번째 도구로 확인한다.
- **전제·인계:** 3장의 할당률, 6장의 인라이닝·safepoint, 8장의 bias → JFR/asprof의 명령, flame graph 읽기, 분모를 묻는 습관, 바이트 순위와 횟수 순위, "actionable" 검증(예측한 만큼 빨라졌는가)
- **캡처:** P21, P22, P23, P24, P25, P26, P27, S03
- **문장 함정:**
  - "70% of the CPU"라고 쓰지 않는다. "70% of the samples taken in Java code"
  - macOS에서 asprof `cpu`는 `itimer`이고 문서가 시스템 호출 쪽으로 치우친다고 말한다. 두 실행이 44%와 29%였다. 소수점 대신 "between about 30 and 45 percent"로 쓰고, 왜 그렇게 갈렸는지는 모른다고 한다. Figure 2의 44%는 그 그림의 값이라고만 말한다
  - 거르지 않은 wall 프로파일은 75%가 "아무 일도 안 하는 JVM 스레드"다. 캡처가 찍은 값이 그것이다. 84.3%는 `-t`로 나눈 핸들러 스레드만의 값
  - 기다림 80 ms는 `Thread.sleep`이 대신한 택배사 호출이라고 밝힌다
  - P26의 녹화는 JVM 시작부터라 적재와 워밍업이 들어 있다. 정지 58번 174 ms를 점수판의 26번과 나란히 놓지 않는다. 할당 순위는 위 셋만(아래 줄은 실행마다 10배씩 바뀐다)
  - P22는 효과를 보이려고 만든 프로그램이다. "without the flag JFR is 90% wrong"이라고 쓰지 않는다
  - asprof `alloc`의 `samples` 열은 객체 수가 아니다(바이트 / 524,288)
  - 켜고 시작한 JVM이 빨랐다는 관찰을 "JFR makes programs faster"로 쓰지 않고, 그 실행으로 JFR의 비용을 말하지도 않는다
- **주요 근거:** [P 22], [P 23], [P 23b], [W 34], [W 35], [W 36], JEP 509·518, 부록 B, [C 논쟁 F], 레퍼런스 4-C(NMT·JFR 비용), [C 휴리스틱 12·14]
- **그림:** Figure 1. 증상에서 프로파일 고르기 (TB) / Figure 2. 1.0의 flame graph, `![…](images/ch09-flame-graph.png)`(슬러그 폴더 기준 경로). 캡션에 다시 그린 것이라고 밝힌다: 배관 프레임과 0.4% 미만은 뺐고 폭은 실제 표본 수(719). 대체 텍스트: "Flame graph of Waybill 1.0. The widest tower, 44 percent of the samples, is ListEtaEstimator.estimate, and nearly all of it is sorting."
- **오프닝 기법:** 인용·일화 (프로파일러 넷에게 가장 뜨거운 메서드를 물었더니 합의한 것은 일곱 프로그램 중 셋이었다, 2010)
- **클로징 기법:** 다음 일의 단서 — 1.0의 증거 두 장이 가리키는 곳: 힙에 남은 색인(다음 장)과 정렬 탑이 된 ETA(그다음 장)
- **스캐폴드 유형:** 비교 대조형
- **예상 분량:** 2,800 words

### 10장. Writing Memory-Efficient Java and Kotlin
- **핵심 질문:** 같은 데이터를 더 적은 객체로 담으려면 무엇부터 고치는가?
- **주요 내용:**
  - live set을 줄이면 왜 두 번 이득인가(4장의 곡선). 큰 것부터: `GC.class_histogram`을 읽고 고를 대상을 정한다
  - P28의 여섯 단계(아래 표): 같은 문자열 나눠 쓰기, 빈 컬렉션 만들지 않기, 크기 맞추기, 작은 값 객체 접기, scan을 `long` 하나로, 전용 맵. **첫 단계 한 줄이 가장 많이 돌려준다**(소포당 240 B). 리스트 크기 맞추기는 16 B뿐이다. 1~4단계는 읽는 코드를 바꾸지 않고, 5·6단계는 `PackedScan`과 id 해석이 필요하다. 어디서 멈출지
  - 값도 있다: 압축한 색인은 읽을 때마다 `Scan`과 `Instant`를 새로 만든다(P06의 조회 212 → 540 B)
  - Kotlin의 자리 비용: `List<Int>` 20 B, `IntArray` 4 B(P29). 작은 값(-128~127)만 담으면 `List<Int>`도 4 B라 작은 수로 한 시험이 비용을 숨긴다. `value class`가 박싱되는 때(P30): nullable, `List`의 원소, 인터페이스. **`?`가 언제나 박싱하지는 않는다**: `String`을 감싼 value class는 nullable이어도 참조 그대로다. 제네릭 호출은 바이트코드에서는 박싱하지만 여기서는 JIT가 없앴다. `data class`는 헤더를 없애 주지 않는다
  - 플래그로 얻을 수 있는 것: string deduplication(P31, 한 문단. 754 → 635 B, 코드로 나눠 쓰면 515 B, 정확히 절반), compact object headers(754 → 730 B). 코드 수정과 견준다
  - 결과: 점수판 1.0 → 1.1. heap after GC 200 → 57 MB, 할당률은 126 → 122로 거의 그대로인데 정지는 26 → 9번, 68.4 → 39.8 ms. **live set이 작아지니 같은 할당에도 덜 멈춘다.** RSS는 615 → 570뿐이다. `-Xms512m`이 힙을 붙들고 있어서이고, 돈이 되는 것은 15장이다
  - 자동 교체의 경고: Chameleon에서 PMD가 6배 느려진 예([P 4], 두 문장). 자주 쓰는 길의 접근 비용도 본다
- **측정값 표 (P28, JDK 25, MB = 1024². 이 표가 정본):**

  | 단계 (앞 단계를 모두 포함) | B/parcel | 돌려받은 B | MB | 객체/소포 | 데이터 |
  |---|---|---|---|---|---|
  | `NaiveIndex` | 754 | | 143.9 | 28 | 7% |
  | 1 share the hub strings | 515 | 240 | 98.1 | 18 | 10% |
  | 2 no empty notes map | 467 | 48 | 89.0 | 17 | 11% |
  | 3 list for 4 scans, not 10 | 451 | 16 | 85.9 | 17 | 12% |
  | 4 no `Instant`, no `Integer` | 355 | 96 | 67.6 | 11 | 15% |
  | 5 a scan is one `long` | 198 | 157 | 37.7 | 5 | 26% |
  | 6 `long` keys: `CompactIndex` | 131 | 67 | 24.9 | 2 | 40% |

  JDK 27의 B/parcel: 730 / 491 / 451 / 433 / 297 / 190 / 131, MB: 139.3 / 93.6 / 85.9 / 82.6 / 56.6 / 36.2 / 24.9. 돌려받은 B는 반올림하기 전의 차이라 첫 줄이 240이다(754 − 515가 아니라 캡처의 값). MB는 같은 프로그램의 총 바이트(25: 150,897,464 … 26,144,920)를 1,048,576으로 나눈 값이다.
- **독자가 얻는 것:** 오래 사는 자료구조의 표현을 바꾸고, 돌려받은 바이트를 증명한다. 릴리스 1.1.
- **전제·인계:** 2장의 크기와 data fraction, 4장의 live set, 8장의 B/op → 히스토그램 읽기, `CompactIndex`(131 B/parcel), boxing이 일어나는 자리, value class 규칙
- **캡처:** P04, P28, P29, P30, P31, 점수판 1.0·1.1
- **문장 함정:**
  - 단계는 누적이다. 한 단계가 돌려주는 양은 순서에 따라 다르다
  - 점수판의 143 MB 감소와 색인의 119 MB 감소는 다른 것을 잰다(점수판 절). 둘을 같다고 하지 않는다
  - P31의 힙은 2 GB다. JOL이 걸어 다닐 자리가 필요해서다. 로그의 `K`는 1,024 B
  - P29는 1,000부터 시작하는 값으로 쟀다. 20 B는 `Integer` 캐시 밖의 값일 때다
  - `ParcelId`는 인터페이스를 구현하지 않는다. 그 행은 `HubKey`(`IdFields.kt`)다
- **주요 근거:** [P 3], [P 4], [W 19], [W 20], [W-A2], JetBrains COH [W 24](같은 `-Xmx`면 RSS는 그대로)
- **JDK 27 상자:** `NaiveIndex`는 24 B(3%) 줄고 `CompactIndex`는 131 B 그대로다. 헤더가 적을수록 플래그가 줄 것도 적다
- **그림:** Figure 1. 소포 하나의 전과 후 (TB)
- **오프닝 기법:** 상황 가정 (배송량이 두 배가 되면 파드도 두 배로 사야 하는가?)
- **클로징 기법:** 멈출 곳의 기준 — 다음 단계가 돌려줄 MB가 코드 리뷰의 한 시간 값을 하는가
- **스캐폴드 유형:** 문제-해결형
- **예상 분량:** 2,700 words

### 11장. Reducing Allocation
- **핵심 질문:** 금방 죽는 객체를 언제, 어떻게 줄이는가? 그리고 언제 그냥 두는가?
- **주요 내용:**
  - 고칠 만한 때: GC CPU, 정지 횟수, 캐시. 먼저 요청당 바이트에 예산을 세운다. 신경 쓸 필요 없는 할당률도 있다
  - ETA 경로: `ListEtaEstimator`에서 `LeanEtaEstimator`로. 할당 프로파일(P23의 교훈) → **예측** → 수정 → 요청당 바이트. 예측을 산술로 보인다: 페이지가 67,410 → 6,633 B가 되면 초당 800 페이지 × 60,777 B = 약 46 MB/s가 줄어야 한다. 점수판: 122 → 75, **47 MB/s**
  - Kotlin 컬렉션: P32. 원소가 이미 객체인 `List<Int>`에서 합계까지라면 Sequence가 List의 35,064 B를 104 B로 줄인다(n = 1,000). 그러나 (1) `sorted`를 넣으면 Sequence가 **더** 할당한다(49,473 대 42,337 B). (2) `IntArray`에서 시작하면(우리 ETA가 그렇다) 원소마다 박싱해 16,096 B. (3) 벤치마크는 Sequence에게 후하다(P33 b): 혼자 쓰면 0 B, 다른 람다가 같은 라이브러리 코드를 거치면 1,696 B에 시간도 List와 같아진다. 관용적인 답은 인라인되는 `sumOf { }`이고 0 B다
  - 람다와 편의 기능: P33. `inline`은 확실히 0, 저장하는 캡처 람다는 16 B, `vararg`에는 `*`를 붙이든 이름으로 넘기든 416 B 복사. 복사를 피하려면 함수가 `IntArray`를 받아야 한다
  - 렌더러: `Optional`·문자열 이어 붙이기(5,029 → 2,000 B). 맵 크기 지정(P34): `new HashMap<>(1_000)`은 1,000개를 담으면서 한 번 더 커진다. `HashMap.newHashMap(1_000)`. 17%까지만 준다. P15를 다시 떠올린다: 오류 경로로 새는 객체 하나 때문에 그 뒤의 모든 호출이 할당한다
  - 바닥값: Spring Boot edition의 페이지 하나(S04). 1.0에서는 86,514 B 중 약 5분의 1, 1.2에서는 23,855 B 중 약 17,200 B(72%)가 프레임워크다. **페이지에서는** 여기가 멈출 곳이다. 본류의 바닥도 0이 아니다: JDK의 HTTP 서버가 페이지마다 약 12 KB. **서비스에서는 아직 아니다**: 남은 75 MB/s의 대부분이 manifest 열 개이고, 그것은 14장의 일이다
  - 결과(점수판 1.1 → 1.2). 좋아진 것: 할당률 122 → 75(약 38%), 정지 9 → 5번·39.8 → 12.9 ms, CPU 7.4 → 5.1 s, page p50 0.37 → 0.28, page p99.9 2.85 → 1.02 ms. 그대로인 것: 전체 p99.9(5.26 → 5.47), heap after GC. **나빠진 것: RSS 570 → 607 MB**(다섯 쌍 모두 같은 방향, 이유는 보지 않았다). 아낀 CPU 2.3 s 가운데 정지에서 준 것은 0.16 s뿐이다. 나머지는 요청이 더 이상 하지 않는 일이다. 할당을 줄여 얻는 것의 대부분은 GC가 아니라 그 일 자체다
  - 풀링의 반대와 예외, Pepperdine의 로깅 사례(저자의 보고로)
- **독자가 얻는 것:** 할당 프로파일에서 시작해 요청당 바이트로 끝나는 개선을 한 바퀴 돈다. 릴리스 1.2.
- **전제·인계:** 3장의 요청당 바이트, 6장의 escape analysis, 9장의 할당 프로파일, 10장의 boxing → 할당 예산, 프레임워크의 바닥값, Sequence/List/루프 선택 기준, 풀링 판단, "남은 할당은 manifest"
- **캡처:** P06, P15, P23, P32, P33, P34, 점수판 1.1·1.2, S04
- **문장 함정:**
  - 할당률이 "크게" 줄었다고 쓰지 않는다. 약 38%이고 이유(손대지 않은 manifest)를 함께 말한다
  - "Sequence는 작고 거의 일정하다"는 원소가 이미 객체이고 `sorted`가 없고 호출 지점이 한 가지 람다만 볼 때의 이야기다
  - 함수에 바로 넘긴 람다가 컴파일 뒤에도 할당하게 만들지는 못했다. "공유 고차 함수는 할당한다"고 쓰지 않는다. EA를 끈 실행만 1,600 B를 보여 준다(람다가 아니라 원소 박싱)
  - 할당 바이트는 값으로, ns는 순서로만. 루프 ≤ Sequence < List(합계), `IntArray` 정렬이 가장 빠르다. `sorted`에서는 Sequence가 더 할당하면서도 느리지 않았다: 바이트와 시간은 따로 논다
  - P06(같은 프로세스 안)과 S04(HTTP를 거쳐 JMX로)는 다른 측정이다. 6,633과 18,838은 같은 페이지의 서로 다른 경계다. 두 표를 한 표로 합치지 않는다
  - "프레임워크가 X바이트 들고 없으면 0"이라고 쓰지 않는다. scan 요청은 Spring판이 오히려 적다(13,629 대 27,614 B)
  - 1.2의 GC 원인이 `G1 Humongous Allocation`으로 바뀐다. "Chapter 14"로 넘긴다
  - page p99.9가 절반이 된 것은 이 노트북에서 다섯 쌍이 같은 방향이었다는 데까지
- **주요 근거:** [P 22](HashMap 사례는 HotSpot 1.6 조건과 함께), [W 19], [W 36], [K] 2023-11-11, [C 논쟁 D·H], [C 휴리스틱 7]. 2020년 커뮤니티 벤치마크(Sequence가 느림)와는 방향이 다르니 합쳐 말하지 않는다
- **JDK 27 상자:** 같은 코드의 B/op가 줄어드는 객체(P15의 24 → 16 B)
- **그림:** 없음 (표 두 개: Kotlin 파이프라인 B/op, 요청당 바이트 전후)
- **오프닝 기법:** 충격적 수치 (정수 두 개를 답하려고 62,280바이트를 만든다, P06)
- **클로징 기법:** 하지 않을 일의 목록 — 이번에 고치지 않은 할당과 그 이유(manifest는 14장, 색인 조회 540 B, 프레임워크의 바닥)
- **스캐폴드 유형:** 문제-해결형
- **예상 분량:** 2,550 words

### 12장. Finding Memory Leaks in the Heap
- **핵심 질문:** 힙이 늘고 있을 때, 누수인지 어떻게 알고 무엇이 붙들고 있는지 어떻게 찾는가?
- **주요 내용:**
  - 누수의 정의와 증거: 안정된 부하에서 GC **뒤** 점유가 오른다. P36: 날마다 12~21 MB, 열흘 뒤 146.3 MB. 256 MB 힙이라면 약 17일이다(계산). `MemoryPoolMXBean.getCollectionUsage()`를 지표로. "GC 뒤"여야 하는 이유: 강제 GC 없이 돌리면 2일째부터 107, 86, 74, 136, 118 … MB로 출렁인다. 2일째와 4일째만 견주면 줄고 있다고 읽는다(P36 d). 오르지만 누수가 아닌 것들
  - OOM 메시지 읽기: 어느 메모리인가를 메시지가 말해 준다(표, 힙 밖은 13장)
  - 렌즈 하나, 증가: 히스토그램 두 장의 차이(P37). 3일째에서 9일째까지 여섯 클래스가 정확히 300,000개씩 늘었다. 6일 × 50,000개. 그런데 맨 위는 `[J`와 `[B`라 주인을 말해 주지 않는다. 그래서 다음 렌즈가 필요하다
  - 렌즈 둘, 나이: 얼마나 오래 살아남았나. 덤프의 소포를 접수 날짜로 세면(P38) 1일부터 9일까지 날마다 50,000개. 줄지 않는 날짜가 있다. 4장의 평평한 나이 표가 여기서 뜻을 얻는다
  - 렌즈 셋, dominator: retained size와 GC root까지의 경로(P38). MAT를 배치로 돌리면 `Counters` 65.8 MB, `CompactIndex` 60.1 MB. **조회 한 번을 기억하는 데 153 B, 소포와 scan 다섯 개에 140 B**: 아무도 의심하지 않던 쪽이 더 크다. OTel 메인테이너의 네 질문
  - 덤프 없이: JFR `OldObjectSample`(P39). 녹화를 하나 켜 두고 덤프할 때 `path-to-gc-roots=true`를 주면 된다. 미리 알 필요가 없다. 옵션 없이는 235개 중 경로 0, 있으면 235개 모두. ZGC에서는 25.0.4부터 이벤트가 없다. asprof `--live`
  - 고치기와 다시 재기: 배달 창을 고쳐도 선은 아직 오른다(10일째 80.5 MB, 하루 약 7.5 MB). 두 번째 누수(소포별 카운터)까지 고치면 5.9 MB에서 평평하다. 개수 상한과 바이트 상한. **"이 두 누수는 사라졌다"까지만 말한다**
  - Spring에서 누수가 띠는 모양(S05, `###` 하나): `@Cacheable` 한 줄이 만든 상한 없는 맵과 id를 태그로 단 미터. 하루 약 33 MB씩 는다. 9일째 `SimpleMeterRegistry` 149 MB, `ConcurrentMapCacheManager` 86 MB, `CompactIndex` 60 MB. 코드 리뷰에서 컬렉션이 보이지 않던 둘이 전체의 5분의 4다. **dominator 트리에서는 오히려 찾기 쉽다**: 셋이 맨 위에 나란히 있다. 싱글턴을 붙든 `DefaultListableBeanFactory`는 2 MB뿐이다. 빈은 주입된 곳에서도 가리키므로 아무도 혼자 지배하지 않는다(레퍼런스 2.3의 MAT 인용). 잃는 것은 "어느 빈이 쓰는가"이고 그것은 GC root 경로가 답한다. `jvm.gc.live.data.size`를 지표로
  - 덤프는 자격 증명이다(S06): `grep` 하나로 API 키가 나온다. Actuator `heapdump`는 노출 목록에 넣어도 404다. 접근까지 따로 열어야 한다. `-redact=BASIC`과 원래 이름이 든 `.map` 파일
- **독자가 얻는 것:** 누수를 숫자로 확정하고, 붙드는 필드 이름까지 간다. 릴리스 1.3.
- **전제·인계:** 4장의 live set·root·soft reference, 9장의 JFR, 10장의 히스토그램 → 세 렌즈, retained size, dominator, OOM 메시지 표, 힙 덤프 절차, 캐시와 태그의 상한 규칙
- **캡처:** P36, P37, P38, P39, P07 c(나이 표), S05, S06
- **문장 함정:**
  - **1.3이 "no growth"라고 쓰지 않는다.** `HubLedger`는 어느 릴리스에서도 비워지지 않는다. 재생 프로그램이 그것을 거치지 않아서 평평한 것이다. "these two leaks are gone"
  - 날마다 같은 폭으로 는다고 쓰지 않는다. 2·4·8일째는 해시 표가 두 배가 되는 날이라 더 크다(load factor에서 미룬 것)
  - `getCollectionUsage()`는 old를 다룬 수집이 있어야 채워진다. 강제 GC 없는 실행에서는 여드레 동안 0.0이었다. 경보는 0을 견뎌야 한다. 풀 이름은 수집기마다 다르다
  - 140 B는 450,000개일 때, 10장의 131 B는 200,000개일 때다. 표가 덜 차고 더 차는 차이다. 둘 다 맞다
  - MAT은 bytes로 찍는다: 68,994,400 → 65.8 MB, 156,611,416 → 149 MB. 덤프 크기는 169 MB
  - MAT의 suspects는 용의자를 **하나**만 댄다(스레드 `main`). 두 누수는 한 층 아래다. 배치 질의는 `-limit` 없이는 500행에서 멈춘다. 옵션은 보고서 이름 앞에
  - `GC.class_histogram`은 full GC를 먼저 돌린다. 서비스를 멈춘다. `jdk.internal.vm.FillerElement` 줄은 `...`로 지운다
  - S05의 열흘은 **512 MB** 힙이다. 256 MB로는 8일째에 `OutOfMemoryError: Java heap space`로 죽었다. 본류는 256 MB에서 열흘을 버틴다. 한 문장의 가치가 있다
  - `jvm.gc.live.data.size`는 밤마다 강제한 full GC 덕분에 움직였다. G1에서 저절로 얼마나 자주 갱신되는지는 재지 않았다
  - 종료하면서 쓰는 녹화는 경로를 놓칠 수 있다. 도는 중에 덤프한다. `objectAge`는 나이일 뿐 누수의 증거가 아니다
  - 주입된 싱글턴이 dominator 트리의 context 아래 있을 것이라고 쓰지 않는다(첫 계획의 기대였고 틀렸다)
- **주요 근거:** [W 2], [W 21], [P 16], [P 17], [P 18], [C 패턴 3·5·6], [C 논쟁 C](운영 덤프), JDK-8382740 [V], 위 "확인한 Spring 사실"
- **그림:** Figure 1. 누수 진단의 갈래 (TB) / Figure 2. dominator 트리에서 본 1.2의 힙 (TB: `main` → `DayReplay` → `Counters` 65.8 MB · `Release` → `CompactIndex` 60.1 MB)
- **오프닝 기법:** 실패 장면 (열흘에 한 번씩 재시작하던 서비스의 재시작 담당자가 긴 휴가를 갔다)
- **클로징 기법:** 회귀 방지 — 고친 뒤 남길 지표 하나와 경보 조건
- **스캐폴드 유형:** 사례 분석형
- **예상 분량:** 3,100 words

### 13장. Class Loader and Native Memory Leaks
- **핵심 질문:** 힙은 평평한데 프로세스가 계속 자랄 때 어디를 보는가?
- **주요 내용:**
  - 갈래 나누기: 힙 → Metaspace → NMT가 보는 네이티브 → NMT가 못 보는 네이티브. GOV.UK의 순서
  - class loader 누수: P40. 플랫폼 스레드의 `ThreadLocal` 값 하나가 로더와 클래스 전부를 붙든다. 어댑터를 6,000여 번 갈아 끼우자 `OutOfMemoryError: Metaspace`, 내려간 클래스 0개. 가장 좋은 한 줄은 `VM.classloaders`의 `+-- java.net.URLClassLoader (+ 999 more)`. 경로: 로더 ← `LinkSigner` 클래스 ← `ThreadLocalMap$Entry`의 값 ← 스레드. 1.4는 20,000번을 마치고 Metaspace가 9~30 MB 사이를 오간다. 재배포가 없는 서비스에서도 클래스가 느는 경우(런타임 프록시, 스크립트. spring-boot #53194는 Boot 4.2.0의 제보로 귀속)
  - **고친 것은 `remove()`이지 `close()`가 아니다**: 1.4는 둘 다 하지만, 하나씩 따로 해 보면 로더를 닫기만 한 쪽은 같은 자리에서 죽고 값만 지운 쪽은 산다(예제에 없는 확인이라 한 문장으로만, 기록은 `runs-E.md`). 닫는 것은 jar 파일의 핸들을 돌려준다
  - Spring Boot edition의 요청 스레드(S07): Tomcat 스레드는 요청이 끝나도 산다. 1초마다 교체하니 full GC 뒤에도 로더가 26, 32, 37개. 붙든 것은 `http-nio-8080-exec-16`. `remove()`는 부른 스레드의 값만 지운다(chrisvest 인용). virtual thread를 켜면 1개로 준다. 다만 어댑터가 고쳐진 것이 아니라 스레드가 값과 함께 죽는 것이고, 요청마다 약 1,000 B가 더 든다. 1.4의 값은 페이지마다 약 270 B
  - 닫지 않은 `Deflater`: P41. **힙은 34 MB인데 RSS가 881 MB.** 그 사이 GC는 한 번도 없었다. 힙이 조용해서 cleaner가 불리지 않는다. NMT 차이는 -1 MB. `nativemem`이 767.1 MB를 `ManifestArchiver.compress` → `Deflater.<init>` 한 스택으로 가리킨다
  - 이 장에서 가장 쓸모 있는 네 줄(P41): RSS 881 → trim 뒤 880 → full GC 뒤 850 → 다시 trim 뒤 149 MB. 첫 trim이 소용없으니 단편화가 아니라 아직 주인이 있는 메모리다. full GC가 주인을 죽이고, 두 번째 trim이 돌려준다. **자라지만 누수가 아닌 것과 누수를 이 순서로 가른다**
  - 자라지만 누수가 아닌 것: LinkedIn Venice의 glibc 단편화, Presto의 `MALLOC_ARENA_MAX`. arena 상한이 진짜 누수를 가릴 수도 있으니 이 장의 순서를 먼저 밟고, 상한을 둘지는 15장에서 정한다
- **독자가 얻는 것:** RSS가 자랄 때 네 갈래를 차례로 지우고, 소유자를 찾는다. 릴리스 1.4.
- **전제·인계:** 7장의 NMT와 Metaspace, 4장의 cleaner, 12장의 dominator → 힙 밖 누수의 정의, 네 갈래 순서, `nativemem` 프로파일, trim → GC → trim, 할당기 단편화
- **캡처:** P40, P41, S07
- **문장 함정:**
  - **도는 서비스가 `Deflater` 누수를 보인다고 쓰지 않는다.** 힙이 조용해야 샌다. 서비스처럼 자주 수집하면 숨어 있을 것이라 짐작하지만 부하를 걸고 확인하지 않았다. 64 KB 블록으로 압축하면 young 수집 한 번 뒤 RSS가 615 MB에서 멈췄다. 이것은 압축 말고 거의 하는 일이 없는 배치의 병이다
  - 1.4의 로더 수를 "constant"나 "flat"이라 쓰지 않는다. 죽은 로더는 다음 수집까지 쌓인다. "bounded". 로더는 GC 뒤에 센다
  - 64 MB 한도인데 *쓴* 양 약 43 MB에서 죽는다. 한도는 committed 기준이고 로더마다 다 못 채운 조각을 갖는다
  - S07에서 160 MB Metaspace는 멀리 있다. 증거는 오류가 아니라 개수다
  - full GC 뒤의 850 MB는 흔들리는 값이다(786~850). 나머지 세 줄은 1 MB까지 같다
  - NMT의 600 MB에는 거의 건드리지 않은 512 MB 힙이 들어 있다. RSS에서 빼지 말고 **변화**를 견준다
  - trim은 glibc 리눅스에서만. musl은 시험하지 않았다
  - `ThreadLocal`이 붙든 것은 첫 계획의 "버퍼"가 아니라 SHA-256 digest를 든 `LinkSigner`다
- **주요 근거:** [W 10](JDK 11 기준), [W 12], [W 28], [W 29], [W 30], [C 패턴 2·3·4]
- **그림:** Figure 1. RSS가 자랄 때의 네 갈래 (TB)
- **오프닝 기법:** 앞 장 콜백 (12장의 두 누수는 사라졌다. 그런데 이번에는 프로세스가 죽는다)
- **클로징 기법:** 소유권 질문 — 이 바이트를 누가, 언제 놓기로 했는가?
- **스캐폴드 유형:** 사례 분석형
- **예상 분량:** 2,100 words

### 14장. Choosing and Tuning a Garbage Collector
- **핵심 질문:** 코드에서 할 일을 마친 뒤, 수집기와 플래그로 무엇을 더 얻을 수 있는가?
- **주요 내용:** 이 장의 솔직한 답은 **"이 서비스에서는 많지 않다"**이다. 그것이 책의 순서(코드 먼저)를 증명한다. 플래그가 보여 줄 것이 있는 곳에서는 더 급한 프로그램을 쓴다고 밝힌다
  - 목표를 먼저 쓴다: latency, throughput, footprint 중 둘. 물려받은 플래그를 지우고 다시 잰다
  - GC 로그 읽기 순서: `Pause Full`, evacuation failure, humongous, 정지 원인, GC 뒤 점유. 원인 문자열이 무엇을 말하고 무엇을 말하지 않는지
  - humongous: P43(아래 표). 1.4의 정지는 모두 `G1 Humongous Allocation`이 부른다. region을 8 MB로 키우면 원인은 로그에서 사라지지만 할당은 68 MB/s가 남는다(가렸다). 스트리밍은 44 MB/s로 만든다(없앴다). **그런데 정지는 1.4가 가장 짧았다**: G1이 죽은 region 177개를 복사 없이 버렸기 때문이다(`190->13`). 1.5가 준 것은 정지가 아니라 할당 41%와 RSS 약 120 MB다. 원인 문자열이 무섭다고 정지가 비싼 것은 아니다. 릴리스 1.5
  - 정지 목표: P42. 서비스에서는 200이든 20이든 약 2 ms라 보일 것이 없다. 5 ms는 오히려 정지를 세 배 자주, 더 길게 만들었다. 갈아 끼우는 프로그램(5장, 초당 약 500 MB)을 2 GB 힙에서 돌려야 교환이 보인다: 200 → 5 ms에 정지 11 → 90번, 가장 긴 정지 78 → 11 ms, 정지 CPU 2.1 → 3.1 s. 가장 긴 정지는 5 ms 목표의 두 배다. 512 MB에서는 이야기가 뒤집힌다. **힙에 여유를 먼저 주고 그다음에 목표를 말한다.** young 크기를 고정하지 않는 이유
  - 수집기 고르기: P44의 표를 채우는 절차. **채워 보니 latency 열은 순위를 정하지 못한다.** 같은 구성의 두 실행이 p99.9에서 아홉 배까지 다르고, 가장 긴 정지(14.2 ms)보다 p99.9가 훨씬 크다. 흔들리지 않는 두 열, RSS와 GC 스레드의 CPU로 고른다. 할당률 44 MB/s, live set 약 55 MB인 서비스는 어느 수집기에게도 일이 되지 않는다. 그것이 답이다. ZGC가 이긴 곳(Netflix)과 진 곳(Morling의 할당률, 빠듯한 힙). 비세대형 시절 논문의 수치는 조건과 함께. BestGC의 52%를 흐름도에 대한 경고로(한 문장). Netflix와 Morling은 한 문단에 묶는다
  - CPU도 청구서다: 노는 코어가 GC 비용을 감춘다([P 24]). 정지만 비교하지 않는다. `GarbageCollectorMXBean`으로 늘 보기는 한 문장
- **측정값 표 1 (P43, S 설정):**

  | | 1.4 | 1.4 + `G1HeapRegionSize=8m` | 1.5 |
  |---|---|---|---|
  | 정지 원인 | `G1 Humongous Allocation` | `G1 Evacuation Pause` | `G1 Evacuation Pause` |
  | GC 하나에서 humongous region | 190→13 (1 MB씩) | 1→1 (8 MB씩) | 13→13 |
  | 힙의 region 수 | 512 | 64 | 512 |
  | 할당률, MB/s | 75 | 68 | 44 |
  | 30초의 정지, 합 / 가장 긴 것 | 5번, 8.3 / 2.0 ms | 7번, 32.5 / 5.6 ms | 5번, 16.3 / 4.4 ms |
  | RSS, MB | 591 | 479 | 466 |
- **측정값 표 2 (P42, `BusyIndex`, 2 GB, 셋째 바퀴. 목표 200 / 20 / 5 ms):** 약 20초의 정지 11 / 30 / 90번 · 가장 긴 것 78 / 25 / 11 ms · 합 330 / 372 / 452 ms · 정지 CPU 2.1 / 2.5 / 3.1 s
- **측정값 표 3 (P44, 1.5, 두 실행의 범위. latency 열은 "왜 못 쓰는가"를 보이는 데만):**

  | | page p99, ms | 정지, 합 | GC 스레드 CPU, ms/s | RSS, MB |
  |---|---|---|---|---|
  | Serial 256 / 512 | 3.4~8.6 / 3.3~4.1 | 16번, 38~40 / 8번, 27~36 ms | 1.2~1.5 / 1.3~1.6 | 263~264 / 307~325 |
  | Parallel 256 / 512 | 1.1~6.1 / 1.4~9.7 | 14번, 12~22 / 8~9번, 5~16 ms | 1.9~2.0 / 1.3~1.4 | 265~272 / 334~354 |
  | G1 256 / 512 | 1.1~1.5 / 1.6~4.3 | 8번, 19~22 / 4번, 12 ms | 4.9~5.6 / 2.5~3.4 | 326~328 / 449~477 |
  | ZGC 256 / 512 | 1.6~2.5 / 2.9~4.3 | 38~44번, 0.3 / 18~23번, 0.2 ms | 15~18 / 8~19 | 329~364 / 585~586 |
- **독자가 얻는 것:** 목표 하나를 정하고 두세 번의 비교로 수집기와 힙 크기를 고른다. 고를 차이가 없다는 결론도 결론이다.
- **전제·인계:** 4장의 곡선(P08), 5장의 로그와 단계(P11, P13), 8장의 측정 규칙, 11장의 "남은 할당은 manifest" → 튜닝 순서, 원인 문자열 표, 수집기 선택 기준, 릴리스 1.5, JDK를 올리기 전 확인(`java <flags> -version`)
- **캡처:** P42, P43, P44, P08, P11, P13
- **문장 함정:**
  - 수집기의 latency 순위를 말하지 않는다. "ZGC가 이 서비스에서 p99를 낮췄다"도 "Serial이 느리다"도 우리 표에 없다
  - 1.5가 정지를 줄였다고 쓰지 않는다. 합은 8.3 → 16.3 ms로 늘었다(점수판도 10.1 → 18.0)
  - `CPU in pauses`는 ZGC에서 0이다. 일이 정지 밖에 있어서다. GC 스레드의 CPU로 견준다. ZGC는 G1·Serial의 3~10배이지만 코어 하나의 2%가 안 된다
  - 표 1은 이 장만의 짝지은 실행이고 점수판과 RSS가 조금 다르다(466 대 484). 점수판의 1.5를 옆에 놓지 않는다
  - 남은 humongous region 13개가 색인의 배열이라는 것은 크기에서 미룬 추측이다
  - `BusyIndex`의 정지 결과를 "Waybill"의 결과라고 쓰지 않는다. 512 MB에서 결과가 뒤집힌 이유(살아남을 자리)는 우리의 읽기다
- **주요 근거:** [W 1], [W 7], [W 23][V], [W 27], [W 32], [P 13], [P 14], [P 24], [S 4], [C 휴리스틱 1·2·6], [C 패턴 7·9], 레퍼런스 0.1
- **JDK 27 상자:** G1의 GC CPU 목표가 8%에서 4%로(26부터), 시작을 막는 옛 플래그. humongous 회수 범위(26부터)는 본문 한 문장
- **그림:** Figure 1. 튜닝 순서 (TB)
- **오프닝 기법:** 인용·일화 (Allegro의 "This is a common trap"과 거꾸로 간 순서. `[의역]`으로 표시된 부분은 따옴표 없이)
- **클로징 기법:** 결정 기록 — 고른 것, 버린 것, 다시 볼 조건을 세 줄로 남기는 양식. Waybill의 기록: G1, 플래그 없음, live set이나 할당률이 몇 배가 되면 다시 본다
- **스캐폴드 유형:** 비교 대조형
- **예상 분량:** 2,500 words

### 15장. Running the JVM in a Container
- **핵심 질문:** 512 MB와 CPU 두 개를 받은 파드에서 JVM은 무엇을 스스로 정하고, 무엇을 우리가 정해야 하는가?
- **주요 내용:**
  - 기본값이 바뀌는 상자: P45. 25에서는 2 CPU·512 MB가 Serial과 128 MB 힙이다. 1792 MB 경계. 설정한 값이 아니라 잡힌 값을 확인한다(Fargate 5.31 GB, 25.0.3에서 수정)
  - 힙에 80%를 주면(P46 a): **이야기의 순서는 살아남은 실행부터.** 1.5는 40초를 버텼다. 피크 475 of 512 MB. 한도에서 37 MB 떨어져 있었는데 어느 로그에도 그 말이 없다. 같은 설정의 1.0은 부하가 온 첫 1초에 exit 137. `OutOfMemoryError` 0줄, 덤프 0개. 마지막 GC는 `359M->167M(410M)`, 힙의 41%만 찼다고 말한다. Java는 던질 것도 남길 것도 없다. "80 % leaves no room for what the heap graph does not show"
  - 예산을 합으로 짜기: P18과 P46 b의 NMT로 항목마다 한도를 준다. 합은 맞는데 상자는 가득하다: NMT 339 MB, RSS 459, `memory.current` 449. **NMT가 못 보는 111 MB는 malloc arena 55개다.** `MALLOC_ARENA_MAX=2`로 RSS 347, 피크 337 MB. 힙을 줄이지 않고 얻은 100 MB 남짓이다. 정직하게: 스레드가 많고 이 VM의 huge page가 늘 켜져 있는 곱이다. 자기 호스트를 확인하는 법 세 단계. 13장의 순서(누수를 먼저 배제)를 다시 짚는다
  - C 설정의 줄마다 이유. 1.5의 작은 live set이 힙 256 MB를 가능하게 했다. 증거는 같은 C 설정에 1.0을 넣은 실행이다(P49 파드): 살기는 하지만 30초에 정지 217 / 120번, evacuation failure 20 / 28번, heap after GC 173 / 194 of 256 MB. 1.5는 정지 9번, heap after GC 52 MB. **10~12장의 값이 여기서 돈이 된다**
  - CPU 한도: quota만 본다, GC 스레드 수, 스로틀링이 정지를 늘린다. P47로 작은 상자의 Serial 대 G1을 정한다: latency로는 못 가른다. Serial은 두 배 자주 짧게 멈추고 약 22 MB를 아낀다. G1을 둔다. 27의 기본값과 같고, live set이 커져도 놀랄 일이 없다. CPU 1개라면 Serial도 옳은 선택이고, 그 상자에서는 수집기보다 시작할 때의 CPU가 문제였다. Beckwith와 Pepperdine의 엇갈린 주장은 귀속해 병기
  - 같은 예산이 Spring Boot edition에 맞는가(S08): S01의 표에서 어느 줄이 넘칠지 독자가 예측하게 한다. **답은 어느 줄도 아니다.** Metaspace 49 of 96, code cache 21 of 64 MB로 NMT의 줄은 다 들어간다. 그런데 변수 없이는 뜨자마자 512 중 511 MB에 앉아 있다가 첫 부하에 죽었다. 변수를 넣으면 512 MB에서 피크 457 MB로 살지만, 남은 55 MB가 direct buffer 한도 64 MB를 담지 못한다. 그래서 `--memory`만 640 MB로(피크 452 MB). 숫자를 베끼지 말고 절차를 옮긴다(CS 설정)
  - 운영 준비: 로그와 덤프를 둘 볼륨, liveness probe가 죽이는 덤프. 진단도 예산을 쓴다: 빠듯한 상자에서 JFR 녹화를 쓰다가 죽어 녹화를 잃었고, `docker exec`로 띄운 `jcmd`는 같은 cgroup 안의 JVM 하나다
- **측정값 표 (P46 b, 1.5, C의 JVM 플래그. 한도 / 변수 없음 / `MALLOC_ARENA_MAX=2`, MB):** 힙 256 / 256 / 256 · Metaspace 96 / 5.3 / 5.3 · Code 64 / 11.9 / 11.8 · GC 구조 – / 41.5 / 41.5 · 스레드 54개 – / 5.1 / 5.1 · shared class space – / 13.7 / 13.7 · **NMT 합** – / 339 / 339 · malloc arena – / 55개 111 / 2개 5 · **RSS** – / 459 / 347 · **`memory.current` 피크** 512 / 449 / 337
- **측정값 표 (P47, 2 CPU, 1,000/s, 두 실행):** G1 정지 9 / 9번, 합 59 / 74 ms, `memory.current` 441 / 446 MB · Serial 19 / 19번, 44 / 48 ms, 416 / 418 MB (변수 없이 잰 값)
- **독자가 얻는 것:** 파드 한도에서 거꾸로 JVM 설정을 계산하고, 죽었을 때 무엇을 볼지 안다.
- **전제·인계:** 7장의 예산식·resident·malloc arena, 13장의 배제 순서, 14장의 선택과 1.5 → C 설정과 CS 설정, OOMKilled 대 `OutOfMemoryError`, ergonomics 확인 명령, throttling
- **캡처:** P45, P46, P47, P49 파드의 1.0, P08, P18, P27, S01, S08, `P48a-30rps-1.6`
- **문장 함정:**
  - "80%면 언제나 죽는다"고 쓰지 않는다. 1.5는 살았고, 죽은 실행도 arena를 묶으니 한도 9~18 MB 앞에서 살았다. 죽은 실행은 arena 기본값이었다고 밝힌다
  - `AlwaysPreTouch`가 "부족하면 시작할 때 드러나게 한다"고 쓰지 않는다. 힙 몫만 그렇다. 켜고도 부하가 온 뒤에 죽은 실행이 있다(P46a-killed-1.5-pretouch). 부하 없이는 둘 다 잘 떴다
  - 죽은 실행의 latency 행을 싣지 않는다. `no answer: 30,000`은 거절된 연결이다
  - arena 크기를 일반 법칙으로 쓰지 않는다. `madvise` 호스트에서는 대부분 없을 수 있다. arena 80개가 프로세서 10개 × 8이라는 것(quota 2개가 아니라)은 숫자에서 미룬 것이다. 이 변수의 비용은 재지 않았다
  - P47과 S08 a는 변수 없이 돌았다. 그 메모리 값을 C 설정의 값(피크 337)과 나란히 놓지 않는다. 두 수집기의 차이 22 MB만 쓴다
  - 1 CPU 실행의 백분위를 수집기의 성질로 쓰지 않는다. 시작 때의 스로틀링으로 밀린 요청이 섞였다. 쓸 수 있는 것: 스로틀링이 평소 2~7 ms인 정지를 84~89 ms로 늘렸다(초당 4,000 요청)
  - 초기 힙 8 MB는 27만의 것이 아니다. 512 MB 상자에서는 25도 8 MB다. `0 parallel GC threads`는 Serial이 스레드를 두지 않는다는 뜻이다
  - `memory.current`가 한도에 닿는 순간 죽지는 않는다. 5초를 509~511 MB에 앉아 있었다
- **주요 근거:** [W 13], JEP 523 [V], JDK-8370572 [V], [W 30](arena), [C 패턴 1·8], [C 논쟁 A], [C 휴리스틱 3·4·5], [S 3], Proofpoint [V]
- **JDK 27 상자:** 항상 G1, `-Xms`가 없으면 크기와 상관없이 8 MB에서 시작
- **그림:** Figure 1. 512 MB의 예산 (TB: 힙 256 / NMT의 나머지 약 83 / malloc arena / direct buffer 64 / 남는 자리)
- **오프닝 기법:** 실패 장면 (파드가 exit 137로 죽었다. 마지막 GC 로그는 힙이 절반도 차지 않았다고 말한다)
- **클로징 기법:** 완성된 설정 한 벌을 근거 장 번호와 함께 다시 읽기
- **스캐폴드 유형:** 문제-해결형
- **예상 분량:** 2,350 words

### 16장. Diagnosing a Service from End to End
- **핵심 질문:** 원인을 모르는 채로 시작해도 같은 절차로 끝까지 갈 수 있는가?
- **주요 내용:** 정본 실행은 **초당 라벨 30개**(P48, S09)다
  - 사건: 1.6이 나간 뒤 56초쯤은 멀쩡하다. 그다음부터 라벨 요청이 500을 받고, 전체 p99.9가 583 ms로 뛴다. p50은 0.32 ms 그대로다. GC 로그에는 full GC가 줄지어 있다(P48 a). diagnostic loop의 번호를 그대로 밟는다
  - 첫 가설 "힙이 작다"와 그것을 버리게 하는 증거: `Pause Full (System.gc()) 154M->50M(256M) 38.120ms`. 앞도 뒤도 한도에서 멀고, 원인 문자열이 `System.gc()`다. 우리 코드는 부른 적이 없다
  - 유혹적인 처방 `DisableExplicitGC`(P48 b): **첫 계획의 생각보다 더 유혹적이다.** 로그가 깨끗해지고 추적 페이지의 p99.9가 95 → 18 ms로 실제로 좋아진다. 그 정지들은 진짜였으니까. 그런데 오류는 423 그대로이고 전체 p99.9도 514 ms 그대로다. 증거를 지우고 증상을 반만 가리는 수정
  - 부른 사람 찾기: JFR `jdk.SystemGC`의 스택 → `Bits.reserveMemory` → `ByteBuffer.allocateDirect` → `SoftDirectLabelCache.label`. **두 번째 증인**: `jdk.DirectBufferStatistics`가 `count = 1677, memoryUsed = 64.0 MB`를 말한다. 기본 설정에 들어 있고 b에서도 보인다. 히스토그램에서는 `DirectByteBuffer` 1,736개가 111 KB(12위): 64 MB가 힙에서는 0.1 MB로 보인다. 읽을 것은 바이트가 아니라 개수다. 왜 full GC가 풀지 못했나(4장의 soft reference 규칙: 여유 힙 약 200 MB면 약 200초를 버틴다. 계산이고 돌려 보지는 않았다. P19 c와 같은 모양). 왜 `ExitOnOutOfMemoryError`가 조용했나
  - 숫자가 맞물린다: 1,677 × 40,000 = 67,080,000 of 67,108,864 바이트. 2,100개를 청해 1,677개가 들어가고 423개가 실패했다. **실패 하나에 full GC 하나, 정확히.** 실패한 요청은 저마다 0.5초를 기다렸다: `Bits.reserveMemory`가 포기하기 전에 잠을 늘려 가며 다시 해 본다
  - 수정 1.7: 바이트로 제한한 힙 캐시(16 MB). 예측을 먼저 적고 같은 부하로 확인(P48 c): 오류 0, `Pause Full` 0, 전체 p99.9 35 ms, 대신 heap after GC가 50 → 90 MB. 15장의 한도가 OOMKilled를 이름 있는 오류로 바꿔 준 점: `memory.current` 피크 406 / 418 of 512 MB
  - 같은 사건을 Spring Boot edition의 지표로(S09): `jvm.buffer.memory.used{id:direct}`가 초당 1.14 MB씩 곧장 올라 64.0에 붙는다. **힙 패널은 평온한 정도가 아니라 더 좋아 보인다**: full GC가 1초에 26~30번 돌아 80 MB에 납작하다. 힙 경보는 울리지 않는다. 경보 한 줄은 `jvm.gc.pause`의 `cause` = `System.gc()`. 본류와 똑같이 423번 실패한다. 짧은 절이며 진단을 처음부터 되풀이하지 않는다
  - 점수판 1.0 → 1.7과 책의 마무리. **한 일이 줄었고 latency는 조금 줄었다**: 할당률 126 → 44, heap after GC 200 → 53, 정지 합 68.4 → 20.5 ms, CPU 4분의 1에서 3분의 1. page p50 0.35 → 0.30 ms, 전체 p99.9는 5.33 → 5.39로 그대로. 이 서비스는 이 부하에서 느린 적이 없었다. 그러면 무엇을 샀나: 같은 512 MB 파드에서 1.0은 G1이 쉬지 않고 돌며 버티고(정지 217 / 120번, evacuation failure 20 / 28번, heap after GC 173 / 194 of 256 MB) 1.7은 정지 9번, evacuation failure 0, 힙의 5분의 4가 비어 있다. 1.3과 1.7의 값은 40초 점수판에 보이지 않는다. 그 증거는 12장의 열흘과 이 장의 사건이다. 플래그가 준 것과 코드가 준 것. 다음에 볼 것(JDK 28의 예정 항목은 "targeted to JDK 28, due March 2027")
- **측정값 표 (P48, C 설정, 60초, 두 실행. 1.6 / 1.6 + `DisableExplicitGC` / 1.7):** 5xx 423·423 / 423·423 / 0·0 · `Pause Full (System.gc())` 423·423 / 0 / 0 · 정지 합 6.9·7.4 / 0.12·0.10 / 0.07·0.06 s · page p50 0.32·0.26 / 0.29·0.28 / 0.31·0.27 ms · page p99.9 95·114 / 18·27 / 35·44 ms · all p99.9 583·585 / 514·515 / 35·44 ms · label p99 651·691 / 517·523 / 9·8 ms · heap after GC 50 / 64 / 90·93 MB · `memory.current` 피크 406·418 / 405·402 / 359·366 MB. 지면에는 첫 실행만 싣고 "a second run agrees"라고 쓴다
- **측정값 표 (S09, 1.6, 실행 1의 행 0·16·32·48·52·56·60·64·68초):** 캡처의 표를 그대로 자른다. 56초에 힙 77 MB, direct 64.0 MB, 정지 74번, 5xx 25. 68초에 82, 64.0, 393번, 322
- **독자가 얻는 것:** 처음 보는 증상을 다섯 단계로 좁히고, 그럴듯한 처방을 증거로 거절한다.
- **전제·인계:** 1장의 절차와 점수판, 4·7·9·12·15장 전부 → (닫음)
- **캡처:** P48, 점수판, P49 파드, P09, P19, S09
- **문장 함정:**
  - 초당 100 라벨 실행(`S09-100rps-*`, 첫 계획의 부하)의 숫자를 섞지 않는다. 그 부하에서는 서비스 전체가 선다. 양상이 다르다
  - 플래그와 릴리스를 함께 바꾸지 않았다. b는 1.6 + 플래그, c는 플래그 없는 1.7
  - 점수판은 셋째 바퀴의 값만. 1장의 표와 글자까지 같아야 한다
  - 파드 실행에서는 백분위를 쓰지 않는다. 1.7의 한 실행은 CPU 스로틀링이 겹쳐 page p99가 1.3 s였고 무엇이 할당량을 썼는지 모른다. 횟수와 힙만 쓴다
  - 1.0이 파드에서 "죽는다"고 쓰지 않는다. 30초를 살았다. 새고 있으니 오래 두면 나빠지리라는 것은 짐작이다
  - 1.0의 `memory.current`(341 MB)는 1.7(350 MB)보다 크지 않다. 힙을 256 MB로 고정했으니 당연하다. 파드의 절약을 `memory.current`로 말하지 않는다
  - Spring판의 page p99(1,177 / 190 ms)는 두 실행이 크게 다르다. 본류와 견주지 않는다
  - Tomcat은 direct buffer 한도에서 자리를 쓰지 않았다(67,080,000은 40,000의 정확한 배수). 이유를 말하려면 JDK-8344882만 귀속한다
  - 1.7이 "평평하다"가 아니라 "오류 0, `Pause Full` 0"
- **주요 근거:** 우리 실행이 중심. [W 9], [W 11], [C 휴리스틱 8·11], 레퍼런스 4-H(`System.gc()`)
- **그림:** Figure 1. 이 사건에서 지운 갈래와 남은 갈래 (TB)
- **오프닝 기법:** 상황 가정 (금요일 오후 새 릴리스가 나갔고, 이번에는 답을 아는 사람이 없다)
- **클로징 기법:** 닫는 매듭 — 1장의 "메모리를 두 배로" 티켓에 답장을 쓴다. 재료: 두 배가 아니라 512 MB 파드 그대로, heap after GC 52 of 256 MB, 자라던 두 선은 사라졌고, 다음에 자라면 어디를 볼지
- **스캐폴드 유형:** 종합 정리형
- **예상 분량:** 2,250 words

오프닝 분포: 상황 가정 4(1·8·10·16), 실패 장면 3(6·12·15), 수치 2(2·11), 정의 뒤집기 2(3·7), 콜백 2(5·13), 일화 2(9·14), 질문 1(4). 인접 장은 모두 다르다. 허구 장면은 허구로 읽히게 쓰고 실제 사건처럼 귀속하지 않는다.

## 부속 (장 분량 밖)
- **Preface** (약 450 words): 이 책이 답하는 질문, 세 부의 지도, 기준 버전(JDK 25.0.5와 27 상자), 수치를 읽는 법(한 대의 노트북, aarch64. 리눅스 실행은 그 노트북의 Docker VM이고 transparent huge pages가 늘 켜져 있다. 크기와 횟수는 믿고 시간은 방향만), 동시성은 다루지 않는다는 범위, 예제가 두 판이라는 한 문장
- **Appendix A. Flags in This Book** (약 500 words + 표): 책에 나온 플래그만. 25 기본값, 27에서 달라지는 것, 25에서 27로 올릴 때 시작을 막는 플래그. 레퍼런스 0.1과 부록 A에서. `MALLOC_ARENA_MAX`는 JVM 플래그가 아닌 환경 변수로 따로 한 줄
- **Appendix B. Commands and First Evidence** (약 700 words + 표): 증상 → 먼저 볼 증거 → 장. `jcmd`·`jfr`·`asprof`·MAT 명령. Actuator를 쓰는 독자를 위해 증거마다 Micrometer 미터 이름 한 열(있는 것만, `jvm.gc.pause`는 `cause` 태그까지). 레퍼런스 부록 B에서. **캡처에 나온 명령은 캡처의 철자를 쓴다**
- **References**: 실제로 인용한 것만, 읽은 정도와 버전 시점을 함께. 별도 에필로그는 두지 않는다(16장이 닫는다)

## 레퍼런스의 한계와 처리
- 모든 실측이 aarch64다. 크기와 B/op는 값으로, 시간은 모양으로만 쓴다. 이 맥의 캐시 라인은 128바이트이니 64바이트로 단정하지 않는다.
- 측정하는 동안 기계가 완전히 한가하지는 않았다. runs-A의 캡처 대부분은 낮은 우선순위(nice 5)로 돌았고 비교의 두 쪽은 같은 조건이다. 점수판은 조용할 때 돌았다.
- *Patterns of Memory Inefficiency*(ECOOP 2011)를 읽지 못했다. 10장은 [P 3], [P 4]와 P28로 받친다.
- "generational counts"의 정확한 정의를 찾지 못했다. 12장은 "나이 분포"를 우리 방법으로 제시하고 워크숍의 용어라고 쓰지 않는다.
- Kotlin의 할당 수치는 공개 자료가 없어 P29·P30·P32·P33이 책 고유의 근거다. "in our measurement"로 쓴다.
- 실험 제안 중 넣지 않은 것(virtual thread 스택의 힙 비용도 레퍼런스 서술로만 다룬다): 8(참조 저장 265배), 17(overhead limit. 재현하지 않았고 로그 예시도 싣지 않는다), 19(virtual thread 10만), 21(JDK-8355972), 22(false sharing). 사례 귀속이나 JEP 인용으로 충분하거나 동시성 책의 몫이다. 16(glibc arena)은 P46·S08의 증거로 들어왔다.
- 레퍼런스 0.2의 금지 목록은 모든 저술가와 fact-checker가 먼저 읽는다. 특히 Uber 인용 금지, Pepperdine p99 수치 금지, 비세대형 ZGC 수치의 조건.

## 개정 이력
- 2026-12-26: 첫 계획.
- 2026-12-27: 사용자 결정으로 Spring Boot edition을 나란히 추가. 모듈 `spring-app`의 계약, S01~S09, CS 설정, 조언 표 3줄을 더하고 6·7·9·11·12·13·15·16장에 배치, 1장에 소개. 설계 근거에서 "Spring 기각"을 "예제가 둘인 이유"로 바꾸고 기각 대안 4·5를 새로 적음. 분량 37,800 → 39,000 words(5·8·10·14장은 각 100 words 줄임). P01~P49, 기존 시그니처와 모듈 표는 그대로.
- 2026-12-27 (측정 반영): 예제와 모든 실행이 끝나 기대값을 측정값으로 바꿈. 점수판 정본 표(셋째 바퀴), "장별 캡처" 표, 장마다 "문장 함정", "숫자와 단정의 규칙"을 새로 둠. C 설정에 `MALLOC_ARENA_MAX=2`, CS는 `--memory=640m`만 다르게(Metaspace·code cache는 C와 같음). 코드 계약을 실제 이름으로. 주장이 바뀐 장: 4(나이 표, soft reference), 5(stall), 6(AOT 캐시), 9(두 도구의 비율, JFR 비용), 11(38%, Sequence), 12(Spring의 dominator 트리), 14(humongous·정지 목표·수집기 표), 15(80%와 arena), 16(점수판의 결론). 분량 합은 39,000 words 그대로, 15장 +150, 14장 -100, 6장 -50.
