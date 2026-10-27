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

/**
 * 화면에 보여줄 에러 문구. 서버가 보낸 message(예: "이미 사용 중인 아이디입니다.")가 있으면 그걸 써요.
 *   catch (error) { setFormError(getErrorMessage(error, '로그인에 실패했어요')) }
 */
export function getErrorMessage(error, fallback) {
  if (!error.response) return '서버에 연결하지 못했어요. 잠시 후 다시 시도해 주세요.'
  return error.response.data?.message || fallback
}

export default apiClient
