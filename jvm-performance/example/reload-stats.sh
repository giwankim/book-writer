#!/usr/bin/env bash
# Reload the courier adapter 1,000 times, collect garbage, and count the
# class loaders that are left.
#   ./capture.sh P40c-loaders-1.3 ./reload-stats.sh 1.3
set -u
cd "$(dirname "$0")" || exit 1
OUT=out/P40-stats-$1
rm -rf "$OUT"
mkdir -p "$OUT"

java -Xms512m -Xmx512m -XX:+UseG1GC -XX:MaxMetaspaceSize=64m \
  -cp 'labs/build/stage/*' \
  waybill.ch13.CourierReload "$1" 1000 > "$OUT/reloads.txt" &
PID=$!
until grep -q '^ *1000 ' "$OUT/reloads.txt"; do sleep 0.1; done
jcmd "$PID" GC.run >&2
jcmd "$PID" VM.classloader_stats > "$OUT/loader-stats.txt"
jcmd "$PID" VM.classloaders > "$OUT/loaders.txt"
jcmd "$PID" VM.metaspace > "$OUT/metaspace.txt"
jcmd "$PID" GC.heap_dump "$PWD/$OUT/reloads.hprof" >&2
jars=$(lsof -p "$PID" | grep -c courier-plugin.jar)
wait "$PID"

cat "$OUT/reloads.txt"
echo
echo "VM.classloader_stats: URLClassLoaders" \
  "$(grep -c 'java.net.URLClassLoader' "$OUT/loader-stats.txt")"
sed -n 2,7p "$OUT/loader-stats.txt"
echo ...
grep '^Total' "$OUT/loader-stats.txt"
echo
echo "open handles on courier-plugin.jar: $jars"
echo
echo "VM.classloaders"
sed 1d "$OUT/loaders.txt"
echo
echo "VM.metaspace"
sed -n 2,9p "$OUT/metaspace.txt"
