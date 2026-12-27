# Paper research: JVM performance optimization

- Retrieved: 2026-12-26. Genre: tech-book. Book language: en.
- 25 core papers, plus 4 supplementary and 4 leads.
- **Access** states what was read. "Full text" means the PDF text was extracted and the figures below were located in it (relevant sections, not every page). "Abstract only" means no figure beyond the abstract may be cited.
- Venue, year and DOI were looked up in OpenAlex/Crossref. Citation counts are OpenAlex, 2026-12-26.
- Block quotes are verbatim, apart from line-break hyphens and bracketed notes. Everything else is paraphrase.

## Where each paper fits

| Book topic (workshop checklist) | Papers |
|---|---|
| Memory to CPU and back, cache behaviour | 1, 2 |
| Memory-efficient code, live set reduction | 3, 4, JEP note |
| Allocation churn and what the JIT removes | 5, 6 |
| GC fundamentals, collector phases | 7, 8, 9, 10, 11 |
| Choosing and tuning a collector, heap sizing | 12, 13, 14, 15, 24, S1-S4 |
| Leak diagnosis by growth, staleness, dominators | 16, 17, 18 |
| Measurement, bias, benchmarking, warmup | 19, 20, 21, 24 |
| Profiling fundamentals and profiler problems | 22, 23, 23b |
| Latency and throughput | 25, 13, 14, 24 |

## Conflicts and traps to handle in the text

1. **Low pause is not low latency.** Papers 13, 14 and 24 each show concurrent collectors with shorter pauses but worse request latency on some workloads. These are DaCapo results at heaps of 1.3x to 6x the minimum on otherwise idle machines. Do not generalise to "ZGC is slow".
2. **Most of these ZGC results predate generational ZGC.** Papers 11 and 13 study non-generational ZGC; 14 uses OpenJDK 11. Paper 24 (OpenJDK 21) plots GenZGC in its h2 latency figure, but its five-collector overhead figure does not include it. S2 uses JDK 24, where generational is the only mode.
3. **"GC needs 5x the memory" is over-quoted.** Paper 12 is a 2005 simulation of Jikes RVM on PowerPC with oracle-inserted `free` calls. Use it for the shape of the curve, and 13/24 for modern magnitudes.
4. **Profiler papers use small single-threaded programs.** 23 and 23b use the Are We Fast Yet suite, not services with thread pools and I/O.
5. **The memory wall forecast was a scenario, not a measurement.** The authors said it was probably wrong (paper 1).
6. **"Best of N" appears in a source we may quote.** The Disruptor paper (2) reports best of 3 runs, which paper 19 argues against. It also comes from the product's authors.

---

# A. Memory, CPU and memory-efficient code

## 1. Hitting the Memory Wall: Implications of the Obvious
- Wm. A. Wulf, Sally A. McKee. ACM SIGARCH Computer Architecture News 23(1), 20-24, 1995 (note dated December 1994). DOI 10.1145/216585.216588. Cited by 2623.
- Link: https://doi.org/10.1145/216585.216588 | UVA report CS-94-48: https://libraopen.lib.virginia.edu/public_view/k35694375
- Access: full text (archived course copy; the UVA repository refused automated download).
- Finding: average access time is `t_avg = p*t_c + (1-p)*t_m`. Even with a tiny miss rate, a growing CPU/DRAM gap makes the miss term dominate.
- Numbers: **projections** assuming a miss cost of 4 cycles, miss rate of 1% or less, DRAM +7%/year and CPU +80%/year: 1.52 cycles per access in 2000, 8.25 in 2005, 98.8 in 2010. The "wall" is `t_avg` above 5 cycles, because they assume 20% of instructions touch memory.
- Quote: "Our prediction of the memory wall is probably wrong too" (p. 22, scan spacing normalised).
- Use: open the memory-to-CPU chapter with the formula and let readers plug in their own miss rate. Do not print the 2010 figure as fact. Counterpoint: Anton Ertl, "The Memory Wall Fallacy", argues the fixed compulsory miss rate is the flaw, https://www.complang.tuwien.ac.at/anton/memory-wall.html

## 2. Disruptor: High performance alternative to bounded queues
- Martin Thompson, Dave Farley, Michael Barker, Patricia Gee, Andrew Stewart. LMAX **technical paper, not peer reviewed**, v1.0, May 2011. No DOI.
- Link: https://lmax-exchange.github.io/disruptor/files/Disruptor-1.0.pdf
- Access: full text.
- Finding: queue head, tail and size fields are write-contended and often share a cache line. Pre-allocating a ring buffer and giving each value a single writer removes contention and garbage.
- Numbers:
  - Incrementing a 64-bit counter 500 million times on a 2.4 GHz Westmere EP: 300 ms single thread; 10,000 ms with an uncontended lock; 224,000 ms with two threads and a lock; 5,700 ms CAS; 30,000 ms two threads CAS; 4,700 ms volatile write (Table 1).
  - Three-stage pipeline, mean latency per hop: 52 ns vs 32,757 ns for `ArrayBlockingQueue` (Java 1.6.0_25, 2.2 GHz Core i7-2720QM; Table 3).
  - Unicast throughput: 25,998,336 vs 5,339,256 ops/s (Nehalem 2.8 GHz, best of 3 runs; Table 2).
- Quote: "if two variables are in the same cache line, and they are written to by different threads, then they present the same problems of write contention as if they were a single variable" (section 3.4).
- Use: false-sharing sidebar and the cost ladder from plain write to contended lock. Re-measure with JMH on a current JDK; the locks and hardware are 2011 vintage.

## 3. The Causes of Bloat, The Limits of Health
- Nick Mitchell, Gary Sevitsky (IBM Research). OOPSLA 2007, 245-260. DOI 10.1145/1297027.1297046. Cited by 118.
- Link: https://doi.org/10.1145/1297027.1297046
- Access: full text.
- Finding: judge a data structure by the ratio of actual data to overhead (headers, pointers, nulls, collection glue), not by size. Some designs have a ceiling that no amount of data amortises.
- Numbers:
  - Nested `LinkedList`s with fan-out 1000 around objects holding one byte field: actual data never exceeds 10%.
  - Application S (a planning system at prototype stage), a 43.5 MB edge index with about 148,000 edges: 6% actual data, 74% collection cost (Table 9).
  - Replacing its 2-element `ArrayList` key with a `Pair` class: 4.9 MB to a **computed** 1.7 MB (Table 10).
  - Application Q: 234 MB actual data out of 780 MB live.
  - Corpus: real-application snapshots of 50 MB to 2 GB, up to 20-40 million live objects.
- Caveat: 2007 layouts (12-byte headers and 4-byte pointers on 32-bit; `char[]`-backed `String`). Recompute every layout with JOL.
- Use: the backbone of the memory-efficient chapter. "What fraction of this structure is your data?" is a question readers can ask of any heap dump. The `Pair` refactor is a ready before/after example.

## 4. Chameleon: Adaptive Selection of Collections
- Ohad Shacham, Martin Vechev, Eran Yahav. PLDI 2009, 408-418. DOI 10.1145/1542476.1542522. Cited by 100.
- Link: https://csaws.cs.technion.ac.il/~yahave/papers/pldi09.pdf
- Access: full text.
- Finding: profile how collections are used per allocation context, then choose implementation and initial capacity.
- Numbers (IBM J9, small benchmark set; metric is the minimum heap needed to run):
  - TVLA: 53.95% smaller after replacing `HashMap`s from seven contexts with `ArrayMap`s. In a separate experiment on the top 5 allocation sites, minimum heap fell 50% and run time went from 49 to 19 minutes.
  - bloat: about 25% of the heap at one point was `LinkedList$Entry` heads of empty lists; making the allocation lazy cut minimum heap by 56%.
  - Fully automatic replacement slowed TVLA by 35% and PMD by 6x.
- Caveat: the often-quoted "90% of collection space is overhead" is cited there from another study, about "some production systems", as a worst case. `LinkedList` layout has changed since 2009.
- Use: evidence that empty and tiny collections are the first thing to look for, with allocation-site grouping as the method.

## 5. Escape Analysis for Java
- Jong-Deok Choi, Manish Gupta, Mauricio Serrano, Vugranam C. Sreedhar, Sam Midkiff (IBM). OOPSLA 1999, 1-19. DOI 10.1145/320384.320386. Cited by 531.
- Link: https://doi.org/10.1145/320384.320386
- Access: full text.
- Finding: a connection graph shows whether an object escapes its method (stack-allocatable) or its thread (locks removable).
- Numbers (ten benchmarks, static IBM compiler, 333 MHz PowerPC): stack-allocatable objects above 70% in three of ten, **median 19%**; lock operations eliminated 11-92%, median 51%; execution time reduced 2-23%, median 7%.
- Use: explain "escape" with two questions: does it leave the method, does it leave the thread? Quote the medians, not the maxima.

## 6. Partial Escape Analysis and Scalar Replacement for Java
- Lukas Stadler, Thomas Wuerthinger, Hanspeter Moessenboeck. CGO 2014, 165-174. DOI 10.1145/2544137.2544157. Cited by 133.
- Link: https://www.ssw.uni-linz.ac.at/Research/Papers/Stadler14/Stadler2014-CGO-PEA.pdf
- Access: full text.
- Finding: classic escape analysis is all-or-nothing, so one unlikely escaping branch defeats it. Partial escape analysis allocates only on the branch that escapes.
- Numbers (Graal, vs Graal with no escape analysis): up to 58.5% fewer allocated bytes and 33% more iterations/minute, both on ScalaDaCapo factorie. jython got 2.1% slower.
- HotSpot comparison (section 6.2): average gain from enabling HotSpot server-compiler EA vs Graal PEA was 0.9% vs 2.2% on DaCapo, 7.4% vs 10.4% on ScalaDaCapo, 5.4% vs 8.7% on SPECjbb2005. The authors warn that the cause is hard to separate from the rest of the compiler.
- Use: explains why an object passed to a rarely taken logging or error branch still allocates under C2. Tempers "the JIT will remove it".

### Note: compact object headers (not a paper)
No peer-reviewed evaluation of Lilliput/compact headers was found. Primary sources, read directly:
- JEP 450 (JDK 24, experimental): headers go from 96-128 bits to 64 bits. Says many workloads average 32-64 byte objects, so more than 20% of live data can be headers. https://openjdk.org/jeps/450
- JEP 519 (JDK 25, product feature, not default): SPECjbb2015 used 22% less heap and 8% less CPU time "in one setting"; 15% fewer collections "in another setting". https://openjdk.org/jeps/519
- JEP 534 (**JDK 27, on by default**): https://openjdk.org/jeps/534
- These are proponents' figures with undisclosed settings; attribute them to the JEP.

---

# B. Garbage collection

## 7. A Real-Time Garbage Collector Based on the Lifetimes of Objects
- Henry Lieberman, Carl Hewitt (MIT). Communications of the ACM 26(6), 419-429, 1983. DOI 10.1145/358141.358147. Cited by 650.
- Link: https://doi.org/10.1145/358141.358147 | MIT AI Memo 569a: https://dspace.mit.edu/handle/1721.1/6335
- Access: full text.
- Finding: divide the heap into regions by age and collect young regions more often, so storage cost is proportional to object lifetime ("renting" memory rather than "buying" it).
- **No measurements.** The paper asks readers to collect lifetime data: "If there is a high proportion of short-lived objects, our proposals become advantageous." (section 9)
- Use: the rent-versus-buy analogy, credited. Present it as the proposal, with Ungar (8) as the measured evidence.

## 8. Generation Scavenging: A Non-disruptive High Performance Storage Reclamation Algorithm
- David Ungar (UC Berkeley). ACM SIGSOFT/SIGPLAN Software Engineering Symposium on Practical Software Development Environments, 157-167, 1984. DOI 10.1145/800020.808261. Cited by 449.
- Link: https://people.cs.umass.edu/~emery/classes/cmpsci691s-fall2004/papers/p157-ungar.pdf
- Access: full text.
- Finding: copy only the survivors of a small new space through two survivor spaces, then tenure. The layout is still recognisable in HotSpot.
- Numbers (Berkeley Smalltalk on a SUN workstation, 32 scavenges): 1.5% of user CPU time, down from 13% with reference counting; pauses median 150 ms, 90th percentile 220 ms, max 330 ms (excluding the first six scavenges); 140 KB new space plus 28 KB survivor space; 9.1 KB tenured of 3,900 KB reclaimed. Prematurely tenured objects were 0.2% of all garbage.
- Quote: "Young objects die young. Therefore a reclamation algorithm should not waste time on old objects." (section 10)
- Use: origin of eden/survivor/tenuring. The "tenuring problem" (section 8.4) introduces premature promotion.

## 9. Garbage-First Garbage Collection
- David Detlefs, Christine Flood, Steve Heller, Tony Printezis (Sun). ISMM 2004, 37-48. DOI 10.1145/1029873.1029879. Cited by 291.
- Link: https://doi.org/10.1145/1029873.1029879
- Access: full text (archived course copy).
- Finding: equal-sized regions, per-region remembered sets, SATB marking, and a cost model that picks as many high-garbage regions as fit the pause goal. The goal is explicitly soft: no more than x ms of GC in any y ms slice, best effort.
- Numbers (8-way 750 MHz UltraSPARC III):
  - SPECjbb, 512 MB heap, goal 150 ms per 450 ms: goal violated in 1.63% of time slices vs 23.93% for CMS with a young generation sized for that goal (Table 1).
  - Telco: under 0.5% of slices violated in most cases and under 0.7% in all.
  - CMS throughput was 5-10% higher on SPECjbb and 3-4% higher on telco.
  - Remembered sets: 20.5% of a 1024 MB heap on SPECjbb, 1.0% of 500 MB on telco (Table 3).
- Quote: "many customers are quite willing to trade off some amount of throughput for more predictable soft real-time goal compliance" (section 4.3).
- Use: explains `MaxGCPauseMillis` as a target fed to a cost model, not a guarantee. Raising the pause limit improved throughput in the original data too.

## 10. Shenandoah: An Open-Source Concurrent Compacting Garbage Collector for OpenJDK
- Christine H. Flood, Roman Kennke, Andrew Dinn, Andrew Haley, Roland Westrelin (Red Hat). PPPJ 2016, 1-9. DOI 10.1145/2972206.2972210. Cited by 86.
- Link: https://doi.org/10.1145/2972206.2972210
- Access: **abstract only**, plus the authors' slides: https://www.dcs.gla.ac.uk/~jsinger/pdfs/sicsa_openjdk/ShenandoahTake3.pdf
- Finding: region-based collector with SATB concurrent marking and concurrent compaction through Brooks-style indirection pointers; pause length is independent of live data size.
- Numbers: none verified. The slides state a **goal** of under 10 ms pauses for 100 GB+ heaps, not a result.
- Caveat: the 2016 design predates later barrier changes and generational mode; check the current OpenJDK docs before describing internals.
- Use: contrast with G1. G1 copies while the application is stopped; Shenandoah copies while it runs and pays in barriers.

## 11. Deep Dive into ZGC: A Modern Garbage Collector in OpenJDK
- Albert Mingkun Yang, Tobias Wrigstad. ACM TOPLAS 44(4), 1-34, 2022. DOI 10.1145/3538532. Cited by 42.
- Link: https://doi.org/10.1145/3538532 (open access; automated download was refused)
- Access: **abstract only**.
- Finding: high-level description of non-generational ZGC as a region-based, mostly concurrent, parallel, mark-evacuate collector, with a SPIN model of the races between mutators and GC threads. The stated aim is pauses that do not grow with heap size.
- Numbers: none verified; the abstract reports none beyond a 25 KLOC code size.
- Use: further-reading pointer for coloured pointers and load barriers. It does not describe the generational ZGC readers now run.

## 12. Quantifying the Performance of Garbage Collection vs. Explicit Memory Management
- Matthew Hertz, Emery D. Berger. OOPSLA 2005, 313-326. DOI 10.1145/1094811.1094836. Cited by 136.
- Link: https://people.cs.umass.edu/~emery/pubs/gcvsmalloc.pdf
- Access: full text.
- Finding: GC cost is a time-space curve. Extra heap buys back CPU.
- Numbers (GenMS, a generational collector with a mark-sweep mature space, vs reachability-oracle explicit management, average over eight benchmarks): matches at 5x the memory, 17% slower at 3x, nearly 70% slower at 2x. When paging, an order of magnitude slower.
- Caveat: simulated PowerPC, Jikes RVM 2.3.2. Paper 13 says the analysis is "now somewhat dated".
- Use: the first plot in the heap-sizing chapter (redrawn, credited), then the modern data from 13. The paging result is why heap must stay below physical memory.

## 13. Distilling the Real Cost of Production Garbage Collectors
- Zixian Cai, Stephen M. Blackburn, Michael D. Bond, Martin Maas. ISPASS 2022, 46-57. DOI 10.1109/ISPASS55109.2022.00005. arXiv 2112.07880. Cited by 43.
- Link: https://arxiv.org/abs/2112.07880
- Access: full text.
- Finding: subtract the visible pause cost, take the cheapest remainder across collectors as a baseline, and report each collector's lower-bound overhead (LBO). Pauses alone hide most of the cost of concurrent collectors.
- Setup: OpenJDK 17, geometric mean of 16 DaCapo benchmarks, 8-core i9-9900K, 20 invocations.

| Collector | Time overhead 2.4x heap | CPU cycles 2.4x | Time 6.0x | CPU cycles 6.0x | Wall time in STW pauses 2.4x |
|---|---|---|---|---|---|
| Serial | 14% | 6% | 9% | 4% | 3.7% |
| Parallel | 7% | 12% | 3% | 5% | 2.1% |
| G1 | 11% | 17% | 6% | 9% | 1.6% |
| Shenandoah | 64% | 54% | 23% | 33% | 0.2% |
| ZGC (non-generational) | 82% | 92% | 23% | 34% | 0.1% |

(Tables VI, VII, X. Heap is a multiple of each benchmark's minimum. Overheads are lower bounds.)
- Also: on lusearch at 3.0x heap, Shenandoah and ZGC had query latencies worse by factors of 10-100x despite generally shorter pauses, because allocation outran the collector and mutators were throttled.
- Quote: "low pause times do not automatically confer low application latencies" (p. 10).
- Use: the central table for "choosing a collector". Pair it with a reader exercise: measure CPU time and request latency, not just the GC log's pause column.

## 14. Low-Latency, High-Throughput Garbage Collection (LXR)
- Wenyu Zhao, Stephen M. Blackburn, Kathryn S. McKinley. PLDI 2022, 76-91. DOI 10.1145/3519939.3523440. arXiv 2210.17175 (extended version, the one read). Cited by 47.
- Link: https://arxiv.org/abs/2210.17175
- Access: full text.
- Finding: brief, regular stop-the-world reference counting with little copying can beat concurrent evacuation on both throughput and tail latency.
- Numbers (OpenJDK 11, Table 1, lusearch at a tight 1.3x heap):

| Collector | QPS | 99.99% query latency | 99% GC pause |
|---|---|---|---|
| G1 | 112 K | 15.9 ms | 0.9 ms |
| Shenandoah | 15 K | 127.8 ms | 0.3 ms |
| LXR | 119 K | 13.1 ms | 1.4 ms |
| Shenandoah, 10x heap | 170 K | 16.6 ms | 0.6 ms |

- Across 17 workloads at a moderate heap: throughput 4% above G1 and 43% above Shenandoah.
- Follow-up: Zhao et al., "Advancing Performance via a Systematic Application of Research and Industrial Best Practice", OOPSLA 2025, DOI 10.1145/3764118. The optimised LXR beats G1 by 10.8% (geometric mean throughput, 2x minimum heap), and the authors state it "is not yet in production". It also reports that the original LXR-versus-G1 comparison gave only 1% when repeated in a slightly different environment, so do not quote the 4% alone.
- Use: Table 1 is the cleanest demonstration that the shortest pause can come with the worst latency, and that headroom (10x) rescues a concurrent collector. LXR is not something readers can switch on in stock OpenJDK.

## 15. Heap Size Adjustment with CPU Control
- Sanaz Tavakolisomeh, Marina Shimchenko, Erik Oesterlund, Rodrigo Bruno, Paulo Ferreira, Tobias Wrigstad. MPLR 2023, 114-128. DOI 10.1145/3617651.3622988. Cited by 4.
- Link: https://uu.diva-portal.org/smash/get/diva2:1838462/FULLTEXT01.pdf
- Access: full text.
- Finding: let the developer set a target GC CPU overhead and have ZGC size the heap, instead of guessing `-Xmx`.
- Numbers (modified ZGC, geometric mean across the benchmarks, vs manually sized vanilla ZGC): a 15% GC CPU target cut memory 51% for 3% more execution time and 3% more energy. Outlier: Sunflow used 96% less memory but ran 15% slower.
- Caveat: a research prototype. Batik, Jython and Pmd were left out of the results. Do not present the target as an existing JVM flag.
- Use: reframes heap sizing as "how much CPU am I willing to spend on GC?". Notes that OpenJDK defaults max heap to 25% of RAM.

---

# C. Finding leaks

## 16. A Fast Algorithm for Finding Dominators in a Flowgraph
- Thomas Lengauer, Robert Endre Tarjan. ACM TOPLAS 1(1), 121-141, 1979. DOI 10.1145/357062.357071. Cited by 849.
- Link: https://www.cs.princeton.edu/courses/archive/spring03/cs423/download/dominators.pdf
- Access: full text.
- Finding: v dominates w if every path from the root to w goes through v. Immediate dominators form a tree, computable in O(m log n), or near-linear O(m alpha(m,n)) in the sophisticated version, for m edges and n vertices. Beat the O(mn) and bit-vector algorithms on all but the smallest graphs tested.
- Caveat: written for compiler flowgraphs; it never mentions heaps. The heap application comes from tool documentation, so cite the tool for that step.
- Use: define retained size. If X dominates Y, freeing X frees Y. One figure turning an object graph into its dominator tree is enough; omit the algorithm.

## 17. Cork: Dynamic Memory Leak Detection for Garbage-Collected Languages
- Maria Jump, Kathryn S. McKinley. POPL 2007, 31-38. DOI 10.1145/1190216.1190224. Cited by 131. Extended: "Detecting memory leaks in managed languages with Cork", Software: Practice and Experience 40(1), 1-22 (OpenAlex year 2009), DOI 10.1002/spe.945.
- Link (extended): https://www.cs.utexas.edu/~mckinley/papers/cork-spe-2009.pdf
- Access: abstract of the POPL paper, full text of the extended version.
- Finding: during GC, summarise live volume per class and per class-to-class reference, compare across collections, and report the growing slice.
- Numbers (Jikes RVM, 15 benchmarks): under 1% extra heap, 2.3% average total time added with a generational collector; found systematic growth in 4 of 15 with no false positives. The SPECjbb2000 leak (completed orders left in the `orderTable`) took a day to find and fix in unfamiliar code; the Eclipse #115789 leak took about three and a half days.
- Use: the academic basis for "take histograms after successive GCs and look at what only goes up". The SPECjbb2000 bug is a good leak anecdote: orders added on create, never removed on delivery.

## 18. Bell: Bit-Encoding Online Memory Leak Detection (the Sleigh tool)
- Michael D. Bond, Kathryn S. McKinley. ASPLOS 2006, 61-72. DOI 10.1145/1168857.1168866. Cited by 105.
- Link: https://cs.utexas.edu/~mckinley/papers/bell-asplos-2006.pdf
- Access: full text.
- Finding: a managed-language leak is a **stale** object, reachable but unused. Sleigh tracks staleness and recovers allocation and last-use sites from one encoded bit per object.
- Numbers (Jikes RVM 2.4.2): 29% average execution time overhead, 11% with adaptive profiling; no per-object space, using four spare header bits. Many objects must leak before a site can be reported with confidence.
- Naming: cite it as "Bell". Sleigh is the detector built on it, not a paper title.
- Use: contrast growth (17) with staleness (18). A bounded but useless cache is stale without growing; a growing queue may not be stale.

---

# D. Measurement, benchmarking and profiling

## 19. Statistically Rigorous Java Performance Evaluation
- Andy Georges, Dries Buytaert, Lieven Eeckhout (Ghent). OOPSLA 2007, 57-76. DOI 10.1145/1297027.1297033. Cited by 661.
- Link: https://dri.es/files/oopsla07-georges.pdf
- Access: full text.
- Finding: report means with confidence intervals over multiple VM invocations, never the best run. For steady state, take multiple iterations within each of several invocations.
- Numbers (Jikes RVM, comparing GC strategies; reference is 30 VM invocations with 95% confidence intervals): common methods were misleading in **up to** 16% of comparisons, and for some methods more than 3% reached the opposite conclusion. Mean and median beat best, second best and worst.
- Quote: "prevalent methodologies can be misleading, and can even lead to incorrect conclusions" (abstract).
- Use: justifies JMH forks. Rule for the book: if the intervals overlap, do not claim a win.

## 20. Producing Wrong Data Without Doing Anything Obviously Wrong!
- Todd Mytkowicz, Amer Diwan, Matthias Hauswirth, Peter F. Sweeney. ASPLOS 2009, 265-276. DOI 10.1145/1508244.1508275. Cited by 398.
- Link: https://doi.org/10.1145/1508244.1508275
- Access: full text.
- Finding: irrelevant setup details (environment variable size, link order) shift memory layout enough to flip a conclusion. Repetition does not help, since the bias is reproducible.
- Numbers (C programs, SPEC CPU2006, gcc and icc):
  - Changing the size of an unused environment variable changed one program's performance frequently by about 33% and once by almost 300%.
  - On Core 2, perlbench could show a 7% slowdown or an 8% speedup from O3 depending on link order.
  - None of the 133 surveyed papers with experimental results adequately considered measurement bias.
- Caveat: **not a Java study**. Do not attach the numbers to JVM code.
- Use: separates bias from noise in the measurement chapter. Remedy: vary the setup (host, fork order, heap size), not just the repeat count.

## 21. Virtual Machine Warmup Blows Hot and Cold
- Edd Barrett, Carl Friedrich Bolz-Tereick, Rebecca Killick, Sarah Mount, Laurence Tratt. PACMPL 1 (OOPSLA), 1-27, 2017. DOI 10.1145/3133876. arXiv 1602.00602 (v6, the one read). Cited by 184.
- Link: https://arxiv.org/abs/1602.00602
- Access: full text.
- Finding: the "slow, then fast and flat" picture often fails. Some runs get slower, some never settle, and the same benchmark can differ between process runs.
- Numbers (small deterministic microbenchmarks, 30 process executions of 2000 iterations, 3 machines): only 30.0-43.5% of VM/benchmark pairs consistently reached a steady state of peak performance. On one Linux machine, 43.5% of pairs were inconsistent in a bad way across runs.
- Caveat: the percentages cover seven VMs (HotSpot, Graal, V8, PyPy and others), not HotSpot alone. HotSpot was 8u112. HotSpot slowdown examples exist (Richards, Fannkuch Redux).
- Use: plot iterations before discarding "warmup"; run several forks. Relevant to rolling deploys, where every new instance warms up on live traffic.

## 22. Evaluating the Accuracy of Java Profilers
- Todd Mytkowicz, Amer Diwan, Matthias Hauswirth, Peter F. Sweeney. PLDI 2010, 187-197. DOI 10.1145/1806596.1806618. Cited by 120.
- Link: https://plv.colorado.edu/papers/mytkowicz-pldi10.pdf
- Access: full text.
- Finding: four profilers (xprof, hprof, jprofile, yourkit) sampled only at yield points (safepoints), so samples were not random and hot methods were misidentified. A profile is worth acting on ("actionable") if changing the hot method changes run time as predicted.
- Numbers (HotSpot 1.6.0_12, seven single-threaded DaCapo benchmarks): all four agreed on the hottest method in 3 of 7. The authors' random-sampling profiler (tprof) blamed `HashMap.transfer`, the resize path, for about 20% of pmd; xprof gave it no time and the other three ranked other methods higher. Pre-sizing that one `HashMap` to 100K entries sped pmd up by 52%, more than predicted, which the authors attribute to less allocation as well as fewer resizes. In bloat, removing an `assert` that called `containsValue` gave 50%.
- Use: origin of safepoint bias. "Actionable" gives readers a test: change the method, then check whether the prediction held. The `HashMap` case is an excellent worked example, since it links profiling, collection sizing and allocation churn in one line of code.

## 23. Don't Trust Your Profiler
- Humphrey Burchell, Octave Larose, Sophie Kaleba, Stefan Marr (Kent). MPLR 2023, 100-113. DOI 10.1145/3617651.3622985. Cited by 16. Full subtitle: An Empirical Study on the Precision and Accuracy of Java Profilers.
- Link: https://stefan-marr.de/downloads/mplr23-burchell-et-al-dont-trust-your-profiler.pdf
- Access: full text.
- Finding: 13 years after paper 22, profilers mostly agree with themselves but not with each other.
- Numbers (HotSpot 17.0.7, 14 Are We Fast Yet benchmarks, 30 runs, 10 ms sampling):
  - All six profilers named the same hottest method in only 3 of 14 benchmarks.
  - async-profiler, JFR and Honest Profiler agreed on it in 12 of 14.
  - For `Queens.placeQueen`, JProfiler reported 68-82% of run time and perf 87%; the other four reported 8-15%.
  - Mean overhead 1% to 5.4% depending on the profiler; worst single case 7.8%.
- Caveat: no ground truth here; disagreement proves someone is wrong, not who.
- Use: advise cross-checking with a second tool when a decision is expensive.

## 23b. Divining Profiler Accuracy (follow-up to 23)
- Humphrey Burchell, Stefan Marr. PACMPL 9 (OOPSLA2), article 402, 3615-3641, 2025. DOI 10.1145/3763180. Cited by 8. Full subtitle: An Approach to Approximate Profiler Accuracy through Machine Code-Level Slowdown.
- Link: https://stefan-marr.de/downloads/oopsla25-burchell-marr-divining-profiler-accuracy.pdf
- Access: full text (author version).
- Finding: slow down chosen basic blocks by a known amount and check whether the profiler sees it. That approximates ground truth.
- Numbers (OpenJDK 21.0.2 with the Graal compiler; async-profiler, JFR, JProfiler, YourKit):
  - With whole-program slowdown, each profiler stayed within 5 percentage points of the expected share in 13 of 14 benchmarks.
  - With single blocks slowed, three of the four were accurate most of the time; JProfiler misattributed most changes.
  - Without `-XX:+DebugNonSafepoints`, JFR found 7 of 12 target methods and detected the added time in 4. JFR does not enable the flag by default because of memory cost; async-profiler does (section 7.1.1).
- Use: the most practical profiling citation in this list. Recommend `-XX:+UnlockDiagnosticVMOptions -XX:+DebugNonSafepoints` with JFR (check the exact flags against JDK docs). Read with 23: JProfiler was arguably the most self-consistent there and the least accurate here, so **repeatable is not the same as correct**.

## 24. Rethinking Java Performance Analysis (DaCapo Chopin)
- Stephen M. Blackburn, Zixian Cai, Rui Chen, Xi Yang, John Zhang, John Zigman. ASPLOS 2025, 940-954. DOI 10.1145/3669940.3707217. Cited by 41.
- Link: https://www.steveblackburn.org/pubs/papers/dacapo-asplos-2025.pdf
- Access: full text (without the appendix).
- Finding: a refreshed 22-workload suite, including a Spring microservice workload, with two latency metrics. "Simple" times each request; "metered" adds the queueing a pause would cause.
- Numbers (OpenJDK 21, Zen 4, geometric mean of 22 benchmarks at 1-6x minimum heap):
  - Best-case lower-bound GC overhead: 9% wall clock (G1, Parallel) and 15% total CPU (Serial). At smaller heaps, overheads exceed 2x.
  - Total CPU overhead rises with each newer design in the order Serial, Parallel, G1, Shenandoah, ZGC (ZGC runs without compressed pointers, which the authors flag).
  - cassandra: wall-clock overhead below about 10% for G1 at 2x heap, while its CPU overhead was 60% even at 3x. Idle cores hid the cost.
  - h2 request latency: Shenandoah, ZGC and GenZGC were worse than Parallel and G1 at both 2x and 6x heap.
- Recommendations to reuse: vary heap size and express it as a multiple of minimum heap (H1, H2); report user-experienced latency, not GC pauses (L1); report distributions (L2); report wall clock **and** task clock (O2).
- Use: the default methodology citation, and a downloadable suite for reader experiments. cassandra is the container lesson: spare cores on a laptop are throttled quota in a pod (our inference, not the paper's).

## 25. The Tail at Scale
- Jeffrey Dean, Luiz Andre Barroso (Google). Communications of the ACM 56(2), 74-80, 2013. DOI 10.1145/2408776.2408794. Cited by 2974.
- Link: https://www.barroso.org/publications/TheTailAtScale.pdf
- Access: full text.
- Finding: fan-out turns rare slow responses into common ones. GC is named as one source of variability among many.
- Numbers:
  - Worked example: servers with a 99th percentile of 1 s, fan-out to 100, gives 63% of user requests over 1 s (1 - 0.99^100). At 1 in 10,000 slow and 2,000 servers, almost one in five.
  - Measured Google service: 99th percentile 10 ms for a single leaf request, 140 ms for all leaves to finish.
- Quote: "Even rare performance hiccups affect a significant fraction of all requests in large-scale distributed systems." (key insights, p. 75)
- Use: open the latency chapter. A GC pause hitting 1% of calls is not a 1% problem for a page that makes 100 calls. The 63% is arithmetic assuming independent servers.

---

# Supplementary

- **S1. Deconstructing the Garbage-First Collector.** Zhao, Blackburn. VEE 2020, 15-29. DOI 10.1145/3381052.3381320. https://www.steveblackburn.org/pubs/papers/g1-vee-2020.pdf (full text). G1's algorithm rebuilt in Jikes RVM: remembered sets averaged 0.66% of heap or less, combined barriers cost 12.4% overall, generational collection cut 95th-percentile pauses by 93%. Contrast with 20.5% remembered sets on SPECjbb in paper 9: different implementation and workload, so avoid a universal "G1 remembered sets cost X%".
- **S2. Opportunistic ZGC.** Malloy, Jantz, Jones. arXiv 2609.15558v2, 22 Sep 2026, **preprint, no venue found**. https://arxiv.org/abs/2609.15558 (full text). JDK 24 generational ZGC. By default ZGC tends to grow the heap toward the maximum before collecting; using idle cores to collect earlier cut maximum heap use 61-90% on DaCapo depending on configuration. For readers today: a soft maximum at 2x minimum used 12% of the default (`-Xmx32g`) heap with 6% worse startup and 13% worse steady-state time, while a hard maximum at 2x was about 30% slower. Supports a `SoftMaxHeapSize` section.
- **S3. Dynamic Vertical Memory Scalability for OpenJDK Cloud Applications.** Bruno et al. ISMM 2018, 59-70. DOI 10.1145/3210563.3210567. https://ranger.uta.edu/~jrao/papers/ISMM18.pdf (full text). An idle Tomcat triggers no GC, so its heap stays at full size overnight; the modified JDK 9 dropped to about 100 MB. Estimated EC2 saving up to 33%, **if** instances could be resized live. For h2, about 30% less memory at 2% throughput cost. Pre-dates later uncommit features; use for the problem, not current behaviour.
- **S4. BestGC: An Automatic GC Selector.** Tavakolisomeh, Bruno, Ferreira. IEEE Access 11, 72357-72373, 2023. DOI 10.1109/ACCESS.2023.3294398. https://www.dpss.inesc-id.pt/~rbruno/papers/stavakolisomeh-access23.pdf (abstract and introduction read). Picked the right category (concurrent or not) in about 86% of experiments but the exact best collector in about 52%. A useful caution against collector-choice flowcharts.

# Leads not opened (do not cite figures from these)

- LeakBot. Mitchell, Sevitsky. ECOOP 2003, LNCS 2743, 351-377. DOI 10.1007/978-3-540-45070-2_16. Paywalled; only metadata confirmed.
- Patterns of Memory Inefficiency. Chis, Mitchell, Schonberg, Sevitsky, O'Sullivan, Parsons, Murphy. ECOOP 2011, LNCS 6813, 383-407. DOI 10.1007/978-3-642-22655-7_18. Paywalled. Search summaries describe 34 applications and eleven patterns; worth buying for the memory-efficient chapter.
- Space- and Time-Efficient Implementation of the Java Object Model. Bacon, Fink, Grove. ECOOP 2002, 111-132. DOI 10.1007/3-540-47993-7_5. Paywalled; the closest academic ancestor of compact headers.
- Analysis and Reduction of Memory Inefficiencies in Java Strings. Kawachiya, Ogata, Onodera. OOPSLA 2008, 385-402. DOI 10.1145/1449764.1449795. Not opened; relevant to string deduplication.

# Coverage gaps

- No peer-reviewed evaluation of compact object headers, and no peer-reviewed head-to-head of generational ZGC against generational Shenandoah.
- Nothing academic found or searched in depth for classloader/Metaspace leaks, native memory, JMX or IPC. Those chapters need OpenJDK docs and practitioner sources.
- Virtual threads were not searched.
