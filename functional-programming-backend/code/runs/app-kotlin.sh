# Helpers for the app-kotlin runs. Source after runs/lib.sh and runs/jvm.sh.
APP_KOTLIN=app-kotlin/build/libs/app-kotlin.jar
export BANK_URL="http://localhost:9092"

# run_lab E12a [args...] — a main function in app-kotlin's test sources
run_lab() {
  local cp; cp="$(_gradle_value :app-kotlin:testClasspath)"
  local id="$1"; shift
  java -cp "$cp" "fairground.app.runs.${id}Kt" "$@"
}

# start_app port now — one instance of the app with its clock fixed at `now`
start_app() {
  gradle_quiet :app-kotlin:bootJar
  PORT="$1" FAIRGROUND_NOW="$2" background "$1" java -jar "$APP_KOTLIN"
}

# show curl-arguments... — status line, then the body, one field per line
show() {
  curl -s -w '\n%{http_code} %{content_type}\n' -H 'Content-Type: application/json' "$@" |
    awk '{ line[NR] = $0 } END { print line[NR]; for (i = 1; i < NR; i++) print line[i] }'
}
