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