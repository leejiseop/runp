import { describe, expect, it, vi } from 'vitest'
import {
  THUMBNAIL_COLORS,
  THUMBNAIL_HEIGHT,
  THUMBNAIL_MAX_ZOOM,
  THUMBNAIL_PADDING,
  THUMBNAIL_WIDTH,
} from '@/constants/thumbnailMap'
import {
  fromWorld,
  getRouteMarkers,
  getThumbnailViewport,
  loadBaseMap,
  paintThumbnail,
  projectToViewport,
  simplifyPath,
  toWorld,
} from './courseThumbnail'

// 여의도 한강공원 근처 편도 코스 (동서로 약 3km, 남북으로 약 1km)
const YEOUIDO = [
  { lat: 37.5262, lng: 126.9175 },
  { lat: 37.5301, lng: 126.9253 },
  { lat: 37.5288, lng: 126.9350 },
  { lat: 37.5235, lng: 126.9432 },
  { lat: 37.5196, lng: 126.9497 },
]

const getBox = (pixels) => ({
  minX: Math.min(...pixels.map((p) => p.x)),
  maxX: Math.max(...pixels.map((p) => p.x)),
  minY: Math.min(...pixels.map((p) => p.y)),
  maxY: Math.max(...pixels.map((p) => p.y)),
})

describe('좌표 -> 줌/중심 계산', () => {
  it('메르카토르 변환을 되돌리면 원래 좌표가 나온다', () => {
    const point = { lat: 37.5665, lng: 126.978 }
    const back = fromWorld(toWorld(point))
    expect(back.lat).toBeCloseTo(point.lat, 9)
    expect(back.lng).toBeCloseTo(point.lng, 9)
  })

  it('경로가 여백 안에 꽉 차게 들어오고, 더 빡빡한 쪽(가로)이 여백에 닿는다', () => {
    const viewport = getThumbnailViewport(YEOUIDO)
    const box = getBox(projectToViewport(YEOUIDO, viewport))

    expect(box.minX).toBeCloseTo(THUMBNAIL_PADDING, 6)
    expect(box.maxX).toBeCloseTo(THUMBNAIL_WIDTH - THUMBNAIL_PADDING, 6)
    expect(box.minY).toBeGreaterThanOrEqual(THUMBNAIL_PADDING - 1e-6)
    expect(box.maxY).toBeLessThanOrEqual(THUMBNAIL_HEIGHT - THUMBNAIL_PADDING + 1e-6)
  })

  it('경로는 그림 가운데에 온다', () => {
    const viewport = getThumbnailViewport(YEOUIDO)
    const box = getBox(projectToViewport(YEOUIDO, viewport))
    expect((box.minX + box.maxX) / 2).toBeCloseTo(THUMBNAIL_WIDTH / 2, 6)
    expect((box.minY + box.maxY) / 2).toBeCloseTo(THUMBNAIL_HEIGHT / 2, 6)
  })

  it('남북으로 긴 경로는 세로가 여백에 닿는다', () => {
    const northSouth = [
      { lat: 37.50, lng: 127.0 },
      { lat: 37.56, lng: 127.002 },
    ]
    const box = getBox(projectToViewport(northSouth, getThumbnailViewport(northSouth)))
    expect(box.minY).toBeCloseTo(THUMBNAIL_PADDING, 6)
    expect(box.maxY).toBeCloseTo(THUMBNAIL_HEIGHT - THUMBNAIL_PADDING, 6)
  })

  it('중심은 위도 평균이 아니라 메르카토르 가운데다 (북쪽이 더 늘어나서 평균보다 조금 북쪽)', () => {
    const points = [
      { lat: 37.40, lng: 127.0 },
      { lat: 37.70, lng: 127.0 },
    ]
    const { center } = getThumbnailViewport(points)
    expect(center.lat).toBeGreaterThan(37.55)
    expect(toWorld(center).y).toBeCloseTo((toWorld(points[0]).y + toWorld(points[1]).y) / 2, 12)
  })

  it('긴 코스일수록 덜 확대한다', () => {
    const short = [
      { lat: 37.52, lng: 126.92 },
      { lat: 37.52, lng: 126.94 },
    ]
    const long = [
      { lat: 37.52, lng: 126.92 },
      { lat: 37.52, lng: 127.02 },
    ]
    expect(getThumbnailViewport(long).zoom).toBeLessThan(getThumbnailViewport(short).zoom)
  })

  it('아주 짧은 경로(점이 거의 한 곳)도 최대 확대 수준을 넘지 않는다', () => {
    const tiny = [
      { lat: 37.5262, lng: 126.9175 },
      { lat: 37.52621, lng: 126.91751 },
    ]
    const viewport = getThumbnailViewport(tiny)
    expect(Number.isFinite(viewport.zoom)).toBe(true)
    expect(viewport.zoom).toBeLessThanOrEqual(THUMBNAIL_MAX_ZOOM)
  })
})

describe('경로 단순화 (더글러스-포이커)', () => {
  it('일직선 위의 점은 빼고 출발점/도착점은 남긴다', () => {
    const line = Array.from({ length: 50 }, (_, i) => ({ x: i * 10, y: 100 }))
    expect(simplifyPath(line)).toEqual([line[0], line[49]])
  })

  it('꺾이는 점은 남긴다', () => {
    const corner = [
      { x: 0, y: 0 },
      { x: 50, y: 0 },
      { x: 100, y: 0 },
      { x: 100, y: 50 },
      { x: 100, y: 100 },
    ]
    expect(simplifyPath(corner)).toEqual([corner[0], corner[2], corner[4]])
  })

  it('점이 2000개여도 처리한다', () => {
    const zigzag = Array.from({ length: 2000 }, (_, i) => ({ x: i, y: i % 2 === 0 ? 0 : 5 }))
    expect(simplifyPath(zigzag)).toHaveLength(2000)
  })
})

describe('출발/도착 점', () => {
  const pixels = [
    { x: 10, y: 10 },
    { x: 50, y: 40 },
    { x: 12, y: 11 },
  ]

  it('순환 코스는 점 하나로 합친다', () => {
    expect(getRouteMarkers(pixels, true)).toEqual([{ kind: 'loop', x: 10, y: 10 }])
  })

  it('편도 코스는 도착점, 출발점 순서로 그린다 (출발점이 위에 오게)', () => {
    expect(getRouteMarkers(pixels, false)).toEqual([
      { kind: 'end', x: 12, y: 11 },
      { kind: 'start', x: 10, y: 10 },
    ])
  })
})

describe('지도 실패 시 폴백', () => {
  const viewport = { center: { lat: 37.52, lng: 126.93 }, zoom: 14 }
  const size = { width: THUMBNAIL_WIDTH, height: THUMBNAIL_HEIGHT }

  it('지도를 그리면 그 그림을 돌려준다', async () => {
    const image = { name: 'map' }
    await expect(loadBaseMap(() => Promise.resolve(image), viewport, size)).resolves.toBe(image)
  })

  it('지도 그리기가 실패하면 null (경로만 그림)', async () => {
    vi.spyOn(console, 'warn').mockImplementation(() => {})
    await expect(loadBaseMap(() => Promise.reject(new Error('tile 404')), viewport, size)).resolves.toBeNull()
  })

  it('시간 안에 못 그리면 null 이고, 그리던 지도에 그만 그리라고 알린다', async () => {
    vi.spyOn(console, 'warn').mockImplementation(() => {})
    let receivedSignal
    const neverEnds = (_viewport, _size, signal) => {
      receivedSignal = signal
      return new Promise(() => {})
    }
    await expect(loadBaseMap(neverEnds, viewport, size, 20)).resolves.toBeNull()
    expect(receivedSignal.aborted).toBe(true)
  })

  it('지도 주소가 없어서 null 을 주면 그대로 null', async () => {
    await expect(loadBaseMap(() => Promise.resolve(null), viewport, size)).resolves.toBeNull()
  })

  // canvas 대신 호출만 기록하는 가짜 ctx
  const createFakeContext = () => {
    const calls = []
    const ctx = new Proxy(
      {},
      {
        get: (target, key) => (key in target ? target[key] : (...args) => calls.push([key, ...args])),
        set: (target, key, value) => {
          calls.push([`set:${String(key)}`, value])
          return true
        },
      },
    )
    return { ctx, calls }
  }
  const pixels = [
    { x: 40, y: 40 },
    { x: 560, y: 320 },
  ]

  it('지도가 없으면 회색 바탕을 칠하고 경로를 그린다', () => {
    const { ctx, calls } = createFakeContext()
    paintThumbnail(ctx, { baseMap: null, pixels, markers: getRouteMarkers(pixels, false) })

    expect(calls).toContainEqual(['set:fillStyle', THUMBNAIL_COLORS.fallback])
    expect(calls).toContainEqual(['fillRect', 0, 0, THUMBNAIL_WIDTH, THUMBNAIL_HEIGHT])
    expect(calls.some(([name]) => name === 'drawImage')).toBe(false)
    expect(calls.filter(([name]) => name === 'stroke').length).toBeGreaterThanOrEqual(2) // 경로 테두리 + 경로
    expect(calls.filter(([name]) => name === 'arc')).toHaveLength(2) // 출발, 도착
  })

  it('지도가 있으면 지도를 깔고 그 위에 경로를 그린다', () => {
    const { ctx, calls } = createFakeContext()
    const baseMap = { name: 'map' }
    paintThumbnail(ctx, { baseMap, pixels, markers: getRouteMarkers(pixels, true) })

    expect(calls[0]).toEqual(['drawImage', baseMap, 0, 0, THUMBNAIL_WIDTH, THUMBNAIL_HEIGHT])
    expect(calls.some(([name]) => name === 'fillRect')).toBe(false)
    expect(calls.filter(([name]) => name === 'arc')).toHaveLength(1) // 순환 코스는 점 하나
  })
})
