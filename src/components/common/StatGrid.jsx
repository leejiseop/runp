import Icon from '@/components/icons/Icon'
import Card from './Card'
import styles from './StatGrid.module.css'

/**
 * 숫자 정보를 칸으로 나눠 보여주는 카드 (예: 거리 | 완주)
 * items에 넣은 개수만큼 칸이 생김
 *
 * @param items  [{ label, value, icon?, tone? }]
 *   label : 칸 이름 (작은 회색 글자)
 *   value : 숫자 (큰 글자)
 *   icon  : (안 넣어도 됨) 칸 이름 왼쪽에 붙는 아이콘 이름 (예: 'route')
 *           코스 상세의 거리·완주 칸에 아이콘을 넣으려고 추가함, 안 넣으면 원래처럼 글자만
 *   tone  : (안 넣어도 됨) 숫자 색 - 'primary' 파란색, 'star' 별 색, 안 넣으면 검정
 */
export default function StatGrid({ items }) {
  return (
    <Card className={styles.grid} style={{ '--cols': items.length }}>
      {items.map((item) => (
        <div key={item.label} className={styles.item}>
          <span className={styles.label}>
            {item.icon && <Icon name={item.icon} size={14} />}
            {item.label}
          </span>
          <span className={`${styles.value} ${item.tone ? styles[item.tone] : ''}`}>{item.value}</span>
        </div>
      ))}
    </Card>
  )
}
