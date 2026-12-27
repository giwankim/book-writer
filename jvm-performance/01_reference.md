# JVM Performance Optimization (Java/Kotlin 백엔드) 레퍼런스

> 합성일 2026-12-26. slug `jvm-performance`, 장르 tech-book, 책 언어 en. 메모는 한국어, 인용은 영어 원문.
> 기준선: **JDK 25 LTS**(GA 2025-09-16, 최신 25.0.5.1). 차이 박스: **JDK 27**(GA 2026-09-15, 최신 27.0.1.1). JDK 28은 미출시다(GA 예정 2027-03-09).
>
> **출처 표기**
> - `[W n]` 웹 원장 `research/web.md`의 자료 n (W-A/B/C/G는 그 절) · `[P n]` 논문 원장 `research/papers.md`의 논문 n · `[C ...]` 커뮤니티 원장 `research/community.md`(패턴/휴리스틱/논쟁) · `[K]` Kodewerk 페이지
> - `[V]` 합성 단계에서 1차 원문을 다시 열어 확인 · `[L]` 로컬 실측. 책에는 "in our measurement"로 쓰고 외부 출처로 돌리지 않는다.
> - `[의역]` 요약 경로로만 본 내용. **따옴표를 붙이지 않는다.** · "확인 필요"는 근거가 약하다는 뜻이다.
> - `>` 인용문만 직접 인용할 수 있다. 커뮤니티 주장은 HotSpot 개발자의 말이라도 의견으로 귀속한다.
> - 실측 환경: Apple M2 Pro, 32 GB, 10 CPU, macOS aarch64, Liberica 25.0.5.1·27.0.1.1. 컨테이너는 Docker(Linux aarch64), Temurin 25·27.

---

# 0. 먼저 읽을 것

## 0.1 버전표: JDK 25 대 26/27에서 달라지는 기본값

**이 표가 원장과 다르면 이 표를 따른다.** 웹 원장이 "26/27의 변화"로 적은 것 중 세 건은 25.0.x 업데이트에도 들어와 있다. JBS 백포트 기록으로 확인했다 `[V]`. 그래서 책은 "JDK 25"가 아니라 "JDK 25.0.x"까지 구분해야 할 때가 있다.

### 성능에 영향을 주는 기본값

| 항목 | JDK 25 | JDK 26 | JDK 27 | 근거 |
|---|---|---|---|---|
| 기본 GC | CPU 2개 이상이고 메모리 1792 MB 이상이면 G1, **아니면 Serial** | 25와 같음 | **항상 G1** | JEP 523 [V], [L] |
| Compact Object Headers | 제품 기능, **기본 꺼짐** (`-XX:+UseCompactObjectHeaders`) | 꺼짐 | **기본 켜짐** (`-XX:-UseCompactObjectHeaders`로 끔) | JEP 519·534 [V], [L] |
| 객체 헤더 (64비트, 압축 klass) | 12바이트 | 12 | **8바이트** | JEP 450·534 |
| G1 `GCTimeRatio` (GC CPU 목표 = 1/(1+n)) | 12 (약 8%) | **24 (약 4%)** | 24 | JDK-8247843 [V], [L] |
| `InitialRAMPercentage` | 1.5625 | **0** | 0 (컨테이너 실측에서 항상 8 MB로 시작) | JDK-8371986 [V], [L] |
| G1 `Min/MaxHeapFreeRatio` | 40 / 70 | 40 / 70 | **0 / 100** | JDK-8238686 [V], [L] |
| G1 쓰기 장벽 | 옛 장벽(x64 약 50 명령) + refinement 큐 | **이중 카드 테이블**(약 12 명령, JEP 522) | 26과 같음 | JEP 522 |
| G1 humongous eager reclaim | primitive 배열만 | **모든 종류** | 26과 같음 | JDK-8048180 (백포트 없음 [V]) |
| G1에서 `UseGCOverheadLimit` | **25.0.3부터 동작** (GA~25.0.2는 Parallel만) | 동작 | 동작 | JDK-8212084, 백포트 25.0.3·21.0.12 [V] |
| JFR `jdk.OldObjectSample` + ZGC | **25.0.4부터 꺼짐** | **26.0.2부터 꺼짐** | 꺼짐 | JDK-8382740 백포트 [V], 25.0.5.1과 27.0.1.1 모두 이벤트 0건 [L] |
| G1 + THP(`madvise`) 회귀 | GA~25.0.1에 있음, **25.0.2에서 수정** | 수정됨 | 수정됨 | JDK-8366434, 백포트 25.0.2 [V] |
| cgroup 계층 메모리 한도 무시 버그 | **25.0.3에서 수정** (21은 21.0.11) | 수정됨 | 수정됨 | JDK-8370572 [V] |
| IHOP 플래그 이름 | `InitiatingHeapOccupancyPercent` | 같음 | `G1IHOP` (옛 이름은 경고와 함께 동작) | JDK-8227106 [V], [L] |
| ZGC | 세대형만 존재 (24에서 비세대형 제거) | 같음 | 같음. 기본 GC는 아님 | JEP 474·490 |
| Generational Shenandoah | 제품, opt-in `-XX:ShenandoahGCMode=generational` | 같음 | 같음 (기본값이 되는 것은 28) | JEP 521·535 |
| AOT 캐시 객체 캐싱 | ZGC에서 쓸 수 없음 | **모든 GC** (JEP 516) | 같음 | JEP 516 |
| JFR CPU-time 프로파일링 | 실험, Linux 전용, 이벤트 기본 꺼짐 | – | – (26/27 상태는 원장에 없음, 확인 필요) | JEP 509 |

### 25에서 27로 올릴 때 기존 플래그가 보이는 반응 `[L]`

| 플래그 | 25.0.5.1 | 27.0.1.1 |
|---|---|---|
| `-XX:+ZGenerational` | 무시하고 경고 (`support was removed in 24.0`) | **`Unrecognized VM option`: JVM이 시작하지 않음** |
| `-XX:LockingMode=2` | deprecation 경고 | **시작하지 않음** |
| `-XX:PretenureSizeThreshold=1m` | 조용히 받아들임 | **시작하지 않음** |
| `-XX:+ParallelRefProcEnabled`, `-XX:+AggressiveHeap`, `-XX:MaxRAM`, `-XX:+AlwaysActAsServerClassMachine` | 조용히 받아들임 | `Ignoring option …; support was removed in 27.0` |
| `-XX:InitiatingHeapOccupancyPercent=40` | 받아들임 | 경고 후 동작 |
| `-XX:-UseCompressedClassPointers` | deprecation 경고 | 무시 (항상 켜짐) |

### 기능의 이력

| 주제 | 이력 |
|---|---|
| Compact Object Headers | 450 실험(24) → 519 제품(25) → 534 기본(27). 옛 레이아웃은 앞으로 deprecate할 예정 [V] |
| Generational ZGC | 439 opt-in(21) → 474 기본(23) → 490 비세대 모드 제거(24) |
| Generational Shenandoah | 404 실험(24) → 521 제품(25) → 535 기본(28) |
| G1 | 423 region pinning(22) → 475 late barrier expansion(24) → 522 이중 카드 테이블(26) → 523 모든 환경 기본(27) |
| CMS | JDK 14에서 제거. 워크숍 목차에는 있으나 책에서는 역사로만 다룬다 |
| AOT 캐시 | 483 클래스 로딩·링킹(24) → 514 한 단계 명령 + 515 메서드 프로파일(25) → 516 모든 GC의 객체 캐싱(26) → 544 네이티브 코드(28 예정) |
| JFR | 518 협력적 샘플링, 509 CPU-time(실험, Linux), 520 메서드 타이밍(모두 25) → 536 민감 정보 가림(27) |
| Virtual threads | 444(21) → 491 `synchronized` pinning 해소(24) |
| Metaspace | 387 Elastic Metaspace(16) |
| Unsafe 메모리 접근 | 471 deprecated for removal(23) → 498 런타임 경고(24). 27.0.1.1도 경고 단계다 [L] |
| 문자열 중복 제거 | 192 G1(8u20) → 지금은 G1·ZGC·Shenandoah·Parallel·Serial 모두 지원 [L], 기본 꺼짐 |
| `TrimNativeHeapInterval` | 22에서 도입, **21.0.1·17.0.9에도 백포트** [V]. 웹 원장의 "JDK 22+"는 좁다 |
| CPU shares 무시 | 19에서 도입, 17.0.5·11.0.17에 백포트 [V]. `limit`(quota)만 본다 |
| JDK 28 예정 | 401 Value Objects(**preview**), 535, 544, 545, 546(ZGC adaptive heap sizing. **opt-in** `-XX:+ZAdaptiveHeapSizing` [V]) |

28 항목은 "targeted to JDK 28, due March 2027"로만 쓴다. JDK 27은 이미 GA이므로 "upcoming"이라고 쓰지 않는다.

---

## 0.2 쓰지 말 것

### A. 틀렸거나 낡은 주장

| 쓰지 말 것 | 사실 | 근거 |
|---|---|---|
| "작은 컨테이너에서도 JVM은 G1을 쓴다" / "항상 Serial이다" | 버전을 밝힌다. 26까지 Serial, 27부터 G1 | 0.1 |
| "서버급 기기 기준은 2 GB" | 1792 MB. 1700 MB는 Serial, 1792 MB는 G1 [L] | JEP 523 [V] |
| "객체 헤더는 12바이트" (버전 없이) | 27 기본은 8바이트 | JEP 534 |
| "Compact headers가 모든 객체를 줄인다" | `Integer`·`String`·`ArrayList`는 정렬 때문에 그대로다 | 1.2 표 [L] |
| "Compact headers를 켜면 RSS가 준다" | 같은 `-Xmx`에서는 유의한 RSS 감소가 없었다. `-Xmx`를 함께 줄여야 드러난다 | [W 24] |
| "Amazon이 COH로 CPU를 30% 줄였다" | InfoQ의 2차 전언일 뿐 1차 출처가 없다. JEP에도 없다 | [W-G 8] |
| "escape analysis는 분기 합류를 못 다룬다" (Quark #18, 2019) | JDK 22·23의 수정 뒤로 그 예는 할당 0이다. **남은 한계는 다르다:** 드물게라도 새는 분기가 있으면 매번 할당한다 | 1.3 [L] |
| "JIT가 스택에 할당한다" | HotSpot은 스택 할당이 아니라 scalar replacement를 한다 | [W 15] |
| "메서드는 10,000번 호출되면 컴파일된다" | 비계층 시절 이야기다. 지금은 Tier3 200/2000, Tier4 5000/15000 조합에 큐 길이 배율이 붙는다 | [W 14] |
| "ZGC는 RSS를 3배로 보이게 한다" / "메타데이터는 포인터 상위 비트에 있다" | 비세대형 ZGC(23까지) 이야기다. 세대형은 multi-mapping을 쓰지 않고 하위 비트를 쓴다 | [W 8], [C 논쟁 B] |
| "ZGC도 32 GB 미만에서 compressed oops를 쓴다" | `-XX:+UseZGC`이면 `UseCompressedOops=false` [L] | [W 8] |
| "G1 humongous는 region의 절반 이상" | **절반을 초과**할 때다. region 1 MB에서 정확히 524,288바이트짜리 `byte[524272]`는 humongous가 아니고 `byte[524273]`은 맞다 [L]. Oracle 가이드의 "larger or equal"이 틀렸다 | 0.5 |
| "`G1 Humongous Allocation`은 할당 실패다" | 수집을 시작한 **이유**다 | [C 패턴 7] |
| "`MinRAMPercentage`는 최소 힙이다" | 작은 머신(약 125 MB급 힙)의 **최대** 힙 비율이다 | [W 13], [C 휴리스틱 5] |
| "SoftReference는 메모리가 부족할 때만 지워진다" | 마지막 접근 뒤 (여유 힙 MB × 1000 ms)가 지나면 지워진다. 여유 4 GB면 약 68분 | [W 9] |
| "GC overhead limit exceeded는 Parallel에서만 난다" (웹 원장) | JDK 25.0.2까지만 맞다 | 0.1 [V] |
| "JFR의 OldObjectSample은 27부터 ZGC에서 꺼진다" (웹·커뮤니티 원장) | 25.0.4와 26.0.2에도 백포트됐다. **JDK 25 독자에게도 해당한다** | 0.1 [V][L] |
| "`UseStringDeduplication`은 G1 전용" (java 맨페이지) | 다섯 GC 모두 지원한다 | [W-A2] [L] |
| "virtual thread는 `synchronized`에서 고정된다" | 21~23 이야기. JEP 491(24)이 "nearly all cases"를 없앴다. 클래스 초기화 대기와 네이티브에서 Java로 되부르는 경우는 남는다 [V] | JEP 491 |
| "virtual thread는 새지 않는다 / GC root라서 샌다" | 스택은 GC root가 아니지만, 블록된 스레드를 깨울 객체가 그것을 참조한다 | [W 17] |
| "counted loop에는 safepoint poll이 없다" | JDK 10 loop strip mining 뒤로 G1/ZGC 기본 설정에서 완화됐다 | [W 16] |
| "JVM은 cgroup 한도를 모른다" | 안다. 다만 21.0.9와 25 초기판에는 회귀가 있었다 | [C 패턴 1] |
| "Kubernetes CPU request가 GC 스레드 수를 정한다" | limit만 본다. shares 512에서 호스트 10 CPU 기준 GC 스레드 9개 [L] | [W 13] |
| "소문자 `-xmx`는 무시된다" (HN) | JVM이 뜨지 않는다 [L] | [C 휴리스틱 13] |
| "`-XX:+AggressiveOpts`를 켜라" | 11 deprecated, 12 제거. 지금은 JVM이 안 뜬다 | [C 휴리스틱 10] |
| "flame graph의 x축은 시간이다" | 정렬된 표본의 비율이다 | [C 패턴 12] |
| "참조에 null을 넣으면 GC에 도움이 된다" | 지역 변수에는 해당하지 않는다(Pepperdine, 2026-07-05). 오래 사는 구조의 필드에서 참조를 끊는 것은 누수 수정이라 다른 이야기다 | [K] |
| "JFR은 safepoint bias가 없다" | JEP 518 스스로 부인한다: "Our new approach does not entirely avoid safepoint bias." | [V] |
| "코루틴은 샌다" | 제보 세 건 모두 원인이 확정되지 않았다 | [C 패턴 11] |
| "Kotlin 2.5의 full value class는 평탄화된다" | 실험 기능이고 지금 JVM에서 평탄화되지 않는다 | [W 19] |
| "Valhalla value class가 JDK 25~27에 있다" | JDK 28 preview | JEP 401 [V] |

### B. 문맥을 떼면 틀리는 숫자

| 숫자 | 반드시 함께 적을 것 |
|---|---|
| "GC에는 5배의 메모리가 필요하다" [P 12] | 2005년, Jikes RVM, PowerPC 시뮬레이션, GenMS 대 oracle 명시적 해제. **곡선의 모양**에만 쓴다 |
| ZGC 시간 오버헤드 82%, Shenandoah 64% [P 13] | OpenJDK 17, **비세대형**, 최소 힙의 2.4배, DaCapo 16종. 지금의 ZGC 수치가 아니다 |
| LXR이 G1보다 4% 빠르다 [P 14] | 같은 저자의 후속 연구에서 환경을 조금 바꾸자 1%였다. LXR은 스톡 OpenJDK에 없다 |
| Netflix "36% more CPU" → "nearly 10% improvement" [W 23] | **평가한 최악의 한 경우**의 CPU 사용률, 같은 워크로드의 G1 대비. 평균이 아니다 |
| Netflix "6–8% improvement in application throughput" [W 23] | ZGC가 아니라 **Parallel GC**로 바꾼 배치 작업이고 기준은 G1 |
| G1이 Parallel보다 "265 times slower" [C 논쟁 D] | 참조 배열 `Arrays.fill`, Corretto 25.0.3, Apple M4 Max. JDK 26에서 사라진다 |
| COH "22% less heap space and 8% less CPU time" | "In one setting"의 SPECjbb2015. 설정 미공개. JEP에 귀속 |
| 문자열이 힙의 25%, 절반이 중복, 10% 절감 [W 20] | 2014년, Compact Strings(JDK 9) **이전** 측정 |
| JFR 오버헤드 "less than 1%" [W 2] / NMT "5% -10%" [W 12] | Oracle 문서의 문구로 측정 조건이 없다. 4장 논쟁 참조 |
| warmup이 안정된 비율 30.0–43.5% [P 21] | VM 7종 합산. HotSpot만의 수치가 아니다 |
| 환경 변수 크기로 약 33%~300% 변화 [P 20] | **C 프로그램**. Java 결과로 쓰지 않는다 |
| memory wall의 2010년 98.8 사이클 [P 1] | 시나리오 예측이다. 저자들이 틀렸을 것이라고 적었다 |
| Disruptor 52 ns 대 32,757 ns [P 2] | 2011년, Java 6, 제품 저자의 측정, 피어 리뷰 없음 |
| remembered set이 힙의 20.5% [P 9] | 2004년 SPECjbb. 같은 논문의 telco는 1.0%, S1은 평균 0.66% 이하. "G1 remset은 X%"라고 쓰지 않는다 |
| Chameleon "90%가 오버헤드" [P 4] | 다른 연구의 최악 사례 재인용. 쓰지 않는다 |

### C. 귀속 오류를 부르는 것

- "the profiler should sample all points in a program run with equal probability"는 Nitsan Wakart가 아니라 **Mytkowicz 외, PLDI 2010**의 문장이다. 논문 원문에서 확인했다 `[V]`.
- "Sleigh"는 논문 제목이 아니다. 논문은 **Bell**이고 Sleigh는 그 위에 만든 도구다 [P 18].
- Lieberman & Hewitt(1983)에는 측정이 없다. "젊은 객체가 일찍 죽는다"의 **측정** 근거는 Ungar(1984)다 [P 7, 8].
- Lengauer–Tarjan(1979)은 힙을 다루지 않는다. 힙에 dominator를 적용한다는 단계는 MAT 문서에 귀속한다 [P 16].
- 논문 13의 "low pause times do not automatically confer low application latencies"는 비세대형 ZGC·Shenandoah 결과 위의 문장이다. "ZGC는 느리다"로 일반화하지 않는다.
- HN의 BinaryRage, GitHub의 DanielThomas는 원장에서 소속이 확인되지 않았다. Netflix 직원으로 쓰지 않는다.
- **jPDM의 이름과 내부.** 워크숍 페이지는 "Java Performance Diagnostic **Methodology** (JPDM)", 저자의 튜닝 페이지는 "jPDM — the Java Performance Diagnostic **Model**"이라고 쓴다 `[V]`. 저자가 직접 정의한 뒤쪽을 쓴다. 사이트의 jPDM 메뉴는 "Coming soon"이라 단계나 도식이 공개돼 있지 않다. 책의 진단 절차를 "jPDM의 단계"라고 부르지 않는다.
- **Pepperdine의 p99 글(2023-08-23)의 계산을 옮기지 않는다** `[V]`. 논지(정지 중 도착한 요청은 서버 안 타이머가 놓친다)는 옳지만 숫자가 받쳐 주지 않는다.
  - *실제 사례*(보고된 p99 42 ms, 추정 약 71 ms): 멈춘 질의 모두에 정지 시간의 **절반(평균)** 을 똑같이 붙였다. 그의 표와 같은 가정(균일한 도착)으로 분포를 다시 계산하면 GC 대기만의 p99는 약 7 ms, p99.9는 약 128 ms다. 그러니 42 ms가 틀렸다는 증거가 되지 못한다. 맹점은 **p99.9에서** 드러난다.
  - *장난감 예제*(60초, 500 tps, 10 ms 정지 60회): "5 x 4ms"식 칸은 정지 60회를 곱하면 60건씩이어야 한다. 바로잡으면 p99는 11 ms가 아니라 4 ms다.
  - "p50 value of 6ms"도 표의 2 ms와 어긋난다. 책에는 우리 숫자와 실험 18의 결과를 쓴다.

### D. 인용하지 말 것

- Uber 글(2020)의 모든 문장: `[의역]`이다. 합성 때도 원문을 열지 못했다.
- `[WebFetch 경유]`였던 Proofpoint 문장은 원문에서 확인했으므로 **이제 인용해도 된다** `[V]`.
- 논문 10(Shenandoah)·11(ZGC): 초록만 읽었다. 수치 인용 금지. "Leads not opened" 목록 네 편도 같다.
- HN 41469955(NightMKoder)의 cgroup 설명 부분, HN 50579643(Kubernetes CPU 1): 틀린 주장이다.
- Stack Overflow 72111307(`MaxGCPauseMillis`가 full GC에만 적용된다): 틀렸다.

---

## 0.3 빈틈과 로컬 실험 제안

### 근거가 비어 있는 곳

| 영역 | 상태 | 권하는 처리 |
|---|---|---|
| **JMX** (워크숍 4) | 원장에 자료가 없다. 있는 것은 `MemoryMXBean.getTotalGcCpuTime()`(26)과 Uber의 JMX 수집 간격 사례 `[의역]` 정도 | 짧은 절로 쓰고 예제는 직접 실행한다. `com.sun.management.ThreadMXBean.getCurrentThreadAllocatedBytes()`는 25·27에서 동작을 확인했다 [L] |
| **IPC** (워크숍 4) | 자료 없음. 게다가 페이지가 약어를 풀지 않는다(instructions per cycle인지 inter-process communication인지 불명) | "memory to CPU" 장에서 instructions per cycle을 설명하되 "워크숍의 IPC"라고 연결하지 않는다. 맥에서는 `perf`가 없어 수치는 Linux 실기기가 있어야 한다 |
| **DGC** (워크숍 3) | 페이지가 풀지 않는다. 웹 원장은 RMI distributed GC로 읽었다(Oracle 가이드: 기본 1시간 간격, 숨은 Full GC 원인) | 각주 한 줄이면 충분하다 |
| Serial/Parallel의 단계 | G1에 비해 얇다. Ungar(1984)의 구조와 Oracle 가이드뿐 | 기본 GC 주기를 Serial로 설명하며 직접 뜬 로그로 메운다 |
| Shenandoah 내부 | 논문은 2016년 설계의 초록만. 세대형의 실사례 없음 | 짧게. 수치는 싣지 않는다 |
| 세대형 ZGC 대 세대형 Shenandoah | 피어 리뷰된 비교 없음 | 없다고 쓴다 |
| COH | 피어 리뷰된 평가 없음. JEP(제안자)와 JetBrains 측정 | JEP에 귀속하고 크기는 로컬 표로 |
| 클래스로더/Metaspace 누수 | 논문 없음. Stüfe 글은 JDK 11 기준 | 재현 예제를 만든다 |
| Kotlin 메모리 | 공식 문서는 충분하나 할당량을 잰 글이 없고 운영 사후 분석도 없다 | 실험 9 |
| Reddit, 비영어 커뮤니티 | 접근 못함/검색 안 함 | – |
| x86-64 | 모든 실측이 aarch64 | 크기와 B/op는 그대로 쓰되 ns는 싣지 않거나 환경을 밝힌다 |
| JDK 21 이후 G1 자료구조 오버헤드 비율 | 공개 규칙 없음(18까지의 경험칙만) | 실험 5에서 NMT로 재기 |
| Hibernate 6+의 쿼리 플랜 캐시 | 확인 못함 | "Hibernate 4/5 era"로 한정 |

### 로컬 실험 제안

환경: JDK 25·27(macOS arm64), Linux arm64 컨테이너, async-profiler 4.6, JOL 0.17, JMH 1.37, MAT 1.17. **결정적인 값(크기, B/op, 선택된 GC, 이벤트 유무)을 우선**하고 ns는 보조로만 쓴다.

**합성하면서 끝낸 것** `[L]` — 책의 예제로 다시 실행해 출력을 떠 두면 된다.

| # | 질문 | 결과 |
|---|---|---|
| ✔1 | ZGC에서 객체 크기는? | 1.2 표. **JOL 0.17은 ZGC에서 쓸 수 없다.** 25·27 모두 모든 객체를 524,288바이트로 보고한다. `getCurrentThreadAllocatedBytes()`로 쟀다 |
| ✔2 | 드물게 새는 객체는 스칼라 치환되는가? | 프로파일에 한 번도 안 나온 분기면 0 B/call. 1,048,576번에 한 번이라도 새면 **매 호출** 24 B(25) / 16 B(27) |
| ✔3 | humongous 경계 | 절반 초과. region 1 MB에서 `byte[524272]` 아님, `byte[524273]` 맞음 |
| ✔4 | ZGC의 `OldObjectSample` | 25.0.5.1과 27.0.1.1 모두 0건. 같은 프로그램에서 G1은 각각 3건, 15건 |

**남은 것** (위에서부터 우선)

| # | 정할 주장 | 방법 | 플랫폼·주의 |
|---|---|---|---|
| 5 | NMT 오버헤드: Oracle "5% -10%" 대 apangin "large overestimation" | 같은 할당·JNI 부하로 off/summary/detail 비교, JMH 여러 fork. 겸해서 G1 네이티브 몫을 힙 크기별로 기록 | Linux 컨테이너. 부하에 따라 달라지므로 "in our workload"로만 |
| 6 | 작은 힙에서 Serial 대 G1 (Beckwith 대 Pepperdine) | 1·2 CPU × 512 MB·1 GB·2 GB × 25·27 × Serial/Parallel/G1. 처리량과 full GC 횟수를 함께 기록 | Linux 컨테이너. SPECjbb는 유료이므로 DaCapo Chopin 권장 |
| 7 | 할당 프로파일러가 작은 객체를 놓치는가 [K] | 작은 객체를 자주, 큰 배열을 드물게 할당하는 프로그램을 JFR `ObjectAllocationSample`·asprof `alloc`·바이트 계산으로 비교. 바이트 순위와 **횟수** 순위를 나란히 | 25·27. "problems with profilers" 절의 중심 실습 |
| 8 | G1 참조 저장 비용이 26에서 사라지는가 (265배 주장) | `Arrays.fill(Object[])`를 25·27 × G1·Parallel로. 힙 크기와 배열의 세대(old/young)를 고정 | 두 JDK로 충분. 비율만 싣는다 |
| 9 | Kotlin 비용: Sequence 대 List, `Int?`·`List<Int>`·`IntArray`, value class의 제네릭 박싱, 캡처 람다, spread | JMH `-prof gc`의 `gc.alloc.rate.norm` | 원장에 할당 수치가 없어 **책 고유의 자료가 된다** |
| 10 | `HashMap` 사전 크기 지정의 효과 [P 22의 52%] | 같은 구조를 재현해 B/op와 시간을 25에서 | 2010년 수치 대신 쓴다. `new HashMap<>(n)`과 `HashMap.newHashMap(n)`의 차이도 |
| 11 | EA 경계: 분기 합류, `new int[64]`/`[65]` | W 15 벤치마크 재실행 | 이미 확인됨. 25·27 재현만 |
| 12 | `DebugNonSafepoints` 유무에 따른 JFR 프로파일 차이 [P 23b] | 인라인되는 작은 메서드로 켜고 끄고 비교 | 25·27. 27.0.1.1도 기본 false [L] |
| 13 | JFR 오버헤드: Oracle "less than 1%" 대 논문 | default/profile 설정으로 실험 6의 부하 | Linux |
| 14 | 작은 컨테이너의 기본 GC·초기 힙 | W 13 표 재현 | Linux. 이미 확인됨 |
| 15 | OOM은 힙 밖에서: direct buffer, `DisableExplicitGC`, `ExitOnOutOfMemoryError` 무반응 | `allocateDirect` 루프 + 컨테이너 한도 | Linux. **25로 확인할 것.** 커뮤니티 근거는 8 시절이다 |
| 16 | glibc arena와 `MALLOC_ARENA_MAX`, `TrimNativeHeapInterval` | 스레드 다수 + JNI/`Inflater` 할당, RSS 추적 | glibc 이미지(Alpine은 musl이라 불가) |
| 17 | G1에서 GC overhead limit이 실제로 나는가(25.0.3+) | 근거는 JBS 백포트. 합성 중 25.0.5.1에서 시도했으나 G1은 버텼고 Parallel은 `Java heap space`로 끝나 **메시지를 재현하지 못했다** | 재현 전에는 로그 예시를 싣지 않는다 |
| 18 | coordinated omission | 서버를 `SIGSTOP`으로 200 ms 멈추고 closed loop와 고정 도착률의 p99 비교 | 어디서나. Pepperdine p99 예제의 대체물 |
| 19 | virtual thread의 힙 비용 | 10만 개를 블록시키고 힙 히스토그램의 `StackChunk` 확인 | 25·27. G1의 humongous stack chunk 한계(JEP 444, JDK 21 문구)가 남았는지도 |
| 20 | soft reference 캐시가 old를 채우는가 | `SoftRefLRUPolicyMSPerMB` 1000 대 0 | 25 |
| 21 | JDK-8355972 (humongous 할당이 부르는 불필요한 full GC) | 메일링 리스트의 재현 코드 | 25·27. 이슈는 아직 Open [V] |
| 22 | false sharing | JMH `@State` 필드 두 개, `@Contended` 유무 | **이 맥의 캐시 라인은 128바이트다**(`hw.cachelinesize`). 64바이트 패딩으로는 부족할 수 있다. x86 독자용 문구를 따로 |
| 23 | ZGC headroom | 최소 힙의 1.5·2·4배에서 allocation stall 수 | 25 |

---

## 0.4 Kodewerk 워크숍 주제 대 자료 지도

출처: `research/primary/kodewerk-workshops.md`, https://www.kodewerk.com/workshops/ [V]. 범위를 확인하는 데만 쓰고 문구를 옮기지 않는다. (원 페이지에서 앞 두 워크숍의 Objective 문장이 서로 바뀌어 있다. 주제 목록은 정상이다.)
상태: ● 충분, ◐ 얇음(실험으로 보강), ○ 거의 없음.

| 워크숍 주제 | 상태 | 자료 | 이 문서 |
|---|---|---|---|
| **1. Memory Efficient Java** | | | |
| Memory to CPU and back | ◐ | P1, P2, K(cache miss와 할당) | 1.1 |
| Allocations in Java heap | ● | W3, W4, W-B(TLAB), L | 1.2, 1.3 |
| High churn: monitoring, tooling | ● | W36, W-C1·C2·C5, P13, K | 2.2 |
| High churn: resolving by example | ◐ | P22(HashMap), W25 `[의역]`, K, W15 | 2.2, 3장 |
| Problems with profilers | ● | P22, P23, P23b, W34–36, C 논쟁 F, K | 2.6 |
| Live set size reduction | ● | P3, P4, W4, W19–21 | 2.1 |
| **2. Solving Java Memory Leaks** | | | |
| Managed / unmanaged memory | ● | W10–12, W28–30, C1–3 | 1.7 |
| Java heap, monitoring | ● | W2, W-C4 | 2.3 |
| GC overview | ● | W1, P7–9 | 1.4 |
| Diagnostic: generational counts | ◐ | P17(증가), P18(staleness), Lieberman의 나이 개념. **"generational counts"라는 이름의 도구 자료는 없다** | 2.3 |
| Diagnostic: dominators | ● | P16, W21 | 2.3 |
| Classloaders / Metaspace | ◐ | W10, C4 | 1.7, 2.3 |
| **3. GC Tuning** | | | |
| Collectors, heap structure, basic cycle | ● | W1, W6, P7–9 | 1.4, 1.5 |
| Serial/Parallel/CMS | ◐ | P8, W1, W31(CMS는 역사) | 1.5 |
| G1 | ● | W1, W6, W7, W32, P9, S1, C7 | 1.5 |
| ZGC | ● | W8, W23, W26, W27, P11, S2 | 1.5 |
| Shenandoah | ◐ | P10(초록), W-A2 | 1.5 |
| DGC | ○ | W1 한 줄 | 1.5 |
| Metaspace | ● | W10 | 1.7 |
| Reference processing | ● | W9, W23, C 휴리스틱 8·11 | 1.6 |
| Choosing a collector, tuning goals | ● | P13, P14, P24, S4, W23, W27, C 논쟁 A·B | 2.4 |
| Container support | ● | W13, C1, C8, S3 | 2.5 |
| GC tooling, log analysis | ● | W-C6, 도구표(GCToolKit·GCViewer), C7 | 2.4, 부록 B |
| OutOfMemoryError | ● | W2, C1–3 | 2.3 |
| **4. Java Performance Tuning** | | | |
| JPDM | ○ | W22. 내부 비공개 | 2.7 |
| Latency and throughput | ● | P25, P24, JEP 444(Little's Law), K(p99) | 2.7 |
| Accuracy, precision, resolution, bias | ● | W37, W33, W34, P19, P20 | 2.7 |
| Benchmarking | ● | P19–21, P24, W-C2, C 논쟁 E, K(하네스가 병목) | 2.7 |
| HotSpot optimizations | ● | W14–16, P5, P6 | 1.8 |
| Profiling fundamentals | ● | P22–23b, W34–36 | 2.6 |
| JMX | ○ | – | 0.3 |
| IPC | ○ | – | 0.3 |
| *(목차에 없지만 책에 필요)* Kotlin | ◐ | W19, C 논쟁 H | 2.1 |
| *(〃)* Virtual threads, AOT 캐시 | ● | W17, W18, C10 | 1.9, 1.10 |

---

## 0.5 원장 충돌과 판정

**1차 근거로 해결한 것**

| 충돌 | 판정 | 근거 |
|---|---|---|
| `OldObjectSample` + ZGC: 원장은 JDK 27의 변화로 적음 | 25.0.4+, 26.0.2+, 27 | JBS [V], 이벤트 0건 [L] |
| G1의 GC overhead limit: 원장은 "25에서는 Parallel만" | 25.0.3부터 G1도 | JBS [V] |
| G1+THP 백포트: 원장은 "확인하지 못함" | 25.0.2 | JBS [V] |
| `TrimNativeHeapInterval` "JDK 22+" | 21.0.1·17.0.9에도 | JBS [V] |
| 25에서 `-XX:+ZGenerational`이 "받아들임 또는 경고" | 무시하고 경고 | [L] |
| humongous 경계: Oracle 가이드 "larger or equal" 대 소스 `>` | 초과 | [L] |
| 서버급 기준: apangin "2 GB"(2018) 대 JEP 523 1792 MB | 1792 MB | JEP [V], [L] |
| JFR이 네이티브를 보는가: apangin "only samples Java threads running Java code" 대 Bechberger "five … in Java and one in native" | 둘 다 부분적으로 맞다. `jdk.ExecutionSample`은 Java 코드만 보고 네이티브 표본은 따로 잡는다. JEP 509가 1차 근거다: "It only samples threads that are currently executing Java code and not native code called from Java code." 실패한 표본 수도 보고하지 않는다. CPU-time 프로파일링(25+, Linux, 실험)은 네이티브에서 쓴 CPU를 호출한 Java 메서드에 귀속한다 | JEP 509 [V] |
| compressed oops 상실: HN "about a 20% memory penalty" 대 Netflix "that's not the case for ZGC" | 묻는 것이 다르다. 크기 증가는 사실이고 객체마다 다르다(1.2 표: `Integer` 0%, `HashMap` 33%). Netflix는 그 손해가 운영 이득으로 상쇄됐다고 말한다. "20%"는 쓰지 않는다 | Netflix 글 [V], [L] |
| virtual thread pinning "제거" 대 "대부분 해소" | "nearly all cases" | JEP 491 [V] |
| EA merge 한계(2019) 대 JDK 25 | 합류는 해결, 드문 탈출은 여전히 할당 | JBS [V], [L] |
| "GC CPU 목표를 정하면 힙이 맞춰진다"(P15 시제품) 대 현행 | JDK 28 JEP 546이 이 논문을 인용하며 도입한다. 다만 opt-in이고, 목표는 CPU %가 아니라 추상적인 intensity(기본 5)다 | JEP 546 [V] |
| JEP의 SPECjbb −22% 힙 대 JetBrains의 RSS 변화 없음 | 모순이 아니다. 힙 사용량과 `-Xmx` 고정 RSS는 다른 양이다 | [W 24] |
| jPDM의 D/M: Methodology 대 Model | Model(저자의 정의 문장). 워크숍 목차는 Methodology로 표기 | [K][V] |

**해결하지 못한 것** (본문에서 귀속해 병기하거나 실험으로 정한다)

1. NMT 오버헤드: Oracle 5–10%(조건 없음) 대 apangin → 실험 5
2. JFR 오버헤드: Oracle "less than 1%" 대 Burchell 외(프로파일러 6종 평균 1~5.4%, 상한은 JProfiler. JFR 단독 값은 뽑지 않음) → 실험 13
3. 2 GB 미만에서 G1 대 Serial/Parallel: Beckwith(OpenJDK 메일) 대 Pepperdine → 실험 6
4. 할당의 진짜 비용: Shipilëv "bump the pointer" 대 Pepperdine "거의 항상 cache miss". 두 사람은 다른 것을 센다. 또 HotSpot은 할당 지점에서 앞쪽 메모리를 prefetch한다(25 실측 `AllocatePrefetchStyle=1`, `AllocatePrefetchDistance=384` [L]). Pepperdine의 산술(100사이클에 36사이클 정지)은 prefetch를 고려하지 않으므로 그의 추정으로만 쓴다 → 실험 7 곁들임
5. 할당 표본의 편향: Pepperdine은 JFR이 큰 할당 쪽으로 크게 치우친다고 하고, 도구 문서는 TLAB 기반 표본이라고만 한다. 바이트로는 맞고 **횟수로는 작은 객체를 과소평가한다**는 것이 합성자의 해석이다. 확인 필요 → 실험 7
6. `-Xms = -Xmx`: 찬반 모두 조건부다. 27에서 초기 힙이 8 MB로 내려가 논점이 더 중요해졌다. 4장

---

# 1. 개념과 메커니즘

## 1.1 메모리에서 CPU까지

- 평균 접근 시간 `t_avg = p*t_c + (1-p)*t_m`. 미스율이 작아도 CPU와 DRAM의 격차가 크면 미스 항이 지배한다. 독자가 자기 미스율을 넣어 보게 하기 좋다. [P 1, 논문]
  > "Our prediction of the memory wall is probably wrong too" (Wulf & McKee, 1995, p. 22)
- 같은 캐시 라인을 두 스레드가 쓰면 변수가 달라도 경합이다(false sharing). [P 2, 기술 문서, 피어 리뷰 없음]
  > "if two variables are in the same cache line, and they are written to by different threads, then they present the same problems of write contention as if they were a single variable" (Thompson 외, 2011, section 3.4)
- 64비트 카운터 5억 번 증가(2.4 GHz Westmere EP, 2011): 단일 스레드 300 ms, 경합 없는 락 10,000 ms, 두 스레드 락 224,000 ms, CAS 5,700 ms, 두 스레드 CAS 30,000 ms, volatile 쓰기 4,700 ms. 순서만 쓰고 값은 다시 잰다. [P 2]
- 캐시 라인 크기는 기기마다 다르다. 실측 맥은 128바이트 [L].
- 할당과 캐시: Pepperdine은 할당이 거의 항상 cache miss라서 **크기보다 빈도**가 중요하다고 주장한다. 의견으로 귀속하고 0.5의 미해결 4를 함께 본다. [K, 블로그, 2023-11-11]
  > "it is the frequency of an allocation that often matters much more than the size of the allocation" (원문은 "Thus is it is the frequency …"로 오타가 있다. 이 조각만 인용)

## 1.2 객체 레이아웃

- 25 기본 헤더: mark word 8 + 압축 klass 4 = 12바이트, 배열은 길이 4가 더 붙는다. COH는 klass 22비트를 mark word에 합쳐 8바이트로 만든다. 클래스는 약 400만 개까지. [W 4, 공식]
  > "many workloads have average object sizes of 256 to 512 bits (32 to 64 bytes). This implies that more than 20% of live data can be taken by object headers alone." (JEP 450)

  > "In one setting, the SPECjbb2015 benchmark uses 22% less heap space and 8% less CPU time." (JEP 519)

  > "In another setting, the number of garbage collections done by SPECjbb2015 is reduced by 15%, with both the G1 and Parallel collectors." (JEP 519)
- compressed oops: 32비트 오프셋 << 3 → 32 GB. `-XX:ObjectAlignmentInBytes=16`이면 64 GB까지지만 정렬 손실이 커진다. 힙을 32 GB 바로 위로 올리면 실제로 담는 양이 줄 수 있다. 확인은 `-Xlog:gc+heap+coops`. [W 5]
  > "Because they're object offsets rather than byte offsets, oops can be used to address up to four billion objects (not bytes), or a heap size of up to about 32 gigabytes." (Oracle VM Guide 25)

**객체 크기(바이트)** `[L]` — 정렬 8. 앞의 세 열은 JOL 0.17(웹 원장), ZGC 두 열은 `getCurrentThreadAllocatedBytes()`로 합성 때 쟀다. ZGC 값은 25와 27에서 같았다. `–`는 재지 않음.

| 객체 | 25 기본 | 27 기본 (COH) | coops 끔, COH 끔 | ZGC, COH 끔 (25 기본) | ZGC + COH (27 기본) |
|---|---|---|---|---|---|
| 필드 없는 객체 | 16 | 8 | 16 | 16 | 8 |
| `int` 1개 | 16 | 16 | 16 | – | – |
| `int` 2개 | 24 | 16 | 24 | – | – |
| `long` 1개 | 24 | 16 | 24 | – | – |
| `long`+`int` | 24 | 24 | 24 | – | – |
| 참조 1개 | 16 | 16 | 24 | 24 | 16 |
| `Integer` | 16 | 16 | 16 | 16 | 16 |
| `Long` | 24 | 16 | 24 | 24 | 16 |
| `String` (본체만) | 24 | 24 | 32 | 32 | 24 |
| `int[0]` | 16 | 16 | 16 | – | – |
| `int[1]` | 24 | 16 | 24 | 24 | 16 |
| `int[3]` | 32 | 24 | 32 | – | – |
| `Object[1]` | 24 | 16 | 24 | 24 | 24 |
| 빈 `ArrayList` | 24 | 24 | 32 | 32 | 24 |
| 빈 `HashMap` | 48 | 40 | 64 | 64 | 56 |
| `HashMap.Node` | 32 | 24 | 40 | – | – |
| `Optional` | 16 | 16 | 24 | 24 | 16 |
| `LocalDate` | 24 | 16 | 24 | – | – |
| `UUID` | 32 | 24 | 32 | 32 | 24 |
| `"hello"` (배열 포함, Latin-1) | 48 | 48 | 56 | – | – |
| `"hello한"` (배열 포함, UTF-16) | 56 | 48 | 64 | – | – |

| 100만 원소 그래프 전체 | 25 기본 | +COH | coops 끔 |
|---|---|---|---|
| `int[1_000_000]` | 4,000,016 | – | – |
| `ArrayList<Integer>` (trim, 캐시 밖 값) | 20,000,040 | 같음 | 24,000,048 |
| `HashMap<Integer,Integer>` | 72,388,672 | 64,388,664 | 88,777,296 |

`ArrayList<Integer>`는 `int[]`의 5배, `HashMap<Integer,Integer>`는 약 18배다. **27에서 ZGC를 쓰면 COH가 compressed oops 상실분을 상당 부분 메운다**(표의 마지막 열 대 첫 열). 원장에 없던 관찰이라 책의 고유 자료로 쓸 만하다.

## 1.3 할당

- 빠른 경로는 JIT 코드에 인라인된 TLAB 포인터 증가다. 5천만 개 할당(Epsilon GC, 단일 스레드): TLAB 256 KB 223 ms, 1 KB 548 ms, TLAB 끔 2785 ms. 2019년 수치라 순서만 쓴다. [W 3]
  > "The allocation path is inlined in the generated code, and as such does not require calling into GC to allocate the object." (Shipilëv, Quark #4)
- TLAB 크기는 스레드별 최근 할당량에 맞춰 GC마다 다시 정해진다. 목표 refill 횟수는 100/(2×`TLABWasteTargetPercent`) = 50. refill waste 한계는 희망 크기/64. 객체가 남은 공간보다 크고, 남은 공간이 이 한계보다 크면 TLAB을 버리지 않고 공유 Eden에 할당한다. [W 3, jdk25u 소스]
- Escape analysis는 할당 자체를 없앤다. 질문은 두 개다. 메서드를 벗어나는가, 스레드를 벗어나는가. [P 5, OOPSLA 1999]
  > "Hotspot does not do stack allocations per se, but it does approximate that with Scalar Replacement." (Shipilëv, Quark #18)
- 1999년 원 논문의 **중앙값**: 스택에 둘 수 있는 객체 19%, 제거된 락 연산 51%, 실행 시간 단축 7%(벤치마크 10종, 정적 컴파일러). 최댓값이 아니라 중앙값을 쓴다. [P 5]

**EA 경계 실측** `[L]` JMH 1.37 `-prof gc`, 25.0.5.1 (B/op를 앞세운다. 1 ns 미만 값은 측정 한계 근처다)

| 벤치마크 | ns/op | B/op |
|---|---|---|
| 지역 객체 하나 | 0.495 | 약 0 |
| if/else 양쪽에서 생성 | 0.495 | 약 0 |
| 위와 같음 + `-XX:+UnlockDiagnosticVMOptions -XX:-ReduceAllocationMerges` | 1.291 | 16 |
| null 또는 새 객체 | – | 약 0 |
| `new int[64]` | 0.417 | 약 0 |
| `new int[65]` | 15.15 | 280 |

**드물게 새는 객체** `[L]` (객체를 만들고, 어떤 비율로만 정적 필드에 저장. 1억 호출의 평균)

| 새는 빈도 | 25.0.5.1 | 27.0.1.1 |
|---|---|---|
| 한 번도 안 샘 | 0 B/call | 0 |
| 1,048,576번에 한 번 | 24 | 16 |
| 1,024번에 한 번 | 24 | 16 |
| 매번 | 24 | 16 |

- 해석: C2의 EA는 전부 아니면 전무다. 프로파일에 없던 분기는 uncommon trap이라 "새는 경로"로 세지 않는다. 그래서 **벤치마크에서는 0 B/op이던 메서드가 운영에서 에러 분기를 한 번 탄 뒤 다시 컴파일되면 매번 할당**할 수 있다. Graal의 partial escape analysis가 겨냥하는 것이 이 경우다. [P 6, CGO 2014]
- Graal PEA 대 HotSpot EA의 평균 이득: DaCapo 2.2% 대 0.9%, ScalaDaCapo 10.4% 대 7.4%, SPECjbb2005 8.7% 대 5.4%. 저자들은 원인을 컴파일러의 나머지 차이와 분리하기 어렵다고 경고한다. [P 6]
  > "Scalar Replacement is indeed a kind of optimization that you can never be absolutely certain about, because it depends on too many factors." (apangin, Stack Overflow 67797688, 2021, 커뮤니티)

## 1.4 GC의 기본

- 세대 가설의 제안은 Lieberman & Hewitt(1983), 측정은 Ungar(1984)다. Ungar의 구조(eden, survivor 둘, tenure)는 HotSpot에 그대로 보인다. [P 7, 8]
  > "Young objects die young. Therefore a reclamation algorithm should not waste time on old objects." (Ungar, 1984, section 10)
- Ungar의 수치(Berkeley Smalltalk, SUN, scavenge 32회): 사용자 CPU 시간의 1.5%(참조 계수는 13%), 정지 중앙값 150 ms, 90번째 백분위 220 ms, 최대 330 ms. 너무 일찍 tenure된 객체는 전체 쓰레기의 0.2%. [P 8]
- GC 비용은 시간과 공간의 교환 곡선이다. 힙을 더 주면 CPU를 되산다. 2005년 시뮬레이션에서 5배 메모리면 명시적 해제와 같고, 3배면 17%, 2배면 거의 70% 느리다. 페이징이 생기면 한 자릿수 배로 느려진다. [P 12, 조건은 0.2 B]
- JEP 546의 문장이 같은 원리를 현대 말로 설명한다. [V]
  > "GC CPU usage, over time, varies inversely with heap size." (JEP 546)
- 쓰기 장벽: Serial/Parallel은 참조 저장마다 카드 1바이트(힙 512바이트당 1바이트, 약 0.2%). G1은 region별 remembered set과 SATB pre-barrier가 더해져 무겁다. [W 6]
  > "Write barriers consist of a pre barrier, to support concurrent marking, and a post barrier, to support the partition of heap regions into generations." (JEP 475)

## 1.5 수집기별

**G1** [W 1, 6, 7, 32 · P 9 · S 1]
- 주기: Young-Only 단계(Normal → Concurrent Start → Remark → Cleanup → Prepare Mixed)와 Space-Reclamation 단계(Mixed). STW 한 번은 Pre Evacuate Collection Set → Merge Heap Roots → Evacuate Collection Set → Post Evacuate Collection Set.
- `MaxGCPauseMillis`(200)는 보장이 아니라 비용 모델에 넣는 목표다. 원 논문부터 soft goal이었다: SPECjbb, 512 MB, 목표 450 ms당 150 ms에서 위반한 구간이 G1 1.63%, 그 목표에 맞춘 young을 쓴 CMS 23.93%. 대신 CMS의 처리량이 SPECjbb에서 5–10% 높았다. [P 9, 2004, 8-way 750 MHz UltraSPARC III]
  > "many customers are quite willing to trade off some amount of throughput for more predictable soft real-time goal compliance" (Detlefs 외, 2004, section 4.3)

  > "G1 marking uses an algorithm called Snapshot-At-The-Beginning (SATB). It takes a virtual snapshot of the heap at the time of the Concurrent Start pause." (Oracle GC Tuning Guide 25)

  > "To evacuate the collection set G1 manages a remembered set: the set of locations outside the collection set that contain references into the collection set." (같은 문서)

  > "Evacuation failure means that G1 could not move some objects during garbage collection." (같은 문서)

  > "The reason that a Full GC occurs is because the application allocates too many objects that can't be reclaimed quickly enough. Often concurrent marking has not been able to complete in time to start a Space-Reclamation phase." (같은 문서)
- humongous: region 절반 **초과**. 연속 region에 놓이고 마지막 region의 남는 공간은 버린다. young GC로 옮기지 않는다. 힙 4 GB면 region 2 MB이므로 1 MB `byte[]`도 헤더 때문에 humongous다. region 크기는 최대 힙/2048을 2의 거듭제곱으로 맞춘 값(1–32 MB), 수동으로는 512 MB까지.
- region pinning(22) 전에는 JNI critical region이 G1 GC를 막았다(JEP 423).
- JDK 26의 새 장벽(JEP 522). **25에는 해당하지 않는다.**
  > "In applications that heavily modify object-reference fields, we have observed throughput gains in the range of 5–15%." (JEP 522)

  > "For example, on x64, write barriers are reduced from around 50 instructions to just 12. Owing to this, we have observed throughput gains of up to 5% even in applications that do not heavily modify object-reference fields." (JEP 522)

  > "Each card table requires 0.2% of Java heap capacity, corresponding to an additional 2MB of native memory usage per 1GB of Java heap capacity." (JEP 522)
- 업그레이드가 싼 튜닝이라는 근거: JDK 25의 remembered set 공유(JDK-8343782)로 64 GB 힙 벤치마크의 remset 최대치가 약 2 GB에서 약 0.75 GB로 줄었다. mixed 후보 선택 개선(JDK-8351405)으로 200 ms 목표에서 최대 400 ms까지 튀던 정지가 없어졌다. [W 32, Schatzl]

**ZGC** [W 8, 23, 26, 27 · S 2]
- 읽기 장벽과 색 있는 포인터. 메타데이터는 포인터 **하위** 비트에 있다(소스 배치 `RRRRMMmmFFrr0000`). 페이지는 small 2 MB(256 KB 이하 객체), medium 2–32 MB, large(객체 하나).
  > "A colored pointer is a pointer to an object in the heap which, along with the object's memory address, includes metadata that encodes the known state of the object." (JEP 439)

  > "A load barrier is a fragment of code injected by ZGC into the application wherever the application reads a field of an object that refers to another object." (JEP 439)

  > "ZGC performs all expensive work concurrently, without stopping the execution of application threads for more than a millisecond." (Oracle GC Tuning Guide 25)
- 값은 headroom이다. 할당을 못 따라가면 정지 대신 **allocation stall**이 온다(JFR `jdk.ZAllocationStall`).
  > "Because ZGC is a concurrent collector, you must select a maximum heap size such that the heap can accommodate the live-set of your application and there is enough headroom in the heap to allow allocations to be serviced while the GC is running." (Oracle GC Tuning Guide 25)
- 기본 정책은 최대 힙 근처까지 쓰는 것이다. `SoftMaxHeapSize`는 실행 중에도 바꿀 수 있는 부드러운 상한이다. preprint 하나에서 최소 힙의 2배로 soft max를 잡자 기본(`-Xmx32g`) 힙의 12%만 썼고 startup 6%, 정상 상태 13%가 느려졌다. 같은 크기의 hard max는 약 30% 느렸다. [S 2, 2026-09 preprint, JDK 24, "preprint"라고 밝힐 것]
- 참조 처리는 major collection에서만 한다. Netflix는 direct byte buffer 해제를 특히 살폈고 영향은 못 봤다고 적었다. [W 23, V]

**Shenandoah**: region 기반, SATB 동시 마킹, 동시 압축. G1은 멈춘 동안 복사하고 Shenandoah는 도는 동안 복사하며 장벽으로 값을 치른다. 세대형은 25에서 제품이 됐고 opt-in이다. [P 10 초록, W-A2]

**Serial/Parallel**: 가장 단순한 장벽. 처리량이 중요한 배치에서는 지금도 답이다(3장 Netflix 배치). `System.gc()`와 RMI distributed GC(기본 1시간, `sun.rmi.dgc.client.gcInterval`)는 숨은 Full GC 원인이다. [W 1]

**스레드 수**: ParallelGCThreads는 CPU 8개 이하면 CPU 수, 넘으면 초과분의 5/8을 더한다. ConcGCThreads는 그 1/4. [W 1]

## 1.6 참조 처리

- SoftReference는 마지막 접근 뒤 (여유 힙 MB × `SoftRefLRUPolicyMSPerMB`, 기본 1000) ms가 지나면 지워진다. 서버 VM은 **최대 힙** 기준으로 여유를 센다. [W 9, 소스]
- 참조 처리는 `-XX:ReferencesPerThread=1000`마다 스레드 하나. finalization은 JDK 18부터 제거 예정 deprecated(JEP 421).
- soft reference 캐시의 정상 동작이 누수처럼 보인다. [C 패턴 12, 커뮤니티]
  > "changes behavior from being a sawtooth pattern to mimic a memory leak pattern" (ben-manes, Caffeine 저자, 2022)

## 1.7 Metaspace와 힙 밖

- 클래스 메타데이터는 로더 단위로 산다. [W 10, Stüfe 2019, JDK 11 기준. 할당기 내부는 JEP 387(16) 뒤로 바뀜]
  > "The allocated Metaspace for a class is owned by its class loader ¹. It is only released when that class loader itself is unloaded, not before."
- compressed class space 1 GB는 **예약**이지 사용량이 아니다. Klass 하나 평균 약 1 KB → 약 100만 클래스.
  > "this isn't memory that's being used, just virtual address space" (the8472, Stack Overflow 31076451, 커뮤니티)
- direct buffer는 힙의 작은 `DirectByteBuffer`가 붙든 네이티브 메모리다. 그 객체가 GC되어야 풀린다. `MaxDirectMemorySize` 기본값은 사실상 최대 힙과 같다. `Arena`(22+)는 수명을 명시한다. [W 11]
  > "A confined arena provides a bounded and deterministic lifetime: It is alive from the time the client opens the arena until the time the client closes the arena." (JEP 454)
- 전체 예산 [C 패턴 1, apangin, 2018]
  > "Total memory = Heap + Code Cache + Metaspace + Symbol tables + Other JVM structures + Thread stacks + Direct buffers + Mapped files + Native Libraries + Malloc overhead + ..."
- NMT는 HotSpot이 쓰는 것만 본다. glibc 단편화와 서드파티 JNI 할당은 안 보인다. [W 12]
  > "NMT tracks only the memory that the JVM or HotSpot VM uses, not the user's native memory." (Oracle VM Guide 25)

  > "Enabling NMT causes a 5% -10% performance overhead." (같은 문서. "Oracle's guide warns of"로 귀속)
- glibc arena: 64비트 기본 최대 수는 코어 × 8. [W 30]

## 1.8 JIT

- 레벨 0 인터프리터, 1 C1(프로파일 없음), 2 C1+카운터, 3 C1+전체 프로파일, 4 C2. 소스 주석은 레벨 2가 3보다 약 30% 빠르다고 적는다. 승격 조건은 `i > InvocationThreshold*s` 또는 `i > MinInvocationThreshold*s && i+b > CompileThreshold*s`이고 s는 컴파일 큐 길이에 따른 배율이다. [W 14]
- 인라이닝 한계: `MaxInlineSize` 35, `FreqInlineSize` 325 바이트코드, `MaxInlineLevel` 15. 8000 바이트코드를 넘는 메서드는 컴파일하지 않는다.
- megamorphic 호출은 원소당 약 3 ns, 아니면 약 1 ns(Quark #16). 프로파일 폭은 `TypeProfileWidth=2`.
- uncommon trap과 deoptimization [W 16]
  > "to avoid sudden recompilation, you need to warm up with the similar profile as you would run later" (Shipilëv, Quark #29)
- safepoint [W 16, 2015]
  > "Time To Safe Point(TTSP): Each thread enters a safepoint when it hits a safepoint poll. But arriving at a safepoint poll requires executing an unknown number of instructions." (Wakart)
- 코드 캐시는 세 구획, 기본 240 MB. `jcmd <pid> Compiler.codecache`. VM 가이드는 non-method 구획을 3 MB로 적지만 25 실측은 약 5.6 MB다 [L].

## 1.9 Virtual threads

- 스택은 힙의 stack chunk 객체다. 비용은 `-Xss`가 아니라 **힙**에서 난다. [W 17, JEP 444]
  > "The stacks of virtual threads are stored in Java's garbage-collected heap as stack chunk objects. The stacks grow and shrink as the application runs, both to be memory-efficient and to accommodate stacks of depth up to the JVM's configured platform thread stack size."

  > "Unlike platform thread stacks, virtual thread stacks are not GC roots."
- G1은 humongous stack chunk를 지원하지 않는다(JEP 444, JDK 21의 문구. 지금도 그런지는 실험 19).
- 스레드 수가 적다는 전제로 만든 스레드별 캐시와 풀의 암묵적 동시성 제한이 함께 사라진다(3장 Undertow).

## 1.10 시작과 워밍업 (AOT 캐시)

- 25의 명령은 부록 B의 C-7. 같은 JDK 릴리스·CPU 아키텍처·OS, jar로만 된 클래스패스가 조건이다. [W 18]
  > "It starts in 4.486 seconds on JDK 23 and in 2.604 seconds on JDK 24 when using an AOT cache — also an improvement of 42%, by coincidence. The AOT cache occupies 130 megabytes." (JEP 483. Spring PetClinic 3.2.0, 약 21,000 클래스)
- JEP 515의 예: 짧은 Stream 프로그램 90 ms → 73 ms(19%), 캐시 약 250 KB(2.5%) 증가.
- JEP 544(28 예정)의 수치는 28 이야기라고 밝힐 때만 쓴다.
- 워밍업이 늘 "느리다가 빨라져 평평해지는" 것은 아니다. [P 21]

---

# 2. 핵심 관점: 책이 가르칠 방법

## 2.1 메모리 효율적인 코드와 live set 줄이기

- **"이 구조에서 네 데이터는 몇 %인가?"** Mitchell & Sevitsky의 질문이다. 사례: 43.5 MB짜리 edge index(약 148,000 edge)에서 실제 데이터 6%, 컬렉션 비용 74%. 원소 2개짜리 `ArrayList` 키를 `Pair` 클래스로 바꾸면 4.9 MB → **계산상** 1.7 MB. Application Q는 살아 있는 780 MB 가운데 실제 데이터가 234 MB. 2007년 32비트 레이아웃이므로 JOL로 다시 계산한다. [P 3]
- **비어 있거나 아주 작은 컬렉션부터 찾는다.** bloat 벤치마크에서 한 시점 힙의 약 25%가 빈 리스트의 `LinkedList$Entry` 머리였고, 게으른 할당으로 최소 힙이 56% 줄었다. TVLA는 7개 문맥의 `HashMap`을 `ArrayMap`으로 바꿔 53.95% 줄었다. **반대로 완전 자동 교체는 TVLA를 35%, PMD를 6배 느리게 했다.** (IBM J9, 2009, 지표는 돌 수 있는 최소 힙) [P 4]
- 같은 관점의 실물 확인 도구: JOL(ZGC에서는 쓰지 말 것), MAT의 collection 관련 질의, `jcmd GC.class_histogram`.
- 문자열: Compact Strings(기본 켜짐), 중복 제거(기본 꺼짐, 최대 이득은 워크로드 의존). `String.intern()`은 직접 만든 `ConcurrentHashMap` 인터너보다 느리다고 측정됐다(Quark #10, 2019). 25에서 ZGC는 young 문자열을 건너뛴다. [W 20, W-A2]
- `final`은 성능이 아니라 설계를 위해 쓴다. 메서드·클래스 이야기다. [C 휴리스틱 9]
  > "you should use final based on clear design and readability rather than for performance reasons." (Jon Skeet, 2010)

**Kotlin** [W 19, 공식 문서, Kotlin 2.5.0/2026 기준 · C 논쟁 H]
- `@JvmInline value class`는 제네릭·인터페이스·nullable로 쓰이면 박싱된다.
  > "As a rule of thumb, inline classes are boxed whenever they are used as another type."
- `Int?`, `List<Int>`, `Array<Int>`는 박싱이고 `IntArray`는 `int[]`다.
  > "However, when you use generic types or nullable numeric types like Int?, the value is boxed and represented as an object."

  > "If you use the Array class with primitive values, the compiler boxes these values into objects. To avoid boxing overhead, you can use dedicated primitive-type arrays."
- 람다: 고차 함수에는 객체와 캡처 비용이 있고 `inline`이 없앤다. Kotlin 2.0부터 `invokedynamic`이 기본이라 람다마다 클래스가 생긴다는 말은 옛이야기다.
  > "Using higher-order functions imposes certain runtime penalties: each function is an object, and it captures a closure."

  > "In Kotlin 2.0.0, invokedynamic has become the default method for lambda generation."
- Sequence: **속도와 할당량을 나눠 잰다.** 한 번 순회에서 Sequence가 List보다 느렸다는 커뮤니티 JMH(N=100000, ms/op: `loopListsOnce` 1.677, `loopSequencesOnce` 2.339, 2020)가 있다. 할당량 자료는 없다.
  > "the lazy nature of sequences adds some overhead which may be significant when processing smaller collections or doing simpler computations. Hence, you should consider both Sequence and Iterable and decide which one is better for your case."
- 걱정하지 않아도 되는 것은 매개변수 널 검사(yole, JetBrains, 2015), 놓치기 쉬운 것은 배열을 복사하는 spread `*array` `[의역]`.

## 2.2 할당 churn

- 순서: GC 로그에서 할당률 확인 → 할당 프로파일(JFR `ObjectAllocationSample` 또는 asprof `alloc`) → 코드 수정 → `gc.alloc.rate.norm`(B/op)으로 확인.
- async-profiler는 바이트코드를 계측하지 않아 EA를 망가뜨리지 않는다. [W 36]
  > "It also does not affect Escape Analysis or prevent from JIT optimizations like allocation elimination. Only actual heap allocations are measured."
- **바이트 순위와 횟수 순위는 다르다.** Pepperdine의 사례(3장)에서 진짜 핫스팟 `java.util.Optional`은 JFR 목록의 5위였다. 해석은 0.5의 미해결 5.
- `HashMap` 사전 크기 지정: 무작위 표본 프로파일러가 pmd의 약 20%를 `HashMap.transfer`(resize)로 지목했다. xprof는 그 메서드에 시간을 전혀 주지 않았고 나머지 셋은 다른 메서드를 더 위에 놓았다. 그 맵 하나를 100K 항목으로 미리 잡자 52% 빨라졌다. 예측보다 큰 이득은 할당 감소 덕이라고 저자들은 본다. **프로파일링, 컬렉션 크기, churn이 코드 한 줄에서 만나는 가장 좋은 예제다.** (HotSpot 1.6.0_12) [P 22]
- 풀링: 단명 객체는 하지 않는다. 큰 중간 버퍼는 예외일 수 있다(4장 논쟁).

## 2.3 누수 찾기

- 신호: Full GC 뒤 live set이 안정된 부하에서 계속 는다. [W 2]
  > "If the live set increases over time after the application has reached a stable state and is under a stable load, that could be a strong indication of a memory leak."

  > "This error does not necessarily imply a memory leak. The problem can be as simple as a configuration issue, where the specified heap size (or the default size, if it is not specified) is insufficient for the application."
- OOM 메시지가 어느 메모리인지 알려 준다: `Java heap space` / `GC Overhead limit exceeded` / `Requested array size exceeds VM limit` / `Metaspace` / `Compressed class space` / `request size bytes for reason. Out of swap space?` / `reason stack_trace (Native method)`. 컨테이너의 OOMKilled는 이 목록에 없고 로그도 덤프도 남기지 않는다.
- **세 가지 렌즈**
  1. *증가*: GC 뒤 히스토그램을 여러 번 떠서 계속 늘기만 하는 클래스를 본다. 학술 근거는 Cork: 추가 힙 1% 미만, 세대형 수집기에서 평균 시간 2.3% 추가, 15종 중 4종에서 증가를 찾고 거짓 양성 없음. SPECjbb2000 누수(배송된 주문을 `orderTable`에서 지우지 않음)를 하루 만에 고쳤다. [P 17]
  2. *staleness*: 닿을 수 있지만 쓰지 않는 객체. 상한이 있는 쓸모없는 캐시는 늘지 않아도 stale이고, 늘어나는 큐는 stale이 아닐 수 있다. [P 18 Bell]
  3. *dominator*: 이것을 놓으면 무엇이 함께 풀리는가. [W 21]
     > "An object x dominates an object y if every path in the object graph from the start (or the root) node to y must go through x."

     > "Retained heap of X is the sum of shallow sizes of all objects in the retained set of X, i.e. memory kept alive by X."

     > "The edges in the dominator tree do not directly correspond to object references from the object graph."
- 워크숍의 "generational counts"(객체가 몇 번의 GC를 살아남았는지의 분포로 누수를 찾는 법)는 이름에 맞는 도구 자료를 찾지 못했다. 가장 가까운 것은 `-Xlog:gc+age=trace`, 반복 히스토그램, MAT의 `compare`다. 정의를 단정하지 말 것(확인 필요).
- 메인테이너가 제보자에게 건넨 질문이 힙 덤프 읽기의 모범이다. [C 패턴 6, OTel laurit, 2024]
  > "which map it is that is large - what kind of keys it has - why are there so many of them - can the keys be collected - if not, what keeps them alive"
- JFR로 보기: `path-to-gc-roots=true`를 주지 않으면 GC root 경로가 없다(두 기본 설정 모두 cutoff 0 ns). **ZGC라면 25.0.4+에서 이 이벤트가 아예 없으므로** 히스토그램·힙 덤프·asprof `--live`로 간다.
- 메타스페이스: `jcmd VM.classloader_stats`, `VM.metaspace`, MAT "Duplicate Classes". 전형적 원인은 ThreadLocal, JDBC 드라이버 등록, 끝나지 않은 스레드, 정적 캐시. 재배포가 없어도 런타임 클래스 생성(CGLIB, JAXB, 스크립트 엔진)은 늘린다.
- 네이티브: 힙 → Metaspace → NMT → 할당기 프로파일(jemalloc `jeprof`, asprof `nativemem`) → 스레드 덤프 순서(GOV.UK 사례). arena 환경 변수가 진짜 누수를 가릴 수 있다.
- **상한이 있는 캐시와 메모리가 제한된 캐시는 다르다**(Hibernate 4/5 쿼리 플랜 캐시, 엔트리 2048개). 크기가 들쭉날쭉하면 weigher로 제한한다. [C 패턴 5, 휴리스틱 11]
- 힙 덤프에는 비밀이 들어 있다. MAT의 `-redact` 내보내기를 함께 가르친다. JEP 536(27)은 JFR 쪽 이야기다.

## 2.4 GC 튜닝과 수집기 고르기

- 출발점 [W 1]
  > "The general recommendation is to use G1 with its default settings, eventually giving it a different pause-time goal and setting a maximum Java heap size by using -Xmx if desired."

  > "Avoid limiting the young generation size to particular values by using options like -Xmn, -XX:NewRatio and others because the young generation size is the main means for G1 to allow it to meet the pause-time. Setting the young generation size to a single value overrides and practically disables pause-time control."
- 플래그는 지우고 다시 잰다. 물려받은 플래그는 27에서 JVM을 못 뜨게 할 수 있다(0.1).
- 정지 목표를 낮추면 처리량을 낸다. Spark 1.5.1에서 `MaxGCPauseMillis` 200이면 2분, 1이면 4분이라는 제보(JDK 7/8 시절). [C 휴리스틱 6]

**Cai 외(ISPASS 2022): 수집기 비용의 하한** [P 13] OpenJDK 17, DaCapo 16종 기하평균, 8코어 i9-9900K, 20회. 힙은 최소 힙의 배수.

| 수집기 | 시간 오버헤드 2.4배 힙 | CPU 사이클 2.4배 | 시간 6.0배 | CPU 사이클 6.0배 | STW에 쓴 벽시계 시간 2.4배 |
|---|---|---|---|---|---|
| Serial | 14% | 6% | 9% | 4% | 3.7% |
| Parallel | 7% | 12% | 3% | 5% | 2.1% |
| G1 | 11% | 17% | 6% | 9% | 1.6% |
| Shenandoah | 64% | 54% | 23% | 33% | 0.2% |
| ZGC (비세대형) | 82% | 92% | 23% | 34% | 0.1% |

  > "low pause times do not automatically confer low application latencies" (p. 10. 원문에서는 "However," 뒤에 이어진다 [V])

**Zhao 외(PLDI 2022): 가장 짧은 정지가 가장 나쁜 지연일 수 있다** [P 14] OpenJDK 11, lusearch, 빠듯한 1.3배 힙.

| 수집기 | QPS | 99.99% 질의 지연 | 99% GC 정지 |
|---|---|---|---|
| G1 | 112 K | 15.9 ms | 0.9 ms |
| Shenandoah | 15 K | 127.8 ms | 0.3 ms |
| LXR | 119 K | 13.1 ms | 1.4 ms |
| Shenandoah, 10배 힙 | 170 K | 16.6 ms | 0.6 ms |

- DaCapo Chopin(ASPLOS 2025, OpenJDK 21, Zen 4, 22종) [P 24]: 최선의 경우에도 GC 오버헤드 하한이 벽시계 9%(G1, Parallel), 총 CPU 15%(Serial). 총 CPU는 Serial, Parallel, G1, Shenandoah, ZGC 순으로 커진다. cassandra에서 G1은 2배 힙의 벽시계 오버헤드가 약 10% 아래였지만 CPU 오버헤드는 3배 힙에서도 60%였다 [V]. **놀고 있는 코어가 비용을 숨겼다.** 파드의 quota에서는 숨길 곳이 없다는 것은 우리 추론이지 논문의 말이 아니다. h2의 요청 지연은 2배와 6배 힙 모두에서 Shenandoah·ZGC·GenZGC가 Parallel·G1보다 나빴다.
- 자동 선택기 BestGC는 범주(동시/비동시)를 약 86%, 정확한 최선의 수집기를 약 52% 맞혔다. **수집기 선택 흐름도에 대한 경고**로 쓴다. [S 4]
- 로그에서 볼 것: `Pause Full (G1 Compaction Pause)`, `Evacuation Failure`, `Humongous regions: X->Y`, 할당률, Full GC 뒤 점유.
  `[9,740s][info ][gc] GC(26) Pause Young (Normal) (G1 Evacuation Pause) (Evacuation Failure: Allocation/Pinned) 2159M->402M(3000M) 6,108ms` (Oracle 가이드의 예)

## 2.5 컨테이너

**실측** `[L]` Docker, cgroup v2, 호스트 10 CPU aarch64, eclipse-temurin:25-jdk / 27-jdk, 플래그 없음. `–`는 기록하지 않은 값.

| 컨테이너 | JDK 25 GC | JDK 27 GC | 최대 힙(둘 다) | 초기 힙 25 / 27 |
|---|---|---|---|---|
| 1 CPU, 2 GB | **Serial** | G1 | 512 MB | – / 8 MB |
| 2 CPU, 1700 MB | **Serial** | G1 | 426 MB | – / 8 MB |
| 2 CPU, 1792 MB | G1 | G1 | 448 MB | – / 8 MB |
| 2 CPU, 2 GB | G1 | G1 | 512 MB | 32 MB / 8 MB |
| 4 CPU, 4 GB | G1 | G1 | 1 GB | – / 8 MB |
| 2 CPU, 200 MB | **Serial** | G1 | 100 MB (50%, MinRAMPercentage) | – / 8 MB |
| 1.5 CPU, 4 GB | G1, GC 스레드 2 (올림) | G1 | 1 GB | – / 8 MB |
| cpu-shares=512, 4 GB | G1, GC 스레드 9 (호스트 10 CPU 기준) | G1 | 1 GB | – / 8 MB |

- 27로 올리는 것은 **GC가 바뀌는 업그레이드**일 수 있다.
  > "If you do not specify a garbage collector on the command line then the JVM will always select G1, regardless of the number of processors and the available physical memory." (JEP 523)
- 설정한 값이 아니라 **실제로 잡힌 값**을 확인한다: `java -Xlog:os+container=trace -version`, `-XX:+PrintFlagsFinal`, `jcmd VM.flags`. 근거 사례는 JDK-8370572(3장).
- G1 자료구조 몫의 경험칙(Schatzl, 2022, 메일링 리스트): JDK 8 약 20%, 11 약 10%, 18 "(probably) around 5%". 21 이후 값은 없다.

## 2.6 프로파일링

- 표본의 조건 [P 22, PLDI 2010, 원문 확인 V]
  > "the profiler should sample all points in a program run with equal probability. If a profiler does not do so, it will end up with bias in its profile."
- **actionable**: 핫 메서드를 바꿨을 때 예측한 만큼 실행 시간이 변하는가. 네 프로파일러(xprof, hprof, jprofile, yourkit)가 가장 뜨거운 메서드에 합의한 것은 7종 중 3종이었다. [P 22]
- 13년 뒤에도 비슷하다(HotSpot 17.0.7, Are We Fast Yet 14종): 여섯 프로파일러가 모두 합의한 것은 3종뿐이지만 async-profiler·JFR·Honest Profiler끼리는 12종에서 합의했다. 평균 오버헤드 1~5.4%, 최악 7.8%. [P 23]
- **반복 가능하다고 맞는 것은 아니다.** 23에서 가장 일관된 편이던 JProfiler가 23b에서는 가장 부정확했다. [P 23, 23b]
- `DebugNonSafepoints` 없이 JFR은 대상 메서드 12개 중 7개를 찾고 추가된 시간을 4개에서만 잡았다. 25와 27 모두 기본은 꺼져 있고 JFR을 시작할 때 자동으로 켜는 제안(JDK-8307057)은 아직 Open이다 [V][L]. async-profiler는 JVM 시작 때 agent로 붙이면 필요한 디버그 정보를 스스로 켜지만, **실행 중에 붙이면 그 뒤에 컴파일된 메서드에만** 적용된다. 그래서 문서도 플래그를 권한다 [V].
- 실행 시간 표본의 함정 [W 35]: 32스레드가 동시에 도는 기기에서 JFR 기본 샘플러는 최대 19%만 표본으로 잡아 10 ms 간격이 실제로는 53 ms가 된다(Bechberger).
  > "Execution time does not necessarily reflect CPU time. A method that sorts an array, e.g., spends all of its time on the CPU." (Bechberger, 2025)

  > "It only samples threads that are currently executing Java code and not native code called from Java code." (JEP 509)
- CPU·wall·alloc·lock·nativemem은 서로 다른 질문이다. I/O 위주 서비스의 지연은 wall로 본다.
- 운영 간격: apangin은 50 ms를 권한다. JDK 21 GA와 virtual thread, JVMTI 에이전트 조합은 성능 문제가 알려져 있다. [C 휴리스틱 14]

## 2.7 측정과 진단 절차

- **지연과 처리량**: Little's Law(JEP 444의 설명이 쓰기 좋다). fan-out은 드문 느림을 흔한 느림으로 만든다. p99 1초인 서버 100대에 뿌리면 요청의 63%가 1초를 넘는다(1 − 0.99^100, 독립 가정의 산술). 실측은 구글 서비스에서 leaf 하나의 p99 10 ms, 모든 leaf가 끝나는 데 140 ms. [P 25]
  > "Even rare performance hiccups affect a significant fraction of all requests in large-scale distributed systems." (Dean & Barroso, 2013, p. 75)
- **Coordinated omission** [W 33, Gil Tene]
  > "Omission on it's own is not a big problem, as long as the omission is random. … However, when omission is coordinated with observed events, it can dramatically skew the statistical analysis of the remaining results."

  > "Since each connection will only begin to send a request after receiving a response, high latency responses result in the load generator coordinating with the server to avoid measurement during high latency periods." (wrk2 README)
  - closed loop 부하는 긴 정지를 표본 하나로 줄여 G1과 ZGC의 차이를 감춘다. 시스템이 정말 closed이고 클라이언트가 하나면 문제가 아니다.
  - 서버 안의 타이머도 같은 맹점이 있다. 정지 중 도착한 요청은 정지가 끝난 뒤에야 타이머가 시작된다. Pepperdine의 글이 이 논지를 잘 설명한다 [K, 2023-08-23]. 다만 **숫자는 가져오지 않는다**(0.2 C). 그의 표에서 쓸 수 있는 사실은 총 정지 300.839초(28,500초 실행, 500 tps) 동안 전체 질의의 약 1.06%가 정지 중에 도착했다는 것까지다.
- **해상도**: `System.nanoTime()`의 지연과 최소 증가 폭이 약 25–30 ns(2014, Linux). [W 37]
  > "you are unable to get a direct measurement of anything shorter than 30 ns" (Shipilëv, 2014)
- **편향은 잡음이 아니다.** 반복으로 없어지지 않는다. 설정(호스트, fork 순서, 힙 크기)을 바꿔 가며 잰다. [P 20]
- **통계**: 최고 기록이 아니라 여러 JVM 실행의 평균과 신뢰 구간. 흔한 방법은 비교의 **최대** 16%에서 오도했다(Jikes RVM). 구간이 겹치면 이겼다고 하지 않는다. JMH fork의 근거다. [P 19]
  > "prevalent methodologies can be misleading, and can even lead to incorrect conclusions" (Georges 외, 2007, abstract)
- **워밍업**: 반복별 값을 먼저 그려 본다. [P 21]
- **보고 규칙** [P 24]: 힙 크기를 바꿔 가며 최소 힙의 배수로 적는다, 정지가 아니라 사용자가 겪은 지연을 적는다, 분포를 적는다, 벽시계와 task clock을 **함께** 적는다.
- **하네스가 병목이 되지 않게 한다.** Pepperdine의 퍼즐에서 시간의 대부분은 측정 대상이 아니라 버퍼 없는 `DataInputStream` 읽기였다. [K, 2025-10-13, V]
- JMH가 스스로 찍는 문구 [C 논쟁 E]
  > "REMEMBER: The numbers below are just data. To gain reusable insights, you need to follow up on why the numbers are the way they are."
- **구조화된 진단**: jPDM은 이름과 존재, 취지까지만 쓸 수 있다. 책의 절차는 우리 것으로 제시한다.
  > "Engagements are structured around jPDM — the Java Performance Diagnostic Model — which I authored in 2008 and have refined across two decades of client work." (Pepperdine, kodewerk.com/application-tuning)

---

# 3. 대표 사례

오프닝과 실례로 쓸 만한 순서. 모든 수치는 분모와 함께 옮긴다.

| 사례 | 무엇이 일어났나 | 가르치는 것 | 출처 유형 |
|---|---|---|---|
| **Allegro "A comedy of errors"** (Kosmulski, 2018-05-07) | full GC가 15분마다 20초. ZooKeeper·네트워크 의심 → GC 플래그 튜닝(악화) → 힙을 보니 `CompletableFuture`가 데이터를 전부 붙들고 있음 → backpressure 누락 → 힙 12 GB에서 3 GB로(나중에 4 GB) `[의역]` | 플래그 전에 힙을 본다. Pepperdine이 글에 등장해 `G1MixedGCLiveThresholdPercent=100`을 제안했지만 full GC를 막지 못했다 `[의역]` | 커뮤니티/블로그 [C 패턴 9] |
| **netty #14598** (2024-12 → 2025-05) | "Adaptive: memory oom issue"로 보고된 것이 제보자 자신의 코드(slow h2 attack 때 요청 미해제)였다 | 제목과 결론이 반대. 라이브러리를 탓하기 전에 | 커뮤니티 [C 패턴 3] |
| **Fargate 최대 힙 5.31 GB** (adoptium #1389, 2025-12) | 4 GB 태스크, `MaxRAMPercentage=70`인데 최대 힙이 메모리보다 큼. JDK-8370572 | 설정이 아니라 실제 값을 확인. 25.0.3·21.0.11에서 수정 [V] | 커뮤니티 + JBS |
| **LinkedIn Venice** (Policzer, 2021-01-28) | 몇 주마다 OOM. NMT·jemalloc 프로파일 모두 누수 없음. RocksDB 할당 패턴의 glibc 단편화. jemalloc으로 교체 | RSS 증가 ≠ 누수 | 웹 [W 28] |
| **GOV.UK Verify** (2015-12-11) | 힙은 평평, 힙 밖이 3.5 GB까지. `jeprof`로 `Inflater.inflateBytes` 43.4%(1.02 GB). 압축된 jar에서 정적 자원을 서빙한 탓 | 네이티브 누수 진단 순서 | 웹 [W 29] |
| **Presto #8993** (2017) | 95노드, 힙 200 GB + 네이티브 50 GB. `MALLOC_ARENA_MAX=2`로 OOM 소멸(4·8도 없음, 16은 OOM). CPU 38.41일 대 38.69일(약 0.7%) | arena 상한의 값은 작다 | 웹/이슈 [W 30] |
| **Undertow + virtual threads** (spring-boot #39812, 2024-03) | 30초 만에 20 GB. 스레드별 캐시가 스레드 수만큼 늘어남. 누수는 나중에 수정됨 | 풀은 암묵적 상한이었다 | 커뮤니티 [C 패턴 10] |
| **Micrometer 카디널리티** (#4629, 2024-02) | `gql.query: 6764525` 같은 태그 폭증, 미터에 만료 없음 | 관측 도구가 누수가 된다 | 커뮤니티 [C 패턴 6] |
| **Micrometer #6086 + 코루틴** (2025-04, 미해결) | `SimpleObservation` 하나가 107 MB retained (chained scopes) | Kotlin 독자용 retained size 예. 원인은 미확정 | 커뮤니티 |
| **Hibernate 쿼리 플랜 캐시** (2015) | 1시간에 힙 630 MB, `SessionFactoryImpl`이 75% 초과. 길이가 변하는 IN 절 | 개수 상한 ≠ 메모리 상한 (Hibernate 4/5) | 커뮤니티 [C 패턴 5] |
| **SPECjbb2000 / Cork** (2007) | 완료된 주문을 `orderTable`에서 지우지 않음. 낯선 코드에서 하루 만에 발견·수정 | 고전적 누수의 최소 예 | 논문 [P 17] |
| **Allocation Disruption** (Pepperdine, 2023-11-11) | GC 오버헤드 1% 미만이라 GC 튜닝으로 p99를 못 움직임. 로깅 코드의 `Optional`과 큰 임시 버퍼(thread-local로)를 고침 → "a 20% increase in overall server capacity while reducing latency by 50%" | 할당률은 GC 비용만의 문제가 아니다. 스레드 풀 전제의 thread-local 해법은 virtual thread와 충돌한다(합성자 주) | 블로그 [K][V]. 고객 비공개, 저자의 보고 |
| **Uber Hive Metastore** `[의역]` | 1 ms로 잘못 잡힌 JMX 수집 간격을 고치자 GC 2,258 → 143회(측정 창 미확인) | 튜닝보다 원인 제거 | 웹 [W 25]. 인용 금지 |
| **Netflix 세대형 ZGC** (Thomas, 2024-03-06, JDK 21) | 아래 | 언제 ZGC가 이기나 | 웹 [W 23][V] |
| **Morling 4 GB 서비스** (2025-09-17, JDK 25) | 1,000 req/s, 4 CPU/4 GB. p99까지 같고 p99.9·p99.99에서 ZGC 유리. 할당 약 30 GB/s(16코어)에서는 allocation stall로 **G1 우위** | 언제 ZGC가 지나 | 웹 [W 27] |
| **AWS EMR HBase** (2025-08-19, JDK 21, YCSB 10억 행) | 7시간에 긴 정지 75회 대 0회. 가동률 98.08% → 99.99% | 벤더 벤치마크, 실서비스 아님 | 웹 [W 26] |
| **JetBrains COH** (Kulakov, 2026-11, IDEA 2026.2.3, JBR 25.0.4) | 아래 | 힙 절약 ≠ RSS 절약 | 웹 [W 24] |
| **LinkedIn 피드** (2014, JDK 7u51, ParNew/CMS) | p99.9 100 → 60 ms, young 정지 80 → 40–60 ms | 절차만. 플래그는 폐기됨 | 웹 [W 31] |

**인용**
> "Lo and behold, we were actually loading all data into memory." (Allegro)

> "I started tuning garbage collection in order to avoid full GC before checking in detail what was really going on. This is a common trap" (Allegro)

> "We finally analyzed it and confirmed that it was our own code problem." (linking12, netty #14598, 2025-05-19)

> "I am sorry that many projects are afraid to use Adaptive because of this post." (같은 사람)

> "heap size is ~`5.31GB` - which is incorrect and even more than the memory available for the ECS Fargate task." (sebastianfeduniak, 2025-12-04)

> "Even though the Java heap size limit was appropriate relative to the resources of the Docker pod, each test generated a Kubernetes OOMKilled error." (Mendelovich, Proofpoint, 2025-07-11 [V])

> "We did find something though. When we used jemalloc, the problem went away. Resident Memory was no longer perpetually increasing and remained stable." (LinkedIn Venice)

> "my application's memory usage increased to 20GB in just 30 seconds." (Tythor, spring-boot #39812)

> "When using thread pools, they usually have an upper bound for the size, limiting the maximum resource consumption. Unpooled virtual threads don't have that." (mhalbritter, Spring Boot 팀)

> "More than half of our critical streaming video services are now running on JDK 21 with Generational ZGC" (Netflix, 2024)

> "In the worst case we evaluated, non-generational ZGC caused 36% more CPU utilization than G1 for the same workload. That became a nearly 10% improvement with generational ZGC." (Netflix)

> "For the workloads that have performed better with G1 vs ZGC, we’ve found that they tend to be more throughput oriented, with very spiky allocation rates and long running tasks holding objects for unpredictable periods." (Netflix)

> "Removing pauses as a concern allowed us to remove array pooling mitigations, freeing hundreds of megabytes of memory for allocations." (Netflix)

> "ZGC has a fixed overhead 3% of the heap size, requiring more native memory than G1." (Netflix)

> "This means that the collector can’t free up memory fast enough in order to keep up with the application allocating new objects at such a high rate. In that situation, ZGC will stall allocations until memory has become available again." (Morling)

**JetBrains 측정** (COH 끔 대비 켬, 구성마다 3회)

| 지표 | Petclinic (Xmx 2048m) | Monorepo (Xmx 4096m) |
|---|---|---|
| RSS | −1.25% | +0.33% (Welcome 화면은 +3.22%) |
| 힙 객체(모델) | −6.3% | −8.2 ~ −8.4% |
| 할당량 | 671.2 → 612.3 MiB (−8.8%) | 5,241.6 → 4,558.2 MiB (−13.0%) |
| 동작 가능한 최소 -Xmx | 400 → 376 MiB (−6%) | 1,888 → 1,568 MiB (−17%) |

> "At identical -Xmx limits, compact headers produced no statistically significant or consistent reduction in overall RSS." (Kulakov, JetBrains)

**humongous 사례**: 72 MB 객체에 연속 region 36개가 필요한데 없었다(JDK 7u40, 5 GB 힙, 2016). 17에서 21로 올린 뒤 점유가 튄 사례(2025-05)는 재현 코드가 있고 JDK-8355972로 이어졌으며 2026-12-26 현재 Open [V]. [C 패턴 7]

---

# 4. 논쟁점

**A. 작은 힙에서도 G1인가** (미해결, 실험 6)
- 찬성: Beckwith(2025-03-17), SPECjbb2015, 1~2코어·2 GB 컨테이너, `-Xmx`만 지정. max_jOPS가 Serial의 1코어 1.78배, 2코어 2.84배. 512 MB 힙에서 Serial은 OOM. JDK 버전은 메일에 없다.
  > "G1 is not the best everywhere, but we think it is certainly the best to start off with." (Schatzl, 2026-08-10, JDK 27)
- 반대: Pepperdine
  > "I believe I did mentioned that I have benchmarks that do better with the serial collector with smaller heaps. It isn't an outright objection but more of another data point." (2025-06-24, hotspot-gc-dev)
- 화해: Schatzl은 Serial이 full GC가 없는 동안 좋고 잦아지면 G1이 앞선다고 정리했다 `[의역]`. **버전과 full GC 빈도를 밝히지 않은 비교는 의미가 없다.**

**B. ZGC면 끝인가**: 이기는 곳은 꼬리 지연과 큰 힙(Netflix, EMR), 지는 곳은 처리량 위주·아주 급한 할당·빠듯한 힙(Netflix의 예외, Morling, P 13·14·24). 논문 대부분은 비세대형 ZGC다. 24의 h2만 GenZGC를 포함하며 거기서도 G1보다 나빴다. DaCapo는 유휴 기기 위의 작은 힙이라 Netflix 결과와 직접 모순되지 않는다.

**C. NMT와 JFR을 운영에 켜 둘까** (수치 미해결, 실험 5·13)
> "the overhead is quite small; 5-10% is definitely a large overestimation" (apangin, 2022, NMT)

> "The overhead of JFR is very low, less than 1%, and it has been designed to be safe to have always on in production." (Oracle Troubleshooting Guide 25)

**D. 할당을 줄이면 빨라지나**
- 풀링하지 말라: pron(Oracle Java 팀), 2026-09-04
  > "Don't try to help the GC by pooling objects. Mutating old objects can be expensive, while allocating new ones is cheap (at least for objects that don't do some exceptionally expensive initialisation)."
- 예외: 큰 중간 버퍼
  > "Where pooling does sometimes win is for stuff like intermediate buffers for compression or decompression, since a Java alloc will zero the memory" (marginalia_nu, 2026-09-04)
- 할당률이 진짜 문제였던 사례: Pepperdine(3장), JBox2d 4배(2011, JDK 6). 화해: **풀링은 답이 아닌 경우가 많지만, 불필요한 할당을 없애는 것은 별개다.**
- 낡는 손튜닝: Java 8에서 약 10% 얻은 최적화가 11에서 15% 손해였다는 일화(pron). 회사명 없음, 일화로만.

**E. 운영에서 힙 덤프를 뜰까**: 멈춤과 크기, 민감 정보 대 포렌식. 중간 해법은 히스토그램 비교와 JFR(단 ZGC 주의)이고, 덤프를 넘길 때는 가린다. fahimfarookme는 마스킹 도구 제작자라는 이해관계를 밝힌다.

**F. 프로파일러를 믿을까**
> "Unfortunately, none. Mapping PC addresses back to bytecode indices has always been problematic." (apangin, 어느 JDK를 믿을 수 있느냐는 질문에, 2023)

결론: 비싼 결정은 두 번째 도구로 확인하고, 고친 뒤 예측이 맞았는지 본다. apangin은 async-profiler의 저자다.

**G. `-Xms = -Xmx`**: 찬성은 물리 메모리를 미리 확보하고 확장 비용을 없앤다는 것(Hohensee 2019; Netflix도 기본 설정이 같은 크기 + `AlwaysPreTouch` [V]). 반대는 값을 잘못 고르면 JVM이 보정하지 못한다는 것. 27에서 `-Xms` 없이는 8 MB에서 시작하는 점과, JEP 545·546(28)이 "neither necessary nor desirable"로 가는 방향을 함께 적는다.

**H. `System.gc()`와 `DisableExplicitGC`**: 끄면 direct buffer 회수가 늦어질 수 있다(the8472, 2015). direct buffer를 많이 쓰는지로 갈라 설명한다. `ExplicitGCInvokesConcurrent`가 중간 선택지다(25 기본 false).

**I. 아직도 GC를 신경 써야 하나**: 서문 소재
> "Are people still dealing with GC issues? I find that it basically just more or less works out of the box on modern JVMs." (kasperni, 2026-08-13)

수집된 패턴 대부분은 GC 알고리즘이 아니라 **보유량과 힙 밖 메모리** 문제다. 책의 범위를 정당화한다.

**J. String deduplication**: JEP 192는 평균 약 10% 힙 절감을 "calculated average"로 예상(2014), Uber Presto는 끄는 쪽이 나았다 `[의역]`. 재고 결정한다.

---

# 5. 현장 노하우

1. 플래그를 만지기 전에 힙에 무엇이 있는지 본다.
   > "You should never use any JVM flags without knowing what consequences they may produce." (Ślusarski, 2026-08-19)
2. JDK를 올리기 전에 `-XX:+PrintCommandLineFlags`로 지금 GC를, 새 JDK에서 기존 플래그로 `java <flags> -version`이 뜨는지를 확인한다.
3. 컨테이너 예산은 힙이 아니라 합으로 짠다. 힙 + Metaspace + 코드 캐시 + 스레드 스택 + direct + GC 자료구조 + malloc 여유.
4. 캐시는 `maximumSize`/weigher로 제한하고 soft reference에 맡기지 않는다.
   > "It is always preferred to use maximumSize because soft references have tended to cause problems in practice." (ben-manes, 2021)
5. 프로파일링에는 `-XX:+UnlockDiagnosticVMOptions -XX:+DebugNonSafepoints`를 켠다.
6. 메모리 최적화의 기준값은 ns가 아니라 B/op와 retained size다.
7. COH 이득은 `-Xmx`를 함께 줄여야 RSS에 나타난다.
8. GC를 비교할 때는 고정 도착률 부하, p99.9까지, CPU 시간과 함께.
9. zsh에서는 `'-Xlog:gc*'`를 따옴표로 묶는다. 예제는 항상 따옴표로.
10. THP는 `madvise` 설정과 버전(G1은 25.0.2+)을 확인한다. ZGC는 `shmem_enabled`도 본다(Netflix [V]).
11. arena 상한은 증상을 가릴 수 있으니 네이티브 누수를 먼저 배제한다.
   > "It's also possible that there is a native memory leak. A common problem is native memory leaks caused by not closing a ZipInputStream/GZIPInputStream." (Lari Hotari, 2016)

---

# 6. 참고문헌

읽은 정도를 함께 적는다. 책의 참고문헌은 이 목록에서 실제로 인용한 것만 옮긴다.

## 공식 문서 (웹)
- Oracle. *HotSpot Virtual Machine Garbage Collection Tuning Guide, Release 25*. https://docs.oracle.com/en/java/javase/25/gctuning/ (2025)
- Oracle. *Troubleshooting Guide, Release 25: Troubleshooting Memory Leaks*. https://docs.oracle.com/en/java/javase/25/troubleshoot/troubleshooting-memory-leaks.html
- Oracle. *Java Virtual Machine Guide 25*: Performance Enhancements https://docs.oracle.com/en/java/javase/25/vm/java-hotspot-virtual-machine-performance-enhancements.html · Native Memory Tracking https://docs.oracle.com/en/java/javase/25/vm/native-memory-tracking.html
- Oracle. *The java Command* (JDK 25). https://docs.oracle.com/en/java/javase/25/docs/specs/man/java.html
- OpenJDK JEPs, https://openjdk.org/jeps/{n}: 192, 387, 401, 404, 421, 423, 439, 444, 450, 454, 471, 474, 475, 483, 490, 491, 498, 509, 514, 515, 516, 518, 519, 520, 521, 522, 523, 534, 535, 536, 544, 545, 546
- OpenJDK Bug System, https://bugs.openjdk.org/browse/JDK-{n}: 8048180, 8212084, 8227106, 8238686, 8247843, 8281181, 8287061, 8293114, 8307057, 8316991, 8343782, 8351405, 8355972, 8364638, 8366434, 8370572, 8371986, 8382740 (수정 버전과 백포트는 REST API로 2026-12-26 확인)
- Eclipse Memory Analyzer Help 1.17. https://help.eclipse.org/latest/topic/org.eclipse.mat.ui.help/concepts/dominatortree.html (shallowretainedheap.html, gcroots.html)
- async-profiler 4.6 문서. https://github.com/async-profiler/async-profiler (README, docs/ProfilingModes.md, docs/Troubleshooting.md)
- OpenJDK JMH. https://github.com/openjdk/jmh · JOL. https://github.com/openjdk/jol
- Kotlin 문서 2.5.0 (2026): https://kotlinlang.org/docs/ 의 inline-classes, inline-functions, sequences, numbers, arrays, whatsnew20, whatsnew25

## 블로그·엔지니어링 글 (웹)
- Shipilëv, Aleksey. *JVM Anatomy Quarks* #4, #10, #12, #13, #16, #18, #23, #24, #29. https://shipilev.net/jvm/anatomy-quarks/ (갱신 2019–2021) · *Java Objects Inside Out*. https://shipilev.net/jvm/objects-inside-out/ · *Nanotrusting the Nanotime* (2014). https://shipilev.net/blog/2014/nanotrusting-nanotime/
- Schatzl, Thomas. *JDK 25 G1/Parallel/Serial GC changes* (2025-08-12). https://tschatzl.github.io/2025/08/12/jdk25-g1-serial-parallel-gc-changes.html · *JDK 27 …* (2026-08-10). https://tschatzl.github.io/2026/08/10/jdk27-g1-serial-parallel-gc-changes.html · *Card Table Card Size Shenanigans* (2022-02-15) · *Heap Regions X-Large* (2021-11-15)
- Lidén, Per. https://malloc.se/blog/zgc-jdk16 (2021-03-22) · https://malloc.se/blog/zgc-softmaxheapsize (2020-07-02)
- Stüfe, Thomas. *What is Metaspace?* (2019-03-26). https://stuefe.de/posts/metaspace/what-is-metaspace/ · *What is Compressed Class Space?* (2019-03-27)
- Pepperdine, Kirk. Kodewerk: https://www.kodewerk.com/workshops/ · /application-tuning/ · *Is your reported p99 wrong?* (2023-08-23). https://www.kodewerk.com/java/performance/2023/08/23/wheres_the_latency.html · *Allocation Disruption* (2023-11-11). https://www.kodewerk.com/java/performance/2023/11/11/allocation_disruption.html · *A Solution to a Puzzling Performance Puzzler* (2025-10-13) · *Nulling Out References Won't Help Your Garbage Collector* (2026-07-05)
- Thomas, Danny (Netflix). *Bending pause times to your will with Generational ZGC* (2024-03-06). https://netflixtechblog.com/bending-pause-times-to-your-will-with-generational-zgc-256629c9386b (미러로 대조)
- Morling, Gunnar. *Lower Java Tail Latencies With ZGC* (2025-09-17). https://www.morling.dev/blog/lower-java-tail-latencies-with-zgc/
- Kulakov, Igor (JetBrains). *Where did the saved bytes go?* (2026-11). https://blog.jetbrains.com/idea/2026/11/where-did-the-saved-bytes-go-compact-object-headers-in-intellij-idea/
- Chaudhary, Kandasamy (AWS). EMR HBase와 generational ZGC (2025-08-19). https://aws.amazon.com/blogs/big-data/improve-amazon-emr-hbase-availability-and-tail-latency-using-generational-zgc
- Policzer, Zac (LinkedIn). *Taming memory fragmentation in Venice with Jemalloc* (2021-01-28). https://www.linkedin.com/blog/engineering/infrastructure/taming-memory-fragmentation-in-venice-with-jemalloc
- GOV.UK Verify. *Using jemalloc to get to the bottom of a memory leak* (2015-12-11). https://technology.blog.gov.uk/2015/12/11/using-jemalloc-to-get-to-the-bottom-of-a-memory-leak/
- LinkedIn. *Garbage Collection Optimization for High-Throughput and Low-Latency Java Applications* (2014). https://engineering.linkedin.com/garbage-collection/garbage-collection-optimization-high-throughput-and-low-latency-java-applications
- Uber `[의역]`. *Tricks of the Trade: Tuning JVM Memory for Large-scale Services* (2020-02-26). https://www.uber.com/en-US/blog/jvm-tuning-garbage-collection/
- Wakart, Nitsan. *Safepoints: Meaning, Side Effects and Overheads* (2015-12-14). http://psy-lob-saw.blogspot.com/2015/12/safepoints.html · *Why (Most) Sampling Java Profilers Are Fucking Terrible* (2016-02-24). http://psy-lob-saw.blogspot.com/2016/02/why-most-sampling-java-profilers-are.html
- Bechberger, Johannes. *Java 25's new CPU-Time Profiler (1)* (2025-06-11). https://mostlynerdless.de/blog/2025/06/11/java-25s-new-cpu-time-profiler-1/
- Tene, Gil. Coordinated omission 스레드 (2013). https://groups.google.com/g/mechanical-sympathy/c/icNZJejUHfE · wrk2. https://github.com/giltene/wrk2
- Kosmulski, Michał (Allegro). *A comedy of errors. Debugging Java memory leaks* (2018-05-07). https://blog.allegro.tech/2018/05/a-comedy-of-errors-debugging-java-memory-leaks.html
- Ślusarski, Krzysztof (2026-08-19). https://krzysztofslusarski.github.io/2026/08/19/g1barrier.html
- Mendelovich, Liran (Proofpoint). *Direct Memory and Container OOMKilled Errors* (2025-07-11). https://www.proofpoint.com/us/blog/engineering-insights/direct-memory-and-container-oomkilled-errors
- *JDK 27 performance update* (2026-09-28). https://inside.java/2026/09/28/performance-update-jdk27/

## 논문
| # | 서지 | 읽은 정도 |
|---|---|---|
| P1 | Wulf, McKee. Hitting the Memory Wall. SIGARCH CAN 23(1), 1995. DOI 10.1145/216585.216588 | 전문 |
| P2 | Thompson, Farley, Barker, Gee, Stewart. Disruptor. LMAX 기술 문서, 2011-05. https://lmax-exchange.github.io/disruptor/files/Disruptor-1.0.pdf | 전문, 리뷰 없음 |
| P3 | Mitchell, Sevitsky. The Causes of Bloat, The Limits of Health. OOPSLA 2007. 10.1145/1297027.1297046 | 전문 |
| P4 | Shacham, Vechev, Yahav. Chameleon. PLDI 2009. 10.1145/1542476.1542522 | 전문 |
| P5 | Choi 외. Escape Analysis for Java. OOPSLA 1999. 10.1145/320384.320386 | 전문 |
| P6 | Stadler, Würthinger, Mössenböck. Partial Escape Analysis and Scalar Replacement for Java. CGO 2014. 10.1145/2544137.2544157 | 전문 |
| P7 | Lieberman, Hewitt. A Real-Time Garbage Collector Based on the Lifetimes of Objects. CACM 26(6), 1983. 10.1145/358141.358147 | 전문 |
| P8 | Ungar. Generation Scavenging. 1984. 10.1145/800020.808261 | 전문 |
| P9 | Detlefs, Flood, Heller, Printezis. Garbage-First Garbage Collection. ISMM 2004. 10.1145/1029873.1029879 | 전문 |
| P10 | Flood 외. Shenandoah. PPPJ 2016. 10.1145/2972206.2972210 | **초록만** |
| P11 | Yang, Wrigstad. Deep Dive into ZGC. TOPLAS 44(4), 2022. 10.1145/3538532 | **초록만** |
| P12 | Hertz, Berger. Quantifying the Performance of GC vs. Explicit Memory Management. OOPSLA 2005. 10.1145/1094811.1094836 | 전문 |
| P13 | Cai, Blackburn, Bond, Maas. Distilling the Real Cost of Production Garbage Collectors. ISPASS 2022. arXiv 2112.07880 | 전문 |
| P14 | Zhao, Blackburn, McKinley. Low-Latency, High-Throughput Garbage Collection. PLDI 2022. 10.1145/3519939.3523440 · 후속 OOPSLA 2025. 10.1145/3764118 | 전문 |
| P15 | Tavakolisomeh 외. Heap Size Adjustment with CPU Control. MPLR 2023. 10.1145/3617651.3622988 | 전문 |
| P16 | Lengauer, Tarjan. A Fast Algorithm for Finding Dominators in a Flowgraph. TOPLAS 1(1), 1979. 10.1145/357062.357071 | 전문 |
| P17 | Jump, McKinley. Cork. POPL 2007. 10.1145/1190216.1190224 · 확장판 10.1002/spe.945 | 확장판 전문 |
| P18 | Bond, McKinley. Bell. ASPLOS 2006. 10.1145/1168857.1168866 | 전문 |
| P19 | Georges, Buytaert, Eeckhout. Statistically Rigorous Java Performance Evaluation. OOPSLA 2007. 10.1145/1297027.1297033 | 전문 |
| P20 | Mytkowicz, Diwan, Hauswirth, Sweeney. Producing Wrong Data Without Doing Anything Obviously Wrong! ASPLOS 2009. 10.1145/1508244.1508275 | 전문 |
| P21 | Barrett 외. Virtual Machine Warmup Blows Hot and Cold. OOPSLA 2017. 10.1145/3133876 | 전문 |
| P22 | Mytkowicz, Diwan, Hauswirth, Sweeney. Evaluating the Accuracy of Java Profilers. PLDI 2010. 10.1145/1806596.1806618 | 전문 |
| P23 | Burchell, Larose, Kaleba, Marr. Don't Trust Your Profiler. MPLR 2023. 10.1145/3617651.3622985 | 전문 |
| P23b | Burchell, Marr. Divining Profiler Accuracy. OOPSLA 2025. 10.1145/3763180 | 전문 |
| P24 | Blackburn 외. Rethinking Java Performance Analysis. ASPLOS 2025. 10.1145/3669940.3707217 | 전문(부록 제외) |
| P25 | Dean, Barroso. The Tail at Scale. CACM 56(2), 2013. 10.1145/2408776.2408794 | 전문 |
| S1 | Zhao, Blackburn. Deconstructing the Garbage-First Collector. VEE 2020. 10.1145/3381052.3381320 | 전문 |
| S2 | Malloy, Jantz, Jones. Opportunistic ZGC. arXiv 2609.15558v2, 2026-09-22 | 전문, **preprint** |
| S3 | Bruno 외. Dynamic Vertical Memory Scalability for OpenJDK Cloud Applications. ISMM 2018. 10.1145/3210563.3210567 | 전문. 뒤에 나온 uncommit 기능 이전 이야기 |
| S4 | Tavakolisomeh, Bruno, Ferreira. BestGC. IEEE Access 11, 2023. 10.1109/ACCESS.2023.3294398 | 초록·서론 |

## 커뮤니티
본문에서 인용한 스레드의 URL·작성자·날짜는 `research/community.md`의 해당 패턴/휴리스틱/논쟁 항목에 있다. 인용할 때 그 항목에서 URL을 옮긴다.

---

# 7. 리서치 한계

- **접근하지 못한 것**: Reddit 전체, Uber 원문(합성 때도 실패), Netflix 원 사이트(미러로 대조), wiki.openjdk.org, 유료 논문 네 편(LeakBot, Patterns of Memory Inefficiency, Bacon 외 2002, Kawachiya 외 2008). *Patterns of Memory Inefficiency*(ECOOP 2011)는 메모리 효율 장에 가장 아쉬운 공백이다.
- **자료가 없거나 얇은 주제**: JMX, IPC, generational counts, Shenandoah 실사례, Kotlin 운영 사례, Hibernate 6+ (0.3).
- **실측의 한계**: 기기 한 대, aarch64뿐, 반복이 적다. 크기·B/op·선택된 GC·이벤트 유무 같은 결정적 값만 책에 쓴다. macOS의 Docker에서는 `perf_events`가 막힐 수 있다(async-profiler는 `ctimer`로 대체).
- **커뮤니티 편중**: 추천이 많은 Stack Overflow 답은 JDK 7~11 시절이고 영어뿐이다. 발언자 다수가 도구나 JDK의 개발자다.
- **합성 때 다시 연 원문**: JEP 401·444·491·509·518·519·523·534·546, 논문 13·22·23·23b·24의 해당 구절, Netflix 미러, Proofpoint, Kodewerk 페이지, JBS 이슈, async-profiler 문서. 나머지는 리서처의 대조를 따랐다.
- 실패한 리서처 없음.

---

# 부록 A. 튜닝 플래그 (JDK 25 기본값과 상태)

> `research/web.md` B절을 옮기고 합성 때 확인한 정정 하나(`UseGCOverheadLimit`)를 반영했다. 상태: P=product, D=diagnostic(`-XX:+UnlockDiagnosticVMOptions` 필요), E=experimental(`-XX:+UnlockExperimentalVMOptions` 필요), M=manageable(`jcmd <pid> VM.set_flag`로 실행 중 변경).
>
> **[실측]** `java -XX:+UnlockDiagnosticVMOptions -XX:+UnlockExperimentalVMOptions -XX:+PrintFlagsFinal -version`, 25.0.5.1 (Liberica LTS), macOS aarch64, 32 GB / 10 CPU. 상태: P=product, D=diagnostic(`-XX:+UnlockDiagnosticVMOptions` 필요), E=experimental(`-XX:+UnlockExperimentalVMOptions` 필요), M=manageable(`jcmd <pid> VM.set_flag`로 실행 중 변경). "ergo"는 기기에 따라 달라짐. 27 열은 값이 다를 때만 적는다.

## A. 힙 크기·컨테이너
| 플래그 | 25 기본값 | 상태 | 27 |
|---|---|---|---|
| MaxRAMPercentage | 25 | P | |
| MinRAMPercentage | 50 (작은 머신의 **최대** 힙 비율. 이름과 달리 최소 힙이 아님) | P | |
| InitialRAMPercentage | 1.5625 | P | 0 |
| MaxRAM | 128 GB | P | 제거(무시) |
| SoftMaxHeapSize | = Xmx | P, M | |
| Min/MaxHeapFreeRatio | 40 / 70 | P, M | G1 0 / 100 |
| AlwaysPreTouch | false | P | |
| UseLargePages / UseTransparentHugePages | false / false (THP는 Linux 전용) | P | |
| UseNUMA | false | P | |
| ActiveProcessorCount | -1 (자동) | P | |
| UseContainerSupport | true (Linux 전용) | P | |

## A. 객체 레이아웃·TLAB
| 플래그 | 25 기본값 | 상태 | 27 |
|---|---|---|---|
| UseCompactObjectHeaders | **false** | P | **true** |
| UseCompressedOops | true (ergo, 힙이 약 32 GB 미만일 때) | P | |
| UseCompressedClassPointers | true | P, deprecated | obsolete |
| ObjectAlignmentInBytes | 8 | P | |
| UseTLAB / ResizeTLAB | true / true | P | |
| TLABSize / MinTLABSize | 0 (자동) / 2048 | P | |
| TLABWasteTargetPercent | 1 | P | |
| TLABRefillWasteFraction | 64 | P | |
| UseStringDeduplication | false | P | |
| StringDeduplicationAgeThreshold | 3 | P | |
| CompactStrings | true | P | |
| StringTableSize | 65536 | P | |
| AutoBoxCacheMax | 128 | P(C2) | |

## A. G1
| 플래그 | 25 기본값 | 상태 | 27 |
|---|---|---|---|
| UseG1GC | ergo (서버급 기기에서 true) | P | 항상 기본 |
| MaxGCPauseMillis | 200 | P | |
| GCTimeRatio | 12 (G1) | P | 24 (26부터) |
| G1HeapRegionSize | ergo: 최대 힙/2048을 2의 거듭제곱으로, 1–32 MB. 수동 지정은 512 MB까지 | P | |
| G1ReservePercent | 10 | P | |
| InitiatingHeapOccupancyPercent | 45 (적응형이면 초기값일 뿐) | P | 이름 `G1IHOP`, 45 |
| G1UseAdaptiveIHOP | true | P | |
| G1NewSizePercent / G1MaxNewSizePercent | 5 / 60 | **E** | |
| G1MixedGCLiveThresholdPercent | 85 | **E** | |
| G1HeapWastePercent | 5 | P | |
| G1MixedGCCountTarget | 8 | P | |
| G1RSetUpdatingPauseTimePercent | 10 | P | |
| G1PeriodicGCInterval | 0 (꺼짐) | P, M | |
| GCCardSizeInBytes | 512 | P | |
| MaxTenuringThreshold / TargetSurvivorRatio / SurvivorRatio | 15 / 50 / 8 | P | |
| ParallelRefProcEnabled | true | P | 제거(무시) |
| SoftRefLRUPolicyMSPerMB | 1000 | P | |
| UseGCOverheadLimit / GCTimeLimit / GCHeapFreeLimit | true / 98 / 2 (**G1에는 25.0.3부터 유효**. GA~25.0.2는 Parallel만) | P | G1에서도 유효 |
| ExplicitGCInvokesConcurrent / DisableExplicitGC | false / false | P | |

## A. ZGC / Shenandoah
| 플래그 | 25 기본값 | 상태 |
|---|---|---|
| ZUncommit / ZUncommitDelay | true / 300 s | P |
| ZCollectionInterval | 0 | P |
| ZAllocationSpikeTolerance | 2.0 | P |
| ZFragmentationLimit | 5 | P |
| ZYoungCompactionLimit | 25 | P |
| ZProactive | true | P |
| ZTenuringThreshold | -1 (자동) | D |
| ShenandoahGCMode | satb (28에서 generational 예정) | P |
| ShenandoahGCHeuristics | adaptive | P |

## A. Metaspace·네이티브·코드 캐시
| 플래그 | 25 기본값 | 상태 |
|---|---|---|
| MaxMetaspaceSize | 무제한 | P |
| MetaspaceSize | 약 21 MB (22020096, 첫 Metaspace GC 문턱) | P |
| CompressedClassSpaceSize | 1 GB (예약 공간) | P |
| MaxDirectMemorySize | 0 → 실제로는 최대 힙 크기까지 | P |
| TrimNativeHeapInterval | 0 (꺼짐, Linux glibc 전용) | P |
| ReservedCodeCacheSize | 240 MB, 세그먼트 분할 (non-nmethod 약 5.6 / profiled 117 / non-profiled 117 MB) | P |
| UseCodeCacheFlushing | true | P |
| NativeMemoryTracking | off | P |
| ThreadStackSize (`-Xss`) | java 맨페이지: Linux/x64 1024 KB, Linux/AArch64 2048 KB. **[실측]** Temurin 25 Linux aarch64는 2040 KB 보고 | P |

## A. JIT
| 플래그 | 25 기본값 | 상태 |
|---|---|---|
| TieredCompilation | true | P |
| Tier3 Invocation / MinInvocation / Compile / BackEdge Threshold | 200 / 100 / 2000 / 60000 | P |
| Tier4 Invocation / MinInvocation / Compile / BackEdge Threshold | 5000 / 600 / 15000 / 40000 | P |
| MaxInlineSize | 35 바이트코드 | P |
| FreqInlineSize | 325 바이트코드 | P |
| MaxInlineLevel | 15 | P |
| InlineSmallCode | 2500 (네이티브 바이트, 플랫폼별) | P |
| DoEscapeAnalysis / EliminateAllocations / EliminateLocks | true | P |
| EliminateAllocationArraySizeLimit | 64 (원소) | P |
| ReduceAllocationMerges | true | D |
| TypeProfileWidth | 2 | P |
| PerMethodRecompilationCutoff / PerBytecodeRecompilationCutoff | 400 / 200 | P |
| OmitStackTraceInFastThrow | true | P |
| DontCompileHugeMethods | true (8000 바이트코드 초과 메서드 컴파일 안 함) | P |
| PrintCompilation / PrintInlining / PrintAssembly | false | P / D / D |

## A. Safepoint·진단
| 플래그 | 25 기본값 | 상태 |
|---|---|---|
| GuaranteedSafepointInterval | 0 | D |
| UseCountedLoopSafepoints / LoopStripMiningIter | true / 1000 (G1일 때 ergo) | P |
| SafepointTimeout / SafepointTimeoutDelay | false / 10000 | P |
| DebugNonSafepoints | false | D |
| PreserveFramePointer | false | P |
| HeapDumpOnOutOfMemoryError / HeapDumpPath / HeapDumpGzipLevel | false / "" / 0 | P, M |
| ExitOnOutOfMemoryError / CrashOnOutOfMemoryError | false / false | P |
| EnableDynamicAgentLoading | true (경고 출력, JEP 451) | P |

---

# 부록 B. 예제용 기준표 (도구·CLI)

> `research/web.md` C절을 그대로 옮겼다. 정정: JOL의 ZGC 제약, ZGC와 `OldObjectSample`. 코드 블록의 명령은 이 표를 근거로 쓴다.

| 도구 | 최신 버전 (2026-12-26 확인) | 핵심 명령·시그니처 | 출처 |
|---|---|---|---|
| async-profiler | **4.6** (2026-10-19). JDK 27 지원은 4.5(2026-07-20)부터 | 아래 C-1 | https://github.com/async-profiler/async-profiler |
| JMH | **1.37** (2023-08-03) — 이후 새 버전 없음 | 아래 C-2 | https://github.com/openjdk/jmh |
| JOL | **0.17** (2023-02-27). **[실측]** JDK 25·27, COH 켠 상태에서도 정상 동작. **ZGC에서는 모든 객체를 524,288바이트로 잘못 보고한다** | `java -Djdk.attach.allowAttachSelf=true -XX:+EnableDynamicAgentLoading -cp jol-cli-0.17-full.jar S.java`; API `ClassLayout.parseInstance(o).toPrintable()`, `GraphLayout.parseInstance(o).totalSize()` | https://github.com/openjdk/jol |
| Eclipse MAT | **1.17.0** (2026-06-10). 실행에 Java 21 이상 필요 | 아래 C-3 | https://eclipse.dev/mat/ |
| JDK Mission Control | **9.1.2** (2026-01-20) | GUI로 .jfr 분석 | https://github.com/openjdk/jmc |
| GCToolKit | **3.7.0** (2025-05-01) | GC 로그 파싱 라이브러리 (Pepperdine 등) | https://github.com/microsoft/gctoolkit |
| GCViewer | **1.37** (2026-05-25) | GC 로그 GUI | https://github.com/chewiebug/GCViewer |
| Kotlin | **2.5.0** (2026-12-02) | Java 28 바이트코드 지원, full value classes 실험 지원 | https://kotlinlang.org/docs/releases.html |
| kotlinx-benchmark | **0.6.0** (2026-12-19) | JVM에서 JMH 사용 | https://github.com/Kotlin/kotlinx-benchmark |
| HdrHistogram | 2.2.2 | `recordValueWithExpectedInterval(value, expectedInterval)` | https://github.com/HdrHistogram/HdrHistogram |
| Caffeine / fastutil / Eclipse Collections | 3.3.1 / 8.5.19 / 13.0.0 | 캐시·원시 타입 컬렉션 | Maven Central |

## C-1. async-profiler 4.6

```
asprof [action] [options] [PID]
  actions: start resume stop dump status metrics list
asprof -d 30 -f cpu.html <pid>                       # CPU flame graph
asprof -e wall -t -i 50ms -d 30 -f wall.html <pid>   # wall clock, per thread
asprof -e alloc --alloc 500k -d 30 -f alloc.html <pid>
asprof -e alloc --live -d 60 -f live.html <pid>      # 살아남은 할당만
asprof -e lock -d 30 -f lock.html <pid>
asprof -e nativemem --nativemem 512k -f native.jfr <pid>
asprof --all -f all.jfr <pid>
asprof --loop 1h -f /var/log/profile-%t.jfr <pid>    # 연속 프로파일링
java -agentpath:/path/to/libasyncProfiler.so=start,event=cpu,alloc=2m,lock=10ms,file=profile.jfr ...
jfrconv --total --nativemem --leak app.jfr app-leak.html
jfrconv --cpu --diff baseline.jfr new.jfr diff.html  # 4.4+
asprof -e G1CollectedHeap::humongous_obj_allocate -d 60 -f humongous.html <pid>
```
- 4.6에서 깨진 것: `filter` 인자 없음, 내장 HTTP 서버 제거. `check` 동작은 4.4에서 제거.
- 커널 설정: `kernel.perf_event_paranoid=1`, `kernel.kptr_restrict=0`. 컨테이너에서 perf_events가 막히면 `ctimer`로 대체.
- 권장 JVM 옵션: `-XX:+UnlockDiagnosticVMOptions -XX:+DebugNonSafepoints`.

## C-2. JMH 1.37 (**[실측]** `-h`, `-lprof` 출력)

`-f` forks, `-wi`/`-i` 워밍업/측정 반복, `-w`/`-r` 반복 시간, `-t` 스레드, `-bm` 모드, `-p param=v1,v2`, `-prof <profiler>`, `-rf json -rff out.json`, `-jvmArgsAppend`.
프로파일러: `gc`(핵심 지표 `gc.alloc.rate.norm` = B/op), `stack`, `comp`, `cl`, `pauses`, `safepoints`, `mempool`, `jfr`, `async:libPath=…;output=flamegraph`, Linux 전용 `perf`, `perfnorm`, `perfasm`, `perfc2c`.

README의 권고: 벤치마크는 애플리케이션 jar에 의존하는 **별도 Maven 프로젝트**로 만드는 방식을 권한다.

## C-3. Eclipse MAT 배치 모드 (help.eclipse.org, tasks/batch.html)

```
./mat/ParseHeapDump.sh myheapdump.hprof org.eclipse.mat.api:suspects
./mat/ParseHeapDump.sh myheapdump.hprof org.eclipse.mat.api:overview
./mat/ParseHeapDump.sh myheapdump.hprof org.eclipse.mat.api:top_components
./mat/ParseHeapDump.sh myheapdump.hprof -snapshot2=myheapdump2.hprof org.eclipse.mat.api:compare
./mat/ParseHeapDump.sh myheapdump.hprof -baseline=myheapdump2.hprof org.eclipse.mat.api:suspects2
./mat/ParseHeapDump.sh myheapdump.hprof -command=histogram org.eclipse.mat.api:query
./mat/ParseHeapDump.sh myheapdump.hprof -output=out.hprof -redact=BASIC -map=out.map org.eclipse.mat.hprof:export
```

## C-4. jcmd (**[실측]** JDK 25.0.5.1 `jcmd <pid> help`)

```
GC.class_histogram [-all] [-parallel=N]
GC.heap_dump [-all] [-gz=1..9] [-overwrite] [-parallel=N] <filename>   # -all이 없으면 먼저 full GC
GC.heap_info | GC.finalizer_info | GC.run
VM.native_memory [summary|detail|baseline|summary.diff|detail.diff|statistics] [scale=KB|MB|GB]
VM.metaspace | VM.classloader_stats | VM.classloaders | VM.flags | VM.command_line | VM.info | VM.log
VM.set_flag <name> <value>
Compiler.codecache | Compiler.codelist | Compiler.queue | Compiler.memory | Compiler.CodeHeap_Analytics
System.map | System.dump_map | System.trim_native_heap        # trim은 Linux glibc 전용
Thread.print | Thread.dump_to_file [-overwrite] [-format=plain|json] <file>
Thread.vthread_scheduler | Thread.vthread_pollers
JFR.start | JFR.dump | JFR.stop | JFR.check | JFR.configure | JFR.view
AOT.end_recording
```
JDK 25에서 Metaspace 정보는 `GC.heap_info`에서 빠져 `VM.metaspace`로 옮겨 갔다(릴리스 노트).

## C-5. JFR

```
java -XX:StartFlightRecording=filename=app.jfr,settings=profile,maxsize=250m,maxage=1h ...
jcmd <pid> JFR.start name=leak settings=profile path-to-gc-roots=true
jcmd <pid> JFR.dump name=leak filename=leak.jfr
jcmd <pid> JFR.view gc-pauses
jfr view hot-methods app.jfr
jfr summary app.jfr
jfr print --events jdk.OldObjectSample leak.jfr
# CPU-time profiling (JDK 25+, Linux, experimental)
java -XX:StartFlightRecording=jdk.CPUTimeSample#enabled=true,filename=profile.jfr ...
jfr view cpu-time-hot-methods profile.jfr
jfr configure --input profile.jfc --output /tmp/cpu_profile.jfc jdk.CPUTimeSample#enabled=true jdk.CPUTimeSample#throttle=20ms
# Method timing/tracing (JDK 25+)
java '-XX:StartFlightRecording:method-timing=::<clinit>,filename=clinit.jfr' ...
jcmd <pid> JFR.start method-timing=@jakarta.ws.rs.GET
```
`jfr view` 뷰 이름: gc, gc-pauses, gc-cpu-time, gc-configuration, heap-configuration, gc-references, safepoints, tlabs, deoptimizations-by-reason, deoptimizations-by-site, longest-compilations, native-memory-committed, native-memory-reserved, allocation-by-class, allocation-by-site, allocation-by-thread, hot-methods, cpu-time-hot-methods, cpu-time-statistics, memory-leaks-by-class, memory-leaks-by-site, method-timing, pinned-threads, class-loaders, finalizers, thread-allocation, object-statistics, native-methods, contention-by-*, container-*.

**[실측] JDK 25.0.5.1의 default.jfc vs profile.jfc**

| 이벤트 | default | profile |
|---|---|---|
| ExecutionSample | 20 ms | 10 ms |
| ObjectAllocationSample | 켜짐, 150/s | 켜짐, 300/s |
| ObjectAllocationInNewTLAB / OutsideTLAB | 꺼짐 | 꺼짐 |
| OldObjectSample | 켜짐, stackTrace=false | 켜짐, stackTrace=true |
| CPUTimeSample | 꺼짐 (throttle 500/s) | 꺼짐 (10 ms) |

두 설정 모두 cutoff가 0 ns라서 `path-to-gc-roots=true`를 주지 않으면 OldObjectSample에 GC root 경로가 없다. 흔한 함정. **ZGC에서는 25.0.4+·26.0.2+·27에서 이벤트 자체가 꺼진다**(JDK-8382740).

## C-6. 통합 로깅 `-Xlog` (JDK 25 java 맨페이지)

`-Xlog[:[selections][:[output][:[decorators][:output-options]]]]`

```
'-Xlog:gc*,safepoint:file=gc.log:time,uptime,level,tags:filecount=5,filesize=20m'
'-Xlog:gc*=debug'          # 진단 시작점
-Xlog:gc+phases=debug      # 단계별 시간
-Xlog:gc+age=trace         # tenuring 분포
-Xlog:gc+heap=info         # "Humongous regions: X->Y"
-Xlog:gc+ergo+cset=debug
-Xlog:gc+init              # 선택된 GC·region 크기·worker 수
-Xlog:os+container=trace   # 컨테이너 감지
-Xlog:async                # 비동기 로깅 (drop|stall)
```
**zsh에서는 `-Xlog:gc*`를 따옴표로 묶지 않으면 `no matches found`로 실패한다** (**[실측]**). 예제는 항상 따옴표로.

## C-7. AOT 캐시 (JDK 25, JEP 514)

```
java -XX:AOTCacheOutput=app.aot -cp app.jar com.example.App ...   # 훈련 실행
java -XX:AOTCache=app.aot -cp app.jar com.example.App ...         # 운영 실행
```
제약: 같은 JDK 릴리스·CPU 아키텍처·OS, jar로만 된 클래스패스(운영 쪽은 뒤에 덧붙이기만 가능). 한 단계 방식은 캐시 조립 때 힙을 두 배 쓴다. 조립용 옵션은 환경 변수 `JDK_AOT_VM_OPTIONS`.

---

# 신선도 원장

| 소스 | 발행·갱신 | 버전 시점 | 확인 | 메모 |
|---|---|---|---|---|
| openjdk.org JEP·프로젝트 페이지 | 상시 | JDK 25~28 | 2026-12-26 | 28은 RDP1(2026-12-03), GA 예정 2027-03-09 |
| JBS 이슈·백포트 | 상시 | 25.0.x, 26.0.x, 27 | 2026-12-26 | 다음 분기 업데이트(2027-01) 뒤 다시 볼 것 |
| Oracle 가이드 25, java 맨페이지 | 2025 | JDK 25 GA | 2026-12-26 | 25.0.x 백포트 미반영. humongous·string dedup·overhead limit 서술에 오류 |
| 로컬 실측 | 2026-12-26 | 25.0.5.1, 27.0.1.1 | – | aarch64 |
| async-profiler / MAT / JMC | 2026-10-19 / 2026-06-10 / 2026-01-20 | 4.6 / 1.17.0 / 9.1.2 | 2026-12-26 | asprof의 JDK 27 지원은 4.5부터 |
| JMH / JOL | 2023-08-03 / 2023-02-27 | 1.37 / 0.17 | 2026-12-26 | JOL은 ZGC에서 오작동 [L] |
| Kotlin / kotlinx-benchmark | 2026-12-02 / 2026-12-19 | 2.5.0 / 0.6.0 | 2026-12-26 | |
| GCToolKit / GCViewer | 2025-05-01 / 2026-05-25 | 3.7.0 / 1.37 | 2026-12-26 | |
| Schatzl 25·27 글 | 2025-08-12(갱신 09-03) / 2026-08-10 | JDK 25 / 27 | 2026-12-26 | THP 회귀는 그 뒤 25.0.2에서 수정 |
| Shipilëv Quarks | 2019–2021 갱신 | JDK 8~17 | 2026-12-26 | 개념용. #18의 merge 예는 낡음 |
| Shipilëv Nanotrusting | 2014 | JDK 8 이전 | 2026-12-26 | 수치는 구버전 |
| Stüfe Metaspace | 2019-03 | JDK 11 | 2026-12-26 | 할당기는 16에서 교체 |
| Lidén ZGC | 2020–2021 | JDK 15~16, 비세대형 | 2026-12-26 | O(1) 정지의 근거로만 |
| Wakart | 2015–2016 | JDK 8 | 2026-12-26 | 도구별 평가는 낡음 |
| Bechberger | 2025-06-11 | JDK 25 | 2026-12-26 | |
| Tene, wrk2 | 2013~ | 버전 무관 | 2026-12-26 | |
| Netflix | 2024-03-06 | JDK 21 | 2026-12-26 | |
| Morling | 2025-09-17 | JDK 25 | 2026-12-26 | |
| AWS EMR HBase | 2025-08-19 | JDK 21 | 2026-12-26 | 벤더 벤치마크 |
| JetBrains COH | 2026-11 | JBR 25.0.4 | 2026-12-26 | |
| LinkedIn Venice / 피드 | 2021-01-28 / 2014 | 미기재 / JDK 7u51 | 2026-12-26 | 피드의 CMS 플래그는 폐기 |
| GOV.UK / Presto / Uber | 2015-12-11 / 2017-09-17 / 2020-02-26 | JDK 8 시절 | 2026-12-26 | Uber는 `[의역]` |
| Kodewerk 글 | 2023-08 ~ 2026-07 | 버전 무관 | 2026-12-26 | 워크숍 목차 날짜 없음 |
| Ślusarski G1 barrier | 2026-08-19 | JDK 25·26 | 2026-12-26 | x86 미측정 |
| 논문 P13 / P14 / P24 | 2022 / 2022 / 2025 | OpenJDK 17 / 11 / 21 | 2026-12-26 | P13·P14는 세대형 ZGC 이전 |
| 논문 P22 / P23 / P23b | 2010 / 2023 / 2025 | HotSpot 1.6.0_12 / 17.0.7 / 21.0.2(Graal) | 2026-12-26 | |
| 논문 S2 | 2026-09-22 | JDK 24 | 2026-12-26 | preprint |
| 그 밖의 논문 | 1979–2023 | 각 항목 참조 | 2026-12-26 | 원리와 방법론용 |
| Stack Overflow·HN·GitHub·메일링 리스트 | 2009–2026 | 항목마다 `JDK:` 표기 | 2026-12-26 | 점수·조회 수는 수집 시점 |
