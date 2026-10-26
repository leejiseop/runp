// 이미지 업로드 규칙 (서버 POST /api/images/presigned-url 과 같은 값)

// 업로드 용도 = 서버의 S3 폴더
export const IMAGE_PURPOSE = {
  REVIEW: 'review',
  COURSE: 'course',
  COURSE_THUMBNAIL: 'course-thumbnail',
}

// 서버가 받는 형식 (JPG, PNG만)
export const IMAGE_ACCEPT = 'image/jpeg,image/png'
export const IMAGE_CONTENT_TYPES = ['image/jpeg', 'image/png']

// 최대 크기 5MB
export const MAX_IMAGE_FILE_SIZE = 5 * 1024 * 1024
