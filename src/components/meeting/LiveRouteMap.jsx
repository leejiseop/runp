import { projectToBox } from '@/utils/geo'
import styles from './LiveRouteMap.module.css'

const SIZE = 300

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

  const points = projectToBox(positions, SIZE, SIZE, 30)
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
