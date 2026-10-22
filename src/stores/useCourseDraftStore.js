import { create } from 'zustand'

/**
 * 만들고 있는 코스의 경로 (코스 그리기 화면 ↔ 코스 정보 입력 화면이 같이 사용)
 * points: [{ lat, lng }, ...] — 찍은 순서대로
 */
const useCourseDraftStore = create((set) => ({
  points: [],
  addPoint: (point) => set((state) => ({ points: [...state.points, point] })),
  undoPoint: () => set((state) => ({ points: state.points.slice(0, -1) })), // 마지막 지점 취소
  reset: () => set({ points: [] }), // 코스 등록 후 초기화
}))

export default useCourseDraftStore
