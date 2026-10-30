import client from './client'

export const CREW_PAGE_SIZE = 10 // 목록 한 번에 불러오는 개수 (서버 최대 20)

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

/**
 * 모임 목록 (로그인 없이 조회 가능, page 방식)
 * 이미 출발했거나 참가확정시간이 지난 모임은 서버가 빼고 보내요.
 * @param courseId      이 코스의 모임만. 빈 값이면 전체
 * @param locationCode  자치구 코드 (예: "11680"). 빈 값이면 서울 전체
 * @param keyword       코스명 검색어 (2~30자). 빈 값이면 전체
 * @param sort          START_ASC(출발 빠른 순) | START_DESC(출발 늦은 순) | DISTANCE(내 위치에서 가까운 순)
 * @param includeFull   false 면 정원이 찬 모임 제외
 * @param page          0부터 시작
 * @param size          페이지당 개수 (기본 10, 서버 최대 20)
 * @param position      내 위치 { lat, lng }. sort 가 DISTANCE 일 때 필수
 * @returns { crews: [{ crewId, courseId, crewName(= 코스명), courseName, courseThumbnailUrl, locationName,
 *            crewDate("2026-10-25T07:30:00"), mannerLimit, maxParticipants, currentParticipants,
 *            goalPace("05:30" | null), hasBlockedParticipant, recruitmentStatus(RECRUITING | FULL),
 *            distanceMeters(내 위치에서 모임 출발지까지 m, 거리순일 때만 · 아니면 null) }],
 *            page, size, totalElements, hasNext }
 * 실패: 400(검색어·정렬·페이지 값 오류) · 404(코스 없음)
 */
export const getCrews = ({ courseId, locationCode, keyword, sort, includeFull = true, page = 0, size = CREW_PAGE_SIZE, position }) =>
  client.get('/api/crews/crewsList', {
    // 빈 값은 undefined 로 바꿔서 보내지 않아요 (axios 가 undefined 는 빼고 보내요)
    params: {
      courseId: courseId || undefined,
      locationCode: locationCode || undefined,
      keyword: keyword || undefined,
      sort,
      includeFull,
      page,
      size,
      latitude: position?.lat,
      longitude: position?.lng,
    },
  })
