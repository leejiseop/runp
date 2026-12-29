import { Link, useLocation } from 'react-router-dom'
import Icon from '@/components/icons/Icon'
import { BOTTOM_TABS, PATHS } from '@/constants/navigation'
import useAuthStore from '@/stores/useAuthStore'
import useScreenLockStore from '@/stores/useScreenLockStore'
import styles from './BottomNav.module.css'

/** 지금 주소(pathname)에서 이 탭을 선택된 상태로 보여줄지 */
function isTabActive(tabPath, pathname) {
  if (tabPath === PATHS.HOME) return pathname === PATHS.HOME
  // 코스 생성 탭: /courses/new, /courses/new/gps 등
  const isCourseCreate = pathname.startsWith(PATHS.COURSE_CREATE)
  if (tabPath === PATHS.COURSE_CREATE) return isCourseCreate
  // 코스 목록 탭: /courses, /courses/3 (상세) — 단 코스 생성 화면은 제외
  if (tabPath === PATHS.COURSE_LIST) return pathname.startsWith(PATHS.COURSE_LIST) && !isCourseCreate
  // 나머지 탭: 하위 화면까지 포함 (예: /meetings/3/run → 모임 목록 탭)
  return pathname.startsWith(tabPath)
}

export default function BottomNav() {
  const { pathname } = useLocation()
  const isLoggedIn = useAuthStore((state) => state.user !== null)
  const isLocked = useScreenLockStore((state) => state.isLocked) // GPS 코스 기록 중 화면 잠금 → 어둡게 + 누를 수 없게

  return (
    <nav className={`${styles.nav} ${isLocked ? styles.locked : ''}`} aria-label="하단 메뉴" aria-disabled={isLocked || undefined}>
      <ul className={styles.list}>
        {BOTTOM_TABS.map((item) => {
          // 로그인 전에는 guest 값으로 바꿔서 보여줘요 (마이페이지 → 로그인)
          const tab = !isLoggedIn && item.guest ? item.guest : item
          const isActive = isTabActive(tab.path, pathname)
          return (
            <li key={tab.path}>
              <Link
                to={tab.path}
                className={`${styles.tab} ${isActive ? styles.active : ''}`}
                aria-current={isActive ? 'page' : undefined}
                tabIndex={isLocked ? -1 : undefined}
              >
                <Icon name={tab.icon} strokeWidth={isActive ? 2.2 : 1.8} />
                <span className={styles.label}>{tab.label}</span>
              </Link>
            </li>
          )
        })}
      </ul>
    </nav>
  )
}
