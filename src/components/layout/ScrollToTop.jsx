import { useEffect, useRef } from 'react'
import { useLocation } from 'react-router-dom'
import { TAB_ROOT_PATHS } from '@/constants/navigation'

/**
 * 페이지(경로)가 바뀌면 스크롤을 맨 위로
 * 단, 하단 탭 첫 화면끼리 이동할 때는 그대로 둬요 — TabPanels가 탭마다 스크롤 위치를 기억해서 되돌려요
 */
export default function ScrollToTop() {
  const { pathname } = useLocation()
  const prevPathnameRef = useRef(pathname)

  useEffect(() => {
    const isTabSwitch = TAB_ROOT_PATHS.includes(prevPathnameRef.current) && TAB_ROOT_PATHS.includes(pathname)
    prevPathnameRef.current = pathname
    if (!isTabSwitch) window.scrollTo(0, 0)
  }, [pathname])
  return null
}
