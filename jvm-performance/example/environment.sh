#!/usr/bin/env bash
# Describe the machine and the tools behind the captures.
#   ./environment.sh           writes captures/ENVIRONMENT.txt
#   ./environment.sh --short   prints one line
set -u
here=$(cd "$(dirname "$0")" && pwd)

short() {
  if [ "$(uname)" = Darwin ]; then
    echo "macOS $(sw_vers -productVersion) $(uname -m)," \
      "$(sysctl -n machdep.cpu.brand_string)," \
      "$(sysctl -n hw.ncpu) cores," \
      "$(($(sysctl -n hw.memsize) / 1073741824)) GB"
  else
    local memory cpus
    memory=$(cat /sys/fs/cgroup/memory.max 2>/dev/null || echo unknown)
    cpus=$(cat /sys/fs/cgroup/cpu.max 2>/dev/null || echo unknown)
    echo "Linux $(uname -r) $(uname -m), $(nproc) processors," \
      "$(. /etc/os-release && echo "$PRETTY_NAME")," \
      "memory.max=$memory cpu.max=$cpus"
  fi
}

if [ "${1:-}" = --short ]; then
  short
  exit
fi

jdk27=${WAYBILL_JAVA27:-$(ls -d "$HOME"/.sdkman/candidates/java/27*/bin/java \
  2>/dev/null | tail -1)}
{
  echo "Captured on $(date '+%Y-%m-%d')"
  echo
  echo "M: $(short)"
  echo
  java -version 2>&1
  if [ -n "$jdk27" ]; then
    echo
    "$jdk27" -version 2>&1
  fi
  if docker info >/dev/null 2>&1; then
    echo
    echo "L: Docker $(docker version -f '{{.Server.Version}}')," \
      "$(docker info -f '{{.KernelVersion}} {{.Architecture}}, {{.NCPU}} CPUs, {{.MemTotal}} bytes')"
    for image in eclipse-temurin:25-jdk eclipse-temurin:27-jdk; do
      echo
      echo "$image $(docker image inspect -f '{{index .RepoDigests 0}}' $image 2>/dev/null)"
      docker run --rm $image java -version 2>&1
    done
  fi
  echo
  echo "Libraries (gradle/libs.versions.toml):"
  sed -n '/^\[versions\]/,/^$/p' "$here/gradle/libs.versions.toml" | sed 1d
} > "$here/captures/ENVIRONMENT.txt"
cat "$here/captures/ENVIRONMENT.txt"
