import { useState } from 'react'
import { NavLink, Outlet, useNavigate, useLocation } from 'react-router-dom'
import { useAuth } from '../context/AuthContext'

const NAV = [
  { to: '/', label: 'Dashboard', icon: '📊', end: true },
  { to: '/upload', label: 'Upload Dataset', icon: '⬆️' },
  { to: '/jobs', label: 'Datasets', icon: '🗂️' },
  { to: '/analytics', label: 'Analytics', icon: '⚡' },
  { to: '/reports', label: 'Reports', icon: '📄' },
]

const TITLES = {
  '/': 'Dashboard', '/upload': 'Upload Dataset', '/jobs': 'Datasets',
  '/analytics': 'Analytics', '/reports': 'Reports', '/admin': 'Administration',
}

export default function Layout() {
  const { user, logout, isAdmin } = useAuth()
  const navigate = useNavigate()
  const location = useLocation()
  const [open, setOpen] = useState(false)

  const handleLogout = () => { logout(); navigate('/login') }
  const title = TITLES[location.pathname] || (location.pathname.startsWith('/jobs/') ? 'Dataset Detail'
    : location.pathname.startsWith('/analytics/') ? 'Analytics Job' : 'Data Analytics Platform')

  const initials = (user?.username || '?').slice(0, 2).toUpperCase()

  return (
    <div className="app-shell">
      <aside className={`sidebar ${open ? 'open' : ''}`}>
        <div className="brand">
          <div className="logo">◆</div>
          <div>Data Analytics<br /><span style={{ fontWeight: 400, fontSize: 11, opacity: .7 }}>Integrated Platform</span></div>
        </div>
        <nav>
          {NAV.map((n) => (
            <NavLink key={n.to} to={n.to} end={n.end}
              onClick={() => setOpen(false)}>
              <span className="icon">{n.icon}</span> {n.label}
            </NavLink>
          ))}
          {isAdmin && (
            <NavLink to="/admin" onClick={() => setOpen(false)}>
              <span className="icon">🛡️</span> Administration
            </NavLink>
          )}
        </nav>
        <div className="user-box">
          <div className="avatar">{initials}</div>
          <div className="meta">
            <div className="name">{user?.username}</div>
            <div className="role">{isAdmin ? 'Admin' : 'User'}</div>
          </div>
          <button className="btn ghost sm" onClick={handleLogout} title="Sign out">⎋</button>
        </div>
      </aside>

      <div className="main">
        <header className="topbar">
          <button className="mobile-toggle" onClick={() => setOpen(!open)}>☰</button>
          <div className="page-title">{title}</div>
          <div className="spacer" />
          <div className="quick">
            <NavLink to="/upload" className="btn sm">⬆️ Upload</NavLink>
            <NavLink to="/analytics" className="btn ghost sm">⚡ New Analysis</NavLink>
          </div>
        </header>
        <main className="content">
          <Outlet />
        </main>
      </div>
    </div>
  )
}
