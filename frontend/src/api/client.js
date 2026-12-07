
import axios from 'axios'

const client = axios.create({
  baseURL: import.meta.env.VITE_API_BASE_URL || 'http://localhost:8080'
})

// Attach JWT to outgoing requests.
client.interceptors.request.use((config) => {
  const token = localStorage.getItem('dap_token')
  if (token) {
    config.headers.Authorization = `Bearer ${token}`
  }
  return config
})

// Redirect only when an existing authenticated session expires.
// Failed login/register requests must stay on their respective pages.
client.interceptors.response.use(
  (res) => res,
  (error) => {
    const status = error.response?.status
    const url = error.config?.url || ''
    const isAuthRequest = /\/api\/auth\/(login|register)(\?|$)/.test(url)

    if (
      status === 401 &&
      !isAuthRequest &&
      localStorage.getItem('dap_token')
    ) {
      localStorage.removeItem('dap_token')
      localStorage.removeItem('dap_user')
      window.location.replace('/login')
    }

    return Promise.reject(error)
  }
)

export default client
