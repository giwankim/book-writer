#!/usr/bin/env bash
# What the heapdump endpoint gives away. $TOOLS holds MAT for Linux.
#   TOOLS=... ./capture.sh S06-heapdump ./spring-heapdump.sh
set -u
cd "$(dirname "$0")" || exit 1
OUT=out/S06
rm -rf "$OUT"
mkdir -p "$OUT"
KEY=demo-key-not-a-secret

serve() {
  java -Xmx512m -XX:+UseG1GC -Dwaybill.release=1.0 \
    -Dwaybill.parcels=5000 -Dwaybill.runFor=300s "$@" \
    -jar spring-app/build/extracted/spring-app.jar \
    > "$OUT/server.log" 2>&1 &
  PID=$!
  until grep -q 'ready on port' "$OUT/server.log"; do sleep 0.2; done
}
ask() {
  curl -s -o "$1" -w 'HTTP %{http_code}, %{size_download} bytes\n' \
    localhost:8081/actuator/heapdump
}
count() { LC_ALL=C grep -a -o "$KEY" "$1" | wc -l | tr -d ' '; }
stop() {
  kill "$PID"
  wait "$PID" 2>/dev/null
}

echo "a: the defaults, health and metrics exposed"
serve
ask "$OUT/a.txt"
stop
echo
echo "a2: heapdump exposed, access left alone"
serve -Dmanagement.endpoints.web.exposure.include=health,metrics,heapdump
ask "$OUT/a2.txt"
stop
echo
echo "b: exposed, and management.endpoint.heapdump.access=unrestricted"
serve -Dmanagement.endpoints.web.exposure.include=health,metrics,heapdump \
  -Dmanagement.endpoint.heapdump.access=unrestricted
ask "$OUT/heap.hprof"
stop
echo "$KEY in the dump: $(count "$OUT/heap.hprof") times"
echo
echo "c: the same dump, exported by MAT with -redact=BASIC"
docker run --rm -v "$TOOLS/mat":/mat -v "$PWD/$OUT":/out \
  eclipse-temurin:25-jdk /mat/mat/ParseHeapDump.sh /out/heap.hprof \
  -output=/out/redacted.hprof -redact=BASIC -map=/out/redacted.map \
  org.eclipse.mat.hprof:export > "$OUT/mat.log" 2>&1
find "$OUT" -name '*redacted*' -exec ls -l {} + | awk '{print $5, $9}'
echo "$KEY in the redacted dump: $(count "$OUT/redacted.hprof") times"
echo "$KEY in the map file: $(count "$OUT/redacted.map") times"
