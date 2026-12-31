#!/usr/bin/env bash
source runs/lib.sh
source runs/jvm.sh

run_main labs-java fairground.labs.ch06.WrapComparison
echo
echo "lines of code, without package, imports and blank lines"
for file in WrapEverything WrapRefusals; do
  printf "%-20s %s\n" "$file" "$(grep -cvE "^(package|import|$)" \
    "labs-java/src/main/java/fairground/labs/ch06/$file.java")"
done
