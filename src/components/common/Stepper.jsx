import IconButton from './IconButton'
import styles from './Stepper.module.css'

/**
 * [-] 숫자 [+] 로 값을 조절하는 입력
 * @param step    한 번 누를 때 바뀌는 크기 (기본 1, 예: 매너점수 제한은 5)
 * @param size    md(기본) | sm(좁은 칸에 넣는 작은 버튼)
 * @param format  화면에 보여줄 글자로 바꾸는 함수 (예: (v) => `${v}분`)
 */
export default function Stepper({ label, value, min, max, onChange, step = 1, size = 'md', format = String }) {
  const buttonSize = size === 'sm' ? 16 : 24
  return (
    <div className={`${styles.stepper} ${styles[size]}`} role="group" aria-label={label}>
      <IconButton
        icon="minus"
        size={buttonSize}
        label={`${label} 줄이기`}
        onClick={() => onChange(Math.max(value - step, min))}
        disabled={value <= min}
        className={styles.button}
      />
      <span className={styles.value} aria-live="polite">
        {format(value)}
      </span>
      <IconButton
        icon="plus"
        size={buttonSize}
        label={`${label} 늘리기`}
        onClick={() => onChange(Math.min(value + step, max))}
        disabled={value >= max}
        className={styles.button}
      />
    </div>
  )
}
