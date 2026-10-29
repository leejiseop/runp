// 모임 임시 데이터
// status: OPEN(모집/대기) | RUNNING(러닝 중) | FINISHED(종료)
// 코스 이름·거리 등은 courseId로 코스 데이터에서 가져와요.
// max(최대 인원)는 방장 포함 최대 4명 (constants/meeting.js)
export const MEETINGS = [
  {
    id: 1, courseId: 3, date: '2026-10-25', time: '07:00', paceSec: 390, max: 4, status: 'OPEN',
    host: '러너C', participants: ['러너C', '망원동주민', '한강토끼', '새벽러너'],
    comments: [{ id: 1, author: '러너C', content: '망원 한강공원 주차장 앞에서 만나요!', createdAt: '10/22 20:15' }],
  },
  {
    id: 2, courseId: 5, date: '2026-10-25', time: '18:30', paceSec: 430, max: 4, status: 'OPEN',
    host: '러너D', participants: ['러너D', '성수러너'], comments: [],
  },
  {
    id: 3, courseId: 4, date: '2026-10-26', time: '08:00', paceSec: 370, max: 4, status: 'OPEN',
    host: '러너E', participants: ['러너E', '송파러너', '주말런'], comments: [],
  },
  {
    id: 4, courseId: 1, date: '2026-10-24', time: '21:00', paceSec: 360, max: 4, status: 'OPEN',
    host: '러너F', participants: ['러너F', '야간러너', '퇴근런', '여의도직장인'], comments: [],
  },
  {
    id: 5, courseId: 2, date: '2026-10-24', time: '06:30', paceSec: 480, max: 4, status: 'OPEN',
    host: '러너G', participants: ['러너G', '산타는러너', '트레일러', '북악러너'], comments: [],
  },
  {
    id: 6, courseId: 1, date: '2026-10-24', time: '06:30', paceSec: 330, max: 4, status: 'OPEN',
    host: '러너A', participants: ['러너A', '새벽러너', '페이스메이커'],
    comments: [
      { id: 1, author: '러너A', content: '출발은 여의나루역 2번 출구 앞이에요!', createdAt: '10/22 21:10' },
      { id: 2, author: '페이스메이커', content: '처음인데 5분 30초 페이스 따라갈 수 있을까요?', createdAt: '10/22 22:03' },
      { id: 3, author: '러너A', content: '중간에 맞춰서 천천히 뛰어요 😊', createdAt: '10/22 22:30' },
    ],
  },
  {
    id: 7, courseId: 1, date: '2026-10-25', time: '07:00', paceSec: 360, max: 4, status: 'OPEN',
    host: '러너B', participants: ['러너B', '한강토끼'], comments: [],
  },
  {
    id: 8, courseId: 7, date: '2026-10-24', time: '19:00', paceSec: 360, max: 4, status: 'OPEN',
    host: '잠실새내', participants: ['잠실새내', '러닝초보'], comments: [],
  },
  // TODO(로컬 테스트 전용, 커밋 금지): 백엔드 seed 의 러닝 테스트 모임(crew_id 102)을 /meetings/102/crew-run 으로 열기 위한 임시 모임
  // 약속 시간은 이 파일을 처음 불러온 시각 + 3분 (sessionStorage 'runp-meetings-v2' 를 지우면 다시 계산돼요)
  (() => {
    const startAt = new Date(Date.now() + 3 * 60 * 1000)
    const pad = (n) => String(n).padStart(2, '0')
    return {
      id: 102, courseId: 102, paceSec: 360, max: 4, status: 'OPEN',
      date: `${startAt.getFullYear()}-${pad(startAt.getMonth() + 1)}-${pad(startAt.getDate())}`,
      time: `${pad(startAt.getHours())}:${pad(startAt.getMinutes())}`,
      startPoint: { lat: 37.51, lng: 127.1 },
      endPoint: { lat: 37.52, lng: 127.1 },
      host: 'dummy_a', participants: ['dummy_a', 'dummy_c'], comments: [],
    }
  })(),
]
