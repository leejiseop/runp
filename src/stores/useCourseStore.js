import { create } from 'zustand'
import { createJSONStorage, persist } from 'zustand/middleware'
import { CURRENT_USER } from '@/constants/user'
import { COURSES } from '@/mocks/courses'

const DEFAULT_PACE_SEC = 390 // 새 코스의 기본 페이스(6'30"/km) — 예상 시간 계산용

/**
 * 코스 데이터 저장소 (API 연동 전 임시)
 *   const courses = useCourseStore((state) => state.courses)
 */
const useCourseStore = create(
  persist(
    (set) => ({
      courses: COURSES,

      // TODO: POST /api/courses
      addCourse: ({ title, description, district, points, distanceKm, tags, imageUrl }) => {
        const newCourse = {
          id: Date.now(),
          title,
          description,
          district,
          dong: '',
          points, // 그린 경로 [{ lat, lng }]
          startLat: points[0].lat,
          startLng: points[0].lng,
          distanceKm,
          paceSec: DEFAULT_PACE_SEC,
          tags: tags.map((label) => ({ label })),
          imageUrl,
          author: CURRENT_USER.name,
          likes: 0,
          completions: 0,
          recommended: false,
          mapSeed: 0,
          createdAt: new Date().toISOString(), // 최신순 정렬용 (기존 데이터 '2026-10-20'과 문자열 비교 가능)
        }
        set((state) => ({ courses: [newCourse, ...state.courses] }))
        return newCourse.id
      },

      // 이 코스를 완주한 사람 수 +1 (러닝 기록에서 '같은 코스로 완주 기록' 저장 시)
      // TODO: 서버에서 처리
      addCompletion: (courseId) =>
        set((state) => ({
          courses: state.courses.map((course) =>
            course.id === courseId ? { ...course, completions: course.completions + 1 } : course,
          ),
        })),
    }),
    // 새로고침해도 만든 코스가 남아 있도록 sessionStorage에 저장 (API 연동 후 제거)
    { name: 'runp-courses-v1', storage: createJSONStorage(() => sessionStorage) },
  ),
)

/**
 * id로 코스 하나 찾기 (화면 밖 함수·카드 등에서 간단히 쓰는 용도)
 * 주의: 이 함수는 코스 목록이 바뀌어도 화면을 다시 그려주지 않아요. 목록이 바뀌는 걸 바로 보여줘야 하면 useCourseStore를 쓰세요.
 */
export const getCourse = (id) => useCourseStore.getState().courses.find((course) => course.id === id)

export default useCourseStore
