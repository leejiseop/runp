import { useCallback, useEffect, useState } from 'react'
import { getMyActiveRun } from '@/api/runningRecords'

/**
 * 서버에 남아 있는 내 진행 중 러닝 기록 (이 기기에 진행 상태가 없을 때만 불러와요)
 * - 탭을 닫거나 저장소가 지워지면 기록 ID 를 잃어서 끝낼 수도, 새로 시작할 수도 없어요 → 이 기록을 찾아 정리하게 해요
 * - 불러오기에 실패하면 안내 없이 넘어가요 (시작 요청이 409 면 그때 다시 불러와요)
 * @param enabled  false 면 부르지 않아요 (이 기기에 진행 중 기록이 있을 때)
 * @returns { active: 진행 중 기록 | null, refresh(): 다시 불러오기, clear(): 안내 닫기 }
 */
export default function useActiveRun(enabled) {
  const [active, setActive] = useState(null)
  const [version, setVersion] = useState(0)

  useEffect(() => {
    if (!enabled) return undefined
    let ignore = false
    getMyActiveRun()
      .then((found) => {
        if (!ignore) setActive(found)
      })
      .catch(() => {
        if (!ignore) setActive(null)
      })
    return () => {
      ignore = true
    }
  }, [enabled, version])

  const refresh = useCallback(() => setVersion((v) => v + 1), [])
  const clear = useCallback(() => setActive(null), [])

  return { active: enabled ? active : null, refresh, clear }
}
