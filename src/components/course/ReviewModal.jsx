import { useEffect, useEffectEvent, useRef, useState } from 'react'
import { Badge, Button, EmptyState, Modal } from '@/components/common'
import { getErrorMessage } from '@/api/client'
import { uploadImage } from '@/api/images'
import { createReview, deleteReview, getReviews, updateReview } from '@/api/reviews'
import { IMAGE_PURPOSE } from '@/constants/image'
import { REVIEW_ERROR_MESSAGES } from '@/constants/review'
import { formatReviewDate } from '@/utils/review'
import { toTagRequest } from '@/utils/tag'
import ReviewForm from './ReviewForm'
import styles from './ReviewModal.module.css'

/**
 * 코스 리뷰 모달
 * - 목록 화면 ↔ 작성/수정 폼 화면을 같은 모달 안에서 바꿔서 보여줘요 (mode)
 * - 목록은 모달을 열 때, 폼에서 목록으로 돌아올 때마다 첫 페이지부터 새로 불러와요
 * - 리뷰는 완주한 횟수만큼 쓸 수 있어요. 쓸 수 있는지는 서버가 판단하고, 안 되면 폼에 이유가 떠요
 */
export default function ReviewModal({ open, onClose, courseId }) {
  const [mode, setMode] = useState('list') // 'list' | 'write' | 'edit'
  const [editingReview, setEditingReview] = useState(null)

  const backToList = () => {
    setMode('list')
    setEditingReview(null)
  }

  const handleClose = () => {
    backToList() // 다음에 열 때는 목록부터
    onClose()
  }

  const handleEdit = (review) => {
    setEditingReview(review)
    setMode('edit')
  }

  // 실패하면 에러가 ReviewForm 까지 올라가서 폼에 문구가 떠요
  const handleSave = async (form) => {
    if (mode === 'edit') await saveEditedReview(editingReview, form)
    else await saveNewReview({ courseId, ...form })
    backToList()
  }

  const titles = { list: '리뷰', write: '리뷰 작성', edit: '리뷰 수정' }

  return (
    <Modal open={open} onClose={handleClose} title={titles[mode]} size="full">
      {mode === 'list' ? (
        <ReviewList courseId={courseId} onWrite={() => setMode('write')} onEdit={handleEdit} />
      ) : (
        <ReviewForm initialReview={editingReview ?? undefined} onCancel={backToList} onSave={handleSave} />
      )}
    </Modal>
  )
}

/** 새로 고른 사진만 업로드해요. 기존 사진이거나 사진이 없으면 undefined */
const uploadIfNew = (image) => (image?.file ? uploadImage(image.file, IMAGE_PURPOSE.REVIEW) : undefined)

// POST /api/reviews — 태그는 지형·노면·화장실 tagId 각 1개 + 기타 태그 글자로 바꿔서 보내요 (고르지 않은 칸은 빼요)
const saveNewReview = async ({ courseId, content, tags, image }) => {
  const imageKey = await uploadIfNew(image)
  await createReview({ courseId, content, imageKey, ...toTagRequest(tags) })
}

// PATCH /api/reviews/:id — 바뀐 항목만 보내요. 아무것도 안 바뀌었으면 요청하지 않아요 (서버는 400 NO_CHANGES)
const saveEditedReview = async (review, { content, image }) => {
  const body = {}
  if (content !== review.content) body.content = content
  if (image?.file) body.imageKey = await uploadIfNew(image)
  else if (!image && review.imageUrl) body.deleteImage = true
  if (Object.keys(body).length > 0) await updateReview(review.reviewId, body)
}

/**
 * 리뷰 목록 (무한 스크롤)
 * 이 컴포넌트가 화면에 생길 때 첫 페이지를 불러오고, 맨 아래(sentinel)가 보이면 다음 페이지를 이어 붙여요
 */
function ReviewList({ courseId, onWrite, onEdit }) {
  const [reviews, setReviews] = useState([])
  const [hasNext, setHasNext] = useState(false)
  const [nextCursor, setNextCursor] = useState(null)
  const [status, setStatus] = useState('loading') // loading | idle | error | loadingMore | moreError
  const sentinelRef = useRef(null)

  const applyPage = (page, { append }) => {
    setReviews((prev) => (append ? [...prev, ...page.reviews] : page.reviews))
    setHasNext(page.hasNext)
    setNextCursor(page.nextCursor)
    setStatus('idle')
  }

  // 첫 페이지 (StrictMode 에서 두 번 실행돼도 먼저 보낸 응답은 버려요)
  useEffect(() => {
    let ignore = false
    getReviews({ courseId })
      .then((page) => !ignore && applyPage(page, { append: false }))
      .catch(() => !ignore && setStatus('error'))
    return () => {
      ignore = true
    }
  }, [courseId])

  const retryFirstPage = () => {
    setStatus('loading')
    getReviews({ courseId })
      .then((page) => applyPage(page, { append: false }))
      .catch(() => setStatus('error'))
  }

  const loadMore = () => {
    setStatus('loadingMore')
    getReviews({ courseId, cursor: nextCursor })
      .then((page) => applyPage(page, { append: true }))
      .catch(() => setStatus('moreError'))
  }

  // 불러오는 중이 아닐 때만 맨 아래를 지켜봐요. 다 불러오고도 맨 아래가 보이면 바로 다음 페이지를 불러와요
  const onSentinelVisible = useEffectEvent(loadMore)
  useEffect(() => {
    if (!hasNext || status !== 'idle' || !sentinelRef.current) return
    const observer = new IntersectionObserver(([entry]) => entry.isIntersecting && onSentinelVisible())
    observer.observe(sentinelRef.current)
    return () => observer.disconnect()
  }, [hasNext, status])

  const removeReview = (reviewId) => setReviews((prev) => prev.filter((review) => review.reviewId !== reviewId))

  return (
    <>
      <Button fullWidth leftIcon="edit" onClick={onWrite} className={styles.writeButton}>
        리뷰 작성하기
      </Button>

      {status === 'loading' && <p className={styles.status}>리뷰를 불러오는 중이에요…</p>}

      {status === 'error' && (
        <EmptyState
          icon="message"
          title="리뷰를 불러오지 못했어요"
          action={
            <Button variant="outline" size="sm" onClick={retryFirstPage}>
              다시 시도
            </Button>
          }
        />
      )}

      {status !== 'loading' && status !== 'error' && reviews.length === 0 && (
        <EmptyState icon="message" title="아직 리뷰가 없어요" description="이 코스를 달려보고 첫 리뷰를 남겨주세요." />
      )}

      {reviews.length > 0 && (
        <ul>
          {reviews.map((review) => (
            <ReviewItem key={review.reviewId} review={review} onEdit={() => onEdit(review)} onDeleted={removeReview} />
          ))}
        </ul>
      )}

      {hasNext && <div ref={sentinelRef} className={styles.sentinel} />}
      {status === 'loadingMore' && <p className={styles.status}>더 불러오는 중이에요…</p>}
      {status === 'moreError' && (
        <Button variant="ghost" fullWidth onClick={loadMore}>
          더 불러오지 못했어요. 다시 시도
        </Button>
      )}
    </>
  )
}

/** 리뷰 한 개. 내가 쓴 리뷰(mine)면 [내 리뷰] 표시와 [수정]·[삭제] 버튼 */
function ReviewItem({ review, onEdit, onDeleted }) {
  const [confirming, setConfirming] = useState(false)
  const [deleting, setDeleting] = useState(false)
  const [error, setError] = useState('')

  // "삭제할까요?" 확인은 화면에서 하고, 서버 API는 호출되면 바로 삭제해요
  const handleDelete = async () => {
    setDeleting(true)
    setError('')
    try {
      await deleteReview(review.reviewId)
      onDeleted(review.reviewId)
    } catch (err) {
      setError(getErrorMessage(err, REVIEW_ERROR_MESSAGES, '리뷰를 삭제하지 못했어요. 잠시 후 다시 시도해 주세요.'))
      setDeleting(false)
    }
  }

  return (
    <li className={styles.item}>
      <div className={styles.head}>
        <span className={styles.date}>{formatReviewDate(review.createdAt)}</span>
        {review.mine && <Badge variant="soft">내 리뷰</Badge>}
        {review.mine && !confirming && (
          <div className={styles.actions}>
            <Button variant="outline" size="sm" onClick={onEdit}>
              수정
            </Button>
            <Button variant="ghost" size="sm" onClick={() => setConfirming(true)}>
              삭제
            </Button>
          </div>
        )}
      </div>

      {confirming && (
        <div className={styles.confirm}>
          <span>이 리뷰를 삭제할까요?</span>
          <div className={styles.actions}>
            <Button variant="outline" size="sm" onClick={() => setConfirming(false)} disabled={deleting}>
              취소
            </Button>
            <Button variant="danger" size="sm" onClick={handleDelete} disabled={deleting}>
              {deleting ? '삭제 중…' : '삭제'}
            </Button>
          </div>
        </div>
      )}
      {error && (
        <p className={styles.error} role="alert">
          {error}
        </p>
      )}

      {review.imageUrl && (
        <div className={styles.photos}>
          <img src={review.imageUrl} alt="리뷰 사진" loading="lazy" />
        </div>
      )}
      <p className={styles.content}>{review.content}</p>
      {/* 작성자가 고른 태그 (지형·노면·화장실·기타). 서버 응답에 tags 가 없으면 안 보여요 */}
      {review.tags?.length > 0 && (
        <ul className={styles.tags}>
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
  )
}
