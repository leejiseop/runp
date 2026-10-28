import client from './client'

/**
 * 두 지점 사이의 보행자 경로 (코스 직접 그리기에서 구간 하나씩 요청)
 * 서버가 ORS(OpenRouteService) 키를 들고 대신 호출해줘요 — 프론트에는 ORS 키를 두지 않아요.
 * @param from, to  { lat, lng }
 * @param signal    요청 취소용 (AbortController.signal) — 응답 전에 화면을 벗어나면 취소해요
 * @returns { coordinates: [{ lat, lng }, ...], distanceKm }
 *   coordinates 의 처음·끝은 도로 위로 보정된 출발·도착 지점이에요
 * 실패: 근처에 보행자 도로가 없으면 serverMessage 'ROUTE_POINT_NOT_FOUND', 호출 한도 초과면 status 429
 */
export const getWalkingRoute = ({ from, to }, signal) => client.post('/api/courses/ors', { from, to }, { signal })
