source runs/lib.sh
source runs/effect.sh
# app-effect over HTTP: one success and every refusal.
export FAIRGROUND_NOW=2026-12-15T10:00:00Z PORT=8084
use_db fairground_effect
install_effect
start_bank 9094
background "$PORT" node app-effect/src/server.ts

post() { # seller payoutId amount [memo]
  curl -s -w '%{http_code}  %{content_type}\n' -o build/E17d.body \
    -H 'Content-Type: application/json' "http://localhost:$PORT/sellers/$1/payouts" \
    -d "{\"payoutId\":\"$2\",\"amount\":\"$3\",\"memo\":\"${4-December kiln fund}\"}"
  cat build/E17d.body; echo
}
id() { echo "00000000-0000-4000-8000-00000000$1"; }

echo "== S-1002 asks for \$480.00";               post S-1002 "$(id 0480)" 480.00
echo; echo "== the same request again";           post S-1002 "$(id 0480)" 480.00
echo; echo "== the same id, another amount";      post S-1002 "$(id 0480)" 481.00
echo; echo "== S-1002 asks for \$2,500.00";       post S-1002 "$(id 2500)" 2500.00
echo; echo "== S-1002 asks for \$5.00";           post S-1002 "$(id 0005)" 5.00
echo; echo "== S-1001 asks for \$480.00";         post S-1001 "$(id 0481)" 480.00
echo; echo "== S-1003 asks for \$480.00";         post S-1003 "$(id 0482)" 480.00
echo; echo "== S-1004 asks for \$480.00";         post S-1004 "$(id 0483)" 480.00
echo; echo "== nobody called S-9999";             post S-9999 "$(id 0484)" 480.00
echo; echo "== three bad fields";                 post S-1002 nope 4.8.0 " "

curl -s -X POST "$BANK_URL/_script" -d '["decline"]'
echo; echo "== the bank declines \$100.00";       post S-1002 "$(id 0100)" 100.00
curl -s -X POST "$BANK_URL/_script" -d '["down","down","down","down"]'
echo; echo "== the bank is down four times";      post S-1002 "$(id 0200)" 200.00

echo; echo "== the tables afterwards"
sql "select id, available_cents from sellers order by id"
sql "select right(id::text, 4) as id, seller_id, status, amount_cents, bank_reference, reason,
            to_char(requested_at at time zone 'UTC', 'YYYY-MM-DD HH24:MI') as requested_utc
     from payouts where id > '00000000-0000-4000-8000-000000000003' order by id"

echo "== connections the app opened for all of that"
sql "select count(*) from pg_stat_activity
     where datname = current_database() and pid <> pg_backend_pid()"
