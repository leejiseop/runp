import { create } from 'zustand'
import { createJSONStorage, persist } from 'zustand/middleware'
import { RUN_COUNTDOWN_SEC } from '@/constants/running'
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
 *   courseId, startPoint, endPoint, allowedRadiusMeters, finishRadiusMeters  ← 시작할 때의 준비 정보
 *                    진행 화면은 이 값으로 그려서, 새로고침 뒤 준비 정보 API 가 실패해도(마감 뒤 모임 삭제 등) 계속 달릴 수 있어요
 *   startPosition    시작 요청에 보낸 내 위치 (경로가 2개 미만일 때 path 를 채우는 데 써요)
 *   localStartMs     시작 응답을 받은 기기 시각. 마감 시각을 기기 시계로 바꿀 때 써요
 *   timerStartMs     출발 카운트다운(3·2·1)이 끝나는 기기 시각 = localStartMs + 3초. 운동 시간은 이때부터 재요
 *                    서버가 잰 시간(startedAt ~ 종료)보다 항상 짧아서 서버의 "경과 시간 + 60초" 검사에 걸리지 않아요
 *                    (이 값이 없는 예전 기록은 localStartMs 부터 재요)
 *   pausedTotalMs    지금까지 멈춰 있던 시간 합
 *   pausedAtMs       지금 멈춘 시각 (달리는 중이면 null)
 *   pausePoint       멈춘 지점 { lat, lng } — 이 반경 안에서만 다시 달릴 수 있어요 (달리는 중이면 null)
 *   distanceKm       멈춘 동안을 뺀 누적 거리
 *   positions        지도에 그릴 경로 [{ lat, lng }]
 *   lastPoint        거리 계산의 이전 지점. 다시 달리기를 누르면 비워서 멈춘 동안 이동한 거리는 더하지 않아요
 * }
 * result: { crewId, finishRadiusMeters, courseId, positions, ...서버 종료 응답 } 또는 { crewId, errorMessage } (종료를 마무리하지 못한 경우)
 *   courseId·positions 는 완주 결과 화면의 지도(코스 선 + 달린 선)와 공유 이미지에 써요
 */
const useCrewRunStore = create(
  persist(
    (set, get) => ({
      run: null,
      result: null,

      // startPosition: 시작 요청에 보낸 내 위치 { lat, lng } — 경로 좌표가 2개보다 적을 때 종료 요청의 path 를 채우는 데 써요
      // ready: 준비 정보 { courseId, startPoint, endPoint, allowedRadiusMeters, finishRadiusMeters } — 진행 화면 지도·도착 판정용으로 같이 저장해요
      startRun: (response, startPosition, ready) => {
        const localStartMs = now()
        set({
          result: null,
          run: {
            crewId: response.crewId,
            runningRecordId: response.runningRecordId,
            startedAt: response.startedAt,
            finishDeadlineAt: response.finishDeadlineAt,
            courseId: ready.courseId,
            startPoint: ready.startPoint,
            endPoint: ready.endPoint,
            allowedRadiusMeters: ready.allowedRadiusMeters,
            finishRadiusMeters: ready.finishRadiusMeters,
            startPosition,
            localStartMs,
            timerStartMs: localStartMs + RUN_COUNTDOWN_SEC * 1000,
            pausedTotalMs: 0,
            pausedAtMs: null,
            distanceKm: 0,
            positions: [],
            lastPoint: null,
          },
        })
      },

      // point: [일시정지]를 누른 순간의 내 위치. 모르면 마지막 기록점 → 시작 위치로 대신해요
      // 멈춘 지점은 저장해 둬서 새로고침해도 "멈춘 곳 반경 안에서만 다시 달리기"가 이어져요
      pause: (point) => {
        const { run } = get()
        if (!run || run.pausedAtMs !== null) return
        const pausePoint = point ?? run.lastPoint ?? run.positions.at(-1) ?? run.startPosition ?? null
        set({ run: { ...run, pausedAtMs: now(), pausePoint } })
      },

      resume: () => {
        const { run } = get()
        if (!run || run.pausedAtMs === null) return
        // 마감 이후 구간은 운동 시간에서 이미 빠지므로, 멈춘 시간도 마감까지만 더해요
        const pausedUntil = Math.min(now(), getRunDeadlineLocalMs(run))
        const pausedMs = Math.max(0, pausedUntil - run.pausedAtMs)
        // 다시 달린 뒤 첫 위치는 거리에 더하지 않고 새 기준점으로만 써요 (lastPoint 비움)
        set({ run: { ...run, pausedTotalMs: run.pausedTotalMs + pausedMs, pausedAtMs: null, pausePoint: null, lastPoint: null } })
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

      // 결과 화면의 "도착지 반경 밖" 문구도 같은 반경을 쓰도록 반경을 같이 남겨요
      // 달린 경로·코스 id 도 남겨서 결과 화면 지도와 공유 이미지에 써요 (run 은 비워져요)
      finishRun: (response) => {
        const { run } = get()
        set({
          run: null,
          result: {
            crewId: run?.crewId ?? response.crewId,
            finishRadiusMeters: run?.finishRadiusMeters,
            courseId: run?.courseId ?? null,
            positions: run?.positions ?? [],
            ...response,
          },
        })
      },

      // 종료 요청이 404(정리됨)·409(이미 종료) 등으로 끝난 경우 — 진행 상태를 비우고 이유를 결과로 남겨요
      abortRun: (errorMessage) => set({ run: null, result: { crewId: get().run?.crewId, errorMessage } }),

      clearResult: () => set({ result: null }),
    }),
    // 저장 이름은 그대로 둬요 (바꾸면 달리던 기록이 사라져요). 준비 정보가 없는 예전 run 은 진행 화면이 준비 정보 API 로 채워요
    { name: 'runp-crew-run-v1', storage: createJSONStorage(() => sessionStorage) },
  ),
)

/**
 * 마감 시각을 기기 시계로 바꾼 값(ms)
 * 마감까지 남은 길이는 서버 시각끼리(finishDeadlineAt - startedAt) 계산해서, 기기 시계가 서버와 달라도 어긋나지 않아요
 */
export const getRunDeadlineLocalMs = (run) =>
  run.localStartMs + (new Date(run.finishDeadlineAt).getTime() - new Date(run.startedAt).getTime())

/**
 * 일시정지를 뺀 운동 시간(초) — 마감 시각에서 멈춰요
 * 서버는 마감 이후 종료를 마감 시각에 끝난 것으로 저장하고 "마감까지 경과 시간 + 60초"보다 긴 운동 시간은 거절해서,
 * 화면 시간과 종료 요청의 elapsedSeconds 모두 마감까지만 세요
 */
export const getRunElapsedSec = (run, nowMs) => {
  if (!run) return 0
  const endMs = Math.min(nowMs, getRunDeadlineLocalMs(run))
  const pausingMs = run.pausedAtMs !== null ? Math.max(0, endMs - run.pausedAtMs) : 0
  return Math.max(0, Math.floor((endMs - getRunTimerStartMs(run) - run.pausedTotalMs - pausingMs) / 1000))
}

/** 운동 시간을 재기 시작하는 기기 시각 (카운트다운이 끝난 시각, 예전 기록은 시작 응답 시각) */
export const getRunTimerStartMs = (run) => run.timerStartMs ?? run.localStartMs

export default useCrewRunStore
