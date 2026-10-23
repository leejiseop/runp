import Icon from '@/components/icons/Icon'
import styles from './StatItem.module.css'

/** 아이콘 + 값 (예: 5.0km, 6'30", 4/6) */
export default function StatItem({ icon, children }) {
  return (
    <span className={styles.stat}>
      <Icon name={icon} size={16} />
      {children}
    </span>
  )
}
