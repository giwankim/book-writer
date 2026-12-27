#!/usr/bin/env bash
# waybill.ch09.ObserverCost in fresh Linux JVMs: JFR started with the JVM,
# with all events off, with the default ones, and no JFR. 8 s each.
#   ./observer-fresh.sh none default off
cd "$(dirname "$0")" || exit 1
for settings in "$@"; do
  flag=-XX:StartFlightRecording=filename=/tmp/a.jfr,settings=$settings
  if [ "$settings" = off ]; then flag=-XX:+UseG1GC; fi
  echo "JVM started with JFR settings: $settings"
  docker run --rm -v "$PWD":/work:ro -w /work eclipse-temurin:25-jdk \
    java -Xms512m -Xmx512m -XX:+UseG1GC "$flag" \
    -cp 'labs/build/stage/*' waybill.ch09.ObserverCost off off |
    sed -n 's/^off  */  /p'
done
