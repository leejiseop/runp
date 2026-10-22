import { useNavigate } from 'react-router-dom'
import { BottomCTA, Button } from '@/components/common'
import KakaoRouteMap from '@/components/course/KakaoRouteMap'
import SubHeader from '@/components/layout/SubHeader'
import { courseConfirmPath } from '@/constants/navigation'
import useCourseDraftStore from '@/stores/useCourseDraftStore'
import { getTotalDistanceKm } from '@/utils/geo'
import styles from './CourseDrawPage.module.css'

// TODO(임시): 카카오맵 키 없이 코스 확인 화면을 보기 위한 예시 경로 — [(임시)그리기 완료] 버튼과 함께 삭제
const SAMPLE_POINTS = [
  { lat: 37.5284, lng: 126.9326 },
  { lat: 37.53, lng: 126.929 },
  { lat: 37.5265, lng: 126.9235 },
  { lat: 37.524, lng: 126.928 },
]

/** 코스 직접 그리기: 지도를 터치할 때마다 지점이 찍히고 순서대로 선이 이어져요 */
export default function CourseDrawPage() {
  const navigate = useNavigate()
  const points = useCourseDraftStore((state) => state.points)
  const addPoint = useCourseDraftStore((state) => state.addPoint)
  const undoPoint = useCourseDraftStore((state) => state.undoPoint)
  const resetDraft = useCourseDraftStore((state) => state.reset)

  // TODO(임시): 예시 경로로 채우고 코스 확인 화면으로 — 나중에 삭제
  const finishWithSample = () => {
    resetDraft()
    SAMPLE_POINTS.forEach(addPoint)
    navigate(courseConfirmPath('draw'))
  }

  const distanceKm = getTotalDistanceKm(points)

  return (
    <>
      <SubHeader title="코스 직접 그리기" />
      <p className={styles.hint}>지도를 터치해서 달릴 지점을 순서대로 찍어주세요.</p>

      <div className={styles.mapArea}>
        <KakaoRouteMap points={points} onMapClick={addPoint} />

        {/* 지도 위: 현재 거리 + 되돌리기 */}
        <div className={styles.toolbar}>
          <span className={styles.summary}>
            지점 {points.length}개 · <strong>{distanceKm.toFixed(2)}km</strong>
          </span>
          <Button variant="white" size="sm" leftIcon="undo" onClick={undoPoint} disabled={points.length === 0}>
            되돌리기
          </Button>
        </div>
      </div>

      <BottomCTA>
        <Button size="lg" fullWidth disabled={points.length < 2} onClick={() => navigate(courseConfirmPath('draw'))}>
          그리기 완료
        </Button>
        {/* TODO(임시): 나중에 삭제 */}
        <Button variant="ghost" size="sm" fullWidth onClick={finishWithSample} className={styles.tempButton}>
          (임시)그리기 완료
        </Button>
      </BottomCTA>
    </>
  )
}
