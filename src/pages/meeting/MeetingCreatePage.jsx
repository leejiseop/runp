import { useEffect, useRef, useState } from 'react'
import { Navigate, useNavigate, useSearchParams } from 'react-router-dom'
import { getErrorMessage } from '@/api/client'
import { createCrew } from '@/api/crews'
import { getMyMannerscore } from '@/api/mannerscores'
import { Button, Card, EmptyState, Input, MapAttribution, MapThumbnail, Modal, Notice, SelectSheet, Stepper } from '@/components/common'
import Icon from '@/components/icons/Icon'
import SubHeader from '@/components/layout/SubHeader'
import MeetingPointPicker from '@/components/meeting/MeetingPointPicker'
import {
  CONFIRM_MINUTES_STEP,
  DEFAULT_CONFIRM_MINUTES,
  DEFAULT_MANNER_LIMIT,
  MANNER_LIMIT_STEP,
  MAX_CONFIRM_MINUTES,
  MAX_MEETING_MEMBERS,
  MIN_CONFIRM_MINUTES,
  MIN_MEETING_MEMBERS,
  START_TIME_STEP_MINUTES,
} from '@/constants/meeting'
import { meetingRoomPath, PATHS } from '@/constants/navigation'
import { MAX_MANNER_SCORE, MIN_MANNER_SCORE } from '@/constants/user'
import useCourseDetail from '@/hooks/useCourseDetail'
import useAuthStore from '@/stores/useAuthStore'
import { formatDistance, formatDuration, formatPace, toPaceText } from '@/utils/format'
import { getTodayString } from '@/utils/meeting'
import styles from './MeetingCreatePage.module.css'

// 목표 페이스: 3'00" ~ 12'00" 를 30초 단위로 골라요 (기본 7'00")
const MIN_PACE_SEC = 180
const MAX_PACE_SEC = 720
const PACE_STEP_SEC = 30
const DEFAULT_PACE_SEC = 420
const PACE_OPTIONS = Array.from({ length: (MAX_PACE_SEC - MIN_PACE_SEC) / PACE_STEP_SEC + 1 }, (_, i) => {
  const sec = MIN_PACE_SEC + i * PACE_STEP_SEC
  return { value: sec, label: formatPace(sec) }
})

// 기본 출발 일시: 지금부터 1시간 뒤를 5분 단위로 올림 (예: 14:23 → 오늘 15:25). 자정을 넘으면 다음 날이에요
const DEFAULT_START_AFTER_MINUTES = 60
const pad = (n) => String(n).padStart(2, '0')
const getDefaultStart = () => {
  const stepMs = START_TIME_STEP_MINUTES * 60 * 1000
  const start = new Date(Math.ceil((Date.now() + DEFAULT_START_AFTER_MINUTES * 60 * 1000) / stepMs) * stepMs)
  return {
    date: `${start.getFullYear()}-${pad(start.getMonth() + 1)}-${pad(start.getDate())}`,
    time: `${pad(start.getHours())}:${pad(start.getMinutes())}`,
  }
}

// 매너점수 제한 기본값: 내 매너점수를 5점 단위로 내림 (예: 90~94점 → 90, 137점 → 135). 내 점수보다 높을 수 없어요
const toDefaultMannerLimit = (score) =>
  Math.min(MAX_MANNER_SCORE, Math.max(MIN_MANNER_SCORE, Math.floor(score / MANNER_LIMIT_STEP) * MANNER_LIMIT_STEP))

// 모임명은 화면에서 받지 않고 "코스명 10/30 06:30" 으로 만들어요 (서버 최대 30자)
const CREW_NAME_MAX_LENGTH = 30
const makeCrewName = (courseTitle, date, time) => {
  const [, month, day] = date.split('-')
  return `${courseTitle} ${Number(month)}/${Number(day)} ${time}`.slice(0, CREW_NAME_MAX_LENGTH)
}

// 출발 시간 검사 — 서버도 같은 규칙으로 다시 검사해요. 문제 없으면 빈 문자열
const validateTime = (date, time) => {
  if (!date || !time) return ''
  if (Number(time.split(':')[1]) % START_TIME_STEP_MINUTES !== 0) return `${START_TIME_STEP_MINUTES}분 단위로 선택해 주세요`
  if (new Date(`${date}T${time}`) <= new Date()) return '지금 이후 시간으로 선택해 주세요'
  return ''
}

// 서버 형식 오류(@Valid)는 "Bad Request - 이유" 로 와서 앞부분을 떼고 보여줘요
const toCreateErrorMessage = (error) => {
  if (error?.status === 401) return '로그인이 필요해요. 다시 로그인해 주세요.'
  return getErrorMessage(error, null, '모임을 만들지 못했어요. 잠시 후 다시 시도해 주세요.').replace(/^Bad Request - /, '')
}

// { lat, lng } → API 의 { latitude, longitude }
const toCoordinate = ({ lat, lng }) => ({ latitude: lat, longitude: lng })

/** 모임 개설: 코스 상세 [함께 뛸 사람 모집하기] → /meetings/new?courseId=1 */
export default function MeetingCreatePage() {
  const navigate = useNavigate()
  const [searchParams] = useSearchParams()
  // 코스는 코스 상세 API(GET /api/courses/:id)에서 받아요: courseName · distanceM · courseType · startPoint · endPoint · path
  const { course, status: courseStatus } = useCourseDetail(Number(searchParams.get('courseId')))
  const isLoggedIn = useAuthStore((state) => state.user !== null)
  // 모임은 한 번에 하나만 참가하는 규칙(완주하거나 약속 + 4시간이 지나야 풀림)은 서버가 개설할 때 검사하고, 걸리면 그 이유를 submitError 로 보여줘요

  const today = getTodayString() // 날짜 입력의 최솟값
  const [defaultStart] = useState(getDefaultStart)
  const [date, setDate] = useState(defaultStart.date)
  const [time, setTime] = useState(defaultStart.time)
  const [paceSec, setPaceSec] = useState(DEFAULT_PACE_SEC)
  const [mannerLimit, setMannerLimit] = useState(DEFAULT_MANNER_LIMIT)
  const mannerLimitTouched = useRef(false) // 사용자가 직접 바꿨으면 내 점수를 받아도 덮어쓰지 않아요
  const [confirmMinutes, setConfirmMinutes] = useState(DEFAULT_CONFIRM_MINUTES)
  const [max, setMax] = useState(MAX_MEETING_MEMBERS)
  // 출발지·도착지: 방장이 지도에서 고른 값, 고르지 않았으면 코스의 출발지·도착지 (없으면 경로의 처음·끝 점)
  const [pickedPoints, setPickedPoints] = useState(null)
  const meetingPoints =
    pickedPoints ??
    (course ? { start: course.startPoint ?? course.path[0], end: course.endPoint ?? course.path.at(-1) } : null)
  const [pointDraft, setPointDraft] = useState(null) // 지도 창에서 고르는 중인 값 (창이 열려 있으면 null 이 아님)
  const [submitting, setSubmitting] = useState(false)
  const [submitError, setSubmitError] = useState('')

  // 내 매너점수를 받아 매너점수 제한 기본값으로 (못 받으면 기본 100점 그대로). 사용자가 바꿀 수 있어요
  useEffect(() => {
    if (!isLoggedIn) return
    let ignore = false
    getMyMannerscore()
      .then(({ score }) => {
        if (!ignore && !mannerLimitTouched.current) setMannerLimit(toDefaultMannerLimit(score))
      })
      .catch(() => {})
    return () => {
      ignore = true
    }
  }, [isLoggedIn])

  const changeMannerLimit = (value) => {
    mannerLimitTouched.current = true
    setMannerLimit(value)
  }

  // 비로그인이면 로그인 화면으로 보내요
  if (!isLoggedIn) return <Navigate to={PATHS.LOGIN} replace />

  // 코스 id 가 없거나 코스를 불러오지 못했을 때 (불러오는 중에는 폼을 보여주고 개설 버튼만 막아요)
  if (courseStatus === 'error' || (courseStatus === 'ready' && !course)) {
    return (
      <>
        <SubHeader title="모임 개설" />
        <EmptyState
          icon="mapPin"
          title="코스를 먼저 선택해주세요"
          action={<Button to={PATHS.COURSE_LIST}>코스 고르러 가기</Button>}
        />
      </>
    )
  }

  const timeError = validateTime(date, time)
  const canSubmit = course && meetingPoints && date && time && !timeError && !submitting

  const handleSubmit = async (e) => {
    e.preventDefault()
    if (!canSubmit) return

    setSubmitting(true)
    setSubmitError('')
    try {
      const { crewId } = await createCrew({
        courseId: course.courseId,
        crewName: makeCrewName(course.courseName, date, time),
        crewDate: `${date}T${time}:00`,
        mannerLimit,
        maxParticipants: max,
        goalPace: toPaceText(paceSec),
        confirmMinutes,
        startPoint: toCoordinate(meetingPoints.start),
        endPoint: toCoordinate(meetingPoints.end),
      })
      // 만든 모임의 대기화면으로 (방장이 첫 참가자라 바로 들어갈 수 있어요)
      // replace: 뒤로 가기를 누르면 개설 폼이 아니라 코스 상세로 돌아가도록
      navigate(meetingRoomPath(crewId), { replace: true })
    } catch (error) {
      setSubmitError(toCreateErrorMessage(error))
      setSubmitting(false)
    }
  }

  const applyPoints = () => {
    setPickedPoints(pointDraft)
    setPointDraft(null)
  }

  return (
    <>
      <SubHeader title="모임 개설" />
      <form className={styles.form} onSubmit={handleSubmit}>
        {/* 선택한 코스 — 아래 [출발지·도착지 설정] 버튼으로 지도를 크게 보며 골라요
            썸네일 이미지가 없으면 회색 바탕에 경로만 그려요 */}
        <div className={styles.courseBlock}>
          <Card className={styles.course}>
            <div className={styles.thumb}>
              {course?.thumbnailUrl ? (
                <img src={course.thumbnailUrl} alt="" className={styles.thumbImage} />
              ) : (
                <MapThumbnail points={course?.path} isLoop={course?.courseType === 'LOOP'} height="100%" />
              )}
            </div>
            <div>
              <p className={styles.caption}>선택한 코스</p>
              <p className={styles.courseTitle}>{course ? course.courseName : '코스 정보를 불러오는 중이에요…'}</p>
              {/* 예상 시간은 코스에 페이스 정보가 없어서 지금 고른 목표 페이스로 계산해요 */}
              {course && (
                <p className={styles.courseMeta}>
                  {formatDistance(course.distanceM / 1000)} · {formatDuration(course.distanceM / 1000, paceSec)}
                </p>
              )}
            </div>
          </Card>
          {course?.thumbnailUrl && <MapAttribution />}
          <Button variant="outline" leftIcon="mapPin" fullWidth onClick={() => setPointDraft(meetingPoints)} disabled={!course}>
            출발지·도착지 설정
          </Button>
        </div>

        <Notice title={`최대 ${MAX_MEETING_MEMBERS}명까지 모집할 수 있어요`} />

        <div className={styles.pair}>
          <Input label="날짜" type="date" leftIcon="calendar" min={today} required value={date} onChange={(e) => setDate(e.target.value)} />
          <Input
            label="시간"
            type="time"
            leftIcon="clock"
            step={START_TIME_STEP_MINUTES * 60}
            required
            value={time}
            error={timeError}
            onChange={(e) => setTime(e.target.value)}
          />
        </div>

        <div className={styles.trio}>
          <div className={styles.group}>
            <span className={styles.label}>
              목표 페이스 <span className={styles.labelSub}>/km</span>
            </span>
            <SelectSheet title="목표 페이스" options={PACE_OPTIONS} value={paceSec} onChange={setPaceSec} className={styles.paceSelect} />
          </div>

          <div className={styles.group}>
            <span className={styles.label}>매너점수 제한</span>
            <Card className={styles.box}>
              <Stepper
                label="매너점수 제한"
                size="sm"
                value={mannerLimit}
                step={MANNER_LIMIT_STEP}
                min={MIN_MANNER_SCORE}
                max={MAX_MANNER_SCORE}
                onChange={changeMannerLimit}
              />
            </Card>
          </div>

          <div className={`${styles.group} ${styles.confirmGroup}`}>
            <span className={styles.label}>
              <ConfirmMinutesInfo />
              참가확정시간
            </span>
            <Card className={styles.box}>
              <Stepper
                label="참가확정시간"
                size="sm"
                value={confirmMinutes}
                step={CONFIRM_MINUTES_STEP}
                min={MIN_CONFIRM_MINUTES}
                max={MAX_CONFIRM_MINUTES}
                format={(minutes) => `${minutes}분`}
                onChange={setConfirmMinutes}
              />
            </Card>
          </div>
        </div>

        <div className={styles.group}>
          <span className={styles.label}>
            모집 인원 <span className={styles.labelSub}>(방장 포함)</span>
          </span>
          <Card className={styles.row}>
            <Icon name="users" />
            <span className={styles.value}>인원</span>
            <div className={styles.stepper}>
              <Stepper label="모집 인원" value={max} min={MIN_MEETING_MEMBERS} max={MAX_MEETING_MEMBERS} onChange={setMax} />
            </div>
          </Card>
          <p className={styles.hint}>방장인 나는 자동으로 참가해요 · 1/{max}명으로 시작</p>
        </div>

        {submitError && (
          <p className={styles.submitError} role="alert">
            {submitError}
          </p>
        )}

        <Button type="submit" size="lg" fullWidth disabled={!canSubmit}>
          {submitting ? '모임 만드는 중…' : '모임 만들기'}
        </Button>
      </form>

      <Modal
        open={pointDraft !== null}
        onClose={() => setPointDraft(null)}
        title="출발지·도착지 설정"
        footer={
          <Button size="lg" fullWidth onClick={applyPoints}>
            이 위치로 설정
          </Button>
        }
      >
        {pointDraft && course && (
          <MeetingPointPicker
            path={course.path}
            courseType={course.courseType}
            thumbnailUrl={course.thumbnailUrl}
            value={pointDraft}
            onChange={setPointDraft}
          />
        )}
      </Modal>
    </>
  )
}

/** 참가확정시간 옆 (i) — 누르면 화면 이동 없이 설명 말풍선이 떠요. 바깥을 누르거나 ESC 로 닫아요 */
function ConfirmMinutesInfo() {
  const [open, setOpen] = useState(false)
  const wrapRef = useRef(null)

  useEffect(() => {
    if (!open) return
    const closeOnOutside = (e) => {
      if (!wrapRef.current?.contains(e.target)) setOpen(false)
    }
    const closeOnEscape = (e) => {
      if (e.key === 'Escape') setOpen(false)
    }
    document.addEventListener('pointerdown', closeOnOutside)
    document.addEventListener('keydown', closeOnEscape)
    return () => {
      document.removeEventListener('pointerdown', closeOnOutside)
      document.removeEventListener('keydown', closeOnEscape)
    }
  }, [open])

  return (
    <span ref={wrapRef} className={styles.infoWrap}>
      <button
        type="button"
        className={styles.infoButton}
        aria-label="참가확정시간 안내"
        aria-expanded={open}
        onClick={() => setOpen((value) => !value)}
      >
        <Icon name="info" size={14} />
      </button>
      {open && (
        <div role="tooltip" className={styles.tooltip}>
          <ul>
            <li>방 개설 후에도 방장이 변경할 수 있습니다.</li>
            <li>
              참가확정시간이 지난 상태에서 피치못할 사정으로 참가가 어려워진 사용자가 있으면 참가확정시간을 수정해서
              매너점수 패널티 구제가 가능합니다.
            </li>
          </ul>
        </div>
      )}
    </span>
  )
}
