import client from './client'

/**
 * 모임 참가 (로그인 필요, 본문 없음) — 성공하면 대기화면으로 이동해요
 * 나갔다가 다시 참가하면 새 랜덤 닉네임을 받고 대기화면 맨 뒤 자리로 들어가요.
 * @returns { crewId, nickname(이 모임에서 받은 랜덤 닉네임), currentParticipants(참가한 뒤 인원), maxParticipants }
 * 실패 (여러 개에 걸리면 이 순서로 먼저 걸린 것):
 *   404 CREW_NOT_FOUND · 409 ALREADY_JOINED · 409 RECRUITMENT_CLOSED(참가 확정 시간 지남) · 409 CREW_FULL
 *   · 403 MANNER_SCORE_TOO_LOW · 409 ALREADY_IN_OTHER_CREW(끝나지 않은 다른 모임에 참가 중. 완주하면 바로, 아니면 약속 + 4시간 뒤에 풀림) · 401(로그인 필요)
 */
export const joinCrew = (crewId) => client.post(`/api/crews/${crewId}/participants`)

/**
 * 모임 나가기 (로그인 필요) — 서버는 204(본문 없음)로 응답해요
 * 방장이 나가면 가장 먼저 들어온 참가자가 방장이 되고, 마지막 남은 사람이 나가면 모임이 삭제돼요 (서버가 처리).
 * 실패: 403 NOT_CREW_PARTICIPANT · 404 CREW_NOT_FOUND · 409 CONFIRM_DEADLINE_PASSED · 409 CREW_ALREADY_STARTED · 401(로그인 필요)
 */
export const leaveCrew = (crewId) => client.delete(`/api/crews/${crewId}/participants/me`)
