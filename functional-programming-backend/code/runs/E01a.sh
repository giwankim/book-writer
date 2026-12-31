#!/usr/bin/env bash
source runs/lib.sh
source runs/jvm.sh
use_db fairground_labs
echo "=== S-1001 starts at 1240.00; each @Transactional method reserves 480.00, then"
run_main labs-tx fairground.labs.tx.CommitOrRollbackKt
