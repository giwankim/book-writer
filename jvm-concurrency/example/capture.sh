#!/bin/zsh
# usage: ./capture.sh Vnn-name module mainClass [args]     (after ./gradlew installDist)
# Runs one example program and saves its raw output under captures/.
name=$1 module=$2 main=$3; shift 3
jdk=25; [[ $module == structured ]] && jdk=27
java=$(ls -d ~/.sdkman/candidates/java/$jdk.*)/bin/java
flags=(); [[ $module == structured* ]] && flags=(--enable-preview)
{ echo "# ${name%%-*} | JDK $jdk | java ${flags:+$flags }-cp \"$module/build/install/$module/lib/*\" $main $*"
  $java $flags -cp "$module/build/install/$module/lib/*" $main "$@"
} > captures/$name.txt 2>&1
{ echo "== $name"; sed 1d captures/$name.txt | head -${LINES_SHOWN:-40} | cut -c1-230; } 
