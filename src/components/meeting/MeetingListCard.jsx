import { Badge, Button, Card } from '@/components/common'
import { RECRUITMENT_BADGES } from '@/constants/meeting'
import { formatGoalPace, formatMeetingDay, getAmPm } from '@/utils/meeting'
import styles from './MeetingListCard.module.css'

/** 거리순일 때 받는 거리(m) → "350m" / "1.2km" */
const toDistanceLabel = (meters) => (meters < 1000 ? `${meters}m` : `${(meters / 1000).toFixed(1)}km`)

/** 모임명은 "코스명 10/30 06:30" 으로 만들어져요 → 목록에선 뒤의 날짜·시간을 떼고 보여줘요 */
const toTitle = (crewName) => crewName.replace(/\s+\d{1,2}\/\d{1,2}\s+\d{1,2}:\d{2}$/, '')

/**
 * 모임 목록용 카드: [날짜·시간] [모임명 · 지역 · 페이스 · 인원] [상태 + 버튼]
 * 버튼 자리 (위에서부터 먼저 맞는 것)
 * - 참가확정시간 지남(CLOSED): [마감] (참가 여부와 상관없이, 누를 수 없음)
 * - 내가 참가 중(joined): [참가중] → onCancel (참가 취소 확인)
 * - 모집중(RECRUITING): [참가] → onJoin
 * - 정원 참(FULL): [마감] (누를 수 없음)
 * @param crew    모임 목록 API(GET /api/crews/crewsList)의 crews[]·myCrews[] 항목
 * @param onOpen  있으면 카드 본문(날짜·정보)을 눌러 대기화면으로 가요 (참가 중인 모임 칸)
 */
export default function MeetingListCard({ crew, onJoin, onCancel, onOpen, joining = false, disabled = false }) {
  // crewDate 는 서울 시간 "2026-10-25T07:30:00" → 날짜·시간을 글자 그대로 잘라 써요
  const date = crew.crewDate.slice(0, 10)
  const time = crew.crewDate.slice(11, 16)
  const title = toTitle(crew.crewName)
  const badge = RECRUITMENT_BADGES[crew.recruitmentStatus] ?? RECRUITMENT_BADGES.FULL

  const metaItems = [crew.locationName, formatGoalPace(crew.goalPace)]
  if (crew.mannerLimit !== null) metaItems.push(`매너 ${crew.mannerLimit}점 이상`)

  // 기본은 [마감]: 참가확정시간 지남(CLOSED)은 참가 여부와 상관없이, 정원 참(FULL)은 참가하지 않은 사람에게
  let action = (
    <Button size="sm" disabled>
      마감
    </Button>
  )
  if (crew.recruitmentStatus !== 'CLOSED' && crew.joined) {
    action = (
      <Button size="sm" className={styles.joined} onClick={() => onCancel?.(crew)} disabled={disabled}>
        참가중
      </Button>
    )
  } else if (crew.recruitmentStatus === 'RECRUITING') {
    action = (
      <Button size="sm" onClick={() => onJoin?.(crew)} disabled={joining || disabled}>
        {joining ? '참가 중…' : '참가'}
      </Button>
    )
  }

  const body = (
    <>
      <div className={styles.when}>
        <span className={styles.day}>{formatMeetingDay(date)}</span>
        <strong className={styles.time}>{time}</strong>
        <span className={styles.ampm}>{getAmPm(time)}</span>
      </div>

      <div className={styles.info}>
        <h3 className={styles.title}>{title}</h3>
        {/* 줄이 넘치면 항목 단위로 줄바꿈 ("매너 40점 이상"이 중간에 끊기지 않게) */}
        <p className={styles.meta}>
          {metaItems.map((item, index) => (
            <span key={item} className={styles.metaItem}>
              {index > 0 && ' · '}
              {item}
            </span>
          ))}
        </p>
        {crew.distanceMeters != null && (
          <p className={styles.meta}>내 위치에서 {toDistanceLabel(crew.distanceMeters)}</p>
        )}
        <p className={styles.count}>
          {crew.currentParticipants}/{crew.maxParticipants}명
        </p>
        {/* 누가 차단한 사람인지는 서버가 알려주지 않아요 */}
        {crew.hasBlockedParticipant && <p className={styles.blocked}>내가 차단한 러너가 참가 중이에요</p>}
      </div>
    </>
  )

  return (
    <Card className={styles.card}>
      {onOpen ? (
        <button type="button" className={styles.body} onClick={() => onOpen(crew)} aria-label={`${title} 대기화면으로 이동`}>
          {body}
        </button>
      ) : (
        <div className={styles.body}>{body}</div>
      )}

      <div className={styles.side}>
        <Badge tone={badge.tone} variant="soft">
          {badge.label}
        </Badge>
        {action}
      </div>
    </Card>
  )
}
