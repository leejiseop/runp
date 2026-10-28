import { useRef, useState } from 'react'
import { Button } from '@/components/common'
import { findNearestOnLine, interpolatePoint, projectToBox } from '@/utils/geo'
import styles from './MeetingPointPicker.module.css'

const SIZE = 300 // 그림 크기 (viewBox, 정사각형)
const PADDING = 36
const TAP_TOLERANCE = 28 // 코스 선에서 이만큼(그림 기준) 안을 탭해야 선택돼요

/**
 * 모임 출발지·도착지 고르기 (모임 개설에서 코스 이미지를 탭하면 크게 열려요)
 * - 편도(ONE_WAY): 코스의 출발지·도착지는 그대로, 서로 바꾸기만 할 수 있어요
 * - 순환(LOOP): 코스 선 위를 탭하면 그 위치가 출발지이자 도착지가 돼요
 * TODO: 코스 API·지도 연동 후 실제 지도(카카오맵) 위에서 고르도록 바꿔요. 지금은 경로만 그려요.
 *
 * @param path        코스 경로 [{ lat, lng }]
 * @param courseType  'ONE_WAY' | 'LOOP'
 * @param value       { start: { lat, lng }, end: { lat, lng } }
 * @param onChange    바뀐 { start, end } 를 받아요
 */
export default function MeetingPointPicker({ path, courseType, value, onChange }) {
  const svgRef = useRef(null)
  const [tapMissed, setTapMissed] = useState(false)
  const isLoop = courseType === 'LOOP'

  // 출발지·도착지도 같은 비율로 그리도록 경로와 함께 변환해요 (둘 다 경로 위라 그림 범위는 그대로)
  const projected = projectToBox([...path, value.start, value.end], SIZE, SIZE, PADDING)
  const line = projected.slice(0, path.length)
  const startPos = projected[path.length]
  const endPos = projected[path.length + 1]
  const d = line.map((p, i) => `${i === 0 ? 'M' : 'L'}${p.x} ${p.y}`).join(' ')

  const handleTap = (e) => {
    if (!isLoop) return
    const svg = svgRef.current
    const point = svg.createSVGPoint()
    point.x = e.clientX
    point.y = e.clientY
    const tap = point.matrixTransform(svg.getScreenCTM().inverse())

    const nearest = findNearestOnLine(tap, line)
    if (nearest.distance > TAP_TOLERANCE) {
      setTapMissed(true)
      return
    }
    setTapMissed(false)
    const picked = interpolatePoint(path[nearest.index], path[nearest.index + 1], nearest.t)
    onChange({ start: picked, end: picked })
  }

  return (
    <div className={styles.picker}>
      <svg
        ref={svgRef}
        viewBox={`0 0 ${SIZE} ${SIZE}`}
        className={`${styles.map} ${isLoop ? styles.tappable : ''}`}
        onClick={handleTap}
        role="img"
        aria-label={isLoop ? '코스 경로. 선 위를 탭해 출발지를 고르세요' : '코스 경로와 출발지·도착지'}
      >
        <rect width={SIZE} height={SIZE} className={styles.ground} />
        <path d={d} className={styles.routeOutline} />
        <path d={d} className={styles.route} />

        {isLoop ? (
          <Marker position={startPos} label="출·도" className={styles.startMarker} />
        ) : (
          <>
            <Marker position={endPos} label="도" className={styles.endMarker} />
            <Marker position={startPos} label="출" className={styles.startMarker} />
          </>
        )}
      </svg>

      {isLoop ? (
        <p className={`${styles.guide} ${tapMissed ? styles.warning : ''}`} role={tapMissed ? 'alert' : undefined}>
          {tapMissed
            ? '코스 선 가까이를 탭해 주세요.'
            : '순환 코스예요. 코스 선 위를 탭하면 그 위치가 출발지이자 도착지가 돼요.'}
        </p>
      ) : (
        <>
          <p className={styles.guide}>편도 코스예요. 출발지와 도착지는 그대로이고, 서로 위치만 바꿀 수 있어요.</p>
          <Button variant="outline" fullWidth onClick={() => onChange({ start: value.end, end: value.start })}>
            출발지·도착지 바꾸기
          </Button>
        </>
      )}
    </div>
  )
}

function Marker({ position, label, className }) {
  return (
    <g transform={`translate(${position.x} ${position.y})`} className={className}>
      <circle r="15" />
      <text textAnchor="middle" dominantBaseline="central">
        {label}
      </text>
    </g>
  )
}
