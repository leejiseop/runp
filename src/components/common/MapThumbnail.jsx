import styles from './MapThumbnail.module.css'

// 실제 지도 API 연동 전까지 쓰는 가짜 지도 썸네일. seed 값에 따라 경로 모양이 달라집니다.
const ROUTES = [
  { d: 'M30 120 C70 100 90 110 120 85 S180 60 210 75 S250 50 265 30', start: [30, 120], end: [265, 30] },
  { d: 'M40 40 C60 90 100 120 150 110 S230 70 260 120', start: [40, 40], end: [260, 120] },
  { d: 'M50 130 C40 80 90 40 140 50 S200 90 250 40', start: [50, 130], end: [250, 40] },
  { d: 'M30 70 C80 30 120 130 170 100 S240 30 270 80', start: [30, 70], end: [270, 80] },
]

export default function MapThumbnail({ seed = 0, height = 120, children }) {
  const route = ROUTES[seed % ROUTES.length]
  return (
    <div className={styles.map} style={{ height }}>
      <svg viewBox="0 0 300 160" preserveAspectRatio="xMidYMid slice" aria-hidden="true">
        <rect width="300" height="160" fill="#e8efe1" />
        <circle cx="230" cy="130" r="45" fill="#d4e6c8" />
        <circle cx="60" cy="20" r="35" fill="#d4e6c8" />
        <path d="M0 60 C80 90 160 20 300 70 L300 92 C160 42 80 112 0 82 Z" fill="#bcdaf0" />
        <g stroke="#fff" strokeWidth="3" fill="none">
          <path d="M0 30 L300 140" />
          <path d="M100 0 L80 160" />
          <path d="M200 0 L230 160" />
          <path d="M0 140 L300 110" />
        </g>
        <path d={route.d} stroke="#fff" strokeWidth="7" fill="none" strokeLinecap="round" />
        <path d={route.d} stroke="#2563eb" strokeWidth="4" fill="none" strokeLinecap="round" />
        <circle cx={route.start[0]} cy={route.start[1]} r="5" fill="#f04452" stroke="#fff" strokeWidth="2" />
        <circle cx={route.end[0]} cy={route.end[1]} r="5" fill="#2563eb" stroke="#fff" strokeWidth="2" />
      </svg>
      {children && <div className={styles.overlay}>{children}</div>}
    </div>
  )
}
