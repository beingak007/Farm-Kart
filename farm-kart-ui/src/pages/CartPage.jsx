import { useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { useAuth } from '../context/AuthContext';
import { money } from '../queries/format';
import { useCreateOrder, useProductsById } from '../queries/farmkart';
import { useCart } from '../queries/useCart';
import { useStored } from '../queries/useStored';

export default function CartPage() {
  const { auth, isAuthenticated } = useAuth();
  const cart = useCart();
  // A cart fills without login; ordering is where login starts.
  const [, setOrderIds] = useStored(`farmkart_orders_${auth?.userId ?? 'guest'}`, []);
  const [address, setAddress] = useState('');
  const createOrder = useCreateOrder();
  const navigate = useNavigate();
  const products = useProductsById(cart.items.map((i) => i.productId));

  const lines = cart.items.map((item, n) => ({ ...item, query: products[n], product: products[n].data }));
  // The backend takes one seller per order.
  const bySeller = Object.entries(Object.groupBy?.(lines, (l) => l.sellerId) ?? lines.reduce(
    (groups, l) => ({ ...groups, [l.sellerId]: [...(groups[l.sellerId] ?? []), l] }), {}));

  const placeOrder = (sellerId, group) => {
    if (!isAuthenticated) return navigate('/login');
    return createOrder.mutate(
      {
        buyerId: auth.userId,
        sellerId: Number(sellerId),
        shippingAddress: address.trim(),
        currency: 'INR',
        cartItems: group.map((l) => ({ productId: l.productId, quantity: l.quantity, unitPrice: l.product.price })),
      },
      {
        onSuccess: (order) => {
          cart.remove(...group.map((l) => l.productId));
          setOrderIds((ids) => [order.id, ...ids]);
          navigate(`/orders/${order.id}`);
        },
      }
    );
  };

  if (cart.items.length === 0) {
    return (
      <main className="shop-main">
        <h1>Your cart</h1>
        <p className="empty-state">Your cart is empty. <Link to="/shop">Browse products</Link></p>
      </main>
    );
  }

  return (
    <main className="shop-main">
      <h1>Your cart</h1>
      <label className="field">
        Delivery address
        <textarea rows="3" value={address} onChange={(e) => setAddress(e.target.value)} />
      </label>
      {createOrder.isError && <div className="error-banner" role="alert">{createOrder.error.message}</div>}

      {bySeller.map(([sellerId, group]) => {
        const ready = group.every((l) => l.product);
        const total = group.reduce((sum, l) => sum + l.quantity * Number(l.product?.price ?? 0), 0);
        return (
          <section key={sellerId} className="panel">
            <h2>Farm #{sellerId}</h2>
            {group.map((l) => (
              <div key={l.productId} className="line">
                <span>
                  {l.product?.title ?? (l.query.isError ? `Product #${l.productId}: ${l.query.error.message}` : 'Loading…')}
                </span>
                <span>{l.quantity} {l.product?.unit}</span>
                <span>{l.product && money(l.quantity * Number(l.product.price))}</span>
                <button type="button" className="btn-ghost" onClick={() => cart.remove(l.productId)}>Remove</button>
              </div>
            ))}
            <div className="line total">
              <strong>Total {ready ? money(total) : '…'}</strong>
              <button
                type="button"
                className="btn-primary"
                disabled={isAuthenticated && (!ready || !address.trim() || createOrder.isPending)}
                onClick={() => placeOrder(sellerId, group)}
              >
                {!isAuthenticated ? 'Login to order' : createOrder.isPending ? 'Placing…' : 'Place order'}
              </button>
            </div>
          </section>
        );
      })}
    </main>
  );
}
