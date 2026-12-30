import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'

const backendUrl = process.env.FINCORE_DEV_API_URL || 'http://127.0.0.1:8080'

export default defineConfig({
  base: process.env.FINCORE_WEB_BASE || '/',
  plugins: [react()],
  server: {
    host: '127.0.0.1',
    port: 5173,
    strictPort: true,
    proxy: {
      '/api': backendUrl,
      '/actuator/health': backendUrl,
    },
  },
})
