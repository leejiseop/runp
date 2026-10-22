import { Link } from 'react-router-dom'
import Icon from '@/components/icons/Icon'
import styles from './ListItem.module.css'

/**
 * 한 줄짜리 목록 항목. to가 있으면 링크, onClick이 있으면 버튼으로 동작합니다.
 * @param right  오른쪽에 표시할 요소 (Badge 등). 없고 클릭 가능하면 > 화살표 표시
 */
export default function ListItem({ title, description, icon, right, to, onClick }) {
  const clickable = Boolean(to || onClick)
  const content = (
    <>
      {icon && (
        <span className={styles.icon}>
          <Icon name={icon} size={20} />
        </span>
      )}
      <span className={styles.body}>
        <span className={styles.title}>{title}</span>
        {description && <span className={styles.description}>{description}</span>}
      </span>
      {right}
      {!right && clickable && <Icon name="chevronRight" size={20} className={styles.chevron} />}
    </>
  )

  if (to) {
    return (
      <Link to={to} className={`${styles.item} ${styles.clickable}`} onClick={onClick}>
        {content}
      </Link>
    )
  }
  if (onClick) {
    return (
      <button type="button" className={`${styles.item} ${styles.clickable}`} onClick={onClick}>
        {content}
      </button>
    )
  }
  return <div className={styles.item}>{content}</div>
}
