import axios from 'axios'

// Single axios instance for the whole app. baseURL points at the api-gateway
// (set via VITE_API_BASE_URL, default http://localhost:8080).
const client = axios.create({
  baseURL: import.meta.env.VITE_API_BASE_URL || 'http://localhost:8080'
})

// Attach the JWT to every outgoing request.
client.interceptors.request.use((config) => {
  const token = localStorage.getItem('dap_token')
  if (token) {
    config.headers.Authorization = `Bearer ${token}`
  }
  return config
})

// On a 401, the token is invalid/expired: clear it and bounce to /login.
client.interceptors.response.use(
  (res) => res,
  (error) => {
    if (error.response && error.response.status === 401) {
      localStorage.removeItem('dap_token')
      localStorage.removeItem('dap_user')
      window.location.href = '/login'
    }
    return Promise.reject(error)
  }
)

export default client
