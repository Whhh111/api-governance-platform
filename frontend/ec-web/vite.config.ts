import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'

export default defineConfig({
  plugins: [vue()],
  server: {
    port: 5174,
    proxy: {
      '/product-media': {
        target: 'http://127.0.0.1:9100',
        changeOrigin: true,
        rewrite: path => path.replace(/^\/product-media(?=\/|$)/, '/mall-media/products')
      },
      '/shop-media': {
        target: 'http://127.0.0.1:9100',
        changeOrigin: true,
        rewrite: path => path.replace(/^\/shop-media(?=\/|$)/, '/mall-media/shops')
      },
      '/support-ws': {
        target: 'ws://127.0.0.1:8086',
        ws: true
      },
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
