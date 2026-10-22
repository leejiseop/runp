import { useState } from 'react'
import Icon from '@/components/icons/Icon'
import Modal from './Modal'
import styles from './SelectSheet.module.css'

/**
 * 버튼을 누르면 바텀시트로 옵션을 고르는 셀렉트 (지역 선택, 정렬 등)
 * @param options  [{ value, label }]
 */
export default function SelectSheet({ title, options, value, onChange, className = '' }) {
  const [open, setOpen] = useState(false)
  const close = () => setOpen(false)
  const selected = options.find((option) => option.value === value)

  const handleSelect = (nextValue) => {
    onChange(nextValue)
    close()
  }

  return (
    <>
      <button
        type="button"
        className={`${styles.trigger} ${className}`}
        onClick={() => setOpen(true)}
        aria-haspopup="dialog"
        aria-label={`${title}: ${selected?.label ?? '선택 안 함'}`}
      >
        <span className={styles.triggerLabel}>{selected?.label ?? title}</span>
        <Icon name="chevronDown" size={18} />
      </button>
      <Modal open={open} onClose={close} title={title}>
        <ul role="listbox" aria-label={title}>
          {options.map((option) => {
            const isSelected = option.value === value
            return (
              <li key={option.value}>
                <button
                  type="button"
                  role="option"
                  aria-selected={isSelected}
                  className={`${styles.option} ${isSelected ? styles.selected : ''}`}
                  onClick={() => handleSelect(option.value)}
                >
                  {option.label}
                  {isSelected && <Icon name="check" size={20} strokeWidth={2.4} />}
                </button>
              </li>
            )
          })}
        </ul>
      </Modal>
    </>
  )
}
