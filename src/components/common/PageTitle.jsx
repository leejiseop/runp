import styles from './PageTitle.module.css'

export default function PageTitle({ title, description }) {
  return (
    <div className={styles.wrap}>
      <h1 className={styles.title}>{title}</h1>
      {description && <p className={styles.description}>{description}</p>}
    </div>
  )
}
