#!/usr/bin/env bash
# waybill.ch09.ObserverCost in one Linux JVM, JFR recordings switched on
# and off while it runs, 4 s a phase.
cd "$(dirname "$0")" || exit 1
docker run --rm -v "$PWD":/work:ro -w /work eclipse-temurin:25-jdk \
  java -Xms512m -Xmx512m -XX:+UseG1GC -cp 'labs/build/stage/*' \
  waybill.ch09.ObserverCost off default off profile off default off \
  profile off default off profile off
