#!/usr/bin/env bash
# Time to the first answer and the first 2,000 requests of release 1.0 of
# the Spring Boot edition: without an AOT cache, and with one written by
# a training run of the same 2,000 requests.
set -u
cd "$(dirname "$0")" || exit 1
OUT=out/S02
rm -rf "$OUT"
mkdir -p "$OUT"
flags="-Xms512m -Xmx512m -XX:+UseG1GC -Dlogging.level.root=warn"
app="-Dwaybill.release=1.0 -jar spring-app/build/extracted/spring-app.jar"

# shellcheck disable=SC2086
start() {
  java -cp 'labs/build/stage/*' waybill.ch06.FirstRequests \
    java $flags "$@" $app
}

echo "training run"
start -XX:AOTCacheOutput="$OUT/spring.aot" > "$OUT/training.txt" 2>&1
ls -l "$OUT/spring.aot" | awk '{printf "spring.aot, %.0f MB\n", $5 / 1048576}'
for run in 1 2; do
  echo
  echo "a: without the cache, run $run"
  start
  echo
  echo "b: with the cache, run $run"
  start -XX:AOTCache="$OUT/spring.aot"
done
