import { useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { getErrorMessage } from '@/api/client'
import { Button, Modal } from '@/components/common'
import GoogleLoginButton from '@/components/auth/GoogleLoginButton'
import TermsAgreement from '@/components/auth/TermsAgreement'
import { PATHS } from '@/constants/navigation'
import { TERMS } from '@/constants/terms'
import useSignupTerms from '@/hooks/useSignupTerms'
import useAuthStore from '@/stores/useAuthStore'
import { GOOGLE_CLIENT_ID } from '@/utils/loadGoogleIdentity'
import styles from './SocialLogin.module.css'

const LOGIN_FAILED_MESSAGE = '로그인에 실패했어요. 다시 시도해 주세요.'

/**
 * 소셜 로그인 (지금은 구글. 애플·카카오 버튼도 여기에 추가해요) — POST /api/auth/oauth/{provider}
 * 로그인과 가입이 한 흐름이에요.
 * 1. 버튼으로 받은 토큰을 서버에 보내요 → 가입한 계정(또는 같은 이메일로 가입한 계정)이면 바로 로그인
 * 2. 가입하지 않은 계정이면 서버가 404 → 약관 동의 창을 띄우고, 동의하면 같은 토큰으로 다시 보내 가입 + 로그인해요
 *    (구글 토큰은 1시간쯤 쓸 수 있어요. 그 사이에 만료되면 401 → 버튼을 다시 누르게 안내해요)
 * 설정된 소셜 로그인이 하나도 없으면(VITE_GOOGLE_CLIENT_ID 등) 아무것도 그리지 않아요.
 */
export default function SocialLogin() {
  const navigate = useNavigate()
  const loginWithOAuth = useAuthStore((state) => state.loginWithOAuth)
  const [pending, setPending] = useState(null) // 약관 동의를 기다리는 { provider, token }
  const [submitting, setSubmitting] = useState(false) // 요청 중에는 버튼을 막아 두 번 보내지 않게
  const [error, setError] = useState('')
  const [signupError, setSignupError] = useState('') // 약관 동의 창 안에 보여줄 문구

  if (!GOOGLE_CLIENT_ID) return null

  const submit = async (provider, token, agreedTerms) => {
    setSubmitting(true)
    setError('')
    setSignupError('')
    try {
      await loginWithOAuth(provider, { token, agreedTerms })
      navigate(PATHS.MYPAGE, { replace: true }) // 뒤로 가기로 로그인 화면에 돌아오지 않게
    } catch (e) {
      setSubmitting(false)
      if (e.status === 404 && !agreedTerms) {
        setPending({ provider, token }) // 가입하지 않은 계정 → 약관 동의 창
      } else if (pending && e.status === 400) {
        setSignupError(getErrorMessage(e, null, LOGIN_FAILED_MESSAGE)) // 필수 약관 미동의 등 → 창에서 다시 고르게
      } else {
        // 401(토큰이 만료됨·잘못됨), 400(이메일 인증을 하지 않은 계정 등), 409(동시에 가입), 502(구글 연결 실패)
        setPending(null)
        setError(getErrorMessage(e, null, LOGIN_FAILED_MESSAGE))
      }
    }
  }

  return (
    <div className={styles.wrap}>
      <div className={styles.divider}>
        <span>또는</span>
      </div>
      <GoogleLoginButton
        disabled={submitting}
        onCredential={(credential) => submit('google', credential)}
        onLoadError={() => setError('구글 로그인을 불러오지 못했어요. 잠시 후 다시 시도해 주세요.')}
      />
      {error && (
        <p className={styles.error} role="alert">
          {error}
        </p>
      )}
      {pending && (
        <SocialSignupModal
          submitting={submitting}
          error={signupError}
          onClose={() => !submitting && setPending(null)}
          onSubmit={(agreedTerms) => submit(pending.provider, pending.token, agreedTerms)}
        />
      )}
    </div>
  )
}

/** 소셜 계정으로 처음 로그인할 때 받는 약관 동의 (회원가입 화면과 같은 약관·필수 여부) */
function SocialSignupModal({ submitting, error, onClose, onSubmit }) {
  const [agreed, setAgreed] = useState([]) // 동의한 약관 key 목록
  const signupTerms = useSignupTerms()
  // 필수 약관을 모두 동의해야 가입할 수 있어요. 약관을 불러오기 전에는 필수 여부를 몰라서 막아요.
  const requiredAgreed =
    signupTerms.status === 'idle' &&
    signupTerms.terms.filter((item) => item.mandatory).every((item) => agreed.includes(item.key))

  return (
    <Modal
      open
      onClose={onClose}
      title="약관에 동의하고 시작해요"
      footer={
        <Button
          size="lg"
          fullWidth
          disabled={!requiredAgreed || submitting}
          onClick={() => onSubmit(agreed.map((key) => TERMS[key].type))} // 서버 TermsType 값으로 보내요 (예: 'SERVICE')
        >
          {submitting ? '가입 중…' : '동의하고 가입하기'}
        </Button>
      }
    >
      <div className={styles.modalBody}>
        <p className={styles.modalText}>처음 로그인한 계정이에요. 약관에 동의하면 바로 가입하고 로그인해요.</p>
        <TermsAgreement
          terms={signupTerms.terms}
          status={signupTerms.status}
          onRetry={signupTerms.retry}
          agreed={agreed}
          onChange={setAgreed}
        />
        {error && (
          <p className={styles.error} role="alert">
            {error}
          </p>
        )}
      </div>
    </Modal>
  )
}
