import Icon from '@/components/icons/Icon'
import IconButton from './IconButton'
import styles from './ImagePicker.module.css'

/**
 * 이미지 첨부 (카메라 칸 + 미리보기 + 삭제)
 * @param images    이미지 주소 목록
 * @param onChange  새 목록을 넘겨줘요
 * @param max       최대 장수
 * TODO: 업로드 API 연동. 지금은 브라우저 임시 주소라 새로고침하면 사라져요
 */
export default function ImagePicker({ images, onChange, max = 1 }) {
  const handleFileChange = (e) => {
    const files = [...e.target.files].slice(0, max - images.length)
    onChange([...images, ...files.map((file) => URL.createObjectURL(file))])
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
          <input type="file" accept="image/*" multiple={max > 1} onChange={handleFileChange} className={styles.fileInput} />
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
