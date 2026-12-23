import { useState, useEffect, useCallback } from 'react'
import { Link } from 'react-router-dom'
import { listDataJobs } from '../api/api'
import { Card, Badge, Empty, Spinner } from '../components/ui'

export default function Jobs() {
  const [jobs, setJobs] = useState([])
  const [error, setError] = useState('')
  const [loading, setLoading] = useState(true)

  const load = useCallback(async () => {
    try {
      const data = await listDataJobs()
      setJobs(data); setError('')
    } catch (err) {
      setError(err.response?.data?.error || 'Failed to load datasets')
    } finally { setLoading(false) }
  }, [])

  useEffect(() => {
    load()
    const id = setInterval(load, 5000)
    return () => clearInterval(id)
  }, [load])

  return (
    <>
      <div className="between mb">
        <div className="muted small">Auto-refreshing every 5s</div>
        <Link to="/upload" className="btn sm">⬆️ Upload dataset</Link>
      </div>
      <Card flush>
        {error && <div className="error" style={{ padding: 16 }}>{error}</div>}
        {loading ? (
          <div className="loading-center"><Spinner lg /></div>
        ) : jobs.length === 0 ? (
          <Empty icon="🗂️" text="No datasets yet." action={<Link to="/upload" className="btn sm">⬆️ Upload</Link>} />
        ) : (
          <div className="table-wrap">
            <table>
              <thead>
                <tr>
                  <th>Dataset</th><th>File</th><th>Status</th>
                  <th>Total</th><th>Valid</th><th>Invalid</th><th>Uploaded</th>
                </tr>
              </thead>
              <tbody>
                {jobs.map((j) => (
                  <tr key={j.jobId}>
                    <td><Link to={`/jobs/${j.jobId}`} className="mono">#{j.jobId.slice(0, 8)}</Link></td>
                    <td>{j.originalFilename || '—'}</td>
                    <td><Badge status={j.status}>{j.status}</Badge></td>
                    <td>{j.totalRecords ?? 0}</td>
                    <td>{j.validRecords ?? 0}</td>
                    <td>{j.invalidRecords ?? 0}</td>
                    <td className="muted small">{j.createdAt ? new Date(j.createdAt).toLocaleString() : '—'}</td>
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
