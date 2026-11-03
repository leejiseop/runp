# 런팟(RunP) 프론트엔드 팀 가이드

> 7명이 각자 풀스택으로 개발하면서도 **디자인과 코드 스타일을 똑같이 맞추기 위한** 문서예요.
> 새로 합류했거나 오랜만에 작업한다면 이 문서부터 읽어주세요.

---

## 1. 한눈에 보기

| 항목 | 내용 |
|---|---|
| 형태 | 모바일 웹 (최대 폭 480px, PC로 열면 가운데 정렬) |
| 프론트 | React 19 + Vite, `react-router-dom`(화면 이동), `zustand`(전역 상태) |
| 백엔드 | Spring Boot + JPA (API 연동 전 — 지금은 `src/mocks`의 임시 데이터 사용) |
| 스타일 | CSS Modules(`*.module.css`) + 디자인 토큰(`src/styles/tokens.css`) |
| 폰트 | Pretendard (`index.html`에서 CDN으로 불러옴) |

```bash
cp .env.example .env.local   # 처음 한 번 — 카카오맵 키 입력 (아래 '카카오맵 설정' 참고)
npm install     # 처음 한 번
npm run dev     # 개발 서버 (http://localhost:5173)
npm run lint    # 커밋 전에 꼭 실행 — 에러 0개여야 해요
npm run build   # 배포용 빌드
```

### 카카오맵 설정
1. https://developers.kakao.com → 내 애플리케이션 → 앱 선택(없으면 추가) → **앱 키 > JavaScript 키** 복사
2. 같은 앱의 **플랫폼 > Web > 사이트 도메인**에 `http://localhost:5173` 추가 (배포 주소도 나중에 추가)
3. 프로젝트 루트의 `.env.local`에 `VITE_KAKAO_MAP_KEY=복사한키` 입력 → 개발 서버 재시작
- 키가 없으면 지도 자리에 안내 문구가 떠요. `.env.local`은 Git에 올라가지 않으니 **키는 팀 채널로 따로 공유**해요.
- SDK는 `utils/loadKakaoMap.js`에서 필요할 때 한 번만 불러와요.

### 코스 썸네일 지도 (OpenStreetMap)
코스를 등록할 때 브라우저가 실제 위치의 **라벨 없는 지도** 위에 경로를 그려 이미지로 올려요 (`utils/courseThumbnail.js`).
카카오/네이버/구글 지도는 약관상 지도 이미지를 저장할 수 없어서 OpenStreetMap 데이터를 써요.
- 지도 데이터: [Protomaps](https://docs.protomaps.com) 일일 빌드에서 서울만 잘라낸 PMTiles 파일 하나 (약 47MB, 줌 0~15)
  ```bash
  # pmtiles CLI: https://github.com/protomaps/go-pmtiles/releases (최신 빌드 날짜: https://maps.protomaps.com/builds)
  pmtiles extract https://build.protomaps.com/20261102.pmtiles seoul.pmtiles --bbox=126.73,37.41,127.27,37.72
  ```
- **로컬**: 파일을 `public/map/seoul.pmtiles`에 두고 `.env.local`에 `VITE_MAP_TILES_URL=/map/seoul.pmtiles` (`public/map/`은 Git에 올라가지 않아요)
- **배포**: S3에 `map/seoul-{빌드날짜}.pmtiles`로 올리고 GitHub 환경 변수 `VITE_MAP_TILES_URL`에 CloudFront 주소를 넣어요. 파일을 바꿀 때는 이름(날짜)을 바꿔서 캐시 문제를 피해요.
  - S3 CORS: 프론트 도메인에 `GET`, `HEAD` + 요청 헤더 `Range` 허용, `ETag`·`Content-Range` 노출. CloudFront도 CORS 헤더를 넘겨야 해요 — 빠지면 지도는 보여도 **캔버스를 이미지로 저장하지 못해요**.
- 주소가 없거나 지도를 못 그리면(실패, 8초 초과) 회색 바탕에 경로만 그려서 등록해요. 코스 등록은 실패하지 않아요.
- 출처 표시: 썸네일이 작아서 이미지 안이 아니라 목록 아래에 `MapAttribution`으로 한 번 보여줘요 (OSMF Attribution Guidelines).

---

## 2. 폴더 구조

```
src/
├─ App.jsx                  ← 모든 화면 주소(Route) 목록. 새 화면은 여기에 등록 (createBrowserRouter — useBlocker 사용 가능)
├─ index.css                ← 전체 기본 스타일 (스크롤바 숨김 포함)
├─ styles/tokens.css        ← 색상·글자 크기·간격 등 디자인 값 ★
│
├─ api/                     ← 백엔드 API 호출 (client.js 공통 설정 + 기능별 파일: reviews.js, images.js, tags.js, courses.js)
│
├─ pages/                   ← 화면 1개 = 폴더 안의 [Page.jsx + Page.module.css] 한 쌍
│  ├─ home/                 홈
│  ├─ course/               코스 생성 · 코스 목록 · 코스 상세
│  ├─ meeting/              모임 목록 · 모임 개설 · 모임방 · 러닝 진행
│  ├─ mypage/               마이페이지 · 내 러닝 기록
│  ├─ run/                  공유 이미지 만들기
│  ├─ info/                 이용안내 · 약관
│  └─ support/              공지사항 · 나의 문의 · 문의 작성 · 자주 묻는 질문
│
├─ components/
│  ├─ common/               ← 공통 컴포넌트 (버튼, 카드, 모달…) ★ 먼저 여기서 찾기
│  ├─ layout/               ← 화면 틀 (헤더, 하단 탭, 탭 화면 전환(TabPanels), 더보기 메뉴, 하위 화면 헤더)
│  ├─ icons/Icon.jsx        ← 모든 아이콘
│  ├─ course/               ← 코스 전용 (CourseCard, ReviewModal, ReviewForm, CourseTagPicker, KakaoRouteMap, SlideToUnlock)
│  ├─ meeting/              ← 모임 전용 (MeetingCard, MeetingListCard, MeetingRow, CommentSection, LiveRouteMap, MeetingPointPicker)
│  ├─ mypage/               ← 마이페이지 전용 (MannerGauge — 매너점수 반원 게이지)
│  └─ terms/                ← 약관 본문 (TermsDocument — 약관 화면 · 회원가입 약관 모달 공용)
│
├─ constants/               ← 바뀌지 않는 값
│  ├─ navigation.js         화면 주소(PATHS) · 하단 탭 · 더보기 메뉴 ★
│  ├─ user.js               현재 사용자 (로그인 전 임시)
│  ├─ meeting.js            모임 인원 규칙 (최소 2명 ~ 최대 4명)
│  ├─ review.js             리뷰 글자 수·사진 장수 규칙 · 서버 에러 문구
│  ├─ image.js              이미지 업로드 규칙 (용도 · JPG/PNG · 5MB)
│  ├─ courseTags.js         코스·리뷰 태그 규칙 (기타 10자 · 요청 칸 이름). 태그 목록은 GET /api/tags
│  ├─ courseDraw.js         코스 직접 그리기 규칙 (순환 15m · 지점 최대 20개 · 구간 최대 3km · 총 1km~40km) · 경로 에러 문구
│  ├─ regions.js            서울 25개 구 + 지역 선택 옵션
│  ├─ inquiry.js            문의 글자 수 규칙 (제목 50자 · 내용 1000자) · 상태 뱃지
│  └─ guide.js, terms.js    이용안내 본문 · 약관 4종 주소 key ↔ 서버 TermsType (약관 본문은 API)
│
├─ mocks/                   ← 임시 데이터 (API 연동하면 삭제)
├─ stores/                  ← zustand 전역 상태 (모임, 찜)
├─ hooks/                   ← 재사용 로직 (GPS 추적, 코스 그리기, 화면 꺼짐 방지, 모달 공통 동작)
└─ utils/                   ← 계산·표시용 함수 (거리·페이스 표시, 날짜, 좌표 거리)
```

---

## 3. 화면과 주소

| 주소 | 화면 | 파일 | 헤더 |
|---|---|---|---|
| `/` | 홈 (추천 코스: 내 위치 자치구의 좋아요 많은 코스 2개, 위치를 못 쓰면 서울 전체 `api/courses.js` · 지금 모집 중인 러닝메이트: 같은 자치구 기준으로 출발 임박순·마감 제외 2개 `api/crews.js`, 로그인 전에도 보여요) | `pages/home/HomePage` | 로고 + 햄버거 |
| `/courses/new` | 코스 만들기 — 방법 선택 (GPS / 직접 그리기) | `pages/course/CourseCreatePage` | 로고 + 햄버거 |
| `/courses/new/draw` | 코스 직접 그리기 (카카오맵 터치 → 보행자 경로로 구간 이어붙이기 · 순환 코스 · 구간 되돌리기 · 1km 이상 그리기 완료) | `pages/course/CourseDrawPage` | 뒤로가기 |
| `/courses/new/gps` | GPS 코스 생성 — 러닝 시작 안내 (현재 위치 지도 · 안내사항 · 코스 생성 시작) | `pages/course/CourseGpsReadyPage` | 뒤로가기 |
| `/courses/new/gps/record` | GPS 코스 생성 — 코스 기록 (3초마다 지점 · 거리/시간 · 일시정지/재시작 · 기록 완료/그만두기) | `pages/course/CourseGpsRecordPage` | 뒤로가기 |
| `/courses/new/gps/result` | GPS 코스 생성 — 러닝 기록 (날짜·코스·페이스·이동시간 · 기존 코스 비교 · 저장하기) | `pages/course/CourseGpsResultPage` | 뒤로가기 |
| `/runs/share` | 공유 이미지 만들기 (기본 그라데이션 · 내 사진 + 스티커 · 투명 스티커 → 저장·공유·복사). 러닝 기록 화면 [이미지 생성하기]에서 기록을 화면 이동 state로 받아요 | `pages/run/RunSharePage` | 전체 화면 (하단 탭 없음) |
| `/courses/new/confirm?method=draw` | 코스 확인 (카카오맵 위 경로·지역/거리 + 이름·설명·이미지 1장·태그 → 코스 생성) | `pages/course/CourseConfirmPage` | 뒤로가기 |
| `/courses` | 코스 목록 (검색·지역·정렬) | `pages/course/CourseListPage` | 로고 + 햄버거 |
| `/courses/:id` | 코스 상세 + 리뷰 모달(보기·작성·수정) | `pages/course/CourseDetailPage` | 뒤로가기 |
| `/meetings` | 개설된 모임 목록 (지역 · 거리 가까운순/출발 예정순 · 마감 제외). [참가]는 `api/crewParticipants.js` (POST `/api/crews/{crewId}/participants`) → 성공하면 모임방으로 이동, 실패하면 안내창(정원 참·모집 종료·매너점수 미달 등). 로그인 전이면 로그인 화면으로 | `pages/meeting/MeetingListPage` | 로고 + 햄버거 |
| `/meetings/new?courseId=1` | 모임 개설 | `pages/meeting/MeetingCreatePage` | 뒤로가기 |
| `/meetings/:id` | 모임방 (참가자·댓글). [모임 나가기] → 안내창 [예] → DELETE `/api/crews/{crewId}/participants/me` → 모임 목록으로. 방장 위임·마지막 사람이면 모임 삭제는 서버가 해요. 참가 확정 시간이 지나면 버튼 대신 안내만 보여요 | `pages/meeting/MeetingRoomPage` | 뒤로가기 |
| `/meetings/:id/run` | 러닝 진행 (GPS) | `pages/meeting/RunningPage` | 없음 |
| `/mypage` | 마이페이지 (계정정보 · 매너점수 · 러닝 기록 · 계정 관리) | `pages/mypage/MyPage` | 로고 + 햄버거 |
| `/mypage/records?tab=runs` | 내 러닝 기록 (runs / courses / reviews) | `pages/mypage/MyRecordsPage` | 뒤로가기 |
| `/mypage/blocks` | 차단 목록 (당시 닉네임 · 함께 뛴 코스 · 함께 뛴 날 · 차단한 날 · 차단 해제). 마이페이지 [차단 목록 관리]에서 들어와요. `api/blocks.js` (GET·DELETE `/api/members/me/blocks`) | `pages/mypage/BlockListPage` | 뒤로가기 |
| `/mypage/withdraw` | 회원 탈퇴 (안내 · 확인 체크 · 비밀번호 → 확인 창 → 완료 후 로그아웃·홈). 마이페이지 [회원 탈퇴]에서 들어와요. `api/members.js` (DELETE `/api/members/me`) | `pages/mypage/WithdrawPage` | 뒤로가기 |
| `/mypage/password` | 비밀번호 변경 (현재 비밀번호 · 새 비밀번호 · 확인). 마이페이지 [사용자 정보 수정]에서 들어와요 | `pages/mypage/PasswordChangePage` | 뒤로가기 |
| `/mypage/terms` | 약관 동의 관리 (약관별 필수/선택 · 동의 상태 · 동의하기 · 선택 약관 동의 철회). 새 버전이 나오면 다시 동의해야 해요. 마이페이지 [약관 동의 관리]에서 들어와요. `api/terms.js` (GET `/api/members/me/terms`, POST·DELETE `/api/users/me/consents`) | `pages/mypage/MyTermsPage` | 뒤로가기 |
| `/login?tab=login` | 로그인(아이디·비밀번호) · 회원가입(아이디·비밀번호·이메일·휴대폰 번호·약관 동의). 로그인 전 하단 탭 [마이페이지] 자리에 [로그인]이 보여요. 약관 동의 항목과 필수/선택은 서버 값(`GET /api/terms/{type}`의 `mandatory`, `hooks/useSignupTerms.js`)을 따르고, 아직 등록되지 않은 약관은 빠져요. 개인정보 처리방침은 동의 항목이 아니라 [보기]만 있어요 | `pages/auth/AuthPage` | 로고 + 햄버거 |
| `/guide?tab=usage` | 이용안내 (usage 이용방법 / manner 매너점수 / rules 이용규칙) | `pages/info/GuidePage` | 뒤로가기 |
| `/terms/:type` | 약관 4종 (최신 버전 본문을 `GET /api/terms/{TermsType}`로 불러와요. 회원가입 약관 모달도 같은 `components/terms/TermsDocument`) | `pages/info/TermsPage` | 뒤로가기 |
| `/support/notices` · `/support/notices/:id` | 공지사항 목록(최신순 무한 스크롤) · 상세. 로그인 없이 봐요. `api/notices.js` | `pages/support/NoticeListPage` · `NoticeDetailPage` | 뒤로가기 |
| `/support/inquiries` · `/support/inquiries/:id` | 나의 문의 목록(최신순 무한 스크롤 · 답변대기/답변완료) · 상세(내용 + 운영진 답변). 로그인 필요. `api/inquiries.js` | `pages/support/InquiryListPage` · `InquiryDetailPage` | 뒤로가기 |
| `/support/inquiries/new` | 문의 작성 (제목 50자 · 내용 1000자). 등록하면 그 문의 상세로 이동해요 | `pages/support/InquiryCreatePage` | 뒤로가기 |
| `/support/faq` | 자주 묻는 질문 | `pages/support/FaqPage` | 뒤로가기 |

### 핵심 흐름: 코스 → 모임 → 러닝
```
코스 목록 → 코스 상세 ─[함께 뛸 사람 모집하기]→ 모임 개설 ─[모임 만들기]→ 모임방
          ─(방장)[러닝 시작하기]→ 러닝 진행 ─[러닝 종료]→ 모임방("종료된 모임이에요")
```
- 모임방 하단 버튼은 상황마다 하나만 보여요: 방장이면 `러닝 시작하기`, 참가자면 `참가 취소`, 아니면 `참가하기`. 정원이 찼으면 `모집 마감`이에요.
- **하단 탭 전환** (`components/layout/TabPanels.jsx`): 탭 첫 화면(코스 생성·코스 목록·홈·모임 목록·마이페이지/로그인)끼리는 **하단 탭 순서 방향으로 슬라이드**하며 바뀌어요.
  - 탭은 **처음 열 때 그려요**(안 연 탭은 API도 안 불러요). 한 번 연 탭은 React `<Activity>`로 숨겨 두기만 해서 **검색어·필터 같은 화면 상태가 그대로 남아요.** 숨겨진 동안은 effect가 멈추고, 다시 보이면 effect가 다시 돌아요(effect에서 불러오는 데이터는 탭을 열 때 새로 받아요).
  - **탭 화면마다 스크롤 영역이 따로**예요. 탭 화면에서는 페이지 전체(window)가 스크롤되지 않고 화면 높이에 고정돼서(`AppLayout`의 `.tabLayout`), 탭을 바꿔도 위아래로 움직이지 않고 좌우 슬라이드만 보여요. 스크롤 위치도 탭마다 기억했다가 돌아오면 되돌려요.
  - 그래서 탭 화면 안에서는 `window.scrollY`·`window.scrollTo`가 의미 없어요. 스크롤을 다뤄야 하면 가장 가까운 스크롤 영역(탭 화면 div)을 써요. (`IntersectionObserver`는 그대로 동작해요)
  - iOS Safari에서 상태바를 눌러 맨 위로 가기, 스크롤할 때 주소창 접힘은 탭 화면에서는 동작하지 않아요(하위 화면은 그대로).
  - 코스 상세·모임방 같은 **하위 화면으로 들어갔다 돌아오면 탭 상태는 처음부터**예요(탭 영역이 새로 그려져요).
  - 탭 첫 화면을 추가·변경하면 `BOTTOM_TABS`와 `TabPanels.jsx`의 `TAB_PAGES` 둘 다 고쳐요. `App.jsx`는 `TAB_ROOT_PATHS`로 자동으로 맞춰져요.
  - 숨겨진 탭 안의 `<Navigate>`는 동작하지 않아요(effect가 멈춰 있어서). 보일 때만 이동해요.
- **더보기 메뉴(햄버거)가 열려 있는지는 주소 `?menu=open`으로 관리**해요(`AppLayout.jsx`). 메뉴에서 이용안내 등으로 이동했다가 뒤로 가면 메뉴가 열린 화면으로 돌아오고, 메뉴가 열린 상태에서 뒤로 가면 메뉴만 닫혀요.
- **모임은 한 번에 하나만 참가**할 수 있어요(방장 포함, 모집 중·러닝 중인 모임 기준 — `utils/meeting.js`의 `findMyActiveMeeting`). 참가 중이면 모임 목록 맨 위에 [참가 중]으로 고정되고, 다른 모임의 [참가]·[참가하기]를 누르면 `AlreadyJoinedModal` 안내가 떠요. 모임 개설도 막혀요.
- **모임 인원은 방장 포함 최대 4명**이에요 (`constants/meeting.js`의 `MAX_MEETING_MEMBERS`). 숫자를 바꿀 때는 이 파일만 고치면 돼요.
- 모임 목록의 **거리 가까운순**은 이 정렬을 처음 눌렀을 때 내 위치를 한 번 가져와서, 코스 출발 지점(`startLat`, `startLng`)까지 거리로 정렬해요. 위치 권한이 없으면 안내를 띄우고 출발 예정순으로 보여줘요.
- **출발 예정순**은 출발 일시가 빠른(임박한) 모임이 맨 위예요. **마감된 모임 제외** 체크박스를 켜면 정원이 찬 모임이 빠져요.
- **리뷰는 그 코스를 완주한 횟수만큼** 쓸 수 있어요(서버가 판단, 안 되면 폼에 이유가 떠요). 리뷰는 내용(100자)·사진 1장·태그(작성 때만)이고 별점은 없어요. 태그는 코스 확인 화면과 같은 `CourseTagPicker`로 고르고, 작성할 때 `terrainTagId`·`surfaceTagId`·`restroomTagId`·`etcTag`로 서버에 보내요(`utils/tag.js`의 `toTagRequest`). 목록은 최신순 무한 스크롤이고, 내가 쓴 리뷰(`mine`)에만 [수정]·[삭제] 버튼이 생겨요.
- **위치기반서비스 이용약관 동의** (`hooks/useLocationConsent.js`, `components/terms/LocationConsentModal.jsx`): 브라우저의 위치 권한 허용은 약관 동의가 아니라서, 위치를 쓰는 기능은 우리 약관 동의를 **먼저** 받고 그다음에 위치를 읽어요(그래야 브라우저 권한 요청이 동의 뒤에 떠요).
- [GPS 기반 코스 생성]·[러닝 시작하기]·[러닝 화면으로 이동]을 누르면, 동의하지 않은 회원에게는 그 화면 위에 동의 모달이 떠요. 동의하면 하려던 동작을 이어서 해요.
- 주소로 바로 들어오는 경우는 `components/layout/RequireLocationConsent`(GPS 코스 준비·기록, 모임 러닝 Route)가 막아요. 동의 전에는 화면을 그리지 않아 위치도 읽지 않아요.
- **홈 추천 코스·모집 중 모임** (`hooks/useMyDistrict.js`): 동의한 회원만 내 위치를 한 번 읽어서 자치구를 찾아요(카카오 좌표 → 법정동 코드 앞 5자리 = 서버 `locationCode`). 로그인 전·미동의·위치 권한 거부·서울 밖이면 서울 전체에서 골라요. 미동의 회원에게는 [내 위치로 보기]가 보이고, 누르면 동의 모달이 떠요.
- **GPS 코스 기록 규칙** (`hooks/useGpsCourseRecorder.js`): 위치는 계속 받고, **3초마다** 그 순간 위치를 지점으로 찍어요(첫 지점은 즉시). 일시정지하면 시간·기록이 멈추고, 누른 순간의 위치가 마지막 지점이 돼요. 지도에 일시정지 지점 **반경 15m 원**을 그려서 벗어나면 **파란 원 + [재시작] 비활성**, 돌아오면 **초록 원 + 활성**으로 바뀌어요. 벗어나면 내 위치에서 원 중심까지 **파란 점선**(`KakaoRouteMap`의 `guideTarget`, 돌아갈 직선 방향)을 그리고 남은 거리를 **지도 상단 고정 안내**로, 돌아오면 "재시작할 수 있어요"를 원 위 **말풍선**으로 보여줘요. 재시작 판정은 위치가 흔들려도 버튼이 꺼지지 않도록 거리에서 오차(최대 15m)를 빼서 봐요(신호가 나쁘면 최대 30m까지 허용). 일시정지 지점 **100m 안**에서는 지도를 레벨 2로 부드럽게 확대하고, **150m 밖**으로 나가거나 재시작하면 되돌려요. 버튼은 **[기록 완료]**(1km 이상일 때만 활성, `MIN_COURSE_KM` — 직접 그리기와 같은 최소 거리)와 **[기록 그만두기]**(기록 버림, 확인창)로 나눠서 의미가 헷갈리지 않게 했어요. 그 밖에 **하단 탭·뒤로 가기 등으로 기록 화면을 벗어나려 하면** "지금까지 기록은 임시저장돼요. 코스 생성에서 방법을 고르면 이어서 할 수 있어요." 확인창이 떠요([계속 기록] / [이동], `useBlocker`). [기록 완료]·[기록 그만두기]로 나갈 때는 뜨지 않아요. 새로고침·브라우저 탭 닫기는 막지 않지만 임시저장에서 복구할 수 있어요(아래 코스 임시저장).
- **GPS 자동 정지** (`hooks/useGpsCourseRecorder.js`의 `isStopped`): 3초 확인에서 3m 미만이 **2번 연속(약 6초)** 이면 시간만 멈춰요. 위치 확인은 계속하고 새 지점이 찍히면 바로 다시 시작해요. 왼쪽 위 표시가 "자동 정지"로 바뀌고, 내 위치 위에 **노란 말풍선** "자동 정지 상태예요"가 떠요(순환 말풍선이 떠 있으면 그것만). 저장되는 `elapsedSec`에서는 멈춘 시간이 빠져요. 위치 신호가 끊겨도 멈춘 걸로 처리돼요.
- **GPS 위치 못 받을 때** (`hooks/useGpsCourseRecorder.js`): 첫 지점이 찍히기 전에는 상태가 **"위치 찾는 중"** 이고 시간이 흐르지 않으며 [일시정지]도 못 눌러요. **5초**가 지나도 못 받으면 안내가 떠요 — 위치는 오는데 오차가 50m를 넘으면 현재 오차까지 보여줘요(`useCurrentPosition`의 `rejectedAccuracy`). 기록 중에 새 위치가 **10초** 동안 안 오면 상태와 말풍선이 **"위치 신호가 약해요"** 로 바뀌고 시간이 멈춰요. 제자리에서 새 위치를 안 보내는 기기에서는 잠깐 잘못 뜰 수 있지만, 새 위치가 오면 바로 풀리고 기록에 영향은 없어요.
- **GPS 순환(LOOP) 판정** (`hooks/useGpsCourseRecorder.js`): 기록 중에 출발점(경로 첫 지점) **15m 이내**로 돌아오면 순환 코스로 판정해서(`isLoop`, `useCourseDraftStore`) 등록할 때 `courseType: 'LOOP'`로 보내요. 아니면 `'ONE_WAY'`. 서버는 이 값을 다시 판정하지 않고 저장해요.
  - **화면 표시** (`CourseGpsRecordPage`, `KakaoRouteMap`의 `circle`·`focusLevel`): 1km 이상 기록하면 출발점에 **파란 반투명 원(반경 15m)** 을 그려요. 순환으로 판정되면 **초록 원**으로 바뀌고 "여기서 종료하면 순환 코스로 생성돼요" 말풍선이 해제될 때까지 떠 있어요. 1km 이상 기록한 뒤 출발점 **100m 안**에 오면 지도를 레벨 2로 부드럽게 확대하고, **150m 밖**으로 나가면 되돌려요.
  - **순환 완성:** 순환 상태로 [기록 완료]를 누르면 마지막 지점과 출발점을 직선으로 이어서 등록해요(`closeLoop`).
  - **출발점 보정:** 처음 받은 위치는 부정확한 경우가 많아서, 기록 시작 후 **5초** 동안 더 정확한(오차가 작은) 위치가 오면 첫 지점을 그 위치로 바꿔요.
  - **판정 조건:** 기록 거리 **1km 이상** + **일시정지가 아닐 때** + **오차 15m 이하 위치만**. 기록은 오차 50m까지 받지만(`useCurrentPosition`), 그 정도 오차로는 15m 판정을 믿을 수 없어서 판정에만 기준을 높였어요. 오차가 큰 위치는 판정에서 무시해요(연속 횟수에도 영향 없음). 다만 오차를 빼고도 15m 밖이면 확실히 밖이라서 해제 판정에 써요.
  - **확정:** 반경 안 위치가 **2번 연속**이면 순환, 반경 밖 위치가 **2번 연속**이면 해제(출발점을 지나쳐 계속 달리는 경우). 판정이 깜빡이지 않게 하려는 거예요.
  - 신호가 나쁜 곳에서는 출발점에 돌아와도 순환으로 안 잡힐 수 있어요(그러면 편도로 등록). 숫자는 파일 맨 위 상수(`START_PICK_MS`, `LOOP_ACCURACY_M`, `LOOP_CONFIRM_COUNT`)와 `utils/gpsCourse.js`의 `LOOP_RADIUS_M`에 있어요.
  - 기록 훅이 `isLoop`·`distanceFromStartM`(출발점까지 거리)을 돌려줘요 — 지도 표시·경로 닫기 같은 시각화는 아직 없어요(TODO).
- **GPS 지점 시각:** GPS 기록 지점은 `{ lat, lng, time }`이에요. `time`은 브라우저가 위치를 잰 시각(ms, `useCurrentPosition`의 `position.time`)이에요. 서버로 보낼 때 `refineRunPath`(`utils/gpsCourse.js`)가 `{ latitude, longitude, time }`으로 바꿔요 — `time`은 ISO 문자열(예: `"2026-10-30T06:00:00.000Z"`, 서버 `OffsetDateTime`), 시각이 없는 점(지도 그리기)은 `null`. 유사 코스 조회·코스 등록·완주 기록 세 API가 모두 이 함수를 거쳐요.
  - 러닝 `startedAt`/`endedAt`은 첫·마지막 지점의 시각이에요(`getRunTimes`). 시각이 없으면 "지금 − 운동 시간"으로 계산해요.
  - 서버 `CoordinateRequest`에 `time` 필드가 있어야 저장돼요(백엔드).
- **GPS 기록 중 화면 잠금** (오작동 방지, 기록하는 동안 화면이 계속 켜져 있어서): 기록 화면은 **처음부터 잠겨 있어요.** 잠겨 있으면 지도 아래 버튼 자리에 **[밀어서 잠금 해제]**(손잡이 72px)(`components/course/SlideToUnlock.jsx`)만 보이고, [기록 그만두기]와 상단 [<] 버튼은 숨겨지고(`SubHeader`의 `hideBack`), 지도는 손으로 끌거나 확대·축소할 수 없고(`KakaoRouteMap`의 `locked`, 내 위치 따라가기는 그대로), **하단 탭은 페이지 배경색으로 가려져서 안 보이고 누를 수 없어요**(자리는 그대로라 풀릴 때 화면이 안 움직여요). 끝까지(90% 이상) 밀어야 풀리고 덜 밀면 제자리로 돌아가요. 풀면 [일시정지]/[재시작]·[기록 완료]·[기록 그만두기]·[<]가 보이고 지도도 움직일 수 있고, **화면을 터치하는 동안에는 잠기지 않고, 손을 떼고 5초 동안 터치가 없으면 다시 잠겨요**(지도·빈 곳 터치도 포함). 잠금 상태는 하단 탭도 봐야 해서 `stores/useScreenLockStore.js`에 있고, 기록 화면을 벗어나면 항상 풀려요.
- **GPS 코스 = 첫 러닝 기록**: [기록 완료] → **러닝 기록** 화면에서 저장 방법을 골라요. ① **같은 코스로 완주 기록**: 비슷한 기존 코스의 완주 기록으로 저장(완주 수 +1) ② **새 코스로 공개**: 기록 저장 → 코스 확인 화면에서 코스 생성(기록이 새 코스에 연결되고 완주 수 1로 시작). 비슷한 코스 판단은 **서버에서 할 예정**이고 지금은 '출발점 200m 이내'로 임시 판단해요. 이 기능이 빠지면 `utils/courseMatch.js`와 `components/course/CourseMatchCard.jsx`만 지우면 돼요. 기록 화면에서는 화면 꺼짐을 막아요(`useWakeLock`).
- **공유 이미지** (`pages/run/RunSharePage`, 그리기는 `utils/runShareImage.js`): 지도 캡처 대신 Canvas로 직접 그려요(카카오 지도 타일은 다른 출처라 캔버스 저장이 막혀요). 최종 크기는 1080×1920(9:16, 스토리 비율)이에요. 스토리 앱 UI에 가리지 않게 기본 카드의 글자·경로는 위 220px · 아래 280px 안쪽에 둬요.
  - **기본**: 러닝이 끝난 시각으로 배경이 바뀌어요 — 새벽(5~8시) · 낮(8~17시) · 노을(17~20시) · 밤.
  - **내 사진**: 사진은 고정, 스티커만 한 손가락 끌기 · 두 손가락 크기(0.4~2배)·회전(`hooks/useStickerGesture.js`). PC는 휠 크기 · Shift+휠 회전. 움직이는 동안은 style만 바꾸고 손을 뗄 때 이미지를 다시 합성해요.
  - **스티커**: 투명 PNG. [이미지 복사] → 인스타 스토리에 붙여넣기용이에요.
  - 저장할 파일은 미리 만들어 둬요. iOS Safari는 버튼을 누른 순간에만 공유·복사를 허락해요.
  - 다른 화면에서 쓰려면 `navigate(PATHS.RUN_SHARE, { state: { run } })` — `run`의 모양은 `RunSharePage` 맨 위 주석을 봐요.
- **코스 직접 그리기 규칙** (`hooks/useCourseDrawer.js`, 숫자는 `constants/courseDraw.js`):
  - 첫 터치는 지점 하나만 찍어요. 다음 터치부터는 **마지막 지점 → 터치한 곳의 보행자 경로**를 서버(`POST /api/courses/ors`)에서 받아 구간으로 이어붙여요.
  - 찍은 지점은 경로의 **실제 도착 지점(도로 위)으로 바뀌어** 표시돼요. 첫 구간을 받으면 첫 지점도 경로의 출발 지점으로 바뀌어요. 그래서 지점과 선이 끊기지 않고 이어져 보여요.
  - 경로를 받는 동안은 **터치·되돌리기·[그리기 완료]를 막아요**. 응답 전에 화면을 나가면 요청을 취소해요.
  - 근처에 보행자 도로가 없음(`ROUTE_POINT_NOT_FOUND`), 호출 한도 초과(429), 그 밖의 실패, **구간 경로가 3km 초과**면 안내창을 띄우고 그 터치를 취소해요. 길이 0인 구간(같은 곳 다시 터치)은 조용히 무시해요.
  - 지점이 2개 이상이면 출발 지점에 **파란 반투명 원(반경 15m)** 이 보여요. **원 안이나 출발 지점 점**을 터치하면 출발 지점으로 이어서 **순환 코스**가 돼요(지도를 축소하면 점이 원보다 커서, 그때는 15m보다 먼 곳도 점 위면 순환으로 인정해요). 순환이 되면 출발 지점이 **↻ 모양**으로 바뀌고 그 위에 **"순환 코스예요" 말풍선**이 3초 떴다 사라져요(`KakaoRouteMap`의 `isLoop`). 순환이 되면 더 찍을 수 없고, 되돌리기로 마지막 구간을 지우면 ↻가 다시 `1`로 돌아오고 다시 찍을 수 있어요.
  - 지점을 찍은 뒤 **하단 탭·뒤로 가기 등으로 화면을 벗어나려 하면** 임시저장된다는 확인창이 떠요([계속 그리기] / [이동], `useBlocker`). 지점이 없을 때, [그리기 완료], 비슷한 코스 안내창의 버튼으로 나갈 때는 뜨지 않아요.
  - 되돌리기는 **구간 하나씩**(구간 + 그 끝 지점). 총거리는 구간별 경로 거리(서버 응답 `distanceKm`)의 합이고, **1km 이상**이어야 [그리기 완료]가 눌려요.
  - 지점은 **최대 20개**예요(`MAX_DRAW_POINTS`, 경로 API 호출 횟수 제한). 20개를 찍은 뒤에는 출발 지점 원·점 터치(순환 완성)만 받고, 그 밖의 터치는 경로를 요청하지 않고 안내창을 띄워요. 툴바에 `지점 n/20개`로 보여요.
  - 총거리는 **최대 40km**예요(`MAX_DRAW_COURSE_KM`, 코스 생성 때 보내는 경로 좌표가 너무 많아지지 않도록). 이미 40km면 터치해도 경로를 요청하지 않고, 받은 구간을 더해 40km를 넘으면 그 구간은 버려요. 둘 다 안내창이 떠요.
  - [코스 생성]을 누르면 썸네일·사진을 올린 뒤 `POST /api/courses/draw`로 저장해요(`api/courses.js`의 `createDrawCourse`). 경로는 `toDrawCoursePath`(`utils/gpsCourse.js`)로 `{ latitude, longitude }`로 바꾸고(2000개 넘을 때만 줄임), `distanceM`은 그 경로를 하버사인으로 잰 값이에요(서버가 90~101% 검증). 유사 코스 조회는 하지 않아요.
  - **경로 서비스 장애 시 직선 연결** (`useCourseDrawer`의 `toFallbackNotice`): 호출 한도 초과(429), 서버 오류(5xx), 네트워크 오류·타임아웃이면 마지막 지점에서 터치한 곳까지 직선으로 잇고 거리는 직선거리로 계산해요. 지도 가운데에 이유를 3초 동안 보여줘요(`ROUTE_FALLBACK_NOTICES`). 구간·총거리·지점 수 규칙은 똑같이 적용돼요. 근처에 보행자 도로가 없을 때(400)와 그 밖의 오류(401 등)는 터치를 취소하고 안내창을 띄워요. 등록된 코스에는 직선 구간 표시가 남지 않아요.
  - 겹치는 경로(`KakaoRouteMap`의 `offsetLine`): 선을 진행 방향 오른쪽으로 3px 밀어 그려서(`getOffsetPath`) 왕복 구간은 두 줄로 나란히 보여요. 번호 지점도 앞뒤 구간이 밀린 방향의 평균만큼 옮겨서(`getOffsetMarkers`) 편도는 선 위에, 유턴 지점은 두 줄 가운데에 놓여요. 화면 표시만 바뀌고 저장되는 경로 좌표는 그대로예요. 코스 상세 지도(`CourseRouteMap`)는 지도를 못 불러오면(키 없음, SDK 로드 실패) 코스 썸네일(`courseThumbnail`)을 대신 보여주고, 썸네일도 없거나 깨지면 안내 문구를 보여줘요. 지도 타일이 2초 안에 다 안 와도 썸네일을 보여주고, 나중에 다 오면 지도로 돌아가요(`tilesloaded`, SDK에 타일 실패 알림이 없어서 시간으로 판단해요). 코스 상세 지도도 같은 방식으로 그려요(코스 종류 구분 없음, 출발점만 표시). 미는 거리는 두 지도가 `getLineOffsetM`(`utils/geo.js`)을 같이 써요.
  - 지도의 번호 지점은 찍은 지점(`anchors`)만, 선은 합친 경로(`points`) 전체를 그려요(`KakaoRouteMap`의 `markers`). 지도 더블탭 확대는 꺼 뒀어요.
- **코스 생성 흐름**: 방법 선택 → (직접 그리기 또는 GPS 기록) → **코스 확인** → 코스 목록. 코스 확인 화면은 `useCourseDraftStore`의 경로만 읽으니 **GPS 방식도 경로만 store에 넣으면 그대로 재사용**돼요. 그리던 경로는 선택 화면에서 새로 시작할 때 비워요(확인 화면에서 비우면 '경로 없음' 규칙 때문에 그리기 화면으로 튕겨요).
- **코스 임시저장** (`utils/courseDraftBackup.js`, `localStorage`): 만들던 코스를 저장해서 화면을 벗어나거나 브라우저가 페이지를 닫아도 이어갈 수 있어요.
  - **저장:** GPS는 지점이 찍힐 때마다(3초)·일시정지·화면 숨김·화면 이탈 때, 그리기는 지점을 찍거나 되돌릴 때. 매번 전체를 덮어써요(6시간 기록도 약 425KB).
  - **복구:** 코스 생성 탭에 들어올 때는 안 뜨고, **GPS / 직접 그리기를 고를 때** [이어하기] / [GPS로 새로 시작]·[그리기로 새로 시작] 안내창이 떠요(`CourseCreatePage`). [이어하기]는 고른 방법과 상관없이 임시저장된 방식으로, 새로 시작은 임시저장을 지우고 고른 방법으로 가요. 경로가 메모리에서 사라진 채 코스 생성 하위 화면으로 들어오면(새로고침 등) `RequireNoCourseDraftBackup`이 코스 생성 탭으로 보내서 바로 물어봐요([새로 시작]은 탭에 남아요). 새 기록이 임시저장을 덮어쓰지 않게 하려는 거예요.
  - **GPS 이어하기:** 시간을 이어받고 **일시정지 상태**로 시작해요. 재시작 규칙(`RESUME_RADIUS_M`)이 그대로 적용돼서 화면이 꺼진 동안의 구간이 직선으로 이어지지 않아요. 화면이 꺼진 동안은 웹에서 위치를 받을 수 없어서 그 구간은 비어요.
  - **삭제:** 코스 등록·완주 기록 저장 성공, [기록 그만두기], [새로 시작], 그리기 지점을 다 되돌렸을 때, 24시간 경과.
  - **계정:** 회원 ID를 같이 저장하고 다른 계정이면 보여주지 않아요. 로그아웃해도 지우지 않아서, 토큰이 만료돼도 다시 로그인하면 이어갈 수 있어요.
- 코스 목록은 **기본 최신순**이라 방금 만든 코스가 맨 위에 보여요. 코스 태그는 그룹별로 지형·화장실은 하나만, 노면·기타는 여러 개 고를 수 있어요.
- **모임 개설은 API(`POST /api/crews`, `api/crews.js`)로 연동돼 있어요** (로그인 필요). 모임명은 받지 않고 `코스명 10/30 06:30`으로 만들어 보내요. 서버가 다시 검사하고, 실패 이유(400·409)는 버튼 위에 그대로 보여줘요.
  - 입력 규칙 (`constants/meeting.js`): 날짜·시간(5분 단위, 지금 이후) · 목표 페이스(3'00"~9'00", 10초 단위) · **매너점수 제한**(기본 100, ±5, 0~200) · **참가확정시간**(기본 30분, ±5분, 5~30분) · 모집 인원(2~4명)
  - 참가확정시간 옆 (i)를 누르면 화면 이동 없이 안내 말풍선이 떠요(바깥 클릭·ESC로 닫힘).
  - **출발지·도착지**: 코스 이미지를 탭하면 크게 열리는 `MeetingPointPicker`에서 골라요. 기본값은 코스의 출발지·도착지예요.
    - 편도: 출발지·도착지는 그대로, [출발지·도착지 바꾸기]로 서로 위치만 바꿔요
    - 순환: 코스 선 위를 탭하면 가장 가까운 선 위 지점이 출발지이자 도착지가 돼요
    - 코스 API 전이라 경로·코스 종류는 `mocks/courseRoutes.js`가 임시로 만들어요(올림픽공원·남산·석촌호수 = 순환). 코스 상세 API가 생기면 `getCourseRoute` 자리를 서버 값으로 바꾸고 이 파일을 지워요(TODO). 지도는 지금 경로만 그리고, 카카오맵 연동은 TODO예요.
  - 모임방 API 전이라 개설 후에는 코스 상세로 `replace` 이동해요. 모임방 API가 생기면 응답의 `crewId`로 모임방에 가도록 바꿔요(TODO).

---

## 4. 팀 규칙 (디자인 통일) ★ 꼭 지켜주세요

1. **색상·크기는 `tokens.css` 변수만 쓰기**
   ```css
   color: var(--color-primary);       /* ✅ */
   color: #2563eb;                    /* ❌ hex 직접 사용 금지 */
   padding: var(--space-4);           /* ✅ 간격은 4px 단위 토큰 */
   ```
2. **공통 컴포넌트를 먼저 찾기** — `src/components/common/`에 있으면 그대로 가져다 쓰기.
   없는 게 필요하면 **새로 만들기 전에 팀 채널에 공유**해서 중복을 막아요.
   ```jsx
   import { Button, Card, Badge } from '@/components/common'
   ```
3. **화면 1개 = `Page.jsx` + `Page.module.css` 한 쌍.** 다른 페이지의 CSS를 import 하지 않기.
4. **주소 문자열을 직접 쓰지 않기** — `constants/navigation.js`의 `PATHS`와 함수를 사용.
   ```jsx
   <Button to={courseDetailPath(3)}>   // ✅
   <Button to="/courses/3">            // ❌
   ```
5. **import는 `@/`로 시작** (`@/` = `src/`). `../../../` 같은 상대 경로는 같은 폴더 안에서만 써요.
6. **API 연동 전 임시 코드에는 `// TODO:` 주석**을 달아요. 나중에 `TODO`로 검색해서 한 번에 찾을 수 있어요.
7. **커밋 전 `npm run lint` 통과**가 필수예요.

### 새 화면 추가하는 법
1. `src/pages/<기능>/NewPage.jsx` + `NewPage.module.css` 만들기
2. `constants/navigation.js`의 `PATHS`에 주소 추가
3. `App.jsx`에 `<Route>` 추가
   - 하단 탭 첫 화면이면 Route가 아니라 `BOTTOM_TABS`와 `components/layout/TabPanels.jsx`의 `TAB_PAGES`에 추가해요 (주소 등록은 자동)
   - 하위 화면(뒤로가기 헤더)이면 두 번째 `<Route element={<AppLayout showHeader={false} />}>` 안에 넣고, 페이지 맨 위에 `<SubHeader title="..." />`를 둬요.
4. 하단 탭이나 더보기 메뉴에 넣어야 하면 `BOTTOM_TABS` / `MORE_MENU`에 추가해요. 하단 탭이 어떤 주소에서 선택돼 보일지는 `BottomNav.jsx`의 `isTabActive`에 있어요.

### 아이콘 추가하는 법
`components/icons/Icon.jsx`의 `PATHS`에 24×24 기준 SVG `<path>`를 추가하고 `<Icon name="새이름" />`으로 써요.

---

## 5. 공통 컴포넌트 목록 (`@/components/common`)

| 컴포넌트 | 용도 | 예시 |
|---|---|---|
| `Button` | 버튼. `to`를 주면 페이지 이동 링크가 됨 | `<Button variant="outline" size="sm" leftIcon="edit">` |
| `IconButton` | 아이콘만 있는 버튼 (`label` 필수) | `<IconButton icon="share" label="공유" />` |
| `Card` | 흰 배경 + 둥근 모서리 + 그림자 | `<Card padding="none">` |
| `Badge` | 상태 표시 | `<Badge tone="gray" variant="soft">마감</Badge>` |
| `Tabs` | 탭(`segment`) / 필터 칩(`chip`) | `<Tabs items={[...]} value={v} onChange={setV} />` |
| `Input` / `TextArea` | 입력칸 (라벨, 글자 수, 에러, 왼쪽 아이콘) | `<Input label="제목" leftIcon="search" />` |
| `SelectSheet` | 누르면 아래에서 선택 창이 뜨는 셀렉트 | 지역 선택, 정렬 |
| `Modal` | 아래에서 올라오는 모달 (ESC·바깥 클릭 시 닫힘) | 리뷰, 러닝 종료 확인 |
| `Stepper` | − 숫자 + (`step` 간격, `size="sm"` 작은 크기, `format` 표시 글자) | 모집 인원, 매너점수 제한(±5), 참가확정시간(`30분`) |
| `Checkbox` | 체크박스 + 라벨 | 마감된 모임 제외 |
| `ListItem` | 한 줄 목록 + `>` 또는 오른쪽 요소 | 더보기 메뉴, 공지 목록 |
| `Accordion` | 접고 펼치는 카드 | 더보기 메뉴 그룹, FAQ |
| `Notice` | 노란/파란 안내 박스 | 인원 제한, GPS 오류 |
| `StatGrid` | 라벨 + 큰 숫자 가로 나열 | 거리·시간·완주·별점 |
| `StatItem` | 아이콘 + 작은 수치 | 카드 안 `5.0km` |
| `Rating` | 별점 (읽기 전용) | 리뷰 |
| `ImagePicker` | 이미지 첨부 (최대 장수 지정). `onChange`의 두 번째 값으로 새로 고른 파일을 받아 업로드해요 | 리뷰 사진(1장), 코스 이미지(1장) |
| `TagChip` | 눌러서 고르는 태그 버튼 | 리뷰 태그, 코스 태그 |
| `Avatar` | 프로필 동그라미 (이름 첫 글자) | 참가자, 댓글 |
| `PageTitle` / `SectionHeader` | 페이지 제목 / 섹션 제목 + 전체보기 | |
| `ScrollRow` | 화면 끝까지 이어지는 가로 스크롤 | (지금은 쓰는 화면 없음) |
| `BottomCTA` | 하단 탭 위에 붙는 주요 버튼 영역 | 모집하기, 러닝 시작 |
| `EmptyState` | 목록이 비었을 때 안내 | 검색 결과 없음 |
| `MapThumbnail` | 썸네일 이미지가 없을 때 대신 보여줄 회색 바탕 + 경로(좌표가 있을 때) | 코스 카드, 모임 화면 |
| `MapAttribution` | 지도 출처 "© OpenStreetMap" (썸네일 목록 아래 한 번) | 코스 목록, 홈, 내 기록 |

---

## 6. 데이터와 상태

### 임시 데이터 (`src/mocks/`)
- `courses.js`, `meetings.js`, `support.js` — **API 연동 전까지만** 사용해요. (리뷰는 API로 연동돼서 임시 데이터를 지웠어요)
- 백엔드 API를 만들 때 **이 파일의 필드 이름과 구조를 참고**하면 프론트 수정이 최소화돼요.

  | 데이터 | 주요 필드 |
  |---|---|
  | 코스 | `id, title, district, dong, startLat, startLng, distanceKm, paceSec, likes, completions, tags[{label, highlight}], recommended, limitNotice?, createdAt` |
  | 리뷰 (API) | `reviewId, content, imageUrl, createdAt("2026-10-21T19:20:00+09:00"), mine, tags?[{tagId, category, name}]` — 작성자 이름·별점은 응답에 없어요. `tags`는 백엔드 추가 예정이라 오기 전까지 리뷰 내용 아래 태그가 안 보여요 |
  | 모임 | `id, courseId, date("2026-10-24"), time("06:30"), paceSec, max(2~4), status(OPEN/RUNNING/FINISHED), host, participants[], comments[]` |

- **단위:** 페이스는 **초/km 숫자**(`330`)로 저장하고, 화면 표시는 `formatPace(330)` → `5'30"`로 해요. 거리는 km 숫자예요.
- 코스의 **리뷰 수**는 서버 코스 데이터의 `reviewCount`를 써요 (코스 API 연동 전이라 지금은 0).
- 모임의 "마감"은 따로 저장하지 않아요. **참가자 수 ≥ 최대 인원**이면 마감으로 계산해요(`utils/meeting.js`).

### 전역 상태 (`src/stores/`, zustand)
| 파일 | 내용 | 저장 위치 |
|---|---|---|
| `useMeetingStore.js` | 모임 목록 + 개설·참가·취소·댓글·시작·종료 | **sessionStorage** (새로고침해도 유지, 탭을 닫으면 초기화) |
| `useCourseStore.js` | 코스 목록 + 코스 생성 (`getCourse(id)`도 여기) | **sessionStorage** |
| `useLikeStore.js` | 찜한 코스 id 목록 | 메모리 (새로고침하면 초기화) |
| `useCourseDraftStore.js` | 만들고 있는 코스의 경로(`points`)·걸린 시간 — 그리기/GPS 기록 ↔ 러닝 기록 ↔ 코스 확인 화면 공유. 직접 그리기는 찍은 지점(`anchors`)·구간(`segments`)·순환 여부(`isLoop`)도 갖고, `points`는 구간들을 합쳐 자동으로 채워요 | 메모리 (새로 만들기 시작할 때 초기화). 임시저장은 `utils/courseDraftBackup.js`가 `localStorage`에 따로 해요 |
| `useScreenLockStore.js` | 화면 잠금 여부 — GPS 코스 기록 화면이 잠그고 풀어요. 잠겨 있으면 하단 탭을 배경색으로 가림 | 메모리 (기록 화면을 벗어나면 풀림) |
| `useAuthStore.js` | 로그인 상태(`user`, 로그인 전이면 `null`) + 로그인·회원가입·로그아웃 | `user`만 **localStorage** (탭을 닫아도 로그인 유지). access token은 메모리, refresh token은 서버가 HttpOnly 쿠키로 관리 |

```jsx
// 꺼내 쓰는 법
const meetings = useMeetingStore((state) => state.meetings)
const joinMeeting = useMeetingStore((state) => state.joinMeeting)
```
- 임시 모임 데이터가 꼬이면 개발자도구 → Application → Session Storage → `runp-meetings-v2`를 삭제하세요.
- 임시 데이터 구조를 바꿨다면 `useMeetingStore.js`의 저장 이름 끝 숫자(`-v2`)를 올려요. 그래야 팀원들 브라우저에 남은 예전 데이터가 무시돼요.
- **현재 사용자**는 `constants/user.js`의 `CURRENT_USER`(임시: 이름, 이메일, 지역, 매너점수)예요. 로그인을 붙이면 여기만 바꾸면 돼요.
- **로그인 상태**는 `useAuthStore`에 있어요. 하단 탭은 로그인 전이면 `BOTTOM_TABS`의 `guest` 값([로그인])으로 바뀌고, 로그인 없이 `/mypage`에 들어오면 `/login`으로 보내요. 로그인·회원가입은 API(`/api/auth/login`, `/api/members`)로 연동돼 있지만, 다른 화면(모임·코스)은 아직 `CURRENT_USER.name`으로 '나'를 구분해요.
- **회원가입 입력값**은 서버 `member` 테이블 기준이에요: `login_id`(로그인 아이디, PK는 `member_id`) · `password` · `email` · `phone`. 닉네임은 받지 않아요. 약관 동의는 `member_terms`에 저장될 값으로, 약관별 필수 여부는 `constants/terms.js`의 `required`에 있어요(서버 `is_mandatory`로 교체 예정). 입력 규칙(정규식)은 `pages/auth/AuthPage.jsx` 맨 위에 있어요.
- **매너점수**: 용어는 **매너점수**로 통일해요(심박수·매너온도라고 쓰지 않아요). 서버와 같이 0~200점, 처음 100점이에요(`constants/user.js`의 `MIN/MAX/INITIAL_MANNER_SCORE`). 평가 규칙은 이용안내 > 매너점수 탭에 있어요(`constants/guide.js`).
- **내 러닝 기록**(달린 코스·만든 코스·쓴 후기)은 모두 서버 API로 불러와요: `api/runningRecords.js`(GET `/api/members/me/running-records`) · `api/courses.js`의 `getMyCourses` · `api/reviews.js`의 `getMyReviews`. 달린 코스는 모임 러닝 · GPS 코스 등록 · 같은 코스 완주 기록이 모두 들어와요.

### API 연동
- 서버 주소는 `VITE_API_BASE_URL`이에요. 배포 빌드는 GitHub Environment 변수로 넣어요.
- **로컬**: `.env.local`의 `VITE_API_BASE_URL`을 비워 두고 백엔드를 `localhost:8080`으로 띄운 뒤 `npm run dev` 하면, 개발 서버가 `/api` 요청을 백엔드로 넘겨줘요(`vite.config.js`의 proxy, CORS 걱정 없음). 백엔드 주소가 다르면 `VITE_API_PROXY_TARGET`을 바꿔요.
- 모든 호출은 `api/client.js`의 `client`로 해요. 응답 봉투 `{ code, message, data }`에서 **`data`만** 돌려줘요.
  ```js
  import client from './client'
  export const getReviews = ({ courseId, cursor }) => client.get('/api/reviews', { params: { courseId, cursor } })
  ```
- 실패하면 `ApiError`(`status`, `serverMessage`)를 던져요. 화면 문구는 `getErrorMessage(error, 문구표, 기본문구)`로 바꿔요 (예: `constants/review.js`의 `REVIEW_ERROR_MESSAGES`). 서버 message가 이미 화면 문구인 로그인·회원가입은 문구표 자리에 `null`을 넣어 그대로 보여줘요.
- **로그인 토큰**: 로그인하면 `api/authInterceptor.js`가 요청마다 `Authorization: Bearer {accessToken}`을 붙이고, 401이 오면 refresh token으로 재발급해서 한 번 다시 보내요. 각 API 파일에서 따로 할 일은 없어요.
  - access token은 **메모리에만** 있어요(저장소에 안 써요). 새로고침·탭을 다시 열어 사라지면, 첫 요청 전에 자동으로 다시 받아요.
  - refresh token은 서버가 **HttpOnly 쿠키**(`refresh_token`, `Path=/api/auth`)로 내려줘요. JS로는 읽을 수 없고, 브라우저가 재발급·로그아웃 요청에 알아서 실어 보내요(`client.js`의 `withCredentials: true`).
- **이미지**는 `api/images.js`의 `uploadImage(file, IMAGE_PURPOSE.REVIEW)`로 S3에 바로 올리고, 받은 `imageKey`만 각 API에 넘겨요. (S3 버킷 CORS에 프론트 주소의 PUT 허용이 필요해요)
- **보행자 경로(ORS)** 는 `api/courses.js`의 `getWalkingRoute({ from, to }, signal)`로 우리 서버(`POST /api/courses/ors`)를 거쳐 받아요. ORS 키는 브라우저에 노출되면 누구나 호출 한도를 써버릴 수 있어서 **서버에만 두고, 프론트 `.env`에 넣지 않아요.** (카카오맵 JS 키는 등록한 도메인에서만 동작해서 프론트에 둬도 돼요)
- 각 화면의 `// TODO: GET /api/...` 주석 위치를 API 호출로 바꾸고, `mocks/`와 store의 임시 로직은 지워요.

---

## 7. 러닝(GPS) 기능 주의사항 ⚠️

- **https 또는 localhost에서만 동작해요.** GPS와 화면 꺼짐 방지는 보안 환경에서만 허용돼요.
  휴대폰에서 `http://192.168.x.x:5173`으로 접속하면 **둘 다 막혀요.** 휴대폰으로 테스트하려면 Vite https 설정(`@vitejs/plugin-basic-ssl`)이나 ngrok 같은 터널이 필요해요.
- **화면 꺼짐 방지** (`hooks/useWakeLock.js`, Screen Wake Lock API)
  - 러닝 화면에 있는 동안만 화면이 자동으로 꺼지지 않아요.
  - 사용자가 **전원 버튼을 누르거나 다른 앱으로 가면 웹에서는 GPS를 받을 수 없어요.** 브라우저 자체의 한계예요.
  - iOS 16.4 미만 등 지원하지 않는 브라우저에서는 "화면을 켜 두세요" 안내가 떠요.
- **GPS 추적** (`hooks/useRunTracker.js`)
  - 오차 50m 초과 위치는 버리고, 3m 미만 이동은 무시해요. 위치가 튀거나 제자리에서 거리가 늘어나는 것을 막기 위해서예요.
  - PC(와이파이 위치)는 오차가 커서 경로가 거의 안 그려질 수 있어요. 실제 테스트는 휴대폰 야외에서 해요.
- 러닝 중에 하단 탭으로 다른 화면에 가면 **기록이 멈춰요.** 막을지 정책 결정이 필요해요.
- 러닝 지도는 지금 **격자 배경 위에 경로만** 그려요. 카카오맵/네이버맵 연동은 TODO예요(`components/meeting/LiveRouteMap.jsx`).

---

## 8. 개발하며 겪은 문제와 해결 (같은 실수 반복 방지)

| 증상 | 원인 | 해결 |
|---|---|---|
| 목록에서 스크롤한 채 상세로 가면 중간부터 보임 | `BrowserRouter`는 페이지가 바뀌어도 스크롤을 초기화하지 않음 | `components/layout/ScrollToTop.jsx`로 주소가 바뀔 때마다 맨 위로 (탭 화면은 탭마다 스크롤 영역이 따로라 영향 없음) |
| 탭을 바꿀 때 화면 내용이 위아래로 왔다 갔다 함 | 탭들이 페이지 스크롤 하나를 같이 써서, 탭마다 길이가 다르면 브라우저가 스크롤 위치를 강제로 조정함 | 탭 화면마다 스크롤 영역을 따로 두고 페이지는 화면 높이에 고정 (`TabPanels.module.css`의 `.panel`) |
| `useBlocker` 에러: *must be used within a data router* | `<BrowserRouter>`에서는 화면 이동 막기를 쓸 수 없음 | `App.jsx`를 `createBrowserRouter` + `RouterProvider`로 바꿨어요. Route 목록은 그대로 JSX로 써요 |
| 탭 슬라이드 중 탭 안의 모달 위치가 어긋남 | 애니메이션 동안 탭 화면에 `transform`이 걸리면 그 안의 `position: fixed`가 화면이 아니라 탭 기준이 됨 | 슬라이드(280ms) 동안만 생기는 현상이에요. 끝나면 `transform`이 없어져서 정상이에요 |
| 화면이 좌우로 살짝씩 밀림 | 페이지마다 스크롤바가 생겼다 사라짐 | `index.css`에서 **모든 스크롤바 숨김** (스크롤은 됨) |
| 날짜·시간 칸에 아이콘이 2개 | 브라우저 기본 달력 아이콘 + 우리 아이콘 | 기본 아이콘을 투명하게 칸 전체에 덮음 (`Field.module.css`) |
| `npm run lint` 에러: *Compilation Skipped / preserve-manual-memoization* | React Compiler 규칙: `useCallback` 의존성 배열 불일치 | **`useCallback`/`useMemo`를 직접 쓰지 않아도 돼요** (컴파일러가 최적화) |
| 지도 클릭 함수를 바꾸면 카카오맵이 통째로 다시 만들어짐 | 지도를 만드는 effect가 `onMapClick`에 의존 | `KakaoRouteMap`은 클릭 연결을 한 번만 하고 최신 함수를 ref로 불러요. 화면에서는 아무 함수나 넘겨도 돼요 |
| 개발 모드에서 화면 꺼짐 방지가 해제되지 않고 남음 | `main.jsx`의 `StrictMode`가 개발 때 effect를 일부러 두 번 실행 | 정상 동작이에요. effect에는 꼭 정리(cleanup) 함수를 쓰고, 비동기 요청은 "이미 화면을 벗어났는지" 확인 (`useWakeLock.js` 참고) |

> 💡 lint 규칙 참고: `useEffect` 안에서 바로 `setState`를 호출하면 lint 에러가 나요.
> 값은 렌더링 중에 계산하고, `setState`는 이벤트 핸들러(클릭 등)나 콜백(타이머, GPS 수신 등) 안에서 호출하세요.

---

## 9. 아직 남은 일 (TODO)

- [ ] 백엔드 API 연동 (`TODO`로 검색)
- [ ] 로그인 / 회원가입 → `CURRENT_USER` 교체
- [ ] 지도 API 연동 (코스 생성 경로 그리기, 러닝 지도)
- [ ] 기존 코스 썸네일을 지도 썸네일로 다시 만들기 (서버에 썸네일 교체 API 필요)
- [ ] 러닝 기록 공유 이미지 생성 (러닝 기록 화면의 [이미지 생성하기])
- [ ] 기존 코스와 경로 유사도 판단 (서버)
- [ ] 코스 작성자 정보 → "내가 만든 코스" (지금은 임시 데이터에 작성자가 없어 항상 0개)
- [ ] 매너점수 평가(좋아요·싫어요) 기능과 API
- [ ] 공지 상세 · 문의 상세 화면
- [ ] 마이페이지 계정 관리(차단 목록 관리, 사용자 정보 수정, 로그아웃) 화면
- [ ] 공유 버튼 누른 뒤 "링크 복사됨" 안내 (Toast 컴포넌트 필요)
- [ ] 러닝 중 다른 화면 이동 시 처리 정책 — 모임 러닝(`RunningPage`)은 아직 그대로. GPS 코스 기록은 이동 확인창으로 결정·적용
- [x] 하단 탭 슬라이드 전환 · 탭 화면 유지 · 처음 열 때만 로딩
- [x] 리뷰 API 연동 (목록·작성·수정·삭제, 사진 업로드)
- [x] 리뷰 지형·노면·화장실·기타 태그 (태그 목록 API 연동)
- [ ] 마이페이지 "내가 쓴 후기" API 연동
- [ ] 코스 이미지 업로드 — `uploadImage(file, IMAGE_PURPOSE.COURSE)`로 연결 가능
- [x] 코스 직접 그리기 — 보행자 경로 구간 이어붙이기 · 순환 코스 · 구간 되돌리기 (프론트)
- [ ] 보행자 경로 프록시 API `POST /api/courses/ors` (백엔드) — 없으면 그리기 화면에서 두 번째 지점부터 '경로를 불러오지 못했어요'가 떠요
- [ ] 코스 생성 API `POST /api/courses` — 직접 그린 코스는 합친 경로(`points`)를 보내요. 좌표가 많을 수 있어 페이로드 크기·경로 단순화 협의 필요
