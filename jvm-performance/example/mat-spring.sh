#!/usr/bin/env bash
# Read the day 9 dump of spring-leak.sh 1.2 with Eclipse MAT in batch mode.
# $TOOLS holds MAT for Linux, unpacked under mat/ (see README.md).
#   TOOLS=... ./capture.sh S05-mat ./mat-spring.sh
set -u
cd "$(dirname "$0")" || exit 1
if [ ! -f /.dockerenv ]; then
  exec docker run --rm -v "$TOOLS/mat":/mat -v "$PWD":/work -w /work \
    eclipse-temurin:25-jdk ./mat-spring.sh
fi

rm -rf out/S05-1.2/mat
mkdir -p out/S05-1.2/mat
ln out/S05-1.2/day9.hprof out/S05-1.2/mat/
cd out/S05-1.2/mat || exit 1

report() {
  /mat/mat/ParseHeapDump.sh day9.hprof -format=txt -unzip "$@" \
    >> mat.log 2>&1
}
query() {
  echo
  echo "$1"
  report -limit=12 "-command=$1" org.eclipse.mat.api:query
  mv day9_Query/pages/Query_Command2.txt "$2.txt"
  rm -rf day9_Query*
  grep -v Total "$2.txt" | sed 's/ @ 0x[0-9a-f]*//; s/ *| *[0-9.]*% *$//' |
    awk -F' *[|] +' 'NF > 2 && !/Class Name/ {
      name = $0; sub(/ *[|] +[0-9,]+ *[|] +[0-9,]+ *$/, "", name)
      printf "%-88.88s %12s\n", name, $NF}'
}

query dominator_tree dominators
CACHE=org.springframework.cache.concurrent.ConcurrentMapCache
query "path2gc SELECT * FROM $CACHE" path-cache
query 'path2gc SELECT * FROM waybill.index.CompactIndex' path-index
query "path2gc SELECT * FROM \
io.micrometer.core.instrument.simple.SimpleMeterRegistry" path-meters
