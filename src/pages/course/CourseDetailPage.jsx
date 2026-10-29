import { useEffect, useState } from 'react'
import { useParams } from 'react-router-dom'
import { getCourse } from '@/api/courses'
import { getReviews } from '@/api/reviews'
import { Badge, BottomCTA, Button, EmptyState, IconButton, SectionHeader, StatGrid } from '@/components/common'
import Icon from '@/components/icons/Icon'
import CourseRouteMap from '@/components/course/CourseRouteMap'
import ReviewModal from '@/components/course/ReviewModal'
import SubHeader from '@/components/layout/SubHeader'
import MeetingRow from '@/components/meeting/MeetingRow'
import { meetingCreatePath, PATHS } from '@/constants/navigation'
import useMeetingStore from '@/stores/useMeetingStore'
import { formatDistance, formatNumber } from '@/utils/format'
import { isRecruiting } from '@/utils/meeting'
import { formatReviewDate } from '@/utils/review'
import styles from './CourseDetailPage.module.css'

const LATEST_REVIEW_COUNT = 3 // 상세 화면에 보여줄 최신 후기 개수 (명세 3.3)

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
    const [course, setCourse] = useState(null) // 코스 상세 API 응답
    const [status, setStatus] = useState('loading') // loading | idle | notFound | error
    const [courseVersion, setCourseVersion] = useState(0) // 바뀌면 코스를 다시 불러와요 (다시 시도, 리뷰 모달 닫기)
    const [latestReviews, setLatestReviews] = useState([]) // 최신 후기 3개
    const [reviewOpen, setReviewOpen] = useState(false)

    // TODO: 모임 목록 API 가 나오면 서버에서 이 코스의 모집 중인 모임을 불러오도록 교체 (지금은 임시 데이터)
    const meetings = useMeetingStore((state) => state.meetings)
    const openMeetings = meetings.filter((m) => m.courseId === courseId && isRecruiting(m))

    // 코스 상세 불러오기 (화면이 열릴 때, courseVersion 이 바뀔 때)
    useEffect(() => {
        let ignore = false // 응답이 오기 전에 화면을 떠나면 결과를 버림
        getCourse(courseId)
            .then((data) => {
                if (ignore) return
                setCourse(data)
                setStatus('idle')
            })
            .catch((error) => {
                if (!ignore) setStatus(error.status === 404 ? 'notFound' : 'error')
            })
        return () => {
            ignore = true
        }
    }, [courseId, courseVersion])

    // 최신 후기 3개
    useEffect(() => {
        let ignore = false
        getReviews({ courseId, size: LATEST_REVIEW_COUNT })
            .then((data) => {
                if (!ignore) setLatestReviews(data.reviews)
            })
            .catch(() => {})
        return () => {
            ignore = true
        }
    }, [courseId, courseVersion])

    const retry = () => {
        setStatus('loading')
        setCourseVersion((version) => version + 1)
    }

    // 리뷰 모달에서 후기를 쓰거나 지웠을 수 있어서, 닫을 때 후기 수와 최신 후기를 다시 불러옴
    const closeReview = () => {
        setReviewOpen(false)
        setCourseVersion((version) => version + 1)
    }

    if (status === 'loading') {
        return (
            <>
                <SubHeader title="코스 상세" />
                <p className={styles.status}>코스를 불러오는 중이에요…</p>
            </>
        )
    }

    if (status === 'notFound') {
        return (
            <>
                <SubHeader title="코스 상세" />
                <EmptyState icon="mapPin" title="존재하지 않는 코스예요" />
            </>
        )
    }

    if (status === 'error') {
        return (
            <>
                <SubHeader title="코스 상세" />
                <EmptyState
                    icon="mapPin"
                    title="코스를 불러오지 못했어요"
                    action={
                        <Button variant="outline" size="sm" onClick={retry}>
                            다시 시도
                        </Button>
                    }
                />
            </>
        )
    }

    return (
        <>
            <SubHeader
                title="코스 상세"
                right={
                    <>
                        <IconButton icon="share" label="공유하기" size={22} onClick={() => shareCourse(course.courseName)} />
                        {/* TODO: 좋아요 API 가 나오면 누르기·취소 연결 (지금은 내가 누른 상태만 보여줘요) */}
                        <IconButton
                            icon="heart"
                            label={course.liked ? '좋아요 누름' : '좋아요'}
                            size={22}
                            filled={course.liked}
                            aria-pressed={course.liked}
                            className={course.liked ? styles.liked : ''}
                        />
                    </>
                }
            />

            <div className={styles.map}>
                <CourseRouteMap path={course.path} />
            </div>

            <section className={styles.info}>
                <h2 className={styles.title}>{course.courseName}</h2>
                <p className={styles.address}>
                    <Icon name="mapPin" size={14} />
                    서울 · {course.locationName}
                </p>
                {course.description && <p className={styles.description}>{course.description}</p>}
                {course.photoUrl && <img src={course.photoUrl} alt={`${course.courseName} 사진`} className={styles.image} />}
                {course.tags.length > 0 && (
                    <ul className={styles.tags}>
                        {course.tags.map((tag) => (
                            <li key={tag.tagId}>
                                <Badge variant="soft" tone="gray">
                                    {tag.name}
                                </Badge>
                            </li>
                        ))}
                    </ul>
                )}
            </section>

            <StatGrid
                items={[
                    { label: '거리', value: formatDistance(course.distanceM / 1000) },
                    { label: '완주', value: `${formatNumber(course.completionCount)}명` },
                    { label: '좋아요', value: formatNumber(course.likeCount) },
                ]}
            />

            <section className={styles.section}>
                <SectionHeader
                    title={
                        <>
                            후기 <span className={styles.highlight}>{course.reviewCount}</span>
                        </>
                    }
                />
                {latestReviews.length === 0 ? (
                    <p className={styles.emptyText}>아직 후기가 없어요.</p>
                ) : (
                    <ul className={styles.reviews}>
                        {latestReviews.map((review) => (
                            <li key={review.reviewId} className={styles.review}>
                                <span className={styles.reviewDate}>{formatReviewDate(review.createdAt)}</span>
                                <p className={styles.reviewContent}>{review.content}</p>
                            </li>
                        ))}
                    </ul>
                )}
                <Button variant="outline" fullWidth leftIcon="message" onClick={() => setReviewOpen(true)} className={styles.reviewButton}>
                    후기 전체보기
                </Button>
            </section>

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

            <BottomCTA>
                <Button size="lg" fullWidth leftIcon="users" to={meetingCreatePath(course.courseId)}>
                    함께 뛸 사람 모집하기
                </Button>
            </BottomCTA>

            <ReviewModal open={reviewOpen} onClose={closeReview} courseId={course.courseId} />
        </>
    )
}