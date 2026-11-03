import Icon from '@/components/icons/Icon'
import { THUMBNAIL_COLORS, THUMBNAIL_HEIGHT, THUMBNAIL_WIDTH } from '@/constants/thumbnailMap'
import { getRouteMarkers, getThumbnailViewport, projectToViewport, simplifyPath } from '@/utils/courseThumbnail'
import styles from './MapThumbnail.module.css'

/**
 * 코스 썸네일 이미지가 없거나 못 불러왔을 때 대신 보여주는 그림
 * 실제 지형으로 오해하지 않게 지도는 그리지 않고 회색 바탕에 경로만 그려요
 * 경로(points)가 없으면(목록 API 는 좌표를 안 줌) 경로 아이콘만 보여요
 * @param points  실제 경로 [{ lat, lng }] (선택)
 * @param isLoop  순환 코스면 출발/도착 점을 하나로
 */
export default function MapThumbnail({ points, isLoop = false, height = 120, children }) {
  const hasRoute = points?.length >= 2
  const pixels = hasRoute ? simplifyPath(projectToViewport(points, getThumbnailViewport(points))) : []

  return (
    <div className={styles.map} style={{ height }}>
      {hasRoute ? (
        <svg viewBox={`0 0 ${THUMBNAIL_WIDTH} ${THUMBNAIL_HEIGHT}`} preserveAspectRatio="xMidYMid slice" aria-hidden="true">
          <path
            d={pixels.map(({ x, y }, i) => `${i === 0 ? 'M' : 'L'}${x.toFixed(1)} ${y.toFixed(1)}`).join(' ')}
            stroke={THUMBNAIL_COLORS.route}
            strokeWidth="6"
            fill="none"
            strokeLinecap="round"
            strokeLinejoin="round"
          />
          {getRouteMarkers(pixels, isLoop).map(({ kind, x, y }) => (
            <circle
              key={kind}
              cx={x}
              cy={y}
              r={kind === 'end' ? 8 : 10}
              fill={kind === 'end' ? THUMBNAIL_COLORS.end : THUMBNAIL_COLORS.route}
              stroke={THUMBNAIL_COLORS.routeCasing}
              strokeWidth="4"
            />
          ))}
        </svg>
      ) : (
        <span className={styles.placeholder} aria-hidden="true">
          <Icon name="route" size={28} />
        </span>
      )}
      {children && <div className={styles.overlay}>{children}</div>}
    </div>
  )
}
