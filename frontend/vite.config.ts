import { defineConfig, loadEnv } from 'vite'
import vue from '@vitejs/plugin-vue'

export default defineConfig(({ mode }) => {
  const env = loadEnv(mode, process.cwd(), '')
  const proxyTarget = env.VITE_PROXY_TARGET || 'http://localhost:8099'
  return {
    plugins: [vue()],
    server: {
      proxy: {
        '/api': {
          target: proxyTarget,
          changeOrigin: true
        },
        '/games': {
          target: proxyTarget,
          changeOrigin: true
        },
        '/question-assets': {
          target: proxyTarget,
          changeOrigin: true
        }
      }
    }
  }
})
