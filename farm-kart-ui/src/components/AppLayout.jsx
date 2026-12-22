import { NavLink, Outlet, useNavigate } from 'react-router-dom';
import { useAuth } from '../context/AuthContext';
import { useCart } from '../queries/useCart';
import '../styles/shop.css';

// Mirrors the backend role registry (FkApiRoleRegistry).
export const FARM_ROLES = ['VENDOR', 'SELLER', 'RESELLER', 'FARMER'];
const WAREHOUSE_ROLES = ['VENDOR', 'SELLER', 'DISTRIBUTOR', 'FARMER'];
const UPLOAD_ROLES = ['VENDOR', 'SELLER', 'FARMER'];

export default function AppLayout() {
  const { auth, logout } = useAuth();
  const { items } = useCart();
  const navigate = useNavigate();
  const role = auth?.role ?? '';
  const admin = ['MASTER_ADMIN', 'ADMIN'].includes(role);

  return (
    <div className="shop">
      <aside className="shop-sidebar">
        <NavLink to="/shop" className="shop-brand">🌾 Farm Kart</NavLink>
        <nav className="shop-nav">
          <NavLink to="/shop"><span>🥬</span> Products</NavLink>
          <NavLink to="/cart"><span>🛒</span> Cart{items.length > 0 && ` (${items.length})`}</NavLink>
          <NavLink to="/orders"><span>📦</span> Orders</NavLink>
          <NavLink to="/prices"><span>📈</span> Mandi prices</NavLink>
          {(admin || FARM_ROLES.includes(role)) && <NavLink to="/farm"><span>🚜</span> My farm</NavLink>}
          {(admin || WAREHOUSE_ROLES.includes(role)) && <NavLink to="/warehouses"><span>🏬</span> Warehouses</NavLink>}
          {(admin || UPLOAD_ROLES.includes(role)) && <NavLink to="/upload"><span>📄</span> Uploads</NavLink>}
        </nav>
        <div className="shop-sidebar-footer">
          <span className="muted">{role}</span>
          <button
            type="button"
            className="btn-ghost"
            onClick={() => { logout(); navigate('/login'); }}
          >
            Logout
          </button>
        </div>
      </aside>
      <div className="shop-content"><Outlet /></div>
    </div>
  );
}
