import axios from 'axios'

/**
 * 백엔드 API 공통 설정 (모든 API 호출은 이 client 로 해요)
 * - 서버 주소: .env.local 의 VITE_API_BASE_URL (예: http://localhost:8080)
 * - 성공 응답은 { code, message, data } 봉투라서 data 만 꺼내서 돌려줘요
 * - 실패하면 ApiError 를 던져요. serverMessage 에 서버가 보낸 message(예: "REVIEW_LIMIT_EXCEEDED")가 들어 있어요
 * TODO: 로그인 연동 후 요청마다 Authorization 헤더 추가 (지금은 서버가 임시로 1번 회원으로 처리)
 */
const client = axios.create({
  baseURL: import.meta.env.VITE_API_BASE_URL,
  timeout: 10000,
})

export class ApiError extends Error {
  constructor({ status, serverMessage }) {
    super(serverMessage || `API 요청 실패 (${status})`)
    this.status = status // HTTP 상태 코드. 서버에 닿지 못했으면 0
    this.serverMessage = serverMessage // 서버 응답의 message
  }
}

/** axios 에러 → ApiError (S3 업로드처럼 client 를 거치지 않는 요청에서도 써요) */
export const toApiError = (error) =>
  new ApiError({
    status: error.response?.status ?? 0,
    serverMessage: error.response?.data?.message ?? '',
  })

client.interceptors.response.use(
  (response) => response.data?.data, // 204(본문 없음)이면 undefined
  (error) => Promise.reject(toApiError(error)),
)

/**
 * 에러를 화면에 보여줄 문구로 바꿔요
 * @param messages  서버 message → 화면 문구 표 (예: REVIEW_ERROR_MESSAGES)
 * @param fallback  표에 없을 때 문구
 */
export const getErrorMessage = (error, messages, fallback) => {
  if (error instanceof ApiError && error.status === 0) return '서버에 연결하지 못했어요. 잠시 후 다시 시도해 주세요.'
  return messages[error?.serverMessage] ?? fallback
}

export default client
