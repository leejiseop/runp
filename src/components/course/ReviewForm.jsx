import { useState } from 'react'
import { Button, IconButton, Input } from '@/components/common'
import Icon from '@/components/icons/Icon'
import { MAX_REVIEW_PHOTOS, MAX_REVIEW_TAGS, REVIEW_TAGS } from '@/constants/review'
import styles from './ReviewForm.module.css'

/**
 * 리뷰 작성·수정 폼
 * @param initialReview  수정할 때 기존 리뷰 (작성할 때는 없음)
 * @param onSave         저장 시 { rating, content, tags, photos }를 넘겨줘요
 */
export default function ReviewForm({ initialReview, onCancel, onSave }) {
  const [rating, setRating] = useState(initialReview?.rating ?? 5)
  const [content, setContent] = useState(initialReview?.content ?? '')
  const [tags, setTags] = useState(initialReview?.tags ?? [])
  const [photos, setPhotos] = useState(initialReview?.photos ?? [])

  const toggleTag = (tag) => {
    if (tags.includes(tag)) setTags(tags.filter((t) => t !== tag))
    else if (tags.length < MAX_REVIEW_TAGS) setTags([...tags, tag])
  }

  const handlePhotoChange = (e) => {
    const files = [...e.target.files].slice(0, MAX_REVIEW_PHOTOS - photos.length)
    // TODO: 사진 업로드 API 연동. 지금은 브라우저 임시 주소라 새로고침하면 사라져요
    setPhotos([...photos, ...files.map((file) => URL.createObjectURL(file))])
    e.target.value = '' // 같은 사진을 다시 고를 수 있게 초기화
  }

  const removePhoto = (src) => setPhotos(photos.filter((photo) => photo !== src))

  const handleSubmit = (e) => {
    e.preventDefault()
    onSave({ rating, content: content.trim(), tags, photos })
  }

  return (
    <form className={styles.form} onSubmit={handleSubmit}>
      {/* 별점 */}
      <section className={styles.section}>
        <h3 className={styles.label}>별점</h3>
        <div className={styles.stars}>
          {[1, 2, 3, 4, 5].map((score) => (
            <button
              key={score}
              type="button"
              className={score <= rating ? styles.starOn : styles.starOff}
              onClick={() => setRating(score)}
              aria-label={`${score}점`}
              aria-pressed={score === rating}
            >
              <Icon name="star" size={32} strokeWidth={1.5} filled />
            </button>
          ))}
        </div>
      </section>

      {/* 한 줄 설명 */}
      <section className={styles.section}>
        <Input
          label="한 줄 설명"
          placeholder="예) 자전거도로와 분리돼 있어 편해요."
          maxLength={100}
          value={content}
          onChange={(e) => setContent(e.target.value)}
        />
      </section>

      {/* 사진 */}
      <section className={styles.section}>
        <h3 className={styles.label}>
          사진 <span className={styles.sub}>(최대 {MAX_REVIEW_PHOTOS}장)</span>
        </h3>
        <div className={styles.photos}>
          {photos.length < MAX_REVIEW_PHOTOS && (
            <label className={styles.addPhoto}>
              <Icon name="camera" size={24} />
              <span>
                {photos.length}/{MAX_REVIEW_PHOTOS}
              </span>
              <input type="file" accept="image/*" multiple onChange={handlePhotoChange} className={styles.fileInput} />
            </label>
          )}
          {photos.map((src, index) => (
            <div key={src} className={styles.photo}>
              <img src={src} alt={`첨부 사진 ${index + 1}`} />
              <IconButton icon="close" size={14} label={`사진 ${index + 1} 삭제`} onClick={() => removePhoto(src)} className={styles.removePhoto} />
            </div>
          ))}
        </div>
      </section>

      {/* 태그 */}
      <section className={styles.section}>
        <h3 className={styles.label}>
          태그 <span className={styles.sub}>(최대 {MAX_REVIEW_TAGS}개)</span>
        </h3>
        <div className={styles.tags}>
          {REVIEW_TAGS.map((tag) => {
            const selected = tags.includes(tag)
            return (
              <button
                key={tag}
                type="button"
                className={`${styles.tag} ${selected ? styles.tagSelected : ''}`}
                onClick={() => toggleTag(tag)}
                aria-pressed={selected}
                disabled={!selected && tags.length >= MAX_REVIEW_TAGS}
              >
                {tag}
              </button>
            )
          })}
        </div>
      </section>

      <div className={styles.buttons}>
        <Button variant="outline" fullWidth onClick={onCancel}>
          취소
        </Button>
        <Button type="submit" fullWidth disabled={!content.trim()}>
          저장
        </Button>
      </div>
    </form>
  )
}
