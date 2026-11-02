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

const LINE_OFFSET_PX = 3 // 겹치는 길이 두 줄로 보이도록 선을 진행 방향 오른쪽으로 미는 거리

/** 카카오맵 확대 수준에서 화면 1px의 실제 거리(m) — 근사값 2^(level-3)m */
export const getMetersPerPx = (level) => 2 ** (level - 3)

/** 카카오맵 확대 수준에서 선을 밀 거리(m). 코스 그리기·코스 상세 지도가 같이 써요 */
export const getLineOffsetM = (level) => LINE_OFFSET_PX * getMetersPerPx(level)

/**
 * a → b 구간을 진행 방향 오른쪽으로 offsetM(m) 밀 때 좌표가 변하는 양 { lat, lng }
 * 길이가 0인 구간은 방향이 없어서 null
 */
const getRightShift = (a, b, offsetM) => {
  const lengthM = getDistanceKm(a, b) * 1000
  if (lengthM === 0) return null

  const metersPerLat = (EARTH_RADIUS_KM * 1000 * Math.PI) / 180 // 위도 1도의 거리
  const metersPerLng = metersPerLat * Math.cos(toRadian(a.lat)) // 경도 1도의 거리
  // 진행 방향이 (동, 북)이면 오른쪽은 (북, -동)이에요
  const eastRatio = ((b.lng - a.lng) * metersPerLng) / lengthM
  const northRatio = ((b.lat - a.lat) * metersPerLat) / lengthM
  return { lat: (-eastRatio * offsetM) / metersPerLat, lng: (northRatio * offsetM) / metersPerLng }
}

/**
 * 경로의 각 구간을 진행 방향 오른쪽으로 offsetM(m)만큼 민 좌표 (화면에 그릴 때만 써요)
 * 가는 길과 오는 길이 서로 반대쪽으로 밀려서 나란히 보이고, 유턴 지점은 두 줄이 이어져요
 * @returns [{ lat, lng }] — 구간마다 시작·끝 두 점이라 원래 좌표보다 많아요
 */
export const getOffsetPath = (points, offsetM) => {
  const offsetPath = []
  for (let i = 1; i < points.length; i++) {
    const shift = getRightShift(points[i - 1], points[i], offsetM)
    if (!shift) continue
    offsetPath.push(
      { lat: points[i - 1].lat + shift.lat, lng: points[i - 1].lng + shift.lng },
      { lat: points[i].lat + shift.lat, lng: points[i].lng + shift.lng },
    )
  }
  return offsetPath
}

/**
 * 민 선(getOffsetPath)에 맞춘 지점 위치: 지점 앞뒤 구간이 밀린 방향의 평균만큼 옮겨요
 * 편도는 선 위에 올라가고, 유턴 지점은 앞뒤가 반대로 밀려서 평균 0 → 두 줄의 가운데에 남아요
 * @param markers  경로 순서대로 찍은 지점 [{ lat, lng }] (경로 좌표 중 하나)
 * @returns [{ lat, lng }] — markers 와 같은 순서
 */
export const getOffsetMarkers = (markers, points, offsetM) => {
  let searchFrom = 0 // 같은 곳을 다시 지나가도 앞 지점 다음부터 찾아서 맞는 자리를 골라요
  return markers.map((marker) => {
    const index = points.findIndex((p, i) => i >= searchFrom && p.lat === marker.lat && p.lng === marker.lng)
    if (index === -1) return marker
    searchFrom = index

    const shifts = []
    if (index > 0) shifts.push(getRightShift(points[index - 1], marker, offsetM))
    if (index < points.length - 1) shifts.push(getRightShift(marker, points[index + 1], offsetM))
    const validShifts = shifts.filter(Boolean)
    if (validShifts.length === 0) return marker

    const sum = (key) => validShifts.reduce((total, shift) => total + shift[key], 0)
    return { lat: marker.lat + sum('lat') / validShifts.length, lng: marker.lng + sum('lng') / validShifts.length }
  })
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
