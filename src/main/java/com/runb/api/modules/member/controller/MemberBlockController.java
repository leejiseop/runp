package com.runb.api.modules.member.controller;

import com.runb.api.modules.member.dto.MemberBlockListResponse;
import com.runb.api.modules.member.service.MemberBlockService;
import com.runb.api.response.DataResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * 내 차단 목록 API (access token 필요)
 * 대상 회원은 경로가 아니라 토큰의 회원 id 로 정한다.
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/members/me/blocks")
public class MemberBlockController {

    private final MemberBlockService memberBlockService;

    /**
     * 차단 목록 조회
     * 요청: GET /api/members/me/blocks?cursor={cursor}&size={size}
     * 응답: HTTP 200 + { "code": 200, "message": "OK", "data": MemberBlockListResponse }
     */
    @GetMapping
    public DataResponse<MemberBlockListResponse> getBlocks(
            @AuthenticationPrincipal Long memberId,
            @RequestParam(required = false) Long cursor,
            @RequestParam(defaultValue = "20") int size
    ) {
        MemberBlockListResponse response = memberBlockService.getBlocks(memberId, cursor, size);
        return DataResponse.of(response);
    }

    /**
     * 차단 해제
     * 요청: DELETE /api/members/me/blocks/{blockId}
     * 응답: HTTP 204, 본문 없음
     * 실패: HTTP 404 (내 차단 내역이 아니거나 이미 해제함)
     */
    @DeleteMapping("/{blockId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unblock(
            @AuthenticationPrincipal Long memberId,
            @PathVariable Long blockId
    ) {
        memberBlockService.unblock(memberId, blockId);
    }
}
