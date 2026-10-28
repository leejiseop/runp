import { courseDetailPath, meetingRoomPath } from '@/constants/navigation'
import { CURRENT_USER } from '@/constants/user'
import useCourseStore, { getCourse } from '@/stores/useCourseStore'
import useMeetingStore from '@/stores/useMeetingStore'
import useRunRecordStore from '@/stores/useRunRecordStore'
import { formatElapsed } from '@/utils/format'
import { formatMeetingDate } from '@/utils/meeting'

/**
 * 내 러닝 기록 모음 (마이페이지 · 내 러닝 기록 화면에서 같이 사용)
 * runs는 화면에 바로 쓰기 좋게 { key, title, description, to } 모양으로 맞춰서 돌려줘요.
 * TODO: API 연동 시 GET /api/me/records 로 교체
 */
export default function useMyRecords() {
  const allCourses = useCourseStore((state) => state.courses)
  const meetings = useMeetingStore((state) => state.meetings)
  const soloRecords = useRunRecordStore((state) => state.records)

  // 1) 혼자 달린 기록 (GPS 코스 생성 → 러닝 기록에서 저장)
  // 같은 코스로 완주 기록하면 courseId에 서버 코스 번호가 들어오는데, 가짜 코스 목록에는 그 코스가 없을 수 있음
  // → 못 찾으면 기본 문구로 보여주고 링크는 만들지 않음 (마이페이지가 깨지지 않게)
  // TODO: 내 기록 API(GET /api/me/records) 연결하면 서버가 코스 이름을 같이 주므로 삭제
  const soloRuns = soloRecords.map((record) => {
    const course = record.courseId? getCourse(record.courseId) : undefined
    return {
      key: `solo-${record.id}`,
      title: course?.title ?? (record.courseId? '기존 코스 완주 기록' : '새 코스 기록'),
      description: `${record.date} · ${record.distanceKm.toFixed(2)}km · ${formatElapsed(record.elapsedSec)}`,
      to: course? courseDetailPath(record.courseId) : undefined,
    }
  })

  // 2) 모임에서 끝까지 달린 기록 (종료된 모임 중 내가 참가한 것)
  const meetingRuns = meetings
    .filter((m) => m.status === 'FINISHED' && m.participants.includes(CURRENT_USER.name))
    .map((meeting) => ({
      key: `meeting-${meeting.id}`,
      title: getCourse(meeting.courseId).title,
      description: `모임 · ${formatMeetingDate(meeting.date, meeting.time)}`,
      to: meetingRoomPath(meeting.id),
    }))

  return {
    runs: [...soloRuns, ...meetingRuns],
    // 내가 만든 코스 (코스 생성 화면에서 만든 코스)
    courses: allCourses.filter((course) => course.author === CURRENT_USER.name),
    // 내가 쓴 후기 [{ id, courseId, content }]
    // TODO: "내가 쓴 후기" API가 생기면 연동 (리뷰 API는 코스별 목록만 있어서 지금은 비어 있어요)
    reviews: [],
  }
}
