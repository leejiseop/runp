import { Link } from 'react-router-dom'
import logoImage from '@/assets/logo.png'
import { PATHS } from '@/constants/navigation'
import styles from './Logo.module.css'

/** RunP 로고 (누르면 홈으로). size: sm | md */
export default function Logo({ size = 'md' }) {
  return (
    <Link to={PATHS.HOME} className={styles.logo} aria-label="RunP 홈">
      <img src={logoImage} alt="RunP" className={styles[size]} />
    </Link>
  )
}
