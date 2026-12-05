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
      setError('')
    } catch (err) {
      setError(err.response?.data?.error || 'Failed to load job')
    }
  }, [id])

  useEffect(() => {
    load()
    const t = setInterval(load, 5000)
    return () => clearInterval(t)
  }, [load])

  if (error) {
    return (
      <div className="card">
        <div className="error">{error}</div>
        <Link to="/jobs">&larr; Back</Link>
      </div>
    )
  }

  if (!job) {
    return <div className="card"><div className="empty">Loading...</div></div>
  }

  return (
    <div className="card">
      <h2>
        Job #{job.jobId}{' '}
        <span className={`badge ${job.status}`}>{job.status}</span>
      </h2>

      <dl className="kv">
        <dt>File</dt>
        <dd>{job.originalFilename || '—'}</dd>

        <dt>Uploaded by</dt>
        <dd>{job.ownerUsername || '—'}</dd>

        <dt>Total records</dt>
        <dd>{job.totalRecords ?? 0}</dd>

        <dt>Valid records</dt>
        <dd>{job.validRecords ?? 0}</dd>

        <dt>Invalid records</dt>
        <dd>{job.invalidRecords ?? 0}</dd>

        <dt>Uploaded at</dt>
        <dd>{job.createdAt ? new Date(job.createdAt).toLocaleString() : '—'}</dd>

        <dt>Completed at</dt>
        <dd>{job.completedAt ? new Date(job.completedAt).toLocaleString() : '—'}</dd>

        <dt>Error</dt>
        <dd>{job.errorMessage || '—'}</dd>
      </dl>

      <h3>Processing configuration</h3>
      <pre style={{ whiteSpace: 'pre-wrap', overflowX: 'auto' }}>
        {job.configSnapshot
          ? JSON.stringify(job.configSnapshot, null, 2)
          : 'No configuration snapshot available.'}
      </pre>

      {job.invalidRows?.length > 0 && (
        <>
          <h3>Invalid rows</h3>
          <pre style={{ whiteSpace: 'pre-wrap', overflowX: 'auto' }}>
            {JSON.stringify(job.invalidRows, null, 2)}
          </pre>
        </>
      )}

      {job.sampleValidRecords?.length > 0 && (
        <>
          <h3>Sample valid records</h3>
          <pre style={{ whiteSpace: 'pre-wrap', overflowX: 'auto' }}>
            {JSON.stringify(job.sampleValidRecords, null, 2)}
          </pre>
        </>
      )}

      <div className="row" style={{ marginTop: 16 }}>
        <Link to="/jobs">&larr; All jobs</Link>
      </div>
    </div>
  )
}
