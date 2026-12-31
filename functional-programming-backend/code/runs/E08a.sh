#!/usr/bin/env bash
source runs/lib.sh
source runs/jvm.sh

mkdir -p "$TRY"
run_main labs-kotlin fairground.labs.ch08.ParseTableKt > "$TRY/kotlin.txt"
run_main labs-java fairground.labs.ch08.ParseTable > "$TRY/java.txt"
echo "=== Kotlin (core-kotlin)"
cat "$TRY/kotlin.txt"
echo
echo "=== Java (core-java)"
if diff "$TRY/kotlin.txt" "$TRY/java.txt"; then echo "line for line the same"; fi
