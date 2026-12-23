import { Link } from 'react-router-dom';

/**
 * Landing page for visitors who are not logged in: pick a side and see
 * what Farm Kart does for you. Browsing is free; actions ask for login.
 */
export default function GuestHomePage() {
  return (
    <main className="shop-main">
      <section className="hero panel">
        <h1>🌾 Farm Kart</h1>
        <p className="muted">
          Mandi, farm aur warehouse — ek jagah. Browse without login;
          sign in only when you are ready to act.
        </p>
        <div className="inline-form">
          <Link to="/shop" className="btn-primary">Browse fresh produce</Link>
          <Link to="/login" className="btn-ghost">Login / Register</Link>
        </div>
      </section>

      <h2>Who are you?</h2>
      <div className="persona-grid">
        <Link to="/explore/farmer" className="product-card persona-card">
          <div className="persona-icon">🚜</div>
          <div className="card-body">
            <strong>Farmer</strong>
            <span className="meta-subtitle">
              Sell produce, offer material to yards at your price, store your
              harvest in nearby warehouses.
            </span>
            <span className="tag">See what you can do →</span>
          </div>
        </Link>

        <Link to="/explore/yard" className="product-card persona-card">
          <div className="persona-icon">🏪</div>
          <div className="card-body">
            <strong>Yard (mandi)</strong>
            <span className="meta-subtitle">
              Publish your buying prices, see what farmers offer, accept the
              deals you want — material arrives only after you accept.
            </span>
            <span className="tag">See what you can do →</span>
          </div>
        </Link>

        <Link to="/warehouses" className="product-card persona-card">
          <div className="persona-icon">🏬</div>
          <div className="card-body">
            <strong>Warehouses</strong>
            <span className="meta-subtitle">
              Registered storage near you — capacity, rent and availability,
              open for anyone to browse.
            </span>
            <span className="tag">See warehouse details →</span>
          </div>
        </Link>
      </div>
    </main>
  );
}
