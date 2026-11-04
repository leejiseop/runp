import { Component, useEffect, useRef, useState } from 'react'
import { IconButton } from '@/components/common'
import LiveRouteMap from '@/components/meeting/LiveRouteMap'
import { getDistanceM } from '@/utils/running'
import loadKakaoMap from '@/utils/loadKakaoMap'
import styles from './CrewRunMap.module.css'

const DEFAULT_CENTER = { lat: 37.5665, lng: 126.978 } // 그릴 좌표가 하나도 없을 때 (서울시청)
const FIT_PADDING_PX = 48 // 코스 전체 보기 때 가장자리 여백
const SAME_POINT_M = 5 // 출발·도착이 이만큼 가까우면(순환 코스) 마커 하나로 합쳐요
const SINGLE_POINT_LEVEL = 2 // 그릴 점이 하나뿐일 때(준비 화면: 출발지만) 반경 원이 보이게 더 확대해요
const FOLLOW_LEVEL = 4 // 내 위치 따라가기 확대 단계 — GPS 코스 기록 화면(KakaoRouteMap DEFAULT_LEVEL)과 같아요

const STATUS_MESSAGES = {
  loading: '지도를 불러오는 중이에요…',
}

// 선 색은 tokens.css 변수에서 읽어요 (카카오맵 선은 CSS 클래스를 못 써서 색 문자열이 필요해요)
const readToken = (name) => getComputedStyle(document.documentElement).getPropertyValue(name).trim()

/**
 * 모임 러닝 지도 (카카오맵)
 * - 코스 선: 따라갈 경로 (점선) / 지나온 선: 내가 달린 경로 (실선, 더 굵게) — 색이 아니어도 선 모양으로 구분돼요
 * - 완주 판정 범위(courseArea)가 있으면 코스 주변 띠를 반투명하게 칠하고, 코스 선은 띠 안에 얇게 남겨 방향만 보여줘요
 *   띠는 실제 거리(m)로 계산한 좌표라 확대·축소해도 판정 범위와 어긋나지 않아요
 * - 출발·도착 마커("출발" "도착" 글자), 내 위치("나" 글자)
 * - 출발·도착 반경 원: 반지름을 넘긴 쪽만 그려요 (순환 코스는 원 하나)
 * - follow 가 아니면(준비·결과 화면): 처음 한 번만 코스 전체가 보이게 맞추고, 그 뒤엔 자동으로 따라가지 않아요. [코스 전체 보기]로 다시 맞춰요
 * - follow 면(진행 화면): GPS 코스 기록 화면처럼 내 위치가 바뀔 때마다 지도 가운데로 부드럽게(panTo) 옮겨요
 *   처음 내 위치를 받으면 확대 단계 4로 맞추고, 그 전까지는 코스 전체를 보여줘요
 *   사용자가 지도를 끌거나 확대·축소하거나 [코스 전체 보기]를 누르면 따라가기를 멈추고 [내 위치로]를 보여줘요 (누르면 다시 따라가요)
 *   잠금 중(locked)에는 지도를 움직일 수 없어서 항상 따라가요
 * - 카카오맵 키가 없거나 불러오지 못하면 LiveRouteMap(지나온 경로만)으로 대신 보여줘요 — 러닝 기능에는 영향 없어요
 *
 * @param coursePath       코스 경로 [{ lat, lng }] (코스 상세 API, 실패하면 빈 배열)
 * @param courseArea       완주 판정 범위 [{ outer: [{ lat, lng }], holes: [[{ lat, lng }]] }] | null (없으면 코스 선만)
 * @param startPoint       출발지 { lat, lng } (모임 좌표)
 * @param endPoint         도착지 { lat, lng } (모임 좌표) | null (준비 화면은 도착 마커를 그리지 않아요)
 * @param startRadiusM     출발 반경 원 반지름 (m) | null 이면 안 그려요
 * @param endRadiusM       도착 반경 원 반지름 (m) | null 이면 안 그려요
 * @param pausePoint       일시정지 중 멈춘 지점 { lat, lng } | null — "멈춘 곳" 마커 + 반경 원 (다시 달릴 수 있는 범위)
 * @param pauseRadiusM     멈춘 곳 반경 원 반지름 (m)
 * @param travelled        지나온 경로 [{ lat, lng }] (준비 단계는 빈 배열)
 * @param currentPosition  내 현재 위치 { lat, lng } | null
 * @param locked           true면 지도를 끌거나 확대·축소할 수 없고 [코스 전체 보기]·[내 위치로]도 숨겨요 (화면 잠금 — GPS 기록 화면 지도와 같아요)
 * @param follow           true면 내 위치를 따라가요 (진행 화면). 위치는 오차가 큰 점을 버린 값이라 그대로 따라가요
 */
export default function CrewRunMap(props) {
  // 지도 안에서 예상하지 못한 에러가 나도 러닝 화면 전체가 멈추지 않게, 지도만 지나온 경로 지도로 대신해요
  return (
    <MapErrorBoundary fallback={<FallbackMap travelled={props.travelled} currentPosition={props.currentPosition} />}>
      <KakaoCrewRunMap {...props} />
    </MapErrorBoundary>
  )
}

// 카카오맵을 못 쓸 때 보여 주는 기존 지도 (지나온 경로, 없으면 내 위치 한 점)
function FallbackMap({ travelled, currentPosition }) {
  return <LiveRouteMap positions={travelled.length > 0 ? travelled : currentPosition ? [currentPosition] : []} />
}

class MapErrorBoundary extends Component {
  constructor(props) {
    super(props)
    this.state = { failed: false }
  }

  static getDerivedStateFromError() {
    return { failed: true }
  }

  componentDidCatch(error) {
    console.error('[CrewRunMap] 지도를 그리지 못해 기본 지도로 대신해요.', error)
  }

  render() {
    return this.state.failed ? this.props.fallback : this.props.children
  }
}

function KakaoCrewRunMap({
  coursePath,
  courseArea = null,
  startPoint,
  endPoint,
  startRadiusM = null,
  endRadiusM = null,
  pausePoint = null,
  pauseRadiusM = null,
  travelled,
  currentPosition,
  locked = false,
  follow = false,
}) {
  const containerRef = useRef(null)
  const mapRef = useRef(null)
  const colorsRef = useRef(null)
  const courseDrawnRef = useRef([]) // 코스 선·출발·도착 마커 (다시 그릴 때 지우려고 보관)
  const travelledLineRef = useRef(null)
  const myMarkerRef = useRef(null)
  const fittedRef = useRef('none') // 'none' | 'markers' | 'path' — 코스 경로가 늦게 오면 한 번 더 맞춰요
  const [status, setStatus] = useState('loading') // loading | ready | noKey | error
  // 내 위치 따라가기 (follow 일 때만). 잠금 중에는 사용자가 지도를 못 움직이니 항상 따라가요
  const [userStopped, setUserStopped] = useState(false) // 사용자가 지도를 움직이거나 [코스 전체 보기]를 눌러 따라가기를 멈췄는지
  // 잠기면 멈춘 상태를 풀어요 → 잠금을 풀어도 계속 따라가요 (렌더 중에 이전 값과 비교해 바로 맞춰요)
  const [prevLocked, setPrevLocked] = useState(locked)
  if (locked !== prevLocked) {
    setPrevLocked(locked)
    if (locked) setUserStopped(false)
  }
  const isFollowing = follow && (locked || !userStopped)
  const followStartedRef = useRef(false) // 내 위치로 처음 맞췄는지 (그 뒤로는 panTo 로 부드럽게)
  const programmaticRef = useRef(false) // 코드가 바꾼 확대는 "사용자가 움직임"으로 보지 않아요 (idle 에서 풀어요)
  const onUserMoveRef = useRef(() => {})
  useEffect(() => {
    onUserMoveRef.current = () => {
      if (follow && !locked) setUserStopped(true)
    }
  }, [follow, locked])

  // 코스 전체가 보이게 (코스 선 + 출발·도착)
  const fitCourse = () => {
    const map = mapRef.current
    if (!map) return
    const { kakao } = window
    programmaticRef.current = true
    const points = [...coursePath, startPoint, endPoint].filter(Boolean)
    if (points.length === 0) return
    const bounds = new kakao.maps.LatLngBounds()
    points.forEach((p) => bounds.extend(new kakao.maps.LatLng(p.lat, p.lng)))
    const distinct = points.some((p) => getDistanceM(p, points[0]) > SAME_POINT_M)
    if (distinct) map.setBounds(bounds, FIT_PADDING_PX, FIT_PADDING_PX, FIT_PADDING_PX, FIT_PADDING_PX)
    else {
      map.setCenter(new kakao.maps.LatLng(points[0].lat, points[0].lng))
      map.setLevel(SINGLE_POINT_LEVEL)
    }
  }

  // 1) 처음 한 번: SDK 불러오기 → 지도 만들기
  useEffect(() => {
    let isLeaving = false
    loadKakaoMap()
      .then((kakao) => {
        if (isLeaving) return
        colorsRef.current = {
          course: readToken('--color-navy'),
          travelled: readToken('--color-primary'),
          start: readToken('--color-success'), // 출발 마커와 같은 색
          end: readToken('--color-danger'), // 도착 마커와 같은 색
          pause: readToken('--color-warning-text'), // 멈춘 곳 마커와 같은 색 (도착 원과 구분)
        }
        mapRef.current = new kakao.maps.Map(containerRef.current, {
          center: new kakao.maps.LatLng(DEFAULT_CENTER.lat, DEFAULT_CENTER.lng),
          level: 4, // 숫자가 작을수록 확대
        })
        // 사용자가 끌거나 확대·축소하면 따라가기를 멈춰요 (코드가 바꾼 확대는 programmaticRef 로 거르고, 이동이 끝나면 풀어요)
        const map = mapRef.current
        kakao.maps.event.addListener(map, 'dragstart', () => onUserMoveRef.current())
        kakao.maps.event.addListener(map, 'zoom_start', () => {
          if (!programmaticRef.current) onUserMoveRef.current()
        })
        kakao.maps.event.addListener(map, 'idle', () => {
          programmaticRef.current = false
        })
        setStatus('ready')
      })
      .catch((error) => {
        if (!isLeaving) setStatus(error.message === 'NO_KEY' ? 'noKey' : 'error')
      })
    return () => {
      isLeaving = true
    }
  }, [])

  // 2) 코스 선·출발·도착 마커 그리기 (코스 상세가 늦게 와도 다시 그려요) + 처음 한 번 코스 전체 보기
  useEffect(() => {
    const map = mapRef.current
    if (status !== 'ready' || !map) return
    const { kakao } = window
    courseDrawnRef.current.forEach((item) => item.setMap(null))

    const drawn = []
    const toPath = (points) => points.map((p) => new kakao.maps.LatLng(p.lat, p.lng))
    // 완주 판정 범위: 바깥 테두리 + 구멍(순환 코스 가운데)을 한 다각형으로
    const hasArea = Boolean(courseArea?.length)
    courseArea?.forEach((area) => {
      drawn.push(new kakao.maps.Polygon({
        map,
        path: [toPath(area.outer), ...area.holes.map(toPath)],
        strokeWeight: 1,
        strokeColor: colorsRef.current.course,
        strokeOpacity: 0.35,
        fillColor: colorsRef.current.course,
        fillOpacity: 0.14,
      }))
    })
    if (coursePath.length >= 2) {
      drawn.push(new kakao.maps.Polyline({
        map,
        path: toPath(coursePath),
        strokeWeight: hasArea ? 2 : 6, // 띠가 있으면 방향만 보이게 얇게
        strokeColor: colorsRef.current.course,
        strokeOpacity: hasArea ? 0.6 : 0.45,
        strokeStyle: 'shortdash',
      }))
    }
    const marker = (point, label, className) =>
      new kakao.maps.CustomOverlay({
        map,
        position: new kakao.maps.LatLng(point.lat, point.lng),
        content: `<div class="${styles.pin} ${className}">${label}</div>`,
        yAnchor: 1.2,
        zIndex: 2,
      })
    const isLoop = startPoint && endPoint && getDistanceM(startPoint, endPoint) <= SAME_POINT_M
    if (isLoop) drawn.push(marker(startPoint, '출발·도착', styles.start))
    else {
      if (startPoint) drawn.push(marker(startPoint, '출발', styles.start))
      if (endPoint) drawn.push(marker(endPoint, '도착', styles.end))
    }
    // 반경 원: 이 안에 들어와야 시작·완주로 인정돼요 (판정은 서버와 같은 모임 좌표)
    const circle = (point, radius, color) =>
      new kakao.maps.Circle({
        map,
        center: new kakao.maps.LatLng(point.lat, point.lng),
        radius,
        strokeWeight: 2,
        strokeColor: color,
        strokeOpacity: 0.8,
        fillColor: color,
        fillOpacity: 0.15,
      })
    if (startPoint && startRadiusM) drawn.push(circle(startPoint, startRadiusM, colorsRef.current.start))
    // 순환 코스에 출발 원이 이미 있으면 같은 자리라 도착 원은 그리지 않아요
    if (endPoint && endRadiusM && !(isLoop && startRadiusM)) drawn.push(circle(endPoint, endRadiusM, colorsRef.current.end))
    // 일시정지 중: 멈춘 곳 마커 + 다시 달릴 수 있는 반경 원
    if (pausePoint) {
      drawn.push(marker(pausePoint, '멈춘 곳', styles.pause))
      if (pauseRadiusM) drawn.push(circle(pausePoint, pauseRadiusM, colorsRef.current.pause))
    }
    courseDrawnRef.current = drawn

    const fitTarget = coursePath.length >= 2 ? 'path' : 'markers'
    if (fittedRef.current === 'none' || (fittedRef.current === 'markers' && fitTarget === 'path')) {
      // 내 위치를 따라가기 시작했으면 코스 경로가 늦게 와도 화면을 바꾸지 않아요
      if (!(isFollowing && followStartedRef.current)) fitCourse()
      fittedRef.current = fitTarget
    }
    // fitCourse 는 같은 props 로 매번 새로 만들어져서 의존성에서 빼요 (그릴 내용이 바뀔 때만 다시 실행)
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [status, coursePath, courseArea, startPoint, endPoint, startRadiusM, endRadiusM, pausePoint, pauseRadiusM])

  // 3) 지나온 선 (코스 선 위에 실선으로)
  useEffect(() => {
    const map = mapRef.current
    if (status !== 'ready' || !map) return
    const { kakao } = window
    travelledLineRef.current?.setMap(null)
    travelledLineRef.current = travelled.length >= 2
      ? new kakao.maps.Polyline({
        map,
        path: travelled.map((p) => new kakao.maps.LatLng(p.lat, p.lng)),
        strokeWeight: 7,
        strokeColor: colorsRef.current.travelled,
        strokeOpacity: 0.95,
        strokeStyle: 'solid',
      })
      : null
  }, [status, travelled])

  // 화면 잠금: 손으로 지도를 움직일 수 없게 (선·마커 갱신은 그대로)
  useEffect(() => {
    const map = mapRef.current
    if (status !== 'ready' || !map) return
    map.setDraggable(!locked)
    map.setZoomable(!locked)
  }, [status, locked])

  // 4) 내 위치 ("나" 마커)
  useEffect(() => {
    const map = mapRef.current
    if (status !== 'ready' || !map) return
    const { kakao } = window
    myMarkerRef.current?.setMap(null)
    myMarkerRef.current = currentPosition
      ? new kakao.maps.CustomOverlay({
        map,
        position: new kakao.maps.LatLng(currentPosition.lat, currentPosition.lng),
        content: `<div class="${styles.me}" aria-label="내 위치">나</div>`,
        zIndex: 3,
      })
      : null
  }, [status, currentPosition])

  // 5) 내 위치 따라가기 (진행 화면): 처음에는 확대 단계 4 + 가운데, 그 뒤로는 위치가 바뀔 때마다 panTo (GPS 코스 기록 화면과 같아요)
  useEffect(() => {
    const map = mapRef.current
    if (status !== 'ready' || !map || !isFollowing || !currentPosition) return
    const { kakao } = window
    const center = new kakao.maps.LatLng(currentPosition.lat, currentPosition.lng)
    programmaticRef.current = true
    if (!followStartedRef.current) {
      map.setLevel(FOLLOW_LEVEL)
      map.setCenter(center)
      followStartedRef.current = true
    } else {
      map.panTo(center)
    }
  }, [status, isFollowing, currentPosition])

  // [코스 전체 보기]: 코스 전체를 보여주고 따라가기를 멈춰요
  const showWholeCourse = () => {
    fitCourse()
    if (follow) setUserStopped(true)
  }

  // [내 위치로]: 다시 따라가요 (확대 단계도 처음처럼 4로)
  const followMe = () => {
    followStartedRef.current = false
    setUserStopped(false)
  }

  // 키가 없거나 SDK 를 못 불러오면 지나온 경로만 보이는 기존 지도로 대신해요
  if (status === 'noKey' || status === 'error') {
    return <FallbackMap travelled={travelled} currentPosition={currentPosition} />
  }

  return (
    <div className={styles.wrap}>
      <div ref={containerRef} className={styles.map} />
      {status === 'loading' && <p className={styles.status}>{STATUS_MESSAGES.loading}</p>}
      {/* 지도 오른쪽 위 버튼들 (잠금 중에는 숨겨요) */}
      {status === 'ready' && !locked && (
        <div className={styles.mapButtons}>
          <div className={styles.fitButton}>
            <IconButton icon="route" label="코스 전체 보기" onClick={showWholeCourse} />
          </div>
          {follow && !isFollowing && (
            <div className={styles.fitButton}>
              <IconButton icon="mapPin" label="내 위치로" onClick={followMe} />
            </div>
          )}
        </div>
      )}
    </div>
  )
}
