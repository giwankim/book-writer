#!/usr/bin/env bash
source runs/lib.sh
use_db fairground
gradle_quiet :bench:jmhClasses
timing_lock
gradle_quiet :bench:jmh --rerun
python3 - <<'PY'
import json
print("One decision, wrapped three ways (average time; Apple M2 Pro, JDK 25)")
print("%-40s %12s %10s %10s" % ("", "ns/op", "error", "B/op"))
for r in json.load(open("bench/build/results/jmh/results.json")):
    m = r["primaryMetric"]
    alloc = next(v for k, v in r["secondaryMetrics"].items() if k.endswith("gc.alloc.rate.norm"))
    print("%-40s %12s %10s %10s" % (r["benchmark"].split(".")[-1],
          f"{m['score']:,.1f}", f"±{m['scoreError']:,.1f}", f"{alloc['score']:,.0f}"))
PY
