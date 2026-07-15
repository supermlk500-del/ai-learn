import { defineConfig, loadEnv } from 'vite'
import vue from '@vitejs/plugin-vue'

export default defineConfig(({ mode }) => {
  const env = loadEnv(mode, process.cwd(), '')
  const proxyTarget = env.VITE_PROXY_TARGET || 'http://localhost:8099'
  const faceServiceTarget = env.VITE_FACE_SERVICE_TARGET || 'http://localhost:8001'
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
        },
        '/game-services/face': {
          target: faceServiceTarget,
          changeOrigin: true,
          rewrite: (path) => path.replace(/^\/game-services\/face/, '')
        }
      }
    }
  }
})
