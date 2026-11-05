import { useRef, useState } from 'react'
import { Button, MapAttribution } from '@/components/common'
import { THUMBNAIL_HEIGHT, THUMBNAIL_WIDTH } from '@/constants/thumbnailMap'
import { getThumbnailViewport, projectToViewport } from '@/utils/courseThumbnail'
import { findNearestOnLine, interpolatePoint, projectToBox } from '@/utils/geo'
import styles from './MeetingPointPicker.module.css'

const SIZE = 300 // 썸네일이 없을 때 그림 크기 (viewBox, 정사각형)
const PADDING = 36
const TAP_TOLERANCE = 28 // 코스 선에서 이만큼(정사각형 그림 기준) 안을 탭해야 선택돼요

// 썸네일 그림은 600 x 360 이라 같은 크기로 보이게 표시·탭 범위를 키워요
const THUMB_TAP_TOLERANCE = TAP_TOLERANCE * (THUMBNAIL_WIDTH / SIZE)
const THUMB_MARKER_SCALE = 1.6

/**
 * 모임 출발지·도착지 고르기 (모임 개설에서 [출발지·도착지 설정]을 누르면 크게 열려요)
 * - 코스 썸네일(지도 + 경로가 그려진 이미지)이 있으면 그 위에 출발지·도착지를 올려요
 *   썸네일을 만들 때와 같은 계산(getThumbnailViewport)으로 위치를 잡아서 이미지 속 경로와 겹쳐요
 *   썸네일이 없거나 못 불러오면 회색 바탕에 경로만 그려요
 * - 편도(ONE_WAY): 코스의 출발지·도착지는 그대로, 서로 바꾸기만 할 수 있어요
 * - 순환(LOOP): 코스 선 위를 탭하면 그 위치가 출발지이자 도착지가 돼요
 *   (썸네일에 그려진 원래 출발 점은 이미지라서 그대로 보여요)
 *
 * @param path          코스 경로 [{ lat, lng }]
 * @param courseType    'ONE_WAY' | 'LOOP'
 * @param thumbnailUrl  (선택) 코스 썸네일 이미지 주소
 * @param value         { start: { lat, lng }, end: { lat, lng } }
 * @param onChange      바뀐 { start, end } 를 받아요
 */
export default function MeetingPointPicker({ path, courseType, thumbnailUrl, value, onChange }) {
  const svgRef = useRef(null)
  const [tapMissed, setTapMissed] = useState(false)
  const [thumbnailFailed, setThumbnailFailed] = useState(false)
  const isLoop = courseType === 'LOOP'
  const useThumbnail = Boolean(thumbnailUrl) && !thumbnailFailed

  // 출발지·도착지도 경로와 같은 계산으로 그림 좌표로 바꿔요 (둘 다 경로 위라 그림 범위는 그대로)
  const points = [...path, value.start, value.end]
  const projected = useThumbnail
    ? projectToViewport(points, getThumbnailViewport(path))
    : projectToBox(points, SIZE, SIZE, PADDING)
  const line = projected.slice(0, path.length)
  const startPos = projected[path.length]
  const endPos = projected[path.length + 1]
  const d = line.map((p, i) => `${i === 0 ? 'M' : 'L'}${p.x} ${p.y}`).join(' ')

  const viewBox = useThumbnail ? `0 0 ${THUMBNAIL_WIDTH} ${THUMBNAIL_HEIGHT}` : `0 0 ${SIZE} ${SIZE}`
  const markerScale = useThumbnail ? THUMB_MARKER_SCALE : 1
  const tapTolerance = useThumbnail ? THUMB_TAP_TOLERANCE : TAP_TOLERANCE

  const handleTap = (e) => {
    if (!isLoop) return
    const svg = svgRef.current
    const point = svg.createSVGPoint()
    point.x = e.clientX
    point.y = e.clientY
    const tap = point.matrixTransform(svg.getScreenCTM().inverse())

    const nearest = findNearestOnLine(tap, line)
    if (nearest.distance > tapTolerance) {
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
        viewBox={viewBox}
        className={`${styles.map} ${useThumbnail ? styles.wide : ''} ${isLoop ? styles.tappable : ''}`}
        onClick={handleTap}
        role="img"
        aria-label={isLoop ? '코스 경로. 선 위를 탭해 출발지를 고르세요' : '코스 경로와 출발지·도착지'}
      >
        {useThumbnail ? (
          // 썸네일에 경로가 이미 그려져 있어서 선은 다시 그리지 않아요
          <image
            href={thumbnailUrl}
            width={THUMBNAIL_WIDTH}
            height={THUMBNAIL_HEIGHT}
            preserveAspectRatio="xMidYMid slice"
            onError={() => setThumbnailFailed(true)}
          />
        ) : (
          <>
            <rect width={SIZE} height={SIZE} className={styles.ground} />
            <path d={d} className={styles.routeOutline} />
            <path d={d} className={styles.route} />
          </>
        )}

        {isLoop ? (
          <Marker position={startPos} scale={markerScale} label="출·도" className={styles.startMarker} />
        ) : (
          <>
            <Marker position={endPos} scale={markerScale} label="도" className={styles.endMarker} />
            <Marker position={startPos} scale={markerScale} label="출" className={styles.startMarker} />
          </>
        )}
      </svg>
      {useThumbnail && <MapAttribution className={styles.attribution} />}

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

function Marker({ position, scale, label, className }) {
  return (
    <g transform={`translate(${position.x} ${position.y}) scale(${scale})`} className={className}>
      <circle r="15" />
      <text textAnchor="middle" dominantBaseline="central">
        {label}
      </text>
    </g>
  )
}
