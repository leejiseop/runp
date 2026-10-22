import { useState } from 'react'
import { useNavigate, useParams } from 'react-router-dom'
import { BottomCTA, Button, EmptyState, Modal, Notice, StatGrid } from '@/components/common'
import LiveRouteMap from '@/components/meeting/LiveRouteMap'
import { meetingRoomPath } from '@/constants/navigation'
import useRunTracker from '@/hooks/useRunTracker'
import useWakeLock from '@/hooks/useWakeLock'
import { getCourse } from '@/stores/useCourseStore'
import useMeetingStore from '@/stores/useMeetingStore'
import { formatDistance, formatElapsed, formatPace } from '@/utils/format'
import styles from './RunningPage.module.css'

/** 러닝 진행: 실시간 거리·시간·경로 표시. 이 화면에 있는 동안 화면이 꺼지지 않아요. */
export default function RunningPage() {
  const meetingId = Number(useParams().id)
  const navigate = useNavigate()
  const meeting = useMeetingStore((state) => state.meetings.find((m) => m.id === meetingId))
  const finishMeeting = useMeetingStore((state) => state.finishMeeting)

  const { positions, distanceKm, elapsedSec, gpsError } = useRunTracker()
  const wakeLockSupported = useWakeLock()
  const [confirmOpen, setConfirmOpen] = useState(false)

  if (!meeting) {
    return <EmptyState icon="users" title="존재하지 않는 모임이에요" />
  }

  const course = getCourse(meeting.courseId)
  // 50m 이상 달린 뒤부터 평균 페이스 표시 (처음엔 값이 너무 튐)
  const averagePace = distanceKm >= 0.05 ? formatPace(Math.round(elapsedSec / distanceKm)) : `-'--"`

  const handleFinish = () => {
    // TODO: POST /api/meetings/:id/records { distanceKm, elapsedSec, positions }
    finishMeeting(meeting.id)
    navigate(meetingRoomPath(meeting.id), { replace: true })
  }

  return (
    <div className={styles.page}>
      <header className={styles.header}>
        <span className={styles.live}>러닝 중</span>
        <h1 className={styles.title}>{course.title}</h1>
      </header>

      <StatGrid
        items={[
          { label: `이동 거리 / ${formatDistance(course.distanceKm)}`, value: `${distanceKm.toFixed(2)}km`, tone: 'primary' },
          { label: '시간', value: formatElapsed(elapsedSec) },
          { label: '평균 페이스', value: averagePace },
        ]}
      />

      {gpsError && <Notice title="위치 정보를 가져올 수 없어요">{gpsError}</Notice>}
      {!wakeLockSupported && (
        <Notice title="화면 꺼짐 방지를 지원하지 않는 브라우저예요">러닝 중에는 화면을 켜 두세요. 화면이 꺼지면 기록이 멈춰요.</Notice>
      )}

      <LiveRouteMap positions={positions} />

      <BottomCTA>
        <Button size="lg" fullWidth variant="danger" onClick={() => setConfirmOpen(true)}>
          러닝 종료
        </Button>
      </BottomCTA>

      <Modal
        open={confirmOpen}
        onClose={() => setConfirmOpen(false)}
        title="러닝을 종료할까요?"
        footer={
          <div className={styles.modalButtons}>
            <Button variant="outline" fullWidth onClick={() => setConfirmOpen(false)}>
              계속 달리기
            </Button>
            <Button variant="danger" fullWidth onClick={handleFinish}>
              종료하기
            </Button>
          </div>
        }
      >
        <p className={styles.summary}>
          지금까지 <strong>{distanceKm.toFixed(2)}km</strong>를 <strong>{formatElapsed(elapsedSec)}</strong> 동안 달렸어요.
        </p>
      </Modal>
    </div>
  )
}
