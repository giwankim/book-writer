# 웹 리서치: JVM Performance Optimization (Java/Kotlin 백엔드)

> 확인일: 2026-12-26. 책 언어 en, 인용은 영어 원문.
> **표기 규칙**
> - `>` 인용문은 원문 페이지(내려받은 전문)에서 글자 그대로 대조한 문장이다. `…`는 생략.
> - **[의역]** = 요약 모델이나 2차 경로로만 본 내용. 따옴표로 인용하지 않는다.
> - **[실측]** = 이 리서치에서 직접 실행해 얻은 값. 환경을 함께 적는다. 책에 쓰면 "our measurement"로 밝히고 외부 출처로 돌리지 않는다.
> - 버전 표기는 "JDK {n}/{연도} 기준". 오래된 자료에는 "구버전 정보일 수 있음".
>
> **목차:** A 상태표(JDK 25/26/27/28) · B 플래그 표 · C 예제용 기준표(도구·CLI) · D 메커니즘 자료 · E 생산 사례 · F 측정 편향 · G 자료끼리 어긋나는 점 · H 수집 한계

---

# A. JDK 25 LTS → 26 → 27 → 28: 지금 무엇이 참인가

## A-1. 릴리스 상태 (openjdk.org/projects/jdk/{n}, 2026-12-26 확인)

| 릴리스 | 상태 | 성능 관련 JEP |
|---|---|---|
| JDK 25 (LTS) | GA 2025-09-16. 확인 시점 최신 업데이트 25.0.5.1 (2026-11-17) | 509 JFR CPU-Time Profiling (Exp), 514 AOT CLI Ergonomics, 515 AOT Method Profiling, 518 JFR Cooperative Sampling, 519 Compact Object Headers(제품), 520 JFR Method Timing & Tracing, 521 Generational Shenandoah(제품), 503 32비트 x86 제거 |
| JDK 26 | GA 2026-03-17 | 516 AOT Object Caching with Any GC, 522 G1: Improve Throughput by Reducing Synchronization, 500 Prepare to Make Final Mean Final |
| JDK 27 | GA 2026-09-15. 확인 시점 최신 업데이트 27.0.1.1 (2026-11-17) | **523 G1 default in all environments, 534 Compact Object Headers by default**, 536 JFR In-Process Data Redaction |
| JDK 28 | **미출시.** RDP1 2026-12-03(기능 동결), GA 예정 2027-03-09 | 401 Value Objects (Preview), 535 Shenandoah generational by default, 544 AOT Code Compilation, 545 Faster Startup/Warmup with ZGC, 546 Adaptive Heap Sizing for ZGC |

책의 기준선은 JDK 25 LTS로 잡고, 26/27의 바뀐 기본값을 박스로 알리는 편이 안전하다. JDK 27이 이미 GA이므로 "upcoming"이라고 쓰면 틀린다. JDK 28 항목은 "targeted to JDK 28, due March 2027"로만 쓴다.

## A-2. 기능별 이력

| 주제 | 이력과 현재 상태 | 출처 |
|---|---|---|
| Compact Object Headers | 450 실험(JDK 24, `-XX:+UnlockExperimentalVMOptions -XX:+UseCompactObjectHeaders`) → 519 제품(JDK 25, 기본 꺼짐) → 534 **기본 켜짐(JDK 27)**, 끄기 `-XX:-UseCompactObjectHeaders`. 옛 레이아웃은 향후 deprecate 예정 | https://openjdk.org/jeps/450, /519, /534 |
| Generational ZGC | 439 (JDK 21, `-XX:+ZGenerational` opt-in) → 474 기본(JDK 23) → 490 비세대 모드 제거(JDK 24). JDK 25에서 `-XX:+UseZGC`는 항상 세대형 | /439, /474, /490 |
| Generational Shenandoah | 404 실험(JDK 24) → 521 제품(JDK 25, `-XX:ShenandoahGCMode=generational`, 기본 모드는 여전히 satb) → 535 기본(JDK 28 예정) | /404, /521, /535 |
| G1 | 423 region pinning(JDK 22) → 475 late barrier expansion(JDK 24) → 522 이중 카드 테이블(JDK 26) → 523 모든 환경의 기본 GC(JDK 27) | /423, /475, /522, /523 |
| AOT 캐시(Leyden) | 483 클래스 로딩·링킹(JDK 24) → 514 한 단계 명령 + 515 메서드 프로파일(JDK 25) → 516 ZGC 포함 모든 GC의 객체 캐싱(JDK 26) → 544 네이티브 코드 캐싱(JDK 28 예정) | /483, /514, /515, /516, /544 |
| JFR | 518 협력적 샘플링, 509 CPU-time(실험, Linux 전용), 520 메서드 타이밍(모두 JDK 25) → 536 민감 정보 가림(JDK 27) | /518, /509, /520, /536 |
| Valhalla | 401 Value Objects는 JDK 28에 **preview**로 targeted. JDK 25~27 정식판에는 없음 | /401 |
| sun.misc.Unsafe 메모리 접근 메서드 | 471 deprecated for removal(JDK 23) → 498 런타임 경고(JDK 24). 다음 단계(예외)는 "JDK 26 or later"로 계획. **[실측] 27.0.1.1에서도 여전히 경고만 한다** (25와 동일). 제어: `--sun-misc-unsafe-memory-access={allow\|warn\|debug\|deny}` | /471, /498 |
| 문자열 중복 제거 | 192 (G1, JDK 8u20) → 현재 G1·ZGC·Shenandoah·Parallel·Serial 지원(**[실측]** 25.0.5.1에서 다섯 GC 모두 `String Deduplication is enabled`), 기본 꺼짐. JDK 25에서 ZGC는 young 문자열을 건너뜀. JDK 26에 JFR 이벤트 추가. java 맨페이지는 아직 "G1을 켜야 한다"고 적음(낡은 서술) | /192, JDK 25·26 릴리스 노트 |
| Virtual threads | 444 (JDK 21) → 491 synchronized pinning 제거(JDK 24). 스택은 힙의 stack chunk 객체 | /444, /491 |
| Elastic Metaspace | 387 (JDK 16) | /387 |

## A-3. JDK 26·27에서 조용히 바뀐 기본값 (기존 튜닝 글이 틀려지는 지점)

| 변경 | 버전 | 이슈 |
|---|---|---|
| G1 `GCTimeRatio` 12 → 24. 공식 1/(1+n)으로 GC CPU 목표 약 8% → 4% | 26 | JDK-8247843 |
| `InitialRAMPercentage` 1.5625 → 0. 초기 힙 = 최소 힙. **[실측]** 컨테이너에서 항상 8 MB로 시작 | 26 | JDK-8371986 |
| `UseGCOverheadLimit`가 G1에서도 동작 (그전에는 Parallel만) | 26 | JDK-8212084 |
| 모든 종류의 humongous 객체가 eager reclaim 대상 (그전에는 primitive 배열만) | 26 | JDK-8048180 |
| `-Xlog:cpu` 종료 시 CPU 시간 표, `MemoryMXBean.getTotalGcCpuTime()` | 26 | JDK-8364638 |
| `InitiatingHeapOccupancyPercent` → `G1IHOP`로 이름 변경. 옛 이름은 경고와 함께 동작 | 27 | JDK-8227106 |
| G1 `MinHeapFreeRatio/MaxHeapFreeRatio` 40/70 → 0/100 | 27 | JDK-8238686 |
| `UseCompressedClassPointers` obsolete (항상 켜짐) | 27 | 릴리스 노트 |
| **JFR `OldObjectSample`이 ZGC에서 비활성** — 누수 추적에 JFR을 쓰는 장에 영향 | 27 | JDK-8382740 |
| `MaxRAM`, `AggressiveHeap`, `Always/NeverActAsServerClassMachine`, `ParallelRefProcEnabled` | 26 deprecated, 27 무시됨 | 릴리스 노트 |

> "If you do not specify a garbage collector on the command line then the JVM will always select G1, regardless of the number of processors and the available physical memory."
> — JEP 523 (JDK 27)

> "At that time, testing showed that Serial had significant advantages in throughput and footprint in constrained environments with a single CPU or less than 1792 MB of physical memory."
> — JEP 523, JDK 9~26의 규칙 배경

**[실측] JDK 25 → 27로 옮길 때 기존 플래그의 반응** (Liberica 25.0.5.1 / 27.0.1.1, macOS aarch64)

| 플래그 | JDK 25 | JDK 27 |
|---|---|---|
| `-XX:+ZGenerational`, `-XX:PretenureSizeThreshold`, `-XX:LockingMode` | 받아들임 또는 경고 | **`Unrecognized VM option` — JVM이 시작하지 않음** |
| `-XX:MaxRAM`, `-XX:+AggressiveHeap`, `-XX:+ParallelRefProcEnabled`, `-XX:+AlwaysActAsServerClassMachine` | 정상 | `Ignoring option …; support was removed in 27.0` |
| `-XX:InitiatingHeapOccupancyPercent` | 정상 | deprecation 경고, 동작함 |
| `-XX:-UseCompressedClassPointers` | deprecation 경고 | 무시 |

## A-4. JDK 25 GA의 알려진 회귀

G1 + Transparent Huge Pages(`madvise` 설정)가 JDK 25 GA에서 큰 페이지를 얻지 못한다 (JDK-8366434, JDK 26에서 수정). 25.0.x 어느 업데이트에 백포트됐는지는 확인하지 못함.

> "There is a regression where G1 fails to obtain large pages with Transparent Huge Pages (THP) with G1 we noticed too late for the JDK 25 release. This may cause performance regressions in all applications that use THP with the madvise setting."
> — Thomas Schatzl, "JDK 25 G1/Parallel/Serial GC changes" (2025-08-12, 2025-09-03 갱신), https://tschatzl.github.io/2025/08/12/jdk25-g1-serial-parallel-gc-changes.html

---

# B. 튜닝 플래그: JDK 25 기본값과 상태

**[실측]** `java -XX:+UnlockDiagnosticVMOptions -XX:+UnlockExperimentalVMOptions -XX:+PrintFlagsFinal -version`, 25.0.5.1 (Liberica LTS), macOS aarch64, 32 GB / 10 CPU. 상태: P=product, D=diagnostic(`-XX:+UnlockDiagnosticVMOptions` 필요), E=experimental(`-XX:+UnlockExperimentalVMOptions` 필요), M=manageable(`jcmd <pid> VM.set_flag`로 실행 중 변경). "ergo"는 기기에 따라 달라짐. 27 열은 값이 다를 때만 적는다.

### 힙 크기·컨테이너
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

### 객체 레이아웃·TLAB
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

### G1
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
| UseGCOverheadLimit / GCTimeLimit / GCHeapFreeLimit | true / 98 / 2 (**25의 G1에는 효과 없음**) | P | G1에서도 유효(26부터) |
| ExplicitGCInvokesConcurrent / DisableExplicitGC | false / false | P | |

### ZGC / Shenandoah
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

### Metaspace·네이티브·코드 캐시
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

### JIT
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

### Safepoint·진단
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

# C. 예제용 기준표 (도구·CLI)

| 도구 | 최신 버전 (2026-12-26 확인) | 핵심 명령·시그니처 | 출처 |
|---|---|---|---|
| async-profiler | **4.6** (2026-10-19). JDK 27 지원은 4.5(2026-07-20)부터 | 아래 C-1 | https://github.com/async-profiler/async-profiler |
| JMH | **1.37** (2023-08-03) — 이후 새 버전 없음 | 아래 C-2 | https://github.com/openjdk/jmh |
| JOL | **0.17** (2023-02-27). **[실측]** JDK 25·27, COH 켠 상태에서도 정상 동작 | `java -Djdk.attach.allowAttachSelf=true -XX:+EnableDynamicAgentLoading -cp jol-cli-0.17-full.jar S.java`; API `ClassLayout.parseInstance(o).toPrintable()`, `GraphLayout.parseInstance(o).totalSize()` | https://github.com/openjdk/jol |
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

두 설정 모두 cutoff가 0 ns라서 `path-to-gc-roots=true`를 주지 않으면 OldObjectSample에 GC root 경로가 없다. 흔한 함정.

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

# D. 메커니즘 자료

## 자료 1: Oracle HotSpot GC Tuning Guide, Release 25
- 출처: https://docs.oracle.com/en/java/javase/25/gctuning/ (G1: garbage-first-g1-garbage-collector1.html, 튜닝: garbage-first-garbage-collector-tuning.html, ZGC: z-garbage-collector1.html)
- 저자·날짜: Oracle, JDK 25/2025 기준
- 신뢰성: 최상 (단, JDK 27 기본값과 다르고 `ParallelRefProcEnabled` 등 없어진 플래그를 싣고 있음)
- 핵심 주장:
  - 기본 힙: 초기 = 물리 메모리 1/64, 최대 = 1/4. 서버급 기기 = 프로세서 2개 이상 **그리고** 메모리 1792 MB 이상.
  - G1 주기: Young-Only 단계(Normal → Concurrent Start → Remark → Cleanup → Prepare Mixed)와 Space-Reclamation 단계(Mixed). Full GC는 최후 수단.
  - STW 한 번 = Pre Evacuate Collection Set → Merge Heap Roots → Evacuate Collection Set → Post Evacuate Collection Set.
  - ParallelGCThreads: CPU 8개 이하면 CPU 수, 넘으면 초과분의 5/8. ConcGCThreads = 그 1/4.
  - `System.gc()`, RMI 분산 GC(기본 1시간 `sun.rmi.dgc.client.gcInterval`)가 Full GC의 숨은 원인.
- 인용 가능한 구절:
  > "The general recommendation is to use G1 with its default settings, eventually giving it a different pause-time goal and setting a maximum Java heap size by using -Xmx if desired."
  > "Avoid limiting the young generation size to particular values by using options like -Xmn, -XX:NewRatio and others because the young generation size is the main means for G1 to allow it to meet the pause-time. Setting the young generation size to a single value overrides and practically disables pause-time control."
  > "To evacuate the collection set G1 manages a remembered set: the set of locations outside the collection set that contain references into the collection set."
  > "G1 by default automatically determines an optimal IHOP by observing how long marking takes and how much memory is typically allocated in the old generation during marking cycles. This feature is called Adaptive IHOP."
  > "G1 marking uses an algorithm called Snapshot-At-The-Beginning (SATB). It takes a virtual snapshot of the heap at the time of the Concurrent Start pause."
  > "Evacuation failure means that G1 could not move some objects during garbage collection."
  > "Humongous objects are objects larger or equal the size of half a region."
  > "The reason that a Full GC occurs is because the application allocates too many objects that can't be reclaimed quickly enough. Often concurrent marking has not been able to complete in time to start a Space-Reclamation phase."
  > "ZGC performs all expensive work concurrently, without stopping the execution of application threads for more than a millisecond."
  > "Because ZGC is a concurrent collector, you must select a maximum heap size such that the heap can accommodate the live-set of your application and there is enough headroom in the heap to allow allocations to be serviced while the GC is running."
- 관련 섹션: GC 기초, G1 튜닝, ZGC

실패 로그 예 (Oracle 가이드): `[9,740s][info ][gc] GC(26) Pause Young (Normal) (G1 Evacuation Pause) (Evacuation Failure: Allocation/Pinned) 2159M->402M(3000M) 6,108ms`. Full GC는 로그에서 `Pause Full (G1 Compaction Pause)`로 찾는다.

## 자료 2: Oracle Troubleshooting Guide 25 — Memory Leaks
- 출처: https://docs.oracle.com/en/java/javase/25/troubleshoot/troubleshooting-memory-leaks.html
- 신뢰성: 최상
- 핵심 주장: `OutOfMemoryError` 상세 메시지가 어느 메모리가 바닥났는지 알려 준다. Full GC 뒤 live set이 안정 부하에서 계속 늘면 누수 신호.
- OOM 메시지 목록: `Java heap space` / `GC Overhead limit exceeded` / `Requested array size exceeds VM limit` / `Metaspace` / `Compressed class space` / `request size bytes for reason. Out of swap space?` / `reason stack_trace (Native method)`
- 인용 가능한 구절:
  > "If the live set increases over time after the application has reached a stable state and is under a stable load, that could be a strong indication of a memory leak."
  > "This error does not necessarily imply a memory leak. The problem can be as simple as a configuration issue, where the specified heap size (or the default size, if it is not specified) is insufficient for the application."
  > "The overhead of JFR is very low, less than 1%, and it has been designed to be safe to have always on in production."
- 주의: "GC overhead limit exceeded"는 JDK 25까지 Parallel에서만 난다(26부터 G1). 가이드는 이 구분을 적지 않는다.
- 관련 섹션: 메모리 누수, OOM 진단

## 자료 3: TLAB — Shipilëv, JVM Anatomy Quark #4
- 출처: https://shipilev.net/jvm/anatomy-quarks/4-tlab-allocation/
- 저자·날짜: Aleksey Shipilëv, 갱신 2019-03-03
- 신뢰성: 최상 (수치는 구버전 정보일 수 있음)
- 핵심 주장: 빠른 경로는 JIT 코드에 인라인된 포인터 증가 한 번. 5천만 개 할당(Epsilon GC, 단일 스레드)에서 TLAB 256 KB 223 ms, 1 KB 548 ms, TLAB 끔 2785 ms.
- 인용 가능한 구절:
  > "The allocation path is inlined in the generated code, and as such does not require calling into GC to allocate the object."
  > "Notice how we are able to pull off 2.5 GB/sec allocation rate in a single thread. With 16 byte objects, this means 160 million objects per second. In multi-threaded workloads, the allocation rates may reach tens of gigabytes per second."
- 보충 (jdk25u `threadLocalAllocBuffer.cpp`): 목표 refill 횟수 = 100/(2×TLABWasteTargetPercent) = 50. refill waste 한계 = 희망 크기/64. 객체가 남은 공간보다 크고 남은 공간이 이 한계보다 크면 TLAB을 버리지 않고 바깥(공유 Eden)에 할당한다. TLAB 크기는 스레드별로 최근 할당량에 맞춰 GC마다 다시 정해진다.
- 관련 섹션: 할당 비용, "allocation is cheap, but…"

## 자료 4: 객체 레이아웃 — JEP 450/519/534, Shipilëv, **[실측]** JOL
- 출처: https://openjdk.org/jeps/450 · /519 · /534 · https://shipilev.net/jvm/objects-inside-out/ · https://shipilev.net/jvm/anatomy-quarks/24-object-alignment/
- 신뢰성: 최상
- 핵심 주장: 옛 헤더는 mark word 8바이트 + 압축 klass 4바이트(배열은 길이 4바이트 추가). COH는 klass 22비트를 mark word에 합쳐 8바이트. 클래스는 약 400만 개까지.
- 인용 가능한 구절:
  > "many workloads have average object sizes of 256 to 512 bits (32 to 64 bytes). This implies that more than 20% of live data can be taken by object headers alone."
  > "In one setting, the SPECjbb2015 benchmark uses 22% less heap space and 8% less CPU time."
  > "In another setting, the number of garbage collections done by SPECjbb2015 is reduced by 15%, with both the G1 and Parallel collectors."
  > "Amazon runs hundreds of services in production with compact object headers, most of them using backports of the feature to JDK 21 and JDK 17. SAP has already switched to compact object headers by default in their downstream OpenJDK fork, the SapMachine"

**[실측] 객체 크기(바이트)** — JOL 0.17, 25.0.5.1, 64비트, 8바이트 정렬. "no coops"는 `-XX:-UseCompressedOops`(힙 32 GB 이상 또는 ZGC와 비슷한 참조 크기; ZGC 자체는 따로 재지 않음)

| 객체 | 기본(JDK 25) | +COH (27 기본) | no coops |
|---|---|---|---|
| 필드 없는 객체 | 16 | 8 | 16 |
| `int` 1개 | 16 | 16 | 16 |
| `int` 2개 | 24 | 16 | 24 |
| `long` 1개 | 24 | 16 | 24 |
| `long`+`int` | 24 | 24 | 24 |
| 참조 1개 | 16 | 16 | 24 |
| `Integer` | 16 | 16 | 16 |
| `Long` | 24 | 16 | 24 |
| `String` (본체만) | 24 | 24 | 32 |
| `int[0]` | 16 | 16 | 16 |
| `int[1]`, `byte[1]` | 24 | 16 | 24 |
| `int[3]` | 32 | 24 | 32 |
| `Object[1]` | 24 | 16 | 24 |
| 빈 `ArrayList` | 24 | 24 | 32 |
| 빈 `HashMap` | 48 | 40 | 64 |
| `HashMap.Node` | 32 | 24 | 40 |
| `Optional` | 16 | 16 | 24 |
| `LocalDate` | 24 | 16 | 24 |
| `UUID` | 32 | 24 | 32 |
| `"hello"` (배열 포함, Latin-1) | 48 | 48 | 56 |
| `"hello한"` (배열 포함, UTF-16) | 56 | 48 | 64 |

| 100만 원소 그래프 전체 | 기본 | +COH | no coops |
|---|---|---|---|
| `int[1_000_000]` | 4,000,016 | – | – |
| `ArrayList<Integer>` (trim, 캐시 밖 값) | 20,000,040 | 〃 | 24,000,048 |
| `HashMap<Integer,Integer>` | 72,388,672 | 64,388,664 | 88,777,296 |

책에서 쓰기 좋은 관찰: COH는 모든 객체를 줄이지 않는다. `Integer`·`String`·`ArrayList`는 정렬 때문에 그대로이고, `Long`·`HashMap.Node`·작은 배열은 준다. `ArrayList<Integer>`는 `int[]`의 5배.

## 자료 5: Compressed oops
- 출처: Shipilëv Quark #23 https://shipilev.net/jvm/anatomy-quarks/23-compressed-references/ (갱신 2019-03-09) · Oracle VM Guide 25 https://docs.oracle.com/en/java/javase/25/vm/java-hotspot-virtual-machine-performance-enhancements.html
- 신뢰성: 최상
- 핵심 주장: 32비트 오프셋 << 3 → 32 GB. `-XX:ObjectAlignmentInBytes=16`이면 64 GB까지지만 정렬 손실이 커진다. 힙을 32 GB 바로 위로 올리면 참조가 8바이트가 되어 실제 담는 양이 줄 수 있다. 확인: `-Xlog:gc+heap+coops`.
- 인용 가능한 구절:
  > "With default object alignment of 8 bytes, shift is 3 (2³ = 8), therefore we can represent the references to 2³⁵ = 32 GB heap. Again, the same problem with base heap address surfaces here and makes the actual limit a bit lower."
  > "Because they're object offsets rather than byte offsets, oops can be used to address up to four billion objects (not bytes), or a heap size of up to about 32 gigabytes."
- 주의: ZGC는 compressed oops를 쓰지 않는다(자료 8).

## 자료 6: 쓰기 장벽·카드 테이블·Remembered set
- 출처: Shipilëv Quark #13 https://shipilev.net/jvm/anatomy-quarks/13-intergenerational-barriers/ (갱신 2019-03-03) · Schatzl "Card Table Card Size Shenanigans" https://tschatzl.github.io/2022/02/15/card-table-card-size.html · JEP 475 · JEP 522
- 신뢰성: 최상
- 핵심 주장: Serial/Parallel은 참조 저장마다 카드 1바이트 표시(힙 512바이트당 1바이트, 약 0.2%). G1은 여기에 region별 remembered set과 SATB pre-barrier가 더해져 훨씬 무겁다. Quark #13에서 100만 항목 HashMap 순회 갱신이 Epsilon 19,684 us 대 Parallel 25,224 us.
- 인용 가능한 구절:
  > "Write barriers consist of a pre barrier, to support concurrent marking, and a post barrier, to support the partition of heap regions into generations."
  > "In applications that heavily modify object-reference fields, we have observed throughput gains in the range of 5–15%."
  > "For example, on x64, write barriers are reduced from around 50 instructions to just 12. Owing to this, we have observed throughput gains of up to 5% even in applications that do not heavily modify object-reference fields."
  > "Each card table requires 0.2% of Java heap capacity, corresponding to an additional 2MB of native memory usage per 1GB of Java heap capacity."
  > "The reason is that G1 allows independent evacuation of any heap region, so every region needs its own remembered set."
- 버전 주의: 위 두 번째~네 번째 인용은 **JDK 26** 이야기(JEP 522). JDK 25의 G1은 아직 옛 장벽(약 50 명령)과 refinement 큐를 쓴다. 인용 앞 두 줄의 출처는 각각 JEP 475, JEP 522; 마지막은 Schatzl.

## 자료 7: Humongous·Region pinning
- 출처: 자료 1 · JEP 423 https://openjdk.org/jeps/423 · Schatzl "Heap Regions X-Large" https://tschatzl.github.io/2021/11/15/heap-regions-x-large.html · jdk25u `g1CollectedHeap.hpp`
- 신뢰성: 최상
- 핵심 주장: humongous 객체는 연속 region에 놓이고 마지막 region의 남는 공간은 버려진다. young GC로 옮기지 않는다. JDK 22 전에는 JNI critical region이 G1 GC 자체를 막았다.
- 인용 가능한 구절:
  > "The default GC, G1, takes the latter approach, disabling GC during every critical region. This has a significant impact on latency: If a Java thread triggers a GC then it must wait until no other threads are in critical regions."
  > "G1 typically does not move these objects, but only determines their liveness, and if they are not live, reclaims the space they occupy."
- 예시 계산: 힙 4 GB → region 2 MB → 1 MB를 넘는 배열은 humongous. 1 MB `byte[]` 자체도 헤더 때문에 넘는다. 진단은 `-Xlog:gc+heap=info`의 `Humongous regions: X->Y`.

## 자료 8: ZGC — JEP 439/474/490/376, Lidén 블로그, HotSpot 소스
- 출처: https://openjdk.org/jeps/439 · https://malloc.se/blog/zgc-jdk16 (Per Lidén, 2021-03-22) · https://malloc.se/blog/zgc-softmaxheapsize (2020-07-02) · jdk25u `zAddress.hpp`, `zGlobals.hpp`, `zHeuristics.cpp`
- 신뢰성: 최상
- 핵심 주장:
  - 메타데이터는 포인터 **하위** 비트에 있다. 소스의 배치 `RRRRMMmmFFrr0000`: remap 4, marked old 2, marked young 2, finalizable 2, remembered 2, 예약 4. (상위 비트 + multi-mapping 그림은 비세대 ZGC 시절 — 구버전.)
  - 페이지(JDK 25): small 2 MB(256 KB 이하 객체), medium 2–32 MB(최대 힙의 3.125% 이하인 2의 거듭제곱, 그 1/8 이하 객체), large(객체 하나).
  - 멈춤은 짧아도 할당 속도를 못 따라가면 **allocation stall**로 스레드가 멈춘다. JFR `jdk.ZAllocationStall`.
- 인용 가능한 구절:
  > "A colored pointer is a pointer to an object in the heap which, along with the object's memory address, includes metadata that encodes the known state of the object."
  > "A load barrier is a fragment of code injected by ZGC into the application wherever the application reads a field of an object that refers to another object."
  > "ZGC always uses 64-bit object pointers and can therefore accommodate metadata bits and object addresses for heaps up to many terabytes."
  > "ZGC now has O(1) pause times. In other words, they execute in constant time and do not increase with the heap, live-set, or root-set size (or anything else for that matter)."
  > "With multi-mapped memory the same heap memory is mapped into three separate virtual address ranges, so the heap usage reported by tools such as ps is around triple the amount of memory actually used."
- 마지막 인용은 비세대 ZGC(JDK 23까지의 선택지)에만 해당.

## 자료 9: 참조 처리 (soft/weak/phantom·finalizer)
- 출처: 자료 1 (튜닝 장, other-considerations.html) · jdk25u `referencePolicy.cpp` · JEP 421 https://openjdk.org/jeps/421
- 핵심 주장: SoftReference는 마지막 접근 뒤 (여유 힙 MB × `SoftRefLRUPolicyMSPerMB`) ms가 지나면 지워진다. 서버 VM은 최대 힙 기준으로 여유를 센다. 즉 4 GB 여유면 약 68분 — "메모리가 부족할 때만 비운다"는 믿음과 다르며 soft 참조 캐시가 old를 채운다. 참조 처리는 `-XX:ReferencesPerThread=1000`마다 스레드 하나. finalization은 JDK 18부터 제거 예정으로 deprecated. ZGC는 참조 처리를 major GC에서만 한다(Netflix, 자료 23).
- 관련 섹션: 누수, 캐시 설계

## 자료 10: Metaspace·클래스로더 누수
- 출처: Thomas Stüfe, https://stuefe.de/posts/metaspace/what-is-metaspace/ (2019-03-26) · https://stuefe.de/posts/metaspace/what-is-compressed-class-space/ (2019-03-27) · JEP 387 (JDK 16)
- 신뢰성: 최상. 할당기 내부 서술은 JDK 11 기준 — 구버전 정보일 수 있음(JEP 387 뒤로 buddy 할당기)
- 인용 가능한 구절:
  > "The allocated Metaspace for a class is owned by its class loader ¹. It is only released when that class loader itself is unloaded, not before."
  > "That in turn happens only after all classes loaded by this loader have no live instances anymore, and there are no references to these classes and its class loader, and a GC did run"
- 수치: Klass 하나 평균 약 1 KB → 기본 1 GB class space로 약 100만 클래스 (Stüfe).
- 진단: `jcmd <pid> VM.classloader_stats`, `VM.metaspace`; MAT "Duplicate Classes". 전형적 원인: ThreadLocal, JDBC 드라이버 등록, 종료되지 않은 스레드, 정적 캐시.

## 자료 11: Off-heap·direct buffer·glibc arena
- 출처: java 맨페이지 25 https://docs.oracle.com/en/java/javase/25/docs/specs/man/java.html · JEP 454 https://openjdk.org/jeps/454 · JDK-8293114
- 핵심 주장: direct buffer는 힙의 작은 `DirectByteBuffer` 객체가 붙든 네이티브 메모리로, 그 객체가 GC되어 Cleaner가 돌아야 풀린다. `MaxDirectMemorySize` 기본값은 사실상 최대 힙과 같다. `Arena`(JDK 22+)는 수명을 명시한다. `TrimNativeHeapInterval`(JDK 22+)이 glibc가 쥔 빈 메모리를 돌려준다.
- 인용 가능한 구절:
  > "A confined arena provides a bounded and deterministic lifetime: It is alive from the time the client opens the arena until the time the client closes the arena."
  > "Interval, in ms, at which the JVM will trim the native heap. Lower values will reclaim memory more eagerly at the cost of higher overhead. A value of 0 (default) disables native heap trimming."
- 실사례는 자료 28~30.

## 자료 12: Native Memory Tracking
- 출처: https://docs.oracle.com/en/java/javase/25/vm/native-memory-tracking.html (JDK 25/2025 기준) · Shipilëv Quark #12 (갱신 2019-09-03)
- 신뢰성: 최상
- 인용 가능한 구절:
  > "NMT tracks only the memory that the JVM or HotSpot VM uses, not the user's native memory."
  > "Enabling NMT causes a 5% -10% performance overhead."
- 주의: 5–10%는 Oracle 문서가 오래 유지해 온 문구로 측정 조건을 밝히지 않는다. 책에서는 "Oracle's guide warns of"로 귀속한다. NMT는 glibc 단편화와 서드파티 JNI 할당을 보지 못한다(자료 28의 LinkedIn 사례가 그 증거).
- **[실측]** hello 수준 앱(JDK 25, 힙 자동): 총 committed 623 MB 가운데 힙 516 MB, GC 61 MB, Code 9 MB. RSS가 아니라 committed임에 주의.

## 자료 13: 컨테이너 에르고노믹스
- 출처: java 맨페이지 25 · JEP 523 · JDK-8281181(`cpu.shares` 무시, JDK 19) · **[실측]**
- 인용 가능한 구절:
  > "Sets the maximum amount of memory that the JVM may use for the Java heap before applying ergonomics heuristics as a percentage of the maximum amount determined as described in the -XX:MaxRAM option for small heaps. A small heap is a heap of approximately 125 MB."

**[실측]** Docker, cgroup v2, 호스트 10 CPU aarch64, eclipse-temurin:25-jdk / 27-jdk, 플래그 없음. 초기 힙의 `–`는 기록하지 않은 값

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

핵심: JDK 26까지 "1 CPU 파드"는 말없이 Serial을 쓴다. Kubernetes CPU **request**(shares)는 JVM이 보지 않고 **limit**(quota)만 본다. 확인 명령: `java -Xlog:os+container=trace -version`, `java -XX:+PrintFlagsFinal -version`.

## 자료 14: 계층 컴파일·인라이닝·코드 캐시
- 출처: Oracle VM Guide 25(자료 5와 같은 장) · jdk25u `compilationPolicy.hpp` · B절 기본값
- 핵심 주장: 레벨 0 인터프리터, 1 C1(프로파일 없음), 2 C1+호출/루프 카운터, 3 C1+전체 프로파일, 4 C2. 소스 주석: 레벨 2가 3보다 약 30% 빠르다. 승격 조건은 `i > InvocationThreshold*s` 또는 `i > MinInvocationThreshold*s && i+b > CompileThreshold*s` (s는 컴파일 큐 길이에 따른 배율). 그러므로 "10,000번 호출되면 컴파일된다"는 비계층 시절 이야기.
- 코드 캐시: non-method / profiled / non-profiled 세 구획. 기본 240 MB(계층 끄면 48 MB). `jcmd <pid> Compiler.codecache`.
- 인용 가능한 구절:
  > "Tiered compilation can also achieve better peak performance than a regular server VM, because, the faster profiling phase allows a longer period of profiling, which can yield better optimization."
- 다형 호출: Quark #16 https://shipilev.net/jvm/anatomy-quarks/16-megamorphic-virtual-calls/ — 원소당 약 3 ns(megamorphic) 대 1 ns. 프로파일 폭은 `TypeProfileWidth=2`.

## 자료 15: Escape analysis·스칼라 치환
- 출처: Shipilëv Quark #18 https://shipilev.net/jvm/anatomy-quarks/18-scalar-replacement/ (갱신 2019-03-03) · JDK-8287061(JDK 22) · JDK-8316991(JDK 23) · **[실측]**
- 신뢰성: 최상. **단, 제어 흐름 합류(merge) 한계 부분은 구버전 정보.**
- 인용 가능한 구절:
  > "Hotspot does not do stack allocations per se, but it does approximate that with Scalar Replacement."
  > "But, EA is not ideal: if we cannot statically determine the object is not escaping, we have to assume it does."
  > "The most trivial breakage in current Hotspot EA is when control flow merges before the access." (2019 — JDK 23부터는 이 예가 최적화된다)

**[실측]** JMH 1.37, `-prof gc`, JDK 25.0.5.1, Apple M2 Pro, 2 forks × 5 × 1 s

| 벤치마크 | ns/op | B/op |
|---|---|---|
| 지역 객체 하나 | 0.495 | 약 0 |
| if/else 양쪽에서 생성(Quark #18의 split 예) | 0.495 | 약 0 |
| 위와 같음 + `-XX:+UnlockDiagnosticVMOptions -XX:-ReduceAllocationMerges` | 1.291 | 16 |
| null 또는 새 객체 | – | 약 0 |
| `new int[64]` | 0.417 | 약 0 |
| `new int[65]` | 15.15 | 280 |

`EliminateAllocationArraySizeLimit=64` 경계가 그대로 드러나 좋은 실습이 된다. 1 ns 미만 값은 측정 한계 근처이므로 책에는 B/op를 앞세운다.

## 자료 16: Deoptimization·uncommon trap·safepoint
- 출처: Quark #29 https://shipilev.net/jvm/anatomy-quarks/29-uncommon-traps/ (갱신 2021-07-21) · Nitsan Wakart, "Safepoints: Meaning, Side Effects and Overheads" http://psy-lob-saw.blogspot.com/2015/12/safepoints.html (2015-12-14)
- 핵심 주장: C2는 한 번도 안 탄 분기를 컴파일하지 않고 uncommon trap으로 둔다. 워밍업은 실제와 비슷한 프로파일로 해야 한다. 진단: `jfr view deoptimizations-by-reason`, `-Xlog:safepoint`.
- 인용 가능한 구절:
  > "to avoid sudden recompilation, you need to warm up with the similar profile as you would run later"
  > "Time To Safe Point(TTSP): Each thread enters a safepoint when it hits a safepoint poll. But arriving at a safepoint poll requires executing an unknown number of instructions."
- 구버전 주의: Wakart 글의 "counted loop에는 poll이 없다"는 JDK 10 loop strip mining(`LoopStripMiningIter=1000`) 뒤로 G1/ZGC 기본 설정에서 완화됨. 글의 "모든 safepoint가 global"도 JEP 312 thread-local handshake(JDK 10) 뒤로 달라짐.

## 자료 17: Virtual thread 메모리
- 출처: https://openjdk.org/jeps/444 (JDK 21) · https://openjdk.org/jeps/491 (JDK 24)
- 인용 가능한 구절:
  > "The stacks of virtual threads are stored in Java's garbage-collected heap as stack chunk objects. The stacks grow and shrink as the application runs, both to be memory-efficient and to accommodate stacks of depth up to the JVM's configured platform thread stack size."
  > "Unlike platform thread stacks, virtual thread stacks are not GC roots."
- 함의: 가상 스레드 수백만 개의 비용은 `-Xss`가 아니라 **힙**에서 난다. G1은 humongous stack chunk를 지원하지 않아 스택이 region 절반(최소 512 KB)에 이르면 `StackOverflowError`가 날 수 있다(JEP 444).
- 누수 관점: JEP 444는 virtual thread가 GC root가 아니라고 하지만, 블록된 virtual thread는 대개 그것을 깨울 객체가 참조하므로 "안 새는" 것은 아니다. `Thread.dump_to_file -format=json`으로 본다.

## 자료 18: AOT 캐시·시작·워밍업 수치
- 출처: /483, /515, /544
- 인용 가능한 구절:
  > "It starts in 4.486 seconds on JDK 23 and in 2.604 seconds on JDK 24 when using an AOT cache — also an improvement of 42%, by coincidence. The AOT cache occupies 130 megabytes." (Spring PetClinic 3.2.0, 약 21,000 클래스)
  > "Without AOT code, the AOT cache reduces the startup time of these applications by around 50% to 70%; with AOT code, the cache reduces their startup time by around 65% to 80%." (JEP 544, JDK 28 예정, 프레임워크 벤치마크 5종, 2코어 Linux/x64)
- JEP 515의 예: 짧은 Stream 프로그램 90 ms → 73 ms (19%), 캐시 약 250 KB(2.5%) 증가.

## 자료 19: Kotlin 메모리 비용
- 출처(모두 kotlinlang.org/docs, Kotlin 2.5.0/2026 기준): inline-classes.html · inline-functions.html · sequences.html · numbers.html · arrays.html · whatsnew20.html · whatsnew25.html
- 신뢰성: 최상
- 핵심 주장:
  - `@JvmInline value class`는 기본 타입으로 풀리지만 제네릭·인터페이스·nullable로 쓰이면 박싱된다.
  - `Int?`, `List<Int>`, `Array<Int>`는 박싱. `IntArray`는 `int[]`.
  - Kotlin 2.0부터 람다 기본 생성 방식이 invokedynamic(`LambdaMetafactory`). 그전에는 람다마다 클래스.
  - Kotlin 2.5.0은 여러 프로퍼티를 가진 full value class를 **실험적으로** 지원(Valhalla와 연결). 지금 JVM에서 평탄화된다고 쓰면 안 된다.
- 인용 가능한 구절:
  > "As a rule of thumb, inline classes are boxed whenever they are used as another type."
  > "Using higher-order functions imposes certain runtime penalties: each function is an object, and it captures a closure."
  > "Inlining may cause the generated code to grow. However, if you do it in a reasonable way (avoiding inlining large functions), it will pay off in performance, especially at \"megamorphic\" call-sites inside loops."
  > "the lazy nature of sequences adds some overhead which may be significant when processing smaller collections or doing simpler computations. Hence, you should consider both Sequence and Iterable and decide which one is better for your case."
  > "However, when you use generic types or nullable numeric types like Int?, the value is boxed and represented as an object."
  > "If you use the Array class with primitive values, the compiler boxes these values into objects. To avoid boxing overhead, you can use dedicated primitive-type arrays."
  > "In Kotlin 2.0.0, invokedynamic has become the default method for lambda generation."

## 자료 20: 문자열 — Compact Strings·중복 제거
- 출처: Oracle VM Guide 25 · JEP 192 https://openjdk.org/jeps/192 (2014 기준 측정)
- 인용 가능한 구절:
  > "Measurements have shown that roughly 25% of the Java heap live data set in these types of applications is consumed by String objects. Further, roughly half of those String objects are duplicates, where duplicates means string1.equals(string2) is true."
  > "the actual expected benefit ends up at around 10% heap reduction. Note that this number is a calculated average based on a wide range of applications."
- 주의: 이 25%/10%는 Compact Strings(JDK 9) **이전** 측정이라 지금은 이득이 더 작을 수 있다. 반례가 Uber Presto(자료 25, [의역]).
- `String.intern()`: Quark #10은 직접 만든 `ConcurrentHashMap` 인터너보다 느리다고 측정(2019 갱신).

## 자료 21: 힙 덤프 읽기 — Eclipse MAT 개념 문서
- 출처: https://help.eclipse.org/latest/topic/org.eclipse.mat.ui.help/concepts/dominatortree.html · shallowretainedheap.html · gcroots.html (MAT 1.17/2026 기준)
- 신뢰성: 최상
- 인용 가능한 구절:
  > "An object x dominates an object y if every path in the object graph from the start (or the root) node to y must go through x."
  > "Retained heap of X is the sum of shallow sizes of all objects in the retained set of X, i.e. memory kept alive by X."
  > "The edges in the dominator tree do not directly correspond to object references from the object graph."
  > "A garbage collection root is an object that is accessible from outside the heap."

## 자료 22: Kodewerk — jPDM과 GC 튜닝 관점
- 출처: https://www.kodewerk.com/application-tuning/ · https://www.kodewerk.com/gc/ · https://www.kodewerk.com/ (Kirk Pepperdine, 날짜 표기 없음, 2026-12 확인) · Monica Beckwith, "Tips for Tuning the Garbage First Garbage Collector" https://www.infoq.com/articles/tuning-tips-G1-GC/ (2013)
- 신뢰성: 최상 / InfoQ 글은 구버전(JDK 7·8 로그 형식)
- 인용 가능한 구절:
  > "Engagements are structured around jPDM — the Java Performance Diagnostic Model — which I authored in 2008 and have refined across two decades of client work. Structure shortens the time to diagnosis and makes the result reliable rather than reliant on the right tip surfacing at the right moment."
  > "A benchmark is only useful if it measures what you think it's measuring. Coordinated omission, harness effects, timing artifacts, environmental noise — there are many ways for that to go wrong."
  > "Get a simple baseline with min and max heap and a realistic pause time goal: Remove any additional heap sizing such as -Xmn, -XX:NewSize, -XX:MaxNewSize, -XX:SurvivorRatio, etc." (InfoQ, evacuation failure 대처 — 원리는 지금도 유효)
- **한계:** 공개 페이지에는 jPDM의 단계나 도식이 없다. 모델의 내부(예: 소비자 분류, 의사결정 나무)를 이 자료로 쓰면 안 된다. 워크숍 체크리스트(`research/primary/kodewerk-workshops.md`)까지가 근거.
- Pepperdine은 "Automatic Heap Sizing JEP" 기여를 언급한다.

---

# E. 생산 사례와 수치

## 자료 23: Netflix — G1 → Generational ZGC
- 출처: Danny Thomas(Netflix JVM Ecosystem), "Bending pause times to your will with Generational ZGC", 2024-03-06, https://netflixtechblog.com/bending-pause-times-to-your-will-with-generational-zgc-256629c9386b (Medium 차단 → 전문 미러 https://noise.getoto.net/2024/03/06/bending-pause-times-to-your-will-with-generational-zgc/ 에서 대조)
- 신뢰성: 최상. JDK 21 기준
- 인용 가능한 구절:
  > "More than half of our critical streaming video services are now running on JDK 21 with Generational ZGC"
  > "For a given CPU utilization target, ZGC improves both average and P99 latencies with equal or better CPU utilization when compared to G1."
  > "In the worst case we evaluated, non-generational ZGC caused 36% more CPU utilization than G1 for the same workload. That became a nearly 10% improvement with generational ZGC."
  > "ZGC has a fixed overhead 3% of the heap size, requiring more native memory than G1."
  > "Removing pauses as a concern allowed us to remove array pooling mitigations, freeing hundreds of megabytes of memory for allocations."
  > "In one large precompute workload we saw a 6–8% improvement in application throughput, shaving an hour off the batch time, versus G1." (← **Parallel GC**로 바꾼 배치 작업)
  > "For the workloads that have performed better with G1 vs ZGC, we’ve found that they tend to be more throughput oriented, with very spiky allocation rates and long running tasks holding objects for unpredictable periods."
- 분모: 36%/10%는 "평가한 최악의 한 경우"의 CPU 사용률, 기준은 같은 워크로드의 G1. 평균이 아니다.

## 자료 24: JetBrains — Compact Object Headers를 IDE에서 켜 보기
- 출처: Igor Kulakov, 2026-11, https://blog.jetbrains.com/idea/2026/11/where-did-the-saved-bytes-go-compact-object-headers-in-intellij-idea/
- 신뢰성: 최상. IntelliJ IDEA 2026.2.3, JBR 25.0.4, 구성마다 3회, on/off 순서 교차
- 결과(COH 끔 대비 켬):

| 지표 | Petclinic (Xmx 2048m) | Monorepo (Xmx 4096m) |
|---|---|---|
| RSS | −1.25% | +0.33% (Welcome 화면은 +3.22%) |
| 힙 객체(모델) | −6.3% | −8.2 ~ −8.4% |
| 할당량 | 671.2 → 612.3 MiB (−8.8%) | 5,241.6 → 4,558.2 MiB (−13.0%) |
| 동작 가능한 최소 -Xmx | 400 → 376 MiB (−6%) | 1,888 → 1,568 MiB (−17%) |

- 인용 가능한 구절:
  > "At identical -Xmx limits, compact headers produced no statistically significant or consistent reduction in overall RSS."
  > "Under identical workloads, compact headers eliminated 8.8% to 13.0% of total allocated volume."
- 쓰임: "heap savings ≠ RSS savings" — `-Xmx`를 함께 줄여야 절약이 드러난다.

## 자료 25: Uber — 대규모 JVM 튜닝 [의역]
- 출처: Baliga, Shang, Li, "Tricks of the Trade: Tuning JVM Memory for Large-scale Services" https://www.uber.com/en-US/blog/jvm-tuning-garbage-collection/ (2020-02-26). 직접 내려받기가 막혀 요약 경로로만 확인 — **따옴표 인용 금지**
- 신뢰성: 상, 수치는 원문 재확인 권장. JDK 8/CMS 시절 — 구버전
- 내용:
  - HDFS NameNode: 힙 120 → 160 GB로 늘린 뒤 ParNew 평균 시간 35% 증가. young 세대 조정으로 RPC 큐 시간 평균 500 ms 초과 → 400 ms, 최대 GC 시간 22 s → 1.5 s.
  - Hive Metastore(50 GB 힙, 분당 1,500–2,000 요청): 1 ms로 잘못 잡힌 JMX 지표 수집 간격(초당 1,000회 호출)을 고치자 GC 횟수 2,258 → 143 (횟수의 측정 창은 확인 못함). **튜닝이 아니라 할당 원인 제거**의 사례.
  - Presto coordinator: String Deduplication을 **끄자** 실행 시간 중 GC 멈춤 6.59% → 3%, 오류율 2.5% → 0.73%.

## 자료 26: AWS EMR HBase — G1 → Generational ZGC
- 출처: Chaudhary, Kandasamy, 2025-08-19, https://aws.amazon.com/blogs/big-data/improve-amazon-emr-hbase-availability-and-tail-latency-using-generational-zgc
- 신뢰성: 상 (벤더 벤치마크, 실서비스 아님). EMR 7.10, JDK 21, m5.4xlarge 코어 5대, YCSB 10억 행
- 인용 가능한 구절:
  > "During YCSB benchmarking, G1 GC exhibited 75 such pauses over a 7-hour period, whereas generational ZGC showed no long pauses under identical workload and testing conditions."
- 수치: 1시간 남짓 실행에서 GC 멈춤 총합 1분 24초 초과 → 1초 미만. 가동률 98.08% → 99.99%. "such pauses" = `JvmPauseMonitor`가 기록한 긴 멈춤.

## 자료 27: Morling — 4 GB 마이크로서비스에서 G1 vs ZGC
- 출처: Gunnar Morling, "Lower Java Tail Latencies With ZGC", 2025-09-17, https://www.morling.dev/blog/lower-java-tail-latencies-with-zgc/
- 신뢰성: 상. Java 25, Quarkus+Postgres, 1,000 req/s, 4 CPU/4 GB, 2분(첫 30초 버림). 저자 스스로 "not a super-scientific benchmark"라고 밝힘
- 핵심 주장: p99까지는 같고 p99.9·p99.99에서 ZGC가 유리. G1 멈춤 20 ms 초과 대 ZGC 최대 약 50 µs. 할당 약 12 GB/s(4코어)에서는 ZGC 우위, 약 30 GB/s(16코어 모두 사용)에서는 allocation stall 때문에 **G1 우위**.
- 인용 가능한 구절:
  > "This means that the collector can’t free up memory fast enough in order to keep up with the application allocating new objects at such a high rate. In that situation, ZGC will stall allocations until memory has become available again."
- 쓰임: "ZGC가 언제 지는가"를 보여 주는 가장 간결한 예.

## 자료 28: LinkedIn Venice — RSS가 늘지만 누수가 아니었던 경우
- 출처: Zac Policzer, "Taming memory fragmentation in Venice with Jemalloc", 2021-01-28, https://www.linkedin.com/blog/engineering/infrastructure/taming-memory-fragmentation-in-venice-with-jemalloc
- 신뢰성: 최상
- 핵심 주장: 몇 주 돌리면 노드가 OOM으로 죽음. NMT·jemalloc 프로파일 모두 누수를 못 찾음. 원인은 RocksDB 할당 패턴에서 온 glibc 단편화. jemalloc으로 바꾸자 안정.
- 인용 가능한 구절:
  > "We did find something though. When we used jemalloc, the problem went away. Resident Memory was no longer perpetually increasing and remained stable."
  > "it guarantees that internal fragmentation will never be more than 20% for a size range"

## 자료 29: GOV.UK Verify — Inflater 네이티브 누수
- 출처: oswald, frederico, thomaslee, "Using jemalloc to get to the bottom of a memory leak", 2015-12-11, https://technology.blog.gov.uk/2015/12/11/using-jemalloc-to-get-to-the-bottom-of-a-memory-leak/
- 신뢰성: 최상 (Java 8 시절, 원리는 유효)
- 핵심 주장: 48시간 넘게 돌리면 죽음. 힙은 평평, 힙 밖이 3.5 GB까지 증가. jemalloc `jeprof`로 `java.util.zip.Inflater.inflateBytes`가 프로세스의 43.4%(1.02 GB)임을 확인. 압축된 jar에서 정적 자원을 서빙하던 것이 원인. 압축하지 않은 jar 또는 nginx 서빙으로 해결.
- 인용 가능한 구절:
  > "Java memory growth is outside the heap and can go as large as 3.5G before it causes an Out-Of-Memory and gets killed by the Linux kernel."
- 진단 순서 예시로 좋다: 힙 → Metaspace → 네이티브 → 할당기 프로파일 → 스레드 덤프로 호출자 확인.

## 자료 30: Presto #8993 — `MALLOC_ARENA_MAX`
- 출처: https://github.com/prestodb/presto/issues/8993 (2017-09-17)
- 신뢰성: 상 (이슈 토론의 운영 데이터). 95노드, 힙 200 GB + 네이티브 50 GB
- 내용: `MALLOC_ARENA_MAX=2`로 OOM 사라짐. 4·8도 OOM 없음, 16은 OOM. 비용은 CPU 38.41일(기본) 대 38.69일(=2), 약 0.7%. glibc 기본 arena 수는 64비트에서 코어 × 8.

## 자료 31: LinkedIn 피드 — GC 튜닝 절차의 고전
- 출처: "Garbage Collection Optimization for High-Throughput and Low-Latency Java Applications", 2014, https://engineering.linkedin.com/garbage-collection/garbage-collection-optimization-high-throughput-and-low-latency-java-applications
- 신뢰성: 상. **Java 7u51, ParNew/CMS — CMS는 JDK 14에서 제거됨. 플래그는 구버전, 절차만 사용**
- 인용 가능한 구절:
  > "With the initial GC configuration, we incurred a young GC pause of 80 ms once every three seconds and 99.9th percentile application latency of 100 ms."
  > "In Hotspot JVM, the duration of young GC pause depends on the number of objects that survive a collection and not on the young generation size itself."
- 결과: 힙 32 → 40 GB 등 조정 뒤 p99.9 100 → 60 ms, young 멈춤 80 → 40–60 ms.

## 자료 32: Schatzl — G1 내부 개선 수치
- 출처: https://tschatzl.github.io/2025/08/12/jdk25-g1-serial-parallel-gc-changes.html · JDK 26 글(2026-02-26, 같은 블로그) · https://tschatzl.github.io/2026/08/10/jdk27-g1-serial-parallel-gc-changes.html
- 수치: JDK 25에서 remembered set 공유(JDK-8343782)로 64 GB 힙 벤치마크의 remset 최대치 약 2 GB → 약 0.75 GB. mixed GC 후보 선택 개선(JDK-8351405)으로 200 ms 목표에서 최대 400 ms까지 튀던 spike 제거.
- 쓰임: "업그레이드가 가장 싼 튜닝"의 근거.

---

# F. 측정 편향 문헌

## 자료 33: Coordinated omission — Gil Tene
- 출처: https://groups.google.com/g/mechanical-sympathy/c/icNZJejUHfE (2013) · wrk2 README https://github.com/giltene/wrk2
- 신뢰성: 최상 (개념의 원저자)
- 인용 가능한 구절:
  > "Omission on it's own is not a big problem, as long as the omission is random. … However, when omission is coordinated with observed events, it can dramatically skew the statistical analysis of the remaining results."
  > "Since each connection will only begin to send a request after receiving a response, high latency responses result in the load generator coordinating with the server to avoid measurement during high latency periods."
  > "Rather than measure response latency from the time that the actual transmission of a request occurred, wrk2 measures response latency from the time the transmission *should* have occurred according to the constant throughput configured for the run."
- 실무: 부하 도구는 고정 도착률(open model)로. HdrHistogram은 `recordValueWithExpectedInterval`로 보정. **GC 비교에서 특히 중요** — closed-loop 부하는 긴 멈춤을 표본 1개로 줄여 G1과 ZGC 차이를 감춘다.
- 원저자의 반론 조건: 시스템이 실제로 closed이고 클라이언트가 하나뿐이면 문제가 아니다(같은 스레드 토론).

## 자료 34: Safepoint bias — Nitsan Wakart
- 출처: "Why (Most) Sampling Java Profilers Are Fucking Terrible", http://psy-lob-saw.blogspot.com/2016/02/why-most-sampling-java-profilers-are.html (2016-02-24)
- 신뢰성: 최상. 도구별 평가는 2016 기준 — 구버전 정보일 수 있음
- 인용 가능한 구절:
  > "the profiler should sample all points in a program run with equal probability. If a profiler does not do so, it will end up with bias in its profile."
  - (위 문장은 Wakart가 Mytkowicz 외 "Evaluating the Accuracy of Java Profilers"를 재인용한 것 — 귀속은 논문으로)
- 현재 상태:
  - async-profiler README: safepoint bias 문제를 겪지 않는다고 명시.
  - JFR(JDK 25, JEP 518):
  > "Our new approach does not entirely avoid safepoint bias."

## 자료 35: 실행 시간 vs CPU 시간, JFR 하위 샘플링 — Bechberger / JEP 509
- 출처: Johannes Bechberger, "Java 25's new CPU-Time Profiler (1)", 2025-06-11, https://mostlynerdless.de/blog/2025/06/11/java-25s-new-cpu-time-profiler-1/ · https://openjdk.org/jeps/509
- 신뢰성: 최상 (구현자)
- 인용 가능한 구절:
  > "At every interval, say 10 or 20 milliseconds, five threads running in Java and one in native Java are picked from the list of threads and sampled."
  > "Execution time does not necessarily reflect CPU time. A method that sorts an array, e.g., spends all of its time on the CPU."
- 수치: 32스레드가 동시에 도는 기기에서 JFR 기본 샘플러는 최대 19%만 샘플링 → 10 ms 간격이 실제로는 53 ms(Bechberger).

## 자료 36: 할당 프로파일링과 관찰자 효과 — async-profiler 문서
- 출처: https://github.com/async-profiler/async-profiler/blob/master/docs/ProfilingModes.md (v4.6/2026 기준)
- 인용 가능한 구절:
  > "It also does not affect Escape Analysis or prevent from JIT optimizations like allocation elimination. Only actual heap allocations are measured."
- 쓰임: 바이트코드 계측 방식 할당 프로파일러(EA를 망가뜨림)와의 대비.

## 자료 37: 시계의 해상도 — Shipilëv, Nanotrusting the Nanotime
- 출처: https://shipilev.net/blog/2014/nanotrusting-nanotime/ (2014)
- 신뢰성: 최상. 수치는 2014년 기기 — 구버전
- 핵심 주장: `System.nanoTime()` 한 번의 지연과 최소 증가 폭이 모두 약 25–30 ns(Linux 측정).
- 인용 가능한 구절:
  > "you are unable to get a direct measurement of anything shorter than 30 ns"
- 쓰임: accuracy·precision·resolution 구분(워크숍 체크리스트의 측정 항목).

---

# G. 자료끼리 어긋나는 점 (본문에서 판단이 필요한 곳)

1. **Humongous 경계:** Oracle 가이드는 "larger or equal the size of half a region", JDK 25 소스는 `word_size > threshold`(정확히 절반은 humongous 아님). 본문은 "more than half a region"이 정확하고, 실무 차이는 없다.
2. **EA의 merge 한계:** 널리 인용되는 Quark #18(2019)의 예는 JDK 23 이후 재현되지 않는다(자료 15 실측). 옛 글을 근거로 "분기에서 만든 객체는 스칼라 치환이 안 된다"고 쓰면 틀린다.
3. **GCTimeRatio:** 가이드 25는 G1 기본 12(약 8%), JDK 26부터 24(약 4%).
4. **UseStringDeduplication:** 맨페이지는 G1 전용이라 적지만 실제로는 다른 GC도 지원.
5. **UseGCOverheadLimit:** 문제 해결 가이드 25는 일반 동작처럼 적지만 JDK 25에서는 Parallel에만 적용.
6. **JEP 498 일정:** "JDK 26 or later"에 예외로 바꾼다고 했으나 27.0.1.1에서도 경고 단계.
7. **COH 효과:** JEP의 SPECjbb −22% 힙 대 JetBrains의 RSS 변화 없음·할당 −9~−13%. 모순이 아니라 측정 대상이 다르다(벤치마크 힙 사용량 대 `-Xmx` 고정 RSS).
8. **"Amazon 30% CPU 감소"(COH):** InfoQ(2025-06-17, https://www.infoq.com/news/2025/06/java-25-compact-object-headers)가 "up to 30%"라고 전하지만 1차 출처를 찾지 못했다. JEP 519·534에는 이 수치가 없다. **쓰지 않거나 2차 출처로 귀속.**
9. **String dedup:** JEP 192는 평균 10% 힙 절감 예상, Uber Presto는 끄는 쪽이 나았다 [의역]. 워크로드에 따라 측정하라는 예.
10. **비계층 시절 `NonMethodCodeHeapSize`:** VM 가이드는 3 MB 고정이라 적지만 [실측] JDK 25에서는 약 5.6 MB(컴파일러 스레드 수에 따라 더해짐).

---

# H. 수집 한계

- **접근 실패/우회:** Netflix(Medium 차단, 전문 미러로 대조) · Uber(요약 경로만 → [의역]) · wiki.openjdk.org(ZGC·Shenandoah 위키) · bugs.openjdk.org HTML(Jira REST API로 수정 버전 확인) · DZone "JDK memory bloat containers"(확보 못함, 싣지 않음) · Microsoft Java devblog 글 1건.
- **확인하지 못한 것:** JDK-8366434(G1+THP)의 25.0.x 백포트 여부. "Amazon 30% CPU" 1차 출처. Uber Hive Metastore GC 횟수의 측정 창. jPDM 내부 구조(공개 자료 없음). x86-64에서의 실측(모든 실측은 aarch64).
- **구버전 비중:** Shipilëv Quarks(2019–2021), Wakart(2015–2016), Tene(2013), LinkedIn(2014)은 개념용. 플래그·수치는 A·B절 기준으로 다시 확인할 것.
- **의도적으로 제외:** 논문(paper-researcher 담당, 예: Mytkowicz 외), Reddit·HN·StackOverflow(community-researcher 담당), 날짜 없는 "Top 10 JVM flags"류.
- **실측 재현 조건:** Liberica 25.0.5.1·27.0.1.1(macOS aarch64), Temurin 25·27(Docker, cgroup v2), JOL 0.17, JMH 1.37. 측정 기기 1대, 소수 반복이므로 절대 시간보다 크기·B/op·선택된 GC 같은 결정적 값만 책에 쓰기를 권한다.
