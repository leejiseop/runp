import { useState } from 'react'
import { Link } from 'react-router-dom'
import { likeCourse, unlikeCourse } from '@/api/courses'
import LoginRequiredModal from '@/components/auth/LoginRequiredModal'
import { Card, IconButton, MapThumbnail } from '@/components/common'
import Icon from '@/components/icons/Icon'
import { courseDetailPath } from '@/constants/navigation'
import useAuthStore from '@/stores/useAuthStore'
import { formatDistance } from '@/utils/format'
import styles from './CourseCard.module.css'

/** 코스 카드 (2열 그리드용). 카드 아무 곳이나 누르면 상세로 이동합니다. */
export default function CourseCard({ course }) {
  const isLoggedIn = useAuthStore((state) => state.user !== null) // 로그인했는지
  const [imageFailed, setImageFailed] = useState(false) // 썸네일 사진을 못 불러오면 가짜 지도로 대신함

  // 이 카드의 좋아요 상태 (하트 모양 + 좋아요 수). 처음 값은 서버 목록이 준 값
  // 카드마다 따로 들고 있어서, 한 카드를 눌러도 그 카드만 바뀜
  const [like, setLike] = useState({ liked: course.liked, count: course.likes })
  const [liking, setLiking] = useState(false) // 좋아요 요청 중 (응답을 기다리는 동안 하트 잠금), 연타 방지
  const [loginDescription, setLoginDescription] = useState(null) // 로그인 안내 창 문구 (null 이면 창 닫힘)

  // 목록을 다시 불러와서 서버 값이 바뀌면(예: 상세에서 좋아요를 누르고 돌아옴) 그 값으로 맞춤
  // useState 의 처음 값은 카드가 처음 그려질 때 한 번만 쓰여서, 서버 값이 바뀌어도 저절로 따라가지 않음
  // serverLike: 마지막으로 받은 서버 값
  const [serverLike, setServerLike] = useState({ liked: course.liked, count: course.likes })
  if (serverLike.liked !== course.liked || serverLike.count !== course.likes) {
    setServerLike({ liked: course.liked, count: course.likes })
    setLike({ liked: course.liked, count: course.likes })
  }

  // 하트 누르기: 안 눌렀으면 좋아요 등록, 눌렀으면 취소 (코스 상세의 toggleLike 와 같은 방식)
  const toggleLike = async () => {
    // 비로그인이면 서버에 보내지 않고 로그인 안내 창만 띄움
    if (!isLoggedIn) {
      setLoginDescription('좋아요를 누르려면 먼저 로그인해 주세요.')
      return
    }
    if (liking) return // 응답을 기다리는 중이면 무시 (연속 클릭 방지)

    setLiking(true)
    try {
      // result 예: {courseId: 5, liked: true, likeCount: 11}
      const result = like.liked ? await unlikeCourse(course.id) : await likeCourse(course.id)
      // (화면을 연 사이 다른 사람이 눌렀을 수 있어서, 서버 숫자가 정확함)
      setLike({ liked: result.liked, count: result.likeCount }) // 서버가 준 숫자를 넣음 ,화면에서 직접 +1/-1 하지 않음
    } catch (error) {
      if (error.status === 401) {
        setLoginDescription('로그인이 만료됐어요. 다시 로그인해 주세요.')
      } else if (error.serverMessage === 'ALREADY_LIKED') {
        // 다른 화면에서 이미 눌러 둔 상태 -> 하트만 서버 상태에 맞춤 (숫자는 목록을 다시 불러올 때 맞춰짐)
        setLike((prev) => ({ ...prev, liked: true }))
      } else if (error.serverMessage === 'LIKE_NOT_FOUND') {
        // 다른 화면에서 이미 취소한 상태 -> 하트만 서버 상태에 맞춤
        setLike((prev) => ({ ...prev, liked: false }))
      }
    } finally {
      setLiking(false)
    }
  }

  return (
      <Card padding="none" className={styles.card}>
        <div className={styles.thumb}>
          {course.thumbnailUrl && !imageFailed ? (
              <img src={course.thumbnailUrl} alt="" className={styles.image} onError={() => setImageFailed(true)} />
          ) : (
              <MapThumbnail seed={course.mapSeed} points={course.points} height={110} />
          )}
          <IconButton
              icon="heart"
              size={18}
              filled={like.liked}
              label={like.liked ? '좋아요 취소' : '좋아요'}
              aria-pressed={like.liked}
              onClick={toggleLike}
              disabled={liking}
              className={`${styles.like} ${like.liked ? styles.liked : ''}`}
          />
        </div>
        <div className={styles.body}>
          <h3 className={styles.title}>
            <Link to={courseDetailPath(course.id)} className={styles.link}>
              {course.title}
            </Link>
          </h3>
          <p className={styles.meta}>
            <span className={styles.distance}>{formatDistance(course.distanceKm)}</span>
            <span className={styles.likes}>
            <Icon name="heart" size={14} filled />
              {like.count}
          </span>
          </p>
          {(course.completions != null || course.reviews != null) && (
              <p className={styles.stats}>
                {course.completions != null && <span>{course.completions}명 완주</span>}
                {course.reviews != null && <span>후기 {course.reviews}</span>}
              </p>
          )}
          <p className={styles.address}>
            <Icon name="mapPin" size={14} />
            서울 · {course.district}
          </p>
        </div>

        {/* 비로그인으로 하트를 눌렀을 때 뜨는 로그인 안내 창 (코스 상세와 같은 창) */}
        <LoginRequiredModal
            open={loginDescription !== null}
            onClose={() => setLoginDescription(null)}
            description={loginDescription}
        />
      </Card>
  )
}