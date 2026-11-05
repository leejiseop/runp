import { create } from 'zustand'
import { createJSONStorage, persist } from 'zustand/middleware'
import apiClient from '@/api/client'

const LOGGED_OUT = { user: null, accessToken: null }

// 예전(v3)에는 토큰까지 sessionStorage 에 저장했어요. 남아 있는 토큰을 지워요.
try {
  sessionStorage.removeItem('runp-auth-v3')
} catch {
  // 저장소를 쓸 수 없는 환경(사파리 개인 정보 보호 모드 등)이면 지울 것도 없어요
}

/**
 * 로그인 상태
 * user: 로그인한 회원 { id, loginId, email, hasPassword }, 로그인 전이면 null
 *   hasPassword: 소셜 로그인으로 가입해 비밀번호가 없으면 false (예전에 저장된 user 에는 없어요 → 있다고 봐요)
 *   localStorage 에 저장해요 → 탭을 닫거나 OS 가 브라우저를 종료해도 로그인한 회원이 남아 있어요
 * accessToken: API 요청 헤더(Authorization: Bearer)에 붙는 토큰 (30분) — src/api/authInterceptor.js 가 자동으로 붙여요
 *   메모리에만 있고 저장소에는 쓰지 않아요. 새로고침 등으로 사라지면 authInterceptor 가 다시 받아와요
 * refresh token: 서버가 HttpOnly 쿠키로 내려줘요 (14일). JS 에서는 읽지도 저장하지도 않아요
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

      // POST /api/auth/login — 실패하면 ApiError 를 그대로 던져요 (화면에서 메시지를 보여줘요)
      // refresh token 은 응답의 Set-Cookie 로 브라우저가 알아서 저장해요
      login: async ({ loginId, password }) => {
        const { token, member } = await apiClient.post('/api/auth/login', { loginId, password })
        set({ user: member, accessToken: token.accessToken })
      },

      // POST /api/auth/oauth/{provider} ({ token, agreedTerms? }) — 구글 등 소셜 로그인. 응답 모양은 아이디 로그인과 같아요.
      // 가입하지 않은 계정이면 404 ApiError 를 던져요 → 화면이 약관 동의를 받고 agreedTerms 를 넣어 다시 불러요 (components/auth/SocialLogin.jsx)
      loginWithOAuth: async (provider, { token, agreedTerms }) => {
        const { token: tokens, member } = await apiClient.post(`/api/auth/oauth/${provider}`, { token, agreedTerms })
        set({ user: member, accessToken: tokens.accessToken })
      },

      // POST /api/auth/guest — 게스트로 로그인 (시연용). 서버가 임의의 계정을 새로 만들어요. 응답 모양은 아이디 로그인과 같아요.
      loginAsGuest: async () => {
        const { token, member } = await apiClient.post('/api/auth/guest')
        set({ user: member, accessToken: token.accessToken })
      },

      // POST /api/members ({ loginId, password, email, emailVerificationToken, phone, agreedTerms: ['SERVICE', ...] })
      // emailVerificationToken 은 이메일 인증을 마치고 받은 값이에요 (components/auth/SignupEmailVerification.jsx)
      // 가입에 성공하면 같은 아이디·비밀번호로 바로 로그인해요.
      signup: async (payload) => {
        await apiClient.post('/api/members', payload)
        await get().login({ loginId: payload.loginId, password: payload.password })
      },

      // POST /api/auth/logout — 서버가 refresh token 쿠키를 지워요. 서버 요청이 실패해도 화면에서는 로그아웃해요.
      // accessToken 이 없으면(새로고침 직후 등) authInterceptor 가 먼저 다시 받아서 보내요.
      logout: async () => {
        try {
          if (get().user) await apiClient.post('/api/auth/logout')
        } catch (error) {
          console.error('로그아웃 요청 실패:', error)
        } finally {
          set(LOGGED_OUT)
        }
      },

      // 아래 두 개는 authInterceptor 가 써요 (토큰 재발급 성공 / 실패)
      setAccessToken: (accessToken) => set({ accessToken }),
      clear: () => set(LOGGED_OUT),
    }),
    {
      // v4: 토큰은 저장하지 않고 user 만 저장해요 (accessToken 은 메모리, refresh token 은 HttpOnly 쿠키)
      name: 'runp-auth-v4',
      storage: createJSONStorage(() => localStorage),
      partialize: (state) => ({ user: state.user }),
    },
  ),
)

export default useAuthStore
