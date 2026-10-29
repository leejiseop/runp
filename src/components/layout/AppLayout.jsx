import { Outlet, useLocation, useNavigate, useNavigationType, useSearchParams } from 'react-router-dom'
import BottomNav from './BottomNav'
import Header from './Header'
import MoreMenu from './MoreMenu'
import styles from './AppLayout.module.css'

/**
 * 모든 화면의 공통 틀: [헤더] + [페이지 내용] + [하단 탭] + [더보기 메뉴]
 * - showHeader=true  : 탭 화면 (로고 + 햄버거 버튼)
 * - showHeader=false : 하위 화면 (각 페이지에서 <SubHeader title="..." /> 사용)
 * - children을 주면 <Outlet /> 대신 그걸 보여줘요 (탭 화면: <TabPanels />).
 *   이때는 화면 높이에 고정되고, 스크롤은 TabPanels 의 탭 화면마다 따로 해요
 */
export default function AppLayout({ showHeader = true, children }) {
  const navigate = useNavigate()
  const location = useLocation()
  const navigationType = useNavigationType() // 'PUSH'(새로 이동) | 'POP'(뒤로/앞으로 가기) | 'REPLACE'
  const [searchParams, setSearchParams] = useSearchParams()

  // 더보기 메뉴가 열려 있는지는 주소(?menu=open)로 관리해요.
  // → 메뉴를 열면 방문 기록이 한 칸 쌓여서, 메뉴 항목(이용안내 등)에서 뒤로 가기를 누르면 메뉴가 열린 화면으로 돌아와요.
  const menuOpen = searchParams.get('menu') === 'open'

  const openMenu = () => setSearchParams({ menu: 'open' }, { state: { openedByMenuButton: true } })

  const closeMenu = () => {
    // 햄버거 버튼으로 연 경우: 뒤로 가기 = 메뉴 열기 전 화면
    if (location.state?.openedByMenuButton) navigate(-1)
    // 주소로 바로 들어온 경우(새로고침 등): 뒤로 갈 곳이 없으니 주소에서 menu만 지움
    else setSearchParams({}, { replace: true })
  }

  return (
    <div className={`${styles.app} ${children ? styles.tabLayout : ''}`}>
      {showHeader && <Header onMenuClick={openMenu} />}
      <main className={`${styles.main} ${showHeader ? '' : styles.noHeader} ${children ? styles.tabMain : ''}`}>
        {children ?? <Outlet />}
      </main>
      <BottomNav />
      {/* 뒤로 가기로 메뉴 화면에 돌아온 경우엔 애니메이션 없이 바로 보여줘요 (뒤 화면이 비쳐 보이지 않게) */}
      <MoreMenu open={menuOpen} onClose={closeMenu} animate={navigationType !== 'POP'} />
    </div>
  )
}
