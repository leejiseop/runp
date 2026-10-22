import { useState } from 'react'
import { Link, useNavigate, useSearchParams } from 'react-router-dom'
import { Button, Card, EmptyState, Input, MapThumbnail, Notice, Stepper, Tabs } from '@/components/common'
import Icon from '@/components/icons/Icon'
import SubHeader from '@/components/layout/SubHeader'
import { MAX_MEETING_MEMBERS, MIN_MEETING_MEMBERS } from '@/constants/meeting'
import { meetingRoomPath, PATHS } from '@/constants/navigation'
import { CURRENT_USER } from '@/constants/user'
import { getCourse } from '@/stores/useCourseStore'
import useMeetingStore from '@/stores/useMeetingStore'
import { formatDistance, formatDuration, formatPace } from '@/utils/format'
import { findMyActiveMeeting, getTodayString } from '@/utils/meeting'
import styles from './MeetingCreatePage.module.css'

const PACE_PRESETS = [
  { value: 300, label: '빠름' },
  { value: 330, label: '보통' },
  { value: 390, label: '느긋' },
]

/** 모임 개설: 코스 상세 [함께 뛸 사람 모집하기] → /meetings/new?courseId=1 */
export default function MeetingCreatePage() {
  const navigate = useNavigate()
  const [searchParams] = useSearchParams()
  const course = getCourse(Number(searchParams.get('courseId')))
  const createMeeting = useMeetingStore((state) => state.createMeeting)
  // 모임은 한 번에 하나만: 이미 참가 중이면 개설할 수 없어요 (개설하면 방장으로 자동 참가되니까)
  const myMeeting = useMeetingStore((state) => findMyActiveMeeting(state.meetings, CURRENT_USER.name))

  const today = getTodayString() // 날짜 입력의 기본값·최솟값
  const [date, setDate] = useState(today)
  const [time, setTime] = useState('06:30')
  const [paceSec, setPaceSec] = useState(330)
  const [max, setMax] = useState(MAX_MEETING_MEMBERS)

  if (!course) {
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

  const handleSubmit = (e) => {
    e.preventDefault()
    const meetingId = createMeeting({ courseId: course.id, date, time, paceSec, max })
    // replace: 모임방에서 뒤로 가기를 누르면 개설 폼이 아니라 코스 상세로 돌아가도록
    navigate(meetingRoomPath(meetingId), { replace: true })
  }

  return (
    <>
      <SubHeader title="모임 개설" />
      <form className={styles.form} onSubmit={handleSubmit}>
        {/* 선택한 코스 */}
        <Card className={styles.course}>
          <div className={styles.thumb}>
            <MapThumbnail seed={course.mapSeed} points={course.points} height="100%" />
          </div>
          <div>
            <p className={styles.caption}>선택한 코스</p>
            <p className={styles.courseTitle}>{course.title}</p>
            <p className={styles.courseMeta}>
              {formatDistance(course.distanceKm)} · {formatDuration(course.distanceKm, course.paceSec)}
            </p>
          </div>
        </Card>

        {myMeeting && (
          <Notice title="이미 참가 중인 모임이 있어요">
            모임은 한 번에 하나만 참가할 수 있어요.{' '}
            <Link to={meetingRoomPath(myMeeting.id)} className={styles.noticeLink}>
              참가 중인 모임 보기
            </Link>
          </Notice>
        )}

        <Notice title={`최대 ${MAX_MEETING_MEMBERS}명까지 모집할 수 있어요`}>{course.limitNotice}</Notice>

        <Input label="날짜" type="date" leftIcon="calendar" min={today} required value={date} onChange={(e) => setDate(e.target.value)} />
        <Input label="시간" type="time" leftIcon="clock" required value={time} onChange={(e) => setTime(e.target.value)} />

        <div className={styles.group}>
          <span className={styles.label}>목표 페이스</span>
          <Card className={styles.row}>
            <Icon name="bolt" />
            <span className={styles.value}>{formatPace(paceSec)} /km</span>
            <div className={styles.paceTabs}>
              <Tabs items={PACE_PRESETS} value={paceSec} onChange={setPaceSec} ariaLabel="목표 페이스" />
            </div>
          </Card>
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

        <Button type="submit" size="lg" fullWidth disabled={!date || !time || Boolean(myMeeting)}>
          모임 만들기
        </Button>
      </form>
    </>
  )
}
