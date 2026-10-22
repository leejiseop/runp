import { Badge, Button, Card } from '@/components/common'
import { meetingRoomPath } from '@/constants/navigation'
import { getCourse } from '@/stores/useCourseStore'
import { formatDistance, formatPace } from '@/utils/format'
import { formatMeetingDay, getAmPm, getMeetingStatus, isRecruiting } from '@/utils/meeting'
import styles from './MeetingListCard.module.css'

/**
 * 모임 목록용 카드: [시간] [코스 · 지역 · 페이스 · 인원] [상태 + 참가 버튼]
 * @param distanceFromMe  내 위치에서 출발점까지 거리(km). 거리순 정렬일 때만 전달
 */
export default function MeetingListCard({ meeting, distanceFromMe }) {
  const course = getCourse(meeting.courseId)
  const status = getMeetingStatus(meeting)
  const canJoin = isRecruiting(meeting)

  return (
    <Card className={styles.card}>
      <div className={styles.when}>
        <span className={styles.day}>{formatMeetingDay(meeting.date)}</span>
        <strong className={styles.time}>{meeting.time}</strong>
        <span className={styles.ampm}>{getAmPm(meeting.time)}</span>
      </div>

      <div className={styles.info}>
        <h3 className={styles.title}>{course.title}</h3>
        <p className={styles.meta}>
          {course.district} · {formatDistance(course.distanceKm)} · {formatPace(meeting.paceSec)}/km
        </p>
        {distanceFromMe !== undefined && <p className={styles.meta}>내 위치에서 {distanceFromMe.toFixed(1)}km</p>}
        <p className={styles.count}>
          {meeting.participants.length}/{meeting.max}명
        </p>
      </div>

      <div className={styles.side}>
        <Badge tone={status.tone} variant="soft">
          {status.label}
        </Badge>
        <Button size="sm" variant={canJoin ? 'primary' : 'outline'} to={meetingRoomPath(meeting.id)}>
          {canJoin ? '참가' : '보기'}
        </Button>
      </div>
    </Card>
  )
}
