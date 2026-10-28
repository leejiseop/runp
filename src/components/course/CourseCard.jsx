import {useState} from 'react'
import { Link } from 'react-router-dom'
import { Card, IconButton, MapThumbnail } from '@/components/common'
import Icon from '@/components/icons/Icon'
import { courseDetailPath } from '@/constants/navigation'
import useLikeStore from '@/stores/useLikeStore'
import { formatDistance } from '@/utils/format'
import styles from './CourseCard.module.css'

/** 코스 카드 (2열 그리드용). 카드 아무 곳이나 누르면 상세로 이동합니다. */
export default function CourseCard({ course }) {
  const liked = useLikeStore((state) => state.likedIds.includes(course.id))
  const toggleLike = useLikeStore((state) => state.toggle)
  const [imageFailed, setImageFailed] = useState(false) // 썸네일 사진을 못 불러오면 가짜 지도로 대신함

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
          filled={liked}
          label={liked ? '찜 해제' : '찜하기'}
          aria-pressed={liked}
          onClick={() => toggleLike(course.id)}
          className={`${styles.like} ${liked ? styles.liked : ''}`}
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
            {course.likes + (liked ? 1 : 0)}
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
    </Card>
  )
}
