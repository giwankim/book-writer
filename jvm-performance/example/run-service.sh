#!/usr/bin/env bash
# Start WaybillServer with the book's settings, put load on it, collect
# the evidence, and stop it. Works on macOS and in a Linux container.
#
#   ./run-service.sh [options] [-- extra JVM flags]
#
#   -r 1.0      release
#   -n name     evidence goes to out/<name>   (default: release-<r>)
#   -q 1000     requests per second
#   -w 10       seconds of warm-up, not measured
#   -d 30       seconds measured; 0 = no load, just serve for -t seconds
#   -t 30       seconds to serve when there is no load
#   -l 0        label requests per second, on top of -q (1.6 and 1.7)
#   -s S        settings: S, C (chapter 15) or none
#   -m 'cmd'    run cmd halfway through the measurement; $PID and $OUT set
#   -p 8080     port
#   -P 200000   parcels
#   -x          only become the server (exec java), for run-container.sh
#
# WAYBILL_APP replaces the class path and main class (run-spring.sh).
# WAYBILL_JAVA picks another JVM. Extra flags come last, so they win; a
# collector among them replaces G1.
set -u
here=$(cd "$(dirname "$0")" && pwd)
cd "$here" || exit 1
if [ "${WAYBILL_LOCK_HELD:-}" = "" ]; then
  exec ./with-lock.sh "$0" "$@"
fi

release=1.0 name= rate=1000 warmup=10 duration=30 serve=30 labels=0
settings=S during= port=8080 parcels=200000 only_server=
while getopts r:n:q:w:d:t:l:s:m:p:P:x option; do
  case $option in
    r) release=$OPTARG ;; n) name=$OPTARG ;; q) rate=$OPTARG ;;
    w) warmup=$OPTARG ;; d) duration=$OPTARG ;; t) serve=$OPTARG ;;
    l) labels=$OPTARG ;; s) settings=$OPTARG ;; m) during=$OPTARG ;;
    p) port=$OPTARG ;; P) parcels=$OPTARG ;; x) only_server=yes ;;
    *) exit 2 ;;
  esac
done
shift $((OPTIND - 1))

java=${WAYBILL_JAVA:-java}
jcmd=$(dirname "$(command -v "$java")")/jcmd
OUT=out/${name:-release-$release}
rm -rf "$OUT"
mkdir -p "$OUT/dumps"

extra="$*"
collector=-XX:+UseG1GC
for flag in "$@"; do
  case $flag in
    -XX:+UseSerialGC | -XX:+UseParallelGC | -XX:+UseZGC | \
      -XX:+UseShenandoahGC | -XX:+UseG1GC) collector= ;;
  esac
done
case $settings in
  S) memory="-Xms512m -Xmx512m $collector" ;;
  C) memory="-Xms256m -Xmx256m $collector -XX:+AlwaysPreTouch
       -XX:MaxDirectMemorySize=64m -XX:MaxMetaspaceSize=96m
       -XX:ReservedCodeCacheSize=64m" ;;
  *) memory= ;;
esac
common=
if [ "$settings" != none ]; then
  common="-Xlog:gc*,safepoint:file=$OUT/gc.log:time,uptime,level,tags:filecount=5,filesize=20m
    -XX:NativeMemoryTracking=summary
    -XX:+UnlockDiagnosticVMOptions -XX:+DebugNonSafepoints
    -XX:+HeapDumpOnOutOfMemoryError -XX:HeapDumpPath=$OUT/dumps
    -XX:+ExitOnOutOfMemoryError"
fi

app=${WAYBILL_APP:-'-cp service/build/stage/* waybill.service.WaybillServer'}
runFor=$((duration > 0 ? warmup + duration + 60 : serve))
# The settings hold no spaces of their own: split them, but do not glob.
set -f
# shellcheck disable=SC2086
set -- $memory $common "$@" \
  -Dwaybill.release="$release" -Dwaybill.runFor="${runFor}s" \
  -Dwaybill.port="$port" -Dwaybill.parcels="$parcels" \
  -Dwaybill.archiveDir="$OUT/archive" \
  -Dwaybill.courierJar=courier-plugin/build/libs/courier-plugin.jar \
  $app
set +f

if [ -n "$only_server" ]; then
  exec "$java" "$@"
fi

rss_mb() {
  if [ -r "/proc/$PID/status" ]; then
    awk '/^VmRSS/ {printf "%d\n", $2 / 1024}' "/proc/$PID/status"
  else
    ps -o rss= -p "$PID" | awk '{printf "%d\n", $1 / 1024}'
  fi
}

cpu_seconds() {
  if [ -r "/proc/$PID/stat" ]; then
    sed 's/.*) //' "/proc/$PID/stat" |
      awk -v hz="$(getconf CLK_TCK)" '{print ($12 + $13) / hz}'
  else
    ps -o time= -p "$PID" |
      awk -F: '{s = 0; for (i = 1; i <= NF; i++) s = s * 60 + $i; print s}'
  fi
}

alive() { kill -0 "$PID" 2>/dev/null; }

"$java" "$@" > "$OUT/server.log" 2>&1 &
PID=$!
export PID OUT
trap 'kill "$PID" 2>/dev/null' EXIT
trap 'exit 130' INT TERM

until grep -q 'ready on port .* ms' "$OUT/server.log"; do
  if ! alive; then
    cat "$OUT/server.log"
    wait "$PID"
    status=$?
    echo "server never became ready, exit $status"
    exit 1
  fi
  sleep 0.2
done
cat "$OUT/server.log"
echo "settings $settings${extra:+, extra: $extra}"
echo "java $*"

(while alive; do rss_mb; sleep 1; done) > "$OUT/rss.txt" 2>/dev/null &

if [ "$duration" -gt 0 ]; then
  "$java" -Xmx512m -cp 'load/build/stage/*' waybill.load.OpenLoopLoad \
    --base="http://localhost:$port" --rate="$rate" --warmup="$warmup" \
    --duration="$duration" --labels="$labels" --parcels="$parcels" \
    > "$OUT/load.txt" 2>&1 &
  load=$!
  sleep "$warmup"
  before=$(cpu_seconds)
  if [ -n "$during" ]; then
    sleep $((duration / 2))
    bash -c "$during" || true
  fi
  wait "$load"
  after=$(cpu_seconds)
  echo
  cat "$OUT/load.txt"
else
  sleep $((serve / 2))
  if [ -n "$during" ]; then bash -c "$during" || true; fi
  end=$((SECONDS + serve / 2 - 3))
  while alive && [ $SECONDS -lt $end ]; do sleep 1; done
fi

if alive; then
  rss_mb >> "$OUT/rss.txt"
  "$jcmd" "$PID" VM.native_memory summary > "$OUT/nmt.txt" 2>&1
  if [ "$duration" -gt 0 ]; then kill "$PID"; fi
fi
trap - EXIT
wait "$PID"
status=$?

echo
if [ "$duration" -gt 0 ] && [ -n "$before" ] && [ -n "$after" ]; then
  awk -v a="$before" -v b="$after" -v s="$duration" 'BEGIN {
    printf "CPU               %.2f cores (%.1f s)\n", (b - a) / s, b - a }'
fi
if [ -s "$OUT/gc.log" ]; then
  # shellcheck disable=SC2046
  "$java" -Xmx64m -cp 'load/build/stage/*' waybill.load.GcLogSummary \
    "$OUT/gc.log" $(awk '/^measured from/ {print $3, $5}' \
      "$OUT/load.txt" 2>/dev/null)
fi
awk '$1 > 0 {last = $1; if ($1 > peak) peak = $1}
  END {printf "RSS               %d MB, peak %d MB\n", last, peak}' \
  "$OUT/rss.txt"
sed -n 's/^Total: reserved=\([0-9]*\)KB, committed=\([0-9]*\)KB.*/\1 \2/p' \
  "$OUT/nmt.txt" 2>/dev/null | awk '{
    printf "NMT total         %d MB committed, %d MB reserved\n",
      $2 / 1024, $1 / 1024}'
grep -c '^500 ' "$OUT/server.log" | awk '$1 > 0 {print $1 " errors logged"}'
# 143 is our own SIGTERM.
if [ "$status" -ne 0 ] && [ "$status" -ne 143 ]; then
  echo "server exit $status"
  tail -5 "$OUT/server.log"
  exit "$status"
fi
