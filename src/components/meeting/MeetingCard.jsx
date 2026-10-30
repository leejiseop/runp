import { Link } from 'react-router-dom'
import { Badge, Card, StatItem } from '@/components/common'
import { RECRUITMENT_BADGES } from '@/constants/meeting'
import { meetingRoomPath } from '@/constants/navigation'
import { formatGoalPace, formatMeetingDay, getAmPm } from '@/utils/meeting'
import styles from './MeetingCard.module.css'

/**
 * 모임 카드 (홈 가로 스크롤용): [러닝 시작 날짜·시간 + 상태] [모임명 · 코스 · 지역] [페이스 · 인원]
 * 카드 아무 곳이나 누르면 모임방으로 이동합니다.
 * @param crew  모임 목록 API(GET /api/crews/crewsList)의 crews[] 항목
 */
export default function MeetingCard({ crew }) {
  // crewDate 는 서울 시간 "2026-10-25T07:30:00" → 날짜·시간을 글자 그대로 잘라 써요
  const date = crew.crewDate.slice(0, 10)
  const time = crew.crewDate.slice(11, 16)
  const badge = RECRUITMENT_BADGES[crew.recruitmentStatus] ?? RECRUITMENT_BADGES.FULL

  return (
    <Card className={styles.card}>
      <div className={styles.top}>
        <p className={styles.start}>
          <span className={styles.day}>{formatMeetingDay(date)}</span>
          <span className={styles.ampm}>{getAmPm(time)}</span>
          <strong className={styles.time}>{time}</strong>
          <span className={styles.day}>출발</span>
        </p>
        <Badge tone={badge.tone}>{badge.label}</Badge>
      </div>
      <h3 className={styles.title}>
        <Link to={meetingRoomPath(crew.crewId)} className={styles.link}>
          {crew.crewName}
        </Link>
      </h3>
      <p className={styles.meta}>
        {crew.courseName} · {crew.locationName}
      </p>
      <div className={styles.stats}>
        <StatItem icon="clock">{formatGoalPace(crew.goalPace)}</StatItem>
        <StatItem icon="user">
          {crew.currentParticipants}/{crew.maxParticipants}
        </StatItem>
      </div>
    </Card>
  )
}
