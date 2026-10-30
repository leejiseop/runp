import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom'
import AppLayout from '@/components/layout/AppLayout'
import RequireLocationConsent from '@/components/layout/RequireLocationConsent'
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
          <Route path={PATHS.MEETING_LIST} element={<MeetingListPage />} />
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
            {/* 위치를 읽는 GPS 기록 화면은 위치기반서비스 이용약관 동의도 필요 */}
            <Route element={<RequireLocationConsent />}>
              <Route path={PATHS.COURSE_GPS_READY} element={<CourseGpsReadyPage />} />
              <Route path={PATHS.COURSE_GPS_RECORD} element={<CourseGpsRecordPage />} />
            </Route>
            <Route path={PATHS.COURSE_GPS_RESULT} element={<CourseGpsResultPage />} />
            <Route path={PATHS.COURSE_CONFIRM} element={<CourseConfirmPage />} />
          </Route>
          <Route path={PATHS.MEETING_CREATE} element={<MeetingCreatePage />} />
          <Route path={PATHS.MEETING_ROOM} element={<MeetingRoomPage />} />
          {/* 러닝 진행은 위치를 계속 읽으므로 로그인 + 위치기반서비스 이용약관 동의 필요 */}
          <Route element={<RequireLogin description="러닝을 시작하려면 먼저 로그인해 주세요." />}>
            <Route element={<RequireLocationConsent />}>
              <Route path={PATHS.MEETING_RUN} element={<RunningPage />} />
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
      </Routes>
    </BrowserRouter>
  )
}
