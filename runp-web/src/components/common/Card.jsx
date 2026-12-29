import styles from './Card.module.css'

/**
 * 흰 배경 + 둥근 모서리 + 그림자. 모든 카드형 UI의 바탕입니다.
 * @param padding  md(기본 여백) | none(여백 없음 — 안에 이미지·목록을 꽉 채울 때)
 */
export default function Card({ padding = 'md', className = '', children, ...rest }) {
  return (
    <div className={`${styles.card} ${styles[`p-${padding}`]} ${className}`} {...rest}>
      {children}
    </div>
  )
}
