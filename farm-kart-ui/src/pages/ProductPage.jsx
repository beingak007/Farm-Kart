import { Link, useNavigate, useParams } from 'react-router-dom';
import QueryState from '../components/QueryState';
import { money } from '../queries/format';
import { useProduct } from '../queries/farmkart';
import { useCart } from '../queries/useCart';

export default function ProductPage() {
  const { id } = useParams();
  const product = useProduct(id);
  const cart = useCart();
  const navigate = useNavigate();

  return (
    <main className="shop-main">
      <Link to="/shop">← All products</Link>
      <QueryState query={product}>
        {(p) => {
          const min = Number(p.minOrderQuantity);
          const stock = Number(p.stockQuantity);
          const addToCart = (e) => {
            e.preventDefault();
            cart.add(p, Number(new FormData(e.target).get('quantity')));
            navigate('/cart');
          };
          return (
            <article className="panel product-detail">
              {p.images?.[0]
                ? <img src={p.images[0]} alt={p.title} />
                : <div className="no-image">🥬</div>}
              <div>
                <h1>{p.title}</h1>
                {p.organic && <span className="tag">Organic</span>}
                <p className="price">{money(p.price)} / {p.unit}</p>
                <p>{p.description}</p>
                {p.harvestDate && <p className="muted">Harvested {p.harvestDate}</p>}
                {p.storageInstructions && <p className="muted">Storage: {p.storageInstructions}</p>}
                {stock < min ? (
                  <p className="error-banner">Out of stock</p>
                ) : (
                  <form className="inline-form" onSubmit={addToCart}>
                    <label>
                      Quantity ({p.unit})
                      <input name="quantity" type="number" step="0.001" min={min} max={stock} defaultValue={min} required />
                    </label>
                    <button type="submit" className="btn-primary">Add to cart</button>
                  </form>
                )}
                <p className="muted">Minimum {min}, {stock} available</p>
              </div>
            </article>
          );
        }}
      </QueryState>
    </main>
  );
}
