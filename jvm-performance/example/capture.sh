#!/usr/bin/env bash
# Run a command and keep what it prints in captures/<name>.txt, with the
# command and the environment on top. Takes the measurement lock.
#
#   ./capture.sh P02-cache-walk java -cp 'labs/build/stage/*' \
#       waybill.ch01.CacheWalk
#
# WAYBILL_NOTE adds one "# note:" line to the header.
set -u
here=$(cd "$(dirname "$0")" && pwd)

if [ $# -lt 2 ]; then
  echo "usage: $0 name command [args...]" >&2
  exit 2
fi
if [ "${WAYBILL_LOCK_HELD:-}" = "" ]; then
  exec "$here/with-lock.sh" "$0" "$@"
fi

name=$1
shift
out=$here/captures/$name.txt
mkdir -p "$here/captures"

quoted() {
  local arg
  for arg in "$@"; do
    case $arg in
      *[!A-Za-z0-9_./:=,+@%-]*) printf " '%s'" "$arg" ;;
      *) printf ' %s' "$arg" ;;
    esac
  done
}

# The JVM that runs: the command itself, or the one run-service.sh uses.
java=${WAYBILL_JAVA:-java}
case ${1##*/} in java) java=$1 ;; esac

{
  echo "# command:$(quoted "$@")"
  echo "# date: $(date '+%Y-%m-%d %H:%M:%S %z')"
  echo "# java: $("$java" -version 2>&1 | sed -n 2p)"
  echo "# platform: $("$here/environment.sh" --short)"
  if [ -n "${WAYBILL_NOTE:-}" ]; then echo "# note: $WAYBILL_NOTE"; fi
  echo
} > "$out"
"$@" 2>&1 | tee -a "$out"
status=${PIPESTATUS[0]}
if [ "$status" -ne 0 ]; then echo "# exit: $status" | tee -a "$out"; fi
exit "$status"
