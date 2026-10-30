import { useEffect, useState } from 'react'
import { useParams } from 'react-router-dom'
import { getCourse, likeCourse, unlikeCourse } from '@/api/courses'
import { getReviews } from '@/api/reviews'
import LoginRequiredModal from '@/components/auth/LoginRequiredModal'
import { Badge, BottomCTA, Button, EmptyState, IconButton, SectionHeader, StatGrid } from '@/components/common'
import Icon from '@/components/icons/Icon'
import CourseRouteMap from '@/components/course/CourseRouteMap'
import ReviewModal from '@/components/course/ReviewModal'
import SubHeader from '@/components/layout/SubHeader'
import MeetingRow from '@/components/meeting/MeetingRow'
import { meetingCreatePath, PATHS } from '@/constants/navigation'
import useAuthStore from '@/stores/useAuthStore'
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
    const [courseVersion, setCourseVersion] = useState(0) // 바뀌면 코스를 다시 불러옴 (다시 시도, 리뷰 모달 닫기)
    const [latestReviews, setLatestReviews] = useState([]) // 최신 후기 3개
    const [reviewOpen, setReviewOpen] = useState(false)
    const isLoggedIn = useAuthStore((state) => state.user !== null) // 로그인했는지
    const [liking, setLiking] = useState(false) // 좋아요 요청 중 (응답이 올 때까지 하트를 다시 못 누르게)
    const [loginOpen, setLoginOpen] = useState(false) // 로그인 안내 창 열림 여부, 처음엔 flase 창 닫혀 있음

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

    // 하트 누르기: 안 눌렀으면 좋아요 등록, 눌렀으면 취소
    const toggleLike = async () => {
        // 비로그인이면 서버에 보내지 않고 로그인 안내 창만 띄움
        if (!isLoggedIn) { // 로그인 안했으면
            setLoginOpen(true) // 창 엶
            return // 여기서 끝냄
        }
        if (liking) return // 응답을 기다리는 중이면 무시 (연속 클릭 방지)

        setLiking(true) //요청 시작: 하트 잠금
        try {
            // 지금 눌려 있으면 취소, 아니면 등록
            // result 예: {courseId: 5, liked: true, likeCount: 91}
            const result = course.liked ? await unlikeCourse(course.courseId) : await likeCourse(course.courseId)
            // 서버가 돌려준 최신 값으로 하트 모양과 좋아요 수를 바로 바꿈
            // ...prev: 원래 코스 정보(이름, 거리, 태그 등)는 그대로 복사하고,
            //          liked(하트 모양)·likeCount(좋아요 수) 두 값만 서버가 준 값으로 바꿈
            // 화면에서 직접 +1/-1 하지 않고 서버가 준 likeCount 를 쓰는 이유
            //   - 화면을 연 뒤 다른 사람이 눌렀을 수 있음 (예: 화면 90 -> 그사이 2명 -> 내가 누르면 실제는 93)
            //   - 서버(CourseLikeService)가 DB 에서 바로 +1/-1 하고(동시에 눌러도 안 틀어짐),
            //     같은 사람이 빠르게 두 번 누르면 잠금(@Lock)으로 한 번만 반영한 뒤, 최신 좋아요 수를 다시 읽어서 돌려줌
            setCourse((prev) => ({ ...prev, liked: result.liked, likeCount: result.likeCount }))
        } catch (error) {
            if (error.status === 401) {
                setLoginOpen(true) // 로그인이 만료된 경우
            } else {
                // 409(이미 누름)·404(이미 취소됨) 등: 화면 상태가 서버와 달라서 코스를 다시 불러와 맞춤
                setCourseVersion((version) => version + 1)
            }
        } finally {
            setLiking(false)
        }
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
                right={<IconButton icon="share" label="공유하기" size={22} onClick={() => shareCourse(course.courseName)} />}
            />

            <div className={styles.map}>
                <CourseRouteMap path={course.path} />
            </div>

            <section className={styles.info}>
                <h2 className={styles.title}>{course.courseName}</h2>
                <div className={styles.meta}>
                    <p className={styles.address}>
                        <Icon name="mapPin" size={14} />
                        서울 · {course.locationName}
                    </p>
                    {/* 하트를 누르면 좋아요 등록·취소 (비로그인이면 로그인 안내 창) */}
                    <button
                        type="button"
                        className={styles.likeChip}
                        onClick={toggleLike}
                        disabled={liking}
                        aria-pressed={course.liked}
                    >
                        <Icon name="heart" size={14} filled={course.liked} className={course.liked ? styles.liked : ''} />
                        좋아요 {formatNumber(course.likeCount)}
                    </button>
                </div>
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
                {course.description && <p className={styles.description}>{course.description}</p>}
                {course.photoUrl && <img src={course.photoUrl} alt={`${course.courseName} 사진`} className={styles.image} />}
            </section>

            <StatGrid
                items={[
                    { label: '거리', icon: 'route', value: formatDistance(course.distanceM / 1000) },
                    { label: '완주', icon: 'run', value: `${formatNumber(course.completionCount)}명` },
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

            {/* 비로그인으로 하트를 눌렀을 때 뜨는 로그인 안내 창 */}
            <LoginRequiredModal
                open={loginOpen}
                onClose={() => setLoginOpen(false)}
                description="좋아요를 누르려면 먼저 로그인해 주세요."
            />
        </>
    )
}