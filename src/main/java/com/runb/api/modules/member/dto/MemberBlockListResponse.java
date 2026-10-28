package com.runb.api.modules.member.dto;

import java.util.List;

/**
 * 차단 목록 조회(GET /api/members/me/blocks) 응답 양식
 * cursor 방식: 다음 요청에 nextCursor 를 cursor 로 넘긴다 (후기 목록과 같은 방식)
 */
public record MemberBlockListResponse(
        List<MemberBlockResponse> blocks,   // 차단 목록 (최근 차단한 순)
        boolean hasNext,                    // 다음 페이지 존재 여부
        Long nextCursor                     // 다음 요청에 쓸 cursor (마지막 blockId). hasNext 가 false 면 null
) {
}
