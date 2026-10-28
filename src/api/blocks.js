import client from './client'

/** 한 번에 불러올 차단 수 (서버 최대 20) */
export const BLOCK_PAGE_SIZE = 20

/**
 * 내 차단 목록 (최근 차단한 순, cursor 방식) — runp-api MemberBlockController
 * @param cursor  이전 응답의 nextCursor. 첫 페이지는 생략
 * @returns { blocks: [{ blockId, nickname, courseId, courseName, ranAt, blockedAt }], hasNext, nextCursor }
 *          모임 밖에서 한 차단이면 nickname·courseId·courseName·ranAt 이 null 이에요
 */
export const getBlocks = ({ cursor, size = BLOCK_PAGE_SIZE } = {}) =>
  client.get('/api/members/me/blocks', { params: { cursor, size } }) // cursor 가 없으면 axios 가 빼고 보내요

/** 차단 해제 (내 차단이 아니거나 이미 해제했으면 404) */
export const unblock = (blockId) => client.delete(`/api/members/me/blocks/${blockId}`)
