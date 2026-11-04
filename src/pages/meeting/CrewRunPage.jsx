import { useCallback, useEffect, useRef, useState } from 'react'
import { useNavigate, useParams } from 'react-router-dom'
import { Badge, BottomCTA, Button, Card, EmptyState, Modal, Notice, StatGrid } from '@/components/common'
import SubHeader from '@/components/layout/SubHeader'
import Icon from '@/components/icons/Icon'
import SlideToUnlock from '@/components/course/SlideToUnlock'
import CrewRunMap from '@/components/meeting/CrewRunMap'
import ActiveRunNotice from '@/components/meeting/ActiveRunNotice'
import RunCountdown from '@/components/meeting/RunCountdown'
import RunGreeting from '@/components/meeting/RunGreeting'
import RunRecordCard from '@/components/meeting/RunRecordCard'
import RunTeammates from '@/components/meeting/RunTeammates'
import { getErrorMessage } from '@/api/client'
import { RUNNING_IN_PROGRESS, finishRunning, getMyActiveRun, startRunning } from '@/api/runningRecords'
import { RUN_ALLOWED_RADIUS_M, RUN_FINISH_RADIUS_M } from '@/constants/running'
import { PATHS, crewRunPath, meetingRoomPath, myRecordsPath } from '@/constants/navigation'
import useCourseArea from '@/hooks/useCourseArea'
import useCourseDetail from '@/hooks/useCourseDetail'
import useActiveRun from '@/hooks/useActiveRun'
import useCrewRunReady from '@/hooks/useCrewRunReady'
import useCrewRunTracker from '@/hooks/useCrewRunTracker'
import useNowAt from '@/hooks/useNowAt'
import useCurrentPosition from '@/hooks/useCurrentPosition'
import useWakeLock from '@/hooks/useWakeLock'
import useAuthStore from '@/stores/useAuthStore'
import useCrewRunStore, { getRunDeadlineLocalMs, getRunElapsedSec, restoredRunningRecordId } from '@/stores/useCrewRunStore'
import useScreenLockStore from '@/stores/useScreenLockStore'
import { claimRunTab } from '@/utils/crewRunTabLock'
import { formatDayTime, formatElapsed, formatPace } from '@/utils/format'
import {
  getDistanceM,
  formatKm,
  getFinishMode,
  getMinSaveDistanceM,
  toDistanceMeters,
  getResumeAvailability,
  getServerNowMs,
  getStartAvailability,
  toFinishBody,
  toPathBody,
} from '@/utils/running'
import styles from './CrewRunPage.module.css'

/**
 * 모임 러닝 (서버 연동): 준비(개인별 시작) → 진행(일시정지·종료) → 결과
 * 주소: /meetings/:id/crew-run — :id 는 모임 id(crewId)
 * - 약속·시작 가능·마감 시각, 출발·도착 좌표, 반경, 참가 여부(403)는 러닝 준비 정보 API 로 받아요
 * - 코스 선·이름은 코스 상세 API 로 받아요. 실패해도 러닝은 계속할 수 있어요 (지도에 코스 선만 빠져요)
 */
export default function CrewRunPage() {
  const crewId = Number(useParams().id)
  const run = useCrewRunStore((state) => state.run)
  const result = useCrewRunStore((state) => state.result)

  if (result?.crewId === crewId) return <RunResult crewId={crewId} result={result} />
  if (run?.crewId === crewId) return <RunInProgressScreen crewId={crewId} run={run} />
  return <RunReadyScreen crewId={crewId} runningCrewId={run?.crewId ?? null} />
}

const NO_POINTS = [] // 코스 경로·지나온 경로가 없을 때 (매번 새 배열을 만들지 않아 지도를 다시 그리지 않게)
// 화면 잠금 — GPS 코스 기록 화면(CourseGpsRecordPage)과 같은 값
const RELOCK_MS = 5000 // 잠금을 풀고 이 시간 동안 화면을 터치하지 않으면 다시 잠겨요
const TOUCH_START_EVENTS = ['touchstart', 'mousedown'] // 화면에 손이 닿음 (PC는 마우스)
const TOUCH_END_EVENTS = ['touchend', 'touchcancel', 'mouseup', 'keydown'] // 화면에서 손을 뗌 (키보드로 조작해도 5초를 다시 시작)
const MINUTE_MS = 60 * 1000

/**
 * 준비 화면이 다시 계산해야 하는 기기 시각들
 * - 시작 가능 시각(버튼 켜짐) · 마감 직후(버튼 꺼짐)
 * - 열리기 전이면 "(N분 남음)" 의 N 이 하나 줄어드는 시각
 */
const getReadyChangeTimes = ({ ready, receivedAt, nowMs }) => {
  const serverTimeMs = new Date(ready.serverTime).getTime()
  const toLocalMs = (serverMs) => receivedAt + (serverMs - serverTimeMs) // 서버 시각 → 기기 시각
  const opensAt = new Date(ready.startOpensAt).getTime()
  const closesAt = new Date(ready.finishDeadlineAt).getTime()
  const serverNowMs = getServerNowMs({ serverTime: ready.serverTime, receivedAt, nowMs })
  const times = [toLocalMs(opensAt), toLocalMs(closesAt) + 1]
  if (serverNowMs < opensAt) {
    const minutesLeft = Math.ceil((opensAt - serverNowMs) / MINUTE_MS)
    times.push(toLocalMs(opensAt - (minutesLeft - 1) * MINUTE_MS))
  }
  return times
}

// 준비 정보 API 가 막은 경우 (모임방 대기화면의 CLOSED_MESSAGES 와 같은 모양)
const READY_CLOSED_MESSAGES = {
  403: { title: '모임 참가자만 시작할 수 있어요', description: '모임에서 나갔거나 참가하지 않은 모임이에요.' },
  404: { title: '존재하지 않는 모임이에요', description: '삭제됐거나 없는 모임이에요.' },
}

function ReadyLoading() {
  return (
    <>
      <SubHeader title="모임 러닝" />
      <EmptyState icon="mapPin" title="러닝 정보를 불러오는 중이에요" />
    </>
  )
}

/** 준비 정보를 못 받았을 때: 403·404 는 모임 목록으로, 그 외(네트워크·400 등)는 [다시 시도] */
function ReadyError({ error, reload }) {
  const closed = READY_CLOSED_MESSAGES[error.status]
  return (
    <>
      <SubHeader title="모임 러닝" />
      {closed ? (
        <EmptyState
          icon="users"
          title={closed.title}
          description={closed.description}
          action={<Button to={PATHS.MEETING_LIST}>모임 목록으로</Button>}
        />
      ) : (
        <EmptyState
          icon="refresh"
          title="러닝 정보를 불러오지 못했어요"
          description={getErrorMessage(error, null, '잠시 후 다시 시도해 주세요.')}
          action={<Button onClick={reload}>다시 시도</Button>}
        />
      )}
    </>
  )
}

/** 준비 화면: 준비 정보 → 코스 상세 순서로 불러와요 */
function RunReadyScreen({ crewId, runningCrewId }) {
  const { ready, receivedAt, loading, error, reload } = useCrewRunReady(crewId)
  const { course } = useCourseDetail(ready?.courseId)
  // 이 기기에 진행 중 기록이 없을 때만, 서버에 남은 진행 중 기록(탭을 닫음 등)이 있는지 확인해요
  const activeRun = useActiveRun(runningCrewId === null)

  if (error) return <ReadyError error={error} reload={reload} />
  if (loading || !ready) return <ReadyLoading />
  return <RunReady ready={ready} receivedAt={receivedAt} course={course} runningCrewId={runningCrewId} activeRun={activeRun} />
}

/**
 * 진행 화면: 시작할 때 저장해 둔 준비 정보(좌표·반경·코스 id)로 그려요 → 새로고침 뒤 준비 정보 API 가 실패해도 계속 달려요
 * 준비 정보 없이 저장된 예전 기록만 준비 정보 API 로 채워요
 */
function RunInProgressScreen({ crewId, run }) {
  const tabStatus = useCrewRunStore((state) => state.tabStatus)
  useRestoredRunCheck(run, tabStatus === 'owner')
  const hasSavedInfo = Boolean(run.startPoint && run.endPoint)
  const { ready, error, reload } = useCrewRunReady(hasSavedInfo ? null : crewId)
  const info = hasSavedInfo ? run : ready
  const { course } = useCourseDetail(info?.courseId)
  // 시작 직후 3·2·1 카운트다운 (새로고침해도 끝나는 시각이 저장돼 있어서 남은 숫자부터 이어서 보여줘요)
  const [counting, setCounting] = useState(() => run.timerStartMs !== undefined && Date.now() < run.timerStartMs)
  const finishCountdown = useCallback(() => setCounting(false), [])

  if (tabStatus === 'checking') return <ReadyLoading />
  if (tabStatus === 'other') return <OtherTabRunning />
  if (counting) return <RunCountdown endsAtMs={run.timerStartMs} onDone={finishCountdown} />
  if (!info) return error ? <ReadyError error={error} reload={reload} /> : <ReadyLoading />
  return <RunInProgress info={info} course={course} run={run} />
}

const verifiedRecordIds = new Set() // 이 페이지에서 서버와 이미 비교한 기록 (화면을 오가도 한 번만 물어봐요)

/**
 * 저장소에서 복구한 기록(탭을 닫았다 다시 열기 등)이 서버에도 아직 진행 중인지 한 번 확인해요
 * - 같은 기록이면 이어서 달려요
 * - 서버에 없거나(정리됨·다른 기기에서 종료) 다른 기록이 진행 중이면 이 기기의 진행 상태를 지워요 → 준비 화면의 안내로 이어져요
 * - 확인하지 못하면(네트워크 등) 이 기기의 기록으로 계속 달려요
 * @param enabled  이 탭이 진행할 때만 (다른 탭이 진행 중이면 그 탭이 확인해요)
 */
function useRestoredRunCheck(run, enabled) {
  const clearRun = useCrewRunStore((state) => state.clearRun)
  const recordId = run.runningRecordId
  useEffect(() => {
    if (!enabled || recordId !== restoredRunningRecordId || verifiedRecordIds.has(recordId)) return
    verifiedRecordIds.add(recordId)
    getMyActiveRun()
      .then((active) => {
        if (active?.runningRecordId !== recordId && useCrewRunStore.getState().run?.runningRecordId === recordId) clearRun()
      })
      .catch(() => {})
  }, [enabled, recordId, clearRun])
}

/** 다른 탭에서 같은 러닝을 진행 중일 때: 이 탭에서는 기록하지 않아요 ([이 탭에서 이어 달리기]로 가져올 수 있어요) */
function OtherTabRunning() {
  return (
    <>
      <SubHeader title="모임 러닝" />
      <EmptyState
        icon="run"
        title="다른 탭에서 러닝 중이에요"
        description="러닝은 한 탭에서만 기록해요. 이 탭에서 이어 달리면 다른 탭의 기록 화면은 멈춰요."
        action={<Button onClick={() => claimRunTab({ steal: true })}>이 탭에서 이어 달리기</Button>}
      />
    </>
  )
}

/**
 * 준비: 시작 가능 시각(약속 5분 전) 이후 + 출발지 반경 안이면 [러닝 시작] 버튼이 켜져요 (최종 판단은 서버)
 * [러닝 시작] → 인사 화면(서버 요청 없음) → [출발하기] 에서 서버에 시작을 요청해요. 인사 단계는 화면 상태라 새로고침하면 준비로 돌아와요
 */
function RunReady({ ready, receivedAt, course, runningCrewId, activeRun }) {
  const navigate = useNavigate()
  const user = useAuthStore((state) => state.user)
  const startRun = useCrewRunStore((state) => state.startRun)
  const { position, gpsError } = useCurrentPosition()
  // 시작 가능 시각·마감·"N분 남음"이 바뀌는 순간에 맞춰 다시 계산해요 (일정 간격으로 깨우지 않아요)
  const now = useNowAt((nowMs) => getReadyChangeTimes({ ready, receivedAt, nowMs }))
  const [greeting, setGreeting] = useState(false) // 인사 화면을 보고 있는지
  const [submitting, setSubmitting] = useState(false)
  const [error, setError] = useState('')
  const submittingRef = useRef(false) // 버튼 연타 방지 (상태 갱신 전에 두 번 눌려도 한 번만 요청)

  // 시간은 서버 기준 (serverTime + 응답 뒤 흐른 시간), 반경은 서버가 준 값 (없으면 화면 기본값)
  const serverNowMs = getServerNowMs({ serverTime: ready.serverTime, receivedAt, nowMs: now })
  const radiusM = ready.allowedRadiusMeters ?? RUN_ALLOWED_RADIUS_M
  const availability = getStartAvailability({ ready, position, serverNowMs, radiusM })

  // 참가 여부는 준비 정보 API 가 403 으로 막아서 여기서는 따로 보지 않아요
  let blockedReason = null
  if (!user) blockedReason = '로그인하면 러닝을 시작할 수 있어요.'
  else if (runningCrewId !== null) blockedReason = '다른 모임에서 러닝 중이에요.'
  else if (activeRun.active) blockedReason = '진행 중이던 러닝을 먼저 정리해 주세요.'
  else if (!availability.canStart) blockedReason = availability.reason
  const blockedTitle = availability.closed && blockedReason === availability.reason ? '시작할 수 없어요' : '아직 시작할 수 없어요'

  // [출발하기]: 서버 시작 요청. 성공하면 진행 중 기록이 생겨서 3·2·1 카운트다운 화면으로 바뀌어요
  const handleStart = async () => {
    if (blockedReason || submittingRef.current) return
    submittingRef.current = true
    setSubmitting(true)
    setError('')
    const startPosition = position // 요청 중에 위치가 바뀌어도 보낸 값을 시작 위치로 저장
    try {
      const response = await startRunning(ready.crewId, {
        latitude: startPosition.lat,
        longitude: startPosition.lng,
        // TODO: 서버는 모임 출발지를 DB에서 읽어서 이 두 값은 받기만 하고 쓰지 않아요 (하위 호환) — 서버 필드 삭제 때 같이 빼요
        startLatitude: ready.startPoint.lat,
        startLongitude: ready.startPoint.lng,
      })
      startRun(response, startPosition, ready)
    } catch (e) {
      // 서버에 끝나지 않은 기록이 남아 있으면(다른 탭·기기 등) 에러 대신 정리 안내를 보여줘요 (다른 409 와 코드로 구분)
      if (e?.status === 409 && e?.serverMessage === RUNNING_IN_PROGRESS) {
        setGreeting(false)
        activeRun.refresh()
        return
      }
      setError(getErrorMessage(e, null, '러닝을 시작하지 못했어요. 잠시 후 다시 시도해 주세요.'))
    } finally {
      submittingRef.current = false
      setSubmitting(false)
    }
  }

  if (greeting) {
    return (
      <RunGreeting
        nickname={ready.myNickname}
        distanceToStartM={availability.distanceToStartM}
        radiusM={radiusM}
        blockedReason={blockedReason}
        blockedTitle={blockedTitle}
        gpsError={gpsError}
        error={error}
        submitting={submitting}
        onStart={handleStart}
        onBack={() => {
          setGreeting(false)
          setError('')
        }}
      />
    )
  }

  return (
    <>
      <SubHeader title="러닝 시작" />
      <div className={styles.page}>
        <Card className={styles.info}>
          <h2 className={styles.title}>{course?.courseName ?? '모임 러닝'}</h2>
          <p className={styles.meta}>약속 {formatDayTime(ready.startAt)}</p>
        </Card>

        {/* 서버에 남은 진행 중 기록 (이 기기에는 없음) → 정리하고 다시 시작 */}
        {activeRun.active && <ActiveRunNotice active={activeRun.active} crewId={ready.crewId} onResolved={activeRun.clear} />}

        {/* 출발 준비 지도: 출발 마커 + 출발 반경 원 + 내 위치만 (코스 선·도착 마커는 진행 화면에서) */}
        <CrewRunMap
          coursePath={NO_POINTS}
          startPoint={ready.startPoint}
          endPoint={null}
          startRadiusM={radiusM}
          travelled={NO_POINTS}
          currentPosition={position}
        />

        <StatGrid
          items={[
            {
              label: '출발지까지',
              value: availability.distanceToStartM === null ? '-' : `${Math.round(availability.distanceToStartM)}m`,
              tone: availability.distanceToStartM !== null && availability.distanceToStartM <= radiusM ? 'primary' : undefined,
            },
            { label: '시작 가능 범위', value: `${radiusM}m 안` },
          ]}
        />

        {gpsError && <Notice title="위치 정보를 가져올 수 없어요">{gpsError}</Notice>}
        {/* 진행 중 기록 안내가 떠 있으면 같은 이유를 한 번 더 보여주지 않아요 */}
        {blockedReason && !activeRun.active && (
          <Notice tone="info" title={blockedTitle}>
            {blockedReason}
          </Notice>
        )}
        {error && <Notice title="러닝을 시작하지 못했어요">{error}</Notice>}
      </div>

      <BottomCTA>
        {runningCrewId !== null ? (
          <Button size="lg" fullWidth onClick={() => navigate(crewRunPath(runningCrewId))}>
            러닝 중인 화면으로 이동
          </Button>
        ) : !user ? (
          <Button size="lg" fullWidth to={PATHS.LOGIN}>
            로그인하러 가기
          </Button>
        ) : (
          // 서버 요청 없이 인사 화면으로 (켜지는 조건은 [출발하기] 와 같아요)
          <Button size="lg" fullWidth leftIcon="play" disabled={Boolean(blockedReason)} onClick={() => setGreeting(true)}>
            러닝 시작
          </Button>
        )}
      </BottomCTA>
    </>
  )
}

// 종료 버튼·확인창 문구. GIVE_UP(포기하기)도 종료(finish) 요청을 보내 미완주로 저장해요 (기록을 지우는 abandonRun 아님)
const FINISH_TEXT = {
  COMPLETE: { button: '러닝 완료', title: '러닝을 완료할까요?' },
  GIVE_UP: { button: '포기하기', title: '러닝을 포기할까요?' },
}

/**
 * 진행: 거리·시간·페이스 표시, 일시정지·다시 달리기, 종료 (마감 시각이 되면 자동 종료)
 * @param info  { startPoint, endPoint, allowedRadiusMeters, finishRadiusMeters } — 시작할 때 저장한 준비 정보
 */
function RunInProgress({ info, course, run }) {
  const pause = useCrewRunStore((state) => state.pause)
  const resume = useCrewRunStore((state) => state.resume)
  const finishRun = useCrewRunStore((state) => state.finishRun)
  const abortRun = useCrewRunStore((state) => state.abortRun)
  const { position, accuracyM, pausePoint, positions, distanceKm, elapsedSec, isPaused, gpsError } = useCrewRunTracker()
  const courseArea = useCourseArea(run.crewId) // 완주 판정 범위 (실패하면 null → 코스 선만)
  const wakeLockSupported = useWakeLock()
  const [confirmOpen, setConfirmOpen] = useState(false)
  const [finishing, setFinishing] = useState(false)
  const [error, setError] = useState('')
  const [autoFinishFailed, setAutoFinishFailed] = useState(false) // 마감 자동 종료가 실패했는지 → [다시 시도] 버튼
  const finishingRef = useRef(false) // 버튼 연타·자동 종료가 겹쳐도 한 번만 요청
  const autoFinishTriedRef = useRef(false) // 자동 종료는 이 화면에서 한 번만 시도해요 (실패해도 자동으로 다시 보내지 않아요)
  const finishRef = useRef(null) // 타이머가 항상 최신 finish 를 부르도록

  // 화면 잠금 — GPS 코스 기록 화면과 같은 방식. 하단 탭(BottomNav)도 같이 보도록 store 에 둬요
  // - 들어오면 잠그고(새로고침해도), 벗어나면(결과 화면·다른 화면) 풀어요
  //   이 화면은 3·2·1 카운트다운이 끝난 뒤에 그려져서 카운트다운 중에는 잠기지 않아요
  // - 잠겨 있으면 버튼 자리에 [밀어서 잠금 해제]만 보이고, 지도는 손으로 움직일 수 없어요. 시간·거리·지도는 계속 갱신돼요
  // - 풀린 동안 화면을 터치하는 동안에는 잠기지 않고, 손을 떼고 5초 동안 터치가 없으면 다시 잠겨요
  const isLocked = useScreenLockStore((state) => state.isLocked)
  const lock = useScreenLockStore((state) => state.lock)
  const unlock = useScreenLockStore((state) => state.unlock)

  useEffect(() => {
    lock()
    return unlock
  }, [lock, unlock])

  // 풀린 동안: 화면에 손이 닿으면 타이머를 멈추고, 손을 다 떼면 5초를 새로 시작해요 (GPS 화면과 같은 코드)
  // 종료 요청 중이거나 마감 자동 종료가 실패했을 때는 다시 잠그지 않아요 ([다시 시도]를 바로 누를 수 있게)
  const holdUnlocked = finishing || autoFinishFailed
  useEffect(() => {
    if (isLocked || holdUnlocked) return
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
  }, [isLocked, holdUnlocked, lock])

  const radiusM = info.allowedRadiusMeters ?? RUN_ALLOWED_RADIUS_M // 멈춘 곳에서 다시 달릴 수 있는 반경 (출발 반경과 같음)
  const finishRadiusM = info.finishRadiusMeters ?? RUN_FINISH_RADIUS_M // 도착 반경 (서버 값이 없을 때만 상수)
  const finishMode = getFinishMode({ position, endPoint: info.endPoint, radiusM: finishRadiusM })
  // 코스의 80%보다 짧게 달리면 끝내도 기록이 저장되지 않아요 (판정은 서버가 종료 요청의 거리로 — 같은 반올림)
  const minSaveM = getMinSaveDistanceM({ minSaveDistanceMeters: info.minSaveDistanceMeters, courseDistanceM: course?.distanceM })
  const willSave = toDistanceMeters(distanceKm) >= minSaveM
  const minSaveKm = formatKm(minSaveM)
  const distanceToEndM = position ? Math.round(getDistanceM(position, info.endPoint)) : null
  // 일시정지 중에는 멈춘 곳 반경 안에서만 [다시 달리기]가 켜져요 (종료는 위치와 상관없이 가능)
  const resumeAvailability = isPaused
    ? getResumeAvailability({ pausePoint, position, accuracyM, radiusM })
    : { canResume: true, reason: null, distanceM: null }
  // 50m 이상 달린 뒤부터 평균 페이스 표시 (처음엔 값이 너무 튐)
  const averagePace = distanceKm >= 0.05 ? formatPace(Math.round(elapsedSec / distanceKm)) : `-'--"`

  // auto: 마감 시각에 자동으로 보낸 종료 (실패하면 [다시 시도] 버튼을 보여줘요)
  const finish = async ({ auto = false } = {}) => {
    if (finishingRef.current) return
    finishingRef.current = true
    // 마감 자동 종료는 잠금과 상관없이 보내고 잠금도 풀어요 (실패하면 [다시 시도]를 바로 누를 수 있게)
    if (auto) unlock()
    setFinishing(true)
    setError('')
    setAutoFinishFailed(false)
    const latest = useCrewRunStore.getState().run ?? run
    // 지금 위치를 모르면 마지막으로 기록한 위치 → 시작 위치 → 출발지 (어느 위치로 보내도 기록은 저장돼요. 도착지 밖이면 미완주)
    const finishPosition = position ?? latest.lastPoint ?? latest.positions.at(-1) ?? latest.startPosition ?? info.startPoint
    try {
      const response = await finishRunning(
        latest.crewId,
        latest.runningRecordId,
        toFinishBody({
          position: finishPosition,
          endPoint: info.endPoint,
          elapsedSec: getRunElapsedSec(latest, Date.now()),
          distanceKm: latest.distanceKm,
          path: toPathBody(latest.positions, { startPosition: latest.startPosition, currentPosition: finishPosition }),
        }),
      )
      finishRun(response)
    } catch (e) {
      const message = getErrorMessage(e, null, '러닝을 종료하지 못했어요. 잠시 후 다시 시도해 주세요.')
      // 이미 종료했거나(409) 정리된 기록(404)이면 다시 보내도 소용없으니 진행 상태를 비워요
      if (e?.status === 404 || e?.status === 409) abortRun(message)
      else {
        setError(message)
        if (auto) setAutoFinishFailed(true)
      }
      finishingRef.current = false
      setFinishing(false)
    }
  }

  useEffect(() => {
    finishRef.current = finish
  })

  // 마감 시각(약속 + 4시간)이 되면 한 번만 자동으로 종료해요. 이미 지났으면 바로 보내요 (서버가 종료 시각을 마감으로 맞춰 줘요)
  // 마감 시각이 바뀔 때만 타이머를 다시 걸어요 (매 렌더마다 다시 걸면 실패 시 요청이 반복돼요)
  const deadlineLocalMs = getRunDeadlineLocalMs(run)
  useEffect(() => {
    const timer = setTimeout(() => {
      if (autoFinishTriedRef.current) return
      autoFinishTriedRef.current = true
      finishRef.current?.({ auto: true })
    }, Math.max(0, deadlineLocalMs - Date.now()))
    return () => clearTimeout(timer)
  }, [deadlineLocalMs])

  const finishText = FINISH_TEXT[finishMode]

  return (
    <>
      <div className={styles.page}>
        <header className={styles.header}>
          <span className={isPaused ? styles.paused : styles.live}>
            <StableLabel labels={['러닝 중', '일시정지']} active={isPaused ? 1 : 0} />
          </span>
          <h1 className={styles.title}>{course?.courseName ?? '모임 러닝'}</h1>
        </header>

        {/* 매초 바뀌는 숫자는 폭을 고정해서 글자가 흔들리지 않게 해요 */}
        <div className={styles.numbers}>
          <StatGrid
            items={[
              { label: '이동 거리', value: `${distanceKm.toFixed(2)}km`, tone: 'primary' },
              { label: '시간', value: formatElapsed(elapsedSec) },
              { label: '평균 페이스', value: averagePace },
            ]}
          />
        </div>

        {gpsError && <Notice title="위치 정보를 가져올 수 없어요">{gpsError}</Notice>}
        {/* 화면이 꺼져 있었거나 탭이 닫혀 있어서 자동으로 멈춘 경우 (다시 달리면 사라져요) */}
        {run.autoPaused && isPaused && (
          <Notice tone="info" title="화면이 꺼져 있는 동안 자동으로 일시정지했어요">
            {!resumeAvailability.canResume && resumeAvailability.distanceM !== null
              ? `멈춘 곳에서 ${Math.round(resumeAvailability.distanceM)}m 떨어져 있어요. 돌아가서 다시 달리거나 포기할 수 있어요.`
              : '[다시 달리기]를 누르면 이어서 달려요.'}
          </Notice>
        )}
        {!wakeLockSupported && (
          <Notice title="화면 꺼짐 방지를 지원하지 않는 브라우저예요">러닝 중에는 화면을 켜 두세요. 화면이 꺼지면 기록이 멈춰요.</Notice>
        )}
        {error && <Notice title="러닝을 종료하지 못했어요">{error}</Notice>}
        {autoFinishFailed && (
          <Button variant="outline" fullWidth onClick={() => finish({ auto: true })} disabled={finishing}>
            {finishing ? '다시 보내는 중…' : '다시 시도'}
          </Button>
        )}

        {/* 완주 판정 범위(띠)·코스 선(점선) 위에 지나온 경로(실선)를 겹쳐 그려요. 카카오맵을 못 쓰면 지나온 경로만 보이는 지도로 대신해요 */}
        <CrewRunMap
          coursePath={course?.path ?? NO_POINTS}
          courseArea={courseArea}
          startPoint={info.startPoint}
          endPoint={info.endPoint}
          endRadiusM={finishRadiusM}
          pausePoint={isPaused ? pausePoint : null}
          pauseRadiusM={radiusM}
          travelled={positions}
          currentPosition={position}
          locked={isLocked}
        />

        {/* 안내 한 줄: 달리는 중에는 도착지·마감, 일시정지 중에는 다시 달릴 수 있는지 (같은 자리라 화면이 밀리지 않아요) */}
        <p className={`${styles.hint} ${styles.numbers}`} aria-live="polite">
          {isPaused ? (
            (resumeAvailability.reason ?? '멈춘 곳 근처예요. 다시 달릴 수 있어요.')
          ) : (
            <>
              {distanceToEndM === null ? '도착지까지 거리를 확인하고 있어요.' : `도착지까지 ${distanceToEndM}m`} · 마감{' '}
              {new Date(run.finishDeadlineAt).toLocaleTimeString('ko-KR', { hour: '2-digit', minute: '2-digit' })}
              {/* 코스의 80%를 채우기 전까지만: 이만큼 더 달려야 끝냈을 때 기록이 저장돼요 */}
              {!willSave && ` · 저장까지 ${formatKm(minSaveM - toDistanceMeters(distanceKm))}km`}
            </>
          )}
        </p>

        {/* 잠겨 있으면 버튼 자리에 [밀어서 잠금 해제]만 (GPS 코스 기록 화면과 같아요) */}
        <BottomCTA>
          {isLocked ? (
            <SlideToUnlock onUnlock={unlock} />
          ) : (
            <div className={styles.buttons}>
              {/* 두 상태 글자를 겹쳐 두어 일시정지 ↔ 다시 달리기가 바뀌어도 버튼 폭이 그대로예요 */}
              <Button
                size="lg"
                variant="outline"
                className={styles.control}
                onClick={isPaused ? resume : () => pause(position)} // 누른 순간의 위치를 멈춘 지점으로 저장
                disabled={finishing || (isPaused && !resumeAvailability.canResume)}
              >
                <StableLabel
                  labels={[
                    '일시정지',
                    <span key="resume" className={styles.withIcon}>
                      <Icon name="play" size={20} strokeWidth={2.2} />
                      다시 달리기
                    </span>,
                  ]}
                  active={isPaused ? 1 : 0}
                />
              </Button>
              <Button
                size="lg"
                fullWidth
                className={styles.control}
                variant={finishMode === 'COMPLETE' ? 'primary' : 'danger'}
                onClick={() => setConfirmOpen(true)}
                disabled={finishing}
              >
                {finishing ? '종료하는 중…' : finishText.button}
              </Button>
            </div>
          )}
        </BottomCTA>

        <Modal
          open={confirmOpen}
          onClose={() => setConfirmOpen(false)}
          title={finishText.title}
          footer={
            <div className={styles.modalButtons}>
              <Button variant="outline" fullWidth onClick={() => setConfirmOpen(false)}>
                계속 달리기
              </Button>
              <Button
                variant={finishMode === 'COMPLETE' ? 'primary' : 'danger'}
                fullWidth
                disabled={finishing}
                onClick={() => {
                  setConfirmOpen(false)
                  finish()
                }}
              >
                {finishText.button}
              </Button>
            </div>
          }
        >
          {finishMode === 'COMPLETE' ? (
            <p className={styles.summary}>
              지금까지 <strong>{distanceKm.toFixed(2)}km</strong>를 <strong>{formatElapsed(elapsedSec)}</strong> 동안 달렸어요.
              <br />
              {willSave
                ? '도착지에 도착했어요. 코스를 따라 달렸다면 완주로 기록돼요. (경로가 코스와 다르면 완주로 인정되지 않을 수 있어요)'
                : `도착지에 도착했지만 코스의 80%(${minSaveKm}km)를 달리지 않아 기록이 저장되지 않아요.`}
            </p>
          ) : (
            <p className={styles.summary}>
              {willSave
                ? '지금까지 달린 기록은 미완주로 저장돼요.'
                : `코스의 80%(${minSaveKm}km)를 달리지 않아 기록이 저장되지 않아요. 포기할까요?`}
            </p>
          )}
        </Modal>
      </div>
    </>
  )
}

/**
 * 상태에 따라 바뀌는 글자를 같은 자리에 겹쳐 두고 active 만 보여줘요 → 폭은 항상 가장 긴 글자에 맞춰져서 화면이 흔들리지 않아요
 * 숨긴 글자는 aria-hidden 이라 스크린리더가 한 번만 읽어요
 */
function StableLabel({ labels, active }) {
  return (
    <span className={styles.stack}>
      {labels.map((label, index) => (
        <span key={index} className={index === active ? undefined : styles.hiddenLabel} aria-hidden={index !== active}>
          {label}
        </span>
      ))}
    </span>
  )
}

/**
 * 결과: 저장 여부, 완주 여부, 거리·시간·평균 페이스
 * 결과는 화면을 벗어나도 남겨 둬요 → [이미지 생성하기]에서 뒤로 오거나 같은 모임 러닝 화면을 다시 열면 그대로 보여요
 * 지우는 때: 새 러닝 시작(다른 모임 포함) · [내 기록 보기] · 로그아웃·다른 계정 · 마감 + 정리 시간이 지난 뒤 다시 열 때
 */
function RunResult({ crewId, result }) {
  const roomButton = (
    <BottomCTA>
      <Button size="lg" fullWidth to={meetingRoomPath(crewId)}>
        모임방으로
      </Button>
    </BottomCTA>
  )

  if (result.errorMessage) {
    return (
      <>
        <SubHeader title="러닝 결과" />
        <EmptyState icon="info" title="러닝 기록을 마무리하지 못했어요" description={result.errorMessage} />
        {roomButton}
      </>
    )
  }

  const stats = [
    { label: '이동 거리', value: `${(result.distanceMeters / 1000).toFixed(2)}km`, tone: 'primary' },
    { label: '시간', value: formatElapsed(result.elapsedSeconds) },
    { label: '평균 페이스', value: result.averagePaceSeconds ? formatPace(result.averagePaceSeconds) : `-'--"` },
  ]

  // 코스의 80% 미만으로 끝나 서버가 저장하지 않았어요 (마감 자동 종료 포함)
  if (result.saved === false) {
    return (
      <>
        <SubHeader title="러닝 결과" />
        <div className={styles.page}>
          <EmptyState
            icon="info"
            title="기록이 저장되지 않았어요 (코스의 80% 미만)"
            description={
              Number.isFinite(result.minSaveDistanceMeters)
                ? `코스의 80%(${formatKm(result.minSaveDistanceMeters)}km) 이상 달려야 러닝 기록이 남아요.`
                : '코스의 80% 이상 달려야 러닝 기록이 남아요.'
            }
          />
          <StatGrid items={stats} />
        </div>
        {roomButton}
      </>
    )
  }

  // 완주 여부는 서버 판정(completionStatus)을 그대로 따라요. 완주면 러닝기록 화면, 아니면 이유와 기록만
  if (result.completionStatus === 'COMPLETED') return <RunCompletedResult result={result} />

  return (
    <>
      <SubHeader title="러닝 결과" />
      <div className={styles.page}>
        <Card className={styles.info}>
          <Badge tone="gray">미완주</Badge>
          <h2 className={styles.title}>러닝 기록이 저장됐어요</h2>
          {/* 이유 문구만 도착지 거리로 나눠요 */}
          <p className={styles.meta}>
            {result.distanceToEndMeters > (result.finishRadiusMeters ?? RUN_FINISH_RADIUS_M)
              ? `도착지에 도착하지 못해 미완주로 저장됐어요. (도착지에서 ${result.distanceToEndMeters}m)`
              : '달린 경로가 코스와 달라 완주로 인정되지 않았어요.'}
          </p>
        </Card>
        <StatGrid items={stats} />
      </div>
      {roomButton}
    </>
  )
}

/**
 * 완주 결과 (러닝기록): 지도(코스 선 + 달린 선) → 기록 카드 → [이미지 생성하기] [내 기록 보기]
 * 360px 화면에서도 읽기 쉽게 세로로 쌓아요. 기록은 종료할 때 서버에 이미 저장돼 있어요
 */
function RunCompletedResult({ result }) {
  const navigate = useNavigate()
  const clearResult = useCrewRunStore((state) => state.clearResult)
  const { course } = useCourseDetail(result.courseId)
  const positions = result.positions ?? NO_POINTS

  // 공유 이미지 화면(RunSharePage)이 받는 모양 그대로 넘겨요 (GPS 코스 결과 화면과 같은 방식)
  const goToShareImage = () => {
    navigate(PATHS.RUN_SHARE, {
      state: {
        run: {
          courseName: course?.courseName ?? null,
          endedAt: result.endedAt,
          distanceKm: result.distanceMeters / 1000,
          elapsedSec: result.elapsedSeconds,
          points: positions,
        },
      },
    })
  }

  return (
    <>
      <SubHeader title="러닝기록" />
      <div className={styles.page}>
        <CrewRunMap
          coursePath={course?.path ?? NO_POINTS}
          startPoint={course?.startPoint ?? positions[0] ?? null}
          endPoint={course?.endPoint ?? null}
          travelled={positions}
          currentPosition={null}
        />

        <RunRecordCard
          endedAt={result.endedAt}
          courseName={course?.courseName ?? null}
          distanceMeters={result.distanceMeters}
          elapsedSeconds={result.elapsedSeconds}
          averagePaceSeconds={result.averagePaceSeconds}
        />

        {/* 같이 뛴 동료에게 좋아요·싫어요 (회원 ID 대신 모임 안에서만 쓰는 익명 키로 평가) */}
        <RunTeammates crewId={result.crewId} />
      </div>

      <BottomCTA>
        <div className={styles.resultButtons}>
          <Button size="lg" variant="outline" className={styles.control} onClick={goToShareImage}>
            이미지 생성하기
          </Button>
          {/* 내 기록으로 넘어가면 이 결과는 다 본 것이라 지워요 (공유 이미지는 뒤로 돌아올 수 있어서 남겨요) */}
          <Button size="lg" className={styles.control} to={myRecordsPath('runs')} onClick={clearResult}>
            내 기록 보기
          </Button>
        </div>
      </BottomCTA>
    </>
  )
}
