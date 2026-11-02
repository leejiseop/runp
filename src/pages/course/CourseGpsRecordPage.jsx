import { useEffect, useRef, useState } from 'react'
import { useBlocker, useNavigate } from 'react-router-dom'
import { Button, Modal, Notice, StatGrid } from '@/components/common'
import KakaoRouteMap from '@/components/course/KakaoRouteMap'
import SlideToUnlock from '@/components/course/SlideToUnlock'
import SubHeader from '@/components/layout/SubHeader'
import { PATHS } from '@/constants/navigation'
import useGpsCourseRecorder, { MIN_COURSE_KM, RESUME_RADIUS_M } from '@/hooks/useGpsCourseRecorder'
import useWakeLock from '@/hooks/useWakeLock'
import useCourseDraftStore from '@/stores/useCourseDraftStore'
import useScreenLockStore from '@/stores/useScreenLockStore'
import { formatElapsed } from '@/utils/format'
import { LOOP_RADIUS_M } from '@/utils/gpsCourse'
import styles from './CourseGpsRecordPage.module.css'

const RELOCK_MS = 5000 // 잠금을 풀고 이 시간 동안 화면을 터치하지 않으면 다시 잠겨요
const TOUCH_START_EVENTS = ['touchstart', 'mousedown'] // 화면에 손이 닿음 (PC는 마우스)
const TOUCH_END_EVENTS = ['touchend', 'touchcancel', 'mouseup', 'keydown'] // 화면에서 손을 뗌 (키보드로 조작해도 5초를 다시 시작)

// GPS는 3초마다 점이 찍혀서 번호 점은 숨기고 경로 선만 그려요 (매 렌더마다 새 배열을 만들지 않도록 상수로)
const NO_MARKERS = []
const LOOP_FOCUS_LEVEL = 2 // 출발점 근처에서 확대할 수준 (15m 원이 잘 보이도록)

/** 하단 안내 문구: 순환 판정 > 1km 채움 > 남은 거리 */
function getHint(recorder, remainingM) {
  if (recorder.isLoop) return '지금 기록을 완료하면 출발점과 이어서 순환 코스로 만들어요'
  if (recorder.isLongEnough) return '코스로 만들 수 있는 거리를 채웠어요! 파란 원 안으로 들어가면 순환 코스가 돼요'
  return `${MIN_COURSE_KM}km 이상 기록하면 완료할 수 있어요 (${remainingM}m 남음)`
}

/**
 * GPS 코스 생성 2단계: 코스 기록 (3초마다 지점 기록 · 일시정지/재시작)
 * - [기록 완료]: 1km 이상 기록하면 눌려요 → 러닝 기록 화면으로
 * - [기록 그만두기]: 기록을 버리고 나가요 (확인창)
 * - 그 밖에 화면을 벗어나면(하단 탭·뒤로 가기 등) 코스 생성이 취소된다고 확인받아요 (useBlocker)
 * - 화면 잠금: 기록하는 동안 화면이 켜져 있어서 오작동을 막으려고 처음부터 잠겨 있어요.
 *   잠겨 있으면 버튼 자리에 [밀어서 잠금 해제]만 보이고, 하단 탭·상단 [<] 버튼은 숨겨지고, 지도는 손으로 움직일 수 없어요.
 *   화면을 터치하는 동안에는 잠기지 않고, 손을 떼고 5초 동안 터치가 없으면 다시 잠겨요
 * - 순환 판정: 1km 이상 기록하면 출발점에 파란 원(반경 15m)을 그려요. 순환으로 판정되면 초록 원 + 말풍선으로 바뀌고,
 *   그 상태로 [기록 완료]를 누르면 출발점과 이어서 순환 코스가 돼요. 출발점 근처에서는 원이 보이도록 지도를 확대해요
 */
export default function CourseGpsRecordPage() {
  const navigate = useNavigate()
  const recorder = useGpsCourseRecorder()
  const wakeLockSupported = useWakeLock() // 기록하는 동안 화면 꺼짐 방지
  const setDraftElapsedSec = useCourseDraftStore((state) => state.setElapsedSec)
  const [modal, setModal] = useState(null) // null | 'tooFar' | 'quit'

  // 화면 잠금 — 하단 탭(BottomNav)도 같이 보도록 store 에 둬요
  const isLocked = useScreenLockStore((state) => state.isLocked)
  const lock = useScreenLockStore((state) => state.lock)
  const unlock = useScreenLockStore((state) => state.unlock)

  // 들어오면 잠그고, 벗어나면 풀어요 (다른 화면의 하단 탭이 잠긴 채로 남지 않게)
  useEffect(() => {
    lock()
    return unlock
  }, [lock, unlock])

  // 풀린 동안: 화면에 손이 닿으면 타이머를 멈추고, 손을 다 떼면 5초를 새로 시작해요
  useEffect(() => {
    if (isLocked) return
    let timer = setTimeout(lock, RELOCK_MS)
    const stopTimer = () => clearTimeout(timer)
    const restartTimer = (event) => {
      if (event.touches?.length > 0) return // 아직 화면에 닿아 있는 손가락이 있어요
      clearTimeout(timer)
      timer = setTimeout(lock, RELOCK_MS)
    }

    // true: 지도처럼 터치를 자기만 쓰는 요소에서도 먼저 감지해요
    TOUCH_START_EVENTS.forEach((name) => window.addEventListener(name, stopTimer, true))
    TOUCH_END_EVENTS.forEach((name) => window.addEventListener(name, restartTimer, true))
    return () => {
      clearTimeout(timer)
      TOUCH_START_EVENTS.forEach((name) => window.removeEventListener(name, stopTimer, true))
      TOUCH_END_EVENTS.forEach((name) => window.removeEventListener(name, restartTimer, true))
    }
  }, [isLocked, lock])

  // [기록 완료]·[기록 그만두기]로 나갈 때는 확인창을 띄우지 않아요 (그만두기는 이미 확인했으니까)
  const allowLeaveRef = useRef(false)
  const blocker = useBlocker(({ currentLocation, nextLocation }) => !allowLeaveRef.current && currentLocation.pathname !== nextLocation.pathname)

  const remainingM = Math.max(0, Math.round((MIN_COURSE_KM - recorder.distanceKm) * 1000)) // 최소 거리(1km)까지 남은 거리

  // [재시작]: 마지막 지점에서 30m 안이면 바로 재시작, 벗어났으면 안내
  const handleResume = () => {
    if (recorder.canResume) recorder.resume()
    else setModal('tooFar')
  }

  // 기록 완료 → 걸린 시간도 넘겨서 러닝 기록 화면으로
  const complete = () => {
    if (recorder.isLoop) recorder.closeLoop()
    setDraftElapsedSec(recorder.elapsedSec)
    allowLeaveRef.current = true
    navigate(PATHS.COURSE_GPS_RESULT, { replace: true })
  }
  const quit = () => {
    allowLeaveRef.current = true
    navigate(PATHS.COURSE_CREATE, { replace: true })
  }

  const loopCircle = recorder.isLongEnough
    ? {
        center: recorder.points[0],
        radiusM: LOOP_RADIUS_M,
        tone: recorder.isLoop ? 'green' : 'blue',
        message: recorder.isLoop ? '여기서 종료하면 순환 코스로 생성돼요' : undefined,
      }
    : null

  return (
    <>
      <SubHeader title="코스 기록" hideBack={isLocked} />

      <div className={styles.map}>
        <KakaoRouteMap
          points={recorder.points}
          markers={NO_MARKERS}
          currentPosition={recorder.position}
          locked={isLocked}
          circle={loopCircle}
          focusLevel={recorder.isNearStart ? LOOP_FOCUS_LEVEL : null}
        />
        <span className={`${styles.status} ${recorder.isPaused ? styles.paused : ''}`}>
          {recorder.isPaused ? '일시정지' : '기록 중'}
        </span>
      </div>

      <StatGrid
        items={[
          { label: '거리', value: `${recorder.distanceKm.toFixed(2)}km`, tone: 'primary' },
          { label: '시간', value: formatElapsed(recorder.elapsedSec) },
          { label: '지점', value: `${recorder.points.length}개` },
        ]}
      />

      {recorder.gpsError && <Notice title="위치를 확인할 수 없어요">{recorder.gpsError}</Notice>}
      {!wakeLockSupported && <Notice title="화면 꺼짐 방지를 지원하지 않는 브라우저예요">기록하는 동안 화면을 켜 두세요.</Notice>}

      <div className={styles.buttons}>
        {isLocked ? (
          <SlideToUnlock onUnlock={unlock} />
        ) : (
          <>
            {recorder.isPaused ? (
              <Button size="lg" fullWidth variant="outline" leftIcon="play" onClick={handleResume}>
                재시작
              </Button>
            ) : (
              <Button size="lg" fullWidth variant="outline" onClick={recorder.pause}>
                일시정지
              </Button>
            )}
            <Button size="lg" fullWidth onClick={complete} disabled={!recorder.isLongEnough}>
              기록 완료
            </Button>
          </>
        )}
      </div>
      <p className={styles.hint}>{getHint(recorder, remainingM)}</p>
      {/* 잠겨 있으면 숨겨요 (실수로 눌러 기록을 버리지 않게) */}
      {!isLocked && (
        <Button variant="ghost" size="sm" fullWidth onClick={() => setModal('quit')} className={styles.quitButton}>
          기록 그만두기
        </Button>
      )}

      {/* 재시작하려는데 30m 넘게 벗어난 경우 */}
      <Modal
        open={modal === 'tooFar'}
        onClose={() => setModal(null)}
        title={`기록 위치에서 ${RESUME_RADIUS_M}m 넘게 벗어났어요`}
        footer={
          <div className={styles.modalButtons}>
            <Button variant="outline" fullWidth onClick={() => setModal(null)}>
              돌아가서 재시작
            </Button>
            {recorder.isLongEnough ? (
              <Button fullWidth onClick={complete}>
                여기까지 기록 완료
              </Button>
            ) : (
              <Button variant="danger" fullWidth onClick={() => setModal('quit')}>
                기록 그만두기
              </Button>
            )}
          </div>
        }
      >
        <p className={styles.modalText}>
          재시작하려면 마지막 기록 지점에서 {RESUME_RADIUS_M}m 안으로 들어와 주세요. (지금 약 {recorder.distanceFromLastM}m)
          <br />
          {recorder.isLongEnough ? '여기까지 기록을 완료할 수도 있어요.' : `아직 ${MIN_COURSE_KM}km가 안 돼서 지금 끝내면 코스를 만들 수 없어요.`}
        </p>
      </Modal>

      {/* 기록 그만두기 확인 */}
      <Modal
        open={modal === 'quit'}
        onClose={() => setModal(null)}
        title="기록을 그만둘까요?"
        footer={
          <div className={styles.modalButtons}>
            <Button variant="outline" fullWidth onClick={() => setModal(null)}>
              계속 기록
            </Button>
            <Button variant="danger" fullWidth onClick={quit}>
              그만두기
            </Button>
          </div>
        }
      >
        <p className={styles.modalText}>지금까지 기록한 경로({recorder.distanceKm.toFixed(2)}km)는 저장되지 않아요.</p>
      </Modal>

      {/* 하단 탭·뒤로 가기 등으로 화면을 벗어나려 할 때 */}
      <Modal
        open={blocker.state === 'blocked'}
        onClose={() => blocker.reset()}
        title="코스 기록을 그만둘까요?"
        footer={
          <div className={styles.modalButtons}>
            <Button variant="outline" fullWidth onClick={() => blocker.reset()}>
              계속 기록
            </Button>
            <Button variant="danger" fullWidth onClick={() => blocker.proceed()}>
              이동
            </Button>
          </div>
        }
      >
        <p className={styles.modalText}>현재 화면을 벗어나면 코스 생성이 취소됩니다. 이동하시겠습니까?</p>
      </Modal>
    </>
  )
}
