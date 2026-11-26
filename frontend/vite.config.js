import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'

// Vite dev server on :5173. The React app calls the api-gateway on :8080
// directly (CORS is enabled there for this origin).
export default defineConfig({
  plugins: [react()],
  server: {
    port: 5173,
    host: true
  }
})
