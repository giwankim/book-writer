#!/usr/bin/env bash
# Allocation profiles of a running server: everything, then only the
# stacks with a waybill frame, and a JFR recording over both.
#   ASPROF=... ./run-spring.sh -n S03 -d 60 -m ./spring-alloc.sh
jcmd "$PID" JFR.start settings=profile duration=24s \
  filename="$PWD/$OUT/alloc.jfr" > /dev/null
"$ASPROF" -e alloc -d 12 --total -o collapsed \
  -f "$PWD/$OUT/all.collapsed" "$PID"
"$ASPROF" -e alloc -d 12 --total -I 'waybill/*' -o collapsed \
  -f "$PWD/$OUT/ours.collapsed" "$PID"
