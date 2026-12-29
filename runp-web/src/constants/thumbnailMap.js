/**
 * ======== 코스 썸네일 지도 설정 ========
 * 코스를 등록할 때 브라우저가 MapLibre로 실제 위치의 지도를 그리고, 그 위에 경로를 그려 이미지로 올려요 (utils/courseThumbnail.js)
 * 지도 데이터: OpenStreetMap 을 Protomaps 가 벡터 타일로 만든 것 중 서울만 잘라낸 PMTiles 파일 하나
 *   - 파일은 S3/CloudFront 에 두고 MapLibre 가 필요한 부분만 Range 요청으로 읽어요 (README 의 "코스 썸네일 지도" 참고)
 *   - 카카오/네이버/구글 지도는 약관상 지도 이미지를 저장할 수 없어서 쓰지 않아요
 */

// PMTiles 파일 주소 (예: https://cdn.도메인/map/seoul-20261102.pmtiles, 로컬은 /map/seoul.pmtiles)
// 비어 있으면 지도 없이 회색 바탕에 경로만 그려요
export const MAP_TILES_URL = import.meta.env.VITE_MAP_TILES_URL || ''

// 썸네일 이미지 크기(px)와 경로 둘레 여백
export const THUMBNAIL_WIDTH = 600
export const THUMBNAIL_HEIGHT = 360
export const THUMBNAIL_PADDING = 40

// 확대 범위: 아주 짧은 코스도 이 범위(m)보다 크게 확대하지 않아요
export const THUMBNAIL_MIN_SPAN_M = 300
export const THUMBNAIL_MIN_ZOOM = 10
export const THUMBNAIL_MAX_ZOOM = 16 // 타일은 15까지 있고 16은 15를 확대해서 그려요

// 지도를 다 그릴 때까지 기다리는 시간. 넘으면 지도 없이 경로만 그려요 (코스 등록은 그대로 진행)
export const BASE_MAP_TIMEOUT_MS = 8000

// 지도·경로 색 (canvas, MapLibre 는 CSS 변수를 못 읽어서 값을 직접 적어요)
export const THUMBNAIL_COLORS = {
  land: '#f4f3ef',
  water: '#cfe5f6', // 하늘색
  park: '#d9edc5', // 연두
  building: '#e8e5df',
  road: '#ffffff',
  roadCasing: '#e1ded7',
  fallback: '#f2f4f6', // 지도를 못 그렸을 때 바탕 (--color-fill)
  route: '#2563eb', // --color-primary
  routeCasing: '#ffffff',
  end: '#191f28', // --color-text
}

// 녹지로 칠할 landuse 종류 (Protomaps basemap v4 의 kind 값)
const GREEN_KINDS = [
  'park', 'forest', 'wood', 'grass', 'garden', 'golf_course', 'nature_reserve', 'national_park', 'protected_area',
  'playground', 'pitch', 'recreation_ground', 'meadow', 'scrub', 'village_green', 'allotments', 'cemetery',
]

const isPolygon = ['match', ['geometry-type'], ['Polygon', 'MultiPolygon'], true, false]
const isLine = ['match', ['geometry-type'], ['LineString', 'MultiLineString'], true, false]

// 도로 굵기: 확대할수록 굵게 (zoom 10 → 16)
const roadWidth = (min, max) => ['interpolate', ['exponential', 1.6], ['zoom'], 10, min, 16, max]

const roadLayers = (id, kinds, min, max) => {
  const filter = ['all', ['in', ['get', 'kind'], ['literal', kinds]], ['!', ['to-boolean', ['get', 'is_tunnel']]]]
  return [
    {
      id: `${id}-casing`,
      type: 'line',
      source: 'basemap',
      'source-layer': 'roads',
      filter,
      layout: { 'line-cap': 'round', 'line-join': 'round' },
      paint: { 'line-color': THUMBNAIL_COLORS.roadCasing, 'line-width': roadWidth(min + 0.5, max + 1.5) },
    },
    {
      id,
      type: 'line',
      source: 'basemap',
      'source-layer': 'roads',
      filter,
      layout: { 'line-cap': 'round', 'line-join': 'round' },
      paint: { 'line-color': THUMBNAIL_COLORS.road, 'line-width': roadWidth(min, max) },
    },
  ]
}

/**
 * 라벨 없는 썸네일 지도 스타일 (MapLibre style JSON)
 * 땅·물·녹지·건물·도로만 그리고 글자(symbol) 레이어는 넣지 않아서 glyphs, sprite 도 없어요
 * @param tilesUrl PMTiles 파일의 절대 주소
 */
export const createThumbnailMapStyle = (tilesUrl) => ({
  version: 8,
  sources: {
    basemap: { type: 'vector', url: `pmtiles://${tilesUrl}`, attribution: '© OpenStreetMap' },
  },
  layers: [
    // 바다는 땅(earth)이 없는 곳이라 바탕을 물 색으로 둬요
    { id: 'background', type: 'background', paint: { 'background-color': THUMBNAIL_COLORS.water } },
    { id: 'earth', type: 'fill', source: 'basemap', 'source-layer': 'earth', paint: { 'fill-color': THUMBNAIL_COLORS.land } },
    {
      id: 'park',
      type: 'fill',
      source: 'basemap',
      'source-layer': 'landuse',
      filter: ['in', ['get', 'kind'], ['literal', GREEN_KINDS]],
      paint: { 'fill-color': THUMBNAIL_COLORS.park },
    },
    { id: 'water', type: 'fill', source: 'basemap', 'source-layer': 'water', filter: isPolygon, paint: { 'fill-color': THUMBNAIL_COLORS.water } },
    {
      id: 'waterway',
      type: 'line',
      source: 'basemap',
      'source-layer': 'water',
      filter: isLine,
      paint: { 'line-color': THUMBNAIL_COLORS.water, 'line-width': roadWidth(0.5, 3) },
    },
    {
      id: 'buildings',
      type: 'fill',
      source: 'basemap',
      'source-layer': 'buildings',
      minzoom: 14,
      paint: { 'fill-color': THUMBNAIL_COLORS.building },
    },
    ...roadLayers('roads-path', ['path'], 0.3, 1.5),
    ...roadLayers('roads-minor', ['minor_road', 'other'], 0.4, 4),
    ...roadLayers('roads-major', ['major_road', 'highway'], 0.8, 7),
  ],
})
