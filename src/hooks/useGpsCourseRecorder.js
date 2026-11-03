import { useEffect, useRef, useState } from 'react'
import useCourseDraftStore from '@/stores/useCourseDraftStore'
import { clearCourseDraftBackup, saveCourseDraftBackup } from '@/utils/courseDraftBackup'
import { getDistanceKm, getTotalDistanceKm } from '@/utils/geo'
import { LOOP_RADIUS_M } from '@/utils/gpsCourse'
import useCurrentPosition from './useCurrentPosition'

const RECORD_INTERVAL_MS = 3 * 1000 // 3초마다 지점 기록
const MIN_MOVE_KM = 0.003 // 마지막 지점에서 3m 미만 이동이면 기록 안 함 (제자리에서 점이 쌓이는 것 방지)
const STOP_CONFIRM_COUNT = 2 // 3초 확인에서 3m 미만이 이만큼 연속이면(약 6초) 멈춘 걸로 보고 시간을 멈춰요
export const RESUME_RADIUS_M = 15 // 재시작 가능 범위: 일시정지 지점에서 15m 이내
const RESUME_ACCURACY_LIMIT_M = 15 // 재시작 판정에서 위치 오차를 이만큼까지 빼줘요 (제자리에서 위치가 흔들려도 버튼이 꺼지지 않게)
export const MIN_COURSE_KM = 1 // 코스로 만들 수 있는 최소 거리 (직접 그리기와 같은 1km)

// 순환(LOOP) 판정 — 출발점(첫 지점)에서 LOOP_RADIUS_M(15m) 이내로 돌아오면 순환
const START_PICK_MS = 5 * 1000 // 기록 시작 후 이 시간 동안 더 정확한 위치가 오면 출발점을 그 위치로 바꿔요
const LOOP_ACCURACY_M = 15 // 오차가 이 값 이하인 위치만 판정에 써요 (기록은 50m 까지 받지만, 15m 판정에는 너무 부정확해서)
const LOOP_CONFIRM_COUNT = 2 // 반경 안(또는 밖) 위치가 이만큼 연속으로 와야 순환을 켜요(또는 꺼요) — 판정이 깜빡이지 않게
const FIRST_FIX_NOTICE_MS = 5 * 1000 // 첫 위치를 이만큼 못 받으면 안내를 띄워요
const WEAK_SIGNAL_MS = 10 * 1000 // 기록 중에 새 위치가 이만큼 안 오면 신호가 약하다고 알려줘요
const ZOOM_IN_M = 100 // 원 중심(출발점·일시정지 지점)에 이만큼 가까워지면 지도를 확대해요 (15m 원이 보이도록)
const ZOOM_OUT_M = 150 // 원 중심에서 이만큼 멀어지면 되돌려요 (확대 거리보다 넉넉히 — 경계에서 확대·축소가 반복되지 않게)

/** 지금까지 기록을 임시저장 (지점이 하나라도 있을 때만) */
const backupRecording = (elapsedSec) => {
  const { points, isLoop } = useCourseDraftStore.getState()
  if (points.length > 0) saveCourseDraftBackup({ method: 'gps', points, isLoop, elapsedSec })
}

/**
 * GPS로 코스 기록하기
 * - 기록 중: 3초마다 현재 위치를 지점으로 추가(3m 미만 이동이면 건너뜀) + 1초마다 경과 시간 증가
 * - 자동 정지: 약 6초 동안 3m 미만으로 움직이면 시간만 멈춰요(isStopped). 위치 확인은 계속하고, 새 지점이 찍히면 바로 다시 시작해요
 * - 일시정지: 둘 다 멈춤 (위치는 계속 받아요 — 재시작 가능 여부 확인용). 누른 순간의 위치를 마지막 지점으로 찍어서 그 지점을 재시작 기준으로 써요
 * - 재시작 가능: 일시정지 지점까지 거리에서 위치 오차(최대 15m)를 뺀 값이 15m 이하
 * - 출발점 보정: 첫 위치는 부정확한 경우가 많아서, 처음 5초 동안 더 정확한 위치가 오면 첫 지점을 바꿔요
 * - 순환 판정: 1km 이상 기록한 뒤, 기록 중일 때 오차 15m 이하 위치만 봐서
 *   출발점 15m 이내가 2번 연속이면 순환(isLoop), 15m 밖이 2번 연속이면 해제
 *   (오차가 커도 오차를 빼고 15m 밖이면 확실히 밖이라서 해제 판정에 써요 — 순환으로 남으면 먼 곳에서 끝내도 출발점과 이어져요)
 * - 순환 완성: 순환 상태로 기록을 끝내면 closeLoop로 출발점을 마지막 지점으로 이어요
 * - 위치 찾는 중: 첫 지점이 찍히기 전에는 시간이 흐르지 않아요. 5초가 지나도 못 받으면 안내를 띄워요(isFirstFixSlow)
 * - 신호 약함: 기록 중에 새 위치가 10초 동안 안 오면 알려줘요(isSignalWeak). 시간은 멈추고, 새 위치가 오면 풀려요
 * - 임시저장: 지점이 찍힐 때마다(3초), 일시정지할 때, 화면이 숨겨지거나 화면을 벗어날 때 저장해요 (utils/courseDraftBackup.js)
 * - 복구: 들어왔을 때 지점이 이미 있으면 임시저장에서 이어하는 거예요 → 시간을 이어받고 일시정지 상태로 시작해요.
 *   화면이 꺼진 동안의 구간은 기록이 없어서, 재시작 규칙(일시정지 지점 근처)을 그대로 적용해요 — 먼 곳과 직선으로 이어지지 않게
 * 지점은 { lat, lng, time(위치를 잰 시각, ms) } — 시각은 서버로 보낼 때 지점마다 같이 보내요 (utils/gpsCourse.js refineRunPath)
 * 기록한 지점과 순환 여부는 useCourseDraftStore에 쌓여서 코스 확인 화면에서 그대로 써요.
 */
export default function useGpsCourseRecorder() {
  const { position, gpsError, rejectedAccuracy } = useCurrentPosition()
  const points = useCourseDraftStore((state) => state.points)
  const isLoop = useCourseDraftStore((state) => state.isLoop)
  const addPoint = useCourseDraftStore((state) => state.addPoint)
  const replaceFirstPoint = useCourseDraftStore((state) => state.replaceFirstPoint)
  const setIsLoop = useCourseDraftStore((state) => state.setIsLoop)

  const [isPaused, setIsPaused] = useState(() => useCourseDraftStore.getState().points.length > 0) // 이어하기면 일시정지로 시작
  const [elapsedSec, setElapsedSec] = useState(() => useCourseDraftStore.getState().elapsedSec) // 이어하기면 이어받아요
  const [isMapZoomed, setIsMapZoomed] = useState(false) // 원 중심 근처라 지도를 확대할지
  const [isStopped, setIsStopped] = useState(false) // 자동 정지: 멈춰 있어서 시간도 멈춘 상태
  const [isFirstFixLate, setIsFirstFixLate] = useState(false) // 첫 위치를 기다린 지 5초가 지났는지
  const [staleFix, setStaleFix] = useState(undefined) // 10초 동안 그대로인 위치 (지금 위치와 같으면 새 위치가 안 오는 중이에요)

  const isWaitingForPosition = points.length === 0
  const isSignalWeak = !isWaitingForPosition && !isPaused && staleFix === position

  // 3초 타이머 안에서 '가장 최근 위치'를 읽으려고 ref에 보관 (state로 두면 타이머가 매번 새로 시작돼요)
  const latestPositionRef = useRef(null)
  const isPausedRef = useRef(isPaused) // 위치가 올 때마다 도는 판정에서 읽어요 (의존성에 넣으면 일시정지만 바꿔도 판정이 한 번 더 돌아요)
  const startRef = useRef(null) // 출발점 보정용: { at: 첫 지점 찍은 시각, accuracy: 지금 출발점의 오차 }
  const loopCountRef = useRef({ inside: 0, outside: 0 }) // 순환 판정: 반경 안/밖 연속 횟수
  const stillCountRef = useRef(0) // 자동 정지: 3m 미만 연속 횟수
  useEffect(() => {
    latestPositionRef.current = position
  }, [position])
  useEffect(() => {
    isPausedRef.current = isPaused
  }, [isPaused])

  // 임시저장: 지점·순환·일시정지가 바뀔 때마다 (시간만 바뀔 때는 저장하지 않아요 — 1초마다 쓸 필요가 없어서)
  const elapsedSecRef = useRef(elapsedSec)
  const isDiscardedRef = useRef(false) // [기록 그만두기] 뒤로는 저장하지 않아요
  useEffect(() => {
    elapsedSecRef.current = elapsedSec
  }, [elapsedSec])
  useEffect(() => {
    if (!isDiscardedRef.current) backupRecording(elapsedSecRef.current)
  }, [points, isLoop, isPaused])

  // 화면이 숨겨지거나(화면 꺼짐·다른 앱) 이 화면을 벗어날 때: 마지막 시간까지 저장
  useEffect(() => {
    const flush = () => {
      if (!isDiscardedRef.current) backupRecording(elapsedSecRef.current)
    }
    const handleVisibilityChange = () => {
      if (document.visibilityState === 'hidden') flush()
    }
    document.addEventListener('visibilitychange', handleVisibilityChange)
    window.addEventListener('pagehide', flush)
    return () => {
      document.removeEventListener('visibilitychange', handleVisibilityChange)
      window.removeEventListener('pagehide', flush)
      flush()
    }
  }, [])

  // 위치가 올 때마다: 첫 지점 · 출발점 보정 · 순환 판정 (지점에는 오차를 빼고 좌표·시각만 넣어요)
  useEffect(() => {
    if (!position) return
    const { lat, lng, accuracy, time } = position
    const { points } = useCourseDraftStore.getState()

    // 1) 첫 지점: 위치를 처음 받으면 바로 찍기
    if (points.length === 0) {
      addPoint({ lat, lng, time })
      startRef.current = { at: Date.now(), accuracy }
      return
    }

    // 2) 출발점 보정: 처음 5초 동안 더 정확한 위치가 오면 첫 지점을 바꿔요
    const start = startRef.current
    if (start && Date.now() - start.at <= START_PICK_MS && accuracy < start.accuracy) {
      replaceFirstPoint({ lat, lng, time })
      start.accuracy = accuracy
      return
    }

    // 3) 순환 판정: 기록 중 + 1km 이상 + 오차 15m 이하 위치만
    const startGapM = getDistanceKm(points[0], position) * 1000
    const isSurelyOutside = startGapM - accuracy > LOOP_RADIUS_M
    if (isPausedRef.current || (accuracy > LOOP_ACCURACY_M && !isSurelyOutside) || getTotalDistanceKm(points) < MIN_COURSE_KM) return
    const count = loopCountRef.current
    const isInside = startGapM <= LOOP_RADIUS_M
    count.inside = isInside ? count.inside + 1 : 0
    count.outside = isInside ? 0 : count.outside + 1

    const { isLoop } = useCourseDraftStore.getState()
    if (!isLoop && count.inside >= LOOP_CONFIRM_COUNT) setIsLoop(true)
    if (isLoop && count.outside >= LOOP_CONFIRM_COUNT) setIsLoop(false)
  }, [position, addPoint, replaceFirstPoint, setIsLoop])

  // 첫 위치를 기다린 지 5초가 지나면 안내
  useEffect(() => {
    const timer = setTimeout(() => setIsFirstFixLate(true), FIRST_FIX_NOTICE_MS)
    return () => clearTimeout(timer)
  }, [])

  // 위치가 올 때마다 10초를 새로 세요 — 그동안 새 위치가 안 오면 신호 약함
  useEffect(() => {
    const timer = setTimeout(() => setStaleFix(position), WEAK_SIGNAL_MS)
    return () => clearTimeout(timer)
  }, [position])

  // 움직이는 동안만: 1초 타이머 (첫 지점이 찍히기 전, 신호가 약할 때는 멈춰요)
  useEffect(() => {
    if (isPaused || isStopped || isWaitingForPosition || isSignalWeak) return
    const clock = setInterval(() => setElapsedSec((sec) => sec + 1), 1000)
    return () => clearInterval(clock)
  }, [isPaused, isStopped, isWaitingForPosition, isSignalWeak])

  // 기록 중일 때만: 3초 지점 기록 (자동 정지 중에도 돌면서 다시 움직이는지 확인해요)
  useEffect(() => {
    if (isPaused) return
    const recorder = setInterval(() => {
      const position = latestPositionRef.current
      if (!position) return
      const { points } = useCourseDraftStore.getState()
      const last = points[points.length - 1]
      if (last && getDistanceKm(last, position) < MIN_MOVE_KM) { // 거의 안 움직였으면 건너뛰기
        stillCountRef.current += 1
        if (stillCountRef.current >= STOP_CONFIRM_COUNT) setIsStopped(true)
        return
      }
      stillCountRef.current = 0
      setIsStopped(false)
      addPoint({ lat: position.lat, lng: position.lng, time: position.time })
    }, RECORD_INTERVAL_MS)
    return () => clearInterval(recorder)
  }, [isPaused, addPoint])

  // 마지막 지점(일시정지 지점)에서 지금 위치까지 거리(m) — 재시작 가능 여부 판단용
  const lastPoint = points[points.length - 1]
  const distanceFromLastM = lastPoint && position ? Math.round(getDistanceKm(lastPoint, position) * 1000) : 0
  // 출발점에서 지금 위치까지 거리(m) — 지도 확대 판단용
  const distanceFromStartM = points[0] && position ? Math.round(getDistanceKm(points[0], position) * 1000) : null

  const distanceKm = getTotalDistanceKm(points)
  const isLongEnough = distanceKm >= MIN_COURSE_KM

  // 지도 확대: 일시정지 중에는 일시정지 지점, 기록 중에는 (1km 이상일 때) 출발점 근처에서
  if (position) {
    const zoomGapM = isPaused ? distanceFromLastM : distanceFromStartM
    const canZoom = isPaused || isLongEnough
    if (!isMapZoomed && canZoom && zoomGapM <= ZOOM_IN_M) setIsMapZoomed(true)
    if (isMapZoomed && (!canZoom || zoomGapM > ZOOM_OUT_M)) setIsMapZoomed(false)
  }

  const pause = () => {
    if (position && lastPoint && getDistanceKm(lastPoint, position) >= MIN_MOVE_KM) {
      addPoint({ lat: position.lat, lng: position.lng, time: position.time })
    }
    stillCountRef.current = 0
    setIsStopped(false)
    setIsPaused(true)
  }

  return {
    points,
    position,
    gpsError,
    rejectedAccuracy, // 오차가 커서 버린 위치의 오차(m)
    isWaitingForPosition, // 첫 지점이 찍히기 전
    isFirstFixSlow: isWaitingForPosition && isFirstFixLate, // 첫 위치가 5초 넘게 안 옴
    isSignalWeak,
    isPaused,
    isStopped,
    elapsedSec,
    distanceKm,
    isLongEnough, // 코스로 만들 만큼 기록했는지
    distanceFromLastM,
    canResume: distanceFromLastM - Math.min(position?.accuracy ?? 0, RESUME_ACCURACY_LIMIT_M) <= RESUME_RADIUS_M,
    isLoop, // 출발점으로 돌아와 순환 코스로 판정됐는지
    distanceFromStartM,
    isMapZoomed,
    closeLoop: () => addPoint({ lat: points[0].lat, lng: points[0].lng, time: Date.now() }), // 마지막 지점과 출발점을 이어요
    pause,
    resume: () => setIsPaused(false),
    discardBackup: () => { // 기록을 버려요 ([기록 그만두기])
      isDiscardedRef.current = true
      clearCourseDraftBackup()
    },
  }
}
