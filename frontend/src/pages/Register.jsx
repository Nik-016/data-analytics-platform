import { useState } from 'react'
import { useNavigate, Link } from 'react-router-dom'
import { register as apiRegister } from '../api/api'
import { useAuth } from '../context/AuthContext'
import { Alert } from '../components/ui'

export default function Register() {
  const { login } = useAuth()
  const navigate = useNavigate()
  const [form, setForm] = useState({ username: '', email: '', password: '' })
  const [error, setError] = useState('')
  const [loading, setLoading] = useState(false)

  const submit = async (e) => {
    e.preventDefault()
    setLoading(true); setError('')
    try {
      const data = await apiRegister(form.username, form.email, form.password)
      login(data.accessToken, { username: data.username, roles: data.roles })
      navigate('/')
    } catch (err) {
      setError(err.response?.data?.error || err.response?.data?.message || 'Registration failed')
    } finally { setLoading(false) }
  }

  return (
    <div className="auth-wrap">
      <form className="auth-card" onSubmit={submit}>
        <div className="logo">◆</div>
        <h1>Create account</h1>
        <p className="sub">New accounts receive the USER role.</p>
        <div className="form">
          <div className="field">
            <label>Username</label>
            <input value={form.username}
              onChange={(e) => setForm({ ...form, username: e.target.value })}
              required minLength={3} autoFocus />
          </div>
          <div className="field">
            <label>Email</label>
            <input type="email" value={form.email}
              onChange={(e) => setForm({ ...form, email: e.target.value })}
              required />
          </div>
          <div className="field">
            <label>Password</label>
            <input type="password" value={form.password}
              onChange={(e) => setForm({ ...form, password: e.target.value })}
              required minLength={6} />
            <div className="help">At least 6 characters.</div>
          </div>
          {error && <Alert kind="err">{error}</Alert>}
          <button className="btn block" disabled={loading}>
            {loading ? 'Creating…' : 'Create account'}
          </button>
        </div>
        <div className="auth-switch">
          Already have an account? <Link to="/login">Sign in</Link>
        </div>
      </form>
    </div>
  )
}
