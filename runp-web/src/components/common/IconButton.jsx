import Icon from '@/components/icons/Icon'
import styles from './IconButton.module.css'

/** 아이콘만 있는 40x40 버튼. label은 스크린리더용이라 꼭 넣어주세요. */
export default function IconButton({ icon, label, size = 24, filled = false, className = '', ...rest }) {
  return (
    <button type="button" className={`${styles.button} ${className}`} aria-label={label} {...rest}>
      <Icon name={icon} size={size} filled={filled} />
    </button>
  )
}
