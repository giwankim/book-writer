source runs/lib.sh
source runs/jvm.sh
source runs/app-kotlin.sh
tests=app-kotlin/src/test/kotlin/fairground/app
lines() { cat "$@" | grep -v -E '^(import|package|$)' | grep -c .; }

printf '== The rules, tested through decide\n'
run_tests app-kotlin '*DecideTest'
printf '\n== The same three rules, tested through RequestPayout with hand-written fakes\n'
run_tests app-kotlin '*RequestPayoutTest'

printf '\n== What each needed (lines without imports and blank lines)\n'
printf '%-24s %3d lines, fakes: none\n' DecideTest.kt "$(lines $tests/DecideTest.kt)"
printf '%-24s %3d lines, fakes: store, bank, transaction manager\n' \
  RequestPayoutTest.kt "$(lines $tests/RequestPayoutTest.kt)"
printf '%-24s %3d lines\n' Fakes.kt "$(lines $tests/Fakes.kt)"
