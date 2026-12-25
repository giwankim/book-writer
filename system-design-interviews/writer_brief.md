# Writer brief (common to all blocks)

genre: tech-book · language: en · slug: system-design-interviews · working directory: repository root
Book: *Eleven Systems on a Whiteboard: System Design Interviews for Backend Engineers*. Reader: mid to senior backend developers.

Read before writing:
1. `system-design-interviews/02_plan.md` — whole file. Shared canon (C1-C16) is binding: numbers, names, endpoints, wording, chapter ownership (C12), statements that must agree (C13), metrics (C16).
2. `system-design-interviews/research/verified_snippets.md` — print code only from here. The "Observed" text is evidence you may use; describe it as run on PostgreSQL 18 / Redis 8.4. Snippet IDs never appear in the book.
3. `system-design-interviews/01_reference.md` — section 0, the shared sections you need, and the sections for your designs. Facts, quotes, and figures come only from here (or the plan, which labels assumptions). Large file: grep and read the relevant sections.
4. `profiles/tech-book/voice.md`, `scaffolds.md`, `style-checklist.md`, `profiles/_languages.md`, and in `profiles/_registry.md` the section on writing in other languages (take structure and intent, not Korean sentence rules).
5. `.claude/skills/chapter-writing/SKILL.md`.

Prose standard:
- Written in English from the start by a senior engineer talking to a peer. Plain active sentences. Concrete subject, concrete verb. Reason through the decision: what we tried first, which number or failure kills it, what we do instead, what that costs.
- Avoid stock phrasing: "it's not X, it's Y" contrasts (at most two per chapter), "here's the thing", "crucial", "robust", "seamless", "delve", "dive in", "game changer", rhetorical triplets, one-line dramatic paragraphs, aphorisms closing every section, and strings of dashes (at most five em dashes per chapter).
- Prefer paragraphs to bullets, except requirements lists and tables. Bold is rare.
- Requirements and API come out of the conversation: show what a candidate would ask or propose, briefly.
- Each deep dive must teach the subtlety: trace a concrete interleaving, crash point, or number. No generic advice such as "add monitoring".
- Mention a source by author, company, or paper in prose, with a Markdown link where the reference has a URL. Keep direct quotes exact and short. Date fast-moving figures. Never mention the reference file, researchers, snippets, canon codes (C10), or the harness.
- N-labels are local to each chapter.

Mechanics: file `system-design-interviews/chapters/{NN}_draft.md`; heading `# Chapter N. Title`; `##` for sections, `###` below; mermaid and tables per C8; placeholders in angle brackets go in code spans. Missing evidence: `(fact check needed)`. Length target ±15%, and prefer the target or slightly over, not under. Measure with `python3 .claude/skills/book-editing/scripts/length_report.py system-design-interviews --chapters`. Do not touch other blocks' files.

Memos from earlier books: contradictions between chapters are the most common reason for rejection. Explanatory sentences around code are where errors appear: check each claim about a snippet against its Observed text. Recompute any derived number you state that is not in C10.

Return briefly: paths, measured words against target, count of markers, every decision you made that is not in the plan, anything another block must know.
