#!/usr/bin/env bash
source runs/lib.sh
source runs/jvm.sh

echo "=== settleV0, which never asks whether the payout is already closed"
run_tests core-kotlin 'fairground.domain.BalanceV0Test'
echo
echo "=== settle, called only for an approved payout"
run_tests core-kotlin 'fairground.domain.BalanceProperties'
