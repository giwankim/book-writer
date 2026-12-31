source runs/lib.sh
source runs/effect.sh
# The scripts of E13a, E13b, E13d and E13e again, and the transaction helper.
export FAIRGROUND_NOW=2026-12-15T10:00:00Z
install_effect
use_db fairground_effect
timing_lock
start_bank 9094
node app-effect/labs/E17b.ts
echo; echo "= does an interruption reach the network?"
node app-effect/labs/E17b-signal.ts
