source runs/lib.sh
source runs/jvm.sh
source runs/app-kotlin.sh
use_db fairground_kotlin
cp="$(_gradle_value :app-kotlin:testClasspath)"
without="$(tr ':' '\n' <<< "$cp" |
  grep -v -E '/(kotlinx-coroutines-react|reactor-core)' | paste -sd: -)"
java -cp "$cp" fairground.app.runs.E12dKt control "with kotlinx-coroutines-reactor"
java -cp "$without" fairground.app.runs.E12dKt "without it"
printf '\n== Calling the bank inside tx.either\n'
cat "$BROKEN/E12d/BankInTransaction.kt"
printf '\n'
try_kotlin app-kotlin "$BROKEN/E12d/BankInTransaction.kt"
