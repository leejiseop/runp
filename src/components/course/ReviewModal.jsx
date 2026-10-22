import { useState } from 'react'
import { Avatar, Badge, Button, EmptyState, Modal, Rating } from '@/components/common'
import { CURRENT_USER } from '@/constants/user'
import useReviewStore from '@/stores/useReviewStore'
import { getAverageRating } from '@/utils/review'
import ReviewForm from './ReviewForm'
import styles from './ReviewModal.module.css'

/**
 * 코스 리뷰 모달
 * - 목록 화면 ↔ 작성/수정 폼 화면을 같은 모달 안에서 바꿔서 보여줘요 (mode)
 * - 한 사람당 리뷰는 하나만: 내 리뷰가 있으면 [리뷰 작성] 대신 내 리뷰에 [수정] 버튼
 */
export default function ReviewModal({ open, onClose, course, reviews }) {
  const addReview = useReviewStore((state) => state.addReview)
  const updateReview = useReviewStore((state) => state.updateReview)
  const [mode, setMode] = useState('list') // 'list' | 'write' | 'edit'

  const myReview = reviews.find((review) => review.author === CURRENT_USER.name)
  const otherReviews = reviews.filter((review) => review !== myReview)
  const averageRating = getAverageRating(reviews)

  const handleClose = () => {
    setMode('list') // 다음에 열 때는 목록부터
    onClose()
  }

  const handleSave = (form) => {
    if (mode === 'edit') updateReview(myReview.id, form)
    else addReview({ courseId: course.id, ...form })
    setMode('list')
  }

  const titles = { list: `리뷰 ${reviews.length}`, write: '리뷰 작성', edit: '리뷰 수정' }

  return (
    <Modal open={open} onClose={handleClose} title={titles[mode]} size="full">
      {mode === 'list' ? (
        <>
          {averageRating !== null && (
            <div className={styles.summary}>
              <span className={styles.score}>{averageRating.toFixed(1)}</span>
              <Rating value={averageRating} size={20} />
              <span className={styles.total}>리뷰 {reviews.length}개</span>
            </div>
          )}

          {!myReview && (
            <Button fullWidth leftIcon="edit" onClick={() => setMode('write')} className={styles.writeButton}>
              리뷰 작성하기
            </Button>
          )}

          {reviews.length === 0 ? (
            <EmptyState icon="message" title="아직 리뷰가 없어요" description="이 코스를 달려보고 첫 리뷰를 남겨주세요." />
          ) : (
            <ul>
              {/* 내 리뷰는 맨 위에 */}
              {myReview && <ReviewItem review={myReview} isMine onEdit={() => setMode('edit')} />}
              {otherReviews.map((review) => (
                <ReviewItem key={review.id} review={review} />
              ))}
            </ul>
          )}
        </>
      ) : (
        <ReviewForm
          initialReview={mode === 'edit' ? myReview : undefined}
          onCancel={() => setMode('list')}
          onSave={handleSave}
        />
      )}
    </Modal>
  )
}

/** 리뷰 한 개. isMine이면 [내 리뷰] 표시와 [수정] 버튼 */
function ReviewItem({ review, isMine = false, onEdit }) {
  return (
    <li className={styles.item}>
      <div className={styles.author}>
        <Avatar name={review.author} size="sm" />
        <div className={styles.authorText}>
          <p className={styles.name}>
            {review.author}
            {isMine && <Badge variant="soft">내 리뷰</Badge>}
          </p>
          <div className={styles.meta}>
            <Rating value={review.rating} size={12} />
            <span>{review.createdAt}</span>
          </div>
        </div>
        {isMine && (
          <Button variant="outline" size="sm" onClick={onEdit}>
            수정
          </Button>
        )}
      </div>
      {review.photos.length > 0 && (
        <div className={styles.photos}>
          {review.photos.map((src, index) => (
            <img key={src} src={src} alt={`${review.author}님의 리뷰 사진 ${index + 1}`} loading="lazy" />
          ))}
        </div>
      )}
      <p className={styles.content}>{review.content}</p>
      {review.tags.length > 0 && (
        <ul className={styles.tags}>
          {review.tags.map((tag) => (
            <li key={tag}>
              <Badge variant="soft" tone="gray">
                #{tag}
              </Badge>
            </li>
          ))}
        </ul>
      )}
    </li>
  )
}
