import { useEffect, useRef, useState } from 'react'
import { getRouteArrows } from '@/utils/geo'
import loadKakaoMap from '@/utils/loadKakaoMap'
import styles from './KakaoRouteMap.module.css'

const DEFAULT_CENTER = { lat: 37.5665, lng: 126.978 } // 현재 위치를 못 가져오면 서울시청
const DEFAULT_LEVEL = 4 // 숫자가 작을수록 확대

/** 방향 화살표 간격(m): 지도를 축소할수록 넓혀서 화면에서 비슷한 간격으로 보여요 (기본 확대 수준에서 200m) */
const getArrowIntervalM = (level) => 100 * 2 ** Math.max(level - 3, 0)

const STATUS_MESSAGES = {
  loading: '지도를 불러오는 중이에요…',
  noKey: '카카오맵 키가 없어요. .env.local 파일에 VITE_KAKAO_MAP_KEY를 넣어주세요. (.env.example 참고)',
  error: '지도를 불러오지 못했어요. 카카오 개발자 사이트에 현재 도메인이 등록됐는지 확인해주세요.',
}

/**
 * 카카오맵 위에 경로를 그리는 지도 (코스 직접 그리기, GPS 코스 기록에서 사용)
 * - points가 바뀌면 지점(번호)과 선을 다시 그려요
 * - 더블탭 확대는 꺼 뒀어요 (지점을 찍다가 지도가 확대되지 않도록)
 * @param markers          (선택) 번호 지점으로 표시할 좌표. 없으면 points의 모든 좌표에 번호를 붙여요
 *                         (직접 그리기: 선은 보행자 경로 전체, 번호는 사용자가 찍은 지점만)
 * @param onMapClick       (선택) 지도를 터치하면 { lat, lng }로 불러요
 * @param currentPosition  (선택) 내 현재 위치 { lat, lng } — 파란 점으로 표시하고 지도 가운데로 따라가요
 * @param showArrows       (선택) true면 경로를 따라 방향 화살표를 그려요. 화살표는 진행 방향 오른쪽으로 밀려서, 왕복 구간은 선 양쪽으로 갈라져 보여요
 * @param isLoop           (선택) true면 순환 코스예요 — 출발 지점이 ↻ 모양으로 바뀌고, 위에 말풍선이 잠깐 떠요 (직접 그리기)
 * @param locked           (선택) true면 지도를 끌거나 확대·축소할 수 없어요 (GPS 기록 화면 잠금). 내 위치 따라가기는 그대로
 */
export default function KakaoRouteMap({ points, markers = points, onMapClick, currentPosition, showArrows = false, isLoop = false, locked = false }) {
  const containerRef = useRef(null) // 지도를 넣을 div
  const mapRef = useRef(null) // 만들어진 kakao.maps.Map
  const drawnRef = useRef([]) // 지금 지도에 그려진 선·지점 (다시 그릴 때 지우려고 보관)
  const arrowsRef = useRef([]) // 지금 지도에 그려진 방향 화살표
  const myDotRef = useRef(null) // 현재 위치 점
  const onMapClickRef = useRef(onMapClick) // 지도 클릭 연결은 한 번만 하고, 부를 함수는 항상 최신으로
  const [status, setStatus] = useState('loading') // loading | ready | noKey | error
  const [level, setLevel] = useState(DEFAULT_LEVEL) // 지도 확대 수준 — 바뀌면 화살표 간격을 다시 계산해요
  // 말풍선 자리: markers 는 화면이 다시 그려질 때마다 새 배열일 수 있어서, 좌표 값으로 비교해요 (안 그러면 말풍선이 다시 떠요)
  const startLat = markers[0]?.lat
  const startLng = markers[0]?.lng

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
          onMapClickRef.current?.({ lat: event.latLng.getLat(), lng: event.latLng.getLng() })
        })

        kakao.maps.event.addListener(map, 'zoom_changed', () => setLevel(map.getLevel()))

        navigator.geolocation?.getCurrentPosition(({ coords }) => {
          map.setCenter(new kakao.maps.LatLng(coords.latitude, coords.longitude))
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

  // 2) points가 바뀔 때마다: 이전에 그린 것 지우고 → 선과 번호 지점 다시 그리기
  useEffect(() => {
    const map = mapRef.current
    if (status !== 'ready' || !map) return
    const { kakao } = window

    drawnRef.current.forEach((item) => item.setMap(null))

    const path = points.map((p) => new kakao.maps.LatLng(p.lat, p.lng))
    const line = new kakao.maps.Polyline({
      map,
      path,
      strokeWeight: 5,
      strokeColor: '#2563eb',
      strokeOpacity: 0.9,
    })
    const dots = markers.map(
      (marker, index) =>
        new kakao.maps.CustomOverlay({
          map,
          position: new kakao.maps.LatLng(marker.lat, marker.lng),
          zIndex: 1, // 방향 화살표보다 위로
          content: `<div class="${index === 0 ? styles.startDot : styles.dot}">${index === 0 && isLoop ? '↻' : index + 1}</div>`,
        }),
    )
    drawnRef.current = [line, ...dots]
  }, [points, markers, isLoop, status])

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

  // 경로나 확대 수준이 바뀔 때마다: 방향 화살표 다시 그리기
  useEffect(() => {
    const map = mapRef.current
    if (status !== 'ready' || !map) return
    const { kakao } = window

    arrowsRef.current.forEach((arrow) => arrow.setMap(null))
    const arrows = showArrows ? getRouteArrows(points, getArrowIntervalM(level)) : []
    arrowsRef.current = arrows.map(
      ({ lat, lng, angle }) =>
        new kakao.maps.CustomOverlay({
          map,
          position: new kakao.maps.LatLng(lat, lng),
          // rotate로 진행 방향을 보게 한 뒤 translateX로 진행 방향 오른쪽으로 밀어요
          content: `<svg class="${styles.arrow}" style="transform: rotate(${angle}deg) translateX(12px)" viewBox="0 0 14 14"><path d="M7 1 12 12 7 9 2 12Z" /></svg>`,
        }),
    )
  }, [points, showArrows, level, status])

  // 잠금: 손으로 지도를 움직이지 못하게 (끌기·확대/축소)
  useEffect(() => {
    const map = mapRef.current
    if (status !== 'ready' || !map) return
    map.setDraggable(!locked)
    map.setZoomable(!locked)
  }, [locked, status])

  // 3) 현재 위치가 바뀔 때마다: 파란 점 옮기고 지도 가운데로
  useEffect(() => {
    const map = mapRef.current
    if (status !== 'ready' || !map || !currentPosition) return
    const { kakao } = window
    const position = new kakao.maps.LatLng(currentPosition.lat, currentPosition.lng)

    myDotRef.current?.setMap(null)
    myDotRef.current = new kakao.maps.CustomOverlay({ map, position, content: `<div class="${styles.myDot}"></div>` })
    map.panTo(position)
  }, [currentPosition, status])

  return (
    <div className={styles.wrap}>
      <div ref={containerRef} className={styles.map} />
      {status !== 'ready' && <p className={styles.status}>{STATUS_MESSAGES[status]}</p>}
    </div>
  )
}
