import { useState } from 'react';
import { money } from '../queries/format';
import { useMandiPrices } from '../queries/farmkart';

/** Live mandi rates so a farmer can set a fair price without travelling to the market. */
export default function PricesPage() {
  const [search, setSearch] = useState(null);
  const prices = useMandiPrices(search);

  const submit = (e) => {
    e.preventDefault();
    setSearch(Object.fromEntries(new FormData(e.target)));
  };

  return (
    <main className="shop-main">
      <h1>Mandi prices</h1>
      <p className="muted">Check today's mandi rate before pricing your produce — no trip to the market needed.</p>
      <form className="inline-form" onSubmit={submit}>
        <label>Crop<input name="cropName" placeholder="Wheat" required /></label>
        <label>State<input name="state" placeholder="Maharashtra" required /></label>
        <button type="submit" className="btn-primary">Check rates</button>
      </form>

      {search && (
        <>
          {prices.isPending && <p className="muted" role="status">Loading…</p>}
          {prices.isError && (
            <div className="error-banner" role="alert">
              {prices.error.message}{' '}
              <button type="button" className="btn-ghost" onClick={() => prices.refetch()}>Retry</button>
            </div>
          )}
          {prices.data?.length === 0 && (
            <p className="empty-state">No rates found for {search.cropName} in {search.state}.</p>
          )}
          {prices.data?.length > 0 && (
            <table className="upload-table">
              <thead>
                <tr><th>Mandi</th><th>District</th><th>Price / quintal</th><th>Min–Max</th><th>Date</th><th>Source</th></tr>
              </thead>
              <tbody>
                {prices.data.map((p) => (
                  <tr key={p.id}>
                    <td>{p.mandiName}</td>
                    <td>{p.district}</td>
                    <td><strong>{money(p.pricePerQuintal)}</strong></td>
                    <td>{money(p.minPrice)} – {money(p.maxPrice)}</td>
                    <td>{p.priceDate}</td>
                    <td>{p.source}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          )}
        </>
      )}
    </main>
  );
}
