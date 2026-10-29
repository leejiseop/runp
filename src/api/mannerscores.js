import client from './client'

/**
 * 내 매너점수 (로그인 필요) — runp-api MannerscoreController
 * 투표가 반영된(1~2일 뒤) 점수예요. 방금 받은 평가는 아직 들어 있지 않을 수 있어요.
 * @returns { score, minScore, maxScore }  예: { score: 100, minScore: 0, maxScore: 200 }
 */
export const getMyMannerscore = () => client.get('/api/mannerscores/me')
