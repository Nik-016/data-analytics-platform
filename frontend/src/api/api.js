import client from './client'

// ---------- auth ----------
export const login = (username, password) =>
  client.post('/api/auth/login', { username, password }).then(r => r.data)
export const register = (username, email, password) =>
  client.post('/api/auth/register', { username, email, password }).then(r => r.data)

// ---------- data jobs (datasets) ----------
export const listDataJobs = () => client.get('/api/data/jobs').then(r => r.data)
export const getDataJob = (id) => client.get(`/api/data/jobs/${id}`).then(r => r.data)
export const uploadDataset = (file, configJson, configId) => {
  const fd = new FormData()
  fd.append('file', file)
  if (configId) fd.append('configId', configId)
  else fd.append('config', configJson)
  return client.post('/api/data/uploads', fd).then(r => r.data)
}

// ---------- reports (Excel) ----------
export const generateReport = (jobId) =>
  client.post(`/api/data/jobs/${jobId}/reports`).then(r => r.data)
export const listReports = (jobId) =>
  client.get(`/api/data/jobs/${jobId}/reports`).then(r => r.data)

// ---------- analytics jobs ----------
export const createAnalyticsJob = (targetDataJobId, type, analysisObjective, instructions) =>
  client.post('/api/analytics/jobs', { targetDataJobId, type, analysisObjective, instructions }).then(r => r.data)
export const listAnalyticsJobs = () => client.get('/api/analytics/jobs').then(r => r.data)
export const getAnalyticsJob = (id) => client.get(`/api/analytics/jobs/${id}`).then(r => r.data)

// ---------- downloads (trigger a browser download with a known filename) ----------
async function downloadBlob(url, filename) {
  const res = await client.get(url, { responseType: 'blob' })
  const objUrl = URL.createObjectURL(res.data)
  const a = document.createElement('a')
  a.href = objUrl
  a.download = filename || 'download'
  document.body.appendChild(a)
  a.click()
  a.remove()
  URL.revokeObjectURL(objUrl)
}
export const downloadReport = (jobId, reportId, filename) =>
  downloadBlob(`/api/data/jobs/${jobId}/reports/${reportId}/download`, filename)
export const downloadAnalyticsOutput = (jobId, filename) =>
  downloadBlob(`/api/analytics/jobs/${jobId}/output/download`, filename)

// ---------- platform catalogue (static; mock-by-default in this build) ----------
export const PLATFORMS = [
  { id: 'knime', name: 'KNIME', type: 'PUSH_TO_KNIME', color: '#d97706', logo: 'K',
    desc: 'Workflow execution — runs a KNIME analytics workflow over the dataset.', status: 'Mock mode' },
  { id: 'powerbi', name: 'Power BI', type: 'PUSH_TO_POWERBI', color: '#f2c811', logo: 'P',
    desc: 'Business intelligence — pushes the dataset and retrieves a report.', status: 'Mock mode' },
  { id: 'tableau', name: 'Tableau', type: 'PUSH_TO_TABLEAU', color: '#1a6fb0', logo: 'T',
    desc: 'Dashboards — publishes the dataset as a Tableau datasource.', status: 'Mock mode' },
  { id: 'ace', name: 'ACE', type: 'PUSH_TO_ACE', color: '#6366f1', logo: 'A',
    desc: 'Analytics Calculation Engine — runs a calculation pipeline over the data.', status: 'Mock mode' },
]
