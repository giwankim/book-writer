# Helpers for runs that need a JVM but no server. Source after runs/lib.sh.
export LC_ALL="${LC_ALL:-en_US.UTF-8}"
BROKEN="runs/broken"                       # sources that are meant not to compile

_gradle_value() { # task — the last line a task of runs/jvm.init.gradle.kts prints
  local log="$CODE/build/gradle-value.$$" out
  mkdir -p "$CODE/build"
  out="$(./gradlew --console=plain -q -I runs/jvm.init.gradle.kts "$1" 2>"$log")" ||
    { cat "$log" >&2; return 1; }
  tail -n 1 <<< "$out"
}

_existing() { # drop classpath entries that do not exist, so compilers stay quiet
  local entry kept=""
  while IFS= read -r -d : entry; do [ -e "$entry" ] && kept="$kept:$entry"; done <<< "$1:"
  echo "${kept#:}"
}
TRY="$CODE/build/try-$$"                   # classes compiled by try_kotlin and try_java

# run_main module main.Class [args...]
run_main() {
  local cp; cp="$(_gradle_value ":$1:mainClasspath")"; shift
  java -cp "$cp" "$@"
}

# run_tests module TestClassPattern — prints each test's own output and its result
run_tests() {
  ./gradlew --console=plain -q -I runs/jvm.init.gradle.kts ":$1:test" --rerun --tests "$2"
}

_tidy() { sed -e "s|file://||g" -e "s|$CODE/||g" -e "s|$BROKEN/[^/]*/||g"; }

# try_kotlin module file... (EXTRA_CP adds to the classpath) — compile against a module, show what the compiler says
try_kotlin() {
  local cp kc; cp="$(_existing "$(_gradle_value ":$1:mainClasspath")")"; kc="$(_gradle_value :core-kotlin:kotlinCompilerClasspath)"
  shift; mkdir -p "$TRY"
  if java --enable-native-access=ALL-UNNAMED --sun-misc-unsafe-memory-access=allow -cp "$kc" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-stdlib -no-reflect \
      -cp "$cp${EXTRA_CP:+:$EXTRA_CP}" -d "$TRY" "$@" 2>&1 | _tidy
  then echo "[compiled]"; else echo "[did not compile]"; fi
}

# try_java module file...
try_java() {
  local cp; cp="$(_existing "$(_gradle_value ":$1:mainClasspath")")"; shift; mkdir -p "$TRY"
  if javac -cp "$cp" -d "$TRY" "$@" 2>&1 | _tidy
  then echo "[compiled]"; else echo "[did not compile]"; fi
}

# run_tried module main.Class — run something try_kotlin or try_java just compiled
run_tried() { java -cp "$TRY:$(_gradle_value ":$1:mainClasspath")${EXTRA_CP:+:$EXTRA_CP}" "$2"; }
