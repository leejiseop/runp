import { Badge, Card } from '@/components/common'
import { formatDotDate, formatElapsed, formatPace } from '@/utils/format'
import styles from './RunRecordCard.module.css'

/**
 * 모임 러닝 완주 기록 카드: 완주 배지 + 날짜 · 코스 이름 · 거리 · 평균 페이스 · 이동 시간
 * 값은 모두 서버 종료 응답 그대로예요 (거리·시간은 일시정지를 뺀 값, 페이스는 서버가 계산한 초/km)
 *
 * @param endedAt             종료 시각 (ISO)
 * @param courseName          코스 이름 (불러오는 중·실패면 null)
 * @param distanceMeters      거리 (m)
 * @param elapsedSeconds      이동 시간 (초)
 * @param averagePaceSeconds  평균 페이스 (초/km) | null
 */
export default function RunRecordCard({ endedAt, courseName, distanceMeters, elapsedSeconds, averagePaceSeconds }) {
  const rows = [
    { label: '날짜', value: formatDotDate(endedAt) },
    { label: '코스', value: courseName ?? '모임 러닝' },
    { label: '거리', value: `${(distanceMeters / 1000).toFixed(2)}km` },
    { label: '평균 페이스', value: averagePaceSeconds ? `${formatPace(averagePaceSeconds)}/km` : `-'--"` },
    { label: '이동 시간', value: formatElapsed(elapsedSeconds) },
  ]

  return (
    <Card className={styles.card}>
      <Badge tone="success">완주</Badge>
      <dl className={styles.list}>
        {rows.map((row) => (
          <div key={row.label} className={styles.row}>
            <dt>{row.label}</dt>
            <dd>{row.value}</dd>
          </div>
        ))}
      </dl>
    </Card>
  )
}
