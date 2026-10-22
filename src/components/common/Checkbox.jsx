import Icon from '@/components/icons/Icon'
import styles from './Checkbox.module.css'

/** 체크박스 + 라벨. 라벨 글자를 눌러도 체크돼요. */
export default function Checkbox({ label, checked, onChange }) {
  return (
    <label className={styles.checkbox}>
      <input type="checkbox" className={styles.input} checked={checked} onChange={(e) => onChange(e.target.checked)} />
      <span className={styles.box} aria-hidden="true">
        {checked && <Icon name="check" size={14} strokeWidth={3} />}
      </span>
      {label}
    </label>
  )
}
