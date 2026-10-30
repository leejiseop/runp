/** 5 → "5.0km" */
export const formatDistance = (km) => `${km.toFixed(1)}km`

/** 390(초/km) → 6'30" */
export const formatPace = (secondsPerKm) => {
  const min = Math.floor(secondsPerKm / 60)
  const sec = String(secondsPerKm % 60).padStart(2, '0')
  return `${min}'${sec}"`
}

/** 330(초/km) → "05:30" (API 에 보내는 mm:ss 형식) */
export const toPaceText = (secondsPerKm) => {
  const min = String(Math.floor(secondsPerKm / 60)).padStart(2, '0')
  const sec = String(secondsPerKm % 60).padStart(2, '0')
  return `${min}:${sec}`
}

/** 거리 × 페이스 → "약 32분" */
export const formatDuration = (km, secondsPerKm) => `약 ${Math.round((km * secondsPerKm) / 60)}분`

/** 입력 중인 휴대폰 번호에 하이픈 넣기: "01012345678" → "010-1234-5678", "0111234567" → "011-123-4567" */
export const formatPhone = (value) => {
  const d = value.replace(/\D/g, '').slice(0, 11)
  if (d.length === 10) return `${d.slice(0, 3)}-${d.slice(3, 6)}-${d.slice(6)}`
  if (d.length > 7) return `${d.slice(0, 3)}-${d.slice(3, 7)}-${d.slice(7)}`
  if (d.length > 3) return `${d.slice(0, 3)}-${d.slice(3)}`
  return d
}

/** 1284 → "1,284" */
export const formatNumber = (n) => n.toLocaleString('ko-KR')

/** 경과 시간(초) → "05:07" 또는 "1:05:07" */
export const formatElapsed = (totalSec) => {
  const h = Math.floor(totalSec / 3600)
  const m = String(Math.floor((totalSec % 3600) / 60)).padStart(2, '0')
  const s = String(totalSec % 60).padStart(2, '0')
  return h > 0 ? `${h}:${m}:${s}` : `${m}:${s}`
}

/** 남은 시간(초) → "1시간 5분" · "17분 50초" · "40초" */
export const formatTimeLeft = (totalSec) => {
  const h = Math.floor(totalSec / 3600)
  const m = Math.floor((totalSec % 3600) / 60)
  const s = totalSec % 60
  if (h > 0) return `${h}시간 ${m}분`
  if (m > 0) return `${m}분 ${s}초`
  return `${s}초`
}

const DAYS = ['일', '월', '화', '수', '목', '금', '토']
const pad = (n) => String(n).padStart(2, '0')

/** 서버 일시(ISO) → "10/12(일) 07:00" (보는 사람 기기의 시간대 기준) */
export const formatDayTime = (iso) => {
  const d = new Date(iso)
  return `${d.getMonth() + 1}/${d.getDate()}(${DAYS[d.getDay()]}) ${pad(d.getHours())}:${pad(d.getMinutes())}`
}

/** 서버 일시(ISO) → "2026.10.12" */
export const formatDotDate = (iso) => {
  const d = new Date(iso)
  return `${d.getFullYear()}.${pad(d.getMonth() + 1)}.${pad(d.getDate())}`
}

/** 일시(ISO) → "2026. 10. 28 (수)" (공유 이미지용) */
export const formatDotDateWithDay = (iso) => {
  const d = new Date(iso)
  return `${d.getFullYear()}. ${pad(d.getMonth() + 1)}. ${pad(d.getDate())} (${DAYS[d.getDay()]})`
}
