import { useEffect, useRef, useState } from 'react'
import useCourseDraftStore from '@/stores/useCourseDraftStore'
import { getDistanceKm, getTotalDistanceKm } from '@/utils/geo'
import useCurrentPosition from './useCurrentPosition'

const RECORD_INTERVAL_MS = 3 * 1000 // 3초마다 지점 기록
const MIN_MOVE_KM = 0.003 // 마지막 지점에서 3m 미만 이동이면 기록 안 함 (제자리에서 점이 쌓이는 것 방지)
export const RESUME_RADIUS_M = 50 // 재시작 가능 범위: 마지막 지점에서 50m 이내
export const MIN_COURSE_KM = 1 // 코스로 만들 수 있는 최소 거리 (직접 그리기와 같은 1km)

/**
 * GPS로 코스 기록하기
 * - 기록 중: 3초마다 현재 위치를 지점으로 추가(3m 미만 이동이면 건너뜀) + 1초마다 경과 시간 증가
 * - 일시정지: 둘 다 멈춤 (위치는 계속 받아요 — 재시작 가능 여부 확인용)
 * 기록한 지점은 useCourseDraftStore에 쌓여서 코스 확인 화면에서 그대로 써요.
 */
export default function useGpsCourseRecorder() {
  const { position, gpsError } = useCurrentPosition()
  const points = useCourseDraftStore((state) => state.points)
  const addPoint = useCourseDraftStore((state) => state.addPoint)

  const [isPaused, setIsPaused] = useState(false)
  const [elapsedSec, setElapsedSec] = useState(0)

  // 3초 타이머 안에서 '가장 최근 위치'를 읽으려고 ref에 보관 (state로 두면 타이머가 매번 새로 시작돼요)
  const latestPositionRef = useRef(null)
  useEffect(() => {
    latestPositionRef.current = position
  }, [position])

  // 첫 지점: 위치를 처음 받으면 바로 찍기
  useEffect(() => {
    if (position && useCourseDraftStore.getState().points.length === 0) addPoint(position)
  }, [position, addPoint])

  // 기록 중일 때만: 1초 타이머 + 3초 지점 기록
  useEffect(() => {
    if (isPaused) return
    const clock = setInterval(() => setElapsedSec((sec) => sec + 1), 1000)
    const recorder = setInterval(() => {
      const position = latestPositionRef.current
      if (!position) return
      const { points } = useCourseDraftStore.getState()
      const last = points[points.length - 1]
      if (last && getDistanceKm(last, position) < MIN_MOVE_KM) return // 거의 안 움직였으면 건너뛰기
      addPoint(position)
    }, RECORD_INTERVAL_MS)
    return () => {
      clearInterval(clock)
      clearInterval(recorder)
    }
  }, [isPaused, addPoint])

  // 마지막 지점에서 지금 위치까지 거리(m) — 재시작 가능 여부 판단용
  const lastPoint = points[points.length - 1]
  const distanceFromLastM = lastPoint && position ? Math.round(getDistanceKm(lastPoint, position) * 1000) : 0

  const distanceKm = getTotalDistanceKm(points)

  return {
    points,
    position,
    gpsError,
    isPaused,
    elapsedSec,
    distanceKm,
    isLongEnough: distanceKm >= MIN_COURSE_KM, // 코스로 만들 만큼 기록했는지
    distanceFromLastM,
    canResume: distanceFromLastM <= RESUME_RADIUS_M,
    pause: () => setIsPaused(true),
    resume: () => setIsPaused(false),
  }
}
