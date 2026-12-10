import { useState, useEffect, useCallback } from 'react'
import { useParams, Link } from 'react-router-dom'
import client from '../api/client'

export default function JobDetail() {
  const { id } = useParams()
  const [job, setJob] = useState(null)
  const [reports, setReports] = useState([])
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)
  const [msg, setMsg] = useState('')

  const load = useCallback(async () => {
    try {
      const { data } = await client.get(`/api/data/jobs/${id}`)
      setJob(data)
      setError('')
      if (data.status === 'COMPLETED') {
        try {
          const { data: reps } = await client.get(`/api/data/jobs/${id}/reports`)
          setReports(reps)
        } catch {
          setReports([])
        }
      }
    } catch (err) {
      setError(err.response?.data?.error || 'Failed to load job')
    }
  }, [id])

  useEffect(() => {
    load()
    const t = setInterval(load, 5000)
    return () => clearInterval(t)
  }, [load])

  const downloadReport = async (reportId, filename) => {
    try {
      const res = await client.get(
        `/api/data/jobs/${id}/reports/${reportId}/download`,
        { responseType: 'blob' }
      )
      const url = URL.createObjectURL(res.data)
      const a = document.createElement('a')
      a.href = url
      a.download = filename || 'processed.xlsx'
      a.click()
      URL.revokeObjectURL(url)
    } catch (err) {
      setMsg(err.response?.data?.error || 'Download failed')
    }
  }

  const generateReport = async () => {
    setBusy(true)
    setMsg('')
    try {
      await client.post(`/api/data/jobs/${id}/reports`)
      setMsg('Excel report generated.')
      await load()
    } catch (err) {
      setMsg(err.response?.data?.error || 'Generation failed')
    } finally {
      setBusy(false)
    }
  }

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

  const completed = job.status === 'COMPLETED'
  const records = job.sampleValidRecords || []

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

      {completed && (
        <div className="row" style={{ gap: 8, flexWrap: 'wrap', marginTop: 12, marginBottom: 12 }}>
          <Link className="btn" to={`/analytics?jobId=${job.jobId}`}>Send to analytics →</Link>
          <button className="btn ghost" onClick={generateReport} disabled={busy}>
            {busy ? 'Generating…' : 'Generate Excel report'}
          </button>
        </div>
      )}

      {msg && <div className="hint">{msg}</div>}

      {reports.length > 0 && (
        <>
          <h3>Processed Excel reports</h3>
          <div className="table-wrap">
            <table>
              <thead>
                <tr><th>File</th><th>Valid</th><th>Invalid</th><th>Size</th><th>Date</th><th>Action</th></tr>
              </thead>
              <tbody>
                {reports.map((r) => (
                  <tr key={r.id}>
                    <td>{r.filename}</td>
                    <td>{r.validRecordCount}</td>
                    <td>{r.invalidRecordCount}</td>
                    <td>{Math.round((r.fileSize || 0) / 1024)} KB</td>
                    <td>{r.createdAt ? new Date(r.createdAt).toLocaleString() : '—'}</td>
                    <td>
                      <button className="btn ghost sm" onClick={() => downloadReport(r.id, r.filename)}>
                        Download
                      </button>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </>
      )}

      <h3>Processing configuration</h3>
      <pre className="code">{job.configSnapshot
        ? JSON.stringify(job.configSnapshot, null, 2)
        : 'No configuration snapshot available.'}</pre>

      {records.length > 0 && (
        <>
          <h3>Processed records (sample)</h3>
          <div className="table-wrap">
            <table>
              <thead>
                <tr>{Object.keys(records[0]).map((k) => <th key={k}>{k}</th>)}</tr>
              </thead>
              <tbody>
                {records.map((row, i) => (
                  <tr key={i}>
                    {Object.keys(records[0]).map((k) => <td key={k}>{String(row[k] ?? '')}</td>)}
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </>
      )}

      {job.invalidRows?.length > 0 && (
        <>
          <h3>Processing errors ({job.invalidRows.length} invalid rows)</h3>
          <pre className="code">{JSON.stringify(job.invalidRows, null, 2)}</pre>
        </>
      )}

      <div className="row" style={{ marginTop: 16 }}>
        <Link to="/jobs">&larr; All jobs</Link>
      </div>
    </div>
  )
}
