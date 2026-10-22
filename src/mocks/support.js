export const NOTICES = [
  { id: 6, title: '안녕하세요 RunP 운영진입니다.', createdAt: '2026.10.20', pinned: true },
  { id: 5, title: '유효하지 않은 코스 등록에 대한 안내 및 조치 기준', createdAt: '2026.10.15', pinned: true },
  { id: 4, title: '10월 정기 점검 안내 (10/28 02:00~04:00)', createdAt: '2026.10.10' },
  { id: 3, title: '모임 노쇼 제재 정책이 변경됩니다', createdAt: '2026.10.01' },
  { id: 2, title: '위치정보 이용약관 개정 안내', createdAt: '2026.09.20' },
  { id: 1, title: '런팟 서비스 오픈 안내', createdAt: '2026.09.01' },
]

// status: WAITING(답변대기) | ANSWERED(답변완료)
export const INQUIRIES = [
  { id: 4, title: '이 코스 이상해요', createdAt: '2026.10.21', status: 'WAITING' },
  { id: 3, title: '모임 참여 취소가 안 돼요', createdAt: '2026.10.18', status: 'WAITING' },
  { id: 2, title: '프로필 사진 변경 문의', createdAt: '2026.10.12', status: 'WAITING' },
  { id: 1, title: '코스 거리가 실제와 달라요', createdAt: '2026.10.02', status: 'ANSWERED' },
]

export const FAQS = [
  { id: 1, question: '코스는 어떻게 만드나요?', answer: '하단 [코스 생성] 탭에서 지도 위에 경로를 그린 뒤 이름과 설명을 입력하면 등록돼요.' },
  { id: 2, question: '모임 참여를 취소하고 싶어요.', answer: '모임 상세 화면에서 [참여 취소]를 눌러주세요. 시작 3시간 이내에는 취소할 수 없어요.' },
  { id: 3, question: '페이스는 어떻게 계산되나요?', answer: '1km를 달리는 데 걸리는 평균 시간이에요. 예를 들어 6\'30"는 1km에 6분 30초가 걸린다는 뜻이에요.' },
  { id: 4, question: '부적절한 코스나 회원을 신고하려면?', answer: '[고객센터 > 민원 작성]에서 신고 내용을 남겨주시면 운영진이 확인 후 조치해요.' },
  { id: 5, question: '위치 권한을 꼭 허용해야 하나요?', answer: '코스 생성과 주변 모임 찾기에 필요해요. 허용하지 않아도 목록 조회는 가능해요.' },
]
