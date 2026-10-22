import { Button, ScrollRow, SectionHeader } from '@/components/common'
import CourseCard from '@/components/course/CourseCard'
import MeetingCard from '@/components/meeting/MeetingCard'
import { PATHS } from '@/constants/navigation'
import useCourseStore from '@/stores/useCourseStore'
import useMeetingStore from '@/stores/useMeetingStore'
import { isRecruiting } from '@/utils/meeting'
import styles from './HomePage.module.css'

export default function HomePage() {
  const meetings = useMeetingStore((state) => state.meetings)
  const openMeetings = meetings.filter(isRecruiting)
  const courses = useCourseStore((state) => state.courses)
  const popularCourses = courses.filter((course) => course.recommended).slice(0, 4)

  return (
    <div className={styles.page}>
      <section className={styles.hero}>
        <span className={styles.heroChip}>지금, 새로운 러닝을 시작해보세요</span>
        <h1 className={styles.heroTitle}>
          나만의 러닝 코스를 만들고
          <br />
          함께 뛸 사람을 모집해요!
        </h1>
        <Button variant="white" size="lg" to={PATHS.COURSE_CREATE} rightIcon="chevronRight">
          코스 만들기
        </Button>
        <svg className={styles.heroRoute} viewBox="0 0 120 120" aria-hidden="true">
          <path d="M20 100 C10 70 50 75 55 55 S90 40 95 15" stroke="#fff" strokeWidth="5" fill="none" strokeLinecap="round" opacity="0.9" />
          <circle cx="20" cy="100" r="7" fill="#fff" />
          <circle cx="95" cy="15" r="8" fill="#fff" />
          <circle cx="95" cy="15" r="4" fill="#2563eb" />
        </svg>
      </section>

      <section>
        <SectionHeader title="지금 모집 중인 러닝메이트" moreTo={PATHS.MEETING_LIST} />
        <ScrollRow>
          {openMeetings.map((meeting) => (
            <MeetingCard key={meeting.id} meeting={meeting} />
          ))}
        </ScrollRow>
      </section>

      <section>
        <SectionHeader title="추천 코스" moreTo={PATHS.COURSE_LIST} />
        <div className={styles.grid}>
          {popularCourses.map((course) => (
            <CourseCard key={course.id} course={course} />
          ))}
        </div>
      </section>
    </div>
  )
}
