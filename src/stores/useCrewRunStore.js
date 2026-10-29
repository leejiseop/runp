import { create } from 'zustand'
import { createJSONStorage, persist } from 'zustand/middleware'
import { getDistanceKm } from '@/utils/geo'

const MIN_MOVE_KM = 0.003 // 3m 미만 이동은 무시 (useRunTracker 와 같은 기준)

const now = () => Date.now()

/**
 * 진행 중인 모임 러닝 기록 + 종료 결과
 * - 새로고침하거나 다른 화면에 다녀와도 이어서 달릴 수 있도록 sessionStorage 에 저장해요 (탭을 닫으면 사라져요)
 * - 한 번에 하나의 러닝만 진행해요 (서버도 안 끝난 기록이 있으면 시작을 막아요)
 *
 * run: {
 *   crewId, runningRecordId, startedAt, finishDeadlineAt  ← 서버 시작 응답
 *   startPosition    시작 요청에 보낸 내 위치 (경로가 2개 미만일 때 path 를 채우는 데 써요)
 *   localStartMs     시작 응답을 받은 기기 시각. 운동 시간은 이 값으로 재요
 *                    (기기 시계가 서버와 달라도 서버의 "경과 시간 + 60초" 검사에 걸리지 않게)
 *   pausedTotalMs    지금까지 멈춰 있던 시간 합
 *   pausedAtMs       지금 멈춘 시각 (달리는 중이면 null)
 *   distanceKm       멈춘 동안을 뺀 누적 거리
 *   positions        지도에 그릴 경로 [{ lat, lng }]
 *   lastPoint        거리 계산의 이전 지점. 다시 달리기를 누르면 비워서 멈춘 동안 이동한 거리는 더하지 않아요
 * }
 * result: { crewId, ...서버 종료 응답 } 또는 { crewId, errorMessage } (종료를 마무리하지 못한 경우)
 */
const useCrewRunStore = create(
  persist(
    (set, get) => ({
      run: null,
      result: null,

      // startPosition: 시작 요청에 보낸 내 위치 { lat, lng } — 경로 좌표가 2개보다 적을 때 종료 요청의 path 를 채우는 데 써요
      startRun: (response, startPosition) =>
        set({
          result: null,
          run: {
            crewId: response.crewId,
            runningRecordId: response.runningRecordId,
            startedAt: response.startedAt,
            finishDeadlineAt: response.finishDeadlineAt,
            startPosition,
            localStartMs: now(),
            pausedTotalMs: 0,
            pausedAtMs: null,
            distanceKm: 0,
            positions: [],
            lastPoint: null,
          },
        }),

      pause: () => {
        const { run } = get()
        if (!run || run.pausedAtMs !== null) return
        set({ run: { ...run, pausedAtMs: now() } })
      },

      resume: () => {
        const { run } = get()
        if (!run || run.pausedAtMs === null) return
        set({ run: { ...run, pausedTotalMs: run.pausedTotalMs + (now() - run.pausedAtMs), pausedAtMs: null, lastPoint: null } })
      },

      // GPS 위치 하나를 기록해요. 멈춘 동안은 거리·경로에 넣지 않아요
      addPosition: (point) => {
        const { run } = get()
        if (!run || run.pausedAtMs !== null) return
        if (!run.lastPoint) {
          set({ run: { ...run, lastPoint: point, positions: [...run.positions, point] } })
          return
        }
        const movedKm = getDistanceKm(run.lastPoint, point)
        if (movedKm < MIN_MOVE_KM) return
        set({ run: { ...run, lastPoint: point, distanceKm: run.distanceKm + movedKm, positions: [...run.positions, point] } })
      },

      finishRun: (response) => set({ run: null, result: { crewId: get().run?.crewId ?? response.crewId, ...response } }),

      // 종료 요청이 404(정리됨)·409(이미 종료) 등으로 끝난 경우 — 진행 상태를 비우고 이유를 결과로 남겨요
      abortRun: (errorMessage) => set({ run: null, result: { crewId: get().run?.crewId, errorMessage } }),

      clearResult: () => set({ result: null }),
    }),
    { name: 'runp-crew-run-v1', storage: createJSONStorage(() => sessionStorage) },
  ),
)

/** 일시정지를 뺀 운동 시간(초) */
export const getRunElapsedSec = (run, nowMs) => {
  if (!run) return 0
  const pausingMs = run.pausedAtMs !== null ? nowMs - run.pausedAtMs : 0
  return Math.max(0, Math.floor((nowMs - run.localStartMs - run.pausedTotalMs - pausingMs) / 1000))
}

export default useCrewRunStore
