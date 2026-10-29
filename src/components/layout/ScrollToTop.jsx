import { useEffect } from 'react'
import { useLocation } from 'react-router-dom'

/** 페이지(경로)가 바뀌면 스크롤을 맨 위로 */
export default function ScrollToTop() {
  const { pathname } = useLocation()
  useEffect(() => {
    window.scrollTo(0, 0)
  }, [pathname])
  return null
}
