import { useEffect, useEffectEvent, useRef, useState } from 'react'
import { Link, useSearchParams } from 'react-router-dom'
import { getMyCourses } from '@/api/courses'
import { getMyReviews } from '@/api/reviews'
import { getMyRunningRecords } from '@/api/runningRecords'
import { Badge, Button, Card, EmptyState, ListItem, MapAttribution, Tabs } from '@/components/common'
import Icon from '@/components/icons/Icon'
import SubHeader from '@/components/layout/SubHeader'
import { courseDetailPath, PATHS } from '@/constants/navigation'
import { COMPLETION_BADGES } from '@/constants/runningRecord'
import { formatDistance, formatDotDate, formatElapsed, formatPace } from '@/utils/format'
import { formatReviewDate } from '@/utils/review'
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

  return (
    <>
      <SubHeader title="내 러닝 기록" />
      <div className={styles.tabs}>
        <Tabs items={TABS} value={tab} onChange={(value) => setSearchParams({ tab: value }, { replace: true })} ariaLabel="러닝 기록" />
      </div>

      {tab === 'runs' && <MyRunList />}

      {tab === 'courses' && <MyCourseList />}

      {tab === 'reviews' && <MyReviewList />}
    </>
  )
}

/**
 * 내가 달린 코스 (무한 스크롤) — GET /api/members/me/running-records, 최신순, cursor 방식
 * 모임 러닝 · GPS 코스 기록이 모두 들어와요. 항목을 누르면 그 코스로 이동해요
 */
function MyRunList() {
  const [records, setRecords] = useState([])
  const [hasNext, setHasNext] = useState(false)
  const [nextCursor, setNextCursor] = useState(null)
  const [status, setStatus] = useState('loading') // loading | idle | error | loadingMore | moreError
  const sentinelRef = useRef(null)

  const applyPage = (data, { append }) => {
    setRecords((prev) => (append ? [...prev, ...data.runningRecords] : data.runningRecords))
    setHasNext(data.hasNext)
    setNextCursor(data.nextCursor)
    setStatus('idle')
  }

  // 첫 페이지 (StrictMode 에서 두 번 실행돼도 먼저 보낸 응답은 버려요)
  useEffect(() => {
    let ignore = false
    getMyRunningRecords()
      .then((data) => !ignore && applyPage(data, { append: false }))
      .catch(() => !ignore && setStatus('error'))
    return () => {
      ignore = true
    }
  }, [])

  const retryFirstPage = () => {
    setStatus('loading')
    getMyRunningRecords()
      .then((data) => applyPage(data, { append: false }))
      .catch(() => setStatus('error'))
  }

  const loadMore = () => {
    setStatus('loadingMore')
    getMyRunningRecords({ cursor: nextCursor })
      .then((data) => applyPage(data, { append: true }))
      .catch(() => setStatus('moreError'))
  }

  // 불러오는 중이 아닐 때만 맨 아래를 지켜봐요
  const onSentinelVisible = useEffectEvent(loadMore)
  useEffect(() => {
    if (!hasNext || status !== 'idle' || !sentinelRef.current) return
    const observer = new IntersectionObserver(([entry]) => entry.isIntersecting && onSentinelVisible())
    observer.observe(sentinelRef.current)
    return () => observer.disconnect()
  }, [hasNext, status])

  if (status === 'loading') return <p className={styles.status}>달린 코스를 불러오는 중이에요…</p>

  if (status === 'error') {
    return (
      <EmptyState
        icon="route"
        title="달린 코스를 불러오지 못했어요"
        action={
          <Button variant="outline" size="sm" onClick={retryFirstPage}>
            다시 시도
          </Button>
        }
      />
    )
  }

  if (records.length === 0) {
    return <EmptyState icon="route" title="아직 달린 코스가 없어요" description="모임에 참가하거나 GPS로 코스를 기록해 보세요." />
  }

  return (
    <>
      <Card padding="none">
        <ul>
          {records.map((record) => (
            <li key={record.runningRecordId} className={styles.run}>
              <RunItem record={record} />
            </li>
          ))}
        </ul>
      </Card>
      <MapAttribution />

      {hasNext && <div ref={sentinelRef} className={styles.sentinel} />}
      {status === 'loadingMore' && <p className={styles.status}>더 불러오는 중이에요…</p>}
      {status === 'moreError' && (
        <div className={styles.status}>
          <Button variant="outline" size="sm" onClick={loadMore}>
            다시 불러오기
          </Button>
        </div>
      )}
    </>
  )
}

/** 달린 기록 한 줄: 코스 썸네일 · 코스 이름 · 완주 여부 · 날짜 · 거리 · 시간 · 페이스 */
function RunItem({ record }) {
  const [imageFailed, setImageFailed] = useState(false) // 썸네일을 못 불러오면 경로 아이콘으로 대신해요
  const badge = COMPLETION_BADGES[record.completionStatus]

  return (
    <Link to={courseDetailPath(record.courseId)} className={styles.runLink}>
      <span className={styles.runThumb}>
        {record.courseThumbnail && !imageFailed ? (
          <img src={record.courseThumbnail} alt="" loading="lazy" onError={() => setImageFailed(true)} />
        ) : (
          <Icon name="route" size={24} />
        )}
      </span>
      <span className={styles.runBody}>
        <span className={styles.runHead}>
          <span className={styles.runCourse}>{record.courseName}</span>
          {badge && (
            <Badge variant="soft" tone={badge.tone}>
              {badge.label}
            </Badge>
          )}
        </span>
        <span className={styles.runMeta}>
          {formatDotDate(record.startedAt)} · {(record.distanceMeters / 1000).toFixed(2)}km
        </span>
        <span className={styles.runMeta}>
          {formatElapsed(record.elapsedSeconds)}
          {record.averagePaceSeconds != null && ` · ${formatPace(record.averagePaceSeconds)}/km`}
        </span>
      </span>
    </Link>
  )
}

/**
 * 내가 만든 코스 (무한 스크롤) — GET /api/members/me/courses, 최신 등록순
 * 탭을 열 때 첫 페이지를 불러오고, 맨 아래(sentinel)가 보이면 다음 페이지를 이어 붙여요
 */
function MyCourseList() {
  const [courses, setCourses] = useState([])
  const [page, setPage] = useState(0)
  const [hasNext, setHasNext] = useState(false)
  const [status, setStatus] = useState('loading') // loading | idle | error | loadingMore | moreError
  const sentinelRef = useRef(null)

  const applyPage = (data, { append }) => {
    setCourses((prev) => {
      if (!append) return data.courses
      // 스크롤하는 사이 새 코스를 만들면 같은 코스가 한 번 더 올 수 있어서 뺌 (코스 목록과 같은 처리)
      const loadedIds = new Set(prev.map((course) => course.courseId))
      return [...prev, ...data.courses.filter((course) => !loadedIds.has(course.courseId))]
    })
    setPage(data.page)
    setHasNext(data.hasNext)
    setStatus('idle')
  }

  // 첫 페이지 (StrictMode 에서 두 번 실행돼도 먼저 보낸 응답은 버려요)
  useEffect(() => {
    let ignore = false
    getMyCourses()
      .then((data) => !ignore && applyPage(data, { append: false }))
      .catch(() => !ignore && setStatus('error'))
    return () => {
      ignore = true
    }
  }, [])

  const retryFirstPage = () => {
    setStatus('loading')
    getMyCourses()
      .then((data) => applyPage(data, { append: false }))
      .catch(() => setStatus('error'))
  }

  const loadMore = () => {
    setStatus('loadingMore')
    getMyCourses({ page: page + 1 })
      .then((data) => applyPage(data, { append: true }))
      .catch(() => setStatus('moreError'))
  }

  // 불러오는 중이 아닐 때만 맨 아래를 지켜봐요
  const onSentinelVisible = useEffectEvent(loadMore)
  useEffect(() => {
    if (!hasNext || status !== 'idle' || !sentinelRef.current) return
    const observer = new IntersectionObserver(([entry]) => entry.isIntersecting && onSentinelVisible())
    observer.observe(sentinelRef.current)
    return () => observer.disconnect()
  }, [hasNext, status])

  if (status === 'loading') return <p className={styles.status}>만든 코스를 불러오는 중이에요…</p>

  if (status === 'error') {
    return (
      <EmptyState
        icon="mapPin"
        title="만든 코스를 불러오지 못했어요"
        action={
          <Button variant="outline" size="sm" onClick={retryFirstPage}>
            다시 시도
          </Button>
        }
      />
    )
  }

  if (courses.length === 0) {
    return (
      <EmptyState
        icon="mapPin"
        title="아직 만든 코스가 없어요"
        action={
          <Button to={PATHS.COURSE_CREATE} leftIcon="plus">
            코스 만들기
          </Button>
        }
      />
    )
  }

  return (
    <>
      <Card padding="none">
        {courses.map((course) => (
          <ListItem
            key={course.courseId}
            title={course.courseName}
            description={`${course.locationName} · ${formatDistance(course.distanceM / 1000)} · ${formatDotDate(course.createdAt)} 등록`}
            to={courseDetailPath(course.courseId)}
          />
        ))}
      </Card>

      {hasNext && <div ref={sentinelRef} className={styles.sentinel} />}
      {status === 'loadingMore' && <p className={styles.status}>더 불러오는 중이에요…</p>}
      {status === 'moreError' && (
        <div className={styles.status}>
          <Button variant="outline" size="sm" onClick={loadMore}>
            다시 불러오기
          </Button>
        </div>
      )}
    </>
  )
}

/**
 * 내가 쓴 후기 (무한 스크롤) — GET /api/members/me/reviews, 최신순, cursor 방식
 * 코스 후기 목록(ReviewModal)과 같은 모양으로 보여주고, 맨 위의 코스 이름을 누르면 그 코스로 이동해요
 */
function MyReviewList() {
  const [reviews, setReviews] = useState([])
  const [hasNext, setHasNext] = useState(false)
  const [nextCursor, setNextCursor] = useState(null)
  const [status, setStatus] = useState('loading') // loading | idle | error | loadingMore | moreError
  const sentinelRef = useRef(null)

  const applyPage = (data, { append }) => {
    setReviews((prev) => (append ? [...prev, ...data.reviews] : data.reviews))
    setHasNext(data.hasNext)
    setNextCursor(data.nextCursor)
    setStatus('idle')
  }

  // 첫 페이지 (StrictMode 에서 두 번 실행돼도 먼저 보낸 응답은 버려요)
  useEffect(() => {
    let ignore = false
    getMyReviews()
      .then((data) => !ignore && applyPage(data, { append: false }))
      .catch(() => !ignore && setStatus('error'))
    return () => {
      ignore = true
    }
  }, [])

  const retryFirstPage = () => {
    setStatus('loading')
    getMyReviews()
      .then((data) => applyPage(data, { append: false }))
      .catch(() => setStatus('error'))
  }

  const loadMore = () => {
    setStatus('loadingMore')
    getMyReviews({ cursor: nextCursor })
      .then((data) => applyPage(data, { append: true }))
      .catch(() => setStatus('moreError'))
  }

  // 불러오는 중이 아닐 때만 맨 아래를 지켜봐요
  const onSentinelVisible = useEffectEvent(loadMore)
  useEffect(() => {
    if (!hasNext || status !== 'idle' || !sentinelRef.current) return
    const observer = new IntersectionObserver(([entry]) => entry.isIntersecting && onSentinelVisible())
    observer.observe(sentinelRef.current)
    return () => observer.disconnect()
  }, [hasNext, status])

  if (status === 'loading') return <p className={styles.status}>쓴 후기를 불러오는 중이에요…</p>

  if (status === 'error') {
    return (
      <EmptyState
        icon="message"
        title="쓴 후기를 불러오지 못했어요"
        action={
          <Button variant="outline" size="sm" onClick={retryFirstPage}>
            다시 시도
          </Button>
        }
      />
    )
  }

  if (reviews.length === 0) {
    return <EmptyState icon="message" title="아직 쓴 후기가 없어요" description="달려본 코스에 후기를 남겨보세요." />
  }

  return (
    <>
      <Card>
        <ul>
          {reviews.map((review) => (
            <li key={review.reviewId} className={styles.review}>
              <div className={styles.reviewHead}>
                <Link to={courseDetailPath(review.courseId)} className={styles.reviewCourse}>
                  <Icon name="route" size={14} />
                  {review.courseName}
                </Link>
                <span className={styles.reviewDate}>{formatReviewDate(review.createdAt)}</span>
              </div>
              {review.imageUrl && <img src={review.imageUrl} alt="후기 사진" loading="lazy" className={styles.reviewPhoto} />}
              <p className={styles.reviewContent}>{review.content}</p>
              {review.tags.length > 0 && (
                <ul className={styles.reviewTags}>
                  {review.tags.map((tag) => (
                    <li key={tag.tagId}>
                      <Badge variant="soft" tone="gray">
                        {tag.name}
                      </Badge>
                    </li>
                  ))}
                </ul>
              )}
            </li>
          ))}
        </ul>
      </Card>

      {hasNext && <div ref={sentinelRef} className={styles.sentinel} />}
      {status === 'loadingMore' && <p className={styles.status}>더 불러오는 중이에요…</p>}
      {status === 'moreError' && (
        <div className={styles.status}>
          <Button variant="outline" size="sm" onClick={loadMore}>
            다시 불러오기
          </Button>
        </div>
      )}
    </>
  )
}
