#!/usr/bin/env bash
# Run a lab program with a JFR recording and print views of it.
#   ./jfr-lab.sh waybill.ch09.AllocRanking out/P23/alloc.jfr \
#       'allocation-by-class' [extra JVM flags]
set -u
program=$1 file=$2 views=$3
shift 3
mkdir -p "$(dirname "$file")"
java -Xms512m -Xmx512m -XX:+UseG1GC \
  -XX:StartFlightRecording=filename="$file",settings=profile \
  -Xlog:jfr*=warning "$@" -cp 'labs/build/stage/*' "$program"
for view in $views; do
  jfr view --width 78 "$view" "$file"
done
