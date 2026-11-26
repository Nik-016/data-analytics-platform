import { useState, useEffect, useCallback } from 'react'
import { useParams, Link } from 'react-router-dom'
import client from '../api/client'

export default function JobDetail() {
  const { id } = useParams()
  const [job, setJob] = useState(null)
  const [error, setError] = useState('')

  const load = useCallback(async () => {
    try {
      const { data } = await client.get(`/api/data/jobs/${id}`)
      setJob(data)
    } catch (err) {
      setError(err.response?.data?.error || 'Failed to load job')
    }
  }, [id])

  useEffect(() => {
    load()
    const t = setInterval(load, 5000) // refresh so the status + summary appear
    return () => clearInterval(t)
  }, [load])

  if (error) return <div className="card"><div className="error">{error}</div><Link to="/jobs">&larr; Back</Link></div>
  if (!job) return <div className="card"><div className="empty">Loading...</div></div>

  return (
    <div className="card">
      <h2>Job #{job.jobId} <span className={`badge ${job.status}`}>{job.status}</span></h2>
      <dl className="kv">
        <dt>File</dt><dd>{job.fileName}</dd>
        <dt>Config</dt><dd>{job.configName}</dd>
        <dt>Records</dt><dd>{job.recordCount}</dd>
        <dt>Total amount</dt><dd>${job.totalAmount}</dd>
        <dt>Uploaded by</dt><dd>{job.uploadedBy}</dd>
        <dt>Uploaded at</dt><dd>{job.uploadedAt ? new Date(job.uploadedAt).toLocaleString() : ''}</dd>
        <dt>Completed at</dt><dd>{job.completedAt ? new Date(job.completedAt).toLocaleString() : '—'}</dd>
        <dt>Excel file</dt><dd>{job.excelFileName || '—'}</dd>
        <dt>Analytics summary</dt><dd>{job.summary || '—'}</dd>
      </dl>
      <div className="row" style={{ marginTop: 16 }}>
        <Link to="/jobs">&larr; All jobs</Link>
      </div>
    </div>
  )
}
