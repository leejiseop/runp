import { Avatar, Badge, Button, Card, SectionHeader } from '@/components/common'
import useRunTeammates from '@/hooks/useRunTeammates'
import styles from './RunTeammates.module.css'

const STATUS_TEXT = {
  sending: '보내는 중…',
  done: '평가를 남겼어요',
  cooldown: '2주 안에 이미 평가한 팀원이에요',
  error: '평가를 보내지 못했어요. 다시 눌러 주세요.',
}

/**
 * 완주 결과의 "같이 뛴 동료": 한 줄에 [아바타] [닉네임 / 차단됨] [좋아요] [싫어요] [차단 아이콘]
 * - 한 명당 하나만, 누르면 바로 보내요. 보내면 고른 버튼이 고정돼요 (수정·취소 없음 — 2주 동안 같은 사람을 다시 평가할 수 없어요)
 * - 팀원이 아직 달리는 중이거나 안 뛰었어도 바로 평가할 수 있어요 (러닝을 끝내야 하는 건 평가하는 나)
 * - 줄 맨 오른쪽 차단 아이콘: 누르면 바로 차단, 한 번 더 누르면 해제 (확인창 없음). 차단 중이면 닉네임 아래 "차단됨"
 *   차단해도 평가는 그대로 할 수 있어요
 * - 목록을 못 불러오면 [다시 시도]. 같이 뛴 팀원이 없으면 칸을 보여주지 않아요
 */
export default function RunTeammates({ crewId }) {
  const { teammates, loading, error, reload, evaluations, evaluate, blocks, toggleBlock } = useRunTeammates(crewId)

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
          const locked = ['sending', 'done', 'cooldown'].includes(state.status)
          const statusText = STATUS_TEXT[state.status]
          const block = blocks[teammate.targetKey] ?? { blocked: false, status: 'idle' }
          return (
            <li key={teammate.targetKey} className={styles.item}>
              <Avatar name={teammate.nickname} size="sm" />
              <div className={styles.who}>
                <span className={styles.nickname}>{teammate.nickname}</span>
                {block.blocked && (
                  <Badge tone="danger" className={styles.blockedTag}>
                    차단됨
                  </Badge>
                )}
                {statusText && (
                  <span className={state.status === 'error' ? styles.errorText : styles.statusText} aria-live="polite">
                    {statusText}
                  </span>
                )}
                {block.status === 'error' && (
                  <span className={styles.errorText} aria-live="polite">
                    {block.blocked ? '해제하지 못했어요. 다시 눌러 주세요.' : '차단하지 못했어요. 다시 눌러 주세요.'}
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
              <BlockButton
                nickname={teammate.nickname}
                blocked={block.blocked}
                disabled={block.status === 'sending'}
                onClick={() => toggleBlock(teammate.targetKey)}
              />
            </li>
          )
        })}
      </ul>
    </Card>
  )
}

/**
 * 차단 아이콘 토글: 차단 안 함 = 테두리만(outline) / 차단 중 = 위험 색 배경 + 흰 아이콘(danger)
 * 아이콘만 있어서 aria-label·title 로 "닉네임 + 지금 누르면 할 일"을 알려주고, aria-pressed 로 차단 중인지 알려줘요
 */
function BlockButton({ nickname, blocked, disabled, onClick }) {
  const label = `${nickname} ${blocked ? '차단 해제' : '차단'}`
  return (
    <Button
      size="sm"
      variant={blocked ? 'danger' : 'outline'}
      className={styles.blockButton}
      aria-label={label}
      aria-pressed={blocked}
      title={label}
      disabled={disabled}
      onClick={onClick}
    >
      <BanIcon />
    </Button>
  )
}

// 차단 아이콘 (원 + 사선). 공통 Icon 에 없어서 이 파일에만 둬요 — 공통 Icon 과 같은 24 격자·선 굵기
function BanIcon() {
  return (
    <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.2" strokeLinecap="round" aria-hidden="true">
      <circle cx="12" cy="12" r="8.5" />
      <path d="M6 18 18 6" />
    </svg>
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
