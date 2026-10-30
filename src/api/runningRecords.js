import { RUNNING_RECORD_PAGE_SIZE } from '@/constants/runningRecord'
import client from './client'

/**
 * 내가 달린 코스 (로그인 필요, 최신순, cursor 방식) — runp-api MyRunningRecordController
 * 모임 러닝 · GPS 코스 등록 · 같은 코스 완주 기록이 모두 들어와요. 달리는 중이거나 1km 미만이라 저장하지 않은 기록은 빠져요.
 * @param cursor  이전 응답의 nextCursor. 첫 페이지는 생략
 * @returns { runningRecords: [{ runningRecordId, courseId, courseName, courseThumbnail, startedAt,
 *            distanceMeters, elapsedSeconds, averagePaceSeconds, completionStatus }], hasNext, nextCursor, totalCount }
 *          completionStatus: COMPLETED(완주) | INCOMPLETE(완주 불인정)
 *          totalCount: 내가 달린 기록 전체 수 (마이페이지 "내가 달린 코스 N개")
 */
export const getMyRunningRecords = ({ cursor, size = RUNNING_RECORD_PAGE_SIZE } = {}) =>
  client.get('/api/members/me/running-records', { params: { cursor, size } }) // cursor 가 없으면 axios 가 빼고 보내요
