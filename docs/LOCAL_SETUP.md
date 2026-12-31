# FARMKART — New Machine Setup (fresh laptop → running stack)

> One page to go from `git clone` to a working platform on a new machine.
> Deep dives: [MYSQL_SETUP.md](database/MYSQL_SETUP.md),
> [POSTGRESQL_SETUP.md](database/POSTGRESQL_SETUP.md),
> [DATABASE_ARCHITECTURE.md](database/DATABASE_ARCHITECTURE.md),
> local domain (`www.farmkart.com`): [infra/local-domain/README.md](../infra/local-domain/README.md)
> (Windows: [WINDOWS.md](../infra/local-domain/WINDOWS.md)).

## 1. Install prerequisites

| Tool | Version | Check |
|---|---|---|
| Git | any recent | `git --version` |
| Java (JDK) | **21** | `java -version` |
| Maven | none needed — repo ships `./mvnw` (needs only Java 21) | `./mvnw -version` |
| Node.js + npm | 20+ | `node -v` |
| Docker + Compose v2 | 24+ / 2.x | `docker compose version` |

> If the machine has another Maven/Java on PATH (e.g. Maven 3.6 on Java 8),
> always build with the wrapper and an explicit `JAVA_HOME`:
> `JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64 ./mvnw ...`

## 2. Clone

```bash
git clone git@github.com:beingak007/Farm-Kart.git FARMCART
cd FARMCART
git checkout develop
```

## 3. Start infrastructure (Docker)

```bash
docker compose up -d mysql postgres redis
./scripts/kafka-infra.sh start dev          # Kafka + Kafka UI (needed for events)
docker compose up -d elasticsearch          # optional: product catalog search
```

What this gives you (all credentials are dev-only `farmkart`/`farmkart`):

| Engine | Databases | Who creates them |
|---|---|---|
| MySQL 8 (`:3306`) | `farmkart` (config/login/app data) | compose env |
| | `farmkart_notification`, `farmkart_agent` | auto (`createDatabaseIfNotExist=true` in JDBC URL) |
| PostgreSQL 16 (`:5432`) | `farmkart_framework` | compose env |
| | `farmkart_warehouse_app`, `farmkart_app` (business read/write data) | `infra/postgres/init-warehouse-app-db.sql` on first container init |
| Redis 7 (`:6379`) | OTP store, rate limits, JWT denylist | — |

**Schema/tables:** nothing manual. Every service migrates its own schema via
Flyway at startup — fresh install and upgrades both.

> Postgres init scripts run **only when the data volume is created**. If you
> started the postgres container before this script listed `farmkart_app`,
> create it once by hand:
> `docker exec farmkart-postgres createdb -U farmkart farmkart_app`
>
> Native (non-Docker) MySQL/Postgres installs: create the user `farmkart` and
> the two compose-created databases yourself — see the setup docs linked above.

## 4. Environment file

All services read env vars with local defaults. The single source is
[`dev-local.env.example`](../dev-local.env.example) at the repo root — point at
it directly, no copying needed:

- **IntelliJ**: Run Configuration → EnvFile plugin → select `dev-local.env.example`.
- **Shell**: `export $(grep -vE '^\s*(#|$)' dev-local.env.example)`
  — do **not** `source` it: the `&` in JDBC URLs breaks the shell and leaves
  stale profile exports in place.

Secrets (API keys) go in a copy: `cp dev-local.env.example dev-local.env`
(`*.env` is gitignored). These are **not in git** — carry them over manually
from your old machine's `dev-local.env`:

| Variable | Needed for |
|---|---|
| `DATA_GOV_IN_API_KEY` | mandi price ingestion (without it: sync skips, manual sync 503) |
| `GOOGLE_CLIENT_ID` / `MICROSOFT_CLIENT_ID` | Google/Microsoft sign-in |
| `OPENAI_API_KEY` | agent (LLM) service |
| `AWS_ACCESS_KEY_ID` / `AWS_SECRET_ACCESS_KEY` | S3 sheet uploads |
| `JWT_SECRET` | must be ≥ 256 bits and **identical across all services** (issuer = security-service, others validate) |

## 5. Build the backend

```bash
cd microservices_platform
JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64 ./mvnw clean install
# first time in a hurry: add -DskipTests
```

## 6. Run

Everything at once (discovery, gateway, farm-kart-app, security, notification, agent, UI):

```bash
./dev-local-startup.sh
```

Or individually (ports/contexts):

| Service | Port | Base path |
|---|---|---|
| discovery (Eureka) | 8084 | `/eureka` |
| api-gateway | 8079 | — |
| farm-kart-app | 8080 | `/farm-kart` |
| security-service | 8093 | `/security-service` |
| notification | 8087 | — |
| agent | 8091 | — |

First boot of farm-kart-app applies **all** Flyway migrations: MySQL `farmkart`
(incl. FARM-033 business-table drop + FARM-034 seller/domain-role migrations)
and Postgres `farmkart_app` (business schema + seed data), `farmkart_framework`,
`farmkart_warehouse_app`.

Single-service debugging without Eureka: set `EUREKA_ENABLED=false`.

## 7. UI

```bash
cd farm-kart-ui
npm install
npm run dev        # http://localhost:5173
```

Optional pretty domain (`http://www.farmkart.com` via local nginx):
follow [infra/local-domain/README.md](../infra/local-domain/README.md).

## 8. Verify

```bash
curl -s http://localhost:8080/farm-kart/api/v1/states | head -c 200   # 200 + JSON
curl -s http://localhost:8093/security-service/actuator/health        # UP
```

Then open http://localhost:5173, sign up (OTP prints in the security-service
console — `SMS_PROVIDER=console`), and browse products/mandi prices.

## 9. Your old data (optional)

A fresh machine starts with empty databases — migrations create schema and
reference seeds (crops, categories, states). To carry real data over:

```bash
# old laptop
mysqldump -h127.0.0.1 -ufarmkart -pfarmkart farmkart > farmkart_mysql.sql
pg_dump  -h localhost -U farmkart farmkart_app > farmkart_app_pg.sql
# new laptop (AFTER first successful boot, so schemas match)
mysql -h127.0.0.1 -ufarmkart -pfarmkart farmkart < farmkart_mysql.sql
psql  -h localhost -U farmkart farmkart_app < farmkart_app_pg.sql
```

## 10. Troubleshooting

| Symptom | Cause / fix |
|---|---|
| MySQL `Access denied ... '_gateway'` | Java resolved `localhost` via IPv6 into the container network — use `127.0.0.1` in MySQL JDBC URLs |
| `WeakKeyException: key ... not secure enough` | A short `JWT_SECRET` leaked from your shell profile — pin a ≥ 256-bit value via the env file |
| App connects as the wrong DB user | Old exports in `~/.bashrc`/profile from other projects — the env file pins every service-read variable; load it last |
| `database "farmkart_app" does not exist` | Postgres volume predates the init script — `docker exec farmkart-postgres createdb -U farmkart farmkart_app` |
| Flyway checksum mismatch | Never edit an applied migration; `develop` is the source of truth — reset the local DB (drop + reboot) if a scratch experiment polluted it |
| Port already in use | Another stack on 8080/8079/8084 etc. — stop it or override the `*_PORT` vars from the env file |
