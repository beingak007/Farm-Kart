import { useState } from 'react';
import { Link } from 'react-router-dom';
import { useAuth } from '../context/AuthContext';
import { money } from '../queries/format';
import {
  useBookWarehouse,
  useNearbyWarehouses,
  useSmartBookWarehouse,
  useWarehouseDetail,
} from '../queries/farmkart';
import { useStored } from '../queries/useStored';

const today = () => new Date().toISOString().slice(0, 10);
const inDays = (n) => new Date(Date.now() + n * 86_400_000).toISOString().slice(0, 10);

/**
 * Nearby storage for farmers: search within a radius, compare rent,
 * then book a specific warehouse or auto-book the nearest one.
 */
export default function WarehousesPage() {
  // Warehouse details are open to everyone (store-locations style); only booking needs login.
  const { auth, isAuthenticated } = useAuth();
  const [farmerId, setFarmerId] = useStored(`farmkart_farmer_${auth?.userId ?? 'guest'}`, auth?.userId ?? '');
  const [search, setSearch] = useState(null); // params of the submitted search
  const [geoError, setGeoError] = useState('');
  const nearby = useNearbyWarehouses(search);
  const smartBook = useSmartBookWarehouse();

  const useMyLocation = (e) => {
    const form = e.target.form;
    setGeoError('');
    if (!navigator.geolocation) return setGeoError('This browser has no location support — type the coordinates.');
    navigator.geolocation.getCurrentPosition(
      ({ coords }) => {
        form.elements.lat.value = coords.latitude.toFixed(6);
        form.elements.lng.value = coords.longitude.toFixed(6);
      },
      () => setGeoError('Location permission was refused — type the coordinates, or allow location and try again.')
    );
  };

  const submit = (e) => {
    e.preventDefault();
    const data = Object.fromEntries(new FormData(e.target));
    if (data.farmerId) setFarmerId(Number(data.farmerId));
    setSearch({
      lat: data.lat, lng: data.lng, tons: data.tons, radiusKm: data.radiusKm,
      startDate: data.startDate, endDate: data.endDate,
      // not sent to /nearby, but needed for booking
      cropName: data.cropName, farmerContact: data.farmerContact,
    });
  };

  const autoBook = () =>
    smartBook.mutate({
      farmerId: Number(farmerId),
      farmerContact: search.farmerContact,
      cropName: search.cropName,
      quantityTons: Number(search.tons),
      startDate: search.startDate,
      endDate: search.endDate,
      pickupLatitude: Number(search.lat),
      pickupLongitude: Number(search.lng),
      radiusKm: Number(search.radiusKm),
      currency: 'INR',
    });

  return (
    <main className="shop-main">
      <h1>Warehouses near you</h1>
      <p className="muted">
        Store your harvest in a nearby registered warehouse instead of selling the same day at the mandi —
        rent is shown before you book.
      </p>

      <form className="panel form-grid" onSubmit={submit}>
        <label className="field">Crop<input name="cropName" placeholder="Wheat, onion…" required /></label>
        <label className="field">Quantity (tons)<input name="tons" type="number" step="0.1" min="0.1" defaultValue="1" required /></label>
        <label className="field">From<input name="startDate" type="date" defaultValue={today()} required /></label>
        <label className="field">To<input name="endDate" type="date" defaultValue={inDays(30)} required /></label>
        <label className="field">Latitude<input name="lat" type="number" step="any" min="-90" max="90" required /></label>
        <label className="field">Longitude<input name="lng" type="number" step="any" min="-180" max="180" required /></label>
        <label className="field">Search radius (km)<input name="radiusKm" type="number" min="1" defaultValue="100" required /></label>
        {/* booking-only fields; guests browse details without them */}
        {isAuthenticated && (
          <>
            <label className="field">Farmer ID<input name="farmerId" type="number" min="1" defaultValue={farmerId} required /></label>
            <label className="field">Contact mobile<input name="farmerContact" type="tel" pattern="[0-9]{10}" title="10 digits" required /></label>
          </>
        )}
        <div className="inline-form">
          <button type="button" className="btn-ghost" onClick={useMyLocation}>📍 Use my location</button>
          <button type="submit" className="btn-primary">Find warehouses</button>
        </div>
        {geoError && <div className="error-banner" role="alert">{geoError}</div>}
      </form>

      {search && (
        <>
          <div className="line">
            <h2>Nearest first</h2>
            {isAuthenticated ? (
              <button type="button" className="btn-primary" disabled={smartBook.isPending} onClick={autoBook}>
                {smartBook.isPending ? 'Booking…' : '⚡ Auto-book nearest'}
              </button>
            ) : (
              <Link to="/login" className="btn-primary">Login to book</Link>
            )}
          </div>
          {smartBook.isError && <div className="error-banner" role="alert">{smartBook.error.message}</div>}
          {smartBook.isSuccess && (
            <div className="success-banner">
              Booked <strong>{smartBook.data.warehouseName}</strong> ({smartBook.data.distanceKm.toFixed(1)} km away) —
              booking #{smartBook.data.bookingId}, rent {money(smartBook.data.totalRent)}, status {smartBook.data.status}.
            </div>
          )}

          {nearby.isPending && <p className="muted" role="status">Searching…</p>}
          {nearby.isError && (
            <div className="error-banner" role="alert">
              {nearby.error.message}{' '}
              <button type="button" className="btn-ghost" onClick={() => nearby.refetch()}>Retry</button>
            </div>
          )}
          {nearby.data?.length === 0 && (
            <p className="empty-state">No warehouse has space in this radius — widen the radius or change dates.</p>
          )}
          {nearby.data?.map((w) => (
            <WarehouseCard key={w.id} warehouse={w} search={search} farmerId={farmerId} />
          ))}
        </>
      )}
    </main>
  );
}

function WarehouseCard({ warehouse: w, search, farmerId }) {
  const { isAuthenticated } = useAuth();
  const [open, setOpen] = useState(false);
  const detail = useWarehouseDetail(open ? w.id : null);
  const book = useBookWarehouse();

  const rent = () =>
    book.mutate({
      warehouseId: w.id,
      farmerId: Number(farmerId),
      cropName: search.cropName,
      quantityTons: Number(search.tons),
      startDate: search.startDate,
      endDate: search.endDate,
    });

  return (
    <section className="panel">
      <div className="line">
        <div>
          <strong>{w.name}</strong> · {w.distanceKm.toFixed(1)} km
          {w.coldStorage && <span className="tag"> ❄ Cold storage</span>}
          <p className="muted">{w.address} — {w.district}, {w.state} {w.pincode}</p>
        </div>
        <div className="wh-rent">
          <strong>{money(w.estimatedRent)}</strong>
          <span className="muted">{money(w.pricePerTonPerDay)}/ton/day · {w.availableCapacityTons} t free</span>
        </div>
      </div>
      <div className="line">
        <button type="button" className="btn-ghost" onClick={() => setOpen(!open)}>
          {open ? 'Hide details' : 'Photos & ratings'}
        </button>
        {book.isSuccess
          ? <span className="tag">Booked — booking #{book.data}</span>
          : isAuthenticated ? (
            <button type="button" className="btn-primary" disabled={book.isPending} onClick={rent}>
              {book.isPending ? 'Booking…' : `Rent for ${money(w.estimatedRent)}`}
            </button>
          ) : (
            <Link to="/login" className="btn-primary">Login to rent</Link>
          )}
      </div>
      {book.isError && <div className="error-banner" role="alert">{book.error.message}</div>}

      {open && detail.isPending && <p className="muted" role="status">Loading…</p>}
      {open && detail.isError && <p className="muted">Could not load details: {detail.error.message}</p>}
      {open && detail.data && (
        <div className="wh-detail">
          <p>★ {detail.data.averageRating.toFixed(1)} ({detail.data.ratingCount} ratings)</p>
          <div className="wh-photos">
            {detail.data.photos.map((photo) => (
              <img key={photo.id ?? photo.url} src={photo.url} alt={photo.caption ?? w.name} loading="lazy" />
            ))}
          </div>
          {detail.data.comments.map((c) => (
            <p key={c.id ?? c.body} className="muted">“{c.body}”</p>
          ))}
          {detail.data.photos.length + detail.data.comments.length === 0 && (
            <p className="muted">No photos or reviews yet.</p>
          )}
        </div>
      )}
    </section>
  );
}
