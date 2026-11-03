import { useState } from 'react'
import { Link, Navigate, useLocation, useNavigate, useSearchParams } from 'react-router-dom'
import { getErrorMessage } from '@/api/client'
import { Button, Input, PageTitle, Tabs } from '@/components/common'
import SignupEmailVerification from '@/components/auth/SignupEmailVerification'
import SocialLogin from '@/components/auth/SocialLogin'
import TermsAgreement from '@/components/auth/TermsAgreement'
import { findAccountPath, PATHS } from '@/constants/navigation'
import { TERMS } from '@/constants/terms'
import { EMAIL_RULE, PASSWORD_HINT, PASSWORD_MAX_LENGTH, PASSWORD_RULE, PASSWORD_RULE_ERROR } from '@/constants/user'
import useSignupTerms from '@/hooks/useSignupTerms'
import useAuthStore from '@/stores/useAuthStore'
import { formatPhone } from '@/utils/format'
import styles from './AuthPage.module.css'

const AUTH_TABS = [
  { value: 'login', label: '로그인' },
  { value: 'signup', label: '회원가입' },
]

// 회원가입 입력 규칙 — 서버 검증(runp-api MemberSignupRequest)과 같은 값. 바꿀 때는 양쪽을 같이 바꿔요.
// 비밀번호·이메일 규칙은 비밀번호 변경·아이디 찾기 화면과 같이 쓰려고 constants/user.js 에 있어요.
const LOGIN_ID_RULE = /^[a-z0-9]{4,20}$/ // 영문 소문자·숫자 4~20자
const PHONE_RULE = /^01[016789]-\d{4}-\d{4}$/ // 010-1234-5678 (가운데 4자리 고정)
// 서버(runp-api SignupEmailService)가 이메일 인증 토큰이 만료됐을 때 보내는 문구
const EMAIL_VERIFICATION_EXPIRED_MESSAGE = '이메일 인증이 만료되었습니다. 이메일 인증을 다시 해 주세요.'
// 회원가입 이메일 인증을 쓰는지 — 개발·시연 중에는 꺼 둬요 (.env.example 참고). 서버의 SIGNUP_EMAIL_VERIFICATION_ENABLED 와 같이 켜요.
const EMAIL_VERIFICATION_ENABLED = import.meta.env.VITE_SIGNUP_EMAIL_VERIFICATION === 'true'

/** 입력을 시작했는데 규칙에 맞지 않을 때만 에러 문구 */
const errorOf = (value, rule, message) => (value && !rule.test(value) ? message : '')

/** 로그인 · 회원가입 (하단 탭에서 로그인 전 [로그인]을 누르면 오는 화면) */
export default function AuthPage() {
  const [searchParams, setSearchParams] = useSearchParams()
  const isLoggedIn = useAuthStore((state) => state.user !== null)
  const tab = searchParams.get('tab') === 'signup' ? 'signup' : 'login'

  // 이미 로그인한 상태로 주소에 바로 들어온 경우
  if (isLoggedIn) return <Navigate to={PATHS.MYPAGE} replace />

  return (
    <>
      <PageTitle title="반가워요!" description="로그인하고 함께 뛸 러닝메이트를 찾아보세요." />
      <div className={styles.tabs}>
        <Tabs
          items={AUTH_TABS}
          value={tab}
          onChange={(next) => setSearchParams({ tab: next }, { replace: true })}
          ariaLabel="로그인 · 회원가입"
        />
      </div>
      {tab === 'login' ? <LoginForm /> : <SignupForm />}
      {/* 구글 계정으로 로그인·가입 (처음이면 약관 동의 후 가입돼요) */}
      <SocialLogin />
    </>
  )
}

function LoginForm() {
  const navigate = useNavigate()
  const location = useLocation()
  const login = useAuthStore((state) => state.login)
  // 아이디 찾기 · 비밀번호 찾기에서 [로그인하기]로 오면 찾은 아이디를 채워 둬요
  const [loginId, setLoginId] = useState(() => location.state?.loginId ?? '')
  const [password, setPassword] = useState('')
  const [submitting, setSubmitting] = useState(false) // 요청 중에는 버튼을 막아 두 번 보내지 않게
  const [formError, setFormError] = useState('')
  const canSubmit = loginId.trim() && password && !submitting

  const handleSubmit = async (e) => {
    e.preventDefault()
    setSubmitting(true)
    setFormError('')
    try {
      await login({ loginId: loginId.trim(), password })
      navigate(PATHS.MYPAGE, { replace: true }) // 뒤로 가기로 로그인 화면에 돌아오지 않게
    } catch (error) {
      // 401이면 서버 문구 "아이디 또는 비밀번호가 올바르지 않습니다."
      setFormError(getErrorMessage(error, null, '로그인에 실패했어요. 다시 시도해 주세요.'))
      setSubmitting(false)
    }
  }

  return (
    <form className={styles.form} onSubmit={handleSubmit}>
      <Input
        label="아이디"
        placeholder="아이디를 입력해 주세요"
        autoComplete="username"
        autoCapitalize="none"
        value={loginId}
        onChange={(e) => setLoginId(e.target.value)}
      />
      <Input
        label="비밀번호"
        type="password"
        placeholder="비밀번호를 입력해 주세요"
        autoComplete="current-password"
        value={password}
        onChange={(e) => setPassword(e.target.value)}
      />
      {formError && (
        <p className={styles.formError} role="alert">
          {formError}
        </p>
      )}
      <Button type="submit" size="lg" fullWidth disabled={!canSubmit}>
        {submitting ? '로그인 중…' : '로그인'}
      </Button>
      <div className={styles.findLinks}>
        <Link to={findAccountPath('id')}>아이디 찾기</Link>
        <span aria-hidden="true">|</span>
        <Link to={findAccountPath('password')}>비밀번호 찾기</Link>
      </div>
    </form>
  )
}

function SignupForm() {
  const navigate = useNavigate()
  const signup = useAuthStore((state) => state.signup)
  const [loginId, setLoginId] = useState('')
  const [password, setPassword] = useState('')
  const [passwordConfirm, setPasswordConfirm] = useState('')
  const [email, setEmail] = useState('')
  const [emailVerificationToken, setEmailVerificationToken] = useState(null) // 이메일 인증을 마치면 받아요
  const [phone, setPhone] = useState('')
  const [agreedTerms, setAgreedTerms] = useState([]) // 동의한 약관 key 목록
  const signupTerms = useSignupTerms() // 동의 항목 약관과 필수 여부 (서버 값)
  const [submitting, setSubmitting] = useState(false)
  const [formError, setFormError] = useState('')

  const errors = {
    loginId: errorOf(loginId, LOGIN_ID_RULE, '영문 소문자와 숫자로 4~20자 입력해 주세요'),
    password: errorOf(password, PASSWORD_RULE, PASSWORD_RULE_ERROR),
    passwordConfirm: passwordConfirm && passwordConfirm !== password ? '비밀번호가 일치하지 않아요' : '',
    email: errorOf(email, EMAIL_RULE, '이메일 형식이 올바르지 않아요'),
    phone: errorOf(phone, PHONE_RULE, '휴대폰 번호를 끝까지 입력해 주세요'),
  }
  const allFilled = loginId && password && passwordConfirm && email && phone
  const noErrors = Object.values(errors).every((error) => !error)
  // 필수 약관을 모두 동의해야 가입할 수 있어요. 약관을 불러오기 전에는 필수 여부를 몰라서 막아요.
  const requiredAgreed =
    signupTerms.status === 'idle' &&
    signupTerms.terms.filter((item) => item.mandatory).every((item) => agreedTerms.includes(item.key))
  const emailVerified = !EMAIL_VERIFICATION_ENABLED || Boolean(emailVerificationToken)
  const canSubmit = allFilled && noErrors && emailVerified && requiredAgreed && !submitting

  // 인증한 이메일에만 토큰을 쓸 수 있어요 → 이메일을 고치면 인증을 다시 해요
  const changeEmail = (value) => {
    setEmail(value)
    setEmailVerificationToken(null)
  }

  /**
   * 
   * @param {*} e 
  const handleSubmit = (e) => {
    e.preventDefault()
    signup({
      loginId,
      password,
      email: email.trim(),
      phone,
      agreedTerms: agreedTerms.map((key) => TERMS[key].type), // 서버 TermsType 값으로 보내요 (예: 'SERVICE')
    })
    navigate(PATHS.MYPAGE, { replace: true })//회원가입 -> 자동로그인 마이페이지로 이동
  }
   */
  const handleSubmit = async (e) => {
    e.preventDefault()
    setSubmitting(true)
    setFormError('')
    try {
      await signup({
        loginId,
        password,
        email: email.trim(),
        emailVerificationToken,
        phone,
        agreedTerms: agreedTerms.map((key) => TERMS[key].type), // 서버 TermsType 값으로 보내요 (예: 'SERVICE')
      })
      navigate(PATHS.MYPAGE, { replace: true })//회원가입 -> 자동로그인 -> 마이페이지로 이동
    } catch (error) {
      console.error('회원가입 요청 실패:', error)
      // 이메일 인증 토큰(30분)이 만료됐으면 인증을 다시 하게 해요
      if (error.serverMessage === EMAIL_VERIFICATION_EXPIRED_MESSAGE) setEmailVerificationToken(null)
      // 409면 서버 문구 "이미 사용 중인 아이디입니다." 등
      setFormError(getErrorMessage(error, null, '회원가입에 실패했어요. 다시 시도해 주세요.'))
      setSubmitting(false)
    }
  }

  return (
    <form className={styles.form} onSubmit={handleSubmit}>
      {/* TODO: 아이디 중복 확인 API가 생기면 [중복 확인] 버튼 추가 */}
      <Input
        label="아이디"
        placeholder="로그인할 때 사용할 아이디"
        maxLength={20}
        autoComplete="username"
        autoCapitalize="none"
        value={loginId}
        onChange={(e) => setLoginId(e.target.value)}
        hint="영문 소문자·숫자 4~20자"
        error={errors.loginId}
      />
      <Input
        label="비밀번호"
        type="password"
        placeholder="비밀번호를 입력해 주세요"
        maxLength={PASSWORD_MAX_LENGTH}
        autoComplete="new-password"
        value={password}
        onChange={(e) => setPassword(e.target.value)}
        hint={PASSWORD_HINT}
        error={errors.password}
      />
      <Input
        label="비밀번호 확인"
        type="password"
        placeholder="비밀번호를 한 번 더 입력해 주세요"
        maxLength={PASSWORD_MAX_LENGTH}
        autoComplete="new-password"
        value={passwordConfirm}
        onChange={(e) => setPasswordConfirm(e.target.value)}
        error={errors.passwordConfirm}
      />
      {EMAIL_VERIFICATION_ENABLED ? (
        <SignupEmailVerification
          email={email}
          onEmailChange={changeEmail}
          emailError={errors.email}
          verified={Boolean(emailVerificationToken)}
          onVerified={setEmailVerificationToken}
        />
      ) : (
        <Input
          label="이메일"
          type="email"
          placeholder="runner@runp.kr"
          maxLength={255}
          autoComplete="email"
          value={email}
          onChange={(e) => changeEmail(e.target.value)}
          error={errors.email}
        />
      )}
      <Input
        label="휴대폰 번호"
        type="tel"
        inputMode="numeric"
        placeholder="010-1234-5678"
        autoComplete="tel-national"
        value={phone}
        onChange={(e) => setPhone(formatPhone(e.target.value))}
        error={errors.phone}
      />
      <TermsAgreement
        terms={signupTerms.terms}
        status={signupTerms.status}
        onRetry={signupTerms.retry}
        agreed={agreedTerms}
        onChange={setAgreedTerms}
      />
      {formError && (
        <p className={styles.formError} role="alert">
          {formError}
        </p>
      )}
      <Button type="submit" size="lg" fullWidth disabled={!canSubmit}>
        {submitting ? '가입 중…' : '회원가입'}
      </Button>
    </form>
  )
}
