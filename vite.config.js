import react from '@vitejs/plugin-react'
import process from 'node:process'
import { fileURLToPath, URL } from 'node:url'
import { defineConfig, loadEnv } from 'vite'

// https://vite.dev/config/
export default defineConfig(({ mode }) => {
  const env = loadEnv(mode, process.cwd(), '')

  return {
    plugins: [react()],
    resolve: {
      alias: {
        '@': fileURLToPath(new URL('./src', import.meta.url)),
      },
    },
    server: {
      // 개발 서버(npm run dev)에서 /api 요청을 로컬 백엔드(runp-api)로 넘겨요. 배포 빌드에는 영향 없음.
      // 백엔드 주소가 다르면 .env.local 에 VITE_API_PROXY_TARGET 을 넣어요.
      proxy: {
        '/api': {
          target: env.VITE_API_PROXY_TARGET || 'http://localhost:8080',
          changeOrigin: true,
          // 프록시를 거친 요청은 같은 출처 요청이라 Origin 을 빼요.
          // 그대로 두면 백엔드 CORS 허용 목록에 없는 포트(5173이 사용 중이라 5174로 뜬 경우 등)에서 403이 나요.
          configure: (proxy) => {
            proxy.on('proxyReq', (proxyReq) => proxyReq.removeHeader('origin'))
          },
        },
      },
    },
  }
})
