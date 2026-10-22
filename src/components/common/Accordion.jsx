import { useState } from 'react'
import Icon from '@/components/icons/Icon'
import styles from './Accordion.module.css'

/** 접고 펼치는 카드. 더보기 메뉴 그룹, 자주 묻는 질문 등에 사용합니다. */
export default function Accordion({ title, icon, defaultOpen = false, children }) {
  const [open, setOpen] = useState(defaultOpen)

  return (
    <section className={styles.accordion}>
      <button type="button" className={styles.header} onClick={() => setOpen(!open)} aria-expanded={open}>
        {icon && (
          <span className={styles.icon}>
            <Icon name={icon} size={26} />
          </span>
        )}
        <span className={`${styles.title} ${icon ? styles.titleLarge : ''}`}>{title}</span>
        <Icon name="chevronDown" size={22} strokeWidth={2.2} className={`${styles.chevron} ${open ? styles.chevronUp : ''}`} />
      </button>
      {open && <div className={styles.content}>{children}</div>}
    </section>
  )
}
