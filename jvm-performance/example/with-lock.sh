#!/usr/bin/env bash
# Run a command while holding a machine-wide lock, so that two
# measurements never share the machine. Nested calls do not wait.
#
#   ./with-lock.sh cmd args...
set -u

LOCK=${WAYBILL_LOCK:-/tmp/waybill-measure.lock}

if [ $# -eq 0 ]; then
  echo "usage: $0 command [args...]" >&2
  exit 2
fi
if [ "${WAYBILL_LOCK_HELD:-}" = "$LOCK" ]; then
  exec "$@"
fi

holder() { cat "$LOCK/pid" 2>/dev/null; }

is_stale() {
  local pid
  pid=$(holder)
  if [ -n "$pid" ]; then
    ! kill -0 "$pid" 2>/dev/null
  else
    # No pid yet: the owner is between mkdir and echo, or died there.
    sleep 3
    [ -d "$LOCK" ] && [ -z "$(holder)" ]
  fi
}

# Only one waiter at a time may judge and remove a stale lock.
break_if_stale() {
  if mkdir "$LOCK.break" 2>/dev/null; then
    if is_stale; then
      echo "with-lock: removing stale lock of $(holder)" >&2
      rm -rf "$LOCK"
    fi
    rmdir "$LOCK.break"
  elif [ -n "$(find "$LOCK.break" -maxdepth 0 -mmin +1 2>/dev/null)" ]; then
    rmdir "$LOCK.break" 2>/dev/null
  fi
}

release() {
  if [ "$(holder)" = "$$" ]; then rm -rf "$LOCK"; fi
}

waited=0
until mkdir "$LOCK" 2>/dev/null; do
  if [ $((waited % 60)) -eq 0 ]; then
    echo "with-lock: waiting for $(holder): $(cat "$LOCK/cmd" 2>/dev/null)" >&2
  fi
  if ! kill -0 "$(holder)" 2>/dev/null; then break_if_stale; fi
  sleep 1
  waited=$((waited + 1))
done
echo $$ > "$LOCK/pid"
echo "$*" > "$LOCK/cmd"
trap release EXIT

child=
trap '[ -n "$child" ] && kill -TERM "$child" 2>/dev/null' INT TERM
WAYBILL_LOCK_HELD=$LOCK "$@" <&0 &
child=$!
wait "$child"
status=$?
# A signal interrupts the first wait; the second one sees the child end.
while kill -0 "$child" 2>/dev/null; do
  wait "$child"
  status=$?
done
exit $status
