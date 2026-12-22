import { Link, useNavigate, useParams } from 'react-router-dom';
import QueryState from '../components/QueryState';
import { useAuth } from '../context/AuthContext';
import { money } from '../queries/format';
import { useCancelOrder, useOrder, useOrdersById } from '../queries/farmkart';
import { useStored } from '../queries/useStored';

export default function OrdersPage() {
  const { auth } = useAuth();
  const [ids] = useStored(`farmkart_orders_${auth.userId}`, []);
  const orders = useOrdersById(ids);
  const navigate = useNavigate();

  const find = (e) => {
    e.preventDefault();
    navigate(`/orders/${new FormData(e.target).get('id')}`);
  };

  return (
    <main className="shop-main">
      <h1>Orders</h1>
      <form className="inline-form" onSubmit={find}>
        <label>Order number<input name="id" type="number" min="1" required /></label>
        <button type="submit" className="btn-primary">Track</button>
      </form>
      <p className="muted">This list shows orders placed from this browser.</p>
      {ids.length === 0 && <p className="empty-state">No orders yet.</p>}
      {ids.map((id, n) => (
        <Link key={id} to={`/orders/${id}`} className="panel line">
          <strong>Order #{id}</strong>
          <span>{orders[n].data?.status ?? (orders[n].isError ? orders[n].error.message : 'Loading…')}</span>
          <span>{orders[n].data && money(orders[n].data.totalAmount)}</span>
        </Link>
      ))}
    </main>
  );
}

const STEPS = ['PLACED', 'CONFIRMED', 'PACKED', 'SHIPPED', 'DELIVERED'];

export function OrderDetailPage() {
  const { id } = useParams();
  const order = useOrder(id);
  const cancel = useCancelOrder();

  return (
    <main className="shop-main">
      <Link to="/orders">← All orders</Link>
      <QueryState query={order}>
        {(o) => (
          <section className="panel">
            <h1>Order #{o.id}</h1>
            <p>Status: <strong>{o.status}</strong> · Payment: {o.paymentStatus}</p>
            {STEPS.includes(o.status) && (
              <ol className="steps">
                {STEPS.map((step, n) => (
                  <li key={step} className={n <= STEPS.indexOf(o.status) ? 'done' : ''}>{step.toLowerCase()}</li>
                ))}
              </ol>
            )}
            <p className="muted">Deliver to: {o.shippingAddress}</p>
            {o.items.map((i) => (
              <div key={i.productId} className="line">
                <Link to={`/shop/${i.productId}`}>Product #{i.productId}</Link>
                <span>{i.quantity} × {money(i.unitPrice)}</span>
                <span>{money(i.subtotal)}</span>
              </div>
            ))}
            <p className="price">Total {money(o.totalAmount)}</p>
            {cancel.isError && <div className="error-banner" role="alert">{cancel.error.message}</div>}
            {!['DELIVERED', 'CANCELLED', 'RETURNED'].includes(o.status) && (
              <button
                type="button"
                className="btn-ghost"
                disabled={cancel.isPending}
                onClick={() => window.confirm(`Cancel order #${o.id}?`) && cancel.mutate(o.id)}
              >
                {cancel.isPending ? 'Cancelling…' : 'Cancel order'}
              </button>
            )}
          </section>
        )}
      </QueryState>
    </main>
  );
}
