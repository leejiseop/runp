import { RUN_CLEANUP_GRACE_MIN, RUN_PATH_STEP_M, RUN_SAVE_INTERVAL_MS } from '@/constants/running'
import useAuthStore from '@/stores/useAuthStore'
import { getDistanceKm } from '@/utils/geo'

/**
 * 모임 러닝 진행 상태 저장소 (useCrewRunStore 의 persist storage)
 * GPS 코스 기록 임시저장(utils/courseDraftBackup.js)과 같은 방식이에요:
 * - 탭을 닫았다 다시 열어도 이어 달릴 수 있게 localStorage 에 저장해요 (키는 모임 러닝용으로 따로)
 * - 회원 ID 를 같이 저장해서 다른 계정의 진행 상태는 복구하지 않아요
 * - 저장소를 못 쓰면(용량 초과, 사생활 보호 모드) 경로를 줄여 한 번 더 저장해 보고, 그래도 안 되면 조용히 넘어가요 (달리기는 계속돼요)
 * 위치를 받을 때마다 쓰지 않고 RUN_SAVE_INTERVAL_MS 마다 마지막 값만 써요. 중요한 순간에는 flushCrewRunStorage() 로 바로 써요
 * 4시간(약 43km, 경로 약 14,000점)이면 약 600KB 예요
 */
export const CREW_RUN_STORAGE_KEY = 'runp-crew-run-v2'
const LEGACY_SESSION_KEY = 'runp-crew-run-v1' // 예전에는 sessionStorage 에 저장했어요 (처음 읽을 때 한 번 옮겨요)
const RESULT_MAX_AGE_MS = 24 * 60 * 60 * 1000 // 마감 정보가 없는 예전 결과는 저장하고 하루 뒤에 지워요

let pending = null // 아직 쓰지 않은 마지막 값
let timer = null
let writable = true // 다른 탭이 러닝을 가져갔으면 false (그 탭의 저장을 덮어쓰지 않게)

const currentMemberId = () => useAuthStore.getState().user?.id ?? null

// 마감 시각(기기 시계) — useCrewRunStore.getRunDeadlineLocalMs 와 같은 계산 (서로 import 하지 않으려고 여기 따로 둬요)
const getDeadlineLocalMs = (run) => run.localStartMs + (Date.parse(run.finishDeadlineAt) - Date.parse(run.startedAt))

/** 서버가 이미 정리했을 기록인지 (마감 + 정리 시간이 지남) */
export const isExpiredRun = (run, nowMs) => nowMs > getDeadlineLocalMs(run) + RUN_CLEANUP_GRACE_MIN * 60 * 1000

// 결과도 진행 기록과 같은 규칙(마감 + 정리 시간)으로 정리해요. 마감 정보가 없는 예전 결과만 저장 시각 기준(하루)
const isExpiredResult = (result, savedAt, nowMs) =>
  result.localStartMs && result.finishDeadlineAt && result.startedAt
    ? isExpiredRun(result, nowMs)
    : nowMs - savedAt > RESULT_MAX_AGE_MS

// 용량이 모자랄 때: 경로를 종료 요청과 같은 간격(20m)으로 줄여요 (거리 값은 그대로)
const thinPositions = (positions) => {
  const thinned = []
  positions.forEach((point, index) => {
    const last = thinned[thinned.length - 1]
    if (!last || index === positions.length - 1 || getDistanceKm(last, point) * 1000 >= RUN_PATH_STEP_M) thinned.push(point)
  })
  return thinned
}

const write = (value) => {
  const { run, result } = value.state
  try {
    if (!run && !result) {
      localStorage.removeItem(CREW_RUN_STORAGE_KEY)
      return
    }
    const save = (state) =>
      localStorage.setItem(CREW_RUN_STORAGE_KEY, JSON.stringify({ ...value, state, memberId: currentMemberId(), savedAt: Date.now() }))
    try {
      save(value.state)
    } catch {
      if (run?.positions?.length) save({ ...value.state, run: { ...run, positions: thinPositions(run.positions) } })
    }
  } catch {
    // 저장 실패는 무시 (달리기는 메모리에서 계속돼요. 탭을 닫으면 복구만 안 돼요)
  }
}

// 예전 sessionStorage 값을 localStorage 로 한 번 옮겨요 (업데이트 전부터 달리던 사람이 끊기지 않게)
const readWithMigration = () => {
  const saved = localStorage.getItem(CREW_RUN_STORAGE_KEY)
  if (saved) return saved
  const legacy = sessionStorage.getItem(LEGACY_SESSION_KEY)
  if (!legacy) return null
  sessionStorage.removeItem(LEGACY_SESSION_KEY)
  const migrated = JSON.stringify({ ...JSON.parse(legacy), memberId: currentMemberId(), savedAt: Date.now() })
  localStorage.setItem(CREW_RUN_STORAGE_KEY, migrated)
  return migrated
}

/** zustand persist 의 storage (값을 객체로 주고받아요) */
export const crewRunStorage = {
  getItem: () => {
    try {
      const raw = readWithMigration()
      if (!raw) return null
      const saved = JSON.parse(raw)
      if (saved.memberId !== currentMemberId()) return null // 다른 계정 (지우지는 않아요 — 다시 로그인하면 이어가요)
      const nowMs = Date.now()
      const run = saved.state?.run && !isExpiredRun(saved.state.run, nowMs) ? saved.state.run : null
      const result = saved.state?.result && !isExpiredResult(saved.state.result, saved.savedAt, nowMs) ? saved.state.result : null
      if (!run && !result) {
        localStorage.removeItem(CREW_RUN_STORAGE_KEY)
        return null
      }
      return { state: { run, result }, version: saved.version }
    } catch {
      return null
    }
  },
  setItem: (_name, value) => {
    if (!writable) return
    pending = value
    if (!timer) timer = setTimeout(flushCrewRunStorage, RUN_SAVE_INTERVAL_MS)
  },
  removeItem: () => {
    pending = null
    clearTimeout(timer)
    timer = null
    try {
      if (writable) localStorage.removeItem(CREW_RUN_STORAGE_KEY)
    } catch {
      // 저장소를 못 쓰면 지울 것도 없어요
    }
  },
}

/** 기다리던 값을 바로 써요 (시작·일시정지·다시 달리기·종료, 화면이 숨겨질 때) */
export function flushCrewRunStorage() {
  clearTimeout(timer)
  timer = null
  if (pending && writable) write(pending)
  pending = null
}

/** 다른 탭이 러닝을 가져가면 false — 이 탭의 오래된 상태로 덮어쓰지 않게 기다리던 값도 버려요 */
export const setCrewRunStorageWritable = (value) => {
  writable = value
  if (!value) {
    pending = null
    clearTimeout(timer)
    timer = null
  }
}
