import { useEffect, useState } from 'react'
import { getCourseArea } from '@/api/runningRecords'

/**
 * 모임 러닝 완주 판정 범위(코스 주변 띠)를 한 번 불러와요 (crewId 가 바뀌면 다시)
 * 진행 기록(sessionStorage)에는 넣지 않아요 — 좌표가 많아서 위치를 받을 때마다 다시 저장하면 무거워요
 * 실패하면 null 이고, 지도는 지금처럼 코스 선만 그려요
 * @returns areas [{ outer, holes }] | null
 */
export default function useCourseArea(crewId) {
  const [state, setState] = useState({ crewId: null, areas: null })

  useEffect(() => {
    if (!crewId) return
    const controller = new AbortController()
    getCourseArea(crewId, controller.signal)
      .then(({ areas }) => setState({ crewId, areas }))
      .catch(() => {
        if (!controller.signal.aborted) setState({ crewId, areas: null })
      })
    return () => controller.abort() // 응답 전에 화면을 벗어나면 요청 취소
  }, [crewId])

  // 다른 모임으로 바뀐 직후에는 이전 모임 범위를 쓰지 않아요
  return state.crewId === crewId ? state.areas : null
}
