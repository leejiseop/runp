import client from './client'

/** 한 번에 불러올 민원 수 (서버 최대 50) */
export const INQUIRY_PAGE_SIZE = 10

/**
 * 민원 작성 (로그인 필요) — runp-api InquiryController
 * @param body  { title, content }
 * @returns { inquiryId, status: 'PENDING', createdAt }
 */
export const createInquiry = (body) => client.post('/api/inquiries', body)

/**
 * 나의 민원 목록 (최신순, page 방식) — runp-api MemberInquiryController
 * @returns { inquiries: [{ inquiryId, title, status, createdAt }], page, size, totalElements, totalPages }
 *          status: PENDING(답변대기) | ANSWERED(답변완료)
 */
export const getMyInquiries = ({ page = 0, size = INQUIRY_PAGE_SIZE } = {}) =>
  client.get('/api/members/me/inquiries', { params: { page, size } })

/**
 * 나의 민원 상세 (남의 민원이면 403, 없으면 404)
 * @returns { inquiryId, title, content, status, answer, answeredAt, createdAt } — 답변 전이면 answer·answeredAt 이 null
 */
export const getMyInquiry = (inquiryId) => client.get(`/api/members/me/inquiries/${inquiryId}`)
