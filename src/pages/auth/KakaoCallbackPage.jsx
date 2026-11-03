import { useEffect, useRef, useState } from 'react'
import { useNavigate, useSearchParams } from 'react-router-dom'
import { exchangeKakaoCode } from '@/api/auth'
import { getErrorMessage } from '@/api/client'
import SocialSignupModal from '@/components/auth/SocialSignupModal'
import { Button } from '@/components/common'
import { PATHS } from '@/constants/navigation'
import useSocialLogin from '@/hooks/useSocialLogin'
import { clearKakaoState, kakaoRedirectUri, readKakaoCallback } from '@/utils/kakaoLogin'
import styles from './KakaoCallbackPage.module.css'

/**
 * 카카오 로그인 후 돌아오는 화면 (/oauth/kakao/callback)
 * 인가 코드를 서버에 보내 로그인 표를 받고, 그 표로 구글과 같은 소셜 로그인 흐름을 이어가요 (useSocialLogin).
 */
export default function KakaoCallbackPage() {
  const navigate = useNavigate()
  const [searchParams] = useSearchParams()
  const social = useSocialLogin()
  const [callback] = useState(() => readKakaoCallback(searchParams)) // { code } 또는 { error }
  const [exchangeError, setExchangeError] = useState('')
  const started = useRef(false) // 인가 코드는 한 번만 쓸 수 있어서, StrictMode 에서 effect 가 두 번 돌아도 한 번만 보내요

  useEffect(() => {
    if (started.current || !callback.code) return
    started.current = true
    clearKakaoState()
    exchangeKakaoCode({ code: callback.code, redirectUri: kakaoRedirectUri() })
      .then(({ token }) => social.submit('kakao', token))
      .catch((error) => setExchangeError(getErrorMessage(error, null, '카카오 로그인에 실패했어요. 다시 시도해 주세요.')))
  }, [callback, social])

  const goLogin = () => navigate(PATHS.LOGIN, { replace: true })
  const error = callback.error || exchangeError || social.error

  return (
    <div className={styles.page}>
      {error ? (
        <>
          <p className={styles.error} role="alert">
            {error}
          </p>
          <Button size="lg" fullWidth onClick={goLogin}>
            로그인 화면으로
          </Button>
        </>
      ) : (
        <p className={styles.status}>카카오 로그인 중이에요…</p>
      )}
      {social.signupPending && (
        <SocialSignupModal
          submitting={social.submitting}
          error={social.signupError}
          onClose={() => !social.submitting && goLogin()} // 약관 동의를 그만두면 로그인 화면으로
          onSubmit={social.submitSignup}
        />
      )}
    </div>
  )
}
