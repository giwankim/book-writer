#!/usr/bin/env bash
# For run-service.sh -m: 22 s of JFR and of async-profiler, side by side.
#   ASPROF=<path to asprof> ./run-service.sh -r 1.0 -d 50 \
#       -m './profile-twice.sh [more JFR.start options]'
set -u
out=$PWD/$OUT
jcmd "$PID" JFR.start name=twice settings=profile duration=22s \
  filename="$out/cpu.jfr" "$@" > "$out/jfr-start.txt"
"$ASPROF" -e cpu -d 22 -o collapsed -f "$out/cpu.collapsed" "$PID" \
  > "$out/asprof.txt" 2>&1
sleep 2
