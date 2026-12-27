#!/usr/bin/env bash
# Read the day 9 dump of heap-leak.sh with Eclipse MAT in batch mode.
# $TOOLS holds MAT for Linux, unpacked under mat/ (see README.md).
#   TOOLS=... ./capture.sh P38-mat ./mat-leak.sh
set -u
cd "$(dirname "$0")" || exit 1
if [ ! -f /.dockerenv ]; then
  exec docker run --rm -v "$TOOLS/mat":/mat -v "$PWD":/work -w /work \
    eclipse-temurin:25-jdk ./mat-leak.sh
fi

rm -rf out/P38/mat
mkdir -p out/P38/mat
ln out/P38/day9.hprof out/P38/mat/
cd out/P38/mat || exit 1

report() {
  /mat/mat/ParseHeapDump.sh day9.hprof -format=txt -unzip \
    -limit=1000000 "$@" \
    >> mat.log 2>&1
}
query() {
  echo
  echo "$1"
  report "-command=$1" org.eclipse.mat.api:query
  mv day9_Query/pages/Query_Command2.txt "$2.txt"
  rm -rf day9_Query*
}

report org.eclipse.mat.api:suspects
echo "org.eclipse.mat.api:suspects"
cat day9_Leak_Suspects/pages/Accumulated_Objects_20.txt

query 'oql "SELECT s AS object, s.@retainedHeapSize AS retained
  FROM \"waybill[.].*(Index|Counters)\" s"' retained
cat retained.txt

query 'oql "SELECT s.id FROM waybill.index.CompactParcel s"' ids
echo "day  parcels"
tr -d ', ' < ids.txt | awk '/^[0-9]+$/ {n[int($1 / 1000000)]++}
  END {for (day in n) printf "%3d %8d\n", day, n[day]}' | sort -n

query 'path2gc SELECT * FROM waybill.index.CompactParcel s
  WHERE s.id = 1000001L;' path-parcel
grep -v Total path-parcel.txt | cut -c1-108

NODE='java.util.concurrent.ConcurrentHashMap$Node'
query "path2gc SELECT * FROM $NODE n
  WHERE toString(n.key) = \\\"page.views{parcel=WB000001000001}\\\";" \
  path-counter
grep -v Total path-counter.txt | cut -c1-108
