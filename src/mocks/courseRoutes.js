import { getDistanceKm } from '@/utils/geo'

/**
 * 코스 경로·종류 (API 연동 전 임시)
 * TODO: 코스 상세 API 가 생기면 서버의 path · courseType(ONE_WAY/LOOP) · startPoint · endPoint 로 교체하고 이 파일은 지워요.
 *
 * 임시 코스(mocks/courses.js)에는 경로가 없어서, 출발 지점과 거리로 그럴듯한 경로를 만들어요.
 * - 순환 코스: 출발 지점을 지나는 원
 * - 편도 코스: 출발 지점에서 동쪽으로 살짝 굽어 가는 선
 * 직접 그린 코스(points 가 있는 코스)는 그 경로를 그대로 쓰고, 시작·끝이 50m 안이면 순환으로 봐요.
 */
const LOOP_COURSE_IDS = [4, 6, 7] // 올림픽공원 순환, 남산 순환로, 석촌호수 한 바퀴
const LOOP_CLOSE_KM = 0.05
const KM_PER_LAT_DEGREE = 111
const ROUTE_POINT_COUNT = 24

const kmToLat = (km) => km / KM_PER_LAT_DEGREE
const kmToLng = (km, lat) => km / (KM_PER_LAT_DEGREE * Math.cos((lat * Math.PI) / 180))

// 출발 지점에서 시작해 한 바퀴 도는 원 (마지막 점 = 출발 지점)
const makeLoop = (start, distanceKm) => {
  const radiusKm = distanceKm / (2 * Math.PI)
  const center = { lat: start.lat + kmToLat(radiusKm), lng: start.lng }
  return Array.from({ length: ROUTE_POINT_COUNT + 1 }, (_, i) => {
    const angle = -Math.PI / 2 + (2 * Math.PI * i) / ROUTE_POINT_COUNT
    return {
      lat: center.lat + kmToLat(radiusKm * Math.sin(angle)),
      lng: center.lng + kmToLng(radiusKm * Math.cos(angle), center.lat),
    }
  })
}

// 출발 지점에서 동쪽으로 distanceKm 만큼, 위아래로 살짝 굽어 가는 선
const makeLine = (start, distanceKm) =>
  Array.from({ length: ROUTE_POINT_COUNT + 1 }, (_, i) => {
    const ratio = i / ROUTE_POINT_COUNT
    return {
      lat: start.lat + kmToLat(distanceKm * 0.12 * Math.sin(ratio * Math.PI * 2)),
      lng: start.lng + kmToLng(distanceKm * ratio, start.lat),
    }
  })

/** @returns { courseType: 'ONE_WAY' | 'LOOP', path: [{ lat, lng }] } */
export const getCourseRoute = (course) => {
  if (course.points?.length >= 2) {
    const first = course.points[0]
    const last = course.points[course.points.length - 1]
    return { courseType: getDistanceKm(first, last) <= LOOP_CLOSE_KM ? 'LOOP' : 'ONE_WAY', path: course.points }
  }
  const start = { lat: course.startLat, lng: course.startLng }
  return LOOP_COURSE_IDS.includes(course.id)
    ? { courseType: 'LOOP', path: makeLoop(start, course.distanceKm) }
    : { courseType: 'ONE_WAY', path: makeLine(start, course.distanceKm) }
}
