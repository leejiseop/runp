import styles from './Avatar.module.css'

/** 프로필 동그라미 (사진 기능 전까지는 이름 첫 글자) . size: sm | md | lg */
export default function Avatar({ name, size = 'md' }) {
  return (
    <span className={`${styles.avatar} ${styles[size]}`} aria-hidden="true">
      {name[0]}
    </span>
  )
}
