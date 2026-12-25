# 논문 리서치: JVM Concurrency (virtual threads, structured concurrency, Kotlin coroutines)

- 조회 시점: 2026-12-24. 서지는 Crossref·DOI 레코드(또는 원문 표지)로 확인. 피인용수는 OpenAlex 기준.
- **확인 등급** — `전문`: 원문 PDF의 해당 부분을 직접 읽음 / `초록`: 서지와 초록만 확인. `초록` 항목은 초록 밖의 내용을 이 논문 근거로 쓰지 말 것.
- 직접 인용(`>`)은 원문에서 옮긴 문장이다. "해석"·"독자 전달"은 리서처의 설명이지 논문의 주장이 아니다.

| # | 논문 | 등급 | 쓰임 |
|---|---|---|---|
| 1 | Little 2011 (+1961) | 전문 | 필요한 동시성 계산 |
| 2 | Amdahl 1967 | 전문(재수록본) | 병렬화의 상한 |
| 3 | Gunther 2008 (USL) | 전문 | 스레드를 늘렸는데 느려지는 이유 |
| 4 | Manson·Pugh·Adve 2005 (JMM) | 전문 | happens-before, volatile |
| 5 | Lu 외 2008 | 전문 | 동시성 버그의 모양 |
| 6 | Hoare 1978 (CSP) | 전문 | 채널의 뿌리 |
| 7 | Dijkstra 1968 + 구조적 동시성 기원 | 전문(전사본) | structured concurrency |
| 8 | von Behren 외 2003 | 전문 | 스레드 대 이벤트, Loom의 선례 |
| 9 | Lea 2000 (+Blumofe·Leiserson 1999) | 전문(+초록) | ForkJoinPool, work stealing |
| 10 | De Wael 외 2014 | 전문 | fork/join 안티패턴 |
| 11 | Elizarov 외 2021 | 초록 | 코루틴 설계 |
| 12 | Brockbernd 외 2024 | 전문 | 실제 코루틴 버그 |
| 13 | Koval 외 2023 (Lincheck) | 전문 | 동시성 테스트 |
| 14 | Brzeziński·Charlak·Kozieł 2026 | 전문 | virtual threads 대 WebFlux |

보조 자료 S1~S6은 끝에 있다.

---

## 논문 1: Little's Law as Viewed on Its 50th Anniversary
- 저자·연도: John D. C. Little, 2011
- 발표처: Operations Research 59(3), pp. 536–549
- DOI: 10.1287/opre.1110.0940
- 원 증명: John D. C. Little, "A Proof for the Queuing Formula: L = λW", Operations Research 9(3), pp. 383–387, 1961, DOI 10.1287/opre.9.3.383 (서지만 확인)
- 피인용수: 329 / 1961년 논문 4,165
- 요약: 시스템 안의 평균 개수 L은 평균 도착률 λ와 평균 체류 시간 W의 곱이다. 저자가 50년간의 이론과 실무 적용을 돌아본다. 서버에 적용하면 처리 중인 평균 요청 수 = 초당 요청 수 × 평균 응답 시간이다. 저자는 컴퓨터 구조 사례에서 W를 평균 응답 시간(latency)으로 직접 대응시킨다.
- 방법론: 유한 구간 [0, T]에서의 표본 경로 논증과 정상 상태 버전을 정리. 유한 구간 버전 LL.1은 정상성을 요구하지 않고, 시작·종료 시 비어 있지 않은 시스템으로의 확장(LL.2)도 다룬다.
- 핵심 수치: 실험 수치 없음(항등식).
- 인용할 만한 문장:
  > "Little's Law says that the average number of items in a queuing system, denoted L, equals the average arrival rate of items to the system, λ, multiplied by the average waiting time of an item in the system, W." (p.536)
- 독자 전달: 초당 1,000건 × 평균 200 ms = 평균 200건이 동시에 처리 중(설명용 예시, 논문 수치 아님). 스레드 풀이 50개면 왜 줄이 서는지 바로 보인다. virtual thread는 W를 줄이는 게 아니라 감당할 수 있는 L을 키운다(해석).
- 주의: 평균 간의 관계다. p99나 최대 동시성은 알려주지 않는다.

## 논문 2: Validity of the Single Processor Approach to Achieving Large Scale Computing Capabilities
- 저자·연도: Gene M. Amdahl, 1967
- 발표처: AFIPS '67 (Spring) Joint Computer Conference, pp. 483–485
- DOI: 10.1145/1465482.1465560 (읽은 판본: IEEE SSCS News 2007 여름호 재수록, DOI 10.1109/N-SSC.2007.4785615)
- 피인용수: 5,885
- 요약: 병렬화할 수 없는 부분이 전체 속도 향상의 상한을 정한다는 논증. 데이터 관리 부수 작업이 순차적이므로 프로세서를 늘려도 한계가 있다고 주장한다. **오늘날 쓰는 공식은 이 글에 없다** — 산문으로만 논증한다. 공식은 논문 3의 식 (2)를 근거로 쓸 것.
- 방법론: 당시 컴퓨터 사용 통계에 기반한 논증. 통제 실험 아님.
- 핵심 수치: 부수 작업이 production run에서 **실행된 명령어의 40%**, 약 10년간 거의 일정. 이 오버헤드만으로 처리율 상한은 **순차 처리율 대비 5~7배**(부수 작업을 별도 프로세서로 옮겨도).
- 인용할 만한 문장:
  > "the effort expended on achieving high parallel processing rates is wasted unless it is accompanied by achievements in sequential processing rates of very nearly the same magnitude." (재수록본 p.19)
- 독자 전달: 순차 비율 5%면 코어가 무한해도 최대 1/0.05 = 20배(공식에서 계산한 예시). `synchronized` 블록이 바로 그 순차 비율이다.
- 주의: 40%와 5~7배는 1960년대 통계다. 현대 시스템 수치로 쓰지 말 것.

## 논문 3: A General Theory of Computational Scalability Based on Rational Functions (USL)
- 저자·연도: Neil J. Gunther, 2008
- 발표처: arXiv 프리프린트 (v2, 2008-08-25). 심사 게재 여부: 미확인
- arXiv ID: 0808.1431 [cs.PF]
- 피인용수: 미확인
- 요약: Universal Scalability Law는 Amdahl의 법칙에 두 번째 비용을 더한다. 경합(σ, 줄 서기)은 곡선을 평평하게 만들고, 일관성 비용(κ, 서로 데이터를 맞추기)은 곡선을 **꺾어 내린다**. κ = 0이면 Amdahl의 법칙과 같다. 최대점 p*를 넘으면 자원을 더할수록 처리율이 떨어진다.
- 공식:
  - Amdahl, 식 (2): S(p) = p / (1 + σ(p − 1)), p → ∞일 때 1/σ
  - USL, 식 (5): C(p) = p / (1 + σ(p − 1) + κp(p − 1))
  - 최대점, 식 (6): p* = √((1 − σ)/κ)
- 핵심 수치: 실측 없음. 그림 1의 매개변수는 저자가 과장했다고 밝힌 값이다.
- 인용할 만한 문장:
  > "The important implication is that beyond p∗ the throughput becomes retrograde." (§2.3)
- 독자 전달: 한 계산대에 줄 서기 = 경합. 회의 참석자가 늘수록 서로 맞춰야 할 쌍이 늘어나는 것 = 일관성 비용.
- 주의: p는 이 논문에서 물리 프로세서 수다. 스레드 수에 적용하면 유추임을 밝힐 것.

## 논문 4: The Java Memory Model
- 저자·연도: Jeremy Manson, William Pugh, Sarita V. Adve, 2005
- 발표처: POPL '05, pp. 378–391
- DOI: 10.1145/1040305.1040336 (SIGPLAN Notices 40(1) 판: 10.1145/1047659.1040336)
- 피인용수: 780
- 요약: Java 5.0에서 개정된 메모리 모델을 설명한다. 핵심 약속은 하나다. 데이터 경합이 없는 프로그램은 순차적 일관성(문장이 하나의 순서로 차례차례 실행된 것 같은 결과)을 보장받는다. 경합이 있으면 이 보장은 사라지지만, 그래도 인과성 규칙으로 허용 동작을 제한해 안전성을 지킨다.
- 개념 정리:
  - happens-before = 프로그램 순서와 synchronizes-with의 추이적 폐포. volatile 쓰기는 이후 그 변수의 읽기와 synchronizes-with 관계다.
  - 데이터 경합 = 서로 다른 스레드의 충돌하는 두 접근이 happens-before로 정렬되지 않은 것.
- 핵심 예제 (그림 3): `x = 1; ready = true;` / `if (ready) r1 = x;`에서 `ready`가 volatile이면 읽은 값은 1. volatile이 아니면 컴파일러가 두 쓰기를 재배치해 `ready`는 true인데 `x`는 0으로 보일 수 있다고 본문이 설명한다.
- 인용할 만한 문장:
  > "it guarantees sequential consistency to data-race-free programs." (초록, p.378)
- 독자 전달: `ready` 예제가 그대로 책의 첫 가시성 예제가 된다. "CPU 캐시에서 메인 메모리로 flush된다"는 식의 설명 대신 happens-before로 설명할 근거다.
- 주의: 이 논문은 지면 사정으로 `final` 필드를 다루지 않는다고 명시한다. `final` 보장은 JLS §17.5를 근거로 할 것. 규범 문서는 JLS 17장이다.

## 논문 5: Learning from Mistakes — A Comprehensive Study on Real World Concurrency Bug Characteristics
- 저자·연도: Shan Lu, Soyeon Park, Eunsoo Seo, Yuanyuan Zhou, 2008
- 발표처: ASPLOS XIII (ASPLOS '08), pp. 329–339
- DOI: 10.1145/1346281.1346323
- 피인용수: 972
- 요약: 실제 동시성 버그를 손으로 분석한 대표 연구. 비교착 버그는 거의 모두 원자성 위반이나 순서 위반이라는 단순한 패턴이다. 대부분 두 스레드와 소수의 메모리 접근만으로 재현된다. 락을 추가하는 것이 주된 해결책도 아니었다.
- 방법론: MySQL, Apache, Mozilla, OpenOffice의 버그 DB를 키워드로 거른 뒤 약 500건을 무작위로 골라 수작업 확인, 105건 확정. 비교착 74건, 교착 31건.
- 핵심 수치 (**분모가 서로 다르다**):

| 결과 | 비율 | 분모 |
|---|---|---|
| 원자성 위반 또는 순서 위반 | 97% | 비교착 74건 |
| 순서 위반 | 32% | 비교착 74건 |
| 여러 변수가 관여 | 34% | 비교착 74건 |
| 락 추가·변경이 아닌 방법으로 수정 | 73% | 비교착 74건 |
| 두 스레드 사이의 특정 부분 순서만 강제하면 반드시 발현 | 96% | 전체 105건 |
| 메모리 접근 4개 이하의 순서만 강제하면 반드시 발현 | 92% | 전체 105건 |
| 두 스레드가 최대 두 자원을 순환 대기 | 97% | 교착 31건 |
| 한 스레드가 자기가 쥔 자원을 다시 요청 | 22% | 교착 31건 |

- 인용할 만한 문장:
  > "About 73% of the examined non-deadlock concurrency bugs were not fixed by simply adding or changing locks, and many of the fixes were not correct at the first try" (초록, p.329)
- 독자 전달: 버그를 찾으려고 스레드 1,000개를 상상할 필요는 없다. 두 스레드와 두세 줄을 종이에 놓고 순서를 바꿔 보면 된다.
- 주의: C/C++ 애플리케이션의 버그이고 JVM 사례가 아니다. 저자들도 모든 동시성 프로그램으로 일반화하지 않는다고 밝힌다. 원자성 위반과 순서 위반은 겹칠 수 있으니 "원자성 65%"처럼 빼서 쓰지 말 것.

## 논문 6: Communicating Sequential Processes
- 저자·연도: C. A. R. Hoare, 1978
- 발표처: Communications of the ACM 21(8), pp. 666–677
- DOI: 10.1145/359576.359585
- 피인용수: 5,386
- 요약: 입력과 출력을 프로그래밍의 기본 연산으로 보고, 서로 통신하는 순차 프로세스의 병렬 합성을 프로그램 구조화 방법으로 제안한다. Dijkstra의 guarded command와 결합해 다양한 예제를 푼다. 프로세스는 공유 변수 대신 메시지로 협력한다.
- 핵심 수치: 없음 (언어 설계 논문).
- 인용할 만한 문장:
  > "This paper suggests that input and output are basic primitives of programming and that parallel composition of communicating sequential processes is a fundamental program structuring method." (초록, p.666)
- 독자 전달: Kotlin의 rendezvous `Channel`과 `select`를 설명할 때의 뿌리. 보내는 쪽과 받는 쪽이 만나야 전달된다.
- 주의: 1978년 논문의 통신은 프로세스를 직접 지목한다. 이름 붙은 채널이 중심인 오늘날의 모습과 같지 않다. Kotlin이 이 논문에서 직접 따왔다고 단정하려면 Kotlin 쪽 출처가 따로 필요하다. S1과 짝지어 "채널이 곧 안전은 아니다"로 균형을 잡을 것.

## 논문 7: Go To Statement Considered Harmful + 구조적 동시성의 기원
- 저자·연도: Edsger W. Dijkstra, 1968
- 발표처: Communications of the ACM 11(3), pp. 147–148 (편집자에게 보내는 편지)
- DOI: 10.1145/362929.362947
- 피인용수: 1,427
- 읽은 판본: UT Austin E.W. Dijkstra Archive의 EWD215 전사본
- 요약: 사람은 정적인 관계는 잘 다루지만 시간에 따라 변하는 과정은 잘 떠올리지 못한다. 그러니 프로그램 텍스트와 실행 과정의 간격을 줄여야 하고, 무분별한 goto는 이 대응을 깨뜨린다.
- 인용할 만한 문장:
  > "our intellectual powers are rather geared to master static relations and that our powers to visualize processes evolving in time are relatively poorly developed." (EWD215)
- **구조적 동시성으로 이어지는 고리 (비학술 1차 자료, 논문 아님)**
  - Martin Sústrik, "Structured Concurrency", 250bpm. https://www.250bpm.com/p/structured-concurrency — 현재 페이지의 메타데이터는 2024-06-29(이전한 날짜로 보임). 원 게시일 2016-02-07은 2차 자료로만 확인.
  - Nathaniel J. Smith, "Notes on structured concurrency, or: Go statement considered harmful", 2018-04-25. https://vorpus.org/blog/notes-on-structured-concurrency-or-go-statement-considered-harmful/ — Dijkstra의 논지를 태스크 생성에 옮기고 Sústrik의 글과 libdill을 선행 작업으로 언급한다.
    > "go statements are a form of goto statement."
    > "the nursery block doesn't exit until all the tasks inside it have exited"
- 독자 전달: `executor.submit()` 후 잊어버리기 = 어디로 갔는지 모르는 goto. 스코프 = 들어간 만큼 반드시 나오는 블록.
- 주의: "structured concurrency"라는 용어를 누가 처음 썼는지는 확인하지 못했다. "널리 알렸다" 정도로 쓸 것. Dijkstra의 글은 동시성을 논하지 않는다.

## 논문 8: Why Events Are a Bad Idea (for High-Concurrency Servers)
- 저자·연도: Rob von Behren, Jeremy Condit, Eric Brewer, 2003
- 발표처: HotOS IX (USENIX), Lihue, Hawaii, 2003-05-18~21, pp. 19–24
- DOI: 없음/미확인. URL: https://www.usenix.org/legacy/events/hotos03/tech/full_papers/vonbehren/vonbehren.pdf
- 피인용수: 미확인
- 요약: 스레드의 약점은 스레드라는 개념이 아니라 당시 구현의 문제라고 주장한다. 고동시성 서버에는 스레드가 더 자연스러운 추상화이며, 가벼운 사용자 수준 스레드와 컴파일러 지원이 있으면 이벤트 방식의 성능상 이유가 사라진다고 본다.
- 방법론: 비판 항목별 반론 + 사용자 수준 스레드 웹 서버 Knot과 이벤트 기반 서버 Haboob(SEDA) 비교. 2×2000 MHz Xeon, RAM 1 GB, Linux 2.4.20.
- 핵심 수치:
  - 스레드 패키지가 100,000 스레드까지 확장.
  - 최대 대역폭: Knot-C 약 700 Mbit/s, Haboob 500 Mbit/s. 두 서버의 전반적 확장 양상은 같다고 보고.
  - Haboob의 문맥 전환은 최대 부하에서 초당 30,000회, Knot의 6배 초과.
- 인용할 만한 문장:
  > "the weaknesses of threads are artifacts of specific threading implementations and not inherent to the threading paradigm." (초록, p.19)
- 독자 전달: 2003년의 주장을 2023년 JDK 21이 JVM에서 실현했다는 이야기 구조(해석).
- 후속: von Behren, Condit, Zhou, Necula, Brewer, "Capriccio: Scalable Threads for Internet Services", SOSP '03, pp. 268–281, DOI 10.1145/945445.945471 (초록, 피인용 216). 100,000 스레드 확장과 늘고 줄어드는 비연속 스택을 다룬다.
- 주의: 입장문 성격의 워크숍 논문이다. Haboob은 IBM JVM 1.4 위에서 돌았고 Knot은 저자들의 사용자 수준 스레드 패키지 위에서 돌았으므로 런타임 차이가 섞여 있다. Loom이 이 논문을 계승했다고 쓰려면 별도 출처가 필요하다.

## 논문 9: A Java Fork/Join Framework
- 저자·연도: Doug Lea, 2000
- 발표처: ACM 2000 Conference on Java Grande, pp. 36–43
- DOI: 10.1145/337449.337465
- 피인용수: 575
- 요약: Java용 fork/join 프레임워크의 설계와 성능. 워커마다 자기 deque를 갖고, 자기 작업은 최신 것부터(LIFO) 꺼내고 남의 작업은 오래된 것부터(FIFO) 훔친다. 반대편 끝에서 훔치므로 경합이 줄고, 오래된 작업일수록 더 큰 덩어리여서 한 번 훔쳐 오래 일한다.
- 방법론: 순수 Java 약 800줄 구현을 30-CPU Sun Enterprise 10000(Solaris 7, JVM 1.2)에서 1~30개 워커로 측정. 대부분 3회 중앙값.
- 핵심 수치: 30 스레드에서 **같은 프레임워크의 1 스레드 대비** 속도 향상 최고 28.2배(적분), 최저 15.35배(LU 분해). 확장을 막은 요인으로 GC, 메모리 지역성과 대역폭, 작업 동기화, 작업 지역성을 든다.
- 인용할 만한 문장:
  > "It reduces contention by having stealers operate on the opposite side of the deque as owners." (§2)
- 독자 전달: 각자 자기 접시 위에서부터 일하고, 할 일이 없으면 옆 사람 접시의 맨 아래 것을 가져간다.
- 이론 배경: Robert D. Blumofe, Charles E. Leiserson, "Scheduling Multithreaded Computations by Work Stealing", Journal of the ACM 46(5), pp. 720–748, 1999, DOI 10.1145/324133.324234 (초록, 피인용 1,658). fully strict 계산을 P개 프로세서에서 실행할 때 기대 시간 T₁/P + O(T∞), 공간 최대 S₁P. 직관: 전체 일을 P로 나눈 시간에 가장 긴 의존 사슬만큼을 더한 정도.
- 주의: 2000년의 `FJTask`이며 `java.util.concurrent.ForkJoinPool` 자체의 측정이 아니다. virtual thread 스케줄러는 `ForkJoinPool`을 FIFO 모드로 쓰므로(JEP 444로 확인 필요) 이 논문의 LIFO 설명을 그대로 옮기지 말 것.

## 논문 10: Fork/Join Parallelism in the Wild
- 저자·연도: Mattias De Wael, Stefan Marr, Tom Van Cutsem, 2014
- 발표처: PPPJ '14, pp. 39–50 (부제: Documenting Patterns and Anti-Patterns in Java Programs using the Fork/Join Framework)
- DOI: 10.1145/2647508.2647511
- 피인용수: 27
- 요약: 오픈소스 Java 프로젝트 120개(약 362개 작업)에서 fork/join이 실제로 어떻게 쓰이는지 조사했다. 모범 패턴 4개와 안티패턴 3개를 정리하고, 안티패턴의 성능 영향을 벤치마크했다.
- 핵심 수치 (분모 = 프로젝트 120개):
  - 명시적 순차 컷오프 있음 55개(46%), 없음 54개(45%), 나머지 11개(9%)는 `size == 1` 같은 순차 알고리즘의 기저 조건만 있음.
  - 무거운 분할 24개(20%), 무거운 병합 15개(13%), 부적절한 공유 18개(15%).
  - 벤치마크(크기 10⁸, 안티패턴 없는 동등 프로그램 대비): 배열을 복사하며 분할하면 28배 느림, `ArrayList`는 최악 20% 느림. 공유 `AtomicInteger`로 합산하면 95배 느림.
- 인용할 만한 문장:
  > "a program with anti-pattern can be up to two orders of magnitude slower than the equivalent program without the anti-patterns." (§5)
- 독자 전달: "원자 변수를 썼으니 안전하고 빠르다"를 깨는 예. 안전하지만 95배 느릴 수 있다. 각자 계산해 반환하고 마지막에 합칠 것.
- 주의: 95배는 해당 마이크로벤치마크의 값이다. 결론부의 컷오프 비율 표기(55%)는 표 2(46%)와 다르다. 표 2를 쓸 것.

## 논문 11: Kotlin Coroutines: Design and Implementation
- 저자·연도: Roman Elizarov, Mikhail Belyaev, Marat Akhin, Ilmir Usmanov, 2021
- 발표처: Onward! 2021 (SPLASH), pp. 68–84
- DOI: 10.1145/3486607.3486751
- 피인용수: 51
- **등급: 초록만 확인** (전문 접근 못 함)
- 요약: Kotlin 비동기 프로그래밍의 설계와 구현을 설명한다. 언어에는 작은 내장 API만 두고 나머지는 라이브러리에 맡겨, 여러 비동기 방식을 한 언어 안에서 지원한다. 기존 접근을 개관하고, 비동기 프로그래밍의 문제와 Kotlin의 해결·우회 방법, 향후 방향을 다룬다.
- 핵심 수치: 초록에 없음. 성능 수치의 근거로 쓰지 말 것.
- 인용할 만한 문장:
  > "Kotlin provides a compact built-in API for coroutine support, thus giving a lot of implementation freedom to the developer" (초록)
- 독자 전달: `suspend`는 언어, `launch`·`async`·`Flow`는 라이브러리(kotlinx.coroutines)라는 구분의 배경.
- 주의: CPS 변환·상태 기계 설명은 Kotlin 공식 문서나 KEEP를 근거로 할 것.

## 논문 12: Understanding Concurrency Bugs in Real-World Programs with Kotlin Coroutines
- 저자·연도: Bob Brockbernd, Nikita Koval, Arie van Deursen, Burcu Kulahcioglu Ozkan, 2024
- 발표처: ECOOP 2024, LIPIcs vol. 313, pp. 8:1–8:20 (CC BY 4.0)
- DOI: 10.4230/LIPIcs.ECOOP.2024.8
- 피인용수: 2 (OpenAlex)
- 요약: Kotlin 코루틴 관련 실제 버그의 첫 연구(저자 주장). 개발자는 어떤 코드가 비동기 문맥에서 도는지 구분하기 어려워하고, 동기 코드와 비동기 코드를 잇는 지점과 취소 메커니즘에서 자주 실수한다. 저자들은 발견한 패턴 하나를 탐지하는 검사를 IntelliJ IDEA에 기여했다.
- 방법론: 저장소 7개(IntelliJ Community, WordPress·WooCommerce Android, Firefox Android, Tachiyomi, Ktor, Shadowsocks)의 커밋을 키워드로 거른 1,353건을 수작업 검토해 55건 확정.
- 핵심 수치 (분모 = 55건, 비율은 표 2에서 계산):

| 패턴 | 건수 | 비율 |
|---|---|---|
| `CancellationException`을 삼킴 | 14 | 25% |
| 코루틴 안에서 `runBlocking` 중첩 | 11 | 20% |
| 비동기 객체 상태 조회 경쟁 | 5 | 9% |
| 스코프 넘기기 | 4 | 7% |
| 취소로 동기화 | 4 | 7% |
| 미분류 | 17 | 31% |

- 책에 쓸 예제:
  - 스레드 풀을 고갈시키는 교착(Listing 4): `Dispatchers.Default`에 코루틴 1,000개를 띄우고 각각 일반 함수 안에서 `runBlocking { launch(Dispatchers.Default) { … } }`. 모든 스레드가 막혀 안쪽 코루틴이 돌 자리가 없다. 해결은 함수를 `suspend`로 만들고 `coroutineScope`를 쓰는 것.
  - 취소 삼키기(Listing 13·14): `catch (e: Exception)`이 취소까지 잡는다. `CancellationException`을 먼저 잡아 다시 던진다.
- 인용할 만한 문장:
  > "A common misconception is that the runBlocking builder can safely be used in non-suspending functions." (p.8:8)
- 독자 전달: "`suspend`가 아닌 함수니까 `runBlocking`을 써도 된다"는 함정. 누가 그 함수를 부르는지가 문제다.
- 주의: 데이터 경합 등 고전적 버그는 연구에서 **제외**했으므로 "코루틴 버그의 25%"가 아니라 "연구한 코루틴 특유 버그 55건 중 14건"으로 쓸 것. 55건 중 23건이 IntelliJ 한 곳이고, 다수가 Android 앱이다. 저자들은 취소 삼키기가 엄밀히는 동시성 버그가 아니라고 밝힌다. 공저자 Koval은 JetBrains 소속이다.

## 논문 13: Lincheck — A Practical Framework for Testing Concurrent Data Structures on JVM
- 저자·연도: Nikita Koval, Alexander Fedorov, Maria Sokolova, Dmitry Tsitelov, Dan Alistarh, 2023
- 발표처: CAV 2023, LNCS 13964, pp. 156–169 (오픈 액세스)
- DOI: 10.1007/978-3-031-37706-8_8
- 피인용수: 25
- 요약: 연산 목록만 선언하면 Lincheck이 동시 실행 시나리오를 만들고, 스트레스 테스트나 제한된 모델 검사로 돌려 결과를 검증한다. 기본 기준은 선형화 가능성(각 연산이 호출과 반환 사이 한순간에 일어난 것처럼 설명되는가)이다. 모델 검사 모드는 실패한 인터리빙을 추적 형태로 보여 준다.
- 핵심 수치·결과:
  - 새로 찾은 버그를 표 1에 9개 자료구조로 정리. Java 표준 라이브러리의 `ConcurrentLinkedDeque`(비선형화)와 `AbstractQueuedSynchronizer`(활성 오류), Kotlin 코루틴 `Mutex`(활성 오류) 포함. 단 `LogicalOrderingAVL`의 교착은 다른 사람이 먼저 발견.
  - 빠른 설정(시나리오 30개, 2 스레드 × 3 연산, 각 1,000회): 모델 검사로 `ConcurrentLinkedDeque` 1.2초, `ConcurrentHashMap` 2.7초.
  - 긴 설정(시나리오 100개, 3 스레드 × 4 연산, 각 10,000회): `ConcurrentHashMap` 1분 44초. i7-8550U 노트북, RAM 32 GB.
- 인용할 만한 문장:
  > "instead of describing how to perform the test, users specify what to test by declaring all the operations to examine; the framework automatically handles the rest." (초록, p.156)
- 독자 전달: 표준 라이브러리에서도 버그가 나왔다. `Thread.sleep()`을 끼워 넣고 운에 맡기는 테스트의 대안.
- 주의: 이 버전의 모델 검사는 순차적 일관성을 가정해 **빠진 `volatile` 같은 버그를 놓칠 수 있다**. 저자들은 스트레스 테스트 병행을 권한다. 자료구조용 도구이지 서비스 전체 테스트용이 아니다. 해당 버그들이 현재 JDK에서 고쳐졌는지는 미확인. API·의존성 좌표는 2023년 이후 바뀌었을 수 있으니 공식 문서 확인.

## 논문 14: Comparative Analysis of Reactive Programming and Java Virtual Threads
- 저자·연도: Jakub Brzeziński, Daniel Charlak, Grzegorz Kozieł, 2026 (순서는 PDF 표지 기준. Crossref와 저널 페이지는 Charlak을 먼저 적음)
- 발표처: Journal of Computer Sciences Institute 39, pp. 154–160, 2026-06-30 (CC BY 4.0, Lublin University of Technology)
- DOI: 10.35784/jcsi.9409
- 피인용수: 2 (OpenAlex)
- 요약: 같은 CRUD 서비스를 virtual threads(Spring Data JPA + JDBC)와 WebFlux(+ R2DBC)로 만들어 비교했다. 모든 구성에서 virtual threads의 응답 시간과 처리율이 좋았고, 힙은 훨씬 많이 썼다. 저자들의 결론은 보편적 승자가 없다는 것이다.
- 방법론: Java 21, Spring Boot 3.5.3, PostgreSQL 15를 **같은 VM**에 배치. GCP e2-highcpu 4/16/32 vCPU. `GET /api/users`가 매번 1,000행 전체를 반환. Apache Benchmark로 동시 100/500/1,000, 30초씩 10회 평균. JVM·프레임워크 기본값, 튜닝 없음.
- 핵심 수치 (동시 요청 1,000, 평균):

| 구성 | 방식 | 응답 시간(ms) | 처리율(req/s) | 힙(MiB) |
|---|---|---|---|---|
| 4 vCPU / 4 GB | VT | 18,220 | 54.92 | 903 |
| 4 vCPU / 4 GB | WebFlux | 40,139 | 23.69 | 426 |
| 32 vCPU / 32 GB | VT | 1,540 | 649.56 | 5,887 |
| 32 vCPU / 32 GB | WebFlux | 9,067 | 110.30 | 1,596 |

- 인용할 만한 문장:
  > "The findings indicate that no single concurrency paradigm is universally optimal." (§7, p.159)
- 독자 전달: 이 표로 Little의 법칙을 검산할 수 있다. 1,000 ÷ 1.540초 ≈ 649 req/s, 1,000 ÷ 9.067초 ≈ 110 req/s(리서처 계산). 동시성을 고정한 부하에서는 응답 시간과 처리율이 독립된 두 증거가 아니라 같은 사실의 두 얼굴이라는 점도 보여 준다.
- 주의: "virtual threads가 WebFlux보다 6배 빠르다"로 쓰지 말 것. 단일 조회 엔드포인트, DB 동거, JDBC와 R2DBC의 드라이버 차이가 섞여 있어 동시성 모델만의 효과로 분리되지 않는다. **플랫폼 스레드 기준선이 없다.** 힙 크기를 조정하지 않아 GC가 느긋하게 둔 쓰레기도 힙 사용량에 섞였을 수 있다(해석). CPU 사용률은 32 vCPU에서 VT가 더 높다(58.61% 대 37.97%).

---

## 보조 자료

- **S1. Understanding Real-World Concurrency Bugs in Go** — Tengfei Tu, Xiaoyu Liu, Linhai Song, Yiying Zhang, ASPLOS '19, pp. 865–878, DOI 10.1145/3297858.3304069 (전문 일부, 피인용 135). Docker·Kubernetes·gRPC 등 6개 Go 프로젝트의 버그 171건. **blocking 버그 85건 중 약 58%가 메시지 전달**, 42%가 공유 메모리 보호 오류. 전체로는 공유 메모리 105건, 메시지 전달 66건. 채널을 쓰면 안전하다는 통념의 반증이지만 Go 사례임을 밝힐 것.
- **S2. Comparison of Java Virtual and Non-Virtual Threads in Parallel Programming** — Zlatko Sirotić, Siniša Sovilj, Matija Oršulić, Krešimir Pripužić(Crossref 표기는 "Krešmir"), MIPRO 2025, pp. 1956–1961, DOI 10.1109/MIPRO65660.2025.11131818 (초록, 피인용 0). CPU 작업(소수 세기)에서 Java 21 virtual threads가 비가상 스레드보다 **약간 느렸다**(초록에 수치 없음). "CPU 작업에는 이득이 없다"의 학술 근거.
- **S3. Assessing the Efficiency of Java Virtual Threads in Database-Driven Server Applications** — Luka Lasić, Dora Beronić, Branko Mihaljević, Aleksander Radovan, MIPRO 2024, pp. 2045–2050, DOI 10.1109/MIPRO60963.2024.10569754 (초록, 피인용 7). 기존 스레드와 비교. 논문 14가 재인용한 값: PostgreSQL CRUD 지연 14.83%(GET)~20.76%(DELETE) 감소, Oracle 4.49~12.55%. **재인용이므로 원문 확인 전에는 "논문 14에 따르면"으로만 쓸 것.**
- **S4. Comparison of Structured Concurrency Constructs in Java and Kotlin – Virtual Threads and Coroutines** — D. Beronić, L. Modrić, B. Mihaljević, A. Radovan, MIPRO 2022, pp. 1466–1471, DOI 10.23919/MIPRO55190.2022.9803765 (초록, 피인용 18). 스레드·코루틴·virtual threads 벤치마크 비교. 초록에 수치 없음. JDK 21 정식 출시 전 실험 버전 기준이라 결과가 낡았을 수 있다.
- **S5. On Analyzing Virtual Threads – a Structured Concurrency Model for Scalable Applications on the JVM** — D. Beronić, P. Pufek, B. Mihaljević, A. Radovan, MIPRO 2021, pp. 1684–1689, DOI 10.23919/MIPRO52101.2021.9596855 (초록, 피인용 24). 블로킹 작업에서 virtual thread 스케줄러와 OS 스레드 비교. S4와 같은 한계. 두 제목은 virtual threads를 "structured concurrency"라 부르지만 JDK에서는 별개 기능이다. 용어를 따라 쓰지 말 것.
- **S6. Towards Runtime-Aware Observability for Java Virtual Threads** — Wenjie Ding, arXiv:2611.14999v1, 2026-11-11 (전문 일부, **심사 전 프리프린트**). OS 스레드 ID로 요청을 추적하는 도구는 virtual threads에서 조용히 틀린다. 여러 virtual thread가 한 carrier의 ID를 나눠 쓰기 때문이다. 본문이 재인용한 "하위 span 63%가 부모 요청을 잃음, 로그 19%가 다른 요청의 trace ID를 가짐"은 특정 OpenTelemetry eBPF 도구의 GitHub 이슈(#2242·#2284)가 출처이니 일반화하지 말 것.

## 수집 한계

- 전문 미확인: 논문 11, Blumofe·Leiserson, Little 1961, Capriccio, S2~S5. 초록과 서지까지만 근거로 쓸 수 있다.
- virtual threads 실증 연구는 규모가 작은 지역 학회·저널 논문이 대부분이다. JDK 24 이후 `synchronized` pinning 변화를 다룬 심사 논문과 `StructuredTaskScope`의 실증 연구는 찾지 못했다. 이 주제는 JEP와 공식 문서를 근거로 할 것.
- Kotlin 코루틴과 virtual threads를 최신 버전에서 비교한 심사 논문도 찾지 못했다.
- Semantic Scholar는 요청 제한으로 쓰지 못해 피인용수는 OpenAlex 단일 출처다. 다른 서비스의 수치와 다를 수 있다.
