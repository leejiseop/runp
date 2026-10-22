import styles from './TagChip.module.css'

/** 눌러서 고르는 태그 버튼 (여러 개 고를 수 있는 태그 선택용) */
export default function TagChip({ label, selected, onClick, disabled = false }) {
  return (
    <button
      type="button"
      className={`${styles.chip} ${selected ? styles.selected : ''}`}
      onClick={onClick}
      aria-pressed={selected}
      disabled={disabled}
    >
      {label}
    </button>
  )
}
