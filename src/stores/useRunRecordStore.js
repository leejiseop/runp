import { create } from 'zustand'
import { createJSONStorage, persist } from 'zustand/middleware'

/**
 * 혼자 달린 러닝 기록 (GPS 코스 기록 → 러닝 기록 화면에서 저장)
 * courseId: 같은 코스로 완주 기록한 경우 그 코스 id, 새 코스로 공개한 경우 null
 * 모임에서 달린 기록은 모임 데이터(useMeetingStore)에 있어요.
 */
const useRunRecordStore = create(
  persist(
    (set) => ({
      records: [],

      // TODO: POST /api/me/runs
      addRecord: ({ courseId, points, distanceKm, elapsedSec, date }) =>
        set((state) => ({
          records: [{ id: Date.now(), courseId, points, distanceKm, elapsedSec, date }, ...state.records],
        })),

      // 가장 최근 기록에 코스 연결 ('새 코스로 공개' → 코스 확인 화면에서 코스를 만든 뒤)
      linkLatestRecord: (courseId) =>
        set((state) => ({
          records: state.records.map((record, index) => (index === 0 ? { ...record, courseId } : record)),
        })),
    }),
    { name: 'runp-run-records-v1', storage: createJSONStorage(() => sessionStorage) },
  ),
)

export default useRunRecordStore
