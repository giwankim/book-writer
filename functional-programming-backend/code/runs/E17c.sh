source runs/lib.sh
source runs/effect.sh
# One schema: parse, name every bad field, and encode again.
install_effect
node app-effect/labs/E17c.ts
