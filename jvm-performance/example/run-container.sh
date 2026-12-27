#!/usr/bin/env bash
# Put the server alone in a container with limits (java is process 1) and
# the load generator in a second one that shares only its network.
#
#   ./run-container.sh [options] [-- extra JVM flags]
#
#   -i image    default eclipse-temurin:25-jdk
#   -M 512m     --memory (no swap)      -c 2   --cpus
#   -e A=b      environment variable for the server, e.g. MALLOC_ARENA_MAX=2
#   -m 'cmd'    run cmd on the host halfway through; $NAME is the container
#   -r -n -q -w -d -l -s   as in run-service.sh; -s defaults to C
#
# The JDK's HTTP server gets sun.net.httpserver.nodelay=true: without it,
# Linux adds 40 ms to the end of a streamed response (delayed ACK).
#
# Evidence goes to out/<name>, including cgroup.txt, sampled each second:
# memory.current in MB, periods throttled, microseconds throttled.
set -u
cd "$(dirname "$0")" || exit 1
if [ "${WAYBILL_LOCK_HELD:-}" = "" ]; then
  exec ./with-lock.sh "$0" "$@"
fi

image=eclipse-temurin:25-jdk memory=512m cpus=2 release=1.5 name=
rate=1000 warmup=10 duration=30 labels=0 settings=C during=
environment=WAYBILL_NOTE=
while getopts i:M:c:e:m:r:n:q:w:d:l:s: option; do
  case $option in
    i) image=$OPTARG ;; M) memory=$OPTARG ;; c) cpus=$OPTARG ;;
    e) environment=$OPTARG ;; m) during=$OPTARG ;;
    r) release=$OPTARG ;; n) name=$OPTARG ;;
    q) rate=$OPTARG ;; w) warmup=$OPTARG ;; d) duration=$OPTARG ;;
    l) labels=$OPTARG ;; s) settings=$OPTARG ;;
    *) exit 2 ;;
  esac
done
shift $((OPTIND - 1))
name=${name:-container-$release}
OUT=out/$name
export NAME=waybill-$name OUT

docker rm -f "$NAME" >/dev/null 2>&1
docker run -d --name "$NAME" --memory="$memory" --memory-swap="$memory" \
  --cpus="$cpus" -v "$PWD":/work -w /work -e WAYBILL_LOCK_HELD=host \
  -e WAYBILL_APP="${WAYBILL_APP:-}" -e "$environment" \
  "$image" ./run-service.sh -x -r "$release" -n "$name" -s "$settings" \
  -w "$warmup" -d "$duration" -- \
  -Dsun.net.httpserver.nodelay=true "$@" >/dev/null || exit 1
trap 'docker rm -f "$NAME" >/dev/null 2>&1' EXIT

running() {
  [ "$(docker inspect -f '{{.State.Running}}' "$NAME")" = true ]
}
verdict() {
  docker inspect -f 'exit {{.State.ExitCode}}, OOMKilled {{.State.OOMKilled}}' \
    "$NAME"
}

echo "$image, --memory=$memory --cpus=$cpus, settings $settings${1:+, extra: $*}"
if [ "$environment" != WAYBILL_NOTE= ]; then echo "$environment"; fi
until docker logs "$NAME" 2>&1 | grep -q 'ready on port .* ms'; do
  if ! running; then
    docker logs "$NAME" 2>&1 | tail -20
    echo "server never became ready: $(verdict)"
    exit 1
  fi
  sleep 0.2
done

docker exec "$NAME" sh -c 'while sleep 1; do
  echo $(($(cat /sys/fs/cgroup/memory.current) / 1048576)) \
    $(awk "/nr_throttled|throttled_usec/ {print \$2}" \
      /sys/fs/cgroup/cpu.stat)
done' > "$OUT/cgroup.txt" 2>/dev/null &

docker run --rm --network "container:$NAME" -v "$PWD":/work -w /work \
  "$image" java -Xmx512m -cp 'load/build/stage/*' \
  waybill.load.OpenLoopLoad --rate="$rate" --warmup="$warmup" \
  --duration="$duration" --labels="$labels" > "$OUT/load.txt" 2>&1 &
load=$!
if [ -n "$during" ]; then
  sleep $((warmup + duration / 2))
  bash -c "$during" || true
fi
wait "$load"
survived=no
if running; then
  survived=yes
  docker stop -t 20 "$NAME" >/dev/null
fi
docker logs "$NAME" > "$OUT/server.log" 2>&1
head -1 "$OUT/server.log"
echo
cat "$OUT/load.txt"
echo
if [ -s "$OUT/gc.log" ]; then
  # shellcheck disable=SC2046
  docker run --rm -v "$PWD":/work -w /work "$image" java \
    -cp 'load/build/stage/*' waybill.load.GcLogSummary "$OUT/gc.log" \
    $(awk '/^measured from/ {print $3, $5}' "$OUT/load.txt")
fi
awk -v measured=$((warmup + 1)) '
  {last = $1; if ($1 > peak) peak = $1; n = $2; us = $3}
  NR <= measured {n0 = $2; us0 = $3}
  END {printf "memory.current    %d MB, peak %d MB\n", last, peak
       printf "throttled         %d periods, %.1f s", n - n0, (us - us0) / 1e6
       printf " (before that: %d, %.1f s)\n", n0, us0 / 1e6}' \
  "$OUT/cgroup.txt"
errors=$(grep -c '^500 ' "$OUT/server.log")
if [ "$errors" -gt 0 ]; then echo "$errors errors logged"; fi
if [ $survived = yes ]; then
  echo "server alive at the end of the load"
  # 143 is our own SIGTERM.
  if ! verdict | grep -q '^exit \(143\|0\),'; then
    echo "but it died while shutting down: $(verdict)"
  fi
else
  echo "server died: $(verdict)"
fi
