import { useEffect, useState } from 'react'
import { useNavigate, useParams } from 'react-router-dom'
import { Avatar, Badge, BottomCTA, Button, Card, EmptyState, MapThumbnail, SectionHeader } from '@/components/common'
import Icon from '@/components/icons/Icon'
import SubHeader from '@/components/layout/SubHeader'
import AlreadyJoinedModal from '@/components/meeting/AlreadyJoinedModal'
import CommentSection from '@/components/meeting/CommentSection'
import LocationConsentModal from '@/components/terms/LocationConsentModal'
import { crewRunPath, meetingRunPath } from '@/constants/navigation'
import { RUN_START_OPEN_BEFORE_MIN, RUN_TIME_LIMIT_HOURS } from '@/constants/running'
import { CURRENT_USER } from '@/constants/user'
import useLocationConsent from '@/hooks/useLocationConsent'
import { getCourse } from '@/stores/useCourseStore'
import useMeetingStore from '@/stores/useMeetingStore'
import { formatDistance, formatPace } from '@/utils/format'
import { findMyActiveMeeting, formatMeetingDate, getMeetingStatus, isFull } from '@/utils/meeting'
import { getMeetingStartAt } from '@/utils/running'
import styles from './MeetingRoomPage.module.css'

/** 모임방: 참가자 목록 + 댓글 + [러닝 시작하기] */
export default function MeetingRoomPage() {
  const meetingId = Number(useParams().id)
  const navigate = useNavigate()
  const meetings = useMeetingStore((state) => state.meetings)
  const meeting = meetings.find((m) => m.id === meetingId)
  const joinMeeting = useMeetingStore((state) => state.joinMeeting)
  const leaveMeeting = useMeetingStore((state) => state.leaveMeeting)
  const startMeeting = useMeetingStore((state) => state.startMeeting)
  const [blockedModalOpen, setBlockedModalOpen] = useState(false) // '이미 참가 중' 안내
  const locationConsent = useLocationConsent()
  const [afterConsent, setAfterConsent] = useState(null) // 위치 동의 후 이어서 할 일 (러닝 시작 · 러닝 화면 이동)
  const [now, setNow] = useState(() => Date.now())

  // 화면을 열어 둔 채로 약속 5분 전이 돼도 [시작하기]로 바뀌게 30초마다 현재 시각을 갱신해요
  useEffect(() => {
    const timer = setInterval(() => setNow(Date.now()), 30 * 1000)
    return () => clearInterval(timer)
  }, [])

  // 러닝은 위치를 계속 읽으므로, 위치기반서비스 이용약관에 동의하지 않았으면 이 화면에서 동의 모달을 먼저 띄워요
  // (동의 여부를 아직 모르면 그대로 진행하고, 러닝 화면의 RequireLocationConsent 가 다시 확인해요)
  const withLocationConsent = (action) => () => {
    if (locationConsent.status === 'needed') setAfterConsent(() => action)
    else action()
  }

  if (!meeting) {
    return (
      <>
        <SubHeader title="모임" />
        <EmptyState icon="users" title="존재하지 않는 모임이에요" />
      </>
    )
  }

  const course = getCourse(meeting.courseId)
  const status = getMeetingStatus(meeting)
  const isHost = meeting.host === CURRENT_USER.name
  const joined = meeting.participants.includes(CURRENT_USER.name)
  const emptySlotCount = meeting.max - meeting.participants.length
  const myMeeting = findMyActiveMeeting(meetings, CURRENT_USER.name) // 내가 참가 중인 모임 (이 모임일 수도 있음)

  // 모임 러닝(서버 연동)은 약속 5분 전 ~ 마감(약속 + 4시간) 사이에 시작할 수 있어요
  // 참가 여부는 보지 않아요 — 참가자·출발지 반경 검사는 러닝 준비 화면과 서버가 해요
  // TODO: 모임 상세·참여 API가 생기면 서버의 참가 여부로 바꿔요
  const startAt = getMeetingStartAt(meeting).getTime()
  const inRunWindow =
    now >= startAt - RUN_START_OPEN_BEFORE_MIN * 60 * 1000 &&
    now <= startAt + RUN_TIME_LIMIT_HOURS * 60 * 60 * 1000
  const goToCrewRun = () => navigate(crewRunPath(meeting.id))

  const goToRun = () => navigate(meetingRunPath(meeting.id))
  const handleStart = () => {
    startMeeting(meeting.id)
    goToRun()
  }

  // 하단 버튼: 상황에 따라 하나만 보여줘요 (위에서부터 먼저 맞는 조건)
  let action
  if (meeting.status === 'FINISHED') action = { label: '종료된 모임이에요', disabled: true }
  else if (inRunWindow) action = { label: '시작하기', icon: 'play', onClick: withLocationConsent(goToCrewRun) }
  else if (meeting.status === 'RUNNING' && joined) action = { label: '러닝 화면으로 이동', onClick: withLocationConsent(goToRun) }
  else if (meeting.status === 'RUNNING') action = { label: '이미 러닝이 시작됐어요', disabled: true }
  else if (isHost) action = { label: '러닝 시작하기', icon: 'play', onClick: withLocationConsent(handleStart) }
  else if (joined) action = { label: '참가 취소', variant: 'outline', onClick: () => leaveMeeting(meeting.id) }
  else if (isFull(meeting)) action = { label: '모집 마감', disabled: true }
  else if (myMeeting) action = { label: '참가하기', onClick: () => setBlockedModalOpen(true) } // 이미 다른 모임에 참가 중
  else action = { label: '참가하기', onClick: () => joinMeeting(meeting.id) }

  return (
    <>
      <SubHeader title="모임방" />

      <div className={styles.map}>
        <MapThumbnail seed={course.mapSeed} points={course.points} height={200}>
          <Badge tone={status.tone}>{status.label}</Badge>
        </MapThumbnail>
      </div>

      {/* 모임 정보 + 인원 */}
      <Card className={styles.info}>
        <div className={styles.infoText}>
          <h2 className={styles.title}>{course.title}</h2>
          <p className={styles.meta}>
            <Icon name="route" size={14} />
            {formatDistance(course.distanceKm)} · 목표 {formatPace(meeting.paceSec)}/km
          </p>
          <p className={styles.meta}>
            <Icon name="calendar" size={14} />
            {formatMeetingDate(meeting.date, meeting.time)}
          </p>
        </div>
        <div className={styles.count}>
          <strong>
            {meeting.participants.length}/{meeting.max}
          </strong>
          <span>인원</span>
        </div>
      </Card>

      {/* 참가자 */}
      <section className={styles.section}>
        <SectionHeader title="참가자" />
        <ul className={styles.members}>
          {meeting.participants.map((name) => (
            <li key={name} className={styles.member}>
              <Avatar name={name} />
              <span className={styles.memberName}>{name}</span>
              {name === meeting.host && <Badge variant="soft">방장</Badge>}
            </li>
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
        <CommentSection crewId={meeting.id} />
      </div>

      <BottomCTA>
        <Button
          size="lg"
          fullWidth
          variant={action.variant}
          leftIcon={action.icon}
          disabled={action.disabled}
          onClick={action.onClick}
        >
          {action.label}
        </Button>
      </BottomCTA>

      {myMeeting && (
        <AlreadyJoinedModal open={blockedModalOpen} onClose={() => setBlockedModalOpen(false)} myMeetingId={myMeeting.id} />
      )}
      <LocationConsentModal
        open={afterConsent !== null}
        onClose={() => setAfterConsent(null)}
        onAgree={locationConsent.agree}
        onAgreed={() => {
          afterConsent()
          setAfterConsent(null)
        }}
      />
    </>
  )
}
