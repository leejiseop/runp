/**
 * 모임 러닝을 한 탭에서만 진행하게 하는 잠금 (Web Locks API: navigator.locks)
 * - 진행 중 기록이 있는 동안 이 탭이 잠금을 잡고 있어요. 탭을 닫으면 브라우저가 잠금을 자동으로 풀어요 (생존 신호가 필요 없어요)
 * - 다른 탭이 잡고 있으면 줄을 서서 기다려요 → 그 탭이 닫히면 자동으로 이어받아요
 * - [이 탭에서 이어 달리기]: steal 로 잠금을 바로 가져와요. 빼앗긴 탭의 request 는 AbortError 로 끝나서 그 탭은 "다른 탭에서 러닝 중"으로 바뀌어요
 * - Web Locks 를 지원하지 않는 브라우저에서는 막지 않고 늘 이 탭이 진행해요 (예전과 같아요)
 */
const LOCK_NAME = 'runp-crew-run'

let release = null // 잡고 있는 잠금을 푸는 함수 (안 잡고 있으면 null)
let waitAbort = null // 줄 서서 기다리는 요청을 거두는 AbortController (기다리지 않으면 null)
let listener = () => {}

export const isTabLockSupported = () => typeof navigator !== 'undefined' && typeof navigator.locks?.request === 'function'

/** 상태가 바뀔 때 부를 함수: status 'owner'(이 탭이 진행) | 'other'(다른 탭이 진행) */
export const setRunTabListener = (fn) => {
  listener = fn
}

/**
 * 이 탭이 러닝을 진행하겠다고 잠금을 요청해요
 * @param steal  true 면 다른 탭에서 바로 가져와요 ([이 탭에서 이어 달리기]·새로 시작)
 */
export const claimRunTab = ({ steal = false } = {}) => {
  if (!isTabLockSupported()) {
    listener('owner')
    return
  }
  if (release || (waitAbort && !steal)) return
  // 바로 가져올 때는 기다리던 요청을 먼저 거둬요 (남겨 두면 이 탭이 풀 때 다시 받아 가서, 기다리던 다른 탭이 못 받아요)
  waitAbort?.abort()
  const controller = steal ? null : new AbortController()
  waitAbort = controller
  navigator.locks
    .request(LOCK_NAME, steal ? { steal: true } : { signal: controller.signal }, () => {
      waitAbort = null
      listener('owner')
      return new Promise((resolve) => {
        release = resolve
      })
    })
    .then(() => {
      release = null // 이 탭이 직접 풀었어요 (러닝이 끝남)
    })
    .catch(() => {
      if (controller?.signal.aborted) return // 이 탭이 거둔 요청 (steal 로 바꿈)
      // 다른 탭이 steal 로 가져갔어요 → 다시 줄을 서서, 그 탭이 닫히면 이어받아요
      release = null
      listener('other')
      claimRunTab()
    })

  // 줄을 섰다면(다른 탭이 잡고 있음) 바로 알려줘요
  if (!steal) {
    navigator.locks.query().then(({ held = [] }) => {
      if (!release && held.some((lock) => lock.name === LOCK_NAME)) listener('other')
    })
  }
}

/** 러닝이 끝나면 잠금을 풀어요 (기다리던 다른 탭이 받아 가요) */
export const releaseRunTab = () => {
  release?.()
  release = null
}
