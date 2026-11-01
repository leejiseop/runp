import { useEffect, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { BottomCTA, Button, Modal } from '@/components/common'
import KakaoRouteMap from '@/components/course/KakaoRouteMap'
import SubHeader from '@/components/layout/SubHeader'
import { MAX_DRAW_COURSE_KM, MAX_DRAW_POINTS, MAX_SEGMENT_KM, MIN_DRAW_COURSE_KM, ROUTE_ERROR_MESSAGES } from '@/constants/courseDraw'
import { courseConfirmPath } from '@/constants/navigation'
import useCourseDrawer from '@/hooks/useCourseDrawer'
import styles from './CourseDrawPage.module.css'

const GUIDE_MS = 5 * 1000 // 처음 들어왔을 때 그리기 규칙 안내를 보여주는 시간

/** 지도 위 안내 문구: 경로 요청 중 > 순환 완성 > 기본 */
function getHint(drawer) {
  if (drawer.isRouting) return '보행자 경로를 찾는 중이에요…'
  if (drawer.isLoop) return '순환 코스가 완성됐어요. 이어서 그리려면 되돌리기를 눌러주세요.'
  return '지도를 터치해서 달릴 지점을 순서대로 찍어주세요. 출발 지점을 다시 누르면 순환 코스가 돼요.'
}

/**
 * 코스 직접 그리기: 지점을 찍을 때마다 보행자 도로를 따라 경로가 이어져요 (hooks/useCourseDrawer.js)
 * - [그리기 완료]: 1km 이상 그리면 눌려요 → 코스 확인 화면으로
 * - 처음 들어오면 지도 가운데에 그리기 규칙을 5초 동안 보여줘요 (지도 터치는 막지 않아요)
 */
export default function CourseDrawPage() {
  const navigate = useNavigate()
  const drawer = useCourseDrawer()
  const errorMessage = ROUTE_ERROR_MESSAGES[drawer.routeError]
  const [showGuide, setShowGuide] = useState(true)

  useEffect(() => {
    const timer = setTimeout(() => setShowGuide(false), GUIDE_MS)
    return () => clearTimeout(timer)
  }, [])

  const remainingM = Math.max(0, Math.round((MIN_DRAW_COURSE_KM - drawer.distanceKm) * 1000)) // 1km까지 남은 거리

  return (
    <>
      <SubHeader title="코스 직접 그리기" />
      <p className={`${styles.hint} ${drawer.isRouting ? styles.routing : ''}`}>{getHint(drawer)}</p>

      <div className={styles.mapArea}>
        <KakaoRouteMap points={drawer.points} markers={drawer.markers} onMapClick={drawer.addPoint} />

        {/* 처음 5초: 그리기 규칙 안내 */}
        {showGuide && (
          <div className={styles.guide} role="status">
            <ul className={styles.guideList}>
              <li>지점은 최대 {MAX_DRAW_POINTS}개까지 찍을 수 있어요</li>
              <li>지점 사이 거리는 {MAX_SEGMENT_KM}km 이내여야 해요</li>
              <li>코스 총거리는 {MAX_DRAW_COURSE_KM}km 이내로 그릴 수 있어요</li>
            </ul>
          </div>
        )}

        {/* 지도 위: 현재 거리 + 되돌리기 */}
        <div className={styles.toolbar}>
          <span className={styles.summary}>
            지점 {drawer.pointCount}/{MAX_DRAW_POINTS}개 · <strong>{drawer.distanceKm.toFixed(2)}km</strong>
          </span>
          <Button variant="white" size="sm" leftIcon="undo" onClick={drawer.undo} disabled={drawer.anchorCount === 0 || drawer.isRouting}>
            되돌리기
          </Button>
        </div>
      </div>

      <BottomCTA>
        <Button
          size="lg"
          fullWidth
          disabled={!drawer.isLongEnough || drawer.isRouting}
          onClick={() => navigate(courseConfirmPath('draw'))}
        >
          그리기 완료
        </Button>
        {!drawer.isLongEnough && (
          <p className={styles.remaining}>
            {MIN_DRAW_COURSE_KM}km 이상 그리면 완료할 수 있어요 ({remainingM}m 남음)
          </p>
        )}
      </BottomCTA>

      {/* 경로를 못 받았을 때: 방금 찍은 지점은 이미 취소된 상태예요 */}
      <Modal
        open={Boolean(errorMessage)}
        onClose={drawer.clearRouteError}
        title={errorMessage?.title}
        footer={
          <Button fullWidth onClick={drawer.clearRouteError}>
            확인
          </Button>
        }
      >
        <p className={styles.modalText}>{errorMessage?.description}</p>
      </Modal>
    </>
  )
}
