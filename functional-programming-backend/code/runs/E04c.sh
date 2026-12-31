#!/usr/bin/env bash
source runs/lib.sh
source runs/jvm.sh

echo "=== Java"
run_main labs-java fairground.labs.ch04.DeepSum
echo
echo "=== Kotlin"
run_main labs-kotlin fairground.labs.ch04.TailrecSumKt
