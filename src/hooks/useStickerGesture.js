import { useEffect, useRef } from 'react'
import { CARD_SIZE, STICKER_BASE_WIDTH } from '@/utils/runShareImage'

const MIN_SCALE = 0.4
const MAX_SCALE = 2
const WHEEL_COMMIT_DELAY_MS = 250 // 휠을 멈추고 이만큼 지나면 끝난 것으로

const clamp = (value, min, max) => Math.min(Math.max(value, min), max)

/** 스티커 가운데가 사진 밖으로 나가지 않게, 배율은 0.4~2배로 */
const clampTransform = ({ x, y, scale, rotation }) => ({
  x: clamp(x, 0, CARD_SIZE.width),
  y: clamp(y, 0, CARD_SIZE.height),
  scale: clamp(scale, MIN_SCALE, MAX_SCALE),
  rotation,
})

/**
 * 스티커 위치(카드 기준 px) → CSS
 * 위치·너비를 %로 줘서 미리보기 크기가 몇 px이든 최종 이미지(1080×1350)와 같은 자리에 보여요.
 */
export const toStickerStyle = ({ x, y, scale, rotation }) => ({
  left: `${(x / CARD_SIZE.width) * 100}%`,
  top: `${(y / CARD_SIZE.height) * 100}%`,
  width: `${(STICKER_BASE_WIDTH / CARD_SIZE.width) * 100}%`,
  transform: `translate(-50%, -50%) rotate(${rotation}rad) scale(${scale})`,
})

/**
 * 사진 위 스티커 옮기기: 한 손가락 끌기 · 두 손가락 크기·회전 (PC: 마우스 끌기 · 휠 크기 · Shift+휠 회전)
 * - 사진(stage) 어디를 잡아도 스티커가 움직여요. 스티커가 작아져도 잡기 쉽게.
 * - 움직이는 동안은 React state를 바꾸지 않고 스티커 요소의 style만 직접 바꿔요 (1초에 60번 다시 그리지 않게).
 *   손을 다 떼면 onCommit(최종 위치)를 한 번 불러요 → 그때 저장용 이미지를 다시 만들어요.
 *
 * @param value     지금 위치 { x, y, scale, rotation } (state)
 * @param onCommit  손을 뗐을 때 최종 위치를 받는 함수 (보통 setState)
 * @param enabled   false면 아무 동작도 안 해요 (사진이 없을 때 등)
 */
export default function useStickerGesture({ stageRef, stickerRef, value, onCommit, enabled = true }) {
  const currentRef = useRef(value) // 지금 화면에 보이는 위치 (움직이는 중엔 state보다 앞서 있음)
  const activeRef = useRef(false) // 움직이는 중인지
  const onCommitRef = useRef(onCommit)

  useEffect(() => {
    onCommitRef.current = onCommit
  }, [onCommit])

  // 바깥에서 위치가 바뀌면(처음 위치로 등) 따라가요. 움직이는 중엔 화면 쪽 값이 최신이라 그대로 둬요.
  useEffect(() => {
    if (!activeRef.current) currentRef.current = value
  }, [value])

  useEffect(() => {
    const stage = stageRef.current
    if (!enabled || !stage) return

    const pointers = new Map() // pointerId → 카드 기준 좌표 { x, y }
    let start = null // 기준: 손가락 수가 바뀔 때마다 다시 잡아요 (안 그러면 손가락 하나를 뗄 때 스티커가 튀어요)
    let wheelTimer = null

    // 화면 좌표 → 카드(1080×1350) 기준 좌표
    const toCardPoint = (event) => {
      const rect = stage.getBoundingClientRect()
      return {
        x: ((event.clientX - rect.left) / rect.width) * CARD_SIZE.width,
        y: ((event.clientY - rect.top) / rect.height) * CARD_SIZE.height,
      }
    }

    const apply = (next) => {
      currentRef.current = clampTransform(next)
      Object.assign(stickerRef.current.style, toStickerStyle(currentRef.current))
    }

    const commit = () => {
      activeRef.current = false
      onCommitRef.current(currentRef.current)
    }

    const rebase = () => {
      const ids = [...pointers.keys()].slice(0, 2)
      start = { transform: currentRef.current, ids, points: ids.map((id) => pointers.get(id)) }
    }

    const handleMove = () => {
      const [a0, b0] = start.points
      const a = pointers.get(start.ids[0])
      const t = start.transform

      // 한 손가락: 움직인 만큼 옮기기
      if (start.ids.length === 1) {
        apply({ ...t, x: t.x + a.x - a0.x, y: t.y + a.y - a0.y })
        return
      }

      // 두 손가락: 벌린 만큼 크기, 돌린 만큼 회전
      const b = pointers.get(start.ids[1])
      const scale = clamp((t.scale * Math.hypot(b.x - a.x, b.y - a.y)) / (Math.hypot(b0.x - a0.x, b0.y - a0.y) || 1), MIN_SCALE, MAX_SCALE)
      const ratio = scale / t.scale
      const angle = Math.atan2(b.y - a.y, b.x - a.x) - Math.atan2(b0.y - a0.y, b0.x - a0.x)
      // 처음 두 손가락 가운데에 있던 스티커 지점이 계속 손가락 가운데에 오도록 (가운데 기준으로 키우고 돌리기)
      const mid0 = { x: (a0.x + b0.x) / 2, y: (a0.y + b0.y) / 2 }
      const mid = { x: (a.x + b.x) / 2, y: (a.y + b.y) / 2 }
      const vx = t.x - mid0.x
      const vy = t.y - mid0.y
      const cos = Math.cos(angle)
      const sin = Math.sin(angle)
      apply({
        x: mid.x + ratio * (vx * cos - vy * sin),
        y: mid.y + ratio * (vx * sin + vy * cos),
        scale,
        rotation: t.rotation + angle,
      })
    }

    const handlePointerDown = (event) => {
      if (event.pointerType === 'mouse' && event.button !== 0) return
      event.preventDefault()
      stage.setPointerCapture(event.pointerId) // 손가락이 사진 밖으로 나가도 계속 따라오게
      pointers.set(event.pointerId, toCardPoint(event))
      activeRef.current = true
      rebase()
    }

    const handlePointerMove = (event) => {
      if (!pointers.has(event.pointerId)) return
      pointers.set(event.pointerId, toCardPoint(event))
      handleMove()
    }

    const handlePointerUp = (event) => {
      if (!pointers.delete(event.pointerId)) return
      if (pointers.size > 0) rebase()
      else commit()
    }

    const handleWheel = (event) => {
      event.preventDefault() // 페이지 스크롤 막기
      activeRef.current = true
      const t = currentRef.current
      const delta = event.deltaY || event.deltaX // Shift+휠은 브라우저에 따라 deltaX로 와요
      apply(event.shiftKey ? { ...t, rotation: t.rotation + delta * 0.004 } : { ...t, scale: t.scale * Math.exp(-delta * 0.0015) })
      clearTimeout(wheelTimer)
      wheelTimer = setTimeout(commit, WHEEL_COMMIT_DELAY_MS)
    }

    // iOS Safari: 두 손가락 제스처로 화면 전체가 확대되지 않게 (CSS touch-action: none과 함께)
    const preventGesture = (event) => event.preventDefault()

    stage.addEventListener('pointerdown', handlePointerDown)
    stage.addEventListener('pointermove', handlePointerMove)
    stage.addEventListener('pointerup', handlePointerUp)
    stage.addEventListener('pointercancel', handlePointerUp)
    stage.addEventListener('wheel', handleWheel, { passive: false })
    stage.addEventListener('gesturestart', preventGesture)
    return () => {
      stage.removeEventListener('pointerdown', handlePointerDown)
      stage.removeEventListener('pointermove', handlePointerMove)
      stage.removeEventListener('pointerup', handlePointerUp)
      stage.removeEventListener('pointercancel', handlePointerUp)
      stage.removeEventListener('wheel', handleWheel)
      stage.removeEventListener('gesturestart', preventGesture)
      clearTimeout(wheelTimer)
      activeRef.current = false
    }
  }, [enabled, stageRef, stickerRef])
}
