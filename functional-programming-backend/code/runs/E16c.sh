source runs/lib.sh
# A two-second limit around calls that block for three seconds.
use_db fairground_zio
gradle_quiet :app-zio:labClasspath
timing_lock
java -cp "$(cat app-zio/build/lab.classpath)" fairground.zio.labs.E16c
