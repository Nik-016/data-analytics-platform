import { useState, useEffect, useCallback } from 'react'
import { useSearchParams, useNavigate, Link } from 'react-router-dom'
import client from '../api/client'

export default function Analytics() {
  const [params] = useSearchParams()
  const navigate = useNavigate()
  const [platforms, setPlatforms] = useState([])
  const [dataJobs, setDataJobs] = useState([])
  const [selectedJob, setSelectedJob] = useState(params.get('jobId') || '')
  const [loading, setLoading] = useState(true)
  const [submitting, setSubmitting] = useState(null)
  const [error, setError] = useState('')
  const [msg, setMsg] = useState('')

  const load = useCallback(async () => {
    try {
      const [plat, jobs] = await Promise.all([
        client.get('/api/analytics/platforms'),
        client.get('/api/data/jobs')
      ])
      setPlatforms(plat.data)
      const completed = (jobs.data || []).filter((j) => j.status === 'COMPLETED')
      setDataJobs(completed)
      if (!selectedJob && completed.length > 0) {
        setSelectedJob(String(completed[0].jobId))
      }
    } catch (err) {
      setError(err.response?.data?.error || 'Failed to load platforms')
    } finally {
      setLoading(false)
    }
  }, [selectedJob])

  useEffect(() => { load() }, [load])

  const submit = async (platform) => {
    if (!selectedJob) {
      setError('Select a processed data job first.')
      return
    }
    setSubmitting(platform.id)
    setError('')
    setMsg('')
    try {
      const { data } = await client.post('/api/analytics/jobs', {
        targetDataJobId: selectedJob,
        type: platform.type
      })
      navigate(`/analytics/${data.jobId}`)
    } catch (err) {
      setError(err.response?.data?.error || `Failed to submit to ${platform.name}`)
    } finally {
      setSubmitting(null)
    }
  }

  if (loading) {
    return <div className="card"><div className="empty">Loading platforms…</div></div>
  }

  return (
    <div className="card">
      <h2>Analytics platforms</h2>
      <p className="muted">
        Choose a processed data job and the analytics platform to run it on.
        Platforms shown as <strong>development</strong> are not configured for
        live execution — submissions still run but produce development output.
      </p>

      <div className="field" style={{ maxWidth: 420 }}>
        <label>Processed data job</label>
        <select value={selectedJob} onChange={(e) => setSelectedJob(e.target.value)}>
          {dataJobs.length === 0 && <option value="">No completed jobs</option>}
          {dataJobs.map((j) => (
            <option key={j.jobId} value={j.jobId}>
              #{j.jobId} — {j.originalFilename || 'untitled'}
            </option>
          ))}
        </select>
        {dataJobs.length === 0 && (
          <div className="hint">
            No completed data jobs yet. <Link to="/">Upload a CSV</Link> first.
          </div>
        )}
      </div>

      {error && <div className="error">{error}</div>}
      {msg && <div className="success">{msg}</div>}

      <div className="grid">
        {platforms.map((p) => (
          <div className="card flat" key={p.id}>
            <h3>{p.name}</h3>
            <p className="muted">{p.purpose}</p>
            <dl className="kv compact">
              <dt>Configured</dt>
              <dd>{p.configured ? 'Yes' : 'No'}</dd>
              <dt>Mode</dt>
              <dd>
                <span className={`badge ${p.liveMode ? 'COMPLETED' : 'FAILED'}`}>
                  {p.liveMode ? 'Live' : 'Development'}
                </span>
              </dd>
              <dt>Available operation</dt>
              <dd>Submit dataset</dd>
            </dl>
            <button
              className="btn"
              disabled={!selectedJob || submitting === p.id}
              onClick={() => submit(p)}
            >
              {submitting === p.id ? 'Submitting…' : `Run on ${p.name}`}
            </button>
          </div>
        ))}
      </div>
    </div>
  )
}
