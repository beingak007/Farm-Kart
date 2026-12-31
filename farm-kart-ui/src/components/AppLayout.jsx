import { useState } from 'react';
import { NavLink, Outlet, useNavigate } from 'react-router-dom';
import { canManageFarm, canSeeWarehouses, canUploadSheets, canUseYardRequests, roleLabel } from '../auth/roles';
import { useAuth } from '../context/AuthContext';
import { useCart } from '../queries/useCart';
import '../styles/shop.css';

const COLLAPSE_KEY = 'fk.sidebar.collapsed';

/** App shell: collapsible left sidebar (Yagna-style) + content. */
export default function AppLayout() {
  const { auth, isAuthenticated, logout } = useAuth();
  const { items } = useCart();
  const navigate = useNavigate();
  const role = auth?.role ?? '';
  const [collapsed, setCollapsed] = useState(() => localStorage.getItem(COLLAPSE_KEY) === '1');

  const toggleCollapsed = () => {
    setCollapsed((c) => {
      localStorage.setItem(COLLAPSE_KEY, c ? '0' : '1');
      return !c;
    });
  };

  const item = (to, icon, label, badge) => (
    <NavLink to={to} title={collapsed ? label : undefined}>
      <span className="nav-icon" aria-hidden="true">{icon}</span>
      <span className="nav-label">{label}{badge ? ` (${badge})` : ''}</span>
    </NavLink>
  );

  return (
    <div className={`shop${collapsed ? ' sidebar-collapsed' : ''}`}>
      <aside className="shop-sidebar">
        <div className="sidebar-head">
          <NavLink to="/" className="shop-brand" title="Farm Kart">
            <span className="brand-mark" aria-hidden="true">🌾</span>
            <span className="nav-label">Farm <em>Kart</em></span>
          </NavLink>
          <button
            type="button"
            className="sidebar-toggle"
            onClick={toggleCollapsed}
            aria-label={collapsed ? 'Expand sidebar' : 'Collapse sidebar'}
            title={collapsed ? 'Expand' : 'Collapse'}
          >
            {collapsed ? '⟩' : '⟨'}
          </button>
        </div>

        <nav className="shop-nav">
          {item('/shop', '🥬', 'Products')}
          {item('/cart', '🛒', 'Cart', items.length > 0 ? items.length : null)}
          {isAuthenticated && item('/orders', '📦', 'Orders')}
          {item('/prices', '📈', 'Mandi prices')}
          {/* Without login both sides are explorable; browsing is open, actions ask for login. */}
          {!isAuthenticated && item('/explore/farmer', '🚜', 'Farmer side')}
          {!isAuthenticated && item('/explore/yard', '🏪', 'Yard side')}
          {(!isAuthenticated || canSeeWarehouses(role)) && item('/warehouses', '🏬', 'Warehouses')}
          {canManageFarm(role) && item('/farm', '🚜', 'My farm')}
          {canUseYardRequests(role) && item('/yard-requests', '🤝', 'Yard requests')}
          {canUploadSheets(role) && item('/upload', '📄', 'Uploads')}
        </nav>

        <div className="shop-sidebar-footer">
          {isAuthenticated ? (
            <>
              <div className="account-row" title={roleLabel(role)}>
                <span className="account-avatar" aria-hidden="true">
                  {(auth?.name || roleLabel(role) || 'U').charAt(0).toUpperCase()}
                </span>
                <span className="nav-label account-meta">
                  <strong>{auth?.name || 'Account'}</strong>
                  <small>{roleLabel(role)}</small>
                </span>
              </div>
              <button
                type="button"
                className="btn-ghost sidebar-action"
                title="Logout"
                onClick={() => { logout(); navigate('/login'); }}
              >
                <span className="nav-icon" aria-hidden="true">↪</span>
                <span className="nav-label">Logout</span>
              </button>
            </>
          ) : (
            <>
              <button
                type="button"
                className="btn-primary sidebar-action"
                title="Login"
                onClick={() => navigate('/login')}
              >
                <span className="nav-label">Login</span>
                <span className="nav-icon collapsed-only" aria-hidden="true">→</span>
              </button>
              <button
                type="button"
                className="btn-ghost sidebar-action"
                title="Sign Up"
                onClick={() => navigate('/login?mode=register')}
              >
                <span className="nav-label">Sign Up</span>
                <span className="nav-icon collapsed-only" aria-hidden="true">✨</span>
              </button>
            </>
          )}
        </div>
      </aside>
      <div className="shop-content"><Outlet /></div>
    </div>
  );
}
