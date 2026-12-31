source runs/lib.sh
# The two scripts of E13a and E13b, against app-zio.
export FAIRGROUND_NOW=2026-12-15T10:00:00Z PORT=8083
use_db fairground_zio
gradle_quiet :app-zio:installDist :app-zio:labClasspath :bank-sim:installDist
start_bank 9093
timing_lock
background "$PORT" app-zio/build/install/app-zio/bin/app-zio

script() { curl -s -X POST "$BANK_URL/_reset"; curl -s -X POST "$BANK_URL/_script" -d "$1"; }
post() { # last four digits of the payout id
  curl -s -w '\nHTTP %{http_code} after %{time_total} s\n' \
    -H 'Content-Type: application/json' "http://localhost:$PORT/sellers/S-1002/payouts" \
    -d "{\"payoutId\":\"00000000-0000-4000-8000-00000000$1\",\"amount\":\"480.00\",\"memo\":\"December kiln fund\"}"
}
bank() { curl -s "$BANK_URL/_log"; curl -s "$BANK_URL/_stats"; echo; }

script '["ok"]'; post 0479 > /dev/null   # warm up

echo '== the bank is slow, then ok'
script '["slow","ok"]'; post 0480; bank

echo; echo '== the bank is down four times'
script '["down","down","down","down"]'; post 0481; bank

echo; echo '== the sweep, two minutes later'
java -cp "$(cat app-zio/build/lab.classpath)" fairground.zio.labs.ResendStuck
bank
sql "select right(id::text, 4) as id, status, bank_reference from payouts
     where id = '00000000-0000-4000-8000-000000000481'"
