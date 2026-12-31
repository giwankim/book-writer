# Functional Programming for Backend Engineers 레퍼런스

- 장르 tech-book / 책 언어 `en` / 독자: OOP 배경의 중견·시니어 Java·Kotlin 백엔드 개발자 / 약 200쪽
- 조사·검색 시점: 2026-12-31. 버전 정보는 모두 "2026-12-31 기준"
- **출처 표기:** `[W12]` = 웹, `research/web.md`의 자료 12 / `[P43]` = 논문, `research/papers.md`의 43번 / `[C]` = 커뮤니티, `research/community.md` (링크를 바로 옆에 적는다). "예제용 기준표" 안의 "자료 N"은 `[WN]`과 같다
- **인용:** 영어 큰따옴표 문장은 원문 그대로다. `[…]`·`[...]`는 생략. **의역**이라고 적은 것에 따옴표를 붙이지 말 것
- **읽은 수준:** 논문에 "초록만"·"서지만"이라고 적힌 것은 여기 쓰인 것 이상의 세부를 붙이지 말 것
- **커뮤니티 주장은 전부 의견이며 확인 필요.** 성능·규모 수치는 발언자의 주장일 뿐이다. Reddit 인용은 reddit.com이 막혀 PullPush 아카이브 사본으로 확인했다(삭제·수정 여부 모름, 점수는 아카이브 시점). 출간 전 링크를 브라우저로 열어 볼 것

## 0. 먼저 읽을 것: 근거가 받쳐 주는 말과 아닌 말

| 책이 하고 싶을 주장 | 판정 | 출처 |
|---|---|---|
| "Functional languages have fewer bugs" | **논쟁 중이고 있어도 아주 작다.** 원저자·재현자·베이지안 재분석이 모두 신중론 | P22, P23, P24, P25 |
| "Static types catch bugs" | 중간 정도, 범위가 좁다. 타입 오류와 낯선 API에는 도움, 논리 오류에는 차이 없음 | P27-P30 |
| "Lambdas/streams are more readable" | **엇갈린다.** filter-map-reduce에는 좋고 복잡한 작업에는 아니다. C++ 람다는 학생에게 불리했다 | P31-P34 |
| "Immutability reduces defects" | **직접적인 인과 근거를 찾지 못했다** | P39-P42 |
| "Mishandled errors cause severe outages" | 조사한 시스템에서는 강하다(catastrophic failure 48건). 오류 처리에 대한 근거이지 `Either`나 `ZIO`가 막았을 것이라는 근거가 **아니다** | P43 |
| "Property-based testing finds bugs others miss" | 인터뷰·변이 연구 하나·산업 경험이 지지. 무작위 대조 실험은 찾지 못함 | P47-P51 |
| "Effect systems make teams more productive" | **ZIO, Effect-TS, Cats Effect, effect handler에 대한 실증 연구를 찾지 못했다.** 이점은 설계 논거로 제시할 것 | papers.md 6절 |
| "FP is slow" / "FP is as fast" | 워크로드에 따라 다르다 | P8, P17, P36-P38 |

**저술 문구 규칙**
1. GitHub 마이닝 결과는 상관이다. "X reduces bugs by N%"라고 쓰지 말 것.
2. Ray et al.(P22)을 인용하면 **같은 단락에서** Berger et al.(P23)을 함께 인용할 것.
3. Yuan et al.(P43)의 92%는 **catastrophic failure 48건** 기준이지 전체 198건 기준이 아니다. 두 분모를 함께 밝힐 것.
4. effect system의 장점·성능·사용자 수는 대개 이해관계자의 말이다. 말한 사람의 소속을 함께 적을 것(4.6 표).
5. 도입 전후를 비교한 백엔드 수치(결함률·생산성)는 **찾지 못했다**. effect system을 도입했다가 걷어낸 백엔드 팀의 상세한 1차 회고도 **찾지 못했다**. 후자를 "그런 사례가 없다"로 쓰지 말 것.
6. 이 책의 정직한 논지: FP의 근거는 추론·합성·드러나는 실패, 그리고 일부 근거가 있는 실천(처리기를 **테스트한** 타입 있는 오류, 자원 스코프, 속성 기반 테스트, 단순 파이프라인의 스트림)이다. 버그율이 낮다는 증명이 아니다.

---

## 1. 개념과 정의

### 1.1 FP는 금욕이 아니라 접착제다
- (논문) Hughes, 1989 [P2]. 가치는 금지가 아니라 고차 함수와 지연 평가라는 "glue"에 있다. OOP 독자에게 가장 좋은 첫 틀.
  > "It is a logical impossibility to make a language more powerful by omitting features, no matter how bad they may be."
  > "The functional programmer sounds rather like a medieval monk, denying himself the pleasures of life in the hope that it will make him virtuous."
  > "Our ability to decompose a problem into parts depends directly on our ability to glue solutions together."
  - 인용문은 저자가 배포한 판본에서 옮겼다(저널 조판본 아님).
  - **오인용 주의:** "order of magnitude more productive"는 함수형 프로그래머들이 *그렇게 주장한다*고 Hughes가 전한 말이고, 그는 흔한 설명을 "plainly ridiculous"라고 했다. 연구 결과가 아니다.
- (논문) Backus, 1978 (1977 Turing Award lecture) [P1]. 대입 중심 언어는 한 단어씩 생각하게 만든다. 측정이 아니라 논증이다.
  > "The assignment statement is the von Neumann bottleneck of programming languages and keeps us thinking in word-at-a-time terms in much the same way the computer's bottleneck does."
  - 누산기 `for` 루프와 `stream.filter().map().sum()`의 대비로 보여 주기 좋다.
- (웹) 불변 데이터와 무상태 서비스를 쓰는 백엔드 코드는 이미 함수형이라는 논점. Canet, 2026-05-04 [W28]:
  > "That's not object-oriented programming! There are no interior-mutable objects passing around messages. This is functional programming."
- (웹) OOP를 버리라는 말이 아니다. Brian Goetz(Java Language Architect), 2022-06-20 [W14]:
  > "OOP is at its best when it is defining and defending boundaries"
  > "The techniques of OOP and data-oriented programming are not at odds; they are different tools for different granularities and situations."

### 1.2 순수성과 참조 투명성
- (논문) Strachey, 1967년 강의 노트, 2000년 출판 [P3]. 참조 투명성(Quine에게서 가져옴)을 프로그래밍 언어에 적용.
  > "if we wish to find the value of an expression which contains a sub-expression, the only thing we need to know about the sub-expression is its value."
  - 상관없는 것: "the order in which they are evaluated or the colour of the ink in which they are written"
  - 실용 판별법: "이 호출을 그 결과값으로 바꿔도 되는가?" 같은 논문이 ad hoc 다형성(오버로딩)과 parametric 다형성(제네릭)을 구분한다.
- (논문) 효과 없는 프로그램은 쓸모가 없다. Peyton Jones, "Tackling the Awkward Squad", 2001(2000년 여름학교) [P6]:
  > "a program that had no observable effect whatsoever (no input, no output) would not be very useful."

### 1.3 상태와 불변성
- (논문) Moseley & Marks, "Out of the Tar Pit", 2006-02-06 [P10]. 복잡성의 최대 요인은 가변 상태, 다음이 제어 흐름과 코드 양이라는 **입장문**. 자료 없음, 자체 출판. 저자의 "we believe"를 지우지 말 것.
  > "We believe that the major contributor to this complexity in many systems is the handling of state"
  > "a test (of any kind) on a system or component that is in one particular state tells you nothing at all about the behaviour of that system or component when it happens to be in another state."
  - FP의 약점도 적는다: "the main weakness of functional programming is the flip side of its main strength — namely that problems arise when (as is often the case) the system to be built must maintain state of some kind."
  - 모나드에 대해: "it can very easily be abused to create a stateful, side-effecting sub-language"
- (논문) 백엔드 독자는 로그와 원장에서 이미 불변성에 기대고 있다. Pat Helland(Salesforce), CIDR 2015 [P11]:
  > "We need immutability to coordinate at a distance and we can afford immutability, as storage gets cheaper."
  > "Accountants don't use erasers or they go to jail."
- **영속 자료 구조:** "수정된" 맵은 전체가 아니라 짧은 경로만 복사한다(구조 공유). 배열 대비 메모리와 순회 속도를 치른다 [P8].
  - Driscoll et al. 1989, Okasaki 1998은 서지만 확인.
  - Bagwell, "Ideal Hash Trees": HAMT를 소개. **연도와 보고서 번호 미확인(unverified)** — PDF에 날짜가 없다(보통 2001로 인용됨). **이 보고서는 영속성을 다루지 않는다.** Bagwell에게는 트라이를 귀속하고 불변 컬렉션을 귀속하지 말 것.
  - 읽기 전용(`List`)·불변(`ImmutableList`)·영속(`PersistentList`)은 서로 다르다. 여러 번 고칠 때는 builder [W24].
- (논문, 초록만) `final`은 참조를 지킬 뿐 객체를 지키지 않는다. Glacier, ICSE 2017, 참가자 20명 [P41]: `final`을 쓴 쪽은 교육 뒤에도 "were unable to express immutability correctly"였고 변경 과제에서 전원이 불변이어야 할 상태를 잘못 바꿨다. Glacier를 쓴 쪽은 거의 모두 성공했다. Kotlin의 읽기 전용 `List`에도 해당한다는 것은 조사자 추론.
- (웹) record도 얕은 불변이다. Goetz [W14]:
  > "Records give us some help here, as they are shallowly immutable, but it still requires some discipline to avoid letting mutability inject itself into our data models."

### 1.4 합 타입, 곱 타입
- Java: sealed interface + record + pattern matching switch(정식, JDK 21). Kotlin: sealed interface + `when`(guard 조건 정식 2.2.0). 상태는 기준표 B.
- HOPE(Burstall, MacQueen & Sannella, 1980)가 대수적 자료형과 패턴 매칭을 대중화했다고 흔히 말하지만 본문으로 확인하지 못했다(확인 필요) [P11].

### 1.5 Functor·Applicative·Monad — 독자에게 필요한 만큼만
- **계보:** Moggi 1989/1991(서지만, P4) → Wadler 1990-1995(P5) → Peyton Jones & Wadler 1993(서지만) → Awkward Squad 2001(P6). `A` 값과 "`A`를 내놓는 *계산*"은 다르다는 한 문단이면 충분하다.
- (논문) Wadler, 1995 [P5]: 상태·예외·출력·비결정성에 하나의 구조. 작은 평가기가 달리는 예제다. 가격 계산에 오류 → 감사 로그 → 설정을 더해 가는 백엔드 과제로 다시 들려줄 만하다.
  > "Pure functional languages have this advantage: all flow of data is made explicit. And this disadvantage: sometimes it is painfully explicit."
  > "No knowledge of category theory is required to read these notes."
- (논문) McBride & Paterson, 2008 [P7]: 서로 독립인 계산에는 모나드보다 약한 것으로 충분하다. 모든 모나드는 applicative지만 역은 아니다. 모나드는 한 결과가 다음 선택에 영향을 준다("influence the choice of another").
  > "if you want a Monad, that's good; if you only want an Applicative functor, that's even better!"
  - 책의 대응: 검증 오류 **누적**(applicative, `zipOrAccumulate`)과 **fail-fast**(monadic, `bind`). 독립 호출을 병렬화할 수 있는 이유이기도 하다.
- (논문, 초록만) Gibbons & Oliveira, 2009: `traverse`가 GoF Iterator 패턴을 담아낸다는 논증 [P7]. OOP에서 넘어오는 다리.
- (웹) Unison 문서 [W42]: "The actual superpower of monads is the embedding of control flow."
- (웹) Arrow는 모나드·타입 클래스 이식을 1.0 무렵 그만뒀다 [W28]:
  > "The Arrow team used to have the goal of bringing over concepts from Haskell and Scala to Kotlin, like monads, type classes, applicatives, etc."

### 1.6 "effect"라는 말이 가리키는 것들
두 축을 분리할 것: **제어 흐름 장치**와 **타입 수준 추적** [P17].

| 접근 | effect를 어디서 다루나 | 타입으로 추적? | 출처 |
|---|---|---|---|
| ZIO `ZIO[R, E, A]`, Effect `Effect<A, E, R>` | 라이브러리의 값. 런타임이 해석 | 예(요구 환경, 오류, 성공) | W29, W31 |
| Kyo `A < S` | 라이브러리. 임의 개수의 effect를 handler로 하나씩 제거 | 예 | W39 |
| Koka | 언어 | **예**, 추론됨 | P14, W41 |
| OCaml 5 | 언어의 effect handler | **아니오.** 처리되지 않으면 실행 중 `Effect.Unhandled` | P17, W41 |
| Scala 3 capture checking | capability 추적 | 예, 단 **experimental** | P16, W40 |

- ZIO [W29]:
  > "A ZIO[R, E, A] value is an immutable value that lazily describes a workflow or job."
  > "ZIO values do not actually do anything; they are just values that model or describe effectful interactions."
- 조상 [P6]: 동작을 1급 값으로 만든다.
  > "I believe that the monadic approach to programming, in which actions are first class values, is itself interesting, beautiful, and modular. In short, Haskell is the world's finest imperative programming language."
- 서버 쪽의 같은 생각. Eriksen(Twitter), "Your Server as a Function", 2013 [P11]. future·service·filter 세 추상. 라이브러리 저자의 경험 보고이고 통제된 비교는 없다. servlet filter, Spring interceptor와 잘 대응한다.
  > "Operations describe what is computed; execution is handled separately."
- **effect system의 뿌리:** Lucassen & Gifford, 1988(초록만) [P13]. 타입은 값을, effect는 부수 효과를 기술한다. 동기는 도메인 코드의 깔끔함이 아니라 **안전한 병렬 스케줄링**이었다.
- **effect handler:** 예외를 던진 자리로 답을 들고 돌아갈 수 있는 `catch` 블록. 계보는 Plotkin & Power 2003, Plotkin & Pretnar 2009/2013, Bauer & Pretnar 2015(Eff) [P13].
  > "each computation either returns a value or performs an operation with an outcome that determines a continuation of the computation."
- Koka [P14]: `sqr : int -> total int`는 print를 더하면 `int -> io int`가 된다.
  > "if an expression can be typed without an exn effect, then it will never throw an unhandled exception."
- **monad transformer에서 한 몸 타입으로:** Liang, Hudak & Jones 1995는 "semantics can be changed by reordering monad transformers"를 보인다. Kiselyov et al. 2013은 스택을 모나드 하나로 바꾼다(모두 초록만) [P15]. ZIO·Effect가 융합된 타입 하나를 내놓는 이유가 이 역사라는 연결은 **조사자 추론**.

### 1.7 구조적 동시성, 함수 색깔
- (웹) JEP 543 [W1]:
  > "Simplify concurrent programming by introducing an API for structured concurrency, which treats groups of related tasks running in different threads as single units of work."
- (논문, 프리프린트) Gray, Krishnamurthi & Crichton, arXiv 2608.20677, 2026-08-21 [P19]: 용어는 "emerged from practitioners in early 2016"(Martin Sústrik의 글을 인용), Nathaniel J. Smith의 2018 에세이도 인용. `async`/`await`를 공유하는 언어들도 아홉 가지 설계 차원에서 갈린다. 런타임이 바뀌면 취소 의미론도 같다고 가정하지 말 것.
- "What Color Is Your Function?"은 Bob Nystrom의 블로그 에세이다. **이번 조사에서 URL·연도를 확보하지 못했다(확인 필요).** 함수 색깔을 측정 문제로 다룬 논문은 찾지 못했다.
- (웹) JEP 444, 가상 스레드 [W2]:
  > "Virtual threads are not faster threads — they do not run code any faster than platform threads. They exist to provide scale (higher throughput), not speed (lower latency)."

---

## 2. 핵심 관점들

### 2.1 도메인 모델링
- **불가능한 상태를 표현할 수 없게.** 1차 출처는 Yaron Minsky(Jane Street), "Effective ML Revisited", 2011-03-09의 소제목 [W11]:
  > "Make illegal states unrepresentable"
  - **주의:** Minsky의 CACM 2011 글 "OCaml for the Masses"에 이 문구가 있는지는 **미확인(unverified, HTTP 403)** [P11]. 인용은 Jane Street 블로그로 할 것.
  - Wlaschin이 퍼뜨린 예: "이메일이나 우편 주소 중 하나는 있어야 한다"를 세 경우의 합 타입으로(글 2013, 책 *Domain Modeling Made Functional* 2018) [W10].
    > "if the logic is represented by a type, any changes to the business rules will immediately create breaking changes, which is a generally a good thing" (원문의 "a generally a" 그대로)
- **검증하지 말고 파싱하라.** Alexis King, 2019-11-05 [W12]:
  > "the difference between validation and parsing lies almost entirely in how information is preserved"
  > "a parser is just a function that consumes less-structured input and produces more-structured output"
  - **저자 본인의 교정**(2020-11-01) [W13]: 감싸기만 한 타입(Kotlin value class, Java record 래퍼)은 구성적 모델링보다 약하다. "On its own, a newtype is just a name."
- **데이터 지향 프로그래밍**, Goetz [W14]: "Model the data, the whole data, and nothing but the data." / "Validate at the boundary." 2022년 글이라 패턴 매칭 일부가 당시 preview였다.
- **타입부터 쓰기.** Lubin & Chasins, 2021(초록만) [P12]: 정적 타입 FP 실무자 30세션 관찰. 타입 편집과 식 편집을 오가고, 컴파일되지 않을 줄 아는 코드에 컴파일러를 길잡이로 돌린다. OOP 개발자와 비교하거나 성과가 낫다는 연구는 아니다.
- **규칙은 한 객체 안에 살지 않을 수 있다** (커뮤니티, valenterry, 2025-02-25, 월 1만 개 주문 한도 예) — https://news.ycombinator.com/item?id=43169327
  > "The reason is simple: the business constraints don't always live inside the order."

### 2.2 함수형 코어, 명령형 셸
- Bernhardt, 2012-07-12 (screencast) / SCNA 2012 (Boundaries) [W15]:
  > "testing the functional pieces is very easy, and it often naturally allows isolated testing with no test doubles"
  > "It also leads to an imperative shell with few conditionals, making reasoning about the program's state over time much easier."
- Seemann, 2017-02-02 / 2020-03-02(추기 2025-01-18) [W16]. 모으고, 계산하고, 저장한다. 댓글에 업무 로직이 셸에도 남는다는 반론이 있다.
  > "Pure functions can't call impure functions (because that would make them impure as well), so pure functions can't have dependencies. Functional programming must reject the notion of dependencies."
  > "the best we can ever hope to achieve is an impure entry point that calls pure code and impurely reports the result from the pure function"

### 2.3 상태 기계와 Decider
- Jérémie Chassaing, 2021-12-17 [W17]. Command·Event·State 세 타입 + 초기 상태, `decide`, `evolve`, `isTerminal` = 일곱 요소.
  > "We will call a Decider the combination of the seven elements we’ve identified so far"
  ```fsharp
  type Decider<'c,'e,'s> =
      { decide: 'c -> 's -> 'e list
        evolve: 's -> 'e -> 's
        initialState: 's
        isTerminal: 's -> bool }
  ```

### 2.4 오류를 값으로 — 어디까지
- **관점 A, 최소한만 값으로.** Wlaschin은 ROP(원 글 2013) 페이지 머리에 스스로 경고를 달았고 [W8], 2019-12-20에 `Result`를 쓰지 말 이유 여덟 가지를 썼다 [W9]. domain errors / panics / infrastructure errors로 나눈다. 오류 처리 장의 뼈대감.
  > "WARNING: This is a useful approach to error handling, but please don’t take it to extremes!"
  > "It is tempting to try to model all possibilities with a Result, but I strongly advise against this. Instead, only model the bare minimum that you need for your domain, and let all the other errors become exceptions."
  > "No matter how many exceptions you convert into Results, some will always leak out."
  - Elizarov(당시 Kotlin 팀), 2020-06-10 [W18]:
    > "use exceptions for logic errors, type-safe results for everything else. Don’t use exceptions as a work-around to sneak a result value out of a function."
    > "The default in Kotlin is to use exceptions for input/output."
  - Arrow는 이쪽에 가깝다: 도메인의 "logical failure"와 기술 예외를 나눈다 [W4].
    > "Unless you explicitly wrap your code to catch exceptions as part of `Either` or `Raise`, exceptions bubble up in the usual way."
- **관점 B, 입출력 오류까지 타입에.** ZIO와 Effect는 오류 채널에 싣는다. Effect [W31]:
  > "we can use the type system to track errors and context, not only success values"
- **Kotlin의 지형:**
  - `kotlin.Result`는 도메인 오류용이 아니다 [W5]: "The `Result` class is not designed to represent domain-specific error conditions."
  - Rich errors(`T | E`)는 **출시되지 않았다.** KEEP-0441 "Design review"(마지막 갱신 2026-09-04) [W6]. 쓸 수 있는 기능처럼 쓰지 말 것. effect system에 대한 Kotlin 팀의 시각:
    > "This forces programs to be written in a very specific style, requiring a paradigm shift across the ecosystem, and even then, there may still be no one-size-fits-all solution."
  - 2.5.0부터 반환값 검사기가 기본 `check` 모드로 켜졌다 [W3]. 단 표시된 함수만 본다:
    > "In the default check mode, the checker reports ignored results only from marked functions, including most functions in the Kotlin standard library."
- **Java:** "Vavr는 죽었다"는 2026년 기준 틀렸다 [W7]. 1.0.0(2026-02-09)은 0.11.0의 드롭인 교체(실험적 `Task` 제거만 예외). 다음은 프로젝트 자신의 릴리스 노트다: "**Vavr is production-ready, stable, and not dead**"
- **checked exception과 `Function`은 합성되지 않는다.** Mazinanian et al., 2017 [P35]: 손으로 확인한 커스텀 함수형 인터페이스 656개 중 14.48%가 checked exception을 던져야 하는 메서드를 가졌고, **그중** 62.91%는 `throws` 절만 빼면 내장 인터페이스와 같았다.

### 2.5 effect system: ZIO와 Effect가 풀려는 것
- Effect 팀의 요약 [W30, 당사자]:
  > "People came for the programming model: an effect system with built-in typed errors, dependency injection, resource management, structured concurrency, and observability."
- 비동기가 본업이 아니라는 점이 핵심. De Goes(ZIO 창시자), 2022-07-13 [W33]:
  > "Rather, they are relying on them for concurrency (compositional timeouts, races, parallelism), resource-safety in the presence of concurrency, typed errors, context, fiber-local state."
- **두 라이브러리의 계보** [W32]: 포크도 직역도 아니다. "It is not a fork or a direct port of ZIO's codebase, but ZIO is its main source of inspiration" (ZIO FAQ). fp-ts는 2023년 2월 Effect 조직에 합류했다.
  - `R`의 차이: Effect는 공변 유니온(`A | B`), ZIO는 교집합(`A & B`). "we decided to diverge from ZIO and make the R type parameter covariant" (Effect 문서)
- **Effect 4.0**(2026-09-30) [W30, 자체 발표]: 코어 재작성, "The core effect package has zero runtime dependencies.", 첫 LTS 정책(버그 수정 최소 2029년 9월까지).
  - 자체 벤치마크, **모두 3.x 대비**: 최소 번들 35.6 kB → 7.1 kB, 초당 동시 작업 0.71M → 4.57M, 파이버 50,000개 힙 157.5 MB → 21.8 MB.
  - 주간 npm 다운로드 43.9M(2026-09-21 주). **CI와 간접 의존을 포함하므로 사용자 수가 아니다.**
- **자원 해제가 왜 기능인가.** Weimer & Necula, 2008 [P44]: Java 프로그램 27개, 500만 줄 이상에서 예외 처리 결함 1,300건 이상, 모두 자원 해제·정리 실패. 2004년 논문은 약 400만 줄에서 800건 이상. **표본이 겹칠 수 있으니 더하지 말 것.** Java 7의 `try-with-resources` 이전이다. `ZIO.acquireRelease`·`Scope`·saga는 "같은 생각"이지 "여기서 파생"이라고 쓰지 말 것.

### 2.6 direct style과 capability 쪽
- Unison [W42]: "Direct style (code without monads) is straightforward. Effects are executed during the evaluation of an expression."
- Ox(1.1.3, JDK 21+) [W38]: 가상 스레드 위에서 effect 타입 없이 구조적 동시성·재시도·스트리밍. SoftwareMill 제작.
- Kyo(**1.0.0-RC7, 아직 RC**) [W39]: "Handlers remove effects from the set one at a time"
- Scala capture checking [W40]: "At present, capture checking is still highly experimental and unstable, and it evolves quickly."
  - 정적 effect 검사가 왜 안 퍼졌나. Odersky et al., arXiv 2207.03402, 2022 [P16]: "Despite hundreds of published papers there is comparatively little adoption of static effect checking in programming languages."
  - Xu et al., 2025 [P16]: Scala 컬렉션 라이브러리 이전에 바뀐 줄 **5% 미만**(평가 표에서는 약 3%), 클래스 약 87%·메서드 약 88%는 시그니처 변경 불필요. **분모: capture-check한 컬렉션 라이브러리(저자 측정으로 표준 라이브러리의 66%).** 기능 설계자들이 직접 옮긴 것이고 일반 애플리케이션 코드의 근거가 아니다.
  - 반대: De Goes, "Scala Resurrection"(https://degoes.net/articles/scala-resurrection, 날짜 미기록): "The looming threat of a future radically different Scala 4 is the single greatest existential threat to Scala." **ZIO 창시자, 이해관계자.**

---

## 3. 대표 사례

### 3.1 `Left`를 돌려줬는데 결제가 커밋된다 (책 전체의 대표 소재)
Java+Vavr, Kotlin+Arrow, Kotlin `Result`, TypeScript+neverthrow에서 서로 모르는 네 사람이 같은 벽에 부딪혔다 [C].
- Spring #36128, emedina, 2026-01-11 — https://github.com/spring-projects/spring-framework/issues/36128 (코드 주석)
  > // Returns Either.Left(InsufficientFunds) → transaction COMMITS (unexpected!)
- StackOverflow, 2021-07 — https://stackoverflow.com/questions/68391764/rollback-spring-transaction-on-return-value
  > Obviously now we get a problem with Spring declarative transaction management which relies on my code to throw exceptions if something went wrong so it can rollback the transaction.
- Harbor, Drizzle + neverthrow, 2025-11-24 [W36]:
  > "Drizzle transactions only ROLLBACK on uncaught errors — so we would have to unwrap our Results and re-throw errors within every transaction block for transactions to actually work properly."
- Spring #27323, Kotlin `Result` 지원 요청(2021). sdeleuze, 2021-12-17 — https://github.com/spring-projects/spring-framework/issues/27323#issuecomment-996565999
  > I think `Result` is not popular enough to integrate such support in Spring Framework.
- **공식 근거** [W20], Spring 7.1.x 문서:
  > "In its default configuration, the Spring Framework’s transaction infrastructure code marks a transaction for rollback only in the case of runtime, unchecked exceptions."
  > "The default configuration also provides support for Vavr’s Try method to trigger transaction rollbacks when it returns a 'Failure'."
  - 소스(`TransactionAspectSupport.java`, main) 확인: 반환값 특례는 Vavr `Try`와 `Future`뿐. 따라서 Arrow `Either.Left`, Vavr `Either.Left`, `kotlin.Result`를 돌려주면 커밋된다. **실행 테스트는 하지 않았다** — 책에 싣기 전 예제로 돌려 볼 것.
  - 커뮤니티 자료는 "Vavr `Try`만 특별 취급"이라고 적었지만 소스에는 `Future`도 있다. 소스를 따른다.
- **이슈 상태(2026-12-31):** #36128은 2026-10-23 not planned로 닫혔고 #35441 "Pluggable Functional Transaction Management"로 합쳐졌다. #35441은 open — https://github.com/spring-projects/spring-framework/issues/35441
- 해법은 5.1.

### 3.2 도입·성공 (모두 당사자 보고)
- **Nubank** — Clojure·Datomic. CTO Edward Wible, 2020-07-23 [W43]. 초기 팀에 경험자가 없었다. 언어를 만든 회사(Cognitect)를 **인수하며** 쓴 글.
  > "We took the leap and have never regretted it."
  - 2020-07 시점 회사 전체: 엔지니어 약 600명, Clojure(script) 약 270만 줄, 마이크로서비스 약 500개, Datomic 데이터베이스 약 2,300개. 다른 언어와 견준 수치가 아니다.
- **Facebook Haxl** — Marlow et al., ICFP 2014 [P9]. applicative로 쓴 업무 로직을 프레임워크가 묶고 병렬화한다. applicative와 monad를 구분할 실익을 보이는 가장 좋은 백엔드 사례. ZIO Query·DataLoader·N+1과 비교.
  - Haskell 업무 로직 약 200,000줄(사내 언어에서 자동 변환). 프로덕션 데이터로 요청 **10,000건 이상**, 중앙값 9.5 ms, 95%가 26.3 ms 이내. 자동 동시성을 끄면(**캐시는 켠 채**) 중앙값 **51%** 증가. 2,793회 fetch하는 요청 하나는 220 ms → 1.3 s. 가장 느린 요청(2.2 s)은 나아지지 않았다. 저자 표현 "preliminary".
- **Amazon S3 ShardStore** — Bornholt et al., SOSP 2021 [P51]. 작은 참조 모델(예: LSM tree 대신 해시 맵)과 실제 시스템을 속성 기반 테스트로 비교. Rust 40,000줄 이상, 모델은 구현 코드의 1%.
  - **16 issues prevented from reaching production.** 모델 체킹 등 다른 기법도 기여했으니 16건을 모두 속성 기반 테스트 공으로 돌리지 말 것. 모델과 하네스는 코드베이스의 13%, 구현 크기의 20%. 하네스 코드의 18%를 형식 기법 비전문가가 마지막으로 고쳤다. 대조군 없음.
- **Katanox** — Kotlin 서비스에서 예외를 Arrow `Either`로, 2023-05-11 [W48]. 성과 수치 없음, Arrow 1.x 시기의 옛 스타일.
- **Jane Street**, 2008년 시점(초록만) [P11]: "over twenty OCaml programmers and hundreds of thousands of lines of OCaml code". 이점은 저자들이 "believe"하는 것이고 투자한 회사의 자기 보고.
- **Effect 사용자** [W35, Effect 쪽 매체. 사용 사실의 근거이지 성과의 독립 검증이 아님]: 담당자가 팟캐스트에 나온 곳 — Zendesk(2024-11-26), MasterClass(2025-06-24), Vercel Domains(2025-08-04), Spiko(2025-09-15), OpenRouter(2025-11-11), Warp(2025-12-16), OpenCode(2026-06-19).
- **ZIO 사용자:** https://zio.dev/adopters 에 eBay, Zalando, DHL Parcel The Netherlands 등. **자기 등록 목록이고 날짜가 없다** [W35].

### 3.3 접거나 되돌린 사례
"함수형 개념이 틀렸다"를 이유로 든 곳은 없었다. 이유는 상호운용, 채용, 도구, 적은 사용량, 불확실한 이득. **표본이 작으니 일반화하지 말 것** (web.md).
- **Harbor**, 2025-11-24 [W36] — `neverthrow`로 작은 실험 뒤 접음. 트랜잭션·Sentry·Passport.js가 예외를 기대. **Effect를 도입했다가 걷어낸 사례가 아니다.** 저자의 단서를 함께 인용할 것:
  > "By returning a Result, we break these assumptions, and pay the price in boilerplate."
  > "Some might say we didn't actually give Effect a fair shake. After all, we never fully adopted it. We ran a small experiment with a related library and extrapolated some conclusions."
- **Cats Effect → ZIO 이전 중단**, Robin Kåveland, 2024-05-16 [W46] — 약 15만 줄(저자도 물음표를 붙인 추정). `type IO[+A] = zio.Task[A]` 별칭으로 바꿔 가다 위험 대비 이득이 불확실해 접음. 글을 쓴 시점에 두 시스템을 함께 쓰고 있었다.
  > "there’s an issue with this kind of ecosystem where it’s hard to gradually adopt it"
  > "in order to proceed with the refactoring, and for very uncertain benefits, it seemed best to let this one go"
- **Yammer, Scala → Java**, Coda Hale, 2011-11(해명 2011-11-29) [W44] — **유출된 사적 메일이다. "Yammer의 공식 결론"으로 쓰지 말 것.** 게시자는 Scala 비판자 Stephen Colebourne. 2011년 자료.
  > "the friction and complexity that comes with using Scala instead of Java isn't offset by enough productivity benefit or reduction of maintenance burden for it to make sense as our default language"
- **Allegro, Kotlin → Java 10**, Bartosz Walacik, 2018-05-23 [W45] — 마이크로서비스 **하나**, 저자 개인 의견. 같은 회사 다른 팀은 Kotlin을 계속 썼다. **함수형이 아니라 언어 선택 사례.**
- **Tevm**, GitHub 이슈, 2026-05-21 / 2026-11-27 [W47] — Effect를 뺐다가 다시 넣음. 백엔드 서비스가 아니라 라이브러리, 이유는 한 줄.
  > "We have decided to no longer use effect as effect voltaire got minimal usage"
- **대규모 데이터 플랫폼**, kylethe0(약 50명 조직의 engineering director), 2026-07-10 [C, Reddit*] — https://www.reddit.com/r/scala/comments/1url3kk/why_people_are_leaving_scala/owio5i4/ . effect system까지 프로덕션에 썼으나 지금은 유지보수 중심. 커뮤니티 내부 갈등도 큰 이유로 들었으니 **기술 사유만 있었던 것처럼 인용하지 말 것.** "ZIO를 버렸다"가 아니라 "Scala를 버렸다"에 가깝다.
  > Part of it was technical: ecosystem fragmentation, hiring difficulty, migration cost, and slower industry momentum compared with Go, Python, Java or Rust.

**원문을 열지 못한 사례 — 의역(검색 요약). 원문 확인 전 본문 사용 금지, 따옴표 금지**
- **Movio, Scala → Go (2017년경)** https://movio.us.aldryn.io/blog/migrate-Scala-to-Go/ — 의역: Go 도커 컨테이너 평균 16.5MB, Scala는 220MB. Scala가 여전히 주 언어인 팀도 있다. (TLS 오류, 아카이브 없음)
- **Insider, 8년 된 Scala(Akka HTTP) 서비스 → Go** https://medium.com/insiderengineering/we-rewrote-an-8-years-old-scala-service-in-go-in-10-days-0f56cef407c6 — 의역: 옛 서비스 대비 CPU 약 절반, 메모리 6분의 1 가까이, 재작성 상당 부분을 AI 에이전트가 했다. (HTTP 403)

### 3.4 독자의 고통 — 장 오프닝 소재 [모두 C]
- **"monad"에서 멈춘다.** Kerbobotat, r/Kotlin, 2019-02-11 — https://www.reddit.com/r/Kotlin/comments/ap5hnq/from_imperative_to_functional_programming_using/eg6ou91/
  > I can follow along with the process, but I genuinely cannot understand why it's more beneficial for software development.
- **hello world 다음이 없다.** assassinoverlord123, r/scala, 2025-08-16 — https://www.reddit.com/r/scala/comments/1mrc84p/should_it_be_that_hard_am_i_missing_something/n8xxiwy/
  > My biggest complaint is that the docs for the pure FP stuff lack real world design and doesn’t really go beyond hello world.
- **잊기가 더 어렵다.** ScientificBeastMode, 2020-07-23 — https://www.reddit.com/r/functionalprogramming/comments/hvamb6/elm_might_be_the_easiest_way_to_get_introduced_to/fyvwt9m/
  > FP can be a huge learning curve, but perhaps the biggest part of that curve for me was “unlearning” a lot of things I took for granted with imperative/OO programming.
- **변이가 있어서 힘든 쪽.** zeroc8, 2025-10-06 — https://news.ycombinator.com/item?id=45488831
  > I'm working on a project now where I always need to dig deep to find out if something has been mutated or not.
- **스택 트레이스.** cbeach, Scala 10년, 2024-05-22 — https://news.ycombinator.com/item?id=40447303
  > too many of my stack traces contain deeply nested calls to anonymous functions, and the semantics of the original program are almost completely buried in noise.
  - 반론. Slackwise, 2020-12-16 — https://news.ycombinator.com/item?id=25448785 : "I can very honestly say pure functions are the easiest thing to debug and test"
  - 두 말은 충돌하지 않는다. 한쪽은 **순수 함수**, 다른 쪽은 **JVM 위의 콤비네이터·런타임 프레임워크**다. 책에서 구분할 것.
- **도입한 사람은 떠난다.** Plippe, 2022-01-31 — https://www.reddit.com/r/Kotlin/comments/sgambg/how_to_learn_kotlin_and_functional_programming/huz4n9o/
  > You should be able to understand the reader monad, it isn't hard, but selling it to your team is the challenge.
  - Determinant, 2019-02-11 — https://www.reddit.com/r/Kotlin/comments/ap5hnq/from_imperative_to_functional_programming_using/eg622t5/ : 6개월 전 자기 코드를 설명하느라 애먹은 함수형 개발자 이야기(의역)
- **Kotlin 오류 처리에 합의가 없다.** ragnese, 2022-04-22(138점) — https://www.reddit.com/r/Kotlin/comments/u9am18/why_no_one_recommends_the_use_of_the_standard/i5qliee/
  > Frankly, it's because Kotlin, itself, doesn't know how it wants to do error handling. It sends mixed messages.

---

## 4. 논쟁점·상충 관점

### 4.1 Either/Result 대 예외
- **관점 A(값):** mrkeen, 2023-08-18 — https://news.ycombinator.com/item?id=37173315
  > Using 'Either', you're not forced into checking; you can check, or you can let the caller handle it.
  - xenomachina, 2018-06-18 — https://news.ycombinator.com/item?id=17339740 : "without checked exceptions it gets too hard to track what can fail, and how."
- **관점 B(예외):** jammycakes, 2023-08-18 — https://news.ycombinator.com/item?id=37173435
  > The thing about exceptions is that in most cases, they make the safe option the default.
  - barrkel, 2018-12-13 — https://news.ycombinator.com/item?id=18669601 : "Exceptions are a signal to roll everything back."
  - xmcqdpt2, 2023-08-18 — https://news.ycombinator.com/item?id=37174045 : 예외가 `Result` 생성·해체보다 싸다는 성능 주장(의역). **측정 근거 없음.**
- **만나는 지점:** 예상한 실패는 값, 예상 못한 실패는 예외. Tainnor, 2025-07-02 — https://news.ycombinator.com/item?id=44450144
  > use values for expected and recoverable errors, runtime exceptions for unexpected and unrecoverable conditions
- **타입 있는 오류가 답해야 할 불편한 사실:** 6.1의 Yuan et al. 그리고 checked exception의 역사. Nakshatri et al., 2016(초록만, 비율은 보지 못함) [P46]: "most programmers ignore checked exceptions and leave them unnoticed". 인정을 강제하면 의례적 삼키기를 낳을 수 있다.
  - 완화: de Pádua & Shang, 2018(초록만) [P45], Java·C# 프로젝트 셋. Java의 예외 흐름 특성은 출시 후 결함과 유의한 관계가 있으나 **17개 안티패턴 대부분은 유의하지 않았다.**

### 4.2 records + 함수는 anemic domain model인가
- **관점 A(안티패턴):** cratermoon, 2024-08-16 — https://news.ycombinator.com/item?id=41270584
  > The anemic domain model was identified as an anti-pattern quite a long time ago
  - FluffyProphet, 2022-08-26 — https://www.reddit.com/r/java/comments/wxunj9/are_you_guys_actually_making_object_oriented_web/ilu7pgi/ : "We are scaled to the moon in terms of complexity and the only way for it to be sane is with good oop."
- **관점 B(아니다):** 2.1의 valenterry. xcdesz, 2022-08-26 — https://www.reddit.com/r/java/comments/wxunj9/are_you_guys_actually_making_object_oriented_web/iltvtje/
  > Have you thought about how you would add the service logic into the models without dependency injection?
- **관점 C(선택하지 않은 것이 문제):** Short_Hamster_Too, 2021-03-13 — https://www.reddit.com/r/java/comments/m3nxkh/anemic_domain_model_vs_rich_domain_model_in_java/gqqevkm/
  > The problem is when you mix up the two, or more likely, you haven't actually made a choice and are winging it.
- 빠진 고리는 불변식이다. 가변 getter/setter 객체와 생성 시 검증되는 불변 record는 다르다(조사자 정리).
- **주의:** "DOP" 이름에 대한 nutrecht의 반감(2021)은 Goetz의 Java DOP가 아니라 같은 이름을 쓴 다른 저자의 글에 대한 것이다. 섞지 말 것.

### 4.3 Java의 ADT면 충분한가
- **관점 A(충분히 가깝다):** gavinray, 2025-03-18 — https://news.ycombinator.com/item?id=43401126
  > A series of large language changes, starting with JDK 16, have leveled the playing field somewhat.
- **관점 B(모자란다):** kaashif, 2023-09-16 — https://news.ycombinator.com/item?id=37538922
  > I don't know if sum types alone are enough to get me to like Java, pervasive nullability is still around
- 사실로 확인된 빈틈: derived record creation("withers")은 **어느 JDK에도 없다**(JEP 468 Candidate).

### 4.4 Loom이 effect system을 대체하는가
**동의하는 곳:** 비동기 *만* 원했다면 더는 필요 없다. De Goes, 2022-07-13 [W33]:
  > "If you were using a functional effect system (or Future) purely for async programming, then after Loom arrives, there is no need to use a functional effect system anymore."
- **관점 A(대체한다):** tarsa, 2022-07-14 [W33]:
  > "IMHO Project Loom will obviate all the need for Futures, IO and other monads that deal with concurrency."
- **관점 B(남는 것이 본업이다):** 2.5의 De Goes. dspiewak(Cats Effect 저자), 2022-01-23 — https://www.reddit.com/r/scala/comments/sa927v/how_will_looms_fibers_change_the_cats_effect_and/htsoydn/
  > Yes, `IO` does provide you with a way of dealing with `async` suspension which is really convenient, but that's just table stakes and only the barest beginning of its functionality.
- **같은 것을 둘 다로 만들어 본 비교:** Raft를 ZIO와 Loom으로. Adam Warski, 2022-08-30 [W34]. 당시 Loom은 preview. Warski는 뒤에 Ox를 낸 SoftwareMill 소속.
  > "Loom has the upper hand when it comes to syntax familiarity and simpler types (no viral Future / IO wrappers). ZIO, on the other hand, wins in its interruption implementation, testing capabilities, and uniformity."
  > "When it comes to concurrency, to the degree that we've been using it, there haven't been significant differences."
- **Loom의 한계 주장:** armanbilge(Cats Effect 메인테이너), 2024-01 — https://github.com/typelevel/cats-effect/discussions/3927#discussioncomment-8002974 : 파일 I/O·DNS 블로킹은 풀지 못한다는 주장(의역). pinning 등 세부는 최신 JDK로 재확인 필요.
- 갈리는 곳은 취소, 자원, 타입 있는 오류, 시간 테스트. 주요 발언자는 모두 경쟁 라이브러리 저자이고 자료는 2022년에 몰려 있다(대부분 JDK 21 이전).

### 4.5 Effect와 Scala FP 스택: 만족과 거부
- **만족:** epolanski(Effect 5년 이상 사용자·옹호자), 2026-05-30 — https://news.ycombinator.com/item?id=48333656
  > There is a learning curve, but you can adopt it incrementally. Nobody adopting it has ever gone back.
  - **주의:** 뒷문장은 개인 주장이다. 반례를 찾지 못했을 뿐이다.
  - theflyinghorse, 2026-10-01 — https://news.ycombinator.com/item?id=49928384 : "It's like Scala and Spring Boot had a baby and the baby was in typescript."
  - kagakuninja, Cats Effect 3 재작성, 2024-05-14 — https://news.ycombinator.com/item?id=40352002 : 처리량 +50%라는 자가 보고(의역, 조건 미상, 수치 인용 비권장)
- **거부:** 앱 전체를 삼킨다. chrysoprace, 2026-10-01 — https://news.ycombinator.com/item?id=49928383
  > Is there a way to implement Effect without it becoming a leaky abstraction that takes over your whole app?
  - 답. ruby14 — https://news.ycombinator.com/item?id=49928787 : "the call-site where you run it is the boundary of your Effect program so you can make your app as much or as little Effect as you want."
  - 어댑터. AffectionateMath1251, 2026-03-15 — https://www.reddit.com/r/typescript/comments/1rp2b5b/rustlike_error_handling_in_typescript/oak9ycq/
    > The moment you hit a library that doesn't speak Effect, you're writing adapters, and those adapters become the most fragile part of your codebase.
  - claytongulick, 2026-10-02 — https://news.ycombinator.com/item?id=49935416 : "Code that you can put a breakpoint on to debug."
  - kiliancs, 옹호자도 디버깅은 인정, 2026-10-03 — https://news.ycombinator.com/item?id=49944601 : "This is a pain point for sure."
- **채용:** uno_in_particolare, 2026-08-15 — https://www.reddit.com/r/scala/comments/1vobr50/why_do_you_prefer_io_over_future/p3ohita/
  > We also inevitably also moved out of scala too, chiefly for difficulty in hiring and then onboarding the hired people when not already scala experts.
  - 반론. danielciocirlan(Rock the JVM 운영자, **교육 상품 판매자**), 2026-04-02 — https://www.reddit.com/r/scala/comments/1sadzk2/why_is_it_so_difficult_to_hire_solid_scala/odvf3kc/ : "Turning an established programmer into a competent Scala developer can be done in 1-2 weeks with structured learning."
- **AI 에이전트와 타입:** 타입 제약이 에이전트의 실수를 좁힌다는 주장과 비웃음이 맞선다. 어느 쪽도 측정 자료 없음.
- **"500배 느리다":** Effect 팀의 반론 [W37, 당사자]: "This comparison only applies when measuring trivial operations like 1 + 1 against Effect-wrapped equivalents."

### 4.6 effect system 주장의 이해관계자 표

| 발언자 | 이해관계 | 해당 자료 |
|---|---|---|
| John A. De Goes (jdegoes) | ZIO 창시자, Ziverge(Effect 상업 파트너) | W32, W33, "Scala Resurrection" |
| Effect 팀 / Sebastian Lorenz | 제작사. 성능 수치 자체 측정 | W30, W31, W35, W37 |
| ZIO 팀 | 제작사. adopters는 자기 등록 | W29, W32, W35 |
| dspiewak, armanbilge | Cats Effect 저자·메인테이너 | 4.4 |
| Adam Warski (adamw), SoftwareMill | Ox 저자·제작사 | W34, W38 |
| danielciocirlan | Rock the JVM, 교육 상품 판매 | 4.5 |
| epolanski, kiliancs | 사용자이자 공개 옹호자 | 4.5, 5.6 |
| Scala 팀·Odersky et al. | capture checking 설계자 | W40, P16 |

---

## 5. 실무 적용 팁

### 5.1 트랜잭션 경계에서 한 번 번역한다
- 순수 코어는 값으로 실패를 표현하고, 트랜잭션 경계에서 한 번 `throw` 또는 `setRollbackOnly()`로 옮긴다.
- 해법 1: `TransactionTemplate`으로 감싸고 `Left`면 `status.setRollbackOnly()`(또는 `TransactionAspectSupport.currentTransactionStatus().setRollbackOnly()`). Bastian Stein — https://stackoverflow.com/a/67332745 . 단서:
  > Now this is naive, in that it treats any left value as requiring a rollback.
- 해법 2: `Left`를 전용 예외로 감싸 던졌다가 트랜잭션 바깥에서 되돌리는 래퍼. nomisRev — https://stackoverflow.com/a/67299541
- Spring 문서의 경고 [W20]: "Programmatic rollback is available should you absolutely need it, but its usage flies in the face of achieving a clean POJO-based architecture." 프로그래밍 방식에는 `TransactionTemplate`을 권한다.
- Vavr `Try`도 **반환해야** 동작한다. jhoeller, 2023-12-20 — https://github.com/spring-projects/spring-framework/issues/31285#issuecomment-1864038721
- 의역(원문 429로 미확인): 트랜잭션 안에서 JPA 예외를 잡아 `Either`/`Raise`로 바꾸면 롤백 판단이 어긋날 수 있다는 Arrow 채널의 경고 — https://slack-chats.kotlinlang.org/t/23182465/i-m-using-the-raise-dsl-in-a-spring-project-in-conjunction-w
- Exposed [W23]: "By default, a nested transaction block shares the transaction resources of its parent transaction block." 코루틴에는 `suspendTransaction()`.

### 5.2 불변 모델과 영속성
- Spring Data JDBC(4.2.1 문서) [W21]: "There is no dirty tracking and no session." / "Try to stick to immutable objects"
- JPA/Hibernate(7.1 문서) [W22]: record는 엔티티가 될 수 없고 embeddable과 id 클래스로는 쓸 수 있다. "The entity class must have a public or protected no-argument constructor."
- 한 테이블의 type 컬럼을 도메인 층에서 sealed 계층으로 바꾸는 것은 뻔한 쓸모라는 핀테크 개발자의 말(의역) — OwnBreakfast1114, 2026-03-14, https://www.reddit.com/r/java/comments/1rsgxrd/jep_draft_enhanced_local_variable_declarations/oab8ts2/ . 같은 스레드에 평범한 CRUD에서는 쓸 일이 없다는 반대도 있다.
- use case 결과를 sealed type으로. _marF, 2026-03-19 — https://www.reddit.com/r/java/comments/1rxs5iv/algebraic_types_in_java/obawr7w/ (`OrderResult permits OrderPlaced, PaymentDeclined, InventoryInsufficient`)
  > the sealed interface + record combination really shines when you stop using it for shapes and start using it for domain events and command results.

### 5.3 코루틴과 `runCatching`
- 공식 문서 [W19]:
  > "Catching CancellationException can break the cancellation propagation. If you must catch it, rethrow it to let the cancellation propagate correctly through the coroutine hierarchy."
- 실행으로 확인: `runCatching { throw CancellationException("...") }` → `Failure(CancellationException)`. Arrow의 `Either.catch`는 다시 던진다는 말은 커뮤니티 주장(chantryc, 2025-09-04)이며 실행 확인하지 않았다(확인 필요).
- Arrow 2.4.0부터 `resourceScope`에서 finalizer 예외가 `raise`보다 우선한다 [W4].
- 구조적 동시성도 깨진다. Brockbernd et al., ECOOP 2024 [P20]: 오픈소스 저장소 7곳, 커밋 1,353건 검토, 코루틴 관련 버그 **55건**. `runBlocking` 중첩의 교착, 잘못된 스코프 전달·예외 처리. 버그 *비율*이나 스레드와의 비교는 아니다. 저자 한 명이 JetBrains 소속.
- Go의 거울. Tu et al., ASPLOS 2019 [P21]: 동시성 버그 171건 중 공유 메모리 오용 105, 메시지 전달 오용 66. **블로킹 버그 85건** 가운데 약 58%가 메시지 전달 탓. 사용 빈도로 보정하지 않은 수. 구조적 동시성으로 이어지는 걸음은 조사자 추론.

### 5.4 모든 것을 감싸지 말 것
- Vavr를 끝까지 밀어 본 bowbahdoe, 2022-10-22 — https://www.reddit.com/r/java/comments/ya6kck/favorite_hidden_gem_library/itark09/
  > What this led to was a lot of Try<Option<T>> - look something up, maybe it wasn't there. So code gets tortured in a few ways.
  - 같은 사람이 "in general I do like vavr"라고 했다. 버린 것은 라이브러리가 아니라 교조다.
- "불변 + 무상태 + 약간의 map"부터. edmguru, 2021-06-20 — https://www.reddit.com/r/java/comments/o3g9bg/do_you_use_functional_programming_with_spring_boot/h2cs9rn/
  > Make your code/classes as stateless as possible. Code everything to be immutable.
- Droid2Win, 같은 스레드(38점) — https://www.reddit.com/r/java/comments/o3g9bg/do_you_use_functional_programming_with_spring_boot/h2btxei/
  > Springs OOP style autowiring and functional style business logic can absolutely be used side by side and work well together.

### 5.5 속성 기반 테스트
- 처음 쓸 속성: round-trip(직렬화 → 역직렬화), differential(옛 구현과 새 구현), 저장소를 인메모리 `Map`과 비교(ShardStore 방식).
- 가장 어려운 일. Jane Street 사용자 P4 [P48]:
  > "I think the most common failure mode is actually not knowing what properties to test."
- **도구 선택:** 예제는 Kotest property로 쓰고 jqwik은 언급만. jqwik 1.10부터 사용자 가이드에 Anti-AI 조항이 있고 테스트 엔진이 AI 에이전트를 겨냥한 문장을 stdout에 출력한다. `jqwik.hideAntiAiClause`는 터미널 표시만 숨긴다 [W27]. 이번 조사에서 jqwik은 실행하지 않았다.
- 회귀 버그를 속성으로 [W26]: OpenHands(Python·Hypothesis), 2026-11-05. 수정성 커밋 약 1,040개에서 재발·영향·**테스트 용이성으로 고른** 46건, 46/46 재현. 무작위 표본이 아니다. 관련 수정 커밋 89개, 버그 수명 중앙값 199일, 당시 main에서 실패하는 속성 10개.

### 5.6 effect system을 들일지 정하기
- 옹호자 자신의 조건. epolanski, 2026-06-30 — https://news.ycombinator.com/item?id=48733115
  > I wouldn't personally recommend effect without a solid champion in the team and without having the complexity needs for it
- indxxxd("Effect user (and fan)"), 2024-10-30 — https://www.reddit.com/r/typescript/comments/1gejqf1/can_anyone_share_any_productionlevel_experience/ludpdez/
  > it definitely has questionable value if you try to put it deep in an existing codebase.
- 결정 질문(조사자 정리): 필요한 것이 비동기뿐인가(그렇다면 Loom·코루틴), 취소·자원·재시도·타입 있는 오류의 조합인가 / 예외를 기대하는 주변 도구(트랜잭션, 오류 수집기, 인증)가 얼마나 되나 / 옹호자가 떠난 뒤 읽을 사람이 있나.

### 5.7 저술용 연결
1. 오프닝: 3.1의 커밋되는 결제. `@Transactional`에서 FP의 가치와 비용을 한꺼번에 보인다.
2. 도메인 장: 월간 주문 한도로 "규칙은 어디 사는가", "선택하지 않은 것이 문제"로 닫기.
3. effect 장: Loom 논쟁을 먼저 꺼내고 "비동기를 빼면 무엇이 남는가"로 ZIO/Effect 소개.
4. 도입 장: kylethe0·Harbor(물러남)와 epolanski(만족)를 나란히.
5. 연표: Backus 1978, Lucassen & Gifford 1988, Hughes 1989, Moggi 1989/1991, Wadler 1990-1995, Liang et al. 1995, QuickCheck 2000, Awkward Squad 2001, Plotkin & Pretnar 2009, Extensible Effects 2013, Koka 2014, OCaml handlers 2021, capture tracking of the Scala collections 2025.

---

## 6. 실증 근거 (수치는 분모와 함께)

### 6.1 오류 처리: Yuan et al., OSDI 2014 [P43]
표본 **198건**: Cassandra 40, HBase 41, HDFS 41, Hadoop MapReduce 38, Redis 38의 심각한 티켓(2010년 이후)에서 무작위 추출한 사용자 보고 실패. 이 가운데 **48건이 catastrophic**(모든 또는 대부분의 사용자에게 영향). 앞의 넷은 Java, Redis는 C. 73건을 손으로 재현.

| 수치 | 분모 | 뜻 |
|---|---|---|
| 92% | catastrophic 48건(4건 빼고 전부) | 소프트웨어가 명시적으로 알린 비치명 오류를 잘못 처리한 결과 |
| 25% | non-catastrophic(뺄셈으로 150건) | 잘못된 오류 처리가 관여. 비교 집단 |
| 35% | catastrophic 48건 | 사소한 실수: 빈/로그만 남기는 처리기, 지나치게 넓은 예외에서 중단, 처리기 안의 `TODO`/`FIXME` |
| 25% | catastrophic 48건 | 명시적 오류를 무시(35%의 일부) |
| 23% | catastrophic 48건 | 시스템 고유이나 처리 코드의 문장 커버리지 100%면 드러남 |
| 58% | catastrophic 48건 | 35% + 23%: 오류 처리 코드의 간단한 테스트로 탐지 가능 |
| 77% | 전체 198건 | 단위 테스트로 재현 가능 |
| 98% | 전체 198건 | 노드 3개 이하에서 반드시 나타남 |
| 74% | 전체 198건 | 결정적(147건) |

> "almost all (92%) of the catastrophic system failures are the result of incorrect handling of non-fatal errors explicitly signaled in software."
> "the Java compiler forces developers to catch all the checked exceptions ... However, we found they were often simply sloppy in handling these errors."
- **불편한 점:** 한 건을 뺀 모든 경우에 개발자는 오류를 *확인했다*. 실패는 처리기가 한 일에 있었다. 타입 있는 오류는 오류를 보이게 할 뿐 `catchAll(_ => ZIO.unit)`을 옳게 만들지 않는다. 저자들의 권고는 검사기·처리 코드 리뷰·표적 테스트이지 언어 교체가 아니다.
- Aspirator 검사기: 9개 시스템에서 새 버그 121건, 나쁜 관행 379건, 오탐 115건(경고의 19%). 개발자가 143건을 고치거나 확인. Java 네 시스템의 catastrophic failure 33%를 막았을 것.
- 한계: 데이터 집약 시스템 다섯, 2010-2014. 198건의 오차 6.9%(95% 신뢰), 48건의 오차는 제시되지 않았고 더 넓을 것이다.

### 6.2 언어와 코드 품질 — Ray와 Berger는 반드시 함께
- **Ray et al., FSE 2014** [P22]: GitHub 프로젝트 729개, 8천만 SLOC, 저자 29,000명, 커밋 150만, 언어 17종. 버그 수정처럼 보이는 커밋을 센다. 함수형 언어가 조금 적은 쪽과 연관. **언어가 설명하는 것은 전체 deviance의 1% 미만.** CACM 2017 개정판이 2014년판을 대체한다고 저자들이 밝힘.
  > "language design does have a significant, but modest effect on software quality."
- **Berger et al., TOPLAS 2019** [P23, 수치는 arXiv v2]: 재현은 "only partially successful". 원래 유의했던 언어 연관 **11개 중 4개만** 남음 — C++(버그 수정 커밋이 많은 쪽), Ruby·Clojure·Haskell(적은 쪽). Scala는 라벨 불확실성을 넣자 빠졌다. **버그 수정으로 표시된 커밋의 36%가 버그 수정이 아니었다**(거짓 음성 11%).
  > "only four languages are found to have a statistically significant association with defects, and even for those the effect size is exceedingly small."
  - **문구 함정:** 논문 뒤쪽의 "accuracy of classification is as low as 36%"를 쓰지 말 것. 측정값은 거짓 양성 비중 36%이다.
- **원저자의 반박**, arXiv 1911.07393, 2019, 동료 심사 없음 [P24]:
  > "the effects (in a statistical sense) found in the data are small, and should be taken with caution, and that it is possible that an absence of effect is the correct interpretation."
  - 공정한 요약: 다툼은 방법과 어조이고, **양쪽 다 효과가 없을 수 있음을 받아들인다.**
- **Furia et al., TOSEM 2022** [P25]: 같은 자료의 독립 베이지안 재분석. 선호 모형에서 TypeScript(자료가 부실하다고 봄)를 뺀 모든 언어의 95% 구간이 0을 포함.
- **Rosetta Code**, Nanz & Furia, ICSE 2015 [P26]: 8개 언어, 작은 과제 745개, 풀이 7,087개. 함수형·스크립트가 더 간결. 오류 없이 돈 비율은 **Go가 최고**(98%, 389개 중), Haskell 93%(376개 중), Java 85%(297개 중). F#(89%, 215개 중)은 C·C#과 유의하게 다르지 않다. 함수형의 우위를 보이지 않는다. 저자들은 컴파일 시점 검사를 원인으로 본다.

### 6.3 정적 타입
- Hanenberg et al., 2014(온라인 2013) [P27]: Java 대 Groovy, 36명 참가(학생 30) 중 **33명 완료**. 9개 과제 중 **6개**에서 정적 타입이 유리(낯선 클래스 5개 중 4개, 타입 오류 2개 모두). **의미 오류 과제 2개에서는 차이 없음.** 도메인 규칙을 타입으로 옮기면 일부 논리 오류가 타입 오류가 된다는 것은 논증이지 이 연구의 결과가 아니다.
- Hanenberg, 2010(초록만) [P28]: 49명, 27시간. "neither a positive nor a negative impact on an application's development time (under the conditions of the experiment)"
- Gao, Bird & Barr, ICSE 2017 [P29]: 공개된 수정 버그 **400건** 중 Flow 0.30과 TypeScript 2.0이 각각 **60건(15%)** 탐지, 95% CI 11.5%-18.5%, 합쳐 63건. "15% fewer bugs"가 아니라 테스트와 리뷰를 이미 통과한 공개 버그의 15%.
- Prechelt & Tichy, 1998(초록만) [P30]: 40명, ANSI C 대 K&R C. 타입 검사 쪽의 인터페이스 결함이 유의하게 적었다.

### 6.4 람다·스트림·FP 실천
- **Mehlhorn & Hanenberg, ICSE 2022**(초록만) [P31]: 20명, 읽기 과제. 스트림이 유의하게 빠르고(p<.001, "large" 효과) 오류가 적었다. **미확인(unverified): 효과 크기 η²=.695와 루프 대 스트림 시간비 178%는 검색 엔진 요약에서만 보았다. 확인 전 인쇄 금지.**
- **Uesbeck et al., ICSE 2016**(초록만) [P32]: C++11 람다 대 반복자. 학생은 람다에서 더 느리고 완료율이 낮았다. **경험이 완료 시간 분산의 45.7%를 설명**(람다가 아니라 경험이다). **참가자 수 미확인(unverified).** 컴파일 오류 시간 56.37% 대 44.2%는 관련 *학위 논문* 초록의 수치이지 ICSE 논문의 것이 아니다. C++ 캡처 문법은 Java·Kotlin보다 무겁다.
- **Hnatkowska & Krych, 2023**(초록만) [P33]: 99명. 함수형 코드가 가장 이해하기 쉽다고 *느꼈으나* 정답률이 뒷받침한 것은 한 경우뿐. **가장 이해하기 쉽다고 평가된 두 예에서 스트림의 정답률이 최악.** filter-map-reduce에는 최선, "should not be used in more complex tasks". "Looks readable"과 "was read correctly"는 다르다.
- Lucas et al., 2019(초록만) [P34]: 전후 코드 쌍 66개. 지표로는 가독성 개선 없음, 실무자는 나아졌다고 답함. 익명 내부 클래스 교체가 가장 분명한 이득.
- Pankratius et al., ICSE 2012(초록만) [P38]: 13명, 프로젝트 셋, 언어별 39개 프로그램. Scala가 더 간결하고 평균 실행 시간은 비슷, 병렬 확장은 Java가 나음. 노력·디버깅이 덜 든다는 주장을 "clearly refute[s]". 찾은 것 중 Scala 대 Java 통제 비교에 가장 가깝고 **FP에 유리하지 않다.** 2012년 도구, effect system 없음.
- Alves et al., arXiv 2206.08849, 2022 [P39]: 저장소 91개, 2,200만 줄 이상. 재귀 37.77%, 콜백·프로미스 17.38%, 고차 함수 6.89%, 지연 평가 4.16%만큼 버그 수정 커밋에서 덜 제거됨. **불변성은 예외: 그런 효과 없음.** 약한 대리 지표. 심사 학회 미확인.
- Tanaka et al., 2019 [P35]: 인기 Java 프로젝트 100개, 2013-09~2018-04. 람다 16%, 스트림·Optional 2-3%의 프로젝트에서 "accepted" — **파일의 1% 초과에서 쓰였다는 뜻.** 현재 사용률로 쓰지 말 것.

### 6.5 불변성
- Bagaev et al., arXiv 2410.10425, 2024 프리프린트 [P40]: 1,000개 저장소, 클래스 862,446개. 평균 복잡도 불변 6.5 대 가변 19.8. **클래스 크기를 통제하지 않았고**, final 필드 *비율*과의 상관은 거의 0. 결함이 아니라 복잡도. 불변성을 이렇게 옹호하지 말라는 예로 쓰기 좋다.
- Haller & Axelsson, 2017 [P42]: **가변**으로 판정된 클래스·트레이트·오브젝트 비율 — 표준 라이브러리 47.7%(1,867개 중), Akka 18.3%(1,117), ScalaTest 23.4%(2,194), Signal/Collect 40.2%(276). 실제 Scala는 섞어 쓴다.

### 6.6 성능
- Steindorfer & Vinju, OOPSLA 2015(초록만 P8, 해설 W25): 순회 1.3-6.7배, 동등성 검사 3-25.4배 빠름. **비교 대상은 당시 Scala·Clojure의 불변 컬렉션이지 `java.util.HashMap`이 아니다.** CHAMP의 중앙값 개선 Lookup 72%·Insert 24%·Delete 32%는 **Clojure 대비**이고 해설 글(Colyer, 2015-11-27)의 수치라 원논문 대조 권장. "불변이 HashMap보다 몇 배 느리다"의 근거로 쓸 수 없다.
- 스트림: JEDI, ICSE 2026 [P36]: "the Stream API is often slower than equivalent imperative code"(선행 연구 인용). 스트림 코드를 다시 쓰면 기하 평균 1.48배(Intel)·1.34배(ARM) — **순진한 스트림 대비, 루프 대비가 아님.** TPC-H 1 GB 인메모리.
- Rosales et al., 2023(초록만) [P37]: 오버헤드는 주로 추가 객체 할당과 가상 호출. 몇 줄 고쳐 Renaissance 워크로드 둘이 최대 5배(최선의 경우).
- OCaml effect handler, PLDI 2021 [P17]: 핸들러를 **쓰지 않는** 프로그램 54개에서 평균 오버헤드 약 1%(54개 중 32개가 5% 이하, **8개는 10% 초과**). 생성기 마이크로벤치마크에서 손으로 쓴 CPS 대비 핸들러 2.76배, 동시성 모나드 8.69배 느림. 웹 서버(연결 1,000개)는 모두 초당 약 30,000 요청에서 평평해졌고 **처리량에서 모나드 판이 느리지 않았다.** 꼬리 지연은 초당 20,000 요청에서 핸들러가 최선.

### 6.7 속성 기반 테스트
- QuickCheck, ICFP 2000 [P47]: 원본은 약 300줄짜리 모듈 하나. "pure functions are much easier to test than side-effecting ones, because one need not be concerned with a state before and after execution."는 "It is generally accepted that"으로 시작하는 전제이지 결과가 아니다.
- Goldstein et al., ICSE 2024 [P48]: **한 회사(Jane Street)** 숙련 사용자 30명 인터뷰. 10/30이 다른 방법이 놓친 버그를 찾았다고 언급, 17/30 differential, 11/30 round-trip, **16/30은 명세 작성이 속도를 늦췄다고 함.** *언급한* 사람 수이니 "개발자의 3분의 1"로 바꾸지 말 것.
- Ravi & Coblenz, 2025 [P49]: Python 프로젝트 426개, 변이 테스트는 **40개**에서 각 100개 변이. 속성 테스트 하나가 단위 테스트 평균보다 약 **50배** 많은 변이를 죽임. **테스트 하나당** 수치이고 속성 테스트는 입력을 여러 번 돌린다. 저자들은 "a weak association"(Cramér's V 0.05)이라 하고 노력은 재지 않았다. "50 times more effective at finding bugs"라고 쓰지 말 것.
- de Oliveira et al., 2026(초록만) [P50]: 244개 프로젝트의 속성 테스트 367개, test-oracle 속성 29.97%로 최다, 중앙값 14줄. Stack Overflow 글 213개에서 가장 큰 어려움은 데이터 생성 전략(36.62%).

---

<!-- 아래 "예제용 기준표"는 research/web.md에서 그대로 옮겼다. 고치지 말 것 -->
## 예제용 기준표

### A. 버전과 좌표

| 도구 | 최신 안정판 (확인일 2026-12-31) | 빌드 좌표 | 비고 | 출처 |
|---|---|---|---|---|
| JDK (LTS) | 25 (GA 2025-09-16) | toolchain 25 | 26과 27은 LTS가 아니다 | https://openjdk.org/projects/jdk/25/ |
| JDK (최신) | 27 (GA 2026-09-15) | | JDK 28은 Rampdown Phase One, 기능 동결, GA 예정 2027-03-09 | https://openjdk.org/projects/jdk/27/ , /28/ |
| Kotlin | 2.5.0 (2026-12-02) | `kotlin("jvm") version "2.5.0"` | 2.5.20-Beta1은 프리릴리스. Maven `<release>` 태그가 베타를 가리키니 주의 | https://kotlinlang.org/docs/whatsnew25.html |
| kotlinx.coroutines | 1.11.0 | `org.jetbrains.kotlinx:kotlinx-coroutines-core:1.11.0` | 1.12.0-rc01은 RC | Maven Central |
| kotlinx.collections.immutable | 0.5.2 | `org.jetbrains.kotlinx:kotlinx-collections-immutable:0.5.2` | 아직 1.0 전. 0.5.0부터 `add`/`put`/`remove` → `adding`/`putting`/`removing` 개명 | GitHub README, CHANGELOG |
| Arrow | 2.4.0 (2026-12-16) | `io.arrow-kt:arrow-core`, `arrow-fx-coroutines`, `arrow-fx-stm`, `arrow-resilience`, `arrow-optics` (모두 2.4.0) | optics는 이제 컴파일러 플러그인: `id("io.arrow-kt.optics") version "2.4.0"`. KSP 방식과 빈 `companion object`는 옛 방식 | https://github.com/arrow-kt/arrow/releases |
| Vavr | 1.1.0 (2026-10-10) | `io.vavr:vavr:1.1.0` | 1.0.0은 2026-02-09. 2.0.0 작업 중 | https://github.com/vavr-io/vavr/releases |
| jqwik | 1.10.2 (2026-10-10) | `net.jqwik:jqwik:1.10.2` | Anti-AI 사용 조항 있음 (자료 27) | https://github.com/jqwik-team/jqwik/releases |
| Kotest | 6.3.0 (2026-12-18) | `io.kotest:kotest-runner-junit5`, `kotest-property`, `kotest-assertions-arrow` (모두 6.3.0) | | Maven Central |
| JUnit Jupiter | 6.1.3 | `org.junit.jupiter:junit-jupiter:6.1.3` | 6.2.0-M1은 마일스톤 | Maven Central |
| kotlin-result | 2.3.1 (2026-03-14) | `com.michael-bull.kotlin-result:kotlin-result:2.3.1` | Arrow의 가벼운 대안 | Maven Central |
| Spring Boot / spring-tx | 4.2.1 / 7.1.1 | `org.springframework.boot:spring-boot:4.2.1` | Spring Data JDBC 4.2.1 | Maven Central |
| jOOQ / Exposed | 3.21.10 / 1.6.2 | `org.jooq:jooq`, `org.jetbrains.exposed:exposed-core` | | Maven Central |
| PCollections | 6.0.0 (2026-12-31) | `org.pcollections:pcollections:6.0.0` | 확인 당일 릴리스 | Maven Central |
| Scala 3 LTS | 3.9.0 | `org.scala-lang:scala3-library_3:3.9.0` | **LTS가 3.3.x에서 3.9.x로 바뀜.** 3.3.9는 이전 LTS, 2027년 9월 종료 | https://www.scala-lang.org/download/ |
| Scala 3 Next | 3.10.1 | `scalaVersion := "3.10.1"` | 3.10.2는 RC4 | 같은 곳 |
| Scala CLI | 1.20.0 (2026-12-16) | `//> using dep dev.zio::zio:2.1.28` | 이 환경에 없어 실행 확인은 못 함 | Maven Central |
| ZIO | 2.1.28 (2026-12-13) | `"dev.zio" %% "zio" % "2.1.28"`, `zio-test` 같은 버전 | 다음 마이너 2.3.0 준비 중. ZIO 3는 Maven Central 산출물도 공식 발표도 찾지 못함 | https://github.com/zio/zio/releases |
| ZIO HTTP | 3.12.1 | `dev.zio::zio-http:3.12.1` | | Maven Central |
| Cats Effect | 3.7.2 (2026-12-28) | `"org.typelevel" %% "cats-effect" % "3.7.2"` | cats-core 2.13.0 | https://github.com/typelevel/cats-effect/releases |
| Kyo | 1.0.0-RC7 (2026-09-28) | `io.getkyo::kyo-core:1.0.0-RC7` | **아직 RC.** GitHub 플래그는 정식처럼 보이니 버전 문자열로 판단 | https://github.com/getkyo/kyo/releases |
| Ox | 1.1.3 (2026-12-14) | `"com.softwaremill.ox" %% "core" % "1.1.3"` | JDK 21+ | https://github.com/softwaremill/ox |
| TypeScript | 7.1.2 (2026-12-17) | `npm i -D typescript@7.1.2` | | npm |
| Effect | **4.2.3** (2026-12-30) | `npm i effect@4.2.3` | 4.0 정식은 2026-09-30. 3.x는 npm 태그 `prev` = 3.22.6 (2026-12-02) | npm, 자료 30 |
| fp-ts / neverthrow / fast-check | 2.16.11 (2025-08) / 8.2.0 (2025-02) / 5.0.1 | npm | fp-ts는 Effect 조직에 합류 | npm |

### B. 언어 기능 상태 (2026-12-31 기준)

| 기능 | 상태 | 출처 |
|---|---|---|
| Records / Sealed classes | 정식 — JDK 16 (JEP 395) / 17 (JEP 409) | openjdk.org/jeps |
| Record patterns / Pattern matching for switch | 정식 — JDK 21 (JEP 440, 441) | 같은 곳 |
| Scoped values / Flexible constructor bodies | 정식 — JDK 25 (JEP 506, 513) | 같은 곳 |
| Structured concurrency | JDK 25(5차)·26(6차)·27(7차, JEP 533) **preview**. JDK 28에서 정식화 예정 (JEP 543) | 같은 곳 |
| Primitive types in patterns | **preview** — JDK 27에서 5차 (JEP 532). JDK 28 JEP 목록에는 없음 | jdk/27, jdk/28 |
| Derived record creation ("withers") | **어느 JDK에도 없음.** JEP 468은 Candidate | https://openjdk.org/jeps/468 |
| Value objects (Valhalla) | JDK 28 **preview** 예정 (JEP 401) | jdk/28 |
| Lazy constants | JDK 27 3차 preview (JEP 531) | jdk/27 |
| Kotlin guard conditions in `when` | 정식 — 2.2.0 | whatsnew22 |
| Kotlin context parameters | 정식 — 2.4.0 (단, context arguments와 callable reference 제외) | whatsnew24 |
| Kotlin unused return value checker | 정식, **2.5.0부터 기본 `check` 모드로 켜짐**. 전체 적용은 `full` | whatsnew25, unused-return-value-checker |
| Kotlin name-based destructuring | 정식 — 2.5.0. `(val x, val y)`가 이름 기반, `val (x, y)`는 위치 기반 유지 | whatsnew25 |
| Kotlin rich errors (`T \| E`) | **출시되지 않음.** KEEP-0441 상태 "Design review" | 자료 6 |
| Kotlin full value classes / collection literals | Experimental — 2.5.0 / 2.4.0 | whatsnew25, 24 |
| data class `copy` 가시성 | 2.0.20부터 단계적 변경. 비공개 생성자에는 `@ConsistentCopyVisibility`를 직접 붙인다. 기본값 전환 완료 시점은 확인하지 못함 | whatsnew2020 |
| `kotlin.Result` | 반환형 제한은 1.5에서 해제. 에러는 `Throwable`만, 도메인 에러용이 아님 | 자료 5 |
| Scala capture checking | **experimental** | 자료 40 |

### C. API 시그니처 (컴파일·실행으로 확인)

확인 환경: JDK 25.0.5.1 / Kotlin 2.5.0 + Arrow 2.4.0 / Scala 3.9.0 + ZIO 2.1.28 / TypeScript 7.1.2 + Effect 4.2.3 + Node 26. 아래 예제 코드는 이 환경에서 컴파일하고 실행했다. Cats Effect·Kyo·Ox·jqwik·Kotest runner·ZIO Test·Spring 코드는 실행하지 않았다.

**Java 25**

```java
sealed interface Payment permits Card, Cash {}
record Card(String no, long amt) implements Payment {
  Card { if (amt < 0) throw new IllegalArgumentException("neg"); }   // compact constructor
}
record Cash(long amt) implements Payment {}

static String describe(Payment p) {
  return switch (p) {                                  // exhaustive, no default
    case Card(var n, var a) when a > 100 -> "big " + n;
    case Card c -> "card";
    case Cash(long a) -> "cash " + a;
  };
}

// --enable-preview (JDK 25-27)
try (var scope = StructuredTaskScope.open()) {
  var a = scope.fork(() -> 1);
  var b = scope.fork(() -> 2);
  scope.join();
  int sum = a.get() + b.get();
}
```

JDK 24까지의 `new StructuredTaskScope.ShutdownOnFailure()`는 25에서 없어졌다. 오래된 블로그 예제를 옮기지 말 것. 위 코드는 JDK 25에서 실행했다. JDK 27(JEP 533)은 `join()`이 던지는 예외의 타입 매개변수를 더했으므로 27로 예제를 맞추면 다시 컴파일할 것.

**Kotlin 2.5.0 + Arrow 2.4.0** (시그니처는 `arrow-kt/arrow` main의 소스)

```kotlin
// arrow.core.raise
inline fun <Error, A> either(block: Raise<Error>.() -> A): Either<Error, A>
inline fun <Error> Raise<Error>.ensure(condition: Boolean, raise: () -> Error)
inline fun <Error, B : Any> Raise<Error>.ensureNotNull(value: B?, raise: () -> Error): B
fun raise(r: Error): Nothing                       // Raise<Error> 멤버
fun <A> Either<Error, A>.bind(): A                 // Raise<Error> 멤버
```

```kotlin
sealed interface Problem { data object EmptyName : Problem; data class BadAge(val v: Int) : Problem }
data class Person(val name: String, val age: Int)

fun name(s: String): Either<Problem, String> = either { ensure(s.isNotBlank()) { Problem.EmptyName }; s }
fun age(i: Int?): Either<Problem, Int> = either {
  val n = ensureNotNull(i) { Problem.BadAge(-1) }
  ensure(n >= 0) { Problem.BadAge(n) }
  n
}

// fail-fast: ("", -1) -> Left(EmptyName)
fun failFast(n: String, a: Int?): Either<Problem, Person> =
  either { Person(name(n).bind(), age(a).bind()) }

// accumulate: ("", -1) -> Left([EmptyName, BadAge(-1)])
fun all(n: String, a: Int?): Either<NonEmptyList<Problem>, Person> =
  either { zipOrAccumulate({ name(n).bind() }, { age(a).bind() }) { x, y -> Person(x, y) } }

(1..4).mapOrAccumulate { ensure(it % 2 == 0) { "odd $it" }; it }   // Left([odd 1, odd 3])

context(r: Raise<Problem>) fun ctxAge(i: Int): Int = if (i < 0) r.raise(Problem.BadAge(i)) else i

@optics data class Addr(val city: String)          // companion object 불필요 (컴파일러 플러그인)
@optics data class User(val addr: Addr)
User.addr.city.modify(user) { it.uppercase() }

parZip({ 1 }, { 2 }) { a, b -> a + b }             // arrow.fx.coroutines
resourceScope { val db = install({ "db" }) { _, exitCase -> println(exitCase) } }

(Schedule.exponential<Throwable>(1.milliseconds) and Schedule.recurs(5)).retry { call() }  // arrow.resilience

fun STM.move(a: TVar<Int>, b: TVar<Int>, n: Int) { check(a.read() >= n); a.modify { it - n }; b.modify { it + n } }
atomically { move(a, b, 4) }                       // arrow.fx.stm

@ConsistentCopyVisibility
data class Email private constructor(val v: String) {
  companion object { fun of(s: String): Email? = if ('@' in s) Email(s) else null }
}
```

함께 확인한 함정: `runCatching { throw CancellationException("...") }`은 `Failure(CancellationException)`를 돌려준다. 취소를 삼킨다.

**Scala 3.9.0 + ZIO 2.1.28**

```scala
import zio.*
import zio.stm.*

enum AppError { case NotFound(id: Int); case Down }
trait UserRepo { def find(id: Int): IO[AppError, String] }
object UserRepo {
  def find(id: Int): ZIO[UserRepo, AppError, String] = ZIO.serviceWithZIO[UserRepo](_.find(id))
}
final class Live(prefix: String) extends UserRepo {
  def find(id: Int) = if id == 0 then ZIO.fail(AppError.NotFound(id)) else ZIO.succeed(prefix + id)
}
object Live { val layer: ZLayer[String, Nothing, UserRepo] = ZLayer.fromFunction(new Live(_)) }

UserRepo.find(0).catchAll { case AppError.NotFound(i) => ZIO.succeed(s"none$i"); case AppError.Down => ZIO.succeed("down") }
effect.retry(Schedule.exponential(1.milli) && Schedule.recurs(5))
ZIO.succeed(1).zipPar(ZIO.succeed(2))
ZIO.scoped(ZIO.acquireRelease(open)(close).flatMap(use))
for { f <- effect.fork; v <- f.join } yield v
TRef.make(10).commit
program.provide(Live.layer, ZLayer.succeed("user"))
// 진입점: object Main extends ZIOAppDefault { def run = program }
```

타입: `ZIO[R, E, A]` ≈ `R => Either[E, A]`, `ZLayer[-RIn, +E, +ROut]`, `Schedule[-Env, -In, +Out]`.
Gradle로 빌드하면 Java toolchain을 명시해야 했다(`-java-output-version 8` 오류). sbt·scala-cli 쪽은 확인하지 않음.

**TypeScript 7.1.2 + Effect 4.2.3**

```ts
import { Context, Data, Effect, Fiber, Layer, Schedule, Schema } from "effect"

class NotFound extends Data.TaggedError("NotFound")<{ readonly id: number }> {}
class Down extends Data.TaggedError("Down")<{}> {}

class UserRepo extends Context.Service<UserRepo, {
  readonly find: (id: number) => Effect.Effect<string, NotFound | Down>
}>()("UserRepo") {}

const Live = Layer.succeed(UserRepo, {
  find: (id) => id === 0 ? Effect.fail(new NotFound({ id })) : Effect.succeed("user" + id)
})

// catchTag 뒤에는 NotFound가 타입에서 사라진다
const program: Effect.Effect<string, Down, UserRepo> = Effect.gen(function*() {
  const repo = yield* UserRepo
  const a = yield* repo.find(1)
  const b = yield* repo.find(0)
  return a + b
}).pipe(Effect.catchTag("NotFound", (e) => Effect.succeed("none" + e.id)))

Effect.retry(Schedule.max([Schedule.exponential("1 millis"), Schedule.recurs(5)]))
Effect.scoped(Effect.acquireRelease(open, () => close))
Schema.decodeUnknownEffect(Schema.Struct({ name: Schema.String, age: Schema.Number }))(input)
Effect.all([a, b], { concurrency: "unbounded" })
const fiber = yield* Effect.forkChild(task); yield* Fiber.join(fiber)
Effect.runPromise(program.pipe(Effect.provide(Live)))
```

**Effect v3 → v4 이름 변화** (출처: https://github.com/Effect-TS/effect/tree/main/migration). 웹에 있는 예제 대부분이 v3이므로 그대로 옮기면 틀린다.

| v3 | v4 |
|---|---|
| `Context.Tag`, `Context.GenericTag`, `Effect.Tag`, `Effect.Service` | `Context.Service` |
| `class X extends Context.Tag("X")<X, Shape>()` | `class X extends Context.Service<X, Shape>()("X")` (인자 순서 반대) |
| `Effect.catchAll` / `catchAllCause` / `catchAllDefect` | `Effect.catch` / `catchCause` / `catchDefect` |
| `Effect.catchTag`, `catchTags` | 그대로 |
| `Effect.fork` / `forkDaemon` | `Effect.forkChild` / `forkDetach` |
| `Either` | `Result` |
| `yield* ref`, `yield* fiber`, `yield* option` | `Ref.get`, `Fiber.join`, `Effect.fromOption` |
| `Effect.gen(this, function*…)` | `Effect.gen({ self: this }, function*…)` |
| `Scope.extend` | `Scope.provide` |
| `effect/unstable/http` | `effect/http` (경로만 바뀜, API는 여전히 `@stability unstable`) |
| 별도 패키지 `@effect/platform`, `@effect/schema` | `effect`에 통합 |

`Schedule.both`는 4.2.3에 없다(직접 컴파일해 확인). 두 정책을 모두 만족할 때만 계속하려면 `Schedule.max([...])`.

---

## 7. 참고문헌

### 웹 (자료 번호 = `[W번호]`)
- [W1] OpenJDK, JDK 28 대상 (2026-12 기준). *JEP 543 — Structured Concurrency*. https://openjdk.org/jeps/543 (이력: JEP 428, 437, 453, 462, 480, 499, 505, 525, 533)
- [W2] Ron Pressler, Alan Bateman (JDK 21, 2023). *JEP 444 — Virtual Threads*. https://openjdk.org/jeps/444
- [W3] JetBrains, 2.5.0은 2026-12-02. *What's new in Kotlin 2.5.0 / 2.4.0*. https://kotlinlang.org/docs/whatsnew25.html , https://kotlinlang.org/docs/whatsnew24.html
- [W4] Arrow 팀, 2026-10-25 / 2026-12-16. *Arrow — Working with typed errors, 릴리스 글*. https://arrow-kt.io/learn/typed-errors/working-with-typed-errors/ , https://github.com/arrow-kt/arrow-website/blob/main/content/blog/2026-12-16-arrow-2-4-0.md , 같은 저장소 `2026-10-25-arrow-2-3-0.md`
- [W5] Kotlin 팀 (설계 문서, 1.5에서 반환형 제한 해제 추기). *KEEP-0127 — `kotlin.Result`*. https://github.com/Kotlin/KEEP/blob/main/proposals/stdlib/KEEP-0127-result.md
- [W6] Michail Zarečenskij, Roman Venediktov. 상태 "Design review". *KEEP-0441 — Rich Errors: Motivation and Rationale*. https://github.com/Kotlin/KEEP/blob/main/proposals/KEEP-0441-rich-errors-motivation.md (토론 #447, 마지막 갱신 2026-09-04)
- [W7] Vavr 팀, 2026-02-09 / 2026-10-10. *Vavr 1.0.0 / 1.1.0 릴리스 노트*. https://github.com/vavr-io/vavr/releases
- [W8] Scott Wlaschin (원 글 2013). *Railway Oriented Programming*. https://fsharpforfunandprofit.com/rop/
- [W9] Scott Wlaschin, 2019-12-20. *Against Railway-Oriented Programming (when used thoughtlessly)*. https://fsharpforfunandprofit.com/posts/against-railway-oriented-programming/
- [W10] Scott Wlaschin (글 2013, 책 2018 Pragmatic Bookshelf). *Designing with types: Making illegal states unrepresentable / Domain Modeling Made Functional*. https://fsharpforfunandprofit.com/posts/designing-with-types-making-illegal-states-unrepresentable/ , https://pragprog.com/titles/swdddf/domain-modeling-made-functional/
- [W11] Yaron Minsky, Jane Street, 2011-03-09. *Effective ML Revisited*. https://blog.janestreet.com/effective-ml-revisited/
- [W12] Alexis King, 2019-11-05. *Parse, don't validate*. https://lexi-lambda.github.io/blog/2019/11/05/parse-don-t-validate/
- [W13] Alexis King, 2020-11-01. *Names are not type safety*. https://lexi-lambda.github.io/blog/2020/11/01/names-are-not-type-safety/
- [W14] Brian Goetz (Java Language Architect), 2022-06-20. *Data Oriented Programming in Java*. https://www.infoq.com/articles/data-oriented-programming-java/
- [W15] Gary Bernhardt, 2012-07-12 / SCNA 2012. *Functional Core, Imperative Shell / Boundaries*. https://www.destroyallsoftware.com/screencasts/catalog/functional-core-imperative-shell , https://www.destroyallsoftware.com/talks/boundaries
- [W16] Mark Seemann, 2017-02-02 / 2020-03-02 (추기 2025-01-18). *Dependency rejection / Impureim sandwich*. https://blog.ploeh.dk/2017/02/02/dependency-rejection/ , https://blog.ploeh.dk/2020/03/02/impureim-sandwich/
- [W17] Jérémie Chassaing, 2021-12-17. *Functional Event Sourcing Decider*. https://thinkbeforecoding.com/post/2021/12/17/functional-event-sourcing-decider
- [W18] Roman Elizarov, 2020-06-10. *Kotlin and Exceptions*. https://elizarov.medium.com/kotlin-and-exceptions-8062f589d07 (확인본: web.archive.org 2024)
- [W19] JetBrains (2026-12-31 확인). *Kotlin docs — coroutine cancellation*. https://kotlinlang.org/docs/coroutines-cancellation.html
- [W20] Spring 팀 (2026-12-31 확인, 7.1.x). *Spring Framework — Rolling Back a Declarative Transaction*. https://docs.spring.io/spring-framework/reference/data-access/transaction/declarative/rolling-back.html , 구현 `spring-tx/.../TransactionAspectSupport.java` (main)
- [W21] Spring 팀, 4.2.1 문서. *Why Spring Data JDBC?*. https://docs.spring.io/spring-data/relational/reference/jdbc/why.html , 매핑: https://docs.spring.io/spring-data/relational/reference/object-mapping.html
- [W22] Hibernate 팀, 7.1 문서. *Hibernate ORM User Guide — 엔티티 요건*. https://docs.hibernate.org/orm/7.1/userguide/html_single/
- [W23] JetBrains (2026-12-31 확인). *Exposed — Transactions*. https://www.jetbrains.com/help/exposed/transactions.html
- [W24] JetBrains, 0.5.2 (2026-08-28). *kotlinx.collections.immutable*. https://github.com/Kotlin/kotlinx.collections.immutable (README, docs/proposal.md, CHANGELOG)
- [W25] Adrian Colyer, 2015-11-27. *Optimizing Hash-Array Mapped Tries for Fast and Lean Immutable JVM Collections (해설)*. https://blog.acolyer.org/2015/11/27/hamt/ (원논문: Steindorfer & Vinju, OOPSLA 2015)
- [W26] enyst, 2026-11-05. *속성 기반 테스트로 과거 버그 재현 (OpenHands)*. https://github.com/OpenHands/software-agent-sdk/issues/6486
- [W27] jqwik 팀, 1.10.1 릴리스 2026-05-29. *jqwik — Anti-AI Usage Clause*. https://jqwik.net/docs/current/user-guide.html , https://github.com/jqwik-team/jqwik/releases
- [W28] Ivan "CLOVIS" Canet, 2026-05-04. *Arrow: Error handling without flatMap*. https://ivan.canet.dev/blog/2026/05/04/errors-without-flatmap.html
- [W29] ZIO 팀, 2.x (2026-12-31 확인). *ZIO 공식 문서*. https://zio.dev/ , https://zio.dev/reference/core/zio/ , https://zio.dev/reference/fiber/
- [W30] Sebastian Lorenz, 2026-09-30. *Effect 4.0 발표*. https://effect.website/blog/releases/effect/40/
- [W31] Effect 팀 (2026-12-31 확인). *Why Effect?*. https://effect.website/docs/getting-started/why-effect/ (확인본은 v3 문서)
- [W32] ZIO 팀 (2026-12-31 확인) / John A. De Goes, 2026-06-30 / Effect 팀. *Effect와 ZIO의 관계*. https://zio.dev/faq/ , https://www.ziverge.com/blog/effect-has-a-services-partner , https://effect.website/docs/additional-resources/coming-from-zio/
- [W33] John De Goes(jdegoes, 2022-07-13), tarsa(2022-07-14), Adam Warski(adamw, 2022-07-17) 외. *Impact of Loom on "functional effects"*. https://contributors.scala-lang.org/t/impact-of-loom-on-functional-effects/5821
- [W34] Adam Warski (SoftwareMill), 2022-08-30. *Implementing Raft using Project Loom*. https://softwaremill.com/implementing-raft-using-project-loom/
- [W35] Effect 팀, 2024-11 ~ 2026-08. *Effect 프로덕션 사용자*. https://effect.website/podcast/ , https://effect.website/blog/effect-2025-year-in-review
- [W36] Nathan Leung, Harbor, 2025-11-24. *Why We Love Functional Programming but Don't Use Effect-TS*. https://runharbor.com/blog/2025-11-24-why-we-dont-use-effect-ts
- [W37] Effect 팀 (2026-12-31 확인). *Myths about Effect*. https://effect.website/myths/
- [W38] SoftwareMill, 1.1.3 (2026-12-14). *Ox — direct style*. https://github.com/softwaremill/ox
- [W39] Flavio Brasil 외, 1.0.0-RC7 (2026-09-28). *Kyo*. https://github.com/getkyo/kyo
- [W40] Scala 팀 (3.10.1 문서). *Scala 3 Capture Checking (Caprese)*. https://docs.scala-lang.org/scala3/reference/experimental/capture-checking/basics.html
- [W41] OCaml 5.4 매뉴얼 (handler는 5.0 도입, deep handler 문법은 5.3) / Daan Leijen. *대수적 효과 — OCaml 5, Koka*. https://ocaml.org/manual/5.4/effects.html , https://koka-lang.github.io/koka/doc/book.html
- [W42] Unison 팀 (2026-12-31 확인). *Unison — Abilities for the monadically inclined*. https://www.unison-lang.org/docs/fundamentals/abilities/for-monadically-inclined/
- [W43] Edward Wible (CTO), 2020-07-23. *Nubank — Clojure와 Datomic*. https://building.nubank.com/welcoming-cognitect-nubank/
- [W44] Coda Hale, 2011-11 / 해명 2011-11-29. 게시자는 Stephen Colebourne (Scala 비판자). *Yammer — Scala에서 Java로 (되돌린 사례)*. https://blog.joda.org/2011/11/ (유출 메일 전문), 당사자 해명 http://codahale.com/the-rest-of-the-story/ (web.archive.org 2012)
- [W45] Bartosz Walacik, 2018-05-23. *Allegro — From Java to Kotlin and Back Again (되돌린 사례)*. https://blog.allegro.tech/2018/05/From-Java-to-Kotlin-and-Back-Again.html
- [W46] Robin Kåveland, 2024-05-16. *Cats Effect → ZIO 이전을 중단한 사례*. https://kaveland.no/posts/2024-05-16-porting-from-cats-effects-to-zio/
- [W47] 관리자 roninjin10, 2026-05-21 / 2026-11-27. *Tevm — Effect를 뺐다가 다시 넣음*. https://github.com/evmts/tevm/issues/2063
- [W48] George Popides, 2023-05-11. *Katanox — Arrow로 에러를 타입으로*. https://www.katanox.com/blog/shifting-error-handling-to-the-type-system-with-arrow

### 논문 (`[P번호]`)
- [P1] Can Programming Be Liberated from the von Neumann Style? A Functional Style and Its Algebra of Programs. John Backus, 1978. Communications of the ACM 21(8):613-641 (ACM Turing Award lecture, 1977). DOI 10.1145/359576.359579. (읽은 수준: full text)
- [P2] Why Functional Programming Matters. John Hughes, 1989. The Computer Journal 32(2):98-107. DOI 10.1093/comjnl/32.2.98. (읽은 수준: full text)
- [P3] Fundamental Concepts in Programming Languages. Christopher Strachey. Lecture notes of 1967, published 2000 in Higher-Order and Symbolic Computation 13(1-2):11-49. DOI 10.1023/A:1010000313106. (읽은 수준: full text)
- [P4] Notions of Computation and Monads. Eugenio Moggi, 1991. Information and Computation 93(1):55-92. DOI 10.1016/0890-5401(91)90052-4. Earlier: "Computational lambda-calculus and monads", LICS 1989, pp. 14-23, DOI 10.1109/LICS.1989.39155. (읽은 수준: metadata)
- [P5] Monads for Functional Programming; Comprehending Monads; The Essence of Functional Programming (묶음)
  - "Monads for functional programming" `[full text]`. In Advanced Functional Programming, LNCS 925, 1995, pp. 24-52. DOI 10.1007/3-540-59451-5_2. Earlier version in the NATO ASI series, 1993, DOI 10.1007/978-3-662-02880-3_8.
  - "Comprehending monads" `[metadata]`. LISP and Functional Programming 1990, pp. 61-78, DOI 10.1145/91556.91592; journal version Mathematical Structures in Computer Science 2(4):461-493, 1992, DOI 10.1017/S0960129500001560.
  - "The essence of functional programming" `[metadata]`. POPL 1992, pp. 1-14. DOI 10.1145/143165.143169.
- [P6] Tackling the Awkward Squad: monadic input/output, concurrency, exceptions, and foreign-language calls in Haskell. Simon Peyton Jones. Marktoberdorf Summer School 2000; in *Engineering Theories of Software Construction*, ed. Hoare, Broy & Steinbrueggen, NATO ASI Series, IOS Press, 2001, pp. 47-96. Citation is from the paper's own title page (revised copy dated 7 April 2010); DOI unverified. Author copy: https://simon.peytonjones.org/assets/pdfs/tackling-awkward-squad.pdf (읽은 수준: full text)
- [P7] Applicative Programming with Effects. Conor McBride & Ross Paterson, 2008. Journal of Functional Programming 18(1):1-13. DOI 10.1017/S0956796807006326. (읽은 수준: full text)
- [P8] Persistent data structures (묶음)
  - Driscoll, Sarnak, Sleator & Tarjan, "Making data structures persistent", Journal of Computer and System Sciences 38(1):86-124, 1989. DOI 10.1016/0022-0000(89)90034-2.
  - Chris Okasaki, *Purely Functional Data Structures*, Cambridge University Press, 1998. DOI 10.1017/CBO9780511530104.
  - Phil Bagwell, "Ideal Hash Trees" `[full text]`. EPFL-hosted report, https://lampwww.epfl.ch/papers/idealhashtrees.pdf. **연도·보고서 번호 미확인(unverified)**, 보통 2001로 인용됨.
  - Steindorfer & Vinju, "Optimizing hash-array mapped tries for fast and lean immutable JVM collections", OOPSLA 2015, pp. 783-800. DOI 10.1145/2814270.2814312.
- [P9] There is no Fork: an Abstraction for Efficient, Concurrent, and Concise Data Access. Simon Marlow, Louis Brandy, Jonathan Coens & Jon Purdy (Facebook), 2014. ICFP 2014, pp. 325-337. DOI 10.1145/2628136.2628144. (읽은 수준: full text)
- [P10] Out of the Tar Pit. Ben Moseley & Peter Marks, 6 February 2006. Self-published paper; no DOI, not peer reviewed as far as could be established. Copy: https://curtclifton.net/papers/MoseleyMarks06a.pdf (읽은 수준: full text)
- [P11] Practitioner and industrial accounts (묶음)
  - **Your Server as a Function** `[full text]`. Marius Eriksen (Twitter), PLOS 2013, pp. 1-7. DOI 10.1145/2525528.2525538.
  - **OCaml for the Masses** `[metadata]`. Yaron Minsky, CACM 54(11):53-58, 2011. DOI 10.1145/2018396.2018413.
  - **Caml trading: experiences with functional programming on Wall Street** `[abstract]`. Yaron Minsky & Stephen Weeks, JFP 18(4):553-564, 2008. DOI 10.1017/S095679680800676X.
  - **Immutability Changes Everything** `[full text]`. Pat Helland (Salesforce), CIDR 2015; also Queue 13(9):101-125, DOI 10.1145/2857274.2884038, and CACM 59(1):64-70, DOI 10.1145/2844112.
  - **HOPE: an experimental applicative language** `[metadata]`. Burstall, MacQueen & Sannella, LFP 1980, pp. 136-143. DOI 10.1145/800087.802799.
- [P12] How Statically-Typed Functional Programmers Write Code. Justin Lubin & Sarah E. Chasins, 2021. PACMPL 5(OOPSLA):1-30. DOI 10.1145/3485532. (읽은 수준: abstract)
- [P13] Polymorphic effect systems, algebraic effects and handlers (묶음)
  - **Polymorphic effect systems** `[abstract]`. J. M. Lucassen & D. K. Gifford, POPL 1988, pp. 47-57. DOI 10.1145/73560.73564.
  - **Algebraic Operations and Generic Effects** `[metadata]`. Gordon Plotkin & John Power, Applied Categorical Structures 11(1):69-94, 2003. DOI 10.1023/A:1023064908962.
  - **Handlers of Algebraic Effects** `[metadata]`. Plotkin & Matija Pretnar, ESOP 2009, LNCS, pp. 80-94. DOI 10.1007/978-3-642-00590-9_7. Journal version: **Handling Algebraic Effects** `[abstract and introduction]`, Logical Methods in Computer Science 9(4:23), 2013, DOI 10.2168/LMCS-9(4:23)2013, arXiv 1312.1399.
  - **Programming with algebraic effects and handlers** `[abstract]`. Andrej Bauer & Matija Pretnar, Journal of Logical and Algebraic Methods in Programming 84(1):108-123, 2015. DOI 10.1016/j.jlamp.2014.02.001, arXiv 1203.1539.
- [P14] Koka: Programming with Row Polymorphic Effect Types. Daan Leijen (Microsoft Research), 2014. MSFP 2014, EPTCS 153:100-126. DOI 10.4204/EPTCS.153.8, arXiv 1406.2061. (읽은 수준: abstract and introduction)
- [P15] Monad transformers and extensible effects (묶음)
  - **Monad Transformers and Modular Interpreters** `[abstract]`. Sheng Liang, Paul Hudak & Mark Jones, POPL 1995, pp. 333-343. DOI 10.1145/199448.199528.
  - **Extensible Effects: An Alternative to Monad Transformers** `[abstract]`. Oleg Kiselyov, Amr Sabry & Cameron Swords, Haskell 2013, pp. 59-70. DOI 10.1145/2503778.2503791.
  - **Freer Monads, More Extensible Effects** `[abstract]`. Oleg Kiselyov & Hiromi Ishii, Haskell 2015, pp. 94-105. DOI 10.1145/2804302.2804319.
  - **Data types a la carte** `[abstract]`. Wouter Swierstra, JFP 18(4):423-436, 2008. DOI 10.1017/S0956796808006758.
- [P16] Capabilities and capture checking in Scala (묶음)
  - **Capturing Types** `[abstract]`. Aleksander Boruch-Gruszecki, Martin Odersky, Edward Lee, Ondřej Lhoták & Jonathan Brachthäuser, ACM TOPLAS 45(4):1-52, 2023. DOI 10.1145/3618003.
  - Preprint line: **Scoped Capabilities for Polymorphic Effects** `[abstract and introduction]`, Odersky, Boruch-Gruszecki, Lee, Brachthäuser & Lhoták, arXiv 2207.03402, 2022.
  - **Safer Exceptions for Scala** `[abstract]`. Odersky et al., Scala Symposium 2021, pp. 1-11. DOI 10.1145/3486610.3486893.
  - **What's in the Box: Ergonomic and Expressive Capture Tracking over Generic Data Structures** `[full text, evaluation section]`. Yichen Xu, Oliver Bračevac, Cao Nguyen Pham & Martin Odersky, PACMPL 9(OOPSLA2):1726-1753, 2025. DOI 10.1145/3763112, arXiv 2509.07609.
  - **Effects as Capabilities** `[abstract]`. Brachthäuser, Schuster & Ostermann, PACMPL 4(OOPSLA):1-30, 2020. DOI 10.1145/3428194.
  - **Modal Effect Types** `[abstract]`. Tang, White, Dolan, Hillerström, Lindley & Lorenzen, PACMPL 9(OOPSLA1):1130-1157, 2025. DOI 10.1145/3720476.
- [P17] Retrofitting Effect Handlers onto OCaml. KC Sivaramakrishnan, Stephen Dolan, Leo White, Tom Kelly, Sadiq Jaffer & Anil Madhavapeddy, 2021. PLDI 2021, pp. 206-221. DOI 10.1145/3453483.3454039, arXiv 2104.00250. (읽은 수준: full text)
- [P18] Effect handlers on the JVM and for async (묶음)
  - **Effect Handlers for the Masses** `[abstract]`. Brachthäuser, Schuster & Ostermann, PACMPL 2(OOPSLA):1-27, 2018. DOI 10.1145/3276481.
  - **Structured Asynchrony with Algebraic Effects** `[abstract]`. Daan Leijen, TyDe 2017, pp. 16-29. DOI 10.1145/3122975.3122977.
  - **Asynchronous Effects** `[metadata]`. Danel Ahman & Matija Pretnar, PACMPL 5(POPL):1-28, 2021. DOI 10.1145/3434305, arXiv 2003.02110.
  - **Asynchronous Exceptions in Haskell** `[metadata]`. Marlow, Peyton Jones, Moran & Reppy, PLDI 2001, pp. 274-285. DOI 10.1145/378795.378858.
- [P19] A Design Space Exploration of Async/Await. Gavin Gray, Shriram Krishnamurthi & Will Crichton (Brown University), 2026. arXiv 2608.20677 (21 August 2026). Venue unverified; treat as a preprint. (읽은 수준: abstract, introduction and discussion)
- [P20] Understanding Concurrency Bugs in Real-World Programs with Kotlin Coroutines. Bob Brockbernd, Nikita Koval, Arie van Deursen & Burcu Kulahcioglu Ozkan, 2024. ECOOP 2024, LIPIcs vol. 313, article 8, pp. 8:1-8:20. DOI 10.4230/LIPIcs.ECOOP.2024.8 (from the paper itself). One author is at JetBrains. (읽은 수준: full text, partial)
- [P21] Understanding Real-World Concurrency Bugs in Go. Tengfei Tu, Xiaoyu Liu, Linhai Song & Yiying Zhang, 2019. ASPLOS 2019, pp. 865-878. DOI 10.1145/3297858.3304069. (읽은 수준: full text, partial)
- [P22] A Large Scale Study of Programming Languages and Code Quality in GitHub. Baishakhi Ray, Daryl Posnett, Vladimir Filkov & Premkumar Devanbu, 2014. FSE 2014, pp. 155-165. DOI 10.1145/2635868.2635922. Revised in CACM 60(10):91-100, 2017, DOI 10.1145/3126905, which its authors say supersedes the 2014 version. (읽은 수준: full text)
- [P23] On the Impact of Programming Languages on Code Quality: A Reproduction Study. Emery D. Berger, Celeste Hollenbeck, Petr Maj, Olga Vitek & Jan Vitek, 2019. ACM TOPLAS 41(4):1-24. DOI 10.1145/3340571, arXiv 1901.10220. 본문 수치는 arXiv v2(2019-04) 기준. (읽은 수준: full text)
- [P24] Rebuttal to Berger et al., TOPLAS 2019. Baishakhi Ray, Prem Devanbu & Vladimir Filkov, 2019. arXiv 1911.07393. Not peer reviewed. (읽은 수준: full text, opening sections)
- [P25] Applying Bayesian Analysis Guidelines to Empirical Software Engineering Data: The Case of Programming Languages and Code Quality. Carlo A. Furia, Richard Torkar & Robert Feldt, 2022. ACM TOSEM 31(3):1-38. DOI 10.1145/3490953, arXiv 2101.12591. (읽은 수준: full text, partial)
- [P26] A Comparative Study of Programming Languages in Rosetta Code. Sebastian Nanz & Carlo A. Furia, 2015. ICSE 2015, pp. 778-788. DOI 10.1109/ICSE.2015.90, arXiv 1409.0252. (읽은 수준: full text, partial)
- [P27] An Empirical Study on the Impact of Static Typing on Software Maintainability. Stefan Hanenberg, Sebastian Kleinschmager, Romain Robbes, Éric Tanter & Andreas Stefik, 2014 (online 2013). Empirical Software Engineering 19(5):1335-1382. DOI 10.1007/s10664-013-9289-1. (읽은 수준: full text)
- [P28] An Experiment about Static and Dynamic Type Systems: Doubts about the Positive Impact of Static Type Systems on Development Time. Stefan Hanenberg, 2010. OOPSLA 2010, pp. 22-35. DOI 10.1145/1869459.1869462. (읽은 수준: abstract)
- [P29] To Type or Not to Type: Quantifying Detectable Bugs in JavaScript. Zheng Gao, Christian Bird & Earl T. Barr, 2017. ICSE 2017, pp. 758-769. DOI 10.1109/ICSE.2017.75. (읽은 수준: full text)
- [P30] A Controlled Experiment to Assess the Benefits of Procedure Argument Type Checking. Lutz Prechelt & Walter F. Tichy, 1998. IEEE TSE 24(4):302-312. DOI 10.1109/32.677186. (읽은 수준: abstract)
- [P31] Imperative versus Declarative Collection Processing: An RCT on the Understandability of Traditional Loops versus the Stream API in Java. Nils Mehlhorn & Stefan Hanenberg, 2022. ICSE 2022, pp. 1157-1168. DOI 10.1145/3510003.3519016. (읽은 수준: abstract)
- [P32] An Empirical Study on the Impact of C++ Lambdas and Programmer Experience. Phillip Merlin Uesbeck, Andreas Stefik, Stefan Hanenberg, Jan Pedersen & Patrick Daleiden, 2016. ICSE 2016, pp. 760-771. DOI 10.1145/2884781.2884849. (읽은 수준: abstract)
- [P33] Comparing the Understandability of Iteration Mechanisms over Collections in Java. Bogumiła Hnatkowska & Bartosz Krych, 2023. Foundations of Computing and Decision Sciences 48(1):19-37. DOI 10.2478/fcds-2023-0002. (읽은 수준: abstract)
- [P34] Does the Introduction of Lambda Expressions Improve the Comprehension of Java Programs?. Walter Lucas, Rodrigo Bonifácio, Edna Dias Canedo, Diego Marcílio & Fernanda Lima, 2019. SBES 2019, pp. 187-196. DOI 10.1145/3350768.3350791. (읽은 수준: abstract)
- [P35] Adoption: lambdas, streams and Optional in Java (묶음)
  - **Understanding the Use of Lambda Expressions in Java** `[full text, partial]`. Davood Mazinanian, Ameya Ketkar, Nikolaos Tsantalis & Danny Dig, PACMPL 1(OOPSLA), article 85, 2017. DOI 10.1145/3133909.
  - **A Study on the Current Status of Functional Idioms in Java** `[full text, partial]`. Hiroto Tanaka, Shinsuke Matsumoto & Shinji Kusumoto, IEICE Trans. Inf. & Syst. E102.D(12):2414-2422, 2019. DOI 10.1587/transinf.2019MPP0002.
  - **An Empirical Study on the Use and Misuse of Java 8 Streams** `[abstract]`. Raffi Khatchadourian, Yiming Tang, Mehdi Bagherzadeh & Baishakhi Ray, FASE 2020, LNCS, pp. 97-118. DOI 10.1007/978-3-030-45234-6_5.
- [P36] JEDI: Java Evaluation of Declarative and Imperative Queries. Filippo Schiavio & Walter Binder, 2026. ICSE 2026, pp. 1545-1557. DOI 10.1145/3744916.3773165, arXiv 2605.23543. (읽은 수준: full text, partial)
- [P37] Profiling and Optimizing Java Streams. Eduardo Rosales, Matteo Basso, Andrea Rosà & Walter Binder, 2023. The Art, Science, and Engineering of Programming 7(3), article 10. DOI 10.22152/programming-journal.org/2023/7/10, arXiv 2302.10006. (읽은 수준: abstract)
- [P38] Combining Functional and Imperative Programming for Multicore Software: An Empirical Study Evaluating Scala and Java. Victor Pankratius, Felix Schmidt & Gilda Garretón, 2012. ICSE 2012, pp. 123-133. DOI 10.1109/ICSE.2012.6227200. (읽은 수준: abstract)
- [P39] On the Bug-proneness of Structures Inspired by Functional Programming in JavaScript Projects. Fernando Alves, Delano Oliveira, Fernanda Madeiral & Fernando Castor, 2022. arXiv 2206.08849. Peer-reviewed venue unverified. (읽은 수준: full text, partial)
- [P40] The Impact of Mutability on Cyclomatic Complexity in Java. Marat Bagaev, Alisa Khabibrakhmanova, Georgy Sabaev & Yegor Bugayenko, 2024. arXiv 2410.10425. Preprint. (읽은 수준: full text)
- [P41] Glacier: Transitive Class Immutability for Java. Michael Coblenz, Whitney Nelson, Jonathan Aldrich, Brad Myers & Joshua Sunshine, 2017. ICSE 2017, pp. 496-506. DOI 10.1109/ICSE.2017.52. (읽은 수준: abstract)
- [P42] Quantifying and Explaining Immutability in Scala. Philipp Haller & Ludvig Axelsson, 2017. PLACES 2017, EPTCS 246:21-27. DOI 10.4204/EPTCS.246.5. (읽은 수준: full text)
- [P43] Simple Testing Can Prevent Most Critical Failures: An Analysis of Production Failures in Distributed Data-Intensive Systems. Ding Yuan, Yu Luo, Xin Zhuang, Guilherme Renna Rodrigues, Xu Zhao, Yongle Zhang, Pranay U. Jain & Michael Stumm (University of Toronto), 2014. 11th USENIX OSDI, starting p. 249. No DOI. https://www.usenix.org/conference/osdi14/technical-sessions/presentation/yuan (읽은 수준: full text)
- [P44] Exceptional Situations and Program Reliability. Westley Weimer & George C. Necula, 2008. ACM TOPLAS 30(2), article 8, 51 pages. DOI 10.1145/1330017.1330019. Earlier: "Finding and preventing run-time error handling mistakes", OOPSLA 2004, pp. 419-431, DOI 10.1145/1028976.1029011 `[abstract]`. (읽은 수준: full text, partial)
- [P45] Studying the Relationship between Exception Handling Practices and Post-release Defects. Guilherme B. de Pádua & Weiyi Shang, 2018. MSR 2018, pp. 564-575. DOI 10.1145/3196398.3196435. (읽은 수준: abstract)
- [P46] Analysis of Exception Handling Patterns in Java Projects. Suman Nakshatri, Maithri Hegde & Sahithi Thandra, 2016. MSR 2016, pp. 500-503. DOI 10.1145/2901739.2903499. (읽은 수준: abstract)
- [P47] QuickCheck: A Lightweight Tool for Random Testing of Haskell Programs. Koen Claessen & John Hughes, 2000. ICFP 2000, pp. 268-279. DOI 10.1145/351240.351266. (읽은 수준: full text, partial)
- [P48] Property-Based Testing in Practice. Harrison Goldstein, Joseph W. Cutler, Daniel Dickstein, Benjamin C. Pierce & Andrew Head, 2024. ICSE 2024, pp. 1-13. DOI 10.1145/3597503.3639581. (읽은 수준: full text)
- [P49] An Empirical Evaluation of Property-Based Testing in Python. Savitha Ravi & Michael Coblenz, 2025. PACMPL 9(OOPSLA2):3897-3923, article 412. DOI 10.1145/3764068. (읽은 수준: full text, partial)
- [P50] Property-based Testing in Python: Empirical Insights. Isadora de Oliveira, Arthur Lisboa Corgozinho, Henrique Rocha & Marco Tulio Valente. Empirical Software Engineering 32(1), online 24 August 2026. DOI 10.1007/s10664-026-10953-w. (읽은 수준: abstract)
- [P51] Using Lightweight Formal Methods to Validate a Key-Value Storage Node in Amazon S3. James Bornholt, Rajeev Joshi, Vytautas Astrauskas, Brendan Cully, Bernhard Kragl, Seth Markle, Kyle Sauri, Drew Schleit, Grant Slatton, Serdar Tasiran, Jacob Van Geffen & Andrew Warfield, 2021. SOSP 2021, pp. 836-850. DOI 10.1145/3477132.3483540. (읽은 수준: full text, partial)

### 커뮤니티
본문에 링크를 함께 적었다. 전체 목록과 점수, 확인 경로 꼬리표는 `research/community.md`.

---

## 8. 리서치 한계

- **찾지 못한 것:** 도입 전후를 비교한 백엔드 수치(결함률·생산성) / effect system(ZIO·Cats Effect·Effect)을 도입했다가 걷어낸 백엔드 팀의 상세한 1차 회고 / Arrow를 운영하다 되돌린 팀, Spring+Arrow 장기 운영 후기 / ZIO·Effect-TS·Cats Effect 실증 연구 / 불변성이 결함에 주는 영향을 직접 잰 연구 / `Optional`이 null 오류를 줄이는지에 대한 연구 / JVM 백엔드의 속성 기반 테스트 성과 수치 / Vavr·kotlinx 영속 컬렉션과 java.util의 믿을 만한 최신 비교. 찾지 못했다는 것이 없다는 증명은 아니다.
- **인쇄 전 풀어야 할 미확인 항목:** Movio·Insider(원문 미확인, 의역) / Bagwell의 연도·보고서 번호 / Minsky CACM 2011의 "illegal states" 문구(블로그 출처는 확인됨) / Uesbeck 참가자 수 / Mehlhorn & Hanenberg의 η²=.695와 178% / Awkward Squad의 DOI / P19·P39의 학회 / Nystrom 에세이의 URL·연도.
- **실행하지 않은 것:** Spring에서 `Either.Left` 반환 시 커밋(소스 확인만) / Cats Effect·Kyo·Ox·jqwik·Kotest runner·ZIO Test·Spring 코드 / sbt·scala-cli 빌드.
- **확인하지 못한 것:** Kotlin `copy` 가시성 기본값 전환 시점 / ZIO 3 계획(산출물·발표가 없다는 것까지만).
- **전문을 못 읽은 논문(초록만):** P28, P30, P31, P32, P33, P34, P38, P41, P45, P46, P35의 스트림 연구. 그 밖에 본문에 "초록만"·"서지만"으로 적은 것.
- **편향:** Effect 사용자·성능 자료는 대부분 Effect 팀이나 파트너 / ZIO 대 Loom 자료는 2022년에 몰림 / HN의 Effect 4.0 스레드는 출시 직후 반응 / r/scala 이탈 담론은 목소리 큰 쪽이 과대표집.
- **접근 실패:** Movio(TLS), Insider(403), reddit.com(403, 이후 PullPush 429로 r/typescript 1r7ez65·1fmx9mb·1f44lap와 r/scala 1szpcsc는 제목만), Discord·Kotlin Slack 원문·X. Exa 검색은 API 키 오류. 한국어 커뮤니티는 방침상 제외.
- 실패한 리서처는 없다(web·papers·community 모두 수신).

---

## 신선도 원장

공통: 검색·확인 시점 2026-12-31.

### 웹
- [W1] JEP 543 — Structured Concurrency — OpenJDK, JDK 28 대상 (2026-12 기준)
- [W2] JEP 444 — Virtual Threads — Ron Pressler, Alan Bateman (JDK 21, 2023)
- [W3] What's new in Kotlin 2.5.0 / 2.4.0 — JetBrains, 2.5.0은 2026-12-02
- [W4] Arrow — Working with typed errors, 릴리스 글 — Arrow 팀, 2026-10-25 / 2026-12-16 / 학습 문서는 아직 context parameters를 미래 기능처럼 쓴 대목이 있다. 릴리스 글이 최신이다.
- [W5] KEEP-0127 — `kotlin.Result` — Kotlin 팀 (설계 문서, 1.5에서 반환형 제한 해제 추기)
- [W6] KEEP-0441 — Rich Errors: Motivation and Rationale — Michail Zarečenskij, Roman Venediktov. 상태 "Design review" / 2.5.0 문서와 2026-08 로드맵에 정식 출시 언급이 없다. 본문에서 쓸 수 있는 기능처럼 쓰면 안 된다.
- [W7] Vavr 1.0.0 / 1.1.0 릴리스 노트 — Vavr 팀, 2026-02-09 / 2026-10-10
- [W8] Railway Oriented Programming — Scott Wlaschin (원 글 2013)
- [W9] Against Railway-Oriented Programming (when used thoughtlessly) — Scott Wlaschin, 2019-12-20
- [W10] Designing with types: Making illegal states unrepresentable / Domain Modeling Made Functional — Scott Wlaschin (글 2013, 책 2018 Pragmatic Bookshelf)
- [W11] Effective ML Revisited — Yaron Minsky, Jane Street, 2011-03-09
- [W12] Parse, don't validate — Alexis King, 2019-11-05
- [W13] Names are not type safety — Alexis King, 2020-11-01
- [W14] Data Oriented Programming in Java — Brian Goetz (Java Language Architect), 2022-06-20 / 2022년 글이라 패턴 매칭 일부가 당시 preview였다. 구버전 정보일 수 있음
- [W15] Functional Core, Imperative Shell / Boundaries — Gary Bernhardt, 2012-07-12 / SCNA 2012
- [W16] Dependency rejection / Impureim sandwich — Mark Seemann, 2017-02-02 / 2020-03-02 (추기 2025-01-18)
- [W17] Functional Event Sourcing Decider — Jérémie Chassaing, 2021-12-17
- [W18] Kotlin and Exceptions — Roman Elizarov, 2020-06-10
- [W19] Kotlin docs — coroutine cancellation — JetBrains (2026-12-31 확인)
- [W20] Spring Framework — Rolling Back a Declarative Transaction — Spring 팀 (2026-12-31 확인, 7.1.x)
- [W21] Why Spring Data JDBC? — Spring 팀, 4.2.1 문서
- [W22] Hibernate ORM User Guide — 엔티티 요건 — Hibernate 팀, 7.1 문서
- [W23] Exposed — Transactions — JetBrains (2026-12-31 확인)
- [W24] kotlinx.collections.immutable — JetBrains, 0.5.2 (2026-08-28)
- [W25] Optimizing Hash-Array Mapped Tries for Fast and Lean Immutable JVM Collections — Adrian Colyer, 2015-11-27 / 2015년 수치. 구버전 정보일 수 있음. "불변이 HashMap보다 몇 배 느리다"의 근거로 쓰면 안 된다.
- [W26] 속성 기반 테스트로 과거 버그 재현 (OpenHands) — enyst, 2026-11-05
- [W27] jqwik — Anti-AI Usage Clause — jqwik 팀, 1.10.1 릴리스 2026-05-29
- [W28] Arrow: Error handling without flatMap — Ivan "CLOVIS" Canet, 2026-05-04
- [W29] ZIO 공식 문서 — ZIO 팀, 2.x (2026-12-31 확인)
- [W30] Effect 4.0 발표 — Sebastian Lorenz, 2026-09-30
- [W31] Why Effect? — Effect 팀 (2026-12-31 확인)
- [W32] Effect와 ZIO의 관계 — ZIO 팀 (2026-12-31 확인) / John A. De Goes, 2026-06-30 / Effect 팀
- [W33] Impact of Loom on "functional effects" — John De Goes(jdegoes, 2022-07-13), tarsa(2022-07-14), Adam Warski(adamw, 2022-07-17) 외 / 2022년 토론으로 JDK 21 이전이다. 구버전 정보일 수 있음
- [W34] Implementing Raft using Project Loom — Adam Warski (SoftwareMill), 2022-08-30 / 2022년, 당시 Loom은 preview. 구버전 정보일 수 있음
- [W35] Effect 프로덕션 사용자 — Effect 팀, 2024-11 ~ 2026-08
- [W36] Why We Love Functional Programming but Don't Use Effect-TS — Nathan Leung, Harbor, 2025-11-24 / Effect 자체를 도입했다가 걷어낸 사례가 **아니다**
- [W37] Myths about Effect — Effect 팀 (2026-12-31 확인)
- [W38] Ox — direct style — SoftwareMill, 1.1.3 (2026-12-14)
- [W39] Kyo — Flavio Brasil 외, 1.0.0-RC7 (2026-09-28)
- [W40] Scala 3 Capture Checking (Caprese) — Scala 팀 (3.10.1 문서)
- [W41] 대수적 효과 — OCaml 5, Koka — OCaml 5.4 매뉴얼 (handler는 5.0 도입, deep handler 문법은 5.3) / Daan Leijen
- [W42] Unison — Abilities for the monadically inclined — Unison 팀 (2026-12-31 확인)
- [W43] Nubank — Clojure와 Datomic — Edward Wible (CTO), 2020-07-23
- [W44] Yammer — Scala에서 Java로 (되돌린 사례) — Coda Hale, 2011-11 / 해명 2011-11-29. 게시자는 Stephen Colebourne (Scala 비판자) / 2011년 자료. 구버전 정보일 수 있음
- [W45] Allegro — From Java to Kotlin and Back Again (되돌린 사례) — Bartosz Walacik, 2018-05-23 / 2018년 자료. 구버전 정보일 수 있음
- [W46] Cats Effect → ZIO 이전을 중단한 사례 — Robin Kåveland, 2024-05-16
- [W47] Tevm — Effect를 뺐다가 다시 넣음 — 관리자 roninjin10, 2026-05-21 / 2026-11-27
- [W48] Katanox — Arrow로 에러를 타입으로 — George Popides, 2023-05-11

### 논문
- [P1] Can Programming Be Liberated from the von Neumann Style? A Functional Style and Its Algebra of Programs — 1978
- [P2] Why Functional Programming Matters — 1989
- [P3] Fundamental Concepts in Programming Languages — 1967
- [P4] Notions of Computation and Monads — 1991
- [P5] Monads for Functional Programming; Comprehending Monads; The Essence of Functional Programming — 묶음, 1990~1995
- [P6] Tackling the Awkward Squad: monadic input/output, concurrency, exceptions, and foreign-language calls in Haskell — 2000 / 개정본 2010-04-07
- [P7] Applicative Programming with Effects — 2008
- [P8] Persistent data structures — 묶음, 1989~2015 (Bagwell은 연도 미확인)
- [P9] There is no Fork: an Abstraction for Efficient, Concurrent, and Concise Data Access — 2014
- [P10] Out of the Tar Pit — 2006
- [P11] Practitioner and industrial accounts — 묶음, 1980~2015
- [P12] How Statically-Typed Functional Programmers Write Code — 2021
- [P13] Polymorphic effect systems, algebraic effects and handlers — 묶음, 1988~2015
- [P14] Koka: Programming with Row Polymorphic Effect Types — 2014
- [P15] Monad transformers and extensible effects — 묶음, 1995~2015
- [P16] Capabilities and capture checking in Scala — 묶음, 2020~2025
- [P17] Retrofitting Effect Handlers onto OCaml — 2021
- [P18] Effect handlers on the JVM and for async — 묶음, 2001~2021
- [P19] A Design Space Exploration of Async/Await — 2026 / 프리프린트 2026-08-21
- [P20] Understanding Concurrency Bugs in Real-World Programs with Kotlin Coroutines — 2024
- [P21] Understanding Real-World Concurrency Bugs in Go — 2019
- [P22] A Large Scale Study of Programming Languages and Code Quality in GitHub — 2014 / CACM 2017 개정판이 대체
- [P23] On the Impact of Programming Languages on Code Quality: A Reproduction Study — 2019
- [P24] Rebuttal to Berger et al., TOPLAS 2019 — 2019 / 동료 심사 없음
- [P25] Applying Bayesian Analysis Guidelines to Empirical Software Engineering Data: The Case of Programming Languages and Code Quality — 2022
- [P26] A Comparative Study of Programming Languages in Rosetta Code — 2015
- [P27] An Empirical Study on the Impact of Static Typing on Software Maintainability — 2014
- [P28] An Experiment about Static and Dynamic Type Systems: Doubts about the Positive Impact of Static Type Systems on Development Time — 2010
- [P29] To Type or Not to Type: Quantifying Detectable Bugs in JavaScript — 2017 / 2016-17년 도구, 현재의 strict TypeScript 이전
- [P30] A Controlled Experiment to Assess the Benefits of Procedure Argument Type Checking — 1998
- [P31] Imperative versus Declarative Collection Processing: An RCT on the Understandability of Traditional Loops versus the Stream API in Java — 2022
- [P32] An Empirical Study on the Impact of C++ Lambdas and Programmer Experience — 2016
- [P33] Comparing the Understandability of Iteration Mechanisms over Collections in Java — 2023
- [P34] Does the Introduction of Lambda Expressions Improve the Comprehension of Java Programs? — 2019
- [P35] Adoption: lambdas, streams and Optional in Java — 묶음, 2017~2020
- [P36] JEDI: Java Evaluation of Declarative and Imperative Queries — 2026
- [P37] Profiling and Optimizing Java Streams — 2023
- [P38] Combining Functional and Imperative Programming for Multicore Software: An Empirical Study Evaluating Scala and Java — 2012 / 2012년 도구
- [P39] On the Bug-proneness of Structures Inspired by Functional Programming in JavaScript Projects — 2022 / 심사 학회 미확인
- [P40] The Impact of Mutability on Cyclomatic Complexity in Java — 2024 / 프리프린트
- [P41] Glacier: Transitive Class Immutability for Java — 2017
- [P42] Quantifying and Explaining Immutability in Scala — 2017
- [P43] Simple Testing Can Prevent Most Critical Failures: An Analysis of Production Failures in Distributed Data-Intensive Systems — 2014 / 2010-2014년 시스템
- [P44] Exceptional Situations and Program Reliability — 2008 / Java 7 이전
- [P45] Studying the Relationship between Exception Handling Practices and Post-release Defects — 2018
- [P46] Analysis of Exception Handling Patterns in Java Projects — 2016
- [P47] QuickCheck: A Lightweight Tool for Random Testing of Haskell Programs — 2000
- [P48] Property-Based Testing in Practice — 2024
- [P49] An Empirical Evaluation of Property-Based Testing in Python — 2025
- [P50] Property-based Testing in Python: Empirical Insights — 2026 / 온라인 2026-08-24
- [P51] Using Lightweight Formal Methods to Validate a Key-Value Storage Node in Amazon S3 — 2021

### 커뮤니티
- Spring 이슈 #36128(2026-01-11 등록, 2026-10-23 닫힘)·#35441(open)·#27323(2021): 상태는 2026-12-31 기준
- HN Effect 4.0 스레드 https://news.ycombinator.com/item?id=49925812 : 2026-10-01, 출시 직후 반응
- Loom 토론(Discourse 2022-07, Reddit 2022-01, GitHub 2024-01): 대부분 JDK 21 이전. pinning 등 재확인 필요
- r/scala 이탈 스레드(1url3kk): 2026-07 / r/scala IO 대 Future(1vobr50): 2026-08 / Scala 채용(1sadzk2): 2026-04
- r/Kotlin·r/java 인용: 2019-02 ~ 2026-03, 각 항목에 날짜 표기. PullPush 아카이브 사본
