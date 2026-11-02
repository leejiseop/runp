import client from './client'

/**
 * 모임 대기화면 (로그인 필요, 모임 참가자만)
 * 시각은 모두 서울 시간(시간대 표시 없음, 예: "2026-10-24T19:00:00")이에요.
 * @returns {
 *   serverTime,
 *   crew: { crewId, crewName, crewDate, confirmDeadline, confirmMinutes(참가확정시간, 분), mannerLimit, maxParticipants,
 *           currentParticipants, goalPace("06:00" | null), recruitmentStatus(RECRUITING | FULL) },
 *   course: { courseId, courseName, distanceMeters(코스 전체 거리), thumbnailUrl },
 *   participants: [{ nickname, isHost, isMe, isBlocked, mannerScore(0~200, 기록 없으면 100) }]
 *                 // 참여한 순서. 닉네임은 모임 안에서 겹치지 않아요
 * }
 * 실패: 401(로그인 필요) · 403 NOT_CREW_PARTICIPANT(참가자가 아님, 나간 경우 포함) · 404 CREW_NOT_FOUND(없거나 삭제된 모임)
 */
export const getCrewWaitingRoom = (crewId) => client.get(`/api/crews/${crewId}/waiting-room`)

/**
 * 참가확정시간 변경 (로그인 필요, 방장만) — 출발 5분 전까지 바꿀 수 있어요 (참가확정시간이 지났어도 가능)
 * @param confirmMinutes  5분 단위·5~30분
 * @returns 대기화면(getCrewWaitingRoom)과 같은 모양. 바뀐 confirmDeadline 이 반영돼 있어요
 * 실패: 400(값이 규칙에 맞지 않음) · 403 NOT_CREW_PARTICIPANT · 403 NOT_CREW_HOST · 404 CREW_NOT_FOUND
 *   · 409 CREW_ALREADY_STARTED · 409 CONFIRM_CHANGE_CLOSED(출발 5분 전부터) · 401(로그인 필요)
 */
export const changeConfirmMinutes = (crewId, confirmMinutes) =>
  client.patch(`/api/crews/${crewId}/confirm-minutes`, { confirmMinutes })
