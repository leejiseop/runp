import { useRef, useState } from 'react'
import { useBlocker, useNavigate } from 'react-router-dom'
import { BottomCTA, Button, Modal } from '@/components/common'
import KakaoRouteMap from '@/components/course/KakaoRouteMap'
import SubHeader from '@/components/layout/SubHeader'
import { LOOP_RADIUS_M, MAX_DRAW_COURSE_KM, MAX_DRAW_POINTS, MAX_SEGMENT_KM, MIN_DRAW_COURSE_KM, ROUTE_ERROR_MESSAGES } from '@/constants/courseDraw'
import { courseConfirmPath, courseDetailPath } from '@/constants/navigation'
import { findSimilarDrawCourse } from "@/api/gpsCourses"
import useCourseDrawer from '@/hooks/useCourseDrawer'
import styles from './CourseDrawPage.module.css'

/** 지도 위 안내 문구: 경로 요청 중 > 순환 완성 > 순환 가능 > 기본 */
function getHint(drawer) {
  if (drawer.isRouting) return '보행자 경로를 찾는 중이에요…'
  if (drawer.isLoop) return '순환 코스가 완성됐어요. 이어서 그리려면 되돌리기를 눌러주세요.'
  if (drawer.anchorCount >= 2) return '파란 원 안이나 출발 지점을 터치하면 순환 코스가 돼요.'
  return '지도를 터치해서 달릴 지점을 순서대로 찍어주세요. 출발 지점을 다시 누르면 순환 코스가 돼요.'
}

/**
 * 코스 직접 그리기: 지점을 찍을 때마다 보행자 도로를 따라 경로가 이어져요 (hooks/useCourseDrawer.js)
 * - [그리기 완료]: 1km 이상 그리면 눌려요 → 코스 확인 화면으로
 * - 처음 들어오면 지도 가운데에 그리기 규칙을 5초 동안 보여주고 서서히 사라져요 (지도 터치는 막지 않아요)
 * - 경로 서비스 장애로 직선으로 이으면 지도 가운데에 이유를 3초 동안 보여줘요 (그리기 규칙 안내와 같은 모양, 떠 있으면 이 안내만)
 * - 지점을 찍은 뒤 화면을 벗어나면(하단 탭·뒤로 가기 등) 임시저장된다고 알려주고 확인받아요 (useBlocker). 코스 생성에서 방법을 고르면 이어서 할 수 있어요
 */
export default function CourseDrawPage() {
  const navigate = useNavigate()
  const drawer = useCourseDrawer()
  const errorMessage = ROUTE_ERROR_MESSAGES[drawer.routeError]
  const [showGuide, setShowGuide] = useState(true) // 시간은 CSS 애니메이션(.guide)이 정하고, 끝나면 숨겨요
  const [ checking, setChecking ] = useState(false) // 서버에 비슷한 코스를 묻는 중 -> [그리기 완료] 잠금
  const [ similarCourse, setSimilarCourse ] = useState(null)  // 서버가 찾은 비슷한 코스 { courseId, courseName, locationName, distanceM }, 있으면 모달 열림

  // [그리기 완료]·비슷한 코스 안내창의 버튼으로 나갈 때는 확인창을 띄우지 않아요 (직접 고른 이동이니까)
  const allowLeaveRef = useRef(false)
  const blocker = useBlocker(
    ({ currentLocation, nextLocation }) => drawer.anchorCount > 0 && !allowLeaveRef.current && currentLocation.pathname !== nextLocation.pathname,
  )
  const leaveTo = (path) => {
    allowLeaveRef.current = true
    navigate(path)
  }

  // 확인 화면으로 (그리기 완료 / 그래도 만들기)
  const goToConfirm = () => leaveTo(courseConfirmPath('draw'))

  /**
   * [그리기 완료] 버튼
   * 비슷한 코스가 있으면 모달로 알려주고, 없으면 바로 확인 화면으로
   * 그리기는 실제로 뛴 게 아니라 GPS처럼 "같은 코스로 완주 기록"은 없음 -> 보러 가기 / 그래도 만들기 둘 중 선택
   */
  const handleComplete = async () => {
    setChecking(true)
    try {
      const { similarCourse: found } = await findSimilarDrawCourse(drawer.points)
      if (found) {
        setSimilarCourse(found) // 모달 열기 -> 사용자가 고름
        return
      }
      goToConfirm() // 비슷한 코스 없음 -> 바로 다음
    } catch {
      // 조회 실패해도 코스 만들기는 막지 않음 (안내용 기능이라서)
      goToConfirm()
    } finally {
      setChecking(false)  // 성공이든 실패든 잠금 풀기
    }
  }

  const remainingM = Math.max(0, Math.round((MIN_DRAW_COURSE_KM - drawer.distanceKm) * 1000)) // 1km까지 남은 거리
  // 지점이 2개 이상이면 순환 코스를 만들 수 있어요 → 출발 지점에 터치 범위를 파란 원으로 보여줘요
  const loopCircle = drawer.anchorCount >= 2 && !drawer.isLoop ? { center: drawer.markers[0], radiusM: LOOP_RADIUS_M } : null

  return (
    <>
      <SubHeader title="코스 직접 그리기" />
      <p className={`${styles.hint} ${drawer.isRouting ? styles.routing : ''}`}>{getHint(drawer)}</p>

      <div className={styles.mapArea}>
        <KakaoRouteMap points={drawer.points} markers={drawer.markers} onMapClick={drawer.addPoint} offsetLine isLoop={drawer.isLoop} circle={loopCircle} />

        {/* 직선으로 이었을 때 3초 안내 (key: 또 실패하면 3초를 다시 세요) */}
        {drawer.routeNotice && (
          <p
            key={drawer.routeNotice.id}
            className={`${styles.guide} ${styles.routeNotice}`}
            role="status"
            onAnimationEnd={() => {
              drawer.clearRouteNotice()
              setShowGuide(false) // 그리기 규칙 안내가 다시 처음부터 뜨지 않게
            }}
          >
            {drawer.routeNotice.message}
          </p>
        )}

        {/* 처음 5초: 그리기 규칙 안내 */}
        {showGuide && !drawer.routeNotice && (
          <div className={styles.guide} role="status" onAnimationEnd={() => setShowGuide(false)}>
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
          disabled={!drawer.isLongEnough || drawer.isRouting || checking}
          onClick={handleComplete}
        >
          {checking ? '비슷한 코스를 찾는 중...' : '그리기 완료'}
        </Button>
        {!drawer.isLongEnough && (
          <p className={styles.remaining}>
            {MIN_DRAW_COURSE_KM}km 이상 그리면 완료할 수 있어요 ({remainingM}m 남음)
          </p>
        )}
      </BottomCTA>

      {/* 하단 탭·뒤로 가기 등으로 화면을 벗어나려 할 때 */}
      <Modal
        open={blocker.state === 'blocked'}
        onClose={() => blocker.reset()}
        title="그리기 화면에서 나갈까요?"
        footer={
          <div className={styles.similarButtons}>
            <Button variant="outline" fullWidth onClick={() => blocker.reset()}>
              계속 그리기
            </Button>
            <Button fullWidth onClick={() => blocker.proceed()}>
              이동
            </Button>
          </div>
        }
      >
        <p className={styles.modalText}>지금까지 그린 코스는 임시저장돼요. 코스 생성에서 방법을 고르면 이어서 할 수 있어요.</p>
      </Modal>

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
      <Modal
      open={Boolean(similarCourse)}
      onClose={() => setSimilarCourse(null)}
      title="비슷한 코스가 이미 있어요"
      footer={
        <div className={styles.similarButtons}>
          <Button
            variant="outline"
            size="lg"
            fullWidth
            onClick={() => leaveTo(courseDetailPath(similarCourse.courseId))}
          >기존 코스 보러 가기</Button>
          <Button
            size="lg"
            fullWidth
            onClick={goToConfirm}
            >그래도 만들기</Button>
        </div>
      }
      >
        {similarCourse && (
          <p>
          {/* 아래 값은 전부 서버 응답(CourseSimilarResponse)에서 꺼낸 것 */}
            <strong>{similarCourse.courseName}</strong>
            <br />
            지역: {similarCourse.locationName}
            <br />
            거리: {(similarCourse.distanceM / 1000).toFixed(2)}km
          </p>
        )}
      </Modal>
    </>
  )
}
