import styles from './LiveRouteMap.module.css'

const SIZE = 300
const PADDING = 30
const MIN_SPAN = 0.0005 // 최소 표시 범위(약 50m) — 처음 몇 걸음일 때 과하게 확대되지 않도록

// 위도·경도 좌표들을 SVG 좌표(0~300)로 변환 (간단한 근사 계산)
function toSvgPoints(positions) {
  const lats = positions.map((p) => p.lat)
  const lngs = positions.map((p) => p.lng)
  const minLat = Math.min(...lats)
  const minLng = Math.min(...lngs)
  const span = Math.max(Math.max(...lats) - minLat, Math.max(...lngs) - minLng, MIN_SPAN)
  const scale = (SIZE - PADDING * 2) / span

  return positions.map((p) => ({
    x: PADDING + (p.lng - minLng) * scale,
    y: SIZE - PADDING - (p.lat - minLat) * scale, // 위도는 위로 갈수록 커지므로 뒤집기
  }))
}

/**
 * 이동 경로 표시 (러닝 중 실시간 경로, 그린 코스 미리보기)
 * @param height  지정하지 않으면 화면 높이의 절반 정도
 * TODO: 카카오맵/네이버맵 연동 시 실제 지도 위에 경로를 그리도록 교체
 */
export default function LiveRouteMap({ positions, height }) {
  if (positions.length === 0) {
    return (
      <div className={styles.map} style={{ height }}>
        <p className={styles.waiting}>GPS 신호를 찾는 중이에요…</p>
      </div>
    )
  }

  const points = toSvgPoints(positions)
  const start = points[0]
  const current = points[points.length - 1]

  return (
    <div className={styles.map} style={{ height }}>
      <svg viewBox={`0 0 ${SIZE} ${SIZE}`} aria-label="내 이동 경로">
        <polyline
          points={points.map((p) => `${p.x},${p.y}`).join(' ')}
          fill="none"
          stroke="var(--color-primary)"
          strokeWidth="5"
          strokeLinecap="round"
          strokeLinejoin="round"
        />
        <circle cx={start.x} cy={start.y} r="6" fill="var(--color-danger)" stroke="#fff" strokeWidth="2" />
        <circle cx={current.x} cy={current.y} r="14" className={styles.pulse} />
        <circle cx={current.x} cy={current.y} r="7" fill="var(--color-primary)" stroke="#fff" strokeWidth="3" />
      </svg>
    </div>
  )
}
