// 차단 목록 임시 데이터 (백엔드 API 연동 전)
// 화면에서는 stores/useBlockStore.js 를 통해 사용해요.
// nickname: 함께 뛴 모임에서의 닉네임 — 닉네임은 모임마다 랜덤이라 코스·날짜와 같이 보여줘요
// courseId, ranDate, ranTime: 함께 뛴 코스와 날짜 / blockedAt: 차단한 날
export const BLOCKS = [
  { id: 1, nickname: '쉬어가는 표범', courseId: 3, ranDate: '2026-10-12', ranTime: '07:00', blockedAt: '2026-10-12' },
  { id: 2, nickname: '달리는 치타', courseId: 1, ranDate: '2026-10-05', ranTime: '21:00', blockedAt: '2026-10-06' },
  { id: 3, nickname: '새벽을 여는 수달', courseId: 4, ranDate: '2026-09-28', ranTime: '08:00', blockedAt: '2026-09-28' },
]
