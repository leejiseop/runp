import { create } from 'zustand'
import { createJSONStorage, persist } from 'zustand/middleware'
import apiClient from '@/api/client'
import { CURRENT_USER } from '@/constants/user'

/**
 * 로그인 상태 (API 연동 전 임시)
 * user: 로그인한 사용자 정보, 로그인 전이면 null
 * 화면에서는 이렇게 꺼내 써요:
 *   const isLoggedIn = useAuthStore((state) => state.user !== null)
 *
 * 다른 화면(모임·리뷰·코스)은 아직 CURRENT_USER.name으로 '나'를 구분해요.
 * 그래서 API 연동 전까지는 어떤 아이디로 로그인·가입해도 임시 사용자(CURRENT_USER)로 로그인돼요.
 */
const useAuthStore = create(
  persist(
    (set) => ({
      user: null,

      // TODO: POST /api/auth/login ({ loginId, password })
      login: () => set({ user: CURRENT_USER }),

      // TODO: POST /api/members ({ loginId, password, email, phone, agreedTerms: ['SERVICE', ...] })
      // 가입하면 바로 로그인된 상태가 돼요. agreedTerms는 member_terms 테이블에 저장될 값이에요.
      // signup: () => set({ user: CURRENT_USER }),
      signup: async (payload) => {
        const res = await apiClient.post('/api/members', payload)
        set({ user: res.data?.data ?? { ...CURRENT_USER, email: payload.email } })
      },

      // TODO: POST /api/auth/logout
      logout: () => set({ user: null }),
    }),
    // 새로고침해도 로그인이 유지되도록 sessionStorage에 저장 (탭을 닫으면 로그아웃)
    // v2: user에 loginId가 생겼어요. 예전(v1)에 저장된 loginId 없는 user는 무시해요.
    { name: 'runp-auth-v2', storage: createJSONStorage(() => sessionStorage) },
  ),
)

export default useAuthStore
