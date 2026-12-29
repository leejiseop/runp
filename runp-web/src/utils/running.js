import {
  RUN_ALLOWED_RADIUS_M,
  RUN_COMPLETE_MIN_PERCENT,
  RUN_FINISH_RADIUS_M,
  RUN_PATH_MAX_POINTS,
  RUN_PATH_MIN_POINTS,
  RUN_PATH_STEP_M,
  RUN_START_OPEN_BEFORE_MIN,
} from '@/constants/running'
import { getDistanceKm } from '@/utils/geo'

// 모임 러닝 계산 함수 모음 (화면 표시용 — 최종 판단은 서버가 해요)
// 지금 시각은 항상 인자로 받아요 (여기서 Date.now() 를 직접 쓰지 않아요)

/** 두 좌표 { lat, lng } 사이의 거리(m) */
export const getDistanceM = (a, b) => getDistanceKm(a, b) * 1000

/**
 * 서버 기준 지금 시각(ms) = serverTime + 응답을 받은 뒤 흐른 시간
 * 기기 시계가 서버와 달라도, 흐른 시간만 기기 시계로 재서 서버 판정과 어긋나지 않아요 (모임방 StartRunButton 과 같은 방식)
 * @param serverTime  준비 정보 응답의 serverTime (ISO)
 * @param receivedAt  응답을 받은 기기 시각(ms)
 * @param nowMs       지금 기기 시각(ms)
 */
export const getServerNowMs = ({ serverTime, receivedAt, nowMs }) => new Date(serverTime).getTime() + (nowMs - receivedAt)

/**
 * 지금 시작할 수 있는지 — 시작 가능 시각(약속 5분 전) ~ 마감(약속 + 4시간) 사이, 출발지 반경 안
 * 늦게 와도 마감 전이면 시작할 수 있고, 종료 마감은 누가 언제 시작했든 같은 시각(약속 + 4시간)이에요
 * @param ready        준비 정보 { startOpensAt, finishDeadlineAt, startPoint }
 * @param position     내 위치 { lat, lng } | null
 * @param serverNowMs  서버 기준 지금 시각 (getServerNowMs)
 * @param radiusM      출발 반경 (m)
 * @returns { canStart, closed(마감이 지났는지), reason(못 하는 이유 문구, 할 수 있으면 null), distanceToStartM(위치를 모르면 null) }
 */
export const getStartAvailability = ({ ready, position, serverNowMs, radiusM = RUN_ALLOWED_RADIUS_M }) => {
  const opensAt = new Date(ready.startOpensAt).getTime()
  const closesAt = new Date(ready.finishDeadlineAt).getTime() // 서버도 마감 정각까지는 시작을 받아요
  const distanceToStartM = position ? getDistanceM(position, ready.startPoint) : null

  if (serverNowMs < opensAt) {
    const minutesLeft = Math.ceil((opensAt - serverNowMs) / 60000)
    return { canStart: false, closed: false, reason: `약속 시간 ${RUN_START_OPEN_BEFORE_MIN}분 전부터 시작할 수 있어요. (${minutesLeft}분 남음)`, distanceToStartM }
  }
  if (serverNowMs > closesAt) {
    return { canStart: false, closed: true, reason: '모임 러닝 시간이 끝났어요.', distanceToStartM }
  }
  if (distanceToStartM === null) {
    return { canStart: false, closed: false, reason: '내 위치를 확인하고 있어요.', distanceToStartM }
  }
  if (distanceToStartM > radiusM) {
    return { canStart: false, closed: false, reason: `출발지 ${radiusM}m 안으로 이동해 주세요.`, distanceToStartM }
  }
  return { canStart: true, closed: false, reason: null, distanceToStartM }
}

/**
 * 일시정지 뒤 지금 다시 달릴 수 있는지 — 멈춘 지점 반경 안에서만 (쉬는 동안 다른 곳으로 이동해서 이어 달리지 않게)
 * getStartAvailability 와 같은 모양으로 돌려줘요. 최종 판단은 아니에요 (서버는 일시정지를 모르고, 종료 때 경로로 완주를 판정해요)
 * @param pausePoint  멈춘 지점 { lat, lng } | null (모르면 막지 않아요 — 이 기능 전에 멈춘 기록 등)
 * @param position    지금 위치 { lat, lng } | null
 * @param accuracyM   지금 위치의 GPS 오차(m) | null
 * @param radiusM     다시 달릴 수 있는 반경 (m)
 * @returns { canResume, reason(못 하는 이유 문구, 할 수 있으면 null), distanceM(위치를 모르면 null) }
 */
export const getResumeAvailability = ({ pausePoint, position, accuracyM = null, radiusM = RUN_ALLOWED_RADIUS_M }) => {
  if (!pausePoint) return { canResume: true, reason: null, distanceM: null }
  if (!position) return { canResume: false, reason: '위치를 확인하는 중이에요', distanceM: null }

  const distanceM = getDistanceM(position, pausePoint)
  if (distanceM > radiusM) {
    // 오차가 반경보다 크면 실제로는 안에 있어도 밖으로 잡힐 수 있어서 같이 알려줘요
    const accuracyText = accuracyM !== null && accuracyM > radiusM ? ` (GPS 오차 ±${Math.round(accuracyM)}m)` : ''
    return {
      canResume: false,
      reason: `멈춘 곳 ${radiusM}m 안에서 다시 달릴 수 있어요 (지금 ${Math.round(distanceM)}m)${accuracyText}`,
      distanceM,
    }
  }
  return { canResume: true, reason: null, distanceM }
}

/** 종료 요청에 보낼 거리(m) — 화면의 거리 비교도 이 값으로 해요 (toFinishBody 와 같은 반올림) */
export const toDistanceMeters = (distanceKm) => Math.round(distanceKm * 1000)

/** m → "4.00" (km, 소수 둘째 자리) */
export const formatKm = (meters) => (meters / 1000).toFixed(2)

/**
 * [러닝 완료]가 나오는 최소 거리(m) = 코스 길이 × 80% 올림 (정수 m)
 * 코스 상세를 못 받았으면 0 → 예전처럼 도착 반경만으로 판단해요
 */
export const getCompleteMinDistanceM = (courseDistanceM) =>
  courseDistanceM ? Math.ceil((courseDistanceM * RUN_COMPLETE_MIN_PERCENT) / 100) : 0

/**
 * 종료 버튼 종류 (어느 쪽이든 종료(finish) 요청이라 기록은 항상 저장돼요)
 * - COMPLETE: 도착지 반경 안 + 코스의 80% 이상 달림 → [러닝 완료]. 서버가 경로까지 코스와 맞으면 완주로 판정해요
 * - GIVE_UP: 그 밖 → [포기하기]. 미완주(INCOMPLETE)로 저장돼요 (위치를 모를 때도 여기)
 *   기록을 지우는 진행 중 기록 정리(abandonRun)와는 다른 것이에요
 * @param radiusM        도착 반경 (m)
 * @param distanceKm     달린 거리 (일시정지 제외)
 * @param minDistanceM   [러닝 완료] 최소 거리 (getCompleteMinDistanceM, 0 이면 거리 조건 없음)
 */
export const getFinishMode = ({ position, endPoint, radiusM = RUN_FINISH_RADIUS_M, distanceKm = 0, minDistanceM = 0 }) => {
  const arrived = position && getDistanceM(position, endPoint) <= radiusM
  if (arrived && toDistanceMeters(distanceKm) >= minDistanceM) return 'COMPLETE'
  return 'GIVE_UP'
}

const toCoordinate = (point) => ({ latitude: point.lat, longitude: point.lng })

/**
 * 종료 요청의 경로(path) — 서버가 코스를 실제로 달렸는지(경로 80% 일치) 판정할 때 써요
 * 1. 기록한 순서(시간 순서) 그대로, 처음 점은 항상 넣고 이후엔 마지막으로 넣은 점에서 20m 이상 떨어진 점만 넣어요
 * 2. 마지막 점은 항상 넣어요 (도착 위치가 빠지지 않게)
 * 3. 그래도 2000개를 넘으면 처음·마지막을 포함해 고르게 2000개를 뽑아요
 * 4. 2개보다 적으면(거의 안 움직이고 종료) 시작 위치 + 지금 위치로 채워요 — 서버는 2개 이상만 받아요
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
  distanceMeters: toDistanceMeters(distanceKm),
  path,
})
