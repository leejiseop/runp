import client from './client'

// 서버 좌표 { latitude, longitude } → 화면 좌표 { lat, lng }
const toPoint = (coordinate) => (coordinate ? { lat: coordinate.latitude, lng: coordinate.longitude } : null)

/**
 * 코스 상세 (로그인 없이 조회 가능, 로그인하면 liked 가 내 기준으로 와요)
 * 서버 응답의 좌표 변환은 이 함수 한 곳에서만 해요 — 화면에서는 { lat, lng } 만 써요.
 * TODO: 코스 상세 화면을 API 로 연동할 때 api/courses.js 로 옮겨 같이 써요
 * @returns {
 *   courseId, courseName, courseType ('ONE_WAY' | 'LOOP'), distanceM, thumbnailUrl (지도 + 경로 썸네일 이미지),
 *   startPoint { lat, lng }, endPoint { lat, lng }, path [{ lat, lng }] (그리는 순서 그대로)
 * }
 * 실패: 404(코스 없음) · 400(courseId 가 숫자가 아님)
 */
export const getCourseDetail = async (courseId, signal) => {
  const course = await client.get(`/api/courses/${courseId}`, { signal })
  return {
    courseId: course.courseId,
    courseName: course.courseName,
    courseType: course.courseType,
    distanceM: course.distanceM,
    thumbnailUrl: course.courseThumbnail,
    startPoint: toPoint(course.startPoint),
    endPoint: toPoint(course.endPoint),
    path: (course.path ?? []).map(toPoint).filter(Boolean), // 빈 좌표가 섞여 와도 지도에서 멈추지 않게 빼요
  }
}
