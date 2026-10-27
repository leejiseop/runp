import { create } from 'zustand'
import { createJSONStorage, persist } from 'zustand/middleware'
import apiClient from '@/api/client'

const LOGGED_OUT = { user: null, accessToken: null, refreshToken: null }

/**
 * 로그인 상태
 * user: 로그인한 회원 { id, loginId, email }, 로그인 전이면 null
 * accessToken: API 요청 헤더(Authorization: Bearer)에 붙는 토큰 — src/api/authInterceptor.js 가 자동으로 붙여요
 * refreshToken: accessToken 이 만료(30분)되면 새로 받을 때 써요 (14일)
 *
 * 화면에서는 이렇게 꺼내 써요:
 *   const isLoggedIn = useAuthStore((state) => state.user !== null)
 *
 * 다른 화면(모임·리뷰·코스)은 아직 CURRENT_USER.name으로 '나'를 구분해요.
 */
const useAuthStore = create(
  persist(
    (set, get) => ({
      ...LOGGED_OUT,

      // POST /api/auth/login — 실패하면 axios 에러를 그대로 던져요 (화면에서 메시지를 보여줘요)
      login: async ({ loginId, password }) => {
        const res = await apiClient.post('/api/auth/login', { loginId, password })
        const { token, member } = res.data.data
        set({ user: member, accessToken: token.accessToken, refreshToken: token.refreshToken })
      },

      // POST /api/members ({ loginId, password, email, phone, agreedTerms: ['SERVICE', ...] })
      // 가입에 성공하면 같은 아이디·비밀번호로 바로 로그인해요.
      signup: async (payload) => {
        await apiClient.post('/api/members', payload)
        await get().login({ loginId: payload.loginId, password: payload.password })
      },

      // POST /api/auth/logout — 서버 요청이 실패해도 화면에서는 로그아웃해요.
      logout: async () => {
        try {
          if (get().accessToken) await apiClient.post('/api/auth/logout')
        } catch (error) {
          console.error('로그아웃 요청 실패:', error)
        } finally {
          set(LOGGED_OUT)
        }
      },

      // 아래 두 개는 authInterceptor 가 써요 (토큰 재발급 성공 / 실패)
      setTokens: ({ accessToken, refreshToken }) => set({ accessToken, refreshToken }),
      clear: () => set(LOGGED_OUT),
    }),
    // 새로고침해도 로그인이 유지되도록 sessionStorage에 저장 (탭을 닫으면 로그아웃)
    // v3: 토큰(accessToken·refreshToken)이 생겼어요. 예전(v2)에 토큰 없이 저장된 user는 무시해요.
    { name: 'runp-auth-v3', storage: createJSONStorage(() => sessionStorage) },
  ),
)

export default useAuthStore
