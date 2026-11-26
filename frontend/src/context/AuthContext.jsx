import { createContext, useContext, useState, useCallback } from 'react'

// Holds the logged-in user + token for the whole app. Token + user are kept in
// localStorage so a page refresh stays logged in.
const AuthContext = createContext(null)

export function AuthProvider({ children }) {
  const [user, setUser] = useState(() => {
    const raw = localStorage.getItem('dap_user')
    return raw ? JSON.parse(raw) : null
  })

  const login = useCallback((token, u) => {
    localStorage.setItem('dap_token', token)
    localStorage.setItem('dap_user', JSON.stringify(u))
    setUser(u)
  }, [])

  const logout = useCallback(() => {
    localStorage.removeItem('dap_token')
    localStorage.removeItem('dap_user')
    setUser(null)
  }, [])

  const value = {
    user,
    login,
    logout,
    isAuthenticated: !!user,
    isAdmin: Array.isArray(user?.roles) && user.roles.includes('ADMIN')
  }

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
}

export function useAuth() {
  return useContext(AuthContext)
}
