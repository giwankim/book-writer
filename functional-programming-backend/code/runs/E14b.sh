#!/usr/bin/env bash
source runs/lib.sh
source runs/jvm.sh

src=plan/src/main/kotlin/fairground/plan
echo "=== lines in the file that holds only the type"
for v in v0 v1; do
  echo "$v/Plan.kt  $(wc -l < "$src/$v/Plan.kt" | tr -d ' ') lines, $(grep -c . "$src/$v/Plan.kt") without the blank ones"
done
echo
echo "=== version 1: the payout workflow"
mkdir -p "$TRY"
run_main plan fairground.plan.v1.MainKt | tee "$TRY/v1.txt"
echo
echo "=== version 2: the same workflow"
echo "what changed in PayoutWorkflow.kt:"
diff "$src/v1/PayoutWorkflow.kt" "$src/v2/PayoutWorkflow.kt" || true
run_main plan fairground.plan.v2.MainKt > "$TRY/v2.txt"
diff "$TRY/v1.txt" "$TRY/v2.txt" && echo "same output, line for line"
