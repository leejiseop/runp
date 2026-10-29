import client from './client'

/** 한 번에 불러올 공지 수 (서버 최대 50) */
export const NOTICE_PAGE_SIZE = 10

/**
 * 공지 목록 (최신순, page 방식, 로그인 없이 조회) — runp-api NoticeController
 * @returns { notices: [{ noticeId, title, createdAt }], page, size, totalElements, totalPages }
 */
export const getNotices = ({ page = 0, size = NOTICE_PAGE_SIZE } = {}) =>
  client.get('/api/notices', { params: { page, size } })

/**
 * 공지 상세 (없으면 404)
 * @returns { noticeId, title, content, createdAt }
 */
export const getNotice = (noticeId) => client.get(`/api/notices/${noticeId}`)
