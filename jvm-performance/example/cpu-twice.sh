#!/usr/bin/env bash
# Release 1.0 under the usual load, profiled by JFR and async-profiler at
# the same time, and the two profiles in one table.
#   ASPROF=<path to asprof> ./cpu-twice.sh P21-mac [JFR.start options]
name=$1
shift
./run-service.sh -n "$name" -r 1.0 -q 1000 -w 10 -d 50 \
  -m "./profile-twice.sh $*"
echo
java -cp 'labs/build/stage/*' waybill.ch09.CpuTwice \
  "out/$name/cpu.jfr" "out/$name/cpu.collapsed"
