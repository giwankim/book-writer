source runs/lib.sh
source runs/jvm.sh
source runs/app-kotlin.sh
start_bank 9092
timing_lock
run_lab E13a
