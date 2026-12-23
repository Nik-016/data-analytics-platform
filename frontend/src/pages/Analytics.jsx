import { useEffect, useState } from 'react'
import { useNavigate, useSearchParams, Link } from 'react-router-dom'
import { listDataJobs, createAnalyticsJob, PLATFORMS } from '../api/api'
import { Card, Badge, Alert, Empty, Spinner } from '../components/ui'

const GENERATE = { id: 'report', name: 'Generate Excel Report', type: 'GENERATE_REPORT',
  color: '#16a34a', logo: '📑', desc: 'Produce a formatted Excel workbook (Summary, Valid and Invalid sheets) from the dataset.', status: 'Built-in' }

export default function Analytics() {
  const [params] = useSearchParams()
  const navigate = useNavigate()
  const [datasets, setDatasets] = useState([])
  const [loading, setLoading] = useState(true)
  const [selectedJob, setSelectedJob] = useState(params.get('job') || '')
  const [platform, setPlatform] = useState(null) // GENERATE or a PLATFORMS entry
  const [objective, setObjective] = useState('')
  const [instructions, setInstructions] = useState('')
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)

  useEffect(() => {
    listDataJobs()
      .then((d) => {
        setDatasets(d.filter((j) => j.status === 'COMPLETED'))
        if (!selectedJob && d.length) setSelectedJob(params.get('job') || '')
      })
      .catch((e) => setError(e.response?.data?.error || 'Failed to load datasets'))
      .finally(() => setLoading(false))
  }, [])

  const start = async () => {
    if (!selectedJob) { setError('Select a dataset first'); return }
    if (!platform) { setError('Select an analytics platform'); return }
    setBusy(true); setError('')
    try {
      const job = await createAnalyticsJob(selectedJob, platform.type, objective, instructions)
      navigate(`/analytics/${job.jobId}`)
    } catch (err) {
      setError(err.response?.data?.message || err.response?.data?.error || 'Could not start the analysis')
    } finally { setBusy(false) }
  }

  if (loading) return <div className="loading-center"><Spinner lg /></div>

  const choices = [GENERATE, ...PLATFORMS]

  return (
    <>
      <Card title="Start a new analysis" sub="Pick a dataset, choose a platform, and run. Results are downloadable.">
        {error && <Alert kind="err">{error}</Alert>}

        <div className="field mb">
          <label>Dataset</label>
          {datasets.length === 0 ? (
            <Empty icon="🗂️" text="No completed datasets yet." action={<Link to="/upload" className="btn sm">⬆️ Upload</Link>} />
          ) : (
            <select value={selectedJob} onChange={(e) => setSelectedJob(e.target.value)}>
              <option value="">Select a dataset…</option>
              {datasets.map((d) => (
                <option key={d.jobId} value={d.jobId}>
                  {d.originalFilename} · {d.validRecords} valid rows · #{d.jobId.slice(0, 8)}
                </option>
              ))}
            </select>
          )}
        </div>

        <div className="field mb">
          <label>Analytics platform</label>
          <div className="platform-grid">
            {choices.map((p) => (
              <div key={p.id} className={`platform-card ${platform?.id === p.id ? 'selected' : ''}`}
                onClick={() => setPlatform(p)}>
                <div className="phead">
                  <div className="plogo" style={{ background: p.color }}>{p.logo}</div>
                  <div className="pname">{p.name}</div>
                </div>
                <div className="pdesc">{p.desc}</div>
                <div className="pstatus">
                  <Badge className={p.status === 'Mock mode' ? 'MOCK' : 'REAL'} status={p.status === 'Mock mode' ? 'FAILED' : 'COMPLETED'}>
                    {p.status === 'Mock mode' ? 'Mock mode' : p.status}
                  </Badge>
                </div>
              </div>
            ))}
          </div>
          <div className="help">Mock mode generates a local summary without contacting an external platform and is clearly flagged — no external platform account is contacted.</div>
        </div>

        {platform && platform.id !== 'report' && (
          <Card title="Analysis configuration" sub={`Options for ${platform.name}`}>
            <div className="form">
              <div className="field">
                <label>Analysis objective</label>
                <input value={objective} onChange={(e) => setObjective(e.target.value)}
                  placeholder="e.g. Summarise sales by region and product" maxLength={200} />
              </div>
              <div className="field">
                <label>Instructions (optional)</label>
                <textarea value={instructions} onChange={(e) => setInstructions(e.target.value)}
                  placeholder="Any extra notes for the analysis run" maxLength={1000} />
                <div className="help">Forwarded to the platform adapter as execution options. Not required.</div>
              </div>
            </div>
          </Card>
        )}

        <div className="between mt">
          <span className="muted small">{platform ? `Selected: ${platform.name}` : 'Select a platform to continue'}</span>
          <button className="btn" onClick={start} disabled={busy || !selectedJob || !platform}>
            {busy ? 'Starting…' : '⚡ Start analysis'}
          </button>
        </div>
      </Card>
    </>
  )
}
