#!/usr/bin/env bash
# Print the cores that container $NAME uses over the next $1 seconds.
# Meant for run-container.sh -m './container-cpu.sh 12'.
usage() {
  docker exec "$NAME" awk '/^usage_usec/ {print $2}' /sys/fs/cgroup/cpu.stat
}
before=$(usage)
sleep "$1"
after=$(usage)
awk -v us=$((after - before)) -v s="$1" 'BEGIN {
  printf "CPU               %.2f cores (over %d s)\n", us / s / 1e6, s }'
