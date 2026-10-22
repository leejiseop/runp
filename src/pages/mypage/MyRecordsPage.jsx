import { useSearchParams } from 'react-router-dom'
import { Button, Card, EmptyState, ListItem, Tabs } from '@/components/common'
import SubHeader from '@/components/layout/SubHeader'
import { courseDetailPath, meetingRoomPath, PATHS } from '@/constants/navigation'
import useMyRecords from '@/hooks/useMyRecords'
import { getCourse } from '@/stores/useCourseStore'
import { formatMeetingDate } from '@/utils/meeting'
import styles from './MyRecordsPage.module.css'

const TABS = [
  { value: 'runs', label: '달린 코스' },
  { value: 'courses', label: '만든 코스' },
  { value: 'reviews', label: '쓴 후기' },
]

/** 내 러닝 기록: 마이페이지 [러닝 기록]에서 들어와요 (/mypage/records?tab=runs) */
export default function MyRecordsPage() {
  const [searchParams, setSearchParams] = useSearchParams()
  const tab = TABS.find((t) => t.value === searchParams.get('tab'))?.value ?? 'runs'
  const { runs, courses, reviews } = useMyRecords()

  return (
    <>
      <SubHeader title="내 러닝 기록" />
      <div className={styles.tabs}>
        <Tabs items={TABS} value={tab} onChange={(value) => setSearchParams({ tab: value }, { replace: true })} ariaLabel="러닝 기록" />
      </div>

      {tab === 'runs' &&
        (runs.length === 0 ? (
          <EmptyState icon="route" title="아직 달린 코스가 없어요" description="모임에 참가해서 함께 달려보세요." />
        ) : (
          <Card padding="none">
            {runs.map((meeting) => (
              <ListItem
                key={meeting.id}
                title={getCourse(meeting.courseId).title}
                description={formatMeetingDate(meeting.date, meeting.time)}
                to={meetingRoomPath(meeting.id)}
              />
            ))}
          </Card>
        ))}

      {tab === 'courses' &&
        (courses.length === 0 ? (
          <EmptyState
            icon="mapPin"
            title="아직 만든 코스가 없어요"
            action={
              <Button to={PATHS.COURSE_CREATE} leftIcon="plus">
                코스 만들기
              </Button>
            }
          />
        ) : (
          <Card padding="none">
            {courses.map((course) => (
              <ListItem key={course.id} title={course.title} description={course.district} to={courseDetailPath(course.id)} />
            ))}
          </Card>
        ))}

      {tab === 'reviews' &&
        (reviews.length === 0 ? (
          <EmptyState icon="message" title="아직 쓴 후기가 없어요" description="달려본 코스에 후기를 남겨보세요." />
        ) : (
          <Card padding="none">
            {reviews.map((review) => (
              <ListItem
                key={review.id}
                title={getCourse(review.courseId).title}
                description={`★ ${review.rating} · ${review.content}`}
                to={courseDetailPath(review.courseId)}
              />
            ))}
          </Card>
        ))}
    </>
  )
}
