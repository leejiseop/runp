import { useEffect } from 'react'

/**
 * 모달·메뉴처럼 화면 위에 뜨는 창에서 사용해요.
 * 열려 있는 동안: ESC 키로 닫기 + 뒤 화면 스크롤 막기
 */
export default function useOverlay(open, onClose) {
  useEffect(() => {
    if (!open) return

    const handleKeyDown = (e) => {
      if (e.key === 'Escape') onClose()
    }
    window.addEventListener('keydown', handleKeyDown)
    document.body.style.overflow = 'hidden'

    // 창이 닫히면(또는 화면을 벗어나면) 원래대로
    return () => {
      window.removeEventListener('keydown', handleKeyDown)
      document.body.style.overflow = ''
    }
  }, [open, onClose])
}
