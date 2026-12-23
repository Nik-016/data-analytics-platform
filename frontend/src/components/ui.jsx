// Small reusable UI primitives shared across pages.
export function Card({ title, sub, action, children, className = '', flush = false }) {
  return (
    <div className={`card ${flush ? 'flush' : ''} ${className}`}>
      {(title || action) && (
        <div className="card-head">
          <div>
            {title && <h2>{title}</h2>}
            {sub && <div className="sub">{sub}</div>}
          </div>
          {action}
        </div>
      )}
      {children}
    </div>
  )
}

export function Stat({ label, value, delta, variant = 'accent' }) {
  return (
    <div className={`stat ${variant}`}>
      <div className="label">{label}</div>
      <div className="value">{value}</div>
      {delta && <div className="delta muted">{delta}</div>}
    </div>
  )
}

export function Badge({ status, children, className = '' }) {
  const cls = status ? `badge ${status}` : 'badge neutral'
  return <span className={`${cls} ${className}`}>{children || status}</span>
}

export function Spinner({ lg }) {
  return <div className={`spinner ${lg ? 'lg' : ''}`} />
}

export function Empty({ icon = '📭', text, action }) {
  return (
    <div className="empty">
      <div className="ico">{icon}</div>
      <div>{text}</div>
      {action && <div style={{ marginTop: 10 }}>{action}</div>}
    </div>
  )
}

export function Alert({ kind = 'info', children }) {
  return <div className={`alert ${kind}`}>{children}</div>
}

// Map a job status to a progress step index for the tracking page.
export const ANALYTICS_STEPS = [
  { key: 'QUEUED', label: 'Queued' },
  { key: 'PROCESSING', label: 'Exporting' },
  { key: 'COMPLETED', label: 'Completed' },
]
