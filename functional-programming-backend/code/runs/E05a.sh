#!/usr/bin/env bash
source runs/lib.sh
source runs/jvm.sh

LAB=labs-java/src/main/java/fairground/labs/ch05

# The same sealed interface with a sixth state.
mkdir -p "$TRY/src"
sed "/^  record InReview/i\\
\\  record Returned(PayoutDetails details, Instant returnedAt) implements Payout {}
" core-java/src/main/java/fairground/core/Payout.java > "$TRY/src/Payout.java"
echo "=== the change to Payout"
diff core-java/src/main/java/fairground/core/Payout.java "$TRY/src/Payout.java" | grep "^>" || true
echo
echo "=== no default"
try_java core-java "$TRY/src/Payout.java" "$LAB/MonthlyLimit.java" | sed "s|$LAB/||"
echo
echo "=== with a default"
try_java core-java "$TRY/src/Payout.java" "$LAB/MonthlyLimitWithDefault.java" \
  "$BROKEN/E05a/WhatDefaultSays.java"
run_tried core-java fairground.labs.ch05.WhatDefaultSays
