import { useEffect, useState } from 'react'

/**
 * 이메일 인증번호 남은 시간 (회원가입 · 아이디 찾기 · 비밀번호 찾기 공통)
 * 인증번호를 보낸 뒤 start(서버 응답 { expiresIn, resendAvailableIn }) 를 부르면 1초마다 다시 계산해요.
 *
 * sent: 인증번호를 보냈는지
 * remaining: 인증번호를 쓸 수 있는 남은 초 (0이면 만료)
 * resendIn: [다시 받기]를 누를 수 있을 때까지 남은 초
 */
export default function useEmailCodeTimer() {
  const [deadline, setDeadline] = useState(null) // { expiresAt, resendAt } (ms)
  const [now, setNow] = useState(() => Date.now())

  useEffect(() => {
    if (!deadline) return undefined
    const timer = setInterval(() => {
      const current = Date.now()
      setNow(current)
      if (current >= deadline.expiresAt) clearInterval(timer) // 만료되면 더 셀 필요가 없어요
    }, 1000)
    return () => clearInterval(timer)
  }, [deadline])

  const start = ({ expiresIn, resendAvailableIn }) => {
    const sentAt = Date.now()
    setNow(sentAt)
    setDeadline({ expiresAt: sentAt + expiresIn * 1000, resendAt: sentAt + resendAvailableIn * 1000 })
  }

  const secondsUntil = (time) => (deadline ? Math.max(0, Math.ceil((time - now) / 1000)) : 0)

  return {
    sent: deadline !== null,
    remaining: secondsUntil(deadline?.expiresAt),
    resendIn: secondsUntil(deadline?.resendAt),
    start,
    reset: () => setDeadline(null), // 이메일을 고쳐서 인증번호를 다시 받아야 할 때
  }
}
