#!/usr/bin/env bash
# Give the heap 80 % of a 512 MB container, put the usual load on it, and
# look at what is left behind.
#
#   ./killed-pod.sh name release [extra JVM flags]
cd "$(dirname "$0")" || exit 1
name=$1 release=$2
shift 2
out=out/$name
./run-container.sh -n "$name" -r "$release" -s none -- -XX:+UseG1GC \
  -XX:InitialRAMPercentage=80 -XX:MaxRAMPercentage=80 \
  "-Xlog:gc*:file=$out/gc.log:time,uptime,level,tags" \
  -XX:+HeapDumpOnOutOfMemoryError -XX:HeapDumpPath="$out/dumps" \
  -XX:+ExitOnOutOfMemoryError "$@" > "$out.txt" 2>&1
grep -E '^(Waybill|all|5xx|memory|server)' "$out.txt"

echo
echo '$ tail -1 gc.log'
tail -1 "$out/gc.log" | cut -d']' -f2-
echo
echo '$ grep -c OutOfMemoryError server.log'
grep -c OutOfMemoryError "$out/server.log"
echo
echo '$ ls dumps | wc -l'
find "$out/dumps" -type f | wc -l | tr -d ' '
