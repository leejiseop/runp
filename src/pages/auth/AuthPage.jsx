import { useState } from 'react'
import { Navigate, useNavigate, useSearchParams } from 'react-router-dom'
import { Button, Input, PageTitle, Tabs } from '@/components/common'
import { PATHS } from '@/constants/navigation'
import useAuthStore from '@/stores/useAuthStore'
import styles from './AuthPage.module.css'

const AUTH_TABS = [
  { value: 'login', label: '로그인' },
  { value: 'signup', label: '회원가입' },
]

const MIN_PASSWORD_LENGTH = 8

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
    </>
  )
}

function LoginForm() {
  const navigate = useNavigate()
  const login = useAuthStore((state) => state.login)
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const canSubmit = email.trim() && password

  const handleSubmit = (e) => {
    e.preventDefault()
    login({ email: email.trim(), password })
    navigate(PATHS.MYPAGE, { replace: true }) // 뒤로 가기로 로그인 화면에 돌아오지 않게
  }

  return (
    <form className={styles.form} onSubmit={handleSubmit}>
      <Input
        label="이메일"
        type="email"
        placeholder="runner@runp.kr"
        autoComplete="email"
        value={email}
        onChange={(e) => setEmail(e.target.value)}
      />
      <Input
        label="비밀번호"
        type="password"
        placeholder="비밀번호를 입력해 주세요"
        autoComplete="current-password"
        value={password}
        onChange={(e) => setPassword(e.target.value)}
      />
      <Button type="submit" size="lg" fullWidth disabled={!canSubmit}>
        로그인
      </Button>
    </form>
  )
}

function SignupForm() {
  const navigate = useNavigate()
  const signup = useAuthStore((state) => state.signup)
  const [name, setName] = useState('')
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [passwordConfirm, setPasswordConfirm] = useState('')

  // 입력을 시작한 칸만 에러를 보여줘요
  const passwordError = password && password.length < MIN_PASSWORD_LENGTH ? `${MIN_PASSWORD_LENGTH}자 이상 입력해 주세요` : ''
  const confirmError = passwordConfirm && passwordConfirm !== password ? '비밀번호가 일치하지 않아요' : ''
  const canSubmit = name.trim() && email.trim() && password.length >= MIN_PASSWORD_LENGTH && password === passwordConfirm

  const handleSubmit = (e) => {
    e.preventDefault()
    signup({ name: name.trim(), email: email.trim(), password })
    navigate(PATHS.MYPAGE, { replace: true })
  }

  return (
    <form className={styles.form} onSubmit={handleSubmit}>
      <Input
        label="닉네임"
        placeholder="다른 러너에게 보여질 이름"
        maxLength={10}
        autoComplete="nickname"
        value={name}
        onChange={(e) => setName(e.target.value)}
      />
      <Input
        label="이메일"
        type="email"
        placeholder="runner@runp.kr"
        autoComplete="email"
        value={email}
        onChange={(e) => setEmail(e.target.value)}
      />
      <Input
        label="비밀번호"
        type="password"
        placeholder={`${MIN_PASSWORD_LENGTH}자 이상`}
        autoComplete="new-password"
        value={password}
        onChange={(e) => setPassword(e.target.value)}
        error={passwordError}
      />
      <Input
        label="비밀번호 확인"
        type="password"
        placeholder="비밀번호를 한 번 더 입력해 주세요"
        autoComplete="new-password"
        value={passwordConfirm}
        onChange={(e) => setPasswordConfirm(e.target.value)}
        error={confirmError}
      />
      <Button type="submit" size="lg" fullWidth disabled={!canSubmit}>
        회원가입
      </Button>
    </form>
  )
}
