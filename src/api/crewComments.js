import { COMMENT_PAGE_SIZE } from '@/constants/comment'
import client from './client'

/**
 * 모임 댓글 목록 (작성순, cursor 방식) — 모임 참가자만 볼 수 있어요
 * @param cursor  이전 응답의 nextCursor. 첫 페이지는 생략
 * @returns { comments: [{ commentId, memberId, content }], nextCursor, hasNext }
 */
export const getCrewComments = ({ crewId, cursor, size = COMMENT_PAGE_SIZE }) =>
  client.get(`/api/crews/${crewId}/comments`, { params: { cursor, size } }) // cursor 가 없으면 axios 가 빼고 보내요

/**
 * 댓글 작성 — 모임 참가자만 쓸 수 있어요
 * @returns { commentId, memberId, content }
 */
export const createCrewComment = (crewId, content) => client.post(`/api/crews/${crewId}/comments`, { content })

/**
 * 댓글 수정 — 내가 쓴 댓글만
 * @returns { commentId, memberId, content }
 */
export const updateCrewComment = (crewId, commentId, content) =>
  client.patch(`/api/crews/${crewId}/comments/${commentId}`, { content })

/** 댓글 삭제 — 내가 쓴 댓글만. 서버는 204(본문 없음)로 응답해요 */
export const deleteCrewComment = (crewId, commentId) => client.delete(`/api/crews/${crewId}/comments/${commentId}`)
