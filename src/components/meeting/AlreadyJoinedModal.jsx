import { useNavigate } from 'react-router-dom'
import { Button, Modal } from '@/components/common'
import { meetingRoomPath } from '@/constants/navigation'
import styles from './AlreadyJoinedModal.module.css'

/**
 * 서버 ALREADY_IN_OTHER_CREW 안내: 모임은 한 번에 하나만 참가할 수 있어요.
 * 참가 중인 모임을 완주하면 바로, 아니면 그 모임의 약속 시간 4시간 뒤에 다음 모임에 참가할 수 있어요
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
        참가 중인 모임을 완주하거나, 약속 시간 4시간이 지난 뒤 참가할 수 있어요.
      </p>
    </Modal>
  )
}
