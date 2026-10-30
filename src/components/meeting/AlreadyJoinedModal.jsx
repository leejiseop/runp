import { useNavigate } from 'react-router-dom'
import { Button, Modal } from '@/components/common'
import { meetingRoomPath } from '@/constants/navigation'
import styles from './AlreadyJoinedModal.module.css'

/**
 * "이미 참가 중인 모임이 있어요" 안내 (모임은 한 번에 하나만 참가 가능)
 * @param myMeetingId  참가 중인 모임 ID. 모르면(서버 ALREADY_IN_OTHER_CREW 는 ID 를 주지 않아요) [참가 중인 모임 보기]를 숨겨요
 */
export default function AlreadyJoinedModal({ open, onClose, myMeetingId }) {
  const navigate = useNavigate()

  return (
    <Modal
      open={open}
      onClose={onClose}
      title="이미 참가 중인 모임이 있어요"
      footer={
        <div className={styles.buttons}>
          <Button variant="outline" fullWidth onClick={onClose}>
            닫기
          </Button>
          {myMeetingId != null && (
            <Button fullWidth onClick={() => navigate(meetingRoomPath(myMeetingId))}>
              참가 중인 모임 보기
            </Button>
          )}
        </div>
      }
    >
      <p className={styles.message}>
        모임은 한 번에 하나만 참가할 수 있어요.
        <br />
        참가 중인 모임이 끝나거나 참가를 취소한 뒤 다시 시도해주세요.
      </p>
    </Modal>
  )
}
