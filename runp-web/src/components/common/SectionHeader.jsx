import { Link } from 'react-router-dom'
import Icon from '@/components/icons/Icon'
import styles from './SectionHeader.module.css'

export default function SectionHeader({ title, moreTo, moreLabel = '전체보기' }) {
  return (
    <div className={styles.header}>
      <h2 className={styles.title}>{title}</h2>
      {moreTo && (
        <Link to={moreTo} className={styles.more}>
          {moreLabel}
          <Icon name="chevronRight" size={16} />
        </Link>
      )}
    </div>
  )
}
