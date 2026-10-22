import { useNavigate } from 'react-router-dom'
import { BottomCTA, Button } from '@/components/common'
import DrawRouteMap from '@/components/course/DrawRouteMap'
import SubHeader from '@/components/layout/SubHeader'
import { courseFormPath } from '@/constants/navigation'
import useCourseDraftStore from '@/stores/useCourseDraftStore'
import { getTotalDistanceKm } from '@/utils/geo'
import styles from './CourseDrawPage.module.css'

/** 코스 직접 그리기: 지도를 터치할 때마다 지점이 찍히고 순서대로 선이 이어져요 */
export default function CourseDrawPage() {
  const navigate = useNavigate()
  const points = useCourseDraftStore((state) => state.points)
  const addPoint = useCourseDraftStore((state) => state.addPoint)
  const undoPoint = useCourseDraftStore((state) => state.undoPoint)

  const distanceKm = getTotalDistanceKm(points)

  return (
    <>
      <SubHeader title="코스 직접 그리기" />
      <p className={styles.hint}>지도를 터치해서 달릴 지점을 순서대로 찍어주세요.</p>

      <div className={styles.mapArea}>
        <DrawRouteMap points={points} onMapClick={addPoint} />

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
        <Button size="lg" fullWidth disabled={points.length < 2} onClick={() => navigate(courseFormPath('draw'))}>
          그리기 완료
        </Button>
      </BottomCTA>
    </>
  )
}
