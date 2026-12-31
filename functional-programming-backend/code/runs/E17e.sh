source runs/lib.sh
source runs/effect.sh
# The retry policy of bank.ts on a test clock.
install_effect
timing_lock
node app-effect/labs/E17e.ts
