import { useState } from 'react'
import { abandonRun } from '@/api/runningRecords'
import { getErrorMessage } from '@/api/client'
import { Button, Modal, Notice } from '@/components/common'
import { formatDayTime } from '@/utils/format'
import styles from './ActiveRunNotice.module.css'

// 포기가 이 코드로 실패하면 이미 끝난 상태라 안내를 닫아요 (404 이미 정리됨 · 409 이미 종료)
const ALREADY_RESOLVED_STATUS = [404, 409]
const ABANDON_ERROR_MESSAGES = {
  NOT_MY_RUNNING_RECORD: '내 러닝 기록이 아니에요.',
}

/**
 * 서버에 남아 있는 진행 중 러닝 안내 + [정리하고 다시 시작]
 * 이 기기에 경로·거리가 없어서 이어 달릴 수는 없어요. 정리(포기)하면 기록에 남지 않고 새로 시작할 수 있어요
 *
 * @param active    진행 중 기록 { runningRecordId, crewId, courseName, startedAt }
 * @param crewId    지금 보고 있는 모임 (같은 모임이면 "진행 중이던 러닝", 아니면 "다른 모임 러닝")
 * @param onResolved 정리됐거나 이미 정리·종료된 상태일 때 (안내 닫기)
 */
export default function ActiveRunNotice({ active, crewId, onResolved }) {
  const [confirmOpen, setConfirmOpen] = useState(false)
  const [submitting, setSubmitting] = useState(false)
  const [error, setError] = useState('')
  const sameCrew = active.crewId !== null && active.crewId === crewId

  const handleAbandon = async () => {
    setSubmitting(true)
    setError('')
    try {
      await abandonRun(active.runningRecordId)
      setConfirmOpen(false)
      onResolved()
    } catch (e) {
      if (ALREADY_RESOLVED_STATUS.includes(e?.status)) {
        setConfirmOpen(false)
        onResolved()
        return
      }
      setError(getErrorMessage(e, ABANDON_ERROR_MESSAGES, '러닝을 정리하지 못했어요. 잠시 후 다시 시도해 주세요.'))
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <>
      <Notice tone="info" title={sameCrew ? '진행 중이던 러닝이 있어요' : '다른 모임 러닝이 진행 중이에요'}>
        <span className={styles.body}>
          {active.courseName ?? '모임 러닝'} · {formatDayTime(active.startedAt)} 시작
          <br />
          이 기기에 기록이 없어 이어서 달릴 수 없어요. 정리하면 새로 시작할 수 있어요.
        </span>
        <Button size="sm" variant="outline" className={styles.button} onClick={() => setConfirmOpen(true)}>
          정리하고 다시 시작
        </Button>
        {error && (
          <span className={styles.error} role="alert">
            {error}
          </span>
        )}
      </Notice>

      <Modal
        open={confirmOpen}
        onClose={() => !submitting && setConfirmOpen(false)}
        title="진행 중이던 러닝을 정리할까요?"
        footer={
          <div className={styles.modalButtons}>
            <Button variant="outline" fullWidth onClick={() => setConfirmOpen(false)} disabled={submitting}>
              취소
            </Button>
            <Button variant="danger" fullWidth onClick={handleAbandon} disabled={submitting}>
              {submitting ? '정리하는 중…' : '정리하기'}
            </Button>
          </div>
        }
      >
        <p className={styles.confirm}>정리한 러닝은 기록에 남지 않아요. 정리한 뒤 새로 시작할 수 있어요.</p>
      </Modal>
    </>
  )
}
