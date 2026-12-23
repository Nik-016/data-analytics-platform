import { useEffect, useState, useCallback } from 'react'
import { useParams, Link } from 'react-router-dom'
import { BarChart, Bar, XAxis, YAxis, Tooltip, ResponsiveContainer, CartesianGrid } from 'recharts'
import { getAnalyticsJob, downloadAnalyticsOutput, PLATFORMS } from '../api/api'
import { Card, Badge, Alert, Spinner, Stat } from '../components/ui'

const PUSH_STEPS = [
  { key: 'QUEUED', label: 'Queued' },
  { key: 'VALIDATING', label: 'Validating' },
  { key: 'UPLOADING', label: 'Preparing file & SFTP' },
  { key: 'SUBMITTED', label: 'Submitted' },
  { key: 'RUNNING', label: 'Running' },
  { key: 'RETRIEVING_OUTPUT', label: 'Retrieving results' },
  { key: 'COMPLETED', label: 'Completed' },
]

// Human-friendly label for each analytics job status (shown on the badge).
const STATUS_LABELS = {
  QUEUED: 'Queued',
  VALIDATING: 'Validating',
  UPLOADING: 'Preparing analytics file / Uploading to SFTP',
  SUBMITTED: 'Submitted',
  RUNNING: 'Running',
  RETRIEVING_OUTPUT: 'Retrieving results',
  COMPLETED: 'Completed',
  FAILED: 'Failed',
}
const REPORT_STEPS = [
  { key: 'QUEUED', label: 'Queued' },
  { key: 'VALIDATING', label: 'Validating' },
  { key: 'RUNNING', label: 'Generating report' },
  { key: 'RETRIEVING_OUTPUT', label: 'Retrieving results' },
  { key: 'COMPLETED', label: 'Completed' },
]

export default function AnalyticsJobDetail() {
  const { id } = useParams()
  const [job, setJob] = useState(null)
  const [error, setError] = useState('')

  const load = useCallback(async () => {
    try {
      const j = await getAnalyticsJob(id)
      setJob(j); setError('')
    } catch (err) {
      setError(err.response?.data?.error || 'Failed to load analytics job')
    }
  }, [id])

  useEffect(() => {
    load()
    const t = setInterval(() => {
      setJob((prev) => {
        if (prev && (prev.status === 'COMPLETED' || prev.status === 'FAILED')) return prev
        load()
        return prev
      })
    }, 3500)
    return () => clearInterval(t)
  }, [load])

  if (error && !job) return <Card><div className="error">{error}</div><div className="mt"><Link to="/analytics">← Back</Link></div></Card>
  if (!job) return <div className="loading-center"><Spinner lg /></div>

  const platform = PLATFORMS.find((p) => p.type === job.type)
  const platformName = job.type === 'GENERATE_REPORT' ? 'Excel Report' : (platform?.name || job.type)
  const done = job.status === 'COMPLETED' || job.status === 'FAILED'
  const result = job.result || {}
  const isReport = job.type === 'GENERATE_REPORT'

  // The PUSH_TO_* result.rawResponse carries the structured JSON summary.
  let summary = null
  if (!isReport && result.rawResponse) {
    try { summary = JSON.parse(result.rawResponse) } catch { summary = null }
  }

  const steps = isReport ? REPORT_STEPS : PUSH_STEPS

  return (
    <>
      <div className="between mb">
        <Link to="/analytics" className="muted small">← New analysis</Link>
        <Link to="/reports" className="muted small">All reports →</Link>
      </div>

      <Card title={`Analysis · ${platformName}`} sub={`Job #${job.jobId}`}>
        <div className="row mb">
          <Badge status={job.status}>{STATUS_LABELS[job.status] || job.status}</Badge>
          {job.mockResult === true && <Badge className="MOCK" status="FAILED">Mock mode</Badge>}
          {job.mockResult === false && <Badge className="REAL" status="COMPLETED">Real</Badge>}
        </div>
        <div className="steps">
          {steps.map((s, i) => {
            const st = stepState(job.status, s.key, i === steps.length - 1, steps)
            return (
              <div key={s.key} className={`step ${st === 'done' ? 'done' : st === 'active' ? 'active' : st === 'failed' ? 'FAILED' : ''}`}>
                <div className="step-title">{st === 'failed' ? 'Failed' : s.label}</div>
              </div>
            )
          })}
        </div>
        <div className="kv mt">
          <dt>Dataset</dt><dd><Link to={`/jobs/${job.targetDataJobId}`} className="mono">#{job.targetDataJobId.slice(0, 8)}</Link></dd>
          <dt>Platform</dt><dd>{platformName}</dd>
          <dt>Owner</dt><dd>{job.ownerUsername}</dd>
          {!isReport && job.exportLocation && (
            <><dt>Input file transfer</dt><dd><Badge status={job.exportLocation === 'SFTP' ? 'REAL' : 'UPLOADED'}>{job.exportLocation === 'SFTP' ? 'Uploaded via SFTP' : 'LOCAL fallback — not a real SFTP transfer'}</Badge></dd></>
          )}
          {!isReport && job.exportFilename && (
            <><dt>Input file (from database)</dt><dd className="mono">{job.exportFilename}</dd></>
          )}
          {!isReport && job.exportPath && (
            <><dt>Input file location</dt><dd className="mono">{job.exportPath}</dd></>
          )}
          <dt>Started</dt><dd>{job.startedAt ? new Date(job.startedAt).toLocaleString() : '—'}</dd>
          <dt>Completed</dt><dd>{job.completedAt ? new Date(job.completedAt).toLocaleString() : '—'}</dd>
          {job.errorMessage && <><dt>Error</dt><dd className="error">{job.errorMessage}</dd></>}
        </div>
        {!done && <Alert kind="info">The analysis is running. This page updates automatically.</Alert>}
      </Card>

      {job.status === 'COMPLETED' && (
        <Card title="Results" sub={job.mockResult ? 'Development analysis result — generated locally.' : 'Analysis output.'}>
          {job.mockResult === true && (
            <Alert kind="warn">Development analysis result — generated locally; the external analytics platform was not called. The figures are a genuine analysis of your uploaded records.</Alert>
          )}

          <div className="kv mb">
            {result.platform && <><dt>Platform</dt><dd>{result.platform}</dd></>}
            {result.resourceId && <><dt>Execution ID</dt><dd className="mono">{result.resourceId}</dd></>}
            {isReport && result.filename && <><dt>Report file</dt><dd className="mono">{result.filename}</dd></>}
            {isReport && result.location && <><dt>Location</dt><dd>{result.location}</dd></>}
          </div>

          {summary && <Summary summary={summary} />}

          <div className="between mt">
            <div className="row">
              {job.hasOutput ? (
                <button className="btn" onClick={() => downloadAnalyticsOutput(job.jobId, job.outputFilename)}>
                  ⬇ Download output ({job.outputFilename})
                </button>
              ) : (
                <span className="muted small">No downloadable file for this result.</span>
              )}
              {job.resourceUrl && (
                <a className="btn ghost" href={job.resourceUrl} target="_blank" rel="noreferrer">↗ Open resource</a>
              )}
            </div>
            <Link to={`/jobs/${job.targetDataJobId}`} className="muted small">View source dataset →</Link>
          </div>
        </Card>
      )}

      {job.status === 'FAILED' && (
        <Card title="Analysis failed">
          <Alert kind="err">{job.errorMessage || 'The analysis did not complete. No result was produced.'}</Alert>
          <div className="mt"><Link to="/analytics" className="btn ghost sm">← Try again</Link></div>
        </Card>
      )}
    </>
  )
}

function stepState(status, stepKey, isLast, steps) {
  if (status === 'COMPLETED') return 'done'
  if (status === 'FAILED') return isLast ? 'failed' : 'done'
  const order = steps.map((s) => s.key)
  const si = order.indexOf(status)
  const ti = order.indexOf(stepKey)
  if (si < 0) return 'pending'
  if (ti < si) return 'done'
  if (ti === si) return 'active'
  return 'pending'
}

function Summary({ summary }) {
  const ov = summary.overview || {}
  const rc = summary.recordCounts || {}
  return (
    <>
      <div className="stat-grid mt">
        <Stat label="Records analyzed" value={ov.recordsAnalyzed ?? '—'} />
        <Stat label="Columns" value={ov.columnCount ?? '—'} />
        <Stat label="Total (dataset)" value={rc.total ?? '—'} />
        <Stat label="Invalid (dataset)" value={rc.invalid ?? '—'} variant={rc.invalid > 0 ? 'warn' : 'accent'} />
      </div>

      {summary.salesMetrics && (
        <Card title="Sales metrics" sub={`Detected amount column: ${summary.salesMetrics.amountColumn}`} className="mt">
          <div className="stat-grid">
            <Stat label="Total sales" value={fmt(summary.salesMetrics.totalSales)} variant="ok" />
            <Stat label="Total quantity" value={summary.salesMetrics.totalQuantity ? fmt(summary.salesMetrics.totalQuantity) : '—'} />
            <Stat label="Avg transaction" value={summary.salesMetrics.averageTransactionValue ? fmt(summary.salesMetrics.averageTransactionValue) : '—'} />
            <Stat label="Transactions" value={summary.salesMetrics.transactionsCounted ?? '—'} />
          </div>
        </Card>
      )}

      {summary.numericColumns && summary.numericColumns.length > 0 && (
        <Card title="Numeric column statistics" flush className="mt">
          <div className="table-wrap">
            <table>
              <thead><tr><th>Column</th><th>Min</th><th>Max</th><th>Average</th><th>Sum</th><th>Missing</th><th>Distinct</th></tr></thead>
              <tbody>
                {summary.numericColumns.map((c) => (
                  <tr key={c.name}>
                    <td className="mono">{c.name}</td>
                    <td>{fmt(c.min)}</td><td>{fmt(c.max)}</td><td>{fmt(c.average)}</td><td>{fmt(c.sum)}</td>
                    <td>{c.missing}</td><td>{c.distinct}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </Card>
      )}

      {summary.categoricalColumns && summary.categoricalColumns.length > 0 && (
        <Card title="Categorical column summaries" flush className="mt">
          <div className="table-wrap">
            <table>
              <thead><tr><th>Column</th><th>Distinct</th><th>Missing</th><th>Top values</th></tr></thead>
              <tbody>
                {summary.categoricalColumns.map((c) => (
                  <tr key={c.name}>
                    <td className="mono">{c.name}</td>
                    <td>{c.distinct}</td><td>{c.missing}</td>
                    <td>
                      <div className="tag-row">
                        {(c.topValues || []).map((v, i) => (
                          <span key={i} className="badge neutral">{v.value} · {v.count}</span>
                        ))}
                      </div>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </Card>
      )}

      {summary.groupBySummaries && summary.groupBySummaries.length > 0 && (
        <div className="grid cols-2 mt">
          {summary.groupBySummaries.map((g) => (
            <Card key={g.groupBy} title={`${fmt(g.amountColumn)} by ${g.groupBy}`} sub="Sum per group">
              <div className="chart-box">
                <ResponsiveContainer width="100%" height="100%">
                  <BarChart data={g.groups.map((gr) => ({ name: gr.key, value: Number(gr.sum) }))} margin={{ top: 10, right: 10, left: -10, bottom: 0 }}>
                    <CartesianGrid strokeDasharray="3 3" stroke="#e2e8f0" />
                    <XAxis dataKey="name" tick={{ fontSize: 11 }} stroke="#64748b" />
                    <YAxis tick={{ fontSize: 11 }} stroke="#64748b" />
                    <Tooltip />
                    <Bar dataKey="value" fill="#6366f1" radius={[4, 4, 0, 0]} />
                  </BarChart>
                </ResponsiveContainer>
              </div>
            </Card>
          ))}
        </div>
      )}
    </>
  )
}

function fmt(v) {
  if (v === null || v === undefined || v === '') return '—'
  const n = Number(v)
  if (Number.isNaN(n)) return v
  return Number.isInteger(n) ? String(n) : n.toFixed(2)
}
