import { useState, useEffect, useCallback } from 'react'
import { Link } from 'react-router-dom'
import client from '../api/client'

export default function Reports() {
  const [dataJobs, setDataJobs] = useState([])
  const [reportsByJob, setReportsByJob] = useState({})
  const [analyticsJobs, setAnalyticsJobs] = useState([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const [busyJob, setBusyJob] = useState(null)

  const load = useCallback(async () => {
    try {
      const [jobsRes, analyticsRes] = await Promise.all([
        client.get('/api/data/jobs'),
        client.get('/api/analytics/jobs')
      ])
      const completed = (jobsRes.data || []).filter((j) => j.status === 'COMPLETED')
      setDataJobs(completed)
      setAnalyticsJobs(analyticsRes.data || [])

      // Fetch processed-Excel reports per completed data job (no SFTP paths exposed).
      const reportsMap = {}
      await Promise.all(completed.map(async (j) => {
        try {
          const { data } = await client.get(`/api/data/jobs/${j.jobId}/reports`)
          reportsMap[j.jobId] = data
        } catch {
          reportsMap[j.jobId] = []
        }
      }))
      setReportsByJob(reportsMap)
    } catch (err) {
      setError(err.response?.data?.error || 'Failed to load reports')
    } finally {
      setLoading(false)
    }
  }, [])

  useEffect(() => { load() }, [load])

  const generate = async (jobId) => {
    setBusyJob(jobId)
    try {
      await client.post(`/api/data/jobs/${jobId}/reports`)
      const { data } = await client.get(`/api/data/jobs/${jobId}/reports`)
      setReportsByJob((m) => ({ ...m, [jobId]: data }))
    } catch (err) {
      setError(err.response?.data?.error || 'Generation failed')
    } finally {
      setBusyJob(null)
    }
  }

  const downloadExcel = async (jobId, reportId, filename) => {
    const res = await client.get(`/api/data/jobs/${jobId}/reports/${reportId}/download`, {
      responseType: 'blob'
    })
    const url = URL.createObjectURL(res.data)
    const a = document.createElement('a')
    a.href = url
    a.download = filename || 'processed.xlsx'
    a.click()
    URL.revokeObjectURL(url)
  }

  const downloadAnalytics = async (jobId, filename) => {
    const res = await client.get(`/api/analytics/jobs/${jobId}/output/download`, {
      responseType: 'blob'
    })
    const url = URL.createObjectURL(res.data)
    const a = document.createElement('a')
    a.href = url
    a.download = filename || 'analytics-output'
    a.click()
    URL.revokeObjectURL(url)
  }

  if (loading) {
    return <div className="card"><div className="empty">Loading reports…</div></div>
  }

  const completedAnalytics = analyticsJobs.filter((j) => j.status === 'COMPLETED')

  return (
    <>
      <div className="card">
        <h2>Processed Excel reports</h2>
        {error && <div className="error">{error}</div>}
        {dataJobs.length === 0 ? (
          <div className="empty">
            No processed data jobs yet. <Link to="/">Upload a CSV</Link> to generate a report.
          </div>
        ) : (
          <div className="table-wrap">
            <table>
              <thead>
                <tr>
                  <th>Original CSV</th><th>Processing job</th><th>Processed Excel</th>
                  <th>Date</th><th>Status</th><th>Action</th>
                </tr>
              </thead>
              <tbody>
                {dataJobs.map((j) => {
                  const reps = reportsByJob[j.jobId] || []
                  return reps.length > 0 ? reps.map((r) => (
                    <tr key={r.id}>
                      <td>{j.originalFilename || '—'}</td>
                      <td><Link to={`/jobs/${j.jobId}`}>#{j.jobId}</Link></td>
                      <td>{r.filename}</td>
                      <td>{r.createdAt ? new Date(r.createdAt).toLocaleString() : '—'}</td>
                      <td><span className="badge COMPLETED">COMPLETED</span></td>
                      <td>
                        <button className="btn ghost sm" onClick={() => downloadExcel(j.jobId, r.id, r.filename)}>
                          Download
                        </button>
                      </td>
                    </tr>
                  )) : (
                    <tr key={j.jobId}>
                      <td>{j.originalFilename || '—'}</td>
                      <td><Link to={`/jobs/${j.jobId}`}>#{j.jobId}</Link></td>
                      <td colSpan={2}>No report generated</td>
                      <td><span className="badge QUEUED">PENDING</span></td>
                      <td>
                        <button className="btn ghost sm" disabled={busyJob === j.jobId}
                          onClick={() => generate(j.jobId)}>
                          {busyJob === j.jobId ? '…' : 'Generate'}
                        </button>
                      </td>
                    </tr>
                  )
                })}
              </tbody>
            </table>
          </div>
        )}
      </div>

      <div className="card">
        <h2>Analytics reports</h2>
        {completedAnalytics.length === 0 ? (
          <div className="empty">
            No completed analytics jobs yet. <Link to="/analytics">Run an analytics job</Link>.
          </div>
        ) : (
          <div className="table-wrap">
            <table>
              <thead>
                <tr>
                  <th>Analytics job</th><th>Platform</th><th>Output file</th>
                  <th>Format</th><th>Generated</th><th>Action</th>
                </tr>
              </thead>
              <tbody>
                {completedAnalytics.map((j) => {
                  const result = j.result || {}
                  const dashboardUrl = result.resourceUrl || result.viewUrl || result.reportUrl || null
                  const isMock = result.mock === true
                  const showDashboard = dashboardUrl && !isMock
                  return (
                    <tr key={j.jobId}>
                      <td><Link to={`/analytics/${j.jobId}`}>#{j.jobId}</Link></td>
                      <td>{j.platform || '—'}</td>
                      <td>{j.outputFilename || (showDashboard ? 'Dashboard' : '—')}</td>
                      <td>{j.outputFilename ? 'Excel/Octet' : (showDashboard ? 'Dashboard URL' : '—')}</td>
                      <td>{j.completedAt ? new Date(j.completedAt).toLocaleString() : '—'}</td>
                      <td>
                        <div className="row" style={{ gap: 6, flexWrap: 'wrap' }}>
                          {j.outputFilename && (
                            <button className="btn ghost sm"
                              onClick={() => downloadAnalytics(j.jobId, j.outputFilename)}>
                              Download
                            </button>
                          )}
                          {showDashboard && (
                            <a className="btn ghost sm" href={dashboardUrl} target="_blank" rel="noreferrer">
                              Open dashboard ↗
                            </a>
                          )}
                          {!j.outputFilename && !showDashboard && <span className="hint">—</span>}
                        </div>
                      </td>
                    </tr>
                  )
                })}
              </tbody>
            </table>
          </div>
        )}
      </div>
    </>
  )
}
