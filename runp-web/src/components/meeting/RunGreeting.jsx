import { BottomCTA, Button, Card, Notice, StatGrid } from '@/components/common'
import SubHeader from '@/components/layout/SubHeader'
import styles from './RunGreeting.module.css'

/**
 * 출발 인사 화면: [러닝 시작] → 여기서 내 모임 닉네임을 보고 팀원들과 인사 → [출발하기] 를 눌러야 서버에 시작을 요청해요
 * [출발하기] 를 켜는 조건은 [러닝 시작] 과 같아요 (시간 + 출발지 반경 안). 벗어나면 꺼지고 이유를 보여줘요
 *
 * @param nickname          이 모임에서 내 랜덤 닉네임 (준비 정보 myNickname). 없으면(서버 배포 전 등) 안내 문구로 대신해요
 * @param distanceToStartM  출발지까지 거리(m) | null(위치 확인 중)
 * @param radiusM           출발 반경(m)
 * @param blockedReason     출발할 수 없는 이유 문구 | null
 * @param blockedTitle      이유 안내의 제목
 * @param gpsError          위치 오류 문구 | null
 * @param error             시작 요청 실패 문구 | ''
 * @param submitting        시작 요청 중인지
 * @param onStart           [출발하기]
 * @param onBack            [뒤로] — 준비 화면으로
 */
export default function RunGreeting({
  nickname,
  distanceToStartM,
  radiusM,
  blockedReason,
  blockedTitle,
  gpsError,
  error,
  submitting,
  onStart,
  onBack,
}) {
  const inRange = distanceToStartM !== null && distanceToStartM <= radiusM

  return (
    <>
      <SubHeader title="러닝 시작" />
      <div className={styles.page}>
        <Card className={styles.greeting}>
          {nickname ? (
            <p className={styles.nickname}>
              당신의 닉네임은 <strong>{nickname}</strong>입니다
            </p>
          ) : (
            <p className={styles.nickname}>모임 닉네임은 모임방 참가자 목록에서 확인할 수 있어요</p>
          )}
          <p className={styles.message}>팀원들과 인사해주세요</p>
        </Card>

        <StatGrid
          items={[
            {
              label: '출발지까지',
              value: distanceToStartM === null ? '-' : `${Math.round(distanceToStartM)}m`,
              tone: inRange ? 'primary' : undefined,
            },
            { label: '시작 가능 범위', value: `${radiusM}m 안` },
          ]}
        />

        <p className={styles.hint}>달리는 동안 화면을 끄거나 다른 앱으로 가면 자동으로 일시정지돼요</p>

        {gpsError && <Notice title="위치 정보를 가져올 수 없어요">{gpsError}</Notice>}
        {blockedReason && (
          <Notice tone="info" title={blockedTitle}>
            {blockedReason}
          </Notice>
        )}
        {error && <Notice title="러닝을 시작하지 못했어요">{error}</Notice>}
      </div>

      <BottomCTA>
        <div className={styles.buttons}>
          <Button size="lg" variant="outline" onClick={onBack} disabled={submitting}>
            뒤로
          </Button>
          <Button size="lg" fullWidth leftIcon="play" onClick={onStart} disabled={Boolean(blockedReason) || submitting}>
            {submitting ? '출발하는 중…' : '출발하기'}
          </Button>
        </div>
      </BottomCTA>
    </>
  )
}
