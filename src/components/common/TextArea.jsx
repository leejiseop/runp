import { useId } from 'react'
import Field from './Field'
import styles from './Field.module.css'

export default function TextArea({ label, hint, error, maxLength, value = '', className = '', ...rest }) {
  const id = useId()
  return (
    <Field id={id} label={label} hint={hint} error={error} maxLength={maxLength} count={value.length}>
      <textarea
        id={id}
        className={`${styles.control} ${styles.textarea} ${error ? styles.invalid : ''} ${className}`}
        maxLength={maxLength}
        value={value}
        {...rest}
      />
    </Field>
  )
}
