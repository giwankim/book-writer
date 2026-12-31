# Helpers for E01b and E01c: the same request, seen from the two tables.
export FAIRGROUND_NOW=2026-12-15T10:00:00Z PORT=8081

show_ines() {
  sql "select id, to_char(available_cents / 100.0, 'FM99990.00') as available
       from sellers where id = 'S-1001'" | grep -v '^$'
  sql "select right(id::text, 4) as payout, status,
              to_char(amount_cents / 100.0, 'FM99990.00') as amount
       from payouts where seller_id = 'S-1001' order by requested_at" | grep -v '^$'
}

ask_480() {
  local answer="$CODE/build/answer.$$"
  curl -s -o "$answer" -w 'HTTP %{http_code}  %{content_type}\n' \
    "http://localhost:$PORT/sellers/S-1001/payouts" \
    -H 'Content-Type: application/json' -d '{
      "payoutId": "00000000-0000-4000-8000-000000000480",
      "amount": "480.00", "memo": "December kiln fund" }'
  python3 -m json.tool --indent 2 "$answer"
  rm -f "$answer"
}

before_ask_after() {
  echo "=== before"; show_ines; echo
  echo "=== S-1001 asks for 480.00"; ask_480; echo
  echo "=== after"; show_ines
}
