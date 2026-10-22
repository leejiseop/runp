import { Link } from 'react-router-dom'
import Icon from '@/components/icons/Icon'
import styles from './Button.module.css'

/**
 * @param variant  primary | secondary | outline | white | danger | ghost
 * @param size     sm | md | lg
 * @param to       값이 있으면 Link로 렌더링 (페이지 이동용)
 */
export default function Button({
  variant = 'primary',
  size = 'md',
  fullWidth = false,
  leftIcon,
  rightIcon,
  to,
  className = '',
  children,
  ...rest
}) {
  const classes = [styles.button, styles[variant], styles[size], fullWidth && styles.full, className]
    .filter(Boolean)
    .join(' ')
  const iconSize = size === 'sm' ? 16 : 20
  const content = (
    <>
      {leftIcon && <Icon name={leftIcon} size={iconSize} strokeWidth={2.2} />}
      {children}
      {rightIcon && <Icon name={rightIcon} size={iconSize} strokeWidth={2.2} />}
    </>
  )

  if (to) {
    return (
      <Link to={to} className={classes} {...rest}>
        {content}
      </Link>
    )
  }
  return (
    <button type="button" className={classes} {...rest}>
      {content}
    </button>
  )
}
