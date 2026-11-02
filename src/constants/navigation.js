// 화면 주소 / 하단 탭 / 더보기 메뉴 정의. 메뉴 추가·수정은 여기서만 하세요.
export const PATHS = {
  HOME: '/',
  COURSE_CREATE: '/courses/new', // 생성 방법 선택 (GPS / 직접 그리기)
  COURSE_DRAW: '/courses/new/draw', // 지도에서 지점을 찍어 경로 그리기
  COURSE_GPS_READY: '/courses/new/gps', // GPS 코스 생성 — 러닝 시작 안내
  COURSE_GPS_RECORD: '/courses/new/gps/record', // GPS 코스 생성 — 코스 기록
  COURSE_GPS_RESULT: '/courses/new/gps/result', // GPS 코스 생성 — 러닝 기록 (저장 방법 선택)
  COURSE_CONFIRM: '/courses/new/confirm', // 코스 확인·정보 입력 ?method=draw | gps
  RUN_SHARE: '/runs/share', // 러닝 기록 공유 이미지 만들기 (기록은 화면 이동 state로 받음)
  COURSE_LIST: '/courses',
  COURSE_DETAIL: '/courses/:id',
  MEETING_LIST: '/meetings',
  MEETING_CREATE: '/meetings/new', // ?courseId=1
  MEETING_ROOM: '/meetings/:id',
  MEETING_RUN: '/meetings/:id/run',
  MEETING_CREW_RUN: '/meetings/:id/crew-run', // 모임 러닝 (서버 연동: 개인별 시작·일시정지·종료 결과)
  MYPAGE: '/mypage',
  MY_RECORDS: '/mypage/records', // ?tab=runs | courses | reviews
  PASSWORD_CHANGE: '/mypage/password', // 마이페이지 [사용자 정보 수정]
  BLOCK_LIST: '/mypage/blocks', // 마이페이지 [차단 목록 관리]
  WITHDRAW: '/mypage/withdraw', // 마이페이지 [회원 탈퇴]
  MY_TERMS: '/mypage/terms', // 마이페이지 [약관 동의 관리]
  LOGIN: '/login', // 로그인 · 회원가입 ?tab=login | signup
  KAKAO_CALLBACK: '/oauth/kakao/callback', // 카카오 로그인 후 돌아오는 화면. 카카오 콘솔의 리다이렉트 URI 와 같아야 해요
  FIND_ACCOUNT: '/find-account', // 로그인 화면 [아이디 찾기] · [비밀번호 찾기] ?tab=id | password
  GUIDE: '/guide',
  TERMS: '/terms/:type',
  NOTICES: '/support/notices',
  NOTICE_DETAIL: '/support/notices/:id',
  INQUIRIES: '/support/inquiries',
  INQUIRY_CREATE: '/support/inquiries/new',
  INQUIRY_DETAIL: '/support/inquiries/:id',
  FAQ: '/support/faq',
}

export const guidePath = (tab) => `${PATHS.GUIDE}?tab=${tab}`
export const termsPath = (type) => PATHS.TERMS.replace(':type', type)
export const myRecordsPath = (tab) => `${PATHS.MY_RECORDS}?tab=${tab}`
export const findAccountPath = (tab) => `${PATHS.FIND_ACCOUNT}?tab=${tab}`
export const courseConfirmPath = (method) => `${PATHS.COURSE_CONFIRM}?method=${method}`
export const courseDetailPath = (id) => PATHS.COURSE_DETAIL.replace(':id', id)
export const meetingCreatePath = (courseId) => `${PATHS.MEETING_CREATE}?courseId=${courseId}`
export const meetingRoomPath = (id) => PATHS.MEETING_ROOM.replace(':id', id)
export const meetingRunPath = (id) => PATHS.MEETING_RUN.replace(':id', id)
export const crewRunPath = (id) => PATHS.MEETING_CREW_RUN.replace(':id', id)
export const noticeDetailPath = (id) => PATHS.NOTICE_DETAIL.replace(':id', id)
export const inquiryDetailPath = (id) => PATHS.INQUIRY_DETAIL.replace(':id', id)

// guest: 로그인 전에는 이 값으로 바꿔서 보여줘요 (BottomNav.jsx)
export const BOTTOM_TABS = [
  { path: PATHS.COURSE_CREATE, label: '코스 생성', icon: 'mapPin' },
  { path: PATHS.COURSE_LIST, label: '코스 목록', icon: 'list' },
  { path: PATHS.HOME, label: '홈', icon: 'home' },
  { path: PATHS.MEETING_LIST, label: '모임 목록', icon: 'users' },
  { path: PATHS.MYPAGE, label: '마이페이지', icon: 'user', guest: { path: PATHS.LOGIN, label: '로그인', icon: 'login' } },
]

// 하단 탭 첫 화면 주소 (로그인 전 [로그인] 포함) — 이 화면들끼리는 TabPanels가 화면을 유지하며 슬라이드로 전환해요
export const TAB_ROOT_PATHS = BOTTOM_TABS.flatMap((tab) => (tab.guest ? [tab.path, tab.guest.path] : [tab.path]))

// 더보기(햄버거) 메뉴: 이용안내 → 고객센터 → 약관상세 순서
export const MORE_MENU = [
  {
    title: '이용안내',
    icon: 'user',
    items: [
      { label: '이용방법', to: guidePath('usage') },
      { label: '매너점수', to: guidePath('manner') },
      { label: '이용규칙', to: guidePath('rules') },
    ],
  },
  {
    title: '고객센터',
    icon: 'headset',
    items: [
      { label: '공지사항', to: PATHS.NOTICES },
      { label: '나의 문의', to: PATHS.INQUIRIES }, // 문의 작성은 나의 문의 화면의 [문의 작성하기]로
      { label: '자주 묻는 질문', to: PATHS.FAQ },
    ],
  },
  {
    title: '약관상세',
    icon: 'file',
    items: [
      { label: '서비스이용약관', to: termsPath('service') },
      { label: '개인정보 수집 및 동의', to: termsPath('privacy-consent') },
      { label: '위치정보 이용동의', to: termsPath('location') },
      { label: '개인정보 처리방침', to: termsPath('privacy-policy') },
    ],
  },
]
