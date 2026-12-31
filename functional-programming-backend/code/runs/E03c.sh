#!/usr/bin/env bash
source runs/lib.sh

gradle_quiet :labs-kotlin:jmhJar
timing_lock
log=build/E03c.jmh.txt
java -jar labs-kotlin/build/libs/labs-kotlin-jmh.jar 'ch03.ListBenchmark' \
  -f 2 -wi 4 -w 500ms -i 5 -r 500ms -prof gc > "$log" 2>&1 || { cat "$log"; exit 1; }

grep '^# VM version' "$log" | sort -u
echo "# 2 forks, 4 warmups and 5 measurements of 0.5 s each; average time"
echo
awk '
  # name size mode count score ± error units
  /^ListBenchmark/ && $3 == "avgt" {
    split($1, part, /[.:]/); key = part[2] " " $2
    if ($1 !~ /:/) { order[++n] = key; time[key] = $5; error[key] = $7 }
    else if ($1 ~ /gc.alloc.rate.norm/) bytes[key] = $5
  }
  END {
    printf "%-24s %6s %14s %12s %16s\n", "benchmark", "size", "us/op", "error (+-)", "bytes/op"
    for (i = 1; i <= n; i++) {
      split(order[i], k, " ")
      printf "%-24s %6s %14s %12s %16.0f\n", k[1], k[2], time[order[i]], error[order[i]], bytes[order[i]]
    }
  }' "$log"
