import { CURRENT_USER } from '@/constants/user'
import useCourseStore from '@/stores/useCourseStore'
import useMeetingStore from '@/stores/useMeetingStore'
import useReviewStore from '@/stores/useReviewStore'

/**
 * 내 러닝 기록 모음 (마이페이지 · 내 러닝 기록 화면에서 같이 사용)
 * TODO: API 연동 시 GET /api/me/records 로 교체
 */
export default function useMyRecords() {
  const allCourses = useCourseStore((state) => state.courses)
  const meetings = useMeetingStore((state) => state.meetings)
  const reviews = useReviewStore((state) => state.reviews)

  return {
    // 내가 참가해서 끝까지 달린(종료된) 모임
    runs: meetings.filter((m) => m.status === 'FINISHED' && m.participants.includes(CURRENT_USER.name)),
    // 내가 만든 코스 (코스 생성 화면에서 만든 코스)
    courses: allCourses.filter((course) => course.author === CURRENT_USER.name),
    // 내가 쓴 후기
    reviews: reviews.filter((review) => review.author === CURRENT_USER.name),
  }
}
