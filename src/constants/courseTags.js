// 코스 생성 시 고를 수 있는 태그 (미리 정해진 목록에서만 선택)
// multiple: false → 그룹에서 하나만 (다른 걸 누르면 바뀜), true → 여러 개 선택 가능
export const COURSE_TAG_GROUPS = [
  { name: '지형', multiple: false, tags: ['평지예요', '언덕이 있어요'] },
  { name: '노면', multiple: true, tags: ['포장도로예요', '비포장 구간이 있어요', '공사 중인 구간이 있어요'] },
  { name: '화장실', multiple: false, tags: ['화장실이 있어요', '화장실이 없어요'] },
  { name: '기타', multiple: true, tags: ['경치가 좋아요', '밤에도 밝아요', '그늘이 많아요', '신호등이 적어요'] },
]
