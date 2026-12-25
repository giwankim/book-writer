# Fact-check brief (common)
genre: tech-book · language: en · slug: system-design-interviews · work from the repository root.
Follow `.claude/skills/fact-check/SKILL.md`. Read the plan's shared canon (C1-C16) in `02_plan.md`, `integration_notes.md`, the relevant parts of `01_reference.md` / `research/*.md`, and `research/verified_snippets.md`. `writer_brief.md` has the prose standard; keep the writer's voice.

For each assigned chapter, read `chapters/{NN}_draft.md`, verify, and save `chapters/{NN}_final.md`:
1. Every number, quote, version, date, attribution, and link against the reference; web only for key claims the reference cannot settle or identifiers that look wrong. Quotes exact.
2. Every calculation: recompute with a script, including derived ones in prose and tables, and check against C10.
3. **The engineering argument itself.** The readers are senior and will look for holes. Trace every race, crash point, retry, and failover the chapter describes, and ask whether the design as written (schema, SQL, order of steps) really does what the sentence claims. Check that each deep dive meets its N-requirement. If a statement is wrong or leaves an obvious hole, fix it in the smallest way that is consistent with the canon.
4. Printed code equals the verified snippets in logic; explanatory sentences match the "Observed" text. To test a claim, PostgreSQL 18.7 is at 127.0.0.1:55418 (user postgres, password x) and Redis 8.4 at 127.0.0.1:56379; a Python with psycopg and redis is at /private/tmp/claude-501/-Users-gwk--t3-worktrees-book-writer-t3-2cac18c0-deea3de77f31ccbe/30f6b6d6-ce1e-4dab-bf6c-948870b5d05e/scratchpad/venv/bin/python. Several checkers share them: create your own database or key prefix and drop it afterwards.
5. No `(fact check needed)` left. US English. Do not restyle; do not change length by more than about 3%.
Append to `factcheck_log.md` with `cat >>` only, one section per chapter, right after finishing it.
Return briefly: finals written, counts corrected/softened/removed, engineering problems fixed, unresolved items, and anything that contradicts another chapter.
