import client from './client'

/**
 * 모임 러닝 시작 (로그인 필요) — 모임 참가자 개인별로 시작해요
 * 약속 5분 전 ~ 마감(약속 + 4시간) 사이, 모임 출발지 50m 안에서만 돼요 (서버가 다시 검사해요)
 * @param body  { latitude, longitude (내 위치), startLatitude, startLongitude (모임 출발지) }
 *              TODO: 모임 좌표를 서버가 직접 읽게 되면 startLatitude·startLongitude 는 빼요
 * @returns { runningRecordId, crewId, startedAt, finishDeadlineAt, distanceToStartMeters }
 * 실패: 400(시간·위치 조건, 입력값) · 401(로그인 필요) · 403(참가자 아님) · 404(모임 없음) · 409(안 끝난 러닝 기록 있음)
 *       message 는 화면에 그대로 보여 줄 한국어 문장이에요
 */
export const startRunning = (crewId, body) => client.post(`/api/crews/${crewId}/running-records/start`, body)

/**
 * 모임 러닝 종료 — 마감 이후에 도착한 요청도 받아서 마감 시각으로 저장해요
 * @param body  { latitude, longitude (내 위치), endLatitude, endLongitude (모임 도착지),
 *                elapsedSeconds (일시정지 뺀 운동 시간, 정수 초), distanceMeters (일시정지 뺀 거리, 정수 m) }
 * @returns { saved, runningRecordId, crewId, startedAt, endedAt, elapsedSeconds, distanceMeters,
 *            averagePaceSeconds (초/km), completionStatus ('COMPLETED' | 'INCOMPLETE'), distanceToEndMeters }
 *          saved=false 면 1km 미만이라 저장하지 않은 것 (runningRecordId·averagePaceSeconds·completionStatus 는 null)
 * 실패: 400(운동 시간이 너무 김, 이 모임 기록이 아님) · 403(본인 기록 아님) · 404(기록 없음·정리됨) · 409(이미 종료)
 */
export const finishRunning = (crewId, runningRecordId, body) =>
  client.post(`/api/crews/${crewId}/running-records/${runningRecordId}/finish`, body)
