import { createBrowserRouter, createRoutesFromElements, Navigate, Outlet, Route, RouterProvider } from 'react-router-dom'
import AppLayout from '@/components/layout/AppLayout'
import RequireLocationConsent from '@/components/layout/RequireLocationConsent'
import RequireLogin from '@/components/layout/RequireLogin'
import RequireNoCourseDraftBackup from '@/components/layout/RequireNoCourseDraftBackup'
import ScrollToTop from '@/components/layout/ScrollToTop'
// 하단 탭 화면들(홈, 코스 목록 등)을 그리는 컴포넌트 (dev 병합 중 빠져서 다시 추가)
import TabPanels from '@/components/layout/TabPanels'
// TAB_ROOT_PATHS: 하단 탭 화면 주소 목록 (dev 병합 중 빠져서 다시 추가)
// AuthPage, CourseCreatePage 는 TabPanels.jsx 에서 불러오므로 여기서는 지움
import { PATHS, TAB_ROOT_PATHS } from '@/constants/navigation'
import FindAccountPage from '@/pages/auth/FindAccountPage'
import KakaoCallbackPage from '@/pages/auth/KakaoCallbackPage'
import CourseDetailPage from '@/pages/course/CourseDetailPage'
import CourseDrawPage from '@/pages/course/CourseDrawPage'
import CourseGpsReadyPage from '@/pages/course/CourseGpsReadyPage'
import CourseGpsRecordPage from '@/pages/course/CourseGpsRecordPage'
import CourseGpsResultPage from '@/pages/course/CourseGpsResultPage'
import CourseConfirmPage from '@/pages/course/CourseConfirmPage'
import GuidePage from '@/pages/info/GuidePage'
import TermsPage from '@/pages/info/TermsPage'
import MeetingCreatePage from '@/pages/meeting/MeetingCreatePage'
import MeetingRoomPage from '@/pages/meeting/MeetingRoomPage'
import RunningPage from '@/pages/meeting/RunningPage'
import CrewRunPage from '@/pages/meeting/CrewRunPage'
import BlockListPage from '@/pages/mypage/BlockListPage'
import MyRecordsPage from '@/pages/mypage/MyRecordsPage'
import MyTermsPage from '@/pages/mypage/MyTermsPage'
import PasswordChangePage from '@/pages/mypage/PasswordChangePage'
import RunSharePage from '@/pages/run/RunSharePage'
import WithdrawPage from '@/pages/mypage/WithdrawPage'
import FaqPage from '@/pages/support/FaqPage'
import InquiryCreatePage from '@/pages/support/InquiryCreatePage'
import InquiryDetailPage from '@/pages/support/InquiryDetailPage'
import InquiryListPage from '@/pages/support/InquiryListPage'
import NoticeDetailPage from '@/pages/support/NoticeDetailPage'
import NoticeListPage from '@/pages/support/NoticeListPage'

/** 모든 화면 공통: 주소가 바뀌면 스크롤 맨 위로 */
function RootLayout() {
  return (
    <>
      <ScrollToTop />
      <Outlet />
    </>
  )
}

// createBrowserRouter(데이터 라우터)를 써야 useBlocker(화면 이동 막기)를 쓸 수 있어요 — GPS 코스 기록 화면에서 사용
const router = createBrowserRouter(
  createRoutesFromElements(
    <Route element={<RootLayout />}>
      {/* 하단 탭 화면: 로고 + 햄버거 헤더. 탭 화면은 TabPanels가 그려요 (한 번 연 탭은 유지 · 슬라이드 전환)
          여기 Route는 주소를 탭 화면으로 인식시키는 용도라 element가 없어요. 탭 화면 목록은 TabPanels.jsx */}
      <Route
        element={
          <AppLayout>
            <TabPanels />
          </AppLayout>
        }
      >
        {TAB_ROOT_PATHS.map((path) => (
          <Route key={path} path={path} />
        ))}
      </Route>

      {/* 하위 화면: 페이지에서 <SubHeader /> 사용 */}
      <Route element={<AppLayout showHeader={false} />}>
        <Route path={PATHS.FIND_ACCOUNT} element={<FindAccountPage />} />
        <Route path={PATHS.KAKAO_CALLBACK} element={<KakaoCallbackPage />} />
        <Route path={PATHS.COURSE_DETAIL} element={<CourseDetailPage />} />
        {/* 코스 생성 하위 화면도 로그인 필요 (주소로 바로 들어오는 경우 대비) */}
        <Route element={<RequireLogin />}>
          {/* 임시저장이 있는데 새로고침 등으로 경로가 사라졌으면 코스 생성 탭에서 이어할지 물어봐요 */}
          <Route element={<RequireNoCourseDraftBackup />}>
            <Route path={PATHS.COURSE_DRAW} element={<CourseDrawPage />} />
            <Route element={<RequireLocationConsent />}>
              <Route path={PATHS.COURSE_GPS_READY} element={<CourseGpsReadyPage />} />
              <Route path={PATHS.COURSE_GPS_RECORD} element={<CourseGpsRecordPage />} />
            </Route>
            <Route path={PATHS.COURSE_GPS_RESULT} element={<CourseGpsResultPage />} />
            <Route path={PATHS.COURSE_CONFIRM} element={<CourseConfirmPage />} />
          </Route>
        </Route>
        <Route path={PATHS.MEETING_CREATE} element={<MeetingCreatePage />} />
        <Route path={PATHS.MEETING_ROOM} element={<MeetingRoomPage />} />
          <Route element={<RequireLogin description="러닝을 시작하려면 먼저 로그인해 주세요." />}>
              <Route element={<RequireLocationConsent />}>
                  <Route path={PATHS.MEETING_RUN} element={<RunningPage />} />
                  <Route path={PATHS.MEETING_CREW_RUN} element={<CrewRunPage />} />
              </Route>
          </Route>
        <Route path={PATHS.MY_RECORDS} element={<MyRecordsPage />} />
        <Route path={PATHS.PASSWORD_CHANGE} element={<PasswordChangePage />} />
        <Route path={PATHS.BLOCK_LIST} element={<BlockListPage />} />
        <Route path={PATHS.WITHDRAW} element={<WithdrawPage />} />
        <Route path={PATHS.MY_TERMS} element={<MyTermsPage />} />
        <Route path={PATHS.GUIDE} element={<GuidePage />} />
        <Route path={PATHS.TERMS} element={<TermsPage />} />
        <Route path={PATHS.NOTICES} element={<NoticeListPage />} />
        <Route path={PATHS.NOTICE_DETAIL} element={<NoticeDetailPage />} />
        <Route path={PATHS.INQUIRIES} element={<InquiryListPage />} />
        <Route path={PATHS.INQUIRY_CREATE} element={<InquiryCreatePage />} />
        <Route path={PATHS.INQUIRY_DETAIL} element={<InquiryDetailPage />} />
        <Route path={PATHS.FAQ} element={<FaqPage />} />
      </Route>

      {/* 전체 화면: 헤더·하단 탭 없음 (사진 위 스티커를 손가락으로 옮기는 화면이라 하단 탭과 겹치지 않게) */}
      <Route path={PATHS.RUN_SHARE} element={<RunSharePage />} />

      <Route path="*" element={<Navigate to={PATHS.HOME} replace />} />
    </Route>,
  ),
)

export default function App() {
  return <RouterProvider router={router} />
}
