// 모임 인원 규칙 (방장 포함)
export const MIN_MEETING_MEMBERS = 2
export const MAX_MEETING_MEMBERS = 4

// 모임 대기화면을 다시 불러오는 간격 — 새 참가자를 반영해요 (폴링)
export const WAITING_ROOM_POLL_MS = 5000
// 서버 모집 상태(recruitmentStatus) → 배지
export const RECRUITMENT_BADGES = {
  RECRUITING: { label: '모집중', tone: 'primary' },
  FULL: { label: '마감', tone: 'gray' },
}

// 모임 출발 시간은 5분 단위 (서버도 같은 규칙으로 다시 검사해요)
export const START_TIME_STEP_MINUTES = 5

// 참가확정시간(분): 기본 30분, 5분 단위, 5~30분
export const DEFAULT_CONFIRM_MINUTES = 30
export const CONFIRM_MINUTES_STEP = 5
export const MIN_CONFIRM_MINUTES = 5
export const MAX_CONFIRM_MINUTES = 30

// 매너점수 제한: 기본 100점, 5점 단위 (범위는 constants/user.js 의 MIN/MAX_MANNER_SCORE)
export const DEFAULT_MANNER_LIMIT = 100
export const MANNER_LIMIT_STEP = 5
