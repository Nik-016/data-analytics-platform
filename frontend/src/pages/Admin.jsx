import { useState, useEffect, useCallback } from 'react'
import { Link } from 'react-router-dom'
import client from '../api/client'

// Admin-only page. GET /api/data/jobs returns ALL jobs when the caller has
// the ADMIN role (the gateway forwards X-User-Roles), so this view includes
// the "Uploaded by" column.
export default function Admin() {
  const [jobs, setJobs] = useState([])
  const [error, setError] = useState('')
  const [loading, setLoading] = useState(true)

  const load = useCallback(async () => {
    try {
      const { data } = await client.get('/api/data/jobs')
      setJobs(data)
    } catch (err) {
      setError(err.response?.data?.error || 'Failed to load jobs')
    } finally {
      setLoading(false)
    }
  }, [])

  useEffect(() => {
    load()
    const id = setInterval(load, 5000)
    return () => clearInterval(id)
  }, [load])

  return (
    <div className="card">
      <h2>All Jobs (admin) <span className="hint">(auto-refreshing every 5s)</span></h2>
      {error && <div className="error">{error}</div>}
      {loading ? (
        <div className="empty">Loading...</div>
      ) : jobs.length === 0 ? (
        <div className="empty">No jobs yet.</div>
      ) : (
        <div className="table-wrap">
          <table>
            <thead>
              <tr>
                <th>ID</th><th>File</th><th>Status</th><th>Records</th>
                <th>Total</th><th>Uploaded by</th><th>Uploaded</th>
              </tr>
            </thead>
            <tbody>
              {jobs.map((j) => (
                <tr key={j.jobId}>
                  <td><Link to={`/jobs/${j.jobId}`}>#{j.jobId}</Link></td>
                  <td>{j.fileName}</td>
                  <td><span className={`badge ${j.status}`}>{j.status}</span></td>
                  <td>{j.recordCount}</td>
                  <td>${j.totalAmount}</td>
                  <td>{j.uploadedBy}</td>
                  <td>{j.uploadedAt ? new Date(j.uploadedAt).toLocaleString() : ''}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </div>
  )
}
