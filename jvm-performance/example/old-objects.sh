#!/usr/bin/env bash
# Replay ten days of release 1.2 with JFR running, and dump the recording
# twice on day 9: without and with paths to GC roots.
#   ./capture.sh P39a-old-objects-g1 ./old-objects.sh -XX:+UseG1GC
set -u
cd "$(dirname "$0")" || exit 1
OUT=out/P39${1#-XX:+Use}
rm -rf "$OUT"
mkdir -p "$OUT"

java -Xmx512m "$1" -XX:StartFlightRecording=settings=profile \
  -Xlog:jfr*=off -cp 'labs/build/stage/*' \
  waybill.ch12.DayReplay 1.2 1.2 > "$OUT/days.txt" &
PID=$!
until grep -q '^ *9 ' "$OUT/days.txt"; do sleep 0.1; done
jcmd "$PID" JFR.dump filename="$PWD/$OUT/plain.jfr" >&2
jcmd "$PID" JFR.dump path-to-gc-roots=true \
  filename="$PWD/$OUT/paths.jfr" >&2
wait "$PID"

java -version 2>&1 | head -1
for file in plain paths; do
  jfr print --events OldObjectSample "$OUT/$file.jfr" > "$OUT/$file.txt"
  echo "$file.jfr: $(grep -c '^jdk.OldObjectSample' "$OUT/$file.txt")" \
    "jdk.OldObjectSample events," \
    "$(grep -c 'root = {' "$OUT/$file.txt") with a GC root"
done

echo
awk '/^jdk.OldObjectSample/ {event = ""} {event = event $0 "\n"}
  /^}/ && event ~ /root = {/ && !index_seen && event ~ /CompactParcel/ {
    print event; index_seen = 1}
  /^}/ && event ~ /root = {/ && !counters_seen && event ~ /Counters/ {
    print event; counters_seen = 1}' "$OUT/paths.txt"
