import { useEffect, useRef, useState } from 'react'
import { getWalkingRoute } from '@/api/courses'
import { LOOP_RADIUS_M, MAX_DRAW_COURSE_KM, MAX_DRAW_POINTS, MAX_SEGMENT_KM, MIN_DRAW_COURSE_KM, ROUTE_FALLBACK_NOTICES, START_DOT_TOUCH_PX } from '@/constants/courseDraw'
import useCourseDraftStore, { getDrawDistanceKm } from '@/stores/useCourseDraftStore'
import { clearCourseDraftBackup, saveCourseDraftBackup } from '@/utils/courseDraftBackup'
import { getDistanceKm, getMetersPerPx } from '@/utils/geo'

/** 경로 요청 에러 → constants/courseDraw.js 의 ROUTE_ERROR_MESSAGES key */
const toRouteError = (error) => {
  if (error?.serverMessage === 'ROUTE_POINT_NOT_FOUND') return 'noRoad'
  return 'failed'
}

/** 경로 서비스 장애면 직선으로 이을 때 보여줄 안내, 아니면(도로 없음·로그인 만료 등) null */
const toFallbackNotice = (error) => {
  if (error?.status === 429) return ROUTE_FALLBACK_NOTICES.rateLimit
  if (error?.status >= 500) return ROUTE_FALLBACK_NOTICES.server
  if (error?.status === 0) return ROUTE_FALLBACK_NOTICES.network // 서버에 닿지 못함·타임아웃
  return null
}

/**
 * 코스 직접 그리기: 지도를 터치할 때마다 보행자 경로를 이어붙여요
 * - 첫 터치: 지점 하나만 찍어요
 * - 다음 터치부터: 마지막 지점 → 터치한 곳의 보행자 경로를 서버(ORS)에서 받아 구간으로 이어붙여요
 * - 출발 지점 15m 안이나 출발 지점 점을 터치하면 출발 지점으로 이어서 순환 코스 완성 (그 뒤로는 되돌리기 전까지 못 찍어요)
 * - 지점은 20개까지: 20개를 찍으면 출발 지점으로 잇는 터치(순환 완성)만 받아요 (경로 API 호출 횟수 제한)
 * - 총거리는 40km까지: 이미 40km면 경로를 요청하지 않고, 받은 구간을 더해 40km를 넘으면 그 구간은 버려요 (둘 다 안내창)
 * - 경로 서비스 장애(호출 한도·서버 오류·네트워크)면 직선으로 잇고 3초 안내를 보여줘요. 구간·총거리 규칙은 똑같이 적용돼요.
 *   근처에 도로가 없을 때와 그 밖의 오류는 터치를 취소하고 안내창을 띄워요
 * - 경로를 받는 동안은 터치·되돌리기·완료를 막아요
 * - 임시저장: 지점을 찍거나 되돌릴 때마다 저장해요 (utils/courseDraftBackup.js). 지점을 다 지우면 임시저장도 지워요
 * 경로는 useCourseDraftStore에 쌓여서 코스 확인 화면에서 그대로 써요.
 */
export default function useCourseDrawer() {
  const anchors = useCourseDraftStore((state) => state.anchors)
  const segments = useCourseDraftStore((state) => state.segments)
  const points = useCourseDraftStore((state) => state.points)
  const isLoop = useCourseDraftStore((state) => state.isLoop)
  const startDraw = useCourseDraftStore((state) => state.startDraw)
  const addSegment = useCourseDraftStore((state) => state.addSegment)
  const undoSegment = useCourseDraftStore((state) => state.undoSegment)

  const [isRouting, setIsRouting] = useState(false)
  const [routeError, setRouteError] = useState(null) // null | ROUTE_ERROR_MESSAGES 의 key
  // 진행 중인 경로 요청 — 더블탭처럼 화면이 다시 그려지기 전에 들어온 터치도 막고, 화면을 벗어나면 취소해요
  const requestRef = useRef(null)
  const [routeNotice, setRouteNotice] = useState(null) // 직선으로 이었을 때 3초 안내 { id, message } — id가 바뀌면 3초를 다시 세요

  useEffect(() => () => requestRef.current?.abort(), [])

  useEffect(() => {
    if (anchors.length === 0) clearCourseDraftBackup()
    else saveCourseDraftBackup({ method: 'draw', points, anchors, segments, isLoop })
  }, [points, anchors, segments, isLoop])

  const addPoint = async (point, level) => {
    if (requestRef.current) return
    const draft = useCourseDraftStore.getState()
    if (draft.isLoop) return
    if (draft.anchors.length === 0) {
      startDraw(point)
      return
    }
    const start = draft.anchors[0]
    const loopTouchM = Math.max(LOOP_RADIUS_M, START_DOT_TOUCH_PX * getMetersPerPx(level))
    const closesLoop = draft.anchors.length >= 2 && getDistanceKm(start, point) * 1000 <= loopTouchM
    if (draft.anchors.length >= MAX_DRAW_POINTS && !closesLoop) {
      setRouteError('maxPoints')
      return
    }
    const drawnKm = getDrawDistanceKm(draft.segments)
    if (drawnKm >= MAX_DRAW_COURSE_KM) {
      setRouteError('maxDistance')
      return
    }

    const request = new AbortController()
    requestRef.current = request
    setIsRouting(true)

    const from = draft.anchors[draft.anchors.length - 1]
    const to = closesLoop ? start : point
    // 구간·총거리 규칙을 통과하면 이어붙여요 → 실제로 이어졌으면 true
    const applyRoute = (route) => {
      if (route.distanceKm > MAX_SEGMENT_KM) setRouteError('tooLong')
      else if (drawnKm + route.distanceKm > MAX_DRAW_COURSE_KM) setRouteError('maxDistance')
      else if (route.distanceKm > 0) { // 길이 0(같은 곳 다시 터치)은 더하지 않아요
        addSegment(route, closesLoop)
        return true
      }
      return false
    }

    try {
      applyRoute(await getWalkingRoute({ from, to }, request.signal))
    } catch (error) {
      if (!request.signal.aborted) {
        const notice = toFallbackNotice(error)
        if (!notice) setRouteError(toRouteError(error))
        else if (applyRoute({ coordinates: [from, to], distanceKm: getDistanceKm(from, to) })) {
          setRouteNotice({ id: Date.now(), message: notice })
        }
      }
    } finally {
      if (!request.signal.aborted) {
        requestRef.current = null
        setIsRouting(false)
      }
    }
  }

  const distanceKm = getDrawDistanceKm(segments)
  const markers = isLoop ? anchors.slice(0, -1) : anchors // 순환이면 마지막 지점은 출발 지점과 겹쳐서 번호를 빼요

  return {
    points,
    markers,
    pointCount: markers.length, // 화면에 보이는 지점 개수 (최대 MAX_DRAW_POINTS)
    anchorCount: anchors.length,
    distanceKm,
    isLoop,
    isRouting,
    isLongEnough: distanceKm >= MIN_DRAW_COURSE_KM, // 코스로 만들 만큼 그렸는지
    routeError,
    clearRouteError: () => setRouteError(null),
    routeNotice,
    clearRouteNotice: () => setRouteNotice(null),
    addPoint,
    undo: undoSegment,
  }
}
