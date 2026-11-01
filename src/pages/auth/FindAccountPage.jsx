import { useState } from 'react'
import { Navigate, useNavigate, useSearchParams } from 'react-router-dom'
import { findLoginId, resetPassword, sendFindLoginIdCode, sendPasswordResetCode, verifyPasswordResetCode } from '@/api/auth'
import { getErrorMessage } from '@/api/client'
import EmailCodeInput from '@/components/auth/EmailCodeInput'
import { Button, Input, Modal, Tabs } from '@/components/common'
import SubHeader from '@/components/layout/SubHeader'
import { PATHS } from '@/constants/navigation'
import {
  EMAIL_CODE_RULE,
  EMAIL_RULE,
  PASSWORD_HINT,
  PASSWORD_MAX_LENGTH,
  PASSWORD_RULE,
  PASSWORD_RULE_ERROR,
} from '@/constants/user'
import useEmailCodeTimer from '@/hooks/useEmailCodeTimer'
import useAuthStore from '@/stores/useAuthStore'
import styles from './FindAccountPage.module.css'

const FIND_TABS = [
  { value: 'id', label: '아이디 찾기' },
  { value: 'password', label: '비밀번호 찾기' },
]

const REQUEST_FAILED_MESSAGE = '요청하지 못했어요. 잠시 후 다시 시도해 주세요.'

// 400(인증번호가 틀림 등)·429(너무 자주 받음)는 서버 문구를, 그 밖의 오류는 기본 문구를 보여줘요
const errorMessageOf = (error) =>
  getErrorMessage(error, [400, 429].includes(error.status) ? null : {}, REQUEST_FAILED_MESSAGE)

const emailErrorOf = (email) => (email && !EMAIL_RULE.test(email.trim()) ? '이메일 형식이 올바르지 않아요' : '')

/**
 * 아이디 찾기 · 비밀번호 찾기 (로그인 화면 아래 링크에서 들어와요, /find-account?tab=id | password)
 * 본인 확인은 가입한 이메일로 받은 인증번호로 해요.
 */
export default function FindAccountPage() {
  const [searchParams, setSearchParams] = useSearchParams()
  const isLoggedIn = useAuthStore((state) => state.user !== null)
  const [prefill, setPrefill] = useState({}) // 아이디를 찾은 뒤 [비밀번호 찾기]를 누르면 아이디·이메일을 채워 둬요
  const tab = searchParams.get('tab') === 'password' ? 'password' : 'id'

  // 이미 로그인한 상태로 주소에 바로 들어온 경우
  if (isLoggedIn) return <Navigate to={PATHS.MYPAGE} replace />

  const changeTab = (next) => setSearchParams({ tab: next }, { replace: true })

  return (
    <>
      <SubHeader title="아이디 · 비밀번호 찾기" />
      <div className={styles.tabs}>
        <Tabs items={FIND_TABS} value={tab} onChange={changeTab} ariaLabel="아이디 찾기 · 비밀번호 찾기" />
      </div>
      {tab === 'id' ? (
        <FindIdForm
          onFindPassword={(values) => {
            setPrefill(values)
            changeTab('password')
          }}
        />
      ) : (
        <ResetPasswordForm initialLoginId={prefill.loginId} initialEmail={prefill.email} />
      )}
    </>
  )
}

/** 아이디 찾기: 이메일 → 인증번호 → 아이디 */
function FindIdForm({ onFindPassword }) {
  const navigate = useNavigate()
  const timer = useEmailCodeTimer()
  const [email, setEmail] = useState('')
  const [code, setCode] = useState('')
  const [foundLoginId, setFoundLoginId] = useState(null)
  const [sending, setSending] = useState(false) // 인증번호 받는 중
  const [submitting, setSubmitting] = useState(false) // 인증번호 확인 중
  const [formError, setFormError] = useState('')

  const emailError = emailErrorOf(email)
  const canSend = email && !emailError && !sending
  const canVerify = EMAIL_CODE_RULE.test(code) && timer.remaining > 0 && !submitting

  // 이메일을 고치면 이전 이메일로 받은 인증번호는 못 써요 → 다시 받게 해요
  const changeEmail = (value) => {
    setEmail(value)
    setCode('')
    timer.reset()
  }

  // 인증번호 받기 · 다시 받기
  const sendCode = async () => {
    setSending(true)
    setFormError('')
    try {
      timer.start(await sendFindLoginIdCode({ email: email.trim() }))
      setCode('')
    } catch (error) {
      setFormError(errorMessageOf(error))
    } finally {
      setSending(false)
    }
  }

  const handleSubmit = async (e) => {
    e.preventDefault()
    if (!timer.sent) {
      sendCode()
      return
    }
    setSubmitting(true)
    setFormError('')
    try {
      const { loginId } = await findLoginId({ email: email.trim(), code })
      setFoundLoginId(loginId)
    } catch (error) {
      setFormError(errorMessageOf(error))
    } finally {
      setSubmitting(false)
    }
  }

  if (foundLoginId) {
    return (
      <div className={styles.form}>
        <div className={styles.result}>
          <p className={styles.resultLabel}>가입한 아이디</p>
          <p className={styles.resultValue}>{foundLoginId}</p>
        </div>
        <div className={styles.actions}>
          {/* 로그인 화면의 아이디 칸을 채워 둬요 */}
          <Button size="lg" fullWidth onClick={() => navigate(PATHS.LOGIN, { replace: true, state: { loginId: foundLoginId } })}>
            로그인하기
          </Button>
          <Button
            size="lg"
            variant="outline"
            fullWidth
            onClick={() => onFindPassword({ loginId: foundLoginId, email: email.trim() })}
          >
            비밀번호 찾기
          </Button>
        </div>
      </div>
    )
  }

  return (
    <form className={styles.form} onSubmit={handleSubmit}>
      <p className={styles.guide}>가입할 때 입력한 이메일로 인증번호를 보내 드려요.</p>
      <Input
        label="이메일"
        type="email"
        placeholder="runner@runp.kr"
        maxLength={255}
        autoComplete="email"
        value={email}
        onChange={(e) => changeEmail(e.target.value)}
        hint={timer.sent ? '가입된 이메일이라면 인증번호가 도착해요' : ''}
        error={emailError}
      />
      {timer.sent && (
        <EmailCodeInput
          value={code}
          onChange={setCode}
          remaining={timer.remaining}
          resendIn={timer.resendIn}
          onResend={sendCode}
          resending={sending}
        />
      )}
      {formError && (
        <p className={styles.formError} role="alert">
          {formError}
        </p>
      )}
      {timer.sent ? (
        <Button type="submit" size="lg" fullWidth disabled={!canVerify}>
          {submitting ? '확인 중…' : '아이디 찾기'}
        </Button>
      ) : (
        <Button type="submit" size="lg" fullWidth disabled={!canSend}>
          {sending ? '보내는 중…' : '인증번호 받기'}
        </Button>
      )}
    </form>
  )
}

/** 비밀번호 찾기: 아이디 + 이메일 → 인증번호 → 새 비밀번호 */
function ResetPasswordForm({ initialLoginId = '', initialEmail = '' }) {
  const navigate = useNavigate()
  const timer = useEmailCodeTimer()
  const [loginId, setLoginId] = useState(initialLoginId)
  const [email, setEmail] = useState(initialEmail)
  const [code, setCode] = useState('')
  const [resetToken, setResetToken] = useState(null) // 인증번호를 확인하면 받아요 → 새 비밀번호 입력 단계
  const [newPassword, setNewPassword] = useState('')
  const [newPasswordConfirm, setNewPasswordConfirm] = useState('')
  const [sending, setSending] = useState(false)
  const [submitting, setSubmitting] = useState(false)
  const [formError, setFormError] = useState('')
  const [done, setDone] = useState(false) // 변경 완료 안내 모달

  const emailError = emailErrorOf(email)
  const canSend = loginId.trim() && email && !emailError && !sending
  const canVerify = EMAIL_CODE_RULE.test(code) && timer.remaining > 0 && !submitting

  const passwordErrors = {
    newPassword: newPassword && !PASSWORD_RULE.test(newPassword) ? PASSWORD_RULE_ERROR : '',
    newPasswordConfirm: newPasswordConfirm && newPasswordConfirm !== newPassword ? '비밀번호가 일치하지 않아요' : '',
  }
  const canReset =
    newPassword && newPasswordConfirm && Object.values(passwordErrors).every((error) => !error) && !submitting

  // 아이디·이메일을 고치면 이전에 받은 인증번호는 못 써요 → 다시 받게 해요
  const changeAccount = (setter) => (e) => {
    setter(e.target.value)
    setCode('')
    timer.reset()
  }

  const goLogin = () => navigate(PATHS.LOGIN, { replace: true, state: { loginId: loginId.trim() } })

  const sendCode = async () => {
    setSending(true)
    setFormError('')
    try {
      timer.start(await sendPasswordResetCode({ loginId: loginId.trim(), email: email.trim() }))
      setCode('')
    } catch (error) {
      setFormError(errorMessageOf(error))
    } finally {
      setSending(false)
    }
  }

  const verifyCode = async () => {
    setSubmitting(true)
    setFormError('')
    try {
      const result = await verifyPasswordResetCode({ email: email.trim(), code })
      setResetToken(result.resetToken)
    } catch (error) {
      setFormError(errorMessageOf(error))
    } finally {
      setSubmitting(false)
    }
  }

  const saveNewPassword = async () => {
    setSubmitting(true)
    setFormError('')
    try {
      await resetPassword({ resetToken, newPassword })
      setDone(true)
    } catch (error) {
      if (error.status === 400 && PASSWORD_RULE.test(newPassword)) {
        // 재설정 시간(10분)이 지났거나 이미 쓴 경우 → 인증번호부터 다시 받아요
        setResetToken(null)
        setCode('')
        timer.reset()
      }
      setFormError(errorMessageOf(error))
    } finally {
      setSubmitting(false)
    }
  }

  const handleSubmit = (e) => {
    e.preventDefault()
    if (resetToken) saveNewPassword()
    else if (timer.sent) verifyCode()
    else sendCode()
  }

  const errorText = formError && (
    <p className={styles.formError} role="alert">
      {formError}
    </p>
  )

  if (resetToken) {
    return (
      <>
        <form className={styles.form} onSubmit={handleSubmit}>
          <p className={styles.guide}>새로 사용할 비밀번호를 입력해 주세요.</p>
          <Input
            label="새 비밀번호"
            type="password"
            placeholder="새 비밀번호를 입력해 주세요"
            maxLength={PASSWORD_MAX_LENGTH}
            autoComplete="new-password"
            value={newPassword}
            onChange={(e) => setNewPassword(e.target.value)}
            hint={PASSWORD_HINT}
            error={passwordErrors.newPassword}
          />
          <Input
            label="새 비밀번호 확인"
            type="password"
            placeholder="새 비밀번호를 한 번 더 입력해 주세요"
            maxLength={PASSWORD_MAX_LENGTH}
            autoComplete="new-password"
            value={newPasswordConfirm}
            onChange={(e) => setNewPasswordConfirm(e.target.value)}
            error={passwordErrors.newPasswordConfirm}
          />
          {errorText}
          <Button type="submit" size="lg" fullWidth disabled={!canReset}>
            {submitting ? '변경 중…' : '비밀번호 변경'}
          </Button>
        </form>

        <Modal
          open={done}
          onClose={goLogin}
          title="비밀번호를 변경했어요"
          footer={
            <Button fullWidth onClick={goLogin}>
              로그인하기
            </Button>
          }
        >
          <p className={styles.modalText}>새 비밀번호로 다시 로그인해 주세요. 다른 기기에서도 로그아웃돼요.</p>
        </Modal>
      </>
    )
  }

  return (
    <form className={styles.form} onSubmit={handleSubmit}>
      <p className={styles.guide}>아이디와 가입할 때 입력한 이메일을 입력하면 인증번호를 보내 드려요.</p>
      <Input
        label="아이디"
        placeholder="아이디를 입력해 주세요"
        autoComplete="username"
        autoCapitalize="none"
        value={loginId}
        onChange={changeAccount(setLoginId)}
      />
      <Input
        label="이메일"
        type="email"
        placeholder="runner@runp.kr"
        maxLength={255}
        autoComplete="email"
        value={email}
        onChange={changeAccount(setEmail)}
        hint={timer.sent ? '아이디와 이메일이 맞다면 인증번호가 도착해요' : ''}
        error={emailError}
      />
      {timer.sent && (
        <EmailCodeInput
          value={code}
          onChange={setCode}
          remaining={timer.remaining}
          resendIn={timer.resendIn}
          onResend={sendCode}
          resending={sending}
        />
      )}
      {errorText}
      {timer.sent ? (
        <Button type="submit" size="lg" fullWidth disabled={!canVerify}>
          {submitting ? '확인 중…' : '다음'}
        </Button>
      ) : (
        <Button type="submit" size="lg" fullWidth disabled={!canSend}>
          {sending ? '보내는 중…' : '인증번호 받기'}
        </Button>
      )}
    </form>
  )
}
