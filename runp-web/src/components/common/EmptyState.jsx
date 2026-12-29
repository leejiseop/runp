import Icon from '@/components/icons/Icon'
import styles from './EmptyState.module.css'

export default function EmptyState({ icon = 'list', title, description, action }) {
  return (
    <div className={styles.empty}>
      <span className={styles.icon}>
        <Icon name={icon} size={28} />
      </span>
      <p className={styles.title}>{title}</p>
      {description && <p className={styles.description}>{description}</p>}
      {action && <div className={styles.action}>{action}</div>}
    </div>
  )
}
