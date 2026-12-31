import { useMemo, useRef, useState } from 'react';
import { money } from '../queries/format';
import {
  useMandiCommodities,
  useMandiDistricts,
  useMandiDistrictWise,
  useMandiLastSync,
  useMandiPriceHistory,
  useMandiStates,
} from '../queries/farmkart';

const RANGES = [
  { label: '30 days', days: 30 },
  { label: '90 days', days: 90 },
  { label: '6 months', days: 180 },
];

const iso = (d) => d.toISOString().slice(0, 10);
const fmtDate = (isoDate) =>
  new Date(`${isoDate}T00:00:00`).toLocaleDateString('en-IN', { day: 'numeric', month: 'short', year: 'numeric' });
const fmtDateTime = (instant) =>
  new Date(instant).toLocaleString('en-IN', { day: 'numeric', month: 'short', hour: '2-digit', minute: '2-digit' });

const W = 720;
const H = 280;
const PAD = { top: 16, right: 16, bottom: 34, left: 56 };
const LINE = '#2e7d32';          // --primary-dark: modal price line
const BAND = 'rgba(46, 125, 50, 0.14)'; // same hue, light tint: min–max range

const inr = new Intl.NumberFormat('en-IN', { maximumFractionDigits: 0 });
const fmtShortDate = (iso) =>
  new Date(`${iso}T00:00:00`).toLocaleDateString('en-IN', { day: 'numeric', month: 'short' });

/**
 * Modal price trend with a min–max band, one district + commodity at a time.
 * Single series (band is the same hue as the line, lighter), crosshair +
 * tooltip on hover; the history table below the chart is the data view.
 *
 * points: [{ date: 'YYYY-MM-DD', modal, min, max }] sorted by date asc.
 */
function PriceTrendChart({ points, label }) {
  const wrapRef = useRef(null);
  const [hover, setHover] = useState(null);

  const layout = useMemo(() => {
    if (!points || points.length === 0) return null;
    const xs = points.map((p) => new Date(`${p.date}T00:00:00`).getTime());
    const lows = points.map((p) => p.min ?? p.modal);
    const highs = points.map((p) => p.max ?? p.modal);
    const x0 = Math.min(...xs);
    const x1 = Math.max(...xs);
    let y0 = Math.min(...lows);
    let y1 = Math.max(...highs);
    if (y0 === y1) { y0 -= 1; y1 += 1; }
    const padY = (y1 - y0) * 0.08;
    y0 -= padY;
    y1 += padY;
    const sx = (t) => x1 === x0
      ? (PAD.left + (W - PAD.left - PAD.right) / 2)
      : PAD.left + ((t - x0) / (x1 - x0)) * (W - PAD.left - PAD.right);
    const sy = (v) => H - PAD.bottom - ((v - y0) / (y1 - y0)) * (H - PAD.top - PAD.bottom);
    const pts = points.map((p, i) => ({ ...p, x: sx(xs[i]), yModal: sy(p.modal) }));

    const linePath = pts.map((p, i) => `${i === 0 ? 'M' : 'L'}${p.x.toFixed(1)},${p.yModal.toFixed(1)}`).join(' ');

    // Min–max band only over stretches where both bounds were reported.
    const bandSegments = [];
    let seg = [];
    for (const p of points) {
      if (p.min != null && p.max != null) seg.push(p);
      else { if (seg.length > 1) bandSegments.push(seg); seg = []; }
    }
    if (seg.length > 1) bandSegments.push(seg);
    const bandPaths = bandSegments.map((s) => {
      const top = s.map((p, i) => `${i === 0 ? 'M' : 'L'}${sx(new Date(`${p.date}T00:00:00`).getTime()).toFixed(1)},${sy(p.max).toFixed(1)}`).join(' ');
      const bottom = s.slice().reverse()
        .map((p) => `L${sx(new Date(`${p.date}T00:00:00`).getTime()).toFixed(1)},${sy(p.min).toFixed(1)}`).join(' ');
      return `${top} ${bottom} Z`;
    });

    const yTicks = [0, 1, 2, 3].map((i) => {
      const v = y0 + ((y1 - y0) * i) / 3;
      return { v, y: sy(v) };
    });
    const tickCount = Math.min(5, points.length);
    const xTicks = Array.from({ length: tickCount }, (_, i) => {
      const idx = Math.round((i * (points.length - 1)) / Math.max(tickCount - 1, 1));
      return { label: fmtShortDate(points[idx].date), x: pts[idx].x };
    });

    return { pts, linePath, bandPaths, yTicks, xTicks };
  }, [points]);

  if (!layout) return null;
  const { pts, linePath, bandPaths, yTicks, xTicks } = layout;

  const onMove = (e) => {
    const rect = wrapRef.current.getBoundingClientRect();
    const mx = ((e.clientX - rect.left) / rect.width) * W;
    let best = 0;
    for (let i = 1; i < pts.length; i++) {
      if (Math.abs(pts[i].x - mx) < Math.abs(pts[best].x - mx)) best = i;
    }
    setHover(best);
  };

  const h = hover != null ? pts[hover] : null;

  return (
    <div className="trend-chart" ref={wrapRef} onMouseMove={onMove} onMouseLeave={() => setHover(null)}>
      <svg viewBox={`0 0 ${W} ${H}`} role="img"
           aria-label={`Modal price trend${label ? ` for ${label}` : ''}; the table below lists the same data`}>
        {yTicks.map((t) => (
          <g key={t.y}>
            <line x1={PAD.left} x2={W - PAD.right} y1={t.y} y2={t.y} stroke="#e3e8e0" strokeWidth="1" />
            <text x={PAD.left - 8} y={t.y + 4} textAnchor="end" className="chart-tick">₹{inr.format(t.v)}</text>
          </g>
        ))}
        {xTicks.map((t) => (
          <text key={t.x} x={t.x} y={H - PAD.bottom + 20} textAnchor="middle" className="chart-tick">{t.label}</text>
        ))}
        {bandPaths.map((d, i) => <path key={i} d={d} fill={BAND} stroke="none" />)}
        <path d={linePath} fill="none" stroke={LINE} strokeWidth="2" strokeLinejoin="round" strokeLinecap="round" />
        {h && (
          <g>
            <line x1={h.x} x2={h.x} y1={PAD.top} y2={H - PAD.bottom} stroke="#9aa79b" strokeWidth="1" strokeDasharray="3 3" />
            <circle cx={h.x} cy={h.yModal} r="5" fill={LINE} stroke="#fff" strokeWidth="2" />
          </g>
        )}
      </svg>
      {h && (
        <div className="chart-tooltip" style={{ left: `${(h.x / W) * 100}%` }}>
          <strong>{fmtShortDate(h.date)}</strong>
          <span>Modal ₹{inr.format(h.modal)}</span>
          {h.min != null && h.max != null && (
            <span className="muted">Min–Max ₹{inr.format(h.min)} – ₹{inr.format(h.max)}</span>
          )}
        </div>
      )}
      <div className="chart-legend">
        <span><i className="swatch swatch-line" /> Modal price (district average)</span>
        <span><i className="swatch swatch-band" /> Min–Max range</span>
      </div>
    </div>
  );
}

/**
 * Mandi price dashboard over Government of India open data (AGMARKNET via
 * data.gov.in): pick a commodity to compare districts; add a district for
 * today's rates, a price trend and market-wise rows. Public page — browsable
 * without login.
 */
export default function PricesPage() {
  const [stateId, setStateId] = useState('');
  const [districtName, setDistrictName] = useState('');
  const [commodity, setCommodity] = useState('');
  const [days, setDays] = useState(30);

  const states = useMandiStates();
  const districts = useMandiDistricts(stateId || null);
  const commodities = useMandiCommodities();
  const lastSync = useMandiLastSync();

  const stateName = states.data?.find((s) => String(s.id) === stateId)?.stateName ?? '';

  const historyParams = useMemo(() => {
    if (!districtName || !commodity) return null;
    const to = new Date();
    const from = new Date();
    from.setDate(to.getDate() - days);
    return { district: districtName, state: stateName, commodity, from: iso(from), to: iso(to) };
  }, [districtName, commodity, stateName, days]);
  const history = useMandiPriceHistory(historyParams);

  const districtWise = useMandiDistrictWise(commodity ? { commodity } : null);

  const derived = useMemo(() => {
    const rows = history.data ?? [];
    if (rows.length === 0) return null;
    const byDate = new Map();
    for (const r of rows) {
      const group = byDate.get(r.arrivalDate) ?? [];
      group.push(r);
      byDate.set(r.arrivalDate, group);
    }
    const dates = [...byDate.keys()].sort();
    const points = dates.map((d) => {
      const group = byDate.get(d);
      const modal = group.reduce((sum, r) => sum + Number(r.modalPrice), 0) / group.length;
      const mins = group.filter((r) => r.minPrice != null).map((r) => Number(r.minPrice));
      const maxs = group.filter((r) => r.maxPrice != null).map((r) => Number(r.maxPrice));
      return {
        date: d,
        modal,
        min: mins.length ? Math.min(...mins) : null,
        max: maxs.length ? Math.max(...maxs) : null,
      };
    });
    const latestDate = dates[dates.length - 1];
    const latestRows = byDate.get(latestDate);
    return {
      points,
      latestDate,
      latestRows,
      latest: points[points.length - 1],
      marketCount: new Set(latestRows.map((r) => r.market)).size,
    };
  }, [history.data]);

  const maxAvg = useMemo(() => {
    const rows = districtWise.data ?? [];
    return rows.reduce((m, r) => Math.max(m, Number(r.avgModalPrice ?? 0)), 0);
  }, [districtWise.data]);

  const changeState = (value) => {
    setStateId(value);
    setDistrictName('');
  };

  return (
    <main className="shop-main">
      <h1>Mandi prices</h1>
      <p className="muted">
        Daily wholesale rates (INR per quintal) from AGMARKNET — every state, district and APMC
        market the government feed reports.
      </p>
      {lastSync.data && (
        <p className="mandi-freshness muted">
          Source: {lastSync.data.source}
          {lastSync.data.latestArrivalDate && <> · Latest arrival date {fmtDate(lastSync.data.latestArrivalDate)}</>}
          {lastSync.data.lastSuccessfulSyncAt && <> · Synced {fmtDateTime(lastSync.data.lastSuccessfulSyncAt)}</>}
          {!lastSync.data.lastSuccessfulSyncAt && <> · No sync has run yet</>}
        </p>
      )}

      <div className="mandi-filters">
        <label>
          Commodity
          <select value={commodity} onChange={(e) => setCommodity(e.target.value)}>
            <option value="">Select…</option>
            {(commodities.data ?? []).map((c) => (
              <option key={c.id} value={c.commodityName}>{c.commodityName}</option>
            ))}
          </select>
        </label>
        <label>
          State
          <select value={stateId} onChange={(e) => changeState(e.target.value)}>
            <option value="">All states</option>
            {(states.data ?? []).map((s) => (
              <option key={s.id} value={s.id}>{s.stateName}</option>
            ))}
          </select>
        </label>
        <label>
          District
          <select value={districtName} onChange={(e) => setDistrictName(e.target.value)} disabled={!stateId}>
            <option value="">{stateId ? 'All districts (compare)' : 'Pick a state first'}</option>
            {(districts.data ?? []).map((d) => (
              <option key={d.id} value={d.districtName}>{d.districtName}</option>
            ))}
          </select>
        </label>
        <label>
          Range
          <select value={days} onChange={(e) => setDays(Number(e.target.value))}>
            {RANGES.map((r) => (
              <option key={r.days} value={r.days}>{r.label}</option>
            ))}
          </select>
        </label>
      </div>

      {commodities.data?.length === 0 && (
        <p className="empty-state">
          No mandi data yet — an admin needs to run the first sync
          (POST /api/v1/admin/sync-mandi-prices with a data.gov.in API key).
        </p>
      )}

      {!commodity && commodities.data?.length > 0 && (
        <p className="empty-state">Pick a commodity to compare mandi rates across districts.</p>
      )}

      {/* ── Selected district: today's stats, trend, market-wise rows ── */}
      {historyParams && (
        <>
          {history.isPending && <p className="muted" role="status">Loading rates…</p>}
          {history.isError && (
            <div className="error-banner" role="alert">
              {history.error.message}{' '}
              <button type="button" className="btn-ghost" onClick={() => history.refetch()}>Retry</button>
            </div>
          )}
          {history.data?.length === 0 && (
            <p className="empty-state">
              No {commodity} rates reported in {districtName} in the last {days} days.
            </p>
          )}
          {derived && (
            <>
              <div className="stat-grid">
                <div className="stat-card">
                  <span className="stat-label">Modal price · {fmtDate(derived.latestDate)}</span>
                  <strong className="stat-value">{money(derived.latest.modal)}</strong>
                  <span className="stat-sub">per quintal, district average</span>
                </div>
                <div className="stat-card">
                  <span className="stat-label">Minimum</span>
                  <strong className="stat-value">{derived.latest.min != null ? money(derived.latest.min) : '—'}</strong>
                  <span className="stat-sub">lowest reported</span>
                </div>
                <div className="stat-card">
                  <span className="stat-label">Maximum</span>
                  <strong className="stat-value">{derived.latest.max != null ? money(derived.latest.max) : '—'}</strong>
                  <span className="stat-sub">highest reported</span>
                </div>
                <div className="stat-card">
                  <span className="stat-label">Markets reporting</span>
                  <strong className="stat-value">{derived.marketCount}</strong>
                  <span className="stat-sub">{districtName}</span>
                </div>
              </div>

              {derived.points.length > 1 && (
                <section className="mandi-section">
                  <h2>Price trend — {commodity} in {districtName}</h2>
                  <PriceTrendChart points={derived.points} label={`${commodity} in ${districtName}`} />
                </section>
              )}

              <section className="mandi-section">
                <h2>Market-wise rates · {fmtDate(derived.latestDate)}</h2>
                <table className="upload-table">
                  <thead>
                    <tr>
                      <th>Mandi</th><th>Variety</th><th>Grade</th>
                      <th>Min</th><th>Max</th><th>Modal</th>
                    </tr>
                  </thead>
                  <tbody>
                    {derived.latestRows.map((r) => (
                      <tr key={r.id}>
                        <td>{r.market}</td>
                        <td>{r.variety}</td>
                        <td>{r.grade}</td>
                        <td>{r.minPrice != null ? money(r.minPrice) : '—'}</td>
                        <td>{r.maxPrice != null ? money(r.maxPrice) : '—'}</td>
                        <td><strong>{money(r.modalPrice)}</strong></td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </section>
            </>
          )}
        </>
      )}

      {/* ── District-wise comparison for the commodity ── */}
      {commodity && (
        <section className="mandi-section">
          <h2>District-wise comparison — {commodity}</h2>
          <p className="muted">Each district on its latest reported date; bar length is the average modal price.</p>
          {districtWise.isPending && <p className="muted" role="status">Loading comparison…</p>}
          {districtWise.isError && (
            <div className="error-banner" role="alert">
              {districtWise.error.message}{' '}
              <button type="button" className="btn-ghost" onClick={() => districtWise.refetch()}>Retry</button>
            </div>
          )}
          {districtWise.data?.length === 0 && (
            <p className="empty-state">No districts have reported {commodity} prices yet.</p>
          )}
          {districtWise.data?.length > 0 && (
            <table className="upload-table mandi-compare">
              <thead>
                <tr>
                  <th>District</th><th>State</th><th>Date</th><th>Markets</th>
                  <th>Min</th><th>Max</th><th>Avg modal</th><th aria-hidden="true" />
                </tr>
              </thead>
              <tbody>
                {districtWise.data.map((d) => (
                  <tr key={d.districtId}>
                    <td>{d.districtName}</td>
                    <td>{d.stateName}</td>
                    <td>{fmtDate(d.arrivalDate)}</td>
                    <td>{d.marketCount}</td>
                    <td>{d.minPrice != null ? money(d.minPrice) : '—'}</td>
                    <td>{d.maxPrice != null ? money(d.maxPrice) : '—'}</td>
                    <td><strong>{money(d.avgModalPrice)}</strong></td>
                    <td className="bar-cell">
                      <span
                        className="bar"
                        style={{ width: `${maxAvg ? (Number(d.avgModalPrice) / maxAvg) * 100 : 0}%` }}
                      />
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          )}
        </section>
      )}

      <p className="mandi-attribution muted">
        Data: AGMARKNET — Ministry of Agriculture &amp; Farmers Welfare, Government of India, via{' '}
        <a href="https://data.gov.in" target="_blank" rel="noreferrer">data.gov.in</a> open data.
        Prices are as reported by each APMC market.
      </p>
    </main>
  );
}
