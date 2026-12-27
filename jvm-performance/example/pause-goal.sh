#!/usr/bin/env bash
# The same 20 seconds of work under one pause goal after another.
#
#   ./pause-goal.sh heap goal...        ./pause-goal.sh 2g 200 20 5
cd "$(dirname "$0")" || exit 1
case $1 in *[mg]) heap=$1; shift ;; *) heap=512m ;; esac
mkdir -p out/P42
for goal in "$@"; do
  log=out/P42/$heap-$goal.log
  echo "-Xmx$heap -XX:MaxGCPauseMillis=$goal"
  java -Xms"$heap" -Xmx"$heap" -XX:+UseG1GC -XX:MaxGCPauseMillis="$goal" \
    "-Xlog:gc*:file=$log:time,uptime,level,tags" \
    -cp 'labs/build/stage/*' waybill.ch05.BusyIndex
  java -Xmx64m -cp 'load/build/stage/*' waybill.load.GcLogSummary "$log"
  echo
done
