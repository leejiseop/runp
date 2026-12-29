import client from './client'

export const COURSE_PAGE_SIZE = 20 // 목록 한 번에 불러오는 개수 (서버 최대 50)

/**
 * 코스 목록 (검색·자치구 필터·정렬, page 방식)
 * @param keyword       코스 이름 검색어 (최대 30자). 빈 값이면 전체
 * @param locationCode  자치구 코드 (예: "11650"). 빈 값이면 서울 전체
 * @param sort          COMPLETION | LIKE | REVIEW | LATEST
 * @param page          0부터 시작
 * @returns { courses: [{ courseId, courseName, locationName, distanceM, likeCount, completionCount,
 *            reviewCount, courseThumbnail, createdAt }], page, size, totalElements, hasNext }
 */
export const getCourses = ({ keyword, locationCode, sort, page = 0, size = COURSE_PAGE_SIZE }) =>
    client.get('/api/courses', {
        // 빈 값은 undefined 로 바꿔서 보내지 않아요 (axios 가 undefined 는 빼고 보내요)
        params: { keyword: keyword || undefined, locationCode: locationCode || undefined, sort, page, size },
    })
/**
 * 내가 만든 코스 (로그인 필요, 최신 등록순, page 방식) — runp-api MyCourseController
 * @param page  0부터 시작
 * @returns 코스 목록(getCourses)과 같은 모양 { courses: [...], page, size, totalElements, hasNext }
 */
export const getMyCourses = ({ page = 0, size = COURSE_PAGE_SIZE } = {}) =>
    client.get('/api/members/me/courses', { params: { page, size } })

/**
 * 코스 상세
 * @returns { courseId, coursename, description, photoUrl, courseThumbnail, courseType,
 * locationName, distanceM,
 * startPoint, endPoint, path: [{latitude, longitude}], completion, likeCount, reviewCount,
 * tags: [{tagId, category, name}], liked, createdAt}
 * 없거나 삭제된 코스면 status 404 (serverMessage 'COURSE_NOT_FOUND')
 */
export const getCourse = (courseId) => client.get(`/api/courses/${courseId}`)

/**
 * 코스 좋아요 등록 (로그인 필요)
 * 성공하면 돌려받는 값
 * @returns {courseId, liked: true, likeCount} (likeCount: +1된 최신 좋아요 수)
 * 실패: 401(로그인 필요) · 404(코스 없음 COURSE_NOT_FOUND) · 409(이미 누름 ALREADY_LIKED)
 */
export const likeCourse = (courseId) => client.post(`/api/courses/${courseId}/likes`)

/**
 * 코스 좋아요 취소 (로그인 필요)
 * @returns {courseId, liked: false, likeCount} (likeCount: -1된 최신 좋아요 수)
 * 실패: 401(로그인 필요), 404(코스 없음 COURSE_NOT_FOUND /누르지 않은 좋아요 LIKE_NOT_FOUND)
 */
export const unlikeCourse = (courseId) => client.delete(`/api/courses/${courseId}/likes`)

/**
 * 두 지점 사이의 보행자 경로 (코스 직접 그리기에서 구간 하나씩 요청)
 * 서버가 ORS(OpenRouteService) 키를 들고 대신 호출해줘요 — 프론트에는 ORS 키를 두지 않아요.
 * @param from, to  { lat, lng }
 * @param signal    요청 취소용 (AbortController.signal) — 응답 전에 화면을 벗어나면 취소해요
 * @returns { coordinates: [{ lat, lng }, ...], distanceKm }
 *   coordinates 의 처음·끝은 도로 위로 보정된 출발·도착 지점이에요
 * 실패: 근처에 보행자 도로가 없으면 serverMessage 'ROUTE_POINT_NOT_FOUND', 호출 한도 초과면 status 429
 */
export const getWalkingRoute = ({ from, to }, signal) => client.post('/api/courses/ors', { from, to }, { signal })

/**
 * 직접 그린 코스 등록 (로그인 필요)
 * 요청은 GPS 코스 등록(api/gpsCourses.js createGpsCourse)과 같고 startedAt, endedAt, elapsedSec 만 보내지 않아요.
 * @param body  { courseName, description, photoKey, courseType, distanceM, path: [{ latitude, longitude }], thumbnailKey, terrainTagId, surfaceTagId, restroomTagId, etcTag }
 * @returns GPS 등록 응답과 같고 recordId 만 없어요 (sourceType: 'DRAW', completionCount: 0)
 */
export const createDrawCourse = (body) => client.post('/api/courses/draw', body)
