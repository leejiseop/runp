import { useEffect, useState } from 'react'
import { useNavigate, useParams } from 'react-router-dom'
import { getErrorMessage } from '@/api/client'
import { leaveCrew } from '@/api/crewParticipants'
import { changeConfirmMinutes } from '@/api/crewWaitingRoom'
import { Avatar, Badge, BottomCTA, Button, Card, EmptyState, MapAttribution, MapThumbnail, Modal, SectionHeader, Stepper } from '@/components/common'
import Icon from '@/components/icons/Icon'
import SubHeader from '@/components/layout/SubHeader'
import CommentSection from '@/components/meeting/CommentSection'
import {
  CONFIRM_CHANGE_CLOSE_BEFORE_MIN,
  CONFIRM_CHANGE_ERROR_MESSAGES,
  CONFIRM_CHANGE_FALLBACK_MESSAGE,
  CONFIRM_MINUTES_STEP,
  CREW_LEAVE_ERROR_MESSAGES,
  CREW_LEAVE_FALLBACK_MESSAGE,
  MAX_CONFIRM_MINUTES,
  MIN_CONFIRM_MINUTES,
} from '@/constants/meeting'
import { PATHS, crewRunPath } from '@/constants/navigation'
import { RUN_START_OPEN_BEFORE_MIN, RUN_TIME_LIMIT_HOURS } from '@/constants/running'
import useCrewWaitingRoom, { isWaitingRoomClosed } from '@/hooks/useCrewWaitingRoom'
import useNowAt from '@/hooks/useNowAt'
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
    return { tone: 'gray', label: '마감' }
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

/**
 * 모임 러닝 [시작하기]: 약속 5분 전 ~ 마감(약속 + 4시간) 사이에만 보여요 → 모임 러닝 준비 화면으로 이동
 * 지금 시각은 Countdown 과 같이 serverTime + (응답 뒤 흐른 시간) 으로 계산해요 (기기 시계가 틀려도 서버 기준)
 * 참가 여부는 따로 보지 않아요 — 대기화면은 참가자만 열 수 있고, 최종 판단은 러닝 준비 화면과 서버가 해요
 * 위치 동의는 이동한 화면의 라우트(RequireLocationConsent)가 확인해요
 * 화면을 열어 둔 채로 시작 가능 시각·마감 시각이 되면 그 순간 바로 나타나고 사라져요 (useNowAt)
 */
function StartRunButton({ crewId, crewDate, serverTime, receivedAt }) {
  const startMs = toMs(crewDate)
  const opensAt = startMs - RUN_START_OPEN_BEFORE_MIN * 60 * 1000
  const closesAt = startMs + RUN_TIME_LIMIT_HOURS * 60 * 60 * 1000
  // 서버 시각 → 기기 시각: 응답을 받은 기기 시각 + (그 시각 − serverTime)
  const toLocalMs = (serverMs) => receivedAt + (serverMs - toMs(serverTime))
  // 열리는 순간(opensAt 부터 보임)과 닫히는 순간(closesAt 이 지나면 숨김)에 다시 계산해요
  const now = useNowAt([toLocalMs(opensAt), toLocalMs(closesAt) + 1])

  const serverNowMs = toMs(serverTime) + (now - receivedAt)
  if (serverNowMs < opensAt || serverNowMs > closesAt) return null

  return (
    <BottomCTA>
      <Button size="lg" fullWidth leftIcon="play" to={crewRunPath(crewId)}>
        시작하기
      </Button>
    </BottomCTA>
  )
}

/** 참가자 한 명: 닉네임 아래에 매너점수, 그 아래에 "나", 그 아래에 ⚠(차단한 사용자)·방장 */
function Participant({ participant }) {
  const { nickname, isHost, isMe, isBlocked, mannerScore } = participant
  return (
    <li className={styles.member}>
      <Avatar name={nickname} />
      <span className={styles.memberName}>{nickname}</span>
      {mannerScore != null && (
        <span className={styles.mannerScore} aria-label={`매너점수 ${mannerScore}점`}>
          {mannerScore}점
        </span>
      )}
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

/** 나가기 안내창 문구: 나가는 사람·남은 인원에 따라 서버가 하는 일을 미리 알려줘요 */
const getLeaveNotice = (participants) => {
  if (participants.length <= 1) return '남은 참가자가 없어서 모임이 삭제되고, 댓글도 함께 사라져요.'
  if (participants.find((p) => p.isMe)?.isHost) return '방장 권한은 남은 참가자 중 가장 먼저 들어온 사람에게 넘어가요.'
  return '참가자 목록에서 빠지고, 남긴 댓글은 그대로 남아요.'
}

/**
 * [모임 나가기] → 안내창 [예] → DELETE /api/crews/:crewId/participants/me → 성공하면 모임 목록으로
 * 참가 확정 시간이 지나면 나갈 수 없어서 버튼 대신 안내만 보여줘요 (서버도 409 로 막아요)
 */
function LeaveCrew({ crewId, participants, canLeave }) {
  const navigate = useNavigate()
  const [open, setOpen] = useState(false)
  const [submitting, setSubmitting] = useState(false)
  const [error, setError] = useState('')

  const close = () => {
    if (submitting) return
    setOpen(false)
    setError('')
  }

  const confirm = () => {
    setSubmitting(true)
    setError('')
    leaveCrew(crewId)
      .then(() => navigate(PATHS.MEETING_LIST, { replace: true }))
      .catch((e) => {
        // 이미 참가자가 아니거나 모임이 없어졌으면 나간 것과 같아요
        if (e.status === 403 || e.status === 404) {
          navigate(PATHS.MEETING_LIST, { replace: true })
          return
        }
        setSubmitting(false)
        setError(getErrorMessage(e, CREW_LEAVE_ERROR_MESSAGES, CREW_LEAVE_FALLBACK_MESSAGE))
      })
  }

  if (!canLeave) {
    return <p className={styles.leaveHint}>참가 확정 시간이 지나 모임에서 나갈 수 없어요.</p>
  }

  return (
    <>
      <Button variant="outline" fullWidth onClick={() => setOpen(true)}>
        모임 나가기
      </Button>
      <Modal
        open={open}
        onClose={close}
        title="모임에서 나갈까요?"
        footer={
          <div className={styles.modalButtons}>
            <Button variant="outline" fullWidth onClick={close} disabled={submitting}>
              아니요
            </Button>
            <Button variant="danger" fullWidth onClick={confirm} disabled={submitting}>
              {submitting ? '나가는 중…' : '예'}
            </Button>
          </div>
        }
      >
        <p className={styles.modalText}>{getLeaveNotice(participants)}</p>
        {error && (
          <p className={styles.formError} role="alert">
            {error}
          </p>
        )}
      </Modal>
    </>
  )
}

const MINUTE_MS = 60 * 1000
const pad = (n) => String(n).padStart(2, '0')

/** 출발 시각에서 참가확정시간을 뺀 마감 시각 "18:40" (변경 창 미리보기) */
const formatDeadline = (crewDate, minutes) => {
  const deadline = new Date(toMs(crewDate) - minutes * MINUTE_MS)
  return `${pad(deadline.getHours())}:${pad(deadline.getMinutes())}`
}

/**
 * 방장의 참가확정시간 변경: 인원 칸 아래 [변경] → 창에서 5분 단위로 고르고 [저장]
 * → PATCH /api/crews/:crewId/confirm-minutes → 응답(대기화면 모양)으로 바로 화면을 갱신
 * 출발 5분 전부터는 버튼을 숨겨요 (서버도 409 로 막아요). 참가확정시간이 지났어도 그 전이면 바꿀 수 있어요
 */
function ConfirmMinutesChange({ crewId, crew, onChanged }) {
  // 예전 응답에 confirmMinutes 가 없으면 출발 시각 - 마감 시각으로 계산
  const current = crew.confirmMinutes ?? Math.round((toMs(crew.crewDate) - toMs(crew.confirmDeadline)) / MINUTE_MS)
  const [draft, setDraft] = useState(null) // 창이 열려 있으면 고르는 중인 값
  const [submitting, setSubmitting] = useState(false)
  const [error, setError] = useState('')

  const close = () => {
    if (submitting) return
    setDraft(null)
    setError('')
  }

  const save = () => {
    if (draft === current) {
      close()
      return
    }
    setSubmitting(true)
    setError('')
    changeConfirmMinutes(crewId, draft)
      .then((room) => {
        onChanged(room)
        setSubmitting(false)
        setDraft(null)
      })
      .catch((e) => {
        setSubmitting(false)
        setError(getErrorMessage(e, CONFIRM_CHANGE_ERROR_MESSAGES, CONFIRM_CHANGE_FALLBACK_MESSAGE))
      })
  }

  return (
    <>
      <Button size="sm" className={styles.confirmChange} onClick={() => setDraft(current)}>
        확정시간 변경
      </Button>
      <Modal
        open={draft !== null}
        onClose={close}
        title="참가확정시간 변경"
        footer={
          <div className={styles.modalButtons}>
            <Button variant="outline" fullWidth onClick={close} disabled={submitting}>
              취소
            </Button>
            <Button fullWidth onClick={save} disabled={submitting}>
              {submitting ? '저장 중…' : '저장'}
            </Button>
          </div>
        }
      >
        {draft !== null && (
          <>
            <div className={styles.confirmStepper}>
              <Stepper
                label="참가확정시간"
                value={draft}
                step={CONFIRM_MINUTES_STEP}
                min={MIN_CONFIRM_MINUTES}
                max={MAX_CONFIRM_MINUTES}
                format={(minutes) => `${minutes}분`}
                onChange={setDraft}
              />
            </div>
            <p className={styles.modalText}>
              출발 {draft}분 전인 <strong>{formatDeadline(crew.crewDate, draft)}</strong>까지 참가를 확정해요.
              <br />
              출발 {CONFIRM_CHANGE_CLOSE_BEFORE_MIN}분 전까지 바꿀 수 있어요.
            </p>
            {error && (
              <p className={styles.formError} role="alert">
                {error}
              </p>
            )}
          </>
        )}
      </Modal>
    </>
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
  const { room, receivedAt, error, reload, applyRoom } = useCrewWaitingRoom(crewId)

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
  // 방장이고 출발 5분 전보다 이르면 참가확정시간을 바꿀 수 있어요 (폴링마다 serverTime 이 새로 와서 다시 계산돼요)
  const canChangeConfirm =
    participants.some((p) => p.isMe && p.isHost) &&
    toMs(serverTime) < toMs(crew.crewDate) - CONFIRM_CHANGE_CLOSE_BEFORE_MIN * MINUTE_MS

  return (
    <>
      <SubHeader title="모임방" />

      {/* 코스 썸네일 (없으면 회색 바탕 + 경로 아이콘) */}
      <div className={styles.map}>
        {course.thumbnailUrl ? (
          <img className={styles.thumbnail} src={course.thumbnailUrl} alt={`${course.courseName} 코스`} />
        ) : (
          <MapThumbnail height={200} />
        )}
        <Badge tone={badge.tone} className={styles.status}>
          {badge.label}
        </Badge>
      </div>
      {course.thumbnailUrl && <MapAttribution className={styles.attribution} />}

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
        <div className={styles.side}>
          <div className={styles.count}>
            <strong>
              {crew.currentParticipants}/{crew.maxParticipants}
            </strong>
            <span>인원</span>
          </div>
          {canChangeConfirm && <ConfirmMinutesChange crewId={crewId} crew={crew} onChanged={applyRoom} />}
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
        <LeaveCrew
          crewId={crewId}
          participants={participants}
          canLeave={toMs(serverTime) < toMs(crew.confirmDeadline)}
        />
      </div>

      <div className={styles.section}>
        <CommentSection crewId={crewId} />
      </div>

      <StartRunButton crewId={crewId} crewDate={crew.crewDate} serverTime={serverTime} receivedAt={receivedAt} />
    </>
  )
}
