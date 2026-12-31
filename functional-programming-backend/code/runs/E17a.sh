source runs/lib.sh
source runs/effect.sh
# Promise and Effect, errors leaving the type, and two compile errors.
install_effect
node app-effect/labs/E17a.ts

for name in MissingBank ForgottenRefusal; do
  echo; echo "== $name.ts"
  sed '1,/^$/d' "app-effect/labs/broken/$name.ts"
  echo; echo "-- tsc"
  compile_broken "$name.ts"
done
