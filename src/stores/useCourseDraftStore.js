import { create } from 'zustand'

/** 구간들의 좌표를 하나의 경로로 합쳐요. 구간이 맞닿는 지점은 앞 구간의 끝과 같아서 한 번만 넣어요 */
const mergeSegments = (segments) => {
  const merged = []
  segments.forEach(({ coordinates }) => {
    const last = merged[merged.length - 1]
    const [first] = coordinates
    const isJoint = last && last.lat === first.lat && last.lng === first.lng
    merged.push(...(isJoint ? coordinates.slice(1) : coordinates))
  })
  return merged
}

/** 직접 그린 코스의 총 거리(km) — 구간별 경로 거리(서버 응답)의 합 */
export const getDrawDistanceKm = (segments) => segments.reduce((sum, segment) => sum + segment.distanceKm, 0)

/**
 * 만들고 있는 코스의 경로 (그리기·GPS 기록 → 러닝 기록·코스 확인 화면이 같이 사용)
 * points: [{ lat, lng }, ...] — 최종 경로. 다른 화면은 이것만 읽어요
 * elapsedSec: GPS로 기록한 경우 걸린 시간(초) — 러닝 기록 화면에서 사용
 *
 * 직접 그리기 전용 (points는 segments를 합쳐서 자동으로 채워요)
 * anchors: 사용자가 찍은 지점 (도로 위로 보정된 좌표) — 지도의 번호 지점
 * segments: 지점 사이 보행자 경로 [{ coordinates: [{ lat, lng }], distanceKm }]
 * isLoop: 출발 지점으로 돌아와 순환 코스가 됐는지 (되면 더 찍을 수 없어요)
 *   GPS 기록도 같은 값을 써요 — 기록 중 출발점 15m 이내로 돌아오면 true (useGpsCourseRecorder), 등록 시 courseType 으로 보내요
 */
const useCourseDraftStore = create((set) => ({
  points: [],
  elapsedSec: 0,
  anchors: [],
  segments: [],
  isLoop: false,

  // GPS 기록: 지점을 그대로 경로에 추가
  addPoint: (point) => set((state) => ({ points: [...state.points, point] })),
  setElapsedSec: (elapsedSec) => set({ elapsedSec }),
  // GPS 기록: 출발점 보정 — 기록 직후 더 정확한 위치가 오면 첫 지점을 그 위치로 바꿔요
  replaceFirstPoint: (point) => set((state) => ({ points: [point, ...state.points.slice(1)] })),
  setIsLoop: (isLoop) => set({ isLoop }),

  // 직접 그리기: 첫 지점
  startDraw: (point) => set({ anchors: [point], segments: [], isLoop: false, points: [point] }),

  // 직접 그리기: 마지막 지점 → 새 지점 경로를 이어붙이고, 새 지점은 경로의 실제 도착 지점으로
  // 첫 구간이면 첫 지점도 경로의 실제 출발 지점으로 바꿔요
  addSegment: (segment, closesLoop) =>
    set((state) => {
      const { coordinates } = segment
      const anchors = state.segments.length === 0 ? [coordinates[0]] : state.anchors
      const segments = [...state.segments, segment]
      return {
        anchors: [...anchors, coordinates[coordinates.length - 1]],
        segments,
        isLoop: closesLoop,
        points: mergeSegments(segments),
      }
    }),

  // 직접 그리기: 마지막 구간(+ 그 끝 지점) 되돌리기. 순환 코스였다면 순환이 풀려요
  undoSegment: () =>
    set((state) => {
      if (state.segments.length === 0) return { anchors: [], points: [] }
      const segments = state.segments.slice(0, -1)
      const anchors = state.anchors.slice(0, -1)
      return { anchors, segments, isLoop: false, points: segments.length > 0 ? mergeSegments(segments) : anchors }
    }),

  // 임시저장에서 복구 (utils/courseDraftBackup.js → 코스 생성 탭의 [이어하기])
  restore: ({ points, isLoop, elapsedSec = 0, anchors = [], segments = [] }) => set({ points, isLoop, elapsedSec, anchors, segments }),

  reset: () => set({ points: [], elapsedSec: 0, anchors: [], segments: [], isLoop: false }), // 새로 만들기 시작할 때 초기화
}))

export default useCourseDraftStore
