import useOverlay from '@/hooks/useOverlay'
import IconButton from './IconButton'
import styles from './Modal.module.css'

/**
 * 아래에서 올라오는 모달 (바텀시트)
 * @param size  auto(내용만큼) | full(화면 거의 전체)
 */
export default function Modal({ open, onClose, title, size = 'auto', footer, children }) {
  useOverlay(open, onClose)
  if (!open) return null

  return (
    <div className={styles.root}>
      <div className={styles.backdrop} onClick={onClose} />
      <div className={`${styles.sheet} ${styles[size]}`} role="dialog" aria-modal="true" aria-label={title}>
        <div className={styles.header}>
          <h2 className={styles.title}>{title}</h2>
          <IconButton icon="close" label="닫기" onClick={onClose} className={styles.close} />
        </div>
        <div className={styles.body}>{children}</div>
        {footer && <div className={styles.footer}>{footer}</div>}
      </div>
    </div>
  )
}
