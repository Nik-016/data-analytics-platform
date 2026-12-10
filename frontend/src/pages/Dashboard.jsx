import { useState } from 'react'
import { Link } from 'react-router-dom'
import client from '../api/client'

const salesConfig = {
  requiredColumns: ['region', 'product', 'quantity', 'total_amount'],
  columnMappings: {
    region: 'region',
    product: 'product',
    category: 'category',
    quantity: 'quantity',
    unit_price: 'unitPrice',
    total_amount: 'totalAmount',
    sale_date: 'saleDate',
    customer: 'customer'
  },
  validations: [],
  outputColumns: [
    'region',
    'product',
    'category',
    'quantity',
    'unitPrice',
    'totalAmount',
    'saleDate',
    'customer'
  ]
}

export default function Dashboard() {
  const [file, setFile] = useState(null)
  const [loading, setLoading] = useState(false)
  const [progress, setProgress] = useState(0)
  const [result, setResult] = useState(null)
  const [error, setError] = useState('')
  const [success, setSuccess] = useState('')

  const submit = async (e) => {
    e.preventDefault()

    if (!file) {
      setError('Choose a CSV file first')
      return
    }

    setLoading(true)
    setError('')
    setSuccess('')
    setResult(null)
    setProgress(0)

    try {
      const fd = new FormData()
      fd.append('file', file)
      fd.append('config', JSON.stringify(salesConfig))

      const { data } = await client.post('/api/data/uploads', fd, {
        onUploadProgress: (evt) => {
          if (evt.total) {
            setProgress(Math.round((evt.loaded / evt.total) * 100))
          }
        }
      })
      setResult(data)
      setSuccess('Upload processed successfully.')
    } catch (err) {
      setError(
        err.response?.data?.message ||
        err.response?.data?.error ||
        'Upload failed'
      )
    } finally {
      setLoading(false)
    }
  }

  const completed = result?.status === 'COMPLETED'

  return (
    <>
      <div className="card">
        <h2>Upload a CSV</h2>

        <form className="form wide" onSubmit={submit}>
          <div className="field">
            <label>CSV file</label>
            <input
              type="file"
              accept=".csv"
              onChange={(e) => setFile(e.target.files[0] || null)}
              required
            />
          </div>

          <div className="field">
            <label>Configuration</label>
            <input type="text" value="Sales CSV (default)" readOnly />
          </div>

          {error && <div className="error">{error}</div>}
          {success && <div className="success">{success}</div>}

          {loading && (
            <div className="progress-wrap">
              <div className="progress-bar">
                <div className="progress-fill" style={{ width: `${progress}%` }} />
              </div>
              <span className="hint">Uploading… {progress}%</span>
            </div>
          )}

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
          <h2>Upload processed</h2>

          <dl className="kv">
            <dt>Job ID</dt>
            <dd>
              <Link to={`/jobs/${result.jobId}`}>#{result.jobId}</Link>
            </dd>

            <dt>File</dt>
            <dd>{result.originalFilename}</dd>

            <dt>Processing status</dt>
            <dd>
              <span className={`badge ${result.status}`}>{result.status}</span>
            </dd>

            <dt>Total records</dt>
            <dd>{result.totalRecords}</dd>

            <dt>Valid records</dt>
            <dd>{result.validRecords}</dd>

            <dt>Invalid records</dt>
            <dd>{result.invalidRecords}</dd>
          </dl>

          {completed && (
            <div className="row" style={{ marginTop: 12, gap: 8, flexWrap: 'wrap' }}>
              <Link className="btn" to={`/analytics?jobId=${result.jobId}`}>
                Send to analytics →
              </Link>
              <Link className="btn ghost" to={`/jobs/${result.jobId}`}>View job</Link>
              <Link className="btn ghost" to="/reports">View reports</Link>
            </div>
          )}

          {!completed && (
            <div className="hint">
              Processing is not yet complete — visit the{' '}
              <Link to={`/jobs/${result.jobId}`}>job page</Link> to track it.
            </div>
          )}
        </div>
      )}

      <div className="card">
        <h2>How it works</h2>
        <p className="muted">
          Upload a CSV → the data-service applies the JSON processing
          configuration, validates and maps records, stores the results
          in PostgreSQL, and returns the job status and record counts. When
          processing completes, send the result to an analytics platform
          (KNIME, Power BI, Tableau or ACE) from the Analytics page.
        </p>
      </div>
    </>
  )
}
