import axios from 'axios'

/**
 * 백엔드 API 공통 설정 (모든 API 호출은 이 client 로 해요)
 * - 서버 주소: VITE_API_BASE_URL. 로컬에서 비워 두면 Vite 개발 서버가 /api 요청을 백엔드로 넘겨줘요 (vite.config.js 의 proxy)
 * - 성공 응답은 { code, message, data } 봉투라서 data 만 꺼내서 돌려줘요
 * - 실패하면 ApiError 를 던져요. serverMessage 에 서버가 보낸 message(예: "REVIEW_LIMIT_EXCEEDED")가 들어 있어요
 * - 로그인 토큰(Authorization 헤더, 401 이면 재발급)은 api/authInterceptor.js 가 붙여요
 */
const client = axios.create({
  baseURL: import.meta.env.VITE_API_BASE_URL, //예를 들면 'http://localhost:8080', // 앞으로 모든 요청 앞에 이 주소가 자동으로 붙음
  timeout: 10000,// 10초 동안 서버 응답 없으면 자동 취소
  // 백엔드가 다른 도메인이어도 refresh token 쿠키(HttpOnly)를 주고받게 해요
  withCredentials: true,
})

export class ApiError extends Error {
  constructor({ status, serverMessage, config }) {
    super(serverMessage || `API 요청 실패 (${status})`)
    this.status = status // HTTP 상태 코드. 서버에 닿지 못했으면 0
    this.serverMessage = serverMessage // 서버 응답의 message
    this.config = config // 원래 요청 설정 — 토큰 재발급 뒤 다시 보낼 때 써요 (authInterceptor)
  }
}

/** axios 에러 → ApiError (S3 업로드처럼 client 를 거치지 않는 요청에서도 써요) */
export const toApiError = (error) =>
  new ApiError({
    status: error.response?.status ?? 0,
    serverMessage: error.response?.data?.message ?? '',
    config: error.config,
  })

client.interceptors.response.use(
  (response) => response.data?.data, // 204(본문 없음)이면 undefined
  (error) => Promise.reject(toApiError(error)),
)

/**
 * 에러를 화면에 보여줄 문구로 바꿔요
 * @param messages  서버 message → 화면 문구 표 (예: REVIEW_ERROR_MESSAGES).
 *                  null 이면 서버 message 를 그대로 보여줘요 (로그인·회원가입처럼 서버가 화면 문구를 보내는 API)
 * @param fallback  표에 없을 때 문구
 */
export const getErrorMessage = (error, messages, fallback) => {
  if (error instanceof ApiError && error.status === 0) return '서버에 연결하지 못했어요. 잠시 후 다시 시도해 주세요.'
  if (!messages) return error?.serverMessage || fallback
  return messages[error?.serverMessage] ?? fallback
}

export default client
