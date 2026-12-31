#!/usr/bin/env bash
source runs/lib.sh
source runs/jvm.sh
gradle_quiet :labs-java:classes
timing_lock
echo "1,000 blocking calls, 200 ms each, JDK $(java -XshowSettings:properties -version 2>&1 | awk '/java.version =/{print $3}')"
run_main labs-java fairground.labs.ch18.ThousandCalls
