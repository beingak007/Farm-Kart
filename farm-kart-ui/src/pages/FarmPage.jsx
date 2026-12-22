import { Link } from 'react-router-dom';
import { useAuth } from '../context/AuthContext';
import { useCategories, useCreateProduct, useOnboardVendor, useVendor } from '../queries/farmkart';
import { useStored } from '../queries/useStored';

const values = (form) => Object.fromEntries(new FormData(form));

function Field({ label, as: Tag = 'input', ...props }) {
  return (
    <label className="field">
      {label}
      <Tag {...props} />
    </label>
  );
}

export default function FarmPage() {
  const { auth } = useAuth();
  const [vendorId, setVendorId] = useStored(`farmkart_vendor_${auth.userId}`, null);

  return (
    <main className="shop-main">
      <h1>My farm</h1>
      {vendorId
        ? <Farm vendorId={vendorId} onForget={() => setVendorId(null)} />
        : <Onboarding userId={auth.userId} onDone={setVendorId} />}
    </main>
  );
}

function Onboarding({ userId, onDone }) {
  const onboard = useOnboardVendor();

  const submit = (e) => {
    e.preventDefault();
    onboard.mutate({ ...values(e.target), userId }, { onSuccess: (vendor) => onDone(vendor.id) });
  };

  return (
    <>
      <form className="panel form-grid" onSubmit={submit}>
        <h2>Register your farm</h2>
        <Field label="Farm name" name="farmName" required />
        <Field label="Address" name="address" />
        <Field label="State" name="state" />
        <Field label="District" name="district" />
        <Field label="Pincode" name="pincode" inputMode="numeric" pattern="[0-9]{6}" title="6 digits" />
        <Field label="Bank account" name="bankAccount" inputMode="numeric" autoComplete="off" />
        <Field label="IFSC" name="ifsc" pattern="[A-Z]{4}0[A-Z0-9]{6}" title="For example SBIN0001234" />
        <Field label="KYC document link (optional)" name="kycDocumentUrl" type="url" />
        {onboard.isError && <div className="error-banner" role="alert">{onboard.error.message}</div>}
        <button type="submit" className="btn-primary" disabled={onboard.isPending}>
          {onboard.isPending ? 'Submitting…' : 'Submit for approval'}
        </button>
      </form>
      <form className="inline-form" onSubmit={(e) => { e.preventDefault(); onDone(Number(values(e.target).id)); }}>
        <label>Already registered? Farm ID<input name="id" type="number" min="1" required /></label>
        <button type="submit" className="btn-ghost">Use this farm</button>
      </form>
    </>
  );
}

function Farm({ vendorId, onForget }) {
  const vendor = useVendor(vendorId);
  const categories = useCategories();
  const create = useCreateProduct();

  const submit = (e) => {
    e.preventDefault();
    const form = e.target;
    const data = values(form);
    create.mutate(
      {
        ...data,
        vendorId,
        categoryId: Number(data.categoryId),
        price: Number(data.price),
        stockQuantity: Number(data.stockQuantity),
        minOrderQuantity: Number(data.minOrderQuantity),
        images: data.images ? [data.images] : [],
        organic: data.organic === 'on',
        harvestDate: data.harvestDate || null,
      },
      { onSuccess: () => form.reset() }
    );
  };

  return (
    <>
      <section className="panel">
        <h2>{vendor.data?.farmName ?? `Farm #${vendorId}`}</h2>
        {vendor.data && <p>Farm #{vendorId} · Approval: <strong>{vendor.data.status}</strong></p>}
        {vendor.isError && <p className="muted">Could not load farm details: {vendor.error.message}</p>}
        <button type="button" className="btn-ghost" onClick={onForget}>Use a different farm</button>
      </section>

      <form className="panel form-grid" onSubmit={submit}>
        <h2>Add a product</h2>
        <Field label="Title" name="title" required />
        {categories.data?.length ? (
          <label className="field">
            Category
            <select name="categoryId" required defaultValue="">
              <option value="" disabled>Choose…</option>
              {categories.data.map((c) => <option key={c.id} value={c.id}>{c.name}</option>)}
            </select>
          </label>
        ) : (
          <Field label="Category ID" name="categoryId" type="number" min="1" required />
        )}
        <Field label="Price (₹)" name="price" type="number" step="0.01" min="0.01" required />
        <Field label="Unit" name="unit" placeholder="kg, dozen" required />
        <Field label="Stock" name="stockQuantity" type="number" step="0.001" min="0" required />
        <Field label="Minimum order" name="minOrderQuantity" type="number" step="0.001" min="0.001" defaultValue="1" required />
        <Field label="Harvest date" name="harvestDate" type="date" />
        <Field label="Image link" name="images" type="url" />
        <Field label="Description" name="description" as="textarea" rows="3" />
        <Field label="Storage instructions" name="storageInstructions" />
        <label className="check"><input name="organic" type="checkbox" /> Organic</label>
        {create.isError && <div className="error-banner" role="alert">{create.error.message}</div>}
        {create.isSuccess && (
          <div className="success-banner">
            Added. <Link to={`/shop/${create.data.id}`}>View {create.data.title}</Link>
          </div>
        )}
        <button type="submit" className="btn-primary" disabled={create.isPending}>
          {create.isPending ? 'Saving…' : 'Add product'}
        </button>
      </form>
    </>
  );
}
