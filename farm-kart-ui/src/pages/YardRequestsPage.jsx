import { useState } from 'react';
import { isAdmin, isYardSide } from '../auth/roles';
import QueryState from '../components/QueryState';
import MetaView from '../components/MetaView';
import { useAuth } from '../context/AuthContext';
import {
  useAcceptYardRequest,
  useCancelYardRequest,
  useCompleteYardRequest,
  useCreateYardRequest,
  useMyYardRequests,
  useRejectYardRequest,
  useViewMetadata,
  useYardInbox,
} from '../queries/framework';

const STATUSES = ['PENDING', 'ACCEPTED', 'REJECTED', 'CANCELLED', 'COMPLETED'];

/**
 * Used when the framework metadata is unreachable: same shape the backend
 * seeds for yard_request_list, so the grid still renders.
 */
const FALLBACK_VIEW = {
  viewType: 'GRID',
  hideHeaders: false,
  columns: [
    { fieldName: 'materialName', displayLabel: 'Material', dataType: 'STRING', visible: true, sortOrder: 1 },
    { fieldName: 'quantity', displayLabel: 'Quantity', dataType: 'DECIMAL', visible: true, sortOrder: 2 },
    { fieldName: 'unit', displayLabel: 'Unit', dataType: 'STRING', visible: true, sortOrder: 3 },
    { fieldName: 'expectedPrice', displayLabel: 'Expected Price', dataType: 'DECIMAL', visible: true, sortOrder: 4 },
    { fieldName: 'yardName', displayLabel: 'Yard', dataType: 'STRING', visible: true, sortOrder: 5 },
    { fieldName: 'status', displayLabel: 'Status', dataType: 'STRING', visible: true, sortOrder: 6 },
    { fieldName: 'requestedAt', displayLabel: 'Requested', dataType: 'DATETIME', visible: true, sortOrder: 7 },
  ],
};

export default function YardRequestsPage() {
  const { auth } = useAuth();
  const role = auth?.role ?? '';
  const yardSide = isYardSide(role) || isAdmin(role);
  const metadata = useViewMetadata('yard_request', 'yard_request_list');
  const view = metadata.data ?? FALLBACK_VIEW;

  return yardSide
    ? <YardInbox view={view} />
    : <FarmerRequests view={view} />;
}

// ── Farmer side: offer produce, track my requests ──────────────────────────

function FarmerRequests({ view }) {
  const [page, setPage] = useState(0);
  const requests = useMyYardRequests(page);
  const create = useCreateYardRequest();
  const cancel = useCancelYardRequest();
  const complete = useCompleteYardRequest();

  const submit = (e) => {
    e.preventDefault();
    const form = new FormData(e.target);
    create.mutate(Object.fromEntries(form), { onSuccess: () => e.target.reset() });
  };

  return (
    <main className="shop-main">
      <h1>Yard requests</h1>
      <p className="muted">
        Offer your material to a yard at your price. Take it there only after the yard accepts.
      </p>

      <form className="filters" onSubmit={submit}>
        <input name="materialName" required maxLength={255} placeholder="Material (e.g. Onion)" aria-label="Material" />
        <input name="quantity" required type="number" min="0.001" step="any" placeholder="Quantity" aria-label="Quantity" />
        <input name="unit" required maxLength={30} placeholder="Unit (kg)" aria-label="Unit" />
        <input name="expectedPrice" required type="number" min="0.01" step="any" placeholder="Price / unit ₹" aria-label="Expected price" />
        <input name="yardName" required maxLength={255} placeholder="Yard name" aria-label="Yard" />
        <input name="note" maxLength={500} placeholder="Note (optional)" aria-label="Note" />
        <button type="submit" className="btn-primary" disabled={create.isPending}>
          {create.isPending ? 'Sending…' : 'Send request'}
        </button>
      </form>
      {create.isError && <div className="error-banner" role="alert">{create.error.message}</div>}

      <QueryState query={requests}>
        {(data) => (
          <>
            <MetaView
              metadata={view}
              rows={data.content}
              actions={(row) => (
                <>
                  {row.status === 'PENDING' && (
                    <button type="button" className="btn-ghost" disabled={cancel.isPending}
                            onClick={() => cancel.mutate(row.id)}>Cancel</button>
                  )}
                  {row.status === 'ACCEPTED' && (
                    <button type="button" className="btn-primary" disabled={complete.isPending}
                            onClick={() => complete.mutate(row.id)}>Delivered</button>
                  )}
                </>
              )}
            />
            <Pager page={page} totalPages={data.totalPages ?? data.page?.totalPages} onPage={setPage} />
          </>
        )}
      </QueryState>
      {(cancel.isError || complete.isError) && (
        <div className="error-banner" role="alert">{(cancel.error ?? complete.error).message}</div>
      )}
    </main>
  );
}

// ── Yard side: what farmers have published; accept before they deliver ──────

function YardInbox({ view }) {
  const [page, setPage] = useState(0);
  const [status, setStatus] = useState('PENDING');
  const inbox = useYardInbox({ status: status || undefined, page, size: 10 });
  const accept = useAcceptYardRequest();
  const reject = useRejectYardRequest();

  return (
    <main className="shop-main">
      <h1>Farmer offers</h1>
      <p className="muted">
        Everything farmers have published for your yard. Accepting tells the farmer to bring the material.
      </p>

      <div className="filters">
        <select aria-label="Status" value={status}
                onChange={(e) => { setStatus(e.target.value); setPage(0); }}>
          <option value="">All statuses</option>
          {STATUSES.map((s) => <option key={s} value={s}>{s}</option>)}
        </select>
      </div>

      <QueryState query={inbox}>
        {(data) => (
          <>
            <MetaView
              metadata={view}
              rows={data.content}
              actions={(row) => row.status === 'PENDING' && (
                <>
                  <button type="button" className="btn-primary" disabled={accept.isPending}
                          onClick={() => accept.mutate({ id: row.id, note: null })}>Accept</button>
                  <button type="button" className="btn-ghost" disabled={reject.isPending}
                          onClick={() => reject.mutate({ id: row.id, note: null })}>Reject</button>
                </>
              )}
            />
            <Pager page={page} totalPages={data.totalPages ?? data.page?.totalPages} onPage={setPage} />
          </>
        )}
      </QueryState>
      {(accept.isError || reject.isError) && (
        <div className="error-banner" role="alert">{(accept.error ?? reject.error).message}</div>
      )}
    </main>
  );
}

function Pager({ page, totalPages = 1, onPage }) {
  if (totalPages <= 1) return null;
  return (
    <div className="pager">
      <button type="button" className="btn-ghost" disabled={page === 0} onClick={() => onPage(page - 1)}>← Previous</button>
      <span>Page {page + 1} of {totalPages}</span>
      <button type="button" className="btn-ghost" disabled={page + 1 >= totalPages} onClick={() => onPage(page + 1)}>Next →</button>
    </div>
  );
}
