import { getDistanceKm, projectToBox } from './geo'
// getDistanceKm: 두 좌표 사이 거리(km), 하버사인 공식 (utils/geo.js)
// projectToBox: 위도/경도 좌표 -> 그림 안의 { x, y } 좌표로 바꿔 줌 (utils/geo.js, 코스 미리보기 그림에서도 사용하는 함수)

/**
 * ======== GPS 코스 생성용 도우미 ========
 * [쓰는 곳] CourseConfirmPage.jsx (코스 확인 화면)의 handleSubmit
 *      -> 여기서 만든 값(courseType, 썸네일 파일)을 트랙 등록 API에 넣어서 보냄
 * TODO: 프론트 정제(튄 점 제거/20m 추출 등)를 만들면 이 파일 옆에 같이 모으기
 */

// 출발점과 도착점이 이 거리(m) 안이면 순환 코스로 봄
// TODO: 기준 거리 팀 확정 필요 (지금은 임시로 오차를 감안해 서버 완주 판정 띠 폭 30m와 같은 값으로 둠)
export const LOOP_RADIUS_M = 30

/**
 * ======== 순환(LOOP) / 편도(ONE_WAY) 판정 ========
 * 서버는 이 값을 판정하지 않고 그대로 저장함 (CourseCreateRequest.courseType)
 *
 * @param {Array<{lat: number, lng: number}>} points 기록한 좌표 (첫 점 = 출발점, 마지막 점 = 도착점)
 * @returns {'LOOP'|'ONE_WAY'}
 */
export const getCourseType = (points) => {
    const start = points[0]
    const end = points[points.length-1]
    const gapM = getDistanceKm(start, end) * 1000 // km -> m
    return gapM <= LOOP_RADIUS_M ? 'LOOP' : 'ONE_WAY'
}

// 썸네일 이미지 크기 (px)
const THUMBNAIL_WIDTH = 600
const THUMBNAIL_HEIGHT = 360

/**
 * ======== 경로를 그린 썸네일 이미지 파일(PNG) 만들기 ========
 * 서버는 썸네일을 필수로 받음(thumbnailKey) -> 이 파일을 S3에 올리고 받은 키를 보냄
 *      이 함수 -> uploadImage(파일, 'course-thumbnail') (api/images.js)
 *      -> 서버가 course/thumb/{uuid}.png 키를 줌 -> 트랙 등록 API의 thumbnailKey로 보냄
 *
 * 브라우저 그림판(canvas)에 선을 그린 뒤 파일로 바꿈
 * canvas는 CSS 변수를 못 읽어서 색은 디자인 토큰 값(tokens.css)을 직접 적음
 *
 * @param {Array<{lat: number, lng: number}>} points 기록한 좌표
 * @returns {Promise<File>} course-thumbnail.png
 */
export const createRouteThumbnailFile = (points) =>
    new Promise((resolve, reject) => {
        // 1. 보이지 않는 그림판 만들기
        const canvas = document.createElement('canvas')
        canvas.width = THUMBNAIL_WIDTH
        canvas.height = THUMBNAIL_HEIGHT
        const ctx = canvas.getContext('2d') // 그림 그리는 도구

        // 2. 배경 칠하기 (--color-fill)
        ctx.fillStyle = '#f2f4f6'
        ctx.fillRect(0, 0, THUMBNAIL_WIDTH, THUMBNAIL_HEIGHT)

        // 3. 좌표 -> 그림 안의 위치로 바꾸기 (가장자리 40px 여백)
        const xy = projectToBox(points, THUMBNAIL_WIDTH, THUMBNAIL_HEIGHT, 40)

        // 4. 경로 선 그리기 (--color-primary)
        ctx.strokeStyle = '#2563eb'
        ctx.lineWidth = 8
        ctx.lineJoin = 'round'  // 꺾이는 곳을 둥글게
        ctx.lineCap = 'round'   // 선 끝을 둥글게
        ctx.beginPath() // 새 그림 시작, ctx = 그림판에 그리는 붓
        xy.forEach(({x, y}, i) => (i === 0 ? ctx.moveTo(x, y) : ctx.lineTo(x, y)))  // 첫 점은 펜 놓기, 나머지는 선 긋기
        ctx.stroke()    // 화면에서 선이 보이게 함, 위까지는 경로만 정하는 것

        // 5. 출발점 동그라미 (--color-success)
        ctx.fillStyle = '#16a34a'
        ctx.beginPath()
        ctx.arc(xy[0].x, xy[0].y, 10, 0, Math.PI * 2)   // arc = 원을 그리는 명령
        ctx.fill()  // 점 색 채움

        // 6. 그림판 -> PNG 파일로 바꾸기 (toBlob은 결과를 콜백으로 줘서 Promise로 감쌈)
        canvas.toBlob((blob) => {
            if (!blob) {
                reject(new Error('THUMBNAIL_FAIL'))
                return
            }
            resolve(new File([blob], 'course-thumbnail.png', {type: 'image/png'}))
        }, 'image/png')
    })