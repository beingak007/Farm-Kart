import { Link } from 'react-router-dom';
import QueryState from '../components/QueryState';
import { useAuth } from '../context/AuthContext';
import { money } from '../queries/format';
import { useYardPriceBoard } from '../queries/farmkart';

const STEPS = [
  { icon: '📢', title: 'Publish your buying prices', text: 'Tell every farmer what your yard pays per material — republish any time, the latest price wins.', to: '/yard-requests' },
  { icon: '📥', title: 'See what farmers offer', text: 'Every farmer-published offer lands in your inbox: material, quantity and their expected price.', to: '/yard-requests' },
  { icon: '✅', title: 'Accept before they travel', text: 'Accept or reject each offer. Farmers bring material only after you accept — your gate stays in control.', to: '/yard-requests' },
  { icon: '🏬', title: 'Watch warehouse capacity', text: 'See registered warehouse details near your yard — capacity, rent and availability.', to: '/warehouses' },
];

/** What a yard (mandi) can do on Farm Kart — visible without login. */
export default function ExploreYardPage() {
  const { isAuthenticated } = useAuth();
  const board = useYardPriceBoard({ size: 8 });

  return (
    <main className="shop-main">
      <h1>🏪 For yards (mandis)</h1>
      <p className="muted">Run your buying from one screen. Browsing is open — login starts where action starts.</p>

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

      <h2>Prices other yards publish</h2>
      <p className="muted">The same board every farmer sees — publish yours and be found.</p>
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
        ) : <p className="empty-state">No yard has published a price yet — be the first.</p>)}
      </QueryState>

      {!isAuthenticated && (
        <div className="inline-form">
          <Link to="/login" className="btn-primary">Login / Register to publish your prices</Link>
        </div>
      )}
    </main>
  );
}
