import client from './client'

/**
 * 같이 뛴 팀원 목록 (로그인 필요, 모임 참가자만) — 나와 참가를 취소한 사람은 빠져요
 * 회원 ID 는 오지 않아요. 평가할 때는 targetKey(이 모임 안에서만 쓰는 익명 키)로 가리켜요
 * @returns [{ targetKey, nickname, finished(러닝을 끝냈는지 — 화면은 쓰지 않아요), myEvaluation('LIKE' | 'DISLIKE' | null), nextEvaluableAt,
 *             isBlocked(내가 차단 중인지 — 서버 배포 전에는 없을 수 있어요) }]
 *          myEvaluation: 내가 2주 안에 이 사람에게 남긴 평가 (다른 모임에서 한 평가일 수도 있어요)
 * 실패: 401 · 403(참가자 아님) · 404(모임 없음·삭제)
 */
export const getRunTeammates = (crewId) => client.get(`/api/crews/${crewId}/running-records/teammates`)

/**
 * 팀원 평가 (좋아요 · 싫어요) — 한 번 남기면 2주 동안 같은 사람을 다시 평가할 수 없어요 (수정·취소 없음)
 * @param evaluation  'LIKE' | 'DISLIKE'
 * @returns { targetKey, evaluation, nextEvaluableAt }
 * 실패: 400(자기 자신·값 오류) · 403(내가 러닝을 끝내지 않음 RUNNING_NOT_FINISHED, 참가자 아님 — 상대는 안 끝냈어도 돼요)
 *       404(대상 없음) · 409(2주 안에 이미 평가 — data.nextEvaluableAt)
 */
export const evaluateRunTeammate = (crewId, targetKey, evaluation) =>
  client.post(`/api/crews/${crewId}/running-records/teammates/${encodeURIComponent(targetKey)}/evaluation`, { evaluation })

const blockPath = (crewId, targetKey) => `/api/crews/${crewId}/running-records/teammates/${encodeURIComponent(targetKey)}/block`

/**
 * 팀원 차단 — 이 모임과 함께 저장돼서 마이페이지 차단 목록에도 나와요
 * @returns { targetKey, blocked: true }
 * 실패: 400 SELF_BLOCK · 403(참가자 아님) · 404(대상 없음) · 409 ALREADY_BLOCKED(이미 차단 중)
 */
export const blockRunTeammate = (crewId, targetKey) => client.post(blockPath(crewId, targetKey))

/**
 * 팀원 차단 해제 (204) — 다시 차단할 수 있어요
 * 실패: 403(참가자 아님) · 404 BLOCK_NOT_FOUND(차단 중이 아님)·대상 없음
 */
export const unblockRunTeammate = (crewId, targetKey) => client.delete(blockPath(crewId, targetKey))
