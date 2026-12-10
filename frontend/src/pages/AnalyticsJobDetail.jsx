import { useState, useEffect, useCallback, useRef } from 'react'
import { useParams, Link } from 'react-router-dom'
import client from '../api/client'

const TERMINAL = new Set(['COMPLETED', 'FAILED', 'TIMED_OUT'])

export default function AnalyticsJobDetail() {
  const { id } = useParams()
  const [job, setJob] = useState(null)
  const [error, setError] = useState('')
  const timer = useRef(null)

  const load = useCallback(async () => {
    try {
      const { data } = await client.get(`/api/analytics/jobs/${id}`)
      setJob(data)
      setError('')
      if (TERMINAL.has(data.status) && timer.current) {
        clearInterval(timer.current)
        timer.current = null
      }
    } catch (err) {
      setError(err.response?.data?.error || 'Failed to load analytics job')
      if (timer.current) {
        clearInterval(timer.current)
        timer.current = null
      }
    }
  }, [id])

  useEffect(() => {
    load()
    timer.current = setInterval(load, 3000)
    return () => { if (timer.current) clearInterval(timer.current) }
  }, [load])

  const downloadOutput = async () => {
    try {
      const res = await client.get(`/api/analytics/jobs/${id}/output/download`, {
        responseType: 'blob'
      })
      const url = URL.createObjectURL(res.data)
      const a = document.createElement('a')
      a.href = url
      a.download = job?.outputFilename || 'analytics-output'
      a.click()
      URL.revokeObjectURL(url)
    } catch (err) {
      setError(err.response?.data?.error || 'Download failed')
    }
  }

  if (error) {
    return (
      <div className="card">
        <div className="error">{error}</div>
        <Link to="/analytics">&larr; Back</Link>
      </div>
    )
  }

  if (!job) {
    return <div className="card"><div className="empty">Loading analytics job…</div></div>
  }

  const terminal = TERMINAL.has(job.status)
  const result = job.result || {}
  const dashboardUrl = result.resourceUrl || result.viewUrl || result.reportUrl || null
  const isMock = result.mock === true
  const showDashboard = dashboardUrl && !isMock

  return (
    <div className="card">
      <h2>
        Analytics job #{job.jobId}{' '}
        <span className={`badge ${job.status}`}>{job.status}</span>
        {!terminal && <span className="hint"> (polling every 3s…)</span>}
      </h2>

      <dl className="kv">
        <dt>Analytics job ID</dt>
        <dd>{job.jobId}</dd>

        <dt>Selected platform</dt>
        <dd>{job.platform || '—'}</dd>

        <dt>Target data job</dt>
        <dd><Link to={`/jobs/${job.targetDataJobId}`}>#{job.targetDataJobId}</Link></dd>

        <dt>Submission status</dt>
        <dd>{['QUEUED', 'SUBMITTED'].includes(job.status) ? job.status : 'Submitted'}</dd>

        <dt>Execution status</dt>
        <dd>{job.status}</dd>

        <dt>External execution id</dt>
        <dd>{job.externalExecutionId || '—'}</dd>

        <dt>Completion time</dt>
        <dd>{job.completedAt ? new Date(job.completedAt).toLocaleString() : '—'}</dd>

        <dt>Failure reason</dt>
        <dd>{job.errorMessage || (job.status === 'FAILED' ? '—' : '—')}</dd>
      </dl>

      <h3>Available outputs</h3>
      {job.outputFilename ? (
        <div className="row" style={{ gap: 8, flexWrap: 'wrap' }}>
          <span className="hint">{job.outputFilename} ({Math.round((job.outputSize || 0) / 1024)} KB)</span>
          <button className="btn ghost sm" onClick={downloadOutput}>Download output</button>
        </div>
      ) : showDashboard ? (
        <div className="row" style={{ gap: 8, flexWrap: 'wrap' }}>
          <a className="btn" href={dashboardUrl} target="_blank" rel="noreferrer">Open dashboard ↗</a>
        </div>
      ) : terminal ? (
        <div className="empty">No file output available for this platform.</div>
      ) : (
        <div className="empty">Output will appear here when the job completes.</div>
      )}

      {showDashboard && (
        <div className="hint" style={{ marginTop: 8 }}>
          Dashboard URL: <a href={dashboardUrl} target="_blank" rel="noreferrer">{dashboardUrl}</a>
        </div>
      )}

      <div className="row" style={{ marginTop: 16 }}>
        <Link to="/analytics">&larr; New analytics job</Link>
      </div>
    </div>
  )
}
