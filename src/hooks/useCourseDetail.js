import { useEffect, useState } from 'react'
import { getCourseDetail } from '@/api/courseDetail'

/**
 * 코스 상세를 한 번 불러와요 (courseId 가 바뀌면 다시)
 * 실패해도 화면은 계속 쓸 수 있게 course 를 null 로 두고 status 만 'error' 로 알려줘요.
 * @returns { course: getCourseDetail 결과 | null, status: 'loading' | 'ready' | 'error' }
 */
export default function useCourseDetail(courseId) {
  const [state, setState] = useState({ courseId: null, course: null, status: 'loading' })

  useEffect(() => {
    if (!courseId) return
    const controller = new AbortController()
    getCourseDetail(courseId, controller.signal)
      .then((course) => setState({ courseId, course, status: 'ready' }))
      .catch(() => {
        if (!controller.signal.aborted) setState({ courseId, course: null, status: 'error' })
      })
    return () => controller.abort() // 응답 전에 화면을 벗어나면 요청 취소
  }, [courseId])

  // 다른 코스로 바뀐 직후에는 이전 코스 결과를 쓰지 않아요
  if (!courseId) return { course: null, status: 'error' }
  if (state.courseId !== courseId) return { course: null, status: 'loading' }
  return { course: state.course, status: state.status }
}
