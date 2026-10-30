import { useState } from 'react'
import { Button, Modal } from '@/components/common'
import TermsDocument from '@/components/terms/TermsDocument'
import styles from './LocationConsentModal.module.css'

// 약관 전문을 열지 않아도 알 수 있게 핵심만 먼저 보여줘요 (위치기반서비스 이용약관 제3조·제5조·제7조 요약)
const SUMMARY = [
  '달린 경로와 거리를 기록하고, 모임 출발 위치와 완주 여부를 확인하는 데 써요.',
  '확인에 쓴 위치는 저장하지 않아요. 새 코스로 등록할 때만 달린 경로가 코스로 저장돼요.',
  '[마이페이지 > 약관 동의 관리]에서 언제든 동의를 철회할 수 있어요.',
]

/**
 * 위치기반서비스 이용약관 동의 모달 — GPS 코스 생성·모임 러닝을 시작할 때 그 화면 위에 띄워요
 * (동의 페이지로 이동하면 하던 흐름이 끊겨서 모달로 받아요)
 * @param open     열림 여부
 * @param onClose  [취소]·바깥 클릭
 * @param onAgree  [동의하고 시작하기] → Promise<string | null> (실패하면 보여줄 문구, useLocationConsent 의 agree)
 * @param onAgreed 동의를 저장한 뒤 이어서 할 일 (예: 다음 화면으로 이동)
 */
export default function LocationConsentModal({ open, onClose, onAgree, onAgreed }) {
  const [showFull, setShowFull] = useState(false)
  const [submitting, setSubmitting] = useState(false)
  const [error, setError] = useState('')

  const close = () => {
    setError('')
    setShowFull(false)
    onClose()
  }

  const confirm = async () => {
    setSubmitting(true)
    setError('')
    const message = await onAgree()
    setSubmitting(false)
    if (message) {
      setError(message)
      return
    }
    setShowFull(false)
    onAgreed()
  }

  return (
    <Modal
      open={open}
      onClose={close}
      title="위치 정보 이용 동의"
      size={showFull ? 'full' : 'auto'}
      footer={
        <div className={styles.buttons}>
          <Button variant="outline" fullWidth onClick={close} disabled={submitting}>
            취소
          </Button>
          <Button fullWidth onClick={confirm} disabled={submitting}>
            {submitting ? '저장 중…' : '동의하고 시작하기'}
          </Button>
        </div>
      }
    >
      <p className={styles.lead}>이 기능은 내 위치를 사용해요. 위치기반서비스 이용약관에 동의해야 시작할 수 있어요.</p>
      <ul className={styles.summary}>
        {SUMMARY.map((line) => (
          <li key={line}>{line}</li>
        ))}
      </ul>
      {showFull ? (
        <div className={styles.full}>
          <TermsDocument type="LOCATION" />
        </div>
      ) : (
        <button type="button" className={styles.view} onClick={() => setShowFull(true)}>
          약관 전문 보기
        </button>
      )}
      {error && (
        <p className={styles.formError} role="alert">
          {error}
        </p>
      )}
    </Modal>
  )
}
