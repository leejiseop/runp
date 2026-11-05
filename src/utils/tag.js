import { TAG_ID_FIELDS } from '@/constants/courseTags'

/**
 * 고른 태그(CourseTagPicker 의 value) → 서버 요청 칸 { terrainTagId?, surfaceTagId?, restroomTagId?, etcTag? }
 * 고르지 않은 칸은 빼고 보내요 (코스 등록 · 후기 작성 요청에 그대로 펼쳐 넣어요)
 */
export const toTagRequest = ({ tags, etcTag }) => {
  const body = {}
  Object.entries(tags).forEach(([category, tag]) => {
    if (TAG_ID_FIELDS[category]) body[TAG_ID_FIELDS[category]] = tag.tagId
  })
  if (etcTag.trim()) body.etcTag = etcTag.trim()
  return body
}

/** 고른 태그 이름 목록 (기타 입력 포함) */
export const getTagNames = ({ tags, etcTag }) => {
  const names = Object.values(tags).map((tag) => tag.name)
  return etcTag.trim() ? [...names, etcTag.trim()] : names
}
