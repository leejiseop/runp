import { useEffect, useState } from 'react'
import useCrewRunStore, { getRunElapsedSec } from '@/stores/useCrewRunStore'

const MAX_ACCURACY_M = 50 // 오차가 50m보다 큰 위치는 버림 (useRunTracker 와 같은 기준)

/**
 * 모임 러닝 기록: GPS 위치를 useCrewRunStore 에 쌓고, 일시정지를 뺀 시간·거리를 돌려줘요.
 * - 기록은 store(localStorage)에 있어서 새로고침·탭을 닫았다 다시 열거나 다른 화면에 다녀와도 이어져요 (닫혀 있던 동안은 자동 일시정지).
 *   단, 이 화면을 벗어나 있던 동안의 GPS 이동은 거리에 들어가지 않아요 (웹에서는 화면 밖 GPS 를 받을 수 없어요).
 * - 멈춘 동안에도 위치는 계속 받아요 (종료 버튼의 도착지 판단용). 거리·경로에는 넣지 않아요.
 * - useRunTracker(GPS 코스·기존 러닝 화면)는 그대로 두고, 일시정지·복구가 필요한 모임 러닝만 이 hook 을 써요.
 */
export default function useCrewRunTracker() {
  const run = useCrewRunStore((state) => state.run)
  const addPosition = useCrewRunStore((state) => state.addPosition)
  const [position, setPosition] = useState(null) // 지금 위치 (멈춘 동안 포함)
  const [accuracyM, setAccuracyM] = useState(null) // 지금 위치의 GPS 오차(m) — 다시 달리기 안내에 써요
  const [gpsError, setGpsError] = useState(null)
  const [now, setNow] = useState(() => Date.now())

  // 1) 1초마다 현재 시각 갱신 → 운동 시간 계산용
  useEffect(() => {
    const timer = setInterval(() => setNow(Date.now()), 1000)
    return () => clearInterval(timer)
  }, [])

  // 2) GPS 위치를 받을 때마다 store 에 기록 (멈춘 동안은 store 가 무시해요)
  useEffect(() => {
    if (!navigator.geolocation) return

    const watchId = navigator.geolocation.watchPosition(
      ({ coords }) => {
        if (coords.accuracy > MAX_ACCURACY_M) return
        const point = { lat: coords.latitude, lng: coords.longitude }
        setGpsError(null)
        setPosition(point)
        setAccuracyM(coords.accuracy)
        addPosition(point)
      },
      (error) => {
        setGpsError(error.code === error.PERMISSION_DENIED ? '위치 권한을 허용해주세요.' : '위치 신호를 찾고 있어요. 하늘이 보이는 곳으로 이동해 보세요.')
      },
      { enableHighAccuracy: true, maximumAge: 0, timeout: 15000 },
    )
    return () => navigator.geolocation.clearWatch(watchId)
  }, [addPosition])

  return {
    position,
    accuracyM,
    pausePoint: run?.pausePoint ?? null,
    positions: run?.positions ?? [],
    distanceKm: run?.distanceKm ?? 0,
    elapsedSec: getRunElapsedSec(run, now),
    isPaused: run?.pausedAtMs != null,
    gpsError: navigator.geolocation ? gpsError : '이 브라우저는 위치 정보를 지원하지 않아요.',
  }
}
