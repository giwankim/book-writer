source runs/lib.sh
source runs/jvm.sh
source runs/app-kotlin.sh
timing_lock
use_db fairground_kotlin
start_bank 9092
start_app 8082 2026-12-15T10:00:00Z
pay() {
  show localhost:8082/sellers/S-1002/payouts -d "{
    \"payoutId\": \"00000000-0000-4000-8000-00000000$1\",
    \"amount\": \"$2\", \"memo\": \"December kiln fund\"}"
}
payout() {
  sql "select status, approved_at, closed_at, bank_reference from payouts
       where id = '00000000-0000-4000-8000-000000000480'"
}
pay 0020 20.00 > /dev/null   # warm up
curl -s -X POST "$BANK_URL/_reset"

printf '== The bank is down four times\n'
curl -s -d '["down","down","down","down"]' "$BANK_URL/_script"
pay 0480 480.00
printf '\nWhat the bank saw\n'
curl -s "$BANK_URL/_log"
printf '\nWhat the app logged\n'
grep -o '[^ ]* stays approved.*' build/background-8082.log
printf '\nWhat the app stored\n'
payout

printf '== Another instance starts. Its clock says 10:02:00\n'
start_app 8092 2026-12-15T10:02:00Z
for _ in $(seq 1 40); do
  [ "$(curl -s "$BANK_URL/_stats" | grep -c '"transfers":1')" = 1 ] && break; sleep 0.25
done
sleep 0.5
printf 'What the bank saw\n'
curl -s "$BANK_URL/_log" | sed 's/^+[0-9]* ms/(later)/'
printf '\nWhat the app stored\n'
payout
printf 'Bank totals: %s\n' "$(curl -s "$BANK_URL/_stats")"
