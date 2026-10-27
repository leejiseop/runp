import { TagChip } from '@/components/common'
import { COURSE_TAG_GROUPS } from '@/constants/courseTags'
import styles from './CourseTagPicker.module.css'

/**
 * 코스 태그 고르기 (지형·노면·화장실·기타 그룹)
 * 코스 확인 화면과 리뷰 작성 폼이 같이 써요.
 * @param value     고른 태그 이름 목록
 * @param onChange  새 목록을 넘겨줘요
 */
export default function CourseTagPicker({ value, onChange }) {
  // 하나만 고르는 그룹은 같은 그룹의 다른 태그를 빼고 새로 넣어요
  const toggleTag = (group, tag) => {
    if (value.includes(tag)) onChange(value.filter((t) => t !== tag))
    else if (group.multiple) onChange([...value, tag])
    else onChange([...value.filter((t) => !group.tags.includes(t)), tag])
  }

  return COURSE_TAG_GROUPS.map((group) => (
    <div key={group.name} className={styles.tagGroup}>
      <span className={styles.tagGroupName}>{group.name}</span>
      <div className={styles.tags}>
        {group.tags.map((tag) => (
          <TagChip key={tag} label={tag} selected={value.includes(tag)} onClick={() => toggleTag(group, tag)} />
        ))}
      </div>
    </div>
  ))
}
