import { RUN_ALLOWED_RADIUS_M, RUN_MIN_SAVE_DISTANCE_M, RUN_START_OPEN_BEFORE_MIN } from '@/constants/running'
import { getDistanceKm } from '@/utils/geo'

// 모임 러닝 계산 함수 모음 (화면 표시용 — 최종 판단은 서버가 해요)

/** 두 좌표 { lat, lng } 사이의 거리(m) */
export const getDistanceM = (a, b) => getDistanceKm(a, b) * 1000

/**
 * 모임 약속 시각 (Date)
 * TODO: 모임 상세 API(Tarantoss)가 생기면 서버의 약속 시간으로 교체 — 지금은 mock 모임의 date·time (기기 시간대 기준)
 */
export const getMeetingStartAt = (meeting) => new Date(`${meeting.date}T${meeting.time}:00`)

/**
 * 지금 시작할 수 있는지
 * @returns { canStart, reason(못 하는 이유 문구, 할 수 있으면 null), distanceToStartM(위치를 모르면 null) }
 */
export const getStartAvailability = ({ meeting, position, now }) => {
  const opensAt = getMeetingStartAt(meeting).getTime() - RUN_START_OPEN_BEFORE_MIN * 60 * 1000
  const distanceToStartM = position ? getDistanceM(position, meeting.startPoint) : null

  if (now < opensAt) {
    const minutesLeft = Math.ceil((opensAt - now) / 60000)
    return { canStart: false, reason: `약속 시간 ${RUN_START_OPEN_BEFORE_MIN}분 전부터 시작할 수 있어요. (${minutesLeft}분 남음)`, distanceToStartM }
  }
  if (distanceToStartM === null) {
    return { canStart: false, reason: '내 위치를 확인하고 있어요.', distanceToStartM }
  }
  if (distanceToStartM > RUN_ALLOWED_RADIUS_M) {
    return { canStart: false, reason: `출발지 ${RUN_ALLOWED_RADIUS_M}m 안으로 이동해 주세요.`, distanceToStartM }
  }
  return { canStart: true, reason: null, distanceToStartM }
}

/**
 * 종료 버튼 종류
 * - DISCARD: 1km 미만 → 기록이 저장되지 않아요
 * - COMPLETE: 도착지 50m 안 → 완주
 * - OUTSIDE: 도착지 50m 밖 → 저장은 되지만 완주로 인정되지 않아요 (위치를 모를 때도 여기)
 */
export const getFinishMode = ({ distanceKm, position, endPoint }) => {
  if (distanceKm * 1000 < RUN_MIN_SAVE_DISTANCE_M) return 'DISCARD'
  if (position && getDistanceM(position, endPoint) <= RUN_ALLOWED_RADIUS_M) return 'COMPLETE'
  return 'OUTSIDE'
}

/**
 * 종료 요청 본문 — 서버 단위에 맞춰요 (거리: 정수 m, 시간: 정수 초)
 * @param position  지금 위치. 모르면 fallback(마지막으로 기록한 위치 등)을 써요
 */
export const toFinishBody = ({ position, endPoint, elapsedSec, distanceKm }) => ({
  latitude: position.lat,
  longitude: position.lng,
  // TODO: 모임 좌표를 서버가 직접 읽게 되면 endLatitude·endLongitude 는 빼요
  endLatitude: endPoint.lat,
  endLongitude: endPoint.lng,
  elapsedSeconds: Math.max(1, Math.floor(elapsedSec)), // 서버는 1초 이상만 받아요
  distanceMeters: Math.round(distanceKm * 1000),
})
