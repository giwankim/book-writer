#!/usr/bin/env bash
source runs/lib.sh
source runs/effect.sh
# One scenario, four apps. Every answer and every row must be the same.
export FAIRGROUND_NOW=2026-12-15T10:00:00Z
OUT="$CODE/build/e00"; rm -rf "$OUT"; mkdir -p "$OUT"
gradle_quiet :app-oop:bootJar :app-kotlin:bootJar :app-zio:installDist :bank-sim:installDist
install_effect
start_bank 9090

id() { echo "00000000-0000-4000-8000-00000000$1"; }
post() { # label seller payoutId amount [memo]
  echo "== $1"
  curl -s -w '\n%{http_code} %{content_type}\n' -H 'Content-Type: application/json' \
    "http://localhost:$PORT/sellers/$2/payouts" \
    -d "{\"payoutId\":\"$3\",\"amount\":\"$4\",\"memo\":\"${5-December kiln fund}\"}"
}
bank() { curl -s -X POST "$BANK_URL/_script" -d "$1"; }

scenario() {
  post "S-1002 asks for 480.00"          S-1002 "$(id 0480)" 480.00
  post "the same request again"          S-1002 "$(id 0480)" 480.00
  post "the same id, another amount"     S-1002 "$(id 0480)" 481.00
  post "S-1002 asks for 2500.00"         S-1002 "$(id 2500)" 2500.00
  post "S-1002 asks for 5.00"            S-1002 "$(id 0005)" 5.00
  post "S-1001 asks for 480.00"          S-1001 "$(id 0481)" 480.00
  post "S-1003 asks for 480.00"          S-1003 "$(id 0482)" 480.00
  post "S-1004 asks for 480.00"          S-1004 "$(id 0483)" 480.00
  post "nobody is called S-9999"         S-9999 "$(id 0484)" 480.00
  post "three bad fields"                S-1002 nope 4.8.0 " "
  bank '["decline"]'
  post "the bank declines 100.00"        S-1002 "$(id 0100)" 100.00
  bank '["slow","ok"]'
  post "the bank is slow once, 150.00"   S-1002 "$(id 0150)" 150.00
  bank '["down","down","down","down"]'
  post "the bank is down four times"     S-1002 "$(id 0200)" 200.00
  echo "== the tables afterwards"
  sql "select id, available_cents from sellers order by id"
  sql "select right(id::text, 4) as id, seller_id, status, amount_cents, fee_cents,
              bank_reference, reason, requested_at, approved_at, closed_at
       from payouts where id > '$(id 0003)' order by id"
  echo "== what the bank saw"
  curl -s "$BANK_URL/_stats"; echo
}

run_app() { # name port command...
  local name="$1"; export PORT="$2"; shift 2
  use_db fairground
  curl -s -X POST "$BANK_URL/_reset"
  background "$PORT" "$@"
  scenario > "$OUT/$name.txt"
  kill "${_pids[${#_pids[@]}-1]}" 2>/dev/null || true
}

run_app app-oop    8081 java -jar app-oop/build/libs/app-oop.jar
run_app app-kotlin 8082 java -jar app-kotlin/build/libs/app-kotlin.jar
run_app app-zio    8083 app-zio/build/install/app-zio/bin/app-zio
run_app app-effect 8084 node app-effect/src/server.ts

cat "$OUT/app-oop.txt"
echo
echo "== compared with app-oop, byte for byte"
status=0
for name in app-kotlin app-zio app-effect; do
  if diff "$OUT/app-oop.txt" "$OUT/$name.txt" > "$OUT/$name.diff"; then echo "$name: identical"
  else echo "$name: DIFFERENT"; cat "$OUT/$name.diff"; status=1; fi
done
exit $status
