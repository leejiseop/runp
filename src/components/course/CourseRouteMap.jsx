import {useEffect, useMemo, useRef, useState} from 'react'
import {getLineOffsetM, getOffsetMarkers, getOffsetPath} from '@/utils/geo'
import loadKakaoMap from '@/utils/loadKakaoMap'
import styles from './CourseRouteMap.module.css'

const STATUS_MESSAGES = {
    loading: '지도를 불러오는 중이에요...',
    noKey: '카카오맵 키가 없어요.',
    error: '지도를 불러오지 못했어요.',
}

const TILE_TIMEOUT_MS = 2000 // 지도를 만들고 이 시간 안에 타일이 다 안 오면 썸네일을 보여줘요 (SDK 받는 시간은 빼요)

/**
 * 코스 상세용 지도: 코스 경로(선)와 출발점을 보여줌
 * - 코스 그리기용 KakaoRouteMap과 같은 방식
 * - 선을 진행 방향 오른쪽으로 밀어 그려서 왕복·유턴 구간이 두 줄로 나란히 보임 (KakaoRouteMap의 offsetLine과 같음, 화면 표시만 바뀌고 경로 좌표는 그대로)
 * - 경로 전체가 하눈에 보이게 지도범위 맞춤
 * - 지도 위에서 마우스 휠·손가락·+/- 버튼으로 확대·축소하고, 끌어서 옮길 수 있음
 * - 출발점만 파란 점 + "출발" 말풍선으로 표시 (코스 선·모집하기 버튼과 같은 색)
 * - 지도를 못 불러오면(키 없음, SDK 로드 실패) 코스 썸네일을 대신 보여줌. 썸네일도 없거나 깨지면 안내 문구
 * - 타일이 2초 안에 다 안 오면 썸네일을 보여주고, 나중에 다 오면 지도로 돌아감 (SDK에 타일 실패 알림이 없어서 시간으로 판단)
 * - @param path [{latitude, longitude}] 코스 상세 API의 path (GPS 순서 그대로)
 * - @param thumbnailUrl 코스 썸네일 주소 (코스 상세 API의 courseThumbnail, 없을 수 있음)
 */

export default function CourseRouteMap({ path, thumbnailUrl }) {
    const containerRef = useRef(null) // 지도를 넣을 div
    const mapRef = useRef(null) // 만들어진 kakao.maps.Map
    const drawnRef = useRef([]) // 지금 지도에 그려진 선·출발점 (다시 그릴 때 지우려고 보관)
    const [status, setStatus] = useState('loading') // loading | ready | noKey | error
    const [isThumbnailBroken, setIsThumbnailBroken] = useState(false) // 썸네일 이미지를 못 불러옴
    const [isTileLate, setIsTileLate] = useState(false) // 타일이 2초 안에 다 안 옴
    const [level, setLevel] = useState(null) // 지도 확대 수준 — 바뀌면 선을 미는 거리를 다시 계산

    // 서버 좌표 { latitude, longitude } -> 화면 좌표 { lat, lng }
    const points = useMemo(() => path.map((point) => ({lat: point.latitude, lng: point.longitude})), [path])

    // 1) 지도 만들기: 처음 한 번 (경로가 바뀌면 다시)
    useEffect(() => {
        let isLeaving = false // 지도를 불러오기 전에 화면을 떠나면 그리지 않음
        let tileTimer = null

        loadKakaoMap()
            .then((kakao) => {
                if (isLeaving || points.length === 0) return
                const positions = points.map((point) => new kakao.maps.LatLng(point.lat, point.lng))

                // 지도 만들기 (확대·축소, 끌어서 옮기기는 카카오맵 기본 동작이라 따로 켤 필요 X)
                const map = new kakao.maps.Map(containerRef.current, {
                    center: positions[0],
                    level: 5,
                })
                mapRef.current = map

                // 타일 감지: 지도를 만든 시점부터 2초. 늦게라도 다 오면 지도로 돌아가요
                tileTimer = setTimeout(() => setIsTileLate(true), TILE_TIMEOUT_MS)
                kakao.maps.event.addListener(map, 'tilesloaded', () => {
                    clearTimeout(tileTimer)
                    setIsTileLate(false)
                })
                // 오른쪽에 + / - 확대·축소 버튼
                map.addControl(new kakao.maps.ZoomControl(), kakao.maps.ControlPosition.RIGHT)

                // 처음에는 경로 전체가 보이게 지도 범위 맞추기
                const bounds = new kakao.maps.LatLngBounds()
                positions.forEach((position) => bounds.extend(position))
                map.setBounds(bounds)

                kakao.maps.event.addListener(map, 'zoom_changed', () => setLevel(map.getLevel()))
                setLevel(map.getLevel()) // 범위를 맞추면서 바뀐 확대 수준으로 처음 선을 그려요
                setStatus('ready')
            })
            .catch((error) => {
                if (!isLeaving) setStatus(error.message === 'NO_KEY' ? 'noKey' : 'error')
            })

        return () => {
            isLeaving = true
            clearTimeout(tileTimer)
        }
    }, [points])

    // 2) 경로·확대 수준이 바뀔 때마다: 이전에 그린 것 지우고 -> 민 선과 출발점 다시 그리기
    useEffect(() => {
        const map = mapRef.current
        if (status !== 'ready' || !map || level === null) return
        const {kakao} = window
        const offsetM = getLineOffsetM(level)

        drawnRef.current.forEach((item) => item.setMap(null))

        // 경로 선 (코스 그리기 화면과 같은 색·굵기, 모집하기 버튼과 같은 파랑)
        const line = new kakao.maps.Polyline({
            map,
            path: getOffsetPath(points, offsetM).map((point) => new kakao.maps.LatLng(point.lat, point.lng)),
            strokeWeight: 5,
            strokeColor: '#2563eb',
            strokeOpacity: 0.9,
        })

        // 출발점도 민 선 위로 옮겨요 (코스를 기록한 원래 출발점)
        const [start] = getOffsetMarkers([points[0]], points, offsetM)
        const startPosition = new kakao.maps.LatLng(start.lat, start.lng)
        // 출발점만 파란 점으로 표시 (코스 선·모집하기 버튼과 같은 색)
        const startDot = new kakao.maps.CustomOverlay({ map, position: startPosition, content: `<div class="${styles.startDot}"></div>` })
        // 출발점 위에 "출발" 말풍선 (yAnchor: 1 -> 말풍선 아래쪽 끝이 출발점에 오고, CSS 로 점 위로 조금 띄움)
        const startLabel = new kakao.maps.CustomOverlay({
            map,
            position: startPosition,
            yAnchor: 1,
            content: `<div class="${styles.startLabel}">출발</div>`,
        })
        drawnRef.current = [line, startDot, startLabel]
    }, [points, level, status])

    const isMapFailed = status === 'noKey' || status === 'error'
    const showThumbnail = (isMapFailed || isTileLate) && thumbnailUrl && !isThumbnailBroken

    return (
        <div className={styles.wrap}>
            <div ref={containerRef} className={styles.map} />
            {showThumbnail && (
                <img src={thumbnailUrl} alt="코스 경로" className={styles.thumbnail} onError={() => setIsThumbnailBroken(true)} />
            )}
            {status !== 'ready' && !showThumbnail && <p className={styles.status}>{STATUS_MESSAGES[status]}</p>}
        </div>
    )
}