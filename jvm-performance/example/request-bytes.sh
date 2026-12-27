#!/usr/bin/env bash
# Bytes that one release allocates per request, in both editions: one
# client, one kind of request at a time.
#   ./capture.sh S04-request-bytes-1.0 ./request-bytes.sh 1.0
cd "$(dirname "$0")" || exit 1
release=$1
ask="java -cp 'labs/build/stage/*' waybill.ch11.RequestBytes \$PID"
for script in run-service run-spring; do
  echo "./$script.sh, release $release"
  "./$script.sh" -n "S04-$script-$release" -r "$release" -d 0 -t 32 \
    -m "$ask" -- -Dwaybill.archiveEvery=0s | grep 'B/request'
done
