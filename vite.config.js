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
    build: {
      rolldownOptions: {
        output: {
          // MapLibre Worker(maplibre-gl-worker.mjs)를 .js 로 내보내요.
          // 서버 nginx 가 .mjs 를 JavaScript 로 몰라서 application/octet-stream 으로 주면 브라우저가 모듈 Worker 를 거부해요.
          // 확장자만 바뀌고 내용은 그대로라 모듈 Worker 로 그대로 동작해요.
          assetFileNames: ({ names }) =>
            names.some((name) => name.endsWith('.mjs')) ? 'assets/[name]-[hash].js' : 'assets/[name]-[hash][extname]',
        },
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
