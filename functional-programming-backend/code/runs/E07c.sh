#!/usr/bin/env bash
source runs/lib.sh
source runs/jvm.sh

run_main labs-java fairground.labs.ch07.SameShape
echo
run_main labs-kotlin fairground.labs.ch07.SameShapeKt
