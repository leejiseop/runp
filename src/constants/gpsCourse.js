// GPS 코스 생성 규칙 (서버 트랙 등록 API 명세와 같은 값)
export const MAX_COURSE_NAME = 30   // 코스명 1~30자 (CourseCreateRequest.courseName)
export const MAX_COURSE_DESCRIPTION = 100   // 설명 100자 (기능 문서 1.6)
export const MIN_COURSE_DISTANCE_M = 1000   // 코스로 만들 수 있는 최소 거리(m), 서버 CourseCreateRequest @Min(1000)과 같은 기준
export const SERVER_MIN_DISTANCE_RATIO = 0.9    // 서버가 잰 경로 길이가 거리(distanceM)의 몇 % 이상이어야 통과하는지 (GpsCourseService.MIN_DISTANCE_RATIO)

/**
 * 서버 에러 message -> 화면 문구
 * [쓰는 곳] CourseConfirmPage.jsx의 submitGpsCourse, CourseGpsResultPage.jsx의 submitCourseRecord
 * [오는 곳] 서버 GpsCourseService / CourseCreateRequest 검사가 던지는 message
 *      (client.js가 ApiError.serverMessage에 담아 줌)
 */
export const GPS_COURSE_ERROR_MESSAGES = {
    // @Min 같은 요청 검사(@Valid) 에러는 서버가 앞에 "Bad request - "를 붙여서 보냄 (StatusResponse)
    // 서비스에서 던진 에러 (COURSE_DISTANCE_MISMATCH 등)는 코드만 와서 아래 키들은 그대로 둠
    'Bad Request - COURSE_DISTANCE_TOO_SHORT': '1km 이상 달려야 코스로 만들 수 있어요.',
    COURSE_DISTANCE_MISMATCH: '기록한 거리를 확인하지 못했어요. 다시 기록해 주세요.', // 서버가 다시 잰 거리와 90~101% 범위를 벗어남
    COURSE_LOCATION_NOT_FOUND: '서울 안에서 달린 코스만 만들 수 있어요.', // 지나간 자치구가 없음
    INVALID_RUN_TIME: '기록 시간이 올바르지 않아요. 다시 기록해 주세요.',
    // ==== 이미지 키 검사 (서버 ImageKeyValidator, 썸네일/사진 공통이라 어느 쪽인지는 구분 안됨) ====
    INVALID_IMAGE_KEY: '이미지를 올리지 못했어요. 다시 시도해 주세요.', // 키 형식이 서버 규칙 ({폴더}/{uuid}.{확장자})과 다름
    IMAGE_NOT_UPLOADED: '이미지를 올리지 못했어요. 다시 시도해 주세요.', // S3에 파일이 실제로 없음
    INVALID_IMAGE_FILE_SIZE: '사진은 5MB 이하만 올릴 수 있어요.',   // 올라간 파일 크기가 0이거나 5MB 초과
    IMAGE_UPLOAD_FAILED: '사진을 올리지 못했어요. 다시 선택해 주세요.', // api/images.js가 S3 업로드 실패 시 붙이는 값
    INVALID_IMAGE_CONTENT_TYPE: 'JPG, PNG 사진만 올릴 수 있어요.',
    IMAGE_FILE_SIZE_EXCEEDED: '사진은 5MB 이하만 올릴 수 있어요.',

    // ==== 기존 코스 완주 기록 API 에러 (러닝 기록 화면 submitCourseRecord에서 사용) ====
    NOT_SAME_COURSE: '기존 코스와 경로가 달라서 완주로 인정되지 않았어요. 새 코스로 공개해 주세요.', // 서버 재판정 탈락 (코스 80% 또는 거리 80% 미달)
    RUN_TOO_SHORT: '1km 이상 달려야 완주 기록을 저장할 수 있어요.',
    COURSE_NOT_FOUND: '삭제되었거나 없는 코스예요. 새 코스로 공개해 주세요.',
}