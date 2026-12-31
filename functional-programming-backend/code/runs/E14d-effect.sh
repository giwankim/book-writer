source runs/lib.sh
source runs/effect.sh
# The same bug as E14d-jvm: 480.00 is reserved from a balance of 60.00.
install_effect

trace() { # title file [argument]
  local out; out="$(cd app-effect && node --stack-trace-limit=100 "$2" ${3:-})"
  out="${out//file:\/\/$CODE\/app-effect\//}"
  echo "=== $1"
  echo "$out"
  echo "lines: $(grep -c . <<< "$out")"
  echo "lines naming our code: $(grep -cE '(\(|at )(src|labs)/' <<< "$out")"
  local step
  for step in requestPayout openPayout reserveBalance; do
    printf '  %-15s %s\n' "$step" \
      "$(grep -q "at $step" <<< "$out" && echo named || echo missing)"
  done
  echo
}
trace "pure functions, TypeScript" labs/E14d-pure.ts
trace "Effect.gen, the error's own stack" labs/E14d-gen.ts raw
trace "Effect.gen, printed by Cause.pretty" labs/E14d-gen.ts
trace "Effect.fn with names, printed by Cause.pretty" labs/E14d-fn.ts
