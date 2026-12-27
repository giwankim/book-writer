#!/usr/bin/env bash
# Print where the memory of container $NAME goes, after $1 more seconds.
# Meant for run-container.sh -m './container-memory.sh 13'.
sleep "${1:-0}"

docker exec "$NAME" cat /proc/1/status > "$OUT/status.txt"
docker exec "$NAME" cat /sys/fs/cgroup/memory.stat \
  > "$OUT/memory.stat.txt"

# jcmd is a JVM too: inside $NAME it would count against the limit.
docker run --rm -i --pid "container:$NAME" -v "$PWD/$OUT":/out -w /out \
  "${IMAGE:-eclipse-temurin:25-jdk}" sh -s <<'END'
jcmd 1 VM.native_memory summary > nmt.txt
jcmd 1 VM.metaspace > metaspace.txt
jcmd 1 VM.classloader_stats > loaders.txt
jcmd 1 Compiler.codecache > codecache.txt
jcmd 1 GC.heap_info > heap.txt
cat /proc/1/smaps > smaps.txt
END

row='%-24s %8.1f %9.1f\n'
echo
n='=\([0-9]*\)KB'
sed -n "s/^[- ]*\([A-Z][A-Za-z ]*\):* (*reserved$n, committed$n.*/\1;\2;\3/p" \
  "$OUT/nmt.txt" | awk -F';' -v row="$row" '
  BEGIN {printf "%-24s %8s %9s\n", "NMT, MB", "reserved", "committed"}
  $3 >= 1024 {printf row, $1, $2 / 1024, $3 / 1024}'
echo
sed -n 's/^ *(classes #\([0-9]*\))/classes           \1/p' "$OUT/nmt.txt"
awk '/^Total = / {print "loaders          ", $3}' "$OUT/loaders.txt"
awk '/^ *Both:.* reserved/ {print "metaspace        ", $5, $6, "committed"}' \
  "$OUT/metaspace.txt"
grep -o ' used=[0-9]*' "$OUT/codecache.txt" | awk -F= '{used += $2}
  END {printf "code cache used   %.1f MB\n", used / 1024}'
awk '/^Threads/ {print "threads          ", $2}
  /^VmRSS/ {printf "RSS               %d MB\n", $2 / 1024}' "$OUT/status.txt"
awk '$1 == "anon" || $1 == "file" || $1 == "kernel" {
  printf "%-17s %d MB\n", "cgroup " $1, $2 / 1048576}' \
  "$OUT/memory.stat.txt"
# A malloc arena of glibc is a mapping that starts at a multiple of 64 MB.
awk '/^[0-9a-f]+-[0-9a-f]+ / {
    arena = length($1) > 20 && $1 ~ /^[0-9a-f]+[048c]000000-/ \
      && $2 == "rw-p" && NF == 5
    arenas += arena}
  arena && $1 == "Rss:" {kb += $2}
  END {printf "malloc arenas     %d, %d MB\n", arenas, kb / 1024}' \
  "$OUT/smaps.txt"
