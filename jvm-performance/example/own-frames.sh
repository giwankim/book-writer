#!/usr/bin/env bash
# Share of the samples by the first waybill frame, from collapsed stacks.
#   ./own-frames.sh out/P24/wall.collapsed
awk '{
  n = $NF; sub(/ [0-9]+$/, ""); depth = split($0, frame, ";")
  own = "(no waybill frame)"
  for (i = depth; i > 0; i--)
    if (frame[i] ~ /^waybill\//) { own = frame[i]; break }
  samples[own] += n; all += n
}
END {
  for (own in samples)
    printf "%6.1f%% %6d  %s\n", 100 * samples[own] / all, samples[own], own
}' "$1" | sort -rn
