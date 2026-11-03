import { useEffect, useMemo, useRef, useState } from 'react'
import { getLineOffsetM, getOffsetMarkers, getOffsetPath } from '@/utils/geo'
import loadKakaoMap from '@/utils/loadKakaoMap'
import styles from './KakaoRouteMap.module.css'

const DEFAULT_CENTER = { lat: 37.5665, lng: 126.978 } // 현재 위치를 못 가져오면 서울시청
const DEFAULT_LEVEL = 4 // 숫자가 작을수록 확대
const FOCUS_ANIMATION = { animate: { duration: 500 } } // focusLevel 확대·복귀를 부드럽게
const METERS_PER_LAT = 111320 // 위도 1도의 거리 (말풍선을 원 위쪽 끝에 놓을 때 사용)
const CIRCLE_COLORS = { blue: '#2563eb', green: '#16a34a' } // 카카오맵 도형은 CSS 변수를 못 읽어서 토큰 값(--color-primary, --color-success)을 직접 적어요

const STATUS_MESSAGES = {
  loading: '지도를 불러오는 중이에요…',
  noKey: '카카오맵 키가 없어요. .env.local 파일에 VITE_KAKAO_MAP_KEY를 넣어주세요. (.env.example 참고)',
  error: '지도를 불러오지 못했어요. 카카오 개발자 사이트에 현재 도메인이 등록됐는지 확인해주세요.',
}

/**
 * 카카오맵 위에 경로를 그리는 지도 (코스 직접 그리기, GPS 코스 기록, 코스 확인에서 사용)
 * - points가 바뀌면 지점(번호)과 선을 다시 그려요
 * - 더블탭 확대는 꺼 뒀어요 (지점을 찍다가 지도가 확대되지 않도록)
 * @param markers          (선택) 번호 지점으로 표시할 좌표. 없으면 points의 모든 좌표에 번호를 붙여요
 *                         (직접 그리기: 선은 보행자 경로 전체, 번호는 사용자가 찍은 지점만)
 * @param onMapClick       (선택) 지도를 터치하면 { lat, lng }로 불러요
 * @param currentPosition  (선택) 내 현재 위치 { lat, lng } — 파란 점으로 표시하고 지도 가운데로 따라가요
 * @param offsetLine       (선택) true면 선을 진행 방향 오른쪽으로 밀어 그리고(왕복은 두 줄로 나란히), 번호 지점도 선에 맞춰 옮겨요. 화면 표시만 바뀌고 경로 좌표는 그대로예요
 * @param isLoop           (선택) true면 순환 코스예요 — 출발 지점이 ↻ 모양으로 바뀌고, 위에 말풍선이 잠깐 떠요 (직접 그리기)
 * @param locked           (선택) true면 지도를 끌거나 확대·축소할 수 없어요 (GPS 기록 화면 잠금). 내 위치 따라가기는 그대로
 * @param circle           (선택) 반투명 원 { center: { lat, lng }, radiusM, tone: 'blue' | 'green', message } — message가 있으면 원 위에 말풍선이 계속 떠 있어요
 * @param positionMessage  (선택) 내 현재 위치 위에 계속 띄울 말풍선 문구 (노란 알림)
 * @param guideTarget      (선택) 내 현재 위치에서 이 좌표 { lat, lng }까지 점선을 그려요 (돌아갈 방향 안내)
 * @param focusLevel       (선택) 값이 있으면 이 확대 수준으로 부드럽게 바꾸고, null로 돌아오면 원래 수준으로 되돌려요
 * @param fitRoute         (선택) true면 경로 전체가 보이도록 위치와 확대 수준을 맞춰요 (코스 확인)
 */
export default function KakaoRouteMap({ points, markers = points, onMapClick, currentPosition, offsetLine = false, isLoop = false, locked = false, circle = null, positionMessage, guideTarget = null, focusLevel = null, fitRoute = false }) {
  const containerRef = useRef(null) // 지도를 넣을 div
  const mapRef = useRef(null) // 만들어진 kakao.maps.Map
  const drawnRef = useRef([]) // 지금 지도에 그려진 선·지점 (다시 그릴 때 지우려고 보관)
  const myDotRef = useRef(null) // 현재 위치 점
  const onMapClickRef = useRef(onMapClick) // 지도 클릭 연결은 한 번만 하고, 부를 함수는 항상 최신으로
  const initialEndRef = useRef(points[points.length - 1]) // 처음부터 경로가 있으면(임시저장 복구) 경로 끝을 보여줘요
  const [status, setStatus] = useState('loading') // loading | ready | noKey | error
  const [level, setLevel] = useState(DEFAULT_LEVEL) // 지도 확대 수준 — 바뀌면 선을 미는 거리를 다시 계산해요
  // 말풍선 자리: markers 는 화면이 다시 그려질 때마다 새 배열일 수 있어서, 좌표 값으로 비교해요 (안 그러면 말풍선이 다시 떠요)
  const startLat = markers[0]?.lat
  const startLng = markers[0]?.lng
  // 원도 화면이 다시 그려질 때마다 새 객체일 수 있어서, 값으로 비교해요
  const circleLat = circle?.center.lat
  const circleLng = circle?.center.lng
  const circleRadiusM = circle?.radiusM
  const circleColor = CIRCLE_COLORS[circle?.tone ?? 'blue']
  const circleMessage = circle?.message
  const myLat = currentPosition?.lat
  const myLng = currentPosition?.lng
  const guideLat = guideTarget?.lat
  const guideLng = guideTarget?.lng
  // 화면에 그릴 선·번호 지점 좌표 (offsetLine 이면 확대 수준에 맞춰 민 좌표)
  const offsetM = getLineOffsetM(level)
  const linePoints = useMemo(() => (offsetLine ? getOffsetPath(points, offsetM) : points), [points, offsetLine, offsetM])
  const dotPoints = useMemo(
    () => (offsetLine ? getOffsetMarkers(markers, points, offsetM) : markers),
    [markers, points, offsetLine, offsetM],
  )

  useEffect(() => {
    onMapClickRef.current = onMapClick
  })

  // 1) 처음 한 번: SDK 불러오기 → 지도 만들기 → 클릭 연결 → 현재 위치로 이동
  useEffect(() => {
    let isLeaving = false

    loadKakaoMap()
      .then((kakao) => {
        if (isLeaving) return
        const map = new kakao.maps.Map(containerRef.current, {
          center: new kakao.maps.LatLng(DEFAULT_CENTER.lat, DEFAULT_CENTER.lng),
          level: DEFAULT_LEVEL,
          disableDoubleClickZoom: true,
        })
        mapRef.current = map

        kakao.maps.event.addListener(map, 'click', (event) => {
          onMapClickRef.current?.({ lat: event.latLng.getLat(), lng: event.latLng.getLng() }, map.getLevel())
        })

        kakao.maps.event.addListener(map, 'zoom_changed', () => setLevel(map.getLevel()))

        if (initialEndRef.current) {
          map.setCenter(new kakao.maps.LatLng(initialEndRef.current.lat, initialEndRef.current.lng))
        } else {
          navigator.geolocation?.getCurrentPosition(({ coords }) => {
            map.setCenter(new kakao.maps.LatLng(coords.latitude, coords.longitude))
          })
        }

        setStatus('ready')
      })
      .catch((error) => {
        if (!isLeaving) setStatus(error.message === 'NO_KEY' ? 'noKey' : 'error')
      })

    return () => {
      isLeaving = true
    }
  }, [])

  // 2) points가 바뀔 때마다: 이전에 그린 것 지우고 → 선과 번호 지점 다시 그리기
  useEffect(() => {
    const map = mapRef.current
    if (status !== 'ready' || !map) return
    const { kakao } = window

    drawnRef.current.forEach((item) => item.setMap(null))

    const path = linePoints.map((p) => new kakao.maps.LatLng(p.lat, p.lng))
    const line = new kakao.maps.Polyline({
      map,
      path,
      strokeWeight: 5,
      strokeColor: '#2563eb',
      strokeOpacity: 0.9,
    })
    const dots = dotPoints.map(
      (marker, index) =>
        new kakao.maps.CustomOverlay({
          map,
          position: new kakao.maps.LatLng(marker.lat, marker.lng),
          content: `<div class="${index === 0 ? styles.startDot : styles.dot} ${index === 0 && isLoop ? styles.loopDot : ''}">${index === 0 && isLoop ? '↻' : index + 1}</div>`,
        }),
    )
    drawnRef.current = [line, ...dots]
  }, [linePoints, dotPoints, isLoop, status])

  // 순환 코스가 되면: 출발 지점 위에 말풍선 띄우기 (CSS 애니메이션으로 3초 뒤 사라져요). 되돌리기로 풀리면 지워요
  useEffect(() => {
    const map = mapRef.current
    if (status !== 'ready' || !map || !isLoop || startLat === undefined) return
    const { kakao } = window

    const bubble = new kakao.maps.CustomOverlay({
      map,
      position: new kakao.maps.LatLng(startLat, startLng),
      yAnchor: 1, // 말풍선 아래 끝을 출발 지점에 맞춰요
      zIndex: 2, // 번호 지점보다 위로
      content: `<div class="${styles.loopBubble}">순환 코스예요</div>`,
    })
    return () => bubble.setMap(null)
  }, [isLoop, startLat, startLng, status])

  // 반투명 원 (순환 판정 범위 등). 말풍선은 지도 터치를 가로채지 않아요
  useEffect(() => {
    const map = mapRef.current
    if (status !== 'ready' || !map || circleLat === undefined) return
    const { kakao } = window

    const shape = new kakao.maps.Circle({
      map,
      center: new kakao.maps.LatLng(circleLat, circleLng),
      radius: circleRadiusM,
      strokeWeight: 2,
      strokeColor: circleColor,
      strokeOpacity: 0.8,
      fillColor: circleColor,
      fillOpacity: 0.4,
    })
    const bubble =
      circleMessage &&
      new kakao.maps.CustomOverlay({
        map,
        position: new kakao.maps.LatLng(circleLat + circleRadiusM / METERS_PER_LAT, circleLng),
        yAnchor: 1,
        zIndex: 2,
        content: `<div class="${styles.loopBubble} ${styles.circleBubble}" style="--bubble-color: ${circleColor}">${circleMessage}</div>`,
      })
    return () => {
      shape.setMap(null)
      bubble?.setMap(null)
    }
  }, [circleLat, circleLng, circleRadiusM, circleColor, circleMessage, status])

  // 내 위치 위 말풍선
  useEffect(() => {
    const map = mapRef.current
    if (status !== 'ready' || !map || !positionMessage || myLat === undefined) return
    const { kakao } = window

    const bubble = new kakao.maps.CustomOverlay({
      map,
      position: new kakao.maps.LatLng(myLat, myLng),
      yAnchor: 1,
      zIndex: 2,
      content: `<div class="${styles.loopBubble} ${styles.positionBubble}">${positionMessage}</div>`,
    })
    return () => bubble.setMap(null)
  }, [positionMessage, myLat, myLng, status])

  // 내 위치 → guideTarget 점선
  useEffect(() => {
    const map = mapRef.current
    if (status !== 'ready' || !map || myLat === undefined || guideLat === undefined) return
    const { kakao } = window

    const line = new kakao.maps.Polyline({
      map,
      path: [new kakao.maps.LatLng(myLat, myLng), new kakao.maps.LatLng(guideLat, guideLng)],
      strokeWeight: 3,
      strokeColor: CIRCLE_COLORS.blue,
      strokeOpacity: 0.9,
      strokeStyle: 'shortdash',
    })
    return () => line.setMap(null)
  }, [myLat, myLng, guideLat, guideLng, status])

  // focusLevel: 값이 생기면 부드럽게 확대하고, 없어지면 원래 수준으로 되돌려요
  useEffect(() => {
    const map = mapRef.current
    if (status !== 'ready' || !map || focusLevel === null) return
    const previousLevel = map.getLevel()
    map.setLevel(focusLevel, FOCUS_ANIMATION)
    return () => map.setLevel(previousLevel, FOCUS_ANIMATION)
  }, [focusLevel, status])

  // fitRoute: 경로 전체가 보이도록 맞춰요
  useEffect(() => {
    const map = mapRef.current
    if (status !== 'ready' || !map || !fitRoute || points.length === 0) return
    const { kakao } = window
    const bounds = new kakao.maps.LatLngBounds()
    points.forEach((p) => bounds.extend(new kakao.maps.LatLng(p.lat, p.lng)))
    map.setBounds(bounds)
  }, [fitRoute, points, status])

  // 잠금: 손으로 지도를 움직이지 못하게 (끌기·확대/축소)
  useEffect(() => {
    const map = mapRef.current
    if (status !== 'ready' || !map) return
    map.setDraggable(!locked)
    map.setZoomable(!locked)
  }, [locked, status])

  // 3) 현재 위치나 확대 수준이 바뀔 때마다: 파란 점 옮기고 지도 가운데로 (확대 중에 받은 위치는 이동이 끊길 수 있어서 확대가 끝나면 다시 맞춰요)
  useEffect(() => {
    const map = mapRef.current
    if (status !== 'ready' || !map || !currentPosition) return
    const { kakao } = window
    const position = new kakao.maps.LatLng(currentPosition.lat, currentPosition.lng)

    myDotRef.current?.setMap(null)
    myDotRef.current = new kakao.maps.CustomOverlay({ map, position, content: `<div class="${styles.myDot}"></div>` })
    map.panTo(position)
  }, [currentPosition, level, status])

  return (
    <div className={styles.wrap}>
      <div ref={containerRef} className={styles.map} />
      {status !== 'ready' && <p className={styles.status}>{STATUS_MESSAGES[status]}</p>}
    </div>
  )
}
