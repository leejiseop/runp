import { useState } from 'react'
import { Button, ImagePicker, Input } from '@/components/common'
import { getErrorMessage } from '@/api/client'
import { EMPTY_TAG_SELECTION } from '@/constants/courseTags'
import { IMAGE_ACCEPT, IMAGE_CONTENT_TYPES, MAX_IMAGE_FILE_SIZE } from '@/constants/image'
import { MAX_REVIEW_CONTENT, MAX_REVIEW_PHOTOS, REVIEW_ERROR_MESSAGES } from '@/constants/review'
import CourseTagPicker from './CourseTagPicker'
import styles from './ReviewForm.module.css'

/**
 * 리뷰 작성·수정 폼
 * @param initialReview  수정할 때 기존 리뷰 (작성할 때는 없음)
 * @param onSave         저장 시 { content, tags, image } 를 넘겨줘요. 실패하면 에러를 던지면 폼에 문구가 떠요
 *                       tags: 고른 태그 { tags, etcTag } (CourseTagPicker 의 value, 코스 확인 화면과 같은 태그)
 *                       image: 기존 사진이면 { url }, 새로 고른 사진이면 { url, file }, 사진 없음이면 null
 * 태그는 작성할 때만 고를 수 있어요 (서버 수정 API는 내용·사진만 바꿔요)
 */
export default function ReviewForm({ initialReview, onCancel, onSave }) {
  const isEdit = Boolean(initialReview)
  const [content, setContent] = useState(initialReview?.content ?? '')
  const [tags, setTags] = useState(EMPTY_TAG_SELECTION)
  const [image, setImage] = useState(initialReview?.imageUrl ? { url: initialReview.imageUrl } : null)
  const [submitting, setSubmitting] = useState(false)
  const [error, setError] = useState('')

  const handleImageChange = (nextImages, added = []) => {
    if (nextImages.length === 0) {
      setImage(null)
      return
    }
    const picked = added[0]
    if (!picked) return
    // 서버에서도 확인하지만, 업로드 전에 먼저 걸러서 안내해요
    if (!IMAGE_CONTENT_TYPES.includes(picked.file.type)) {
      setError(REVIEW_ERROR_MESSAGES.INVALID_IMAGE_CONTENT_TYPE)
      return
    }
    if (picked.file.size > MAX_IMAGE_FILE_SIZE) {
      setError(REVIEW_ERROR_MESSAGES.IMAGE_FILE_SIZE_EXCEEDED)
      return
    }
    setError('')
    setImage(picked)
  }

  const handleSubmit = async (e) => {
    e.preventDefault()
    setSubmitting(true)
    setError('')
    try {
      await onSave({ content: content.trim(), tags, image })
      // 성공하면 모달이 목록으로 돌아가면서 이 폼은 사라져요
    } catch (err) {
      setError(getErrorMessage(err, REVIEW_ERROR_MESSAGES, '리뷰를 저장하지 못했어요. 잠시 후 다시 시도해 주세요.'))
      setSubmitting(false)
    }
  }

  return (
    <form className={styles.form} onSubmit={handleSubmit}>
      {/* 한 줄 설명 */}
      <section className={styles.section}>
        <Input
          label="한 줄 설명"
          placeholder="예) 자전거도로와 분리돼 있어 편해요."
          maxLength={MAX_REVIEW_CONTENT}
          value={content}
          onChange={(e) => setContent(e.target.value)}
        />
      </section>

      {/* 사진 */}
      <section className={styles.section}>
        <h3 className={styles.label}>
          사진 <span className={styles.sub}>(최대 {MAX_REVIEW_PHOTOS}장 · JPG, PNG · 5MB 이하)</span>
        </h3>
        <ImagePicker
          images={image ? [image.url] : []}
          onChange={handleImageChange}
          max={MAX_REVIEW_PHOTOS}
          accept={IMAGE_ACCEPT}
        />
      </section>

      {/* 태그 (작성할 때만, 코스 확인 화면과 같은 태그) */}
      {!isEdit && (
        <section className={styles.section}>
          <h3 className={styles.label}>태그</h3>
          <CourseTagPicker value={tags} onChange={setTags} />
        </section>
      )}

      {error && (
        <p className={styles.error} role="alert">
          {error}
        </p>
      )}

      <div className={styles.buttons}>
        <Button variant="outline" fullWidth onClick={onCancel} disabled={submitting}>
          취소
        </Button>
        <Button type="submit" fullWidth disabled={!content.trim() || submitting}>
          {submitting ? '저장 중…' : '저장'}
        </Button>
      </div>
    </form>
  )
}
