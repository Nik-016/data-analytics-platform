import { useState, useRef } from 'react'
import { Link } from 'react-router-dom'
import * as XLSX from 'xlsx'
import { uploadDataset } from '../api/api'
import { Card, Alert, Badge, Empty } from '../components/ui'

const DEFAULT_CONFIG = {
  requiredColumns: ['region', 'product', 'quantity', 'total_amount'],
  columnMappings: {
    region: 'region', product: 'product', category: 'category',
    quantity: 'quantity', unit_price: 'unitPrice', total_amount: 'totalAmount',
    sale_date: 'saleDate', customer: 'customer',
  },
  validations: [
    { column: 'quantity', type: 'INTEGER', min: 0 },
    { column: 'totalAmount', type: 'DECIMAL', min: 0 },
  ],
  outputColumns: ['region', 'product', 'category', 'quantity', 'unitPrice', 'totalAmount', 'saleDate', 'customer'],
}

const ACCEPT = '.csv,.xlsx'
const MAX_PREVIEW_ROWS = 5

export default function Upload() {
  const [file, setFile] = useState(null)
  const [preview, setPreview] = useState(null) // { headers, rows }
  const [drag, setDrag] = useState(false)
  const [advanced, setAdvanced] = useState(false)
  const [configText, setConfigText] = useState(JSON.stringify(DEFAULT_CONFIG, null, 2))
  const [loading, setLoading] = useState(false)
  const [result, setResult] = useState(null)
  const [error, setError] = useState('')
  const inputRef = useRef(null)

  const onFile = async (f) => {
    if (!f) return
    setFile(f); setResult(null); setError(''); setPreview(null)
    const ext = f.name.split('.').pop().toLowerCase()
    try {
      if (ext === 'csv') {
        const text = await f.text()
        setPreview(parseCsv(text))
      } else if (ext === 'xlsx') {
        const buf = await f.arrayBuffer()
        setPreview(parseExcel(buf))
      } else {
        setError('Unsupported file type. Use .csv or .xlsx')
      }
    } catch (e) {
      setError('Could not read the file for preview: ' + e.message)
    }
  }

  const onDrop = (e) => {
    e.preventDefault(); setDrag(false)
    onFile(e.dataTransfer.files[0])
  }

  const submit = async (e) => {
    e.preventDefault()
    if (!file) { setError('Choose a CSV or Excel file first'); return }
    let config
    try {
      config = advanced ? JSON.parse(configText) : DEFAULT_CONFIG
    } catch {
      setError('The custom configuration is not valid JSON'); return
    }
    setLoading(true); setError(''); setResult(null)
    try {
      const data = await uploadDataset(file, JSON.stringify(config))
      setResult(data)
    } catch (err) {
      setError(err.response?.data?.message || err.response?.data?.error || 'Upload failed')
    } finally { setLoading(false) }
  }

  return (
    <>
      <Card title="Upload a dataset" sub="CSV (.csv) or Excel (.xlsx). Drag & drop or browse.">
        <div className={`dropzone ${drag ? 'drag' : ''}`} role="button" tabIndex={0}
          onClick={() => inputRef.current?.click()}
          onDragOver={(e) => { e.preventDefault(); setDrag(true) }}
          onDragLeave={() => setDrag(false)}
          onDrop={onDrop}>
          <div className="ico">⬆️</div>
          <div className="main-text">{drag ? 'Drop the file here' : 'Drag & drop your file here'}</div>
          <div className="sub-text">or click to browse · CSV or Excel (.xlsx) · max 10 MB</div>
          <input ref={inputRef} type="file" accept={ACCEPT} hidden
            onChange={(e) => onFile(e.target.files[0])} />
        </div>

        {file && (
          <div className="file-chip">
            <div className="ico">{file.name.endsWith('.xlsx') ? '📗' : '📄'}</div>
            <div className="info">
              <div className="name">{file.name}</div>
              <div className="size">{(file.size / 1024).toFixed(1)} KB</div>
            </div>
            <button className="btn ghost sm" onClick={() => { setFile(null); setPreview(null) }}>Remove</button>
          </div>
        )}

        {error && <div className="mt"><Alert kind="err">{error}</Alert></div>}

        <div className="between mt">
          <button className="btn ghost sm" onClick={() => setAdvanced(!advanced)}>
            {advanced ? '− Simple mode' : '+ Advanced: custom config'}
          </button>
          <button className="btn" type="button" onClick={submit} disabled={loading || !file}>
            {loading ? 'Processing…' : 'Upload & Process'}
          </button>
        </div>

        {advanced && (
          <div className="field mt">
            <label>Processing configuration (JSON)</label>
            <textarea value={configText} rows={10}
              onChange={(e) => setConfigText(e.target.value)} />
            <div className="help">Defines required columns, mappings, validations, and output columns.</div>
          </div>
        )}
      </Card>

      {preview && (
        <Card title="Dataset preview" sub={`Detected ${preview.headers.length} columns · showing up to ${MAX_PREVIEW_ROWS} rows`}>
          {preview.headers.length === 0 ? (
            <Empty icon="🔍" text="No columns detected in the first row." />
          ) : (
            <div className="table-wrap">
              <table>
                <thead><tr>{preview.headers.map((h, i) => <th key={i}>{h}</th>)}</tr></thead>
                <tbody>
                  {preview.rows.map((r, i) => (
                    <tr key={i}>{preview.headers.map((h, j) => <td key={j}>{r[j] ?? ''}</td>)}</tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </Card>
      )}

      {result && (
        <Card title="Processing complete" sub="The dataset was validated and stored.">
          <div className="stat-grid" style={{ marginBottom: 14 }}>
            <Stat3 label="Total records" value={result.totalRecords ?? 0} variant="accent" />
            <Stat3 label="Valid" value={result.validRecords ?? 0} variant="ok" />
            <Stat3 label="Invalid" value={result.invalidRecords ?? 0} variant={result.invalidRecords > 0 ? 'warn' : 'accent'} />
          </div>
          <div className="between">
            <div className="row">
              <Badge status={result.status}>{result.status}</Badge>
              <span className="muted small">Job #{result.jobId}</span>
            </div>
            <Link to={`/jobs/${result.jobId}`} className="btn">View dataset detail →</Link>
          </div>
        </Card>
      )}
    </>
  )
}

function Stat3({ label, value, variant }) {
  return <div className={`stat ${variant}`}><div className="label">{label}</div><div className="value">{value}</div></div>
}

function parseCsv(text) {
  const lines = text.split(/\r?\n/).filter((l) => l.length > 0)
  if (!lines.length) return { headers: [], rows: [] }
  const headers = splitCsvLine(lines[0])
  const rows = lines.slice(1, 1 + MAX_PREVIEW_ROWS).map(splitCsvLine)
  return { headers, rows }
}

function splitCsvLine(line) {
  // Minimal RFC-4180-ish split: handles quoted fields with embedded commas.
  const out = []
  let cur = '', inQ = false
  for (let i = 0; i < line.length; i++) {
    const ch = line[i]
    if (inQ) {
      if (ch === '"') { if (line[i + 1] === '"') { cur += '"'; i++ } else inQ = false }
      else cur += ch
    } else if (ch === '"') inQ = true
    else if (ch === ',') { out.push(cur); cur = '' }
    else cur += ch
  }
  out.push(cur)
  return out.map((s) => s.trim())
}

function parseExcel(buf) {
  const wb = XLSX.read(buf, { type: 'array' })
  const ws = wb.Sheets[wb.SheetNames[0]]
  const matrix = XLSX.utils.sheet_to_json(ws, { header: 1, raw: false, defval: '' })
  if (!matrix.length) return { headers: [], rows: [] }
  const headers = matrix[0].map(String)
  const rows = matrix.slice(1, 1 + MAX_PREVIEW_ROWS)
  return { headers, rows }
}
