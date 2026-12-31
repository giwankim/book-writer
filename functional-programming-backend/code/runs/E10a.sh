#!/usr/bin/env bash
source runs/lib.sh
source runs/jvm.sh

echo "=== feeForV0, which multiplies a double"
run_tests core-kotlin 'fairground.domain.FeeV0Test'
echo
echo "=== feeFor"
run_tests core-kotlin 'fairground.domain.FeeProperties'
