// 모임 인원 규칙 (방장 포함)
export const MIN_MEETING_MEMBERS = 1
export const MAX_MEETING_MEMBERS = 4

// 모임 대기화면을 다시 불러오는 간격 — 새 참가자를 반영해요 (폴링)
export const WAITING_ROOM_POLL_MS = 5000
// 서버 모집 상태(recruitmentStatus) → 배지. 정원 참(FULL)·참가확정시간 지남(CLOSED) 모두 "마감"
export const RECRUITMENT_BADGES = {
  RECRUITING: { label: '모집중', tone: 'primary' },
  FULL: { label: '마감', tone: 'gray' },
  CLOSED: { label: '마감', tone: 'gray' },
}

// 모임 참가 실패 문구 (서버 message → 화면 문구). ALREADY_JOINED·ALREADY_IN_OTHER_CREW 는 화면에서 따로 처리해요
export const CREW_JOIN_ERROR_MESSAGES = {
  CREW_NOT_FOUND: '삭제됐거나 없는 모임이에요.',
  RECRUITMENT_CLOSED: '참가 확정 시간이 지나 모집이 끝났어요.',
  CREW_FULL: '아쉽게도 정원이 다 찼어요.',
  MANNER_SCORE_TOO_LOW: '내 매너점수가 이 모임의 참가 기준보다 낮아요.',
}
export const CREW_JOIN_FALLBACK_MESSAGE = '모임에 참가하지 못했어요. 잠시 후 다시 시도해 주세요.'

// 모임 나가기 실패 문구. NOT_CREW_PARTICIPANT·CREW_NOT_FOUND 는 이미 나간 것과 같아서 목록으로 이동해요
export const CREW_LEAVE_ERROR_MESSAGES = {
  CONFIRM_DEADLINE_PASSED: '참가 확정 시간이 지나 모임에서 나갈 수 없어요.',
  CREW_ALREADY_STARTED: '이미 러닝이 시작된 모임이에요.',
}
export const CREW_LEAVE_FALLBACK_MESSAGE = '모임에서 나가지 못했어요. 잠시 후 다시 시도해 주세요.'

// 모임 출발 시간은 5분 단위 (서버도 같은 규칙으로 다시 검사해요)
export const START_TIME_STEP_MINUTES = 5

// 참가확정시간(분): 기본 30분, 5분 단위, 5~30분
export const DEFAULT_CONFIRM_MINUTES = 30
export const CONFIRM_MINUTES_STEP = 5
export const MIN_CONFIRM_MINUTES = 5
export const MAX_CONFIRM_MINUTES = 30

// 방장의 참가확정시간 변경: 출발 이 시간(분) 전부터는 바꿀 수 없어요 (서버도 같은 규칙)
export const CONFIRM_CHANGE_CLOSE_BEFORE_MIN = 5
// 참가확정시간 변경 실패 문구 (서버 message → 화면 문구)
export const CONFIRM_CHANGE_ERROR_MESSAGES = {
  CONFIRM_CHANGE_CLOSED: `출발 ${CONFIRM_CHANGE_CLOSE_BEFORE_MIN}분 전부터는 참가확정시간을 바꿀 수 없어요.`,
  CREW_ALREADY_STARTED: '이미 러닝이 시작된 모임이에요.',
  NOT_CREW_HOST: '방장만 참가확정시간을 바꿀 수 있어요.',
}
export const CONFIRM_CHANGE_FALLBACK_MESSAGE = '참가확정시간을 바꾸지 못했어요. 잠시 후 다시 시도해 주세요.'

// 매너점수 제한: 기본 100점, 5점 단위 (범위는 constants/user.js 의 MIN/MAX_MANNER_SCORE)
export const DEFAULT_MANNER_LIMIT = 100
export const MANNER_LIMIT_STEP = 5
