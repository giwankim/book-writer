# Shared brief for lab builders (orchestrator)

Work from the repository root. Read `jvm-performance/example/README.md` first, then `jvm-performance/02_plan.md`: 공유 정전 (표준 설정, 코드 계약, 불변식), your rows in 실행 목록, and the chapter sections that use them. `jvm-performance/01_reference.md` has background (always §0.1 version table and §0.2 do-not-use list).

The foundation (domain, eta, service, load, scripts) exists and works. You add lab programs and captures.

Rules
- Several builders work in the same tree. Only add your own files. Compile and try a program in your own scratch directory (against the staged jars) and copy it into `example/` once it compiles, so nobody else's build breaks. Build only with `./build.sh`. If you must change a shared file, keep it small and report it.
- Every measurement and every official capture runs through `with-lock.sh`, so runs never overlap. Hold the lock for one run at a time, never for a batch, and never while thinking. Each run about a minute at most.
- Official evidence goes to `example/captures/<ID>-<name>.txt` via `capture.sh` (command + environment header). Raw logs, JFR files and dumps go to the git-ignored `out/<ID>/`; keep the logs you quote from. For long outputs, also keep a trimmed excerpt suitable for print.
- The code appears in the book: small, readable, lines of at most 80 characters, no comments that explain the lesson, no benchmark tricks. One program = one file = one main, and it ends by itself.
- The plan's expected values are provisional. The capture wins. If a run doesn't show the expected effect, find out why; fix the program if the program is wrong, but don't tune until the desired answer appears. "We couldn't show it" is a valid result.
- Repeat a timing run at least once before trusting its direction. Report noisy results as noisy. Sizes, B/op, GC causes and event presence are stable; milliseconds are "one run on one laptop".
- Explain mechanisms only as far as you've checked them. Mark guesses as guesses.
- Do not edit 02_plan.md. Do not commit. Clean up containers and processes you start.

Write `jvm-performance/research/runs-<your letter>.md`: for each run — exact command, result (the numbers a writer would quote, with units), whether it confirms / changes / fails the plan's claim, the file names of code and capture, the lines worth printing, and anything a writer could easily get wrong. Save it as you go, run by run.

Return briefly: runs done, claims that changed, anything other chapters or builders need to know, open problems.
