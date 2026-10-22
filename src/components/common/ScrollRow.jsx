import styles from './ScrollRow.module.css'

/** 화면 끝까지 이어지는 가로 스크롤 목록 */
export default function ScrollRow({ itemWidth = '78%', children }) {
  return (
    <div className={styles.row} style={{ '--item-width': itemWidth }}>
      {children}
    </div>
  )
}
