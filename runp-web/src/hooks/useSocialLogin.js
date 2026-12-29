import { useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { getErrorMessage } from '@/api/client'
import { PATHS } from '@/constants/navigation'
import useAuthStore from '@/stores/useAuthStore'

const LOGIN_FAILED_MESSAGE = '로그인에 실패했어요. 다시 시도해 주세요.'

/**
 * 소셜 로그인 공통 흐름 (제공사와 상관없이 같아요) — POST /api/auth/oauth/{provider}
 * 로그인과 가입이 한 흐름이에요.
 * 1. 토큰을 서버에 보내요 → 가입한 계정(또는 같은 이메일로 가입한 계정)이면 바로 로그인
 * 2. 가입하지 않은 계정이면 서버가 404 → 약관 동의 창을 띄우고(SocialSignupModal), 동의하면 같은 토큰으로 다시 보내 가입 + 로그인해요
 *    (토큰이 그 사이에 만료되면 401 → 다시 로그인하게 안내해요)
 */
export default function useSocialLogin() {
  const navigate = useNavigate()
  const loginWithOAuth = useAuthStore((state) => state.loginWithOAuth)
  const loginAsGuest = useAuthStore((state) => state.loginAsGuest)
  const [pending, setPending] = useState(null) // 약관 동의를 기다리는 { provider, token }
  const [submitting, setSubmitting] = useState(false) // 요청 중에는 버튼을 막아 두 번 보내지 않게
  const [error, setError] = useState('')
  const [signupError, setSignupError] = useState('') // 약관 동의 창 안에 보여줄 문구

  const submit = async (provider, token, agreedTerms) => {
    setSubmitting(true)
    setError('')
    setSignupError('')
    try {
      await loginWithOAuth(provider, { token, agreedTerms })
      navigate(PATHS.HOME, { replace: true }) // 뒤로 가기로 로그인 화면에 돌아오지 않게
    } catch (e) {
      setSubmitting(false)
      if (e.status === 404 && !agreedTerms) {
        setPending({ provider, token }) // 가입하지 않은 계정 → 약관 동의 창
      } else if (agreedTerms && e.status === 400) {
        setSignupError(getErrorMessage(e, null, LOGIN_FAILED_MESSAGE)) // 필수 약관 미동의 등 → 창에서 다시 고르게
      } else {
        // 401(토큰이 만료됨·잘못됨), 400(이메일 인증을 하지 않은 계정 등), 409(동시에 가입), 502(제공사 연결 실패)
        setPending(null)
        setError(getErrorMessage(e, null, LOGIN_FAILED_MESSAGE))
      }
    }
  }

  // 게스트로 로그인 (시연용) — 약관 동의 없이 서버가 계정을 만들고 바로 로그인시켜요
  const submitGuest = async () => {
    setSubmitting(true)
    setError('')
    try {
      await loginAsGuest()
      navigate(PATHS.HOME, { replace: true })
    } catch (e) {
      setSubmitting(false)
      setError(getErrorMessage(e, null, LOGIN_FAILED_MESSAGE))
    }
  }

  return {
    submit,
    submitGuest,
    submitting,
    error,
    setError,
    signupPending: Boolean(pending),
    signupError,
    submitSignup: (agreedTerms) => submit(pending.provider, pending.token, agreedTerms),
    cancelSignup: () => !submitting && setPending(null),
  }
}
