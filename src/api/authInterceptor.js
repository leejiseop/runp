import apiClient from '@/api/client'
import useAuthStore from '@/stores/useAuthStore'

// 로그인 전에 부르는 API — 401이 나도 토큰 재발급을 시도하지 않아요 (로그인 실패 401 등)
const AUTH_FREE_URLS = ['/api/auth/login', '/api/auth/refresh', '/api/members']

let refreshing = null // 여러 요청이 동시에 401을 받아도 재발급은 한 번만 해요

function refreshTokens() {
  if (!refreshing) {
    const { refreshToken } = useAuthStore.getState()
    refreshing = apiClient
      .post('/api/auth/refresh', { refreshToken })
      .then((tokens) => useAuthStore.getState().setTokens(tokens)) // client 가 봉투에서 data 만 꺼내줘요
      .finally(() => {
        refreshing = null
      })
  }
  return refreshing
}

/**
 * apiClient 에 로그인 토큰 처리를 붙여요. main.jsx 에서 한 번만 불러요.
 * 1. 요청마다 Authorization: Bearer {accessToken} 헤더를 붙여요.
 * 2. 401(access token 만료)이 오면 refresh token 으로 새 토큰을 받아 그 요청을 한 번 다시 보내요.
 * 3. 재발급도 실패하면(refresh token 만료·로그아웃) 로그인 상태를 지워요 → 로그인 화면으로 가요.
 *
 * client.js 의 응답 처리가 먼저 돌아서, 여기로 오는 값은 이미 꺼낸 data / ApiError 예요.
 */
export function setupAuthInterceptor() {
  apiClient.interceptors.request.use((config) => {
    const { accessToken } = useAuthStore.getState()
    if (accessToken) config.headers.Authorization = `Bearer ${accessToken}`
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
        !AUTH_FREE_URLS.includes(config.url) &&
        useAuthStore.getState().refreshToken
      if (!canRetry) return Promise.reject(error)

      config.retried = true
      try {
        await refreshTokens()
      } catch {
        useAuthStore.getState().clear()
        return Promise.reject(error)
      }
      return apiClient(config) // 요청 인터셉터가 새 accessToken 을 붙여요
    },
  )
}
