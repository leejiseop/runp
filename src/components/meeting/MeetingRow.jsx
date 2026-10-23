import { Button, Card } from '@/components/common'
import { meetingRoomPath } from '@/constants/navigation'
import { formatPace } from '@/utils/format'
import { formatMeetingDate } from '@/utils/meeting'
import styles from './MeetingRow.module.css'

/** 한 줄짜리 모임 카드 (코스 상세의 "이 코스에서 모집중") */
export default function MeetingRow({ meeting }) {
  return (
    <Card className={styles.row}>
      <div className={styles.info}>
        <p className={styles.time}>{formatMeetingDate(meeting.date, meeting.time)}</p>
        <p className={styles.sub}>
          목표 페이스 {formatPace(meeting.paceSec)}/km · 방장 {meeting.host}
        </p>
      </div>
      <span className={styles.count}>
        {meeting.participants.length}/{meeting.max}명
      </span>
      <Button size="sm" to={meetingRoomPath(meeting.id)}>
        참가
      </Button>
    </Card>
  )
}
