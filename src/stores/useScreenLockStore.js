import { create } from 'zustand'

/**
 * 화면 잠금 (GPS 코스 기록 중 오작동 방지)
 * 기록 화면이 잠그고 풀어요. 잠겨 있는 동안 하단 탭(BottomNav)은 어둡게 비활성화돼요.
 * isLocked: 잠금 여부 — 기록 화면을 벗어나면 항상 풀려요
 */
const useScreenLockStore = create((set) => ({
  isLocked: false,
  lock: () => set({ isLocked: true }),
  unlock: () => set({ isLocked: false }),
}))

export default useScreenLockStore
