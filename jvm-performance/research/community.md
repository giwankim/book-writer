# 커뮤니티 리서치: JVM Performance Optimization (Java/Kotlin backend)

- 검색 시점: 2026-12-26. 장르 tech-book, 책 언어 en. 메모는 한국어, 인용은 영어 원문 그대로.
- **이 문서의 모든 주장은 "커뮤니티 의견, 검증 필요"다.** 답변자가 HotSpot 개발자여도 마찬가지이며, 수치는 1차 소스나 직접 실행으로 확인한 뒤 본문에 쓴다.
- 따옴표 안 문장은 HN·StackExchange·GitHub·Discourse API, 메일링 리스트 아카이브, 블로그 원문에서 확인했다. 예외는 `[WebFetch 경유]`, 요지만 옮긴 것은 `[의역]`으로 표시했다. `…`는 중간 생략이다.
- `JDK:`는 글이 전제한 버전이다. 글에 없으면 "미기재"로 적고, 추정은 추정이라고 적었다.
- 점수와 조회 수는 수집 시점 값이다.
- `mail.openjdk.org`와 `bugs.openjdk.org`는 자동 요청에 403을 돌려줄 때가 있다. 링크가 죽은 것이 아니므로 브라우저로 확인한다.

## 먼저 볼 것: 버전이 바뀌면서 뒤집힌 상식

커뮤니티 글 다수가 JDK 8~21 시절 기록이다. 아래는 openjdk.org에서 확인한 현황(2026-12-26)이며, 옛 글을 인용할 때 함께 적어야 한다.

| 옛 상식 | 바뀐 점 |
|---|---|
| 작은 컨테이너는 조용히 SerialGC가 된다 | JDK 26까지만 맞다. JDK 27(GA 2026-09-15)부터 모든 환경의 기본값이 G1 (JEP 523) |
| 객체 헤더는 12바이트 | JDK 27부터 Compact Object Headers가 기본 (JEP 534). 끄는 플래그는 `-XX:-UseCompactObjectHeaders` |
| G1은 참조 쓰기 배리어가 비싸다 | JDK 26의 JEP 522로 배리어가 바뀌었다 |
| ZGC는 RSS가 3배로 보인다 | 비세대형 ZGC의 다중 매핑 이야기다. 세대형 ZGC에는 해당하지 않는다 |
| virtual thread는 `synchronized`에서 캐리어를 고정한다 | JDK 21~23 이야기. JEP 491(JDK 24) 이후 대부분 해소 |
| `-XX:+AggressiveOpts` | JDK 11 deprecated, 12에서 제거. 지금은 JVM이 뜨지 않는다 |
| JVM은 cgroup 한도를 모른다 | 최신 JDK는 인식한다. 다만 21.0.9·25 초기판에는 회귀 버그가 있었다 (패턴 1) |

JDK 28은 Rampdown Phase One이며 GA 예정일은 2027-03-09다. Value Objects(JEP 401)는 preview, ZGC 자동 힙 크기 조정(JEP 546)이 들어간다. G1 자동 힙 크기 조정은 아직 통합되지 않았다.

---

## 반복되는 고통·질문 (챕터 오프닝 소재)

### 패턴 1: 힙은 멀쩡한데 컨테이너가 OOMKilled 된다

- 출현 예시:
  - Stack Overflow: https://stackoverflow.com/q/53451103 — Nicolas Henneaux, 2018-11-24, 추천 221, 조회 약 11.5만. JDK: 미기재(8~11 시절)
    > "The heap size is set to 128 MB (-Xmx128m -Xms128m) while the container takes up to 1GB of memory."
  - Hacker News: https://news.ycombinator.com/item?id=16635882 — xcq1, 2018-03-21. JDK 8, Spring Boot
    > "which are configured to use max ~50M heap and ~150M total off-heap yet decide to use in excess of double that memory so we end up with either a lot of OOMKills or overly large memory limits."
  - Stack Overflow: https://stackoverflow.com/q/38597965 — sunsin1985, 2016-07-27, 추천 74. RSS와 NMT 합계가 맞지 않는다는 질문. JDK 8 시절
    > "How can I explain where did the rest of the memory 1272 - 790.55 = 481.44 MB go?"
  - Hacker News: https://news.ycombinator.com/item?id=41469955 — NightMKoder, 2024-09-06. JDK: 미기재
    > "Folks think that -XX:+UseContainerSupport fixes this whole thing, but it doesn't; there's no magic bullet."
    - 주의: 같은 댓글에는 JVM이 cgroup 한도를 모른다는 틀린 설명도 있다. 위 문장만 쓴다.
- **JVM 버그였던 사례** — https://github.com/adoptium/adoptium-support/issues/1389 (sebastianfeduniak, 2025-12-04). JDK: Temurin 21.0.9+10, ECS Fargate 2 vCPU/4GB, `MaxRAMPercentage=70`
  > "heap size is ~`5.31GB` - which is incorrect and even more than the memory available for the ECS Fargate task."
  - jerboaa(OpenJDK 컨테이너 지원 담당 개발자)의 답: https://github.com/adoptium/adoptium-support/issues/1389#issuecomment-3612345413
    > "The work-around is to use a hard memory limit until the fix is backported to JDK 21."
  - 원인은 JDK-8370572 (https://bugs.openjdk.org/browse/JDK-8370572). 26에서 수정됐고, 버그 시스템의 백포트 기록은 21.0.11과 25.0.3이다. 교훈은 "설정한 값이 아니라 실제로 잡힌 최대 힙을 확인하라"이다.
- 추정 원인 (커뮤니티가 공유하는 진단): 힙 밖 메모리(메타스페이스, 코드 캐시, 스레드 스택, 다이렉트 버퍼, GC 자료구조, malloc 단편화)를 예산에 넣지 않는다. 표준 답변은 apangin(Andrei Pangin, async-profiler 저자), https://stackoverflow.com/a/53624438, 2018-12-05, 추천 479, 채택. JDK 8~11 시절
  > "There is no guaranteed way to estimate full memory usage of a Java process, because there are too many factors to consider."

  > "Total memory = Heap + Code Cache + Metaspace + Symbol tables + Other JVM structures + Thread stacks + Direct buffers + Mapped files + Native Libraries + Malloc overhead + ..."

### 패턴 2: 힙이 아니라 malloc 아레나가 부풀었다 (glibc)

- 출현 예시:
  - Stack Overflow: https://stackoverflow.com/q/26041117 — Erhan Bagdemir, 2014-09-25. JDK 1.7.0_17
    > "we found some 64M memory blocks (in pairs) allocated by native process"
  - Hacker News: https://news.ycombinator.com/item?id=32306127 — paraiuspau, 2022-08-01. JDK: 미기재
    > "We've just tuned it for a java-based app which was also stuck in OOMkill hell, and this has completely resolved the situation (MALLOC_ARENA_MAX=2)."
  - Stack Overflow: https://stackoverflow.com/a/73832632 — user2610067, 2022-09-23, 추천 8. Spring Boot + Kafka. 본인이 비전문가라고 밝혔다
    > "Setting up export MALLOC_ARENA_MAX=2 solved the issue."
  - Hacker News: https://news.ycombinator.com/item?id=37792477 — pwagland, 2023-10-06. JDK: 미기재
    > "This in turn caused a large increase in AWS bills, as we had to increase the memory allocated to avoid the OOMK. We ended up moving to tcmalloc, mostly because the Debian packages worked the best for us."
- **반전:** 첫 질문에서 Lari Hotari는 2015-03-09에 `MALLOC_ARENA_MAX=4`를 "The cure"라고 답했다(https://stackoverflow.com/a/28935139, 추천 26). 채택된 것은 같은 사람이 이듬해 쓴 다른 답변이다(https://stackoverflow.com/a/35610063, 2016-02-24, 추천 36).
  > "It's also possible that there is a native memory leak. A common problem is native memory leaks caused by not closing a ZipInputStream/GZIPInputStream."
- 추정 원인: 스레드마다 아레나를 쓰는 glibc의 단편화. 아레나 환경 변수가 진짜 네이티브 누수를 가릴 수 있으므로 둘을 구분하는 절차가 필요하다.

### 패턴 3: 다이렉트 버퍼가 자란다. 그런데 범인은 라이브러리가 아니라 우리 코드였다

- **대표 사례 (제목과 결론이 반대):** https://github.com/netty/netty/issues/14598 "Adaptive: memory oom issue" — linking12, 2024-12-18. JDK 17, Netty 4.1.115+
  - 초기 동조: ww8912188, 2024-12-19
    > "Our service eventually went OOM after running for 16 hours."
  - 다섯 달 뒤 제보자의 결론: https://github.com/netty/netty/issues/14598#issuecomment-2889429481 (2025-05-19)
    > "We finally analyzed it and confirmed that it was our own code problem. The main reason for the issue was that we experienced slow h2 attack, which caused the slow attack request to not be released correctly when h2 connection go away;"

    > "I am sorry that many projects are afraid to use Adaptive because of this post."
- 다른 출현 예시:
  - https://github.com/netty/netty/issues/6125 — marfago, 2016-12-10. JDK 8u111, Docker. 실제 원인은 해제하지 않은 `ByteBuf`였다
    > "I monitored the heap whith many tools (jvisualvm, jmap, jcmd) and it looks ok."
  - https://github.com/netty/netty/issues/7699 — DonnyDarkoRabbit, 2018-02-08. JDK 8, Netty 4.1.16
    > "failed to allocate 16777216 byte(s) of direct memory (used: 3456106503, max: 3464495104)"
    - normanmaurer(Netty 프로젝트 리드):
      > "my first guess would be either you not correctly releasing `ByteBuf`s or you are writing to fast without taking care of back pressure."
  - Proofpoint 엔지니어링 블로그 — Liran Mendelovich, 2025-07-11, https://www.proofpoint.com/us/blog/engineering-insights/direct-memory-and-container-oomkilled-errors `[WebFetch 경유, 원문 재확인 필요]`. JDK: 미기재
    > "Even though the Java heap size limit was appropriate relative to the resources of the Docker pod, each test generated a Kubernetes OOMKilled error."
- 놀라는 지점: 최대 다이렉트 메모리의 기본값은 `-Xmx`와 같다(apangin, https://stackoverflow.com/a/53624438). 또 `-XX:+ExitOnOutOfMemoryError`는 다이렉트 버퍼 OOME에 반응하지 않는다. 질문 https://stackoverflow.com/q/50232400 (denisvlah, 2018-05-08, JDK 8u144), 채택 답변 https://stackoverflow.com/a/71841231 (Hal, 2022-04-12)
  > "ExitOnOutOfMemoryError is only intended to cover OutOfMemory errors thrown by the JVM itself."

### 패턴 4: 재배포할 때마다 새는 클래스로더 (ThreadLocal·메타스페이스)

- 출현 예시:
  - https://github.com/brettwooldridge/HikariCP/issues/148 — arpol1993, 2014-09-26. Tomcat 8.0.12, HikariCP 2.0.1. JDK: 미기재
    - chrisvest: https://github.com/brettwooldridge/HikariCP/issues/148#issuecomment-57055737
      > "`ThreadLocal#remove()` only removes the value for the calling thread, not all threads."
    - brettwooldridge(HikariCP 저자): https://github.com/brettwooldridge/HikariCP/issues/148#issuecomment-57055926
      > "If there are references, they will prevent the classloader itself from being garbage collected, hence the warning."
    - 이견도 있다. chrisvest는 같은 댓글에서 "I think Tomcat is overreacting, because ThreadLocals are eventually cleaned up anyway"라고 했다.
  - https://github.com/micrometer-metrics/micrometer/issues/7184 — QiuYucheng2003, 2026-02-11, 미해결. 운영 장애가 아니라 소스 분석으로 찾은 것
    > "This leads to java.lang.OutOfMemoryError: Metaspace after multiple redeployments."
    - 메인테이너 shakuzen, 2026-02-20:
      > "I'm surprised this has never been reported before. `DoubleFormat` has been like this since Micrometer 1.0.0."
  - https://github.com/spring-projects/spring-boot/issues/53194 — dolruk, 2026-12-15. JDK 25, Boot 4.2.0. #53208로 대체되어 닫힘
    > "Every new context therefore misses the cache and defines new `$$SpringCGLIB$$N` classes for its `@Validated` beans. Those classes are defined in the class loader of the proxied class, usually the application class loader, so they are never unloaded."
  - https://stackoverflow.com/q/36051813 — Jane, 2016-03-17, 추천 54, 조회 약 15.5만. JDK 8
    > "Heap usage was OK. Metaspace jumps after sometime when the same code flow was executed during performance testing."
    - 답변 https://stackoverflow.com/a/36294692 (dillip, 2016-03-29, 추천 42):
      > "It is a good thing that you have MaxMetaspaceSize defined, otherwise app will use native memory till it runs out to grow."
- 추정 원인: 웹 컨테이너 재배포 시절의 고전적 누수다. 컨테이너 이미지로 배포하는 팀에는 드물지만, 런타임 클래스 생성(CGLIB, JAXB, 스크립트 엔진)은 재배포가 없어도 메타스페이스를 늘린다.

### 패턴 5: 상한은 있는데 새는 것처럼 보인다 (Hibernate 쿼리 플랜 캐시)

- https://stackoverflow.com/q/31557076 — LastElb, 2015-07-22, 추천 54. Hibernate 4/5 시절
  > "within one hour of running the application, the heap grew to 630MB and with Hibernate's SessionFactoryImpl using more than 75% of the whole heap."
- 채택 답변 https://stackoverflow.com/a/40017486 (Neeme Praks, 2016-10-13, 추천 76):
  > "It basically boils down to having variable number of values in your IN clause and Hibernate trying to cache those query plans."
- 보완책: `hibernate.query.in_clause_parameter_padding=true`, Hibernate 5.2.18 이상 `[의역]` (https://stackoverflow.com/a/60417601, Alex, 2020-02-26, 추천 20)
- 추정 원인: 캐시는 엔트리 수(기본 2048)로 제한되는데 엔트리 하나가 아주 크다. **"상한이 있는 캐시"와 "메모리가 제한된 캐시"는 다르다.** Hibernate 6 이후의 동작은 확인하지 못했다.

### 패턴 6: 관측 도구가 누수의 원인이다 (메트릭 카디널리티·에이전트)

- https://github.com/micrometer-metrics/micrometer/issues/4629#issuecomment-1940929206 — DanielThomas, 2024-02-13 (DGS 사용자, 소속 미확인). JDK: 미기재
  > "tags internally can lead to very high numbers of distinct meters, and due to the lack of expiry, essentially cause a memory leak"
  - 함께 적은 수치: `gql.resolver: 39829`, `dgs.req.passport: 78941`, `gql.query: 6764525`
- https://github.com/micrometer-metrics/micrometer/issues/4729 — kelunik, 2024-02-08, 미해결. OkHttp 기본 계측의 태그 폭증 `[의역]`
- https://github.com/open-telemetry/opentelemetry-java-instrumentation/issues/9805 — altaiezior, 2023-11-02. JDK 21, 에이전트 1.28, virtual thread, 약 2K qps. 1.31.0에서 해소 보고
  > "we did a binary search in the instrumentations in use and identified that executors instrumentation is the one causing the issue."
- https://github.com/open-telemetry/opentelemetry-java-instrumentation/issues/12303 — huizeh, 2024-09-20. 메인테이너 laurit이 건넨 질문 목록이 힙 덤프 읽기의 모범이다
  > "which map it is that is large - what kind of keys it has - why are there so many of them - can the keys be collected - if not, what keeps them alive"
- https://github.com/micrometer-metrics/micrometer/issues/6086 — jensbaitingerbosch, 2025-04-04, 미해결. JDK 23, Micrometer 1.14.5, **Kotlin 코루틴**
  > "I could obsevre in our productive system a `SimpleObservation` object with 107 MB retained memory size (due to chained scopes) after a few hours uptime."
- 추정 원인: 사용자 입력(URI, 쿼리 문자열, ID)이 태그로 들어가고, 미터에는 만료가 없다. 프로파일러 쪽의 비슷한 논쟁은 논쟁 F에 있다.

### 패턴 7: 거대 객체(humongous)가 G1을 넘어뜨린다

- https://mail.openjdk.org/pipermail/hotspot-gc-use/2016-October/002497.html — Prasanna Gopal, 2016-10-07. JDK 7u40, 힙 5GB
  > "[G1Ergonomics (Heap Sizing) attempt heap expansion, reason: humongous allocation request failed, allocation request: 75497488 bytes]"
  - Jenny Zhang(Oracle)의 해석: https://mail.openjdk.org/pipermail/hotspot-gc-use/2016-October/002499.html
    > "What it means is g1 can not find 36 consecutive regions for that 72 mb object."
- https://mail.openjdk.org/pipermail/hotspot-gc-use/2025-May/002954.html — Oli Gillespie, 2025-05-20. JDK 17에서 21로 올린 뒤
  > "We have seen issues with G1 in several internal applications after upgrading from JDK17 to JDK21. We monitor heap occupancy after each collection cycle, and we saw spikes in occupancy after the upgrade."
  - 재현 코드가 메일에 있고 JDK-8355972로 이어졌다. 2026-12-26 현재 미해결. 장별 실습 예제로 쓸 만하다.
- 로그 오독: https://mail.openjdk.org/pipermail/hotspot-gc-use/2024-August/002943.html — Stefan Johansson(Oracle GC 팀), 2024-08-28. JDK 8u261
  > "I'm not sure we actually have humongous allocation failures here. In G1, when doing a humongous allocation, there is a check if we should start a concurrent marking cycle before doing the humongous allocations."
  - `G1 Humongous Allocation`은 실패가 아니라 수집을 시작한 이유다.
- 추정 원인: 리전 절반을 넘는 배열(직렬화 버퍼, 큰 응답 본문, 배치 목록). 흔한 처방은 리전 크기를 키우는 것이다. https://mail.openjdk.org/pipermail/hotspot-gc-use/2024-November/002947.html (Stefan Johansson, JDK 8u422, 힙 14GB)
  > "Looking at your heap size the default region size should be 4m, so increasing it to 8m could help: -XX:G1HeapRegionSize=8m."

### 패턴 8: G1인 줄 알았는데 SerialGC였다 (JDK 26까지)

- https://news.ycombinator.com/item?id=50527736 — Sid_Lmao, 2026-11-17
  > "Easy-to-miss detail: before JDK 27, the JVM only picked G1 with 2+ CPUs and ~1.8 GB of memory; otherwise, it silently used SerialGC. So a lot of 1- CPU Kubernetes pods have been on serial all along. Worth checking with -XX:+PrintCommandLineFlags before upgrading, since GC behaviour will change."
- https://stackoverflow.com/a/52477898 — apangin, 2018-09-24, 추천 21, 채택. JDK 10.0.1
  > "JDK 10 treats machine as "server" if it has at least 2 available CPUs and 2 GB RAM."
- https://mail.openjdk.org/pipermail/hotspot-gc-dev/2025-February/051121.html — Thomas Schatzl(Oracle G1 개발자), 2025-02-19
  > "it is very much confusing for them, getting a different garbage collector depending on environment"
- 오해가 도는 현장: seabrookmx는 https://news.ycombinator.com/item?id=50579643 에서 "Setting your CPU limit to 1 in Kubernetes does not mean the container sees a single logical processor."라고 했다. rileymichael이 https://news.ycombinator.com/item?id=50580112 에서 반박했다(JDK-8146115).
  > "that's incorrect, the jvm has been container aware for nearly a decade"
- 책에서 쓸 때: JDK 21·25 독자에게는 지금도 현실이고, 27로 올리는 독자에게는 **GC가 바뀌는 업그레이드**다.

### 패턴 9: 비동기 코드와 backpressure 누락이 메모리 사고가 된다

- **통째로 오프닝에 쓸 만한 사후 분석:** Allegro, Michał Kosmulski, "A comedy of errors. Debugging Java memory leaks", 2018-05-07, https://blog.allegro.tech/2018/05/a-comedy-of-errors-debugging-java-memory-leaks.html. G1. JDK: 미기재(8 시절로 추정)
  - 줄거리 `[의역]`: 한밤의 알림 → ZooKeeper와 네트워크 의심 → 실제로는 full GC → GC 플래그 튜닝(오히려 악화) → 힙을 들여다보니 `CompletableFuture`가 모든 데이터를 붙들고 있었음 → 고친 뒤 backpressure 누락까지 발견 → 힙 12GB에서 3GB로(나중에 4GB).
  > "full garbage collections happening once every 15 minutes and causing 20-second long [!] stop-the-world pauses."

  > "Lo and behold, we were actually loading all data into memory."

  > "a colleague who had kept a cooler head, suggested we do what we should have done in the first place, which is to look at what data we actually had in the heap."

  > "I started tuning garbage collection in order to avoid full GC before checking in detail what was really going on. This is a common trap"
  - Kirk Pepperdine이 글에 등장한다. `G1MixedGCLiveThresholdPercent=100`을 제안했지만 full GC를 막지는 못했다 `[의역]`. 이 책의 커버리지 체크리스트가 Kodewerk 워크숍이라 연결 고리가 된다.

### 패턴 10: ThreadLocal 캐시와 virtual thread가 만나면 폭발한다

- https://github.com/spring-projects/spring-boot/issues/39812 — Tythor, 2024-03-01. Boot 3.3.0-M2, Undertow, JDK 21 시절
  > "my application's memory usage increased to 20GB in just 30 seconds."
  - mhalbritter(Spring Boot 팀): https://github.com/spring-projects/spring-boot/issues/39812#issuecomment-1972689325
    > "When using thread pools, they usually have an upper bound for the size, limiting the maximum resource consumption. Unpooled virtual threads don't have that."

    > "you don't see the memory usage in VisualVM, as this is direct allocated memory, which is off-heap."
  - 이후: wilkinsona(Spring Boot 팀)가 2025-03-28에 "The memory leak in Undertow has since been fixed"라고 적었다. 2025년에도 RSS 증가 제보는 이어졌다.
- https://news.ycombinator.com/item?id=37615380 — adra, 2023-09-22
  > "I bumped into that one a few months ago with Netty that has a per thread cache for some things"
- 추정 원인: 스레드 수가 적다는 전제로 만든 스레드별 캐시. 스레드 풀이 암묵적인 동시성 제한이었다는 사실도 함께 드러난다.

### 패턴 11: Kotlin 코루틴이 컨텍스트를 붙들고 있다

- https://github.com/Kotlin/kotlinx.coroutines/issues/2930 — frost13it, 2021-09-13, 미해결. kotlinx.coroutines 1.5.0 이상
  > "sometimes the last value of the thread local stucks in a worker thread."

  > "It is hard to reproduce the issue, but I'm facing it periodically in production (it may take hours or days to arise)."
- https://discuss.kotlinlang.org/t/28332 — jelmerk의 질문(2024-03-17)에 broot가 답했다. broot 스스로 잘못 해석했을 수 있다고 단서를 달았다
  > "It looks like coroutines machinery still keeps references to continuations of functions that already returned."
- 패턴 6의 Micrometer #6086도 같은 부류다. 세 건 모두 원인이 확정되지 않았으므로 "코루틴은 샌다"로 일반화하지 않는다.

### 패턴 12: 숫자와 그림을 잘못 읽는다 (RSS, 커밋, 로그, flame graph)

- **flame graph의 x축은 시간이 아니다** — https://news.ycombinator.com/item?id=40824000 (usr1106, 2024-06-28)
  > "I was confused by them in the past, too. My problem was that I had used tools that use the x-axis for time."
- **그래프는 있는데 다음 행동을 모른다** — https://github.com/async-profiler/async-profiler/discussions/1239 (hayscoder, 2025-04-17, async-profiler 4.0)
  > "I am honestly having some problems turning it from a pretty graph that just makes me look at a bunch of code hierarchy on a witch hunt for memory leaks ... and actually getting it into real substantial findings."
- **힙 90GB인데 프로세스는 99GB** — https://mail.openjdk.org/pipermail/hotspot-gc-use/2014-January/001733.html (yao, HBase, JDK 7u40, G1). 답은 remembered set 약 7GB였다: https://mail.openjdk.org/pipermail/hotspot-gc-use/2014-January/001738.html
  > "the java process use a large heap (90GB), but the actual memory usage ($ top) is about 99GB."
- **메타스페이스 1GB는 예약이지 사용이 아니다** — https://stackoverflow.com/q/31075761 (Eugene To, 2015-06-26, JDK 8u45): "Java 8 reserves 1G for Metaspace just after it starts." 답변 https://stackoverflow.com/a/31076451 (the8472):
  > "this isn't memory that's being used, just virtual address space"
- **GC 오버헤드 그래프를 전체 메모리로 오독** — https://mail.openjdk.org/pipermail/hotspot-gc-use/2022-May/002924.html (Stefan Reich, 2022-05-06)
  > "35-40% savings in memory use just by using JDK 18???"
  - charlie hunt: https://mail.openjdk.org/pipermail/hotspot-gc-use/2022-May/002925.html — 그래프는 NMT의 GC 부분만 보여 준다.
- **soft reference 캐시의 정상 동작이 누수처럼 보인다** — https://github.com/ben-manes/caffeine/issues/674#issuecomment-1053681387 (ben-manes, Caffeine 저자, 2022-02-27)
  > "changes behavior from being a sawtooth pattern to mimic a memory leak pattern"
- **ZGC의 allocation stall** — https://stackoverflow.com/q/61923094 (hveiga, JDK 11). 답변 https://stackoverflow.com/a/61923235 (Taylor, 2020-05-20):
  > "a thread is asking for heap and none is available and so the requesting thread is blocking until heap becomes available."
- **NMT가 왜 필요한지 모른다** — https://news.ycombinator.com/item?id=38678094 (vanillax, 2023-12-18)
  > "Been doing big enterprise java for a decade and never ran into a scenario where I would need this."

---

## 실무 휴리스틱

### 휴리스틱 1: 플래그를 만지기 전에 힙에 무엇이 있는지 본다
- 출처: Allegro 사후 분석(패턴 9), OTel laurit의 질문 목록(패턴 6)
- 원문 (Krzysztof Ślusarski, 2026-08-19, https://krzysztofslusarski.github.io/2026/08/19/g1barrier.html, JDK 25·26):
  > "You should never use any JVM flags without knowing what consequences they may produce."
- 추천·동조 반응: 메일링 리스트와 이슈 트래커에서 거의 같은 결론이 반복된다.

### 휴리스틱 2: G1에서는 플래그를 지우고 다시 재 본다
- 출처: https://news.ycombinator.com/item?id=26559310 — pron(Ron Pressler, Oracle Java 팀), 2021-03-23. JDK 16 시절
- 원문:
  > "G1 in recent JDK versions also requires virtually no tuning (if your G1 usage had flags other than maximum heap size, maybe minimum heap size, and maybe pause target, try again without them)."
- 추천·동조 반응: Allegro 사례에서 young 크기 플래그(`G1NewSizePercent=40`, `G1MaxNewSizePercent=90`)는 "actually made matters much worse"로 끝났다. 발언자가 JDK 개발사 소속이라는 점은 감안한다.

### 휴리스틱 3: G1 자료구조 몫을 JDK 버전에 맞춰 예산에 넣는다
- 출처: https://mail.openjdk.org/pipermail/hotspot-gc-use/2022-May/002928.html — Thomas Schatzl, 2022-05-09. JDK 8·11·18
- 원문:
  > "In JDK8 the rule-of-thumb was like that you probably need to consider around 20% of Java heap, JDK 11 around 10% and with JDK 18 (probably) around 5% for G1 GC data structures to be fairly safe for all but the largest outliers with default ergonomics"
- 추천·동조 반응: apangin도 2018년에 약 10%를 들었다. JDK 21 이후의 공개 규칙은 찾지 못했다.

### 휴리스틱 4: `-Xms = -Xmx`는 이유를 말할 수 있을 때만
- 질문: https://mail.openjdk.org/pipermail/hotspot-gc-use/2019-May/002810.html — George Luiz Bittencourt
  > "I see a lot of people in the Java world saying to configure both the -Xms and -Xmx parameters as the same value. However I don't see a reason for that."
- 찬성 이유: https://mail.openjdk.org/pipermail/hotspot-gc-use/2019-May/002812.html — Paul Hohensee
  > "Another reason to set them equal is to make sure there's enough physical memory available to back the heap. Otherwise, you might get an OOM when the JVM tries to commit more memory."
- 조건: https://news.ycombinator.com/item?id=35200755 — lkorinth, 2023-03-17
  > "Setting Xms to Xmx is good and valid if you know how much memory you need (which often is the case)."
- 추천·동조 반응: 반대쪽 논거는 lkorinth가 인용한 Oracle 가이드다. 값을 잘못 고르면 JVM이 보정하지 못한다 `[의역]`.

### 휴리스틱 5: `MinRAMPercentage`는 최소 힙이 아니다
- 출처: https://stackoverflow.com/a/54297753 — apangin, 2019-01-21, 추천 122, 채택(질문 조회 약 8만). JDK 8u191+·10+
- 원문:
  > "It sounds counterintuitive, but both -XX:MaxRAMPercentage and -XX:MinRAMPercentage are used to calculate maximum heap size when MaxHeapSize / -Xmx is not set"
- 추천·동조 반응: 같은 질문의 2022년 답변(https://stackoverflow.com/a/73768997)은 여전히 잘못 이해하고 있다.

### 휴리스틱 6: 일시정지 목표를 낮추면 처리량을 낸다
- 출처: https://stackoverflow.com/q/35286350 — 2016-02-09. Spark 1.5.1, JDK 7/8 시절
- 원문:
  > "my application takes 2 min to complete with MaxGCPauseMillis = 200 (default) and 4 min with MaxGCPauseMillis = 1"
- 추천·동조 반응: 답변 https://stackoverflow.com/a/35353311 (Tao Mao, 2016-02-12, 추천 0) "when you lower MaxGCPauseMillis and hence latency, your throughput goes down too." 이 값이 full GC에만 적용된다는 틀린 답변도 있다(https://stackoverflow.com/a/72111307, 추천 -1).

### 휴리스틱 7: 단명 객체를 풀링하지 않는다
- 출처: https://news.ycombinator.com/item?id=49564909 — pron, 2026-09-04. JDK 25~27 맥락
- 원문:
  > "Don't try to help the GC by pooling objects. Mutating old objects can be expensive, while allocating new ones is cheap (at least for objects that don't do some exceptionally expensive initialisation)."
- 버전이 바뀌면 손튜닝이 손해가 된다는 일화: https://news.ycombinator.com/item?id=49567778 — pron
  > "I once spoke to a company that were very proud in getting something like a 10% improvement over naive code in Java 8, thanks to some hand optimisation they worked a lot on, only to discover that it caused a 15% regression compared to doing nothing special on JDK 11."
- 추천·동조 반응: 반론은 논쟁 D.

### 휴리스틱 8: `System.gc()`는 코드가 고장 났다는 신호, 하지만 끄는 플래그에도 대가가 있다
- 출처: https://stackoverflow.com/a/2414120 — Steven Schlansker, 2010-03-10, 추천 258, 채택
- 원문:
  > "The reason everyone always says to avoid System.gc() is that it is a pretty good indicator of fundamentally broken code."
- 다른 쪽: `-XX:+DisableExplicitGC`는 다이렉트 버퍼 회수를 늦춘다. https://stackoverflow.com/a/32913494 (the8472, 2015-10-02, 채택)
  > "memory allocated by direct buffers may accumulate for a long time before it is collected. In the long run that's not really a leak, but it will increase peak memory usage."
- 추천·동조 반응: 2012년 채택 답변(https://stackoverflow.com/a/12847260, Eric J., 추천 45)은 부작용을 본 적이 없다고 했다. 두 답변이 충돌하므로 다이렉트 버퍼 사용량이 많은지로 갈라 설명한다.

### 휴리스틱 9: `final`은 성능이 아니라 설계를 위해 쓴다
- 출처: https://stackoverflow.com/a/4279442 — Jon Skeet, 2010-11-25, 추천 335, 채택
- 원문:
  > "you should use final based on clear design and readability rather than for performance reasons."
- 추천·동조 반응: https://stackoverflow.com/a/21485260 (rustyx, 2014-01-31, 추천 116) "Short answer: don't worry about it!" 메서드·클래스의 `final`에 대한 이야기다. `static final` 상수와 record 필드 신뢰는 별개 주제다.

### 휴리스틱 10: `AggressiveOpts`는 JVM이 안 뜨는 플래그다
- 출처: https://stackoverflow.com/q/62715302 — MxTxx, 2020-07-03, 조회 약 1.7만. JDK 12 이상
- 원문:
  > "Unrecognized VM option 'AggressiveOpts' Error: Could not create the Java Virtual Machine."
- 추천·동조 반응: JDK 7u51에서 실제로 바꾼 것은 세 가지뿐이었다 `[의역]` (https://stackoverflow.com/a/21361242, valodzka, 2014-01-26, 추천 42): `AutoBoxCacheMax` 128→20000, `BiasedLockingStartupDelay` 4000→500, `UseFPUForSpilling`. 복사해 온 플래그의 수명을 보여 주는 좋은 예다.

### 휴리스틱 11: 캐시는 `maximumSize`로 제한하고 soft reference에 맡기지 않는다
- 출처: https://github.com/ben-manes/caffeine/issues/637#issuecomment-998331405 — ben-manes, 2021-12-20
- 원문:
  > "It is always preferred to use maximumSize because soft references have tended to cause problems in practice."

  > "In worst cases they can cause death spirals where they fill the heap and the GC pauses enough just to recover and the heap fills up immediately again."
- 추천·동조 반응: 패턴 5처럼 엔트리 크기가 들쭉날쭉하면 개수 상한만으로는 부족하다. weigher 기반 상한과 함께 설명한다.

### 휴리스틱 12: NMT는 켜 둘 만하지만 전부를 보여 주지 않는다
- 출처: https://stackoverflow.com/a/73167790 — apangin, 2022-07-29, 채택
- 원문:
  > "the overhead is quite small; 5-10% is definitely a large overestimation"
- 추천·동조 반응: https://stackoverflow.com/a/73175766 (Thomas Stuefe, NMT를 다뤄 온 OpenJDK 개발자, 2022-07-30, 추천 25, JDK 18 기준)
  > "It does not track other JDK memory usage (outside hotspot VM) or usage by third-party libraries."

### 휴리스틱 13: 아주 작은 파드 여럿보다 조금 큰 파드 몇 개
- 출처: https://news.ycombinator.com/item?id=50579926 — brunoborges, 2026-11-20
- 원문:
  > "Having very small containers and dozens of replicas is worse than having slightly bigger containers (cpu/memory limits) and fewer replicas"
- 추천·동조 반응: https://pvrlabs.xyz/articles/spring-boot-256mb-jdk25.html (Ted Kupolov, 2026-08-25, JDK 25) "On a machine this small, making the Java heap smaller can make the whole system worse." 통제된 비교 실험은 아니다. brunoborges가 https://news.ycombinator.com/item?id=50579810 에서 소문자 `-xmx`를 JVM이 무시한다고 했지만 **틀린 주장이다.** 직접 실행해 보니(Liberica 25.0.5.1, 27.0.1.1) `Unrecognized option: -xmx64m`을 내고 뜨지 않는다. 쓰지 않는다.

### 휴리스틱 14: 운영 프로파일링은 50ms 간격, JDK 21 GA와 virtual thread 조합은 조심
- 출처: https://github.com/async-profiler/async-profiler/issues/1788 — apangin, 2026-08. JDK 21 GA, async-profiler 4.5
- 원문:
  > "50ms CPU interval is usually safe for production profiling."

  > "JDK 21 (especially, GA version that you're running) is known to have performance issues with virtual threads and JVM TI agents"
- 추천·동조 반응: https://github.com/async-profiler/async-profiler/issues/779 에서는 아무 일도 하지 않는 JVMTI 에이전트로도 재현됐다 `[의역]`. APM 에이전트를 쓰는 팀에도 해당할 수 있다.

---

## 논쟁점

### 논쟁 A: G1을 어디서나 기본으로? (G1 대 Serial/Parallel)

- 관점 1: 작은 힙에서도 G1이 기본값으로 낫다
  - Monica Beckwith, 2025-03-17, https://mail.openjdk.org/pipermail/hotspot-gc-dev/2025-March/051557.html. SPECjbb2015, 1~2코어·2GB 컨테이너, `-Xmx`만 지정. JDK 24/25 개발판 시기(메일에 버전 없음)
    > "G1GC consistently outperforms SerialGC."
    - 함께 적은 수치: max_jOPS 1코어 1.78배, 2코어 2.84배. 512MB 힙에서 Serial은 OOM.
  - Thomas Schatzl, 2026-08-10, https://tschatzl.github.io/2026/08/10/jdk27-g1-serial-parallel-gc-changes.html. JDK 27
    > "G1 is not the best everywhere, but we think it is certainly the best to start off with."
- 관점 2: 작은 힙은 Serial/Parallel이 낫다
  - Kirk Pepperdine이 Beckwith에게, 2025-03-18, https://mail.openjdk.org/pipermail/hotspot-gc-dev/2025-March/051558.html
    > "Can you share GC logs for those runs? I'm asking because these results don't correlate with what I've been seeing. That said, I don't have enough data as of yet to draw any conclusions."
  - 같은 사람, 2025-06-24, https://mail.openjdk.org/pipermail/hotspot-gc-dev/2025-June/052996.html
    > "I believe I did mentioned that I have benchmarks that do better with the serial collector with smaller heaps. It isn't an outright objection but more of another data point."
  - cogman10, 2026-09-04, https://news.ycombinator.com/item?id=49565830
    > "when you start talking about sub 2G environments I've not seen a situation where the parallel and serial collectors won't handily beat G1 on pretty much every metric."
- 화해 지점: Schatzl은 https://mail.openjdk.org/pipermail/hotspot-gc-dev/2025-March/051623.html (2025-03-21)에서 Serial은 full GC가 없는 동안 좋고, full GC가 잦아지면 G1이 따라잡아 앞선다고 정리했다 `[의역]`. pron은 cogman10에게 어느 JDK의 G1이냐고 되물었다(https://news.ycombinator.com/item?id=49591947). **버전과 full GC 빈도를 밝히지 않은 비교는 의미가 없다**는 것이 이 논쟁의 교훈이다.

### 논쟁 B: ZGC면 끝인가

- 관점 1: GC 정지는 해결됐다
  - pradeepchhetri, 2021-03-23, https://news.ycombinator.com/item?id=26557282. Elasticsearch, 힙 약 92GB
    > "I moved my ES cluster (running with around 92G heap size) from G1GC to ZGC and saw huge improvements in GC."
  - znpy, 2024-03-30, https://news.ycombinator.com/item?id=39875823
    > "so far it seems that GC pauses are largely a solved issue when using ZGC"
- 관점 2: 메모리와 CPU로 값을 치른다
  - BinaryRage, 2023-10-10, https://news.ycombinator.com/item?id=37830321. JDK 21, Netflix의 Java 사용을 다룬 스레드
    > "Generational ZGC is fantastic, but losing compressed oops (it requires 64-bit pointers) is about a 20% memory penalty."
  - anko, 2026-10-18, https://news.ycombinator.com/item?id=50137745
    > "it encourages you to allocate a fair amount of memory to your heap, which isn't ideal in this world of kubernetes and microservices."
- 옛 오해: 비세대형 ZGC(JDK 11~)에서 RSS가 3배로 보인 것은 다중 매핑 탓이다. https://stackoverflow.com/a/62934057 (apangin, 2020-07-16, 추천 63)
  > "the operating system may report 3x larger memory usage"
- 힙이 모자라면 정지 대신 allocation stall이 온다(패턴 12, 11초 넘게 멈춘 사례).

### 논쟁 C: 운영에서 힙 덤프를 뜰 것인가

- 관점 1: 뜰 수 없거나 위험하다
  - Amit Mishra, 2016-11-10, https://mail.openjdk.org/pipermail/hotspot-gc-use/2016-November/002555.html. CMS
    > "We cannot take heap dump as this is standalone application having big heap size.(32G)"
  - mumblemumble, 2020-04-07, https://news.ycombinator.com/item?id=22803049
    > "Definitely do not use their cloud service to analyze heap dumps out of production. You will probably be leaking sensitive company secrets"
- 관점 2: 없으면 원인을 못 찾는다
  - fahimfarookme, 2026-06-20, https://news.ycombinator.com/item?id=48610585. **덤프 마스킹 도구 제작자라 이해관계가 있다**
    > "a heap dump writes live card numbers to disk in cleartext. Disable dumps and you lose the forensics."
- 중간 해법: 클래스 히스토그램을 시간 간격으로 비교하거나 JFR을 쓴다(Poonam Bajaj Parhar, https://mail.openjdk.org/pipermail/hotspot-gc-use/2016-November/002557.html) `[의역]`. 참고로 JDK 27에서는 세대형 ZGC일 때 `jdk.OldObjectSample` 이벤트가 꺼진다(https://inside.java/2026/09/28/performance-update-jdk27/, JDK-8382740).

### 논쟁 D: 할당을 줄이면 빨라지는가 (풀링·재사용)

- 관점 1: 할당은 싸고, 오래된 객체 변경이 비싸다
  - pron, 2021-03-24, https://news.ycombinator.com/item?id=26567213
    > "Allocate too much and you suffer; allocate too little (by which I mean reuse objects and mutate them a lot) and you also suffer."
  - Ślusarski의 실험(휴리스틱 1의 글): 참조 배열 `Arrays.fill`에서 G1이 Parallel보다 265배 느렸다. Corretto 25.0.3, Apple M4 Max, x86은 미측정
    > "139 milliseconds versus 0.5 millisecond. The same Java code, the same JDK, the same machine. G1 is 265 times slower."

    > "On JDK 26 the picture changes completely, because of JEP 522"
  - 과장 경계: _old_dude_, https://news.ycombinator.com/item?id=49566050 "Something rare in real application."
- 관점 2: 핫 루프와 큰 버퍼에서는 효과가 크다
  - bermanoid, 2011-07-20, https://news.ycombinator.com/item?id=2787062. JBox2d, JDK 6 시절
    > "we got more than a 4x speed increase by focusing exclusively on getting rid of small object shenanigans."
  - marginalia_nu, 2026-09-04, https://news.ycombinator.com/item?id=49568007
    > "Where pooling does sometimes win is for stuff like intermediate buffers for compression or decompression, since a Java alloc will zero the memory"
- 덧붙일 것: 탈출 분석을 믿고 설계하지 말라는 경고. https://stackoverflow.com/a/67797688 (apangin, 2021-06-02, 채택)
  > "Scalar Replacement is indeed a kind of optimization that you can never be absolutely certain about, because it depends on too many factors."

### 논쟁 E: 마이크로벤치마크를 믿을 것인가

- 관점 1: 숫자는 출발점일 뿐이다
  - JMH가 결과 끝에 직접 찍는 문구 (https://github.com/openjdk/jmh, `TextReportFormat.java`)
    > "REMEMBER: The numbers below are just data. To gain reusable insights, you need to follow up on why the numbers are the way they are."

    > "Do not assume the numbers tell you what you want them to tell."
  - Eugene Kuleshov, 2009-02-04, https://stackoverflow.com/a/513259, 추천 882, 채택(HotSpot 개발자들의 팁을 옮긴 것)
    > "Do not expect too much from micro-benchmarks; they measure only a limited range of JVM performance characteristics."
- 관점 2: 층을 내려가며 원인을 찾으면 유효하다
  - Ślusarski, 2026-08-19
    > "The assembly told me which instruction. But only the JDK source told me why that instruction was there"

### 논쟁 F: 프로파일러를 믿을 것인가 (JFR 대 async-profiler)

- 관점 1: 한계를 알고 쓴다
  - krzysztofslusarski, 2023-06, https://github.com/async-profiler/async-profiler/issues/758#issuecomment-1599466543
    > "Sorry, all profilers are lying, you just need get used to it :)"
  - 어느 JDK 버전을 믿을 수 있느냐는 질문에 apangin, https://github.com/async-profiler/async-profiler/issues/758#issuecomment-1599769625
    > "Unfortunately, none. Mapping PC addresses back to bytecode indices has always been problematic."

    > "What can be relied on so far - is the first non-inlined Java method."
- 관점 2: JFR은 큰 덩어리를 빠뜨린다
  - apangin, 2025-01-02, https://github.com/async-profiler/async-profiler/issues/1096. JDK 21·23. **경쟁 도구의 저자다**
    > "Since JFR only samples Java threads running Java code, JFR profile is inherently misleading due to the fact it silently discards all other samples"
  - JDK 25의 JFR CPU-time 프로파일링(JEP 509) 이후에도 맞는 말인지는 확인이 필요하다.
- 프로파일러 자체의 비용: async-profiler #1852 (https://github.com/async-profiler/async-profiler/issues/1852, arunkumarucet, 2026-12-09, JDK 21)는 네이티브 메모리 증가를 버그로 제보했고, apangin은 "This works as designed."라며 닫았다. 합의된 버그로 쓰지 않는다.

### 논쟁 G: virtual thread로 옮기면 메모리가 줄어드는가

- 관점 1: 스택 비용이 작아 동시성을 늘릴 수 있다 — JEP 문서의 논지이며, 커뮤니티에서 메모리 절감을 측정한 글은 찾지 못했다.
- 관점 2: 풀이 하던 제한이 사라지고 의존성 내부를 알아야 한다
  - krackers, 2024-07-29, https://news.ycombinator.com/item?id=41104802 (Netflix의 virtual thread 고정 사례 글에 대한 댓글). JDK 21
    > "relying on the developer to know about the internal synchronization behavior of all transitive libraries used seems risky."
  - 패턴 10의 Undertow 사례.
- 버전 주의: 고정 문제는 JDK 24 이후 크게 줄었다. 그래도 https://github.com/spring-projects/spring-boot/issues/51463 (2026-08-26, Boot 4.1.0, JDK 25.0.4)에서는 중첩 JAR 클래스 로딩 잠금에서 막힌다는 제보가 있다 `[의역]`.

### 논쟁 H: Kotlin 추상화의 비용 (Sequence, 배열, value class)

- Sequence 대 List
  - simtse, 2017-07-10, https://discuss.kotlinlang.org/t/3684
    > "List came out on top for larger sets on average instead of smaller sets of 100."
  - derektom14의 JMH, 2020-04-23, https://discuss.kotlinlang.org/t/17228. N=100000, ms/op: `loopListsOnce` 1.677, `loopListsTwice` 2.592, `loopOptimalOnce` 1.012, `loopSequencesOnce` 2.339. 한 번 순회에서는 Sequence가 List보다 느렸다.
  - 반대쪽: Sequence의 이점은 중간 컬렉션 제거와 조기 종료다 `[의역]` (https://stackoverflow.com/a/35630670, hotkey, 2016-02-25, 추천 166). **속도와 할당량을 나눠 재야 한다.** 할당량(`-prof gc`)까지 잰 글은 찾지 못했으니 책에서 직접 잴 만하다.
- 박싱
  - https://stackoverflow.com/a/45094889 (zsmb13, 2017-07-14, 추천 182, 채택)
    > "Array<Int> is an Integer[] under the hood, while IntArray is an int[]."
- value class
  - MooingDuck, 2025-12-31, https://discuss.kotlinlang.org/t/30923
    > "inline "value" classes provide an amazing way to reduce memory usage and improve cache efficiency, but are largely incompatible with generics, which force allocations"
  - kyay10, 같은 스레드
    > "Most of the value class work is blocked on seeing what Project Valhalla does."
- 걱정하지 않아도 되는 것: 널 검사. https://stackoverflow.com/a/31723265 (yole, JetBrains, 2015-07-30, 채택)
  > "only a single null check is performed, which does not have any noticeable overhead."
- 놓치기 쉬운 것: spread 연산자(`*array`)는 배열을 복사한다 `[의역]` (https://stackoverflow.com/a/68065710, pixel, 2021-06-21, 추천 13).

### 논쟁 I: 아직도 GC를 신경 써야 하나

- 관점 1: kasperni, 2026-08-13, https://news.ycombinator.com/item?id=49290419
  > "Are people still dealing with GC issues? I find that it basically just more or less works out of the box on modern JVMs."
- 관점 2: 이 문서의 패턴 대부분이 반례다. 다만 GC 알고리즘보다 **보유량과 힙 밖 메모리** 문제가 많다. 서문에서 책의 범위를 정당화하는 데 쓸 수 있다.

---

## 수집 한계

- 미접근 플랫폼:
  - Reddit(r/java, r/Kotlin): 자동 접근이 차단되어 우회하지 않았다. **요청받은 소스 중 가장 큰 공백이다.**
  - Netflix 기술 블로그(403): HN 반응만 인용했다. DZone의 JDK 17 아레나 글도 열지 못했다.
  - Lobsters는 읽었으나 단독 근거로 쓸 만한 것이 적었다. OpenTelemetry·Micrometer 외에 Quarkus·Elasticsearch·Trino 이슈 검색은 성과가 없었다.
- 언어 편중: 영어만 검색했다. 한국어·일본어 커뮤니티는 다루지 않았다.
- 시기 편중: 추천 수가 높은 Stack Overflow 답변은 대부분 JDK 7~11 시절이다. 최신 자료는 HN·GitHub·메일링 리스트(2025~2026)에 몰려 있다.
- Kotlin 근거가 얇다. 성능 스레드는 2017~2020년 포럼 글이 중심이고, Kotlin 백엔드의 메모리 장애를 끝까지 분석한 공개 사후 분석은 찾지 못했다.
- 발언자 편향: Oracle GC·Java 팀(Schatzl, Johansson, pron), async-profiler 저자(apangin), 도구 제작자(fahimfarookme)는 이해관계가 있다.
- 본문에 쓰기 전 확인할 것: Hibernate 6 이후 쿼리 플랜 캐시, JDK 21 이후 G1 오버헤드 비율, JEP 509 이후의 JFR 비교, Proofpoint 인용문 원문.
