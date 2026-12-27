#!/usr/bin/env bash
# Count the courier's class loaders after a full GC, three times, five
# seconds apart. Meant for run-spring.sh -m ./courier-loaders.sh
for i in 1 2 3; do
  if [ $i -gt 1 ]; then sleep 5; fi
  jcmd "$PID" GC.run > /dev/null
  jcmd "$PID" VM.classloader_stats > "$OUT/loaders.txt"
  up=$(jcmd "$PID" VM.uptime | awk 'NR == 2 {printf "%d", $1}')
  threads=$(jcmd "$PID" Thread.print | grep -c '^"')
  awk -v up="$up" -v threads="$threads" '
    /java.net.URLClassLoader/ {n++; classes += $4}
    END {printf "%3d s: %d courier loaders with %d classes, %d threads\n",
      up, n, classes, threads}' "$OUT/loaders.txt"
done
jcmd "$PID" GC.heap_dump "$PWD/$OUT/loaders.hprof" > /dev/null
