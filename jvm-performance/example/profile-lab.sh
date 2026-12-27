#!/usr/bin/env bash
# Start a lab program, wait $WAIT (4) s, and run async-profiler on it.
#   ASPROF=<path to asprof> ./profile-lab.sh waybill.ch09.WallVersusCpu \
#       -e wall -t -d 10 -o flat=8
set -u
program=$1
shift
java -Xms512m -Xmx512m -XX:+UseG1GC \
  -XX:+UnlockDiagnosticVMOptions -XX:+DebugNonSafepoints \
  -cp 'labs/build/stage/*' "$program" &
sleep "${WAIT:-4}"
"$ASPROF" "$@" $!
wait
