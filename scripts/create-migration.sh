#!/usr/bin/env bash
# Thin wrapper over the migration-maven-plugin (the source of truth for paths,
# naming and engine/context validation).
#
# Usage:
#   ./scripts/create-migration.sh mysql farmer                      # → V<epoch>.sql
#   ./scripts/create-migration.sh mysql farmer FARM-123_add_kyc     # → V<epoch>__FARM_123_add_kyc.sql
#   ./scripts/create-migration.sh postgresql framework add_flags
#
# Equivalent direct invocation:
#   cd microservices_platform && ./mvnw migration:create \
#     -Ddatabase=mysql -Dcontext=farmer [-Dname=FARM-123_add_kyc]
set -euo pipefail

DB_TYPE="${1:?db type required: mysql|postgresql}"
CONTEXT="${2:?context required e.g. farmer, core, framework, warehouse_app}"
NAME="${3:-}"

# Accept the old 'postgres' spelling.
if [[ "$DB_TYPE" == "postgres" ]]; then
  DB_TYPE="postgresql"
fi

ROOT="$(cd "$(dirname "$0")/.." && pwd)/microservices_platform"
cd "$ROOT"

if [[ -n "$NAME" ]]; then
  exec ./mvnw -q migration:create -Ddatabase="$DB_TYPE" -Dcontext="$CONTEXT" -Dname="$NAME"
else
  exec ./mvnw -q migration:create -Ddatabase="$DB_TYPE" -Dcontext="$CONTEXT"
fi
