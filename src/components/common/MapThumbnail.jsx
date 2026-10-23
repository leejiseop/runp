import { projectToBox } from '@/utils/geo'
import styles from './MapThumbnail.module.css'

// 실제 지도 API 연동 전까지 쓰는 가짜 지도 썸네일
const WIDTH = 300
const HEIGHT = 160

// points가 없을 때 seed 값에 따라 보여줄 예시 경로
const SAMPLE_ROUTES = [
  { d: 'M30 120 C70 100 90 110 120 85 S180 60 210 75 S250 50 265 30', start: [30, 120], end: [265, 30] },
  { d: 'M40 40 C60 90 100 120 150 110 S230 70 260 120', start: [40, 40], end: [260, 120] },
  { d: 'M50 130 C40 80 90 40 140 50 S200 90 250 40', start: [50, 130], end: [250, 40] },
  { d: 'M30 70 C80 30 120 130 170 100 S240 30 270 80', start: [30, 70], end: [270, 80] },
]

/** points(실제 경로 [{lat, lng}])를 주면 그 경로를, 없으면 예시 경로를 그려요 */
function getRoute(points, seed) {
  if (points?.length >= 2) {
    const box = projectToBox(points, WIDTH, HEIGHT, 24)
    const first = box[0]
    const last = box[box.length - 1]
    return {
      d: box.map((p, i) => `${i === 0 ? 'M' : 'L'}${p.x} ${p.y}`).join(' '),
      start: [first.x, first.y],
      end: [last.x, last.y],
    }
  }
  return SAMPLE_ROUTES[seed % SAMPLE_ROUTES.length]
}

export default function MapThumbnail({ seed = 0, points, height = 120, children }) {
  const route = getRoute(points, seed)
  return (
    <div className={styles.map} style={{ height }}>
      <svg viewBox={`0 0 ${WIDTH} ${HEIGHT}`} preserveAspectRatio="xMidYMid slice" aria-hidden="true">
        <rect width={WIDTH} height={HEIGHT} fill="#e8efe1" />
        <circle cx="230" cy="130" r="45" fill="#d4e6c8" />
        <circle cx="60" cy="20" r="35" fill="#d4e6c8" />
        <path d="M0 60 C80 90 160 20 300 70 L300 92 C160 42 80 112 0 82 Z" fill="#bcdaf0" />
        <g stroke="#fff" strokeWidth="3" fill="none">
          <path d="M0 30 L300 140" />
          <path d="M100 0 L80 160" />
          <path d="M200 0 L230 160" />
          <path d="M0 140 L300 110" />
        </g>
        <path d={route.d} stroke="#fff" strokeWidth="7" fill="none" strokeLinecap="round" strokeLinejoin="round" />
        <path d={route.d} stroke="#2563eb" strokeWidth="4" fill="none" strokeLinecap="round" strokeLinejoin="round" />
        <circle cx={route.start[0]} cy={route.start[1]} r="5" fill="#f04452" stroke="#fff" strokeWidth="2" />
        <circle cx={route.end[0]} cy={route.end[1]} r="5" fill="#2563eb" stroke="#fff" strokeWidth="2" />
      </svg>
      {children && <div className={styles.overlay}>{children}</div>}
    </div>
  )
}
