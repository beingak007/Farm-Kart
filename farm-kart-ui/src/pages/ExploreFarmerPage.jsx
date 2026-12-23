import { Link } from 'react-router-dom';
import QueryState from '../components/QueryState';
import { useAuth } from '../context/AuthContext';
import { money } from '../queries/format';
import { useYardPriceBoard } from '../queries/farmkart';

const STEPS = [
  { icon: '🥬', title: 'Sell your produce', text: 'List vegetables, grains and fruit in the shop — buyers order directly from you.', to: '/farm' },
  { icon: '🤝', title: 'Offer material to a yard', text: 'Tell a yard what you have and the price you expect. You deliver only after the yard accepts — no wasted trips.', to: '/yard-requests' },
  { icon: '🏬', title: 'Store instead of selling cheap', text: 'Rates low today? Book a nearby registered warehouse and sell when prices recover.', to: '/warehouses' },
  { icon: '📈', title: 'Know the right price', text: 'Live mandi rates and every yard\u2019s published buying price — set your price with confidence.', to: '/prices' },
];

/** What a farmer can do on Farm Kart — visible without login. */
export default function ExploreFarmerPage() {
  const { isAuthenticated } = useAuth();
  const board = useYardPriceBoard({ size: 8 });

  return (
    <main className="shop-main">
      <h1>🚜 For farmers</h1>
      <p className="muted">Everything below is what you get with a free account. Browsing is open — login starts where action starts.</p>

      <div className="persona-grid">
        {STEPS.map((s) => (
          <div key={s.title} className="product-card persona-card">
            <div className="persona-icon">{s.icon}</div>
            <div className="card-body">
              <strong>{s.title}</strong>
              <span className="meta-subtitle">{s.text}</span>
              {isAuthenticated
                ? <Link className="tag" to={s.to}>Open →</Link>
                : <Link className="tag" to="/login">Login to start →</Link>}
            </div>
          </div>
        ))}
      </div>

      <h2>What yards are paying right now</h2>
      <p className="muted">Live buying prices yards have published — no login needed to look.</p>
      <QueryState query={board}>
        {(data) => (data.content?.length ? (
          <div className="meta-table-wrap">
            <table className="meta-table">
              <thead>
                <tr><th>Yard</th><th>Material</th><th>Price</th><th>Unit</th></tr>
              </thead>
              <tbody>
                {data.content.map((p) => (
                  <tr key={p.id}>
                    <td>{p.yardName}</td>
                    <td>{p.materialName}</td>
                    <td>{money(p.pricePerUnit)}</td>
                    <td>{p.unit}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        ) : <p className="empty-state">No yard has published a price yet — check back soon.</p>)}
      </QueryState>

      {!isAuthenticated && (
        <div className="inline-form">
          <Link to="/login" className="btn-primary">Login / Register to send your first offer</Link>
        </div>
      )}
    </main>
  );
}
