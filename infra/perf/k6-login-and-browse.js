// ============================================================
// Performance baseline (Phase 10 / ADR-0011) — k6
//
// Models the dominant user journey: login once, then browse
// catalog/orders with the bearer token. Run against a stack with
// realistic data; thresholds below are the platform's starting
// SLOs, tightened as real numbers accumulate.
//
//   k6 run infra/perf/k6-login-and-browse.js
//   k6 run -e GATEWAY=http://host:8079 -e USERNAME=... -e PASSWORD=... \
//          --vus 20 --duration 2m infra/perf/k6-login-and-browse.js
//
// NOTE: the gateway rate-limits per client IP (50 rps, burst 100).
// From a single load generator you are measuring the limiter past
// ~50 rps — raise GATEWAY_RATE_LIMIT_RPS for capacity tests, or
// keep it to verify the limiter itself (429s count as failures
// here on purpose).
// ============================================================
import http from 'k6/http';
import { check, sleep } from 'k6';

const GATEWAY = __ENV.GATEWAY || 'http://localhost:8079';
const USERNAME = __ENV.USERNAME || 'perf@smoke.local';
const PASSWORD = __ENV.PASSWORD || 'PerfSmoke-123';

export const options = {
  vus: Number(__ENV.VUS || 5),
  duration: __ENV.DURATION || '1m',
  thresholds: {
    http_req_failed: ['rate<0.01'],          // <1% errors
    http_req_duration: ['p(95)<500'],        // overall p95 < 500ms
    'http_req_duration{name:login}': ['p(95)<800'],
    'http_req_duration{name:orders}': ['p(95)<400'],
  },
};

export function setup() {
  const res = http.post(`${GATEWAY}/farm-kart/api/v1/auth/login`,
      JSON.stringify({ username: USERNAME, password: PASSWORD }),
      { headers: { 'Content-Type': 'application/json' }, tags: { name: 'login' } });
  check(res, { 'login succeeded': (r) => r.status === 200 });
  return { token: res.json('data.accessToken') };
}

export default function (data) {
  const auth = { headers: { Authorization: `Bearer ${data.token}` } };

  const orders = http.get(`${GATEWAY}/farm-kart/api/v1/orders`,
      { ...auth, tags: { name: 'orders' } });
  check(orders, { 'orders 2xx': (r) => r.status >= 200 && r.status < 300 });

  const catalog = http.get(`${GATEWAY}/farm-kart/api/v1/catalog/products`,
      { ...auth, tags: { name: 'catalog' } });
  check(catalog, { 'catalog not 5xx': (r) => r.status < 500 });

  sleep(1);
}
