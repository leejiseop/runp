import { useNavigate } from 'react-router-dom'
import { BottomCTA, Button, Card, Notice } from '@/components/common'
import KakaoRouteMap from '@/components/course/KakaoRouteMap'
import SubHeader from '@/components/layout/SubHeader'
import { PATHS } from '@/constants/navigation'
import useCurrentPosition from '@/hooks/useCurrentPosition'
import { MIN_COURSE_KM, RESUME_RADIUS_M } from '@/hooks/useGpsCourseRecorder'
import useCourseDraftStore from '@/stores/useCourseDraftStore'
import styles from './CourseGpsReadyPage.module.css'

const GUIDES = [
  '기록하는 동안 화면을 켜 두세요. 화면이 꺼지면 위치를 받을 수 없어요.',
  '3초마다 현재 위치가 코스 지점으로 기록돼요.',
  `코스로 만들려면 최소 ${MIN_COURSE_KM}km 이상 기록해야 해요.`,
  `일시정지 후 다시 시작하려면 마지막 기록 지점 ${RESUME_RADIUS_M}m 안에 있어야 해요.`,
  '차도·자전거 도로를 피해 안전하게 이동해 주세요.',
]

/** GPS 코스 생성 1단계: 러닝 시작 안내 (현재 위치 지도 + 안내사항 + [코스 생성 시작]) */
export default function CourseGpsReadyPage() {
  const navigate = useNavigate()
  const { position, gpsError } = useCurrentPosition()
  const resetDraft = useCourseDraftStore((state) => state.reset)

  const handleStart = () => {
    resetDraft() // 새 기록 시작
    navigate(PATHS.COURSE_GPS_RECORD)
  }

  return (
    <>
      <SubHeader title="러닝 시작" />

      <div className={styles.map}>
        <KakaoRouteMap points={[]} currentPosition={position} />
      </div>

      {gpsError && <Notice title="위치를 확인할 수 없어요">{gpsError}</Notice>}

      <Card className={styles.guide}>
        <h2 className={styles.guideTitle}>안내사항</h2>
        <ul className={styles.guideList}>
          {GUIDES.map((guide) => (
            <li key={guide}>{guide}</li>
          ))}
        </ul>
      </Card>

      <BottomCTA>
        <Button size="lg" fullWidth leftIcon="play" onClick={handleStart}>
          코스 생성 시작
        </Button>
      </BottomCTA>
    </>
  )
}
