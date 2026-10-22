import { Avatar, EmptyState, Modal, Rating } from '@/components/common'
import styles from './ReviewModal.module.css'

export default function ReviewModal({ open, onClose, course, reviews }) {
  return (
    <Modal open={open} onClose={onClose} title={`리뷰 ${reviews.length}`} size="full">
      {reviews.length === 0 ? (
        <EmptyState icon="message" title="아직 리뷰가 없어요" description="이 코스를 달려보고 첫 리뷰를 남겨주세요." />
      ) : (
        <>
          <div className={styles.summary}>
            <span className={styles.score}>{course.rating.toFixed(1)}</span>
            <Rating value={course.rating} size={20} />
            <span className={styles.total}>리뷰 {reviews.length}개</span>
          </div>
          <ul className={styles.list}>
            {reviews.map((review) => (
              <li key={review.id} className={styles.item}>
                <div className={styles.author}>
                  <Avatar name={review.author} size="sm" />
                  <div>
                    <p className={styles.name}>{review.author}</p>
                    <div className={styles.meta}>
                      <Rating value={review.rating} size={12} />
                      <span>{review.createdAt}</span>
                    </div>
                  </div>
                </div>
                {review.photos.length > 0 && (
                  <div className={styles.photos}>
                    {review.photos.map((src, index) => (
                      <img key={src} src={src} alt={`${review.author}님의 리뷰 사진 ${index + 1}`} loading="lazy" />
                    ))}
                  </div>
                )}
                <p className={styles.content}>{review.content}</p>
              </li>
            ))}
          </ul>
        </>
      )}
    </Modal>
  )
}
