import { getDistanceKm } from './geo'

const SAME_START_RADIUS_KM = 0.2 // 출발점이 200m 안이면 비슷한 코스로 봐요 (임시 기준)

/**
 * 기록한 경로와 비슷한 기존 코스 찾기 (없으면 undefined)
 * TODO: 서버에서 경로 유사도로 판단할 예정 — 지금은 '출발점이 가까운 코스'로만 임시 판단.
 *       이 기능이 빠지면 이 파일과 CourseMatchCard를 지우면 돼요.
 */
export const findSimilarCourse = (points, courses) => {
  const start = points[0]
  return courses
    .map((course) => ({ course, distanceKm: getDistanceKm(start, { lat: course.startLat, lng: course.startLng }) }))
    .filter((item) => item.distanceKm <= SAME_START_RADIUS_KM)
    .sort((a, b) => a.distanceKm - b.distanceKm)[0]?.course
}
