#!/usr/bin/env bash
source runs/lib.sh
source runs/jvm.sh

echo "=== Kotlin: either, bind, ensure"
run_main labs-kotlin fairground.labs.ch07.OpenPayoutKt
echo
echo "=== Java: the same steps with nested flatMap"
run_main labs-java fairground.labs.ch07.OpenNested
