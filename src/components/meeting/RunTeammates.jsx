import { Button, Card, SectionHeader } from '@/components/common'
import useRunTeammates from '@/hooks/useRunTeammates'
import styles from './RunTeammates.module.css'

const STATUS_TEXT = {
  sending: '보내는 중…',
  done: '평가를 남겼어요',
  cooldown: '2주 안에 이미 평가한 팀원이에요',
  error: '평가를 보내지 못했어요. 다시 눌러 주세요.',
}

/**
 * 완주 결과의 "같이 뛴 동료": 팀원마다 닉네임 + [좋아요] [싫어요]
 * - 한 명당 하나만, 누르면 바로 보내요. 보내면 고른 버튼이 고정돼요 (수정·취소 없음 — 2주 동안 같은 사람을 다시 평가할 수 없어요)
 * - 아직 러닝을 끝내지 않은 팀원은 버튼을 끄고 "아직 달리는 중"
 * - 목록을 못 불러오면 [다시 시도]. 같이 뛴 팀원이 없으면 칸을 보여주지 않아요
 */
export default function RunTeammates({ crewId }) {
  const { teammates, loading, error, reload, evaluations, evaluate } = useRunTeammates(crewId)

  if (loading) {
    return (
      <Card className={styles.card}>
        <SectionHeader title="같이 뛴 동료" />
        <p className={styles.hint}>동료 목록을 불러오는 중이에요…</p>
      </Card>
    )
  }

  if (error) {
    return (
      <Card className={styles.card}>
        <SectionHeader title="같이 뛴 동료" />
        <p className={styles.hint}>동료 목록을 불러오지 못했어요.</p>
        <Button variant="outline" size="sm" onClick={reload}>
          다시 시도
        </Button>
      </Card>
    )
  }

  if (teammates.length === 0) return null

  return (
    <Card className={styles.card}>
      <SectionHeader title="같이 뛴 동료" />
      <p className={styles.hint}>함께 달린 동료에게 매너 평가를 남겨 주세요.</p>
      <ul className={styles.list}>
        {teammates.map((teammate) => {
          const state = evaluations[teammate.targetKey] ?? { status: 'idle', evaluation: null }
          const locked = !teammate.finished || ['sending', 'done', 'cooldown'].includes(state.status)
          const statusText = !teammate.finished ? '아직 달리는 중' : STATUS_TEXT[state.status]
          return (
            <li key={teammate.targetKey} className={styles.item}>
              <div className={styles.who}>
                <span className={styles.nickname}>{teammate.nickname}</span>
                {statusText && (
                  <span className={state.status === 'error' ? styles.errorText : styles.statusText} aria-live="polite">
                    {statusText}
                  </span>
                )}
              </div>
              <div className={styles.buttons} role="group" aria-label={`${teammate.nickname} 평가`}>
                <EvaluationButton
                  label="좋아요"
                  selected={state.evaluation === 'LIKE'}
                  disabled={locked}
                  onClick={() => evaluate(teammate.targetKey, 'LIKE')}
                />
                <EvaluationButton
                  label="싫어요"
                  selected={state.evaluation === 'DISLIKE'}
                  disabled={locked}
                  onClick={() => evaluate(teammate.targetKey, 'DISLIKE')}
                />
              </div>
            </li>
          )
        })}
      </ul>
    </Card>
  )
}

// 고른 버튼은 채운 모양(primary), 안 고른 버튼은 테두리(outline). aria-pressed 로 선택 상태를 알려줘요
function EvaluationButton({ label, selected, disabled, onClick }) {
  return (
    <Button
      size="sm"
      variant={selected ? 'primary' : 'outline'}
      className={styles.evalButton}
      aria-pressed={selected}
      disabled={disabled}
      onClick={onClick}
    >
      {label}
    </Button>
  )
}
