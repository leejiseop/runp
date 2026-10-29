import { Activity, useEffect, useLayoutEffect, useRef, useState } from 'react'
import { useLocation } from 'react-router-dom'
import { BOTTOM_TABS, PATHS } from '@/constants/navigation'
import AuthPage from '@/pages/auth/AuthPage'
import CourseCreatePage from '@/pages/course/CourseCreatePage'
import CourseListPage from '@/pages/course/CourseListPage'
import HomePage from '@/pages/home/HomePage'
import MeetingListPage from '@/pages/meeting/MeetingListPage'
import MyPage from '@/pages/mypage/MyPage'
import RequireLogin from './RequireLogin'
import styles from './TabPanels.module.css'

// 하단 탭 첫 화면 (주소 → 화면). 탭을 추가하면 constants/navigation.js 의 BOTTOM_TABS 와 여기에 같이 넣어요
const TAB_PAGES = {
  [PATHS.COURSE_CREATE]: (
    <RequireLogin>
      <CourseCreatePage />
    </RequireLogin>
  ),
  [PATHS.COURSE_LIST]: <CourseListPage />,
  [PATHS.HOME]: <HomePage />,
  [PATHS.MEETING_LIST]: <MeetingListPage />,
  [PATHS.MYPAGE]: <MyPage />,
  [PATHS.LOGIN]: <AuthPage />, // 로그인 전 마이페이지 자리
}

/** 하단 탭에서 몇 번째 칸인지 — 슬라이드 방향 계산용 (마이페이지와 로그인은 같은 칸) */
const getSlot = (path) => BOTTOM_TABS.findIndex((tab) => tab.path === path || tab.guest?.path === path)

/** 주소 끝의 / 제거 (/courses/ → /courses) */
const normalize = (pathname) => (pathname.length > 1 ? pathname.replace(/\/+$/, '') : pathname)

/**
 * 하단 탭 화면들 (App.jsx 에서 탭 주소일 때 보여줘요)
 * - 탭은 처음 열 때 그려요 (열지 않은 탭은 API 도 부르지 않아요)
 * - 한 번 연 탭은 <Activity>로 숨겨 두고 다시 보여줘요 → 입력·필터 같은 화면 상태가 그대로 남아요.
 *   숨겨진 동안은 effect 가 멈추고(타이머·구독 정리), 다시 보이면 effect 가 다시 돌아요.
 * - 탭을 바꾸면 하단 탭 순서 방향으로 슬라이드해요. 떠나는 탭은 애니메이션이 끝나면 숨겨요.
 * - 스크롤 위치는 탭마다 기억했다가 돌아오면 되돌려요.
 * 하위 화면(코스 상세 등)으로 들어가면 이 영역이 사라지므로, 돌아오면 탭 상태는 처음부터예요.
 */
export default function TabPanels() {
  const active = normalize(useLocation().pathname)
  const [tabs, setTabs] = useState({ active, leaving: null, visited: [active] })
  const panelRefs = useRef({}) // 주소 → 탭 화면 div
  const scrollTops = useRef({}) // 주소 → 마지막 스크롤 위치
  const activeRef = useRef(active) // 스크롤 기록용: 지금 보이는 탭

  // 주소가 바뀌면(탭 선택) 바로 상태를 맞춰요. 같은 칸(마이페이지 ↔ 로그인)은 슬라이드 없이 바꿔요
  if (tabs.active !== active) {
    setTabs({
      active,
      leaving: getSlot(active) === getSlot(tabs.active) ? null : tabs.active,
      visited: tabs.visited.includes(active) ? tabs.visited : [...tabs.visited, active],
    })
  }

  // 스크롤할 때마다 지금 탭의 위치를 기억
  useEffect(() => {
    const save = () => {
      scrollTops.current[activeRef.current] = window.scrollY
    }
    window.addEventListener('scroll', save, { passive: true })
    return () => window.removeEventListener('scroll', save)
  }, [])

  // 탭이 바뀐 직후(화면에 그려지기 전): 새 탭의 스크롤 위치로 옮기고, 떠나는 탭은 화면에서 제자리에 보이게 맞춰요
  useLayoutEffect(() => {
    activeRef.current = tabs.active
    Object.entries(panelRefs.current).forEach(([path, panel]) => {
      if (panel && path !== tabs.leaving) panel.style.top = ''
    })
    if (!tabs.leaving) return

    const nextTop = scrollTops.current[tabs.active] ?? 0
    const leavingTop = scrollTops.current[tabs.leaving] ?? 0
    const leavingPanel = panelRefs.current[tabs.leaving]
    if (leavingPanel) leavingPanel.style.top = `${nextTop - leavingTop}px` // 페이지 스크롤이 바뀌어도 떠나는 탭은 보던 위치 그대로
    window.scrollTo(0, nextTop)
  }, [tabs])

  const finishLeaving = (event) => {
    if (event.target === event.currentTarget) setTabs((state) => ({ ...state, leaving: null })) // 안쪽 요소의 애니메이션은 무시
  }

  const direction = getSlot(tabs.active) > getSlot(tabs.leaving) ? 'forward' : 'backward' // forward: 오른쪽 탭으로

  return (
    <div className={styles.viewport}>
      {tabs.visited.map((path) => {
        const isActive = path === tabs.active
        const isLeaving = path === tabs.leaving
        let motion = ''
        if (isActive && tabs.leaving) motion = direction === 'forward' ? styles.enterFromRight : styles.enterFromLeft
        if (isLeaving) motion = `${styles.leaving} ${direction === 'forward' ? styles.exitToLeft : styles.exitToRight}`

        return (
          <Activity key={path} mode={isActive || isLeaving ? 'visible' : 'hidden'}>
            <div
              ref={(node) => {
                panelRefs.current[path] = node
              }}
              className={`${styles.panel} ${motion}`}
              onAnimationEnd={isLeaving ? finishLeaving : undefined}
              aria-hidden={isLeaving || undefined}
            >
              {TAB_PAGES[path]}
            </div>
          </Activity>
        )
      })}
    </div>
  )
}
