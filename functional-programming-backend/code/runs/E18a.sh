#!/usr/bin/env bash
source runs/lib.sh
python3 - <<'PY'
import glob, json, os, re
def lines(paths):
    n = 0
    for p in paths:
        text = re.sub(r"/\*.*?\*/", "", open(p).read(), flags=re.S)
        for ln in text.splitlines():
            s = ln.strip()
            if s and not s.startswith(("//", "import ", "package ")): n += 1
    return n
def src(root, ext): return {os.path.basename(p).rsplit(".", 1)[0]: p for p in glob.glob(root + "/**/*." + ext, recursive=True)}
def split(files, parts):
    out, rest = {}, dict(files)
    for name, keys in parts.items(): out[name] = lines([rest.pop(k) for k in keys])
    out["wiring"] = lines(rest.values()); return out
oop = src("app-oop/src/main", "java")
rows = {}
rows["app-oop"] = split(oop, {
  "rules":    ["Seller","Payout","Tier","SellerStatus","PayoutStatus","FeePolicy","StandardFeePolicy","Dollars","PayoutCommand"] + [k for k in oop if k.endswith("Exception") and k != "BankUnavailableException" and k != "BankDeclinedException"],
  "workflow": ["PayoutService","PayoutProcessor","StuckPayoutJob","PayoutReceipt"],
  "database": ["SellerRepository","PayoutRepository"],
  "bank":     ["BankClient","HttpBankClient","BankUnavailableException","BankDeclinedException"],
  "http":     ["PayoutController","PayoutExceptionHandler","PayoutRequest","PayoutResponse"]})
k = src("app-kotlin/src/main", "kt"); core = lines(src("core-kotlin/src/main", "kt").values())
k.pop("ReviewPayout")
rows["app-kotlin"] = {"rules": core, **split(k, {
  "workflow": ["RequestPayout","SendPayout","ResendStuck"],
  "database": ["PayoutStore","JdbcPayoutStore","PayoutRow","Tx"],
  "bank":     ["BankClient","HttpBankClient","BankApi"],
  "http":     ["PayoutController","Problems"]})}
z = src("app-zio/src/main", "scala")
rows["app-zio"] = split(z, {
  "rules":    ["Payout","PayoutRefused","Rules","Values","Seller"],
  "workflow": ["PayoutWorkflow"],
  "database": ["PayoutStore","JdbcPayoutStore","Transaction"],
  "bank":     ["BankClient"],
  "http":     ["PayoutApi"]})
e = src("app-effect/src", "ts")
rows["app-effect"] = split(e, {
  "rules": ["domain"], "workflow": ["workflow"], "database": ["store"], "bank": ["bank"], "http": ["request","server"]})
cols = ["rules","workflow","database","bank","http","wiring"]
print("Lines of code, without blank lines, comments, imports and package lines")
print("%-12s" % "" + "".join("%10s" % c for c in cols + ["total"]))
for app, r in rows.items():
    print("%-12s" % app + "".join("%10d" % r[c] for c in cols) + "%10d" % sum(r.values()))
print("app-kotlin is counted without ReviewPayout.kt, which only that app has.")
print("app-effect's server.ts also holds the wiring that starts the timer.")
PY
