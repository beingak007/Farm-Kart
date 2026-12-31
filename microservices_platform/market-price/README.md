# market-price — India district-wise mandi prices (FARM-031)

Daily agricultural commodity prices across India — every state, district and
APMC/mandi market the Government of India open-data feed reports — stored
normalized, served over public REST APIs, and shown on the `/prices` dashboard.

Merged domain module of **farm-kart-app** (port 8080, context `/farm-kart`):
`market-price-client` (DTOs) → `market-price-repository` (entities, Flyway) →
`market-price-services` (ingestion + queries) → `market-price-rest` (controllers).
The yard price board (FARM-029) also lives here and is unchanged.

## Data source

| | |
|---|---|
| Source | AGMARKNET — Ministry of Agriculture & Farmers Welfare, via [data.gov.in](https://data.gov.in) |
| Resource | `9ef84268-d588-465a-a308-a864a43d0070` — *Current Daily Price of Various Commodities from Various Markets (Mandi)* |
| Endpoint | `https://api.data.gov.in/resource/{resource-id}?api-key=…&format=json&offset=…&limit=…` |
| Record fields (verified live) | `state, district, market, commodity, variety, grade, arrival_date (dd/MM/yyyy), min_price, max_price, modal_price` — prices in **INR per quintal** |
| API key | Free + personal: register on data.gov.in → My Account → API key → export `DATA_GOV_IN_API_KEY`. Never commit it. |
| Attribution | The dashboard footer credits AGMARKNET / Ministry of Agriculture & Farmers Welfare / data.gov.in. Keep it if you reuse the data. |

The ingestion client is polite by design: paged reads (500/page, 40-page cap),
5s/30s timeouts, Resilience4j retry (3 attempts, backoff, transient faults only)
behind a circuit breaker. No scraping — only the published open-data API.

## Schema (Flyway, `market_price` context)

`V1798694452__FARM_031_mandi_normalized_schema.sql`:

```
states ──< districts ──< mandi_markets ──< mandi_prices >── commodities
                                               │
                              UNIQUE (market, commodity, variety, grade, arrival_date)
mandi_ingestion_runs          (one row per sync: counts, status, error)
```

Reference tables grow from the feed itself. The old denormalized `mandi_prices`
rows are migrated in place (trimmed, joined to reference rows, oldest wins on a
key collision) — nothing is dropped silently.

### Data accuracy rules

- **Never fabricate**: a record without a parseable positive modal price is
  rejected and counted, never zero-filled. Missing min/max stay `NULL`.
- **Preserve source values**: trimming is the only normalization; prices and
  arrival dates are stored exactly as reported.
- **Correction policy**: a re-reported day is updated only while its arrival
  date is within `correction-window-days` (default 3) of today. Older history
  is never overwritten — late revisions are counted as `skipped`.
- **Idempotent syncs**: the unique daily key makes any re-run safe.

## Ingestion

- **Scheduled**: `MandiPriceSyncScheduler`, cron `farmkart.mandi.ingestion.cron`
  (default `0 30 7 * * *` Asia/Kolkata — after AGMARKNET's morning publish).
  Skips itself without a key or when `enabled=false`.
- **Manual**: `POST /api/v1/admin/sync-mandi-prices` (MASTER_ADMIN) — runs now,
  returns the run log entry. `GET /api/v1/admin/sync-mandi-prices/runs` lists
  the last 20 runs.
- Every run lands in `mandi_ingestion_runs` with
  fetched/inserted/updated/skipped/rejected counts and the failure message, and
  a `farmkart.market.price.updated` event goes out through the outbox when
  anything changed.

Config lives under `farmkart.mandi.ingestion.*` in farm-kart-app's
`application.yml`; env vars: `DATA_GOV_IN_API_KEY`, `MANDI_SYNC_ENABLED`
(both in the root `dev-local.env.example`).

## REST APIs (public reads, admin-gated writes)

```
GET  /api/v1/states
GET  /api/v1/districts?stateId={id}
GET  /api/v1/markets?districtId={id}
GET  /api/v1/commodities

GET  /api/v1/mandi-prices?state=&district=&commodity=&date=&page=&size=
GET  /api/v1/mandi-prices/district-wise?commodity=&date=        (date optional → latest)
GET  /api/v1/mandi-prices/market-wise?district=&state=&commodity=
GET  /api/v1/mandi-prices/history?district=&state=&commodity=&from=&to=   (≤400 days)
GET  /api/v1/mandi-prices/compare?commodity=&districts=1,2,…    (≤12, each on its latest date)
GET  /api/v1/mandi-prices/last-sync

POST /api/v1/admin/sync-mandi-prices          (MASTER_ADMIN)
GET  /api/v1/admin/sync-mandi-prices/runs     (MASTER_ADMIN)
```

Notes: names are case-insensitive; `commodity` on the browse endpoint matches
by *contains*; an ambiguous district name (same name in two states) answers 400
asking for `state`; unknown names answer 404. Everything rides the standard
`ApiResponse` envelope; the browse endpoint pages via `PageResponse`.

### Smoke-test curls

```bash
B=http://localhost:8080/farm-kart/api/v1
curl -s $B/states
curl -s "$B/districts?stateId=1"
curl -s $B/commodities
curl -s "$B/mandi-prices?commodity=Onion&state=Maharashtra&size=10"
curl -s "$B/mandi-prices/district-wise?commodity=Onion"
curl -s "$B/mandi-prices/history?district=Nashik&commodity=Onion&from=2026-12-01&to=2026-12-31"
curl -s "$B/mandi-prices/compare?commodity=Onion&districts=1,2"
curl -s $B/mandi-prices/last-sync
# admin (needs a MASTER_ADMIN bearer token from security-service):
curl -s -X POST $B/admin/sync-mandi-prices -H "Authorization: Bearer $TOKEN"
```

## Dashboard

`farm-kart-ui` `/prices` (public): commodity → district-wise comparison with
inline bars; + state/district → stat cards (modal/min/max/markets on the latest
date), a modal-price trend chart with min–max band (30/90/180 days), and
market-wise rows. Footer shows source + last-sync freshness and attribution.

## Tests

```bash
cd microservices_platform
JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64 ./mvnw test -pl market-price/market-price-services
```

`MandiPriceIngestionServiceTest` covers the accuracy rules (rejection, NULL
min/max, duplicate skip, correction window, pagination, partial runs, missing
key); `DataGovMandiPageMappingTest` pins the live API shape;
`MandiPriceQueryServiceTest` covers name resolution and guard rails.
