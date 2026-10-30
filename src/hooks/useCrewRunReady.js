import { useEffect, useState } from 'react'
import { getRunReady } from '@/api/runningRecords'

/**
 * 모임 러닝 준비 정보를 한 번 불러와요 (GET /api/crews/:crewId/running-records/ready)
 * 실패하면 ready 는 null 그대로 두고 error 로 알려줘요 (error.status: 403 참가자 아님 · 404 모임 없음 · 그 외 다시 시도)
 * crewId 가 없으면(null) 불러오지 않아요 — 진행 화면이 저장해 둔 준비 정보가 있을 때
 * @returns { ready: getRunReady 결과 | null, receivedAt(응답을 받은 기기 시각, 지금 시각 계산용), loading, error, reload }
 */
export default function useCrewRunReady(crewId) {
  const [state, setState] = useState({ crewId: null, ready: null, receivedAt: 0, error: null })
  const [reloadKey, setReloadKey] = useState(0)

  useEffect(() => {
    if (!crewId) return
    let ignore = false
    getRunReady(crewId)
      .then((ready) => {
        if (!ignore) setState({ crewId, ready, receivedAt: Date.now(), error: null })
      })
      .catch((error) => {
        if (!ignore) setState({ crewId, ready: null, receivedAt: 0, error })
      })
    return () => {
      ignore = true // 응답 전에 화면을 벗어나거나 모임이 바뀌면 결과를 버려요
    }
  }, [crewId, reloadKey])

  // [다시 시도]: 결과를 비우고 다시 불러와요
  const reload = () => {
    setState({ crewId: null, ready: null, receivedAt: 0, error: null })
    setReloadKey((key) => key + 1)
  }

  if (!crewId) return { ready: null, receivedAt: 0, loading: false, error: null, reload }
  // 다른 모임으로 바뀐 직후나 다시 불러오는 중에는 이전 결과를 쓰지 않아요
  if (state.crewId !== crewId) return { ready: null, receivedAt: 0, loading: true, error: null, reload }
  return { ready: state.ready, receivedAt: state.receivedAt, loading: false, error: state.error, reload }
}
