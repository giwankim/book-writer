source runs/lib.sh
# What the transaction helper leaves behind. Balances in cents.
use_db fairground_zio
gradle_quiet :app-zio:labClasspath
java -cp "$(cat app-zio/build/lab.classpath)" fairground.zio.labs.E16e
