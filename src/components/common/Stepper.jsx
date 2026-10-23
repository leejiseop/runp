import IconButton from './IconButton'
import styles from './Stepper.module.css'

/** [-] 숫자 [+] 로 값을 조절하는 입력 */
export default function Stepper({ label, value, min, max, onChange }) {
  return (
    <div className={styles.stepper} role="group" aria-label={label}>
      <IconButton
        icon="minus"
        label={`${label} 줄이기`}
        onClick={() => onChange(value - 1)}
        disabled={value <= min}
        className={styles.button}
      />
      <span className={styles.value} aria-live="polite">
        {value}
      </span>
      <IconButton
        icon="plus"
        label={`${label} 늘리기`}
        onClick={() => onChange(value + 1)}
        disabled={value >= max}
        className={styles.button}
      />
    </div>
  )
}
