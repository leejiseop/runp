// 백엔드 API 연동 전 임시 데이터
// startLat/startLng: 코스 출발 지점 좌표 (모임 목록 '거리 가까운순' 정렬에 사용)

// 화면에서는 stores/useCourseStore.js를 통해 사용해요. 리뷰 수·평균 별점은 리뷰 store에서 계산해요
export const COURSES = [
  {
    id: 1, startLat: 37.5284, startLng: 126.9326, title: '여의도 한강공원 코스', district: '영등포구', dong: '여의동', distanceKm: 5.0, paceSec: 380,
    likes: 324, completions: 1284, createdAt: '2026-09-12', recommended: true, mapSeed: 0,
    limitNotice: '코스 일부 구간이 지자체 단체 이용 제한 구간이에요.', // 모임 개설 시 보여줄 안내 (선택)
    tags: [{ label: '평탄한 노면' }, { label: '언덕 적음' }, { label: '화장실 2곳' }, { label: '밤 조명 밝음', highlight: true }],
  },
  {
    id: 2, startLat: 37.5925, startLng: 126.9645, title: '북악산 둘레길 코스', district: '종로구', dong: '부암동', distanceKm: 6.8, paceSec: 430,
    likes: 289, completions: 642, createdAt: '2026-08-30', recommended: true, mapSeed: 2,
    tags: [{ label: '숲길' }, { label: '오르막 많음' }, { label: '경치 좋음', highlight: true }],
  },
  {
    id: 3, startLat: 37.5551, startLng: 126.8957, title: '망원 한강 코스', district: '마포구', dong: '망원동', distanceKm: 4.5, paceSec: 360,
    likes: 201, completions: 980, createdAt: '2026-10-02', recommended: false, mapSeed: 1,
    tags: [{ label: '평탄한 노면' }, { label: '자전거 도로 인접' }, { label: '노을 명소', highlight: true }],
  },
  {
    id: 4, startLat: 37.5202, startLng: 127.1214, title: '올림픽공원 순환 코스', district: '송파구', dong: '방이동', distanceKm: 5.0, paceSec: 370,
    likes: 176, completions: 811, createdAt: '2026-09-25', recommended: true, mapSeed: 3,
    tags: [{ label: '공원 순환' }, { label: '화장실 3곳' }, { label: '초보 추천', highlight: true }],
  },
  {
    id: 5, startLat: 37.5444, startLng: 127.0374, title: '서울숲 산책 런', district: '성동구', dong: '성수동', distanceKm: 3.2, paceSec: 420,
    likes: 143, completions: 455, createdAt: '2026-10-15', recommended: false, mapSeed: 1,
    tags: [{ label: '짧은 코스' }, { label: '그늘 많음', highlight: true }],
  },
  {
    id: 6, startLat: 37.5537, startLng: 126.9787, title: '남산 순환로 코스', district: '중구', dong: '회현동', distanceKm: 7.5, paceSec: 450,
    likes: 98, completions: 237, createdAt: '2026-07-20', recommended: false, mapSeed: 2,
    tags: [{ label: '오르막 많음' }, { label: '야경 명소', highlight: true }],
  },
  {
    id: 7, startLat: 37.5085, startLng: 127.1006, title: '석촌호수 한 바퀴', district: '송파구', dong: '잠실동', distanceKm: 2.6, paceSec: 400,
    likes: 167, completions: 1530, createdAt: '2026-10-18', recommended: true, mapSeed: 3,
    tags: [{ label: '짧은 코스' }, { label: '평탄한 노면' }, { label: '밤 조명 밝음', highlight: true }],
  },
  {
    id: 8, startLat: 37.569, startLng: 126.9784, title: '청계천 따라 달리기', district: '중구', dong: '다동', distanceKm: 5.8, paceSec: 390,
    likes: 121, completions: 388, createdAt: '2026-10-20', recommended: false, mapSeed: 0,
    tags: [{ label: '평탄한 노면' }, { label: '도심 코스', highlight: true }],
  },
  // TODO(로컬 테스트 전용, 커밋 금지): 백엔드 seed 의 더미 코스 102 (모임 102 가 쓰는 코스). 모임 카드·목록이 getCourse(102)로 찾을 수 있게
  {
    id: 102, startLat: 37.51, startLng: 127.1, title: '더미 러닝 직선 코스', district: '송파구', dong: '잠실동', distanceKm: 1.11, paceSec: 360,
    likes: 0, completions: 0, createdAt: '2026-10-27', recommended: false, mapSeed: 0,
    points: [{ lat: 37.51, lng: 127.1 }, { lat: 37.52, lng: 127.1 }],
    tags: [],
  },
]

