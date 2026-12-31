# Paper research: Functional programming for backend engineers

Searched: 2026-12-31. Metadata (authors, venue, pages, DOI) was looked up in Crossref on that date unless marked otherwise. "Cited" is Crossref's count on that date; it is far lower than Google Scholar's, so do not print it as "the" citation count.

**Read level, on every entry**
- `[full text]` the PDF was opened and the figures and quotes below were taken from it.
- `[abstract]` only the abstract was read. Do not attribute any detail beyond what is written here.
- `[metadata]` the record was confirmed to exist. No content claim is sourced; describe it only in general terms.

Quotes are copied from extracted PDF text, with line-break hyphens removed. Page numbers are given only where confirmed.

---

## 0. What the evidence does and does not support (read first)

| Claim the book might make | Verdict | Source |
|---|---|---|
| "Functional languages have fewer bugs" | **Contested, and tiny at best.** The original authors, the replicators and a Bayesian reanalysis all counsel caution | 22, 23, 24, 25 |
| "Static types catch bugs" | Moderate support, narrow scope: type errors and unfamiliar APIs yes, logic errors no | 27, 28, 29, 30 |
| "Lambdas/streams are more readable" | **Mixed.** Good for filter-map-reduce; not for complex tasks; C++ lambdas hurt students | 31, 32, 33, 34 |
| "Immutability reduces defects" | **No direct causal evidence found.** Evidence on prevalence, tool usability and complexity metrics only | 39, 40, 41, 42 |
| "Mishandled errors cause severe outages" | Strong for the systems studied (48 catastrophic failures). It is evidence about error handling, *not* evidence that `Either`/`ZIO` would have prevented them | 43 |
| "Property-based testing finds bugs others miss" | Supported by interviews, one mutation study and industrial experience; no randomized trial found | 47, 48, 49, 50, 51 |
| "Effect systems make teams more productive" | **No empirical study found** for ZIO, Effect-TS, Cats Effect or effect handlers. Present the benefits as design arguments | searches in section 6 |
| "FP is slow" / "FP is as fast" | Depends on the workload | 8, 17, 36, 37, 38 |

Three wording rules for the writers:
1. GitHub-mining results are associations. Never write "X reduces bugs by N%" from them.
2. Never cite Ray et al. without Berger et al. in the same passage.
3. Yuan et al.'s 92% is of **catastrophic** failures (48), not of all failures (198).

---

## 1. Foundations

### 1. Can Programming Be Liberated from the von Neumann Style? A Functional Style and Its Algebra of Programs `[full text]`
- John Backus, 1978. Communications of the ACM 21(8):613-641 (ACM Turing Award lecture, 1977). DOI 10.1145/359576.359579. Cited 1949.
- Claim: assignment-centred languages mirror the CPU-memory channel and push programmers into word-at-a-time thinking. The alternative is to build programs by combining programs, with algebraic laws for reasoning about them.
- Quotes:
  > "Conventional programming languages are growing ever more enormous, but not stronger." (abstract)
  > "The assignment statement is the von Neumann bottleneck of programming languages and keeps us thinking in word-at-a-time terms in much the same way the computer's bottleneck does." (section on von Neumann languages)
- For the reader: a `for` loop with an accumulator versus `stream.filter().map().sum()`. The essay is an argument, not a measurement.

### 2. Why Functional Programming Matters `[full text]`
- John Hughes, 1989. The Computer Journal 32(2):98-107. DOI 10.1093/comjnl/32.2.98. Cited 373.
- Claim: the value of FP is not what it forbids but the "glue" it adds. Higher-order functions and lazy evaluation let you cut problems into smaller, reusable parts.
- Quotes (from the author's circulated version, not the journal typesetting):
  > "It is a logical impossibility to make a language more powerful by omitting features, no matter how bad they may be."
  > "The functional programmer sounds rather like a medieval monk, denying himself the pleasures of life in the hope that it will make him virtuous."
  > "Our ability to decompose a problem into parts depends directly on our ability to glue solutions together."
- **Do not misquote.** The "order of magnitude more productive" line is Hughes reporting what functional programmers *argue*, and he calls the usual explanation "plainly ridiculous". It is not a finding.
- Follow-up by one of the same authors: Hu, Hughes & Wang, "How functional programming mattered", National Science Review 2(3):349-370, 2015, DOI 10.1093/nsr/nwv042 `[metadata]`.
- For the reader: the best opening frame for OOP developers. FP adds composition; it is not a diet.

### 3. Fundamental Concepts in Programming Languages `[full text]`
- Christopher Strachey. Lecture notes of 1967, published 2000 in Higher-Order and Symbolic Computation 13(1-2):11-49. DOI 10.1023/A:1010000313106. Cited 146.
- Claim: applies *referential transparency* (credited to Quine) to programming languages, and distinguishes *ad hoc* from *parametric* polymorphism.
- Quotes:
  > "if we wish to find the value of an expression which contains a sub-expression, the only thing we need to know about the sub-expression is its value."
  > (irrelevant are) "the order in which they are evaluated or the colour of the ink in which they are written"
- For the reader: "can I replace this call with its result?" is the working test for purity. Overloading is ad hoc polymorphism; generics are parametric.

### 4. Notions of Computation and Monads `[metadata]`
- Eugenio Moggi, 1991. Information and Computation 93(1):55-92. DOI 10.1016/0890-5401(91)90052-4. Cited 1162. Earlier: "Computational lambda-calculus and monads", LICS 1989, pp. 14-23, DOI 10.1109/LICS.1989.39155.
- Role, as confirmed by later papers that were read: Plotkin & Pretnar (13) say Moggi "proposed a uniform representation of computational effects by monads"; Wadler (5) says Moggi applied monads "to structure the denotational semantics of programming languages".
- For the reader: a value of type `A` and a *computation that yields* `A` are different things. One paragraph is enough.

### 5. Monads for Functional Programming; Comprehending Monads; The Essence of Functional Programming
- Philip Wadler.
  - "Monads for functional programming" `[full text]`. In Advanced Functional Programming, LNCS 925, 1995, pp. 24-52. DOI 10.1007/3-540-59451-5_2. Cited 168. Earlier version in the NATO ASI series, 1993, DOI 10.1007/978-3-662-02880-3_8.
  - "Comprehending monads" `[metadata]`. LISP and Functional Programming 1990, pp. 61-78, DOI 10.1145/91556.91592; journal version Mathematical Structures in Computer Science 2(4):461-493, 1992, DOI 10.1017/S0960129500001560.
  - "The essence of functional programming" `[metadata]`. POPL 1992, pp. 1-14. DOI 10.1145/143165.143169. Cited 349.
- Claim: monads give one structure for state, exceptions, output and non-determinism. The running example is a small evaluator that is easy to modify once it is monadic.
- Quotes (1995 paper):
  > "Shall I be pure or impure?"
  > "Pure functional languages have this advantage: all flow of data is made explicit. And this disadvantage: sometimes it is painfully explicit."
  > "No knowledge of category theory is required to read these notes."
- For the reader: retell the evaluator as a backend task (price calculation that gains errors, then audit logging, then config), with `flatMap` as the only plumbing that changes.

### 6. Tackling the Awkward Squad: monadic input/output, concurrency, exceptions, and foreign-language calls in Haskell `[full text]`
- Simon Peyton Jones. Marktoberdorf Summer School 2000; in *Engineering Theories of Software Construction*, ed. Hoare, Broy & Steinbrueggen, NATO ASI Series, IOS Press, 2001, pp. 47-96. Citation is from the paper's own title page (revised copy dated 7 April 2010); DOI unverified. Author copy: https://simon.peytonjones.org/assets/pdfs/tackling-awkward-squad.pdf
- Predecessor: Peyton Jones & Wadler, "Imperative functional programming", POPL 1993, pp. 71-84, DOI 10.1145/158511.158524 `[metadata]`.
- Claim: real programs need I/O, error recovery, concurrency and foreign calls. Making actions first-class values lets a pure language express all four.
- Quotes:
  > "a program that had no observable effect whatsoever (no input, no output) would not be very useful."
  > "I believe that the monadic approach to programming, in which actions are first class values, is itself interesting, beautiful, and modular. In short, Haskell is the world's finest imperative programming language."
- Number: a Haskell web server handled 700 connections/sec against Apache's 950 on the same machine. The author calls it "a bit of an apples-and-oranges comparison". Historical colour only.
- For the reader: the direct ancestor of the ZIO/Effect idea that a program is a value describing effects, run at the edge.

### 7. Applicative Programming with Effects `[full text]`
- Conor McBride & Ross Paterson, 2008. Journal of Functional Programming 18(1):1-13. DOI 10.1017/S0956796807006326. Cited 306.
- Claim: many effectful computations are independent of each other and need less than a monad. Every monad is an applicative; not every applicative is a monad. A monad lets one result "influence the choice of another".
- Quote:
  > "if you want a Monad, that's good; if you only want an Applicative functor, that's even better!"
- For the reader: accumulating validation errors (applicative) versus fail-fast sequencing (monadic). Also explains why independent calls can run in parallel (see 9).
- Related: Gibbons & Oliveira, "The essence of the Iterator pattern", JFP 19(3-4):377-402, 2009, DOI 10.1017/S0956796809007291 `[abstract]`. Argues `traverse` captures the Gang of Four Iterator pattern. Useful bridge from OOP.

### 8. Persistent data structures
- Driscoll, Sarnak, Sleator & Tarjan, "Making data structures persistent", Journal of Computer and System Sciences 38(1):86-124, 1989. DOI 10.1016/0022-0000(89)90034-2. Cited 404 `[metadata]`.
- Chris Okasaki, *Purely Functional Data Structures*, Cambridge University Press, 1998. DOI 10.1017/CBO9780511530104 `[metadata]`.
- Phil Bagwell, "Ideal Hash Trees" `[full text]`. EPFL-hosted report, https://lampwww.epfl.ch/papers/idealhashtrees.pdf. **Year and report number unverified**: the PDF carries no date (usually cited as 2001). Introduces the Hash Array Mapped Trie (HAMT): "Insert, search and delete times are small and constant, independent of key set size". **The report does not discuss persistence** (the word does not occur in it), so credit Bagwell with the trie, not with immutable collections.
- Steindorfer & Vinju, "Optimizing hash-array mapped tries for fast and lean immutable JVM collections", OOPSLA 2015, pp. 783-800. DOI 10.1145/2814270.2814312 `[abstract]`.
  - States that Clojure's and Scala's immutable collections are HAMTs with "efficient lookup, insert, and delete operations", but that memory footprint, iteration and equality checking "lag behind array-based counterparts".
  - Number: their design iterates 1.3-6.7x faster and checks equality 3-25.4x faster **than the Scala and Clojure implementations of the time**. Not a comparison with `java.util.HashMap`.
- For the reader: structural sharing means an "updated" map copies a short path, not the whole map. It costs memory and iteration speed relative to arrays.

### 9. There is no Fork: an Abstraction for Efficient, Concurrent, and Concise Data Access `[full text]`
- Simon Marlow, Louis Brandy, Jonathan Coens & Jon Purdy (Facebook), 2014. ICFP 2014, pp. 325-337. DOI 10.1145/2628136.2628144. Cited 21.
- Claim: if business logic is written applicatively, a framework (Haxl) can batch and parallelise its data fetches with no concurrency code in the logic.
- Numbers: about 200,000 lines of Haskell business logic (automatically translated from an in-house language). Over **10,000 requests on production data**, median request 9.5 ms and 95% within 26.3 ms. With automatic concurrency **disabled but caching still on**, median time rose **51%**. One request needing 2,793 fetches went from 220 ms to 1.3 s. The slowest request (2.2 s) did not improve. The authors call the results "preliminary".
- For the reader: the best real backend payoff of applicative-versus-monad. Compare ZIO Query, DataLoader and N+1 queries.

### 10. Out of the Tar Pit `[full text]`
- Ben Moseley & Peter Marks, 6 February 2006. Self-published paper; no DOI, not peer reviewed as far as could be established. Copy: https://curtclifton.net/papers/MoseleyMarks06a.pdf
- Claim: complexity is the main obstacle in large systems, and mutable state is its biggest contributor, followed by control flow and code volume. Separates essential from accidental complexity, disagreeing with Brooks that most of what remains is essential. Proposes "functional relational programming".
- Quotes:
  > "We believe that the major contributor to this complexity in many systems is the handling of state"
  > "a test (of any kind) on a system or component that is in one particular state tells you nothing at all about the behaviour of that system or component when it happens to be in another state."
  > "the main weakness of functional programming is the flip side of its main strength — namely that problems arise when (as is often the case) the system to be built must maintain state of some kind."
  > On monads: "it can very easily be abused to create a stateful, side-effecting sub-language"
- Limit: an argued position paper with no data. The authors write "we believe"; keep that.

---

## 2. Domain modelling and FP in real systems

### 11. Practitioner and industrial accounts
- **Your Server as a Function** `[full text]`. Marius Eriksen (Twitter), PLOS 2013, pp. 1-7. DOI 10.1145/2525528.2525538. Three abstractions: composable futures, services (asynchronous functions), and filters (timeouts, retries, authentication) that compose with services.
  > "Operations describe what is computed; execution is handled separately."
  > "Finagle and its accompanying structuring idioms are used throughout the entire Twitter service stack"
  An experience report by the library's author, as of 2013. It has no controlled comparison. Maps well onto servlet filters and Spring interceptors.
- **OCaml for the Masses** `[metadata]`. Yaron Minsky, CACM 54(11):53-58, 2011. DOI 10.1145/2018396.2018413. The slogan "make illegal states unrepresentable" is usually credited to Minsky; the article text could **not** be opened (HTTP 403), so its presence here is unverified. Check before quoting.
- **Caml trading: experiences with functional programming on Wall Street** `[abstract]`. Yaron Minsky & Stephen Weeks, JFP 18(4):553-564, 2008. DOI 10.1017/S095679680800676X. In 2008 Jane Street had "over twenty OCaml programmers and hundreds of thousands of lines of OCaml code"; the authors "believe" OCaml gives an advantage and eases hiring. Self-reported by an invested company.
- **Immutability Changes Everything** `[full text]`. Pat Helland (Salesforce), CIDR 2015; also Queue 13(9):101-125, DOI 10.1145/2857274.2884038, and CACM 59(1):64-70, DOI 10.1145/2844112. Traces immutability through append-only logs, snapshots and storage.
  > "We need immutability to coordinate at a distance and we can afford immutability, as storage gets cheaper."
  > "Accountants don't use erasers or they go to jail."
  Backend readers already rely on immutability in logs and ledgers. Also discusses trade-offs.
- **HOPE: an experimental applicative language** `[metadata]`. Burstall, MacQueen & Sannella, LFP 1980, pp. 136-143. DOI 10.1145/800087.802799. Often credited with popularising algebraic data types and pattern matching; that credit was not checked in the text.

### 12. How Statically-Typed Functional Programmers Write Code `[abstract]`
- Justin Lubin & Sarah E. Chasins, 2021. PACMPL 5(OOPSLA):1-30. DOI 10.1145/3485532. Cited 18.
- Method: grounded-theory analysis of 30 programming sessions with practising statically-typed functional programmers, 15 with interviews, plus lab experiments.
- Findings: they often iterate between editing types and editing expressions, and often run the compiler on code they know will not compile, using it as a guide.
- Limit: describes what such programmers do. It does not compare them with OOP programmers or show better outcomes.
- For the reader: supports teaching "write the types first, let the compiler show the gaps".

---

## 3. Effects: theory to languages

### 13. Polymorphic effect systems, algebraic effects and handlers
- **Polymorphic effect systems** `[abstract]`. J. M. Lucassen & D. K. Gifford, POPL 1988, pp. 47-57. DOI 10.1145/73560.73564. Cited 306. Types describe the values an expression returns; *effects* describe the side effects it may have. Motivation was **safe parallel scheduling**, not cleaner domain code.
- **Algebraic Operations and Generic Effects** `[metadata]`. Gordon Plotkin & John Power, Applied Categorical Structures 11(1):69-94, 2003. DOI 10.1023/A:1023064908962. Cited 210.
- **Handlers of Algebraic Effects** `[metadata]`. Plotkin & Matija Pretnar, ESOP 2009, LNCS, pp. 80-94. DOI 10.1007/978-3-642-00590-9_7. Cited 165. Journal version: **Handling Algebraic Effects** `[abstract and introduction]`, Logical Methods in Computer Science 9(4:23), 2013, DOI 10.2168/LMCS-9(4:23)2013, arXiv 1312.1399.
  - Generalises exception handlers to arbitrary effects. Intuition from the paper: "each computation either returns a value or performs an operation with an outcome that determines a continuation of the computation."
- **Programming with algebraic effects and handlers** `[abstract]`. Andrej Bauer & Matija Pretnar, Journal of Logical and Algebraic Methods in Programming 84(1):108-123, 2015. DOI 10.1016/j.jlamp.2014.02.001, arXiv 1203.1539. Presents Eff, a language with first-class effects and handlers.
- For the reader: an effect handler is a `catch` block that may resume where the "exception" was raised, with an answer.

### 14. Koka: Programming with Row Polymorphic Effect Types `[abstract and introduction]`
- Daan Leijen (Microsoft Research), 2014. MSFP 2014, EPTCS 153:100-126. DOI 10.4204/EPTCS.153.8, arXiv 1406.2061. Cited 94.
- Claim: put inferred effects in function types. `sqr : int -> total int` becomes `int -> io int` when a print is added.
  > "if an expression can be typed without an exn effect, then it will never throw an unhandled exception."
- Follow-up: "Type directed compilation of row-typed algebraic effects", POPL 2017, pp. 486-499, DOI 10.1145/3009837.3009872 `[metadata]`.
- For the reader: compare with the `R`, `E`, `A` parameters. Koka has effects built in; ZIO and Effect encode them in a library type.

### 15. Monad transformers and extensible effects
- **Monad Transformers and Modular Interpreters** `[abstract]`. Sheng Liang, Paul Hudak & Mark Jones, POPL 1995, pp. 333-343. DOI 10.1145/199448.199528. Cited 315. Builds interpreters from stacked effect layers and shows that "semantics can be changed by reordering monad transformers".
- **Extensible Effects: An Alternative to Monad Transformers** `[abstract]`. Oleg Kiselyov, Amr Sabry & Cameron Swords, Haskell 2013, pp. 59-70. DOI 10.1145/2503778.2503791. Cited 66. Replaces the stack with one monad whose type lists the possible requests. Claims existing transformer code ports with minor changes, "gaining efficiency over long monad stacks".
- **Freer Monads, More Extensible Effects** `[abstract]`. Oleg Kiselyov & Hiromi Ishii, Haskell 2015, pp. 94-105. DOI 10.1145/2804302.2804319. Cited 75.
- **Data types a la carte** `[abstract]`. Wouter Swierstra, JFP 18(4):423-436, 2008. DOI 10.1017/S0956796808006758. Combines free monads from independent parts.
- For the reader: `StateT` over `Either` or the reverse decides whether state survives an error. This history explains why ZIO and Effect ship one fused type. That last link is our inference; check the web research for the library authors' own statements.

### 16. Capabilities and capture checking in Scala
- **Capturing Types** `[abstract]`. Aleksander Boruch-Gruszecki, Martin Odersky, Edward Lee, Ondřej Lhoták & Jonathan Brachthäuser, ACM TOPLAS 45(4):1-52, 2023. DOI 10.1145/3618003. Cited 24.
- Preprint line: **Scoped Capabilities for Polymorphic Effects** `[abstract and introduction]`, Odersky, Boruch-Gruszecki, Lee, Brachthäuser & Lhoták, arXiv 2207.03402, 2022.
  > "Despite hundreds of published papers there is comparatively little adoption of static effect checking in programming languages."
  > (widely implemented designs, such as Java's checked exceptions and monadic effects) "are often critiqued for being both too verbose and too rigid."
- **Safer Exceptions for Scala** `[abstract]`. Odersky et al., Scala Symposium 2021, pp. 1-11. DOI 10.1145/3486610.3486893. Treats permission to throw as a capability; the authors say this is "safer but not fully safe" without escape checking.
- **What's in the Box: Ergonomic and Expressive Capture Tracking over Generic Data Structures** `[full text, evaluation section]`. Yichen Xu, Oliver Bračevac, Cao Nguyen Pham & Martin Odersky, PACMPL 9(OOPSLA2):1726-1753, 2025. DOI 10.1145/3763112, arXiv 2509.07609.
  - Numbers: migrating the Scala collections library changed **under 5%** of lines (about 3% in the evaluation table); about 87% of classes and 88% of methods needed **no** signature change. Denominator: the capture-checked collections library, 66% of the standard library by the authors' measure. Capture checking took under 15% of compile time.
  - Limit: ported by the feature's own designers. Not evidence about ordinary application code.
- **Effects as Capabilities** `[abstract]`. Brachthäuser, Schuster & Ostermann, PACMPL 4(OOPSLA):1-30, 2020. DOI 10.1145/3428194. Cited 63. Reads effect types as "which capabilities a computation *requires* from its context", and admits this "impedes reasoning about purity".
- **Modal Effect Types** `[abstract]`. Tang, White, Dolan, Hillerström, Lindley & Lorenzen, PACMPL 9(OOPSLA1):1130-1157, 2025. DOI 10.1145/3720476. Says a traditional effect system "would require adding extensive effect annotations to the millions of lines of existing code".
- For the reader: the direct-style alternative to monadic effects. Its cost and its maturity are still being worked out; check the Scala documentation for current status.

### 17. Retrofitting Effect Handlers onto OCaml `[full text]`
- KC Sivaramakrishnan, Stephen Dolan, Leo White, Tom Kelly, Sadiq Jaffer & Anil Madhavapeddy, 2021. PLDI 2021, pp. 206-221. DOI 10.1145/3453483.3454039, arXiv 2104.00250. Cited 62.
- Claim: effect handlers can be added to an industrial language cheaply, and allow web servers in direct style rather than callbacks.
- Numbers:
  - Mean overhead about 1% on a 54-program suite that does **not** use handlers, versus stock OCaml. 32 of 54 were at 5% or lower; **8 of 54 were above 10%**.
  - Generator microbenchmark, versus hand-written CPS: handlers 2.76x slower, a concurrency monad 8.69x slower.
  - Chameneos concurrency benchmark: the monad was 1.67x and Lwt 4.29x slower than handlers.
  - Web server, 1,000 open connections: all versions (handlers, Lwt, Go with GOMAXPROCS=1) level off near 30,000 requests/sec; handlers had the best tail latency at 20,000 requests/sec. On **throughput the monadic version was not slower**.
- Important: OCaml's handlers are *not* tracked in types. "our implementation of effect handlers in OCaml does not guarantee effect safety"; an unhandled effect raises `Unhandled`.
- For the reader: separates two ideas the word "effect" blurs, namely control-flow machinery and type-level tracking.

### 18. Effect handlers on the JVM and for async
- **Effect Handlers for the Masses** `[abstract]`. Brachthäuser, Schuster & Ostermann, PACMPL 2(OOPSLA):1-27, 2018. DOI 10.1145/3276481. By its own account the first implementation of effect handlers for Java, using bytecode transformation.
- **Structured Asynchrony with Algebraic Effects** `[abstract]`. Daan Leijen, TyDe 2017, pp. 16-29. DOI 10.1145/3122975.3122977. Async as a library over handlers, with block-scoped interleaving, cancellation and timeouts.
- **Asynchronous Effects** `[metadata]`. Danel Ahman & Matija Pretnar, PACMPL 5(POPL):1-28, 2021. DOI 10.1145/3434305, arXiv 2003.02110. Extended as "Higher-Order Asynchronous Effects", LMCS 20(3:26), 2024.
- **Asynchronous Exceptions in Haskell** `[metadata]`. Marlow, Peyton Jones, Moran & Reppy, PLDI 2001, pp. 274-285. DOI 10.1145/378795.378858. Academic background for interruption and safe cancellation.

---

## 4. Function colouring and structured concurrency

"What Color Is Your Function?" is a blog essay (Bob Nystrom), not a paper; the web researcher should own its citation. No paper dedicated to colouring as a measured problem was found. Usable academic hooks:

### 19. A Design Space Exploration of Async/Await `[abstract, introduction and discussion]`
- Gavin Gray, Shriram Krishnamurthi & Will Crichton (Brown University), 2026. arXiv 2608.20677 (21 August 2026). Venue unverified; treat as a preprint.
- Claim: languages that share `async`/`await` disagree on nine design dimensions, so similar-looking programs behave differently. They "show how no two of them agree as a whole on design decisions that affect the presence and ordering of execution".
- On structured concurrency: 'The term "structured concurrency" emerged from practitioners in early 2016', citing Martin Sústrik's posts; it also cites Nathaniel J. Smith's 2018 essay.
- On colour: notes Zig's "colorblind" async/await eases sync/async interoperation but can deadlock or panic at runtime when asynchrony is unavailable.
- For the reader: do not assume cancellation semantics carry over from one runtime to another.

### 20. Understanding Concurrency Bugs in Real-World Programs with Kotlin Coroutines `[full text, partial]`
- Bob Brockbernd, Nikita Koval, Arie van Deursen & Burcu Kulahcioglu Ozkan, 2024. ECOOP 2024, LIPIcs vol. 313, article 8, pp. 8:1-8:20. DOI 10.4230/LIPIcs.ECOOP.2024.8 (from the paper itself). One author is at JetBrains.
- Method: keyword-filtered commits from 7 popular open-source repositories (including IntelliJ IDEA, Firefox and Ktor); 1,353 commits reviewed by hand; **55** coroutine-related bugs kept.
- Findings: some bugs come from bridging synchronous and asynchronous code. Nested blocking calls such as `runBlocking` can cause deadlock. Other patterns break structured concurrency through improper scope passing and improper exception handling.
  > "While asynchronous functions can only be called on a coroutine and the syntax of suspendable functions helps function coloring by marking asynchronous functions, composing synchronous parts of the program with asynchronous functions remains a challenge to programmers inexperienced in asynchronous programming."
- Limits: selected bugs, so no bug *rate* and no comparison with threads. Classic data races were excluded.
- For the reader: the most relevant paper for Kotlin developers. Structured concurrency is a discipline that can still be broken.
- Companion: Elizarov, Belyaev, Akhin & Usmanov, "Kotlin coroutines: design and implementation", Onward! 2021, pp. 68-84. DOI 10.1145/3486607.3486751 `[abstract]`.

### 21. Understanding Real-World Concurrency Bugs in Go `[full text, partial]`
- Tengfei Tu, Xiaoyu Liu, Linhai Song & Yiying Zhang, 2019. ASPLOS 2019, pp. 865-878. DOI 10.1145/3297858.3304069. Cited 78.
- Numbers: 171 concurrency bugs from six projects (Docker, Kubernetes, etcd, CockroachDB, gRPC, BoltDB). 105 came from misused shared memory and 66 from misused message passing. Of the **85 blocking** bugs, around **58%** were caused by message passing.
  > "it is as easy to make concurrency bugs with message passing as with shared memory, sometimes even more."
- Limit: counts of fixed bugs, not normalised by how often each mechanism is used.
- For the reader: unstructured goroutines plus channels do not remove concurrency bugs; motivates scoped fibers and cancellation. The step to structured concurrency is our inference, not a tested result.

---

## 5. Evidence: languages, types and code quality

### 22. A Large Scale Study of Programming Languages and Code Quality in GitHub `[full text]`
- Baishakhi Ray, Daryl Posnett, Vladimir Filkov & Premkumar Devanbu, 2014. FSE 2014, pp. 155-165. DOI 10.1145/2635868.2635922. Cited 299. Revised in CACM 60(10):91-100, 2017, DOI 10.1145/3126905, which its authors say supersedes the 2014 version.
- Sample: 729 GitHub projects, 80 million SLOC, 29,000 authors, 1.5 million commits, 17 languages. Outcome: commits whose messages look like bug fixes. Regression controls for commits, age, size and developers.
- Result: functional languages associated with somewhat fewer bug-fix commits than procedural or scripting languages. **Language accounts for less than one percent of total deviance**; project activity dominates. Class coefficients against the all-language mean (log scale): functional-static-strong -0.25, functional-dynamic-strong -0.17, procedural-static-strong -0.06.
- Quotes:
  > "language design does have a significant, but modest effect on software quality."
  > "even these modest effects might quite possibly be due to other, intangible process factors, e.g., the preference of certain personality types for functional, static and strongly typed languages."

### 23. On the Impact of Programming Languages on Code Quality: A Reproduction Study `[full text]`
- Emery D. Berger, Celeste Hollenbeck, Petr Maj, Olga Vitek & Jan Vitek, 2019. ACM TOPLAS 41(4):1-24. DOI 10.1145/3340571, arXiv 1901.10220. Cited 64. Figures below are from the arXiv version (v2, April 2019).
- What they did: (a) repeated the analysis on the original data, "only partially successful"; (b) reanalysed it with cleaned data and stricter statistics.
- Numbers:
  - Only **4 of the original 11** language associations stayed statistically significant: C++ (more bug-fix commits) and Ruby, Clojure and Haskell (fewer). Scala dropped out once labelling uncertainty was included.
  - **36% of commits labelled bug fixes were not bug fixes**; 11% false negatives. Method: sampled commits, each judged by 3 of 10 developers.
  - Of 41 projects labelled TypeScript only 16 contained any (`.ts` files were often translation files), so TypeScript was dropped from the reanalysis.
- Quotes:
  > "only four languages are found to have a statistically significant association with defects, and even for those the effect size is exceedingly small."
  > "the practical difference in the future numbers of bug-fixing commits is small."
  > On Scala: "Our experience with Scala is that users freely mix functional and imperative programming."
- Wording trap: the paper later says "accuracy of classification is as low as 36%". The measured figure is a 36% **false-positive share**, not 36% accuracy. Use the former.

### 24. Rebuttal to Berger et al., TOPLAS 2019 `[full text, opening sections]`
- Baishakhi Ray, Prem Devanbu & Vladimir Filkov, 2019. arXiv 1911.07393. Not peer reviewed.
- Argues the replication "largely replicated our results", disputes the conservative Bonferroni correction, and still agrees on the substance:
  > "the effects (in a statistical sense) found in the data are small, and should be taken with caution, and that it is possible that an absence of effect is the correct interpretation."
- For the reader: the argument is over method and tone. **Both sides accept that there may be no effect.** That is the fair summary.

### 25. Applying Bayesian Analysis Guidelines to Empirical Software Engineering Data: The Case of Programming Languages and Code Quality `[full text, partial]`
- Carlo A. Furia, Richard Torkar & Robert Feldt, 2022. ACM TOSEM 31(3):1-38. DOI 10.1145/3490953, arXiv 2101.12591. Cited 32.
- Independent reanalysis of the same dataset. In their preferred model the 95% intervals for the language effect include zero for every language except TypeScript, whose data they consider shaky. Project-specific differences matter more.
  > 'the key question "which programming languages are more fault prone" does not admit a simple straightforward answer—not with the analyzed data at least.'

### 26. A Comparative Study of Programming Languages in Rosetta Code `[full text, partial]`
- Sebastian Nanz & Carlo A. Furia, 2015. ICSE 2015, pp. 778-788. DOI 10.1109/ICSE.2015.90, arXiv 1409.0252. Cited 88.
- Sample: 7,087 solutions to 745 small tasks in 8 languages (C, Go, C#, Java, F#, Haskell, Python, Ruby).
- Findings: functional and scripting solutions are more concise than procedural and OO ones; C is fastest on large inputs. Solutions running without error, of those that ran without timeout: Go 98% (of 389), Haskell 93% (of 376), C# 93% (of 246), F# 89% (of 215), C 87% (of 391), Ruby 86% (of 516), Java 85% (of 297), Python 85% (of 675).
- Note: **Go did best and F# was not significantly different from C or C#**, so this does not show a functional advantage. The authors credit compile-time checking.
- Limit: small puzzle solutions by self-selected contributors, not services.

### 27. An Empirical Study on the Impact of Static Typing on Software Maintainability `[full text]`
- Stefan Hanenberg, Sebastian Kleinschmager, Romain Robbes, Éric Tanter & Andreas Stefik, 2014 (online 2013). Empirical Software Engineering 19(5):1335-1382. DOI 10.1007/s10664-013-9289-1. Cited 71.
- Design: within-subject, Java versus Groovy (used as "dynamic Java"). 36 took part (30 students, 3 research associates, 3 practitioners); **33 finished**. Nine tasks; outcome is completion time.
- Results: static types helped on **6 of 9** tasks: 4 of 5 that needed unfamiliar classes and both type-error tasks. **No difference on both semantic-error tasks.**
- Limits: mostly students, small tasks, visible learning effects.
- For the reader: types work as documentation and catch type errors. Turning domain rules into types moves some logic errors into that category; that extension is an argument, not this study's result.

### 28. An Experiment about Static and Dynamic Type Systems: Doubts about the Positive Impact of Static Type Systems on Development Time `[abstract]`
- Stefan Hanenberg, 2010. OOPSLA 2010, pp. 22-35. DOI 10.1145/1869459.1869462. Cited 51.
- 49 subjects, 27 hours of working time, writing a parser. The static type system had "neither a positive nor a negative impact on an application's development time (under the conditions of the experiment)".

### 29. To Type or Not to Type: Quantifying Detectable Bugs in JavaScript `[full text]`
- Zheng Gao, Christian Bird & Earl T. Barr, 2017. ICSE 2017, pp. 758-769. DOI 10.1109/ICSE.2017.75. Cited 73.
- Method: sampled **400** fixed public bugs from GitHub JavaScript projects, went to the code just before the fix, and added type annotations by hand.
- Result: Flow 0.30 and TypeScript 2.0 each detected **60 of 400 (15%)**; 95% confidence interval 11.5%-18.5%. Together, 63.
- Wording: "15% of public bugs that had already survived testing and review", not "15% fewer bugs". The authors regard it as conservative because bugs caught during private development are not counted. It is a 2016-17 toolchain, before strict-mode TypeScript as used today.

### 30. A Controlled Experiment to Assess the Benefits of Procedure Argument Type Checking `[abstract]`
- Lutz Prechelt & Walter F. Tichy, 1998. IEEE TSE 24(4):302-312. DOI 10.1109/32.677186. Cited 53.
- 40 subjects, mostly CS PhD students, each writing one program in ANSI C and one in K&R C. Type-checked programs were delivered with significantly fewer interface defects, and programmers were more productive once familiar with the library.

---

## 6. Evidence: lambdas, streams, Optional and FP in practice

Searched without success: controlled or field studies of ZIO, Effect-TS or Cats Effect; user studies of effect handlers or monads; studies of whether `Optional` reduces null-pointer failures. Absence from these searches is not proof that none exist.

### 31. Imperative versus Declarative Collection Processing: An RCT on the Understandability of Traditional Loops versus the Stream API in Java `[abstract]`
- Nils Mehlhorn & Stefan Hanenberg, 2022. ICSE 2022, pp. 1157-1168. DOI 10.1145/3510003.3519016. Cited 6.
- 20 participants worked out the result of collection operations written as loops or streams. Streams gave significantly faster answers (p<.001, "large" effect) and significantly fewer errors, and were rated more readable.
- Unverified: an effect size of η²=.695 and a loop-to-stream time ratio of 178% appeared in a search-engine summary of the abstract, not in a text we read. Do not print them without checking.
- Limit: very small sample; reading, not writing or debugging.

### 32. An Empirical Study on the Impact of C++ Lambdas and Programmer Experience `[abstract]`
- Phillip Merlin Uesbeck, Andreas Stefik, Stefan Hanenberg, Jan Pedersen & Patrick Daleiden, 2016. ICSE 2016, pp. 760-771. DOI 10.1145/2884781.2884849. Cited 55.
- By its own account the first randomized controlled trial of C++11 lambdas against iterators. Students across the degree plus professionals wrote code to a test specification.
- Results: students were slower and less likely to finish with lambdas. More compiler errors, and more time on them. **Experience explained 45.7% of the variance in completion time** (that is experience, not lambdas).
- A related thesis abstract (OpenAlex) gives 56.37% of time spent on compile errors with lambdas versus 44.2% with iterators, explaining 3.5% of variance. That abstract is from the thesis, not the ICSE paper. **Participant count unverified** (full text closed).
  > "Results afford some doubt that lambdas benefit developers"
- Limit: C++ capture syntax is heavier than Java's or Kotlin's. The authors themselves point to "the syntax chosen for C++".

### 33. Comparing the Understandability of Iteration Mechanisms over Collections in Java `[abstract]`
- Bogumiła Hnatkowska & Bartosz Krych, 2023. Foundations of Computing and Decision Sciences 48(1):19-37. DOI 10.2478/fcds-2023-0002.
- 99 participants. Functional code was *perceived* as most understandable, but correctness confirmed that in only one case; in **the two examples rated most understandable, streams had the worst correctness**.
- Conclusion: best choice for filter-map-reduce; "should not be used in more complex tasks".
- For the reader: the single most useful caution. "Looks readable" and "was read correctly" differ.

### 34. Does the Introduction of Lambda Expressions Improve the Comprehension of Java Programs? `[abstract]`
- Walter Lucas, Rodrigo Bonifácio, Edna Dias Canedo, Diego Marcílio & Fernanda Lima, 2019. SBES 2019, pp. 187-196. DOI 10.1145/3350768.3350791. Cited 27.
- 66 before/after code pairs. Metrics showed **no** readability improvement, while surveyed practitioners said comprehension improved. The authors call the results "contradictory". Replacing anonymous inner classes is the clearest win.

### 35. Adoption: lambdas, streams and Optional in Java
- **Understanding the Use of Lambda Expressions in Java** `[full text, partial]`. Davood Mazinanian, Ameya Ketkar, Nikolaos Tsantalis & Danny Dig, PACMPL 1(OOPSLA), article 85, 2017. DOI 10.1145/3133909. Cited 70.
  - 241 open-source projects, 100,540 lambdas, 97 developers answering (27.6% of 351 emailed). About 90% of lambdas are method arguments; only 1% use currying. Developers cite readability and less duplication.
  - 57% of lambdas target custom rather than built-in functional interfaces. In a hand-checked sample of 656 custom interfaces, 14.48% had a method that needed to throw a checked exception, and 62.91% of those were identical to a built-in interface apart from the `throws` clause. Useful evidence that checked exceptions and Java's `Function` do not compose.
  - The abstract says lambdas per added line rose "two-fold" in 2016 over 2015, while the body says "increased by 204%" (which would be three-fold). Avoid the number, or say "at least doubled".
- **A Study on the Current Status of Functional Idioms in Java** `[full text, partial]`. Hiroto Tanaka, Shinsuke Matsumoto & Shinji Kusumoto, IEICE Trans. Inf. & Syst. E102.D(12):2414-2422, 2019. DOI 10.1587/transinf.2019MPP0002. Cited 10.
  - 100 most-starred Java projects on GitHub, history from September 2013 to April 2018. "Accepted" idioms: lambda 16%, stream and Optional 2-3% of projects. **"Accepted" means used in more than 1% of files**, not "used at all". Main reason given for rejection: compatibility with older Java versions.
  - Dated: do not present as current usage.
- **An Empirical Study on the Use and Misuse of Java 8 Streams** `[abstract]`. Raffi Khatchadourian, Yiming Tang, Mehdi Bagherzadeh & Baishakhi Ray, FASE 2020, LNCS, pp. 97-118. DOI 10.1007/978-3-030-45234-6_5. Cited 24.
  - 34 projects, 5.53 million lines, 719 patches examined by hand. Streams are pervasive; parallel streams are "not widely used"; performance "accounted for the majority of fixes". Category percentages were not accessible.

### 36. JEDI: Java Evaluation of Declarative and Imperative Queries `[full text, partial]`
- Filippo Schiavio & Walter Binder, 2026. ICSE 2026, pp. 1545-1557. DOI 10.1145/3744916.3773165, arXiv 2605.23543.
- Benchmark suite that converts TPC-H SQL queries into stream and loop versions of Java. States that "the Stream API is often slower than equivalent imperative code", citing earlier work.
- Numbers: rewriting the *stream* code (fusing adjacent filters, joining with `mapMulti`) gave a geometric-mean speedup of 1.48x on Intel and 1.34x on ARM **over naive stream code**, on the JDK. This is stream versus stream, not stream versus loop. Dataset 1 GB, in memory.

### 37. Profiling and Optimizing Java Streams `[abstract]`
- Eduardo Rosales, Matteo Basso, Andrea Rosà & Walter Binder, 2023. The Art, Science, and Engineering of Programming 7(3), article 10. DOI 10.22152/programming-journal.org/2023/7/10, arXiv 2302.10006.
- Stream overhead comes mainly from extra object allocation and virtual calls. Changing a few lines sped up two Renaissance benchmark workloads by up to 5x (best case).

### 38. Combining Functional and Imperative Programming for Multicore Software: An Empirical Study Evaluating Scala and Java `[abstract]`
- Victor Pankratius, Felix Schmidt & Gilda Garretón, 2012. ICSE 2012, pp. 123-133. DOI 10.1109/ICSE.2012.6227200. Cited 25.
- 13 programmers, three projects, each in both languages (39 Scala and 39 Java programs).
- Scala was more compact and had comparable average run time; Java scaled better on parallel hardware. It "clearly refute[s] other claims of Scala on lower programming effort and lower debugging effort".
- For the reader: the closest thing found to a controlled Scala-versus-Java comparison, and it does **not** favour FP on effort. Small sample, 2012 tooling, no effect system.

### 39. On the Bug-proneness of Structures Inspired by Functional Programming in JavaScript Projects `[full text, partial]`
- Fernando Alves, Delano Oliveira, Fernanda Madeiral & Fernando Castor, 2022. arXiv 2206.08849. Peer-reviewed venue unverified.
- 91 GitHub repositories, over 22 million lines. Asks whether FP-style constructs are removed in bug-fix commits less often than in other commits.
- Less likely to be removed in bug fixes: recursion 37.77%, callbacks and promises 17.38%, higher-order functions 6.89%, lazy evaluation 4.16%. **Immutability was the exception: no such effect.**
- Limit: "removed in a bug-fix commit" is a weak proxy, and the higher-order-function effect is small.

### 40. The Impact of Mutability on Cyclomatic Complexity in Java `[full text]`
- Marat Bagaev, Alisa Khabibrakhmanova, Georgy Sabaev & Yegor Bugayenko, 2024. arXiv 2410.10425. Preprint.
- 862,446 classes from 1,000 repositories: 493,382 immutable, 369,064 mutable. Mean class complexity 6.5 versus 19.8; median 2.0 versus 5.0.
- **Weak evidence.** Complexity is summed over each class and class size is not controlled for, so immutable classes may simply be smaller. "Immutable" means only that all instance fields are `final`. The correlation between complexity and the *share* of final fields is about zero (0.0003 and -0.0204). It measures complexity, not defects. Best used as an example of how not to argue for immutability.

### 41. Glacier: Transitive Class Immutability for Java `[abstract]`
- Michael Coblenz, Whitney Nelson, Jonathan Aldrich, Brad Myers & Joshua Sunshine, 2017. ICSE 2017, pp. 496-506. DOI 10.1109/ICSE.2017.52. Cited 22.
- User study with 20 participants. Those using `final` "were unable to express immutability correctly" even after instruction, and all of them wrongly mutated immutable state in the change tasks. Almost all who used Glacier succeeded.
- Predecessor: Coblenz, Sunshine, Aldrich, Myers, Weber & Shull, "Exploring language support for immutability", ICSE 2016, pp. 736-747, DOI 10.1145/2884781.2884798 `[full text, partial]`, based on interviews with 8 experienced engineers.
- For the reader: strong support for a practical point. `final` and `val` protect the reference, not the object. Applies to Kotlin's read-only `List` as well, by our inference.

### 42. Quantifying and Explaining Immutability in Scala `[full text]`
- Philipp Haller & Ludvig Axelsson, 2017. PLACES 2017, EPTCS 246:21-27. DOI 10.4204/EPTCS.246.5.
- Share of classes, traits and objects judged **mutable**: standard library 47.7% (of 1,867), Akka 18.3% (of 1,117), ScalaTest 23.4% (of 2,194), Signal/Collect 40.2% (of 276).
- For the reader: real Scala mixes mutable and immutable code. Case classes are far less often mutable. The analysis is conservative in places (unknown parents may count as mutable).

---

## 7. Evidence: error handling

### 43. Simple Testing Can Prevent Most Critical Failures: An Analysis of Production Failures in Distributed Data-Intensive Systems `[full text]`
- Ding Yuan, Yu Luo, Xin Zhuang, Guilherme Renna Rodrigues, Xu Zhao, Yongle Zhang, Pranay U. Jain & Michael Stumm (University of Toronto), 2014. 11th USENIX OSDI, starting p. 249. No DOI. https://www.usenix.org/conference/osdi14/technical-sessions/presentation/yuan
- Sample: **198** user-reported failures, randomly sampled from severe tickets (2010 or later) of Cassandra (40), HBase (41), HDFS (41), Hadoop MapReduce (38) and Redis (38). **48 were catastrophic**, meaning they affected all or most users. The first four systems are Java; Redis is C. 73 failures were reproduced by hand.

| Figure | Denominator | Meaning |
|---|---|---|
| 92% | 48 catastrophic failures (all but 4) | result of incorrect handling of non-fatal errors that software had explicitly signalled |
| 25% | non-catastrophic failures (150, by subtraction) | involve incorrect error handling; the comparison group |
| 35% | 48 catastrophic | trivial mistakes: empty or log-only handler, aborting on an overly general exception, or `TODO`/`FIXME` in the handler |
| 25% | 48 catastrophic | ignored an explicit error (part of the 35%) |
| 23% | 48 catastrophic | system-specific, but exposed by 100% statement coverage of the handling code |
| 58% | 48 catastrophic | 35% + 23%: detectable by simple testing of error-handling code |
| 77% | 198 failures | can be reproduced by a unit test |
| 98% | 198 failures | guaranteed to manifest on no more than 3 nodes |
| 74% | 198 failures | deterministic (147) |

- Their checker Aspirator, run on 9 systems, reported 121 new bugs and 379 bad practices, plus 115 false positives (19% of warnings). 143 were fixed or confirmed by developers. It would have prevented 33% of the catastrophic failures in the four Java systems.
- Quotes:
  > "almost all (92%) of the catastrophic system failures are the result of incorrect handling of non-fatal errors explicitly signaled in software."
  > "the Java compiler forces developers to catch all the checked exceptions ... However, we found they were often simply sloppy in handling these errors."
- **The uncomfortable point.** In all but one case developers *had* checked for the error. The failure was in what the handler did. Typed errors make an error visible; they do not make `catchAll(_ => ZIO.unit)` correct. The authors recommend a checker, review of handler code and targeted testing, not a language change.
- Limits: five data-intensive systems, 2010-2014, 48 catastrophic cases, severe tickets only. Margin of error 6.9% at 95% confidence for the 198; the paper gives none for the 48, where it would be wider.

### 44. Exceptional Situations and Program Reliability `[full text, partial]`
- Westley Weimer & George C. Necula, 2008. ACM TOPLAS 30(2), article 8, 51 pages. DOI 10.1145/1330017.1330019. Cited 55. Earlier: "Finding and preventing run-time error handling mistakes", OOPSLA 2004, pp. 419-431, DOI 10.1145/1028976.1029011 `[abstract]`.
- Static analysis of **27 Java programs, over 5 million lines**: over **1,300** exception-handling defects, all of the "failed to release a resource or clean up" kind (sockets, files, database handles). The 2004 paper: over 800 mistakes in almost 4 million lines. The two samples probably overlap; do not add them.
- Exception-handling blocks were only 1%-5% of program text, but 3%-46% was reachable from them.
- In two follow-ups, 44-45% of reported defects were considered real by developers.
- Proposes "compensation stacks", which record clean-up obligations at run time.
- For the reader: a clear ancestor of `try-with-resources`, `ZIO.acquireRelease`, `Scope` and saga compensation (Garcia-Molina & Salem, "Sagas", SIGMOD 1987, pp. 249-259, DOI 10.1145/38713.38742 `[metadata]`). The study predates Java 7's `try-with-resources`. No influence on ZIO is documented; say "same idea", not "derived from".

### 45. Studying the Relationship between Exception Handling Practices and Post-release Defects `[abstract]`
- Guilherme B. de Pádua & Weiyi Shang, 2018. MSR 2018, pp. 564-575. DOI 10.1145/3196398.3196435. Cited 18.
- Three Java and C# projects. Exception-flow characteristics in Java projects relate significantly to post-release defects, but **most of the 17 anti-patterns were not significant**. Tempers simple claims about exception "smells".

### 46. Analysis of Exception Handling Patterns in Java Projects `[abstract]`
- Suman Nakshatri, Maithri Hegde & Sahithi Thandra, 2016. MSR 2016, pp. 500-503. DOI 10.1145/2901739.2903499. Cited 24.
- Reports that "most programmers ignore checked exceptions and leave them unnoticed". Short paper; the percentages were not seen.

---

## 8. Evidence: property-based testing

### 47. QuickCheck: A Lightweight Tool for Random Testing of Haskell Programs `[full text, partial]`
- Koen Claessen & John Hughes, 2000. ICFP 2000, pp. 268-279. DOI 10.1145/351240.351266. Cited 764.
- Claim: state properties as functions and check them on random input. The original was a single module of about 300 lines.
  > "pure functions are much easier to test than side-effecting ones, because one need not be concerned with a state before and after execution."
  (introduced by "It is generally accepted that", so an assumption, not a result)

### 48. Property-Based Testing in Practice `[full text]`
- Harrison Goldstein, Joseph W. Cutler, Daniel Dickstein, Benjamin C. Pierce & Andrew Head, 2024. ICSE 2024, pp. 1-13. DOI 10.1145/3597503.3639581. Cited 51.
- Method: 30 in-depth interviews with experienced PBT users at **one company, Jane Street** (OCaml). 26 testers, 4 tool maintainers.
- Findings: 10/30 said PBT found bugs that other methods had missed; 9/30 explicitly said it raised confidence; 17/30 described differential properties (comparing with a reference implementation), 11/30 round-trip properties. Costs: **16/30 said writing specifications slowed them down**.
  > "the bugs are always going to happen in cases you didn't think of" (P21)
  > "I think the most common failure mode is actually not knowing what properties to test." (P4)
- Limits: counts are of who *mentioned* something, so do not turn 10/30 into "a third of developers". Expert users in a favourable culture; the authors say novices are under-reported.
- For the reader: start with round-trip (serialise then deserialise) and differential (old versus new implementation) properties.

### 49. An Empirical Evaluation of Property-Based Testing in Python `[full text, partial]`
- Savitha Ravi & Michael Coblenz, 2025. PACMPL 9(OOPSLA2):3897-3923, article 412. DOI 10.1145/3764068. Cited 5.
- 426 Python projects using Hypothesis; mutation testing on **40** of them (the first 40, by name, that would run), with 100 random mutations each.
- Results: on average each property-based test killed about **50 times** as many mutants as the average unit test. 55% of mutations found were found on the first input, 76% within 20, 86% within 100.
- **Read carefully.** This is per *test*, and a property-based test runs many inputs. The authors call it "a weak association" (Cramér's V 0.05), do not measure effort, and do not claim causation. Mutants are synthetic faults. Do not write "50 times more effective at finding bugs".

### 50. Property-based Testing in Python: Empirical Insights `[abstract]`
- Isadora de Oliveira, Arthur Lisboa Corgozinho, Henrique Rocha & Marco Tulio Valente. Empirical Software Engineering 32(1), online 24 August 2026. DOI 10.1007/s10664-026-10953-w.
- 367 property-based tests from 244 projects: test-oracle properties lead (29.97%), median 14 lines. In 213 Stack Overflow posts, the largest difficulty was data-generation strategies (36.62%).

### 51. Using Lightweight Formal Methods to Validate a Key-Value Storage Node in Amazon S3 `[full text, partial]`
- James Bornholt, Rajeev Joshi, Vytautas Astrauskas, Brendan Cully, Bernhard Kragl, Seth Markle, Kyle Sauri, Drew Schleit, Grant Slatton, Serdar Tasiran, Jacob Van Geffen & Andrew Warfield, 2021. SOSP 2021, pp. 836-850. DOI 10.1145/3477132.3483540. Cited 70.
- ShardStore is over 40,000 lines of Rust. Small executable reference models (1% of the implementation code; for an LSM tree, a hash map) are compared with the real system using property-based tests, alongside other techniques.
- Numbers: **16 issues prevented from reaching production**, including crash-consistency and concurrency bugs. Models and harnesses together are 13% of the code base and 20% of the size of the implementation. 18% of harness code was last edited by engineers without formal-methods expertise.
- Limits: an experience report by the team; no control group. Other methods (such as model checking) contributed, so do not credit all 16 to property-based testing.
- For the reader: the best backend example. Test a repository against an in-memory `Map`.

---

## 9. Threads for the planner

- **Honest thesis.** The case for FP rests on reasoning, composition and visible failure, plus specific practices with some evidence: typed errors with *tested* handlers, resource scoping, property-based tests, and streams for simple pipelines. It does not rest on proven lower bug rates.
- **Tension to use, not hide.** Yuan (43) shows checked errors were still mishandled. Checked exceptions (16, 46) show that forcing developers to acknowledge errors can breed ritual swallowing. Typed error channels must answer this.
- **Readability.** 31 against 32 and 33: the disagreement is explained in part by task (reading or writing), language and complexity. That explanation is ours.
- **Timeline.** Backus 1978, Lucassen & Gifford 1988, Hughes 1989, Moggi 1989/1991, Wadler 1990-1995, Liang et al. 1995, QuickCheck 2000, Awkward Squad 2001, Plotkin & Pretnar 2009, Extensible Effects 2013, Koka 2014, OCaml handlers 2021, capture tracking of the Scala collections 2025.

## 10. Collection limits

- Closed or blocked full texts, abstract only: 28, 30, 31, 32, 33, 34, 38, 41, 45, 46, and the streams study in 35.
- Unverified items to resolve before printing: Bagwell's year; the "illegal states unrepresentable" wording in Minsky 2011; sample size in 32; effect size in 31; DOI of 6.
- No empirical study of ZIO, Effect-TS or Cats Effect was found, and none measuring the effect of immutability on defects directly.
