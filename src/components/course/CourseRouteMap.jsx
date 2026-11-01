import {useEffect, useRef, useState} from 'react'
import loadKakaoMap from '@/utils/loadKakaoMap'
import styles from './CourseRouteMap.module.css'

const STATUS_MESSAGES = {
    loading: '지도를 불러오는 중이에요...',
    nokey: '카카오맵 키가 없어요.',
    error: '지도를 불러오지 못했어요.',
}

/**
 * 코스 상세용 지도: 코스 경로(선)와 출발점을 보여줌
 * - 코스 그리기용 KakaoRouteMap과 같은 방식
 * - 경로 전체가 하눈에 보이게 지도범위 맞춤
 * - 지도 위에서 마우스 휠·손가락·+/- 버튼으로 확대·축소하고, 끌어서 옮길 수 있음
 * - 출발점만 파란 점 + "출발" 말풍선으로 표시 (코스 선·모집하기 버튼과 같은 색)
 * - @param path [{latitude, longitude}] 코스 상세 API의 path (GPS 순서 그대로)
 */

export default function CourseRouteMap({ path }) {
    const containerRef = useRef(null) // 지도를 넣을 div
    const [status, setStatus] = useState('loading') // loading | ready | noKey | error

    useEffect(() => {
        let isLeaving = false // 지도를 불러오기 전에 화면을 떠나면 그리지 않음

        loadKakaoMap()
            .then((kakao) => {
                if (isLeaving || path.length === 0) return
                // 서버 좌표 { latitude, longitude } -> 카카오 좌표
                const positions = path.map((point) => new kakao.maps.LatLng(point.latitude, point.longitude))

                // 지도 만들기 (확대·축소, 끌어서 옮기기는 카카오맵 기본 동작이라 따로 켤 필요 X)
                const map = new kakao.maps.Map(containerRef.current, {
                    center: positions[0],
                    level: 5,
                })
                // 오른쪽에 + / - 확대·축소 버튼
                map.addControl(new kakao.maps.ZoomControl(), kakao.maps.ControlPosition.RIGHT)

                // 경로 선 (코스 그리기 화면과 같은 색·굵기, 모집하기 버튼과 같은 파랑)
                new kakao.maps.Polyline({ map, path: positions, strokeWeight: 5, strokeColor: '#2563eb', strokeOpacity: 0.9 })

                // 출발점만 파란 점으로 표시 (코스 선·모집하기 버튼과 같은 색, 코스를 기록한 원래 출발점)
                new kakao.maps.CustomOverlay({ map, position: positions[0], content: `<div class="${styles.startDot}"></div>` })
                // 출발점 위에 "출발" 말풍선 (yAnchor: 1 -> 말풍선 아래쪽 끝이 출발점에 오고, CSS 로 점 위로 조금 띄움)
                new kakao.maps.CustomOverlay({
                    map,
                    position: positions[0],
                    yAnchor: 1,
                    content: `<div class="${styles.startLabel}">출발</div>`,
                })

                // 처음에는 경로 전체가 보이게 지도 범위 맞추기
                const bounds = new kakao.maps.LatLngBounds()
                positions.forEach((position) => bounds.extend(position))
                map.setBounds(bounds)

                setStatus('ready')
            })
            .catch((error) => {
                if (!isLeaving) setStatus(error.message === 'NO_KEY' ? 'noKey' : 'error')
            })

        return () => {
            isLeaving = true
        }
    }, [path])

    return (
        <div className={styles.wrap}>
            <div ref={containerRef} className={styles.map} />
            {status !== 'ready' && <p className={styles.status}>{STATUS_MESSAGES[status]}</p>}
        </div>
    )
}