#!/usr/bin/env bash
# Compress 3,000 small manifests in a quiet 512 MB heap (Linux only) and
# compare what the process holds with what native memory tracking knows.
#   deflater-growth.sh 1.3
set -u
cd "$(dirname "$0")" || exit 1
OUT=out/P41-$1
rm -rf "$OUT"
mkdir -p "$OUT"

java -Xms512m -Xmx512m -XX:+UseG1GC -XX:NativeMemoryTracking=summary \
  -Xlog:gc:file="$OUT/gc.log" -cp 'labs/build/stage/*' \
  waybill.ch13.DeflaterGrowth "$1" 100 > "$OUT/growth.txt" &
PID=$!
wait_for() {
  until grep -q "^ *$1 " "$OUT/growth.txt"; do sleep 0.1; done
}
rss() { awk '/^VmRSS/ {printf "%d MB\n", $2 / 1024}' "/proc/$PID/status"; }

wait_for 500
jcmd "$PID" VM.native_memory baseline > /dev/null
wait_for 3000
jcmd "$PID" VM.native_memory summary.diff scale=MB > "$OUT/nmt-diff.txt"
echo "at 3,000            $(rss)" > "$OUT/rss.txt"
jcmd "$PID" System.trim_native_heap > /dev/null
echo "after a trim        $(rss)" >> "$OUT/rss.txt"
jcmd "$PID" GC.run > /dev/null
sleep 0.3
echo "after a full GC     $(rss)" >> "$OUT/rss.txt"
jcmd "$PID" System.trim_native_heap > /dev/null
echo "after another trim  $(rss)" >> "$OUT/rss.txt"
wait "$PID"

cat "$OUT/growth.txt"
echo
echo "GC log:"
cat "$OUT/gc.log"
echo
echo "NMT, change from 500 to 3,000 manifests:"
grep -A2 '^Total' "$OUT/nmt-diff.txt" | grep .
echo
echo "RSS"
cat "$OUT/rss.txt"
