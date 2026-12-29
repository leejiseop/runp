import Icon from '@/components/icons/Icon'
import IconButton from './IconButton'
import styles from './ImagePicker.module.css'

/**
 * 이미지 첨부 (카메라 칸 + 미리보기 + 삭제)
 * @param images    이미지 주소 목록
 * @param onChange  (새 목록, 이번에 추가한 [{ url, file }]) 을 넘겨줘요.
 *                  업로드 API에 보낼 파일이 필요하면 두 번째 값을 쓰세요 (예: ReviewForm)
 * @param max       최대 장수
 * @param accept    고를 수 있는 파일 형식 (예: constants/image.js 의 IMAGE_ACCEPT)
 * 새로 고른 사진은 브라우저 임시 주소(미리보기용)예요. 저장할 때 api/images.js 의 uploadImage 로 올려요
 */
export default function ImagePicker({ images, onChange, max = 1, accept = 'image/*' }) {
  const handleFileChange = (e) => {
    const files = [...e.target.files].slice(0, max - images.length)
    const added = files.map((file) => ({ url: URL.createObjectURL(file), file }))
    onChange([...images, ...added.map((item) => item.url)], added)
    e.target.value = '' // 같은 사진을 다시 고를 수 있게 초기화
  }

  return (
    <div className={styles.picker}>
      {images.length < max && (
        <label className={styles.add}>
          <Icon name="camera" size={24} />
          <span>
            {images.length}/{max}
          </span>
          <input type="file" accept={accept} multiple={max > 1} onChange={handleFileChange} className={styles.fileInput} />
        </label>
      )}
      {images.map((src, index) => (
        <div key={src} className={styles.preview}>
          <img src={src} alt={`첨부 이미지 ${index + 1}`} />
          <IconButton
            icon="close"
            size={14}
            label={`이미지 ${index + 1} 삭제`}
            onClick={() => onChange(images.filter((image) => image !== src))}
            className={styles.remove}
          />
        </div>
      ))}
    </div>
  )
}
