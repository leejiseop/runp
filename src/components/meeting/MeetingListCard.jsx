import { Badge, Button, Card } from '@/components/common'
import { meetingRoomPath } from '@/constants/navigation'
import { getCourse } from '@/stores/useCourseStore'
import { formatDistance, formatPace } from '@/utils/format'
import { formatMeetingDay, getAmPm, getMeetingStatus, isRecruiting } from '@/utils/meeting'
import styles from './MeetingListCard.module.css'

/**
 * 모임 목록용 카드: [시간] [코스 · 지역 · 페이스 · 인원] [상태 + 참가 버튼]
 * @param distanceFromMe  내 위치에서 출발점까지 거리(km). 거리순 정렬일 때만 전달
 * @param joined          내가 참가 중인 모임이면 true → [참가 중] 표시 + [입장] 버튼
 * @param onBlockedJoin   이미 다른 모임에 참가 중일 때 전달 → [참가]를 누르면 이동 대신 이 함수 실행(안내 메시지)
 */
export default function MeetingListCard({ meeting, distanceFromMe, joined = false, onBlockedJoin }) {
  const course = getCourse(meeting.courseId)
  const status = getMeetingStatus(meeting)
  const canJoin = isRecruiting(meeting)

  return (
    <Card className={`${styles.card} ${joined ? styles.joined : ''}`}>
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
        {joined ? <Badge>참가 중</Badge> : <Badge tone={status.tone} variant="soft">{status.label}</Badge>}
        <JoinButton meeting={meeting} joined={joined} canJoin={canJoin} onBlockedJoin={onBlockedJoin} />
      </div>
    </Card>
  )
}

/** 오른쪽 아래 버튼: 상황에 따라 [입장] / [참가] / [보기] */
function JoinButton({ meeting, joined, canJoin, onBlockedJoin }) {
  if (joined) {
    return (
      <Button size="sm" to={meetingRoomPath(meeting.id)}>
        입장
      </Button>
    )
  }
  if (!canJoin) {
    return (
      <Button size="sm" variant="outline" to={meetingRoomPath(meeting.id)}>
        보기
      </Button>
    )
  }
  // 이미 다른 모임에 참가 중이면 이동하지 않고 안내 메시지
  if (onBlockedJoin) {
    return (
      <Button size="sm" onClick={onBlockedJoin}>
        참가
      </Button>
    )
  }
  return (
    <Button size="sm" to={meetingRoomPath(meeting.id)}>
      참가
    </Button>
  )
}
