// GPS 코스 생성 규칙 (서버 트랙 등록 API 명세와 같은 값)
export const MAX_COURSE_NAME = 30   // 코스명 1~30자 (CourseCreateRequest.courseName)
export const MAX_COURSE_DESCRIPTION = 100   // 설명 100자 (기능 문서 1.6)

/**
 * 서버 에러 message -> 화면 문구
 * [쓰는 곳] CourseConfirmPage.jsx의 submitGpsCourse, CourseGpsResultPage.jsx의 submitCourseRecord
 * [오는 곳] 서버 GpsCourseService / CourseCreateRequest 검사가 던지는 message
 *      (client.js가 ApiError.serverMessage에 담아 줌)
 */
export const GPS_COURSE_ERROR_MESSAGES = {
    COURSE_DISTANCE_TOO_SHORT: '1km 이상 달려야 코스로 만들 수 있어요.',
    COURSE_DISTANCE_MISMATCH: '기록한 거리를 확인하지 못했어요. 다시 기록해 주세요.', // 서버가 다시 잰 거리와 90~101% 범위를 벗어남
    COURSE_LOCATION_NOT_FOUND: '서울 안에서 달린 코스만 만들 수 있어요.', // 지나간 자치구가 없음
    INVALID_RUN_TIME: '기록 시간이 올바르지 않아요. 다시 기록해 주세요.',
    INVALID_THUMBNAIL_KEY: '코스 그림을 올리지 못했어요. 다시 시도해 주세요.',
    INVALID_PHOTO_KEY: '사진을 올리지 못했어요. 다시 선택해 주세요.',
    IMAGE_UPLOAD_FAILED: '사진을 올리지 못했어요. 다시 선택해 주세요.', // api/images.js가 S3 업로드 실패 시 붙이는 값
    INVALID_IMAGE_CONTENT_TYPE: 'JPG, PNG 사진만 올릴 수 있어요.',
    IMAGE_FILE_SIZE_EXCEEDED: '사진은 5MB 이하만 올릴 수 있어요.',

    // ==== 기존 코스 완주 기록 API 에러 (러닝 기록 화면 submitCourseRecord에서 사용) ====
    NOT_SAME_COURSE: '기존 코스와 경로가 달라서 완주로 인정되지 않았어요. 새 코스로 공개해 주세요.', // 서버 재판정 탈락 (코스 80% 또는 거리 80% 미달)
    RUN_TOO_SHORT: '1km 이상 달려야 완주 기록을 저장할 수 있어요.',
    COURSE_NOT_FOUND: '삭제되었거나 없는 코스예요. 새 코스로 공개해 주세요.',
}