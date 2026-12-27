#!/usr/bin/env bash
# Read the profiles that spring-alloc.sh wrote to out/S03.
#   ./capture.sh S03-alloc-report ./spring-alloc-report.sh
cd "$(dirname "$0")/out/S03" || exit 1

echo "jfr view allocation-by-site alloc.jfr"
jfr view --width 78 allocation-by-site alloc.jfr | sed -n 4,13p

echo
echo "asprof -e alloc: the stack with the most bytes, by layer"
sort -t' ' -k1,1 all.collapsed | awk '{if ($NF > max) {max = $NF; s = $0}}
  END {sub(/ [0-9]+$/, "", s); print s}' | tr ';' '\n' | awk '
  {layer = "JDK"}
  /^org\/apache/ || /^jakarta/ {layer = "Tomcat"}
  /^org\/springframework/ {layer = "Spring"}
  /^kotlin/ {layer = "Kotlin reflection"}
  /^waybill/ {layer = "waybill"}
  {n[layer]++; if (layer == "waybill") own = own "\n  " NR ": " $0}
  END {for (l in n) printf "%4d %s\n", n[l], l
    print "waybill frames, counted from the bottom:" own}'

for profile in all ours; do
  echo
  case $profile in
    all) echo "asprof -e alloc, bytes by the first waybill frame" ;;
    ours) echo "the same with -I 'waybill/*'" ;;
  esac
  ../../own-frames.sh $profile.collapsed | head -8
done
