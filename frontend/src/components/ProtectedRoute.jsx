import { Navigate } from 'react-router-dom'
import { useAuth } from '../context/AuthContext'

// Wraps protected pages: redirect to /login if not authenticated, or to / if
// the page is admin-only and the user isn't an admin.
export default function ProtectedRoute({ children, adminOnly }) {
  const { isAuthenticated, isAdmin } = useAuth()
  if (!isAuthenticated) {
    return <Navigate to="/login" replace />
  }
  if (adminOnly && !isAdmin) {
    return <Navigate to="/" replace />
  }
  return children
}
