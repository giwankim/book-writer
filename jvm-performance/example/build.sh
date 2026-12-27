#!/usr/bin/env bash
# Compile everything and stage the jars, never during a measurement.
#   ./build.sh            all modules
#   ./build.sh labs       one module and what it needs
cd "$(dirname "$0")" || exit 1
tasks=stage
if [ $# -gt 0 ]; then
  tasks=
  for module in "$@"; do tasks="$tasks :$module:stage"; done
fi
# shellcheck disable=SC2086
exec ./with-lock.sh ./gradlew --quiet --console=plain $tasks
