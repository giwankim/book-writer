## 01장 (라운드 1)

### ❌ 정정
- 정지 68.4 ms / 30 s "about a fifth of one percent" → "less than a quarter of one percent" — 계산값 0.228%
- 초당 126 MB의 새 객체 "for pages that a browser shows in a few lines" → "… and ten CSV files" — P06a·3장: 계산한 할당의 47%가 manifest다. 페이지만의 몫이 아니다
- "a healthy heap is full just before every collection" → "in a healthy service, too, the used heap climbs until the next collection" — young 수집은 힙 전체가 차서 시작하는 것이 아니다(eden이 차거나, 1.0처럼 humongous 할당이 부른다)
- RSS는 "what a container limit is compared with" → "close to the number that …" — cgroup은 RSS가 아니라 `memory.current`를 센다(15장 표: 1.5에서 RSS 459, `memory.current` 449)
### ⚠️ 약화·삭제
- "A manifest takes between four and five milliseconds" → "typically takes" — p50이 4.61, p99는 8.20 ms
### ✅ 확인 (요약)
- 점수표 전체 행 = `P49-scoreboard-1.0-run3`; 세 바퀴의 할당률 125~126 MB/s, heap after GC 198~200 MB
- P02 run2 표, `CacheWalk.java` 발췌, 256 MB, 캐시 라인 128 B(`hw.cachelinesize`), 1.99 / 5.95 ns 산술, Wulf & McKee 식(1995)
- 직접 인용 2건 원문 확인: HN 49290419(kasperni, 2026-08-13, API), kodewerk.com/application-tuning(Pepperdine)
- 52 B × 200,000 = 9.9 MB
### 미해소
- (없음)

## 02장 (라운드 1)

### ❌ 정정
- `-Xlog:gc+heap+coops` → `-Xlog:gc+init`의 `Compressed Oops` 줄 — 25.0.5.1과 27.0.1.1에서 실행: 앞의 것은 info 수준에서 아무것도 찍지 않고(`=debug`가 필요), 32 GB 이상에서는 debug로도 줄이 없다. `gc+init`은 `Enabled (…)` / `Disabled`를 언제나 찍는다
- 종이로 셈한 크기가 "sometimes a little high" → "Where a gap remains, your estimate can be a little low" — 헤더 + 필드 + 올림은 하한이다. 실제 크기는 내부 틈만큼 더 클 수만 있다
- "the garbage collector has to walk through all 5.6 million objects" → "… whenever it marks the whole heap" — young 수집은 전부를 훑지 않는다(4장)
- "every count is a round multiple of the 200,000" → "nearly every count" — 표 배열이 1, `String`·`byte[]`가 1,200,003
- "the JVM stores the address divided by 8" → "can store" — 작은 힙에서는 shift 없이 32비트 주소를 그대로 쓰는 방식도 있다
### 🕒 신선도
- "the header is 12 bytes long" → "… by default", Key Points 첫 줄에 "On JDK 25," — 25도 `-XX:+UseCompactObjectHeaders`면 8, 27은 기본 8
- JDK 27 박스에 종이 계산의 출발점 "8, or 12 for an array" 추가 — 본문의 12/16은 25 기준이다(runs-A P11 c·d로 배열 헤더 12 확인)
### ✅ 확인 (요약)
- `Scan` 배치 출력, 크기 표 두 개 = P03a·b·c·d; 색인 footprint·명세 11행·합 754·744·28개 객체·헤더 364 B = P04a; 27의 730 B·7.1%·139.3 MB·3.2% = P04b
- `NaiveParcel`·`Scan` 코드 = `example/domain`
- 직접 인용 원문 확인: JEP 450, JEP 519("In one setting"), Oracle VM Guide 25(four billion objects)
- Mitchell & Sevitsky 2007(43.5 MB, 6%, 74%, 32비트) = research/papers.md 3
- ZGC에서 `UseCompressedOops=false`(512 MB, 25) 실행 확인; `GC.class_histogram`은 기본으로 full GC를 부른다
### 미해소
- (없음)

## 07장 (라운드 1)

### ❌ 정정
- `Arena Chunk` "working memory of the JIT compilers"(두 군데) → 돌려받아 다시 쓰기를 기다리는 여분의 블록(대부분 JIT 컴파일러의 것) — jdk25u `mallocTracker.cpp`의 `make_adjustment()`: 쓰는 중인 arena를 빼고 "total free chunk size"만 남긴다. P18: Arena Chunk 132 KB(peak 24,506 KB), 쓰는 중인 것은 `Compiler` 줄에 따로
- Metaspace "There is no default limit" → class space만 기본 1 GB 한도 — `CompressedClassSpaceSize=1073741824`
- `Code`의 "compilers' supporting structures" → JVM이 컴파일된 메서드에 대해 들고 있는 데이터 — `nmethod.cpp`의 `mtCode` malloc. 컴파일러의 구조는 `Compiler` 줄이다
- "`-Xss` has no influence on how much of the heap they take" → 깊이의 상한일 뿐 메모리를 떼어 두지 않는다 — JEP 444: "stacks of depth up to the JVM's configured platform thread stack size"
- NMT 밖의 파일·라이브러리 23 MB → 약 20 MB, "Neither do" → "Neither do most of" — `RssFile` 23,804 KB에는 NMT가 `Shared class space`로 세는 classes.jsa의 파일 몫 3,500 KB가 들어 있다(P18 `smaps.txt`)
- malloc arena를 "the JVM doesn't know it exists" → "NMT doesn't know" — JVM에는 `System.trim_native_heap`이 있다
### ⚠️ 약화·삭제
- Spring판 `Code`가 9 MB 다른 이유 "since" → "probably because" — 확인한 원인이 아니다
### 보충 (조언에 빠진 단서)
- confined·shared `Arena`의 메모리는 `MaxDirectMemorySize`에도, `java.nio` 버퍼 풀 MXBean에도 잡히지 않는다. NMT `Other`에는 잡힌다 — 25.0.5.1과 27.0.1.1에서 실행해 확인. 소스는 `ArenaImpl.shouldReserveMemory`(`ofAuto`만 센다). Arena 문단과 체크리스트 3번에 적었다
- 체크리스트 4번: RSS에서 committed를 뺀 값은 하한이다(건드리지 않은 committed 페이지)
### ✅ 확인 (요약)
- P18 발췌 전체·2,024.3 / 601.5 / 721 MB·스레드당 95 KB, 점수판 615 / 617 MB, S01 표 전체와 차이(95.8 / 154 MB), P19 a·b·c 로그·1,677 × 40,000 = 67,080,000
- `Bits.reserveMemory`(`System.gc()` 뒤 최대 약 0.5초 대기), 한도 기본값 = `Runtime.maxMemory()`, `allocateDirect`는 NMT `Other`에(50 MB로 실행 확인), MXBean `java.nio:type=BufferPool,name=direct`, `Arena` 코드 컴파일·실행
- 직접 인용 3건 원문 확인: Stüfe 2019, JEP 444, Oracle VM Guide 25
### 미해소
- (없음)

## 08장 (라운드 1)

### ❌ 정정
- closed loop의 160개 요청 "They were never sent" → "All but ten were never sent" — 바로 뒤 문장의 느린 표본 10개는 보낸 요청이다
- "The nanoseconds of the two rounds range from 160 to 178" → fork 평균이 161~178 ns — 평균 160.6~177.6. 개별 반복은 197.6까지 간다(P20d run2)
### ⚠️ 약화·삭제
- p99를 "most dashboards and most service agreements"가 본다 → "many" — 근거 없음
- `digitDropped`에서 "C2 could remove part of the work" → "evidently removed" — 생성 코드를 읽지 않고 플래그 실험에서 미룬 것
### 보충 (조언에 빠진 단서)
- GC·safepoint 로그는 JVM 자신의 정지만 적는다. 이 장의 실험처럼 밖에서 세운 것은 안 보인다고 한 문장 추가
### ✅ 확인 (요약)
- 벤치마크 표 여섯 값 = `P20c-benchmark-traps-run2.txt`; `LoopUnrollLimit=1000`에서 0.313(잠금 해제 불필요, 기본 60); 코드 = `BenchmarkTraps.java`
- P20a·b 표, 4%·960·150 ms·0.26% 산술, 둘째 실행 p99 7.20; fork 표와 fork 4의 최솟값 177.3 > 다른 fork 평균
- 63%, Dean & Barroso 10 / 140 ms, Mytkowicz 2009, Georges 2007, Barrett 2017, Blackburn 2025 = research/papers.md; Shipilëv 2014 인용·Pepperdine 2023·2025 원문 확인
- 점수판 세 바퀴의 안정·방향 서술 = P49 1.0·1.1·1.2·1.7 캡처
### 미해소
- (없음)

## 03장 (라운드 1)

### ❌ 정정
- "Eden is far larger than any CPU cache" → "usually far larger than the CPU's caches" — 작은 힙과 큰 L3에서는 틀린다
- "Shipilëv wrote in 2019" → "writes in his *JVM Anatomy Quarks*" — 2019-03-03은 페이지의 "Last updated"다. 처음 쓴 해라는 근거가 없다. 인용문은 원문 확인
- "Chapter 5 … says what became of number 24" → 24는 프로그램 옆에서 돈 일이고 아무것도 비우지 않았다고 바로 적음 — 로그의 GC(24)는 `Concurrent Undo Cycle`(0.279 ms)이고 5장은 24번을 말하지 않는다
- 98 대 126 MB/s의 차이에 G1의 큰 배열 올림을 추가 — `g1CollectedHeap.cpp`(jdk25u): humongous의 마지막 region 나머지를 filler로 채워 used로 센다. 같은 부하가 Serial 로그에서는 114 MB/s(P07c). 몫은 재지 않았다
- "somebody has to write those zeros"에 예외 추가 — C2는 곧 덮어쓸 0을 생략한다(`ReduceFieldZeroing`·`ReduceBulkZeroing` 기본 켜짐)
### ✅ 확인 (요약)
- P05 표(run2)·`gc+tlab` 발췌·148,000개·refill 목표 50(`TLABWasteTargetPercent=1`)·P06a·부하 표 산술(51.4+0.3+46.3=98, 47%, 92%) = 캡처와 코드
- `-XX:-UseTLAB`이면 C2가 언제나 느린 길을 고른다(`macro.cpp`)
- 로그 두 줄 = `out/P49-scoreboard-1.0-run3/gc.log`, 161 MB / 1.300 s = 124
- 직접 인용 원문 확인: Shipilëv Quark #4, Pepperdine 2023-11-11, HN 49564909(pron, 2026-09-04, API)
### 미해소
- (없음)

## 04장 (라운드 1)

### ❌ 정정
- soft reference가 한꺼번에 사라진 까닭을 "`OutOfMemoryError` 전에 모두 지워야 해서"라고 한 설명 → 여유가 1 MB 미만이라 시간 규칙의 한도가 0초가 됐기 때문 `[원장 오류]` (runs-A P09, 02_plan 4장 함정) — 25.0.5.1에서 `gc*=debug`로 두 번 다시 실행: 모두 비운 full GC는 여섯 번 다 `Attempting full compaction`(soft를 강제로 지우지 않는 첫 시도)이고, `Attempting maximal full compaction clearing soft references`는 한 번도 없었다. `referencePolicy.cpp`: 한도 = (최대 힙 − 지난 GC 뒤 사용량)을 MB로 내림 × 1000 ms. `OutOfMemoryError` 전의 청소는 마지막 수단으로만 적음
- 뒤 문단의 "the final sweep throws out" → "is thrown out" — 위와 같은 이유
- "The JVM's collectors are built on …" → "Most of" — Shenandoah는 25의 기본 모드가 비세대형이다
- 풀의 객체를 "new values"로 채우면 카드가 표시된다 → "storing references in it" — 원시 값 저장에는 카드 장벽이 없다. "changing old objects"도 "changing references in old objects"로
- Hertz & Berger: "programs that free their memory by hand" → "the same programs freeing their memory explicitly" — 고치지 않은 Java 프로그램에 oracle이 `free`를 넣은 실험이다
- "we always set `-Xms` and `-Xmx`" → "usually" — P05·P06은 설정하지 않았다
- soft cache 표가 28,000에서 끊긴 자리에 `...` 추가(캡처는 40,000까지)
### ✅ 확인 (요약)
- P07a GC(5)·(38)·(46), P07c 두 나이 표와 eden 약 137 MB, P08 표(첫 바퀴)와 full/young 비율(192m 213/44, 216m 139/44, 288m 11/178), P09a·c와 full GC 세 줄 = 캡처·로그
- 카드 512 B, `NewRatio=2`, `MaxTenuringThreshold=15`, `SoftRefLRUPolicyMSPerMB=1000` = `PrintFlagsFinal`
- JEP 546 인용 원문 확인(상태 Integrated, Release 28); Hertz & Berger 5배/17%/70% 초록 확인; Ungar 인용 = papers.md 8
### 미해소
- (없음)

## 13장 (라운드 1)

### ❌ 정정
- "Metaspace is unlimited by default, so …" → 1 GB class space를 빼면 한도가 없고, 그래서 대개 JVM 밖에서 먼저 막힌다 — `MaxMetaspaceSize` 무제한, `CompressedClassSpaceSize=1073741824`(25·27에서 실행). 7장의 정정과 같은 내용
- OS가 죽이면 "says nothing at all" → "your own logs say nothing at all" — 커널·오케스트레이터 쪽에는 흔적이 남는다(15장 OOMKilled)
- spring-boot #53194: "defined in the application class loader" → "usually defined in …" — 이슈 원문(GitHub API)의 "usually the application class loader"
- LinkedIn Venice: "nodes dying of memory every few weeks in 2021" → 몇 주 동안 켜 두면 메모리가 바닥났고, 그것을 2021년에 글로 냈다 — 원문 "left the software running for longer (a few weeks)", 글은 2021-01-28
### ⚠️ 약화·삭제
- `nativemem` 보고서가 작을 때 "would have been freed already" → "would most likely …" — malloc 계열만 잡는다
- 판별표의 "neither → a live owner" → "most likely a live owner" — trim은 통째로 빈 페이지만 돌려준다
### 🕒 신선도
- `Deflater`가 "`AutoCloseable` there" → "from that version on" — jdk25u `Deflater.close()`의 `@since 25`, javap 25·27
### 보충 (조언에 빠진 단서)
- `asprof`는 `-d`가 없으면 60초만 녹화하고 그 사이의 할당만 안다. 우리 실행은 시작부터 붙어 모든 할당을 적었다 — async-profiler 4.6 문서, `nativemem.sh`
### ✅ 확인 (요약)
- P40 a~e·P41 a~e·S07 a~c의 표·로그·경로 전부, 662·701 MB와 약 268,000 B 산술, 코드 발췌 4건 = `example/`, 보관 작업의 64 KB 블록 = `BlockOutputStream`
- 직접 인용 원문 확인: GOV.UK(43.4%, 1.02G), chrisvest(2014-09-27, GitHub API), Venice, Hotari(2016-02-24, SO API. 앞선 답변은 2015), Oracle VM Guide 25, Presto #8993(2017)
- Stüfe 인용은 research/web.md 자료 10과 7장의 판정을 따름
- `jfrconv --total --nativemem --leak`, `System.trim_native_heap` 확인
### 미해소
- (없음)

## 14장 (라운드 1)

### ❌ 정정
- `[원장 오류]` 계획·runs-F의 "ZGC는 G1·Serial의 3~10배" → 다시 계산. 두 실행의 평균끼리 견주면 G1의 3.2 / 4.5배(256 / 512 MB), Parallel의 8.5 / 9.8배, Serial의 12.3 / 9.1배. 실행을 하나씩 짝지으면 2.3~14.8배. 본문은 "several times" 대신 "three to five times what G1 does and eight to twelve times what Serial and Parallel do", ZGC 512 MB의 두 실행(7.8·18.6 ms/s)이 두 배 넘게 다르다는 단서를 붙였다 — P44 16개
- Morling: "in one small service on JDK 25" → 프로그램 둘. 초당 1,000 요청은 작은 서비스, 약 30 GB/s는 16코어를 다 쓰는 합성 벤치마크다 — 원문
- 5 ms 목표에서 가장 긴 정지 "falls by a factor of seven" → 이 바퀴에서 7배, 나머지 두 바퀴에서는 3배. CPU는 "by half" → "roughly half to two thirds"(47·52·69%), 목표의 "twice" → "two to three times"(11.3 / 12.7 / 15.6 ms) — P42 2g 세 바퀴
- 1.4에서 20 ms 목표 "nothing changed" → 정지가 5번에서 7번(두 실행 모두), 가장 긴 것은 약 2 ms 그대로 — P42-goal-20ms
- 512 MB의 가장 긴 정지 "near 20 ms" → 19~25 ms — P42-busy-index 두 실행
- 로그에서 찾을 말 `Evacuation Failure` → `Evacuation Failure: Allocation`. JDK 22부터 `Pinned`도 있고 그것은 자리 부족이 아니다 — jdk25u `g1YoungCollector.cpp` 86~89행
- 원인은 "the last parentheses before the sizes" → 정지 종류 다음 괄호 — evacuation failure가 붙으면 마지막 괄호가 원인이 아니다
- "Two of these hide a caller" → `System.gc()` 한 줄의 이야기다. RMI의 1시간은 RMI를 쓰는 프로세스에서만 — jdk25u `ObjectTable.java`
- "Parallel is best and worst" → 최악이고, 최선은 G1과 같다(1.1 ms) — P44
- "the same objects are larger" → 참조를 가진 객체가 대개 더 크다 — 레퍼런스(`Integer` 0%)
- 결정 기록의 버린 플래그에 "both flags tried on release 1.4" 추가 — 기록은 1.5의 것인데 P42·P43 b는 1.4로 쟀다
- Netflix "streaming services" → "streaming video services" — 원문
### ⚠️ 약화·삭제
- "Idle cores had absorbed it" → 저자들이 가장 그럴 법하다고 본 설명 — 원문 "most likely due to"
### ✅ 확인 (요약)
- P43 표와 GC(22) 로그, 1.5의 survivor 21~22 대 1.4의 1, P42 표, P44 표 전체, 41%·31 of 46 MB/s·125 MB 산술, 4장의 38.9 / 4.1 s(Parallel이라고 밝힘)
- 플래그 셋의 25.0.5.1·27.0.1.1 반응, `MaxGCPauseMillis` 200, `GCTimeRatio` 12 / 24 실행 확인
- 직접 인용 원문 확인: Allegro 3건과 경위, Pressler(HN 26559310), Netflix(미러), Oracle GC Tuning Guide 25. Blackburn 2025 본문의 10%·60%, BestGC 초록의 52%
### 미해소
- (없음)

## 09장 (라운드 1)

### ❌ 정정
- JVM 스레드 표본 "mostly the collector and the compilers" → "most of them the collector's" — `images/ch09-flame-graph.collapsed`: 148개 중 GC 126, 컴파일러 13
- "The last two rows explain most of it" → "The row without a `waybill` frame explains most of it" — 표본 수 행은 비율의 차이를 설명하지 않는다
- safepoint 검사를 "compilers place … where they are cheap" → "move and remove those checks as they optimize" — Mytkowicz 외 2010의 설명
- 표본이 "the nearest place that is on record"로 간다 → "a nearby place" — runs-C P22가 확인한 범위
- JFR 이벤트를 모두 끈 JVM은 나중에 덧붙인 실험이 아니라 두 바퀴 모두에 든 셋째 JVM이다. "about 49,000" → "more than 49,000 … without JFR" — P27-jfr-fresh-jvm-run1·2 (49,235~49,932 대 36,295~38,918)
### ⚠️ 약화·삭제
- 추정기 교체로 CPU 7.4 → 5.1 s "fits the smaller figure and rules out the larger one" → 렌더러의 몫이 섞였고, 새 추정기도 정렬하며, 다른 쌍에서는 대개 4분의 1쯤이라고 밝히고 "agrees with the low end of async-profiler's range, … far from what 70 percent would have promised" — 1.1 → 1.2 다섯 쌍의 감소 22·24·26·30·31% (P35, P49)
- "a third or more … hardly uses any" → "between 30 and 45 percent … needs far less" — 두 실행의 29.0·44.2%
- `BufferedManifestExporter`는 분모를 맞춰도 14.8% 대 0.6%로 갈린다. "we don't know why" 한 문장 추가
- 필요한 단서 추가(25.0.5.1에서 실행 확인): `JFR.start`의 상대 경로는 대상 JVM의 작업 디렉터리 기준이다. `StartFlightRecording`의 파일은 JVM이 끝날 때까지 0바이트라 도중에는 `JFR.dump`로 꺼낸다
### ✅ 확인 (요약)
- 73 대 83%: 69.6/(100−4.5) = 72.9, 318/(719−337) = 83.2
- 84.3/15.7%: `out/P24/wall.collapsed`의 핸들러 스레드 8개, 1,936 표본 중 1,633/303. 표를 `captures/P24-per-thread.txt`로 저장
- P21·P22·P23·P25·P26·P27·S03의 표와 출력 블록 = 캡처. P27 중앙값 재계산(−0.53, −0.51%), 0.4%(174 ms / 42 s), 12.3억·12.5억
- `default.jfc`·`profile.jfc`(20/10 ms, 150/300 per s), `DebugNonSafepoints` 25·27 모두 기본 꺼짐
- 직접 인용 원문 확인: JEP 509, JEP 518, async-profiler 4.6 `CpuSamplingEngines.md`, Oracle 가이드 2건, apangin 2022, Mytkowicz 외 2010(3/7, actionable). Burchell 외 2023·2025는 research/papers.md 23·23b
### 미해소
- (없음)

## 10장 (라운드 1)

### ❌ 정정
- 맵 표가 "half empty" → "more than half empty" — 524,288칸에 200,000개(38%). 같은 장 앞부분과도 맞춤
- 문자열 중복 제거의 대상 "have survived a collection" → "a few collections" — `StringDeduplicationAgeThreshold` 기본 3
- JDK 27 박스: `CompactIndex`가 그대로인 이유에 정렬 추가 — `CompactParcel`은 28 → 32 B, `long[4]`는 48 B 그대로
- `CompactIndex` "does the same thing" → "something similar" — 필드마다 배열을 두는 것이 아니라 소포마다 `long[]`에 묶는다
### ⚠️ 약화·삭제
- RSS 45 MB 감소에 "no more than release 1.0 differs from one run to the next" 추가 — P49 1.0 세 바퀴 572~618 MB
### ✅ 확인 (요약)
- 400,000개 ≈ 50 MB: 131 B × 400,000 = 50.0 MB. fastutil 표도 1,048,576칸(38%)이 되어 소포당 바이트가 그대로다. 143.9 MB의 35%. `NaiveIndex` 쪽 288 MB도 맵 표가 꼭 두 배라 성립
- 정지 사이의 할당: 126 × 30 / 26 = 145 MB, 122 × 30 / 9 = 407 MB. 평균 정지 2.6 / 4.4 ms, 합 42% 감소
- 색인 표와 여섯 단계 = P04a·P28(25·27), Figure 1의 합 754·131 B, 48/80 B 배열, 212 → 540 B = P06a·b, P29, P30(EA 끔 포함), P31(120 B, 정확히 절반), 점수판 1.0·1.1 = P49 run3
- 코드 발췌 = `example/` (`IndexFootprint`, `PackedScan`, `CompactParcel`, `IdFields.kt`)
- 직접 인용 원문 확인: Kotlin 문서, JetBrains 2026-11. Shipilëv Quark #10(`intern()`이 느리다) 원문 확인. Chameleon 25%·56%·54%·6배 = research/papers.md 4
### 미해소
- (없음)

## 11장 (라운드 1)

### ❌ 정정
- 객체 천 개를 "to get rid of them again"에 천 번의 일 → 채우고 복사하고 비교하는 일을 천 번, 수집과 상관없이 — 죽은 객체를 치우는 데는 개별 비용이 없다(4장)
- 전체 p99.9 "hasn't moved" → "hasn't improved … a few tenths of a millisecond slower" — 1.1→1.2 다섯 쌍이 모두 올랐다: 4.66→4.97, 4.93→5.07, 4.86→5.17, 5.19→5.66, 5.26→5.47 (P35 두 쌍, P49 세 쌍)
- Pepperdine 사례: "couldn't improve anything" → p99에 한정; `Optional`과 버퍼를 둘 다 "every message"의 것으로 쓴 것 → 버퍼는 "incoming data"용; "simply no longer created" → 만드는 코드를 고침 — 원문 "removing or reducing the pressure on that site"
- 풀링: "every reference stored into it passes a write barrier" → 새 객체의 참조는 다음 young 수집을 위해 기록해야 한다 — 장벽은 young 객체의 저장도 거친다
### ⚠️ 약화·삭제
- 3% 상한: 산술은 맞다. "concurrent GC threads included" 추가 — 정지의 CPU만 세면 상한이 아니다
- 경험칙 "a sequence for long chains … a count, or an early exit": 잰 것은 두 단계 사슬의 합계뿐 → 큰 컬렉션·합계로 좁히고 `first`는 재지 않았다고 밝힘. List·루프 쪽은 P32와 맞다
- 아낀 CPU 2.1 s가 모두 박싱·복사·비교 → "as far as we can tell" — 몫을 프로파일하지 않았다(runs-D P35)
- 캡처 람다 16 B → `Int` 하나를 붙들 때; heap after GC "where it was" → "about where"(다섯 쌍에서 +1~3 MB)
### ✅ 확인 (요약)
- P06a·b, P15(25·27·no-way-back), P32·P33·P33b·P34, S04, 점수판 1.1·1.2 표 전체 = 캡처; 코드 발췌 = `example/`; 46 MB/s·4,040 B·17%·72%·14%·119 MB 산술
- page p50·p99.9와 RSS의 방향: 다섯 쌍 모두 확인
- 직접 인용 원문 확인: HN 49564909(pron, 2026-09-04), kodewerk 2023-11-11; Mytkowicz 2010 7.3.1절(52%, 100K, xprof 0)
### 미해소
- (없음)

## 12장 (라운드 1)

### ❌ 정정
- 경보 규칙 "닷새 연속 오르면", "would have fired at the end of the second week" → 서로 다른 값 다섯이 잇따라 오르면(되풀이된 값은 건너뜀), "only a few days before the crash" — `DayReplay`를 스크래치에서 20일로 늘려 강제 GC 없이 두 번 실행(256 MB, 캡처 아님): 9일째부터 129·137·151·151·185·185·211·233·246 MB, 18일째에 죽음. 12·14일째는 값이 갱신되지 않아 연속이 끊기므로 옛 규칙은 **한 번도 울리지 않는다**. 새 규칙은 15일째. `getCollectionUsage()`는 old를 다룬 수집에서만 바뀐다고 본문에도 추가
- 마지막 조언 "one more week than usual" → 인스턴스 하나를 며칠 더, 지켜보면서 — 열흘 + 이레 = 이 장의 서비스가 죽은 17일이다
- 나이: "nobody has any use for it" → 쓰는지 물어보라 — 나이와 stale(마지막 사용 뒤의 시간, Bond & McKinley 2006)은 다르다
- 4장의 나이 표 "flat after the first collection: what survived once survived every time" → "from the second collection on … twice" — P07c 267,160 → 155,928, 4장 본문
- `gql.query`는 태그 이름이 아니다 → 이름만 남김 — Micrometer #4629 댓글 원문
- dominator 표의 네 번째 줄은 트리의 네 번째가 아니다(`ParcelService` 3.8 MB 등이 사이에 있다) → "from a few lines further down"
- "four fifths of the total" → "of what the first three hold" — 236 / 296 MB; live 334 MB로는 71%
- OOM 표 "in half of the cases" → "in most rows of this table"; 히스토그램 "Six classes grew" → "The first six" — P37에는 다른 증가 줄도 있다
### ⚠️ 약화·삭제
- "The service in this story is Waybill 1.2" → "could be Waybill 1.2 with a heap of 256 MB" — 17일은 256 MB에서만 맞고(점수판은 512 MB), 갓 나온 1.2가 2년을 돌았을 수 없다
- OOM 뒤 "some thread has died" → "has failed" — 잡힐 수 있다
### 🕒 신선도
- `heapdump`의 안전한 기본값 → "since Spring Boot 3.5" — 3.5 릴리스 노트: "now defaults to access=NONE"
### 보충 (조언에 빠진 단서)
- `OldObjectSample`의 스택은 `profile` 설정에서만 기록된다(`default.jfc`는 `stackTrace=false`). 9장은 `default` 상시 녹화를 권한다
- `path-to-gc-roots`는 서비스를 잠깐 세울 수 있다 — `jcmd help JFR.dump`
### ✅ 확인 (요약)
- 17일: 산술(하루 14 MB)과 맞고, 스크래치 실행에서도 17일을 넘기고 18일째에 죽음(강제 GC 있음·없음 모두). 창만 고친 판은 34일째에 죽음 = "second month"
- P36 네 실행, P37 차이, P38 표·153/140 B·169 MB·경로, P39(235/0/235, ZGC 0건), S05 표(348/201/140 B, 33 MB/일, 256 MB는 8일째), S06 = 캡처; 코드 발췌 = `example/`
- 직접 인용 원문 확인: Oracle Troubleshooting 25, MAT dominator tree, laurit 2024-09-20, ben-manes 2021-12-20, SO 31557076(2015), Spring Boot caching; Cork(하루, `orderTable`), Bell
### 미해소
- (없음)

## 05장 (라운드 1)

### ❌ 정정
- `G1 Humongous Allocation` "doesn't mean that an allocation failed" → "doesn't have to mean …" — 확인은 맞다. jdk25u `g1CollectedHeap.cpp`의 `attempt_allocation_humongous`가 할당 전에 `need_to_start_conc_mark`(non-young 점유 + 요청 크기 대 임계값)를 보고, 넘으면 수집을 시작한다. 그러나 자리를 정말 못 찾았을 때의 수집도 같은 원인을 쓴다(같은 함수의 `do_collection_pause`). "start a marking cycle early"도 "eden이 차기를 기다리지 않고"로 풀었다
- evacuation failure = 빈 region 부족 → `Allocation` 표시에 한정하고 `Pinned`(22부터)를 괄호로 설명. Key Points도 — `g1YoungCollector.cpp` 86~89행. 14장의 판정과 같다
- "Some documentation says 'half or larger'" → Oracle 가이드 25의 실제 문구 "larger or equal the size of half a region" — 원문에 없는 말이 따옴표 안에 있었다
- ZGC "has been generational since JDK 21" → 21에서 세대형 모드가 생기고 24부터 그것뿐 — 21은 opt-in(JEP 439), 기본은 23
- 참조 교정이 "참조를 만난 스레드"에만 나뉜다 → 수집기의 다음 동시 마킹도 맡는다 — JEP 439
- `Concurrent Mark Cycle` 88 ms가 "didn't stop anybody" → 그 사이의 Remark·Cleanup 두 정지는 빼고
- 마킹 주기가 잇따르면 "the heap is too small" → "probably", humongous가 부르는 경우 예외 — 바로 뒤에 싣는 1.0의 로그가 그 예다(26번 모두 Concurrent Start, 힙 부족이 아니라 humongous)
- CMS 플래그: 25에서는 JVM이 뜨지 않는다고 추가 — `UseConcMarkSweepGC`, `CMSInitiatingOccupancyFraction` 모두 `Unrecognized VM option`(실행)
- ZGC CPU의 "second pair of runs" → 교체를 네 배로 한 쌍(P10b·P12b)이라고 밝힘. live set 192 MB를 잰 프로그램(P13)이 표의 프로그램이 아님을 밝힘. 로그 첫머리에서 줄도 뺐다고 밝힘
### ✅ 확인 (요약)
- "a region whose objects can't be moved out is kept as an old one" — 맞다. jdk25u `G1HeapRegion::handle_evacuation_failure()`가 `move_to_old()`를 부른다
- G1 주기 여덟 줄·`Old regions`·GC(34) 단계 = P10c; GC(38) 485→361(124 MB), 2.4초 앞 GC(34) 227 MB, mixed 네 번 모두 실패 = `out/P10/gc.log`; 점수판 첫 줄·26번·GC(73) = P49-scoreboard-1.0-run3
- 558 / 21.4 ms와 12 / 0.27 ms를 safepoint 로그에서 다시 계산, ZGC `Pause` 줄 합 2.4 ms(적재 포함); P13 표 = 캡처, stall 줄 = `out/P13/gc-256m.log`
- region 크기(최대 힙/2048, 2의 거듭제곱으로 올림, 1~32 MB)와 IHOP 45 = 소스·`PrintFlagsFinal`; `jdk.ZAllocationStall`은 기본 설정에서 켜져 있음
- 직접 인용 원문 확인: Oracle GC Tuning Guide 25(live-set, headroom). JEP 522의 50→12·5~15%·0.2%
### 참고 (원고는 고치지 않음)
- "We didn't trace why"(GC 31·33에서 old가 준 까닭)는 소스로 설명된다. 22부터(JDK-8140326) G1은 비우지 못한 region을 따로 적어 두고 mixed가 아닌 young 수집에서도 다시 고른다 — `g1CollectionSet.cpp`의 `finalize_old_part`. P10c에서는 바로 앞 GC(28)·(29)가 evacuation failure였고, P10의 GC(40)·(42)도 같은 모양이다. 로그의 cset 기록으로 직접 본 것은 아니다
### 미해소
- (없음)

## 06장 (라운드 1)

### ❌ 정정
- "The cache can't cover the jars nested inside Boot's single executable jar" → Boot 자신의 클래스 로더로 읽는 클래스라서 25에서는 일부만, 27에서는 거의 캐시에서 오지 않는다 — 실행 확인(1.0 Spring판, 소포 1,000개, `-Xlog:class+load`의 `shared objects file`): 25.0.5.1 중첩 jar 2,374 / 3,064, 풀어 놓은 배치 3,238 / 3,269. 27.0.1.1 중첩 104 / 3,236, 풀어 놓은 배치 3,233 / 3,272(`org.springframework` 클래스). 네 경우 모두 택배사 jar 경로가 없어 시작 끝무렵에 종료했으므로 수는 비교용이다. JEP 483은 내장 로더만 대상이라고 적지만 25의 `systemDictionaryShared.cpp`는 다른 로더의 클래스도 싣고, JDK-8380291(27)이 `file:` 출처로 좁혔다. 풀어서 쓰라는 조언은 그대로 옳다(Spring Boot 문서 "in extracted form")
- "production이 캐시를 쓰는지 보려면 `-XX:AOTMode=on`을 더하라" → 시험에서 한 번, 운영에서는 빼라 — java 맨페이지 25: "should be used only as a 'fail-fast' debugging aid", 운영에는 `auto` 권장. JEP 483도 같은 경고
- `not used` 줄이 "every tier 3 version"의 끝이고 "hundreds" → C2가 대신한 tier 3의 끝, 이 프로그램에서 88줄 — `out/P16/full.txt`
- 네 패스가 "one JVM" → 그 앞에 출력하지 않는 준비 패스가 있다고 밝힘 — `RareEscape.java`
- 배열 치환 64개 한도 → 길이가 상수인 배열 — C2는 길이를 모르면 치환하지 못한다
### ⚠️ 약화·삭제
- 마지막 열 "nearly gone", "the same end" → "most of the difference is gone", "nearly the same end" — Spring판은 260 대 225 µs로 13%가 남는다
- 2,000 요청 뒤 "flat" → "nearly flattened" — 2,000번까지만 쟀다
- 클래스 수 "five times" → "more than five times" — 11,300 / 2,000
### ✅ 확인 (요약)
- P16·P16b(네 번 = `PerBytecodeTrapLimit` 4), P14 표(25·27)와 24 B, P15 네 패스, P17·P17c·S02 표, 19.8 MB·76 MB, 약 3분의 1(-36%, -30%), 95개, safepoint 줄(`out/P10/gc.log` 871행) = 캡처·코드
- "JDK 27에서도 같은 모양, 16 B": 네 패스를 27.0.1.1에서 실행해 0.00 / 15.58 / 16.00 / 16.00
- 200 / 5,000, 35 / 325 / 15 / 8,000, 받는 클래스 둘, 배열 64, strip mining(G1·ZGC) = `PrintFlagsFinal`. `deoptimizations-by-site` 존재, 이벤트 기본 켜짐
- 직접 인용 원문 확인: Shipilëv Quark #29(페이지의 "Last updated"가 2021). JEP 483의 일치 조건, 514·515·516
### 미해소
- (없음)

### 06장 추가 정정
- Shipilëv Quark #29의 "2021" 삭제 — 2021-07-21은 페이지의 "Last updated"다. 3장의 판정과 같다

## 15장 (라운드 1)

### ❌ 정정
- Serial이 아끼는 메모리 "about 22 MB"(두 군데) → 약 25 MB `[원장 오류]` (runs-F P47, 02_plan 15장) — 같은 표의 441 / 446 대 416 / 418은 평균 26.5, 피크로는 26 MB 차이다. 22는 초당 4,000 요청 쪽의 값
- JDK 27 상자 "8 MB in a container of any size" → "in every box of this table" — 27.0.1.1에서 `-Xmx40g`·`-Xmx100g`는 region이 32 MB라 초기 힙도 32 MB
- 한도를 넘긴 부분은 "fails with an error that says which part" → 힙·Metaspace·direct buffer만 그렇다 — code cache는 오류 없이 경고를 찍고 컴파일을 줄인다
- Pepperdine이 Beckwith에게 "answered" → "wrote in a later thread" — 인용문은 2025-06 Schatzl의 JEP 초안 스레드에 있다(Beckwith의 메일은 3월)
- Fargate의 "a team" → "a user", JDK 21.0.9를 밝힘 — adoptium-support #1389 원문
- 첫 장면의 마지막 GC(가동 1.302초)는 부하가 오기 전, 준비(1,372 ms) 직전의 것임을 밝힘 — `out/P46a-killed-1.0/gc.log`
### ⚠️ 약화·삭제
- huge page를 끈 확인은 Spring Boot edition에서 한 것 — runs-S S08
### ✅ 확인 (요약)
- P45 표, P46a 네 실행(475 / 494 / 503 MB, exit 137, 덤프 0), P46b 예산 표와 산술(112·63·약 104 MB), P47 표와 84~89 ms, P49 파드, S08 a·c·d와 시간표, P48a-30rps, 점수판 1.0·1.3 = 캡처
- 컨테이너에서 실행: `-Xlog:os+container=trace`, `--cpus=1.5` → 2 CPU(올림), shares만 있으면 GC 스레드 9개, THP `[always]`, `cpu.stat`의 `nr_throttled`
- 직접 인용 원문 확인: Beckwith 2025-03-17, Pepperdine 2025-06-25, sebastianfeduniak 2025-12-04, Mendelovich(Proofpoint). Presto #8993: 38.41 → 38.69 CPU일 = 0.7%
### 미해소
- (없음)

## 16장 (라운드 1)

### ❌ 정정
- 티켓 답장 "The scheduled restarts can go" → ledger에 한도가 생길 때까지 재시작을 유지 — `HubLedger`는 어느 릴리스도 비우지 않는다(12장 본문, 02_plan). 점수판의 초당 190 scan × 8 B면 하루 약 125 MiB라 256 MB 힙은 며칠을 못 버틴다. 답장에 "One thing still grows" 한 문장 추가
- 데이터를 줄인 플래그가 "Only one" → 둘(compact headers, 문자열 중복 제거) — P31: 754 → 635 B. 헤더는 "a few bytes per object" → 일부 객체에서 8 B(2장)
- "we hadn't read a line of Waybill's code" → 호출 하나를 찾아 검색만 했다 — 같은 장 앞에서 `System.gc()`를 코드에서 찾았다
### ✅ 확인 (요약)
- GC 로그 다섯 줄, 423·6.9 s, P48 a·b·c 표, 점수판 1.0·1.1·1.2·1.7 = P49 run3, P49 파드, S09 표, 히스토그램 P48d, P36 146.3 / 5.9 = 캡처·로그
- `jfr print --events jdk.SystemGC --stack-depth 20` 다시 실행: 423건 모두 `allocateDirect`를 거친다. 두 이벤트 모두 `default.jfc`에서 켜져 있음. b의 녹화에도 `DirectBufferStatistics` 1,677개
- `Bits.java`(25.0.5.1): sleep 9번, 합 511 ms, `System.gc()`는 143행. soft reference 계산(여유 206 MB → 약 200초)은 4장과 맞음
- 코드 발췌 = `example/domain`, 16 MB = 419개. 직접 인용 원문 확인: SO 32913494(2015), Caffeine #637(2021-12-20)
### 미해소
- (없음)

## 부록 A (라운드 1)

### ❌ 정정
- `PrintFlagsFinal`이 "every flag"를 찍는다 → diagnostic·experimental은 잠금을 풀어야 나온다(25.0.5.1에서 약 500줄 대 약 910줄). `VM.flags`는 설정됐거나 JVM이 고른 것만 찍는다
- `AOTMode=on` "refuses to start without a usable cache" → `AOTCache`로 지정한 캐시를 쓸 수 없을 때 — 캐시를 지정하지 않으면 그냥 뜬다(실행 확인)
- `MaxDirectMemorySize`의 기본값: 출력에는 0으로 나온다고 밝힘
### ✅ 확인 (요약)
- 표의 기본값 전부를 25.0.5.1과 27.0.1.1에서 `PrintFlagsFinal`로 확인. 27에서 안 뜨는 셋(`ZGenerational`·`LockingMode`·`PretenureSizeThreshold`)은 macOS와 Linux 컨테이너에서, 무시되는 셋과 `G1IHOP` 경고는 macOS에서 실행 확인
- 두 설정 묶음을 인자 파일로 25·27에서 실행(별표에 따옴표 불필요), `VM.set_flag HeapDumpOnOutOfMemoryError true` 동작, `DebugNonSafepoints`는 잠금 해제가 앞에 와야 함
### 미해소
- (없음)

## 부록 B (라운드 1)

### ❌ 정정
- `asprof -e alloc`이 "counts bytes" → `--total`을 붙여야 바이트다(없으면 표본 수) — 4.6으로 실행: 제목이 "Allocation profile" 대 "Allocation profile (bytes)". 명령 둘에 추가 (9장의 `asprof -e alloc`도 확인할 것)
- `Pause Full`의 앞뒤 숫자가 비슷하면 "the heap is full" → 둘 다 괄호 안의 크기에 가까울 때만 — 16장의 `51M->50M(256M)`이 반례다
- `GC.run` "runs `System.gc()`" → 로그의 원인은 `Diagnostic Command`이고 `DisableExplicitGC`도 막지 않는다(실행 확인)
- 덤프의 "copy without its contents" → `BASIC`은 문자·바이트(문자열)만 지우고 `long` 같은 숫자 필드는 남긴다. `FULL`이 지운다 — MAT 1.17 도움말 `exportdump.html` (12장에도 해당)
- `Evacuation Failure` → `Evacuation Failure: Allocation` — `Pinned`는 자리 부족이 아니다
- 미터가 "the same thing" → "or part of it" — `jvm.buffer.memory.used`는 RSS의 한 몫이다
### 보충 (조언에 빠진 단서)
- 상대 파일 이름은 대상 JVM의 작업 디렉터리에 놓인다(`GC.heap_dump`·`JFR.dump` 실행 확인). 따로 준 `-Xlog:gc+age=trace`는 표준 출력으로 간다. `path-to-gc-roots`는 서비스를 잠깐 세울 수 있다. 8081은 예제의 관리 포트
### ✅ 확인 (요약)
- 모든 `jcmd` 명령(25, 27은 `help` 목록과 일부 실행. `System.trim_native_heap`은 Linux 25·27에서), `jfr` 뷰 넷, `asprof` 다섯과 `nativemem`·`jfrconv`, MAT 세 명령과 500행 제한을 실행
- `curl`을 Spring판 1.0에 실행: `System.gc()` 한 번 뒤 COUNT 1. 표의 미터 이름이 모두 `/actuator/metrics`에 있음
### 미해소
- (없음)

## 통합 뒤 확인 (라운드 1, 대상 `04_manuscript.md`)

범위: `editor_notes.md`의 "새로 쓴 기술 문장" 15개, 5·7·11·13·14·15·16장을 장 최종본과 낱말 단위로 대조, 나머지 장(1~4·6·8~10·12)도 숫자와 바뀐 문장을 대조. 수정은 원고에만 했다.

### ❌ 정정
- 11장 "In 1.1 the estimate filled the young generation before anything else could happen" → "In 1.1 the estimate helped to fill the young generation before humongous objects could carry the old one over its marking threshold" — P49 scoreboard 로그: 1.1은 eden 292가 찼을 때 old 31 + humongous 109~112 = 약 140 region(512의 45%인 230에 못 미침), 1.2는 eden 250~255에서 old 42 + humongous 188 = 230으로 문턱에 먼저 닿는다. young을 채운 것도 estimate만이 아니다(1.1 약 87 MB/s 중 1.2에서 없어진 몫이 약 절반)
- 14장 Blackburn 요약 "a collector's CPU cost hardly showed in the elapsed time" → "most of G1's CPU cost didn't show in the elapsed time" — 8장의 값은 경과 시간 약 10% 이하(두 배 힙), CPU 60%(세 배 힙). 10%는 "거의 안 보임"이 아니고, 수집기도 G1에 한정된다
### 보충 (통합하면서 빠진 단서)
- 10장 `GC.class_histogram`: 서비스가 멈춘다는 말이 빠져서 "stops the service for a moment"로 되살림 (2장에는 남아 있음)
### ✅ 확인 (요약)
- 1번(5장 old region, "likely"): 유지. JDK-8140326의 fixVersion은 22(JBS). `out/P10c/gc.log`와 `out/P10/gc.log`에서 mixed가 아닌 수집이 old region을 줄인 것은 모두 evacuation failure와 같은 수집이거나 그 뒤 세 번 안이다(GC(31)은 GC(29) 뒤 두 번째, GC(33)은 세 번째). 점수판 1.2 run3의 GC(10)·(12)·(14)도 같은 모양. cset 기록으로 직접 본 것은 아니므로 "We didn't trace it"도 맞다
- 2번 `--total`(부록 B 판정과 같음). 3·10번: 25.0.5.1의 `default.jfc`는 `OldObjectSample` stackTrace=false, `profile.jfc`는 true
- 4번: 근거는 `mergedObject`가 아니라 6장의 `RareEscape`(P15)다(편집 메모의 표기 착오). 문장은 맞다. 5번: 6장에 JDK 27의 16 B가 남아 있음. 6번 앞 문장: 측정 30초 안에서 1.0·1.2는 모두 `G1 Humongous Allocation`, 1.1은 모두 `G1 Evacuation Pause`
- 7·9번: 250,000 × 8 B = 2.0 MB. 8·11·12·13·15번 문제없음. 14번: Kotlin 2.5.0·Boot 4.2.1 = 빌드 파일
- 5장: 10.10 / 10.996 ms = `out/P10c/gc.log` GC(34). 7장: 바뀐 합산 문장과 arena 세 뜻이 앞뒤와 맞음
- 뺀 인용·값은 가리키는 장에 남아 있음: Pressler(3장), Stüfe와 Oracle NMT 인용(7장), Blackburn(8장), `Pinned`는 22부터(5장), Manes(12장), 25.0.4부터의 `OldObjectSample`(12장), arena 55개(7·15장). 11장에서 뺀 `RareEscape` 코드·출력·조언은 6장에 있음
- 13·15·16장: 단서·버전 표기·값의 뜻이 바뀐 곳 없음. 16장 답장의 약 2 MB와 재시작 조언은 12장과 맞음. "125 MB a day"는 원고에 없음
### 미해소
- (없음)

## 수락 게이트 뒤 확인 (라운드 1, 대상 `04_manuscript.md`)

범위: `editor_notes.md`의 "수락 게이트 뒤 새로 쓴 기술 문장" 29개. 수정은 원고에만 했다.

### ❌ 정정
- 16장(26번) "Latency in the pod doesn't separate the two" → "didn't improve" + 전체 요청의 p99.9 — page p99만 보면 겹치지만 전체 p99.9는 1.7의 세 실행이 모두 1.0의 두 실행보다 높다(8.0 / 1,519 / 27.0 대 5.1 / 7.3 ms, 전체 p99도 3.6 / 1,327 / 4.8 대 2.1 / 2.8). 최장 정지도 11.0~11.9 대 5.6~6.0 ms. 표본이 다섯이라 "더 느리다"고도 "더 빠르다"고도 하지 않는다 — `P49-pod-*`
- 15장(20번) 릴리스 1.5의 RSS "about 490" → "about 480" — P49-scoreboard-1.5: 486 / 475 / 484 MB. 490은 1.7의 값
### 보충 (빠진 단서)
- 15장(21번): 1.0의 p99(2 ms 미만)만 있고 1.5의 값이 없어서 1.5가 더 빨랐다고 읽힌다 → "It wasn't quicker, though: … a p99 of 6 ms" — `P46b-two-arenas` page p99 6.05 ms (기본 arena 실행도 2.65~7.57 ms)
- 14장(14번) region 크기 권고의 "resident memory you want back" → "from a heap that isn't pre-touched (Chapter 15)" — 책이 권하는 `AlwaysPreTouch`를 켜면 이 이득이 없다(15장)
### ✅ 확인 (요약)
- 27·28번: 스로틀링 19 / 나머지 넷 0 구간, 1.7-run2의 최장 정지 11.0 ms, 측정 중 concurrent cycle 0회. 원인 불명도 `runs-F.md` P49와 일치. 22번: 512 MB 파드에서 측정 중 의미 있게 걸린 2 CPU 실행은 이것뿐(나머지는 0~1구간, 0.0 s)
- ZGC 4·16번: 5장은 `CPU outside main` 4.05 / 5.30 s(네 배 교체 때 5.74 / 5.92 s), 14장은 GC 스레드만 7.8~18.6 대 2.5~5.6 ms/s. 재는 대상과 부하가 다르다는 설명이 맞고, 18.6 ms/s = 코어의 1.9%
- 3번 62.7배·40.9배, 7.0→4.5 s·6.1→4.0 s. 6·7번: 1.0의 RSS 572~618(폭 46) MB, 1.1은 수집 전 최대 447~448 MB
- 8~13·15번: 31/75 = 41%, RSS 차 112·143 / 125·113 MB, 수집 전 최대 510 / 332 / 338~339 MB, 정지 8.3 / 32.5 / 16.3 ms(둘째 실행도 같은 순서)
- 24·25·29번: 217·120회, 실패 20·28, 9회 × 3, 코어 0.34·0.63 대 0.21~0.29, 90 / 93 MB. 2·5·17~19·23번과 부록 A의 장 번호 문제없음. 1번은 저작자 결정
### 미해소
- (없음)
