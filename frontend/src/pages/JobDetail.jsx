import { useState, useEffect, useCallback } from 'react'
import { useParams, Link } from 'react-router-dom'
import { getDataJob, generateReport, listReports, downloadReport } from '../api/api'
import { Card, Badge, Empty, Spinner, Alert } from '../components/ui'

export default function JobDetail() {
  const { id } = useParams()
  const [job, setJob] = useState(null)
  const [reports, setReports] = useState([])
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)
  const [note, setNote] = useState('')

  const load = useCallback(async () => {
    try {
      const [j, r] = await Promise.all([getDataJob(id), listReports(id).catch(() => [])])
      setJob(j); setReports(r); setError('')
    } catch (err) {
      setError(err.response?.data?.error || 'Failed to load dataset')
    }
  }, [id])

  useEffect(() => {
    load()
    const t = setInterval(load, 5000)
    return () => clearInterval(t)
  }, [load])

  const handleGenerate = async () => {
    setBusy(true); setNote('')
    try {
      await generateReport(id)
      setNote('Excel report generated and stored.')
      await load()
    } catch (err) {
      setNote('')
      setError(err.response?.data?.message || err.response?.data?.error || 'Could not generate report')
    } finally { setBusy(false) }
  }

  const handleDownload = (report) => {
    downloadReport(id, report.id, report.filename)
  }

  if (error && !job) return <Card><div className="error">{error}</div><div className="mt"><Link to="/jobs">← All datasets</Link></div></Card>
  if (!job) return <div className="loading-center"><Spinner lg /></div>

  const invalidRows = job.invalidRows || []
  const sample = job.sampleValidRecords || []
  const sampleCols = sample.length ? Object.keys(sample[0].data || sample[0]) : []

  return (
    <>
      <div className="between mb">
        <Link to="/jobs" className="muted small">← All datasets</Link>
        {job.status === 'COMPLETED' && (
          <button className="btn" onClick={handleGenerate} disabled={busy}>
            {busy ? 'Generating…' : '📑 Generate Excel report'}
          </button>
        )}
      </div>

      <Card title={`Dataset · ${job.originalFilename || 'untitled'}`} sub={`Job #${job.jobId}`}>
        <div className="between">
          <div className="row">
            <Badge status={job.status}>{job.status}</Badge>
            <span className="muted small">Owner: {job.ownerUsername}</span>
          </div>
        </div>
        <div className="stat-grid mt">
          <StatMini label="Total" value={job.totalRecords ?? 0} />
          <StatMini label="Valid" value={job.validRecords ?? 0} variant="ok" />
          <StatMini label="Invalid" value={job.invalidRecords ?? 0} variant={job.invalidRecords > 0 ? 'warn' : 'accent'} />
        </div>
        <div className="kv mt">
          <dt>Uploaded</dt><dd>{job.createdAt ? new Date(job.createdAt).toLocaleString() : '—'}</dd>
          <dt>Completed</dt><dd>{job.completedAt ? new Date(job.completedAt).toLocaleString() : '—'}</dd>
          {job.errorMessage && <><dt>Error</dt><dd className="error">{job.errorMessage}</dd></>}
        </div>
        {note && <Alert kind="ok">{note}</Alert>}
        {error && <Alert kind="err">{error}</Alert>}
      </Card>

      {invalidRows.length > 0 && (
        <Card title="Validation errors" sub={`${invalidRows.length} row(s) failed validation`}>
          <div className="table-wrap">
            <table>
              <thead><tr><th>Row</th><th>Errors</th></tr></thead>
              <tbody>
                {invalidRows.map((r, i) => (
                  <tr key={i}>
                    <td className="mono">{r.rowNumber}</td>
                    <td>
                      <div className="tag-row">
                        {(r.errors || []).map((e, j) => <span key={j} className="badge FAILED">{e}</span>)}
                      </div>
                      <div className="muted small mt" style={{ whiteSpace: 'pre-wrap' }}>
                        Raw: {JSON.stringify(r.rawData)}
                      </div>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </Card>
      )}

      {sample.length > 0 && (
        <Card title="Sample valid records" sub="First 20 successfully transformed rows">
          <div className="table-wrap">
            <table>
              <thead><tr>{sampleCols.map((c, i) => <th key={i}>{c}</th>)}</tr></thead>
              <tbody>
                {sample.map((r, i) => {
                  const data = r.data || r
                  return <tr key={i}>{sampleCols.map((c, j) => <td key={j}>{data[c] ?? ''}</td>)}</tr>
                })}
              </tbody>
            </table>
          </div>
        </Card>
      )}

      {reports.length > 0 && (
        <Card title="Generated reports" sub="Excel workbooks produced from this dataset">
          <div className="table-wrap">
            <table>
              <thead><tr><th>File</th><th>Location</th><th>Size</th><th>Created</th><th></th></tr></thead>
              <tbody>
                {reports.map((r) => (
                  <tr key={r.id}>
                    <td className="mono">{r.filename}</td>
                    <td><Badge status={r.location === 'SFTP' ? 'REAL' : 'UPLOADED'}>{r.location}</Badge></td>
                    <td>{(r.fileSize / 1024).toFixed(1)} KB</td>
                    <td className="muted small">{r.createdAt ? new Date(r.createdAt).toLocaleString() : '—'}</td>
                    <td><button className="btn ghost sm" onClick={() => handleDownload(r)}>⬇ Download</button></td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </Card>
      )}

      <Card title="Run an analysis" sub="Dispatch this dataset to an analytics platform">
        <div className="between">
          <span className="muted small">Generate a report or push to KNIME / Power BI / Tableau / ACE.</span>
          <Link to={`/analytics?job=${job.jobId}`} className="btn">⚡ Start analysis →</Link>
        </div>
      </Card>
    </>
  )
}

function StatMini({ label, value, variant = 'accent' }) {
  return <div className={`stat ${variant}`}><div className="label">{label}</div><div className="value">{value}</div></div>
}
