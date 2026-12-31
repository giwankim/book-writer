#!/usr/bin/env bash
source runs/lib.sh
source runs/jvm.sh
source runs/oop.sh

echo "=== unit tests of EitherPayoutService, with mock repositories"
run_tests app-oop 'fairground.either.EitherPayoutServiceTest' 2>/dev/null
echo

use_db fairground_oop
start_bank 9091
background "$PORT" java -cp "$(_gradle_value :app-oop:testClasspath)" \
  fairground.either.EitherPayoutsApplication
before_ask_after
