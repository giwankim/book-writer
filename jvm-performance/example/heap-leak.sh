#!/usr/bin/env bash
# Replay ten days of release 1.2; compare histograms of days 3 and 9, and
# dump the heap on day 9. Evidence goes to out/P38.
#   ./capture.sh P37-histograms ./heap-leak.sh
set -u
cd "$(dirname "$0")" || exit 1
OUT=out/P38
rm -rf "$OUT"
mkdir -p "$OUT"

java -Xmx256m -XX:+UseG1GC -cp "${LABS:-labs/build/stage/*}" \
  waybill.ch12.DayReplay 1.2 1.2 > "$OUT/days.txt" &
PID=$!
wait_for_day() {
  until grep -q "^ *$1 " "$OUT/days.txt"; do sleep 0.1; done
}

wait_for_day 3
jcmd "$PID" GC.class_histogram > "$OUT/day3.txt"
wait_for_day 9
jcmd "$PID" GC.class_histogram > "$OUT/day9.txt"
jcmd "$PID" GC.heap_dump "$PWD/$OUT/day9.hprof" >&2
wait "$PID"

cat "$OUT/days.txt"
for day in 3 9; do
  echo
  echo "day $day"
  sed -n 2,13p "$OUT/day$day.txt"
done
echo
echo "growth from day 3 to day 9, largest first"
printf '%10s %12s  %s\n' instances bytes class
awk 'NF >= 4 && $1 ~ /^[0-9]+:$/ {
    if (NR == FNR) { n[$4] = $2; b[$4] = $3 }
    else if ($3 - b[$4] > 1048576)
      printf "%+10d %+12d  %s\n", $2 - n[$4], $3 - b[$4], $4 }' \
  "$OUT/day3.txt" "$OUT/day9.txt" | sort -k2 -gr
