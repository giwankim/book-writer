source runs/lib.sh
# The retry policy under a test clock.
gradle_quiet :app-zio:labClasspath
java -cp "$(cat app-zio/build/lab.classpath)" fairground.zio.PatienceSpec |
  sed $'s/\x1b\\[[0-9;]*m//g'
