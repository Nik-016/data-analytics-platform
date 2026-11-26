import { NavLink, Outlet, useNavigate } from 'react-router-dom'
import { useAuth } from '../context/AuthContext'

// Top navigation + page outlet. Shown on every authenticated page.
export default function Layout() {
  const { user, logout, isAdmin } = useAuth()
  const navigate = useNavigate()

  const handleLogout = () => {
    logout()
    navigate('/login')
  }

  return (
    <>
      <div className="navbar">
        <div className="brand">Data Analytics Platform</div>
        <div className="spacer" />
        <nav>
          <NavLink to="/">Dashboard</NavLink>
          <NavLink to="/jobs">Jobs</NavLink>
          {isAdmin && <NavLink to="/admin">Admin</NavLink>}
        </nav>
        <span className="user-chip">{user?.username} ({isAdmin ? 'ADMIN' : 'USER'})</span>
        <button className="btn ghost" onClick={handleLogout}>Logout</button>
      </div>
      <div className="container">
        <Outlet />
      </div>
    </>
  )
}
