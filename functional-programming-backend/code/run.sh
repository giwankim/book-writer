#!/usr/bin/env bash
# Run one experiment and keep what it printed. Usage: ./run.sh E13c
set -uo pipefail
cd "$(dirname "$0")"
script="runs/$1.sh"
[ -f "$script" ] || { echo "no such run: $1" >&2; exit 2; }
bash "$script" 2>&1 | tee "captures/$1.txt"
exit "${PIPESTATUS[0]}"
