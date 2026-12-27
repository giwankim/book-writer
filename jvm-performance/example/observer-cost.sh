#!/usr/bin/env bash
# waybill.ch09.ObserverCost twice in a row in Linux containers, without and
# with one kind of observation, 20 s measured each. Appends a line to
# out/P27/results.txt: pages/s without, with, and the difference.
#   ./observer-cost.sh none|jfr-default|jfr-profile|nmt-summary|nmt-detail
#   ./observer-cost.sh jfr-default reversed      # the observed run first
set -u
cd "$(dirname "$0")" || exit 1
if [ "${WAYBILL_LOCK_HELD:-}" = "" ]; then
  exec ./with-lock.sh "$0" "$@"
fi
case $1 in
  none) flags= ;;
  jfr-default | jfr-profile)
    flags="-XX:StartFlightRecording=filename=/tmp/a.jfr,settings=${1#jfr-}" ;;
  nmt-summary | nmt-detail)
    flags=-XX:NativeMemoryTracking=${1#nmt-} ;;
  *) exit 2 ;;
esac

pages() {
  docker run --rm -v "$PWD":/work:ro -w /work eclipse-temurin:25-jdk \
    java -Xms512m -Xmx512m -XX:+UseG1GC "$@" \
    -cp 'labs/build/stage/*' waybill.ch09.ObserverCost |
    awk '/pages\/s/ {gsub(",", ""); print $1}'
}

mkdir -p out/P27
if [ "${2:-}" = reversed ]; then
  with=$(pages $flags) without=$(pages)
else
  without=$(pages) with=$(pages $flags)
fi
awk -v t="$(date +%H:%M:%S)" -v kind="$1" -v order="${2:-}" \
  -v a="$without" -v b="$with" 'BEGIN {
    printf "%s  %-12s %7d %7d %+6.1f%%  %s\n",
      t, kind, a, b, 100 * (b / a - 1), order }' | tee -a out/P27/results.txt
