#!/usr/bin/env bash
source runs/lib.sh
source runs/jvm.sh

echo "=== a checked exception inside map"
try_java core-java "$BROKEN/E06b/CheckedInMap.java"
echo
echo "=== the usual way around it"
try_java core-java "$BROKEN/E06b/WrappedInMap.java"
