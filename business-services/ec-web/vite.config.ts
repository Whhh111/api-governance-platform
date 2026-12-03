import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'

export default defineConfig({
  plugins: [vue()],
  server: {
    port: 5174,
    proxy: {
      '/test-api': {
        target: 'http://localhost:8081',
        changeOrigin: true
      },
      '/logistics-api': {
        target: 'http://localhost:8082',
        changeOrigin: true
      }
    }
  }
})
