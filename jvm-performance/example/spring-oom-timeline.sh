#!/usr/bin/env bash
# The Spring Boot edition in the C settings: memory.current while it
# starts, idles for five seconds, and gets its first load.
cd "$(dirname "$0")" || exit 1
box=waybill-S08a-timeline
image=eclipse-temurin:25-jdk
log=out/S08a-timeline.txt
rm -f "$log"
docker rm -f $box >/dev/null 2>&1
docker run -d --name $box --memory=512m --memory-swap=512m --cpus=2 \
  -v "$PWD":/work -w /work -e WAYBILL_LOCK_HELD=host \
  -e WAYBILL_APP='-jar spring-app/build/extracted/spring-app.jar' \
  $image ./run-service.sh -x -r 1.5 -n S08a-timeline -s C >/dev/null
trap 'docker rm -f $box >/dev/null 2>&1' EXIT
docker exec $box sh -c 'while sleep 0.5; do
  echo "$(cut -d" " -f1 /proc/uptime)" \
    "$(($(cat /sys/fs/cgroup/memory.current) / 1048576)) MB" \
    "$(awk "/^Threads/ {print \$2}" /proc/1/status) threads"
done' >> "$log" &
until docker logs $box 2>&1 | grep -q 'ready on port .* ms'; do
  sleep 0.2
done
sleep 5
echo "load starts" >> "$log"
docker run --rm --network container:$box -v "$PWD":/work -w /work $image \
  java -cp 'load/build/stage/*' waybill.load.OpenLoopLoad --warmup=5 \
  --duration=5 >/dev/null 2>&1
awk 'start == "" {start = $1} /load/ {print; next}
  {printf "%5.1f s %5s MB %5s threads\n", $1 - start, $2, $4}' \
  "$log"
docker inspect -f 'exit {{.State.ExitCode}}, OOMKilled {{.State.OOMKilled}}' \
  $box
