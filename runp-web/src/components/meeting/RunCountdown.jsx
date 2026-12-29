import { useEffect, useState } from 'react'
import useWakeLock from '@/hooks/useWakeLock'
import styles from './RunCountdown.module.css'

const TICK_MS = 100 // 숫자가 바뀌는 순간을 놓치지 않을 만큼 자주 확인해요

/**
 * 출발 카운트다운 (전체 화면 3 → 2 → 1)
 * 끝나는 시각(endsAtMs, 기기 시각)을 기준으로 남은 초를 계산해서, 새로고침 뒤에도 남은 숫자부터 이어서 보여줘요
 * 일시정지·종료 버튼은 없어요 (서버 시작은 이미 끝났고, 카운트다운이 끝나면 진행 화면이 나와요)
 *
 * @param endsAtMs  카운트다운이 끝나는 기기 시각(ms)
 * @param onDone    카운트다운이 끝났을 때 한 번 불러요
 */
export default function RunCountdown({ endsAtMs, onDone }) {
  useWakeLock() // 카운트다운 중에도 화면이 꺼지지 않게 (지원하지 않는 브라우저는 조용히 넘어가요)
  const [now, setNow] = useState(() => Date.now())
  const secondsLeft = Math.max(0, Math.ceil((endsAtMs - now) / 1000))

  useEffect(() => {
    if (secondsLeft === 0) {
      onDone()
      return undefined
    }
    const timer = setInterval(() => setNow(Date.now()), TICK_MS)
    return () => clearInterval(timer)
  }, [secondsLeft, onDone])

  return (
    <div className={styles.overlay}>
      <p className={styles.caption}>곧 출발해요</p>
      {/* 숫자가 바뀔 때마다 스크린리더가 읽어요. key 로 숫자마다 애니메이션을 다시 시작해요 */}
      <p className={styles.number} role="status" aria-live="assertive" aria-atomic="true">
        <span key={secondsLeft} className={styles.pop}>
          {secondsLeft}
        </span>
      </p>
    </div>
  )
}
