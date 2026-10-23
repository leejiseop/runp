/** 5 → "5.0km" */
export const formatDistance = (km) => `${km.toFixed(1)}km`

/** 390(초/km) → 6'30" */
export const formatPace = (secondsPerKm) => {
  const min = Math.floor(secondsPerKm / 60)
  const sec = String(secondsPerKm % 60).padStart(2, '0')
  return `${min}'${sec}"`
}

/** 거리 × 페이스 → "약 32분" */
export const formatDuration = (km, secondsPerKm) => `약 ${Math.round((km * secondsPerKm) / 60)}분`

/** 1284 → "1,284" */
export const formatNumber = (n) => n.toLocaleString('ko-KR')

/** 경과 시간(초) → "05:07" 또는 "1:05:07" */
export const formatElapsed = (totalSec) => {
  const h = Math.floor(totalSec / 3600)
  const m = String(Math.floor((totalSec % 3600) / 60)).padStart(2, '0')
  const s = String(totalSec % 60).padStart(2, '0')
  return h > 0 ? `${h}:${m}:${s}` : `${m}:${s}`
}
