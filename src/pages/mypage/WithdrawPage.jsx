import { useState } from 'react'
import { Navigate, useNavigate } from 'react-router-dom'
import { getErrorMessage } from '@/api/client'
import { withdraw } from '@/api/members'
import { Button, Card, Checkbox, Input, Modal, Notice } from '@/components/common'
import Icon from '@/components/icons/Icon'
import SubHeader from '@/components/layout/SubHeader'
import { PATHS } from '@/constants/navigation'
import { PASSWORD_MAX_LENGTH } from '@/constants/user'
import useAuthStore from '@/stores/useAuthStore'
import styles from './WithdrawPage.module.css'

const WITHDRAW_FAILED_MESSAGE = '탈퇴하지 못했어요. 다시 시도해 주세요.'

// 탈퇴 전에 알려줄 내용 — 서버 동작(runp-api MemberService.withdraw)과 맞춰요
const NOTICES = [
  '탈퇴하면 계정을 되살릴 수 없어요.',
  '아이디·이메일·휴대폰 번호는 알아볼 수 없게 바꿔서 보관해요.',
  '만든 코스, 쓴 후기, 러닝 기록은 지워지지 않고 남아요.',
  '같은 아이디와 이메일로 다시 가입할 수 있지만, 매너점수는 처음부터 시작해요.',
]

/** 회원 탈퇴: 마이페이지 [회원 탈퇴]에서 들어와요 (/mypage/withdraw) */
export default function WithdrawPage() {
  const navigate = useNavigate()
  const isLoggedIn = useAuthStore((state) => state.user !== null)
  const clearAuth = useAuthStore((state) => state.clear)
  // 소셜 로그인으로 가입해 비밀번호가 없는 회원은 비밀번호 없이 탈퇴해요 (예전에 저장된 user 에는 값이 없어서 있다고 봐요)
  const hasPassword = useAuthStore((state) => state.user?.hasPassword !== false)
  const [agreed, setAgreed] = useState(false)
  const [password, setPassword] = useState('')
  const [confirmOpen, setConfirmOpen] = useState(false) // "정말 탈퇴할까요?" 확인 창
  const [submitting, setSubmitting] = useState(false)
  const [formError, setFormError] = useState('')
  const [done, setDone] = useState(false) // 탈퇴 완료 안내 창

  // 로그인 전에 주소로 바로 들어온 경우 (탈퇴 완료 안내 중에는 그대로 둬요)
  if (!isLoggedIn && !done) return <Navigate to={PATHS.LOGIN} replace />

  const canSubmit = agreed && (password || !hasPassword) && !submitting

  const handleSubmit = (e) => {
    e.preventDefault()
    setFormError('')
    setConfirmOpen(true)
  }

  const confirmWithdraw = async () => {
    setSubmitting(true)
    try {
      await withdraw(hasPassword ? { password } : {})
      setConfirmOpen(false)
      setDone(true)
    } catch (error) {
      setConfirmOpen(false)
      // 400(비밀번호가 틀림)이면 서버 문구를, 그 밖의 오류는 기본 문구를 보여줘요
      setFormError(getErrorMessage(error, error.status === 400 ? null : {}, WITHDRAW_FAILED_MESSAGE))
    } finally {
      setSubmitting(false)
    }
  }

  // 홈으로 먼저 이동한 뒤 로그인 상태를 지워요 (먼저 지우면 이 화면이 로그인 화면으로 보내요)
  const finish = () => {
    navigate(PATHS.HOME, { replace: true })
    clearAuth()
  }

  return (
    <>
      <SubHeader title="회원 탈퇴" />

      <div className={styles.page}>
        <Notice tone="warning" title="탈퇴하기 전에 확인해 주세요" />

        <Card>
          <ul className={styles.notices}>
            {NOTICES.map((text) => (
              <li key={text} className={styles.noticeItem}>
                <Icon name="info" size={16} className={styles.noticeIcon} />
                {text}
              </li>
            ))}
          </ul>
        </Card>

        <form className={styles.form} onSubmit={handleSubmit}>
          <Checkbox label="안내 내용을 모두 확인했어요" checked={agreed} onChange={setAgreed} />
          {hasPassword && (
            <Input
              label="비밀번호"
              type="password"
              placeholder="지금 쓰고 있는 비밀번호"
              maxLength={PASSWORD_MAX_LENGTH}
              autoComplete="current-password"
              value={password}
              onChange={(e) => setPassword(e.target.value)}
              hint="본인 확인을 위해 비밀번호를 한 번 더 입력해 주세요"
            />
          )}
          {formError && (
            <p className={styles.formError} role="alert">
              {formError}
            </p>
          )}
          <Button type="submit" variant="danger" size="lg" fullWidth disabled={!canSubmit}>
            탈퇴하기
          </Button>
        </form>
      </div>

      <Modal
        open={confirmOpen}
        onClose={() => !submitting && setConfirmOpen(false)}
        title="정말 탈퇴할까요?"
        footer={
          <div className={styles.modalButtons}>
            <Button variant="outline" fullWidth onClick={() => setConfirmOpen(false)} disabled={submitting}>
              취소
            </Button>
            <Button variant="danger" fullWidth onClick={confirmWithdraw} disabled={submitting}>
              {submitting ? '탈퇴 중…' : '탈퇴하기'}
            </Button>
          </div>
        }
      >
        <p className={styles.modalText}>탈퇴하면 이 계정으로 다시 로그인할 수 없고, 되돌릴 수 없어요.</p>
      </Modal>

      <Modal
        open={done}
        onClose={finish}
        title="탈퇴가 완료됐어요"
        footer={
          <Button fullWidth onClick={finish}>
            확인
          </Button>
        }
      >
        <p className={styles.modalText}>그동안 런팟과 함께 달려 주셔서 고마워요.</p>
      </Modal>
    </>
  )
}
