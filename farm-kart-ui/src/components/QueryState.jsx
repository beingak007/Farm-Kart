/** Loading and error states shared by the data screens. */
export default function QueryState({ query, children }) {
  if (query.isPending) return <p className="muted" role="status">Loading…</p>;
  if (query.isError && !query.data) {
    return (
      <div className="error-banner" role="alert">
        {query.error.message}{' '}
        <button type="button" className="btn-ghost" onClick={() => query.refetch()}>Retry</button>
      </div>
    );
  }
  return children(query.data);
}
