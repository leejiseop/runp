import { create } from 'zustand'

/**
 * 만들고 있는 코스의 경로 (그리기·GPS 기록 → 러닝 기록·코스 확인 화면이 같이 사용)
 * points: [{ lat, lng }, ...] — 찍은 순서대로
 * elapsedSec: GPS로 기록한 경우 걸린 시간(초) — 러닝 기록 화면에서 사용
 */
const useCourseDraftStore = create((set) => ({
  points: [],
  elapsedSec: 0,
  addPoint: (point) => set((state) => ({ points: [...state.points, point] })),
  undoPoint: () => set((state) => ({ points: state.points.slice(0, -1) })), // 마지막 지점 취소
  setElapsedSec: (elapsedSec) => set({ elapsedSec }),
  reset: () => set({ points: [], elapsedSec: 0 }), // 새로 만들기 시작할 때 초기화
}))

export default useCourseDraftStore
