import { money } from '../queries/format';

/**
 * Metadata-driven collection renderer: the framework's view metadata
 * (fk_views + fk_view_fields) decides WHAT this shows — a table (GRID) or
 * Airbnb-style cards (CARD) — so an admin can reshape screens from the
 * database without a UI release.
 *
 * Props:
 *  - metadata: GridViewMetadataDTO from /framework/models/{m}/views/{v}/grid
 *  - rows:     array of records whose keys match the metadata field names
 *  - rowKey:   (row) => stable key (default row.id)
 *  - actions:  optional (row) => node, rendered as a last column / card footer
 *  - cardWrapper: optional (row, card) => node, e.g. to wrap cards in a <Link>
 */
export default function MetaView({ metadata, rows, rowKey = (r) => r.id, actions, cardWrapper }) {
  if (!metadata || !rows) return null;
  const columns = [...(metadata.columns ?? [])]
    .filter((c) => c.visible)
    .sort((a, b) => a.sortOrder - b.sortOrder);

  return metadata.viewType === 'CARD'
    ? <CardCollection metadata={metadata} columns={columns} rows={rows} rowKey={rowKey} actions={actions} cardWrapper={cardWrapper} />
    : <GridTable metadata={metadata} columns={columns} rows={rows} rowKey={rowKey} actions={actions} />;
}

function GridTable({ metadata, columns, rows, rowKey, actions }) {
  if (rows.length === 0) return <p className="empty-state">Nothing here yet.</p>;
  return (
    <div className="meta-table-wrap">
      <table className="meta-table">
        {!metadata.hideHeaders && (
          <thead>
            <tr>
              {columns.map((c) => <th key={c.fieldName}>{c.displayLabel}</th>)}
              {actions && <th aria-label="Actions" />}
            </tr>
          </thead>
        )}
        <tbody>
          {rows.map((row) => (
            <tr key={rowKey(row)}>
              {columns.map((c) => (
                <td key={c.fieldName}>{formatValue(row[c.fieldName], c)}</td>
              ))}
              {actions && <td className="meta-actions">{actions(row)}</td>}
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}

function CardCollection({ metadata, columns, rows, rowKey, actions, cardWrapper }) {
  if (rows.length === 0) return <p className="empty-state">Nothing here yet.</p>;
  const slot = (name) => columns.find((c) => c.cardSlot === name);
  const slots = {
    image: slot('IMAGE'), title: slot('TITLE'), subtitle: slot('SUBTITLE'),
    price: slot('PRICE'), badge: slot('BADGE'), rating: slot('RATING'),
    description: slot('DESCRIPTION'), meta: slot('META'),
  };
  const style = { '--card-columns': metadata.cardColumns || 3 };

  return (
    <div className="product-grid meta-cards" style={style}>
      {rows.map((row) => {
        const card = <MetaCard key={rowKey(row)} row={row} slots={slots} actions={actions} />;
        return cardWrapper ? cardWrapper(row, card) : card;
      })}
    </div>
  );
}

function MetaCard({ row, slots, actions }) {
  const cover = slots.image && firstImage(row[slots.image.fieldName]);
  const badgeValue = slots.badge && row[slots.badge.fieldName];
  return (
    <article className="product-card">
      {slots.image && (cover
        ? <img src={cover} alt="" loading="lazy" />
        : <div className="no-image">🥬</div>)}
      <div className="card-body">
        {slots.title && <strong>{row[slots.title.fieldName]}</strong>}
        {slots.subtitle && <span className="meta-subtitle">{row[slots.subtitle.fieldName]}</span>}
        {slots.price && (
          <span>
            {money(row[slots.price.fieldName])}
            {slots.subtitle ? ` / ${row[slots.subtitle.fieldName]}` : ''}
          </span>
        )}
        {badgeTruthy(badgeValue) && <span className="tag">{badgeLabel(badgeValue, slots.badge)}</span>}
        {slots.description && <p className="meta-description">{row[slots.description.fieldName]}</p>}
        {slots.meta && <small className="meta-footer">{formatValue(row[slots.meta.fieldName], slots.meta)}</small>}
        {actions && <div className="meta-actions">{actions(row)}</div>}
      </div>
    </article>
  );
}

function formatValue(value, column) {
  if (value === null || value === undefined || value === '') return '—';
  switch (column.dataType) {
    case 'DECIMAL':
      return Number(value).toLocaleString('en-IN', { maximumFractionDigits: 2 });
    case 'DATE':
    case 'DATETIME':
      return new Date(value).toLocaleString('en-IN', { dateStyle: 'medium', timeStyle: 'short' });
    case 'BOOLEAN':
      return value ? '✓' : '—';
    case 'IMAGE': {
      const src = firstImage(value);
      return src ? <img className="meta-thumb" src={src} alt="" loading="lazy" /> : '—';
    }
    default:
      return String(value);
  }
}

const firstImage = (value) => (Array.isArray(value) ? value[0] : value) || null;
const badgeTruthy = (value) => value === true || (typeof value === 'string' && value.length > 0);
const badgeLabel = (value, column) => (value === true ? column.displayLabel : String(value));
