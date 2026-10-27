// 리뷰 작성 규칙 (서버 리뷰 API 명세와 같은 값)
export const MAX_REVIEW_CONTENT = 100 // 내용 1~100자
export const MAX_REVIEW_PHOTOS = 1 // 사진 1장
export const REVIEW_PAGE_SIZE = 10 // 목록 한 번에 불러오는 개수 (서버 최대 20)

// 리뷰 태그는 코스 태그(constants/courseTags.js)와 같은 목록에서 골라요 (components/course/CourseTagPicker)
// TODO: 태그 목록 API(GET /api/tags)가 생기면 고른 태그를 서버로 보내기 (ReviewModal 의 saveNewReview)

// 서버 에러 message → 화면 문구
export const REVIEW_ERROR_MESSAGES = {
  COURSE_NOT_FOUND: '존재하지 않는 코스예요.',
  COURSE_NOT_COMPLETED: '이 코스를 완주한 기록이 있어야 리뷰를 쓸 수 있어요.',
  REVIEW_LIMIT_EXCEEDED: '완주한 횟수만큼 리뷰를 이미 썼어요. 한 번 더 완주하면 또 쓸 수 있어요.',
  REVIEW_NOT_FOUND: '이미 삭제된 리뷰예요.',
  REVIEW_FORBIDDEN: '내가 쓴 리뷰만 수정하거나 삭제할 수 있어요.',
  NO_CHANGES: '바뀐 내용이 없어요.',
  INVALID_IMAGE_CONTENT_TYPE: 'JPG, PNG 사진만 올릴 수 있어요.',
  INVALID_IMAGE_FILE_SIZE: '사진은 5MB 이하만 올릴 수 있어요.',
  IMAGE_FILE_SIZE_EXCEEDED: '사진은 5MB 이하만 올릴 수 있어요.',
  INVALID_IMAGE_KEY: '사진을 올리지 못했어요. 다시 선택해 주세요.',
  IMAGE_NOT_UPLOADED: '사진을 올리지 못했어요. 다시 선택해 주세요.',
  IMAGE_KEY_ALREADY_USED: '사진을 올리지 못했어요. 다시 선택해 주세요.',
  IMAGE_UPLOAD_FAILED: '사진을 올리지 못했어요. 다시 선택해 주세요.',
}
