#!/usr/bin/env bash
source runs/lib.sh
source runs/jvm.sh

echo "=== the moves that exist"
run_main labs-kotlin fairground.labs.ch09.TransitionsKt
echo
echo "=== three moves that do not: Kotlin"
try_kotlin core-kotlin "$BROKEN/E09a/WrongMoves.kt"
echo
echo "=== the same three: Java"
try_java core-java "$BROKEN/E09a/WrongMoves.java"
