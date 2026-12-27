# Shared brief for all chapter writers (orchestrator)

Work from the repository root. genre: tech-book, language: en.
Book: *Practical JVM Performance: Memory, Garbage Collection, and Profiling for Java and Kotlin Developers*. Readers: mid- to senior-level backend developers who have run Java or Kotlin services for years. They know the language; many have never read a GC log line by line. Respect their experience and still build from the ground up.

Read: `jvm-performance/02_plan.md` (용어 표기, 공유 정전 incl. scoreboard, 표준 설정, 장별 캡처, 여러 장이 다루는 사실, and your chapters with their 문장 함정), your sections of `jvm-performance/research/runs-*.md`, the parts of `jvm-performance/01_reference.md` you need (always §0.1 and §0.2), `profiles/tech-book/{voice,scaffolds,style-checklist}.md`, `profiles/_languages.md`, and "다른 언어로 쓸 때" in `profiles/_registry.md`. Write `jvm-performance/chapters/NN_draft.md`.

Evidence
- Code comes from `jvm-performance/example/` (copy, trim with `// ...`); output and numbers come from `jvm-performance/example/captures/` and the plan's tables. Never retype from memory. If you need a snippet that isn't in example/, compile and run it in your scratch directory first. Don't edit example/; report problems.
- Run nothing heavy: no benchmarks or load. Capture values already exist.
- Baseline JDK 25. JDK 27 differences go in the plan's callout form, at most two per chapter. Say which JDK a behavior belongs to when it isn't true for both.
- Timings are "one run on one laptop": direction and shape, not a ranking. Where the runs say the cause is unknown, say so or leave it out. An honest negative result is good material.
- No download link or "run it yourself". Say "when we run it".
- Quote sources verbatim only from the reference/research files and name author or document, and year. Unsure of a fact: `(fact check needed)`.

Teaching
- Each chapter answers a question the reader already has. Mechanism first, then the evidence of it (a layout, a log, a table), then what to decide with it.
- When you show a log or tool output, walk through it: which field to read first, what it means, what a bad one looks like. That's what readers will keep the book for.
- Define a term when it first appears (check 전제·인계 for what earlier chapters defined). One idea per paragraph, concrete before abstract.
- Advice must match the plan's 표준 설정 and advice table. Say when it doesn't apply.

Writing
- Write like a good human technical author: plain, specific, varied sentence length. Watch for: "It's not X, it's Y" constructions, stacked rhetorical questions, one-line dramatic paragraphs, automatic groups of three, a dash in every paragraph, "Here's the thing", "Let's dive in", punchlines closing every section, announcing what you're about to say.
- Bold only for a term being defined. Prefer prose to bullets. Plain, informative section headings.
- Length target is prose words, ±15%; aim for the target, not below it (past writers ran 7% short). Measure with `python3 .claude/skills/book-editing/scripts/length_report.py jvm-performance --chapters`.
- `# Chapter N. Title`, then `##` sections (at least three) and `###` where useful. Code lines ≤ 80 characters, blocks ≤ 25 lines; tables ≤ 5 columns so they fit a phone.
- Mermaid: `flowchart TB`, at most 3 nodes per row, short labels in quotes, only `<br/>` as HTML. Caption `Figure N. …` directly below the block, numbered from 1 in each chapter. Use a figure only where it explains better than prose.
- In prose, put anything with angle brackets in code font. URLs as links, never bare.

Return briefly: files, word counts, anything you decided outside the plan, anything another chapter should know, problems found in the example or plan.
