import { Button, Input, TagChip } from '@/components/common'
import { MAX_ETC_TAG } from '@/constants/courseTags'
import useTagCategories from '@/hooks/useTagCategories'
import styles from './CourseTagPicker.module.css'

/**
 * 코스 태그 고르기 (서버 태그 목록의 지형·노면·화장실 + 직접 입력하는 기타)
 * 코스 확인 화면과 리뷰 작성 폼이 같이 써요.
 * 카테고리마다 하나만 고를 수 있어요. 같은 태그를 다시 누르면 선택이 풀리고, 다른 태그를 누르면 바뀌어요
 * @param value     { tags: { TERRAIN: { tagId, name }, ... }, etcTag } (constants/courseTags.js 의 EMPTY_TAG_SELECTION 모양)
 * @param onChange  새 value 를 넘겨줘요
 */
export default function CourseTagPicker({ value, onChange }) {
  const { categories, status, retry } = useTagCategories()

  const toggleTag = (category, tag) => {
    const { [category]: selected, ...rest } = value.tags
    onChange({ ...value, tags: selected?.tagId === tag.tagId ? rest : { ...rest, [category]: tag } })
  }

  return (
    <>
      {status === 'loading' && <p className={styles.status}>태그를 불러오는 중이에요…</p>}
      {status === 'error' && (
        <div className={styles.errorRow}>
          <p className={styles.status}>태그를 불러오지 못했어요.</p>
          <Button variant="ghost" size="sm" onClick={retry}>
            다시 시도
          </Button>
        </div>
      )}

      {status === 'idle' &&
        categories
          .filter((group) => group.tags.length > 0)
          .map((group) => (
            <div key={group.category} className={styles.tagGroup}>
              <span className={styles.tagGroupName}>{group.name}</span>
              <div className={styles.tags}>
                {group.tags.map((tag) => (
                  <TagChip
                    key={tag.tagId}
                    label={tag.name}
                    selected={value.tags[group.category]?.tagId === tag.tagId}
                    onClick={() => toggleTag(group.category, tag)}
                  />
                ))}
              </div>
            </div>
          ))}

      {/* 기타는 목록 없이 직접 입력 (태그 목록을 못 불러와도 입력할 수 있어요) */}
      <div className={styles.tagGroup}>
        <span className={styles.tagGroupName}>기타</span>
        <Input
          aria-label="기타 태그"
          placeholder={`직접 입력 (${MAX_ETC_TAG}자 이내)`}
          maxLength={MAX_ETC_TAG}
          value={value.etcTag}
          onChange={(e) => onChange({ ...value, etcTag: e.target.value })}
        />
      </div>
    </>
  )
}
