import Icon from '@/components/icons/Icon'
import styles from './Notice.module.css'

/** 안내 박스. tone: warning(노랑) | info(파랑) */
export default function Notice({ title, children, tone = 'warning', icon = 'info' }) {
  return (
    <div className={`${styles.notice} ${styles[tone]}`} role="note">
      <Icon name={icon} size={22} className={styles.icon} />
      <div>
        <p className={styles.title}>{title}</p>
        {children && <p className={styles.body}>{children}</p>}
      </div>
    </div>
  )
}
