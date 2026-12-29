import { useRef, useState } from 'react'
import Icon from '@/components/icons/Icon'
import styles from './SlideToUnlock.module.css'

const UNLOCK_RATIO = 0.9 // 끝까지(90% 이상) 밀어야 풀려요. 덜 밀고 놓으면 제자리로

/**
 * 밀어서 잠금 해제 (GPS 코스 기록 화면의 화면 잠금)
 * 손잡이를 오른쪽 끝까지 밀면 onUnlock 을 불러요. 키보드는 Enter/Space 로 풀 수 있어요.
 * @param label  트랙 가운데 안내 문구
 */
export default function SlideToUnlock({ onUnlock, label = '밀어서 잠금 해제' }) {
  const trackRef = useRef(null)
  const thumbRef = useRef(null)
  const dragRef = useRef(null) // 끄는 중: { startX, maxX }
  const [offsetX, setOffsetX] = useState(0) // 손잡이가 밀린 거리(px)
  const [isDragging, setIsDragging] = useState(false)

  const handlePointerDown = (event) => {
    const maxX = trackRef.current.clientWidth - thumbRef.current.offsetWidth - 8 // 8: 트랙 안쪽 여백(좌우 4px)
    dragRef.current = { startX: event.clientX, maxX }
    setIsDragging(true)
    event.currentTarget.setPointerCapture(event.pointerId) // 손가락이 손잡이 밖으로 나가도 계속 따라와요
  }

  const handlePointerMove = (event) => {
    const drag = dragRef.current
    if (!drag) return
    setOffsetX(Math.min(Math.max(event.clientX - drag.startX, 0), drag.maxX))
  }

  const handlePointerEnd = () => {
    const drag = dragRef.current
    if (!drag) return
    dragRef.current = null
    setIsDragging(false)
    if (offsetX >= drag.maxX * UNLOCK_RATIO) onUnlock()
    setOffsetX(0)
  }

  const handleKeyDown = (event) => {
    if (event.key === 'Enter' || event.key === ' ') {
      event.preventDefault()
      onUnlock()
    }
  }

  return (
    <div ref={trackRef} className={styles.track}>
      <span className={styles.label} style={{ opacity: Math.max(0, 1 - offsetX / 120) }}>
        {label}
      </span>
      <button
        ref={thumbRef}
        type="button"
        className={`${styles.thumb} ${isDragging ? styles.dragging : ''}`}
        style={{ transform: `translateX(${offsetX}px)` }}
        aria-label={label}
        onPointerDown={handlePointerDown}
        onPointerMove={handlePointerMove}
        onPointerUp={handlePointerEnd}
        onPointerCancel={handlePointerEnd}
        onKeyDown={handleKeyDown}
      >
        <Icon name="lock" size={32} />
      </button>
    </div>
  )
}
