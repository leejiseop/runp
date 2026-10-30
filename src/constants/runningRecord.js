// 내가 달린 코스 (서버 MyRunningRecordController 와 같은 값)
export const RUNNING_RECORD_PAGE_SIZE = 10 // 목록 한 번에 불러오는 개수 (서버 최대 20)

// 서버 completionStatus → 화면 배지
export const COMPLETION_BADGES = {
  COMPLETED: { label: '완주', tone: 'success' },
  INCOMPLETE: { label: '미완주', tone: 'gray' },
}
