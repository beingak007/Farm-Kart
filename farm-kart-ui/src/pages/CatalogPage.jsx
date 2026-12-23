import { Link, useSearchParams } from 'react-router-dom';
import MetaView from '../components/MetaView';
import QueryState from '../components/QueryState';
import { money } from '../queries/format';
import { useCategories, useProducts } from '../queries/farmkart';
import { useViewMetadata } from '../queries/framework';

const FIELDS = ['q', 'category', 'min_price', 'max_price', 'organic'];

export default function CatalogPage() {
  const [params, setParams] = useSearchParams();
  const page = Number(params.get('page') ?? 0);
  const filters = Object.fromEntries(FIELDS.map((f) => [f, params.get(f) ?? '']));
  const products = useProducts({ ...filters, page, size: 12 });
  const categories = useCategories();
  // Framework metadata drives the layout (card slots, column count). If it
  // can't be fetched, the hardcoded card below keeps the shop usable.
  const viewMeta = useViewMetadata('product', 'product_list');

  const search = (e) => {
    e.preventDefault();
    const form = new FormData(e.target);
    setParams(Object.fromEntries([...form].filter(([, value]) => value !== '')));
  };
  const goTo = (next) => {
    const copy = new URLSearchParams(params);
    copy.set('page', next);
    setParams(copy);
  };

  return (
    <main className="shop-main">
      <h1>Fresh produce</h1>
      {/* key resets the inputs when the URL changes (back button, nav link) */}
      <form className="filters" onSubmit={search} key={params.toString()}>
        <input name="q" type="search" placeholder="Search products" aria-label="Search" defaultValue={filters.q} />
        <select name="category" aria-label="Category" defaultValue={filters.category} key={categories.data?.length}>
          <option value="">All categories</option>
          {categories.data?.map((c) => <option key={c.id} value={c.id}>{c.name}</option>)}
        </select>
        <input name="min_price" type="number" min="0" placeholder="Min ₹" aria-label="Minimum price" defaultValue={filters.min_price} />
        <input name="max_price" type="number" min="0" placeholder="Max ₹" aria-label="Maximum price" defaultValue={filters.max_price} />
        <label className="check">
          <input name="organic" type="checkbox" value="true" defaultChecked={filters.organic === 'true'} />
          Organic only
        </label>
        <button type="submit" className="btn-primary">Search</button>
      </form>

      <QueryState query={products}>
        {(data) => {
          const totalPages = data.totalPages ?? data.page?.totalPages ?? 1;
          if (data.content.length === 0) return <p className="empty-state">No products match these filters.</p>;
          return (
            <>
              <div aria-busy={products.isPlaceholderData}>
                {viewMeta.data ? (
                  <MetaView
                    metadata={viewMeta.data}
                    rows={data.content}
                    cardWrapper={(p, card) => (
                      <Link key={p.id} to={`/shop/${p.id}`} className="card-link">{card}</Link>
                    )}
                  />
                ) : (
                  <div className="product-grid">
                    {data.content.map((p) => (
                      <Link key={p.id} to={`/shop/${p.id}`} className="product-card">
                        {p.images?.[0]
                          ? <img src={p.images[0]} alt="" loading="lazy" />
                          : <div className="no-image">🥬</div>}
                        <div className="card-body">
                          <strong>{p.title}</strong>
                          <span>{money(p.price)} / {p.unit}</span>
                          {p.organic && <span className="tag">Organic</span>}
                        </div>
                      </Link>
                    ))}
                  </div>
                )}
              </div>
              {totalPages > 1 && (
                <div className="pager">
                  <button type="button" className="btn-ghost" disabled={page === 0} onClick={() => goTo(page - 1)}>← Previous</button>
                  <span>Page {page + 1} of {totalPages}</span>
                  <button type="button" className="btn-ghost" disabled={page + 1 >= totalPages} onClick={() => goTo(page + 1)}>Next →</button>
                </div>
              )}
            </>
          );
        }}
      </QueryState>
    </main>
  );
}
