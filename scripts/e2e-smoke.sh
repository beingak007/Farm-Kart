#!/usr/bin/env bash
# ============================================================
# End-to-end smoke test (Phase 10 / ADR-0011)
#
# Runs against a LIVE stack (dev-local-startup.sh or compose):
# exercises the edge the way a real client does — routing, auth
# issuance, RBAC enforcement, and the edge hardening from
# ADR-0010. No data is asserted, only contracts: this is the
# "is the platform wired together?" check, not a test suite.
#
# Usage:
#   ./scripts/e2e-smoke.sh                 # gateway on localhost:8079
#   GATEWAY_URL=http://host:8079 ./scripts/e2e-smoke.sh
# Exit code 0 = all checks passed.
# ============================================================
set -u

GATEWAY="${GATEWAY_URL:-http://localhost:8079}"
PASS=0
FAIL=0

check() { # <name> <expected-http-code-regex> <curl args...>
  local name="$1" expect="$2"; shift 2
  local code
  code=$(curl -s -o /tmp/e2e-body -w "%{http_code}" --max-time 15 "$@")
  if [[ "$code" =~ ^${expect}$ ]]; then
    echo "  OK   $name ($code)"
    PASS=$((PASS+1))
  else
    echo "  FAIL $name — expected $expect, got $code"
    sed -e 's/^/       /' /tmp/e2e-body | head -3
    FAIL=$((FAIL+1))
  fi
}

echo "== Health through the edge =="
check "farm-kart health"     "200" "$GATEWAY/farm-kart/actuator/health"
check "notification health"  "200" "$GATEWAY/notification-service/actuator/health"
check "agent health"         "200" "$GATEWAY/agent-service/actuator/health"

echo "== Edge hardening (ADR-0010) =="
check "actuator blocked at edge"  "404" "$GATEWAY/farm-kart/actuator/prometheus"
check "unauthenticated API is 401" "401" "$GATEWAY/farm-kart/api/v1/orders"

echo "== Guest browsing (storefront, no login) =="
check "products browsable without login" "2[0-9][0-9]" "$GATEWAY/farm-kart/api/v1/products"
check "view metadata without login"      "2[0-9][0-9]" "$GATEWAY/farm-kart/api/v1/framework/models"
check "warehouse details without login"  "2[0-9][0-9]" "$GATEWAY/farm-kart/api/v1/warehouses/state/Maharashtra"
check "guest cannot create products"     "401" -X POST "$GATEWAY/farm-kart/api/v1/products" \
  -H "Content-Type: application/json" -d '{}'
check "guest cannot book warehouses"     "401" -X POST "$GATEWAY/farm-kart/api/v1/warehouses/book" \
  -H "Content-Type: application/json" -d '{}'

echo "== Auth + RBAC round trip =="
SUFFIX=$(date +%s)
MOBILE="9$(printf '%09d' $((RANDOM * RANDOM % 1000000000)))"
EMAIL="e2e-$SUFFIX@smoke.local"
PASSWORD="E2eSmoke-$SUFFIX"

check "register" "200" -X POST "$GATEWAY/farm-kart/api/v1/auth/register" \
  -H "Content-Type: application/json" \
  -d "{\"name\":\"E2E Smoke\",\"email\":\"$EMAIL\",\"mobile\":\"$MOBILE\",\"password\":\"$PASSWORD\"}"

TOKEN=$(curl -s --max-time 15 -X POST "$GATEWAY/farm-kart/api/v1/auth/login" \
  -H "Content-Type: application/json" \
  -d "{\"username\":\"$EMAIL\",\"password\":\"$PASSWORD\"}" \
  | sed -n 's/.*"accessToken":"\([^"]*\)".*/\1/p')

if [[ -n "$TOKEN" ]]; then
  echo "  OK   login issued an access token"
  PASS=$((PASS+1))
  check "authorized API call" "2[0-9][0-9]" "$GATEWAY/farm-kart/api/v1/orders" \
    -H "Authorization: Bearer $TOKEN"
  check "admin API denied for VENDOR" "403" "$GATEWAY/farm-kart/api/v1/admin/users" \
    -H "Authorization: Bearer $TOKEN"
  check "logout" "200" -X POST "$GATEWAY/farm-kart/api/v1/auth/logout" \
    -H "Authorization: Bearer $TOKEN"
  check "revoked token is rejected" "401" "$GATEWAY/farm-kart/api/v1/orders" \
    -H "Authorization: Bearer $TOKEN"
else
  echo "  FAIL login issued no access token"
  FAIL=$((FAIL+1))
fi

echo
echo "Smoke result: $PASS passed, $FAIL failed"
[[ $FAIL -eq 0 ]]
