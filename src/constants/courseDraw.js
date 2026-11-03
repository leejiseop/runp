import { GPS_COURSE_ERROR_MESSAGES } from './gpsCourse'

// 코스 직접 그리기 규칙 (hooks/useCourseDrawer.js 에서 사용)
export const LOOP_RADIUS_M = 15 // 출발 지점에서 이 거리 안을 터치하면 출발 지점으로 이어서 순환 코스 완성 (지도에 파란 원으로 보여요)
export const START_DOT_TOUCH_PX = 15 // 출발 지점 점을 터치해도 순환 완성 — 점 반지름 12px + 선을 민 거리 3px (지도를 축소하면 점이 원보다 커져서)
export const MAX_DRAW_POINTS = 20 // 찍을 수 있는 지점 개수 상한 (경로 API 호출 횟수 제한). 순환 코스로 출발 지점에 잇는 터치는 개수에 안 세요
export const MAX_SEGMENT_KM = 3 // 구간 하나(지점 → 지점)의 경로가 이보다 길면 터치 취소
export const MIN_DRAW_COURSE_KM = 1 // 코스로 만들 수 있는 최소 거리
export const MAX_DRAW_COURSE_KM = 40 // 코스 총거리 상한 — 넘으면 경로를 더 요청하지 않아요 (서버로 보낼 경로 좌표가 너무 많아지지 않도록)

// 경로 서비스 장애로 직선으로 이었을 때 3초 안내 (key: useCourseDrawer 의 toFallbackNotice)
export const ROUTE_FALLBACK_NOTICES = {
  rateLimit: '경로 요청이 많아 직선으로 연결했어요',
  server: '경로 서버에 문제가 있어 직선으로 연결했어요',
  network: '네트워크가 불안정해 직선으로 연결했어요',
}

// 경로 요청 실패 안내 (key: useCourseDrawer 의 routeError)
export const ROUTE_ERROR_MESSAGES = {
  noRoad: {
    title: '근처에 보행자 도로가 없어요',
    description: '걸어서 갈 수 있는 길 가까이를 다시 터치해 주세요.',
  },
  tooLong: {
    title: '구간이 너무 길어요',
    description: `지점 사이의 경로는 ${MAX_SEGMENT_KM}km 이하여야 해요. 더 가까운 곳에 지점을 찍어 주세요.`,
  },
  maxPoints: {
    title: `지점은 최대 ${MAX_DRAW_POINTS}개까지 찍을 수 있어요`,
    description: '출발 지점을 눌러 순환 코스로 잇거나, 지금 코스로 완료해 주세요. 되돌리기로 지점을 지운 뒤 다시 찍을 수도 있어요.',
  },
  maxDistance: {
    title: `코스는 최대 ${MAX_DRAW_COURSE_KM}km까지 그릴 수 있어요`,
    description: '더 이어서 그릴 수 없어요. 지금 코스로 완료하거나, 되돌리기로 구간을 지운 뒤 다시 그려 주세요.',
  },
  failed: {
    title: '경로를 불러오지 못했어요',
    description: '방금 찍은 지점은 취소했어요. 지점을 다시 찍어 주세요.',
  },
}

// 그리기 코스 등록 실패 안내 (서버 message → 문구). 이미지 관련 문구는 GPS 등록과 같아요
export const DRAW_COURSE_ERROR_MESSAGES = {
  ...GPS_COURSE_ERROR_MESSAGES,
  'Bad Request - COURSE_DISTANCE_TOO_SHORT': `${MIN_DRAW_COURSE_KM}km 이상 그려야 코스로 만들 수 있어요.`,
  COURSE_DISTANCE_MISMATCH: '코스 거리를 확인하지 못했어요. 다시 그려 주세요.',
  COURSE_LOCATION_NOT_FOUND: '서울을 지나는 코스만 만들 수 있어요.',
  INVALID_TAG_CATEGORY: '태그를 확인하지 못했어요. 태그를 다시 골라 주세요.',
  TAG_NOT_FOUND: '없는 태그예요. 태그를 다시 골라 주세요.',
}
