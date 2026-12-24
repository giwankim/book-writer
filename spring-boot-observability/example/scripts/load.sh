#!/usr/bin/env bash
# Usage: ./scripts/load.sh RATE SECONDS     (orders per second, duration)
rate=${1:?rate per second}; seconds=${2:?seconds}
results=$(mktemp)
pause=$(awk "BEGIN { print 1 / $rate }")
end=$((SECONDS + seconds))
while [ $SECONDS -lt $end ]; do
  customer="customer-$((RANDOM % 500 + 1))"
  if [ $((RANDOM % 2)) -eq 0 ]; then method=CARD; else method=POINTS; fi
  curl -s -o /dev/null -w '%{http_code}\n' -X POST localhost:8080/orders \
    -H 'Content-Type: application/json' \
    -d "{\"customerId\":\"$customer\",\"item\":\"ethiopia-250g\",\"quantity\":1,\"paymentMethod\":\"$method\"}" \
    >> "$results" &
  sleep "$pause"
done
wait
echo "status codes:"
sort "$results" | uniq -c
rm -f "$results"
