// 리뷰 임시 데이터 (화면에서는 stores/useReviewStore.js를 통해 사용)
// photos: 임시 이미지 (picsum.photos). 실제로는 업로드한 이미지 URL
// tags: constants/review.js의 REVIEW_TAGS 중에서 선택
const photo = (seed) => `https://picsum.photos/seed/runp-${seed}/400/400`

export const REVIEWS = [
  {
    id: 1, tags: ['평지', '화장실', '밤 조명 밝음'], courseId: 1, author: '새벽러너', rating: 5, createdAt: '2026.10.21',
    content: '노면이 평탄하고 조명이 밝아서 퇴근 후에 달리기 정말 좋아요. 중간에 화장실도 있어서 편했습니다.',
    photos: [photo('1a'), photo('1b'), photo('1c')],
  },
  {
    id: 2, tags: ['한강뷰'], courseId: 1, author: '한강토끼', rating: 5, createdAt: '2026.10.18',
    content: '노을 질 때 뛰면 경치가 최고예요. 주말 오후엔 사람이 많아서 오전을 추천해요!',
    photos: [photo('1d')],
  },
  {
    id: 3, tags: ['평지'], courseId: 1, author: '페이스메이커', rating: 4, createdAt: '2026.10.09',
    content: '5km 딱 맞게 끊겨서 기록 재기 좋아요. 자전거가 가끔 빠르게 지나가니 조심하세요.',
    photos: [],
  },
  {
    id: 4, tags: ['언덕', '그늘 많음'], courseId: 2, author: '산타는러너', rating: 5, createdAt: '2026.10.12',
    content: '오르막이 꽤 있지만 정상에서 보는 서울 풍경이 다 보상해줘요. 트레일화 추천합니다.',
    photos: [photo('2a'), photo('2b')],
  },
  {
    id: 5, tags: ['그늘 많음'], courseId: 2, author: '주말런', rating: 4, createdAt: '2026.09.28',
    content: '숲길이라 여름에도 시원했어요. 초보자에겐 조금 힘들 수 있어요.',
    photos: [],
  },
  {
    id: 6, tags: ['한강뷰', '평지'], courseId: 3, author: '망원동주민', rating: 5, createdAt: '2026.10.15',
    content: '망원시장 들렀다가 뛰기 좋은 코스! 노을이 정말 예뻐요.',
    photos: [photo('3a')],
  },
  {
    id: 7, tags: ['초보 추천', '화장실'], courseId: 4, author: '송파러너', rating: 4, createdAt: '2026.10.05',
    content: '공원 안이라 차 걱정 없이 뛸 수 있어요. 처음 달리기 시작하는 분께 추천.',
    photos: [photo('4a'), photo('4b')],
  },
  {
    id: 8, tags: ['밤 조명 밝음'], courseId: 7, author: '잠실새내', rating: 5, createdAt: '2026.10.20',
    content: '한 바퀴 2.6km라 인터벌 훈련하기 좋아요. 밤에도 밝아요.',
    photos: [photo('7a')],
  },
  {
    id: 9, tags: [], courseId: 7, author: '러닝초보', rating: 4, createdAt: '2026.10.19',
    content: '사람이 많을 땐 속도 내기 어렵지만 분위기가 좋아요.',
    photos: [],
  },
]

