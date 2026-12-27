#!/usr/bin/env bash
# The incident of chapter 16 in the Spring Boot edition, CS settings,
# with its own metrics read every four seconds from a second container.
#   ./spring-incident.sh <release> [extra JVM flags]
cd "$(dirname "$0")" || exit 1
if [ "${WAYBILL_LOCK_HELD:-}" = "" ]; then
  exec ./with-lock.sh "$0" "$@"
fi
release=$1
shift
name=S09-$release
box=waybill-$name
poll=$(mktemp)

docker rm -f "$box" >/dev/null 2>&1
(until [ "$(docker inspect -f '{{.State.Running}}' "$box" \
    2>/dev/null)" = true ]; do sleep 0.2; done
  docker run --rm --network "container:$box" -v "$PWD":/work -w /work \
    eclipse-temurin:25-jdk java -Xmx64m -cp 'load/build/stage/*' \
    waybill.load.ActuatorPoll http://localhost:8081 68 4) > "$poll" 2>&1 &

./run-spring.sh container -r "$release" -n "$name" -M 640m \
  -e MALLOC_ARENA_MAX=2 -l 30 -d 60 -- "$@"
wait
echo
tee "out/$name/poll.txt" < "$poll"
rm -f "$poll"
