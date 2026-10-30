import { Badge, Button, Card } from '@/components/common'
import { RECRUITMENT_BADGES } from '@/constants/meeting'
import { formatGoalPace, formatMeetingDay, getAmPm } from '@/utils/meeting'
import styles from './MeetingListCard.module.css'

/**
 * 모임 목록용 카드: [날짜·시간] [모임명 · 코스 · 지역 · 페이스 · 인원] [상태 + 참가 버튼]
 * @param crew     모임 목록 API(GET /api/crews/crewsList)의 crews[] 항목
 * @param onJoin   [참가]를 누르면 crew 를 넘겨 불러요 (참가 API 호출·이동은 목록 화면에서)
 * @param joining  이 모임에 참가 요청을 보내는 중인지 (버튼을 막아요)
 * @param disabled 다른 모임에 참가 요청 중이라 누를 수 없는지
 */
export default function MeetingListCard({ crew, onJoin, joining = false, disabled = false }) {
  // crewDate 는 서울 시간 "2026-10-25T07:30:00" → 날짜·시간을 글자 그대로 잘라 써요
  const date = crew.crewDate.slice(0, 10)
  const time = crew.crewDate.slice(11, 16)
  const badge = RECRUITMENT_BADGES[crew.recruitmentStatus] ?? RECRUITMENT_BADGES.FULL
  const canJoin = crew.recruitmentStatus === 'RECRUITING'

  const metaItems = [crew.locationName, formatGoalPace(crew.goalPace)]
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
          <Button size="sm" onClick={() => onJoin(crew)} disabled={joining || disabled}>
            {joining ? '참가 중…' : '참가'}
          </Button>
        )}
      </div>
    </Card>
  )
}
