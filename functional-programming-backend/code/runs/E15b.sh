source runs/lib.sh
# The error channel, a defect, and three programs the compiler refuses.
gradle_quiet :app-zio:labClasspath
java -cp "$(cat app-zio/build/lab.classpath)" fairground.zio.labs.E15b

refuse() { # file
  echo; echo "== compiling $1.scala"
  sed '1,/^import zio/d' "app-zio/src/broken/$1.scala"; echo
  java -cp "$(cat app-zio/build/scalac.classpath)" dotty.tools.dotc.Main -color never -no-indent \
    -d app-zio/build/broken.jar -classpath "$(cat app-zio/build/main.classpath)" \
    "app-zio/src/broken/$1.scala" 2>&1 | sed $'s/\x1b\\[[0-9;]*m//g' || true
}
refuse ClaimsTooMuch
refuse ForgotTheBank
refuse CannotFail
