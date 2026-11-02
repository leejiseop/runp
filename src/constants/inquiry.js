// 문의 글자 수 (서버 InquiryCreateRequest 와 같은 값)
export const INQUIRY_TITLE_MAX = 50
export const INQUIRY_CONTENT_MAX = 1000

// 서버 InquiryStatus → 목록·상세의 상태 뱃지
export const INQUIRY_STATUS = {
  PENDING: { label: '답변대기', tone: 'gray', variant: 'soft' },
  ANSWERED: { label: '답변완료', tone: 'primary', variant: 'solid' },
}
