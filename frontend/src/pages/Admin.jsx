import { useState, useEffect, useCallback } from 'react'
import { Link } from 'react-router-dom'
import { listDataJobs } from '../api/api'
import { Card, Badge, Empty, Spinner } from '../components/ui'

// Admin-only page. GET /api/data/jobs returns ALL jobs when the caller has the
// ADMIN role. Field names are taken from the real UploadResponse / JobDetailResponse
// DTOs (originalFilename, totalRecords, validRecords, invalidRecords, ownerUsername,
// createdAt) — the previous version read non-existent fields and rendered undefined.
export default function Admin() {
  const [jobs, setJobs] = useState([])
  const [error, setError] = useState('')
  const [loading, setLoading] = useState(true)

  const load = useCallback(async () => {
    try {
      const data = await listDataJobs()
      setJobs(data); setError('')
    } catch (err) {
      setError(err.response?.data?.error || 'Failed to load jobs')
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
        <div className="muted small">All datasets across all users · auto-refreshing every 5s</div>
      </div>
      <Card flush>
        {error && <div className="error" style={{ padding: 16 }}>{error}</div>}
        {loading ? (
          <div className="loading-center"><Spinner lg /></div>
        ) : jobs.length === 0 ? (
          <Empty icon="🛡️" text="No datasets yet." />
        ) : (
          <div className="table-wrap">
            <table>
              <thead>
                <tr>
                  <th>Job</th><th>File</th><th>Owner</th><th>Status</th>
                  <th>Total</th><th>Valid</th><th>Invalid</th><th>Uploaded</th>
                </tr>
              </thead>
              <tbody>
                {jobs.map((j) => (
                  <tr key={j.jobId}>
                    <td><Link to={`/jobs/${j.jobId}`} className="mono">#{j.jobId.slice(0, 8)}</Link></td>
                    <td>{j.originalFilename || '—'}</td>
                    <td>{j.ownerUsername || '—'}</td>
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
