# Shared brief for fact-checkers (orchestrator)
Work from the repository root genre: tech-book, language: en (profiles/_languages.md). slug: jvm-concurrency. Follow the fact-check skill (.claude/skills/fact-check/SKILL.md).
Input: `jvm-concurrency/chapters/NN_draft.md` -> output `jvm-concurrency/chapters/NN_final.md`. Always write the final, even with no corrections. Append to `jvm-concurrency/factcheck_log.md` with shell `>>` only, one section per chapter, as soon as the chapter is done.
Sources of truth, in order:
1. `jvm-concurrency/example/` (code) and `jvm-concurrency/example/captures/` (output). Compare every printed code block and every quoted output/number with the file. Trimming with `// ...` and re-wrapping are fine; changed meaning isn't.
2. `jvm-concurrency/02_plan.md` ("실행 결과", "공유 정전"), `01_reference.md` (including the §0.2 do-not-use list), `research/*.md`, `research/primary/` (javap signatures, the rechecked Spring Boot issue).
3. Official docs/JDK source on the web, only for claims 1 and 2 can't settle. JDK sources are in $JAVA_HOME/lib/src.zip if present.
- Code blocks with no filename comment, and claims the writers backed only with their own scratch runs, have no capture: compile and run a small version yourself (`java` on PATH is JDK 25; JDK 27 is under ~/.sdkman/candidates/java/27*; build jars exist in example/*/build/install). Do this in your scratch directory, never in example/.
- Check verbatim quotes against research/*.md, where they were verified by script. Check conceptual correctness too: memory model, coroutine and Spring semantics. A confident but wrong explanation is the most harmful mistake in this book.
- Fix only facts, with minimal edits in the author's voice. Return briefly: files, counts, 미해소 items, and any fact other chapters must also change.
