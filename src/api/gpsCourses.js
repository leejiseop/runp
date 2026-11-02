import client from "./client"
// client: 공통 통신 도구
//  - 서버 주소(.env.local의 VITE_API_BASE_URL = http://localhost:8080)를 앞에 붙여 줌
//  - 서버 응답 봉투 { code, message, data }에서 data만 꺼내서 돌려줌
import { refineRunPath, toDrawCoursePath } from "@/utils/gpsCourse"
// refineRunPath: GPS 좌표 정제 -> 2000개 이하 + 서버 형식 { latitude, longitude, time }
// toDrawCoursePath: 그린 경로 -> 서버 형식 { latitude, longitude} (튄 점 제거 없이 2000개 이하로만)

/**
 * 유사 코스 조회: 뛴 경로와 같은 코스가 이미 있는지 서버에 확인
 * 좌표가 많아서(최대 2000개) 조회지만 POST로 보냄
 *
 * [부르는 곳] CourseGpsResultPage.jsx (러닝 기록 화면)의 useEffect - 화면이 열릴 때 1번
 * [가는 곳] 서버 POST /api/gps/courses/similar
 *  -> GpsCourseController.findSimilarCourse -> GpsCourseService.findSimilarCourse -> CourseMatchService가 판정
 * [돌아오는 것] CourseSimilarResponse -> { similarCourse: { courseId, courseName, locationName, distanceM, ... } | null }
 * [쓰이는 곳] 러닝 기록 화면의 기존 코스와 경로 비교 카드 (CourseMatchCard),
 *  courseId는 나중에 완주 기록 API 주소 (/courses/{courseId}/records)에 쓰임
 *
 * @param {Array<{lat: number, lng: number}>} points 기록한 순서대로 찍은 좌표 목록
 * @returns {Promise<{similarCourse: Object|null}>} similarCourse: { courseId, courseName, locationName, distanceM, courseCoverage, runCoverage } 또는 null
 */
export const findSimilarCourse = (points) => client
  .post('/api/gps/courses/similar',
    {
      // 서버 CourseSimilarRequest의 path 칸 <- 정제한 좌표 (2000개 이하, { latitude, longitude, time })
      path: refineRunPath(points),
    })

/**
 * ==== 그리기 코스 유사 코스 조회 ====
 * GPS findSimilarCourse와 같은 서버 API, 보내는 경로만 다름
 *  - GPS: refineRunPath (튄 점 제거 + 20m 간격)
 *  - 그리기: toDrawCoursePath (보행자 도로를 따라온 경로라 튄 점 제거 안함, 등록할 때 보내는 경로와 같게)
 *
 *  [부르는 곳] CourseDrawPage.jsx [그리기 완료] 버튼
 * @param {Array<{lat: number, lng: number}>} points 그린 경로
 * @returns {Promise<{similarCourse: Object|null}>} 같은 코스가 없으면 similarCourse = null (에러 아님)
 */
export const findSimilarDrawCourse = (points) =>
  client.post('/api/gps/courses/similar', { path: toDrawCoursePath(points) })

/**
 * ======== 트랙 등록 ========
 * GPS로 뛴 경로를 새 코스로 등록 (첫 러닝 기록도 서버가 같이 저장)
 *
 * [부르는 곳] CourseConfirmPage.jsx (코스 확인 화면)의 handleSubmit - [코스 생성] 버튼
 *      (러닝 기록 화면에서 "새 코스로 공개" -> 저장하기 -> 이 화면으로 옴)
 * [가는 곳] 서버 POST /api/gps/courses -> GpsCourseController.createGpsCourse -> GpsCourseService.createGpsCourse
 *      -> 거리 재검증(90~101%) -> 자치구 판정 -> 코스 저장 -> 첫 기록 저장(완주수+1) -> 태그 연결
 * [돌아오는 것] CourseCreateResponse -> { courseId, courseName, locationName, distanceM, completionCount, recordId, ... }
 * [쓰이는 곳] 코스 확인 화면의 "코스가 만들어졌어요" 결과 창 (자치구, 완주 수 표시)
 *
 * @param {Object} body CourseCreateRequest와 같은 모양
 *      { courseName, description, photoKey, courseType, distanceM, path, thumbnailKey, startedAt, endedAt, elapsedSec }
 * @returns {Promise<Object>} CourseCreateResponse (client가 data만 꺼내 줌)
 */
export const createGpsCourse = (body) => client.post('/api/gps/courses', body)

/**
 * ======== 기존 코스 완주 기록 ========
 * 유사 코스 조회에서 "같은 코스"를 골랐을 때, 그 코스에 내 완주 기록을 저장
 * 서버가 완주 기록을 저장하려면 이 값들이 필요하니까, 이 값들을 담아서 서버에게 전달해줘 라는 함수
 *
 * [부르는 곳] CourseGpsResultPage.jsx (러닝 기록 화면)의 submitCourseRecord - [저장하기] 버튼
 *    (비교 카드에서 "같은 코스로 완주 기록"을 골랐을 때만)
 * [가는 곳] 서버 POST /api/gps/courses/{courseId}/records -> GpsCourseController.createCourseRecord -> GpsCourseService.createCourseRecord
 *    -> 서버가 완주를 다시 판정(코스 80% 이상 + 거리 80% 이상) -> 기록 저장 -> 코스 완주 수 +1
 * [돌아오는 것] CourseRecordCreateResponse -> { recordId, courseId, distanceM, elapsedSec, avgPaceSec, completionStatus, completionCount }
 * [쓰이는 곳] 러닝 기록 화면의 "완주했어요" 결과 창 (몇 번째 완주인지), 후기 쓰기 버튼(courseId)
 *
 * @param {number} courseId 같은 코스 번호 (유사 코스 조회 응답의 similarCourse.courseId)
 * @param {Object} body CourseRecordCreateRequest와 같은 모양 { path, startedAt, endedAt, elapsedSec }
 * @returns {Promise<Object>} CourseRecordCreateResponse (client가 data만 꺼내 줌)
 */
export const createCourseRecord = (courseId, body) =>
  client.post(`/api/gps/courses/${courseId}/records`, body) // 주소 안에 courseId를 넣으려고 백틱 사용
