import { useId } from 'react'
import Icon from '@/components/icons/Icon'
import Field from './Field'
import styles from './Field.module.css'

export default function Input({ label, hint, error, leftIcon, className = '', ...rest }) {
  const id = useId()
  return (
    <Field id={id} label={label} hint={hint} error={error}>
      <div className={styles.controlWrap}>
        {leftIcon && <Icon name={leftIcon} size={20} className={styles.controlIcon} />}
        <input
          id={id}
          className={`${styles.control} ${leftIcon ? styles.withIcon : ''} ${error ? styles.invalid : ''} ${className}`}
          {...rest}
        />
      </div>
    </Field>
  )
}
