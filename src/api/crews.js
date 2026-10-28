import client from './client'

/**
 * 모임 개설 (로그인 필요) — 요청자가 방장이자 첫 참가자가 돼요
 * @param body  {
 *   courseId, crewName, crewDate("2026-10-30T06:30:00", 5분 단위·현재 이후),
 *   mannerLimit?(0~200, 생략하면 제한 없음), maxParticipants?(2~4, 기본 4),
 *   goalPace?("05:30"), confirmMinutes?(5분 단위·최소 5, 기본 30),
 *   startPoint: { latitude, longitude }, endPoint: { latitude, longitude }
 * }
 * @returns { crewId, courseId, crewName, crewDate, mannerLimit, maxParticipants, currentParticipants, goalPace, nicknameList }
 * 실패: 400(입력값·규칙 위반, message 에 이유) · 401(로그인 필요) · 404(코스 없음) · 409(같은 코스·같은 출발 시간 모임 3개)
 */
export const createCrew = (body) => client.post('/api/crews', body)
