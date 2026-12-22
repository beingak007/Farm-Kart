# Farm Kart Database Migrations

Migration conventions follow the Farm Kart `microservices_boot` pattern:
**Elasticsearch** for search (not Solr), **Flyway** for MySQL/PostgreSQL, **CQL scripts** for Cassandra.

## Naming conventions

All migration folders live under **`microservices_platform/`** (same root as the Java
modules), in an **engine-first layout**: `db/migration/{mysql|postgresql}/{context}/`.
Database-specific SQL can never run against the wrong engine — every Flyway instance
points at exactly one engine+context directory.

| Engine | Location (inside `microservices_platform/`) | File pattern | Example |
|--------|----------|--------------|---------|
| **MySQL** (per context) | `{service}-repository/src/main/resources/db/migration/mysql/{context}/` | `V{epoch_seconds}[__{name}].sql` | `V1740787200__FARM-004.sql`, `V1797944420.sql` |
| **PostgreSQL** (framework, warehouse_app) | `…-repository/src/main/resources/db/migration/postgresql/{context}/` | `V{epoch_seconds}[__{name}].sql` | `V1719504000__FARM-001.sql` |
| **Cassandra** (reserved — no Cassandra in the runtime today) | `{service}-rest/src/main/resources/cassandra/migration/` | `{epoch_seconds}_{JIRA_ID}.cql` | `1740787200_FARM-100.cql` |
| **Elasticsearch** (index mappings) | `elasticsearch-manager/src/main/resources/elasticsearch/migration/` | `V{epoch_seconds}__{index_name}.json` | `V1719506000__farmkart_crops.json` |

### Rules

1. **Epoch at commit time** — Unix seconds, UTC (`date +%s`); the generator does this
   for you and bumps on same-second collisions. Never reuse a version within a
   context's history.
2. **The name part is optional** on both engines — `V{epoch}.sql` and
   `V{epoch}__{name}.sql` are equally valid (identical convention for MySQL and
   PostgreSQL; both forms covered by `db-migration-tests`).
3. **One DDL statement per file** for MySQL (non-transactional DDL); PostgreSQL files
   may batch.
4. Use `IF NOT EXISTS` / `IF EXISTS` for idempotent scripts.
5. **Applied migrations are immutable** — `validate-on-migrate: true` everywhere.

## Create a new migration

```bash
cd microservices_platform

# Named (name optional on both engines)
./mvnw migration:create -Ddatabase=mysql -Dcontext=farmer -Dname=add_kyc_document_column
./mvnw migration:create -Ddatabase=postgresql -Dcontext=framework -Dname=add_grid_view_config

# Nameless → V{epoch}.sql
./mvnw migration:create -Ddatabase=mysql -Dcontext=core
```

Contexts: `core farmer buyer logistics warehouse market_price admin product_catalog
reporting ai_advisory notification agent` (MySQL) · `framework warehouse_app`
(PostgreSQL). The plugin refuses an engine/context mismatch.

The short `migration:` prefix needs a one-time `~/.m2/settings.xml` entry
(`<pluginGroups><pluginGroup>com.farmkart</pluginGroup></pluginGroups>`). Otherwise
use `./mvnw com.farmkart:migration-maven-plugin:create …` or the wrapper
`./scripts/create-migration.sh mysql farmer [name]`.

## Per-microservice layout

```
{service}/                              e.g. farmer/, farm-kart-app/, framework/
├── {service}-repository/
│   └── src/main/resources/db/migration/
│       ├── mysql/{context}/
│       │   └── V{epoch}__FARM-xxx.sql      ← MySQL Flyway
│       └── postgresql/{context}/
│           └── V{epoch}__FARM-xxx.sql      ← PostgreSQL Flyway (framework, warehouse_app)
└── {service}-rest/
    └── src/main/resources/
        └── application.yml                  ← flyway.locations
```

## Flyway configuration (all services)

```yaml
spring:
  flyway:
    enabled: true
    baseline-on-migrate: true
    validate-on-migrate: true   # drift fails fast (ADR-0005); never ship with this off
    out-of-order: true
    locations: classpath:db/migration/mysql/{context}   # or db/migration/postgresql/{context}
```

Programmatic Flyway (farm-kart-app + framework + warehouse-app) uses
`FlywayMigrationDefaults` in `starter-common`.

The shared `farmkart` MySQL database runs **one Flyway per context** with its own
history table (`flyway_schema_history_{context}`) via `ContextFlywayRunner`; upgrades
from the pre-split combined history are seeded automatically. Moving files into the
engine-first layout did not touch history (Flyway records versions, not paths). Full
details and authoring rules: `docs/database/` (architecture, guidelines, engine
compatibility, MySQL/PostgreSQL setup).
