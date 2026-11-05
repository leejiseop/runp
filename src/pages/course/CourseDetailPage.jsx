import { useEffect, useState } from 'react'
import { useNavigate, useParams } from 'react-router-dom'
import { getErrorMessage } from '@/api/client'
import { joinCrew, leaveCrew } from '@/api/crewParticipants'
import { getCrews } from '@/api/crews'
import { getCourse, likeCourse, unlikeCourse } from '@/api/courses'
import { getReviews } from '@/api/reviews'
import LoginRequiredModal from '@/components/auth/LoginRequiredModal'
import { Badge, BottomCTA, Button, EmptyState, IconButton, Modal, SectionHeader, StatGrid } from '@/components/common'
import Icon from '@/components/icons/Icon'
import CourseRouteMap from '@/components/course/CourseRouteMap'
import ReviewModal from '@/components/course/ReviewModal'
import SubHeader from '@/components/layout/SubHeader'
import AlreadyJoinedModal from '@/components/meeting/AlreadyJoinedModal'
import MeetingListCard from '@/components/meeting/MeetingListCard'
import {
    CREW_JOIN_ERROR_MESSAGES,
    CREW_JOIN_FALLBACK_MESSAGE,
    CREW_LEAVE_ERROR_MESSAGES,
    CREW_LEAVE_FALLBACK_MESSAGE,
} from '@/constants/meeting'
import { meetingCreatePath, meetingRoomPath, PATHS } from '@/constants/navigation'
import useAuthStore from '@/stores/useAuthStore'
import { formatDistance, formatNumber } from '@/utils/format'
import { formatReviewDate } from '@/utils/review'
import styles from './CourseDetailPage.module.css'

const LATEST_REVIEW_COUNT = 3 // 상세 화면에 보여줄 최신 후기 개수 (명세 3.3)
const OPEN_CREW_COUNT = 3 // 상세 화면에 보여줄 모임 개수

// 참가 실패 중 "목록이 바뀌었다"는 뜻인 에러 -> 모임을 다시 불러옴 (모임 목록 화면과 같은 기준)
const STALE_CREW_ERRORS = ['CREW_NOT_FOUND', 'RECRUITMENT_CLOSED', 'CREW_FULL']
// 참가 취소 실패 중 이미 내 모임이 아닌 경우(나갔거나 삭제됨) -> 안내 없이 다시 불러옴 (모임 목록 화면과 같은 기준)
const ALREADY_LEFT_ERRORS = ['NOT_CREW_PARTICIPANT', 'CREW_NOT_FOUND']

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
    const navigate = useNavigate()
    const [course, setCourse] = useState(null) // 코스 상세 API 응답
    const [status, setStatus] = useState('loading') // loading | idle | notFound | error
    const [courseVersion, setCourseVersion] = useState(0) // 바뀌면 코스를 다시 불러옴 (다시 시도, 리뷰 모달 닫기)
    const [latestReviews, setLatestReviews] = useState([]) // 최신 후기 3개
    const [reviewOpen, setReviewOpen] = useState(false)
    const isLoggedIn = useAuthStore((state) => state.user !== null) // 로그인했는지
    const [liking, setLiking] = useState(false) // 좋아요 요청 중 (응답이 올 때까지 하트를 다시 못 누르게)
    const [loginDescription, setLoginDescription] = useState(null) // 로그인 안내 창 문구 (null 이면 창 닫힘)

    // 이 코스에서 모집중
    const [crews, setCrews] = useState([]) // 화면에 보여줄 모임 (최대 3개, 내 모임 포함)
    const [crewCount, setCrewCount] = useState(0) // 이 코스의 모임 전체 수 (제목 옆 숫자, 내 모임 포함)
    const [crewVersion, setCrewVersion] = useState(0) // 바뀌면 모임을 다시 불러옴 (참가·취소 뒤)
    const [joiningId, setJoiningId] = useState(null) // 참가 요청을 보내는 중인 모임
    const [joinError, setJoinError] = useState(null) // 참가 실패 안내 문구
    const [alreadyInOtherCrew, setAlreadyInOtherCrew] = useState(false) // 다른 모임에 이미 참가 중
    const [cancelTarget, setCancelTarget] = useState(null) // "참가를 취소하겠습니까?" 창을 연 모임
    const [leaving, setLeaving] = useState(false) // 참가 취소 요청을 보내는 중
    const [leaveError, setLeaveError] = useState(null) // 참가 취소 실패 안내 문구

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

    // 이 코스의 모임 3개 (모임 목록 기본 필터와 같게: 출발 예정순, 정원 찬 모임도 [마감]으로 포함)
    // 서버가 이미 출발했거나 참가 확정 시간이 지난 모임은 빼고 줌
    useEffect(() => {
        let ignore = false
        getCrews({ courseId, size: OPEN_CREW_COUNT })
            .then((data) => {
                if (ignore) return
                // 내가 참가 중인 모임은 crews 에서 빠지고 myCrews 로 따로 옴 (로그인했을 때만, 모든 코스)
                // -> myCrews 중 이 코스 모임만 골라서 crews 와 합침
                const myCourseCrews = (data.myCrews ?? []).filter((crew) => crew.courseId === courseId)
                // 합친 뒤 출발 예정순으로 다시 줄 세우고 3개만
                // crewDate 는 "2026-11-04T06:30:00" 모양이라 글자 순서 = 시간 순서
                const merged = [...myCourseCrews, ...data.crews].sort((a, b) => a.crewDate.localeCompare(b.crewDate))
                setCrews(merged.slice(0, OPEN_CREW_COUNT))
                setCrewCount(data.totalElements + myCourseCrews.length) // totalElements 에는 내 모임이 빠져 있어서 더함
            })
            .catch(() => {
                // 불러오지 못하면 모임이 없는 것처럼 보여줌 (코스 정보는 그대로 볼 수 있게)
                if (ignore) return
                setCrews([])
                setCrewCount(0)
            })
        return () => {
            ignore = true
        }
    }, [courseId, crewVersion])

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
        if (!isLoggedIn) {
            setLoginDescription('좋아요를 누르려면 먼저 로그인해 주세요.')
            return
        }
        if (liking) return // 응답을 기다리는 중이면 무시 (연속 클릭 방지)

        setLiking(true) // 요청 시작: 하트 잠금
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
                setLoginDescription('로그인이 만료됐어요. 다시 로그인해 주세요.')
            } else {
                // 409(이미 누름)·404(이미 취소됨) 등: 화면 상태가 서버와 달라서 코스를 다시 불러와 맞춤
                setCourseVersion((version) => version + 1)
            }
        } finally {
            setLiking(false)
        }
    }

    // 카드 본문(내가 참가 중인 모임) -> 그 모임의 대기화면 (모임 목록과 같음)
    const openRoom = (crew) => navigate(meetingRoomPath(crew.crewId))

    // [참가] -> 성공하면 대기화면 (모임 목록과 같은 방식)
    const join = (crew) => {
        // 비로그인이면 서버에 보내지 않고 로그인 안내 창만 띄움
        if (!isLoggedIn) {
            setLoginDescription('모임에 참가하려면 먼저 로그인해 주세요.')
            return
        }
        setJoiningId(crew.crewId)
        joinCrew(crew.crewId)
            .then(() => navigate(meetingRoomPath(crew.crewId))) // 참가 성공 -> 대기화면
            .catch((error) => {
                setJoiningId(null)
                // 이미 이 모임에 참가 중이면 대기화면으로 가면 됨
                if (error.serverMessage === 'ALREADY_JOINED') {
                    navigate(meetingRoomPath(crew.crewId))
                    return
                }
                // 끝나지 않은 다른 모임에 이미 참가 중 -> 안내 창
                if (error.serverMessage === 'ALREADY_IN_OTHER_CREW') {
                    setAlreadyInOtherCrew(true)
                    return
                }
                if (error.status === 401) {
                    setLoginDescription('로그인이 만료됐어요. 다시 로그인해 주세요.')
                    return
                }
                // 정원 참·모집 마감·매너점수 부족 등 -> 실패 문구
                setJoinError(getErrorMessage(error, CREW_JOIN_ERROR_MESSAGES, CREW_JOIN_FALLBACK_MESSAGE))
                // 그사이 모임이 마감되거나 없어졌으면 다시 불러옴
                if (STALE_CREW_ERRORS.includes(error.serverMessage)) setCrewVersion((version) => version + 1)
            })
    }

    // [참가중] -> "참가를 취소하겠습니까?" -> [예] -> 참가 취소 (모임 목록과 같은 방식)
    // 성공하면 이 코스 모임을 다시 불러옴 (내 모임이 [참가]로 바뀌거나, 마지막 참가자였으면 사라짐)
    const confirmCancel = () => {
        const crew = cancelTarget
        setLeaving(true)
        leaveCrew(crew.crewId)
            .then(() => setCrewVersion((version) => version + 1))
            .catch((error) => {
                // 이미 나갔거나 모임이 없어졌으면 안내 없이 다시 불러옴
                if (ALREADY_LEFT_ERRORS.includes(error.serverMessage)) {
                    setCrewVersion((version) => version + 1)
                    return
                }
                if (error.status === 401) {
                    setLoginDescription('로그인이 만료됐어요. 다시 로그인해 주세요.')
                    return
                }
                // 참가 확정 시간이 지났거나 이미 시작한 모임 등
                setLeaveError(getErrorMessage(error, CREW_LEAVE_ERROR_MESSAGES, CREW_LEAVE_FALLBACK_MESSAGE))
            })
            .finally(() => {
                setLeaving(false)
                setCancelTarget(null)
            })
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
                <CourseRouteMap path={course.path} thumbnailUrl={course.courseThumbnail} />
            </div>

            <section className={styles.info}>
                <h2 className={styles.title}>{course.courseName}</h2>
                <div className={styles.meta}>
                    <p className={styles.address}>
                        <Icon name="mapPin" size={14} />
                        서울 · {course.locationName}
                    </p>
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
                            이 코스에서 모집중 <span className={styles.highlight}>{crewCount}</span>
                        </>
                    }
                    // 전체보기: 모임 목록으로 가면서 이 코스 번호를 넘김 -> 모임 목록이 이 코스 모임만 보여줌
                    moreTo={`${PATHS.MEETING_LIST}?courseId=${course.courseId}`}
                />
                {crews.length === 0 ? (
                    <p className={styles.emptyText}>아직 모집 중인 모임이 없어요. 첫 모임을 열어보세요!</p>
                ) : (
                    <ul className={styles.meetings}>
                        {crews.map((crew) => (
                            <li key={crew.crewId}>
                                {/* 모임 목록 화면과 같은 카드
                                    - 내가 참가 중인 모임: 카드 본문은 대기화면, [참가중]은 참가 취소
                                    - 그 밖의 모임: [참가] */}
                                <MeetingListCard
                                    crew={crew}
                                    onJoin={join}
                                    onOpen={crew.joined ? openRoom : undefined}
                                    onCancel={setCancelTarget}
                                    joining={joiningId === crew.crewId}
                                    disabled={joiningId !== null || leaving}
                                />
                            </li>
                        ))}
                    </ul>
                )}
            </section>

            <BottomCTA>
                {/* 왼쪽 좋아요 버튼 + 오른쪽 모집하기 버튼 */}
                <div className={styles.ctaRow}>
                    {/* 하트를 누르면 좋아요 등록·취소 (비로그인이면 로그인 안내 창) */}
                    <button
                        type="button"
                        className={`${styles.likeButton} ${course.liked ? styles.likeOn : ''}`}
                        onClick={toggleLike}
                        disabled={liking}
                        aria-pressed={course.liked}
                        aria-label="좋아요"
                    >
                        <Icon name="heart" size={22} filled={course.liked} />
                        {formatNumber(course.likeCount)}
                    </button>
                    <Button size="lg" fullWidth leftIcon="users" to={meetingCreatePath(course.courseId)}>
                        함께 뛸 사람 모집하기
                    </Button>
                </div>
            </BottomCTA>

            <ReviewModal open={reviewOpen} onClose={closeReview} courseId={course.courseId} />

            {/* 비로그인으로 하트·참가를 눌렀을 때 뜨는 로그인 안내 창 (문구는 누른 버튼에 따라 다름) */}
            <LoginRequiredModal
                open={loginDescription !== null}
                onClose={() => setLoginDescription(null)}
                description={loginDescription}
            />

            {/* 모임 참가 실패 안내 (모임 목록 화면과 같은 창) */}
            <Modal
                open={joinError !== null}
                onClose={() => setJoinError(null)}
                title="모임에 참가하지 못했어요"
                footer={
                    <Button fullWidth onClick={() => setJoinError(null)}>
                        확인
                    </Button>
                }
            >
                <p className={styles.modalText}>{joinError}</p>
            </Modal>
            <AlreadyJoinedModal open={alreadyInOtherCrew} onClose={() => setAlreadyInOtherCrew(false)} />

            {/* [참가중]을 눌렀을 때 참가 취소 확인 창 (모임 목록 화면과 같은 문구) */}
            <Modal
                open={cancelTarget !== null}
                onClose={() => !leaving && setCancelTarget(null)}
                title="참가를 취소하겠습니까?"
                footer={
                    <div className={styles.modalButtons}>
                        <Button variant="outline" fullWidth onClick={() => setCancelTarget(null)} disabled={leaving}>
                            아니오
                        </Button>
                        <Button fullWidth onClick={confirmCancel} disabled={leaving}>
                            {leaving ? '취소하는 중…' : '예'}
                        </Button>
                    </div>
                }
            >
                <p className={styles.modalText}>
                    방장이 취소하면 다음 참가자에게 방장이 넘어가고, 마지막 참가자가 취소하면 모임이 사라져요.
                </p>
            </Modal>
            <Modal
                open={leaveError !== null}
                onClose={() => setLeaveError(null)}
                title="참가를 취소하지 못했어요"
                footer={
                    <Button fullWidth onClick={() => setLeaveError(null)}>
                        확인
                    </Button>
                }
            >
                <p className={styles.modalText}>{leaveError}</p>
            </Modal>
        </>
    )
}