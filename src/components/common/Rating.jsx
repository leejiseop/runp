import Icon from '@/components/icons/Icon'
import styles from './Rating.module.css'

/** 별점 표시 (읽기 전용) */
export default function Rating({ value, size = 16, showValue = false }) {
  const rounded = Math.round(value)
  return (
    <span className={styles.rating} role="img" aria-label={`별점 ${value.toFixed(1)}점`}>
      {[1, 2, 3, 4, 5].map((n) => (
        <Icon key={n} name="star" size={size} strokeWidth={1.5} filled className={n <= rounded ? styles.on : styles.off} />
      ))}
      {showValue && <span className={styles.value}>{value.toFixed(1)}</span>}
    </span>
  )
}
