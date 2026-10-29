import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom'
import AppLayout from '@/components/layout/AppLayout'
import RequireLogin from '@/components/layout/RequireLogin'
import ScrollToTop from '@/components/layout/ScrollToTop'
import { PATHS } from '@/constants/navigation'
import AuthPage from '@/pages/auth/AuthPage'
import CourseCreatePage from '@/pages/course/CourseCreatePage'
import CourseDetailPage from '@/pages/course/CourseDetailPage'
import CourseDrawPage from '@/pages/course/CourseDrawPage'
import CourseGpsReadyPage from '@/pages/course/CourseGpsReadyPage'
import CourseGpsRecordPage from '@/pages/course/CourseGpsRecordPage'
import CourseGpsResultPage from '@/pages/course/CourseGpsResultPage'
import CourseConfirmPage from '@/pages/course/CourseConfirmPage'
import CourseListPage from '@/pages/course/CourseListPage'
import HomePage from '@/pages/home/HomePage'
import GuidePage from '@/pages/info/GuidePage'
import TermsPage from '@/pages/info/TermsPage'
import MeetingCreatePage from '@/pages/meeting/MeetingCreatePage'
import MeetingRoomPage from '@/pages/meeting/MeetingRoomPage'
import RunningPage from '@/pages/meeting/RunningPage'
import CrewRunPage from '@/pages/meeting/CrewRunPage'
import MeetingListPage from '@/pages/meeting/MeetingListPage'
import BlockListPage from '@/pages/mypage/BlockListPage'
import MyPage from '@/pages/mypage/MyPage'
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

export default function App() {
  return (
    <BrowserRouter>
      <ScrollToTop />
      <Routes>
        {/* 하단 탭 화면: 로고 + 햄버거 헤더 */}
        <Route element={<AppLayout />}>
          <Route path={PATHS.HOME} element={<HomePage />} />
          {/* 코스 생성은 로그인 필요 */}
          <Route element={<RequireLogin />}>
            <Route path={PATHS.COURSE_CREATE} element={<CourseCreatePage />} />
          </Route>
          <Route path={PATHS.COURSE_LIST} element={<CourseListPage />} />
          {/* 모임 목록은 로그인 필요 (차단한 러너가 있는 모임을 알려주려고 서버가 로그인을 요구해요) */}
          <Route element={<RequireLogin description="모임 목록을 보려면 먼저 로그인해 주세요." />}>
            <Route path={PATHS.MEETING_LIST} element={<MeetingListPage />} />
          </Route>
          <Route path={PATHS.MYPAGE} element={<MyPage />} />
          {/* 로그인 전 하단 탭의 [로그인] (마이페이지 자리) */}
          <Route path={PATHS.LOGIN} element={<AuthPage />} />
        </Route>

        {/* 하위 화면: 페이지에서 <SubHeader /> 사용 */}
        <Route element={<AppLayout showHeader={false} />}>
          <Route path={PATHS.COURSE_DETAIL} element={<CourseDetailPage />} />
          {/* 코스 생성 하위 화면도 로그인 필요 (주소로 바로 들어오는 경우 대비) */}
          <Route element={<RequireLogin />}>
            <Route path={PATHS.COURSE_DRAW} element={<CourseDrawPage />} />
            <Route path={PATHS.COURSE_GPS_READY} element={<CourseGpsReadyPage />} />
            <Route path={PATHS.COURSE_GPS_RECORD} element={<CourseGpsRecordPage />} />
            <Route path={PATHS.COURSE_GPS_RESULT} element={<CourseGpsResultPage />} />
            <Route path={PATHS.COURSE_CONFIRM} element={<CourseConfirmPage />} />
          </Route>
          <Route path={PATHS.MEETING_CREATE} element={<MeetingCreatePage />} />
          <Route path={PATHS.MEETING_ROOM} element={<MeetingRoomPage />} />
          <Route path={PATHS.MEETING_RUN} element={<RunningPage />} />
          <Route path={PATHS.MEETING_CREW_RUN} element={<CrewRunPage />} />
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
      </Routes>
    </BrowserRouter>
  )
}
