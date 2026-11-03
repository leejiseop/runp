import {
  BASE_MAP_TIMEOUT_MS,
  THUMBNAIL_COLORS,
  THUMBNAIL_HEIGHT,
  THUMBNAIL_MAX_ZOOM,
  THUMBNAIL_MIN_SPAN_M,
  THUMBNAIL_MIN_ZOOM,
  THUMBNAIL_PADDING,
  THUMBNAIL_WIDTH,
} from '@/constants/thumbnailMap'
import { renderThumbnailBaseMap } from './thumbnailBaseMap'

/**
 * ======== 코스 썸네일 이미지 만들기 ========
 * 실제 위치의 지도(라벨 없음) 위에 경로 선과 출발/도착 점을 그린 JPEG 파일
 * 지도를 못 그리면(파일 없음, 실패, 시간 초과) 회색 바탕에 경로만 그려요 -> 코스 등록은 실패하지 않음
 *
 * [쓰는 곳] CourseConfirmPage.jsx 코스 등록 -> uploadImage(파일, 'course-thumbnail') -> thumbnailKey
 * [같은 계산을 쓰는 곳] components/common/MapThumbnail.jsx (이미지가 없을 때 SVG 로 경로만)
 */

// MapLibre 는 zoom 0 에서 세계 전체를 512px 로 그려요 (줌이 1 오를 때마다 2배)
const WORLD_SIZE_PX = 512
const EARTH_CIRCUMFERENCE_M = 40075016.686

/** 위도/경도 -> 웹 메르카토르 좌표 (0~1, 왼쪽 위가 0) */
export const toWorld = ({ lat, lng }) => {
  const sin = Math.sin((lat * Math.PI) / 180)
  return { x: (lng + 180) / 360, y: 0.5 - Math.log((1 + sin) / (1 - sin)) / (4 * Math.PI) }
}

/** 웹 메르카토르 좌표 -> 위도/경도 */
export const fromWorld = ({ x, y }) => ({
  lat: (Math.atan(Math.sinh(Math.PI * (1 - 2 * y))) * 180) / Math.PI,
  lng: x * 360 - 180,
})

/**
 * 경로가 여백 안에 꽉 차게 들어오는 지도 중심과 확대 수준
 * 중심은 위도 평균이 아니라 메르카토르 좌표의 가운데예요 (지도는 북쪽으로 갈수록 늘어나서 둘이 달라요)
 *
 * @param points  [{ lat, lng }]
 * @returns {{ center: { lat: number, lng: number }, zoom: number }}
 */
export const getThumbnailViewport = (
  points,
  { width = THUMBNAIL_WIDTH, height = THUMBNAIL_HEIGHT, padding = THUMBNAIL_PADDING } = {},
) => {
  const world = points.map(toWorld)
  const xs = world.map((p) => p.x)
  const ys = world.map((p) => p.y)
  const minX = Math.min(...xs)
  const maxX = Math.max(...xs)
  const minY = Math.min(...ys)
  const maxY = Math.max(...ys)
  const center = { x: (minX + maxX) / 2, y: (minY + maxY) / 2 }

  // 아주 짧은 코스가 과하게 확대되지 않게 최소 범위를 둬요 (메르카토르 1 = 그 위도의 지구 둘레)
  const centerLatLng = fromWorld(center)
  const minSpan = THUMBNAIL_MIN_SPAN_M / (EARTH_CIRCUMFERENCE_M * Math.cos((centerLatLng.lat * Math.PI) / 180))
  const spanX = Math.max(maxX - minX, minSpan)
  const spanY = Math.max(maxY - minY, minSpan)

  // 가로·세로 중 더 빡빡한 쪽에 맞춰요
  const scale = Math.min((width - padding * 2) / spanX, (height - padding * 2) / spanY) // 메르카토르 1 = scale px
  const zoom = Math.log2(scale / WORLD_SIZE_PX)

  return {
    center: centerLatLng,
    zoom: Math.min(Math.max(zoom, THUMBNAIL_MIN_ZOOM), THUMBNAIL_MAX_ZOOM),
  }
}

/** 위도/경도 -> 썸네일 안의 { x, y } (MapLibre 가 같은 중심·확대 수준으로 그린 지도와 겹쳐요) */
export const projectToViewport = (points, viewport, { width = THUMBNAIL_WIDTH, height = THUMBNAIL_HEIGHT } = {}) => {
  const scale = WORLD_SIZE_PX * 2 ** viewport.zoom
  const center = toWorld(viewport.center)
  return points.map((point) => {
    const { x, y } = toWorld(point)
    return { x: (x - center.x) * scale + width / 2, y: (y - center.y) * scale + height / 2 }
  })
}

// 점 p 에서 선분 a-b 까지 거리(px)
const distanceToSegment = (p, a, b) => {
  const dx = b.x - a.x
  const dy = b.y - a.y
  const lengthSq = dx * dx + dy * dy
  const t = lengthSq === 0 ? 0 : Math.min(Math.max(((p.x - a.x) * dx + (p.y - a.y) * dy) / lengthSq, 0), 1)
  return Math.hypot(p.x - (a.x + dx * t), p.y - (a.y + dy * t))
}

/**
 * 더글러스-포이커 단순화: 그림에서 tolerance(px)보다 덜 휘는 점을 빼요
 * 화면 좌표로 줄여서, 확대 수준과 상관없이 그림에서 보이는 모양은 그대로예요
 * 출발점/도착점은 항상 남김
 */
export const simplifyPath = (pixels, tolerance = 1) => {
  if (pixels.length < 3) return pixels
  const keep = new Array(pixels.length).fill(false)
  keep[0] = true
  keep[pixels.length - 1] = true

  const ranges = [[0, pixels.length - 1]] // 재귀 대신 구간 목록 (점이 2000개여도 스택이 넘치지 않게)
  while (ranges.length > 0) {
    const [start, end] = ranges.pop()
    let farthest = -1
    let maxDistance = tolerance
    for (let i = start + 1; i < end; i++) {
      const distance = distanceToSegment(pixels[i], pixels[start], pixels[end])
      if (distance > maxDistance) {
        maxDistance = distance
        farthest = i
      }
    }
    if (farthest !== -1) {
      keep[farthest] = true
      ranges.push([start, farthest], [farthest, end])
    }
  }
  return pixels.filter((_, i) => keep[i])
}

/**
 * 출발/도착 점. 순환 코스는 출발점 = 도착점이라 하나로 합쳐요
 * @returns [{ kind: 'start'|'end'|'loop', x, y }] — 그리는 순서 (출발점이 맨 위에 오게 마지막)
 */
export const getRouteMarkers = (pixels, isLoop) => {
  const start = pixels[0]
  const end = pixels[pixels.length - 1]
  if (isLoop) return [{ kind: 'loop', ...start }]
  return [
    { kind: 'end', ...end },
    { kind: 'start', ...start },
  ]
}

/**
 * 바탕 지도 그리기를 기다려요. 실패하거나 timeoutMs 가 지나면 null (지도 없이 경로만 그리면 됨)
 * @param render  (viewport, size, signal) => Promise<그림|null>
 */
export const loadBaseMap = async (render, viewport, size, timeoutMs = BASE_MAP_TIMEOUT_MS) => {
  if (!render) return null
  const controller = new AbortController()
  const timer = setTimeout(() => controller.abort(new Error('BASE_MAP_TIMEOUT')), timeoutMs)
  try {
    const aborted = new Promise((_, reject) => {
      controller.signal.addEventListener('abort', () => reject(controller.signal.reason), { once: true })
    })
    return (await Promise.race([render(viewport, size, controller.signal), aborted])) ?? null
  } catch (error) {
    console.warn('썸네일 지도를 그리지 못해서 경로만 그려요', error)
    return null
  } finally {
    clearTimeout(timer)
    controller.abort() // 늦게 끝난 지도 그리기도 정리되게
  }
}

/**
 * 바탕(지도 또는 회색) -> 경로 선(흰 테두리 + 파랑) -> 출발/도착 점
 * @param ctx      canvas 2d context
 * @param baseMap  지도 그림 (없으면 null -> 회색 바탕)
 */
export const paintThumbnail = (ctx, { baseMap, pixels, markers, width = THUMBNAIL_WIDTH, height = THUMBNAIL_HEIGHT }) => {
  if (baseMap) {
    ctx.drawImage(baseMap, 0, 0, width, height)
  } else {
    ctx.fillStyle = THUMBNAIL_COLORS.fallback
    ctx.fillRect(0, 0, width, height)
  }

  const strokeRoute = (color, lineWidth) => {
    ctx.strokeStyle = color
    ctx.lineWidth = lineWidth
    ctx.lineJoin = 'round'
    ctx.lineCap = 'round'
    ctx.beginPath()
    pixels.forEach(({ x, y }, i) => (i === 0 ? ctx.moveTo(x, y) : ctx.lineTo(x, y)))
    ctx.stroke()
  }
  strokeRoute(THUMBNAIL_COLORS.routeCasing, 11) // 지도 위에서 선이 묻히지 않게 흰 테두리
  strokeRoute(THUMBNAIL_COLORS.route, 6)

  markers.forEach(({ kind, x, y }) => {
    ctx.beginPath()
    ctx.arc(x, y, kind === 'end' ? 8 : 10, 0, Math.PI * 2)
    ctx.fillStyle = kind === 'end' ? THUMBNAIL_COLORS.end : THUMBNAIL_COLORS.route
    ctx.fill()
    ctx.lineWidth = 4
    ctx.strokeStyle = THUMBNAIL_COLORS.routeCasing
    ctx.stroke()
  })
}

/**
 * 코스 썸네일 파일 만들기
 * @param points  경로 [{ lat, lng }] (첫 점 = 출발점, 마지막 점 = 도착점)
 * @param isLoop  순환 코스면 출발/도착 점을 하나로
 * @param renderBaseMap  바탕 지도 그리기 (테스트에서 바꿔 끼우려고 받아요)
 * @returns {Promise<File>} course-thumbnail.jpg
 */
export const createCourseThumbnailFile = async (points, { isLoop = false, renderBaseMap = renderThumbnailBaseMap } = {}) => {
  const size = { width: THUMBNAIL_WIDTH, height: THUMBNAIL_HEIGHT }
  const viewport = getThumbnailViewport(points)
  const pixels = simplifyPath(projectToViewport(points, viewport))
  const markers = getRouteMarkers(pixels, isLoop)
  const baseMap = await loadBaseMap(renderBaseMap, viewport, size)

  const canvas = document.createElement('canvas')
  canvas.width = size.width
  canvas.height = size.height
  paintThumbnail(canvas.getContext('2d'), { baseMap, pixels, markers })

  // 지도 사진이라 PNG 보다 JPEG 가 3~4배 작아요 (목록에서 한 번에 20장씩 불러옴)
  return new Promise((resolve, reject) => {
    canvas.toBlob(
      (blob) => {
        if (!blob) {
          reject(new Error('THUMBNAIL_FAIL'))
          return
        }
        resolve(new File([blob], 'course-thumbnail.jpg', { type: 'image/jpeg' }))
      },
      'image/jpeg',
      0.85,
    )
  })
}
