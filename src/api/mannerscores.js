import client from './client'

/**
 * 내 매너점수 (로그인 필요) — runp-api MannerscoreController
 * 투표가 반영된(1~2일 뒤) 점수예요. 방금 받은 평가는 아직 들어 있지 않을 수 있어요.
 * 점수 범위(0~200)는 고정 값이라 서버가 보내지 않아요 → constants/user.js 의 MIN_MANNER_SCORE, MAX_MANNER_SCORE 를 써요.
 * @returns { score }  예: { score: 100 }
 */
export const getMyMannerscore = () => client.get('/api/mannerscores/me')
