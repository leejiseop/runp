import { REVIEW_PAGE_SIZE } from '@/constants/review'
import client from './client'

/**
 * 리뷰 목록 (최신순, cursor 방식)
 * @param cursor  이전 응답의 nextCursor. 첫 페이지는 생략
 * @returns { reviews: [{ reviewId, content, imageUrl, createdAt, mine, tags? }], hasNext, nextCursor }
 * TODO: tags: [{ tagId, category, name }] 는 아직 서버 응답에 없어요 (백엔드 추가 예정, 없으면 화면에 태그가 안 보여요)
 */
export const getReviews = ({ courseId, cursor, size = REVIEW_PAGE_SIZE }) =>
  client.get('/api/reviews', { params: { courseId, cursor, size } }) // cursor 가 없으면 axios 가 빼고 보내요

/**
 * 내가 쓴 리뷰 (로그인 필요, 최신순, cursor 방식) — runp-api MyReviewController
 * @param cursor  이전 응답의 nextCursor. 첫 페이지는 생략
 * @returns { reviews: [{ reviewId, courseId, courseName, content, imageUrl, createdAt, tags }],
 *            hasNext, nextCursor, totalCount }
 *          totalCount: 내가 쓴 리뷰 전체 수 (마이페이지 "내가 쓴 후기 N개")
 */
export const getMyReviews = ({ cursor, size = REVIEW_PAGE_SIZE } = {}) =>
  client.get('/api/members/me/reviews', { params: { cursor, size } })

/**
 * 리뷰 작성
 * @param body  { courseId, content, etcTag?, imageKey?, terrainTagId?, surfaceTagId?, restroomTagId? }
 * @returns { reviewId, courseId, content, imageUrl, createdAt }
 */
export const createReview = (body) => client.post('/api/reviews', body)

/**
 * 리뷰 수정 (보낸 항목만 바뀌어요)
 * @param body  { content?, imageKey?(새 사진), deleteImage?(사진 삭제) }
 * @returns { reviewId, content, imageUrl, updatedAt }
 */
export const updateReview = (reviewId, body) => client.patch(`/api/reviews/${reviewId}`, body)

/** 리뷰 삭제 */
export const deleteReview = (reviewId) => client.delete(`/api/reviews/${reviewId}`)
