#!/usr/bin/env bash
source runs/lib.sh
source runs/jvm.sh

echo "=== PayoutRow: all of these compile and run"
run_main labs-java fairground.labs.ch05.Contradictions
echo
echo "=== the sealed Payout: paid, without a reference"
try_java core-java "$BROKEN/E05b/PaidWithoutReference.java"
echo
echo "=== the sealed Payout: in review, with a closing time"
try_java core-java "$BROKEN/E05b/ReviewAlreadyClosed.java"
echo
echo "=== the sealed Payout: paid, with a null reference"
try_java core-java "$BROKEN/E05b/NullStillFits.java"
