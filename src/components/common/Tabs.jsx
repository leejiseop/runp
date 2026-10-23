import styles from './Tabs.module.css'

/**
 * 탭 / 필터 칩 공용 컴포넌트
 * @param items    [{ value, label }]
 * @param variant  segment(꽉 찬 세그먼트) | chip(가로 스크롤 칩)
 */
export default function Tabs({ items, value, onChange, variant = 'segment', ariaLabel }) {
  return (
    <div className={`${styles.tabs} ${styles[variant]}`} role="tablist" aria-label={ariaLabel}>
      {items.map((item) => {
        const selected = item.value === value
        return (
          <button
            key={item.value}
            type="button"
            role="tab"
            aria-selected={selected}
            className={`${styles.tab} ${selected ? styles.selected : ''}`}
            onClick={() => onChange(item.value)}
          >
            {item.label}
          </button>
        )
      })}
    </div>
  )
}
