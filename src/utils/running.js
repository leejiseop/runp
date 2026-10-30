import {
  RUN_ALLOWED_RADIUS_M,
  RUN_MIN_SAVE_DISTANCE_M,
  RUN_PATH_MAX_POINTS,
  RUN_PATH_MIN_POINTS,
  RUN_PATH_STEP_M,
  RUN_START_OPEN_BEFORE_MIN,
  RUN_TIME_LIMIT_HOURS,
} from '@/constants/running'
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
 * 지금 시작할 수 있는지 — 약속 5분 전 ~ 마감(약속 + 4시간) 사이, 출발지 15m 안
 * 늦게 와도 마감 전이면 시작할 수 있고, 종료 마감은 누가 언제 시작했든 같은 시각(약속 + 4시간)이에요
 * @returns { canStart, closed(마감이 지났는지), reason(못 하는 이유 문구, 할 수 있으면 null), distanceToStartM(위치를 모르면 null) }
 */
export const getStartAvailability = ({ meeting, position, now }) => {
  const startAt = getMeetingStartAt(meeting).getTime()
  const opensAt = startAt - RUN_START_OPEN_BEFORE_MIN * 60 * 1000
  const closesAt = startAt + RUN_TIME_LIMIT_HOURS * 60 * 60 * 1000 // 서버도 마감 정각까지는 시작을 받아요
  const distanceToStartM = position ? getDistanceM(position, meeting.startPoint) : null

  if (now < opensAt) {
    const minutesLeft = Math.ceil((opensAt - now) / 60000)
    return { canStart: false, closed: false, reason: `약속 시간 ${RUN_START_OPEN_BEFORE_MIN}분 전부터 시작할 수 있어요. (${minutesLeft}분 남음)`, distanceToStartM }
  }
  if (now > closesAt) {
    return { canStart: false, closed: true, reason: '모임 러닝 시간이 끝났어요.', distanceToStartM }
  }
  if (distanceToStartM === null) {
    return { canStart: false, closed: false, reason: '내 위치를 확인하고 있어요.', distanceToStartM }
  }
  if (distanceToStartM > RUN_ALLOWED_RADIUS_M) {
    return { canStart: false, closed: false, reason: `출발지 ${RUN_ALLOWED_RADIUS_M}m 안으로 이동해 주세요.`, distanceToStartM }
  }
  return { canStart: true, closed: false, reason: null, distanceToStartM }
}

/**
 * 종료 버튼 종류
 * - DISCARD: 1km 미만 → 기록이 저장되지 않아요
 * - COMPLETE: 도착지 15m 안 → 서버가 경로까지 코스와 맞으면 완주로 판정해요 (경로가 다르면 미완주일 수 있어요)
 * - OUTSIDE: 도착지 15m 밖 → 저장은 되지만 완주로 인정되지 않아요 (위치를 모를 때도 여기)
 */
export const getFinishMode = ({ distanceKm, position, endPoint }) => {
  if (distanceKm * 1000 < RUN_MIN_SAVE_DISTANCE_M) return 'DISCARD'
  if (position && getDistanceM(position, endPoint) <= RUN_ALLOWED_RADIUS_M) return 'COMPLETE'
  return 'OUTSIDE'
}

const toCoordinate = (point) => ({ latitude: point.lat, longitude: point.lng })

/**
 * 종료 요청의 경로(path) — 서버가 코스를 실제로 달렸는지(경로 80% 일치) 판정할 때 써요
 * 1. 기록한 순서(시간 순서) 그대로, 처음 점은 항상 넣고 이후엔 마지막으로 넣은 점에서 20m 이상 떨어진 점만 넣어요
 * 2. 마지막 점은 항상 넣어요 (도착 위치가 빠지지 않게)
 * 3. 그래도 2000개를 넘으면 처음·마지막을 포함해 고르게 2000개를 뽑아요
 * 4. 2개보다 적으면(거의 안 움직임·1km 미만 종료) 시작 위치 + 지금 위치로 채워요 — 서버는 2개 이상만 받아요
 * @returns [{ latitude, longitude }]
 */
export const toPathBody = (positions, { startPosition, currentPosition }) => {
  const thinned = []
  positions.forEach((point, index) => {
    const isLast = index === positions.length - 1
    const last = thinned[thinned.length - 1]
    if (!last || isLast || getDistanceM(last, point) >= RUN_PATH_STEP_M) thinned.push(point)
  })

  let path = thinned
  if (path.length > RUN_PATH_MAX_POINTS) {
    const step = (path.length - 1) / (RUN_PATH_MAX_POINTS - 1)
    path = Array.from({ length: RUN_PATH_MAX_POINTS }, (_, i) => thinned[Math.round(i * step)])
  }

  if (path.length < RUN_PATH_MIN_POINTS) {
    const first = path[0] ?? startPosition ?? currentPosition
    const last = currentPosition ?? path[0] ?? startPosition
    path = [first, last]
  }
  return path.map(toCoordinate)
}

/**
 * 종료 요청 본문 — 서버 단위에 맞춰요 (거리: 정수 m, 시간: 정수 초)
 * @param position  지금 위치. 모르면 fallback(마지막으로 기록한 위치 등)을 써요
 * @param path      toPathBody 결과
 */
export const toFinishBody = ({ position, endPoint, elapsedSec, distanceKm, path }) => ({
  latitude: position.lat,
  longitude: position.lng,
  // TODO: 백엔드 refactor/#27 머지 후 좌표 필드 제거 (서버가 모임 도착지를 DB에서 읽어요. 지금 dev 백엔드는 아직 이 값을 써요)
  endLatitude: endPoint.lat,
  endLongitude: endPoint.lng,
  elapsedSeconds: Math.max(1, Math.floor(elapsedSec)), // 서버는 1초 이상만 받아요
  distanceMeters: Math.round(distanceKm * 1000),
  path,
})
