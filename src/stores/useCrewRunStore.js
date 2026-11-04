import { create } from 'zustand'
import { persist } from 'zustand/middleware'
import { RUN_ALIVE_INTERVAL_MS, RUN_AWAY_PAUSE_MS, RUN_COUNTDOWN_SEC } from '@/constants/running'
import {
  CREW_RUN_STORAGE_KEY,
  clearCrewRunStorage,
  crewRunStorage,
  flushCrewRunStorage,
  setCrewRunStorageWritable,
} from '@/utils/crewRunStorage'
import { claimRunTab, isTabLockSupported, releaseRunTab, setRunTabListener } from '@/utils/crewRunTabLock'
import useAuthStore from '@/stores/useAuthStore'
import { getDistanceKm } from '@/utils/geo'

const MIN_MOVE_KM = 0.003 // 3m 미만 이동은 무시 (useRunTracker 와 같은 기준)

const now = () => Date.now()
const currentMemberId = () => useAuthStore.getState().user?.id ?? null

/**
 * 진행 중인 모임 러닝 기록 + 종료 결과
 * - 탭을 닫았다 다시 열어도 이어서 달릴 수 있도록 localStorage 에 저장해요 (utils/crewRunStorage.js — 3초마다 + 중요한 순간에는 바로)
 * - 한 번에 하나의 러닝만 진행해요 (서버도 안 끝난 기록이 있으면 시작을 막아요). 탭도 하나에서만 진행해요 (utils/crewRunTabLock.js)
 * - 자동 일시정지: 화면이 보이는 동안 5초마다 "살아 있음" 시각(lastAliveMs)을 남겨요.
 *   다시 열었거나(새로고침·탭 다시 열기) 화면이 다시 보였을 때 그 시각이 30초보다 오래됐고 달리는 중이었으면,
 *   그 시각·마지막 위치에서 일시정지한 것으로 해요 → 닫혀 있던 시간은 운동 시간에서 빠져요 (서버의 "경과 시간 + 60초" 검사보다 항상 짧아요)
 *
 * run: {
 *   crewId, runningRecordId, startedAt, finishDeadlineAt  ← 서버 시작 응답
 *   courseId, startPoint, endPoint, allowedRadiusMeters, finishRadiusMeters, minSaveDistanceMeters  ← 시작할 때의 준비 정보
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
 *   memberId         처음 시작한 회원 ID — 이 회원이 로그인해 있을 때만 저장·복구·살아 있음 표시를 해요
 *   lastAliveMs      화면이 마지막으로 보였던 기기 시각 (자동 일시정지 판단용)
 *   autoPaused       화면이 꺼져 있거나 닫혀 있어서 자동으로 일시정지했는지 (안내 문구용, 다시 달리면 false)
 * }
 * tabStatus: 'owner'(이 탭이 진행) | 'checking'(확인 중) | 'other'(다른 탭이 진행) — 저장하지 않아요
 * result: { crewId, finishRadiusMeters, courseId, positions, localStartMs, finishDeadlineAt, ...서버 종료 응답 } 또는 { crewId, errorMessage, ... } (종료를 마무리하지 못한 경우)
 *   courseId·positions 는 완주 결과 화면의 지도(코스 선 + 달린 선)와 공유 이미지에 써요
 *   localStartMs·finishDeadlineAt(·startedAt)은 오래된 결과를 진행 기록과 같은 규칙(마감 + 정리 시간)으로 지우는 데 써요
 *   결과는 화면을 벗어나도 남겨요 (공유 이미지에서 돌아오면 그대로). 새 러닝 시작·[내 기록 보기]·로그아웃·다른 계정이면 지워요
 */
const useCrewRunStore = create(
  persist(
    (set, get) => ({
      run: null,
      result: null,
      tabStatus: 'owner',

      // startPosition: 시작 요청에 보낸 내 위치 { lat, lng } — 경로 좌표가 2개보다 적을 때 종료 요청의 path 를 채우는 데 써요
      // ready: 준비 정보 { courseId, startPoint, endPoint, allowedRadiusMeters, finishRadiusMeters } — 진행 화면 지도·도착 판정용으로 같이 저장해요
      startRun: (response, startPosition, ready) => {
        const localStartMs = now()
        // 새로 시작한 탭이 진행해요 (다른 탭에 남아 있던 잠금은 가져와요)
        setCrewRunStorageWritable(true)
        claimRunTab({ steal: true })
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
            minSaveDistanceMeters: ready.minSaveDistanceMeters,
            startPosition,
            localStartMs,
            timerStartMs: localStartMs + RUN_COUNTDOWN_SEC * 1000,
            pausedTotalMs: 0,
            pausedAtMs: null,
            distanceKm: 0,
            positions: [],
            lastPoint: null,
            memberId: currentMemberId(),
            lastAliveMs: localStartMs,
            autoPaused: false,
          },
        })
        flushCrewRunStorage()
      },

      // point: [일시정지]를 누른 순간의 내 위치. 모르면 마지막 기록점 → 시작 위치로 대신해요
      // 멈춘 지점은 저장해 둬서 새로고침해도 "멈춘 곳 반경 안에서만 다시 달리기"가 이어져요
      pause: (point) => {
        const { run } = get()
        if (!run || run.pausedAtMs !== null) return
        const pausePoint = point ?? run.lastPoint ?? run.positions.at(-1) ?? run.startPosition ?? null
        set({ run: { ...run, pausedAtMs: now(), pausePoint, autoPaused: false } })
        flushCrewRunStorage()
      },

      // 화면이 꺼져 있었거나 닫혀 있었으면(살아 있음 표시가 30초보다 오래됨) 그 시각·마지막 위치에서 일시정지해요
      // 달리는 중일 때만 (이미 멈춰 있었거나 카운트다운 중이면 그대로)
      pauseIfAway: (nowMs) => {
        const { run } = get()
        if (!run || run.pausedAtMs !== null || !run.lastAliveMs) return
        if (nowMs - run.lastAliveMs <= RUN_AWAY_PAUSE_MS) return
        const pausedAtMs = Math.max(run.lastAliveMs, getRunTimerStartMs(run))
        const pausePoint = run.lastPoint ?? run.positions.at(-1) ?? run.startPosition ?? null
        set({ run: { ...run, pausedAtMs, pausePoint, autoPaused: true } })
        flushCrewRunStorage()
      },

      // 살아 있음 표시 (저장은 3초 간격으로 모아서 해요)
      markAlive: () => {
        const { run, tabStatus } = get()
        if (!run || tabStatus !== 'owner') return
        if (run.memberId !== undefined && run.memberId !== currentMemberId()) return // 로그아웃·다른 계정
        set({ run: { ...run, lastAliveMs: now() } })
      },

      resume: () => {
        const { run } = get()
        if (!run || run.pausedAtMs === null) return
        // 마감 이후 구간은 운동 시간에서 이미 빠지므로, 멈춘 시간도 마감까지만 더해요
        const pausedUntil = Math.min(now(), getRunDeadlineLocalMs(run))
        const pausedMs = Math.max(0, pausedUntil - run.pausedAtMs)
        // 다시 달린 뒤 첫 위치는 거리에 더하지 않고 새 기준점으로만 써요 (lastPoint 비움)
        set({
          run: { ...run, pausedTotalMs: run.pausedTotalMs + pausedMs, pausedAtMs: null, pausePoint: null, lastPoint: null, autoPaused: false, lastAliveMs: now() },
        })
        flushCrewRunStorage()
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
            minSaveDistanceMeters: run?.minSaveDistanceMeters,
            courseId: run?.courseId ?? null,
            positions: run?.positions ?? [],
            memberId: run?.memberId,
            localStartMs: run?.localStartMs,
            finishDeadlineAt: run?.finishDeadlineAt,
            ...response,
          },
        })
        flushCrewRunStorage()
        releaseRunTab()
      },

      // 종료 요청이 404(정리됨)·409(이미 종료) 등으로 끝난 경우 — 진행 상태를 비우고 이유를 결과로 남겨요
      abortRun: (errorMessage) => {
        const { run } = get()
        set({
          run: null,
          result: {
            crewId: run?.crewId,
            errorMessage,
            memberId: run?.memberId,
            localStartMs: run?.localStartMs,
            startedAt: run?.startedAt,
            finishDeadlineAt: run?.finishDeadlineAt,
          },
        })
        flushCrewRunStorage()
        releaseRunTab()
      },

      // 서버에 이 기록이 없거나(정리됨·종료됨) 다른 기록이 진행 중이면 이 기기의 진행 상태를 지워요 (준비 화면의 안내로 이어져요)
      clearRun: () => {
        set({ run: null })
        flushCrewRunStorage()
        releaseRunTab()
      },

      // [내 기록 보기]·로그아웃·다른 계정일 때 지워요 (결과만 남아 있으면 저장도 지워져요)
      clearResult: () => {
        set({ result: null })
        flushCrewRunStorage()
      },

      setTabStatus: (tabStatus) => set({ tabStatus }),

      // 로그아웃·다른 계정: 메모리와 저장소의 진행 기록·결과를 모두 지우고 탭 잠금도 풀어요 (서버의 진행 중 기록은 그대로)
      clearForAccountChange: () => {
        clearCrewRunStorage()
        set({ run: null, result: null, tabStatus: 'owner' })
        clearCrewRunStorage() // set 이 다시 맡긴 저장도 버려요
        setCrewRunStorageWritable(true)
        releaseRunTab()
      },
    }),
    // 예전 sessionStorage(runp-crew-run-v1) 값은 처음 읽을 때 옮겨요 (utils/crewRunStorage.js). tabStatus 는 탭마다 달라서 저장하지 않아요
    {
      name: CREW_RUN_STORAGE_KEY,
      storage: crewRunStorage,
      partialize: ({ run, result }) => ({ run, result }),
    },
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

/** 이 페이지를 불러올 때 저장소에서 복구한 기록 ID (진행 화면이 서버의 진행 중 기록과 한 번 비교해요) */
export const restoredRunningRecordId = useCrewRunStore.getState().run?.runningRecordId ?? null

// 탭 잠금 상태가 바뀔 때: 이 탭이 진행하게 되면 다른 탭이 남긴 최신 상태를 다시 읽고, 다른 탭이 가져가면 저장을 멈춰요
setRunTabListener((status) => {
  const store = useCrewRunStore
  if (status === 'other') {
    setCrewRunStorageWritable(false)
    store.getState().setTabStatus('other')
    return
  }
  const wasOther = store.getState().tabStatus !== 'owner'
  setCrewRunStorageWritable(true)
  if (wasOther) store.persist.rehydrate()
  store.getState().setTabStatus('owner')
  if (!store.getState().run) {
    releaseRunTab() // 기다리는 동안 다른 탭에서 러닝이 끝났어요
    return
  }
  store.getState().pauseIfAway(now())
  store.getState().markAlive()
})

if (typeof window !== 'undefined') {
  const store = useCrewRunStore
  const checkAway = () => {
    if (store.getState().tabStatus !== 'owner') return
    store.getState().pauseIfAway(now())
    store.getState().markAlive()
  }

  // 1) 페이지를 새로 불러왔을 때 (탭을 닫았다 다시 열기 포함)
  if (store.getState().run) {
    if (isTabLockSupported()) store.getState().setTabStatus('checking')
    claimRunTab()
  }

  // 2) 화면이 보이는 동안 살아 있음 표시 (화면이 꺼지면 타이머가 멈추거나 느려져요 → 다시 보일 때 간격으로 알아요)
  setInterval(() => {
    if (document.visibilityState === 'visible') checkAway()
  }, RUN_ALIVE_INTERVAL_MS)

  // 3) 화면이 숨겨질 때는 마지막 시각을 바로 저장, 다시 보이면 그동안 꺼져 있었는지 확인
  document.addEventListener('visibilitychange', () => {
    if (document.visibilityState === 'hidden') {
      store.getState().markAlive()
      flushCrewRunStorage()
    } else {
      checkAway()
    }
  })
  window.addEventListener('pagehide', () => {
    store.getState().markAlive()
    flushCrewRunStorage()
  })

  // 4) 로그아웃하거나 다른 계정으로 바뀌면 진행 기록·결과를 모두 지워요 (다른 사람의 기록이 보이거나 그 계정으로 저장되지 않게)
  //    진행 화면은 로그인 필요 화면(RequireLogin)으로 바뀌어요
  useAuthStore.subscribe((state, prev) => {
    if (state.user?.id === prev.user?.id) return
    const { run, result } = store.getState()
    if (run || result) store.getState().clearForAccountChange()
  })

  // 5) 다른 탭이 진행 중일 때 그 탭의 저장을 따라가요 (종료하면 이 탭도 결과·준비 화면으로)
  window.addEventListener('storage', (event) => {
    if (event.key === CREW_RUN_STORAGE_KEY && store.getState().tabStatus === 'other') store.persist.rehydrate()
  })
}

export default useCrewRunStore
