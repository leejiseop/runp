const EARTH_RADIUS_KM = 6371
const toRadian = (degree) => (degree * Math.PI) / 180

/** 두 좌표 { lat, lng } 사이의 거리(km) — 하버사인 공식 */
export const getDistanceKm = (a, b) => {
  const dLat = toRadian(b.lat - a.lat)
  const dLng = toRadian(b.lng - a.lng)
  const h = Math.sin(dLat / 2) ** 2 + Math.cos(toRadian(a.lat)) * Math.cos(toRadian(b.lat)) * Math.sin(dLng / 2) ** 2
  return 2 * EARTH_RADIUS_KM * Math.asin(Math.sqrt(h))
}

/** 좌표 목록을 순서대로 이은 총 거리(km) */
export const getTotalDistanceKm = (points) => {
  let total = 0
  for (let i = 1; i < points.length; i++) {
    total += getDistanceKm(points[i - 1], points[i])
  }
  return total
}

/**
 * 선(boxPoints: [{ x, y }]) 위에서 target({ x, y })과 가장 가까운 지점을 찾아요
 * @returns { index, t, distance } — index 번째 점에서 다음 점 쪽으로 t(0~1)만큼 간 위치, 그 위치까지 거리
 */
export const findNearestOnLine = (target, boxPoints) => {
  let best = { index: 0, t: 0, distance: Infinity }
  for (let i = 0; i < boxPoints.length - 1; i++) {
    const a = boxPoints[i]
    const b = boxPoints[i + 1]
    const dx = b.x - a.x
    const dy = b.y - a.y
    const lengthSq = dx * dx + dy * dy
    const t = lengthSq === 0 ? 0 : Math.min(Math.max(((target.x - a.x) * dx + (target.y - a.y) * dy) / lengthSq, 0), 1)
    const distance = Math.hypot(target.x - (a.x + dx * t), target.y - (a.y + dy * t))
    if (distance < best.distance) best = { index: i, t, distance }
  }
  return best
}

/** 두 좌표 사이를 t(0~1)만큼 간 좌표 */
export const interpolatePoint = (a, b, t) => ({ lat: a.lat + (b.lat - a.lat) * t, lng: a.lng + (b.lng - a.lng) * t })

/** a에서 b로 가는 방향(도) — 북쪽 0, 동쪽 90, 남쪽 180, 서쪽 270 (짧은 거리용 근사) */
const getBearing = (a, b) => {
  const dLng = (b.lng - a.lng) * Math.cos(toRadian(a.lat))
  const dLat = b.lat - a.lat
  return ((Math.atan2(dLng, dLat) * 180) / Math.PI + 360) % 360
}

/**
 * 경로를 따라 intervalM(m)마다 화살표 자리와 방향을 구해요 (첫 화살표는 간격의 절반 지점)
 * @returns [{ lat, lng, angle }] — angle은 그 지점의 진행 방향(도)
 */
export const getRouteArrows = (points, intervalM) => {
  const arrows = []
  let walkedM = 0 // 지금 구간 시작까지 온 거리
  let nextArrowM = intervalM / 2 // 다음 화살표를 놓을 거리
  for (let i = 1; i < points.length; i++) {
    const a = points[i - 1]
    const b = points[i]
    const lengthM = getDistanceKm(a, b) * 1000
    while (lengthM > 0 && nextArrowM <= walkedM + lengthM) {
      arrows.push({ ...interpolatePoint(a, b, (nextArrowM - walkedM) / lengthM), angle: getBearing(a, b) })
      nextArrowM += intervalM
    }
    walkedM += lengthM
  }
  return arrows
}

/**
 * 위도·경도 좌표들을 width×height 그림 안의 { x, y }로 바꿔요 (경로 미리보기용, 간단한 근사)
 * 경로가 그림 가운데에 오도록 맞추고, 위도는 위로 갈수록 커지므로 y는 뒤집어요.
 */
export const projectToBox = (points, width, height, padding = 20) => {
  const lats = points.map((p) => p.lat)
  const lngs = points.map((p) => p.lng)
  const minLat = Math.min(...lats)
  const minLng = Math.min(...lngs)
  const MIN_SPAN = 0.0005 // 최소 표시 범위(약 50m) — 점이 몇 개 없을 때 과하게 확대되지 않도록
  const latSpan = Math.max(Math.max(...lats) - minLat, MIN_SPAN)
  const lngSpan = Math.max(Math.max(...lngs) - minLng, MIN_SPAN)
  const scale = Math.min((width - padding * 2) / lngSpan, (height - padding * 2) / latSpan)
  const offsetX = (width - lngSpan * scale) / 2
  const offsetY = (height - latSpan * scale) / 2

  return points.map((p) => ({
    x: offsetX + (p.lng - minLng) * scale,
    y: height - offsetY - (p.lat - minLat) * scale,
  }))
}
