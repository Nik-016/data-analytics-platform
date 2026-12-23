import { useState } from 'react'
import { useNavigate, Link } from 'react-router-dom'
import { login as apiLogin } from '../api/api'
import { useAuth } from '../context/AuthContext'
import { Alert } from '../components/ui'

export default function Login() {
  const { login } = useAuth()
  const navigate = useNavigate()
  const [form, setForm] = useState({ username: '', password: '' })
  const [error, setError] = useState('')
  const [loading, setLoading] = useState(false)

  const submit = async (e) => {
    e.preventDefault()
    setLoading(true); setError('')
    try {
      const data = await apiLogin(form.username, form.password)
      login(data.accessToken, { username: data.username, roles: data.roles })
      navigate('/')
    } catch (err) {
      setError(err.response?.data?.error || err.response?.data?.message || 'Login failed')
    } finally { setLoading(false) }
  }

  return (
    <div className="auth-wrap">
      <form className="auth-card" onSubmit={submit}>
        <div className="logo">◆</div>
        <h1>Sign in</h1>
        <p className="sub">Data Automation &amp; Integrated Analytics Platform</p>
        <div className="form">
          <div className="field">
            <label>Username</label>
            <input value={form.username}
              onChange={(e) => setForm({ ...form, username: e.target.value })}
              required autoFocus />
          </div>
          <div className="field">
            <label>Password</label>
            <input type="password" value={form.password}
              onChange={(e) => setForm({ ...form, password: e.target.value })}
              required />
          </div>
          {error && <Alert kind="err">{error}</Alert>}
          <button className="btn block" disabled={loading}>
            {loading ? 'Signing in…' : 'Sign in'}
          </button>
        </div>
        <div className="auth-switch">
          No account? <Link to="/register">Create one</Link>
        </div>
        <div className="demo-box">
          Demo: <strong>admin</strong> / <strong>admin123</strong> &nbsp;·&nbsp;
          <strong>user</strong> / <strong>user123</strong>
        </div>
      </form>
    </div>
  )
}
