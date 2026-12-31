#!/usr/bin/env bash
source runs/lib.sh
source runs/jvm.sh
source runs/oop.sh

echo "=== unit tests of PayoutService, with mock repositories"
run_tests app-oop 'fairground.oop.PayoutServiceTest' 2>/dev/null
echo

use_db fairground_oop
start_bank 9091
gradle_quiet :app-oop:bootJar
background "$PORT" java -jar app-oop/build/libs/app-oop.jar
before_ask_after
