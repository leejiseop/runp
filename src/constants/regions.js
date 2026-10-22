export const SEOUL_DISTRICTS = [
  '강남구', '강동구', '강북구', '강서구', '관악구', '광진구', '구로구', '금천구', '노원구',
  '도봉구', '동대문구', '동작구', '마포구', '서대문구', '서초구', '성동구', '성북구', '송파구',
  '양천구', '영등포구', '용산구', '은평구', '종로구', '중구', '중랑구',
]

// 지역 선택(SelectSheet)용 옵션: "서울 전체" + 25개 구
export const ALL_REGIONS = 'ALL'
export const REGION_OPTIONS = [
  { value: ALL_REGIONS, label: '서울 전체' },
  ...SEOUL_DISTRICTS.map((district) => ({ value: district, label: district })),
]
