#!/usr/bin/env bash
# Print the CPU time that the collector's threads use over the next $1
# seconds, concurrent work included. The VM thread counts as one of them:
# Serial collects on it. Meant for run-service.sh -m './gc-threads.sh 10'.
java=${WAYBILL_JAVA:-java}
jcmd=$(dirname "$(command -v "$java")")/jcmd
cpu_millis() {
  "$jcmd" "$PID" Thread.print |
    sed -nE 's/^"(GC Thread|G1 |Z[A-Z]|VM Thread).* cpu=([0-9.]+)ms.*/\2/p' |
    awk '{sum += $1} END {print sum}'
}
before=$(cpu_millis)
sleep "$1"
after=$(cpu_millis)
awk -v a="$before" -v b="$after" -v s="$1" 'BEGIN {
  printf "CPU of GC threads %.1f ms per second (over %d s)\n",
    (b - a) / s, s }'
