import Card from './Card'
import styles from './StatGrid.module.css'

/**
 * 라벨 + 큰 숫자를 가로로 나열하는 카드 (거리 / 예상 시간 / 완주 / 별점 등)
 * @param items  [{ label, value, tone?: 'primary' | 'star' }]
 */
export default function StatGrid({ items }) {
  return (
    <Card className={styles.grid} style={{ '--cols': items.length }}>
      {items.map((item) => (
        <div key={item.label} className={styles.item}>
          <span className={styles.label}>{item.label}</span>
          <span className={`${styles.value} ${item.tone ? styles[item.tone] : ''}`}>{item.value}</span>
        </div>
      ))}
    </Card>
  )
}
