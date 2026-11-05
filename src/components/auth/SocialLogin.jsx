import GoogleLoginButton from '@/components/auth/GoogleLoginButton'
import GuestLoginButton from '@/components/auth/GuestLoginButton'
import KakaoLoginButton from '@/components/auth/KakaoLoginButton'
import SocialSignupModal from '@/components/auth/SocialSignupModal'
import useSocialLogin from '@/hooks/useSocialLogin'
import styles from './SocialLogin.module.css'

/**
 * 소셜 로그인 버튼 모음 (구글·카카오. 애플 버튼도 여기에 추가해요). 로그인 흐름은 hooks/useSocialLogin 에 있어요.
 * - 구글: 버튼이 바로 토큰을 줘요.
 * - 카카오: 카카오 화면으로 갔다가 콜백 화면(pages/auth/KakaoCallbackPage.jsx)으로 돌아와서 같은 흐름을 이어가요.
 * - 게스트(시연용): 소셜 로그인 설정(VITE_GOOGLE_CLIENT_ID, VITE_KAKAO_REST_API_KEY)이 없어도 항상 보여요.
 */
export default function SocialLogin() {
  const social = useSocialLogin()

  return (
    <div className={styles.wrap}>
      <div className={styles.divider}>
        <span>또는</span>
      </div>
      <GoogleLoginButton
        disabled={social.submitting}
        onCredential={(credential) => social.submit('google', credential)}
        onLoadError={() => social.setError('구글 로그인을 불러오지 못했어요. 잠시 후 다시 시도해 주세요.')}
      />
      <KakaoLoginButton disabled={social.submitting} />
      <GuestLoginButton disabled={social.submitting} onClick={social.submitGuest} />
      {social.error && (
        <p className={styles.error} role="alert">
          {social.error}
        </p>
      )}
      {social.signupPending && (
        <SocialSignupModal
          submitting={social.submitting}
          error={social.signupError}
          onClose={social.cancelSignup}
          onSubmit={social.submitSignup}
        />
      )}
    </div>
  )
}
