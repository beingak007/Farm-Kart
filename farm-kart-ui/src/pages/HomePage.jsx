import { Link, useNavigate } from 'react-router-dom';
import { money } from '../queries/format';
import { useMandiPriceSearch, useProducts } from '../queries/farmkart';

/**
 * Home = the real storefront (Flipkart-style): actual products and today's
 * mandi rates, fully browsable without login. Login starts where the action
 * starts — ordering, publishing, booking.
 */
export default function HomePage() {
  const navigate = useNavigate();
  const products = useProducts({ page: 0, size: 8 });
  const mandi = useMandiPriceSearch({ size: 6 });

  const search = (e) => {
    e.preventDefault();
    const q = new FormData(e.target).get('q')?.trim();
    navigate(q ? `/shop?q=${encodeURIComponent(q)}` : '/shop');
  };

  return (
    <main className="shop-main">
      {/* Compact hero: brand line + search, store starts right below */}
      <section className="hero panel hero-compact">
        <span className="hero-badge">🇮🇳 India ka kisan market</span>
        <h1>🌾 Farm <span className="brand-accent">Kart</span></h1>
        <p className="muted">
          Mandi, farm aur warehouse — ek jagah. Browse everything without login;
          sign in only when you are ready to act.
        </p>
        <form className="inline-form hero-search" onSubmit={search}>
          <input name="q" type="search" placeholder="Search onion, wheat, tomato…" aria-label="Search products" />
          <button type="submit" className="btn-primary">Search</button>
        </form>
        <ul className="hero-features">
          <li>🥬 Live mandi prices</li>
          <li>🤝 Direct farmer–yard deals</li>
          <li>🏬 Verified storage</li>
          <li>🔓 No login to browse</li>
        </ul>
      </section>

      {/* ── Real products, straight from the catalog API ── */}
      <section className="home-section">
        <div className="home-section-head">
          <h2>Fresh produce</h2>
          <Link to="/shop" className="link-more">View all →</Link>
        </div>
        {products.isPending && <p className="muted" role="status">Loading products…</p>}
        {products.isError && (
          <p className="empty-state">Products load nahi hue — backend chalu hai? <Link to="/shop">Try the shop</Link></p>
        )}
        {products.data?.content?.length === 0 && (
          <p className="empty-state">No products listed yet — be the first seller after sign up.</p>
        )}
        {products.data?.content?.length > 0 && (
          <div className="product-grid">
            {products.data.content.map((p) => (
              <Link key={p.id} to={`/shop/${p.id}`} className="product-card">
                {p.images?.[0]
                  ? <img src={p.images[0]} alt="" loading="lazy" />
                  : <div className="no-image">🥬</div>}
                <div className="card-body">
                  <strong>{p.title}</strong>
                  <span>{money(p.price)} / {p.unit}</span>
                  {p.organic && <span className="tag">Organic</span>}
                </div>
              </Link>
            ))}
          </div>
        )}
      </section>

      {/* ── Today's mandi rates, real AGMARKNET data ── */}
      <section className="home-section">
        <div className="home-section-head">
          <h2>Aaj ke mandi rates</h2>
          <Link to="/prices" className="link-more">All districts →</Link>
        </div>
        {mandi.isPending && <p className="muted" role="status">Loading rates…</p>}
        {(mandi.isError || mandi.data?.items?.length === 0) && (
          <p className="empty-state">Mandi rates abhi sync nahi hue — <Link to="/prices">see the price dashboard</Link>.</p>
        )}
        {mandi.data?.items?.length > 0 && (
          <table className="upload-table">
            <thead>
              <tr><th>Commodity</th><th>Mandi</th><th>District</th><th>Modal</th><th>Min–Max</th><th>Date</th></tr>
            </thead>
            <tbody>
              {mandi.data.items.map((r) => (
                <tr key={r.id}>
                  <td>{r.commodity}</td>
                  <td>{r.market}</td>
                  <td>{r.district}, {r.state}</td>
                  <td><strong>{money(r.modalPrice)}</strong></td>
                  <td>{r.minPrice != null ? money(r.minPrice) : '—'} – {r.maxPrice != null ? money(r.maxPrice) : '—'}</td>
                  <td>{r.arrivalDate}</td>
                </tr>
              ))}
            </tbody>
          </table>
        )}
      </section>

      {/* ── Compact explore strip (was the whole page before) ── */}
      <section className="home-section">
        <div className="home-section-head">
          <h2>Farm Kart kaise use karein</h2>
        </div>
        <div className="explore-strip">
          <Link to="/explore/farmer" className="explore-chip">
            <span aria-hidden="true">🚜</span>
            <strong>Farmer ho?</strong>
            <small>Apni fasal becho, yard requests bhejo</small>
          </Link>
          <Link to="/explore/yard" className="explore-chip">
            <span aria-hidden="true">🏪</span>
            <strong>Yard chalate ho?</strong>
            <small>Buying price publish karo, offers lo</small>
          </Link>
          <Link to="/warehouses" className="explore-chip">
            <span aria-hidden="true">🏬</span>
            <strong>Storage chahiye?</strong>
            <small>Warehouse capacity, rent, availability dekho</small>
          </Link>
          <Link to="/login?mode=register" className="explore-chip explore-chip-cta">
            <span aria-hidden="true">✨</span>
            <strong>Ready to act?</strong>
            <small>Order, publish ya book karne ke liye Sign Up</small>
          </Link>
        </div>
      </section>
    </main>
  );
}
