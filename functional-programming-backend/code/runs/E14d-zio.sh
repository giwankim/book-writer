source runs/lib.sh
# The same bug as E14d-jvm: 480.00 is reserved from a balance of 60.00.
gradle_quiet :app-zio:labClasspath

trace() { # title Class arguments...
  local title="$1"; shift
  local out; out="$(java -cp "$(cat app-zio/build/lab.classpath)" "fairground.zio.labs.$@" 2>&1 || true)"
  echo "=== $title"
  echo "$out"
  echo "lines: $(grep -c . <<< "$out")"
  echo "lines in fairground.*: $(grep -c '^[[:space:]]*at fairground\.' <<< "$out")"
  local step
  for step in requestPayout openPayout reserveBalance; do
    printf '  %-15s %s\n' "$step" "$(grep -q "$step" <<< "$out" && echo named || echo missing)"
  done
  echo
}
trace "pure functions, Scala" E14dPlain
trace "ZIO, the exception's own stack" E14d raw
trace "ZIO, printed by Cause.prettyPrint" E14d
trace "ZIO, prettyPrint, when each step only hands over to the next" E14d handOver
