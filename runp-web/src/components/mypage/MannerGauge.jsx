import Icon from '@/components/icons/Icon'
import { MAX_MANNER_SCORE as MAX_SCORE, MIN_MANNER_SCORE as MIN_SCORE } from '@/constants/user'
import styles from './MannerGauge.module.css'

// 반원 위의 점 위치 계산: ratio 0 = 왼쪽 끝, 1 = 오른쪽 끝
const CENTER_X = 100
const CENTER_Y = 100
const RADIUS = 80

/** 매너점수 반원 게이지 */
export default function MannerGauge({ score }) {
  const ratio = Math.min(Math.max((score - MIN_SCORE) / (MAX_SCORE - MIN_SCORE), 0), 1)
  const knobX = CENTER_X - RADIUS * Math.cos(Math.PI * ratio)
  const knobY = CENTER_Y - RADIUS * Math.sin(Math.PI * ratio)
  const arc = `M ${CENTER_X - RADIUS} ${CENTER_Y} A ${RADIUS} ${RADIUS} 0 0 1 ${CENTER_X + RADIUS} ${CENTER_Y}`

  return (
    <div className={styles.gauge} role="img" aria-label={`매너점수 ${score}점 (최대 ${MAX_SCORE}점)`}>
      <svg viewBox="0 0 200 112">
        {/* 회색 바탕 반원 */}
        <path d={arc} className={styles.track} />
        {/* 파란 진행 반원: pathLength=100으로 두면 ratio*100 만큼만 그려요 */}
        <path d={arc} className={styles.progress} pathLength="100" strokeDasharray={`${ratio * 100} 100`} />
        <circle cx={knobX} cy={knobY} r="6" className={styles.knob} />
      </svg>

      <div className={styles.center}>
        <Icon name="heart" size={26} filled className={styles.heart} />
        <strong className={styles.score}>{score}</strong>
        <span className={styles.unit}>매너점수</span>
      </div>

      <div className={styles.range}>
        <span>{MIN_SCORE}</span>
        <span>{MAX_SCORE}</span>
      </div>
    </div>
  )
}
