import styles from './MapAttribution.module.css'

/**
 * 코스 썸네일 지도의 출처 표시 (OpenStreetMap, ODbL)
 * 썸네일이 작아서 이미지 안에 넣으면 읽을 수 없어서, 썸네일 목록 근처에 한 번만 보여줘요
 * (OSMF Attribution Guidelines: 한 화면에 지도 이미지가 여러 장이면 한 번이면 충분, 링크로 라이선스 안내)
 */
export default function MapAttribution({ className = '' }) {
  return (
    <p className={`${styles.attribution} ${className}`}>
      지도 데이터{' '}
      <a href="https://www.openstreetmap.org/copyright" target="_blank" rel="noreferrer">
        © OpenStreetMap
      </a>
    </p>
  )
}
