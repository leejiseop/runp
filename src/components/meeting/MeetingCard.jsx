import { Link } from 'react-router-dom'
import { Badge, Card, MapThumbnail, StatItem } from '@/components/common'
import { meetingRoomPath } from '@/constants/navigation'
import { getCourse } from '@/stores/useCourseStore'
import { formatDistance, formatPace } from '@/utils/format'
import { formatMeetingDate, getMeetingStatus, isRecruiting } from '@/utils/meeting'
import styles from './MeetingCard.module.css'

/** 모임 카드. 카드 아무 곳이나 누르면 모임방으로 이동합니다. */
export default function MeetingCard({ meeting }) {
  const course = getCourse(meeting.courseId)
  const status = getMeetingStatus(meeting)

  return (
    <Card padding="none" className={`${styles.card} ${isRecruiting(meeting) ? '' : styles.dimmed}`}>
      <MapThumbnail seed={course.mapSeed} points={course.points} height={110}>
        <Badge tone={status.tone}>{status.label}</Badge>
      </MapThumbnail>
      <div className={styles.body}>
        <h3 className={styles.title}>
          <Link to={meetingRoomPath(meeting.id)} className={styles.link}>
            {course.title}
          </Link>
        </h3>
        <p className={styles.meta}>
          서울 · {course.district} · {formatMeetingDate(meeting.date, meeting.time)}
        </p>
        <div className={styles.stats}>
          <StatItem icon="route">{formatDistance(course.distanceKm)}</StatItem>
          <StatItem icon="clock">{formatPace(meeting.paceSec)}</StatItem>
          <StatItem icon="user">
            {meeting.participants.length}/{meeting.max}
          </StatItem>
        </div>
      </div>
    </Card>
  )
}
