import { getDistanceKm, projectToBox } from './geo'
// getDistanceKm: 두 좌표 사이 거리(km), 하버사인 공식 (utils/geo.js)
// projectToBox: 위도/경도 좌표 -> 그림 안의 { x, y } 좌표로 바꿔 줌 (utils/geo.js, 코스 미리보기 그림에서도 사용하는 함수)

/**
 * ======== GPS 코스 생성용 도우미 ========
 * [쓰는 곳] CourseConfirmPage.jsx (코스 확인 화면)의 handleSubmit
 *      -> 여기서 만든 값(courseType, 썸네일 파일)을 트랙 등록 API에 넣어서 보냄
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

// 썸네일 이미지 크기 (px)
const THUMBNAIL_WIDTH = 600
const THUMBNAIL_HEIGHT = 360


// 썸네일 배경 사진 (public/thumbnail-bg/bg-01.webp ~ bg-30.webp, 600×360)
// 코스를 등록할 때 이 중 하나를 무작위로 골라 깔고 그 위에 경로를 그림
// 사진을 바꾸고 싶으면 같은 이름으로 파일만 바꾸면 됨 (개수가 바뀌면 이 숫자만 바꾸기)
const THUMBNAIL_BG_COUNT = 30

// 배경 사진 하나를 무작위로 골라서 불러옴 (못 불러오면 null -> 예전처럼 회색 바탕)
const loadRandomThumbnailBg = () =>
    new Promise((resolve) => {
        const number = Math.floor(Math.random() * THUMBNAIL_BG_COUNT) + 1 // 1 ~ 30
        const image = new Image()
        image.onload = () => resolve(image)
        image.onerror = () => resolve(null) // 사진이 없어도 코스 등록은 되게
        image.src = `/thumbnail-bg/bg-${String(number).padStart(2, '0')}.webp` // 1 -> "01"
    })


/**
 * ======== 경로를 그린 썸네일 이미지 파일(PNG) 만들기 ========
 * 서버는 썸네일을 필수로 받음(thumbnailKey) -> 이 파일을 S3에 올리고 받은 키를 보냄
 *      이 함수 -> uploadImage(파일, 'course-thumbnail') (api/images.js)
 *      -> 서버가 course/thumb/{uuid}.png 키를 줌 -> 트랙 등록 API의 thumbnailKey로 보냄
 *
 * 브라우저 그림판(canvas)에 배경 사진 -> 경로 선 -> 출발점 순서로 그린 뒤 파일로 바꿈
 * canvas는 CSS 변수를 못 읽어서 색은 디자인 토큰 값(tokens.css)을 직접 적음
 *
 * @param {Array<{lat: number, lng: number}>} points 기록한 좌표
 * @returns {Promise<File>} course-thumbnail.png
 */
export const createRouteThumbnailFile = async (points) => {
    // 1. 보이지 않는 그림판 만들기
    const canvas = document.createElement('canvas')
    canvas.width = THUMBNAIL_WIDTH
    canvas.height = THUMBNAIL_HEIGHT
    const ctx = canvas.getContext('2d') // 그림 그리는 도구

    // 2. 배경: 지도 스타일 사진 중 하나를 깔기 (못 불러오면 예전처럼 회색 바탕, --color-fill)
    const background = await loadRandomThumbnailBg()
    if (background) {
        ctx.drawImage(background, 0, 0, THUMBNAIL_WIDTH, THUMBNAIL_HEIGHT)
    } else {
        ctx.fillStyle = '#f2f4f6'
        ctx.fillRect(0, 0, THUMBNAIL_WIDTH, THUMBNAIL_HEIGHT)
    }

    // 3. 좌표 -> 그림 안의 위치로 바꾸기 (가장자리 40px 여백)
    const xy = projectToBox(points, THUMBNAIL_WIDTH, THUMBNAIL_HEIGHT, 40)

    // 4. 경로 선 그리기 (--color-primary)
    ctx.strokeStyle = '#2563eb'
    ctx.lineWidth = 8
    ctx.lineJoin = 'round' // 꺾이는 곳을 둥글게
    ctx.lineCap = 'round' // 선 끝을 둥글게
    ctx.beginPath() // 새 그림 시작, ctx = 그림판에 그리는 붓
    xy.forEach(({ x, y }, i) => (i === 0 ? ctx.moveTo(x, y) : ctx.lineTo(x, y))) // 첫 점은 펜 놓기, 나머지는 선 긋기
    ctx.stroke() // 화면에서 선이 보이게 함, 위까지는 경로만 정하는 것

    // 5. 출발점 동그라미 (--color-primary, 코스 선·모집하기 버튼과 같은 파랑): 흰 테두리를 둘러 선과 구분되게 함
    ctx.beginPath()
    ctx.arc(xy[0].x, xy[0].y, 10, 0, Math.PI * 2) // arc = 원을 그리는 명령
    ctx.fillStyle = '#2563eb'
    ctx.fill() // 점 색 채움
    ctx.lineWidth = 4
    ctx.strokeStyle = '#ffffff'
    ctx.stroke() // 흰 테두리

    // 6. 그림판 -> PNG 파일로 바꾸기 (toBlob은 결과를 콜백으로 줘서 Promise로 감쌈)
    return new Promise((resolve, reject) => {
        canvas.toBlob((blob) => {
            if (!blob) {
                reject(new Error('THUMBNAIL_FAIL'))
                return
            }
            resolve(new File([blob], 'course-thumbnail.png', { type: 'image/png' }))
        }, 'image/png')
    })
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
