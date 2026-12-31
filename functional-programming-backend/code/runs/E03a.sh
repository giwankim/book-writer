#!/usr/bin/env bash
source runs/lib.sh
source runs/jvm.sh

echo "=== Java"
run_main labs-java fairground.labs.ch03.ShallowBatch
echo
echo "=== Kotlin"
run_main labs-kotlin fairground.labs.ch03.ReadOnlyListKt
