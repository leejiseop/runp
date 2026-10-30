// 모임 관련 계산 함수 모음
import { formatPace } from './format'

const DAYS = ['일', '월', '화', '수', '목', '금', '토']
const pad = (n) => String(n).padStart(2, '0')

/** "2026-10-24" → "10/24(토)" */
export const formatMeetingDay = (date) => {
  const d = new Date(`${date}T00:00`)
  return `${d.getMonth() + 1}/${d.getDate()}(${DAYS[d.getDay()]})`
}

/** "2026-10-24", "06:30" → "10/24(토) 06:30" */
export const formatMeetingDate = (date, time) => `${formatMeetingDay(date)} ${time}`

/** 서버 목표 페이스 "05:30" → 5'30"/km, 없으면(null) 자율 */
export const formatGoalPace = (goalPace) => {
  if (!goalPace) return '자율 페이스'
  const [min, sec] = goalPace.split(':').map(Number)
  return `${formatPace(min * 60 + sec)}/km`
}

/** "19:00" → "오후", "06:30" → "오전" */
export const getAmPm = (time) => (Number(time.slice(0, 2)) < 12 ? '오전' : '오후')

/** 오늘 날짜 "YYYY-MM-DD" (date input의 기본값·최솟값용). daysLater 를 주면 그만큼 뒤의 날짜 */
export const getTodayString = (daysLater = 0) => {
  const d = new Date()
  d.setDate(d.getDate() + daysLater)
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`
}

/** 지금 시각 "10/23 21:05" (댓글 작성 시간용) */
export const getNowLabel = () => {
  const d = new Date()
  return `${d.getMonth() + 1}/${d.getDate()} ${pad(d.getHours())}:${pad(d.getMinutes())}`
}

/**
 * 내가 지금 참가 중인 모임 (없으면 undefined)
 * 참가 중 = 참가자(방장 포함)이고 아직 끝나지 않은(모집 중·러닝 중) 모임. 한 번에 하나만 가능해요.
 */
export const findMyActiveMeeting = (meetings, userName) =>
  meetings.find((meeting) => meeting.status !== 'FINISHED' && meeting.participants.includes(userName))

export const isFull = (meeting) => meeting.participants.length >= meeting.max

/** 지금 참가 신청을 받을 수 있는 모임인지 */
export const isRecruiting = (meeting) => meeting.status === 'OPEN' && !isFull(meeting)

/** 화면에 표시할 상태 라벨 + 배지 색 */
export const getMeetingStatus = (meeting) => {
  if (meeting.status === 'RUNNING') return { label: '진행중', tone: 'success' }
  if (meeting.status === 'FINISHED') return { label: '종료', tone: 'gray' }
  if (isFull(meeting)) return { label: '마감', tone: 'gray' }
  return { label: '모집중', tone: 'primary' }
}
