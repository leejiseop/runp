// 코스 관련 변환 함수 모음

/** 서버 코스 목록 항목(GET /api/courses 의 courses[]) → 코스 카드(CourseCard)가 쓰는 모양 */
export const toCourseCard = (course) => ({
  id: course.courseId,
  title: course.courseName,
  district: course.locationName,
  distanceKm: course.distanceM / 1000,
  likes: course.likeCount,
  liked: course.liked, // 내가 좋아요를 눌렀는지 (서버가 계산, 비로그인이면 false)
  completions: course.completionCount,
  reviews: course.reviewCount,
  thumbnailUrl: course.courseThumbnail,
  mapSeed: course.courseId, // 썸네일을 못 불러왔을 때 보여줄 예시 경로
})
