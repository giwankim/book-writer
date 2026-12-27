#!/usr/bin/env bash
# The Spring Boot edition, with the options of the plain one:
#
#   ./run-spring.sh [options of run-service.sh] [-- extra JVM flags]
#   ./run-spring.sh container [options of run-container.sh] [-- ...]
#
# Spring properties go in as JVM flags, after the "--".
cd "$(dirname "$0")" || exit 1
export WAYBILL_APP='-jar spring-app/build/extracted/spring-app.jar'
if [ "${1:-}" = container ]; then
  shift
  exec ./run-container.sh "$@"
fi
exec ./run-service.sh "$@"
