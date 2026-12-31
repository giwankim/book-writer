# 커뮤니티 리서치: Functional programming for backend engineers

- 장르 tech-book / 책 언어 en / 검색 시점 2026-12-31
- **이 파일의 모든 주장은 커뮤니티 의견이며 검증이 필요하다.** 수치(성능, 다운로드, 팀 규모)는 발언자의 주장일 뿐이다. 책에 사실로 쓰려면 1차 자료로 확인한다.
- **인용 표기:** `>` 블록은 원문 그대로다(`[…]`는 생략). 원문을 직접 보지 못한 것은 "의역"으로 적었다.
- **출처 경로 꼬리표:** `[HN]` HN Algolia API로 확인 / `[GH]` GitHub API로 확인 / `[Discourse]` `[Lobsters]` `[SO]` 각 사이트 API로 확인 / `[blog]` 원문 페이지로 확인 / `[Reddit*]` reddit.com이 자동 접근을 403으로 막아 **PullPush 아카이브 사본**으로 확인. 삭제·수정 여부는 모르며, 점수는 아카이브 시점 값이다. 출간 전에 링크를 브라우저로 한 번 열어 볼 것.

---

## 반복되는 고통·질문 (챕터 오프닝 소재)

### 패턴 1: `Left`를 돌려줬는데 트랜잭션이 커밋된다
이번 조사에서 가장 책에 쓸 만한 소재. Java+Vavr, Kotlin+Arrow, Kotlin `Result`, TypeScript+neverthrow에서 **서로 모르는 네 사람이 같은 벽에 부딪혔다.** 프레임워크의 롤백 신호는 예외인데, 오류를 값으로 바꾸면 그 신호가 사라진다.

- [GH] Spring Framework #36128, emedina, 2026-01-11 — https://github.com/spring-projects/spring-framework/issues/36128 (코드 주석)
  > // Returns Either.Left(InsufficientFunds) → transaction COMMITS (unexpected!)
- [SO] 2021-07, 점수 1, 중복으로 닫힘 — https://stackoverflow.com/questions/68391764/rollback-spring-transaction-on-return-value
  > Obviously now we get a problem with Spring declarative transaction management which relies on my code to throw exceptions if something went wrong so it can rollback the transaction.
- [blog] Harbor(의료 임상 SaaS), Drizzle ORM + neverthrow, 2025-11-24 — https://runharbor.com/blog/2025-11-24-why-we-dont-use-effect-ts (코드 주석)
  > // We *need* to `throw` here to trigger a rollback.
- [GH] Spring #27323, Kotlin `Result` 지원 요청(2021) — https://github.com/spring-projects/spring-framework/issues/27323
  - 메인테이너 sdeleuze, 2021-12-17 — https://github.com/spring-projects/spring-framework/issues/27323#issuecomment-996565999
    > I think `Result` is not popular enough to integrate such support in Spring Framework.
- **Spring의 현재 상태(2026-12-31 이슈 기준):** Vavr `Try`만 특별 취급한다. `Either` 요청(#36128)은 2026-10-23 not planned로 닫혔고, 범용 확장점 요청 #35441 "Pluggable Functional Transaction Management"로 합쳐졌다. #35441은 아직 open — https://github.com/spring-projects/spring-framework/issues/35441
- **`Try`도 반환해야만 동작한다.** 메서드가 `void`면 Spring이 볼 것이 없다. jhoeller, 2023-12-20 [GH] — https://github.com/spring-projects/spring-framework/issues/31285#issuecomment-1864038721
  > All that Spring does is to detect a **returned** `Try` instance in order to add a transaction-driven `onFailure` block that marks the transaction as rollback-only when a Vavr failure is present.
- 의역(원문 페이지 429로 미확인): Kotlin Slack의 Arrow 채널에서 Raise DSL + JPA 사용자에게, JPA 예외를 트랜잭션 안에서 잡아 `Either`/`Raise`로 바꾸면 롤백 판단이 어긋날 수 있다는 경고가 있었다 — https://slack-chats.kotlinlang.org/t/23182465/i-m-using-the-raise-dsl-in-a-spring-project-in-conjunction-w
- **실무 해법 두 가지** [SO] — https://stackoverflow.com/questions/67299007/kotlins-arrow-eitherexception-x-and-transactions (위 질문의 중복 원본)
  - Bastian Stein(6점, https://stackoverflow.com/a/67332745): `TransactionTemplate`으로 감싸고 `Left`면 `setRollbackOnly()`. 단서도 달았다:
    > Now this is naive, in that it treats any left value as requiring a rollback.
  - nomisRev(5점, https://stackoverflow.com/a/67299541): `Left`를 전용 예외로 감싸 던졌다가 트랜잭션 바깥에서 되돌리는 래퍼. `@Transactional`의 예외 모델을 유지한다.
    > Spring uses exceptions to model trigger rollbacks, so in that case you need to abide by Spring's mechanisms.
- 커뮤니티가 공유하는 진단: 순수 코어는 값으로 실패를 표현하고, 트랜잭션 경계에서 한 번 `throw` 또는 `setRollbackOnly`로 번역한다. **정확한 동작은 Spring 공식 문서로 확인 필요.**

### 패턴 2: "monad"에서 멈춘다 — 용어와 쓸모가 연결되지 않는다
- [Reddit*] r/Kotlin, Kerbobotat, 2019-02-11 (5점) — https://www.reddit.com/r/Kotlin/comments/ap5hnq/from_imperative_to_functional_programming_using/eg6ou91/
  > It frustrates me that I cannot seem to grok Functional Programming. I can follow along with the process, but I genuinely cannot understand why it's more beneficial for software development.
- [Reddit*] r/scala, uno_in_particolare, 2026-08-15 (7점) — https://www.reddit.com/r/scala/comments/1vobr50/why_do_you_prefer_io_over_future/p3ohita/
  > This isn't my personal opinion, I actually find ZIO really nice - but in my experience, monads in general have always been a MASSIVE pain point for most engineers in the multiple companies I've worked with using scala.
- [HN] davidee, 2026-01-22, 결국 넘어선 사람의 회고 — https://news.ycombinator.com/item?id=46719398
  > Weeks of banging my head around abstractions I didn't yet understand, or immutability-first approaches that were different from my (limited) python experience had me terrified. It eventually clicked.
- [Reddit*] r/scala, assassinoverlord123, 2025-08-16 — https://www.reddit.com/r/scala/comments/1mrc84p/should_it_be_that_hard_am_i_missing_something/n8xxiwy/
  > My biggest complaint is that the docs for the pure FP stuff lack real world design and doesn’t really go beyond hello world.
- 추정 원인: 이론부터 가르치고, 백엔드 독자가 이미 아는 문제(부분 실패, 재시도, 검증)와 잇지 않는다. "hello world 다음이 없다"는 불만은 이 책이 메울 자리다.

### 패턴 3: 어려운 것은 새로 배우기가 아니라 잊기다 (변이 없이 어떻게?)
- [Reddit*] r/functionalprogramming, whycantifeelmyhands, 2020-10-29 — https://www.reddit.com/r/functionalprogramming/comments/jhr6ny/right_fp_language_for_me_f_vs_clojure_vs_haskell/gadyqis/
  > That extreme pain is, I believe, normally around bending your mind to using higher order functions and doing transformations without mutation.
- [Reddit*] r/functionalprogramming, ScientificBeastMode, 2020-07-23 — https://www.reddit.com/r/functionalprogramming/comments/hvamb6/elm_might_be_the_easiest_way_to_get_introduced_to/fyvwt9m/
  > FP can be a huge learning curve, but perhaps the biggest part of that curve for me was “unlearning” a lot of things I took for granted with imperative/OO programming.
- 반대편의 고통, 곧 변이가 있어서 힘든 쪽: [HN] zeroc8, 2025-10-06 — https://news.ycombinator.com/item?id=45488831
  > I'm working on a project now where I always need to dig deep to find out if something has been mutated or not. Yes, there are records and we are now getting into data oriented programming. But older codebases are really hard to read.

### 패턴 4: 스택 트레이스가 읽히지 않는다
- [HN] cbeach, Scala 10년 운영 경험, 2024-05-22 — https://news.ycombinator.com/item?id=40447303
  > too many of my stack traces contain deeply nested calls to anonymous functions, and the semantics of the original program are almost completely buried in noise. […] When debugging, I miss the simplicity of stack-friendly imperative code.
- [HN] vips7L, Rx 경험자가 Effect 스레드에서, 2026-10-02 — https://news.ycombinator.com/item?id=49937560
  > Rx anything is an absolute nope for me after living in Rx hell for several years. It ruins error handling and stack traces and everything becomes an observable callback
- [HN] kiliancs, Effect 옹호자도 인정, 2026-10-03 — https://news.ycombinator.com/item?id=49944601 (브레이크포인트 디버깅에 대해)
  > This is a pain point for sure. For me, the tradeoff is clearly positive […] but it is still very unfortunate.
- 반론: 순수 함수는 디버깅이 가장 쉽다. [HN] Slackwise, 2020-12-16 — https://news.ycombinator.com/item?id=25448785
  > I can very honestly say pure functions are the easiest thing to debug and test: Inputs, outputs. Trivial for unit testing.
- 읽는 법: 두 말은 충돌하지 않는다. 한쪽은 **순수 함수**, 다른 쪽은 **JVM 위의 콤비네이터/런타임 프레임워크**를 말한다. 책에서 이 구분을 분명히 할 것.

### 패턴 5: 도입한 사람은 떠나고, 팀은 해독하지 못한다
- [Reddit*] r/Kotlin, Determinant, 2019-02-11 (31점, 스레드 최고점) — https://www.reddit.com/r/Kotlin/comments/ap5hnq/from_imperative_to_functional_programming_using/eg622t5/
  > I also asked a functional programmer to explain code that he wrote 6 months earlier and he really struggled to understand his own code because of the complexity of the functional abstractions.
- [Reddit*] r/Kotlin, Plippe, 2022-01-31 — https://www.reddit.com/r/Kotlin/comments/sgambg/how_to_learn_kotlin_and_functional_programming/huz4n9o/
  > You should be able to understand the reader monad, it isn't hard, but selling it to your team is the challenge.
- [Reddit*] r/Kotlin, bedobi(Arrow 지지자), 2021-12-06 (17점) — https://www.reddit.com/r/Kotlin/comments/ra1v3q/functional_programming_in_kotlin_exploring_arrow/hnfrjsg/
  > Arrow content will be predictably downvoted by people who prefer to write Java, just using Kotlin, but don't let that discourage you

### 패턴 6: Kotlin의 오류 처리에는 합의가 없다
- [Reddit*] r/Kotlin, ragnese, 2022-04-22 (138점, 이번 수집 중 최고점) — https://www.reddit.com/r/Kotlin/comments/u9am18/why_no_one_recommends_the_use_of_the_standard/i5qliee/
  > Frankly, it's because Kotlin, itself, doesn't know how it wants to do error handling. It sends mixed messages.
- [HN] clumsysmurf, 2026-05-08, 다섯 가지 방법을 나열한 뒤 — https://news.ycombinator.com/item?id=48063433
  > Right now, I am going the Sealed Class interface route, but its such a verbose pain in the ass
- [HN] rileymichael, `kotlin.Result`의 한계, 2025-10-31 — https://news.ycombinator.com/item?id=45776318
  > `kotlin.Result` constraining your error type to `Throwable` is a real headache as it forces you to still model your domain logic via exceptions.
- [Reddit*] r/Kotlin, chantryc, 2025-09-04 (25점), 코루틴 취소 함정 — https://www.reddit.com/r/Kotlin/comments/1n825yj/better_ways_to_handle_exceptions_in_kotlin/ncbugh6/
  > The problem with runCatching is it catches all exceptions including ones that shouldn’t be caught (and not handled) like interrupt and cancellation exception. […] Arrow’s Either.catch handles this gracefully and rethrows for such cases.

---

## 실무 휴리스틱

### 1. 예상한 실패는 값, 예상 못한 실패는 예외
- [HN] oftenwrong, 2021-08-30 — https://news.ycombinator.com/item?id=28358615
  > I would say that error values are good for when a caller should explicitly handle that case, and that exceptions are good for errors that a caller should not be expected to handle explicitly.
- [HN] Tainnor, Kotlin 철학 요약, 2025-07-02 — https://news.ycombinator.com/item?id=44450144
  > use values for expected and recoverable errors, runtime exceptions for unexpected and unrecoverable conditions
- 동조: thinkharderdev(https://news.ycombinator.com/item?id=45771859), ragnese(위 u9am18). Either 찬반 양쪽이 가장 자주 만나는 지점.

### 2. 모든 I/O를 `Try`로 감싸지 말 것 (Vavr를 끝까지 밀어 본 사람의 후회)
- [Reddit*] r/java, bowbahdoe, 2022-10-22 (18점) — https://www.reddit.com/r/java/comments/ya6kck/favorite_hidden_gem_library/itark09/
  > What this led to was a lot of Try<Option<T>> - look something up, maybe it wasn't there. So code gets tortured in a few ways.
  > Java does not have this and when your entire program now needs to deal with map/flatmap as the way to interact with every result of every api it is painful.
  > I really wish I knew it was okay to have a simple .orElse(null) for local code paths.
- 단, 같은 사람이 "in general I do like vavr"라고 덧붙였다. 버린 것은 라이브러리가 아니라 교조다. ("this"는 do-notation을 가리킨다.)

### 3. use case의 결과를 sealed type으로
- [Reddit*] r/java, _marF, 2026-03-19 — https://www.reddit.com/r/java/comments/1rxs5iv/algebraic_types_in_java/obawr7w/ (`OrderResult permits OrderPlaced, PaymentDeclined, InventoryInsufficient` 예제)
  > the sealed interface + record combination really shines when you stop using it for shapes and start using it for domain events and command results.
- [HN] Hackbraten, 2025-07-24 — https://news.ycombinator.com/item?id=44673825
  > For anyone who dislikes checked exceptions due to how clunky they feel: modern Java allows you to construct custom Result-like types using sealed interfaces.
- [Reddit*] r/java, OwnBreakfast1114, 핀테크·Spring Boot+jOOQ, 2026-03-14 — https://www.reddit.com/r/java/comments/1rsgxrd/jep_draft_enhanced_local_variable_declarations/oab8ts2/
  > You've never used a type field in a physical db schema with two different styles of objects in it? You clearly have more discipline than we do, but that's also an obvious case for converting your db object into a sealed hierarchy in the domain layer.
  - 같은 스레드의 반대 의견(위 댓글이 재인용, CRUD에서는 쓸 일이 없다):
    > since then i had to write exactly 1 switch statement. In normal CRUD this just basically never happens

### 4. 순수 FP가 아니라 "불변 + 무상태 + 약간의 map"부터
- [Reddit*] r/java, edmguru, 2021-06-20 (15점) — https://www.reddit.com/r/java/comments/o3g9bg/do_you_use_functional_programming_with_spring_boot/h2cs9rn/
  > I don’t go for pure functional but a mix and I feel that’s the best of both worlds because designing business software with pure functional is just a recipe for disaster I feel. Make your code/classes as stateless as possible. Code everything to be immutable.
- [Reddit*] 같은 스레드, Droid2Win (38점) — https://www.reddit.com/r/java/comments/o3g9bg/do_you_use_functional_programming_with_spring_boot/h2btxei/
  > Springs OOP style autowiring and functional style business logic can absolutely be used side by side and work well together.

### 5. 이펙트 시스템은 옹호자(champion)와 그만한 복잡도가 있을 때만
- [HN] epolanski, Effect 5년 이상 사용자이자 옹호자, 2026-06-30 — https://news.ycombinator.com/item?id=48733115
  > I wouldn't personally recommend effect without a solid champion in the team and without having the complexity needs for it […] You use it for an agentic cli (opencode uses it e.g.) not a simple crud (which is 90% of web dev industry).
- [Reddit*] r/typescript, indxxxd, "Effect user (and fan)", 2024-10-30 — https://www.reddit.com/r/typescript/comments/1gejqf1/can_anyone_share_any_productionlevel_experience/ludpdez/
  > it definitely has questionable value if you try to put it deep in an existing codebase. […] in my experience devs joining a team working on an existing Effect-based codebase can contribute right away. […] they’ll definitely not be able to join and bootstrap a new project/microservice/etc using Effect without guidance and/or extra time.

---

## 논쟁점 (양쪽 보존)

### 논쟁 A: Either/Result vs 예외
- **값으로 돌려라**
  - [HN] mrkeen, 2023-08-18 — https://news.ycombinator.com/item?id=37173315
    > Using 'Either', you're not forced into checking; you can check, or you can let the caller handle it. […] People who dislike Java's unchecked Exceptions complain that there's no way of knowing what will be thrown, or when. Using 'Either', this is made explicit.
  - [HN] xenomachina, Kotlin에서 전환한 경험, 2018-06-18 — https://news.ycombinator.com/item?id=17339740
    > This has led me to start migrating away from exceptions entirely because without checked exceptions it gets too hard to track what can fail, and how.
  - [Reddit*] Mr_s3rius, 2025-06-14 (17점) — https://www.reddit.com/r/Kotlin/comments/1lb1831/kotlin_tip_of_the_day/mxpef0s/
    > I use Arrow's Either for everything (which is basically Result on steroids).
- **예외가 낫다**
  - [HN] jammycakes, 2023-08-18 — https://news.ycombinator.com/item?id=37173435
    > I've often seen it used in practice to reinvent exception handling badly […] The thing about exceptions is that in most cases, they make the safe option the default.
  - [HN] barrkel, 서버 코드의 롤백 신호로서의 예외, 2018-12-13 — https://news.ycombinator.com/item?id=18669601
    > My main use case for exceptions is in server code with transactional semantics. Exceptions are a signal to roll everything back.
  - [HN] xmcqdpt2, JVM 등 런타임 언어의 비용, 2023-08-18 — https://news.ycombinator.com/item?id=37174045 (성능 주장, 측정 근거 없음)
    > optionally throwing an exception is much cheaper than constantly creating and unwrapping Result objects.
- 참고: "Railway Oriented Programming"의 저자 Scott Wlaschin 본인이 "Against Railway Oriented Programming"을 썼다고 위 jammycakes 댓글이 링크한다 — https://fsharpforfunandprofit.com/posts/against-railway-oriented-programming/ (원 댓글의 링크와 200 응답까지 확인, 본문은 web.md 쪽에서 확인할 것)

### 논쟁 B: records + 함수는 "anemic domain model"인가
- **안티패턴이다 (OOP 기준)**
  - [HN] cratermoon, 2024-08-16 — https://news.ycombinator.com/item?id=41270584
    > The anemic domain model was identified as an anti-pattern quite a long time ago
  - [Reddit*] r/java, FluffyProphet, 복잡한 도메인을 풍부한 POJO로 운영, 2022-08-26 (11점) — https://www.reddit.com/r/java/comments/wxunj9/are_you_guys_actually_making_object_oriented_web/ilu7pgi/
    > We are scaled to the moon in terms of complexity and the only way for it to be sane is with good oop.
- **아니다, 규칙은 애초에 한 객체 안에 살지 않는다**
  - [HN] valenterry, 2025-02-25 — https://news.ycombinator.com/item?id=43169327 (월 1만 개 주문 한도 예시. 챕터 예제로 바로 쓸 만하다)
    > The reason is simple: the business constraints don't always live inside the order.
  - [Reddit*] r/java, xcdesz, 2022-08-26 (30점, 스레드 최고점) — https://www.reddit.com/r/java/comments/wxunj9/are_you_guys_actually_making_object_oriented_web/iltvtje/
    > Having business rules and logic embedded in domain objects has been tried and it just wasnt successful. Have you thought about how you would add the service logic into the models without dependency injection?
- **둘 다 맞다, 문제는 선택하지 않은 것이다**
  - [Reddit*] r/java, Short_Hamster_Too, 2021-03-13 (9점) — https://www.reddit.com/r/java/comments/m3nxkh/anemic_domain_model_vs_rich_domain_model_in_java/gqqevkm/
    > A lot of FP code is basically passing around immutable DTOs between functions. […] The problem is when you mix up the two, or more likely, you haven't actually made a choice and are winging it.
  - [HN] motorest, 2025-02-25 — https://news.ycombinator.com/item?id=43168560
    > It's either straight up procedural programming or, if you squint hard enough, functional programming. If you focus on OO as a goal, it's clearly an anti-pattern.
  - [Reddit*] Ewig_luftenglanz, 2024-09-30 (1점) — https://www.reddit.com/r/java/comments/1fseitf/lombok_in_2024/lpmvy4o/
    > it's similar to anemic domain model BUT in DOP it's a deliberate choice, not an anti pattern.
- 저자용 메모: 빠진 고리는 불변식이다. 가변 getter/setter 객체와, 생성 시 검증되는 불변 record는 다르다. nutrecht는 "dumb data carriers"를 좋아하되 검증 라이브러리로 잘못된 상태를 막는다고 했다 — https://www.reddit.com/r/java/comments/m3nxkh/anemic_domain_model_vs_rich_domain_model_in_java/gqs8bpd/ [Reddit*]
- "DOP"라는 이름 자체에 대한 반감: nutrecht, 2021-04-02 (13점) [Reddit*] — https://www.reddit.com/r/java/comments/mi0hfi/do_you_like_dataoriented_programming_or_do_you/gt4eous/ . **주의:** Brian Goetz의 Java DOP가 아니라 같은 이름을 쓴 다른 저자의 글에 대한 반응이다. 섞지 말 것.
  > you're taking a lot of stuff that is already happening in the Java landscape (anemic domain modeling, FP, immutability) and slapping your own little name on it

### 논쟁 C: Java의 ADT면 충분한가
- **충분히 가까워졌다**
  - [HN] Twisol, Java 8부터 6개월 주기로 따라온 팀, 2021-11-16 — https://news.ycombinator.com/item?id=29237231
    > (With `sealed` interfaces and records, the visitor pattern is long gone...
  - [HN] gavinray, 서버 Kotlin 수년, 2025-03-18 — https://news.ycombinator.com/item?id=43401126
    > Kotlin used to be a marked improvement over Java. A series of large language changes, starting with JDK 16, have leveled the playing field somewhat.
  - [Reddit*] r/scala, quelgar, 2023-04-27 (22점) — https://www.reddit.com/r/scala/comments/12zhsoz/is_scala_losing_ground_in_your_organization/jhwp26a/
    > One thing is for sure, the whole "Scala as a better Java" thing is finished. Java is now the better Java
- **아직 모자란다**
  - [HN] kaashif, 2023-09-16 — https://news.ycombinator.com/item?id=37538922
    > I don't know if sum types alone are enough to get me to like Java, pervasive nullability is still around
  - [Reddit*] r/java, renatoathaydes, 2022-02-26 (21점) — https://www.reddit.com/r/java/comments/t1bkjp/best_functional_library_for_java_and_do_you/hyfb582/
    > Functional libraries like Vavr in Java look to me to be a desperate attempt to escape the Java world and use pure functional programming by someone forced to use Java.

### 논쟁 D: Scala FP 스택(ZIO / Cats Effect) — 남은 팀과 떠난 팀
- **만족한다**
  - [HN] kagakuninja, 블로킹 서버를 Cats Effect 3로 재작성, 2024-05-14 — https://news.ycombinator.com/item?id=40352002 ("+50%"는 자가 보고, 조건 미상)
    > I've been taking servers full of large blocking thread pools, rewriting them to be non-blocking, idiomatic Scala, Cats Effect 3 and get +50% throughout. […] There aren't any race conditions, because our classes and data model are fully immutable.
  - [Lobsters] valenterry, 2026-02-22 — https://lobste.rs/c/cacemy
    > Scala hits a sweet spot, and while it has flaws, I still have not found a language that doesn't feel even more painful language wise.
  - [Reddit*] Smart-Albatross-7658, 2026-08-15 (10점) — https://www.reddit.com/r/scala/comments/1vobr50/why_do_you_prefer_io_over_future/p3ol7it/
    > Once you start using IO/ZIO, there’s no way back to Futures.
- **물러났다**
  - [Reddit*] kylethe0, 약 50명 조직의 engineering director, 14개 리전의 테라바이트급 데이터 플랫폼, 2026-07-10 (6점) — https://www.reddit.com/r/scala/comments/1url3kk/why_people_are_leaving_scala/owio5i4/
    > Free monads, applicative functors, effect systems, etc. were not just conference-talk material for us. They were part of real production systems
    > Today, however, our Scala work is mostly maintenance. New development is increasingly happening in Python or Go
    > Part of it was technical: ecosystem fragmentation, hiring difficulty, migration cost, and slower industry momentum compared with Go, Python, Java or Rust.
    - 이 사람은 커뮤니티 내부 갈등도 큰 이유로 들었다. 기술 사유만 있었던 것처럼 인용하지 말 것.
  - [Reddit*] uno_in_particolare, 2026-08-15 — https://www.reddit.com/r/scala/comments/1vobr50/why_do_you_prefer_io_over_future/p3ohita/
    > We also inevitably also moved out of scala too, chiefly for difficulty in hiring and then onboarding the hired people when not already scala experts.
  - [Lobsters] doriancodes, 2026-02-21 — https://lobste.rs/c/5cm0kq
    > Every scala code base was completely different so that within the small community of Scala Developers you had even smaller communities around these two ecosystems
- **채용은 정말 막히는가 (반론)**
  - [Reddit*] danielciocirlan, Rock the JVM 운영자(**교육 상품 판매자, 이해관계 있음**), 2026-04-02 (38점) — https://www.reddit.com/r/scala/comments/1sadzk2/why_is_it_so_difficult_to_hire_solid_scala/odvf3kc/
    > Turning an established programmer into a competent Scala developer can be done in 1-2 weeks with structured learning.
  - [Reddit*] ntrp, 2026-04-03 (6점) — https://www.reddit.com/r/scala/comments/1sadzk2/why_is_it_so_difficult_to_hire_solid_scala/odwwtna/
    > You don't necessarly need a Scala dev, you just need a dev that understand functional programming
  - [Reddit*] Milyardo, 떠나는 결정은 개발자가 아니라 경영진이 한다, 2026-07-09 (22점) — https://www.reddit.com/r/scala/comments/1url3kk/why_people_are_leaving_scala/owhtcum/
    > The problem with this analysis is that is isn't developers who are choosing to leave Scala. It's executives.
- 컴파일 시간: [Reddit*] rom_romeo, 2026-07-09 (37점) — https://www.reddit.com/r/scala/comments/1url3kk/why_people_are_leaving_scala/owgkhlz/
  > Waiting minutes for your code to compile behind a steaming hot laptop? Forget it.
- **주의:** 떠난 사례는 대부분 "ZIO를 버렸다"가 아니라 "Scala를 버렸다"이다. 이펙트 시스템만의 실패로 옮기면 왜곡이다.

### 논쟁 E: Effect (TypeScript)
배경(제작사 주장): Effect 4.0은 2026-09-30 자 글로 발표됐다. 의존성 없는 코어, 최소 번들 35.6 kB → 7.1 kB, 메이저별 LTS를 내세운다 — https://effect.website/blog/releases/effect/40 [blog]. HN 스레드(2026-10-01, 88점, 댓글 70개) — https://news.ycombinator.com/item?id=49925812
- **왜 쓰는가**
  - [HN] epolanski, 4인 팀·제품 6개, 2026-05-30 — https://news.ycombinator.com/item?id=48333656
    > I would never go back to writing standard TypeScript. There is a learning curve, but you can adopt it incrementally. Nobody adopting it has ever gone back.
  - [HN] ruby14, 2026-10-01 — https://news.ycombinator.com/item?id=49927471
    > I get logging, telemetry, error handling, concurrency, API doc generation, and more for free!
  - [HN] kiliancs, principal engineer, 2026-10-03 — https://news.ycombinator.com/item?id=49944601
    > I sleep so much better overseeing many teams and agents releasing to production because of Effect.
  - [HN] steve_adams_86, v4 베타를 세 프로젝트에서 사용, 2026-10-02 — https://news.ycombinator.com/item?id=49930426
    > I’ve been using the beta on three separate projects for quite a while now and it has been totally pain-free. […] Schema is much better.
  - [HN] theflyinghorse, Spring 독자에게 바로 통할 비유, 2026-10-01 — https://news.ycombinator.com/item?id=49928384
    > It's like Scala and Spring Boot had a baby and the baby was in typescript.
- **왜 싫은가**
  - 앱 전체를 삼킨다. [HN] chrysoprace, 2026-10-01 — https://news.ycombinator.com/item?id=49928383
    > Is there a way to implement Effect without it becoming a leaky abstraction that takes over your whole app?
    - 답변 ruby14 — https://news.ycombinator.com/item?id=49928787
      > the call-site where you run it is the boundary of your Effect program so you can make your app as much or as little Effect as you want.
  - 전부 다시 만든다. [HN] nvme0n1p1, 2026-10-01 — https://news.ycombinator.com/item?id=49927571
    > Rebuild JS's core data structures […] Then rebuild the entire JS ecosystem on top of their custom data structures.
  - 어댑터가 약점이 된다. [Reddit*] AffectionateMath1251, 2026-03-15 — https://www.reddit.com/r/typescript/comments/1rp2b5b/rustlike_error_handling_in_typescript/oak9ycq/
    > The moment you hit a library that doesn't speak Effect, you're writing adapters, and those adapters become the most fragile part of your codebase.
  - 그냥 코드를 쓰고 싶다. [HN] claytongulick, 2026-10-02 — https://news.ycombinator.com/item?id=49935416
    > whatever happened to just, you know, writing code? […] Code that you can put a breakpoint on to debug.
  - 무엇인지 모르겠다. [HN] pohl, 2026-10-01 — https://news.ycombinator.com/item?id=49928030
    > Still can’t tell if it’s a language, library or framework
  - fp-ts를 사랑했지만 정이 안 간다. [HN] artisin, 2026-10-02 — https://news.ycombinator.com/item?id=49929183
    > I've never managed to love Effect-TS the way I loved fp-ts. […] Still, despite my gripes, if you're willing to spend the time and effort, it's the safest and most elegant way to write TypeScript.
- **FP는 좋지만 Effect는 안 쓴다 (Harbor, 2025-11-24)** [blog] — https://runharbor.com/blog/2025-11-24-why-we-dont-use-effect-ts
  > By returning a Result, we break these assumptions, and pay the price in boilerplate.
  > We would be working against our own language and tech stack.
  - 저자 스스로 밝힌 한계. 함께 인용해야 공정하다:
    > Some might say we didn't actually give Effect a fair shake. After all, we never fully adopted it. We ran a small experiment with a related library and extrapolated some conclusions.
- DI에 대한 엇갈림: techn00은 "out of thin air"라며 꺼리고(https://news.ycombinator.com/item?id=49930830), bbg2401은 DI를 언어 결함으로 여기던 동료가 이제 그것을 Effect의 장점으로 꼽는다고 전한다(https://news.ycombinator.com/item?id=49928642). Spring 독자에게 흥미로운 역전이다.
- AI 서사: 옹호 측은 타입 제약이 에이전트의 실수를 좁힌다고 본다(kiliancs https://news.ycombinator.com/item?id=49928536). 회의 측은 문구 자체를 비웃는다(https://news.ycombinator.com/item?id=49927968). 어느 쪽도 측정 자료는 없다.

### 논쟁 F: Loom이면 ZIO는 필요 없는가
- **비동기 때문에 썼다면, 이제 필요 없다** — 놀랍게도 ZIO 창시자의 말
  - [Discourse] jdegoes, 2022-07-13 — https://contributors.scala-lang.org/t/impact-of-loom-on-functional-effects/5821/1
    > If you were using a functional effect system (or Future) purely for async programming, then after Loom arrives, there is no need to use a functional effect system anymore.
- **그러나 이펙트 시스템의 본업은 비동기가 아니다**
  - 같은 글:
    > Rather, they are relying on them for concurrency (compositional timeouts, races, parallelism), resource-safety in the presence of concurrency, typed errors, context, fiber-local state.
  - [Reddit*] dspiewak, Cats Effect 저자, 2022-01-23 (89점) — https://www.reddit.com/r/scala/comments/sa927v/how_will_looms_fibers_change_the_cats_effect_and/htsoydn/
    > Yes, `IO` does provide you with a way of dealing with `async` suspension which is really convenient, but that's just table stakes and only the barest beginning of its functionality.
  - [HN] valenterry, 2023-08-15 — https://news.ycombinator.com/item?id=37134460
    > Libraries Like ZIO, Cats Effect or Arrow-KT offer a vast amount of functionality that you still have to rebuild with Loom. Just the foundations are different.
- **Loom은 만능인가**
  - [GH] armanbilge, Cats Effect 메인테이너, 2024-01 — https://github.com/typelevel/cats-effect/discussions/3927#discussioncomment-8002974
    > Loom _doesn't_ and _cannot_ fix I/O blocking such as file I/O or DNS […] Loom _does_ fix blocking-style APIs that use non-blocking I/O (e.g. network sockets) under-the-hood, such as JDBC.
- **direct style 쪽**
  - [Reddit*] snevky_pete, 2024-10-24 — https://www.reddit.com/r/scala/comments/1g7wy3b/direct_scala_praisepost/ltfhpg4/
    > just forget already about async/await, that's anachronism since Loom is out.
  - [Reddit*] throwaway-transition, 2025-08-16 (10점) — https://www.reddit.com/r/scala/comments/1mrc84p/should_it_be_that_hard_am_i_missing_something/n8ycw9f/
    > How about we start concentrating on solving real world problems in a fast, ergonomic, not alien to 97% of developers way?
  - 중간 의견: [Discourse] adamw(SoftwareMill, Ox 저자) — Loom이 비동기 성능용 Future는 낡게 만들지만, 실행 중인 계산을 가리키는 타입 있는 핸들은 여전히 쓸모 있다(의역, 원문 확인함) — https://contributors.scala-lang.org/t/impact-of-loom-on-functional-effects/5821/6
- **주의:** 주요 발언자(jdegoes, dspiewak, armanbilge, adamw)는 모두 경쟁 라이브러리의 저자다. 2021~2024년 발언은 JDK 21 이전 또는 직후라 pinning 등 세부는 최신 JDK로 다시 확인할 것. 두 사람의 결론은 서로 다른 라이브러리를 만들면서도 같다: "비동기만이면 불필요, 조합 가능한 동시성이면 여전히 유효."

---

## 저술에 쓸 만한 연결
1. **오프닝 후보:** `Left`를 반환했는데 결제가 커밋되는 장면(패턴 1). 독자가 매일 쓰는 `@Transactional`에서 FP의 가치와 비용을 한꺼번에 보여 준다.
2. **도메인 모델링 장:** valenterry의 월간 주문 한도 예시로 "규칙은 어디에 사는가"를 묻고, Short_Hamster_Too의 "선택하지 않은 것이 문제"로 닫는다.
3. **이펙트 시스템 장:** Loom 논쟁을 먼저 꺼내고 "비동기를 빼면 무엇이 남는가"로 ZIO/Effect를 소개한다.
4. **도입 판단 장:** kylethe0·Harbor(물러남)와 epolanski(만족)를 나란히 둔다. 만족한 쪽도 champion과 복잡도를 조건으로 걸었다.

## 수집 한계
- **Reddit:** reddit.com 직접 접근 403. PullPush 사본으로 대체했고, 후반에 429로 막혀 r/typescript의 Effect 전용 스레드(1r7ez65, 1fmx9mb, 1f44lap)와 r/scala "Comparing effect systems"(1szpcsc)는 **제목만 확인하고 읽지 못했다.** 이 스레드의 결론은 적지 않았다.
- **Effect를 도입했다가 걷어낸 팀의 1차 증언은 찾지 못했다.** Harbor는 도입 전에 그만둔 사례다. "Nobody adopting it has ever gone back"의 반례가 없다는 뜻이 아니라, 찾지 못했다는 뜻이다.
- Arrow를 운영하다 되돌린 팀의 구체 사례, Spring+Arrow의 장기 운영 후기도 부족하다.
- Discord(Effect, ZIO), Kotlin Slack 원문, X는 보지 못했다. 한국어 커뮤니티는 요청 방침에 따라 다루지 않았다.
- 편향: r/scala의 이탈 담론은 떠나는 사람과 남은 사람의 목소리가 크다. HN의 Effect 4.0 스레드는 출시 직후 반응이라 장기 경험이 적다.
