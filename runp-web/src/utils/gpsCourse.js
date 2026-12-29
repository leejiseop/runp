import { getDistanceKm, getTotalDistanceKm } from './geo'
// getDistanceKm: 두 좌표 사이 거리(km), getTotalDistanceKm: 좌표 목록을 이은 총 거리(km) (utils/geo.js)

/**
 * ======== GPS 코스 생성용 도우미 ========
 * [쓰는 곳] CourseConfirmPage.jsx (코스 확인 화면)의 handleSubmit
 *      -> 여기서 만든 값(courseType, 정제한 경로)을 트랙 등록 API에 넣어서 보냄 (썸네일은 utils/courseThumbnail.js)
 * 경로 정제(refineRunPath)도 이 파일 아래쪽에 있음
 */

// 출발점과 도착점이 15m 안이면 순환 코스로 봄
// 서버 출발/도착 반경, 유사 코스 판정 띠 한쪽 거리와 같은 값
export const LOOP_RADIUS_M = 15

/**
 * ======== 순환(LOOP) / 편도(ONE_WAY) 판정 ========
 * 서버는 이 값을 판정하지 않고 그대로 저장함 (CourseCreateRequest.courseType)
 * GPS 코스 등록은 이제 기록 중 판정(hooks/useGpsCourseRecorder.js 의 isLoop)을 써요 — 첫·마지막 지점만 보는 이 함수보다 정확해서.
 * 이 함수는 기록 중 판정이 없는 곳(예: 이미 있는 경로)을 위해 남겨 둬요.
 *
 * @param {Array<{lat: number, lng: number}>} points 기록한 좌표 (첫 점 = 출발점, 마지막 점 = 도착점)
 * @returns {'LOOP'|'ONE_WAY'}
 */
export const getCourseType = (points) => {
  const start = points[0]
  const end = points[points.length - 1]
  const gapM = getDistanceKm(start, end) * 1000 // km -> m
  return gapM <= LOOP_RADIUS_M ? 'LOOP' : 'ONE_WAY'
}

/**
 * ==== 경로 정제 (서버로 보내기 전에 좌표 줄이기) ====
 * 서버 경로 API는 좌표를 2~2000개만 받음
 * (CourseSimilarRequest, CourseCreateRequest, CourseRecordCreateRequest, RunningFinishRequest)
 * [쓰는 곳] 이 아래 함수들은 refineRunPath 안에서만 사용
 */

// 앞뒤 점끼리는 이 거리 안인데, 가운데 점만 둘 다에서 이 거리보다 멀면 "튄 점"으로 보고 버림
// 50m = 몇 초 사이에 사람이 갈 수 없고 GPS 오차로도 설명이 안 되는 거리
const SPIKE_DISTANCE_M = 50
// 직전에 남긴 점에서 이 거리 이상 떨어진 점만 남김
// 띠는 점이 아니라 점을 이은 선 둘레라 20m 간격이어도 판정에 문제 없음, 2000개 x 20m = 40km까지 커버
const KEEP_INTERVAL_M = 20

// 두 좌표 사이 거리(m) (getDistanceKm는 km라서 1000을 곱함)
const getDistanceM = (a, b) => getDistanceKm(a, b) * 1000

/**
 * 1. 튄 점 빼기
 * 예: A - B (혼자 60m 옆으로 튐) - C 인데, A와 C는 10m거리 -> B는 GPS 오류로 보고 버림
 * 출발점/도착점은 항상 남김
 *
 * @param {Array<{lat: number, lng: number}>} points 기록한 좌표
 * @returns {Array<{lat: number, lng: number}>} 튄 점을 뺀 좌표
 */
const removeSpikes = (points) => {
  if (points.length < 3) return points  // 점이 2개 이하면 가운데 점이 없어서 그대로

  const result = [points[0]]  // 출발점은 무조건 남김
  for (let i = 1; i < points.length - 1; i++) {
    const prev = result[result.length - 1] // 직전에 "남긴" 점 (버린 점과는 비교 안 함)
    const current = points[i]  // 지금 검사하는 점
    const next = points[i + 1]  // 바로 다음 점

    const isSpike =
      getDistanceM(prev, current) > SPIKE_DISTANCE_M // 앞 점에서 멀고
      && getDistanceM(current, next) > SPIKE_DISTANCE_M // 뒤 점에서도 멀고
      && getDistanceM(prev, next) <= SPIKE_DISTANCE_M // 그런데 앞뒤 점끼리는 가까움
    if (!isSpike) result.push(current)
  }
  result.push(points[points.length - 1])  // 도착점은 무조건 남김
  return result
}

/**
 * 2. 간격으로 줄이기
 * 직전에 남긴 점에서 intervalM 이상 떨어진 점만 남김
 * 예: 3초마다 찍힌 점(약 9m 간격)을 20m로 줄이면 대략 2~3개 중 1개만 남음
 * 출발점/도착점은 항상 남김
 *
 * @param {Array<{lat: number, lng: number}>} points 좌표
 * @param {number} intervalM 남길 간격(m) (기본 20m, 2000개 넘으면 refineRunPath에서 더 넓혀서 다시 부름)
 * @returns {Array<{lat: number, lng: number}>} 줄인 좌표
 */
const thinByDistance = (points, intervalM) => {
  if (points.length < 3) return points

  const result = [points[0]]  // 출발점
  for (let i = 1; i < points.length - 1; i++) {
    const lastKept = result[result.length - 1] // 마지막으로 남긴 점
    if (getDistanceM(lastKept, points[i]) >= intervalM) {
      result.push(points[i])
    }
  }
  result.push(points[points.length - 1])  // 도착점
  return result
}

// 서버가 받는 경로 좌표 최대 개수 (서버 @Size(max = 2000)과 같은 값)
const MAX_PATH_POINTS = 2000
// 2000개를 넘으면 간격을 이만큼씩 넓혀서 다시 줄임
const INTERVAL_STEP_M = 10

/**
 * === 순서: 1. 튄 점 빼기 -> 2. 20m 간격으로 줄이기 -> 3. 그래도 2000개 넘으면 간격을 넓혀 다시 줄이기 ====
 *  -> 4. 서버 형식으로 바꾸기
 *  예: 3초마다 찍은 100분 기록(2000개, 약 18km) -> 약 900개
 *
 *  [부르는 곳] 3단계에서 연결
 *    - api/gpsCourses.js findSimilarCourse (유사 코스 찾기)
 *    - CourseConfirmPage.jsx handleSubmit (GPS 코스 등록)
 *    - CourseGpsResultPage.jsx (같은 코스 완주 기록)
 *    - 나중에 RunningPage.jsx handleFinish (모임 러닝 종료)
 * [가는 곳] 위 요청 본문의 path 칸 -> 서버 CoordinateRequest(latitude, longitude, time) 목록
 *
 * @param {Array<{lat: number, lng: number, time?: number}>} points 기록한 좌표 (화면에서 쓰는 형식, time 은 ms)
 * @returns {Array<{latitude: number, longitude: number, time: string|null}>} 서버로 보낼 좌표 (2000개 이하)
 */
export const refineRunPath = (points) => {
  const cleaned = removeSpikes(points)  // 1. 튄 점 제거

  let intervalM = KEEP_INTERVAL_M
  let refined = thinByDistance(cleaned, intervalM)  // 2. 20m 간격으로 줄이기

  // 3. 그래도 많으면 간격을 10m씩 넓혀서 다시 줄이기 (20m -> 30m -> 40m ...)
  //  간격이 넓어질수록 점이 줄어서 나중에는 반드시 2000개 이하가 됨 (최소: 출발점/도착점 2개)
  while (refined.length > MAX_PATH_POINTS) {
    intervalM += INTERVAL_STEP_M
    refined = thinByDistance(cleaned, intervalM)
  }

  // 4. 화면 형식 { lat, lng, time } -> 서버 형식 { latitude, longitude, time }
  //    time: 위치를 잰 시각 (ISO 문자열, 서버 OffsetDateTime). 시각이 없는 점(지도 그리기)은 null
  return refined.map(({ lat, lng, time }) => ({ latitude: lat, longitude: lng, time: toIsoTime(time) }))
}

/**
 * 정제한 경로의 거리(m)
 * 코스 확인 화면(CourseConfirmPage)의 1km 검사와 같은 방법으로 계산해서,
 * 기록 화면에서 [기록 완료]를 누를 때 미리 확인할 수 있게 함
 *
 * [부르는 곳] CourseGpsRecordPage.jsx complete ([기록 완료])
 * @param {Array<{lat: number, lng: number}>} points 기록한 좌표 (화면 형식)
 * @returns {number} 정제한 경로의 거리(m, 반올림)
 */
export const getRefinedDistanceM = (points) => {
  const path = refineRunPath(points)  // 서버로 보낼 때와 똑같이 정제
  // 정제 결과는 서버 형식 { latitude, longitude } -> 거리 함수가 받는 { lat, lng }로 바꿈
  const latLngs = path.map(({latitude, longitude}) =>
    ({lat: latitude, lng: longitude}))

  return Math.round(getTotalDistanceKm(latLngs) * 1000) // km -> m
}

/**
 * 직접 그린 경로 -> 서버 형식 { latitude, longitude } (2000개 이하)
 * 보행자 도로를 따라온 경로라 튄 점 제거는 하지 않아요 (막다른 길을 갔다 오는 구간이 튄 점으로 지워질 수 있어요)
 * 2000개를 넘을 때만 간격을 넓혀 줄여요
 *
 * [부르는 곳] CourseConfirmPage.jsx (그리기 코스 등록)
 * @param {Array<{lat: number, lng: number}>} points 그린 경로
 * @returns {Array<{latitude: number, longitude: number}>} 서버로 보낼 좌표
 */
export const toDrawCoursePath = (points) => {
  let intervalM = 0
  let path = points
  while (path.length > MAX_PATH_POINTS) {
    intervalM += INTERVAL_STEP_M
    path = thinByDistance(points, intervalM)
  }
  return path.map(({ lat, lng }) => ({ latitude: lat, longitude: lng }))
}

// 밀리초 시각 -> "2026-10-30T01:23:45.000Z" (없으면 null)
const toIsoTime = (time) => (time ? new Date(time).toISOString() : null)

/**
 * ==== 러닝 시작·종료 시각 ====
 * 첫 지점·마지막 지점을 잰 시각으로 정해요 (GPS 기록은 지점마다 time 이 있어요)
 * 시각이 없으면(예전 기록 등) 지금을 종료로 보고 운동 시간만큼 앞을 시작으로 계산해요
 *
 * [쓰는 곳] CourseConfirmPage.jsx (코스 등록), CourseGpsResultPage.jsx (완주 기록 · 공유 이미지)
 * @param {Array<{lat: number, lng: number, time?: number}>} points 기록한 좌표
 * @param {number} elapsedSec 운동 시간(초) — 시각이 없을 때만 사용
 * @returns {{ startedAt: string, endedAt: string }} ISO 문자열
 */
export const getRunTimes = (points, elapsedSec) => {
  const first = points[0]?.time
  const last = points[points.length - 1]?.time
  if (first && last) return { startedAt: toIsoTime(first), endedAt: toIsoTime(last) }

  const endedAt = new Date()
  return { startedAt: new Date(endedAt.getTime() - elapsedSec * 1000).toISOString(), endedAt: endedAt.toISOString() }
}
