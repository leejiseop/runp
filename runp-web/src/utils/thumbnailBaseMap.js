// MapLibre 는 작업용 Worker 파일을 자기 파일 옆(./maplibre-gl-worker.mjs)에서 찾는데, 번들하면 그 자리에 없어서
// Vite 가 복사해 준 주소를 직접 알려줘요 (?url = 파일 주소 문자열만 가져옴)
import maplibreWorkerUrl from 'maplibre-gl/dist/maplibre-gl-worker.mjs?url'
import { createThumbnailMapStyle, MAP_TILES_URL } from '@/constants/thumbnailMap'

/**
 * ======== 썸네일 바탕 지도 그리기 (MapLibre) ========
 * 화면 밖에 지도를 하나 띄워서 다 그려지면(idle) 그림만 복사하고 지도는 지워요
 * MapLibre(약 수백 KB)는 코스를 등록할 때만 불러와요 (dynamic import)
 * [쓰는 곳] utils/courseThumbnail.js createCourseThumbnailFile
 */

let pmtilesProtocolAdded = false

/**
 * @param viewport  { center: { lat, lng }, zoom } (utils/courseThumbnail.js getThumbnailViewport)
 * @param size      { width, height } (px)
 * @param signal    시간 초과 등으로 그만 그릴 때 (AbortSignal)
 * @returns {Promise<HTMLCanvasElement|null>} 지도 그림. 지도 주소(VITE_MAP_TILES_URL)가 없으면 null
 */
export const renderThumbnailBaseMap = async (viewport, { width, height }, signal) => {
  if (!MAP_TILES_URL) return null

  // maplibre-gl v6 은 default export 가 없어서 이름으로 꺼내요
  const [{ Map: MapLibreMap, addProtocol, setWorkerUrl }, { Protocol }] = await Promise.all([import('maplibre-gl'), import('pmtiles')])
  if (!pmtilesProtocolAdded) {
    setWorkerUrl(maplibreWorkerUrl)
    addProtocol('pmtiles', new Protocol().tile) // style 의 pmtiles:// 주소를 읽게 해 줌
    pmtilesProtocolAdded = true
  }
  signal?.throwIfAborted()

  // 크기가 0이면 지도가 안 그려져서 display:none 대신 화면 밖으로 보내요
  const container = document.createElement('div')
  Object.assign(container.style, { position: 'fixed', left: '-10000px', top: '0', width: `${width}px`, height: `${height}px` })
  document.body.appendChild(container)

  const map = new MapLibreMap({
    container,
    style: createThumbnailMapStyle(new URL(MAP_TILES_URL, window.location.href).href), // 상대 주소(/map/...)도 받게 절대 주소로
    center: [viewport.center.lng, viewport.center.lat],
    zoom: viewport.zoom,
    interactive: false,
    attributionControl: false, // 출처는 이미지가 아니라 화면(MapAttribution)에 표시해요
    pixelRatio: 1, // 경로 좌표 계산(1px = 1px)과 맞추려고 고정
    fadeDuration: 0,
    canvasContextAttributes: { preserveDrawingBuffer: true }, // 그린 뒤에도 캔버스 내용을 읽을 수 있게
  })

  try {
    await new Promise((resolve, reject) => {
      map.once('idle', resolve) // 보이는 타일을 다 받아서 그린 상태
      map.once('error', (event) => reject(event.error ?? new Error('MAP_RENDER_FAIL')))
      signal?.addEventListener('abort', () => reject(signal.reason), { once: true })
    })
    const copy = document.createElement('canvas')
    copy.width = width
    copy.height = height
    copy.getContext('2d').drawImage(map.getCanvas(), 0, 0, width, height)
    return copy
  } finally {
    map.remove()
    container.remove()
  }
}
