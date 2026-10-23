import styles from './BottomCTA.module.css'

/** 하단 탭 바로 위에 붙어 있는 주요 버튼 영역 (스크롤해도 따라옴) */
export default function BottomCTA({ children }) {
  return <div className={styles.cta}>{children}</div>
}
