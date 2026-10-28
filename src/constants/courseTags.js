// 코스·리뷰 태그 규칙 (서버 태그 API 명세와 같은 값)
// 태그 목록은 서버(GET /api/tags)에서 받아요 (hooks/useTagCategories). 카테고리마다 최대 1개, 고르지 않아도 돼요
// 기타(ETC)는 목록에 없고 사용자가 직접 입력해요
export const MAX_ETC_TAG = 10 // 기타 태그 10자 이내

// 카테고리 → 코스 등록·리뷰 작성 요청에서 tagId 를 넣는 칸
export const TAG_ID_FIELDS = {
  TERRAIN: 'terrainTagId',
  SURFACE: 'surfaceTagId',
  RESTROOM: 'restroomTagId',
}

// CourseTagPicker 의 value 모양
// tags: 카테고리별로 고른 태그 { TERRAIN: { tagId, name }, ... } (안 고른 카테고리는 없음), etcTag: 기타 입력 글자
export const EMPTY_TAG_SELECTION = { tags: {}, etcTag: '' }
