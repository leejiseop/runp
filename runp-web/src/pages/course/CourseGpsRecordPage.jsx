import { useEffect, useRef, useState } from 'react'
import { useBlocker, useNavigate } from 'react-router-dom'
import { Button, Modal, Notice, StatGrid } from '@/components/common'
import KakaoRouteMap from '@/components/course/KakaoRouteMap'
import SlideToUnlock from '@/components/course/SlideToUnlock'
import SubHeader from '@/components/layout/SubHeader'
import { MIN_COURSE_DISTANCE_M, SERVER_MIN_DISTANCE_RATIO } from '@/constants/gpsCourse' // 코스 최소 거리(1km), 서버 통과 비율(90%)
import { PATHS } from '@/constants/navigation'
import useGpsCourseRecorder, { MIN_COURSE_KM, RESUME_RADIUS_M } from '@/hooks/useGpsCourseRecorder'
import useWakeLock from '@/hooks/useWakeLock'
import useCourseDraftStore from '@/stores/useCourseDraftStore'
import useScreenLockStore from '@/stores/useScreenLockStore'
import { formatElapsed } from '@/utils/format'
import { getRefinedDistanceM, LOOP_RADIUS_M } from '@/utils/gpsCourse'
import styles from './CourseGpsRecordPage.module.css'

const RELOCK_MS = 5000 // 잠금을 풀고 이 시간 동안 화면을 터치하지 않으면 다시 잠겨요
const TOUCH_START_EVENTS = ['touchstart', 'mousedown'] // 화면에 손이 닿음 (PC는 마우스)
const TOUCH_END_EVENTS = ['touchend', 'touchcancel', 'mouseup', 'keydown'] // 화면에서 손을 뗌 (키보드로 조작해도 5초를 다시 시작)

// GPS는 3초마다 점이 찍혀서 번호 점은 숨기고 경로 선만 그려요 (매 렌더마다 새 배열을 만들지 않도록 상수로)
const NO_MARKERS = []
const STATUS_LABELS = { paused: '일시정지', waiting: '위치 찾는 중', weak: '위치 신호 약함', stopped: '자동 정지', recording: '기록 중' }
const POSITION_MESSAGES = { weak: '위치 신호가 약해요', stopped: '자동 정지 상태예요' }
const CIRCLE_FOCUS_LEVEL = 2 // 원 중심(출발점·일시정지 지점) 근처에서 확대할 수준 (15m 원이 잘 보이도록)
const MIN_REFINED_DISTANCE_M = MIN_COURSE_DISTANCE_M * SERVER_MIN_DISTANCE_RATIO  // 정제 거리가 이보다 짧으면 코스 확인 화면에서 막힘 (1000m * 0.9 = 900m) -> 기록 완료 때 미리 안내

/**
 * GPS 코스 생성 2단계: 코스 기록 (3초마다 지점 기록 · 일시정지/재시작)
 * - [기록 완료]: 1km 이상 기록하면 눌려요 → 러닝 기록 화면으로
 * - [기록 그만두기]: 기록을 버리고 나가요 (확인창)
 * - 그 밖에 화면을 벗어나면(하단 탭·뒤로 가기 등) 임시저장된다고 알려주고 확인받아요 (useBlocker). 코스 생성에서 방법을 고르면 이어서 할 수 있어요
 * - 화면 잠금: 기록하는 동안 화면이 켜져 있어서 오작동을 막으려고 처음부터 잠겨 있어요.
 *   잠겨 있으면 버튼 자리에 [밀어서 잠금 해제]만 보이고, 하단 탭·상단 [<] 버튼은 숨겨지고, 지도는 손으로 움직일 수 없어요.
 *   화면을 터치하는 동안에는 잠기지 않고, 손을 떼고 5초 동안 터치가 없으면 다시 잠겨요
 * - 순환 판정: 1km 이상 기록하면 출발점에 파란 원(반경 15m)을 그려요. 순환으로 판정되면 초록 원 + 말풍선으로 바뀌고,
 *   그 상태로 [기록 완료]를 누르면 출발점과 이어서 순환 코스가 돼요. 출발점 근처에서는 원이 보이도록 지도를 확대해요
 * - 자동 정지: 약 6초 동안 멈춰 있으면 시간이 멈추고 내 위치 위에 노란 말풍선을 띄워요(순환 말풍선이 있으면 그것만). 새 지점이 찍히면 다시 시작
 * - 위치 찾는 중: 첫 위치를 받기 전에는 시간이 멈춰 있고 [일시정지]도 못 눌러요. 5초가 지나면 이유를 안내해요 (오차가 크면 현재 오차까지)
 * - 신호 약함: 기록 중 10초 동안 새 위치가 안 오면 상태와 말풍선으로 알려줘요. 새 위치가 오면 풀려요
 * - 일시정지: 일시정지 지점에 반경 15m 원을 그려요(이때는 순환 원 대신). 벗어나면 파란 원 + 내 위치에서 이어지는 점선 + [재시작] 비활성 + 지도 상단 안내, 돌아오면 초록 원 + 활성 + 말풍선.
 *   일시정지 지점 근처에서도 지도를 확대해요
 */
export default function CourseGpsRecordPage() {
  const navigate = useNavigate()
  const recorder = useGpsCourseRecorder()
  const wakeLockSupported = useWakeLock() // 기록하는 동안 화면 꺼짐 방지
  const setDraftElapsedSec = useCourseDraftStore((state) => state.setElapsedSec)
  const [modal, setModal] = useState(null) // null | 'quit' | 'tooShort'
  const [refinedDistanceM, setRefinedDistanceM] = useState(0) // 안내 창에 보여 줄 정제 거리(m)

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

  // 기록 완료 → 걸린 시간도 넘겨서 러닝 기록 화면으로
  const complete = () => {
    // 정제 거리를 먼저 확인 - 순환으로 닫기(closeLoop) 전에 해야 막혔을 때 그대로 이어서 기록 할 수 있음
    const refinedM = getRefinedDistanceM(recorder.points)
    if (refinedM < MIN_REFINED_DISTANCE_M) {
      setRefinedDistanceM(refinedM)   // 안내 창에 보여 줄 거리
      setModal('tooShort')  // 안내 창 열기
      return  // 다음 화면으로 넘어가지 않음 (기록 계속)
    }
    if (recorder.isLoop) recorder.closeLoop()
    setDraftElapsedSec(recorder.elapsedSec)
    allowLeaveRef.current = true
    navigate(PATHS.COURSE_GPS_RESULT, { replace: true })
  }
  const quit = () => {
    recorder.discardBackup()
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
  const getStatusKey = () => {
    if (recorder.isPaused) return 'paused'
    if (recorder.isWaitingForPosition) return 'waiting'
    if (recorder.isSignalWeak) return 'weak'
    return recorder.isStopped ? 'stopped' : 'recording'
  }
  const statusKey = getStatusKey()
  const resumeCircle = {
    center: recorder.points[recorder.points.length - 1],
    radiusM: RESUME_RADIUS_M,
    tone: recorder.canResume ? 'green' : 'blue',
    message: recorder.canResume ? '재시작할 수 있어요' : undefined,
  }

  return (
    <>
      <SubHeader title="코스 기록" hideBack={isLocked} />

      <div className={styles.map}>
        <KakaoRouteMap
          points={recorder.points}
          markers={NO_MARKERS}
          currentPosition={recorder.position}
          locked={isLocked}
          circle={recorder.isPaused ? resumeCircle : loopCircle}
          guideTarget={recorder.isPaused && !recorder.canResume ? resumeCircle.center : null}
          positionMessage={recorder.isLoop ? undefined : POSITION_MESSAGES[statusKey]}
          focusLevel={recorder.isMapZoomed ? CIRCLE_FOCUS_LEVEL : null}
        />
        <span className={`${styles.status} ${statusKey !== 'recording' ? styles.paused : ''}`}>{STATUS_LABELS[statusKey]}</span>
        {/* 원이 화면 밖이어도 보이도록 지도 위에 고정해요 */}
        {recorder.isPaused && !recorder.canResume && (
          <p className={styles.resumeNotice} role="status">
            파란 원 안으로 돌아오면 재시작할 수 있어요 (약 {recorder.distanceFromLastM}m)
          </p>
        )}
      </div>

      <StatGrid
        items={[
          { label: '거리', value: `${recorder.distanceKm.toFixed(2)}km`, tone: 'primary' },
          { label: '시간', value: formatElapsed(recorder.elapsedSec) },
          { label: '지점', value: `${recorder.points.length}개` },
        ]}
      />

      {recorder.isFirstFixSlow && recorder.rejectedAccuracy !== null ? (
        <Notice title="위치 정확도가 낮아요">
          현재 오차 약 {Math.round(recorder.rejectedAccuracy)}m예요. 하늘이 보이는 곳으로 이동해 보세요.
        </Notice>
      ) : recorder.gpsError ? (
        <Notice title="위치를 확인할 수 없어요">{recorder.gpsError}</Notice>
      ) : (
        recorder.isFirstFixSlow && <Notice title="위치를 찾고 있어요">위치 신호를 찾고 있어요. 하늘이 보이는 곳으로 이동해 보세요.</Notice>
      )}
      {!wakeLockSupported && <Notice title="화면 꺼짐 방지를 지원하지 않는 브라우저예요">기록하는 동안 화면을 켜 두세요.</Notice>}

      <div className={styles.buttons}>
        {isLocked ? (
          <SlideToUnlock onUnlock={unlock} />
        ) : (
          <>
            {recorder.isPaused ? (
              <Button size="lg" fullWidth variant="outline" leftIcon="play" onClick={recorder.resume} disabled={!recorder.canResume}>
                재시작
              </Button>
            ) : (
              <Button size="lg" fullWidth variant="outline" onClick={recorder.pause} disabled={recorder.isWaitingForPosition}>
                일시정지
              </Button>
            )}
            <Button size="lg" fullWidth onClick={complete} disabled={!recorder.isLongEnough}>
              기록 완료
            </Button>
          </>
        )}
      </div>
      <p className={styles.hint}>
        {recorder.isLongEnough ? '코스로 만들 수 있는 거리를 채웠어요!' : `${MIN_COURSE_KM}km 이상 기록하면 완료할 수 있어요 (${remainingM}m 남음)`}
      </p>
      {/* 잠겨 있으면 숨겨요 (실수로 눌러 기록을 버리지 않게) */}
      {!isLocked && (
        <Button variant="ghost" size="sm" fullWidth onClick={() => setModal('quit')} className={styles.quitButton}>
          기록 그만두기
        </Button>
      )}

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

      {/* 정제 거리가 900m 미만이라 기록 완료를 막았을 때 */}
      <Modal
        open={modal === 'tooShort'}
        onClose={() => setModal(null)}
        title="조금 더 달려주세요"
        footer={
          <Button fullWidth onClick={() => setModal(null)}>이어서 기록하기</Button>
        }
      >
        <p className={styles.modalText}>
          GPS 오차를 보정한 거리는 {refinedDistanceM}m예요.
          <br />
          코스로 만들려면 약 {MIN_REFINED_DISTANCE_M - refinedDistanceM}m 이상 더 달려야 해요.
        </p>
        <p className={styles.modalNote}>코스는 GPS 흔들림을 빼고 저장해서 화면 거리보다 짧아질 수 있어요.</p>
      </Modal>

      {/* 하단 탭·뒤로 가기 등으로 화면을 벗어나려 할 때 */}
      <Modal
        open={blocker.state === 'blocked'}
        onClose={() => blocker.reset()}
        title="기록 화면에서 나갈까요?"
        footer={
          <div className={styles.modalButtons}>
            <Button variant="outline" fullWidth onClick={() => blocker.reset()}>
              계속 기록
            </Button>
            <Button fullWidth onClick={() => blocker.proceed()}>
              이동
            </Button>
          </div>
        }
      >
        <p className={styles.modalText}>지금까지 기록은 임시저장돼요. 코스 생성에서 방법을 고르면 이어서 할 수 있어요.</p>
      </Modal>
    </>
  )
}
