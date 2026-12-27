#!/usr/bin/env bash
# What the JVM chooses by itself, by version and box size.
for box in '1 2g' '2 1700m' '2 1792m' '2 2g' '4 4g' '2 512m'; do
  read -r cpus memory <<< "$box"
  for version in 25 27; do
    docker run --rm --cpus="$cpus" --memory="$memory" \
        eclipse-temurin:$version-jdk java -XX:+PrintFlagsFinal -version \
        2>/dev/null | awk -v box="$cpus CPU, $memory" -v jdk=$version '
      $4 == "true" && $2 ~ /^Use(Serial|G1|Parallel)GC$/ { gc = $2 }
      $2 == "MaxHeapSize" { max = $4 / 1048576 }
      $2 == "InitialHeapSize" { initial = $4 / 1048576 }
      $2 == "ParallelGCThreads" { threads = $4 }
      END { printf "%-13s JDK %s  %-12s max %4d MB, initial %2d MB, " \
                   "%d parallel GC threads\n",
            box, jdk, gc, max, initial, threads }'
  done
done
