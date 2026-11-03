import { useEffect, useState } from 'react'
import { blockRunTeammate, evaluateRunTeammate, getRunTeammates, unblockRunTeammate } from '@/api/runningTeammates'

// 화면에 보여줄 평가 상태: 'idle'(아직 안 함) · 'sending' · 'done'(평가함) · 'cooldown'(2주 안에 이미 평가) · 'error'
const toInitialState = (teammate) =>
  teammate.myEvaluation ? { status: 'done', evaluation: teammate.myEvaluation } : { status: 'idle', evaluation: null }

/**
 * 같이 뛴 팀원 목록 + 좋아요·싫어요 보내기 + 차단·차단 해제
 * 목록은 화면을 열 때 한 번 불러와요. 이미 평가한 팀원은 서버의 myEvaluation 으로, 차단은 isBlocked 로 상태를 되살려요 (새로고침해도 그대로)
 * 평가와 차단은 서로 따로라서, 차단해도 평가할 수 있어요
 * @returns { teammates, loading, error, reload,
 *            evaluations: { [targetKey]: { status, evaluation } }, evaluate(targetKey, evaluation),
 *            blocks: { [targetKey]: { blocked, status: 'idle' | 'sending' | 'error' } }, toggleBlock(targetKey) }
 */
export default function useRunTeammates(crewId) {
  const [state, setState] = useState({ crewId: null, teammates: [], error: null })
  const [reloadKey, setReloadKey] = useState(0)
  const [evaluations, setEvaluations] = useState({})
  const [blocks, setBlocks] = useState({})

  useEffect(() => {
    let ignore = false
    getRunTeammates(crewId)
      .then((teammates) => {
        if (ignore) return
        setState({ crewId, teammates, error: null })
        setEvaluations(Object.fromEntries(teammates.map((t) => [t.targetKey, toInitialState(t)])))
        setBlocks(Object.fromEntries(teammates.map((t) => [t.targetKey, { blocked: Boolean(t.isBlocked), status: 'idle' }])))
      })
      .catch((error) => {
        if (!ignore) setState({ crewId, teammates: [], error })
      })
    return () => {
      ignore = true
    }
  }, [crewId, reloadKey])

  const reload = () => {
    setState({ crewId: null, teammates: [], error: null })
    setReloadKey((key) => key + 1)
  }

  // 누르면 바로 보내요. 성공하면 고른 값이 고정되고, 409(2주 안에 이미 평가)면 더 누를 수 없게 해요. 그 외 실패는 다시 시도
  const evaluate = async (targetKey, evaluation) => {
    const current = evaluations[targetKey]
    if (current?.status === 'sending' || current?.status === 'done' || current?.status === 'cooldown') return
    setEvaluations((prev) => ({ ...prev, [targetKey]: { status: 'sending', evaluation } }))
    try {
      await evaluateRunTeammate(crewId, targetKey, evaluation)
      setEvaluations((prev) => ({ ...prev, [targetKey]: { status: 'done', evaluation } }))
    } catch (e) {
      const status = e?.status === 409 ? 'cooldown' : 'error'
      setEvaluations((prev) => ({ ...prev, [targetKey]: { status, evaluation: null } }))
    }
  }

  // 같은 버튼으로 차단 ↔ 해제 (확인창 없음 — 잘못 눌러도 한 번 더 누르면 돼요)
  // 409(이미 차단 중)·해제 404(차단 중 아님)는 서버 상태에 맞춰 버튼만 바꿔요. 그 외 실패는 그대로 두고 다시 누를 수 있게
  const toggleBlock = async (targetKey) => {
    const current = blocks[targetKey] ?? { blocked: false, status: 'idle' }
    if (current.status === 'sending') return
    const { blocked } = current
    setBlocks((prev) => ({ ...prev, [targetKey]: { blocked, status: 'sending' } }))
    try {
      if (blocked) await unblockRunTeammate(crewId, targetKey)
      else await blockRunTeammate(crewId, targetKey)
      setBlocks((prev) => ({ ...prev, [targetKey]: { blocked: !blocked, status: 'idle' } }))
    } catch (e) {
      const alreadyThere = blocked ? e?.status === 404 : e?.status === 409
      setBlocks((prev) => ({
        ...prev,
        [targetKey]: alreadyThere ? { blocked: !blocked, status: 'idle' } : { blocked, status: 'error' },
      }))
    }
  }

  const loading = state.crewId !== crewId
  return {
    teammates: loading ? [] : state.teammates,
    loading,
    error: loading ? null : state.error,
    reload,
    evaluations,
    evaluate,
    blocks,
    toggleBlock,
  }
}
