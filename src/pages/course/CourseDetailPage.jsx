import { useState } from 'react'
import { useParams } from 'react-router-dom'
import { Badge, BottomCTA, Button, EmptyState, IconButton, MapThumbnail, SectionHeader, StatGrid } from '@/components/common'
import Icon from '@/components/icons/Icon'
import ReviewModal from '@/components/course/ReviewModal'
import SubHeader from '@/components/layout/SubHeader'
import MeetingRow from '@/components/meeting/MeetingRow'
import { meetingCreatePath, PATHS } from '@/constants/navigation'
import { getCourse } from '@/stores/useCourseStore'
import useLikeStore from '@/stores/useLikeStore'
import useMeetingStore from '@/stores/useMeetingStore'
import useReviewStore from '@/stores/useReviewStore'
import { formatDistance, formatDuration, formatNumber } from '@/utils/format'
import { isRecruiting } from '@/utils/meeting'
import { getAverageRating } from '@/utils/review'
import styles from './CourseDetailPage.module.css'

const shareCourse = async (title) => {
  const url = window.location.href
  try {
    if (navigator.share) await navigator.share({ title, url })
    else await navigator.clipboard.writeText(url)
  } catch {
    // 사용자가 공유 창을 닫은 경우 등은 무시
  }
}

export default function CourseDetailPage() {
  const courseId = Number(useParams().id)
  // TODO: API 연동 시 GET /api/courses/:id, /api/courses/:id/reviews 로 교체
  const course = getCourse(courseId)
  const allReviews = useReviewStore((state) => state.reviews)
  const reviews = allReviews.filter((review) => review.courseId === courseId)
  const averageRating = getAverageRating(reviews)
  const meetings = useMeetingStore((state) => state.meetings)
  const openMeetings = meetings.filter((m) => m.courseId === courseId && isRecruiting(m))

  const liked = useLikeStore((state) => state.likedIds.includes(courseId))
  const toggleLike = useLikeStore((state) => state.toggle)
  const [reviewOpen, setReviewOpen] = useState(false)
  const closeReview = () => setReviewOpen(false)

  if (!course) {
    return (
      <>
        <SubHeader title="코스 상세" />
        <EmptyState icon="mapPin" title="존재하지 않는 코스예요" />
      </>
    )
  }

  return (
    <>
      <SubHeader
        title="코스 상세"
        right={
          <>
            <IconButton icon="share" label="공유하기" size={22} onClick={() => shareCourse(course.title)} />
            <IconButton
              icon="heart"
              label={liked ? '찜 해제' : '찜하기'}
              size={22}
              filled={liked}
              aria-pressed={liked}
              onClick={() => toggleLike(course.id)}
              className={liked ? styles.liked : ''}
            />
          </>
        }
      />

      <div className={styles.map}>
        <MapThumbnail seed={course.mapSeed} points={course.points} height={200}>
          <div className={styles.mapOverlay}>
            {course.recommended ? <Badge>추천</Badge> : <span />}
            <span className={styles.distanceChip}>{formatDistance(course.distanceKm)}</span>
          </div>
        </MapThumbnail>
      </div>

      <section className={styles.info}>
        <h2 className={styles.title}>{course.title}</h2>
        <p className={styles.address}>
          <Icon name="mapPin" size={14} />
          {course.district} {course.dong}
        </p>
        {course.description && <p className={styles.description}>{course.description}</p>}
        {course.imageUrl && <img src={course.imageUrl} alt={`${course.title} 사진`} className={styles.image} />}
        <ul className={styles.tags}>
          {course.tags.map((tag) => (
            <li key={tag.label}>
              <Badge variant="soft" tone={tag.highlight ? 'primary' : 'gray'}>
                {tag.label}
              </Badge>
            </li>
          ))}
        </ul>
      </section>

      <StatGrid
        items={[
          { label: '거리', value: formatDistance(course.distanceKm) },
          { label: '예상 시간', value: formatDuration(course.distanceKm, course.paceSec) },
          { label: '완주', value: `${formatNumber(course.completions)}명` },
          { label: '별점', value: averageRating !== null ? `★ ${averageRating.toFixed(1)}` : '-', tone: 'star' },
        ]}
      />

      <section className={styles.section}>
        <SectionHeader
          title={
            <>
              이 코스에서 모집중 <span className={styles.highlight}>{openMeetings.length}</span>
            </>
          }
          moreTo={PATHS.MEETING_LIST}
        />
        {openMeetings.length === 0 ? (
          <p className={styles.emptyText}>아직 모집 중인 모임이 없어요. 첫 모임을 열어보세요!</p>
        ) : (
          <ul className={styles.meetings}>
            {openMeetings.map((meeting) => (
              <li key={meeting.id}>
                <MeetingRow meeting={meeting} />
              </li>
            ))}
          </ul>
        )}
      </section>

      <Button variant="outline" fullWidth leftIcon="message" onClick={() => setReviewOpen(true)} className={styles.reviewButton}>
        리뷰 보기 ({reviews.length})
      </Button>

      <BottomCTA>
        <Button size="lg" fullWidth leftIcon="users" to={meetingCreatePath(course.id)}>
          함께 뛸 사람 모집하기
        </Button>
      </BottomCTA>

      <ReviewModal open={reviewOpen} onClose={closeReview} course={course} reviews={reviews} />
    </>
  )
}
