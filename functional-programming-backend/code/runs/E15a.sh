source runs/lib.sh
# A Future runs when it is built. A ZIO value runs when it is run.
gradle_quiet :app-zio:labClasspath
java -cp "$(cat app-zio/build/lab.classpath)" fairground.zio.labs.E15a
