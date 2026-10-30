import { useEffect, useState } from 'react'
import { useParams } from 'react-router-dom'
import { Avatar, Badge, BottomCTA, Button, Card, EmptyState, MapThumbnail, SectionHeader } from '@/components/common'
import Icon from '@/components/icons/Icon'
import SubHeader from '@/components/layout/SubHeader'
import CommentSection from '@/components/meeting/CommentSection'
import { PATHS, crewRunPath } from '@/constants/navigation'
import { RUN_START_OPEN_BEFORE_MIN, RUN_TIME_LIMIT_HOURS } from '@/constants/running'
import useCrewWaitingRoom, { isWaitingRoomClosed } from '@/hooks/useCrewWaitingRoom'
import useAuthStore from '@/stores/useAuthStore'
import { formatDayTime, formatDistance, formatPace, formatTimeLeft } from '@/utils/format'
import styles from './MeetingRoomPage.module.css'

// 서버 시각("2026-10-24T19:00:00", 서울 시간)은 둘 다 같은 방식으로 읽어서 차이만 써요 → 기기 시간대와 상관없어요
const toMs = (time) => new Date(time).getTime()

/** "06:00" → 6'00" , null → 자율 */
const formatGoalPace = (goalPace) => {
  if (!goalPace) return '자율 페이스'
  const [min, sec] = goalPace.split(':').map(Number)
  return `목표 ${formatPace(min * 60 + sec)}/km`
}

/** 참가 확정 마감이 지나면 자리가 남아도 새 참가자를 받지 않아요 */
const getRecruitBadge = (crew, serverTime) => {
  if (crew.recruitmentStatus === 'FULL' || toMs(serverTime) >= toMs(crew.confirmDeadline)) {
    return { tone: 'gray', label: '모집 마감' }
  }
  return { tone: 'primary', label: '모집중' }
}

/** 출발까지 남은 시간: crewDate - serverTime 에서 응답을 받은 뒤 흐른 시간만 기기 시계로 빼요 */
function Countdown({ crewDate, serverTime, receivedAt }) {
  const [now, setNow] = useState(() => Date.now())
  useEffect(() => {
    const timer = setInterval(() => setNow(Date.now()), 1000)
    return () => clearInterval(timer)
  }, [])

  const leftSec = Math.floor((toMs(crewDate) - toMs(serverTime) - (now - receivedAt)) / 1000)
  return leftSec > 0 ? <>출발까지 {formatTimeLeft(leftSec)}</> : <>출발 시간이에요</>
}

const START_REFRESH_MS = 30 * 1000 // 화면을 열어 둔 채로 약속 5분 전이 돼도 버튼이 나타나게 30초마다 다시 계산

/**
 * 모임 러닝 [시작하기]: 약속 5분 전 ~ 마감(약속 + 4시간) 사이에만 보여요 → 모임 러닝 준비 화면으로 이동
 * 지금 시각은 Countdown 과 같이 serverTime + (응답 뒤 흐른 시간) 으로 계산해요 (기기 시계가 틀려도 서버 기준)
 * 참가 여부는 따로 보지 않아요 — 대기화면은 참가자만 열 수 있고, 최종 판단은 러닝 준비 화면과 서버가 해요
 * 위치 동의는 이동한 화면의 라우트(RequireLocationConsent)가 확인해요
 */
function StartRunButton({ crewId, crewDate, serverTime, receivedAt }) {
  const [now, setNow] = useState(() => Date.now())
  useEffect(() => {
    const timer = setInterval(() => setNow(Date.now()), START_REFRESH_MS)
    return () => clearInterval(timer)
  }, [])

  const serverNowMs = toMs(serverTime) + (now - receivedAt)
  const startMs = toMs(crewDate)
  const opensAt = startMs - RUN_START_OPEN_BEFORE_MIN * 60 * 1000
  const closesAt = startMs + RUN_TIME_LIMIT_HOURS * 60 * 60 * 1000
  if (serverNowMs < opensAt || serverNowMs > closesAt) return null

  return (
    <BottomCTA>
      <Button size="lg" fullWidth leftIcon="play" to={crewRunPath(crewId)}>
        시작하기
      </Button>
    </BottomCTA>
  )
}

/** 참가자 한 명: 닉네임 아래에 "나", 그 아래에 ⚠(차단한 사용자)·방장 */
function Participant({ participant }) {
  const { nickname, isHost, isMe, isBlocked } = participant
  return (
    <li className={styles.member}>
      <Avatar name={nickname} />
      <span className={styles.memberName}>{nickname}</span>
      {isMe && <span className={`${styles.memberName} ${styles.me}`}>나</span>}
      {(isHost || isBlocked) && (
        <span className={styles.tags}>
          {isBlocked && (
            <Icon name="alert" size={14} strokeWidth={2.2} className={styles.blocked} aria-label="차단한 사용자" role="img" />
          )}
          {isHost && (
            <Badge variant="soft" className={styles.host}>
              방장
            </Badge>
          )}
        </span>
      )}
    </li>
  )
}

const CLOSED_MESSAGES = {
  403: { title: '모임 참가자만 볼 수 있어요', description: '모임에서 나갔거나 참가하지 않은 모임이에요.' },
  404: { title: '존재하지 않는 모임이에요', description: '삭제됐거나 없는 모임이에요.' },
}

/** 모임 대기화면: 코스 이미지 + 모임 정보 + 참가자(새 참가자는 폴링으로 반영) + 댓글 */
export default function MeetingRoomPage() {
  const crewId = Number(useParams().id)
  const isLoggedIn = useAuthStore((state) => state.user !== null)

  if (!isLoggedIn) {
    return (
      <>
        <SubHeader title="모임방" />
        <EmptyState
          icon="login"
          title="로그인이 필요해요"
          description="로그인하면 참가한 모임의 대기화면을 볼 수 있어요."
          action={<Button to={`${PATHS.LOGIN}?tab=login`}>로그인</Button>}
        />
      </>
    )
  }
  // 모임이 바뀌면 처음부터 다시 불러와요
  return <WaitingRoom key={crewId} crewId={crewId} />
}

function WaitingRoom({ crewId }) {
  const { room, receivedAt, error, reload } = useCrewWaitingRoom(crewId)

  if (isWaitingRoomClosed(error)) {
    const message = CLOSED_MESSAGES[error.status]
    return (
      <>
        <SubHeader title="모임방" />
        <EmptyState
          icon="users"
          title={message.title}
          description={message.description}
          action={<Button to={PATHS.MEETING_LIST}>모임 목록으로</Button>}
        />
      </>
    )
  }

  if (!room) {
    return (
      <>
        <SubHeader title="모임방" />
        {error ? (
          <EmptyState
            icon="refresh"
            title="모임 정보를 불러오지 못했어요"
            description="잠시 후 다시 시도해 주세요."
            action={<Button onClick={reload}>다시 시도</Button>}
          />
        ) : (
          <p className={styles.loading}>모임 정보를 불러오는 중이에요…</p>
        )}
      </>
    )
  }

  const { serverTime, crew, course, participants } = room
  const badge = getRecruitBadge(crew, serverTime)
  const emptySlotCount = Math.max(crew.maxParticipants - participants.length, 0)

  return (
    <>
      <SubHeader title="모임방" />

      {/* 코스 썸네일 (없으면 예시 지도) */}
      <div className={styles.map}>
        {course.thumbnailUrl ? (
          <img className={styles.thumbnail} src={course.thumbnailUrl} alt={`${course.courseName} 코스`} />
        ) : (
          <MapThumbnail seed={course.courseId} height={200} />
        )}
        <Badge tone={badge.tone} className={styles.status}>
          {badge.label}
        </Badge>
      </div>

      {/* 모임 정보 + 인원 */}
      <Card className={styles.info}>
        <div className={styles.infoText}>
          <h2 className={styles.title}>{crew.crewName}</h2>
          <p className={styles.meta}>
            <Icon name="route" size={14} />
            {formatDistance(course.distanceMeters / 1000)} · {formatGoalPace(crew.goalPace)}
          </p>
          <p className={styles.meta}>
            <Icon name="calendar" size={14} />
            {formatDayTime(crew.crewDate)}
          </p>
          <p className={`${styles.meta} ${styles.countdown}`}>
            <Icon name="clock" size={14} />
            <Countdown crewDate={crew.crewDate} serverTime={serverTime} receivedAt={receivedAt} />
          </p>
          <p className={styles.meta}>
            <Icon name="lock" size={14} />
            참가 확정 {crew.confirmDeadline.slice(11, 16)}
          </p>
        </div>
        <div className={styles.count}>
          <strong>
            {crew.currentParticipants}/{crew.maxParticipants}
          </strong>
          <span>인원</span>
        </div>
      </Card>

      {/* 참가자: 참여한 순서대로 왼쪽부터, 남는 자리는 대기중 */}
      <section className={styles.section}>
        <SectionHeader title="참가자" />
        <ul className={styles.members}>
          {participants.map((participant) => (
            <Participant key={participant.nickname} participant={participant} />
          ))}
          {Array.from({ length: emptySlotCount }, (_, i) => (
            <li key={`empty-${i}`} className={styles.member}>
              <span className={styles.emptySlot}>
                <Icon name="plus" size={20} />
              </span>
              <span className={styles.memberName}>대기중</span>
            </li>
          ))}
        </ul>
      </section>

      <div className={styles.section}>
        <CommentSection crewId={crewId} />
      </div>

      <StartRunButton crewId={crewId} crewDate={crew.crewDate} serverTime={serverTime} receivedAt={receivedAt} />
    </>
  )
}
