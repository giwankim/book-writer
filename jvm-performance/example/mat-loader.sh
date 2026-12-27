#!/usr/bin/env bash
# Read the dump of reload-stats.sh 1.3 with Eclipse MAT in batch mode: which
# classes were loaded more than once, and what holds one of their loaders.
#   TOOLS=... ./capture.sh P40d-mat-loader ./mat-loader.sh
set -u
cd "$(dirname "$0")" || exit 1
if [ ! -f /.dockerenv ]; then
  exec docker run --rm -v "$TOOLS/mat":/mat -v "$PWD":/work -w /work \
    eclipse-temurin:25-jdk ./mat-loader.sh
fi

rm -rf out/P40-stats-1.3/mat
mkdir -p out/P40-stats-1.3/mat
ln out/P40-stats-1.3/reloads.hprof out/P40-stats-1.3/mat/
cd out/P40-stats-1.3/mat || exit 1

report() {
  /mat/mat/ParseHeapDump.sh reloads.hprof -format=txt -unzip "$@" \
    >> mat.log 2>&1
}
query() {
  echo
  echo "$1"
  report -limit=3 "-command=$1" org.eclipse.mat.api:query
  mv reloads_Query/pages/Query_Command2.txt "$2.txt"
  rm -rf reloads_Query*
  grep -v Total "$2.txt" | cut -c1-85
}

report org.eclipse.mat.api:suspects
echo "org.eclipse.mat.api:suspects"
fold -s -w 78 reloads_Leak_Suspects/pages/Description19.txt | head -6
query duplicate_classes duplicates
query "path2gc $(grep -o -m1 '0x[0-9a-f]*' duplicates.txt)" path
