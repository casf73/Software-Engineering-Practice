import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'

export default defineConfig({
  plugins: [vue()],
  server: {
    port: 5173,
    proxy: {
      '/api': { target: 'http://localhost:8080', changeOrigin: true },
      '/carts': { target: 'http://localhost:8080', changeOrigin: true },
      '/checkout_sessions': { target: 'http://localhost:8080', changeOrigin: true },
      '/.well-known/acp.json': { target: 'http://localhost:8080', changeOrigin: true },
      '/uploads': { target: 'http://localhost:8080', changeOrigin: true },
    },
  },
})

