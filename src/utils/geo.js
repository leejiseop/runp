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
