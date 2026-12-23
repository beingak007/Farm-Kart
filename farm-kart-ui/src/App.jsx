import { Routes, Route, Navigate } from 'react-router-dom';
import { isFarmSide } from './auth/roles';
import AppLayout from './components/AppLayout';
import { useAuth } from './context/AuthContext';
import CartPage from './pages/CartPage';
import CatalogPage from './pages/CatalogPage';
import ExploreFarmerPage from './pages/ExploreFarmerPage';
import ExploreYardPage from './pages/ExploreYardPage';
import FarmPage from './pages/FarmPage';
import GuestHomePage from './pages/GuestHomePage';
import LoginPage from './pages/LoginPage';
import OrdersPage, { OrderDetailPage } from './pages/OrdersPage';
import PricesPage from './pages/PricesPage';
import ProductPage from './pages/ProductPage';
import WarehousesPage from './pages/WarehousesPage';
import UploadSheetPage from './pages/UploadSheetPage';
import YardRequestsPage from './pages/YardRequestsPage';

function PrivateRoute({ children }) {
  const { isAuthenticated } = useAuth();
  return isAuthenticated ? children : <Navigate to="/login" replace />;
}

/**
 * Guests land on the explore page; logged-in farmers on their farm,
 * everyone else on the catalog.
 */
function Home() {
  const { auth, isAuthenticated } = useAuth();
  if (!isAuthenticated) return <GuestHomePage />;
  return <Navigate to={isFarmSide(auth?.role) ? '/farm' : '/shop'} replace />;
}

export default function App() {
  return (
    <Routes>
      <Route path="/login" element={<LoginPage />} />
      <Route element={<AppLayout />}>
        {/* Browsing is open to everyone — login starts where action starts. */}
        <Route path="/" element={<Home />} />
        <Route path="/shop" element={<CatalogPage />} />
        <Route path="/shop/:id" element={<ProductPage />} />
        <Route path="/cart" element={<CartPage />} />
        <Route path="/prices" element={<PricesPage />} />
        <Route path="/warehouses" element={<WarehousesPage />} />
        <Route path="/explore/farmer" element={<ExploreFarmerPage />} />
        <Route path="/explore/yard" element={<ExploreYardPage />} />
        {/* Actions need an account. */}
        <Route path="/orders" element={<PrivateRoute><OrdersPage /></PrivateRoute>} />
        <Route path="/orders/:id" element={<PrivateRoute><OrderDetailPage /></PrivateRoute>} />
        <Route path="/farm" element={<PrivateRoute><FarmPage /></PrivateRoute>} />
        <Route path="/yard-requests" element={<PrivateRoute><YardRequestsPage /></PrivateRoute>} />
        <Route path="/upload" element={<PrivateRoute><UploadSheetPage /></PrivateRoute>} />
      </Route>
      <Route path="*" element={<Navigate to="/" replace />} />
    </Routes>
  );
}
