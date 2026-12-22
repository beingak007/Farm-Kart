import { Routes, Route, Navigate } from 'react-router-dom';
import AppLayout, { FARM_ROLES } from './components/AppLayout';
import { useAuth } from './context/AuthContext';
import CartPage from './pages/CartPage';
import CatalogPage from './pages/CatalogPage';
import FarmPage from './pages/FarmPage';
import LoginPage from './pages/LoginPage';
import OrdersPage, { OrderDetailPage } from './pages/OrdersPage';
import PricesPage from './pages/PricesPage';
import ProductPage from './pages/ProductPage';
import WarehousesPage from './pages/WarehousesPage';
import UploadSheetPage from './pages/UploadSheetPage';

function PrivateRoute({ children }) {
  const { isAuthenticated } = useAuth();
  return isAuthenticated ? children : <Navigate to="/login" replace />;
}

/** Farmers land on their farm (upload produce), everyone else on the catalog. */
function Home() {
  const { auth } = useAuth();
  return <Navigate to={FARM_ROLES.includes(auth?.role) ? '/farm' : '/shop'} replace />;
}

export default function App() {
  return (
    <Routes>
      <Route path="/login" element={<LoginPage />} />
      <Route element={<PrivateRoute><AppLayout /></PrivateRoute>}>
        <Route path="/shop" element={<CatalogPage />} />
        <Route path="/shop/:id" element={<ProductPage />} />
        <Route path="/cart" element={<CartPage />} />
        <Route path="/orders" element={<OrdersPage />} />
        <Route path="/orders/:id" element={<OrderDetailPage />} />
        <Route path="/farm" element={<FarmPage />} />
        <Route path="/warehouses" element={<WarehousesPage />} />
        <Route path="/prices" element={<PricesPage />} />
        <Route path="/upload" element={<UploadSheetPage />} />
      </Route>
      <Route path="*" element={<PrivateRoute><Home /></PrivateRoute>} />
    </Routes>
  );
}
