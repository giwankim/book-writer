#!/usr/bin/env bash
# Recreate the tables and sample sellers. Usage: db/reset.sh [database]
set -euo pipefail
cd "$(dirname "$0")"
db="${1:-${FAIRGROUND_DB:-fairground}}"
psql() { docker compose exec -T db psql -q -v ON_ERROR_STOP=1 -U fairground "$@"; }
psql -d postgres -tc "select 1 from pg_database where datname = '$db'" | grep -q 1 \
  || psql -d postgres -c "create database $db"
cat schema.sql seed.sql | PGOPTIONS="" docker compose exec -T -e PGOPTIONS="-c client_min_messages=warning" db \
  psql -q -v ON_ERROR_STOP=1 -U fairground -d "$db"
