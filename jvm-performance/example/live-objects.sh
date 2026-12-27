#!/usr/bin/env bash
# Replay ten days of release 1.2 under ZGC with async-profiler sampling
# allocations, and on day 9 list the ones that are still alive.
#   TOOLS=... ./capture.sh P39c-live-zgc ./live-objects.sh
set -u
cd "$(dirname "$0")" || exit 1
ASPROF=$TOOLS/ap-mac/async-profiler-4.6-macos
OUT=out/P39live
rm -rf "$OUT"
mkdir -p "$OUT"

java -Xmx512m -XX:+UseZGC \
  -agentpath:"$ASPROF/lib/libasyncProfiler.dylib=start,event=alloc,live" \
  -cp 'labs/build/stage/*' \
  waybill.ch12.DayReplay 1.2 1.2 > "$OUT/days.txt" &
PID=$!
until grep -q '^ *9 ' "$OUT/days.txt"; do sleep 0.1; done
"$ASPROF/bin/asprof" stop -o flat=8,traces=3 \
  -f "$OUT/live.txt" "$PID" >&2
wait "$PID"
cat "$OUT/live.txt"
