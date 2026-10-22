import { useState } from 'react'
import { Outlet } from 'react-router-dom'
import BottomNav from './BottomNav'
import Header from './Header'
import MoreMenu from './MoreMenu'
import styles from './AppLayout.module.css'

/**
 * 모든 화면의 공통 틀: [헤더] + [페이지 내용] + [하단 탭] + [더보기 메뉴]
 * - showHeader=true  : 탭 화면 (로고 + 햄버거 버튼)
 * - showHeader=false : 하위 화면 (각 페이지에서 <SubHeader title="..." /> 사용)
 */
export default function AppLayout({ showHeader = true }) {
  const [menuOpen, setMenuOpen] = useState(false)
  const closeMenu = () => setMenuOpen(false)

  return (
    <div className={styles.app}>
      {showHeader && <Header onMenuClick={() => setMenuOpen(true)} />}
      <main className={`${styles.main} ${showHeader ? '' : styles.noHeader}`}>
        <Outlet />
      </main>
      {/* 메뉴가 열린 상태에서 하단 탭을 눌러도 메뉴가 닫히도록 */}
      <BottomNav onTabClick={closeMenu} />
      <MoreMenu open={menuOpen} onClose={closeMenu} />
    </div>
  )
}
