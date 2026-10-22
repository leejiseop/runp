import { useEffect, useState } from 'react'
import { getDistanceKm, getTotalDistanceKm } from '@/utils/geo'

const MAX_ACCURACY_M = 50 // 오차가 50m보다 큰 위치는 버림 (위치가 튀는 것 방지)
const MIN_MOVE_KM = 0.003 // 3m 미만 이동은 무시 (제자리에서 거리가 늘어나는 것 방지)

/**
 * 러닝 기록: GPS로 위치를 모으고, 이동 거리와 경과 시간을 계산해요.
 * 화면(컴포넌트)이 사라지면 자동으로 추적을 멈춰요.
 */
export default function useRunTracker() {
  const [positions, setPositions] = useState([]) // [{ lat, lng }, ...]
  const [gpsError, setGpsError] = useState(null)
  const [startedAt] = useState(() => Date.now())
  const [now, setNow] = useState(startedAt)

  // 1) 1초마다 현재 시각 갱신 → 경과 시간 계산용
  useEffect(() => {
    const timer = setInterval(() => setNow(Date.now()), 1000)
    return () => clearInterval(timer)
  }, [])

  // 2) GPS 위치가 바뀔 때마다 좌표 추가
  useEffect(() => {
    if (!navigator.geolocation) return

    const watchId = navigator.geolocation.watchPosition(
      ({ coords }) => {
        if (coords.accuracy > MAX_ACCURACY_M) return
        const point = { lat: coords.latitude, lng: coords.longitude }
        setGpsError(null)
        setPositions((prev) => {
          const last = prev[prev.length - 1]
          if (last && getDistanceKm(last, point) < MIN_MOVE_KM) return prev
          return [...prev, point]
        })
      },
      (error) => {
        setGpsError(error.code === error.PERMISSION_DENIED ? '위치 권한을 허용해주세요.' : '위치 신호를 찾고 있어요. 하늘이 보이는 곳으로 이동해 보세요.')
      },
      { enableHighAccuracy: true, maximumAge: 0, timeout: 15000 },
    )
    return () => navigator.geolocation.clearWatch(watchId)
  }, [])

  return {
    positions,
    distanceKm: getTotalDistanceKm(positions),
    elapsedSec: Math.floor((now - startedAt) / 1000),
    gpsError: navigator.geolocation ? gpsError : '이 브라우저는 위치 정보를 지원하지 않아요.',
  }
}
