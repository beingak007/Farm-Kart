import { Link } from 'react-router-dom';

/**
 * Landing page for visitors who are not logged in: pick a side and see
 * what Farm Kart does for you. Browsing is free; actions ask for login.
 */
export default function GuestHomePage() {
  return (
    <main className="shop-main">
      <section className="hero panel">
        <span className="hero-badge">🇮🇳 India ka kisan marketplace</span>
        <h1>
          🌾 Farm <span className="brand-accent">Kart</span>
        </h1>
        <p className="muted">
          Mandi, farm aur warehouse — ek jagah. Browse without login;
          sign in only when you are ready to act.
        </p>
        <div className="inline-form">
          <Link to="/shop" className="btn-primary">Browse fresh produce</Link>
          <Link to="/login" className="btn-outline">Login / Register</Link>
        </div>
        <ul className="hero-features">
          <li>🥬 Live mandi prices</li>
          <li>🤝 Direct farmer–yard deals</li>
          <li>🏬 Warehouse storage nearby</li>
          <li>🔓 No login needed to browse</li>
        </ul>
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
          <div className="persona-icon amber">🏪</div>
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

      <h2>How it works</h2>
      <div className="how-strip">
        <div className="how-step">
          <span className="step-no">1</span>
          <div>
            <strong>Browse freely</strong>
            <p>
              Fresh produce, <Link to="/prices">live mandi prices</Link> and
              warehouse details — sab bina login ke.
            </p>
          </div>
        </div>
        <div className="how-step">
          <span className="step-no">2</span>
          <div>
            <strong>Deal directly</strong>
            <p>
              Farmers offer at their price; yards accept the deals they want.
              No middlemen in between.
            </p>
          </div>
        </div>
        <div className="how-step">
          <span className="step-no">3</span>
          <div>
            <strong>Store &amp; deliver</strong>
            <p>
              Book nearby warehouse space for your harvest; material moves
              only after a deal is accepted.
            </p>
          </div>
        </div>
      </div>
    </main>
  );
}
