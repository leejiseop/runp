import { useState } from 'react'
import { sendSignupEmailCode, verifySignupEmailCode } from '@/api/auth'
import { getErrorMessage } from '@/api/client'
import EmailCodeInput from '@/components/auth/EmailCodeInput'
import { Button, Input } from '@/components/common'
import { EMAIL_CODE_RULE } from '@/constants/user'
import useEmailCodeTimer from '@/hooks/useEmailCodeTimer'
import styles from './SignupEmailVerification.module.css'

const REQUEST_FAILED_MESSAGE = '요청하지 못했어요. 잠시 후 다시 시도해 주세요.'

// 400(인증번호가 틀림 등)·409(이미 가입된 이메일)·429(너무 자주 받음)는 서버 문구를, 그 밖의 오류는 기본 문구를 보여줘요
const errorMessageOf = (error) =>
  getErrorMessage(error, [400, 409, 429].includes(error.status) ? null : {}, REQUEST_FAILED_MESSAGE)

/**
 * 회원가입 이메일 칸 + 이메일 인증: 이메일 → [인증번호 받기] → 인증번호 → [인증 확인] → 인증 완료
 * 인증을 마치면 onVerified(emailVerificationToken) 을 불러요. 회원가입 요청에 같이 보내요 (POST /api/members).
 * 인증한 이메일에만 쓸 수 있어서, 이메일을 고치면 부모가 토큰을 지우고(onEmailChange) 인증을 처음부터 다시 해요.
 * @param email          이메일 입력값
 * @param onEmailChange  (email) => void
 * @param emailError     형식 오류 문구 (부모가 계산해요)
 * @param verified       인증을 마쳤는지 (토큰은 부모가 들고 있어요)
 * @param onVerified     (emailVerificationToken) => void
 */
export default function SignupEmailVerification({ email, onEmailChange, emailError, verified, onVerified }) {
  const timer = useEmailCodeTimer()
  const [code, setCode] = useState('')
  const [sending, setSending] = useState(false) // 인증번호 받는 중
  const [verifying, setVerifying] = useState(false) // 인증번호 확인 중
  const [error, setError] = useState('')

  const canSend = email && !emailError && !sending
  const canVerify = EMAIL_CODE_RULE.test(code) && timer.remaining > 0 && !verifying

  // 이메일을 고치면 이전 이메일로 받은 인증번호·인증은 못 써요 → 다시 받게 해요
  const changeEmail = (value) => {
    onEmailChange(value)
    setCode('')
    setError('')
    timer.reset()
  }

  // 인증번호 받기 · 다시 받기
  const sendCode = async () => {
    setSending(true)
    setError('')
    try {
      timer.start(await sendSignupEmailCode({ email: email.trim() }))
      setCode('')
    } catch (e) {
      setError(errorMessageOf(e))
    } finally {
      setSending(false)
    }
  }

  const verifyCode = async () => {
    setVerifying(true)
    setError('')
    try {
      const { emailVerificationToken } = await verifySignupEmailCode({ email: email.trim(), code })
      timer.reset()
      setCode('')
      onVerified(emailVerificationToken)
    } catch (e) {
      setError(errorMessageOf(e))
    } finally {
      setVerifying(false)
    }
  }

  const hint = verified
    ? '이메일 인증을 마쳤어요'
    : timer.sent
      ? '메일로 받은 인증번호를 입력해 주세요'
      : '가입하려면 이메일 인증이 필요해요'

  return (
    <div className={styles.wrap}>
      <Input
        label="이메일"
        type="email"
        placeholder="runner@runp.kr"
        maxLength={255}
        autoComplete="email"
        value={email}
        onChange={(e) => changeEmail(e.target.value)}
        hint={hint}
        error={emailError}
      />
      {!verified && !timer.sent && (
        <Button type="button" variant="outline" fullWidth onClick={sendCode} disabled={!canSend}>
          {sending ? '보내는 중…' : '인증번호 받기'}
        </Button>
      )}
      {!verified && timer.sent && (
        <>
          <EmailCodeInput
            value={code}
            onChange={setCode}
            remaining={timer.remaining}
            resendIn={timer.resendIn}
            onResend={sendCode}
            resending={sending}
          />
          <Button type="button" variant="outline" fullWidth onClick={verifyCode} disabled={!canVerify}>
            {verifying ? '확인 중…' : '인증 확인'}
          </Button>
        </>
      )}
      {error && (
        <p className={styles.error} role="alert">
          {error}
        </p>
      )}
    </div>
  )
}
