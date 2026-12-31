source runs/lib.sh
# Interrupting a payout in the middle of the bank call.
use_db fairground_zio
gradle_quiet :app-zio:labClasspath :bank-sim:installDist
start_bank 9093
java -cp "$(cat app-zio/build/lab.classpath)" fairground.zio.labs.E16b
