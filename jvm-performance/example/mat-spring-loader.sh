#!/usr/bin/env bash
# What holds one of the class loaders in the dump of S07a.
#   TOOLS=... ./capture.sh S07a-mat-loader ./mat-spring-loader.sh
set -u
cd "$(dirname "$0")" || exit 1
if [ ! -f /.dockerenv ]; then
  exec docker run --rm -v "$TOOLS/mat":/mat -v "$PWD":/work -w /work \
    eclipse-temurin:25-jdk ./mat-spring-loader.sh
fi

rm -rf out/S07a/mat
mkdir -p out/S07a/mat
ln out/S07a/loaders.hprof out/S07a/mat/
cd out/S07a/mat || exit 1

query() {
  echo
  echo "$1"
  /mat/mat/ParseHeapDump.sh loaders.hprof -format=txt -unzip -limit=4 \
    "-command=$1" org.eclipse.mat.api:query >> mat.log 2>&1
  mv loaders_Query/pages/Query_Command2.txt "$2.txt"
  rm -rf loaders_Query*
  grep -v Total "$2.txt" | sed "s/ @ 0x[0-9a-f]*//" | cut -c1-105
}

query duplicate_classes duplicates
query "path2gc $(grep -o -m1 '0x[0-9a-f]*' duplicates.txt)" path
