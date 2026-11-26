import { useState } from 'react'
import { Link } from 'react-router-dom'
import client from '../api/client'

export default function Dashboard() {
  const [file, setFile] = useState(null)
  const [configName, setConfigName] = useState('default')
  const [loading, setLoading] = useState(false)
  const [result, setResult] = useState(null)
  const [error, setError] = useState('')

  const submit = async (e) => {
    e.preventDefault()
    if (!file) {
      setError('Choose a CSV file first')
      return
    }
    setLoading(true)
    setError('')
    setResult(null)
    try {
      const fd = new FormData()
      fd.append('file', file)
      fd.append('configName', configName)
      const { data } = await client.post('/api/data/jobs/upload', fd, {
        headers: { 'Content-Type': 'multipart/form-data' }
      })
      setResult(data)
    } catch (err) {
      setError(err.response?.data?.error || 'Upload failed')
    } finally {
      setLoading(false)
    }
  }

  return (
    <>
      <div className="card">
        <h2>Upload a CSV</h2>
        <form className="form wide" onSubmit={submit}>
          <div className="field">
            <label>CSV file</label>
            <input type="file" accept=".csv" onChange={(e) => setFile(e.target.files[0])} required />
          </div>
          <div className="field">
            <label>Configuration</label>
            <select value={configName} onChange={(e) => setConfigName(e.target.value)}>
              <option value="default">default</option>
            </select>
          </div>
          {error && <div className="error">{error}</div>}
          <button className="btn" disabled={loading}>
            {loading ? 'Processing...' : 'Upload & Process'}
          </button>
        </form>
        <div className="hint">
          Expected columns: region, product, category, quantity, unit_price,
          total_amount, sale_date, customer
        </div>
      </div>

      {result && (
        <div className="card">
          <h2>Job created</h2>
          <dl className="kv">
            <dt>Job ID</dt>
            <dd><Link to={`/jobs/${result.jobId}`}>#{result.jobId}</Link></dd>
            <dt>File</dt>
            <dd>{result.fileName}</dd>
            <dt>Status</dt>
            <dd><span className={`badge ${result.status}`}>{result.status}</span></dd>
            <dt>Records</dt>
            <dd>{result.recordCount}</dd>
            <dt>Total amount</dt>
            <dd>${result.totalAmount}</dd>
          </dl>
          <div className="hint">
            The analytics consumer picks up the Excel and marks the job COMPLETED
            within ~30s — watch it update on the <Link to="/jobs">Jobs</Link> page.
          </div>
        </div>
      )}

      <div className="card">
        <h2>How it works</h2>
        <p className="muted">
          Upload a CSV &rarr; data-service parses it with the JSON config, stores
          rows in PostgreSQL, generates an Excel (Apache POI), and uploads it to
          SFTP. The analytics-consumer polls SFTP every 30s, summarizes the file
          (row count + total), and calls back through Eureka to set the job
          COMPLETED. Status flows UPLOADED &rarr; PROCESSED &rarr; SENT_TO_SFTP
          &rarr; COMPLETED (or FAILED).
        </p>
      </div>
    </>
  )
}
