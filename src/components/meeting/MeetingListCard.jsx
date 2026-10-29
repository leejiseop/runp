import { Badge, Button, Card } from '@/components/common'
import { meetingRoomPath } from '@/constants/navigation'
import { formatPace } from '@/utils/format'
import { formatMeetingDay, getAmPm } from '@/utils/meeting'
import styles from './MeetingListCard.module.css'

/** 서버 모집 상태 → 배지 */
const RECRUITMENT_BADGES = {
  RECRUITING: { label: '모집중', tone: 'primary' },
  FULL: { label: '마감', tone: 'gray' },
}

/** "05:30" → 6'30" 모양, 없으면 자율 */
const toPaceLabel = (goalPace) => {
  if (!goalPace) return '자율 페이스'
  const [min, sec] = goalPace.split(':').map(Number)
  return `${formatPace(min * 60 + sec)}/km`
}

/**
 * 모임 목록용 카드: [날짜·시간] [모임명 · 코스 · 지역 · 페이스 · 인원] [상태 + 참가 버튼]
 * @param crew  모임 목록 API(GET /api/crews/crewsList)의 crews[] 항목
 */
export default function MeetingListCard({ crew }) {
  // crewDate 는 서울 시간 "2026-10-25T07:30:00" → 날짜·시간을 글자 그대로 잘라 써요
  const date = crew.crewDate.slice(0, 10)
  const time = crew.crewDate.slice(11, 16)
  const badge = RECRUITMENT_BADGES[crew.recruitmentStatus] ?? RECRUITMENT_BADGES.FULL
  const canJoin = crew.recruitmentStatus === 'RECRUITING'

  const metaItems = [crew.locationName, toPaceLabel(crew.goalPace)]
  if (crew.mannerLimit !== null) metaItems.push(`매너 ${crew.mannerLimit}점 이상`)

  return (
    <Card className={styles.card}>
      <div className={styles.when}>
        <span className={styles.day}>{formatMeetingDay(date)}</span>
        <strong className={styles.time}>{time}</strong>
        <span className={styles.ampm}>{getAmPm(time)}</span>
      </div>

      <div className={styles.info}>
        <h3 className={styles.title}>{crew.crewName}</h3>
        <p className={styles.course}>{crew.courseName}</p>
        {/* 줄이 넘치면 항목 단위로 줄바꿈 ("매너 40점 이상"이 중간에 끊기지 않게) */}
        <p className={styles.meta}>
          {metaItems.map((item, index) => (
            <span key={item} className={styles.metaItem}>
              {index > 0 && ' · '}
              {item}
            </span>
          ))}
        </p>
        <p className={styles.count}>
          {crew.currentParticipants}/{crew.maxParticipants}명
        </p>
        {/* 누가 차단한 사람인지는 서버가 알려주지 않아요 */}
        {crew.hasBlockedParticipant && <p className={styles.blocked}>내가 차단한 러너가 참가 중이에요</p>}
      </div>

      <div className={styles.side}>
        <Badge tone={badge.tone} variant="soft">
          {badge.label}
        </Badge>
        {canJoin && (
          <Button size="sm" to={meetingRoomPath(crew.crewId)}>
            참가
          </Button>
        )}
      </div>
    </Card>
  )
}
