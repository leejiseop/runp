import { useState } from 'react'
import { Navigate, useNavigate } from 'react-router-dom'
import { getErrorMessage } from '@/api/client'
import { changePassword } from '@/api/members'
import { Button, Input, Modal } from '@/components/common'
import SubHeader from '@/components/layout/SubHeader'
import { PATHS } from '@/constants/navigation'
import { PASSWORD_HINT, PASSWORD_MAX_LENGTH, PASSWORD_RULE, PASSWORD_RULE_ERROR } from '@/constants/user'
import useAuthStore from '@/stores/useAuthStore'
import styles from './PasswordChangePage.module.css'

const CHANGE_FAILED_MESSAGE = '비밀번호를 변경하지 못했어요. 다시 시도해 주세요.'

/** 비밀번호 변경: 마이페이지 [사용자 정보 수정]에서 들어와요 (/mypage/password) */
export default function PasswordChangePage() {
  const navigate = useNavigate()
  const isLoggedIn = useAuthStore((state) => state.user !== null)
  const [currentPassword, setCurrentPassword] = useState('')
  const [newPassword, setNewPassword] = useState('')
  const [newPasswordConfirm, setNewPasswordConfirm] = useState('')
  const [submitting, setSubmitting] = useState(false) // 요청 중에는 버튼을 막아 두 번 보내지 않게
  const [formError, setFormError] = useState('')
  const [done, setDone] = useState(false) // 변경 완료 안내 모달

  // 로그인 전에 주소로 바로 들어온 경우
  if (!isLoggedIn) return <Navigate to={PATHS.LOGIN} replace />

  // 입력을 시작한 칸만 검사해요
  const errors = {
    newPassword: !newPassword
      ? ''
      : !PASSWORD_RULE.test(newPassword)
        ? PASSWORD_RULE_ERROR
        : newPassword === currentPassword
          ? '현재 비밀번호와 다른 비밀번호를 입력해 주세요'
          : '',
    newPasswordConfirm: newPasswordConfirm && newPasswordConfirm !== newPassword ? '비밀번호가 일치하지 않아요' : '',
  }
  const allFilled = currentPassword && newPassword && newPasswordConfirm
  const noErrors = Object.values(errors).every((error) => !error)
  const canSubmit = allFilled && noErrors && !submitting

  const handleSubmit = async (e) => {
    e.preventDefault()
    setSubmitting(true)
    setFormError('')
    try {
      await changePassword({ currentPassword, newPassword })
      setDone(true)
    } catch (error) {
      // 400(현재 비밀번호가 틀림 등)이면 서버 문구를, 그 밖의 오류는 기본 문구를 보여줘요
      // ({} 를 넘기면 서버 문구 대신 CHANGE_FAILED_MESSAGE 가 나가요. 서버에 연결하지 못한 경우는 연결 실패 문구)
      setFormError(getErrorMessage(error, error.status === 400 ? null : {}, CHANGE_FAILED_MESSAGE))
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <>
      <SubHeader title="비밀번호 변경" />
      <form className={styles.form} onSubmit={handleSubmit}>
        <Input
          label="현재 비밀번호"
          type="password"
          placeholder="지금 쓰고 있는 비밀번호"
          maxLength={PASSWORD_MAX_LENGTH}
          autoComplete="current-password"
          value={currentPassword}
          onChange={(e) => setCurrentPassword(e.target.value)}
        />
        <Input
          label="새 비밀번호"
          type="password"
          placeholder="새 비밀번호를 입력해 주세요"
          maxLength={PASSWORD_MAX_LENGTH}
          autoComplete="new-password"
          value={newPassword}
          onChange={(e) => setNewPassword(e.target.value)}
          hint={PASSWORD_HINT}
          error={errors.newPassword}
        />
        <Input
          label="새 비밀번호 확인"
          type="password"
          placeholder="새 비밀번호를 한 번 더 입력해 주세요"
          maxLength={PASSWORD_MAX_LENGTH}
          autoComplete="new-password"
          value={newPasswordConfirm}
          onChange={(e) => setNewPasswordConfirm(e.target.value)}
          error={errors.newPasswordConfirm}
        />
        {formError && (
          <p className={styles.formError} role="alert">
            {formError}
          </p>
        )}
        <Button type="submit" size="lg" fullWidth disabled={!canSubmit}>
          {submitting ? '변경 중…' : '비밀번호 변경'}
        </Button>
      </form>

      <Modal
        open={done}
        onClose={() => navigate(PATHS.MYPAGE, { replace: true })}
        title="비밀번호를 변경했어요"
        footer={
          <Button fullWidth onClick={() => navigate(PATHS.MYPAGE, { replace: true })}>
            확인
          </Button>
        }
      >
        <p className={styles.modalText}>다음 로그인부터 새 비밀번호를 사용해 주세요.</p>
      </Modal>
    </>
  )
}
