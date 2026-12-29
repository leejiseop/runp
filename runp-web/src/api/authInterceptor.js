import apiClient from '@/api/client'
import useAuthStore from '@/stores/useAuthStore'

// 로그인 전에 부르는 API — 401이 나도 토큰 재발급을 시도하지 않아요 (로그인 실패 401 등)
const AUTH_FREE_URLS = [
  '/api/auth/login',
  '/api/auth/guest',
  '/api/auth/refresh',
  '/api/members',
  // 회원가입 이메일 인증 (api/auth.js)
  '/api/auth/signup-email/code',
  '/api/auth/signup-email/verify',
  // 아이디 찾기 · 비밀번호 찾기 (api/auth.js)
  '/api/auth/find-login-id/code',
  '/api/auth/find-login-id',
  '/api/auth/password-reset/code',
  '/api/auth/password-reset/verify',
  '/api/auth/password-reset',
]
// 소셜 로그인 /api/auth/oauth/google 등 — 토큰이 만료돼 401 이 나도 재발급하지 않고 화면에서 다시 로그인하게 해요
const OAUTH_LOGIN_URL_PREFIX = '/api/auth/oauth/'

const isAuthFree = (url) => AUTH_FREE_URLS.includes(url) || Boolean(url?.startsWith(OAUTH_LOGIN_URL_PREFIX))

let refreshing = null // 여러 요청이 동시에 재발급이 필요해도 재발급은 한 번만 해요

/**
 * POST /api/auth/refresh — refresh token 은 HttpOnly 쿠키라 JS 가 보내지 않아요 (브라우저가 쿠키를 실어 보내요)
 * 서버가 새 access token(본문)과 새 refresh token(쿠키)을 줘요.
 */
function refreshAccessToken() {
  if (!refreshing) {
    refreshing = apiClient
      .post('/api/auth/refresh')
      .then(({ accessToken }) => useAuthStore.getState().setAccessToken(accessToken)) // client 가 봉투에서 data 만 꺼내줘요
      .catch((error) => {
        // 서버가 401로 거절했을 때만(refresh token 만료·로그아웃·다른 기기에서 로그인) 로그인 상태를 지워요.
        // 네트워크 오류(화면을 켠 직후 아직 연결이 안 된 경우 등)나 서버 점검·배포 중 5xx 는 로그인을 유지하고 다음 요청 때 다시 시도해요.
        if (error.status === 401) useAuthStore.getState().clear()
        throw error
      })
      .finally(() => {
        refreshing = null
      })
  }
  return refreshing
}

/**
 * apiClient 에 로그인 토큰 처리를 붙여요. main.jsx 에서 한 번만 불러요.
 * 1. 요청마다 Authorization: Bearer {accessToken} 헤더를 붙여요.
 *    로그인은 되어 있는데 accessToken 이 없으면(새로고침·탭을 다시 연 직후 — 메모리라 사라져요) 먼저 재발급받아요.
 * 2. 401(access token 만료)이 오면 refresh token 쿠키로 새 토큰을 받아 그 요청을 한 번 다시 보내요.
 * 3. 재발급도 실패하면(refresh token 만료·로그아웃) 로그인 상태를 지워요 → 로그인 화면으로 가요.
 *
 * client.js 의 응답 처리가 먼저 돌아서, 여기로 오는 값은 이미 꺼낸 data / ApiError 예요.
 */
export function setupAuthInterceptor() {
  apiClient.interceptors.request.use(async (config) => {
    const { user, accessToken } = useAuthStore.getState()
    if (user && !accessToken && !isAuthFree(config.url)) {
      // 실패해도 토큰 없이 그대로 보내요 (로그인 없이 되는 조회 API 는 그대로 돼요)
      await refreshAccessToken().catch(() => {})
    }
    const token = useAuthStore.getState().accessToken
    if (token) config.headers.Authorization = `Bearer ${token}`
    return config
  })

  apiClient.interceptors.response.use(
    (data) => data,
    async (error) => {
      const { config, status } = error // ApiError
      const canRetry =
        status === 401 &&
        config &&
        !config.retried &&
        !isAuthFree(config.url) &&
        useAuthStore.getState().user
      if (!canRetry) return Promise.reject(error)

      config.retried = true
      try {
        await refreshAccessToken()
      } catch {
        return Promise.reject(error)
      }
      return apiClient(config) // 요청 인터셉터가 새 accessToken 을 붙여요
    },
  )
}
