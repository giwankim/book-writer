#!/usr/bin/env bash
source runs/lib.sh
source runs/jvm.sh

echo "=== text on the wire and back (core-kotlin)"
run_tests core-kotlin 'fairground.domain.RoundTripProperties'
echo
echo "=== state to row to state (the mapper of app-kotlin)"
export EXTRA_CP; EXTRA_CP="$(_existing "$(_gradle_value :core-kotlin:testClasspath)")"
try_kotlin app-kotlin runs/extra/E10c/RowRoundTrip.kt
run_tried app-kotlin RowRoundTripKt
