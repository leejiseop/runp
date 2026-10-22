import { Link } from 'react-router-dom'
import { PATHS } from '@/constants/navigation'
import styles from './Logo.module.css'

/** RunP 로고. size: sm | md */
export default function Logo({ size = 'md', withTagline = true }) {
  return (
    <Link to={PATHS.HOME} className={`${styles.logo} ${styles[size]}`} aria-label="RunP 홈">
      <span className={styles.wordmark}>
        Run<span className={styles.p}>P</span>
        <svg className={styles.spark} viewBox="0 0 10 14" aria-hidden="true">
          <path d="M2 5 4 1M4 8l5-2M3 11l5 1.5" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" />
        </svg>
      </span>
      {withTagline && (
        <span className={styles.tagline}>
          <span><b>P</b>arty</span>
          <span><b>P</b>ersonal</span>
          <span><b>P</b>rivate</span>
        </span>
      )}
    </Link>
  )
}
