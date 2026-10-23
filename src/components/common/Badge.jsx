import styles from './Badge.module.css'

/**
 * @param tone     primary | gray | danger | success
 * @param variant  solid | soft
 */
export default function Badge({ tone = 'primary', variant = 'solid', className = '', children }) {
  return <span className={`${styles.badge} ${styles[`${variant}-${tone}`]} ${className}`}>{children}</span>
}
