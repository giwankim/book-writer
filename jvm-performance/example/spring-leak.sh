#!/usr/bin/env bash
# Replay ten days in the Spring Boot edition, read the live data size from
# the actuator every night, and dump the heap on day 9.
#   ./capture.sh S05-day-replay-1.2 ./spring-leak.sh 1.2 -Xmx512m
set -u
cd "$(dirname "$0")" || exit 1
release=$1
shift
OUT=out/S05-$release${NAME:-}
rm -rf "$OUT"
mkdir -p "$OUT"

java -XX:+UseG1GC -XX:+ExitOnOutOfMemoryError "$@" \
  -Dwaybill.release="$release" -Dwaybill.parcels=0 -Dwaybill.runFor=0s \
  -Dspring.profiles.active=replay \
  -jar spring-app/build/extracted/spring-app.jar > "$OUT/server.log" 2>&1 &
PID=$!
meter() {
  curl -s "localhost:8081/actuator/metrics/$1" |
    sed -n 's/.*"value":\([0-9.E]*\).*/\1/p' | awk '{printf "%d", $1}'
}

echo "day  live MB  jvm.gc.live.data.size, MB  jvm.memory.used, MB"
for day in 1 2 3 4 5 6 7 8 9 10; do
  until grep -q "^ *$day " "$OUT/server.log"; do
    if ! kill -0 "$PID" 2>/dev/null; then
      grep -m1 OutOfMemoryError "$OUT/server.log"
      exit 1
    fi
    sleep 0.1
  done
  sleep 0.5
  grep "^ *$day " "$OUT/server.log" | awk \
    -v live="$(meter jvm.gc.live.data.size)" \
    -v used="$(meter 'jvm.memory.used?tag=area:heap')" \
    '{printf "%3d %8.1f %18.1f %21.1f\n", $1, $2, live / 1048576,
      used / 1048576}'
  if [ "$day" = 9 ]; then
    jcmd "$PID" GC.class_histogram > "$OUT/day9.txt"
    jcmd "$PID" GC.heap_dump "$PWD/$OUT/day9.hprof" > "$OUT/dump.log"
  fi
done
wait "$PID"
