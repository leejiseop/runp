import { useEffect, useState } from 'react'
import { evaluateRunTeammate, getRunTeammates } from '@/api/runningTeammates'

// 화면에 보여줄 평가 상태: 'idle'(아직 안 함) · 'sending' · 'done'(평가함) · 'cooldown'(2주 안에 이미 평가) · 'error'
const toInitialState = (teammate) =>
  teammate.myEvaluation ? { status: 'done', evaluation: teammate.myEvaluation } : { status: 'idle', evaluation: null }

/**
 * 같이 뛴 팀원 목록 + 좋아요·싫어요 보내기
 * 목록은 화면을 열 때 한 번 불러와요. 이미 평가한 팀원은 서버의 myEvaluation 으로 선택 상태를 되살려요 (새로고침해도 그대로)
 * @returns { teammates, loading, error, reload, evaluations: { [targetKey]: { status, evaluation } }, evaluate(targetKey, evaluation) }
 */
export default function useRunTeammates(crewId) {
  const [state, setState] = useState({ crewId: null, teammates: [], error: null })
  const [reloadKey, setReloadKey] = useState(0)
  const [evaluations, setEvaluations] = useState({})

  useEffect(() => {
    let ignore = false
    getRunTeammates(crewId)
      .then((teammates) => {
        if (ignore) return
        setState({ crewId, teammates, error: null })
        setEvaluations(Object.fromEntries(teammates.map((t) => [t.targetKey, toInitialState(t)])))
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

  const loading = state.crewId !== crewId
  return { teammates: loading ? [] : state.teammates, loading, error: loading ? null : state.error, reload, evaluations, evaluate }
}
