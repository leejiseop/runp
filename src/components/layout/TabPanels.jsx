import { Activity, useLayoutEffect, useRef, useState } from 'react'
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
  // 모임 목록은 로그인 필요 (차단한 러너가 있는 모임을 알려주려고 서버가 로그인을 요구해요)
  [PATHS.MEETING_LIST]: (
    <RequireLogin description="모임 목록을 보려면 먼저 로그인해 주세요.">
      <MeetingListPage />
    </RequireLogin>
  ),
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
 * - 탭 화면마다 스크롤 영역이 따로라서(페이지 전체는 스크롤 안 함) 탭을 바꿔도 위아래로 움직이지 않아요.
 *   숨겨진 화면은 브라우저가 스크롤 위치를 잃어서, 기억해 뒀다가 다시 보일 때 되돌려요.
 * 하위 화면(코스 상세 등)으로 들어가면 이 영역이 사라지므로, 돌아오면 탭 상태는 처음부터예요.
 */
export default function TabPanels() {
  const active = normalize(useLocation().pathname)
  const [tabs, setTabs] = useState({ active, leaving: null, visited: [active] })
  const panelRefs = useRef({}) // 주소 → 탭 화면 div (스크롤 영역)
  const scrollTops = useRef({}) // 주소 → 마지막 스크롤 위치

  // 주소가 바뀌면(탭 선택) 바로 상태를 맞춰요. 같은 칸(마이페이지 ↔ 로그인)은 슬라이드 없이 바꿔요
  if (tabs.active !== active) {
    setTabs({
      active,
      leaving: getSlot(active) === getSlot(tabs.active) ? null : tabs.active,
      visited: tabs.visited.includes(active) ? tabs.visited : [...tabs.visited, active],
    })
  }

  // 탭이 바뀐 직후(화면에 그려지기 전): 다시 보이게 된 탭의 스크롤 위치를 되돌려요
  useLayoutEffect(() => {
    const panel = panelRefs.current[tabs.active]
    if (panel) panel.scrollTop = scrollTops.current[tabs.active] ?? 0
  }, [tabs.active])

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
              onScroll={(event) => {
                scrollTops.current[path] = event.currentTarget.scrollTop
              }}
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
