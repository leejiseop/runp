import { useEffect, useState } from 'react'

// setTimeout 이 받을 수 있는 가장 긴 시간 (약 24.8일). 더 멀면 여기까지 기다렸다가 다시 계산해요
const MAX_TIMEOUT_MS = 2 ** 31 - 1

/**
 * 화면 상태가 바뀌는 시각(기기 시각 ms 목록)에 맞춰 "지금 시각"을 다시 계산해요
 * 일정 간격으로 계속 깨우지 않고, 지금 이후 가장 가까운 시각까지만 기다려요 → 그 시각이 되면 바로 화면이 바뀌어요
 *
 *   const now = useNowAt([opensAtMs, closesAtMs])
 *   const now = useNowAt((nowMs) => [nextMinuteAt(nowMs), opensAtMs])  // 지금 시각에 따라 달라지면 함수로
 *
 * @param changeAtMs  상태가 바뀌는 기기 시각들 (지난 시각·null 은 무시), 또는 (지금 시각) => 시각들
 * @returns now  마지막으로 계산한 기기 시각(ms)
 */
export default function useNowAt(changeAtMs) {
  const [now, setNow] = useState(() => Date.now())
  const changes = typeof changeAtMs === 'function' ? changeAtMs(now) : changeAtMs
  // 지금 이후 가장 가까운 바뀌는 시각 (없으면 Infinity → 기다리지 않아요)
  const nextChangeAt = changes.reduce((next, at) => (at != null && at > now && at < next ? at : next), Infinity)

  useEffect(() => {
    if (nextChangeAt === Infinity) return undefined
    const delay = Math.min(Math.max(0, nextChangeAt - Date.now()), MAX_TIMEOUT_MS)
    const timer = setTimeout(() => setNow(Date.now()), delay)
    return () => clearTimeout(timer) // 화면을 벗어나거나 시각이 바뀌면 정리
    // now 도 넣어서, 타이머가 깨운 시각이 아직 바뀌는 시각 직전이면(시계 해상도 등) 남은 만큼 다시 걸어요
  }, [nextChangeAt, now])

  return now
}
