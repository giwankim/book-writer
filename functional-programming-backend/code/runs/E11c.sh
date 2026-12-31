source runs/lib.sh
source runs/jvm.sh
source runs/app-kotlin.sh
use_db fairground_kotlin
start_bank 9092
start_app 8082 2026-12-15T10:00:00Z

ID=00000000-0000-4000-8000-00000000
ask() { # title seller id-suffix amount
  printf '\n== %s\nPOST /sellers/%s/payouts  …%s  %s\n' "$1" "$2" "$3" "$4"
  show "localhost:8082/sellers/$2/payouts" \
    -d "{\"payoutId\":\"$ID$3\",\"amount\":\"$4\",\"memo\":\"${5-December kiln fund}\"}"
}
review() { # title id-suffix body
  printf '\n== %s\nPOST /payouts/…%s/review  %s\n' "$1" "$2" "$3"
  show "localhost:8082/payouts/$ID$2/review" -d "$3"
}

ask 'An ordinary payout'                S-1002 0480 480.00
ask 'The same request again'            S-1002 0480 480.00
ask 'The same id, another amount'       S-1002 0480 481.00
ask 'A large payout'                    S-1002 2500 2500.00

ask 'No such seller'                    S-9999 0490 480.00
ask 'Suspended'                         S-1003 0490 480.00
ask 'Below the minimum'                 S-1002 0490 5.00
ask 'Not enough balance'                S-1004 0490 480.00
ask 'Over the monthly limit'            S-1001 0490 480.00
ask 'Two bad fields at once'            S-1002 0490 4.8.0 ' '

curl -s -d '["decline"]' "$BANK_URL/_script"
ask 'The bank declines'                 S-1002 0500 500.00
review 'Approve the large payout'       2500 '{"approve": true}'
review 'Approve it again'               2500 '{"approve": true}'
ask 'Another large payout'              S-1002 2600 2600.00
review 'Reject it without a reason'     2600 '{"approve": false}'
review 'Reject it'                      2600 '{"approve": false, "reason": "no invoice"}'

printf '\n== What is in the tables (S-1002 started at 8500.00)\n'
sql "select right(id::text, 4) as id, status, amount_cents, bank_reference, reason
     from payouts where seller_id = 'S-1002' order by id"
sql "select id, available_cents from sellers order by id"
