package com.runb.api.modules.running.dto;

import java.util.List;

/**
 * 내가 달린 코스 조회(GET /api/members/me/running-records) 응답 양식
 * 무한 스크롤용 cursor 방식 (내가 쓴 후기와 같음): 다음 요청에 nextCursor 를 cursor 로 넘긴다
 * totalCount 는 마이페이지의 "내가 달린 코스 N개" 표시용
 */
public record MyRunningRecordListResponse(
        List<MyRunningRecordResponse> runningRecords, // 내가 달린 기록 (최근에 끝난 순)
        boolean hasNext,                              // 다음 페이지 존재 여부
        Long nextCursor,                              // 다음 요청에 쓸 cursor (마지막 runningRecordId). hasNext 가 false 면 null
        long totalCount                               // 내가 달린 기록 전체 수 (달리는 중·저장하지 않은 기록 제외)
) {
}
