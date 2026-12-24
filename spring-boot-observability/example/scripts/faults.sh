#!/usr/bin/env bash
# Usage: ./scripts/faults.sh DELAY_MS ERROR_RATE DECLINE_RATE     (0 0 0 = healthy)
curl -s -X PUT localhost:8090/faults -H 'Content-Type: application/json' \
  -d "{\"delayMs\":${1:?delay in ms},\"errorRate\":${2:?error rate 0-1},\"declineRate\":${3:?decline rate 0-1}}"
echo
