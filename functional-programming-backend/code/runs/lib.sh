# Shared helpers for the run scripts. Each script starts with: source runs/lib.sh
set -euo pipefail
CODE="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$CODE"
_pids=()
_lock=""

_cleanup() {
  local pid
  for pid in ${_pids[@]+"${_pids[@]}"}; do kill "$pid" 2>/dev/null || true; done
  [ -z "$_lock" ] || rmdir "$_lock" 2>/dev/null || true
}
trap _cleanup EXIT

quiet() { "$@" > "$CODE/build/last-quiet.$$" 2>&1 || { cat "$CODE/build/last-quiet.$$" >&2; return 1; }; }
gradle_quiet() { mkdir -p "$CODE/build"; quiet ./gradlew --console=plain -q "$@"; }

# Start a process that is stopped when the script ends, then wait for its port.
background() { # port command...
  local port="$1"; shift
  mkdir -p "$CODE/build"
  "$@" > "$CODE/build/background-$port.log" 2>&1 &
  _pids+=("$!")
  local i
  for i in $(seq 1 240); do
    nc -z localhost "$port" 2>/dev/null && return 0
    kill -0 "$!" 2>/dev/null || { cat "$CODE/build/background-$port.log" >&2; return 1; }
    sleep 0.25
  done
  echo "nothing listening on $port" >&2; return 1
}

# start_bank [port] — also exports BANK_PORT and BANK_URL for the app under test.
start_bank() {
  export BANK_PORT="${1:-9090}" BANK_URL="http://localhost:${1:-9090}"
  [ -x bank-sim/build/install/bank-sim/bin/bank-sim ] || gradle_quiet :bank-sim:installDist
  background "$BANK_PORT" bank-sim/build/install/bank-sim/bin/bank-sim
}

# use_db name — exports FAIRGROUND_DB and loads the sample sellers.
use_db() { export FAIRGROUND_DB="$1"; quiet docker compose -f db/compose.yaml up -d --wait; db/reset.sh "$1"; }
sql() { docker compose -f db/compose.yaml exec -T db psql -U fairground -d "$FAIRGROUND_DB" -c "$1"; }

# Only one timing measurement at a time on this machine.
timing_lock() {
  _lock_dir="$CODE/build/timing.lock"; mkdir -p "$CODE/build"
  until mkdir "$_lock_dir" 2>/dev/null; do sleep 2; done
  _lock="$_lock_dir"
}
