import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { BarChart, Bar, XAxis, YAxis, Tooltip, ResponsiveContainer, PieChart, Pie, Cell, CartesianGrid } from 'recharts'
import { listDataJobs, listAnalyticsJobs, PLATFORMS } from '../api/api'
import { Card, Stat, Empty, Badge, Spinner } from '../components/ui'

const PLATFORM_COLORS = PLATFORMS.map(p => p.color)

export default function Dashboard() {
  const [dataJobs, setDataJobs] = useState([])
  const [analyticsJobs, setAnalyticsJobs] = useState([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')

  useEffect(() => {
    let alive = true
    Promise.all([listDataJobs(), listAnalyticsJobs()])
      .then(([d, a]) => { if (alive) { setDataJobs(d); setAnalyticsJobs(a) } })
      .catch((e) => { if (alive) setError(e.response?.data?.error || 'Failed to load dashboard data') })
      .finally(() => { if (alive) setLoading(false) })
    return () => { alive = false }
  }, [])

  if (loading) return <div className="loading-center"><Spinner lg /></div>
  if (error) return <Card><div className="error">{error}</div></Card>

  const totalDatasets = dataJobs.length
  const totalAnalytics = analyticsJobs.length
  const completed = analyticsJobs.filter(j => j.status === 'COMPLETED').length
  const failedOrRunning = analyticsJobs.filter(j => j.status === 'FAILED' || j.status === 'PROCESSING' || j.status === 'QUEUED').length

  const statusCounts = ['COMPLETED', 'FAILED', 'PROCESSING', 'QUEUED'].map(s => ({
    name: s.charAt(0) + s.slice(1).toLowerCase(),
    value: analyticsJobs.filter(j => j.status === s).length,
  }))

  const platformUsage = PLATFORMS.map(p => ({
    name: p.name,
    value: analyticsJobs.filter(j => j.type === p.type).length,
  }))

  const recent = [
    ...dataJobs.map(j => ({ id: j.jobId, kind: 'Dataset', label: j.originalFilename || 'dataset', status: j.status, at: j.createdAt, to: `/jobs/${j.jobId}` })),
    ...analyticsJobs.map(j => ({ id: j.jobId, kind: 'Analytics', label: typeLabel(j.type), status: j.status, at: j.createdAt, to: `/analytics/${j.jobId}` })),
  ].sort((a, b) => (b.at || '').localeCompare(a.at || '')).slice(0, 6)

  return (
    <>
      <div className="between mb">
        <div>
          <h2 style={{ fontSize: 22, fontWeight: 700 }}>Welcome back 👋</h2>
          <div className="muted">Upload data, run analyses across platforms, and download real results.</div>
        </div>
        <div className="row">
          <Link to="/upload" className="btn">⬆️ Upload Dataset</Link>
          <Link to="/analytics" className="btn ghost">⚡ New Analysis</Link>
        </div>
      </div>

      <div className="stat-grid">
        <Stat label="Datasets" value={totalDatasets} variant="accent" delta="Uploaded CSV / Excel files" />
        <Stat label="Analytics Jobs" value={totalAnalytics} variant="accent" delta="Across all platforms" />
        <Stat label="Completed" value={completed} variant="ok" delta="Successful analyses" />
        <Stat label="Failed / Running" value={failedOrRunning} variant="warn" delta="Needs attention" />
      </div>

      <div className="grid cols-2">
        <Card title="Analytics job outcomes" sub="Status distribution across all analytics jobs">
          {totalAnalytics === 0 ? (
            <Empty icon="📊" text="No analytics jobs yet. Start a new analysis." action={<Link to="/analytics" className="btn sm">⚡ New Analysis</Link>} />
          ) : (
            <div className="chart-box">
              <ResponsiveContainer width="100%" height="100%">
                <BarChart data={statusCounts} margin={{ top: 10, right: 10, left: -20, bottom: 0 }}>
                  <CartesianGrid strokeDasharray="3 3" stroke="#e2e8f0" />
                  <XAxis dataKey="name" tick={{ fontSize: 12 }} stroke="#64748b" />
                  <YAxis allowDecimals={false} tick={{ fontSize: 12 }} stroke="#64748b" />
                  <Tooltip />
                  <Bar dataKey="value" fill="#4f46e5" radius={[4, 4, 0, 0]} />
                </BarChart>
              </ResponsiveContainer>
            </div>
          )}
        </Card>

        <Card title="Platform usage" sub="Analytics jobs dispatched per platform">
          {totalAnalytics === 0 ? (
            <Empty icon="🧩" text="No platform activity yet." />
          ) : (
            <div className="chart-box">
              <ResponsiveContainer width="100%" height="100%">
                <PieChart>
                  <Pie data={platformUsage} dataKey="value" nameKey="name" cx="40%" cy="50%" innerRadius={45} outerRadius={80} paddingAngle={3}>
                    {platformUsage.map((_, i) => <Cell key={i} fill={PLATFORM_COLORS[i]} />)}
                  </Pie>
                  <Tooltip />
                </PieChart>
              </ResponsiveContainer>
              <div className="tag-row" style={{ justifyContent: 'center' }}>
                {PLATFORMS.map((p, i) => (
                  <span key={p.id} className="badge neutral">
                    <span style={{ display: 'inline-block', width: 8, height: 8, borderRadius: '50%', background: PLATFORM_COLORS[i], marginRight: 5 }} />
                    {p.name} · {platformUsage[i].value}
                  </span>
                ))}
              </div>
            </div>
          )}
        </Card>
      </div>

      <Card title="Recent activity" sub="Latest datasets and analytics jobs">
        {recent.length === 0 ? (
          <Empty icon="🕒" text="Nothing yet. Upload a dataset to get started." action={<Link to="/upload" className="btn sm">⬆️ Upload</Link>} />
        ) : (
          <div className="table-wrap">
            <table>
              <thead><tr><th>Type</th><th>What</th><th>Status</th><th>When</th><th></th></tr></thead>
              <tbody>
                {recent.map(r => (
                  <tr key={r.kind + r.id}>
                    <td><span className="badge neutral">{r.kind}</span></td>
                    <td>{r.label}</td>
                    <td><Badge status={r.status}>{r.status}</Badge></td>
                    <td className="muted small">{r.at ? new Date(r.at).toLocaleString() : '—'}</td>
                    <td><Link to={r.to}>View →</Link></td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </Card>
    </>
  )
}

function typeLabel(type) {
  if (!type) return 'Generate Report'
  if (type === 'GENERATE_REPORT') return 'Generate Report'
  const map = { PUSH_TO_KNIME: 'KNIME', PUSH_TO_POWERBI: 'Power BI', PUSH_TO_TABLEAU: 'Tableau', PUSH_TO_ACE: 'ACE' }
  return map[type] || type
}
