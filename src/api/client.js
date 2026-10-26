import axios from 'axios'

/**
 * API 요청은 모두 이 apiClient로 보내요.
 *   const res = await apiClient.post('/api/members', payload)
 *
 * - 배포: VITE_API_BASE_URL(백엔드 도메인)로 요청해요. GitHub Actions 빌드 때 환경별로 넣어 줘요.
 * - 로컬: 값을 비워 두면 지금 주소(localhost:5173)의 /api 로 요청하고, Vite 개발 서버가 백엔드로 넘겨줘요 (vite.config.js).
 */
const apiClient = axios.create({
  baseURL: import.meta.env.VITE_API_BASE_URL || '',
})

export default apiClient
