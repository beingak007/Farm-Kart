#!/usr/bin/env bash
# ============================================================
# Run a Farm Kart service locally with a CLEAN dev environment.
#
# Why this exists: this machine's shell profile exports another
# project's variables (MYSQL_DATASOURCE_URL -> a remote company DB,
# JWT_SECRET that is too short, etc). Spring picks env vars over the
# application.yml defaults, so a bare `mvnw spring-boot:run` silently
# connects to the WRONG database. This script pins every variable the
# services read to the local dev values before launching.
#
# Usage: scripts/dev-run.sh [app|security|notification|agent|gateway|discovery]
# ============================================================
set -euo pipefail

SERVICE="${1:-app}"
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
export JAVA_HOME="${JAVA_HOME:-/usr/lib/jvm/java-21-openjdk-amd64}"

# ── Local dev values (match application.yml defaults) ──────────────
export JWT_SECRET="change-me-in-production-use-at-least-256-bits-secret-key-here"
export MYSQL_DATASOURCE_URL="jdbc:mysql://localhost:3306/farmkart?createDatabaseIfNotExist=true&useSSL=false&allowPublicKeyRetrieval=true"
export MYSQL_DATASOURCE_USERNAME="farmkart"
export MYSQL_DATASOURCE_PASSWORD="farmkart"
export POSTGRES_DATASOURCE_URL="jdbc:postgresql://localhost:5432/farmkart_framework"
export POSTGRES_DATASOURCE_USERNAME="farmkart"
export POSTGRES_DATASOURCE_PASSWORD="farmkart"
export WAREHOUSE_APP_DB_URL="jdbc:postgresql://localhost:5432/farmkart_warehouse_app"
export WAREHOUSE_APP_DB_USER="farmkart"
export WAREHOUSE_APP_DB_PASS="farmkart"
export NOTIF_DB_URL="jdbc:mysql://localhost:3306/farmkart_notification?createDatabaseIfNotExist=true&useSSL=false&allowPublicKeyRetrieval=true"
export NOTIF_DB_USER="farmkart"
export NOTIF_DB_PASS="farmkart"
export AGENT_DB_URL="jdbc:mysql://localhost:3306/farmkart_agent?createDatabaseIfNotExist=true&useSSL=false&serverTimezone=UTC"
export AGENT_DB_USER="farmkart"
export AGENT_DB_PASS="farmkart"
export KAFKA_BOOTSTRAP_SERVERS="localhost:9092"
export REDIS_HOST="localhost"
export REDIS_PORT="6379"

case "$SERVICE" in
  app)          MODULE="farm-kart-app/farm-kart-app-rest" ;;
  security)     MODULE="security/security-rest" ;;
  notification) MODULE="notification/notification-rest" ;;
  agent)        MODULE="agent/agent-rest" ;;
  gateway)      MODULE="api-gateway/api-gateway-rest" ;;
  discovery)    MODULE="discovery-service/discovery-service-rest" ;;
  *) echo "Unknown service '$SERVICE'. Use: app|security|notification|agent|gateway|discovery" >&2; exit 1 ;;
esac

cd "$ROOT/microservices_platform"
exec ./mvnw -pl "$MODULE" spring-boot:run -Dspring-boot.run.profiles=dev "${@:2}"
