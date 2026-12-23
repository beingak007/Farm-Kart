import { NavLink, Outlet, useNavigate } from 'react-router-dom';
import { canManageFarm, canSeeWarehouses, canUploadSheets, canUseYardRequests } from '../auth/roles';
import { useAuth } from '../context/AuthContext';
import { useCart } from '../queries/useCart';
import '../styles/shop.css';

export default function AppLayout() {
  const { auth, isAuthenticated, logout } = useAuth();
  const { items } = useCart();
  const navigate = useNavigate();
  const role = auth?.role ?? '';

  return (
    <div className="shop">
      <aside className="shop-sidebar">
        <NavLink to="/" className="shop-brand">🌾 Farm Kart</NavLink>
        <nav className="shop-nav">
          <NavLink to="/shop"><span>🥬</span> Products</NavLink>
          <NavLink to="/cart"><span>🛒</span> Cart{items.length > 0 && ` (${items.length})`}</NavLink>
          {isAuthenticated && <NavLink to="/orders"><span>📦</span> Orders</NavLink>}
          <NavLink to="/prices"><span>📈</span> Mandi prices</NavLink>
          {/* Guests explore each side; browsing is open, actions ask for login. */}
          {!isAuthenticated && <NavLink to="/explore/farmer"><span>🚜</span> Farmer side</NavLink>}
          {!isAuthenticated && <NavLink to="/explore/yard"><span>🏪</span> Yard side</NavLink>}
          {(!isAuthenticated || canSeeWarehouses(role)) && <NavLink to="/warehouses"><span>🏬</span> Warehouses</NavLink>}
          {canManageFarm(role) && <NavLink to="/farm"><span>🚜</span> My farm</NavLink>}
          {canUseYardRequests(role) && <NavLink to="/yard-requests"><span>🤝</span> Yard requests</NavLink>}
          {canUploadSheets(role) && <NavLink to="/upload"><span>📄</span> Uploads</NavLink>}
        </nav>
        <div className="shop-sidebar-footer">
          {isAuthenticated ? (
            <>
              <span className="muted">{role}</span>
              <button
                type="button"
                className="btn-ghost"
                onClick={() => { logout(); navigate('/login'); }}
              >
                Logout
              </button>
            </>
          ) : (
            <>
              <span className="muted">Guest</span>
              <button type="button" className="btn-primary" onClick={() => navigate('/login')}>
                Login
              </button>
            </>
          )}
        </div>
      </aside>
      <div className="shop-content"><Outlet /></div>
    </div>
  );
}
