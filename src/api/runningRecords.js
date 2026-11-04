import { RUNNING_RECORD_PAGE_SIZE } from '@/constants/runningRecord'
import client from './client'

// 서버 좌표 { latitude, longitude } → 화면 좌표 { lat, lng }
const toPoint = (coordinate) => (coordinate ? { lat: coordinate.latitude, lng: coordinate.longitude } : null)

/**
 * 모임 러닝 준비 정보 (로그인 필요, 모임 참가자만) — 시작·종료 판정에 쓰는 것과 같은 값이에요
 * 시각은 +09:00 이 붙은 ISO 문자열이에요 (예: "2026-11-01T07:00:00+09:00")
 * @returns {
 *   crewId, courseId,
 *   startAt(약속), startOpensAt(시작 가능, 약속 5분 전), finishDeadlineAt(마감, 약속 + 4시간),
 *   startPoint { lat, lng }, endPoint { lat, lng } (모임 출발지·도착지), allowedRadiusMeters(출발 반경 m), finishRadiusMeters(도착 반경 m),
 *   minSaveDistanceMeters (기록 저장 최소 거리 m = 코스 길이 × 80% 올림 — 서버 배포 전에는 없을 수 있어요),
 *   serverTime (서버 현재 시각 — 화면은 serverTime + 응답 뒤 흐른 시간으로 지금 시각을 계산해요),
 *   myNickname (이 모임에서 내 랜덤 닉네임, 출발 인사 화면용 — 서버 배포 전에는 없을 수 있어요)
 * }
 * 실패: 401(로그인 필요) · 403(참가자 아님·참가 취소) · 404(모임 없음·삭제) · 400(약속 시간·좌표가 없는 모임)
 */
export const getRunReady = async (crewId) => {
  const ready = await client.get(`/api/crews/${crewId}/running-records/ready`)
  return { ...ready, startPoint: toPoint(ready.startPoint), endPoint: toPoint(ready.endPoint) }
}

/**
 * 모임 러닝 완주 판정 범위 (로그인 필요, 모임 참가자만) — 코스 선을 양옆으로 bufferMeters 씩 넓힌 띠
 * 이 띠 안으로 코스를 80% 이상 지나가야 완주로 인정돼요 (서버 판정과 같은 폭). 진행 화면 지도에 반투명하게 그려요
 * @returns { bufferMeters, areas: [{ outer: [{ lat, lng }], holes: [[{ lat, lng }]] }] } — holes: 순환 코스 띠 가운데 빈 곳
 * 실패: 401 · 403(참가자 아님) · 404(모임 없음·삭제, 코스 삭제 COURSE_NOT_FOUND)
 */
export const getCourseArea = async (crewId, signal) => {
  const area = await client.get(`/api/crews/${crewId}/running-records/course-area`, { signal })
  return {
    bufferMeters: area.bufferMeters,
    areas: area.areas.map((item) => ({ outer: item.outer.map(toPoint), holes: item.holes.map((hole) => hole.map(toPoint)) })),
  }
}

/**
 * 모임 러닝 시작 (로그인 필요) — 모임 참가자 개인별로 시작해요
 * 약속 5분 전 ~ 마감(약속 + 4시간) 사이, 모임 출발지 반경(allowedRadiusMeters, 지금 30m) 안에서만 돼요 (서버가 모임에 저장된 출발지로 다시 검사해요)
 * @param body  { latitude, longitude (내 위치), startLatitude, startLongitude (모임 출발지) }
 *              TODO: 백엔드 refactor/#27 머지 후 좌표 필드 제거 — 그 뒤 서버는 startLatitude·startLongitude 를 받아도 무시해요
 *              (지금 dev 백엔드는 아직 필수라 계속 보내요)
 * @returns { runningRecordId, crewId, startedAt, finishDeadlineAt, distanceToStartMeters }
 * 실패: 400(시간·위치 조건, 입력값) · 401(로그인 필요) · 403(참가자 아님) · 404(모임 없음) · 409(안 끝난 러닝 기록 있음)
 *       message 는 화면에 그대로 보여 줄 한국어 문장이에요
 */
export const startRunning = (crewId, body) => client.post(`/api/crews/${crewId}/running-records/start`, body)

// 시작 요청 409 중 "아직 끝나지 않은 러닝 기록이 있음" 에러 코드 (다른 409 와 구분해서 진행 중 기록 안내를 띄워요)
export const RUNNING_IN_PROGRESS = 'RUNNING_IN_PROGRESS'

/**
 * 내 진행 중 러닝 기록 (로그인 필요) — 이 기기에 진행 상태가 없을 때(탭을 닫음 등) 서버에 남은 기록을 찾아요
 * @returns { runningRecordId, crewId(못 찾으면 null), courseId, courseName, startedAt, finishDeadlineAt } | null(없음)
 */
export const getMyActiveRun = async () => (await client.get('/api/members/me/running-records/active')) ?? null

/**
 * 진행 중 러닝 기록 정리(포기) — 기록에 남지 않고, 새로 시작할 수 있어요 (204)
 * 실패: 404 RUNNING_RECORD_NOT_FOUND(이미 정리됨) · 403 NOT_MY_RUNNING_RECORD · 409 RUNNING_ALREADY_FINISHED
 */
export const abandonRun = (runningRecordId) => client.post(`/api/members/me/running-records/${runningRecordId}/abandon`)

/**
 * 모임 러닝 종료 — 마감 이후에 도착한 요청도 받아서 마감 시각으로 저장해요
 * @param body  { latitude, longitude (내 위치), endLatitude, endLongitude (모임 도착지 — TODO: 백엔드 refactor/#27 머지 후 제거),
 *                elapsedSeconds (일시정지 뺀 운동 시간, 정수 초), distanceMeters (일시정지 뺀 거리, 정수 m),
 *                path ([{ latitude, longitude }] 달린 경로, 시간 순서, 2~2000개 필수 — 짧게 끝내도 필수) }
 * @returns { saved, runningRecordId, crewId, startedAt, endedAt, elapsedSeconds, distanceMeters,
 *            averagePaceSeconds (초/km), completionStatus ('COMPLETED' | 'INCOMPLETE'), distanceToEndMeters }
 *          saved=false 면 distanceMeters 가 코스의 80%(minSaveDistanceMeters) 미만이라 저장하지 않은 것
 *          (runningRecordId·averagePaceSeconds·completionStatus 는 null). 마감 자동 종료도 같아요
 *          COMPLETED = 도착지 반경(finishRadiusMeters, 지금 30m) 안에서 종료 + 코스의 80% 이상을 판정 범위(getCourseArea) 안으로 지나감
 *                      (둘 중 하나라도 아니면 INCOMPLETE)
 * 실패: 400(운동 시간이 너무 김, 경로 개수·형식, 이 모임 기록이 아님) · 403(본인 기록 아님) · 404(기록 없음·정리됨) · 409(이미 종료)
 */
export const finishRunning = (crewId, runningRecordId, body) =>
  client.post(`/api/crews/${crewId}/running-records/${runningRecordId}/finish`, body)

/**
 * 내가 달린 코스 (로그인 필요, 최신순, cursor 방식) — runp-api MyRunningRecordController
 * 모임 러닝 · GPS 코스 등록 · 같은 코스 완주 기록이 모두 들어와요. 달리는 중이거나 정리(포기)해서 지운 기록은 빠져요.
 * @param cursor  이전 응답의 nextCursor. 첫 페이지는 생략
 * @returns { runningRecords: [{ runningRecordId, courseId, courseName, courseThumbnail, startedAt,
 *            distanceMeters, elapsedSeconds, averagePaceSeconds, completionStatus }], hasNext, nextCursor, totalCount }
 *          completionStatus: COMPLETED(완주) | INCOMPLETE(완주 불인정)
 *          totalCount: 내가 달린 기록 전체 수 (마이페이지 "내가 달린 코스 N개")
 */
export const getMyRunningRecords = ({ cursor, size = RUNNING_RECORD_PAGE_SIZE } = {}) =>
  client.get('/api/members/me/running-records', { params: { cursor, size } }) // cursor 가 없으면 axios 가 빼고 보내요
