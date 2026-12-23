import { useState, useEffect, useCallback } from 'react'
import { Link } from 'react-router-dom'
import { listAnalyticsJobs, downloadAnalyticsOutput, PLATFORMS } from '../api/api'
import { Card, Badge, Empty, Spinner } from '../components/ui'

export default function Reports() {
  const [jobs, setJobs] = useState([])
  const [error, setError] = useState('')
  const [loading, setLoading] = useState(true)

  const load = useCallback(async () => {
    try {
      const data = await listAnalyticsJobs()
      setJobs(data); setError('')
    } catch (err) {
      setError(err.response?.data?.error || 'Failed to load reports')
    } finally { setLoading(false) }
  }, [])

  useEffect(() => {
    load()
    const id = setInterval(load, 5000)
    return () => clearInterval(id)
  }, [load])

  const nameOf = (type) => {
    if (!type || type === 'GENERATE_REPORT') return 'Excel Report'
    return PLATFORMS.find((p) => p.type === type)?.name || type
  }

  return (
    <>
      <div className="between mb">
        <div className="muted small">Auto-refreshing every 5s</div>
        <Link to="/analytics" className="btn sm">⚡ New analysis</Link>
      </div>
      <Card flush>
        {error && <div className="error" style={{ padding: 16 }}>{error}</div>}
        {loading ? (
          <div className="loading-center"><Spinner lg /></div>
        ) : jobs.length === 0 ? (
          <Empty icon="📄" text="No analytics jobs yet." action={<Link to="/analytics" className="btn sm">⚡ Start an analysis</Link>} />
        ) : (
          <div className="table-wrap">
            <table>
              <thead>
                <tr>
                  <th>Job</th><th>Platform</th><th>Status</th><th>Mock</th>
                  <th>Output</th><th>Created</th><th></th>
                </tr>
              </thead>
              <tbody>
                {jobs.map((j) => (
                  <tr key={j.jobId}>
                    <td><Link to={`/analytics/${j.jobId}`} className="mono">#{j.jobId.slice(0, 8)}</Link></td>
                    <td>{nameOf(j.type)}</td>
                    <td><Badge status={j.status}>{j.status}</Badge></td>
                    <td>{j.mockResult === true ? <Badge className="MOCK" status="FAILED">Mock</Badge> : j.mockResult === false ? <Badge className="REAL" status="COMPLETED">Real</Badge> : <span className="muted">—</span>}</td>
                    <td className="mono small">{j.hasOutput ? j.outputFilename : (j.resourceUrl ? 'link' : '—')}</td>
                    <td className="muted small">{j.createdAt ? new Date(j.createdAt).toLocaleString() : '—'}</td>
                    <td>
                      <div className="row">
                        {j.hasOutput && <button className="btn ghost sm" onClick={() => downloadAnalyticsOutput(j.jobId, j.outputFilename)}>⬇</button>}
                        <Link to={`/analytics/${j.jobId}`} className="muted small">View →</Link>
                      </div>
                    </td>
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
