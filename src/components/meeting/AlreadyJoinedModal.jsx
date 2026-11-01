import { useNavigate } from 'react-router-dom'
import { Button, Modal } from '@/components/common'
import { meetingRoomPath } from '@/constants/navigation'
import styles from './AlreadyJoinedModal.module.css'

/**
 * 서버 ALREADY_IN_OTHER_CREW 안내: 여러 모임에 참가할 수 있지만, 참가 중인 모임과 출발 시간이 4시간 이상 차이 나야 해요
 * @param myMeetingId  참가 중인 모임 ID. 모르면(서버 ALREADY_IN_OTHER_CREW 는 ID 를 주지 않아요) [참가 중인 모임 보기]를 숨겨요
 */
export default function AlreadyJoinedModal({ open, onClose, myMeetingId }) {
  const navigate = useNavigate()

  return (
    <Modal
      open={open}
      onClose={onClose}
      title="참가 중인 모임과 시간이 가까워요"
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
        참가 중인 모임과 출발 시간이 4시간 이상 차이 나는 모임만 참가할 수 있어요.
        <br />
        다른 시간대의 모임을 골라 주세요.
      </p>
    </Modal>
  )
}
