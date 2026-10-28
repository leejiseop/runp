import client from './client'

/**
 * 태그 목록 (개발자가 DB에 넣어 둔 태그. 로그인 없이 조회 가능)
 * 기타(ETC)는 사용자가 직접 입력하는 태그라 목록에 없어요
 * @returns { categories: [{ category: 'TERRAIN' | 'SURFACE' | 'RESTROOM', name, tags: [{ tagId, name }] }] }
 */
export const getTags = () => client.get('/api/tags')
