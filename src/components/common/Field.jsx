import styles from './Field.module.css'

// Input / TextArea가 공유하는 라벨·도움말·에러 영역
export default function Field({ id, label, hint, error, count, maxLength, children }) {
  return (
    <div className={styles.field}>
      {(label || maxLength) && (
        <div className={styles.labelRow}>
          {label && (
            <label htmlFor={id} className={styles.label}>
              {label}
            </label>
          )}
          {maxLength && (
            <span className={styles.counter}>
              {count}/{maxLength}
            </span>
          )}
        </div>
      )}
      {children}
      {error ? <p className={styles.error}>{error}</p> : hint && <p className={styles.hint}>{hint}</p>}
    </div>
  )
}
