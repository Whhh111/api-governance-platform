import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'

export default defineConfig({
  plugins: [vue()],
  server: {
    proxy: {
      '/admin-api': {
        target: 'http://localhost:8080',
        changeOrigin: true
      },
      '/commerce-api': {
        target: 'http://localhost:8085',
        changeOrigin: true
      }
    }
  }
})
