# Helpers for the runs of app-effect. Source it after lib.sh.
install_effect() {
  mkdir -p build
  [ -d app-effect/node_modules ] ||
    quiet npm --prefix app-effect ci --no-fund --no-audit
}

# Type-check the two broken files and print what is said about one of them.
compile_broken() { # file name
  (cd app-effect && node_modules/.bin/tsc -p labs/broken --pretty false || true) |
    awk -v file="labs/broken/$1" '/^[^ ]/ { mine = index($0, file) == 1 } mine'
}
