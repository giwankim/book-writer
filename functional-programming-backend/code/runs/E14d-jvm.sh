#!/usr/bin/env bash
source runs/lib.sh
source runs/jvm.sh

# The same bug three times: 480.00 is reserved from a balance of 60.00.
trace() { # title module main.Class
  local out; out="$(run_main "$2" "$3" 2>&1 || true)"
  echo "=== $1"
  echo "$out"
  echo "lines: $(grep -c . <<< "$out")"
  echo "lines in fairground.*: $(grep -c '^[[:space:]]*at fairground\.' <<< "$out")"
  echo "of those, Plan's own machinery: $(grep -c '^[[:space:]]*at fairground\.plan\.v2\.' <<< "$out" || true)"
  local step
  for step in requestPayout openPayout reserveBalance; do
    printf '  %-15s %s\n' "$step" "$(grep -q "\.$step" <<< "$out" && echo named || echo missing)"
  done
  echo
}
trace "pure functions, Java" labs-java fairground.labs.ch14.PureTrace
trace "pure functions, Kotlin" labs-kotlin fairground.labs.ch14.PureTraceKt
trace "Plan, version 2" plan fairground.plan.trace.PlanTraceKt
