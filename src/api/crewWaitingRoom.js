import client from './client'

/**
 * 모임 대기화면 (로그인 필요, 모임 참가자만)
 * 시각은 모두 서울 시간(시간대 표시 없음, 예: "2026-10-24T19:00:00")이에요.
 * @returns {
 *   serverTime,
 *   crew: { crewId, crewName, crewDate, confirmDeadline, mannerLimit, maxParticipants, currentParticipants,
 *           goalPace("06:00" | null), recruitmentStatus(RECRUITING | FULL) },
 *   course: { courseId, courseName, distanceMeters(코스 전체 거리), thumbnailUrl },
 *   participants: [{ nickname, isHost, isMe, isBlocked }]  // 참여한 순서. 닉네임은 모임 안에서 겹치지 않아요
 * }
 * 실패: 401(로그인 필요) · 403 NOT_CREW_PARTICIPANT(참가자가 아님, 나간 경우 포함) · 404 CREW_NOT_FOUND(없거나 삭제된 모임)
 */
export const getCrewWaitingRoom = (crewId) => client.get(`/api/crews/${crewId}/waiting-room`)
