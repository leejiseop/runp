import { useEffect, useState } from 'react'

const MAX_ACCURACY_M = 50 // 오차가 50m보다 큰 위치는 버림 (위치가 튀는 것 방지)

/**
 * 내 현재 위치를 계속 받아와요 (화면이 사라지면 자동으로 멈춤)
 * @returns { position: { lat, lng, accuracy, time } | null, gpsError: 안내 문구 | null, rejectedAccuracy: 오차(m) | null }
 *   accuracy: 오차 반경(m) — 실제 위치가 이 반경 안에 있을 확률이 약 95% (GPS 순환 판정에서 사용)
 *   time: 위치를 잰 시각 (밀리초, Date.now() 와 같은 단위) — GPS 코스 지점마다 저장해서 서버로 보내요
 *   rejectedAccuracy: 방금 오차가 커서 버린 위치의 오차 — 위치는 오는데 못 쓰는 상황을 안내할 때 써요. 쓸 수 있는 위치가 오면 null
 */
export default function useCurrentPosition() {
  const [position, setPosition] = useState(null)
  const [gpsError, setGpsError] = useState(null)
  const [rejectedAccuracy, setRejectedAccuracy] = useState(null)

  useEffect(() => {
    if (!navigator.geolocation) return

    const watchId = navigator.geolocation.watchPosition(
      ({ coords, timestamp }) => {
        if (coords.accuracy > MAX_ACCURACY_M) {
          setRejectedAccuracy(coords.accuracy)
          return
        }
        setRejectedAccuracy(null)
        setGpsError(null)
        setPosition({ lat: coords.latitude, lng: coords.longitude, accuracy: coords.accuracy, time: timestamp })
      },
      (error) => {
        setGpsError(error.code === error.PERMISSION_DENIED ? '위치 권한을 허용해주세요.' : '위치 신호를 찾고 있어요. 하늘이 보이는 곳으로 이동해 보세요.')
      },
      { enableHighAccuracy: true, maximumAge: 0, timeout: 15000 },
    )
    return () => navigator.geolocation.clearWatch(watchId)
  }, [])

  return {
    position,
    gpsError: navigator.geolocation ? gpsError : '이 브라우저는 위치 정보를 지원하지 않아요.',
    rejectedAccuracy,
  }
}
