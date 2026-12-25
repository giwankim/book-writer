# Shared brief for all chapter writers (orchestrator)

Work from the repository root. genre: tech-book, language: en.
Book: *Modern JVM Concurrency: A Practical Guide for Backend Developers*. Readers: junior backend developers who know Java and Kotlin.

Read: `jvm-concurrency/02_plan.md` (용어 표기, 공유 정전, 실행 결과, your chapters), the parts of `jvm-concurrency/01_reference.md` you need (always §0.2 do-not-use list), `profiles/tech-book/{voice,scaffolds,style-checklist}.md`, `profiles/_languages.md`, and "다른 언어로 쓸 때" in `profiles/_registry.md`. Write `jvm-concurrency/chapters/NN_draft.md`.

Rules that matter most
- Code comes from `jvm-concurrency/example/` (copy, trim with `// ...`); output and numbers come from `jvm-concurrency/example/captures/`. Never retype from memory. If you must show a short illustrative snippet that isn't in example/, compile and run it in your scratch directory first.
- `java` on the PATH is JDK 25. Don't edit files in example/. If something there looks wrong, report it.
- No download link or "run it yourself" instructions. Say "when we run it".
- Keep code lines to about 80 characters; blocks up to 30 lines. Introduce each block in a sentence and explain what to notice after it.
- Length target is prose words, ±15%. Measure with `python3 .claude/skills/book-editing/scripts/length_report.py jvm-concurrency --chapters`. If you run over, cut; don't leave it to the editor.
- Write for a reader seeing this for the first time: define each term when it first appears (check 전제·인계 for what earlier chapters already defined), one idea per paragraph, concrete before abstract, short sentences.
- Write like a good human tech author. Watch for these habits: "It's not X, it's Y" constructions, stacked rhetorical questions, one-line dramatic paragraphs, groups of three, a dash in every paragraph, "Here's the thing", "Let's dive in", quotable closing lines on every section. Plain sentences are better.
- Bold only for a term being defined. Prefer prose to bullet lists.
- Heading format `# Chapter N. Title`, then `##` sections (at least three per chapter) and `###` where useful. Figure captions `Figure N. …` directly below the mermaid block. In prose, escape angle brackets outside code (or use code font).
- Mermaid: quote labels that contain punctuation; avoid `<br>` HTML other than `<br/>`; keep diagrams small enough for an e-reader.
- Quote sources verbatim from the reference only, and name the source (author or document, year). Timings are "one run on one laptop".
- Unsure of a fact: `(fact check needed)`.

Return briefly (Korean or English): files, word counts, anything you had to decide outside the plan, anything another chapter should know, problems found in example/.
