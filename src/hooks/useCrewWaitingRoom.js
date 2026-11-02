import { useEffect, useState } from 'react'
import { getCrewWaitingRoom } from '@/api/crewWaitingRoom'
import { WAITING_ROOM_POLL_MS } from '@/constants/meeting'

/** 403(참가자가 아님·나감) · 404(없거나 삭제된 모임)는 다시 불러와도 같아서 폴링을 멈춰요 */
export const isWaitingRoomClosed = (error) => error?.status === 403 || error?.status === 404

/**
 * 모임 대기화면 데이터 (GET /api/crews/:crewId/waiting-room)
 * - 처음 한 번 불러오고, 그다음부터 WAITING_ROOM_POLL_MS 마다 다시 불러와 새 참가자를 반영해요 (화면이 숨겨져 있으면 건너뜀)
 * - 폴링 중 네트워크 오류 같은 일시적인 실패는 마지막으로 받은 화면을 그대로 둬요
 * @returns { room, receivedAt(응답을 받은 기기 시각, 카운트다운용), error, reload, applyRoom }
 */
export default function useCrewWaitingRoom(crewId) {
  const [state, setState] = useState({ room: null, receivedAt: 0, error: null })
  const [reloadKey, setReloadKey] = useState(0)

  useEffect(() => {
    let ignore = false
    let timer = null
    const load = () =>
      getCrewWaitingRoom(crewId)
        .then((room) => {
          if (!ignore) setState({ room, receivedAt: Date.now(), error: null })
        })
        .catch((error) => {
          if (ignore) return
          if (isWaitingRoomClosed(error)) clearInterval(timer)
          setState((prev) => ({ ...prev, error }))
        })

    load()
    timer = setInterval(() => {
      if (!document.hidden) load()
    }, WAITING_ROOM_POLL_MS)
    return () => {
      ignore = true
      clearInterval(timer)
    }
  }, [crewId, reloadKey])

  // 처음 불러오기에 실패했을 때 [다시 시도]
  const reload = () => {
    setState({ room: null, receivedAt: 0, error: null })
    setReloadKey((key) => key + 1)
  }

  // 참가확정시간 변경처럼 응답으로 대기화면을 받은 경우 다음 폴링을 기다리지 않고 바로 반영
  const applyRoom = (room) => setState({ room, receivedAt: Date.now(), error: null })

  return { ...state, reload, applyRoom }
}
