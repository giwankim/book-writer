# Shared brief for fact-checkers (orchestrator)
Work from the repository root. genre: tech-book, language: en (profiles/_languages.md). slug: jvm-performance. Follow the fact-check skill.
Input `jvm-performance/chapters/NN_draft.md` → output `jvm-performance/chapters/NN_final.md`. Always write the final. Append to `jvm-performance/factcheck_log.md` with shell `>>` only, one section per chapter, as soon as the chapter is done.

Sources of truth, in order
1. `jvm-performance/example/` (code) and `example/captures/` (output; raw logs in `example/out/`). Compare every printed code block, log line and number with the file. Trimming with `// ...` or `...` and re-wrapping are fine; changed meaning isn't. Recompute every percentage, ratio, sum and unit conversion (1 MB = 1024²).
2. `02_plan.md`, `research/runs-*.md`, `01_reference.md` (§0.1 beats web.md; §0.2 do-not-use list), `research/*.md`.
3. OpenJDK source/docs/JEPs on the web, only where 1 and 2 don't settle it. JDK src.zip is under $JAVA_HOME/lib if present. `java` on PATH is 25.0.5.1; 27 is in ~/.sdkman/candidates/java/27*. `java -XX:+PrintFlagsFinal -version` settles defaults.

What to look for
- Mechanism explanations: HotSpot internals stated confidently but wrong (G1 phases, barriers, TLABs, reference processing, escape analysis, tiering, safepoints, NMT categories, glibc arenas). This is the costliest mistake in this book. Check sentences the writer added from general knowledge.
- Does the conclusion follow from the evidence shown? Cause claimed where the run shows only correlation; one run presented as a rule; a number whose denominator or period changed; JDK 25 behavior stated for all versions or the reverse.
- Trace the reasoning in diagnosis passages and in advice: would following it in production do harm? Is a needed caveat missing?
- Commands and flags: spelling, subcommands, whether they need unlocking, whether they exist in 25 and 27.
- Quotes verbatim and attributed correctly.
- Your own rewritten sentences are also claims: check them again.
Small commands in your scratch directory are fine; no benchmarks or load runs, don't edit example/. Never write outside the project and your scratch directory, and never kill processes you didn't start.
Fix only facts, with minimal edits in the author's voice. Return briefly: files, counts, 미해소 items, facts other chapters must also change.
