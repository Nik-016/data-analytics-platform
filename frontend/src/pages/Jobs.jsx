import { useState, useEffect, useCallback } from 'react'
import { Link } from 'react-router-dom'
import client from '../api/client'

export default function Jobs() {
  const [jobs, setJobs] = useState([])
  const [error, setError] = useState('')
  const [loading, setLoading] = useState(true)

  const load = useCallback(async () => {
    try {
      const { data } = await client.get('/api/data/jobs')
      setJobs(data)
      setError('')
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
      <h2>My Jobs <span className="hint">(auto-refreshing every 5s)</span></h2>
      {error && <div className="error">{error}</div>}
      {loading ? (
        <div className="empty">Loading...</div>
      ) : jobs.length === 0 ? (
        <div className="empty">No jobs yet. Upload a CSV on the <Link to="/">dashboard</Link>.</div>
      ) : (
        <div className="table-wrap">
          <table>
            <thead>
              <tr>
                <th>ID</th>
                <th>File</th>
                <th>Status</th>
                <th>Total records</th>
                <th>Valid</th>
                <th>Invalid</th>
                <th>Uploaded</th>
              </tr>
            </thead>
            <tbody>
              {jobs.map((j) => (
                <tr key={j.jobId}>
                  <td><Link to={`/jobs/${j.jobId}`}>#{j.jobId}</Link></td>
                  <td>{j.originalFilename || '—'}</td>
                  <td><span className={`badge ${j.status}`}>{j.status}</span></td>
                  <td>{j.totalRecords ?? 0}</td>
                  <td>{j.validRecords ?? 0}</td>
                  <td>{j.invalidRecords ?? 0}</td>
                  <td>{j.createdAt ? new Date(j.createdAt).toLocaleString() : '—'}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </div>
  )
}
