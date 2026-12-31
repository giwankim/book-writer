#!/usr/bin/env bash
source runs/lib.sh
source runs/jvm.sh

echo "=== version 1: a function inside a function"
run_main plan fairground.plan.v1.DepthKt
echo
echo "=== version 2: steps as data, and a loop"
run_main plan fairground.plan.v2.DepthKt
