#!/usr/bin/env bash
# The same 3,000 manifests under async-profiler, which records malloc and
# free: which stacks allocated native memory that was never freed?
# Linux, with async-profiler unpacked at /ap.
#   nativemem.sh 1.3
set -u
cd "$(dirname "$0")" || exit 1
OUT=out/P41-nativemem-$1
AGENT=/ap/lib/libasyncProfiler.so
rm -rf "$OUT"
mkdir -p "$OUT"

java -Xms512m -Xmx512m -XX:+UseG1GC \
  -agentpath:"$AGENT=start,event=nativemem,file=$OUT/native.jfr" \
  -cp 'labs/build/stage/*' waybill.ch13.DeflaterGrowth "$1" 100 \
  > "$OUT/growth.txt"

/ap/bin/jfrconv --nativemem --leak --total -o collapsed \
  "$OUT/native.jfr" "$OUT/leak.txt"
tail -1 "$OUT/growth.txt"
echo
awk '{n = split($0, f, " "); bytes = f[n]; sub(/ [0-9]+$/, "")
  total += bytes
  if (/waybill/) { ours += bytes; stack[$0] += bytes } }
  END {printf "never freed: %.1f MB, through our code: %.1f MB\n\n",
      total / 1048576, ours / 1048576
    for (s in stack)
      if (stack[s] > 1048576) printf "%d\t%s\n", stack[s], s
  }' "$OUT/leak.txt" | awk -F'\t' '
  NF < 2 {print; next}
  {printf "%.1f MB\n", $1 / 1048576; n = split($2, f, ";")
   for (i = n; i > 0; i--) print "  " f[i]}'
